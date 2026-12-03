package workshop.cozmo.arcade

import android.app.Application
import android.net.ConnectivityManager
import android.os.SystemClock
import androidx.compose.runtime.*
import kotlinx.coroutines.*

class WorkshopApplication : Application() {
    internal val session by lazy { RobotSession(this) }
}
internal class RobotSession(private val app: Application) {
    val robot = LiveRobot(app, app.getSystemService(ConnectivityManager::class.java))
    private val prefs = app.getSharedPreferences("workshop", 0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val policy = BehaviorPolicy()
    private val lease = ActionLease()
    private var loop: Job? = null
    private var reaction: Job? = null
    private var lastTick = 0L
    private var wakePending = false
    private var lastSave = 0L
    private var previousState: Telemetry? = null
    private var lastPoke = 0L
    private var lastDelocalized = 0L
    private var lastCubeMotion = 0L
    private var expression = Mood.CURIOUS
    private var lastEye = 0L
    private var lastOrientation = "upright"
    private var lastShake = 0L
    private var serial = 0
    private val worldModel = LocalWorld()
    var active by mutableStateOf(false); private set
    var autonomous by mutableStateOf(false); private set
    var movement by mutableStateOf(false); private set
    var activity by mutableStateOf("Paused"); private set
    val emotions = EmotionModel(app)
    private val speech by lazy { OfflineSpeech(app) }
    val care = CareProgress(app)
    val needs get() = care.needs
    var detail by mutableStateOf(""); private set
    var invitation by mutableStateOf<String?>(null); private set
    val busy get() = reaction?.isActive == true && lease.owner == ControlOwner.ACTIVITY
    internal val settings get() = prefs

    var lastObservation by mutableStateOf<ObservationEvent?>(null); private set
    var lastAction by mutableStateOf<ActionOutcome?>(null); private set
    private fun record(event: ObservationEvent) {
        lastObservation = event
        when(event) {
            is ObservationEvent.PickedUp, is ObservationEvent.PlacedDown, is ObservationEvent.LocalizationLost -> {
                worldModel.invalidate(); robot.cubeVision?.invalidate()
            }
            is ObservationEvent.CubeMoved -> Unit
        }
        trace(event.toString())
    }
    var traces by mutableStateOf<List<String>>(emptyList()); private set
    fun trace(message: String) { traces = (listOf("${SystemClock.elapsedRealtime()}: $message") + traces).take(80) }
    fun start() {
        if (active) {
            if (!robot.connected) { wakePending = true; robot.connect(); activity = "Reconnecting" }
            return
        }
        active = true
        wakePending = true
        robot.enableControl(false)
        robot.connect()
        activity = "Waking up"
        trace("Explicit session start; awaiting safe telemetry")
        loop = scope.launch {
            while (isActive) {
                val now = SystemClock.elapsedRealtime()
                emotions.tick(now)
                if (lastTick > 0 && robot.connected) care.elapsed(((now - lastTick) / 1000f).coerceAtMost(1f))
                lastTick = now
                val state = robot.telemetry
                if (state?.pickedUp == true && previousState?.pickedUp != true) {
                    record(ObservationEvent.PickedUp(now))
                    if (autonomous || busy) { pause("Picked up · resume when placed down"); cue(Mood.SURPRISED, Behavior.GREET) }
                } else if (state?.pickedUp == false && previousState?.pickedUp == true) {
                    record(ObservationEvent.PlacedDown(now)); cue(Mood.CURIOUS, Behavior.CUBE)
                }
                if (state?.falling == true && previousState?.falling != true) care.apply("Fall")
                if (robot.delocalizedAt > lastDelocalized) { lastDelocalized = robot.delocalizedAt; record(ObservationEvent.LocalizationLost(now)) }
                if (autonomous && robot.pokedAt > lastPoke) { lastPoke = robot.pokedAt; cue(Mood.SURPRISED) }
                if (autonomous && (robot.cubeMotion?.at ?: 0) > lastCubeMotion) {
                    lastCubeMotion = robot.cubeMotion!!.at
                    record(ObservationEvent.CubeMoved(robot.cubeMotion!!.objectId, now))
                    reaction?.cancel(); reaction = null
                    cue(Mood.CURIOUS, Behavior.CUBE)
                }
                if (state != null && robot.connected) {
                    val magnitude = kotlin.math.sqrt(state.accelX*state.accelX + state.accelY*state.accelY + state.accelZ*state.accelZ)
                    val orientation = when {
                        magnitude < 0.01f -> "upright"
                        state.accelZ < -0.65f*magnitude -> "upside down"
                        kotlin.math.abs(state.accelY) > 0.75f*magnitude -> "on my side"
                        state.pitch > 0.7f || state.pitch < -0.7f -> "on a slope"
                        else -> "upright"
                    }
                    if (orientation != lastOrientation && orientation != "upright" && (autonomous || busy)) {
                        pause("I'm $orientation · place me upright and resume")
                        cue(Mood.SURPRISED)
                    }
                    lastOrientation = orientation
                    val rotation = kotlin.math.sqrt(state.gyroX*state.gyroX + state.gyroY*state.gyroY + state.gyroZ*state.gyroZ)
                    if (state.pickedUp && rotation > 6 && now-lastShake > 5000) {
                        lastShake=now; care.apply("DizzySoft"); emotions.event("ReactToUnexpectedMovement"); cue(Mood.SURPRISED)
                    }
                }
                previousState = state
                if (wakePending && robot.connected && state?.unsafe == false && now - robot.telemetryAt in 0..299) {
                    wakePending = false
                    resume(false)
                    cue(Mood.HAPPY, Behavior.GREET)
                }
                val detection = robot.detection.takeIf { it.fresh }
                val world = WorldSnapshot(now, robot.connected, robot.telemetryAt,
                    state?.pickedUp == true, state?.unsafe == true, state?.charging == true,
                    state?.onCharger == true, detection?.faces ?: 0, detection?.familiar?.firstOrNull(),
                    robot.cubeIds.size, (robot.tap?.second ?: 0) / 1_000_000, robot.cubeVision?.poses?.any { now - it.at in 0..499 } == true, emotions.social, emotions.excitement)
                if ((autonomous || busy) && !world.safe) pause(if (world.pickedUp) "Picked up · resume when placed down" else "Safety pause · check robot and resume")
                if (world.safe) robot.cubeVision?.poses.orEmpty().forEach(worldModel::observe)
                if (autonomous && reaction?.isActive != true) {
                    policy.select(world, needs, movement)?.let { play(it) }
                }
                if (autonomous && now - lastEye > 120) {
                    val gaze = detection?.tracks?.firstOrNull()?.let { (it.x - 0.5f) * 2 } ?: kotlin.math.sin(now / 1700.0).toFloat() * 0.25f
                    val blink = if (now % 4300 < 170) 0.12f else 1f + 0.05f * kotlin.math.sin(now / 700.0).toFloat()
                    robot.faceFrame(expression, gaze, blink)
                    lastEye = now
                }
                if (now - lastSave > 15_000) { save(); lastSave = now }
                delay(100)
            }
        }
    }
    fun resume(allowMovement: Boolean = movement) {
        val state = robot.telemetry
        if (!active || !robot.connected || SystemClock.elapsedRealtime() - robot.telemetryAt !in 0..299 || state?.unsafe != false) {
            trace("Resume rejected: fresh, safe telemetry required"); return
        }
        cancelActions(ControlOwner.AUTONOMY)
        robot.enableControl(true)
        movement = allowMovement
        autonomous = true
        activity = "Freeplay"
        trace("Freeplay resumed; movement=$movement")
    }
    fun pause(reason: String = "Paused") {
        wakePending = false
        autonomous = false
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
        cancelActions(owner)
        robot.enableControl(true)
        activity = if (owner == ControlOwner.MANUAL) "Manual control" else "Activity control"
        trace(activity)
        return lease.epoch
    }
    private fun cancelActions(owner: ControlOwner) {
        lease.take(owner)
        reaction?.cancel(); reaction = null
        robot.quiesce()
        robot.cubeIds.indices.forEach { robot.lightCube(it, 0) }
    }
    private fun play(behavior: Behavior) {
        if (behavior == Behavior.CUBE_PLAY) { cubeTrick(CubeTrick.PICKUP, false); return }
        if (behavior == Behavior.SONG) {
            val available = Song.entries.filter { it.unlockKey in care.unlocked }
            available.getOrNull((serial++ % available.size.coerceAtLeast(1)).coerceAtLeast(0))?.let { sing(it, false) }
            return
        }
        val token = lease.epoch
        activity = behavior.title
        if (behavior == Behavior.INVITE) invitation = listOf("Quick Tap", "Memory Match", "Keepaway")[(SystemClock.elapsedRealtime() / 1000 % 3).toInt()]
        if (behavior == Behavior.GREET) {
            care.apply("SeeFace")
            emotions.event(if (robot.detection.familiar.isEmpty()) "InteractWithUnnamedFace" else "InteractWithNamedFace")
        }
        if (behavior == Behavior.CUBE) emotions.event("FoundObservedObject")
        trace("Selected ${behavior.name}")
        reaction = scope.launch {
            val mood = when (behavior) {
                Behavior.REST, Behavior.CHARGE -> Mood.SLEEPY
                Behavior.GREET, Behavior.TAP -> Mood.HAPPY
                Behavior.INVITE -> Mood.EXCITED
                else -> Mood.CURIOUS
            }
            expression = mood
            robot.express(mood)
            if (!prefs.getBoolean("muted", false)) robot.speakSamples(vocalize(behavior, ++serial))
            if (behavior == Behavior.GREET && !prefs.getBoolean("muted", false)) {
                robot.detection.takeIf { it.fresh }?.familiar?.firstOrNull()?.let { name ->
                    val frames = speech.synthesize(name, Mood.HAPPY)
                    if (frames.isNotEmpty() && lease.valid(token, ControlOwner.AUTONOMY)) robot.speakSamples(frames)
                }
            }
            // Every timeline shares this monotonic coroutine clock and lease.
            if (robot.telemetry?.blocked == false) robot.setHead(if (behavior == Behavior.REST) -0.1f else 0.3f)
            delay(450)
            if (!lease.valid(token, ControlOwner.AUTONOMY)) return@launch
            if (behavior == Behavior.EXPLORE && movement) {
                val initial = robot.telemetry ?: return@launch
                val end = SystemClock.elapsedRealtime() + 1800
                val turn = if (++serial % 3 == 0) 0 else if (serial % 2 == 0) 1 else -1
                var previousX = initial.x; var previousY = initial.y
                var progressAt = SystemClock.elapsedRealtime()
                while (SystemClock.elapsedRealtime() < end) {
                    if (!lease.valid(token, ControlOwner.AUTONOMY) || robot.telemetry?.blocked != false) return@launch
                    val state = robot.telemetry ?: return@launch
                    val seen = robot.detection.takeIf { it.fresh }
                    if (turn == 0 && (seen == null || seen.abruptChange)) { trace("Exploration interrupted by camera change or missing frame"); break }
                    if (turn == 0 && kotlin.math.hypot(state.x-initial.x,state.y-initial.y)>35f) break
                    if (turn == 0) {
                        if (kotlin.math.hypot(state.x-previousX,state.y-previousY)>2f) {
                            previousX=state.x;previousY=state.y;progressAt=SystemClock.elapsedRealtime()
                        }
                        if (SystemClock.elapsedRealtime()-progressAt>700) { trace("Exploration stopped: no odometry progress"); emotions.event("DrivingActionFailedWithAbort"); break }
                    } else if (SystemClock.elapsedRealtime()>end-1200) break
                    robot.drive(if(turn==0) 1 else 0,turn)
                    delay(80)
                }
                robot.stop()
            }
            delay(900)
            if (lease.valid(token, ControlOwner.AUTONOMY)) { expression = Mood.CURIOUS; robot.express(expression) }
            delay(1000)
        }
    }
    fun save() = care.save()
    fun describeActivity(text: String) { detail = text; trace(text) }
    fun cue(mood: Mood, behavior: Behavior = Behavior.TAP) {
        expression = mood
        robot.express(mood)
        if (!prefs.getBoolean("muted", false)) robot.safetySound(vocalize(when(mood) { Mood.SAD -> VoiceIntent.DISAPPOINTMENT; Mood.SURPRISED -> VoiceIntent.SURPRISE; Mood.ANGRY -> VoiceIntent.FRUSTRATION; else -> when(behavior) { Behavior.GREET -> VoiceIntent.GREETING; Behavior.CUBE -> VoiceIntent.CURIOUS; else -> VoiceIntent.GIGGLE } }, SystemClock.elapsedRealtime().toInt()))
    }
    fun runActivity(title: String, sparkCost: Int = 0, block: suspend RobotSession.() -> Unit) {
        if (!active || robot.telemetry?.blocked != false || SystemClock.elapsedRealtime() - robot.telemetryAt !in 0..299) {
            describeActivity("Place Cozmo on the floor, off the charger, and connect first."); return
        }
        if (title != "Tune Up" && (needs.tune <= 3.1f || needs.energy <= 3.1f && title != "Feeding")) {
            describeActivity(if (needs.tune <= 3.1f) "Cozmo needs a Tune Up first." else "Cozmo needs a cube snack first."); return
        }
        if (!care.spend(sparkCost)) { describeActivity("No Sparks left. Resume Freeplay and accept Cozmo's free invitations."); return }
        val returnToFreeplay = autonomous
        takeover(ControlOwner.ACTIVITY)
        activity = title; detail = ""; invitation = null
        val token = lease.epoch
        reaction = scope.launch {
            try { block(); lastAction = ActionOutcome.Completed(title) }
            catch (cancelled: CancellationException) { lastAction = ActionOutcome.Cancelled(title); throw cancelled }
            catch (failure: Exception) {
                lastAction = ActionOutcome.Failed(title, failure.message ?: "Activity interrupted")
                emotions.event("PickingOrPlacingActionFailedWithAbort"); describeActivity(failure.message ?: "Activity interrupted"); cue(Mood.SAD)
            }
            finally {
                if (lease.valid(token, ControlOwner.ACTIVITY)) {
                    robot.quiesce()
                    robot.cubeIds.indices.forEach { robot.lightCube(it, 0) }
                    activity = "Activity ended · resume Freeplay"
                    save()
                    if (returnToFreeplay) resume(movement)
                }
            }
        }
    }
    suspend fun waitUntil(timeout: Long, condition: () -> Boolean): Boolean = withTimeoutOrNull(timeout) {
        while (!condition()) {
            if (robot.telemetry?.unsafe != false || SystemClock.elapsedRealtime() - robot.telemetryAt !in 0..299) error("Robot state changed; activity stopped")
            delay(40)
        }
        true
    } ?: false
    suspend fun liftTo(height: Float): Boolean {
        robot.setLift(height)
        return waitUntil(2500) { kotlin.math.abs((robot.telemetry?.liftHeight ?: -100f) - height) < 3f }
    }
    suspend fun headTo(angle: Float): Boolean {
        robot.setHead(angle)
        return waitUntil(2500) { kotlin.math.abs((robot.telemetry?.headAngle ?: -10f) - angle) < 0.08f }
    }
    fun sleep() {
        pause("Sleeping · resume Freeplay to wake")
        expression = Mood.SLEEPY
        robot.express(expression)
        if (!prefs.getBoolean("muted", false)) robot.safetySound(vocalize(VoiceIntent.YAWN, ++serial))
    }
    fun requestGame(name: String) { invitation = name }
    fun close() {
        pause("Disconnected")
        loop?.cancel(); loop = null; active = false; lastTick = 0
        robot.disconnect()
    }
}
