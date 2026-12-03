package workshop.cozmo.arcade

import android.media.AudioManager
import android.net.ConnectivityManager
import android.content.Intent
import android.provider.Settings
import android.media.ToneGenerator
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
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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

interface RobotSession {
    val capabilities: Set<String>
    fun drive(forward: Int, turn: Int)
    fun stop()
    fun perform(gesture: Gesture)
}

class SimulatedRobot : RobotSession {
    override val capabilities = setOf("Cubes", "Driving", "Camera scene", "Head", "Lift", "Face", "Sound")
    var position by mutableIntStateOf(0)
        private set
    var heading by mutableIntStateOf(0)
        private set
    var head by mutableIntStateOf(0)
        private set
    var lift by mutableStateOf(false)
        private set
    var expression by mutableStateOf("Happy")
        private set
    override fun drive(forward: Int, turn: Int) {
        position = (position + forward).coerceIn(0, 10)
        heading = (heading + turn).coerceIn(-2, 2)
    }
    override fun stop() = Unit
    override fun perform(gesture: Gesture) {
        when (gesture) {
            Gesture.NOD -> head = if (head == 0) 1 else 0
            Gesture.LIFT -> lift = !lift
            Gesture.SMILE -> expression = if (expression == "Happy") "Excited" else "Happy"
            Gesture.BEEP -> expression = "Curious"
        }
    }
}

class MainActivity : ComponentActivity() {
    private val robot = SimulatedRobot()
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
                Workshop(robot, live, localCompanion, foreground)
            }
        }
    }
    override fun onResume() { super.onResume(); foreground = true }
    override fun onPause() { foreground = false; robot.stop(); live.disconnect(); super.onPause() }
    override fun onDestroy() { live.close(); cleanup.launch { localCompanion.close() }; super.onDestroy() }
}

@Composable
private fun Workshop(robot: SimulatedRobot, live: LiveRobot, localCompanion: LocalCompanion, foreground: Boolean) {
    val preferences = LocalContext.current.getSharedPreferences("workshop", 0)
    var page by remember { mutableStateOf("Connect") }
    var demo by remember { mutableStateOf(false) }
    val session: RobotSession = if (demo) robot else live
    val physical = if (demo) null else live
    val context = LocalContext.current
    var game by remember { mutableStateOf<Game?>(null) }
    var muted by remember { mutableStateOf(preferences.getBoolean("muted", false)) }
    var reduced by remember { mutableStateOf(preferences.getBoolean("reduced", false)) }
    var volume by remember { mutableIntStateOf(preferences.getInt("robot-volume", 85)) }
    LaunchedEffect(live.connected) {
        if (live.connected) live.setSpeakerVolume(volume)
    }
    BackHandler(game != null || page !in setOf("Arcade", "Connect")) {
        if (game != null) game = null else page = "Arcade"
    }
    Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("COZMO WORKSHOP", fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                TextButton(onClick = { session.stop(); game = null; page = "Connect" }) {
                    Text(if (demo) "Demo Mode" else if (live.connected) "Cozmo connected" else "Connect Cozmo")
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                key(game, page) {
                    val selected = game
                    when {
                        selected != null -> GameScreen(selected, muted, reduced, foreground, physical, { session.stop(); game = null })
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
                        page == "Explorer" -> Explorer(robot, physical, foreground)
                        page == "Companion" -> Companion(robot, physical, localCompanion, muted, foreground, volume) { level ->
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
                                    if (live.connected) live.disconnect() else { demo = false; live.connect() }
                                }) { Text(if (live.connected) "Disconnect" else "Connect") }
                            }
                            if (live.connected) {
                                Text("${live.cubeIds.size} connected · ${live.discoveredCubes} found · ${live.rememberedCubes} remembered")
                                OutlinedButton(onClick = live::discoverCubes) { Text("Find cubes") }
                                RobotVolume(volume) { level ->
                                    volume = level
                                    preferences.edit().putInt("robot-volume", level).apply()
                                    live.setSpeakerVolume(level)
                                }
                                Button(onClick = { demo = false; page = "Arcade" }) { Text("Open arcade") }
                            }
                            OutlinedButton(onClick = {
                                live.disconnect()
                                demo = true
                                page = "Arcade"
                            }) { Text("Try Demo Mode") }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Mute sounds", Modifier.weight(1f))
                                Switch(muted, { muted = it; preferences.edit().putBoolean("muted", it).apply() })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Reduce motion", Modifier.weight(1f))
                                Switch(reduced, { reduced = it; preferences.edit().putBoolean("reduced", it).apply() })
                            }
                            OutlinedButton(onClick = { page = "Arcade" }) { Text("Back to arcade") }
                        }
                    }
                }
            }
            NavigationBar(containerColor = Ink) {
                listOf("Arcade" to "▦", "Explorer" to "⌖", "Companion" to "◡").forEach { (tab, icon) ->
                    NavigationBarItem(selected = game == null && tab == page,
                        onClick = { session.stop(); game = null; page = if (demo || live.connected) tab else "Connect" },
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
private fun GameScreen(game: Game, muted: Boolean, reduced: Boolean, foreground: Boolean, live: LiveRobot?, back: () -> Unit) {
    val preferences = LocalContext.current.getSharedPreferences("workshop", 0)
    var level by remember { mutableIntStateOf(1) }
    var cubes by remember { mutableIntStateOf(3) }
    var model by remember { mutableStateOf<Round?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(preferences.getInt("best-${game.name}", 0)) }
    val steps = remember { mutableStateListOf<Gesture>() }
    val director = remember { SimulatedRobot() }
    val scope = rememberCoroutineScope()
    var performing by remember { mutableStateOf(false) }
    val round = model
    val oneCube = game in setOf(Game.SIGNAL, Game.BEAT, Game.BLUFF)
    val motion = game in setOf(Game.SCOUT, Game.PIT, Game.CARGO, Game.ROVER)
    val cubePlay = game !in setOf(Game.SCOUT, Game.PIT, Game.ROVER, Game.DIRECTOR)
    val ready = live == null || live.telemetry != null && (!cubePlay || live.cubeIds.size >= cubes)
    DisposableEffect(live) { onDispose { live?.stop() } }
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
            update { if (live != null && game == Game.DASH && !isHeatActive) round.tickBetweenHeats() else round.tick() }
            if ((round.watch || game == Game.BLUFF && round.go) && !muted) playTone()
        }

    }
    LaunchedEffect(live?.tap) {
        live?.tap?.first?.let { cube -> if (round != null && ready && (game != Game.DASH || dashArmed)) update { round.tap(cube) } }
    }
    LaunchedEffect(live, round, round?.round, round?.done) {
        if (live != null && round != null && !muted && round.feedback.isNotBlank()) {
            val positive = round.feedback in setOf("Clean hit!", "On beat!", "Lock opened!", "You got him!",
                "Marker found!", "Clean lift!", "Bay reached!", "Delivery complete!", "Tower verified!",
                "Course cleared!", "Course checkpoint!", "Great performance!")
            live.playCue(if (round.done && round.score == 0) SoundCue.MISS else if (positive) SoundCue.WIN else SoundCue.MISS)
        }
    }
    val roverStart = remember(round) { live?.telemetry }
    LaunchedEffect(live, round, round?.round, round?.done, ready, foreground, dashArmed) {
        if (live != null && round != null && !round.done && ready && foreground && game == Game.DASH && dashArmed) {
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
    LaunchedEffect(live?.telemetry, round) {
        if (round != null && roverStart != null && ready && game == Game.ROVER) {
            live?.telemetry?.let { state ->
                if (round.roverDistance(kotlin.math.hypot(state.x - roverStart.x, state.y - roverStart.y))) revision++
            }
        }
    }
    LaunchedEffect(round, revision, ready) {
        if (live == null || round == null || !ready) return@LaunchedEffect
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
            if (live != null && game == Game.DASH) Text("Place Cozmo on a clear floor lane with marker 6 at the finish. Tap Start heat when his lane is ready.", color = Amber)
            if (!ready) Text(if (cubePlay) "Connect Cozmo and $cubes cubes to start." else "Waiting for robot telemetry.", color = Amber)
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
            if (!ready) Text("Round paused · waiting for Cozmo or cubes", color = Amber)
            key(revision) {
                Text("${round.score} pts   •   ${round.remaining}s" + if (round.practice) "   •   Practice" else "",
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
                    if (live != null && game == Game.DASH) {
                        Button(enabled = ready && foreground, onClick = {
                            dashArmed = !dashArmed
                            if (!dashArmed) live.stop()
                        }) { Text(if (dashArmed) "Stop Cozmo" else "Start heat") }
                    }
                    if (motion) {
                        if (live == null) {
                            Course(round.position, round.heading, if (game == Game.ROVER) 4 + level * 2 else round.bay)
                            DirectionButtons { forward, turn -> update { round.move(forward, turn) } }
                        } else {
                            CameraPanel(live)
                            DrivePad(live, ready && foreground && (game != Game.ROVER || round.go))
                        }
                        if (game != Game.ROVER) Button(enabled = ready && (live == null || live.detection.fresh), onClick = {
                            update {
                                if (live == null) round.interact()
                                else {
                                    val markers = live.detection.markers
                                    if (round.physicalMarker(markers)) {
                                        if (game == Game.PIT || game == Game.CARGO && round.carrying) live.setLift(56f)
                                        if (game == Game.CARGO && !round.carrying) live.setLift(32f)
                                    }
                                }
                            }
                        }) {
                            Text(when (game) {
                                Game.SCOUT -> "Scan marker"
                                Game.PIT -> "Lift cube"
                                else -> if (round.carrying) "Unload cargo" else "Load cargo"
                            })
                        }
                    } else if (game == Game.DIRECTOR) {
                        Eyes(Modifier.fillMaxWidth().height(100.dp), director.expression)
                        GestureChooser(steps)
                        Button(enabled = steps.isNotEmpty() && !performing, onClick = {
                            val routine = steps.toList()
                            performing = true
                            scope.launch {
                                try {
                                    for (step in routine) {
                                        if (live == null) director.perform(step)
                                        else if (step != Gesture.BEEP || !muted) live.perform(step)
                                        if (step == Gesture.BEEP && !muted && live == null) playTone()
                                        delay(400)
                                    }
                                    update { round.submit(routine); steps.clear() }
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
                                FilledTonalButton(enabled = ready && live == null, modifier = Modifier.weight(1f), onClick = {
                                    update {
                                        round.tap(cube)
                                        if (!muted && game == Game.BEAT && !round.watch) playTone(cube)
                                    }
                                }, colors = ButtonDefaults.filledTonalButtonColors(containerColor = if (lit) CubeColors[colorIndex] else Panel,
                                    contentColor = if (lit) Ink else Paper)) {
                                    Text(if (game == Game.LOCK) Shapes[colorIndex] else "Cube ${cube + 1}")
                                }
                            }
                        }
                        if (game == Game.TOWER) {
                            if (live == null) Text("Stack: " + round.stack.joinToString(" → ") { "${it + 1}" })
                            else {
                                CameraPanel(live)
                                OutlinedButton(onClick = { live.setHead(0.35f) }) { Text("Look up") }
                            }
                            Button(enabled = ready, onClick = {
                                update {
                                    if (live == null) round.interact()
                                    else round.inspectTower(live.detection.takeIf { it.fresh }?.tower.orEmpty())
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
private fun DirectionButtons(move: (Int, Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Triple("Left", 0, -1), Triple("Up", 1, 0), Triple("Down", -1, 0), Triple("Right", 0, 1))
            .forEach { (label, forward, turn) ->
                OutlinedButton(modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp),
                    onClick = { move(forward, turn) }) { Text(label) }
            }
    }
}

@Composable
private fun Course(position: Int, heading: Int, target: Int) {
    Surface(color = Panel, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Canvas(Modifier.fillMaxWidth().height(105.dp)) {
                val centerLine = size.height * .58f
                drawLine(Mint.copy(alpha = .45f), Offset(size.width * .05f, centerLine),
                    Offset(size.width * .95f, centerLine), 2.dp.toPx())
                for (space in 0..10) {
                    val x = size.width * (.05f + space * .09f)
                    drawCircle(if (space == target) Amber else Paper.copy(alpha = .45f),
                        if (space == target) 7.dp.toPx() else 3.dp.toPx(), Offset(x, centerLine))
                }
                val x = size.width * (.05f + position * .09f)
                drawCircle(Mint, 10.dp.toPx(), Offset(x, centerLine - 21.dp.toPx()))
                drawLine(Mint, Offset(x, centerLine - 21.dp.toPx()),
                    Offset(x + heading * 8.dp.toPx(), centerLine - 39.dp.toPx()), 3.dp.toPx())
            }
            Text("Space $position  •  " + if (heading == 0) "Centered" else "Heading $heading")
        }
    }
}

@Composable
private fun Explorer(robot: SimulatedRobot, live: LiveRobot?, foreground: Boolean) {
    if (live != null) {
        LiveExplorer(live, foreground)
        return
    }
    var held by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var speed by remember { mutableIntStateOf(1) }
    LaunchedEffect(held, foreground, speed) {
        val direction = held
        if (!foreground || direction == null) {
            robot.stop()
            if (!foreground) held = null
            return@LaunchedEffect
        }
        try {
            while (true) {
                robot.drive(direction.first, direction.second)
                delay(if (speed == 1) 400 else 220)
            }
        } finally { robot.stop() }
    }
    DisposableEffect(Unit) { onDispose { robot.stop() } }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("Explorer")
        Text("Simulated camera • Hold a direction to drive")
        Course(robot.position, robot.heading, 8)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf(Triple("Left", 0, -1), Triple("Forward", 1, 0), Triple("Back", -1, 0), Triple("Right", 0, 1))
                .forEach { (label, forward, turn) ->
                    Surface(color = Panel, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)
                        .semantics {
                            role = Role.Button
                            onClick(label) {
                                if (foreground) robot.drive(forward, turn)
                                true
                            }
                        }
                        .pointerInput(forward, turn) {
                            detectTapGestures(onPress = {
                                held = forward to turn
                                try { tryAwaitRelease() } finally { held = null; robot.stop() }
                            })
                        }) {
                        Box(Modifier.height(52.dp), contentAlignment = Alignment.Center) { Text(label, fontSize = 13.sp) }
                    }
                }
        }
        Button(onClick = { held = null; robot.stop() }, colors = ButtonDefaults.buttonColors(containerColor = Coral),
            modifier = Modifier.fillMaxWidth()) { Text("Stop") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(speed == 1, { speed = 1 }, { Text("Slow") })
            FilterChip(speed == 2, { speed = 2 }, { Text("Fast") })
            FilterChip(robot.head == 1, { robot.perform(Gesture.NOD) }, { Text("Head") })
            FilterChip(robot.lift, { robot.perform(Gesture.LIFT) }, { Text("Lift") })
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
    robot: SimulatedRobot, live: LiveRobot?, local: LocalCompanion, muted: Boolean,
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
    DisposableEffect(speech) { onDispose { speech.close(); live?.stop() } }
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
    var mood by remember { mutableStateOf("Ready") }
    var playing by remember { mutableStateOf(false) }
    var freeplay by remember { mutableStateOf(false) }
    val noticed = live?.detection?.familiar?.firstOrNull()
    val lifted = live?.telemetry?.pickedUp
    val charging = live?.telemetry?.charging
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
        live?.express(expression)
        if (!muted && noticed == null) {
            live?.playCue(when {
                lifted == true -> SoundCue.PICKED_UP
                charging == true -> SoundCue.CHARGING
                else -> SoundCue.THINKING
            })
        }
        if (!muted && noticed != null && lifted != true && charging != true) {
            val words = speech.synthesize(reaction.second, expression)
            if (words.isEmpty()) live?.speakChirp(expression) else live?.speakSamples(words)
        }
    }
    LaunchedEffect(playing, foreground) {
        if (!foreground) { playing = false; return@LaunchedEffect }
        if (!playing) return@LaunchedEffect
        try {
            for (step in steps.toList()) {
                if (live == null) robot.perform(step) else if (step != Gesture.BEEP || !muted) live.perform(step)
                response = CompanionReply(step.label, expression.label)
                if (step == Gesture.BEEP && !muted && live == null) playTone()
                delay(500)
            }
        } finally { playing = false }
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Title("Companion")
        MoodFace(expression, Modifier.fillMaxWidth().height(140.dp))
        if (live?.connected == true) RobotVolume(volume, onVolume)
        Column {
            Mood.entries.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { item ->
                        FilterChip(expression == item, {
                            expression = item
                            live?.express(item)
                            if (!muted) live?.speakChirp(item)
                        }, { Text(item.label) })
                    }
                }
            }
        }
        if (live != null) {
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
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Ready", "Picked up", "Charging").forEach { event ->
                FilterChip(mood == event, {
                    mood = event
                    response = when (event) {
                        "Picked up" -> CompanionReply("Whoa! Up we go!", "Excited")
                        "Charging" -> ScriptedResponder.reply("", mood)
                        else -> CompanionReply("Back on the table.", "Happy")
                    }
                }, { Text(event) })
            }
        }
        OutlinedTextField(message, { message = it.take(160) }, label = { Text("Say something to Cozmo") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = message.isNotBlank() && !asking, onClick = {
            val prompt = message
            val detected = live?.detection?.takeIf { it.fresh }
            val scene = if (detected == null) "Camera observations unavailable"
                else "${detected.faces} visible faces, course markers ${detected.markers.sorted()}, scene labels ${live.sceneLabels}"
            message = ""
            asking = true
            scope.launch {
                try {
                    val fallback = ScriptedResponder.reply(prompt, if (live?.telemetry?.charging == true) "Charging" else mood)
                    val generated = if (prepared) local.reply(prompt, expression, scene) else null
                    response = generated?.let { CompanionReply(it, expression.label) } ?: fallback
                    if (!muted) {
                        if (live == null) speech.say(response.text, expression)
                        else {
                            val frames = speech.synthesize(response.text, expression)
                            if (frames.isEmpty()) live.speakChirp(expression) else live.speakSamples(frames)
                        }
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
                        if (live == null) speech.say(words, expression)
                        else {
                            val frames = speech.synthesize(words, expression)
                            if (frames.isEmpty()) live.speakChirp(expression) else live.speakSamples(frames)
                        }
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
        if (live != null) {
            FaceProfiles(live)
            CareStation(live, muted)
        }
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

private fun playTone(cube: Int = 0) {
    val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 35) }.getOrNull() ?: return
    tone.startTone(listOf(ToneGenerator.TONE_DTMF_1, ToneGenerator.TONE_DTMF_4, ToneGenerator.TONE_DTMF_7)[cube], 125)
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, 150)
}
