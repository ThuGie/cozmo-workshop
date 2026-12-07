package workshop.cozmo.arcade

import android.app.Application
import android.net.ConnectivityManager
import android.os.SystemClock
import androidx.compose.runtime.*
import kotlinx.coroutines.*

class WorkshopApplication : Application() {
    internal val voiceDownload by lazy { VoiceDownload(this) }
    override fun onCreate() {
        super.onCreate()
        if(getSharedPreferences("voice-transfer",0).contains("id")) voiceDownload
    }
    internal val session by lazy { RobotSession(this) }
}
internal enum class WakeStage { IDLE, WAITING_FOR_ROBOT, LOOKING_UP, LEAVING_PAD, VERIFYING_FLOOR, LEARNING_HOME, READY, FAILED }
internal class RobotSession(private val app: android.content.Context, val robot: LiveRobot = LiveRobot(app, app.getSystemService(ConnectivityManager::class.java))) {
    private val prefs = app.getSharedPreferences("workshop", 0)
    var spokenLanguage by mutableStateOf(speechLanguage(app)); private set
    fun chooseLanguage(code: String) {
        require(code=="nl" || code=="en")
        spokenLanguage=code
        prefs.edit().putString("speech-language",code).apply()
        commentaryJob?.cancel()
        commentedScenes.clear();spokenComments.clear();personalityLine=""
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { context, failure ->
        android.util.Log.e("CozmoBehavior", "Session task failed during $activity", failure)
        val reason="Session interrupted during $activity: ${failure.javaClass.simpleName}: ${failure.message.orEmpty()}"
        pause(reason)
        if(context[Job] === loop) { active=false; loop=null }
        prefs.edit().putString("last-session-error",reason+"\n"+failure.stackTrace.take(5).joinToString("\n")).apply()
    })
    private val policy = BehaviorPolicy()
    val behaviorReason get()=policy.explanation
    fun deferCubeIdentification(delayMs: Long) { policy.defer(Behavior.IDENTIFY,SystemClock.elapsedRealtime()+delayMs) }
    private val cubePlay=CubePlayMemory()
    internal val originalRules=OriginalGameRules(app)
    val home=ChargerHome(prefs)
    var returnHomeToRest by mutableStateOf(prefs.getBoolean("home-at-rest",true)); private set
    fun enableReturnHomeToRest(enabled: Boolean) {
        returnHomeToRest=enabled
        prefs.edit().putBoolean("home-at-rest",enabled).apply()
    }
    private val lease = ActionLease()
    private var loop: Job? = null
    private var reaction: Job? = null
    private var returnFromActivity=false
    val autonomouslyEngaged get()=autonomous || returnFromActivity
    private var lastTick = 0L
    private var lastEmotionTick = 0L
    private var wakePending = false
    private var wakeRequestedAt=0L
    private var lastSave = 0L
    private var previousState: Telemetry? = null
    private var previouslyConnected=false
    private var previousConnectionStatus=""
    private var lastPoke = 0L
    private var lastPokeReaction = 0L
    private var lastSocialAt = 0L
    private var lastPetSeen = 0L
    private var lastPetReacted: PetKind?=null
    private var lastDelocalized = 0L
    private val lastCubeMotion = mutableMapOf<Int,Long>()
    private var lastCubeReaction = 0L
    private var lastHandReaction = 0L
    private var lastMotionReaction=0L
    private var runningBehavior: Behavior?=null
    private var lastVisualStall = 0L
    private var edgeRecovering=false
    private var resumeAfterPlacement=false
    private var placementSafeSince=0L
    private data class SafeForward(val state: Telemetry,val at: Long)
    private val safeForward=java.util.ArrayDeque<SafeForward>()
    private var lastSeenHand: HandObservation? = null
    private var expression by mutableStateOf(Mood.CURIOUS)
    val currentMood get()=expression
    private var vocalExpression: VoiceIntent? = null
    @Volatile private var vocalStarted = 0L
    private var vocalDuration = 0L
    private var voiceJob: Job? = null
    private var sleepJob: Job? = null
    @Volatile private var voiceRequest = 0L
    private var directedGaze: Float?=null
    private var directedOpenness=1f
    private var directedUntil=0L
    private var lastFreeplaySound=0L
    private val freeplaySoundTimes=mutableMapOf<VoiceIntent,Long>()
    private var lastEye = 0L
    private var eyeGaze=0f
    private var lastOrientation = "upright"
    private var orientationCandidate="upright"
    private var orientationSince=0L
    var imuStatus by mutableStateOf("Waiting for IMU telemetry");private set
    private var previousImu: Telemetry?=null
    private var imuAt=0L
    private var shakeEvidence=0
    private var lastShake = 0L
    private var nextHiccup=0L
    private var hiccupsRemaining=0
    private fun scheduleHiccups(now: Long,cured: Boolean=false) {
        hiccupsRemaining=0
        nextHiccup=now+(if(cured) 600000L else 0L)+kotlin.random.Random.nextLong(300000,3300001)
    }
    private fun tickHiccups(now: Long) {
        if(nextHiccup==0L) scheduleHiccups(now)
        if(now<nextHiccup || !prefs.getBoolean("explorer-used",false) || !autonomous || busy ||
            wakingUp || heldCubeId!=null || robot.speaking || !robot.telemetryFresh || robot.telemetry?.blocked!=false) return
        if(hiccupsRemaining==0) hiccupsRemaining=kotlin.random.Random.nextInt(5,11)
        vocal(VoiceIntent.HICCUP,Mood.SURPRISED,interrupt=false)
        hiccupsRemaining--
        if(hiccupsRemaining==0) scheduleHiccups(now)
        else nextHiccup=now+kotlin.random.Random.nextLong(4500,8001)
        trace("Hiccup Â· $hiccupsRemaining remaining")
    }
    private var serial = 0
    private val worldModel = LocalWorld()
    var active by mutableStateOf(false); private set
    var autonomous by mutableStateOf(false); private set
    var wakeStage by mutableStateOf(WakeStage.IDLE);private set
    val wakingUp get()=wakeStage in setOf(WakeStage.WAITING_FOR_ROBOT,WakeStage.LOOKING_UP,WakeStage.LEAVING_PAD,WakeStage.VERIFYING_FLOOR,WakeStage.LEARNING_HOME)
    var movement by mutableStateOf(prefs.getBoolean("freeplay-movement",true)); private set
    var activity by mutableStateOf("Paused"); private set
    val emotions = EmotionModel(app)
    val companion = LocalCompanion(app)
    private val personalitySpeech by lazy { OfflineSpeech(app) }
    private var commentaryJob: Job? = null
    private enum class ObjectResponse { LOOK, CHEER, ROAM }
    private data class ObjectChoice(val label: String,val response: ObjectResponse,val at: Long)
    private var objectChoice: ObjectChoice?=null
    private var preferredActivity: Pair<Behavior,Long>?=null
    private val noticedItems=mutableMapOf<String,Long>()
    private var lastItemReaction=0L
    private fun interestingItem()=robot.detection.takeIf { robot.cameraFresh && it.fresh }?.objects
        ?.filter { SystemClock.elapsedRealtime()-it.at in 0..800 && it.label !in setOf("cat","dog","person") }
        ?.maxByOrNull { it.confidence }
    private var lastCommentaryAttempt=0L
    private val commentedScenes=linkedMapOf<String,Long>()
    private val spokenComments=ArrayDeque<String>()
    var personalityLine by mutableStateOf(""); private set
    var personalityStatus by mutableStateOf("Download a personality model in Companion setup"); private set
    var personalityEnabled by mutableStateOf(prefs.getBoolean("llm-personality",true)); private set
    fun enablePersonality(enabled: Boolean) {
        personalityEnabled=enabled
        prefs.edit().putBoolean("llm-personality",enabled).apply()
        if(!enabled) { commentaryJob?.cancel();objectChoice=null;preferredActivity=null;personalityStatus="Local personality decisions off" }
    }
    private val speech by lazy { OfflineSpeech(app) }
    internal val songScores by lazy { SongScores(app) }
    val care = CareProgress(app)
    val needs get() = care.needs
    var detail by mutableStateOf(""); private set
    var invitation by mutableStateOf<String?>(null); private set
    private var invitedAt = 0L
    private var invitationTap = 0L
    val busy get() = reaction?.isActive == true && lease.owner == ControlOwner.ACTIVITY
    internal val settings get() = prefs
    internal val actionEpoch get() = lease.epoch
    internal val actionOwner get() = lease.owner
    internal suspend fun awaitVoiceStart() {
        voiceJob?.join()
        val request=voiceRequest
        val deadline=SystemClock.elapsedRealtime()+500
        while(request==voiceRequest && vocalStarted==0L && robot.speaking && SystemClock.elapsedRealtime()<deadline) delay(5)
    }
    internal suspend fun awaitVoiceFinish() { awaitExpression() }
    internal fun voiceStart(intent: VoiceIntent)=vocalStarted.takeIf { vocalExpression==intent && it>0 }
    internal fun voiceLength(intent: VoiceIntent)=vocalDuration.takeIf { vocalExpression==intent }
    fun previewExpression(intent: VoiceIntent) {
        if(!active || !robot.connected || lease.owner!=ControlOwner.ACTIVITY) return
        if(robot.telemetry?.onCharger==true) { vocal(intent);return }
        val token=lease.epoch
        activity="Expression: ${intent.name.lowercase().replace('_',' ')}"
        reaction=scope.launch {
            try { performReaction(Reactions.forIntent(intent)) }
            catch(cancelled: CancellationException) { throw cancelled }
            catch(failure: Exception) { if(lease.valid(token,ControlOwner.ACTIVITY)) describeActivity(failure.message ?: "Expression interrupted") }
            finally { if(lease.valid(token,ControlOwner.ACTIVITY)) robot.stop() }
        }
    }
    internal val navigationWorld get()=worldModel
    var heldCubeId by mutableStateOf<Int?>(null); private set
    fun recordCubePlay(trick: CubeTrick,id: Int,success: Boolean) {
        cubePlay.outcome(CubePlayChoice(trick,id),success,SystemClock.elapsedRealtime())
    }
    fun confirmGrasp(id: Int,original: CubePose?=null) { original?.let(worldModel::removeCubeVolume);heldCubeId=id;robot.observeCarriedCube(id);worldModel.forget(id,SystemClock.elapsedRealtime());trace("Cube $id pickup observed") }
    fun confirmRelease(id: Int) { if(heldCubeId==id) { heldCubeId=null;robot.observeCarriedCube(null) };trace("Cube $id placement observed") }

    var lastObservation by mutableStateOf<ObservationEvent?>(null); private set
    var lastAction by mutableStateOf<ActionOutcome?>(null); private set
    private fun record(event: ObservationEvent) {
        lastObservation = event
        when(event) {
            is ObservationEvent.PickedUp,is ObservationEvent.PlacedDown -> {
                safeForward.clear();worldModel.invalidate();robot.invalidateTracking();heldCubeId=null;home.invalidate("robot repositioned")
            }
            is ObservationEvent.LocalizationLost -> {
                placementSafeSince=0L
                safeForward.clear();worldModel.invalidate();robot.invalidateTracking();home.invalidate("localization lost")
            }
            is ObservationEvent.CubeMoved -> worldModel.forget(event.cube,event.at)
        }
        trace(event.toString())
    }
    var traces by mutableStateOf<List<String>>(emptyList()); private set
    fun trace(message: String) { android.util.Log.i("CozmoBehavior",message);traces = (listOf("${SystemClock.elapsedRealtime()}: $message") + traces).take(80) }
    fun start() {
        if (active) {
            if(wakingUp) return
            wakePending=true;wakeRequestedAt=SystemClock.elapsedRealtime();wakeStage=WakeStage.WAITING_FOR_ROBOT
            activity=if(robot.connected) "Checking Cozmo before waking" else "Reconnecting"
            if(!robot.connected) robot.connect()
            else if(!robot.cameraFresh || robot.cameraCalibration==null) robot.retryCamera()
            trace("Explicit wake retry; awaiting fresh safe telemetry and camera")
            return
        }
        if(android.os.Build.VERSION.SDK_INT>=30) {
            val manager=app.getSystemService(android.app.ActivityManager::class.java)
            val exit=runCatching { manager.getHistoricalProcessExitReasons(app.packageName,0,1).firstOrNull() }.getOrNull()
            if(exit!=null && exit.reason in setOf(android.app.ApplicationExitInfo.REASON_CRASH,
                android.app.ApplicationExitInfo.REASON_CRASH_NATIVE, android.app.ApplicationExitInfo.REASON_LOW_MEMORY,
                android.app.ApplicationExitInfo.REASON_ANR)) trace("Previous Android process exit at ${exit.timestamp}: ${exit.description} (reason ${exit.reason})")
        }
        prefs.getString("last-session-error",null)?.let { trace(it) }
        active = true
        lastSocialAt=SystemClock.elapsedRealtime()
        wakePending = true
        wakeRequestedAt=SystemClock.elapsedRealtime();wakeStage=WakeStage.WAITING_FOR_ROBOT
        robot.enableControl(false)
        robot.connect()
        activity = "Waking up"
        trace("Explicit session start; awaiting safe telemetry")
        loop = scope.launch {
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                robot.observeCarriedCube(heldCubeId)
                if(robot.status != previousConnectionStatus) {
                    previousConnectionStatus=robot.status
                    trace("Connection: ${robot.status}")
                    android.util.Log.i("CozmoConnection",robot.status)
                }
                if(now-lastEmotionTick>=250) { emotions.tick(now);lastEmotionTick=now }
                if(lastTick==0L || !robot.connected) lastTick=now
                else if(now-lastTick>=1000) {
                    care.elapsed(((now-lastTick)/1000f).coerceAtMost(5f))
                    lastTick=now
                }
                if(robot.connected!=previouslyConnected) {
                    resumeAfterPlacement=false;placementSafeSince=0L
                    previouslyConnected=robot.connected
                    heldCubeId=null
                    record(ObservationEvent.LocalizationLost(now))
                    lastSeenHand=null
                    lastCubeMotion.clear()
                    previousState=null
                    trace(if(robot.connected) "New connection; rebuilding observations" else "Connection lost; observations invalidated")
                    if(robot.connected) vocal(VoiceIntent.CONNECT,Mood.HAPPY,interrupt=false)
                }
                val state = robot.telemetry
                if (state?.pickedUp == true && previousState?.pickedUp != true) {
                    val continueFreeplay=autonomouslyEngaged || edgeRecovering
                    record(ObservationEvent.PickedUp(now))
                    if(hiccupsRemaining>0) { scheduleHiccups(now,true);trace("Hiccups cured by pickup") }
                    if (autonomous || busy || edgeRecovering || lease.owner==ControlOwner.MANUAL) pause("Picked up Â· resume when placed down")
                    resumeAfterPlacement=continueFreeplay;placementSafeSince=0L
                    if(active && robot.telemetryFresh) vocal(VoiceIntent.PICKUP,Mood.SURPRISED)
                } else if (state?.pickedUp == false && previousState?.pickedUp == true) {
                    record(ObservationEvent.PlacedDown(now)); vocal(VoiceIntent.PUTDOWN,Mood.HAPPY)
                }
                if(state!=null && previousState?.let { it.poseFrame!=state.poseFrame || it.poseOrigin!=state.poseOrigin }==true) {
                    record(ObservationEvent.LocalizationLost(now));robot.invalidateTracking();heldCubeId=null
                }
                if(state?.cliff==true && previousState?.cliff!=true) emotions.event("CliffDetected")
                if (state?.falling == true && previousState?.falling != true) {
                    care.apply("Fall")
                    if(autonomous || busy || lease.owner==ControlOwner.MANUAL) {
                        pause("Fall detected - place Cozmo safely on the floor and resume")
                    }
                    if(active && robot.telemetryFresh) vocal(VoiceIntent.PAIN,Mood.SURPRISED)
                }
                if (robot.delocalizedAt > lastDelocalized) { lastDelocalized = robot.delocalizedAt; record(ObservationEvent.LocalizationLost(now)) }
                if (robot.pokedAt > lastPoke) {
                    lastPoke=robot.pokedAt
                    if(autonomous && activity!=Behavior.HAND.title && now-lastPokeReaction>4000) {
                        lastPokeReaction=now
                        cue(Mood.SURPRISED)
                    }
                }
                for(cubeMotion in robot.cubeMovements.values) {
                    if(cubeMotion.at<=(lastCubeMotion[cubeMotion.objectId] ?: 0L)) continue
                    lastCubeMotion[cubeMotion.objectId]=cubeMotion.at
                    if(now-cubeMotion.at !in 0..500) continue
                    // Movement invalidates memory even during an activity. Interest
                    // changes do not interrupt motor control or generate radio chatter.
                    worldModel.forget(cubeMotion.objectId,cubeMotion.at)
                    if(!wakingUp && now-lastCubeReaction>2000) {
                        lastCubeReaction=now
                        record(ObservationEvent.CubeMoved(cubeMotion.objectId,cubeMotion.at))
                        if(autonomous && freshCube(cubeMotion.objectId)!=null) {
                            policy.reconsider(Behavior.CUBE)
                            emotions.event("FoundObservedObject")
                        }
                    }
                }
                if (state != null && robot.connected && robot.telemetryFresh && imuAt!=robot.telemetryAt) {
                    imuAt=robot.telemetryAt
                    val magnitude=kotlin.math.sqrt(state.accelX*state.accelX+state.accelY*state.accelY+state.accelZ*state.accelZ)
                    val orientation=when {
                        magnitude<.01f -> lastOrientation
                        state.accelZ<-.65f*magnitude -> "upside down"
                        kotlin.math.abs(state.accelY)>.75f*magnitude -> "on my side"
                        state.pitch>1.0f -> "on my back"
                        state.pitch< -1.0f -> "on my face"
                        kotlin.math.abs(state.pitch)>.7f -> "on a slope"
                        else -> "upright"
                    }
                    if(orientation!=orientationCandidate) { orientationCandidate=orientation;orientationSince=now }
                    if(orientation!=lastOrientation && now-orientationSince>=180) {
                        if(orientation!="upright") {
                            if(autonomous || busy || lease.owner==ControlOwner.MANUAL) pause("I'm $orientation Â· place me upright and resume")
                            else { robot.stop();activity="I'm $orientation";detail="Wheel movement remains stopped" }
                            emotions.event("ReactToUnexpectedMovement")
                            vocal(when(orientation) { "upside down"->VoiceIntent.FEAR;"on my side"->VoiceIntent.CONFUSED;else->VoiceIntent.SURPRISE },Mood.SURPRISED)
                            trace("IMU posture: $orientation")
                        } else if(lastOrientation!="upright" && state.pickedUp) {
                            vocal(VoiceIntent.SIGH,Mood.CURIOUS,interrupt=false)
                            trace("IMU returned upright while held; wheels remain disabled")
                        }
                        lastOrientation=orientation
                    }
                    val before=previousImu
                    val rotation=kotlin.math.sqrt(state.gyroX*state.gyroX+state.gyroY*state.gyroY+state.gyroZ*state.gyroZ)
                    val jerk=if(before!=null && magnitude>.01f) kotlin.math.sqrt(
                        (state.accelX-before.accelX)*(state.accelX-before.accelX)+
                        (state.accelY-before.accelY)*(state.accelY-before.accelY)+
                        (state.accelZ-before.accelZ)*(state.accelZ-before.accelZ))/magnitude else 0f
                    shakeEvidence=if(state.pickedUp && (jerk>.45f || rotation>6)) (shakeEvidence+1).coerceAtMost(6) else (shakeEvidence-1).coerceAtLeast(0)
                    if(state.pickedUp && !state.falling && shakeEvidence>=3 && now-lastShake>5000) {
                        lastShake=now;shakeEvidence=0;robot.stop()
                        care.apply("DizzySoft");emotions.event("ReactToUnexpectedMovement");vocal(VoiceIntent.DIZZY,Mood.SURPRISED)
                        trace("IMU shake reaction: acceleration and gyro evidence")
                    }
                    imuStatus="$lastOrientation Â· pickup=${state.pickedUp} Â· acceleration=${"%.2f".format(java.util.Locale.US,magnitude)} Â· gyro=${"%.2f".format(java.util.Locale.US,rotation)} Â· shake evidence=$shakeEvidence"
                    previousImu=state
                }
                if(resumeAfterPlacement && !wakePending) {
                    val ready=state!=null && robot.telemetryFresh && !state.blocked && lastOrientation=="upright" &&
                        kotlin.math.abs(state.pitch)<.25f && robot.cameraFresh && robot.detection.fresh && robot.detection.navigationReady
                    if(!ready) placementSafeSince=0L
                    else {
                        if(placementSafeSince==0L) placementSafeSince=now
                        if(now-placementSafeSince>=800) {
                            resumeAfterPlacement=false
                            trace("Placed upright with fresh camera and sensors; starting a new Freeplay activity")
                            resume(movement)
                            policy.placed()
                        }
                    }
                }
                if(state!=null && (state.charging!=previousState?.charging || state.onCharger!=previousState?.onCharger)) robot.restoreBackpack()
                previousState = state
                if(wakePending && !robot.connected && !robot.connecting) {
                    wakePending=false;wakeStage=WakeStage.FAILED;activity=robot.status
                }
                if(wakePending && robot.connected && (!robot.telemetryFresh || state?.canWake!=true)) {
                    activity="Waiting to wake: ${safetyReason()}"
                    if(now-wakeRequestedAt>15000) {
                        wakePending=false;wakeStage=WakeStage.FAILED
                        robot.enableControl(false)
                        activity="Couldn't wake: ${safetyReason()}. Check Cozmo and tap Wake again."
                        trace(activity)
                    }
                }
                if(wakePending && robot.connected && state?.canWake==true && robot.telemetryFresh) {
                    val cameraReady=robot.cameraFresh && robot.cameraPoseMatched && robot.cameraCalibration!=null
                    if(!movement || cameraReady) {
                        wakePending=false
                        if(state.onCharger && movement) {
                            departCharger()
                            vocal(VoiceIntent.WAKE,Mood.SLEEPY)
                        } else {
                            resume(movement)
                            wakeStage=WakeStage.LOOKING_UP
                            activity="Waking up"
                            vocal(VoiceIntent.WAKE,Mood.SLEEPY)
                            reaction=scope.launch {
                                awaitExpression()
                                wakeStage=WakeStage.READY
                            }
                        }
                    } else {
                        activity="${robot.cameraReadiness}. ${robot.cameraRecovery}"
                        if(now-wakeRequestedAt>15000) {
                            wakePending=false;wakeStage=WakeStage.FAILED
                            robot.enableControl(false)
                            activity="${robot.cameraReadiness}. Tap Wake to retry; Advanced shows camera details."
                            trace(activity)
                        }
                    }
                }
                val stall=robot.visualStallAt
                if(stall>lastVisualStall && now-stall in 0..1200) {
                    lastVisualStall=stall
                    if(autonomous || busy || lease.owner==ControlOwner.MANUAL) {
                        val continueFreeplay=autonomouslyEngaged && heldCubeId==null && state!=null && robot.telemetryFresh && !state.blocked
                        worldModel.invalidate();robot.invalidateTracking();home.invalidate("wheel slip or obstacle")
                        if(continueFreeplay) beginEdgeRetreat(state!!,cliff=false)
                        else pause("Movement stopped: camera and wheel motion disagree. Clear the obstacle and resume.")
                    }
                }
                val detection = robot.detection.takeIf { robot.cameraFresh && (it.fresh || it.facesFresh || it.handsFresh) }
                if(detection?.faces?.let { it>0 }==true || detection?.hands?.isNotEmpty()==true ||
                    autonomous && now-(robot.tap?.second ?: 0L)/1_000_000 in 0..1000 || now-robot.pokedAt in 0..1000) lastSocialAt=now
                val pet=robot.observedPet.takeIf { detection!=null }
                if(pet!=null) lastPetSeen=now else if(now-lastPetSeen>10000) lastPetReacted=null
                while(safeForward.peekFirst()?.let { now-it.at>1800 }==true) safeForward.removeFirst()
                if(state!=null && robot.telemetryFresh && !state.blocked && state.leftWheel>5 && state.rightWheel>5 && safeForward.peekLast()?.at!=robot.telemetryAt)
                    safeForward.addLast(SafeForward(state,robot.telemetryAt))
                val observedAt = robot.telemetryAt
                val world = WorldSnapshot(SystemClock.elapsedRealtime(), robot.connected, observedAt,
                    state?.pickedUp == true, state?.unsafe == true, state?.charging == true,
                    state?.onCharger == true, detection?.faces ?: 0, detection?.familiar?.firstOrNull(),
                    robot.cubeIds.size, (robot.tap?.second ?: 0) / 1_000_000, robot.cubeVision?.poses?.any { it.reliable && now - it.at in 0..499 } == true, emotions.social, emotions.excitement, detection?.hands?.isNotEmpty() == true && now-lastHandReaction > 8000,
                    robot.cubeVision?.visibleMarkers?.any { now-it.at in 0..599 } == true &&
                        (robot.cubeVision?.unknownVisible ?: 0)>0 && robot.cubeIds.any { id ->
                            robot.cubeVision?.poses.orEmpty().none { it.cubeId==id && now-it.at in 0..499 }
                        },
                    state?.let { worldModel.nearestSearchHint(it,now,robot.cubeIds)!=null } == true, heldCubeId!=null,now-lastSocialAt>60000,pet?.kind?.takeIf { it!=lastPetReacted },movingCube=robot.cubeMovements.values.any { it.moving && now-it.at in 0..500 && freshCube(it.objectId)!=null },nearbyMotion=detection?.nearbyMotion!=null,navigationReady=robot.cameraFresh && detection?.let { it.fresh && it.navigationReady }==true,
                    cubeSearchReady=state?.let { worldModel.cubeSearchHeadings(it,now,1).isNotEmpty() }==true)
                if(state!=null && world.fresh) {
                    home.observe(state,worldModel,now)
                    if(!state.pickedUp && !state.falling) home.observeSticker(robot.chargerObservation,worldModel,now)
                }
                val crossingRamp = wakingUp && (robot.departureInProgress || wakeStage==WakeStage.VERIFYING_FLOOR) && robot.telemetryFresh &&
                    state?.pickedUp == false && !state.falling
                if ((autonomous || busy || lease.owner==ControlOwner.MANUAL) && !world.safe && !crossingRamp) {
                    val recent=safeForward.takeIf { samples -> samples.peekLast()?.let { now-it.at<250 }==true }?.firstOrNull { sample -> state!=null && now-sample.at<1500 &&
                        (state.x-sample.state.x)*kotlin.math.cos(sample.state.heading)+(state.y-sample.state.y)*kotlin.math.sin(sample.state.heading)>=45 &&
                        kotlin.math.abs((state.x-sample.state.x)*kotlin.math.sin(sample.state.heading)-(state.y-sample.state.y)*kotlin.math.cos(sample.state.heading))<10 &&
                        kotlin.math.abs(kotlin.math.atan2(kotlin.math.sin((state.heading-sample.state.heading).toDouble()),kotlin.math.cos((state.heading-sample.state.heading).toDouble())))<.15 }
                    if(autonomous && world.fresh && state?.cliff==true && !state.pickedUp && !state.falling && !state.onCharger && recent!=null && !edgeRecovering) {
                        beginEdgeRetreat(state)
                    } else {
                        pause("Movement paused: ${safetyReason()}")
                        if(world.fresh) vocal(if(state?.cliff==true) VoiceIntent.FEAR else VoiceIntent.ALARM,Mood.SURPRISED)
                    }
                }
                val hand = visibleHand()
                if (autonomous && heldCubeId==null && !wakingUp && hand != null && now-lastHandReaction > 8000) {
                    lastHandReaction=now
                    cancelActions(ControlOwner.AUTONOMY)
                    play(Behavior.HAND)
                }
                if(autonomous && world.safe && !wakingUp && !busy && heldCubeId==null && hand==null &&
                    detection?.facesFresh==true && detection.tracks.isNotEmpty() &&
                    runningBehavior in setOf(Behavior.EXPLORE,Behavior.LOOK) && policy.available(Behavior.GREET,now)) {
                    cancelActions(ControlOwner.AUTONOMY)
                    policy.defer(Behavior.GREET,now+Behavior.GREET.cooldown)
                    play(Behavior.GREET)
                }
                // Motion is an observation in its own right; a close hand can be
                // clipped and lack enough landmarks for semantic recognition.
                val nearby=detection?.nearbyMotion
                if(autonomous && !wakingUp && heldCubeId==null && nearby!=null && now-nearby.at in 0..400 &&
                    now-lastMotionReaction>6000 && runningBehavior in setOf(Behavior.EXPLORE,Behavior.LOOK) && activity!= "Surveying the floor" &&
                    state!=null && kotlin.math.abs(state.leftWheel)<3 && kotlin.math.abs(state.rightWheel)<3 && !busy) {
                    lastMotionReaction=now
                    cancelActions(ControlOwner.AUTONOMY)
                    play(Behavior.MOTION)
                }
                if (world.safe && state!=null) {
                    worldModel.observeFrame(robot.cubeVision?.poses.orEmpty(),now,heldCubeId)
                    worldModel.observeObstacles(detection?.obstacles.orEmpty(),now)
                    worldModel.observeGround(detection?.ground.orEmpty(),now)
                    worldModel.visit(state)
                }
                if(invitation!=null && now-invitedAt>30000) invitation=null
                if(autonomous && world.safe && invitation!=null && now-invitedAt>700 &&
                    (robot.tap?.second ?: 0L)>invitationTap) {
                    acceptInvitation()
                }
                if (autonomous && reaction?.isActive != true) {
                    val preference=preferredActivity?.takeIf { now-it.second in 0..8000 }?.first
                    policy.select(world, needs, movement,preference)?.let { choice ->
                        if(preference==choice) trace("Local model preference accepted: ${choice.title}")
                        preferredActivity=null
                        play(choice)
                    }
                }
                if ((autonomous || busy || vocalExpression != null) && now - lastEye > 30) {
                    if(now>=directedUntil) directedGaze=null
                    val gaze = directedGaze ?: detection?.hands?.firstOrNull()?.let { (it.x - 0.5f) * 2 } ?: detection?.tracks?.firstOrNull()?.let { (it.x - 0.5f) * 2 } ?: robot.cubeVision?.poses?.filter { now-it.at in 0..499 }?.minByOrNull { it.forwardMm }?.let {
                        (kotlin.math.atan2(it.rightMm,it.forwardMm)*2).toFloat().coerceIn(-1f,1f)
                    } ?: kotlin.math.sin(now / 1700.0).toFloat() * 0.25f
                    eyeGaze+=(gaze-eyeGaze)*.28f
                    val blink = (if(now%4300<170) .12f else 1f+.05f*kotlin.math.sin(now/700.0).toFloat()) * if(directedGaze!=null) directedOpenness else 1f
                    val voice=vocalExpression
                    val elapsed=(now-vocalStarted)/1000f
                    if(voice!=null && now-vocalStarted<vocalDuration) {
                        val animationTime=elapsed*voice.duration.toFloat()/(vocalDuration/1000f).coerceAtLeast(.001f)
                        robot.vocalFaceFrame(voice,animationTime,eyeGaze,blink)
                    } else {
                        vocalExpression=null
                        robot.faceFrame(expression, eyeGaze, blink)
                    }
                    lastEye = now
                }
                tickHiccups(now)
                tickPersonality(now)
                if (now - lastSave > 15_000) { save(); lastSave = now }
                delay(33)
            }
        }
    }
    private data class PersonalityScene(val key: String,val facts: String,val item: String?=null)
    private fun personalityFacts(): PersonalityScene? {
        if(!active || !autonomous || wakingUp || !robot.telemetryFresh || robot.telemetry?.blocked!=false) return null
        val seen=robot.detection.takeIf { it.fresh }
        val labels=if(seen!=null) (robot.groundedSceneLabels+seen.objects.filter { nowObject -> SystemClock.elapsedRealtime()-nowObject.at in 0..650 }.map { it.label }).distinct().sorted() else emptyList()
        val names=seen?.takeIf { it.facesFresh }?.familiar.orEmpty().sorted()
        val cubes=robot.cubeVision?.poses.orEmpty().filter { freshCube(it.cubeId)!=null }.map { it.cubeId }.sorted()
        val item=interestingItem()
        if(item!=null && names.isEmpty() && seen?.hands.isNullOrEmpty() && seen?.faces==0)
            return PersonalityScene("item:${item.label}","Camera estimate: ${item.label}. Current activity: $activity.",item.label)
        // A comment has one subject. Unrelated activity changes must not suppress a
        // still-visible subject, and an old subject must never survive its observation.
        val focus=when {
            labels.isNotEmpty()->"Objects estimated by the camera: ${labels.joinToString()}. These are classifier estimates; express curiosity rather than certainty."
            names.isNotEmpty()->"Familiar people currently recognized: ${names.joinToString()}."
            seen?.facesFresh==true && seen.faces>0->"A person is currently visible. Their identity is unknown."
            cubes.isNotEmpty()->"Your identified play cubes are currently visible."
            else->"Your behavior engine has chosen: $activity. Invitation: ${invitation ?: "none"}."
        }
        val key=when {
            labels.isNotEmpty()->"objects:$labels"
            names.isNotEmpty()->"people:$names"
            seen?.facesFresh==true && seen.faces>0->"person"
            cubes.isNotEmpty()->"cubes:$cubes"
            else->"activity:$activity:${invitation.orEmpty()}"
        }
        return PersonalityScene(key,focus)
    }
    private fun tickPersonality(now: Long) {
        if(!personalityEnabled || commentaryJob?.isActive==true || now-lastCommentaryAttempt<9000) return
        val scene=personalityFacts() ?: return
        val roaming=scene.key.startsWith("activity:")
        if(scene.item==null && !roaming && (prefs.getBoolean("muted",false) || robot.speaking || now-lastCommentaryAttempt<25000)) return
        val facts=scene.facts
        if(now-(commentedScenes[scene.key] ?: -180000L)<(if(scene.item!=null) 45000 else 180000)) return
        lastCommentaryAttempt=now
        val token=lease.epoch
        val owner=lease.owner
        val mood=expression
        commentaryJob=scope.launch {
            try {
                if(!companion.installed) { personalityStatus="Download a personality model in Companion setup"; return@launch }
                personalityStatus="Thinking on deviceâ€¦"
                companion.prepare()
                val line=companion.reply(
                    (if(scene.item!=null) "Choose a reaction to the observed item. Reply exactly LOOK|words, CHEER|words, or ROAM|words. LOOK means inspect it, CHEER means lift a playful salute, ROAM means keep exploring. "
                    else if(roaming) "Choose your next preference among EXPLORE, LOOK, INVITE, STRETCH. Reply exactly CHOICE|words with one of those four choices. "
                    else "") +
                    "Spontaneously react as yourself ONLY to the supplied focus. Do not mention other activities or observations. " +
                    "You are curious, mischievous, fond of cubes and humans, and proudly tiny. " +
                    "Use a fun exclamation or playful thought, at most 12 words. " +
                    "No assistant language, stage directions or invented details. " +
                    "Only call a ball a football if labels include football, soccer ball, or both soccer and ball. " +
                    "Say SKIP if nothing merits a comment. Recent things you said: ${spokenComments.takeLast(4)}",mood,facts,spontaneous=true)
                // A slow model must never narrate an old scene or speak after Stop/takeover.
                if(!personalityEnabled || !lease.valid(token,owner) || personalityFacts()?.key!=scene.key) {
                    personalityStatus="Discarded comment: context changed"; return@launch
                }
                if(line==null) { personalityStatus=companion.replyStatus; return@launch }
                val reply=line.trim().trim('"')
                if(scene.item!=null) {
                    val choice=ObjectResponse.entries.firstOrNull { it.name==reply.substringBefore('|').trim().uppercase() }
                    if(choice==null || '|' !in reply) { personalityStatus="Local model skipped this decision";return@launch }
                    objectChoice=ObjectChoice(scene.item,choice,SystemClock.elapsedRealtime())
                    commentedScenes[scene.key]=SystemClock.elapsedRealtime()
                    personalityStatus="Local model chose ${choice.name.lowercase()} for ${scene.item}"
                    trace(personalityStatus)
                } else if(roaming) {
                    val preference=setOf(Behavior.EXPLORE,Behavior.LOOK,Behavior.INVITE,Behavior.STRETCH)
                        .firstOrNull { it.name==reply.substringBefore('|').trim().uppercase() }
                    if(preference==null || '|' !in reply) return@launch
                    preferredActivity=preference to SystemClock.elapsedRealtime()
                    commentedScenes[scene.key]=SystemClock.elapsedRealtime()
                    personalityStatus="Local model prefers ${preference.title}"
                }
                if(robot.speaking || prefs.getBoolean("muted",false)) return@launch
                val words=(if(scene.item==null && !roaming) reply else reply.substringAfter('|')).trim().split(Regex("\\s+")).take(12).joinToString(" ").take(120)
                if(words.isBlank() || words.trimEnd('.','!').equals("SKIP",true) || spokenComments.any { it.equals(words,true) }) { personalityStatus="Listening and looking"; return@launch }
                val frames=personalitySpeech.synthesize(words,mood)
                if(!personalityEnabled || !lease.valid(token,owner) || personalityFacts()?.key!=scene.key || robot.speaking) return@launch
                if(frames.isEmpty()) { personalityStatus="Offline speech voice unavailable"; return@launch }
                if(robot.speakSamples(frames,interrupt=false,priority=1)) {
                    spokenComments.addLast(words)
                    while(spokenComments.size>12) spokenComments.removeFirst()
                    personalityLine=words
                    personalityStatus="Spontaneous on-device comment"
                    commentedScenes[scene.key]=SystemClock.elapsedRealtime()
                    while(commentedScenes.size>32) commentedScenes.remove(commentedScenes.keys.first())
                    trace("Personality: $words")
                }
            } catch(cancelled: CancellationException) { throw cancelled }
            catch(_: Exception) { personalityStatus="Local personality model unavailable" }
            catch(_: LinkageError) { personalityStatus="Local AI runtime unavailable" }
        }
    }
    fun allowFreeplayMovement(allowed: Boolean) {
        movement=allowed
        prefs.edit().putBoolean("freeplay-movement",allowed).apply()
        if(autonomous) resume(allowed)
    }
    fun resume(allowMovement: Boolean = movement) {
        resumeControl(allowMovement, departing=false)
    }
    private fun resumeControl(allowMovement: Boolean, departing: Boolean) {
        val state = robot.telemetry
        if (!active || !robot.connected || !robot.telemetryFresh || (if(departing) state?.canWake != true else state?.unsafe != false)) {
            trace("Resume rejected: fresh, safe telemetry required"); return
        }
        cancelActions(ControlOwner.AUTONOMY)
        robot.enableControl(true)
        movement = allowMovement
        prefs.edit().putBoolean("freeplay-movement",allowMovement).apply()
        autonomous = true
        robot.preferDetailedVision(true)
        activity = "Freeplay"
        trace("Freeplay resumed; movement=$movement")
    }
    fun pause(reason: String = "Paused") {
        wakePending = false
        autonomous = false
        robot.preferDetailedVision(false)
        cancelActions(ControlOwner.SAFETY)
        robot.enableControl(false)
        activity = reason
        trace(reason)
        save()
    }
    fun owns(token: Long, owner: ControlOwner) = lease.valid(token, owner)
    fun takeover(owner: ControlOwner): Long {
        wakePending = false
        autonomous = false
        robot.preferDetailedVision(owner==ControlOwner.ACTIVITY)
        cancelActions(owner)
        robot.enableControl(true)
        activity = if (owner == ControlOwner.MANUAL) "Manual control" else "Activity control"
        trace(activity)
        return lease.epoch
    }
    private fun cancelActions(owner: ControlOwner) {
        objectChoice=null
        preferredActivity=null
        resumeAfterPlacement=false;placementSafeSince=0L
        safeForward.clear()
        returnFromActivity=false
        commentaryJob?.cancel(); commentaryJob=null
        lease.take(owner)
        wakeStage = WakeStage.IDLE
        reaction?.cancel(); reaction = null
        sleepJob?.cancel();sleepJob=null
        voiceRequest++;voiceJob?.cancel();voiceJob=null
        vocalExpression=null;directedGaze=null;directedUntil=0L
        robot.quiesce()
        robot.cubeIds.indices.forEach { robot.lightCube(it, 0) }
    }
    private fun restingExpression(): Mood = when {
        needs.energy<25 -> Mood.SLEEPY
        emotions.calm<-.45f && emotions.happiness<-.15f -> Mood.ANGRY
        emotions.happiness<-.35f || emotions.confidence<-.45f -> Mood.SAD
        emotions.bravery<-.45f -> Mood.SURPRISED
        emotions.excitement>.5f -> Mood.EXCITED
        emotions.happiness>.35f -> Mood.HAPPY
        emotions.calm<-.45f -> Mood.SURPRISED
        else -> Mood.CURIOUS
    }
    private fun startVisibleTrick(): Boolean {
        val now=SystemClock.elapsedRealtime()
        if(!autonomous || !movement || needs.energy<=3.1f || needs.tune<=3.1f ||
            !policy.available(Behavior.CUBE_PLAY,now)) return false
        val choice=cubePlay.choose(robot.cubeVision?.poses.orEmpty(),now,emotions.confidence) ?: return false
        robot.stop()
        policy.defer(Behavior.CUBE_PLAY,now+Behavior.CUBE_PLAY.cooldown)
        trace("Starting ${choice.trick.title} with observed cube ${choice.target}")
        cubeTrick(choice.trick,false,choice.target)
        return true
    }
    private suspend fun noticeItem(token: Long): Boolean {
        val item=interestingItem() ?: return false
        val now=SystemClock.elapsedRealtime()
        val selected=objectChoice?.takeIf { personalityEnabled && it.label==item.label && now-it.at in 0..4000 }
        if(selected==null && (now-lastItemReaction<9000 || now-(noticedItems[item.label] ?: -45000L)<45000)) return false
        objectChoice=null
        lastItemReaction=now
        noticedItems[item.label]=now
        val response=selected?.response ?: ObjectResponse.LOOK
        if(response==ObjectResponse.ROAM) return false
        robot.stop()
        describeActivity(if(response==ObjectResponse.CHEER) "Cheering at the ${item.label}" else "Looking at the ${item.label}")
        if(response==ObjectResponse.CHEER) robot.setLift(70f)
        else freeplaySound(VoiceIntent.CURIOUS)
        try {
            repeat(9) {
                if(!owns(token,ControlOwner.AUTONOMY) || !robot.telemetryFresh || robot.telemetry?.blocked!=false) return true
                val target=interestingItem()?.takeIf { it.label==item.label } ?: return true
                val x=(target.left+target.right)/2-.5f
                val y=(target.top+target.bottom)/2
                faceAt(if(response==ObjectResponse.CHEER) Mood.HAPPY else Mood.CURIOUS,x*2,1.08f,180)
                robot.setHead(((robot.telemetry?.headAngle ?: 0f)+(.5f-y)*.3f).coerceIn(-.25f,.6f))
                if(movement && robot.detection.navigationReady && kotlin.math.abs(x)>.10f)
                    robot.driveVelocity(0f,(-x*2.8f).coerceIn(-1.0f,1.0f))
                else robot.stop()
                delay(85)
            }
        } finally {
            if(owns(token,ControlOwner.AUTONOMY)) {
                robot.stop();robot.setHead(-.06f)
                if(response==ObjectResponse.CHEER) robot.setLift(RobotMotion.MIN_LIFT)
            }
        }
        return true
    }
    private fun play(behavior: Behavior) {
        runningBehavior=behavior
        if(behavior==Behavior.REST && movement && returnHomeToRest && (home.available(worldModel) || home.visuallyCalibrated) &&
            robot.telemetry?.onCharger==false && heldCubeId==null) {
            findHome();return
        }
        if(behavior==Behavior.POUNCE) { pounceOnMotion(false);return }
        if (behavior == Behavior.PLACE_CUBE) { cubeTrick(CubeTrick.PLACE,false);return }
        if (behavior == Behavior.IDENTIFY) { identifyCubes(); return }
        if(behavior==Behavior.PET) { reactToPet();return }
        if(behavior==Behavior.PEEKABOO) { peekaboo(false);return }
        if(behavior==Behavior.GUARD) { guardDog(false);return }
        if (behavior == Behavior.HAND) { reactToHand(); return }
        if(behavior==Behavior.CUBE_PLAY) {
            val choice=cubePlay.choose(robot.cubeVision?.poses.orEmpty(),SystemClock.elapsedRealtime(),emotions.confidence)
            if(choice!=null) cubeTrick(choice.trick,false,choice.target)
            else { policy.defer(Behavior.CUBE_PLAY,SystemClock.elapsedRealtime()+5000);trace("No eligible cube trick: "+robot.cubeVision?.poses.orEmpty().joinToString { "cube ${it.cubeId}: height=${it.robotPoint(center=true)?.height}, range=${it.forwardMm}, score=${it.confidence}" }) }
            return
        }
        if (behavior == Behavior.SONG) {
            val available = Song.entries.filter { it.unlockKey in care.unlocked }
            available.getOrNull((serial++ % available.size.coerceAtLeast(1)).coerceAtLeast(0))?.let { sing(it, false) }
            return
        }
        val token = lease.epoch
        activity = behavior.title
        detail = ""
        if (behavior == Behavior.INVITE) {
            val games=OriginalGame.entries.filter { robot.cubeIds.size>=it.cubes }
            invitation=when {
                needs.tune<35 -> "Tune Up"
                needs.energy<35 && robot.cubeIds.isNotEmpty() -> "Feeding"
                else -> games.getOrNull(serial++ % games.size.coerceAtLeast(1))?.title
            }
            invitedAt=SystemClock.elapsedRealtime()
            invitationTap=robot.tap?.second ?: 0L
            if(invitation!=null) emotions.event("SparkPending")
        }
        if (behavior == Behavior.GREET) {
            care.apply("SeeFace")
            emotions.event(if (robot.detection.familiar.isEmpty()) "InteractWithUnnamedFace" else "InteractWithNamedFace")
        }
        if (behavior == Behavior.CUBE) emotions.event("FoundObservedObject")
        trace("Selected ${behavior.name}: ${policy.explanation}")
        reaction = scope.launch {
            try {
            val mood = when (behavior) {
                Behavior.REST, Behavior.CHARGE -> Mood.SLEEPY
                Behavior.BORED -> Mood.SAD
                Behavior.GREET, Behavior.TAP -> Mood.HAPPY
                Behavior.INVITE -> Mood.EXCITED
                else -> restingExpression()
            }
            expression = mood
            robot.express(mood)
            // Every timeline shares this monotonic coroutine clock and lease.
            if (robot.telemetry?.blocked == false) {
                robot.setHead(when(behavior) { Behavior.REST -> -0.1f; Behavior.EXPLORE, Behavior.CUBE -> -0.12f; else -> 0.3f })
                if (behavior == Behavior.INVITE || behavior == Behavior.GREET) robot.setLift(if(behavior==Behavior.GREET) 76f else 60f)
            }
            when(behavior) {
                Behavior.GREET->performReaction(Reactions.greeting)
                Behavior.INVITE->performReaction(Reactions.invitation)
                Behavior.BORED->performReaction(Reactions.bored)
                Behavior.REST->performReaction(Reactions.rest)
                Behavior.CHARGE->vocal(VoiceIntent.CHARGING,mood,interrupt=false)
                Behavior.TAP->{
                    robot.tap?.first?.let { lookAtCube(it) }
                    vocal(VoiceIntent.GIGGLE,Mood.HAPPY)
                    robot.setLift(62f)
                    delay(380)
                    if(lease.valid(token,ControlOwner.AUTONOMY)) robot.setLift(RobotMotion.MIN_LIFT)
                }
                else->Unit
            }
            if (behavior == Behavior.GREET && !prefs.getBoolean("muted", false)) {
                robot.detection.takeIf { it.fresh }?.familiar?.firstOrNull()?.let { name ->
                    val frames = speech.synthesize(name, Mood.HAPPY)
                    awaitExpression()
                    if(frames.isNotEmpty() && lease.valid(token,ControlOwner.AUTONOMY) && robot.speakSamples(frames,priority=3)) emotions.event("GreetingSayName")
                }
            }
            delay(450)
            if (!lease.valid(token, ControlOwner.AUTONOMY)) return@launch
            if (behavior == Behavior.GREET) {
                try {
                    repeat(45) {
                        if(!lease.valid(token,ControlOwner.AUTONOMY)) return@launch
                        val face=robot.detection.takeIf { robot.cameraFresh && it.facesFresh }?.tracks?.firstOrNull()
                        if(face==null) { robot.stop();delay(100);return@repeat }
                        robot.setHead(((.5f-face.y)*.65f+.25f).coerceIn(-.15f,.65f))
                        followSocialTarget(face.x,face.width,.18f,robot.detection.faceAt)
                        delay(100)
                    }
                } finally { if(lease.valid(token,ControlOwner.AUTONOMY)) robot.stop() }
            }
            if(behavior==Behavior.MOTION) {
                emotions.event("MotionReact")
                robot.detection.takeIf { it.fresh }?.nearbyMotion?.let { seen ->
                    faceAt(Mood.CURIOUS,(seen.x-.5f)*2,1.05f,700)
                    robot.setHead(((.5f-seen.y)*.65f+.15f).coerceIn(-.15f,.6f))
                    robot.stop()
                    vocal(VoiceIntent.ANTICIPATION,Mood.CURIOUS)
                    robot.setLift(52f)
                    delay(450)
                    if(lease.valid(token,ControlOwner.AUTONOMY)) robot.setLift(32f)
                    trace("Responded to nearby image motion; no hand identity inferred")
                }
            }
            if (behavior == Behavior.CUBE && movement && robot.detection.fresh && robot.detection.navigationReady) {
                val cube=robot.cubeVision?.poses.orEmpty().filter { freshCube(it.cubeId)!=null }
                    .minByOrNull { kotlin.math.hypot(it.rightMm,it.forwardMm) }
                val state=robot.telemetry
                if(cube!=null && state!=null) {
                    val point=cube.robotPoint(center=true)
                    if(point!=null) {
                        val bearing=kotlin.math.atan2(point.right,point.forward)
                        faceAt(Mood.CURIOUS,(bearing/.55).toFloat().coerceIn(-1f,1f),1.08f,650)
                        freeplaySound(VoiceIntent.CURIOUS)
                        turnToward(state.heading-bearing,token)
                        if(lease.valid(token,ControlOwner.AUTONOMY) && freshCube(cube.cubeId)!=null) {
                            robot.setHead(-.18f)
                            policy.reconsider(Behavior.CUBE_PLAY)
                        }
                    }
                }
            }
            if (behavior == Behavior.LOOK && movement && heldCubeId==null && robot.cameraFresh && robot.detection.navigationReady) {
                val state=robot.telemetry
                if(state!=null) {
                    val side=if(serial++%2==0) -1 else 1
                    faceAt(Mood.CURIOUS,-side*.8f,1.05f,650)
                    robot.setHead(if(side<0) -.12f else .3f)
                    delay(200)
                    if(lease.valid(token,ControlOwner.AUTONOMY)) turnToward(state.heading+side*.55,token)
                }
            }
            if (behavior == Behavior.STRETCH) {
                describeActivity("Stretching to the full supported lift height")
                check(headTo(RobotMotion.MAX_HEAD)) { "Head did not reach its full stretch" }
                check(liftTo(RobotMotion.MAX_LIFT)) { "Lift did not reach its full stretch; check the lift feedback" }
                delay(450)
                check(liftTo(RobotMotion.MIN_LIFT)) { "Lift did not return after stretching" }
                check(headTo(-.1f)) { "Head did not return after stretching" }
            }
            if (behavior == Behavior.SEEK_CUBE && movement) {
                freeplaySound(VoiceIntent.CURIOUS)
                val cube=searchForCube()
                if(cube!=null) {
                    describeActivity("Found my cube Â· getting ready to play")
                    freeplaySound(VoiceIntent.DELIGHT,Mood.HAPPY)
                    emotions.event("FoundObservedObject")
                    if(startVisibleTrick()) return@launch
                    policy.reconsider(Behavior.CUBE)
                } else {
                    policy.defer(Behavior.SEEK_CUBE,SystemClock.elapsedRealtime()+20000)
                    policy.reconsider(Behavior.EXPLORE)
                    describeActivity("Trying another viewpoint to find my cubes")
                }
            }
            if (behavior == Behavior.EXPLORE && movement) {
                // Continue through bounded route changes rather than returning to
                // idle selection after every short scout or blocked heading.
                val sadStart=restingExpression()==Mood.SAD
                if(!sadStart) freeplaySound(VoiceIntent.ANTICIPATION)
                repeat(4) { leg ->
                if(!lease.valid(token,ControlOwner.AUTONOMY) || !robot.telemetryFresh || robot.telemetry?.blocked!=false) return@launch
                if(heldCubeId==null && (robot.telemetry?.liftHeight ?: 32f)>40f) {
                    check(liftTo(RobotMotion.MIN_LIFT)) { "Couldn't lower the empty lift before exploring" }
                }
                robot.setHead(-.06f)
                if(!robot.cameraFresh || !robot.detection.fresh || robot.cameraCalibration==null || !robot.detection.navigationReady) {
                    robot.stop()
                    detail="Waiting for a fresh camera view"
                    trace("Exploration held before turning: ${robot.visionStatus}")
                    policy.defer(Behavior.EXPLORE,SystemClock.elapsedRealtime()+5000)
                    return@launch
                }
                val initial=robot.telemetry ?: return@launch
                var heading=worldModel.explorationHeading(initial,SystemClock.elapsedRealtime())
                val initialError=kotlin.math.atan2(kotlin.math.sin(heading-initial.heading),kotlin.math.cos(heading-initial.heading))
                if(kotlin.math.abs(initialError)>.65 && !turnToward(heading,token)) {
                    trace("Exploration turn did not reach its heading")
                    policy.defer(Behavior.EXPLORE,SystemClock.elapsedRealtime()+5000)
                    return@launch
                }
                val origin=robot.telemetry ?: return@launch
                val end=SystemClock.elapsedRealtime()+12000
                var voicedProgress=0f
                var glanceUntil=0L
                var steerAt=0L
                var previousX=origin.x;var previousY=origin.y
                var progressAt=SystemClock.elapsedRealtime()
                var sadWalk=leg==0 && sadStart
                val sadWalkEnd=SystemClock.elapsedRealtime()+2400
                if(sadWalk) {
                    robot.setHead(-.22f)
                    faceAt(Mood.SAD,0f,.85f,2100)
                    freeplaySound(VoiceIntent.SIGH,Mood.SAD)
                } else if(leg==0) faceAt(Mood.CURIOUS,0f,1.15f,800)
                try {
                    while(SystemClock.elapsedRealtime()<end) {
                        if(!lease.valid(token,ControlOwner.AUTONOMY) || robot.telemetry?.blocked!=false) return@launch
                        val state=robot.telemetry ?: return@launch
                        val seen=robot.detection.takeIf { it.fresh }
                        if(seen==null || !robot.cameraFresh || robot.cameraCalibration==null || !robot.detection.navigationReady) {
                            detail="Waiting for a fresh camera view"
                            trace("Exploration held: fresh decoded camera observations required; ${robot.visionStatus}")
                            break
                        }
                        worldModel.observeObstacles(seen.obstacles,SystemClock.elapsedRealtime())
                        worldModel.observeGround(seen.ground,SystemClock.elapsedRealtime())
                        if(startVisibleTrick()) return@launch
                        preferredActivity?.takeIf { it.first!=Behavior.EXPLORE &&
                            SystemClock.elapsedRealtime()-it.second in 0..8000 && policy.available(it.first,SystemClock.elapsedRealtime()) }
                            ?.let { return@launch }
                        if(seen.depth?.nearbyMm!=null) {
                            worldModel.traversalFailed(state,SystemClock.elapsedRealtime())
                            trace("AI obstacle estimate blocked this route: ${seen.depth.nearbyMm.toInt()} mm; ${seen.depth.anchors} visual scale anchors")
                            freeplaySound(VoiceIntent.SURPRISE,Mood.SURPRISED)
                            break
                        }
                        if(worldModel.pathBlocked(state,SystemClock.elapsedRealtime())) {
                            worldModel.traversalFailed(state,SystemClock.elapsedRealtime())
                            emotions.event(if(leg<3) "DrivingActionFailedWithRetry" else "DrivingActionFailedWithAbort")
                            trace("Route blocked: ${worldModel.pathBlockReason}")
                            freeplaySound(if(leg%2==0) VoiceIntent.CONFUSED else VoiceIntent.SIGH)
                            break
                        }
                        // Raw quadrilaterals have no object identity or distance. Only measured
                        // cube poses and the obstacle map above can veto this route.
                        if(noticeItem(token)) {
                            progressAt=SystemClock.elapsedRealtime()
                            steerAt=0L
                            continue
                        }
                        val distanceFromStart=kotlin.math.hypot(state.x-origin.x,state.y-origin.y)
                        if(distanceFromStart>900f) break
                        if(sadWalk && SystemClock.elapsedRealtime()>=sadWalkEnd) {
                            sadWalk=false
                            robot.setHead(-.06f)
                            voicedProgress=distanceFromStart
                        }
                        if(!sadWalk && distanceFromStart-voicedProgress>=180f) {
                            voicedProgress=distanceFromStart
                            val glance=if((voicedProgress/180).toInt()%2==1) .13f else .04f
                            robot.setHead(glance)
                            glanceUntil=SystemClock.elapsedRealtime()+500
                            freeplaySound(if(leg%2==0) VoiceIntent.GIGGLE else VoiceIntent.DELIGHT,Mood.HAPPY)
                        }
                        if(glanceUntil!=0L && SystemClock.elapsedRealtime()>=glanceUntil) {
                            robot.setHead(-.06f)
                            glanceUntil=0L
                        }
                        if(kotlin.math.hypot(state.x-previousX,state.y-previousY)>3f) {
                            previousX=state.x;previousY=state.y;progressAt=SystemClock.elapsedRealtime()
                        }
                        if(SystemClock.elapsedRealtime()-progressAt>700) {
                            worldModel.traversalFailed(state,SystemClock.elapsedRealtime())
                            emotions.event("DrivingActionFailedWithAbort")
                            trace("No observed forward progress; choosing a different route next time")
                            break
                        }
                        activity=Behavior.EXPLORE.title
                        detail="Exploring with cliff and obstacle detection"
                        val now=SystemClock.elapsedRealtime()
                        if(now>=steerAt) {
                            heading=worldModel.explorationHeading(state,now)
                            steerAt=now+450
                        }
                        val error=kotlin.math.atan2(kotlin.math.sin(heading-state.heading),kotlin.math.cos(heading-state.heading))
                        if(kotlin.math.abs(error)>.85) {
                            robot.stop()
                            if(!turnToward(heading,token)) break
                            progressAt=SystemClock.elapsedRealtime()
                            continue
                        }
                        val speed=when {
                            seen.depth?.caution==true -> 40f
                            sadWalk -> RobotMotion.MAX_WHEEL_MMPS*.75f
                            else -> RobotMotion.MAX_WHEEL_MMPS
                        }
                        robot.driveVelocity(speed,(error*1.9).toFloat().coerceIn(-1.25f,1.25f))
                        delay(65)
                    }
                } finally { if(lease.valid(token,ControlOwner.AUTONOMY)) robot.stop() }
                robot.telemetry?.let {
                    if(lease.valid(token,ControlOwner.AUTONOMY) && robot.telemetryFresh && !it.blocked && kotlin.math.hypot(it.x-origin.x,it.y-origin.y)>=100f)
                        emotions.event("DrivingActionSucceeded")
                }
                if(leg<3 && lease.valid(token,ControlOwner.AUTONOMY)) {
                    describeActivity("Whatâ€™s over here? Â· finding another route")
                    freeplaySound(VoiceIntent.THINK)
                    delay(200)
                }
                }
            }
            if (behavior == Behavior.INVITE || behavior == Behavior.GREET) robot.setLift(32f)
            delay(500)
            if (lease.valid(token, ControlOwner.AUTONOMY)) { expression = restingExpression(); robot.express(expression) }
            delay(1000)
            } catch(cancelled: CancellationException) { throw cancelled }
            catch(failure: Exception) {
                if(lease.valid(token,ControlOwner.AUTONOMY)) {
                    robot.stop()
                    trace("${behavior.title} interrupted: ${failure.message ?: failure.javaClass.simpleName}")
                    detail=failure.message ?: "Activity interrupted"
                    activity="Freeplay - choosing another activity"
                    policy.defer(behavior,SystemClock.elapsedRealtime()+15000)
                }
            } finally { if(lease.valid(token,ControlOwner.AUTONOMY)) robot.stop() }
        }
    }
    private suspend fun turnToward(heading: Double,token: Long): Boolean {
        val deadline=SystemClock.elapsedRealtime()+3000
        try {
            while(SystemClock.elapsedRealtime()<deadline && lease.valid(token,ControlOwner.AUTONOMY)) {
                val state=robot.telemetry ?: return false
                if(state.blocked || !robot.telemetryFresh) return false
                val error=kotlin.math.atan2(kotlin.math.sin(heading-state.heading),kotlin.math.cos(heading-state.heading))
                if(kotlin.math.abs(error)<0.12) return true
                robot.driveVelocity(0f,(kotlin.math.sign(error)*(kotlin.math.abs(error)*3).coerceIn(.55,2.1)).toFloat());delay(65)
            }
        } finally { if(lease.valid(token,ControlOwner.AUTONOMY)) robot.stop() }
        return false
    }
    private fun visibleHand(): HandObservation? {
        val observation = robot.detection.takeIf { robot.cameraFresh && it.handsFresh }
        val current = observation?.hands?.firstOrNull { SystemClock.elapsedRealtime()-it.at in 0..650 }
        if(current!=null) lastSeenHand=current
        return lastSeenHand?.takeIf { SystemClock.elapsedRealtime()-it.at<1200 }
    }
    private fun reactToPet() {
        val observed=robot.observedPet ?: return
        lastPetReacted=observed.kind
        val token=lease.epoch
        activity=Behavior.PET.title
        reaction=scope.launch {
            robot.stop()
            vocal(if(observed.kind==PetKind.CAT) VoiceIntent.CAT else VoiceIntent.DOG,Mood.CURIOUS)
            val head=robot.telemetry?.headAngle ?: 0f
            try {
                robot.setHead((head+.07f).coerceIn(-.2f,.6f));robot.setLift(45f)
                delay(700)
                if(!lease.valid(token,ControlOwner.AUTONOMY)) return@launch
                robot.setLift(32f);robot.setHead(head)
                awaitExpression();delay(300)
            } finally { if(lease.valid(token,ControlOwner.AUTONOMY)) robot.setLift(32f) }
        }
    }
    private fun followSocialTarget(x: Float,size: Float,standOff: Float,observedAt: Long) {
        val now=SystemClock.elapsedRealtime()
        val state=robot.telemetry
        val vision=robot.detection
        if(!movement || heldCubeId!=null || state==null || state.blocked || !robot.telemetryFresh ||
            !robot.cameraFresh || !vision.fresh || !vision.navigationReady || now-observedAt !in 0..400) {
            robot.stop()
            return
        }
        val offset=x-.5f
        val yaw=if(kotlin.math.abs(offset)>.08f) (-offset*3.4f).coerceIn(-1.35f,1.35f) else 0f
        val forward=if(size in .035f..standOff && kotlin.math.abs(offset)<.20f &&
            vision.depth?.nearbyMm==null && vision.depth?.caution!=true &&
            !worldModel.pathBlocked(state,now,120.0)) {
            ((standOff-size)*420f).coerceIn(0f,65f)
        } else 0f
        if(forward==0f && yaw==0f) robot.stop() else robot.driveVelocity(forward,yaw)
    }
    private fun reactToHand() {
        val token=lease.take(ControlOwner.AUTONOMY)
        activity="Playing with your hand"
        trace("Responding to ${visibleHand()?.gesture}")
        reaction=scope.launch {
            try {
                expression=Mood.CURIOUS
                robot.express(expression)
                val initial=visibleHand()
                if(initial!=null) {
                    val sound=when(initial.gesture) {
                        HandGesture.FIST -> VoiceIntent.ANTICIPATION
                        HandGesture.POINT -> VoiceIntent.CURIOUS
                        HandGesture.VICTORY -> VoiceIntent.DELIGHT
                        HandGesture.OPEN_PALM -> VoiceIntent.GIGGLE
                        HandGesture.OTHER -> VoiceIntent.SURPRISE
                    }
                    vocal(sound,Mood.HAPPY)
                }
                if(initial!=null && initial.span>0.6f && movement) {
                    robot.stop()
                    faceAt(Mood.SURPRISED,(initial.x-.5f)*2,1.15f,500)
                }
                val initialPoke=robot.pokedAt
                var bumped=false
                var raisedHeight: Float?=null
                repeat(44) { frame ->
                    if(!lease.valid(token,ControlOwner.AUTONOMY)) return@launch
                    val hand=visibleHand() ?: return@launch
                    faceAt(Mood.CURIOUS,(hand.x-0.5f)*2,1.1f,150)
                    robot.setHead(((0.5f-hand.y)*0.7f+0.15f).coerceIn(-0.2f,0.6f))
                    if(frame==2) robot.setLift(if(hand.gesture==HandGesture.FIST) 58f else 76f)
                    if(hand.gesture==HandGesture.OPEN_PALM && frame==14) robot.setLift(82f)
                    if(frame==20) robot.setLift(RobotMotion.MIN_LIFT)
                    if(hand.gesture==HandGesture.FIST && frame in 3..7 && !bumped) {
                        val height=robot.telemetry?.liftHeight
                        if(height!=null && kotlin.math.abs(height-58f)<3) raisedHeight=height
                        val pushed=height!=null && raisedHeight?.let { kotlin.math.abs(height-it)>4 }==true
                        if(robot.pokedAt>initialPoke || pushed) {
                            bumped=true
                            care.apply("FistBump",freeplay=true)
                            vocal(VoiceIntent.LAUGH,Mood.HAPPY)
                        }
                    }
                    if(frame==8) robot.setLift(32f)
                    followSocialTarget(hand.x,hand.span,if(hand.gesture==HandGesture.FIST) 0f else .23f,hand.at)
                    delay(120)
                }
                expression=Mood.HAPPY;robot.express(expression)
            } finally {
                if(lease.valid(token,ControlOwner.AUTONOMY)) { robot.stop();robot.setLift(32f) }
            }
        }
    }
    fun lookAtCube(index: Int,duration: Long=550) {
        val pose=robot.cubeIds.getOrNull(index)?.let { freshCube(it) }
        val gaze=pose?.let { (kotlin.math.atan2(it.rightMm,it.forwardMm)*2).toFloat().coerceIn(-1f,1f) } ?: 0f
        faceAt(Mood.CURIOUS,gaze,1f,duration)
        pose?.let {
            val observedHead=it.observer?.headAngle ?: return@let
            robot.setHead((observedHead-kotlin.math.atan2(it.downMm,it.forwardMm).toFloat()).coerceIn(-.2f,.65f))
        }
    }
    fun faceAt(mood: Mood,gaze: Float,openness: Float=1f,duration: Long=500) {
        expression=mood;directedGaze=gaze.coerceIn(-1f,1f);directedOpenness=openness
        directedUntil=SystemClock.elapsedRealtime()+duration.coerceAtLeast(0)
        robot.faceFrame(mood,gaze,openness)
    }
    fun pronounceName(name: String) {
        if(!active || name !in robot.familiarFaces?.names.orEmpty()) return
        val token=lease.epoch;val owner=lease.owner
        voiceJob?.cancel()
        voiceJob=scope.launch {
            val frames=if(prefs.getBoolean("muted",false)) emptyList() else speech.synthesize(name,Mood.HAPPY)
            if(lease.valid(token,owner) && robot.telemetryFresh && robot.telemetry?.unsafe==false && frames.isNotEmpty()) {
                expression=Mood.HAPPY
                robot.express(expression)
                robot.speakSamples(frames,priority=3)
                emotions.event("GreetingSayName")
            }
        }
    }
    fun save() { care.save();emotions.save() }
    fun describeActivity(text: String) { detail = text; trace(text) }
    fun cue(mood: Mood, behavior: Behavior = Behavior.TAP) {
        val intent = when(mood) {
            Mood.SAD -> VoiceIntent.DISAPPOINTMENT
            Mood.SURPRISED -> VoiceIntent.SURPRISE
            Mood.ANGRY -> VoiceIntent.FRUSTRATION
            Mood.SLEEPY -> VoiceIntent.SIGH
            Mood.EXCITED -> VoiceIntent.DELIGHT
            else -> when(behavior) {
                Behavior.GREET -> VoiceIntent.GREETING
                Behavior.CUBE,Behavior.LOOK -> VoiceIntent.CURIOUS
                Behavior.REST -> VoiceIntent.SIGH
                else -> VoiceIntent.GIGGLE
            }
        }
        vocal(intent,mood)
    }
    internal fun freeplaySound(intent: VoiceIntent,mood: Mood=Mood.CURIOUS) {
        val now=SystemClock.elapsedRealtime()
        if(!autonomous || busy || !robot.telemetryFresh || robot.telemetry?.blocked!=false || prefs.getBoolean("muted",false) ||
            robot.speaking || voiceJob?.isActive==true || now-lastFreeplaySound<3500 || now-(freeplaySoundTimes[intent] ?: -20000L)<14000) return
        lastFreeplaySound=now;freeplaySoundTimes[intent]=now
        vocal(intent,mood,interrupt=false)
    }
    fun vocal(intent: VoiceIntent, mood: Mood = Mood.CURIOUS, interrupt: Boolean = true) {
        val priority=when(lease.owner) { ControlOwner.SAFETY->4;ControlOwner.ACTIVITY->2;else->1 }
        if(robot.audioPriority>priority || !interrupt && (voiceJob?.isActive==true || robot.speaking)) return
        expression=mood
        robot.express(mood)
        voiceJob?.cancel()
        val request=++voiceRequest
        vocalExpression=null;vocalStarted=0L
        val token=lease.epoch
        val owner=lease.owner
        voiceJob=scope.launch {
            val frames=if(prefs.getBoolean("muted",false)) emptyList() else
                withContext(Dispatchers.Default) { vocalize(intent,request.toInt()) }
            if(request!=voiceRequest || !lease.valid(token,owner)) return@launch
            val started: () -> Unit = {
                if(request==voiceRequest && lease.valid(token,owner)) {
                    vocalDuration=if(frames.isEmpty()) (intent.duration*1000).toLong() else frames.size*744L*1000/22050
                    vocalStarted=SystemClock.elapsedRealtime()
                    vocalExpression=intent
                }
            }
            if(frames.isEmpty()) started()
            else if(owner==ControlOwner.SAFETY) robot.safetySound(frames,interrupt=interrupt,onStarted=started)
            else robot.speakSamples(frames,interrupt=interrupt,priority=if(owner==ControlOwner.ACTIVITY) 2 else 1,onStarted=started)
        }
    }
    private suspend fun awaitExpression() {
        awaitVoiceStart()
        if(vocalExpression==null) return
        val remaining=vocalDuration-(SystemClock.elapsedRealtime()-vocalStarted)
        if(remaining>0) delay(remaining.coerceAtMost(3500))
    }
    fun departCharger() {
        if(movement && (!robot.cameraFresh || !robot.cameraPoseMatched || robot.cameraCalibration==null)) {
            describeActivity("Waiting for a fresh calibrated camera view before leaving the charger.");return
        }
        if(!active || !robot.telemetryFresh || robot.telemetry?.canWake!=true) {
            describeActivity("Departure unavailable: ${safetyReason()}");return
        }
        if(wakingUp && wakeStage!=WakeStage.WAITING_FOR_ROBOT) return
        resumeControl(movement, departing=true)
        val token=lease.epoch
        activity="Waking up";wakeStage=WakeStage.LOOKING_UP
        reaction=scope.launch {
            try {
                robot.setHead(.3f)
                check(lease.valid(token,ControlOwner.AUTONOMY)) { "Wake interrupted" }
                if(robot.telemetry?.onCharger==true) {
                    activity="Leaving charger";wakeStage=WakeStage.LEAVING_PAD
                    val origin=robot.telemetry ?: error("Robot state lost")
                    robot.leaveCharger();delay(100)
                    while(robot.departureInProgress) {
                        if(!lease.valid(token,ControlOwner.AUTONOMY)) throw CancellationException("Control changed")
                        val state=robot.telemetry ?: error("Departure state lost")
                        val yaw=kotlin.math.atan2(kotlin.math.sin((state.heading-origin.heading).toDouble()),kotlin.math.cos((state.heading-origin.heading).toDouble()))
                        check(robot.telemetryFresh) { "Departure stopped: telemetry is ${SystemClock.elapsedRealtime()-robot.telemetryAt} ms old" }
                        check(!state.pickedUp && !state.falling) { "Departure stopped: pickedUp=${state.pickedUp}, falling=${state.falling}" }
                        check(kotlin.math.abs(yaw)<.12) { "Departure drifted sideways; check the ramp" }
                        delay(40)
                    }
                    robot.stop();wakeStage=WakeStage.VERIFYING_FLOOR
                    val state=robot.telemetry ?: error("Departure state lost")
                    val distance=kotlin.math.hypot(state.x-origin.x,state.y-origin.y)
                    check(!state.onCharger && distance>=120f) { "Departure did not fully clear the pad. Put Cozmo back and check the ramp." }
                    var settled=0L
                    while(settled<800 && lease.valid(token,ControlOwner.AUTONOMY) && robot.telemetry?.cliff==true) { delay(40);settled+=40 }
                    check(robot.telemetryFresh && robot.telemetry?.unsafe==false) { "The floor sensors have not cleared. Check the pad and floor." }
                    trace("Straight departure measured ${distance.toInt()} mm; contacts and floor sensors clear")
                    emotions.event("DriveOffCharger")
                }
                if(!home.visuallyCalibrated && home.available(worldModel) && robot.cameraFresh) {
                    activity="Learning my charger";wakeStage=WakeStage.LEARNING_HOME
                    val heading=robot.telemetry?.heading?.toDouble()
                    if(heading!=null && turnToward(heading+kotlin.math.PI,token)) {
                        check(headTo(-.1f)) { "Couldn't look toward the charger" }
                        var elapsed=0L
                        while(elapsed<5000 && lease.valid(token,ControlOwner.AUTONOMY) && !home.visuallyCalibrated) { delay(100);elapsed+=100 }
                        if(lease.valid(token,ControlOwner.AUTONOMY)) check(turnToward(heading,token)) { "Charger learning turn did not complete" }
                    }
                    trace(if(home.visuallyCalibrated) "Charger sticker calibration saved" else "Charger sticker not visible for calibration")
                }
                wakeStage=WakeStage.READY;activity="Freeplay"
                trace("Wake and full-pad departure completed")
            } catch(cancelled: CancellationException) { throw cancelled }
            catch(failure: Exception) {
                if(lease.valid(token,ControlOwner.AUTONOMY)) {
                    pause(failure.message ?: "Wake interrupted")
                    wakeStage=WakeStage.FAILED
                }
            } finally {
                if(lease.valid(token,ControlOwner.AUTONOMY)) robot.stop()
            }
        }
    }
    private fun beginEdgeRetreat(origin: Telemetry,cliff: Boolean=true) {
        cancelActions(ControlOwner.SAFETY)
        autonomous=false;edgeRecovering=true
        if(cliff) { worldModel.observeCliff(origin);emotions.event("CliffReact") }
        else { worldModel.traversalFailed(origin,SystemClock.elapsedRealtime());emotions.event("DrivingActionFailedWithRetry") }
        val token=lease.epoch
        activity=if(cliff) "Backing away from an edge" else "Backing away from an obstacle"
        detail="Cancelled the old drive; backing up and choosing another way"
        trace("${if(cliff) "Cliff" else "Visual stall"}: cancelled previous motion; bounded reverse recovery requested")
        robot.enableControl(true)
        vocal(VoiceIntent.FEAR,Mood.SURPRISED)
        reaction=scope.launch {
            var recovered=false
            try {
                check(if(cliff) robot.retreatFromCliff() else robot.backAwayFromObstacle()) { "Reverse recovery rejected" }
                val retreatStarted=SystemClock.elapsedRealtime()
                val deadline=retreatStarted+1400
                var previousAt=0L;var clearFrames=0
                while(SystemClock.elapsedRealtime()<deadline && lease.valid(token,ControlOwner.SAFETY)) {
                    val state=robot.telemetry ?: break
                    check(robot.telemetryFresh && !state.pickedUp && !state.falling && !state.onCharger && (cliff || !state.cliff) && kotlin.math.abs(state.pitch)<.2f) { "Retreat interrupted by robot state" }
                    val yaw=kotlin.math.atan2(kotlin.math.sin((state.heading-origin.heading).toDouble()),kotlin.math.cos((state.heading-origin.heading).toDouble()))
                    check(kotlin.math.abs(yaw)<.15) { "Retreat heading changed" }
                    val back=-((state.x-origin.x)*kotlin.math.cos(origin.heading)+(state.y-origin.y)*kotlin.math.sin(origin.heading))
                    check(back>=-3) { "Unexpected forward movement during retreat" }
                    check(SystemClock.elapsedRealtime()-retreatStarted<600 || back>=2) { "No measured reverse progress" }
                    if(robot.telemetryAt!=previousAt) { previousAt=robot.telemetryAt;clearFrames=if(state.cliff) 0 else clearFrames+1 }
                    if(back>=25 && clearFrames>=3) { recovered=true;break }
                    if(back>=39) break
                    delay(30)
                }
            } catch(cancelled: CancellationException) { throw cancelled }
            catch(failure: Exception) { trace("Cliff recovery: ${failure.message}") }
            finally {
                edgeRecovering=false;safeForward.clear()
                if(lease.valid(token,ControlOwner.SAFETY)) {
                    robot.stop()
                    if(recovered && robot.telemetryFresh && robot.telemetry?.blocked==false) {
                        if(!cliff) {
                            val turnTarget=origin.heading+if(serial++%2==0) Math.PI/2 else -Math.PI/2
                            val turnEnd=SystemClock.elapsedRealtime()+2600
                            while(SystemClock.elapsedRealtime()<turnEnd && lease.valid(token,ControlOwner.SAFETY)) {
                                val state=robot.telemetry ?: break
                                if(!robot.telemetryFresh || state.blocked) break
                                val error=kotlin.math.atan2(kotlin.math.sin(turnTarget-state.heading),kotlin.math.cos(turnTarget-state.heading))
                                if(kotlin.math.abs(error)<.12) break
                                robot.driveVelocity(0f,(kotlin.math.sign(error)*(kotlin.math.abs(error)*2).coerceIn(.45,1.3)).toFloat());delay(50)
                            }
                            robot.stop()
                        }
                        if(lease.valid(token,ControlOwner.SAFETY) && robot.telemetryFresh && robot.telemetry?.blocked==false) {
                            trace("Reverse recovery measured; old route discarded; choosing a new Freeplay activity")
                            resume(movement)
                        } else { robot.enableControl(false);activity="Recovery paused by robot state" }

                    } else { robot.enableControl(false);activity=if(cliff) "Edge detected Â· move Cozmo to a safe spot and resume" else "Couldn't back away Â· free the wheels and resume";detail="Automatic retreat could not be confirmed" }
                }
            }
        }
    }
    private fun safetyReason(): String {
        val state = robot.telemetry ?: return "waiting for telemetry"
        return when {
            !robot.connected -> "connection lost"
            !robot.telemetryFresh -> "telemetry ${SystemClock.elapsedRealtime()-robot.telemetryAt} ms old"
            state.pickedUp -> "picked up"
            state.falling -> "fall detected"
            state.cliff -> "cliff sensor triggered"
            else -> "state flags 0x${state.flags.toString(16)}"
        }
    }
    private fun rejectActivity(reason: String) {
        describeActivity(reason)
        if(active && robot.connected && !robot.speaking) vocal(VoiceIntent.REFUSAL,Mood.SAD)
    }
    fun runActivity(title: String, sparkCost: Int = 0, block: suspend RobotSession.() -> Unit) {
        if (!active || robot.telemetry?.blocked != false || !robot.telemetryFresh) {
            rejectActivity("Place Cozmo on the floor, off the charger, and connect first."); return
        }
        if (title != "Find home" && title != "Tune Up" && title != CubeTrick.PLACE.title && (needs.tune <= 3.1f || needs.energy <= 3.1f && title != "Feeding")) {
            rejectActivity(if (needs.tune <= 3.1f) "Cozmo needs a Tune Up first." else "Cozmo needs a cube snack first."); return
        }
        if (!care.spend(sparkCost)) { rejectActivity("No Sparks left. Resume Freeplay and accept Cozmo's free invitations."); return }
        if(sparkCost>0) emotions.event("SparkPending")
        val rewardedActivity=sparkCost>0 || invitation==title
        val returnToFreeplay = autonomouslyEngaged
        takeover(ControlOwner.ACTIVITY)
        returnFromActivity=returnToFreeplay
        activity = title; detail = ""; invitation = null;lastAction=null
        val token = lease.epoch
        reaction = scope.launch {
            var uncertainLoad=false
            try {
                block()
                if(rewardedActivity) emotions.event("SuccessfulSpark")
                awaitExpression()
                lastAction = ActionOutcome.Completed(title)
            }
            catch (cancelled: CancellationException) { lastAction = ActionOutcome.Cancelled(title); throw cancelled }
            catch (failure: Exception) {
                if(!lease.valid(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
                lastAction = ActionOutcome.Failed(title, failure.message ?: "Activity interrupted")
                robot.stop()
                val failedAt=SystemClock.elapsedRealtime()
                val cubeActivity=CubeTrick.entries.any { it.title==title } || title in setOf("Feeding","Pounce on motion","Guard dog","Bouncer")
                if(cubeActivity) {
                    policy.defer(Behavior.CUBE_PLAY,failedAt+15000)
                    policy.defer(Behavior.PLACE_CUBE,failedAt+15000)
                    policy.defer(Behavior.IDENTIFY,failedAt+15000)
                    emotions.event("PickingOrPlacingActionFailedWithAbort")
                } else if(title=="Find home") {
                    policy.defer(Behavior.REST,failedAt+120000)
                    emotions.event("DrivingActionFailedWithAbort")
                }
                describeActivity(failure.message ?: "Activity interrupted")
                vocal(VoiceIntent.CONFUSED,Mood.SAD)
                uncertainLoad=heldCubeId!=null
                if(!uncertainLoad && lease.valid(token,ControlOwner.ACTIVITY) && robot.telemetryFresh && robot.telemetry?.blocked==false) {
                    robot.setLift(32f)
                    delay(550)
                }
                awaitExpression()
            }
            finally {
                if (lease.valid(token, ControlOwner.ACTIVITY)) {
                    robot.quiesce()
                    robot.cubeIds.indices.forEach { robot.lightCube(it, 0) }
                    activity = if(uncertainLoad) "Check the carried cube - movement paused" else "Activity ended - resume Freeplay"
                    save()
                    if(uncertainLoad) {
                        autonomous=false;returnFromActivity=false;robot.enableControl(false)
                        trace("Held cube recovery requires a confirmed placement or explicit user control")
                    } else if (returnToFreeplay) resume(movement)
                }
            }
        }
    }
    suspend fun waitUntil(timeout: Long, condition: () -> Boolean): Boolean = withTimeoutOrNull(timeout) {
        val token=lease.epoch
        val owner=lease.owner
        var reached=false
        while(!reached) {
            if(!lease.valid(token,owner)) throw CancellationException("Control changed")
            if(robot.telemetry?.unsafe!=false || !robot.telemetryFresh) error("Activity interrupted: ${safetyReason()}")
            reached=condition()
            if(!reached) delay(40)
        }
        true
    } ?: false
    var liftStatus by mutableStateOf("No lift action requested");private set
    suspend fun liftTo(height: Float): Boolean {
        val requestedAt=SystemClock.elapsedRealtime()
        val target=height.coerceIn(RobotMotion.MIN_LIFT,RobotMotion.MAX_LIFT)
        check(robot.setLift(target)) { "Lift command rejected: fresh safe telemetry and control ownership are required" }
        liftStatus="Moving lift to ${target.toInt()} mm"
        var stable=0;var observed=0L
        val reached=waitUntil(3500) {
            if(robot.telemetryAt>requestedAt && robot.telemetryAt!=observed) {
                observed=robot.telemetryAt
                stable=if(kotlin.math.abs((robot.telemetry?.liftHeight ?: -100f)-target)<2f) stable+1 else 0
            }
            stable>=3
        }
        val actual=robot.telemetry?.liftHeight?.toInt()?.toString() ?: "unknown"
        liftStatus=if(reached) "Lift reached $actual mm (target ${target.toInt()} mm)" else "Lift stopped at $actual mm; requested ${target.toInt()} mm"
        trace(liftStatus)
        return reached
    }
    suspend fun headTo(angle: Float): Boolean {
        val requestedAt=SystemClock.elapsedRealtime()
        val target=angle.coerceIn(RobotMotion.MIN_HEAD,RobotMotion.MAX_HEAD)
        check(robot.setHead(target)) { "Head command was rejected" }
        var stable=0;var observed=0L;var previous: Float?=null
        val reached=waitUntil(3000) {
            if(robot.telemetryAt>requestedAt && robot.telemetryAt!=observed) {
                observed=robot.telemetryAt
                val actual=robot.telemetry?.headAngle
                stable=if(actual!=null && kotlin.math.abs(actual-target)<.035f &&
                    previous?.let { kotlin.math.abs(actual-it)<.012f }==true) stable+1 else 0
                previous=actual
            }
            stable>=3
        }
        if(!reached) trace("Head target $target rad not reached: actual=${robot.telemetry?.headAngle}; state age=${SystemClock.elapsedRealtime()-robot.telemetryAt} ms; requested=${robot.lastHeadTarget}")
        return reached
    }
    fun sleep() {
        pause("Sleeping Â· resume Freeplay to wake")
        expression = Mood.SLEEPY
        robot.express(expression)
        val token=lease.epoch
        sleepJob=scope.launch {
            vocal(VoiceIntent.YAWN,Mood.SLEEPY)
            awaitExpression()
            if(lease.valid(token,ControlOwner.SAFETY) && active && robot.telemetryFresh && robot.telemetry?.unsafe==false) {
                vocal(VoiceIntent.SNORE,Mood.SLEEPY)
                awaitExpression()
            }
        }
    }
    fun acceptInvitation() {
        when(val requested=invitation) {
            "Tune Up" -> tuneUp()
            "Feeding" -> feed()
            else -> OriginalGame.entries.firstOrNull { it.title==requested }?.let { startGame(it) }
        }
    }
    fun openBonusBox() {
        if(care.boxes<=0) return
        val before=care.unlocked
        care.openBox()
        val song=Song.entries.firstOrNull { it.unlockKey in care.unlocked && it.unlockKey !in before }
        detail=if(song!=null) "Bonus box: 5 Sparks and ${song.title}" else "Bonus box: 5 Sparks"
        if(active && !busy) vocal(VoiceIntent.REWARD,Mood.EXCITED)
    }
    fun requestGame(name: String) {
        invitation=name;invitedAt=SystemClock.elapsedRealtime()
        invitationTap=robot.tap?.second ?: 0L
    }
    fun close() {
        pause("Disconnected")
        loop?.cancel(); loop = null; active = false; lastTick = 0
        heldCubeId=null
        home.invalidate("session disconnected")
        robot.disconnect()
        scope.launch { companion.close() }
    }
}
