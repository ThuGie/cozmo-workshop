package workshop.cozmo.arcade

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun MoodFace(mood: Mood, modifier: Modifier) {
    val pixels=remember(mood) { ProceduralEyes.render(mood) }
    Surface(modifier, color = Color(0xFF131A1B), shape = RoundedCornerShape(14.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val scale = minOf(size.width / 128, size.height / 32)
            val left = (size.width - 128 * scale) / 2
            val top = (size.height - 32 * scale) / 2
            for (x in 0 until 128) for (y in 0 until 32) {
                if (pixels[y*128+x]) drawRect(Color(0xFFA8F0CB),
                    Offset(left + x * scale, top + y * scale), Size(scale, scale))
            }
        }
    }
}

@Composable
internal fun CameraPanel(robot: LiveRobot) {
    val image = robot.image
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(14.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(max = 280.dp).aspectRatio(4f / 3), contentAlignment = Alignment.Center) {
            if (image == null) Text("Waiting for Cozmo’s camera")
            else Image(image.asImageBitmap(), "Live view from Cozmo’s camera", Modifier.fillMaxSize())
        }
    }
    if(robot.connected && image==null) {
        Text(robot.cameraReadiness,style=MaterialTheme.typography.bodyMedium)
        Text("Camera packets: ${robot.cameraPackets} - decoded images: ${robot.decodedCameraFrames}",style=MaterialTheme.typography.bodySmall)
        Text(robot.cameraDecoderStatus,style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick=robot::retryCamera) { Text("Restart camera") }
    }
    if (robot.groundedSceneLabels.isNotEmpty()) Text("Scene: " + robot.groundedSceneLabels.joinToString())
    val observed = robot.detection
    if (observed.fresh) {
        Text("${if(observed.facesFresh) observed.faces.toString() else "Waiting for"} faces · " + if (observed.markers.isEmpty()) "No course markers"
            else "Markers ${observed.markers.sorted().joinToString()}")
    }
}

@Composable
internal fun DrivePad(robot: LiveRobot,enabled: Boolean,owner: ControlOwner = ControlOwner.ACTIVITY,
    takeControl: (() -> Long)? = null,onStep: (Int,Int) -> Unit = { _,_ -> }) {
    val session=(LocalContext.current.applicationContext as WorkshopApplication).session
    var manualSpeed by remember(session) { mutableFloatStateOf(session.settings.getFloat("explorer-speed",100f).coerceIn(30f,RobotMotion.MAX_WHEEL_MMPS)) }
    val latestSpeed by rememberUpdatedState(manualSpeed)
    fun driveStep(forward: Int,turn: Int) {
        robot.drive(forward,turn,if(forward==0) 48f else if(owner==ControlOwner.MANUAL) latestSpeed else 100f)
    }
    var held by remember { mutableStateOf<Pair<Int,Int>?>(null) }
    var activeToken by remember { mutableLongStateOf(-1L) }
    var gesture by remember { mutableLongStateOf(0L) }
    val scope=rememberCoroutineScope()
    val onStepLatest by rememberUpdatedState(onStep)
    val acquireLatest by rememberUpdatedState(takeControl)
    val enabledLatest by rememberUpdatedState(enabled)
    fun acquire(): Pair<Long,Long> {
        val token=acquireLatest?.invoke() ?: session.actionEpoch
        activeToken=token;gesture++
        return token to gesture
    }
    fun owns(token: Long,id: Long)=enabledLatest && robot.telemetryFresh && robot.telemetry?.blocked==false && gesture==id && session.owns(token,owner)
    LaunchedEffect(held,enabled) {
        val direction=held
        if(!enabled || direction==null) { held=null;return@LaunchedEffect }
        val (token,id)=acquire()
        try {
            if(!owns(token,id)) return@LaunchedEffect
            onStepLatest(direction.first,direction.second)
            while(owns(token,id)) {
                driveStep(direction.first,direction.second)
                delay(85)
            }
        } finally { if(session.owns(token,owner) && gesture==id) robot.stop() }
    }
    DisposableEffect(robot) { onDispose {
        if(activeToken>=0 && session.owns(activeToken,owner)) robot.stop()
    } }
    if(owner==ControlOwner.MANUAL) {
        Text("Driving speed: ${manualSpeed.toInt()} mm/s",style=MaterialTheme.typography.titleSmall)
        Slider(value=manualSpeed,onValueChange={ manualSpeed=it },
            onValueChangeFinished={ session.settings.edit().putFloat("explorer-speed",manualSpeed).apply() },
            valueRange=30f..RobotMotion.MAX_WHEEL_MMPS,enabled=enabled)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Triple("Left", 0, -1), Triple("Forward", 1, 0), Triple("Back", -1, 0), Triple("Right", 0, 1))
            .forEach { (label, forward, turn) ->
                Surface(
                    modifier = Modifier.weight(1f).semantics {
                        role = Role.Button
                        onClick(label) {
                            if (!enabled) false else {
                                scope.launch {
                                    val (token,id)=acquire()
                                    try {
                                        if(owns(token,id)) {
                                            onStepLatest(forward,turn)
                                            driveStep(forward,turn)
                                            delay(175)
                                        }
                                    } finally { if(session.owns(token,owner) && gesture==id) robot.stop() }
                                }
                                true
                            }
                        }
                    }.pointerInput(enabled, forward, turn) {
                        if (enabled) detectTapGestures(onPress = {
                            held = forward to turn
                            try { tryAwaitRelease() } finally { held = null }
                        })
                    },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Box(Modifier.height(52.dp), contentAlignment = Alignment.Center) { Text(label, fontSize = 13.sp) }
                }
            }
    }
    Button(onClick = { held = null;gesture++;robot.stop() }, modifier = Modifier.fillMaxWidth()) { Text("Stop") }
}

@Composable
internal fun LiveExplorer(robot: LiveRobot, foreground: Boolean) {
    val session=(LocalContext.current.applicationContext as WorkshopApplication).session
    var token by remember(session) { mutableLongStateOf(session.actionEpoch) }
    fun acquireManual(): Long {
        if(!session.owns(token,ControlOwner.MANUAL)) token=session.takeover(ControlOwner.MANUAL)
        return token
    }
    val telemetry = robot.telemetry
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Explorer", fontSize = 34.sp, fontWeight = FontWeight.Black)
        Text(robot.status + (telemetry?.let { " · ${it.voltage} V" } ?: "") + " · ${robot.cubeIds.size} cubes")
        if (telemetry?.unsafe == true) Text("Movement paused. Place Cozmo on a clear, level surface.")
        if (telemetry?.onCharger == true) {
            OutlinedButton(enabled = foreground && !telemetry.unsafe, onClick = { acquireManual();robot.leaveCharger() }) {
                Text("Leave charger")
            }
        }
        CameraPanel(robot)
        DrivePad(robot,foreground && telemetry?.blocked==false,ControlOwner.MANUAL,::acquireManual)
        Text("Lift: ${telemetry?.liftHeight?.toInt()?.toString() ?: "?"} mm - last target ${robot.lastLiftTarget?.toInt()?.toString() ?: "none"} mm")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { acquireManual();robot.setHead(RobotMotion.MAX_HEAD) }) { Text("Head up") }
            OutlinedButton(onClick = { acquireManual();robot.setHead(RobotMotion.MIN_HEAD) }) { Text("Head down") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { acquireManual();robot.setLift(RobotMotion.MAX_LIFT) }) { Text("Lift up") }
            OutlinedButton(onClick = { acquireManual();robot.setLift(RobotMotion.MIN_LIFT) }) { Text("Lift down") }
        }
    }
}
