package workshop.cozmo.arcade

import android.net.ConnectivityManager
import android.content.Intent
import android.provider.Settings
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Ink = Color(0xFF131A1B)
private val Panel = Color(0xFF212D2D)
private val Mint = Color(0xFFA8F0CB)
private val Paper = Color(0xFFF9F2DC)
private val Amber = Color(0xFFFFC87A)
private val Coral = Color(0xFFFF9E8D)
private val CubeColors = listOf(Mint, Amber, Coral)
private val Shapes = listOf("Circle", "Square", "Triangle")

class MainActivity : ComponentActivity() {
    private lateinit var live: LiveRobot
    private lateinit var localCompanion: LocalCompanion
    private val cleanup = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
    private var foreground by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        live = LiveRobot(applicationContext, getSystemService(ConnectivityManager::class.java))
        localCompanion = LocalCompanion(applicationContext)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Mint, onPrimary = Ink, background = Ink,
                surface = Panel, onBackground = Paper, onSurface = Paper, secondary = Amber, secondaryContainer = Mint, onSecondaryContainer = Ink)) {
                Workshop(live, localCompanion, foreground)
            }
        }
    }
    override fun onResume() { super.onResume(); foreground = true }
    override fun onPause() { foreground = false; live.quiesce(); super.onPause() }
    override fun onDestroy() { live.close(); cleanup.launch { localCompanion.close() }; super.onDestroy() }
}

@Composable
private fun Workshop(live: LiveRobot, localCompanion: LocalCompanion, foreground: Boolean) {
    val preferences = LocalContext.current.getSharedPreferences("workshop", 0)
    var page by remember { mutableStateOf("Connect") }
    var pairing by remember { mutableStateOf(false) }
    val ready = live.connected && live.telemetry != null
    val context = LocalContext.current
    var game by remember { mutableStateOf<Game?>(null) }
    var muted by remember { mutableStateOf(preferences.getBoolean("muted", false)) }
    var reduced by remember { mutableStateOf(preferences.getBoolean("reduced", false)) }
    var volume by remember { mutableIntStateOf(preferences.getInt("robot-volume", 85)) }
    LaunchedEffect(live.connected) {
        if (live.connected) live.setSpeakerVolume(volume)
    }
    LaunchedEffect(ready) {
        if (ready && pairing) {
            pairing = false
            page = "Arcade"
            live.express(Mood.EXCITED)
            if (!muted) live.playCue(SoundCue.READY)
            if (foreground && live.telemetry?.blocked == false) {
                live.setHead(0.30f)
            }
        } else if (!ready) {
            game = null
            page = "Connect"
        }
    }
    BackHandler(game != null || page !in setOf("Arcade", "Connect")) {
        if (game != null) game = null else page = "Arcade"
    }
    Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("COZMO WORKSHOP", fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                TextButton(onClick = { live.stop(); game = null; page = "Connect" }) {
                    Text(if (ready) "Cozmo connected" else "Connect Cozmo")
                }
            }
            val dockState = live.telemetry
            if (ready && dockState?.onCharger == true) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = foreground && !dockState.unsafe, onClick = live::leaveCharger) {
                        Text("Drive off charger")
                    }
                    OutlinedButton(onClick = live::stop) { Text("Stop") }
                }
                Text("Clear the floor in front of Cozmo first.", color = Amber)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                key(game, page) {
                    val selected = game
                    when {
                        selected != null -> GameScreen(selected, muted, reduced, foreground, live, { live.stop(); game = null })
                        page == "Arcade" -> Column(Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(color = Mint, contentColor = Ink, shape = RoundedCornerShape(20.dp)) {
                                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Arcade", fontSize = 40.sp, fontWeight = FontWeight.Black, lineHeight = 42.sp)
                                        Text("12 games with Cozmo")
                                    }
                                    Eyes(Modifier.size(108.dp, 72.dp), "Happy", reduced)
                                }
                            }
                            Game.entries.forEachIndexed { index, item ->
                                val best = preferences.getInt("best-${item.name}", 0)
                                Surface(onClick = { game = item }, color = Panel, shape = RoundedCornerShape(14.dp)) {
                                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        CubeArt(index % 3, Modifier.size(38.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(item.title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                            Text(item.category, fontSize = 11.sp, color = CubeColors[index % 3])
                                        }
                                        Text(if (best > 0) "Best $best" else "Play", color = Mint)
                                    }
                                }
                            }
                        }
                        page == "Explorer" -> LiveExplorer(live, foreground)
                        page == "Companion" -> Companion(live, localCompanion, muted, foreground, volume) { level ->
                            volume = level
                            preferences.edit().putInt("robot-volume", level).apply()
                            live.setSpeakerVolume(level)
                        }
                        else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Title("Connect Cozmo")
                            Text("Power on Cozmo, close the stock app, and join the Wi-Fi network shown on his face.")
                            Text(live.status, color = Mint)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }) { Text("Wi-Fi settings") }
                                Button(onClick = {
                                    if (ready) { pairing = false; live.disconnect() }
                                    else { pairing = true; live.connect() }
                                }) { Text(if (live.connected) "Disconnect" else "Connect") }
                            }
                            if (ready) {
                                Text("${live.cubeIds.size} connected · ${live.discoveredCubes} found · ${live.rememberedCubes} remembered")
                                OutlinedButton(onClick = live::discoverCubes) { Text("Find cubes") }
                                RobotVolume(volume) { level ->
                                    volume = level
                                    preferences.edit().putInt("robot-volume", level).apply()
                                    live.setSpeakerVolume(level)
                                }
                                Button(onClick = { page = "Arcade" }) { Text("Open arcade") }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Mute sounds", Modifier.weight(1f))
                                Switch(muted, { muted = it; preferences.edit().putBoolean("muted", it).apply() })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Reduce motion", Modifier.weight(1f))
                                Switch(reduced, { reduced = it; preferences.edit().putBoolean("reduced", it).apply() })
                            }
                        }
                    }
                }
            }
            NavigationBar(containerColor = Ink) {
                listOf("Arcade" to "▦", "Explorer" to "⌖", "Companion" to "◡").forEach { (tab, icon) ->
                    NavigationBarItem(selected = game == null && tab == page,
                        enabled = ready, onClick = { live.stop(); game = null; page = tab },
                        icon = { Text(icon, fontSize = 22.sp) }, label = { Text(tab) })
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(text, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black)
}

@Composable
private fun CubeArt(index: Int, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRoundRect(CubeColors[index], cornerRadius = CornerRadius(size.width * .19f))
        val mark = size.width * .34f
        when (index) {
            0 -> drawCircle(Ink, mark / 2)
            1 -> drawRect(Ink, Offset((size.width - mark) / 2, (size.height - mark) / 2), Size(mark, mark))
            else -> {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(center.x, center.y - mark / 2)
                    lineTo(center.x + mark / 2, center.y + mark / 2)
                    lineTo(center.x - mark / 2, center.y + mark / 2)
                    close()
                }
                drawPath(path, Ink)
            }
        }
    }
}

@Composable
private fun Eyes(modifier: Modifier, expression: String, reduced: Boolean = false) {
    val height = if (expression == "Sleepy") .15f else if (expression == "Excited") .48f else .34f
    val animated by animateFloatAsState(height, label = "Eye height")
    Canvas(modifier) {
        drawRoundRect(Ink, cornerRadius = CornerRadius(size.minDimension * .18f))
        val h = size.height * if (reduced) height else animated
        listOf(.25f, .60f).forEach {
            drawRoundRect(Mint, Offset(size.width * it, (size.height - h) / 2),
                Size(size.width * .15f, h), CornerRadius(size.width * .035f))
        }
    }
}

@Composable
private fun GameScreen(game: Game, muted: Boolean, reduced: Boolean, foreground: Boolean, live: LiveRobot, back: () -> Unit) {
    val preferences = LocalContext.current.getSharedPreferences("workshop", 0)
    var level by remember { mutableIntStateOf(1) }
    var cubes by remember { mutableIntStateOf(3) }
    var model by remember { mutableStateOf<Round?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(preferences.getInt("best-${game.name}", 0)) }
    val steps = remember { mutableStateListOf<Gesture>() }
    val scope = rememberCoroutineScope()
    var performing by remember { mutableStateOf(false) }
    val round = model
    val oneCube = game in setOf(Game.SIGNAL, Game.BEAT, Game.BLUFF)
    val motion = game in setOf(Game.SCOUT, Game.PIT, Game.CARGO, Game.ROVER)
    val cubePlay = game in setOf(Game.SIGNAL, Game.BEAT, Game.LOCK, Game.TEAM, Game.BLUFF, Game.DASH)
    val needsCamera = motion || game in setOf(Game.DASH, Game.TOWER)
    val needsMotion = motion || game in setOf(Game.DASH, Game.DIRECTOR)
    val blocker = when {
        !live.connected || live.telemetry == null -> "Waiting for Cozmo telemetry."
        cubePlay && live.cubeIds.size < cubes -> "Connect $cubes cubes · ${live.cubeIds.size} found."
        needsCamera && live.image == null -> "Waiting for Cozmo’s camera."
        needsMotion && live.telemetry?.blocked != false -> "Place Cozmo on a clear floor off the charger."
        else -> null
    }
    val ready = blocker == null
    val canAct by rememberUpdatedState(ready && foreground)
    DisposableEffect(live) { onDispose {
        live.stop()
        if (cubePlay) live.cubeIds.indices.forEach { live.lightCube(it, 0) }
    } }
    fun start(practice: Boolean) {
        steps.clear()
        model = Round(game, level, cubes, practice)
    }
    fun update(action: () -> Unit) {
        action()
        if (round != null && round.done && !round.practice && round.score > best) {
            best = round.score
            preferences.edit().putInt("best-${game.name}", best).apply()
        }
        revision++
    }
    var dashArmed by remember(round, round?.round) { mutableStateOf(false) }
    val isHeatActive by rememberUpdatedState(dashArmed)
    LaunchedEffect(round, foreground, ready) {
        if (round == null || !foreground || !ready) return@LaunchedEffect
        while (!round.done) {
            delay(1000)
            if (performing) continue
            update { if (game == Game.DASH && !isHeatActive) round.tickBetweenHeats() else round.tick() }
            if ((round.watch || game == Game.BLUFF && round.go) && !muted) live.playCue(SoundCue.READY)
        }

    }
    LaunchedEffect(live.tap) {
        live.tap?.first?.let { cube -> if (round != null && ready && (game != Game.DASH || dashArmed)) update { round.tap(cube) } }
    }
    LaunchedEffect(live, round, round?.round, round?.done) {
        if (round != null && !muted && round.feedback.isNotBlank()) {
            val positive = round.feedback in setOf("Clean hit!", "On beat!", "Lock opened!", "You got him!",
                "Marker found!", "Clean lift!", "Bay reached!", "Delivery complete!", "Tower verified!",
                "Course cleared!", "Course checkpoint!", "Great performance!")
            live.playCue(if (round.done && round.score == 0) SoundCue.MISS else if (positive) SoundCue.WIN else SoundCue.MISS)
        }
    }
    LaunchedEffect(round, round?.done, foreground) {
        if (round?.done == true && round.score > 0 && foreground &&
            live.telemetry?.blocked == false) {
            live.stop()
            delay(200)
            live.setHead(0.44f)
            live.setLift(48f)
            delay(380)
            live.setHead(0.1f)
            live.setLift(32f)
            delay(380)
            live.setHead(0.31f)
        }
    }
    var referencePlayed by remember(round) { mutableStateOf(false) }
    LaunchedEffect(round, foreground, ready) {
        if (game != Game.DIRECTOR || round == null || !canAct || referencePlayed || round.done) return@LaunchedEffect
        performing = true
        try {
            for (step in round.routine) {
                if (!canAct || live.telemetry?.blocked != false) return@LaunchedEffect
                if (step != Gesture.BEEP || !muted) live.perform(step)
                delay(550)
            }
            referencePlayed = true
        } finally { performing = false }
    }
    val roverStart = remember(round) { live.telemetry }
    LaunchedEffect(live, round, round?.round, round?.done, ready, foreground, dashArmed) {
        if (round != null && !round.done && ready && foreground && game == Game.DASH && dashArmed) {
            try {
                while (true) {
                    if (live.detection.fresh && 6 in live.detection.markers) {
                        update { round.robotFinished() }
                        break
                    }
                    live.drive(1, 0)
                    delay(85)
                }
            } finally { live.stop() }
        }
    }
    LaunchedEffect(live.telemetry, round) {
        if (round != null && roverStart != null && ready && game == Game.ROVER) {
            live.telemetry?.let { state ->
                if (round.roverDistance(kotlin.math.hypot(state.x - roverStart.x, state.y - roverStart.y))) update {}
            }
        }
    }
    LaunchedEffect(round, revision, ready) {
        if (round == null || !ready) return@LaunchedEffect
        val colors = listOf(0x24ff99, 0xffae38, 0xff5467)
        repeat(cubes) { cube ->
            val light = when {
                round.done -> 0
                game == Game.LOCK -> colors[round.colors[cube]]
                game == Game.BEAT -> if (round.watch && cube == round.pattern[round.age]) colors[cube] else 0
                game == Game.BLUFF || game == Game.ROVER -> if (round.go) colors[0] else colors[2]
                game == Game.SIGNAL && round.cubes == 1 && round.age % 2 == 1 -> colors[2]
                game in setOf(Game.SIGNAL, Game.TEAM, Game.DASH) -> if (cube == round.target) colors[cube] else 0
                else -> 0
            }
            live.lightCube(cube, light)
        }
        if (game == Game.BLUFF && !round.done) {
            live.express(if (round.go) Mood.EXCITED else Mood.SLEEPY)
        } else if (round.done || round.feedback.isNotBlank()) {
            live.express(if (round.score > 0) Mood.HAPPY else Mood.SAD)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)) {
        TextButton(onClick = back) { Text("‹ Arcade") }
        Title(game.title)
        Text(game.instruction)
        if (round == null) {
            if (game == Game.DASH) Text("Place Cozmo on a clear floor lane with marker 6 at the finish. Tap Start heat when his lane is ready.", color = Amber)
            if (blocker != null) Text(blocker, color = Amber)
            Text("Difficulty")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Easy", "Normal", "Hard").forEachIndexed { index, label ->
                    FilterChip(level == index, { level = index }, { Text(label) })
                }
            }
            if (oneCube) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3).forEach { count ->
                    FilterChip(cubes == count, { cubes = count }, { Text(if (count == 1) "1 cube" else "3 cubes") })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = ready, onClick = { start(false) }) { Text("Play") }
                OutlinedButton(enabled = ready, onClick = { start(true) }) { Text("Practice") }
            }
            if (best > 0) Text("Personal best $best")
        } else {
            if (blocker != null) Text(blocker, color = Amber)
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                val progress = remember(round, revision) { "${round.score} pts   •   ${round.remaining}s" }
                Text(progress + if (round.practice) "   •   Practice" else "",
                    color = Mint, fontWeight = FontWeight.Bold)
                if (round.done) {
                    Title("Round complete")
                    Text("Score ${round.score}   •   Best $best")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { start(round.practice) }) { Text("Replay") }
                        OutlinedButton(onClick = { model = null }) { Text("Setup") }
                    }
                } else {
                    val cue = when (game) {
                        Game.BLUFF -> if (round.go) "GO" else if (round.age % 2 == 0) "Wait…" else "Ready?"
                        Game.BEAT -> if (round.watch) "Watch cube ${round.pattern[round.age] + 1}"
                            else "Your turn • ${round.sequence.size} / ${round.pattern.size}"
                        Game.LOCK -> "Target: " + round.goal.joinToString(" · ") { Shapes[it] }
                        Game.TEAM -> "Player ${round.round % 2 + 1} • cube ${round.target + 1}"
                        Game.DASH -> "Cube ${round.target + 1} • Cozmo at ${round.age} / ${5 - level}"
                        Game.TOWER -> "Bottom to top: " + round.tower.joinToString(" → ") { "${it + 1}" }
                        Game.ROVER -> if (round.go) "GREEN • Drive" else "RED • Stop"
                        Game.CARGO -> if (round.carrying) "Deliver to bay ${round.bay}" else "Pick up at space 0"
                        Game.PIT -> "Park in bay ${round.bay}"
                        Game.SCOUT -> "Find marker ${round.bay}"
                        Game.DIRECTOR -> if (round.age < 5) round.routine.joinToString(" → ") { it.label } else "Recreate the routine"
                        Game.SIGNAL -> if (round.cubes == 1 && round.age % 2 == 1) "Decoy • Wait" else "Tap cube ${round.target + 1}"
                    }
                    Text(cue, color = if (round.go) Amber else Coral, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    if (game == Game.DASH) {
                        Button(enabled = ready && foreground, onClick = {
                            dashArmed = !dashArmed
                            if (!dashArmed) live.stop()
                        }) { Text(if (dashArmed) "Stop Cozmo" else "Start heat") }
                    }
                    if (motion) {
                        CameraPanel(live)
                        DrivePad(live, ready && foreground && !performing && (game != Game.ROVER || round.go))
                        if (game != Game.ROVER) Button(
                            enabled = foreground && ready && !performing && live.detection.fresh,
                            onClick = {
                                val markers = live.detection.markers
                                if (game == Game.SCOUT || !round.courseMarkerVisible(markers)) {
                                    update { round.physicalMarker(markers) }
                                } else {
                                    val height = if (round.carrying) 32f else 56f
                                    performing = true
                                    live.stop()
                                    scope.launch {
                                        try {
                                            delay(180)
                                            if (!canAct || live.telemetry?.blocked != false) return@launch
                                            live.setLift(height)
                                            val reached = kotlinx.coroutines.withTimeoutOrNull(1800) {
                                                while (canAct && live.telemetry?.blocked == false) {
                                                    val actual = live.telemetry?.liftHeight
                                                    if (actual != null && kotlin.math.abs(actual - height) < 4f) {
                                                        return@withTimeoutOrNull true
                                                    }
                                                    delay(40)
                                                }
                                                false
                                            } == true
                                            if (canAct) update { round.physicalMarker(markers, reached) }
                                        } finally { performing = false }
                                    }
                                }
                            }
                        ) {
                            Text(when (game) {
                                Game.SCOUT -> "Scan marker"
                                Game.PIT -> "Lift cube"
                                else -> if (round.carrying) "Unload cargo" else "Load cargo"
                            })
                        }
                    } else if (game == Game.DIRECTOR) {
                        Text("Arrange the moves and play them on Cozmo.")
                        GestureChooser(steps)
                        Button(enabled = ready && steps.isNotEmpty() && !performing, onClick = {
                            val routine = steps.toList()
                            performing = true
                            scope.launch {
                                try {
                                    for (step in routine) {
                                        if (!canAct || live.telemetry?.blocked != false) return@launch
                                        if (step != Gesture.BEEP || !muted) live.perform(step)
                                        delay(400)
                                    }
                                    if (canAct) update { round.submit(routine); steps.clear() }
                                } finally { performing = false }
                            }
                        }) { Text("Play routine") }
                    } else {
                        if (game == Game.BLUFF) Eyes(Modifier.fillMaxWidth().height(108.dp), if (round.go) "Excited" else "Sleepy", reduced)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(round.cubes) { cube ->
                                val lit = when (game) {
                                    Game.BEAT -> round.watch && cube == round.pattern[round.age]
                                    Game.BLUFF -> round.go
                                    Game.LOCK, Game.TOWER -> true
                                    else -> cube == round.target && !(game == Game.SIGNAL && round.cubes == 1 && round.age % 2 == 1)
                                }
                                val colorIndex = if (game == Game.LOCK) round.colors[cube] else cube
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (lit) CubeColors[colorIndex] else Panel,
                                    contentColor = if (lit) Ink else Paper
                                ) {
                                    Text(if (game == Game.LOCK) Shapes[colorIndex] else "Cube ${cube + 1}",
                                        Modifier.padding(12.dp))
                                }
                            }
                        }
                        if (game == Game.TOWER) {
                            CameraPanel(live)
                            OutlinedButton(onClick = { live.setHead(0.35f) }) { Text("Look up") }
                            Button(enabled = ready, onClick = {
                                update {
                                    round.inspectTower(live.detection.takeIf { it.fresh }?.tower.orEmpty())
                                }
                            }) { Text("Inspect stack") }
                        }
                    }
                    Text(round.feedback, color = Mint)
                }
            }
        }
    }
}

@Composable
private fun GestureChooser(steps: MutableList<Gesture>) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (gesture in Gesture.entries) {
            OutlinedButton(enabled = steps.size < 12, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(4.dp), onClick = { steps.add(gesture) }) { Text(gesture.label) }
        }
    }
    Text(steps.joinToString(" → ") { it.label }.ifEmpty { "Add a move to your routine." })
    if (steps.isNotEmpty()) TextButton(onClick = { steps.removeAt(steps.lastIndex) }) { Text("Undo move") }
}

@Composable
private fun Companion(
    live: LiveRobot, local: LocalCompanion, muted: Boolean,
    foreground: Boolean, volume: Int, onVolume: (Int) -> Unit
) {
    val context = LocalContext.current
    val speech = remember { OfflineSpeech(context) }
    val scope = rememberCoroutineScope()
    var prepared by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var modelStatus by remember { mutableStateOf(if (local.installed) "Model imported" else "Scripted replies") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            loading = true
            prepared = false
            try {
                local.importModel(uri)
                modelStatus = "Model imported"
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { modelStatus = "Could not import that model" }
            finally { loading = false }
        }
    }
    DisposableEffect(speech) { onDispose { speech.close(); live.stop() } }
    var expression by remember { mutableStateOf(Mood.HAPPY) }
    var soundboard by remember { mutableStateOf(false) }
    val prefs = LocalContext.current.getSharedPreferences("workshop", 0)
    val steps = remember { mutableStateListOf<Gesture>().apply {
        prefs.getString("routine", "").orEmpty().split(",").mapNotNull { name ->
            Gesture.entries.firstOrNull { it.name == name }
        }.forEach { add(it) }
    } }
    var message by remember { mutableStateOf("") }
    var response by remember { mutableStateOf(CompanionReply("Hello, human!", "Happy")) }
    var playing by remember { mutableStateOf(false) }
    var freeplay by remember { mutableStateOf(false) }
    val noticed = live.detection.takeIf { it.fresh }?.familiar?.firstOrNull()
    val lifted = live.telemetry?.pickedUp
    val charging = live.telemetry?.charging
    LaunchedEffect(freeplay, noticed, lifted, charging, foreground) {
        if (!freeplay || !foreground) return@LaunchedEffect
        val reaction = when {
            lifted == true -> Mood.SURPRISED to "Whoa! Up we go."
            charging == true -> Mood.SLEEPY to "Time to recharge."
            noticed != null -> Mood.HAPPY to "Hi, $noticed!"
            else -> Mood.CURIOUS to "Want to play a game?"
        }
        expression = reaction.first
        response = CompanionReply(reaction.second, reaction.first.label)
        live.express(expression)
        if (!muted && noticed == null) {
            live.playCue(when {
                lifted == true -> SoundCue.PICKED_UP
                charging == true -> SoundCue.CHARGING
                else -> SoundCue.THINKING
            })
        }
        if (!muted && noticed != null && lifted != true && charging != true) {
            val words = speech.synthesize(reaction.second, expression)
            if (words.isEmpty()) live.speakChirp(expression) else live.speakSamples(words)
        }
    }
    LaunchedEffect(playing, foreground) {
        if (!foreground) { playing = false; return@LaunchedEffect }
        if (!playing) return@LaunchedEffect
        try {
            for (step in steps.toList()) {
                if (step != Gesture.BEEP || !muted) live.perform(step)
                response = CompanionReply(step.label, expression.label)
                delay(500)
            }
        } finally { playing = false }
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Title("Companion")
        MoodFace(expression, Modifier.fillMaxWidth().height(140.dp))
        if (live.connected) RobotVolume(volume, onVolume)
        Column {
            Mood.entries.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { item ->
                        FilterChip(expression == item, {
                            expression = item
                            live.express(item)
                            if (!muted) live.speakChirp(item)
                        }, { Text(item.label) })
                    }
                }
            }
        }
        Column {
            OutlinedButton(onClick = { soundboard = !soundboard }) {
                Text(if (soundboard) "Close soundboard" else "Soundboard")
            }
            if (soundboard) SoundCue.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { cue ->
                        OutlinedButton(enabled = !muted && live.connected, onClick = {
                            expression = cue.mood
                            live.express(cue.mood)
                            live.playCue(cue)
                        }) { Text(cue.title) }
                    }
                }
            }
            val state = live.telemetry
            Text(when {
                state?.pickedUp == true -> "Picked up"
                state?.charging == true -> "Charging"
                live.detection.fresh && live.detection.familiar.isNotEmpty() -> "Seen: " + live.detection.familiar.joinToString()
                live.detection.fresh && live.detection.faces > 0 -> "Face detected"
                else -> live.status
            })
        }
        Text(response.text, color = Mint, fontSize = 22.sp)
        OutlinedTextField(message, { message = it.take(160) }, label = { Text("Say something to Cozmo") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = message.isNotBlank() && !asking, onClick = {
            val prompt = message
            val detected = live.detection.takeIf { it.fresh }
            val scene = if (detected == null) "Camera observations unavailable"
                else "${detected.faces} visible faces, course markers ${detected.markers.sorted()}, scene labels ${live.sceneLabels}"
            message = ""
            asking = true
            scope.launch {
                try {
                    val fallback = ScriptedResponder.reply(prompt, if (live.telemetry?.charging == true) "Charging" else "Ready")
                    val generated = if (prepared) local.reply(prompt, expression, scene) else null
                    response = generated?.let { CompanionReply(it, expression.label) } ?: fallback
                    if (!muted) {
                        val frames = speech.synthesize(response.text, expression)
                        if (frames.isEmpty()) live.speakChirp(expression) else live.speakSamples(frames)
                    }
                } finally { asking = false }
            }
        }) { Text(if (asking) "Thinking…" else "Say it") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = message.isNotBlank() && !muted && !asking, onClick = {
                val words = message
                message = ""
                asking = true
                scope.launch {
                    try {
                        val frames = speech.synthesize(words, expression)
                        if (frames.isEmpty()) live.speakChirp(expression) else live.speakSamples(frames)
                    } finally { asking = false }
                }
            }) { Text("Repeat my words") }
            FilterChip(freeplay, { freeplay = !freeplay }, { Text("Freeplay") })
        }
        Text(modelStatus, color = Mint)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !asking && !loading, onClick = { picker.launch(arrayOf("*/*")) }) {
                Text("Import local model")
            }
            if (local.installed && !prepared) OutlinedButton(enabled = !loading, onClick = {
                scope.launch {
                    loading = true
                    modelStatus = "Loading model…"
                    try {
                        local.prepare()
                        prepared = true
                        modelStatus = "On-device replies"
                    } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                    catch (_: Exception) { modelStatus = "Model unavailable · scripted replies" }
                    catch (_: LinkageError) { modelStatus = "AI runtime unavailable · scripted replies" }
                    finally { loading = false }
                }
            }) { Text("Use model") }
        }
        FaceProfiles(live)
        CareStation(live, muted)
        RobotLab(live, foreground, muted)
        Title("Trick editor")
        GestureChooser(steps)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = steps.isNotEmpty() || playing, onClick = { playing = !playing }) {
                Text(if (playing) "Stop routine" else "Play routine")
            }
            OutlinedButton(onClick = {
                prefs.edit().putString("routine", steps.joinToString(",") { it.name }).apply()
                response = CompanionReply("Routine saved.", "Happy")
            }) { Text("Save") }
        }
    }
}

@Composable
private fun RobotVolume(volume: Int, onChange: (Int) -> Unit) {
    var selected by remember(volume) { mutableFloatStateOf(volume.toFloat()) }
    Column {
        Text("Robot speaker ${selected.toInt()}%")
        Slider(value = selected, onValueChange = { selected = it }, valueRange = 0f..100f,
            onValueChangeFinished = { onChange(selected.toInt()) })
    }
}
