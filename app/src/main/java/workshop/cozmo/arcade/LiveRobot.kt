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
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicReference

internal data class Telemetry(
    val voltage: Float, val flags: Int, val x: Float, val y: Float, val heading: Float,
    val leftWheel: Float, val rightWheel: Float, val headAngle: Float, val liftHeight: Float,
    val pitch: Float = 0f, val accelX: Float = 0f, val accelY: Float = 0f, val accelZ: Float = 0f,
    val gyroX: Float = 0f, val gyroY: Float = 0f, val gyroZ: Float = 0f,
    val cliffRaw: List<Int> = emptyList(), val touch: Int = 0, val poseFrame: Int = 0
) {
    val onCharger get() = flags and 0x1000 != 0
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
        this(context, cameraEnabled, { openCozmoSocket(manager) })
    private data class Command(val id: Int, val payload: ByteArray)
    private data class Drive(
        val forward: Int, val turn: Int, val until: Long,
        val chargerOrigin: Pair<Float, Float>? = null
    )
    private data class Sent(val sequence: Int, val command: Command, val at: Long)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val drive = AtomicReference<Drive?>()
    private val commands = ConcurrentLinkedQueue<Command>()
    private val audio = AtomicReference<Iterator<ByteArray>?>()
    private val desiredFace = AtomicReference(Mood.HAPPY)
    private val colors = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    private val vision = FastVision(scope, context)
    val cubeVision get() = vision.cubes
    private val cubeTypes = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    fun cubeType(id: Int) = cubeTypes[id]
    val familiarFaces get() = vision.people
    val sceneLabels get() = vision.labels
    @Volatile private var running = false
    @Volatile private var motorReady = false
    @Volatile private var stopRequested = false
    val detection get() = vision.result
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

    fun connect() {
        if (job?.isCompleted == false) return
        status = "Connecting…"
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
            } catch (_: java.io.IOException) {
                status = "Robot connection interrupted."
            } catch (_: SecurityException) {
                status = "Android denied access to Cozmo’s Wi-Fi."
            } finally {
                running = false
                motorReady = false
                connected = false
                telemetry = null
                telemetryAt = 0L
                cameraCalibration = null
                cubeMotion = null
                image = null
                audioFramesPlayed = 0
                cubeLightAcknowledgements = 0
                audioFramesSent = 0
                vision.clear()
                cubeIds = emptyList()
                discoveredCubes = 0
                rememberedCubes = 0
                colors.clear()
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
        stop()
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

    fun drive(forward: Int, turn: Int) {
        if (!controlEnabled || !motorReady) return
        drive.set(Drive(forward.coerceIn(-1, 1), turn.coerceIn(-1, 1), now() + 225))
    }

    fun leaveCharger() {
        val state = telemetry ?: return
        if (!controlEnabled || !connected || !state.onCharger || state.unsafe) return
        drive.set(Drive(1, 0, now() + 3600, chargerOrigin = state.x to state.y))
    }

    fun quiesce() {
        audio.set(null)
        stop()
    }

    fun stop() {
        drive.set(null)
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

    fun setHead(angle: Float) = position(0x37, angle.coerceIn(-0.2f, 0.65f))
    fun setLift(height: Float) = position(0x36, height.coerceIn(32f, 92f))

    private fun position(id: Int, goal: Float) {
        if (controlEnabled && motorReady) offer(id, little(17).putFloat(goal).putFloat(1.5f).putFloat(8f)
            .putFloat(0f).put(0).array())
    }

    fun express(mood: Mood) {
        if (!connected) return
        desiredFace.set(mood)
        val face = encodeFace(mood)
        if (face.size <= 188) offer(0x97, little(face.size + 2).putShort(face.size.toShort()).put(face).array())
    }

    fun faceFrame(mood: Mood, gaze: Float, openness: Float) {
        if (!connected) return
        val offset = (gaze.coerceIn(-1f, 1f) * 7).toInt()
        val open = openness.coerceIn(0.1f, 1.3f)
        val face = encodeFacePixels { x, y -> mood.lit(x - offset, (15 + (y - 15) / open).toInt()) }
        if (face.size <= 188) offer(0x97, little(face.size + 2).putShort(face.size.toShort()).put(face).array())
    }

    fun setSpeakerVolume(percent: Int) {
        if (connected) offer(0x64, little(2).putShort((percent.coerceIn(0, 100) * 65535 / 100).toShort()).array())
    }

    fun speakChirp(mood: Mood) = speakSamples(chirp(mood))

    fun playCue(cue: SoundCue) = speakSamples(cue.frames())

    fun speakSamples(frames: List<ByteArray>) {
        if (!connected || !controlEnabled) return
        audio.set(frames.iterator())
    }
    fun safetySound(frames: List<ByteArray>) {
        if (connected) audio.set(frames.iterator())
    }

    fun lightCube(index: Int, rgb: Int) {
        val objectId = cubeIds.getOrNull(index) ?: return
        if (colors.put(objectId, rgb) == rgb) return
        val color = ((rgb shr 8) and 0xf800) or ((rgb shr 5) and 0x07e0) or ((rgb shr 3) and 31)
        val lights = little(40)
        repeat(4) { lights.putShort(color.toShort()).putShort(0).put(255.toByte()).put(0).put(0).put(0).putShort(0) }
        offer(0x10, little(5).putInt(objectId).put(0).array())
        offer(0x04, lights.array())
    }

    private fun offer(id: Int, data: ByteArray = byteArrayOf()) {
        if (id == 0x97) commands.removeIf { it.id == 0x97 }
        if (commands.size < 60) commands.add(Command(id, data))
    }

    private fun exchange(socket: DatagramSocket) {
        val camera = CameraAssembler()
        val buffer = DatagramPacket(ByteArray(4096), 4096)
        var sequence = 1
        var expected = 1
        var ack = 0
        var pending: Sent? = null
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
        fun sendCommand(command: Command, seq: Int) = send(Wire.command(seq, ack, command.id, command.payload))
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
                    if (cameraEnabled) {
                        offer(0x4c, byteArrayOf(1, 4))
                        offer(0x66, byteArrayOf(0))
                    }
                    offer(0x81, little(12).putInt(0x80000001.toInt()).putInt(1).put(0).put(0).putShort(0).array())
                    offer(0x9f)
                    express(Mood.HAPPY)
                }
                packet.id == 0xf0 && packet.data.size == 91 && firmware.isNotEmpty() -> {
                    val state = packet.data.reader()
                    telemetry = Telemetry(state.getFloat(72), state.getInt(76), state.getFloat(12),
                        state.getFloat(16), state.getFloat(24), state.getFloat(32), state.getFloat(36),
                        state.getFloat(40), state.getFloat(44), state.getFloat(28),
                        state.getFloat(48), state.getFloat(52), state.getFloat(56),
                        state.getFloat(60), state.getFloat(64), state.getFloat(68),
                        (0..3).map { state.getShort(80 + it * 2).toInt() and 65535 },
                        state.getShort(88).toInt() and 65535, state.getInt(4))
                    lastState = now()
                    telemetryAt = lastState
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
                packet.id == 0xf2 && firmware.isNotEmpty() -> camera.append(packet.data)?.let {
                    image = it
                    vision.calibration = cameraCalibration
                    vision.idsByType = cubeTypes.entries.associate { (id, type) -> type to id }
                    vision.offer(it)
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
                            colors.remove(id)
                            cubeTypes.remove(id)
                        }
                    }
                }
                packet.id == 0xb4 && packet.data.size == 21 -> {
                    val d = packet.data.reader(); d.int
                    val id = d.int
                    cubeMotion = CubeMotion(id, true, d.float, d.float, d.float, now())
                }
                packet.id == 0xb5 && packet.data.size == 8 -> {
                    val id = packet.data.reader().getInt(4)
                    cubeMotion = CubeMotion(id, false, 0f, 0f, 0f, now())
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
                        tap = index to SystemClock.elapsedRealtimeNanos()
                        tapEvents++
                    }
                }
            }
        }

        try {
            while (running) {
                val time = now()
                if (!connected && time - lastReset >= 450) {
                    send(Wire.frame(1, 1))
                    lastReset = time
                }
                if ((!connected && time - start > 4500) || time - lastHeard > 1700 && connected ||
                    connected && firmware.isEmpty() && time - start > 6000) {
                    status = "Cozmo stopped responding."
                    break
                }
                if (connected && time - lastPing > 250) {
                    send(Wire.frame(11, ack = ack, payload = little(17).putDouble(time / 1000.0)
                        .putInt(counter++).putInt(0).put(0).array()))
                    lastPing = time
                }
                if (firmware.isNotEmpty() && time - lastState < 300 && pending == null &&
                    !moving && commands.isEmpty() && audio.get()?.hasNext() != true) {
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
                val validState = lastState > 0 && time - lastState < 300 && state?.unsafe == false
                motorReady = controlEnabled && validState && state?.onCharger == false
                val request = drive.get()
                val departure = request?.chargerOrigin
                val withinDeparture = departure != null && state != null &&
                    kotlin.math.hypot(state.x - departure.first, state.y - departure.second) < 78f
                val shouldDrive = controlEnabled && validState && request != null && request.until > time &&
                    (if (departure != null) withinDeparture else state?.onCharger == false)
                val poseInterrupted = !motorReady && pending?.command?.id in setOf(0x36, 0x37)
                if (!motorReady) commands.removeIf { it.id in setOf(0x36, 0x37) }
                if (stopRequested || moving && !shouldDrive || poseInterrupted) {
                    stopRequested = false
                    moving = false
                    drive.compareAndSet(request, null)
                    commands.removeIf { it.id == Wire.WHEELS }
                    // Replace an unacknowledged movement command with a stop at its original sequence.
                    val sent = pending
                    if (sent != null && sent.command.id in setOf(Wire.WHEELS, 0x36, 0x37)) {
                        val stop = Command(Wire.STOP, byteArrayOf())
                        sendCommand(stop, sent.sequence)
                        pending = Sent(sent.sequence, stop, time)
                    }
                    sendStop = connected
                }
                if (pending == null && connected) {
                    val command = if (sendStop) {
                        sendStop = false
                        Command(Wire.STOP, byteArrayOf())
                    } else commands.poll() ?: if (shouldDrive && !stopRequested && time - lastDrive >= 110) {
                        val steering = checkNotNull(request)
                        lastDrive = time
                        moving = true
                        val left = (steering.forward - steering.turn).coerceIn(-1, 1) * 32f
                        val right = (steering.forward + steering.turn).coerceIn(-1, 1) * 32f
                        Command(Wire.WHEELS, little(16).putFloat(left).putFloat(right).putFloat(200f).putFloat(200f).array())
                    } else if (time >= nextSound) {
                        val sound = audio.get()
                        if (sound?.hasNext() == true) {
                            // Advance the frame deadline instead of adding network delay to every frame.
                            nextSound = if (!soundActive || time - nextSound > 100) time + 33 else nextSound + 33
                            soundActive = true
                            audioFramesSent++
                            Command(0x8e, sound.next())
                        } else if (soundActive) {
                            soundActive = false
                            nextSound = 0
                            Command(0x8f, byteArrayOf())
                        } else null
                    } else null
                    if (command != null) {
                        sendCommand(command, sequence)
                        pending = Sent(sequence, command, time)
                        sequence = Wire.next(sequence)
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
                if (sent != null && sent.sequence == frame.ack) {
                    if (sent.command.id == 0x04) cubeLightAcknowledgements++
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
                    pending?.let { sendCommand(Command(Wire.STOP, byteArrayOf()), it.sequence) }
                    sendCommand(Command(Wire.STOP, byteArrayOf()), sequence)
                    send(Wire.frame(3, ack = ack))
                }
            }
            if (!running && status.startsWith("Firmware")) status = "Disconnected"
        }
    }
    private fun now(): Long = SystemClock.elapsedRealtime()

    private companion object {
        @Suppress("DEPRECATION")
        fun openCozmoSocket(manager: ConnectivityManager): DatagramSocket? {
            val network = manager.allNetworks.firstOrNull { candidate ->
                manager.getNetworkCapabilities(candidate)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                    manager.getLinkProperties(candidate)?.linkAddresses?.any {
                        it.address.hostAddress?.startsWith("172.31.1.") == true
                    } == true
            } ?: return null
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
    }
}
