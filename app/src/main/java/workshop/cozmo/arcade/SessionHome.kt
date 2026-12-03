package workshop.cozmo.arcade

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SessionHome(session: RobotSession) {
    var movement by remember { mutableStateOf(session.movement) }
    var diagnostics by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf("Life") }
    var setup by remember { mutableStateOf(false) }
    var markerWidth by remember { mutableStateOf("30") }
    var setupMessage by remember { mutableStateOf("") }
    var friend by remember { mutableStateOf(false) }
    val ready = session.robot.connected && session.robot.telemetry?.blocked == false
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Life with Cozmo", fontSize = 32.sp)
        Text(session.activity, style = MaterialTheme.typography.titleLarge)
        if (session.detail.isNotBlank()) Text(session.detail, style = MaterialTheme.typography.bodyLarge)
        Text("${session.care.sparks} Sparks · ${session.care.tokens}/3 care tokens · ${session.care.boxes} bonus boxes")
        if (session.care.boxes > 0) Button(onClick = session.care::openBox) { Text("Open bonus box") }
        Text("Energy ${session.needs.energy.toInt()}% · Play ${session.needs.play.toInt()}% · Tune Up ${session.needs.tune.toInt()}%")
        Text("Needs are part of play. Battery: ${session.robot.telemetry?.voltage?.let { "%.2f V".format(it) } ?: "waiting"}")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Life", "Play", "Care").forEach { tab -> FilterChip(section == tab, { section = tab }, { Text(tab) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Tricks", "Meet Cozmo").forEach { tab -> FilterChip(section == tab, { section = tab }, { Text(tab) }) }
        }
        when (section) {
            "Life" -> {
                Text("Freeplay continues with your screen locked. Stop pauses autonomous actions until you resume.")
                Row {
                    Text("Allow Freeplay movement", Modifier.weight(1f))
                    Switch(movement, { movement = it; if (session.autonomous) session.resume(it) })
                }
                Text("Use a clear, level floor. Freeplay takes short steps and turns on a clear floor. Teach printed cube faces in Care to enable cube play.")
                Button(enabled = ready, onClick = { if (session.autonomous) session.pause() else session.resume(movement) }) {
                    Text(if (session.autonomous) "Pause Freeplay" else "Resume Freeplay")
                }
                OutlinedButton(enabled = ready, onClick = session::sleep) { Text("Go to sleep") }
                session.invitation?.let { invitation ->
                    Text("Cozmo wants to play $invitation")
                    Button(enabled = ready, onClick = { session.startGame(OriginalGame.entries.first { it.title == invitation }) }) { Text("Accept invitation · free") }
                }
            }
            "Play" -> {
                Text("Set Cozmo on a clear floor with his cubes. Games use physical cube taps and movement.")
                Row { Text("Play with a friend", Modifier.weight(1f)); Switch(friend, { friend = it }) }
                OriginalGame.entries.forEach { game ->
                    Button(enabled = ready && !session.busy, onClick = { session.startGame(game, friend && game != OriginalGame.KEEPAWAY) }) { Text("${game.title} · 1 Spark") }
                }
                Text("Quick Tap: matching colors mean tap. Keepaway: slide the cube away from his pounce. Memory Match: repeat the growing sequence.")
            }
            "Care" -> {
                Text("Feed Cozmo by charging a cube snack. Tune Up checks his head, lift and treads; keep the moving parts and floor clear.")
                Button(enabled = ready && !session.busy && session.robot.cubeIds.isNotEmpty(), onClick = { session.feed() }) { Text("Feed") }
                Button(enabled = ready && !session.busy, onClick = { session.tuneUp() }) { Text("Tune Up") }
                OutlinedButton(onClick = { session.pause("Cube setup"); setup = !setup }) { Text("Cube setup") }
                if (setup) {
                    CameraPanel(session.robot)
                    Text("Center one printed cube face in view. Measure the square marker's outer width in millimeters, then save it for the matching cube. Teach each face for tracking from different directions.")
                    Text("Camera calibration: ${if (session.robot.cameraCalibration != null) "read from Cozmo" else "waiting for robot"}")
                    OutlinedTextField(markerWidth, { markerWidth = it.take(5) }, label = { Text("Marker width in mm") })
                    session.robot.cubeIds.forEach { id ->
                        val type = session.robot.cubeType(id)
                        if (type != null) OutlinedButton(onClick = {
                            val image = session.robot.image
                            val width = markerWidth.toDoubleOrNull()
                            setupMessage = if (image == null || width == null || width !in 10.0..50.0) "Show a cube and enter a width from 10 to 50 mm."
                                else runCatching { session.robot.cubeVision?.teach(image, type, width) }.getOrNull() ?: "Could not save this face."
                        }) { Text("Save face for cube $type") }
                    }
                    Text(setupMessage)
                    OutlinedButton(onClick = { session.robot.cubeVision?.clear(); setupMessage = "Learned cube faces removed" }) { Text("Clear learned cube faces") }
                }
            }
            "Tricks" -> {
                Button(enabled = ready && !session.busy, onClick = { session.fistBump() }) { Text("Fist bump · 1 Spark") }
                Button(enabled = ready && !session.busy, onClick = { session.peekaboo() }) { Text("Peekaboo · 1 Spark") }
                Button(enabled = ready && !session.busy, onClick = { session.guardDog() }) { Text("Guard dog · 1 Spark") }
                Button(enabled = ready && !session.busy, onClick = { session.bouncer() }) { Text("Bouncer · 1 Spark") }
                CubeTrick.entries.forEach { trick ->
                    OutlinedButton(enabled = ready && !session.busy, onClick = { session.cubeTrick(trick) }) { Text("${trick.title} · 1 Spark") }
                }
                Song.entries.forEach { song ->
                    OutlinedButton(enabled = ready && !session.busy && song.unlockKey in session.care.unlocked, onClick = { session.sing(song) }) { Text(if (song.unlockKey in session.care.unlocked) "Sing ${song.title} · 1 Spark" else "${song.title} · bonus box unlock") }
                }
            }
            "Meet Cozmo" -> {
                Text("Look toward Cozmo's camera. Save a name when one face is visible, or remove a saved profile.")
                FaceProfiles(session.robot)
            }
        }
        OutlinedButton(onClick = { diagnostics = !diagnostics }) { Text(if (diagnostics) "Hide activity log" else "Show activity log") }
        if (diagnostics) session.traces.take(25).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(20.dp))
    }
}
