package workshop.cozmo.arcade

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal val KidsColors=lightColorScheme(
    primary=Color(0xFF176D61),onPrimary=Color.White,primaryContainer=Color(0xFFCDEEE0),onPrimaryContainer=Color(0xFF183D34),
    secondary=Color(0xFF8A4C25),secondaryContainer=Color(0xFFFFE6B4),onSecondaryContainer=Color(0xFF4F3619),
    tertiary=Color(0xFFA44738),background=Color(0xFFFFF8EE),onBackground=Color(0xFF253E38),
    surface=Color(0xFFFFF8EE),onSurface=Color(0xFF253E38),surfaceVariant=Color(0xFFF0E9DB),
    onSurfaceVariant=Color(0xFF56665D),outlineVariant=Color(0xFFDACFBD))

@Composable
internal fun KidsWorkshop(session: RobotSession,onAdvanced: ()->Unit) {
    val context=LocalContext.current
    var page by remember { mutableStateOf("Home") }
    var memoryMode by remember { mutableStateOf(MemoryMode.VERSUS) }
    var friendQuickTap by remember { mutableStateOf(false) }
    val connecting=session.robot.connecting
    var connectionError by remember { mutableStateOf<String?>(null) }
    fun wakeCozmo() {
        connectionError=null
        session.allowFreeplayMovement(true)
        page="Connect"
        try {
            context.startForegroundService(Intent(context,RobotSessionService::class.java).setAction("connect"))
        } catch (failure: RuntimeException) {
            connectionError="Could not start Cozmo: ${failure.localizedMessage ?: failure.javaClass.simpleName}"
        }
    }
    var songPage by remember { mutableIntStateOf(0) }
    val connected=session.robot.connected
    val ready=connected && session.robot.telemetryFresh && session.robot.telemetry?.blocked==false
    val canPlay=ready && !session.busy
    LaunchedEffect(connected,session.robot.telemetryFresh) {
        if(connected && session.robot.telemetryFresh && page=="Connect") page="Home"
    }
    BackHandler(page!="Home") { page="Home" }
    val status=when {
        !connected -> "Let’s get Cozmo ready!"
        session.robot.telemetry?.pickedUp==true -> "Put me on the floor"
        session.robot.telemetry?.unsafe==true -> "I need a grown-up’s help"
        session.wakingUp -> "Waking up…"
        session.robot.telemetry?.onCharger==true -> "On my charger"
        session.busy -> "Let’s play!"
        session.autonomous -> "Playing by myself"
        else -> "Taking a little break"
    }
    val problem=when {
        !connected -> "Connect Cozmo first."
        !session.robot.telemetryFresh -> "Waiting for Cozmo…"
        session.robot.telemetry?.pickedUp==true -> "Put Cozmo on the floor."
        session.robot.telemetry?.unsafe==true -> "Ask a grown-up to help."
        session.robot.telemetry?.onCharger==true -> "Wake Cozmo up first."
        session.busy -> "Cozmo is busy. Watch him play!"
        else -> ""
    }
    Surface(color=MaterialTheme.colorScheme.background,modifier=Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            val wide=maxWidth>=600.dp
            Row(Modifier.fillMaxSize()) {
            if(wide) NavigationRail(containerColor=MaterialTheme.colorScheme.background) {
                Spacer(Modifier.weight(1f))
                listOf("Home","Play","Music").forEach { tab ->
                    NavigationRailItem(selected=page==tab,onClick={ page=tab },icon={ KidNavIcon(tab) },label={ Text(tab) })
                }
                Spacer(Modifier.weight(1f))
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("Cozmo",Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                    TextButton(onClick=onAdvanced) { Text("Advanced") }
                }
                if(connected) Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(status,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
                    Button(onClick={ session.pause("Stopped by user") },colors=ButtonDefaults.buttonColors(
                        containerColor=Color(0xFFB63F34),contentColor=Color.White),modifier=Modifier.heightIn(min=52.dp)) {
                        Text("STOP",fontWeight=FontWeight.Bold)
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp),
                    verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    when(page) {
                        "Home" -> {
                            if(wide) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                                Image(painterResource(R.drawable.kids_hero),null,Modifier.weight(.4f).height(108.dp),contentScale=ContentScale.Fit)
                                Column(Modifier.weight(.6f),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                                    KidGreeting(session,connected) { wakeCozmo() }
                                }
                            } else {
                                Image(painterResource(R.drawable.kids_hero),null,Modifier.fillMaxWidth().height(128.dp),contentScale=ContentScale.Fit)
                                KidGreeting(session,connected) { wakeCozmo() }
                            }
                            session.invitation?.let { invitation ->
                                Surface(color=MaterialTheme.colorScheme.primaryContainer,shape=RoundedCornerShape(16.dp)) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                        Text("Cozmo wants to play!",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                                        Text(invitation,style=MaterialTheme.typography.bodyLarge)
                                        Button(onClick=session::acceptInvitation,enabled=canPlay) { Text("Yes, let’s play!") }
                                    }
                                }
                            }
                            if(session.busy) KidActivity(session)
                            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                KidPicture("Games",R.drawable.kids_play,Color(0xFFFFE1D2),Modifier.weight(1f),wide) { page="Play" }
                                KidPicture("Snack",R.drawable.kids_snack,Color(0xFFDCEFE3),Modifier.weight(1f),wide) { page="Snack" }
                            }
                            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                KidPicture("Care",R.drawable.kids_care,Color(0xFFFFEDC1),Modifier.weight(1f),wide) { page="Care" }
                                KidPicture("Tricks",R.drawable.kids_tricks,Color(0xFFE4E5F6),Modifier.weight(1f),wide) { page="Tricks" }
                            }
                            if(session.care.boxes>0) FilledTonalButton(onClick=session::openBonusBox,modifier=Modifier.fillMaxWidth().heightIn(min=56.dp)) { Text("Open your gift!") }
                        }
                        "Connect" -> {
                            KidPageTitle("Get a grown-up",R.drawable.kids_hero)
                            Text("Put Cozmo on his charger with clear floor ahead. Wake up starts moving Freeplay.",style=MaterialTheme.typography.titleMedium)
                            Text("Join the Wi-Fi shown on his face.",style=MaterialTheme.typography.titleMedium)
                            OutlinedButton(onClick={ context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) },modifier=Modifier.fillMaxWidth().heightIn(min=56.dp)) { Text("Open Wi-Fi") }
                            Text(connectionError ?: session.robot.status,style=MaterialTheme.typography.bodyLarge,
                                color=if(!connecting && !connected && session.active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                            Button(onClick={ wakeCozmo() },enabled=!connecting,modifier=Modifier.fillMaxWidth().heightIn(min=56.dp)) {
                                Text(if(connecting) "Connecting to Cozmo…" else if(session.active) "Try again" else "Wake up Cozmo")
                            }
                            if(connecting) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if(session.active) OutlinedButton(onClick={
                                context.stopService(Intent(context,RobotSessionService::class.java))
                            },modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)) { Text("Cancel and disconnect") }
                            Text("Keep other Cozmo apps closed.",style=MaterialTheme.typography.bodyMedium)
                        }
                        "Play" -> {
                            KidPageTitle("Let’s play!",R.drawable.kids_play)
                            if(problem.isNotBlank()) Text(problem)
                            KidFreeplay(session) { wakeCozmo() }
                            if(session.busy) KidActivity(session)
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text("Quick Tap with a friend",Modifier.weight(1f))
                                Switch(friendQuickTap,{ friendQuickTap=it })
                            }
                            OriginalGame.entries.forEach { game ->
                                if(game==OriginalGame.MEMORY) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected=memoryMode==MemoryMode.VERSUS,onClick={ memoryMode=MemoryMode.VERSUS },label={ Text("With Cozmo") },modifier=Modifier.weight(1f).heightIn(min=48.dp))
                                    FilterChip(selected=memoryMode==MemoryMode.SOLO,onClick={ memoryMode=MemoryMode.SOLO },label={ Text("Just me") },modifier=Modifier.weight(1f).heightIn(min=48.dp))
                                }
                                val required=if(game==OriginalGame.QUICK_TAP && friendQuickTap) 3 else game.cubes
                                val enough=session.robot.cubeIds.size>=required
                                val invited=session.invitation==game.title
                                KidChoice(game.title,when(game) {
                                    OriginalGame.QUICK_TAP->"Tap the matching lights."
                                    OriginalGame.KEEPAWAY->"Pull the cube away!"
                                    OriginalGame.MEMORY->"Copy the light pattern."
                                },when(game) {
                                    OriginalGame.QUICK_TAP->R.drawable.kids_quick_tap
                                    OriginalGame.KEEPAWAY->R.drawable.kids_keepaway
                                    OriginalGame.MEMORY->R.drawable.kids_memory
                                },canPlay && enough && (session.care.sparks>0 || invited),
                                    if(!enough) "Needs $required ${if(required==1) "cube" else "cubes"}" else if(session.care.sparks==0 && !invited) "Try Freeplay first" else "Play") { session.startGame(game,friendQuickTap && game==OriginalGame.QUICK_TAP,memoryMode) }
                            }
                        }
                        "Snack","Care" -> {
                            val snack=page=="Snack"
                            KidPageTitle(if(snack) "Snack time!" else "A little check-up",if(snack) R.drawable.kids_snack else R.drawable.kids_care)
                            if(session.busy) KidActivity(session)
                            else {
                                Text(if(snack) "Tap Start. Then shake a cube." else "Put Cozmo on the floor. Give his head, lift and wheels some room.",style=MaterialTheme.typography.titleLarge)
                                val done=(session.lastAction as? ActionOutcome.Completed)?.activity
                                if(done==if(snack) "Feeding" else "Tune Up") Text(if(snack) "Snack finished!" else "All checked!",color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
                                if(problem.isNotBlank()) Text(problem)
                                Button(onClick={ if(snack) session.feed() else session.tuneUp() },enabled=canPlay && (!snack || session.robot.cubeIds.isNotEmpty()),
                                    modifier=Modifier.fillMaxWidth().heightIn(min=60.dp)) { Text(if(snack) "Start snack" else "Ready!",style=MaterialTheme.typography.titleLarge) }
                                if(snack && connected && session.robot.cubeIds.isEmpty()) Text("Ask a grown-up to connect a cube.")
                            }
                        }
                        "Music" -> {
                            KidPageTitle("Time for a song!",R.drawable.kids_music)
                            if(problem.isNotBlank()) Text(problem)
                            if(session.busy) KidActivity(session)
                            val songs=Song.entries.filter { it.unlockKey in session.care.unlocked }
                            val pages=((songs.size+3)/4).coerceAtLeast(1)
                            songs.drop((songPage%pages)*4).take(4).forEach { song ->
                                KidChoice(song.title,"A song from your little friend.",R.drawable.kids_music,canPlay && session.care.sparks>0,
                                    if(session.care.sparks==0) "Try Freeplay first" else "Sing!") { session.sing(song) }
                            }
                            if(pages>1) OutlinedButton(onClick={ songPage=(songPage+1)%pages },modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)) { Text("More songs") }
                        }
                        "Tricks" -> {
                            KidPageTitle("Watch this!",R.drawable.kids_tricks)
                            if(problem.isNotBlank()) Text(problem)
                            if(session.busy) KidActivity(session)
                            (session.lastAction as? ActionOutcome.Failed)?.let { failure ->
                                Text("${failure.activity}: ${failure.reason}",color=MaterialTheme.colorScheme.error)
                            }
                            val paid=canPlay && session.care.sparks>0
                            if(session.care.sparks==0) Text("Let Cozmo play by himself to earn more turns.")
                            KidChoice("Fist bump","Gently bump his raised lift.",R.drawable.kids_fist_bump,paid,"Try it") { session.fistBump() }
                            KidChoice("Fire truck","A wee-woo from your tiny friend!",R.drawable.kids_firetruck,paid,"Try it") { session.fireTruck() }
                            KidChoice("Peekaboo","Hide your face. Then pop back!",R.drawable.kids_peekaboo,paid,"Try it") { session.peekaboo() }
                            KidChoice("Roll a cube","Give that block a little tumble.",R.drawable.kids_roll,paid && session.robot.cubeIds.isNotEmpty(),"Try it") { session.cubeTrick(CubeTrick.ROLL) }
                            KidChoice("Stack cubes","Two blocks, one tiny builder.",R.drawable.kids_stack,paid && session.robot.cubeIds.size>=2,"Try it") { session.cubeTrick(CubeTrick.STACK) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                if(!wide) NavigationBar(containerColor=MaterialTheme.colorScheme.background) {
                    listOf("Home","Play","Music").forEach { tab ->
                        NavigationBarItem(selected=page==tab,onClick={ page=tab },icon={ KidNavIcon(tab) },label={ Text(tab) })
                    }
                }
            }
        }
        }
}
}
@Composable
private fun KidGreeting(session: RobotSession,connected: Boolean,onConnect: ()->Unit) {
    Text(if(connected) "What shall we do?" else "Hello, little friend!",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
    KidFreeplay(session,onConnect)

 }
@Composable
private fun KidFreeplay(session: RobotSession,onConnect: ()->Unit) {
    val robot=session.robot
    var showCamera by remember { mutableStateOf(false) }
    val playing=session.autonomous && !session.wakingUp && !session.busy
    val starting=robot.connecting || session.wakingUp
    val safe=robot.connected && robot.telemetryFresh && robot.telemetry?.canWake==true
    Surface(color=MaterialTheme.colorScheme.primaryContainer,shape=RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Image(painterResource(R.drawable.kids_freeplay),null,Modifier.size(56.dp))
                Column(Modifier.weight(1f)) {
                    Text("Freeplay",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    Text(when {
                        starting->"Getting ready to explore…"
                        playing->session.activity
                        session.busy->if(session.autonomouslyEngaged) "Playing now · Freeplay continues after this." else "Finish this activity and explore."
                        else->"Let Cozmo explore and play by himself."
                    },style=MaterialTheme.typography.bodyMedium)
                }
            }
            if(playing && session.detail.isNotBlank()) Text(session.detail,style=MaterialTheme.typography.bodyMedium)
            if(playing && (!robot.cameraFresh || !robot.detection.fresh)) {
                Text(if(!robot.cameraFresh) robot.cameraReadiness else robot.visionStatus,style=MaterialTheme.typography.bodyMedium)
                if(!robot.cameraFresh) Text("${robot.cameraPackets} camera packets, ${robot.decodedCameraFrames} images. ${robot.cameraDecoderStatus}",style=MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick=robot::retryCamera) { Text("Restart camera") }
            }
            if(!session.autonomous && robot.connected && session.activity!="Paused") Text(session.activity,style=MaterialTheme.typography.bodyMedium)
            if(robot.connected && !safe) Text(when {
                !robot.telemetryFresh->"Waiting for Cozmo…"
                robot.telemetry?.pickedUp==true->"Put Cozmo on the floor first."
                robot.telemetry?.falling==true->"Cozmo sensed a fall."
                else->"Cozmo�s cliff sensor sees an edge."
            },style=MaterialTheme.typography.bodyMedium)
            Button(onClick={
                when {
                    !robot.connected->onConnect()
                    playing->session.pause("Freeplay paused")
                    else->{
                        session.allowFreeplayMovement(true)
                        onConnect()
                    }
                }
            },enabled=!starting && (!robot.connected || playing || safe),modifier=Modifier.fillMaxWidth().heightIn(min=56.dp)) {
                Text(if(starting) "Waking up…" else if(playing) "Pause Freeplay" else "Start Freeplay",style=MaterialTheme.typography.titleMedium)
            }
            if(starting) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(robot.connected) {
                TextButton(onClick={ showCamera=!showCamera },modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                    Text(if(showCamera) "Hide Cozmo’s view" else "See through Cozmo’s eyes")
                }
                if(showCamera) CameraPanel(robot)
            }
        }
    }
}
@Composable
private fun KidPicture(title: String,image: Int,color: Color,modifier: Modifier,compact: Boolean=false,onClick: ()->Unit) {
    Surface(onClick=onClick,color=color,shape=RoundedCornerShape(16.dp),modifier=modifier) {
        Column(Modifier.padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Image(painterResource(image),null,Modifier.fillMaxWidth().height(if(compact) 54.dp else 100.dp),contentScale=ContentScale.Fit)
            Text(title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
        }
    }
}
@Composable
private fun KidPageTitle(title: String,image: Int) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
        Image(painterResource(image),null,Modifier.size(92.dp),contentScale=ContentScale.Fit)
    }
}
@Composable
private fun KidChoice(title: String,description: String,image: Int,enabled: Boolean,action: String,onClick: ()->Unit) {
    Surface(onClick=onClick,enabled=enabled,color=(when(image) {
        R.drawable.kids_quick_tap->Color(0xFFFFEDC1)
        R.drawable.kids_keepaway,R.drawable.kids_roll,R.drawable.kids_firetruck->Color(0xFFFFE1D2)
        R.drawable.kids_memory,R.drawable.kids_peekaboo->Color(0xFFE4E5F6)
        else->MaterialTheme.colorScheme.primaryContainer
    }).copy(alpha=if(enabled) 1f else .6f),shape=RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Image(painterResource(image),null,Modifier.size(76.dp),contentScale=ContentScale.Fit)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                Text(description,style=MaterialTheme.typography.bodyMedium)
                Text(action,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
            }
        }
    }
}
@Composable
private fun KidActivity(session: RobotSession) {
    Surface(color=MaterialTheme.colorScheme.secondaryContainer,shape=RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(session.activity,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
            Text(when {
                session.detail.contains("Snack charge",true)->session.detail
                session.detail.contains("Shake",true)->"Shake the cube!"
                session.detail.contains("offer",true)->"Set the cube in front of Cozmo."
                session.detail.contains("Eating",true)->"Yum, yum!"
                session.detail.isNotBlank()->session.detail
                else->"See what Cozmo does next!"
            },style=MaterialTheme.typography.bodyLarge)
        }
    }
}
@Composable
private fun KidNavIcon(tab: String) {
    val color=MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(26.dp)) {
        val w=size.width;val h=size.height;val stroke=2.dp.toPx()
        when(tab) {
            "Home"->{
                val p=Path().apply { moveTo(w*.12f,h*.45f);lineTo(w*.5f,h*.12f);lineTo(w*.88f,h*.45f);moveTo(w*.24f,h*.38f);lineTo(w*.24f,h*.88f);lineTo(w*.76f,h*.88f);lineTo(w*.76f,h*.38f) }
                drawPath(p,color,style=Stroke(stroke))
            }
            "Play"->{ val p=Path().apply { moveTo(w*.28f,h*.15f);lineTo(w*.85f,h*.5f);lineTo(w*.28f,h*.85f);close() };drawPath(p,color) }
            else->{
                drawLine(color,Offset(w*.35f,h*.68f),Offset(w*.35f,h*.2f),stroke)
                drawLine(color,Offset(w*.35f,h*.2f),Offset(w*.8f,h*.1f),stroke)
                drawLine(color,Offset(w*.8f,h*.1f),Offset(w*.8f,h*.62f),stroke)
                drawOval(color,Offset(w*.12f,h*.62f),androidx.compose.ui.geometry.Size(w*.26f,h*.2f))
                drawOval(color,Offset(w*.57f,h*.56f),androidx.compose.ui.geometry.Size(w*.26f,h*.2f))
            }
        }
    }
}
