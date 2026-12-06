package workshop.cozmo.arcade

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SessionHome(session: RobotSession,onConnect: () -> Unit={}) {
    val movement=session.movement
    var diagnostics by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf("Life") }
    var setup by remember { mutableStateOf(false) }
    var markerWidth by remember { mutableStateOf("30") }
    var setupMessage by remember { mutableStateOf("") }
    var friend by remember { mutableStateOf(false) }
    var memoryMode by remember { mutableStateOf(MemoryMode.VERSUS) }
    val ready = session.robot.connected && session.robot.telemetry?.blocked == false
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if(section=="Life") CompanionOverview(session,onConnect)
        else {
            Text(if(section=="Songs") "Cozmo’s songbook" else section,style=MaterialTheme.typography.headlineLarge)
            if(session.robot.connected) Text(session.activity,color=MaterialTheme.colorScheme.primary)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("Life","Play","Songs","Care","Tricks","Meet Cozmo").forEach { tab ->
                FilterChip(section==tab,{ section=tab },{ Text(tab) })
            }
        }
        when (section) {
            "Life" -> {
                if(!session.robot.connected) Text("Explore his games and songbook while you get connected.",style=MaterialTheme.typography.bodyMedium)
                else {
                Text("Freeplay continues with your screen locked. Stop pauses autonomous actions until you resume.")
                Row {
                    Text("Allow Freeplay movement", Modifier.weight(1f))
                    Switch(movement,session::allowFreeplayMovement)
                }
                Text("Use a clear, level floor. Wave toward Cozmo's camera to play. He recognizes the printed faces of his original cubes, then approaches and plays with them.")
                Button(enabled = ready, onClick = { if (session.autonomous) session.pause() else session.resume(movement) }) {
                    Text(if (session.autonomous) "Pause Freeplay" else "Resume Freeplay")
                }
                Row {
                    Text("Return home when resting",Modifier.weight(1f))
                    Switch(session.returnHomeToRest,session::enableReturnHomeToRest)
                }
                Text(session.home.status)
                OutlinedButton(enabled=ready && !session.busy && (session.home.available(session.navigationWorld) || session.home.visuallyCalibrated),
                    onClick=session::findHome) { Text("Find home") }
                Text("Finds a remembered dock or reacquires its calibrated sticker. Keep the charger fixed during docking. ")
                OutlinedButton(enabled = ready, onClick = session::sleep) { Text("Go to sleep") }
                session.invitation?.let { invitation ->
                    Surface(color=MaterialTheme.colorScheme.secondaryContainer,shape=androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            Text("Let’s play $invitation!",style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.onSecondaryContainer)
                            Text("Tap a cube to say yes. His invitation is always free.",color=MaterialTheme.colorScheme.onSecondaryContainer)
                            Button(enabled=ready,onClick=session::acceptInvitation) { Text("Let’s play · free") }
                        }
                    }
                }
                }
            }
            "Songs" -> SongLibrary(session,ready)
            "Play" -> {
                Text("Set Cozmo on a clear floor with his cubes. Games use physical cube taps and movement.")
                Row { Text("Quick Tap with a friend", Modifier.weight(1f)); Switch(friend, { friend = it }) }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected=memoryMode==MemoryMode.VERSUS,onClick={ memoryMode=MemoryMode.VERSUS },label={ Text("Memory: versus Cozmo") },modifier=Modifier.weight(1f).heightIn(min=48.dp))
                    FilterChip(selected=memoryMode==MemoryMode.SOLO,onClick={ memoryMode=MemoryMode.SOLO },label={ Text("Memory: solo") },modifier=Modifier.weight(1f).heightIn(min=48.dp))
                }
                OriginalGame.entries.forEach { game ->
                    val description=when(game) {
                        OriginalGame.QUICK_TAP -> "Matching colors? Race Cozmo to the tap."
                        OriginalGame.KEEPAWAY -> "Bring the cube close, then dodge his pounce."
                        OriginalGame.MEMORY -> "Watch the lights. Remember the pattern."
                    }
                    val enough=session.robot.cubeIds.size>=if(friend && game==OriginalGame.QUICK_TAP) 3 else game.cubes
                    ActivityRow(game.title,if(enough) description else "Connect ${if(friend && game==OriginalGame.QUICK_TAP) 3 else game.cubes} cubes to play.",
                        ready && !session.busy && enough && (session.care.sparks>0 || session.invitation==game.title),
                        if(session.invitation==game.title) "Play · free" else "Play · 1 Spark") { session.startGame(game,friend && game==OriginalGame.QUICK_TAP,memoryMode) }
                    val key="original-${game.name.lowercase()}"
                    val played=session.settings.getInt("$key-played",0)
                    if(played>0) Text("$played games · You ${session.settings.getInt("$key-human-wins",0)} wins · Cozmo ${session.settings.getInt("$key-cozmo-wins",0)} wins · ${session.settings.getInt("$key-draws",0)} draws")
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
                    Text("Original cube faces are recognized automatically. Use this optional fallback for replacement markers. Center one printed face in view. Measure the square marker's outer width in millimeters, then save it for the matching cube. Teach each face for tracking from different directions.")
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
                if(session.care.sparks==0) Text("Freeplay invitations are always free, even without Sparks.")
                Text("Play together",style=MaterialTheme.typography.titleLarge)
                ActivityRow("Fist bump","A gentle bump for a tiny friend.",ready && !session.busy && session.care.sparks>0) { session.fistBump() }
                ActivityRow("Follow a light","Move a small red light spot through his camera view.",ready && !session.busy && session.care.sparks>0) { session.followLight() }
                ActivityRow("Fire truck","A tiny siren and flashing cube lights.",ready && !session.busy && session.care.sparks>0) { session.fireTruck() }
                ActivityRow("Peekaboo","Hide your face, then make an entrance.",ready && !session.busy && session.care.sparks>0) { session.peekaboo() }
                ActivityRow("Guard dog","Can you sneak his cube away?",ready && !session.busy && session.care.sparks>0 && session.robot.cubeIds.isNotEmpty()) { session.guardDog() }
                ActivityRow("Pounce on motion","Slide a cube and watch him make his move.",ready && !session.busy && session.care.sparks>0 && session.robot.cubeIds.isNotEmpty()) { session.pounceOnMotion() }
                ActivityRow("Bouncer","Send a cube his way. He’ll send it back.",ready && !session.busy && session.care.sparks>0 && session.robot.cubeIds.isNotEmpty()) { session.bouncer() }
                Text("Cube antics",style=MaterialTheme.typography.titleLarge)
                CubeTrick.entries.forEach { trick ->
                    val count=when(trick) { CubeTrick.PYRAMID->3;CubeTrick.STACK,CubeTrick.KNOCK->2;else->1 }
                    val description=when(trick) {
                        CubeTrick.PYRAMID->"Three cubes. One ambitious little builder."
                        CubeTrick.STACK->"A steady lift and a careful landing."
                        CubeTrick.KNOCK->"Show him a stack worth toppling."
                        CubeTrick.WHEELIE->"A cube becomes his tiny stunt ramp."
                        CubeTrick.WORKOUT->"A little lift, a lot of determination."
                        CubeTrick.CARRY->"Take his favorite block for a stroll."
                        CubeTrick.ROLL->"Let’s give that cube a new point of view."
                        CubeTrick.PLACE->"Set his carried cube back on the floor."
                        else->"Show a printed cube face for him to line up."
                    }
                    val enough=session.robot.cubeIds.size>=count
                    ActivityRow(trick.title,if(enough) description else "Connect $count cubes to try this.",
                        ready && !session.busy && enough && (trick==CubeTrick.PLACE && session.heldCubeId!=null || trick!=CubeTrick.PLACE && session.care.sparks>0),
                        if(trick==CubeTrick.PLACE) "Put down · free" else "Try · 1 Spark") { session.cubeTrick(trick) }
                }
            }
            "Meet Cozmo" -> {
                Text("Look toward Cozmo's camera. Save a name when one face is visible, or remove a saved profile.")
                FaceProfiles(session.robot)
            }
        }
        HorizontalDivider()
        val state=session.robot.telemetry
        Text(if(session.robot.connected) "${session.robot.cubeIds.size} cubes connected · ${state?.voltage?.let { "%.2f V".format(it) } ?: "Battery reading pending"}"
            else "Your saved needs and progress are on this phone.",style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { diagnostics = !diagnostics }) { Text(if (diagnostics) "Hide activity log" else "Show activity log") }
        if(diagnostics) SessionDiagnostics(session)
        Spacer(Modifier.height(20.dp))
    }
}
