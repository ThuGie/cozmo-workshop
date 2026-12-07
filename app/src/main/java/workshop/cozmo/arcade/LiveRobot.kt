package workshop.cozmo.arcade

import android.graphics.Bitmap
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicLong

// Firmware RobotState reports the arm angle. App actions use physical millimetres.
internal fun liftAngleToHeight(angle: Float): Float = 45f + 66f * kotlin.math.sin(angle)

internal data class Telemetry(
    val voltage: Float, val flags: Int, val x: Float, val y: Float, val heading: Float,
    val leftWheel: Float, val rightWheel: Float, val headAngle: Float, val liftHeight: Float,
    val pitch: Float = 0f, val accelX: Float = 0f, val accelY: Float = 0f, val accelZ: Float = 0f,
    val gyroX: Float = 0f, val gyroY: Float = 0f, val gyroZ: Float = 0f,
    val cliffRaw: List<Int> = emptyList(), val touch: Int = 0, val poseFrame: Int = 0, val poseOrigin: Int = 0
) {
    val onCharger get() = flags and 0x1000 != 0
    val canWake get() = !pickedUp && !falling && (onCharger || !cliff)
    val unsafe get() = flags and 0x4028 != 0
    val blocked get() = onCharger || unsafe
    val pickedUp get() = flags and 8 != 0
    val cliff get() = flags and 0x4000 != 0
    val falling get() = flags and 0x20 != 0
    val charging get() = flags and 0x2000 != 0
}

internal class LiveRobot(
    context: Context? = null,
    private val cameraEnabled: Boolean = true,
    private val openSocket: () -> DatagramSocket?
) {
    constructor(context: Context, manager: ConnectivityManager, cameraEnabled: Boolean = true) :
        this(context, cameraEnabled, { openCozmoSocket(manager,
            context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE!=0 &&
                android.os.Build.HARDWARE in setOf("ranchu","goldfish")) })
    private data class Command(val id: Int, val payload: ByteArray, val following: List<Command> = emptyList()) {
        fun packets() = listOf(this) + following
        fun contains(id: Int) = this.id == id || following.any { it.id == id }
        fun containsMotion() = packets().any { it.id in setOf(Wire.WHEELS,0x36,0x37) }
        fun stopped() = Command(Wire.STOP,byteArrayOf(),List(following.size) { Command(Wire.STOP,byteArrayOf()) })
    }
    private data class Drive(
        val forward: Float, val turn: Float, val until: Long,
        val chargerOrigin: Pair<Float, Float>? = null,
        val contactsClearedAt: Pair<Float, Float>? = null,
        val speed: Float = 90f, val acceleration: Float=220f,
        val retreatOrigin: Telemetry?=null
    )
    private data class Sent(val sequence: Int, val command: Command, val at: Long, val lastSequence: Int = sequence)

    private val networkManager=context?.getSystemService(ConnectivityManager::class.java)
    private val hostBridgeAllowed=context?.let {
        it.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE!=0 &&
            android.os.Build.HARDWARE in setOf("ranchu","goldfish")
    } == true
    private val soundSettings=context?.getSharedPreferences("workshop",0)
    private val cameraPreference=soundSettings?.getBoolean("sharp-camera",false) ?: false
    private val monochrome get()=sharpCamera && !colorOverride
    fun preferDetailedVision(@Suppress("UNUSED_PARAMETER") enabled: Boolean) {
        if(connected) offer(0x66,byteArrayOf(if(monochrome) 0 else 1))
    }
    var sharpCamera by mutableStateOf(cameraPreference); private set
    fun useSharpCamera(enabled: Boolean) {
        sharpCamera=enabled;soundSettings?.edit()?.putBoolean("sharp-camera",enabled)?.apply()
        if(connected) offer(0x66,byteArrayOf(if(monochrome) 0 else 1))
    }
    @Volatile private var colorOverride=false
    fun trackLight(enabled: Boolean) {
        colorOverride=enabled;vision.lightTracking=enabled
        if(connected) offer(0x66,byteArrayOf(if(monochrome) 0 else 1))
    }
    val lightSpot get()=vision.spot
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val drive = AtomicReference<Drive?>()
    private val commands = ConcurrentLinkedQueue<Command>()
    private val retryCameraRequested=java.util.concurrent.atomic.AtomicBoolean(false)
    fun retryCamera() { if(connected && cameraEnabled) retryCameraRequested.set(true) }
    private class Playback(val frames: List<ByteArray>, val priority: Int, val onStarted: (() -> Unit)? = null): Iterator<ByteArray> {
        @Volatile private var index=0
        override fun hasNext()=index<frames.size
        override fun next(): ByteArray {
            if(index==0) onStarted?.invoke()
            return frames[index++]
        }
    }
    private val audio = AtomicReference<Playback?>()
    private val audioEpoch=AtomicLong()
    private val generatedSound=AtomicReference<Job?>()
    @Volatile private var animatedFaceAt=0L
    private var renderedFace: FaceParameters?=null
    private val desiredFace = AtomicReference(Mood.HAPPY)
    private val colors = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    private val cubePatterns=java.util.concurrent.ConcurrentHashMap<Int,List<Int>>()
    private val vision = FastVision(scope, context)
    val cubeVision get() = vision.cubes
    fun observeCarriedCube(id: Int?) { vision.carriedCubeId=id }
    val chargerObservation get()=vision.charger?.observation?.takeIf { now()-it.at in 0..650 }
    val chargerVisionStatus get()=vision.charger?.status ?: "Charger vision unavailable"
    val handVisionStatus get() = vision.handStatus
    val visionStatus get() = vision.status
    val visualStallAt get()=vision.odometryDisagreementAt
    val observedPet get()=vision.pet
    fun invalidateTracking() { vision.clear();cameraPoseMatched=false }
    private val cubeTypes = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    fun cubeType(id: Int) = cubeTypes[id]
    val familiarFaces get() = vision.people
    val sceneLabels get() = vision.labels
    val groundedSceneLabels get() = vision.freshLabels
    @Volatile private var running = false
    @Volatile private var motorReady = false
    @Volatile private var stopRequested = false
    val detection get() = vision.result
    val objectVisionStatus get()=vision.objectStatus
    val depthVisionStatus get()=vision.depthStatus
    var status by mutableStateOf("Disconnected")
        private set
    var connected by mutableStateOf(false)
        private set
    @Volatile var telemetryAt: Long = 0L
        private set
    var telemetry by mutableStateOf<Telemetry?>(null)
        private set
    var cubeLightAcknowledgements by mutableStateOf(0)
        private set
    var audioFramesSent by mutableStateOf(0)
        private set
    var audioFramesPlayed by mutableStateOf(0)
        private set
    var cameraPoseMatched by mutableStateOf(false);private set
    var cameraPoseStatus by mutableStateOf("Waiting for camera and robot states");private set
    var robotClock by mutableStateOf(0L);private set
    var cameraClock by mutableStateOf(0L);private set
    var cameraRecovery by mutableStateOf("Waiting for camera stream");private set
    var cameraDecoderStatus by mutableStateOf("No camera chunks");private set
    val cameraReadiness get()=when {
        !cameraEnabled->"Camera disabled"
        cameraPackets==0->"No camera packets received"
        decodedCameraFrames==0->"Camera packets received but no image decoded"
        !cameraFresh->"Camera images stopped arriving"
        cameraCalibration==null->"Camera live; factory calibration has not arrived"
        !cameraPoseMatched->"Camera live; ${cameraPoseStatus.lowercase()}"
        else->"Camera ready"
    }
    var cameraExposureStatus by mutableStateOf("Waiting for metering");private set
    var cameraSourceSize by mutableStateOf("Waiting for image");private set
    var lastCameraDecodeMs=0L;private set
    var cameraPackets by mutableStateOf(0); private set
    var decodedCameraFrames by mutableStateOf(0); private set
    var cameraImageAt by mutableStateOf(0L); private set
    val cameraFresh get()=cameraImageAt>0 && now()-cameraImageAt in 0..650
    var image by mutableStateOf<Bitmap?>(null)
        private set
    var discoveredCubes by mutableStateOf(0)
        private set
    var rememberedCubes by mutableStateOf(0)
        private set
    var cubeIds by mutableStateOf<List<Int>>(emptyList())
        private set
    var tapEvents by mutableStateOf(0)
        private set
    var tapIntensity by mutableStateOf<Int?>(null)
        private set
    var tap by mutableStateOf<Pair<Int, Long>?>(null)
        private set

    private val tapHistory=java.util.ArrayDeque<Pair<Int,Long>>()
    fun firstTapAfter(after: Long, allowed: Set<Int>? = null): Pair<Int,Long>? = synchronized(tapHistory) {
        tapHistory.firstOrNull { it.second>after && (allowed==null || it.first in allowed) }
    }
    var connecting by mutableStateOf(false)
        private set

    fun connect() {
        if (job?.isCompleted == false) return
        connecting = true
        status = "Connecting to Cozmo…"
        synchronized(tapHistory) { tapHistory.clear() }
        tap=null
        cubeMotion=null;cubeMovements=emptyMap()
        stopRequested = false
        commands.clear()
        running = true
        job = scope.launch {
            try {
                val socket = openSocket()
                if (socket == null) {
                    status = "Join Cozmo’s Wi-Fi in Android Settings."
                    return@launch
                }
                socket.use {
                    it.soTimeout = 28
                    exchange(it)
                }
            } catch (failure: java.io.IOException) {
                status = "Robot connection interrupted: ${failure.localizedMessage ?: failure.javaClass.simpleName}"
            } catch (_: SecurityException) {
                status = "Android denied access to Cozmo’s Wi-Fi."
            } finally {
                connecting = false
                running = false
                motorReady = false
                connected = false
                telemetry = null
                telemetryAt = 0L
                cameraCalibration = null
                cubeMotion = null
                image = null
                cameraPackets=0;decodedCameraFrames=0;cameraImageAt=0L;cameraPoseMatched=false;cameraSourceSize="Waiting for image"
                cameraPoseStatus="Waiting for camera and robot states";cameraRecovery="Waiting for camera stream";robotClock=0;cameraClock=0
                audioFramesPlayed = 0
                cubeLightAcknowledgements = 0
                audioFramesSent = 0
                vision.clear()
                cubeIds = emptyList()
                discoveredCubes = 0
                rememberedCubes = 0
                colors.clear();cubePatterns.clear()
                tap = null
                tapEvents = 0
                tapIntensity = null
                drive.set(null)
                audio.set(null)
                commands.clear()
            }
        }
    }

    var cameraCalibration by mutableStateOf<CameraCalibration?>(null)
        private set
    var cubeMotion by mutableStateOf<CubeMotion?>(null)
        private set
    @Volatile var cubeMovements: Map<Int,CubeMotion> = emptyMap(); private set
    fun lastCubeMovement(id: Int)=cubeMovements[id]
    private fun recordCubeMotion(event: CubeMotion) {
        cubeMotion=event
        cubeMovements=(cubeMovements.filterKeys { it in cubeIds } + (event.objectId to event))
    }
    var delocalizedAt by mutableStateOf(0L)
        private set
    var pokedAt by mutableStateOf(0L)
        private set

    fun discoverCubes() {
        if (!connected) return
        offer(0x0a, byteArrayOf(1))
        offer(0x81, little(12).putInt(0x00197000).putInt(28).put(0).put(0).putShort(0).array())
    }

    fun disconnect() {
        running = false
        quiesce()
    }

    fun close() {
        disconnect()
        job?.invokeOnCompletion { vision.close(); scope.cancel() } ?: run { vision.close(); scope.cancel() }
    }

    @Volatile private var controlEnabled = true
    fun enableControl(enabled: Boolean) {
        controlEnabled = enabled
        if (!enabled) quiesce()
    }

    val telemetryFresh: Boolean get() {
        val at = telemetryAt
        return at > 0 && now() - at in 0..299
    }
    val departureInProgress: Boolean get() {
        val request = drive.get() ?: return false
        val origin = request.chargerOrigin ?: return false
        val state = telemetry ?: return false
        val clear = request.contactsClearedAt
        return request.until > now() && kotlin.math.hypot(state.x-origin.first,state.y-origin.second) < 180f &&
            (clear == null || kotlin.math.hypot(state.x-clear.first,state.y-clear.second) < 130f)
    }
    fun drive(forward: Int, turn: Int, speedMmps: Float = if (forward == 0) 48f else 100f) {
        if (!controlEnabled || !telemetryFresh || telemetry?.unsafe != false || telemetry?.onCharger != false) return
        drive.set(Drive(forward.coerceIn(-1, 1).toFloat(), turn.coerceIn(-1, 1).toFloat(), now() + 225, speed = speedMmps.coerceIn(10f,RobotMotion.MAX_WHEEL_MMPS)))
    }

    fun driveVelocity(forwardMmps: Float,yawRadps: Float) {
        if(!forwardMmps.isFinite() || !yawRadps.isFinite() || !controlEnabled || !telemetryFresh || telemetry?.blocked!=false) return
        val angular=yawRadps.coerceIn(-4f,4f)*RobotMotion.TRACK_MM/2
        val linear=forwardMmps.coerceIn(-RobotMotion.MAX_WHEEL_MMPS,RobotMotion.MAX_WHEEL_MMPS)
        val scale=maxOf(kotlin.math.abs(linear-angular),kotlin.math.abs(linear+angular),1f)
        val speed=scale.coerceAtMost(RobotMotion.MAX_WHEEL_MMPS)
        drive.set(Drive(linear/scale,angular/scale,now()+225,speed=speed))
    }

    /** Reverse-only exception; firmware cliff stopping stays enabled. */
    internal fun retreatFromCliff(): Boolean {
        val state=telemetry ?: return false
        if(!controlEnabled || !telemetryFresh || !state.cliff || state.onCharger || state.pickedUp || state.falling || kotlin.math.abs(state.pitch)>.2f) return false
        drive.set(Drive(-1f,0f,now()+1400,speed=60f,acceleration=150f,retreatOrigin=state))
        return true
    }
    internal fun backAwayFromObstacle(): Boolean {
        val state=telemetry ?: return false
        if(!controlEnabled || !telemetryFresh || state.blocked || kotlin.math.abs(state.pitch)>.2f) return false
        drive.set(Drive(-1f,0f,now()+1400,speed=60f,acceleration=150f,retreatOrigin=state))
        return true
    }
    fun leaveCharger() {
        val state = telemetry ?: return
        if (!controlEnabled || !connected || !telemetryFresh || !state.onCharger || !state.canWake) return
        // The known charger ramp crosses the cliff threshold before the treads
        // clear it. Scope this exception to a bounded departure from contacts.
        offer(0x60, byteArrayOf(0))
        drive.set(Drive(1f, 0f, now() + 7500, chargerOrigin = state.x to state.y, speed = 40f, acceleration=160f))
    }

    fun quiesce() {
        if(colorOverride) trackLight(false)
        audioEpoch.incrementAndGet()
        generatedSound.getAndSet(null)?.cancel()
        audio.set(null)
        stop()
        restoreBackpack()
    }

    fun stop() {
        val previous = drive.getAndSet(null)
        if (previous?.chargerOrigin != null) offer(0x60, byteArrayOf(1))
        stopRequested = true
        commands.removeIf { it.id in setOf(0x36, 0x37) }
    }

    fun perform(gesture: Gesture) {
        when (gesture) {
            Gesture.NOD -> setHead(if ((telemetry?.flags ?: 0) and 8 == 0) 0.30f else 0f)
            Gesture.LIFT -> setLift(55f)
            Gesture.SMILE -> express(Mood.HAPPY)
            Gesture.BEEP -> speakChirp(Mood.CURIOUS)
        }
    }

    var lastHeadTarget: Float?=null;private set
    fun setHead(angle: Float): Boolean {
        if(!angle.isFinite()) return false
        val target=angle.coerceIn(RobotMotion.MIN_HEAD,RobotMotion.MAX_HEAD)
        if(controlEnabled && telemetryFresh && telemetry?.blocked==false && lastHeadTarget?.let { kotlin.math.abs(it-target)<.012f }==true &&
            telemetry?.headAngle?.let { kotlin.math.abs(it-target)<.035f }==true) return true
        val accepted=position(0x37,target)
        if(accepted) lastHeadTarget=target
        return accepted
    }
    var lastLiftTarget by mutableStateOf<Float?>(null);private set
    fun setLift(height: Float): Boolean {
        if(!height.isFinite()) return false
        val target=height.coerceIn(RobotMotion.MIN_LIFT,RobotMotion.MAX_LIFT)
        val accepted=position(0x36,target)
        if(accepted) lastLiftTarget=target
        return accepted
    }

    private fun position(id: Int, goal: Float): Boolean {
        if(!goal.isFinite() || !controlEnabled || !telemetryFresh || telemetry?.unsafe!=false) return false
        return offer(id,little(17).putFloat(goal).putFloat(if(id==0x37) 1.6f else 3f).putFloat(if(id==0x37) 5f else 14f)
            .putFloat(0f).put(0).array())
    }

    fun express(mood: Mood) {
        if (!connected) return
        desiredFace.set(mood)
        faceFrame(ProceduralEyes.profile(mood),0f,1f)
    }

    fun faceFrame(mood: Mood, gaze: Float, openness: Float) {
        if (!connected) return
        faceFrame(ProceduralEyes.profile(mood),gaze,openness)
    }

    fun vocalFaceFrame(intent: VoiceIntent,seconds: Float,gaze: Float,openness: Float) =
        faceFrame(ProceduralEyes.vocalFrame(intent,seconds),gaze,openness,intent,seconds)

    @Synchronized fun faceFrame(parameters: FaceParameters, gaze: Float, openness: Float, effect: VoiceIntent? = null, seconds: Float = 0f) {
        if (!connected) return
        val at=now()
        val factor=if(at-animatedFaceAt>300) 1f else (1-kotlin.math.exp(-(at-animatedFaceAt).coerceAtLeast(1)/85.0)).toFloat()
        val shape=renderedFace?.let { ProceduralEyes.blend(it,parameters,factor) } ?: parameters
        renderedFace=shape;animatedFaceAt=at
        val pixels=ProceduralEyes.render(shape,gaze,openness)
        if(effect!=null) ProceduralEyes.overlay(pixels,effect,seconds)
        val face = encodeDisplayFrame(pixels)
        if (face.size <= 188) offer(0x97, little(face.size + 2).putShort(face.size.toShort()).put(face).array())
    }

    fun setSpeakerVolume(percent: Int) {
        val level=if(soundSettings?.getBoolean("muted",false)==true) 0 else percent.coerceIn(0,100)
        if (connected) offer(0x64, little(2).putShort((level * 65535 / 100).toShort()).array())
    }

    fun refreshAudioSettings() {
        if(soundSettings?.getBoolean("muted",false)==true) audio.set(null)
        setSpeakerVolume(soundSettings?.getInt("robot-volume",85) ?: 85)
    }

    fun speakChirp(mood: Mood) = generateSound { chirp(mood) }

    fun playCue(cue: SoundCue) = generateSound { cue.frames() }

    private fun generateSound(render: () -> List<ByteArray>) {
        if(!connected || !controlEnabled || soundSettings?.getBoolean("muted",false)==true) return
        val epoch=audioEpoch.get()
        val next=scope.launch(Dispatchers.Default) {
            val frames=render()
            if(isActive && audioEpoch.get()==epoch) speakSamples(frames)
        }
        generatedSound.getAndSet(next)?.cancel()
    }

    val speaking get() = audio.get()?.hasNext() == true
    val audioPriority get()=audio.get()?.takeIf { it.hasNext() }?.priority ?: -1
    fun speakSamples(frames: List<ByteArray>, interrupt: Boolean = true, priority: Int = 2, onStarted: (() -> Unit)? = null): Boolean {
        if(!connected || !controlEnabled) return false
        return offerAudio(frames,interrupt,priority,onStarted)
    }
    fun safetySound(frames: List<ByteArray>, interrupt: Boolean = true, onStarted: (() -> Unit)? = null): Boolean {
        if(!connected) return false
        return offerAudio(frames,interrupt,4,onStarted)
    }
    private fun offerAudio(frames: List<ByteArray>, interrupt: Boolean, priority: Int, onStarted: (() -> Unit)? = null): Boolean {
        if(frames.isEmpty() || soundSettings?.getBoolean("muted",false)==true) return false
        val next=Playback(frames,priority,onStarted)
        while(true) {
            val current=audio.get()
            if(current?.hasNext()==true && (!interrupt || current.priority>priority)) return false
            if(audio.compareAndSet(current,next)) return true
        }
    }

    fun backpack(rgb: Int) {
        if(!connected) return
        val color=((rgb shr 8) and 0xf800) or ((rgb shr 5) and 0x07e0) or ((rgb shr 3) and 31)
        val packet=little(10)
        repeat(5) { packet.putShort(color.toShort()) }
        offer(0x98,packet.array())
    }
    fun restoreBackpack() = backpack(if(telemetry?.charging==true) 0x20b050 else if(telemetry?.onCharger==true) 0x206030 else 0)

    fun lightCube(index: Int,rgb: Int)=lightCubePattern(index,List(4) { rgb })
    fun lightCubePattern(index: Int,pattern: List<Int>) {
        if(pattern.size!=4 || !connected) return
        val objectId=cubeIds.getOrNull(index) ?: return
        val immutable=pattern.toList()
        if(cubePatterns.put(objectId,immutable)==immutable) return
        colors[objectId]=pattern.first()
        val lights=little(40)
        for(rgb in pattern) {
            val color=((rgb shr 8) and 0xf800) or ((rgb shr 5) and 0x07e0) or ((rgb shr 3) and 31)
            lights.putShort(color.toShort()).putShort(0).put(255.toByte()).put(0).put(0).put(0).putShort(0)
        }
        offer(0x10,little(5).putInt(objectId).put(0).array())
        offer(0x04,lights.array())
    }

    private fun offer(id: Int, data: ByteArray = byteArrayOf()): Boolean {
        if (id in setOf(0x97,0x98,0x36,0x37)) commands.removeIf { it.id == id }
        if(commands.size>=60) return false
        return commands.add(Command(id,data))
    }

    private fun exchange(socket: DatagramSocket) {
        val camera = CameraAssembler()
        val cameraPoses=CameraPoseHistory()
        val buffer = DatagramPacket(ByteArray(4096), 4096)
        var sequence = 1
        var expected = 1
        var ack = 0
        var pending: Sent? = null
        var lastNetworkCheck = 0L
        var lastHeard = now()
        var lastState = 0L
        var lastReset = 0L
        var lastPing = 0L
        var counter = 0
        var lastDrive = 0L
        var nextSound = 0L
        var soundActive = false
        var lastFace = 0L
        var lastBlink = 0L
        var blinkUntil = 0L
        var moving = false
        var sendStop = false
        var firmwareSeen = false
        var firmware = ""
        var propSlots = false
        var accessoryRadio = false
        var radioRetryFrames = 0
        var cameraRequestAt=0L
        var cameraAttempts=0
        var exposureAt=0L
        var exposureMs=16
        var cameraGain=1f
        val start = now()
        val waiting = mutableMapOf<Int, WirePacket>()
        val devices = mutableMapOf<Int, Long>()
        val seenCubes = mutableSetOf<Int>()
        val lastTapTimes = mutableMapOf<Int, Int>()
        val savedCubes = mutableMapOf<Int, Int>()

        fun connectCube(factoryId: Int, slot: Int) {
            if (cubeIds.size < 3 && now() - (devices[factoryId] ?: -10000L) > 2500) {
                devices[factoryId] = now()
                // The stock 2457 engine uses SetPropSlot. Older firmware uses ObjectConnect.
                val argument = if (propSlots) slot else 1
                offer(0x05, little(5).putInt(factoryId).put(argument.toByte()).array())
            }
        }

        fun send(data: ByteArray) = socket.send(DatagramPacket(data, data.size))
        fun sendCommand(command: Command, seq: Int): Int {
            val packets=command.packets()
            if(packets.size==1) { send(Wire.command(seq,ack,command.id,command.payload));return seq }
            var last=seq
            repeat(packets.size-1) { last=Wire.next(last) }
            val payload=little(packets.sumOf { it.payload.size+4 })
            for(packet in packets) payload.put(4).putShort((packet.payload.size+1).toShort()).put(packet.id.toByte()).put(packet.payload)
            val bytes=Wire.frame(7,seq,ack,payload.array())
            bytes[10]=(last and 255).toByte();bytes[11]=(last ushr 8).toByte()
            send(bytes)
            return last
        }
        fun soundCommand(): Command? {
            val time=SystemClock.elapsedRealtimeNanos()
            if(time<nextSound) return null
            val sound=audio.get()
            if(sound?.hasNext()==true) {
                val cadence=33_741_496L // 744 samples at 22050 Hz
                nextSound=if(!soundActive || time-nextSound>100_000_000L) time+cadence else nextSound+cadence
                soundActive=true;audioFramesSent++
                return Command(0x8e,sound.next())
            }
            if(soundActive) { soundActive=false;nextSound=0;return Command(0x8f,byteArrayOf()) }
            return null
        }
        fun message(packet: WirePacket) {
            when {
                packet.kind == 2 -> {
                    connected = true
                    status = "Connected · reading firmware"
                }
                packet.kind == 3 -> running = false
                packet.id == 0xee && !firmwareSeen -> {
                    firmwareSeen = true
                    val text = packet.data.decodeToString()
                    val json = text.indexOf('{').takeIf { it >= 0 }?.let { offset ->
                        runCatching { JSONObject(text.substring(offset, text.lastIndexOf('}') + 1)) }.getOrNull()
                    }
                    val version = json?.optInt("version", -1) ?: -1
                    if (version < 2381 || json?.optString("build") == "FACTORY") {
                        status = "Unsupported firmware (${if (version < 0) "unknown" else version})."
                        running = false
                        return
                    }
                    firmware = "Firmware $version"
                    propSlots = version >= 2457
                    offer(0x25)
                    offer(0x25)
                    offer(0x45, little(24).putInt(0).putInt(0).putInt(1).putFloat(0f).putFloat(0f)
                        .putInt(Int.MIN_VALUE).array())
                    offer(0x4b, ByteArray(8))
                    offer(0x60, byteArrayOf(1))
                    discoverCubes()
                    refreshAudioSettings()
                    if (cameraEnabled) {
                        cameraRequestAt=now();cameraAttempts=0
                        offer(0x4c, byteArrayOf(1, 4))
                        offer(0x66, byteArrayOf(if(monochrome) 0 else 1))
                    }
                    offer(0x81, little(12).putInt(0x80000001.toInt()).putInt(1).put(0).put(0).putShort(0).array())
                    offer(0x9f)
                    express(Mood.HAPPY)
                }
                packet.id == 0xf0 && packet.data.size == 91 && firmware.isNotEmpty() -> {
                    val state = packet.data.reader()
                    telemetry = Telemetry(state.getFloat(72), state.getInt(76), state.getFloat(12),
                        state.getFloat(16), state.getFloat(24), state.getFloat(32), state.getFloat(36),
                        state.getFloat(40), liftAngleToHeight(state.getFloat(44)), state.getFloat(28),
                        state.getFloat(48), state.getFloat(52), state.getFloat(56),
                        state.getFloat(60), state.getFloat(64), state.getFloat(68),
                        (0..3).map { state.getShort(80 + it * 2).toInt() and 65535 },
                        state.getShort(88).toInt() and 65535, state.getInt(4),state.getInt(8))
                    val receivedAt=now()
                    if(lastState>0 && receivedAt-lastState>180) android.util.Log.w("CozmoTransport","RobotState gap ${receivedAt-lastState} ms; camera decode ${lastCameraDecodeMs} ms")
                    lastState = receivedAt
                    telemetryAt = lastState
                    robotClock=state.getInt(0).toLong() and 0xffffffffL
                    telemetry?.let { cameraPoses.add(robotClock,it,lastState) }
                    connecting = false
                    status = firmware
                    if (propSlots) {
                        val active = state.getInt(76) and 0x10 != 0
                        if (!active && ++radioRetryFrames >= 16) {
                            // Match the stock engine recovery when accessory radio mode is absent.
                            offer(0x07, byteArrayOf(1, 0))
                            radioRetryFrames = 0
                        } else if (active && !accessoryRadio) {
                            radioRetryFrames = 0
                            devices.clear()
                            discoverCubes()
                        }
                        accessoryRadio = active
                    }
                }
                packet.id == 0xf1 && packet.data.size >= 12 -> audioFramesPlayed = packet.data.reader().getInt(8)
                packet.id == 0xf2 && firmware.isNotEmpty() -> {
                    cameraPackets++
                    val decodeStarted=now()
                    val decoded=camera.append(packet.data)
                    lastCameraDecodeMs=now()-decodeStarted
                    if(lastCameraDecodeMs>100) android.util.Log.w("CozmoTransport","Camera decoding held socket loop for $lastCameraDecodeMs ms")
                    cameraDecoderStatus=camera.status
                    decoded?.let {
                    // Host-side metering: firmware auto-exposure left real cube
                    // frames severely underexposed. Keep protocol/control here.
                    if(now()-exposureAt>=750) {
                        val levels=ArrayList<Int>(192)
                        for(y in 0 until 12) for(x in 0 until 16) {
                            val pixel=it.getPixel((x*it.width/16).coerceAtMost(it.width-1),(y*it.height/12).coerceAtMost(it.height-1))
                            levels.add((77*((pixel shr 16) and 255)+150*((pixel shr 8) and 255)+29*(pixel and 255)) shr 8)
                        }
                        levels.sort()
                        val median=levels[levels.size/2]
                        if(exposureAt==0L || median !in 95..135) {
                            val factor=(115.0/median.coerceAtLeast(1)).coerceIn(1.0/1.8,1.8)
                            val product=(exposureMs*cameraGain*factor).coerceIn(.1,67.0*3.984375)
                            exposureMs=kotlin.math.ceil(product.coerceAtMost(32.0)).toInt().coerceIn(1,67)
                            cameraGain=(product/exposureMs).toFloat().coerceIn(.1f,3.984375f)
                            if(product>32*3.984375) exposureMs=kotlin.math.ceil(product/cameraGain).toInt().coerceIn(1,67)
                            offer(0x57,java.nio.ByteBuffer.allocate(7).order(java.nio.ByteOrder.LITTLE_ENDIAN).putFloat(cameraGain).putShort(exposureMs.toShort()).put(0.toByte()).array())
                        }
                        cameraExposureStatus="Median $median · ${exposureMs} ms · gain ${"%.2f".format(java.util.Locale.US,cameraGain)}"
                        exposureAt=now()
                    }
                    image=it
                    cameraClock=camera.lastFrameTimestamp
                    val observer=runCatching { cameraPoses.at(cameraClock) ?: cameraPoses.stationary(camera.frameArrivedAt,now()) }.getOrNull()
                    cameraPoseStatus=cameraPoses.matchMode
                    if(cameraCalibration!=null) cameraAttempts=0
                    decodedCameraFrames++;cameraImageAt=observer?.at ?: camera.frameArrivedAt
                    cameraPoseMatched=observer!=null
                    cameraSourceSize="${camera.nativeWidth} × ${camera.nativeHeight} ${if(camera.color) "color" else "mono"}"
                    image = it
                    vision.cameraMoving = telemetry?.let { kotlin.math.abs(it.leftWheel)>5 || kotlin.math.abs(it.rightWheel)>5 } ?: true
                    vision.headAngle = telemetry?.headAngle ?: 0f
                    vision.calibration = cameraCalibration
                    vision.idsByType = cubeTypes.entries.associate { (id, type) -> type to id }
                    vision.offer(it,observer,cameraImageAt)
                    }
                }
                packet.id == 0xcd && packet.data.size >= 12 -> {
                    val data = packet.data.reader()
                    val tag = data.int
                    data.int
                    val operation = data.u8()
                    val result = data.u8()
                    val size = data.u16()
                    if (tag == 0x80000001.toInt() && operation == 0 && result == 0 && size == 56 && data.remaining() == 56) {
                        val values = FloatArray(14) { data.float }
                        CameraCalibration.fromFactory(values)?.let { cameraCalibration = it }
                    }
                    if (tag == 0x00197000 && operation == 0 && result == 0 && size == 28 && data.remaining() == 28) {
                        data.position(12 + 16)
                        repeat(3) { slot -> data.int.takeIf { it != 0 }?.let { savedCubes[it] = slot } }
                        rememberedCubes = savedCubes.size
                        savedCubes.forEach(::connectCube)
                    }
                }
                packet.id == 0xf3 && packet.data.size >= 9 && firmware.isNotEmpty() -> {
                    val objectData = packet.data.reader()
                    val factoryId = objectData.int
                    val type = objectData.int
                    if (type in 1..3) {
                        seenCubes.add(factoryId)
                        discoveredCubes = seenCubes.size
                        connectCube(factoryId, type - 1)
                    }
                }
                packet.id == 0xd0 && packet.data.size >= 13 -> {
                    val objectData = packet.data.reader()
                    val id = objectData.int
                    val factoryId = objectData.int
                    val type = objectData.int
                    if (type in 1..3) {
                        cubeTypes[id] = type
                        cubeIds = if (objectData.u8() != 0) (cubeIds + id).distinct().take(3) else cubeIds - id
                        if (id !in cubeIds) {
                            devices.remove(factoryId)
                            colors.remove(id);cubePatterns.remove(id)
                            cubeTypes.remove(id)
                        }
                    }
                }
                packet.id == 0xb4 && packet.data.size == 21 -> {
                    val d = packet.data.reader(); d.int
                    val id = d.int
                    recordCubeMotion(CubeMotion(id, true, d.float, d.float, d.float, now()))
                }
                packet.id == 0xb5 && packet.data.size == 8 -> {
                    val id = packet.data.reader().getInt(4)
                    recordCubeMotion(CubeMotion(id, false, 0f, 0f, 0f, now()))
                }
                packet.id == 0xc2 -> delocalizedAt = now()
                packet.id == 0xc3 -> pokedAt = now()
                packet.id == 0xb9 && packet.kind == 4 && packet.data.size == 10 -> {
                    val data = packet.data.reader()
                    val time = data.int
                    val id = data.int
                    data.u8()
                    val intensity = data.u8()
                    val index = cubeIds.indexOf(id)
                    if (index >= 0 && lastTapTimes.put(id, time) != time) {
                        tapIntensity = intensity
                        val event=index to SystemClock.elapsedRealtimeNanos()
                        synchronized(tapHistory) {
                            tapHistory.addLast(event)
                            while(tapHistory.size>128) tapHistory.removeFirst()
                        }
                        tap=event
                        tapEvents++
                    }
                }
            }
        }

        try {
            while (running) {
                val time = now()
                if(!hostBridgeAllowed && networkManager!=null && time-lastNetworkCheck>500) {
                    lastNetworkCheck=time
                    if(cozmoNetwork(networkManager)==null) {
                        status="Cozmo’s Wi-Fi disconnected. Rejoin his Wi-Fi in Settings, then try again."
                        break
                    }
                }
                if (!connected && time - lastReset >= 450) {
                    send(Wire.frame(1, 1))
                    lastReset = time
                }
                if ((!connected && time - start > 4500) || time - lastHeard > 1700 && connected ||
                    connected && firmware.isEmpty() && time - start > 6000 ||
                    connected && lastState == 0L && time - start > 10000) {
                    status = if (!connected) "Cozmo did not answer. Check his charger and Wi-Fi, close other Cozmo apps, then retry."
                        else if (firmware.isEmpty()) "Cozmo connected but did not send his firmware. Retry the connection."
                        else if (lastState == 0L) "Cozmo connected but did not send robot state. Disconnect other Cozmo apps and retry."
                        else "Cozmo stopped responding. Check Wi-Fi and retry."
                    break
                }
                if(connected && retryCameraRequested.getAndSet(false)) {
                    cameraAttempts=0;cameraRequestAt=time;camera.reset()
                    cameraRecovery="Restarting requested camera stream"
                    offer(0x4c,byteArrayOf(1,4));offer(0x66,byteArrayOf(if(monochrome) 0 else 1))
                    offer(0x81,little(12).putInt(0x80000001.toInt()).putInt(1).put(0).put(0).putShort(0).array())
                }
                if(connected && firmware.isNotEmpty() && cameraEnabled && cameraRequestAt>0 && time-cameraRequestAt>2500 && cameraAttempts<3 &&
                    (!cameraFresh || cameraCalibration==null)) {
                    cameraAttempts++;cameraRequestAt=time
                    if(!cameraFresh) {
                        camera.reset()
                        // Color was the previously working stream; try it if sharper mono fails.
                        val color=decodedCameraFrames==0 || !monochrome
                        cameraRecovery=if(color) "Retrying camera in color" else "Restarting camera stream"
                        offer(0x4c,byteArrayOf(1,4));offer(0x66,byteArrayOf(if(color) 1 else 0))
                    }
                    if(cameraCalibration==null) offer(0x81,little(12).putInt(0x80000001.toInt()).putInt(1).put(0).put(0).putShort(0).array())
                }
                if (connected && time - lastPing > 250) {
                    send(Wire.frame(11, ack = ack, payload = little(17).putDouble(time / 1000.0)
                        .putInt(counter++).putInt(0).put(0).array()))
                    lastPing = time
                }
                if (firmware.isNotEmpty() && time - lastState < 300 && pending == null &&
                    !moving && commands.isEmpty() && audio.get()?.hasNext() != true && time-animatedFaceAt>400) {
                    if (blinkUntil > 0 && time >= blinkUntil) {
                        express(desiredFace.get())
                        lastFace = time
                        blinkUntil = 0
                    } else if (time - lastBlink > 5500 && desiredFace.get() != Mood.SLEEPY) {
                        val blink = encodeFace(Mood.SLEEPY)
                        offer(0x97, little(blink.size + 2).putShort(blink.size.toShort()).put(blink).array())
                        lastBlink = time
                        blinkUntil = time + 160
                    } else if (time - lastFace > 12000) {
                        express(desiredFace.get())
                        lastFace = time
                    }
                }
                val state = telemetry
                var request = drive.get()
                val departure = request?.chargerOrigin
                if (departure != null && request != null && request.contactsClearedAt == null && state?.onCharger == false) {
                    val updated = request.copy(contactsClearedAt = state.x to state.y)
                    drive.compareAndSet(request, updated)
                    request = updated
                }
                val clear = request?.contactsClearedAt
                val withinDeparture = departure != null && state != null && request != null && request.until > time &&
                    kotlin.math.hypot(state.x-departure.first,state.y-departure.second) < 180f &&
                    (clear == null || kotlin.math.hypot(state.x-clear.first,state.y-clear.second) < 130f)
                val retreat=request?.retreatOrigin
                val retreatYaw=if(retreat!=null && state!=null) kotlin.math.atan2(kotlin.math.sin((state.heading-retreat.heading).toDouble()),kotlin.math.cos((state.heading-retreat.heading).toDouble())) else 0.0
                val withinRetreat=retreat!=null && state!=null && request!=null && request.until>time && request.forward<0 && request.turn==0f &&
                    !state.onCharger && !state.pickedUp && !state.falling && kotlin.math.abs(state.pitch)<.2f && kotlin.math.abs(retreatYaw)<.15 &&
                    kotlin.math.hypot(state.x-retreat.x,state.y-retreat.y)<40f
                val blockedFlags = if (withinDeparture || withinRetreat && retreat?.cliff==true) 0x28 else 0x4028
                val validState = lastState > 0 && time-lastState < 300 && state != null && state.flags and blockedFlags == 0
                motorReady = controlEnabled && validState
                val shouldDrive = controlEnabled && validState && request != null && request.until > time &&
                    (if (departure != null) withinDeparture else if(retreat!=null) withinRetreat else state?.onCharger == false)
                val poseInterrupted = !motorReady && pending?.command?.packets()?.any { it.id in setOf(0x36,0x37) } == true
                if (!motorReady) commands.removeIf { it.id in setOf(0x36, 0x37) }
                if (stopRequested || moving && !shouldDrive || poseInterrupted) {
                    stopRequested = false
                    moving = false
                    // stop() already revoked the old request. Preserve a new request
                    // submitted after that Stop, while still sending the stop packet first.
                    if (!shouldDrive) {
                        drive.compareAndSet(request, null)
                        if (departure != null) offer(0x60, byteArrayOf(1))
                    }
                    commands.removeIf { it.id == Wire.WHEELS }
                    // Replace an unacknowledged movement command with a stop at its original sequence.
                    val sent = pending
                    if (sent != null && sent.command.containsMotion()) {
                        val stop=sent.command.stopped()
                        sendCommand(stop,sent.sequence)
                        pending=Sent(sent.sequence,stop,time,sent.lastSequence)
                    }
                    sendStop = connected
                }
                if (pending == null && connected) {
                    val command: Command? = if(sendStop) {
                        sendStop=false;Command(Wire.STOP,byteArrayOf())
                    } else {
                        val urgent=commands.firstOrNull { it.id in setOf(0x25,0x60,0x36,0x37) }
                            ?.takeIf { commands.remove(it) }
                        val wheels=if(shouldDrive && !stopRequested && time-lastDrive>=110) {
                            val steering=checkNotNull(request)
                            lastDrive=time;moving=true
                            val left=(steering.forward-steering.turn).coerceIn(-1f,1f)*steering.speed
                            val right=(steering.forward+steering.turn).coerceIn(-1f,1f)*steering.speed
                            Command(Wire.WHEELS,little(16).putFloat(left).putFloat(right).putFloat(steering.acceleration).putFloat(steering.acceleration).array())
                        } else null
                        val sound=soundCommand()
                        val first=urgent ?: wheels ?: sound ?: commands.poll()
                        if(first==null) null else {
                            val following=mutableListOf<Command>()
                            var bytes=first.payload.size+4
                            for(extra in listOfNotNull(wheels,sound)) if(extra !== first) {
                                following+=extra;bytes+=extra.payload.size+4
                            }
                            while(following.size<7) {
                                val next=commands.peek() ?: break
                                if(bytes+next.payload.size+4>1037) break
                                if(commands.remove(next)) { following+=next;bytes+=next.payload.size+4 }
                            }
                            first.copy(following=following)
                        }
                    }
                    if(command!=null) {
                        val last=sendCommand(command,sequence)
                        pending=Sent(sequence,command,time,last)
                        sequence=Wire.next(last)
                    }
                } else {
                    val old = pending
                    if (old != null && time - old.at >= 130) {
                        sendCommand(old.command, old.sequence)
                        pending = old.copy(at = time)
                    }
                }
                try {
                    buffer.length = buffer.data.size
                    socket.soTimeout = if (audio.get()?.hasNext() == true || soundActive) 5 else 28
                    socket.receive(buffer)
                } catch (_: SocketTimeoutException) { continue }
                val frame = Wire.decode(buffer.data, buffer.length) ?: continue
                lastHeard = now()
                if (frame.type == 3) {
                    status = "Cozmo ended the connection."
                    break
                }
                val sent = pending
                if (sent != null && sent.lastSequence == frame.ack) {
                    cubeLightAcknowledgements += sent.command.packets().count { it.id == 0x04 }
                    pending = null
                }
                var incoming = frame.first
                for (packet in frame.packets) {
                    if (packet.kind in setOf(5, 10, 11)) {
                        message(packet)
                    } else if (incoming in 1..65534) {
                        if (Wire.distance(expected, incoming) < 64) waiting[incoming] = packet
                        incoming = Wire.next(incoming)
                    }
                }
                while (true) {
                    val packet = waiting.remove(expected) ?: break
                    ack = expected
                    expected = Wire.next(expected)
                    message(packet)
                }
            }
        } finally {
            if (connected) {
                runCatching {
                    pending?.let { sendCommand(it.command.stopped(), it.sequence) }
                    sendCommand(Command(Wire.STOP, byteArrayOf()), sequence)
                    sendCommand(Command(0x60, byteArrayOf(1)), Wire.next(sequence))
                    send(Wire.frame(3, ack = ack))
                }
            }
            if (!running && status.startsWith("Firmware")) status = "Disconnected"
        }
    }
    private fun now(): Long = SystemClock.elapsedRealtime()

    private companion object {
        @Suppress("DEPRECATION")
        fun openCozmoSocket(manager: ConnectivityManager,allowHostBridge: Boolean=false): DatagramSocket? {
            val network = cozmoNetwork(manager)
            // Android emulator -> host relay -> physical Cozmo. No fake peer or data.
            if(network==null) {
                if(!allowHostBridge) return null
                return DatagramSocket().apply { connect(InetAddress.getByName("10.0.2.2"),15551) }
            }
            val socket = DatagramSocket()
            try {
                network.bindSocket(socket)
                socket.connect(InetAddress.getByAddress(byteArrayOf(172.toByte(), 31, 1, 1)), 5551)
                return socket
            } catch (failure: Exception) {
                socket.close()
                throw failure
            }
        }
        @Suppress("DEPRECATION")
        fun cozmoNetwork(manager: ConnectivityManager): android.net.Network? = manager.allNetworks.firstOrNull { candidate ->
                manager.getNetworkCapabilities(candidate)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                    manager.getLinkProperties(candidate)?.linkAddresses?.any {
                        it.address.hostAddress?.startsWith("172.31.1.") == true
                    } == true
            }
    }
}
