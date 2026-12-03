package workshop.cozmo.arcade

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
    private var foreground by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Mint, onPrimary = Ink, background = Ink,
                surface = Panel, onBackground = Paper, onSurface = Paper, secondary = Amber, secondaryContainer = Mint, onSecondaryContainer = Ink)) {
                Workshop(robot, foreground)
            }
        }
    }
    override fun onResume() { super.onResume(); foreground = true }
    override fun onPause() { foreground = false; robot.stop(); super.onPause() }
}

@Composable
private fun Workshop(robot: SimulatedRobot, foreground: Boolean) {
    val preferences = LocalContext.current.getSharedPreferences("workshop", 0)
    var page by remember { mutableStateOf("Arcade") }
    var game by remember { mutableStateOf<Game?>(null) }
    var muted by remember { mutableStateOf(preferences.getBoolean("muted", false)) }
    var reduced by remember { mutableStateOf(preferences.getBoolean("reduced", false)) }
    BackHandler(game != null || page != "Arcade") {
        if (game != null) game = null else page = "Arcade"
    }
    Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("COZMO WORKSHOP", fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                TextButton(onClick = { game = null; page = "Demo" }) { Text("Demo Mode") }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                key(game, page) {
                    val selected = game
                    when {
                        selected != null -> GameScreen(selected, muted, foreground, { game = null })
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
                        page == "Explorer" -> Explorer(robot, foreground)
                        page == "Companion" -> Companion(robot, muted, reduced, foreground)
                        else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Title("Demo Mode")
                            Text("The phone is playing with a simulated Cozmo. The camera view is an illustrated course.")
                            Text(robot.capabilities.joinToString(" • "), color = Mint)
                            ConnectionCheck()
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
                        onClick = { robot.stop(); game = null; page = tab },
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
private fun GameScreen(game: Game, muted: Boolean, foreground: Boolean, back: () -> Unit) {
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
    LaunchedEffect(round, foreground) {
        if (round == null || !foreground) return@LaunchedEffect
        while (!round.done) {
            delay(1000)
            update { round.tick() }
            if ((round.watch || game == Game.BLUFF && round.go) && !muted) playTone()
        }

    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)) {
        TextButton(onClick = back) { Text("‹ Arcade") }
        Title(game.title)
        Text(game.instruction)
        if (round == null) {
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
                Button(onClick = { start(false) }) { Text("Play") }
                OutlinedButton(onClick = { start(true) }) { Text("Practice") }
            }
            if (best > 0) Text("Personal best $best")
        } else {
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
                    if (motion) {
                        Course(round.position, round.heading, if (game == Game.ROVER) 4 + level * 2 else round.bay)
                        DirectionButtons { forward, turn -> update { round.move(forward, turn) } }
                        if (game != Game.ROVER) Button(onClick = { update { round.interact() } }) {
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
                                        director.perform(step)
                                        if (step == Gesture.BEEP && !muted) playTone()
                                        delay(400)
                                    }
                                    update { round.submit(routine); steps.clear() }
                                } finally { performing = false }
                            }
                        }) { Text("Play routine") }
                    } else {
                        if (game == Game.BLUFF) Eyes(Modifier.fillMaxWidth().height(108.dp), if (round.go) "Excited" else "Sleepy")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(round.cubes) { cube ->
                                val lit = when (game) {
                                    Game.BEAT -> round.watch && cube == round.pattern[round.age]
                                    Game.BLUFF -> round.go
                                    Game.LOCK, Game.TOWER -> true
                                    else -> cube == round.target && !(game == Game.SIGNAL && round.cubes == 1 && round.age % 2 == 1)
                                }
                                val colorIndex = if (game == Game.LOCK) round.colors[cube] else cube
                                FilledTonalButton(modifier = Modifier.weight(1f), onClick = {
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
                            Text("Stack: " + round.stack.joinToString(" → ") { "${it + 1}" })
                            Button(onClick = { update { round.interact() } }) { Text("Inspect stack") }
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
private fun Explorer(robot: SimulatedRobot, foreground: Boolean) {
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
private fun Companion(robot: SimulatedRobot, muted: Boolean, reduced: Boolean, foreground: Boolean) {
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
    LaunchedEffect(playing, foreground) {
        if (!foreground) { playing = false; return@LaunchedEffect }
        if (!playing) return@LaunchedEffect
        try {
            for (step in steps.toList()) {
                robot.perform(step)
                response = CompanionReply(step.label, robot.expression)
                if (step == Gesture.BEEP && !muted) playTone()
                delay(500)
            }
        } finally { playing = false }
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Title("Companion")
        Eyes(Modifier.fillMaxWidth().height(140.dp), response.expression, reduced)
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
        Button(enabled = message.isNotBlank(), onClick = {
            response = ScriptedResponder.reply(message, mood)
            message = ""
        }) { Text("Say it") }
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

private fun playTone(cube: Int = 0) {
    val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 35) }.getOrNull() ?: return
    tone.startTone(listOf(ToneGenerator.TONE_DTMF_1, ToneGenerator.TONE_DTMF_4, ToneGenerator.TONE_DTMF_7)[cube], 125)
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, 150)
}
