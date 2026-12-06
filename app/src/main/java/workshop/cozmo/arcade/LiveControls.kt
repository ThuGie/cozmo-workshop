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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import android.os.SystemClock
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
            else {
                Image(image.asImageBitmap(), "Live view from Cozmo’s camera", Modifier.fillMaxSize())
                DetectionOverlay(robot,image.width,image.height,Modifier.fillMaxSize())
            }
        }
    }
    if(robot.connected && image==null) {
        Text(robot.cameraReadiness,style=MaterialTheme.typography.bodyMedium)
        Text("Camera packets: ${robot.cameraPackets} - decoded images: ${robot.decodedCameraFrames}",style=MaterialTheme.typography.bodySmall)
        Text(robot.cameraDecoderStatus,style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick=robot::retryCamera) { Text("Restart camera") }
    }
    if (robot.groundedSceneLabels.isNotEmpty()) Text("Recognized objects: " + robot.groundedSceneLabels.joinToString())
    val observed = robot.detection
    if (observed.fresh) {
        Text("${if(observed.facesFresh) observed.faces.toString() else "Waiting for"} faces · " + if (observed.markers.isEmpty()) "No course markers"
            else "Markers ${observed.markers.sorted().joinToString()}")
    }
}

/** Fit uses precisely the same letterboxing as Image; expire boxes without a new frame. */
@Composable
private fun DetectionOverlay(robot: LiveRobot,width: Int,height: Int,modifier: Modifier) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(robot) { while(true) { now=SystemClock.elapsedRealtime();delay(100) } }
    val seen=robot.detection
    val paint=remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { typeface=android.graphics.Typeface.DEFAULT_BOLD } }
    Canvas(modifier) {
        if(!robot.cameraFresh) return@Canvas
        val scale=minOf(size.width/width,size.height/height)
        val origin=Offset((size.width-width*scale)/2,(size.height-height*scale)/2)
        fun box(left: Float,top: Float,right: Float,bottom: Float,label: String,color: Color) {
            val l=origin.x+left.coerceIn(0f,1f)*width*scale
            val t=origin.y+top.coerceIn(0f,1f)*height*scale
            val r=origin.x+right.coerceIn(0f,1f)*width*scale
            val b=origin.y+bottom.coerceIn(0f,1f)*height*scale
            if(r<=l || b<=t) return
            drawRect(Color.Black.copy(alpha=.8f),Offset(l,t),Size(r-l,b-t),style=Stroke(4.dp.toPx()))
            drawRect(color,Offset(l,t),Size(r-l,b-t),style=Stroke(2.dp.toPx()))
            paint.textSize=12.sp.toPx()
            val textWidth=paint.measureText(label)
            val textHeight=paint.fontSpacing
            val x=l.coerceAtMost((size.width-textWidth-8.dp.toPx()).coerceAtLeast(0f))
            val y=if(t>=textHeight+6.dp.toPx()) t-textHeight-6.dp.toPx() else t
            drawRect(Color.Black.copy(alpha=.88f),Offset(x,y),Size(textWidth+8.dp.toPx(),textHeight+4.dp.toPx()))
            paint.color=color.toArgb()
            drawContext.canvas.nativeCanvas.drawText(label,x+4.dp.toPx(),y-paint.ascent()+2.dp.toPx(),paint)
        }
        robot.cubeVision?.identifiedMarkers.orEmpty().forEach { (id,marker) ->
            if(now-marker.at in 0..650) box((marker.corners.minOf { it.x }/width).toFloat(),(marker.corners.minOf { it.y }/height).toFloat(),
                (marker.corners.maxOf { it.x }/width).toFloat(),(marker.corners.maxOf { it.y }/height).toFloat(),"Cube ${robot.cubeType(id) ?: ""}",Color(0xFFA8F0CB))
        }
        if(seen.facesFresh && now-seen.faceAt in 0..650) seen.tracks.forEach { face ->
            box(face.x-face.width/2,face.y-face.height/2,face.x+face.width/2,face.y+face.height/2,face.name ?: "Face",Color(0xFF80D8FF))
        }
        if(seen.handsFresh) seen.hands.filter { now-it.at in 0..650 }.forEach { hand ->
            box(hand.left,hand.top,hand.right,hand.bottom,"Hand",Color(0xFFFFD180))
        }
        seen.objects.filter { now-it.at in 0..650 }.forEach { item ->
            box(item.left,item.top,item.right,item.bottom,if(item.label=="person") "Person" else item.label.replaceFirstChar { it.uppercase() },
                if(item.label in setOf("cat","dog")) Color(0xFFFFB3D1) else Color(0xFF80D8FF))
        }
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
