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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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
    private var foreground by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        live = (application as WorkshopApplication).session.robot
        localCompanion = (application as WorkshopApplication).session.companion
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Mint, onPrimary = Ink, background = Ink,
                surface = Panel, surfaceVariant = Color(0xFF293938), onBackground = Paper, onSurface = Paper, onSurfaceVariant = Color(0xFFCBDBD3),
                secondary = Amber, tertiary = Coral, secondaryContainer = Mint, onSecondaryContainer = Ink, outlineVariant=Color(0xFF3D504B))) {
                Workshop(live, localCompanion, foreground)
            }
        }
    }
    override fun onResume() { super.onResume(); foreground = true }
    override fun onPause() { foreground = false; if (!(application as WorkshopApplication).session.autonomous && !(application as WorkshopApplication).session.busy) live.quiesce(); super.onPause() }
}

@Composable
private fun Workshop(live: LiveRobot, localCompanion: LocalCompanion, foreground: Boolean) {
    val preferences = LocalContext.current.getSharedPreferences("workshop", 0)
    val session = (LocalContext.current.applicationContext as WorkshopApplication).session
    var kidsMode by remember { mutableStateOf(preferences.getBoolean("kids-view",true)) }
    var page by remember { mutableStateOf("Home") }
    var returnAfterExplorer by remember { mutableStateOf(false) }
    fun leaveExplorer() {
        if(returnAfterExplorer && session.actionOwner==ControlOwner.MANUAL) session.resume()
        returnAfterExplorer=false
    }
    var pairing by remember { mutableStateOf(false) }
    val ready = live.connected && live.telemetry != null
    val context = LocalContext.current
    var game by remember { mutableStateOf<Game?>(null) }
    var resumeAfterExtra by remember { mutableStateOf(false) }
    var extraToken by remember { mutableLongStateOf(-1L) }
    fun leaveExtraGame() {
        if(session.owns(extraToken,ControlOwner.ACTIVITY)) {
            if(resumeAfterExtra) session.resume() else session.pause("Activity ended")
        }
        game=null
    }
    var muted by remember { mutableStateOf(preferences.getBoolean("muted", false)) }
    var reduced by remember { mutableStateOf(preferences.getBoolean("reduced", false)) }
    var volume by remember { mutableIntStateOf(preferences.getInt("robot-volume", 85)) }
    LaunchedEffect(live.connected) {
        if (live.connected) live.setSpeakerVolume(volume)
    }
    LaunchedEffect(ready) {
        if (ready && pairing) {
            pairing = false
            page = "Home"
        } else if (!ready) {
            game = null
            if(page=="Explorer") page="Home"
        }
    }
    LaunchedEffect(pairing) {
        if(pairing) { delay(8000);if(!live.connected) pairing=false }
    }
    BackHandler(game != null || page !in setOf("Home", "Connect")) {
        if(game!=null) leaveExtraGame() else {
            if(page=="Explorer") leaveExplorer()
            page="Home"
        }
    }
    fun navigate(tab: String) {
        if(game!=null) leaveExtraGame()
        if(tab=="Explorer" && page!="Explorer") { returnAfterExplorer=session.autonomouslyEngaged;session.takeover(ControlOwner.MANUAL) }
        else if(page=="Explorer" && tab!="Explorer") leaveExplorer()
        game=null;page=tab
    }
    fun changeView(kids: Boolean) {
        if(game!=null) leaveExtraGame()
        if(page=="Explorer") leaveExplorer()
        page="Home"
        preferences.edit().putBoolean("kids-view",kids).apply()
        kidsMode=kids
    }
    SideEffect {
        (context as? android.app.Activity)?.let { activity ->
            androidx.core.view.WindowCompat.getInsetsController(activity.window,activity.window.decorView).apply {
                isAppearanceLightStatusBars=kidsMode
                isAppearanceLightNavigationBars=kidsMode
            }
        }
    }
    if(kidsMode) {
        MaterialTheme(colorScheme=KidsColors) { KidsWorkshop(session) { changeView(false) } }
        return
    }
    Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        val wide=maxWidth>=600.dp
        Row(Modifier.fillMaxSize()) {
        if(wide) NavigationRail(containerColor=Ink) {
            Spacer(Modifier.weight(1f))
            listOf("Home","Explorer","Extras").forEach { tab ->
                NavigationRailItem(selected=game==null && (tab==page || tab=="Extras" && page=="Companion"),
                    enabled=tab!="Explorer" || ready,onClick={ navigate(tab) },icon={ NavSymbol(tab,game==null && (tab==page || tab=="Extras" && page=="Companion")) },label={ Text(tab) })
            }
            Spacer(Modifier.weight(1f))
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Advanced",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                TextButton(onClick={ changeView(true) }) { Text("Kids view") }
                IconButton(onClick={
                    if(game!=null) leaveExtraGame()
                    if(page=="Explorer") leaveExplorer()
                    page="Settings"
                }) {
                    Canvas(Modifier.size(24.dp).semantics { contentDescription="Settings" }) {
                        val c=Mint;val w=2.dp.toPx()
                        for(i in 0..2) {
                            val y=size.height*(.2f+i*.3f)
                            drawLine(c,Offset(size.width*.1f,y),Offset(size.width*.9f,y),w)
                            drawCircle(c,3.dp.toPx(),Offset(size.width*(if(i%2==0) .35f else .65f),y))
                        }
                    }
                }
                TextButton(onClick = {
                    if (session.active) {
                        returnAfterExplorer=false
                        session.pause("Disconnecting")
                        context.stopService(Intent(context, RobotSessionService::class.java))
                    }
                    game = null; page = "Connect"
                }) {
                    Text(if (session.active) "Disconnect" else "Connect")
                }
            }
            if (ready) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(session.activity, Modifier.weight(1f), color = Mint)
                Button(onClick = { session.pause("Stopped by user"); game = null; page = "Home" },colors=ButtonDefaults.buttonColors(containerColor=Coral,contentColor=Ink)) { Text("Stop") }
            }
            val dockState = live.telemetry
            if (ready && dockState?.onCharger == true) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = foreground && !dockState.unsafe, onClick = session::departCharger) {
                        Text("Drive off charger")
                    }
                    Button(onClick = { session.pause("Stopped by user"); game = null; page = "Home" },colors=ButtonDefaults.buttonColors(containerColor=Coral,contentColor=Ink)) { Text("Stop") }
                }
                Text("Cozmo is on the charger.", color = Amber)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                key(game, page) {
                    val selected = game
                    when {
                        selected != null -> GameScreen(selected,muted,reduced,foreground,live,::leaveExtraGame)
                        page == "Extras" -> Column(Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(color = Mint, contentColor = Ink, shape = RoundedCornerShape(20.dp)) {
                                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Extra games", fontSize = 40.sp, fontWeight = FontWeight.Black, lineHeight = 42.sp)
                                        Text("Workshop games · original games on Home")
                                    }
                                    Eyes(Modifier.size(108.dp, 72.dp), "Happy", reduced)
                                }
                            }
                            OutlinedButton(onClick = { page = "Companion" }) { Text("Chat and soundboard") }
                            Game.entries.filter { it != Game.DIRECTOR }.forEachIndexed { index, item ->
                                val best = preferences.getInt("best-${item.name}", 0)
                                Surface(onClick = {
                                    resumeAfterExtra=session.autonomouslyEngaged
                                    extraToken=session.takeover(ControlOwner.ACTIVITY)
                                    game=item
                                }, color = Panel, shape = RoundedCornerShape(14.dp)) {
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
                        page == "Home" -> SessionHome(session) { page="Connect" }
                        page == "Settings" -> WorkshopSettings(session,muted,{ value ->
                            muted=value;preferences.edit().putBoolean("muted",value).apply();live.refreshAudioSettings()
                        },reduced,{ value -> reduced=value;preferences.edit().putBoolean("reduced",value).apply() },volume,{ level ->
                            volume=level;preferences.edit().putInt("robot-volume",level).apply();live.setSpeakerVolume(level)
                        },onPersonality={ page="Companion" },onClose={
                            context.stopService(Intent(context,RobotSessionService::class.java))
                            (context as? android.app.Activity)?.finishAndRemoveTask()
                        })
                        page == "Explorer" -> {
                            LaunchedEffect(Unit) { preferences.edit().putBoolean("explorer-used",true).apply() }
                            LiveExplorer(live, foreground)
                        }
                        page == "Companion" -> Companion(live, localCompanion, muted, foreground, volume) { level ->
                            volume = level
                            preferences.edit().putInt("robot-volume", level).apply()
                            live.setSpeakerVolume(level)
                        }
                        else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Title("Let’s wake Cozmo")
                            MoodFace(Mood.SLEEPY,Modifier.fillMaxWidth().height(100.dp))
                            Text("Place Cozmo on his charger and power him on. Close any other Cozmo app, then join the Wi-Fi network shown on his face.")
                            Text(live.status, color = Mint)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }) { Text("Wi-Fi settings") }
                                Button(enabled=!pairing,onClick = {
                                    if (ready) { pairing = false; context.startService(Intent(context, RobotSessionService::class.java).setAction("disconnect")) }
                                    else { pairing = true; context.startForegroundService(Intent(context, RobotSessionService::class.java).setAction("connect")) }
                                }) { Text(if(pairing) "Connecting…" else if (live.connected) "Disconnect" else "Wake Cozmo") }
                            }
                            if(pairing) LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text("Once connected, Freeplay can continue with the screen locked. Stop is always within reach.")
                            TextButton(onClick={ page="Settings" }) { Text("Sound, movement & personality settings") }

                        }
                    }
                }
            }
            if(!wide) NavigationBar(containerColor = Ink) {
                listOf("Home", "Explorer", "Extras").forEach { tab ->
                    NavigationBarItem(selected = game == null && (tab == page || tab == "Extras" && page == "Companion"),
                        enabled = tab!="Explorer" || ready, onClick = {
                            navigate(tab)
                        },
                        icon = { NavSymbol(tab,game==null && (tab==page || tab=="Extras" && page=="Companion")) }, label = { Text(tab) })
                }
            }
        }
    }
    }
    }
}

@Composable
private fun NavSymbol(tab: String,selected: Boolean=false) {
    Canvas(Modifier.size(24.dp)) {
        val color = if(selected) Ink else Mint
        val stroke = 2.dp.toPx()
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color,
            Offset(size.width*x1,size.height*y1),Offset(size.width*x2,size.height*y2),stroke)
        when(tab) {
            "Home" -> { line(.15f,.45f,.5f,.15f);line(.5f,.15f,.85f,.45f);line(.25f,.4f,.25f,.85f);line(.75f,.4f,.75f,.85f);line(.25f,.85f,.75f,.85f) }
            "Explorer" -> { drawCircle(color,size.minDimension*.3f,style=androidx.compose.ui.graphics.drawscope.Stroke(stroke));line(.5f,.05f,.5f,.3f);line(.5f,.7f,.5f,.95f);line(.05f,.5f,.3f,.5f);line(.7f,.5f,.95f,.5f) }
            else -> { for(x in 0..1) for(y in 0..1) drawRect(color,Offset(size.width*(.15f+x*.4f),size.height*(.15f+y*.4f)),Size(size.width*.25f,size.height*.25f)) }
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
    val session=(LocalContext.current.applicationContext as WorkshopApplication).session
    val ownerToken=remember(game,live) { session.actionEpoch }
    val preferences = LocalContext.current.getSharedPreferences("workshop", 0)
    var level by remember { mutableIntStateOf(1) }
    var cubes by remember { mutableIntStateOf(3) }
    var model by remember { mutableStateOf<Round?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(preferences.getInt("best-${game.name}", 0)) }
    val scope = rememberCoroutineScope()
    var performing by remember { mutableStateOf(false) }
    val round = model
    val oneCube = game in setOf(Game.SIGNAL, Game.BEAT, Game.BLUFF)
    val motion = game in setOf(Game.SCOUT, Game.PIT, Game.CARGO, Game.ROVER)
    val cubePlay = game in setOf(Game.SIGNAL, Game.BEAT, Game.LOCK, Game.TEAM, Game.BLUFF, Game.DASH)
    val needsCamera = motion || game in setOf(Game.DASH, Game.TOWER)
    val needsMotion = motion || game == Game.DASH
    val blocker = when {
        !live.connected || live.telemetry == null -> "Waiting for Cozmo telemetry."
        cubePlay && live.cubeIds.size < cubes -> "Connect $cubes cubes · ${live.cubeIds.size} found."
        needsCamera && live.image == null -> "Waiting for Cozmo’s camera."
        needsMotion && live.telemetry?.blocked != false -> "Place Cozmo on a clear floor off the charger."
        else -> null
    }
    val ready = blocker == null
    val canAct by rememberUpdatedState(ready && foreground && session.owns(ownerToken,ControlOwner.ACTIVITY))
    DisposableEffect(live) { onDispose {
        if(session.owns(ownerToken,ControlOwner.ACTIVITY)) {
            live.stop()
            if(cubePlay) live.cubeIds.indices.forEach { live.lightCube(it,0) }
        }
    } }
    fun start(practice: Boolean) {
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
            } finally { if(session.owns(ownerToken,ControlOwner.ACTIVITY)) live.stop() }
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
        TextButton(onClick = back) { Text("Back to Extras") }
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
private fun Companion(
    live: LiveRobot, local: LocalCompanion, muted: Boolean,
    foreground: Boolean, volume: Int, onVolume: (Int) -> Unit
) {
    val context = LocalContext.current
    val session = (context.applicationContext as WorkshopApplication).session
    val speech = remember { OfflineSpeech(context) }
    val scope = rememberCoroutineScope()
    var prepared by remember { mutableStateOf(local.ready) }
    var loading by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var modelStatus by remember { mutableStateOf(if (local.ready) "On-device replies" else if (local.installed) "Model imported" else "Scripted replies") }
    LaunchedEffect(local.modelRevision,local.download.state.phase) {
        prepared=local.ready
        if(local.ready) modelStatus="On-device replies"
        else if(local.installed) modelStatus="Model installed · ready to load"
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            loading = true
            prepared = false
            try {
                local.importModel(uri)
                modelStatus = "Model imported"
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { modelStatus = "Could not import that model" }
            catch (_: LinkageError) { modelStatus = "This phone could not load that model" }
            finally { loading = false }
        }
    }
    val returnToFreeplay = remember { session.autonomouslyEngaged }
    var companionToken by remember { mutableStateOf<Long?>(null) }
    fun takeControl(): Long = session.takeover(ControlOwner.ACTIVITY).also { companionToken = it }
    DisposableEffect(speech) { onDispose {
        speech.close()
        if (returnToFreeplay && companionToken?.let { session.owns(it, ControlOwner.ACTIVITY) } == true) session.resume()
    } }
    var expression by remember { mutableStateOf(Mood.HAPPY) }
    var soundboard by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var response by remember(session.spokenLanguage) { mutableStateOf(CompanionReply(if(session.spokenLanguage=="nl") "Hoi, mens!" else "Hello, human!", "Happy")) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Title("Companion")
        PersonalitySetup(local,enabled=!asking && !loading) { picker.launch(arrayOf("*/*")) }
        MoodFace(expression, Modifier.fillMaxWidth().height(140.dp))
        if (live.connected) RobotVolume(volume, onVolume)
        Column {
            Mood.entries.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { item ->
                        FilterChip(expression == item, {
                            takeControl()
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
                            takeControl()
                            expression = cue.mood
                            live.express(cue.mood)
                            live.playCue(cue)
                        }) { Text(cue.title) }
                    }
                }
            }
            if(soundboard) {
                Text("Vocal expressions")
                VoiceIntent.entries.chunked(2).forEach { row ->
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        row.forEach { intent ->
                            OutlinedButton(enabled=live.connected && !muted,onClick={
                                takeControl()
                                session.previewExpression(intent)
                            }) { Text(intent.name.lowercase().replace('_',' ').replaceFirstChar { it.uppercase() }) }
                        }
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
            val requestToken = takeControl()
            val prompt = message
            val detected = live.detection.takeIf { it.fresh }
            val scene = if (detected == null) "Camera observations unavailable"
                else "${detected.faces} visible faces, course markers ${detected.markers.sorted()}"
            message = ""
            asking = true
            scope.launch {
                try {
                    val fallback = if(session.spokenLanguage=="nl") when {
                        live.telemetry?.charging==true -> CompanionReply("Even opladen, dan speel ik weer mee!", "Sleepy")
                        "spel" in prompt.lowercase() -> CompanionReply("Zullen we met mijn blokjes spelen?", "Excited")
                        prompt.trim().lowercase() in setOf("hoi","hallo","hey") -> CompanionReply("Hoi! Kom je met me spelen?", "Happy")
                        else -> CompanionReply("Piep! Ik heb zin om te spelen.", "Curious")
                    } else ScriptedResponder.reply(prompt, if (live.telemetry?.charging == true) "Charging" else "Ready")
                    val generated = if(local.installed) {
                        try {
                            local.prepare();prepared=true
                            local.reply(prompt,expression,scene).also { modelStatus=local.replyStatus }
                        } catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                        catch(_: Exception) { modelStatus="Model unavailable · scripted reply";null }
                        catch(_: LinkageError) { modelStatus="AI runtime unavailable · scripted reply";null }
                    } else { modelStatus="Scripted reply · import a local model for AI";null }
                    response = generated?.let { CompanionReply(it, expression.label) } ?: fallback
                    if (!muted) {
                        val frames = speech.synthesize(response.text, expression)
                        if (session.owns(requestToken, ControlOwner.ACTIVITY)) {
                            if (frames.isEmpty()) live.speakChirp(expression) else live.speakSamples(frames)
                        }
                    }
                } finally { asking = false }
            }
        }) { Text(if (asking) "Thinking…" else "Say it") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = message.isNotBlank() && !muted && !asking, onClick = {
                val requestToken = takeControl()
                val words = message
                message = ""
                asking = true
                scope.launch {
                    try {
                        val frames = speech.synthesize(words, expression)
                        if (session.owns(requestToken, ControlOwner.ACTIVITY)) {
                            if (frames.isEmpty()) live.speakChirp(expression) else live.speakSamples(frames)
                        }
                    } finally { asking = false }
                }
            }) { Text("Repeat my words") }

        }
        Text(modelStatus, color = Mint)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked=session.personalityEnabled, onCheckedChange=session::enablePersonality)
            Text("Spontaneous personality")
        }
        Text(session.personalityStatus)
        if(session.personalityLine.isNotBlank()) Text(session.personalityLine, color=Mint)
        Text("Uses the imported local model to comment on fresh observations and chosen activities during Freeplay.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (local.installed && !prepared) OutlinedButton(enabled = !loading && !local.download.state.active, onClick = {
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
