package workshop.cozmo.arcade

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private enum class Block(val label: String) {
    WAIT_TAP("Wait for cube"), WAIT("Wait"), HAPPY("Happy face"), ANGRY("Angry face"),
    HEAD("Head up"), LIFT("Lift"), LIGHT("Light cubes"), SOUND("Chirp")
}

@Composable
internal fun RobotLab(live: LiveRobot?, foreground: Boolean, muted: Boolean) {
    val context = LocalContext.current
    val storage = context.getSharedPreferences("lab", 0)
    val blocks = remember {
        mutableStateListOf<Block>().apply {
            storage.getString("sequence", "").orEmpty().split(",").mapNotNull { name ->
                Block.entries.firstOrNull { it.name == name }
            }.forEach { add(it) }
        }
    }
    var opened by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var demoTap by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    val tap = live?.tap
    val observedTap by rememberUpdatedState(if (live == null) demoTap.toLong() else tap?.second ?: 0L)
    LaunchedEffect(running, foreground, opened) {
        if (!running || !foreground || !opened) {
            running = false
            return@LaunchedEffect
        }
        try {
            for ((index, block) in blocks.toList().withIndex()) {
                message = "${index + 1}. ${block.label}"
                when (block) {
                    Block.WAIT_TAP -> {
                        val before = observedTap
                        val detected = withTimeoutOrNull(9000) {
                            while (observedTap == before) delay(50)
                            true
                        } ?: false
                        if (!detected) {
                            message = "Sequence stopped · no cube tap"
                            return@LaunchedEffect
                        }
                    }
                    Block.WAIT -> delay(1000)
                    Block.HAPPY -> live?.express(Mood.HAPPY)
                    Block.ANGRY -> live?.express(Mood.ANGRY)
                    Block.HEAD -> live?.setHead(0.35f)
                    Block.LIFT -> live?.setLift(58f)
                    Block.LIGHT -> live?.cubeIds?.indices?.forEach { live.lightCube(it, 0x24ff99) }
                    Block.SOUND -> if (!muted) live?.speakChirp(Mood.EXCITED) else Unit
                }
                delay(550)
            }
            message = "Sequence finished."
        } finally {
            live?.stop()
            running = false
        }
    }
    OutlinedButton(onClick = { opened = !opened }) { Text(if (opened) "Close Robot Lab" else "Robot Lab") }
    if (opened) {
        Text("Build a sequence. A cube tap can start the next block.")
        Block.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (block in row) OutlinedButton(
                    enabled = !running && blocks.size < 12, modifier = Modifier.weight(1f),
                    onClick = { blocks.add(block) }
                ) { Text(block.label) }
            }
        }
        Text(blocks.joinToString(" → ") { it.label }.ifBlank { "Add your first block." })
        if (message.isNotBlank()) Text(message)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(enabled = blocks.isNotEmpty(), onClick = { running = !running }) {
                Text(if (running) "Stop" else "Run")
            }
            OutlinedButton(enabled = !running && blocks.isNotEmpty(),
                onClick = { blocks.removeAt(blocks.lastIndex) }) { Text("Undo") }
            OutlinedButton(enabled = !running, onClick = {
                storage.edit().putString("sequence", blocks.joinToString(",") { it.name }).apply()
                message = "Sequence saved."
            }) { Text("Save") }
        }
        if (live == null && running) TextButton(onClick = { demoTap++ }) { Text("Tap demo cube") }
    }
}

@Composable
internal fun CareStation(robot: LiveRobot, muted: Boolean) {
    val context = LocalContext.current
    val storage = context.getSharedPreferences("care", 0)
    var opened by remember { mutableStateOf(false) }
    var feeding by remember { mutableStateOf(false) }
    var treats by remember { mutableIntStateOf(storage.getInt("treats", 0)) }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(robot.tap) {
        if (feeding && robot.tap?.first == 0) {
            treats++
            storage.edit().putInt("treats", treats).apply()
            feeding = false
            robot.lightCube(0, 0)
            robot.express(Mood.HAPPY)
            if (!muted) robot.playCue(SoundCue.SNACK)
            message = "Treat accepted!"
        }
    }
    LaunchedEffect(feeding) {
        if (feeding) {
            delay(10000)
            robot.lightCube(0, 0)
            message = "Treat expired."
            feeding = false
        }
    }
    DisposableEffect(Unit) { onDispose { if (feeding) robot.lightCube(0, 0) } }
    OutlinedButton(onClick = { opened = !opened }) { Text(if (opened) "Close care" else "Care station") }
    if (opened) {
        val state = robot.telemetry
        Text(if (state == null) "Waiting for telemetry" else if (state.charging) "Cozmo is charging"
            else "Battery ${"%.2f".format(state.voltage)} V")
        Text("Treats shared: $treats")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !feeding && robot.cubeIds.isNotEmpty(), onClick = {
                feeding = true
                robot.lightCube(0, 0x24ff99)
                message = "Tap the green cube to give Cozmo a treat."
            }) { Text("Give treat") }
            OutlinedButton(onClick = {
                message = "Camera ${if (robot.image != null) "ready" else "waiting"} · ${robot.cubeIds.size} cubes · ${robot.status}"
                robot.express(if (robot.image != null && state != null) Mood.HAPPY else Mood.CURIOUS)
            }) { Text("Run checkup") }
        }
        if (message.isNotBlank()) Text(message)
    }
}
