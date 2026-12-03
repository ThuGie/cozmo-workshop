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
    Surface(modifier, color = Color(0xFF131A1B), shape = RoundedCornerShape(14.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val scale = minOf(size.width / 128, size.height / 32)
            val left = (size.width - 128 * scale) / 2
            val top = (size.height - 32 * scale) / 2
            for (x in 0 until 128) for (y in 0 until 32) {
                if (mood.lit(x, y)) drawRect(Color(0xFFA8F0CB),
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
    if (robot.sceneLabels.isNotEmpty()) Text("Scene: " + robot.sceneLabels.joinToString())
    val observed = robot.detection
    if (observed.fresh) {
        Text("${observed.faces} faces · " + if (observed.markers.isEmpty()) "No course markers"
            else "Markers ${observed.markers.sorted().joinToString()}")
    }
}

@Composable
internal fun DrivePad(robot: LiveRobot, enabled: Boolean, onStep: (Int, Int) -> Unit = { _, _ -> }) {
    var held by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val scope = rememberCoroutineScope()
    val onStepLatest by rememberUpdatedState(onStep)
    LaunchedEffect(held, enabled) {
        val direction = held
        if (!enabled || direction == null) {
            held = null
            return@LaunchedEffect
        }
        try {
            onStepLatest(direction.first, direction.second)
            while (true) {
                robot.drive(direction.first, direction.second)
                delay(85)
            }
        } finally { robot.stop() }
    }
    DisposableEffect(robot) { onDispose { robot.stop() } }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Triple("Left", 0, -1), Triple("Forward", 1, 0), Triple("Back", -1, 0), Triple("Right", 0, 1))
            .forEach { (label, forward, turn) ->
                Surface(
                    modifier = Modifier.weight(1f).semantics {
                        role = Role.Button
                        onClick(label) {
                            if (!enabled) false else {
                                scope.launch {
                                    onStepLatest(forward, turn)
                                    robot.drive(forward, turn)
                                    delay(175)
                                    robot.stop()
                                }
                                true
                            }
                        }
                    }.pointerInput(enabled, forward, turn) {
                        if (enabled) detectTapGestures(onPress = {
                            held = forward to turn
                            try { tryAwaitRelease() } finally { held = null; robot.stop() }
                        })
                    },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Box(Modifier.height(52.dp), contentAlignment = Alignment.Center) { Text(label, fontSize = 13.sp) }
                }
            }
    }
    Button(onClick = { held = null; robot.stop() }, modifier = Modifier.fillMaxWidth()) { Text("Stop") }
}

@Composable
internal fun LiveExplorer(robot: LiveRobot, foreground: Boolean) {
    val telemetry = robot.telemetry
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Explorer", fontSize = 34.sp, fontWeight = FontWeight.Black)
        Text(robot.status + (telemetry?.let { " · ${it.voltage} V" } ?: "") + " · ${robot.cubeIds.size} cubes")
        if (telemetry?.unsafe == true) Text("Movement paused. Place Cozmo on a clear, level surface.")
        if (telemetry?.onCharger == true) {
            OutlinedButton(enabled = foreground && !telemetry.unsafe, onClick = robot::leaveCharger) {
                Text("Leave charger")
            }
        }
        CameraPanel(robot)
        DrivePad(robot, foreground && telemetry?.blocked == false)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { robot.setHead(0.35f) }) { Text("Head up") }
            OutlinedButton(onClick = { robot.setHead(-0.15f) }) { Text("Head down") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { robot.setLift(58f) }) { Text("Lift up") }
            OutlinedButton(onClick = { robot.setLift(32f) }) { Text("Lift down") }
        }
    }
}
