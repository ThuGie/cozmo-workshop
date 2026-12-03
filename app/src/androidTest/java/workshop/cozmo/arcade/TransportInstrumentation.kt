package workshop.cozmo.arcade

import android.app.Activity
import android.app.Instrumentation
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

/** Exchanges actual UDP datagrams with the Android client on the emulator. */
class TransportInstrumentation : Instrumentation() {
    private var hardware = false
    private var duration = 10
    private var physicalMotion = false
    private var clearDock = false
    private var media = false
    private var demo = false
    private var snapshot = false
    private var chirps = false
    private var volume = 90
    private var relay = true
    private var cubes = false
    private var preview = false
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        hardware = arguments?.getString("hardware") == "true"
        physicalMotion = arguments?.getString("motion") == "true"
        clearDock = arguments?.getString("clearDock") == "true"
        media = arguments?.getString("media") == "true"
        demo = arguments?.getString("demo") == "true"
        snapshot = arguments?.getString("snapshot") == "true"
        chirps = arguments?.getString("chirps") == "true"
        volume = arguments?.getString("volume")?.toIntOrNull()?.coerceIn(0, 100) ?: 90
        relay = arguments?.getString("relay") != "false"
        cubes = arguments?.getString("cubes") == "true"
        preview = arguments?.getString("preview") == "true"
        duration = arguments?.getString("seconds")?.toIntOrNull()?.coerceIn(10, 1200) ?: 10
        start()
    }

    override fun onStart() {
        val result = Bundle()
        try {
            if (preview) {
                val count = exportPreview()
                result.putString("stream", "Chirp preview saved: $count sounds.")
            } else if (hardware) {
                result.putString("stream", verifyLiveRobot())
            } else {
                verifyTransport()
                verifyVisionModels()
                result.putString("stream", "UDP handshake, telemetry, camera, wheel command, pickup stop, charger departure, QR vision, cube discovery and taps, cube lights, speaker packets, disconnect and vision model loading passed.")
            }
            finish(Activity.RESULT_OK, result)
        } catch (failure: Throwable) {
            result.putString("stream", failure.stackTraceToString())
            finish(Activity.RESULT_CANCELED, result)
        }
    }

    private fun verifyVisionModels() {
        val registry = FamiliarFaces(targetContext)
        val frame = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        try {
            check(registry.scan(frame)?.count == 0) { "Face models could not process a blank frame" }
        } finally { frame.recycle() }
    }

    private fun verifyLiveRobot(): String {
        val robot = if (relay) LiveRobot(targetContext, cameraEnabled = !(chirps || cubes)) {
            DatagramSocket().apply { connect(InetAddress.getByName("10.0.2.2"), 15551) }
        } else LiveRobot(targetContext, targetContext.getSystemService(android.net.ConnectivityManager::class.java), cameraEnabled = !(chirps || cubes))
        try {
            robot.connect()
            await("physical telemetry") { robot.telemetry != null }
            if (chirps) return playAllChirps(robot)
            if (cubes) return verifyPhysicalCubes(robot)
            await("physical camera") { robot.image != null }
            val batteryStart = checkNotNull(robot.telemetry)
            val moves = if (physicalMotion) verifyPhysicalActions(robot) else ""
            val mediaResult = if (media) verifyPhysicalMedia(robot) else ""
            val demoResult = if (demo) driveDemo(robot) else ""
            val start = SystemClock.elapsedRealtime()
            var prior = robot.image
            var received = 0
            while (SystemClock.elapsedRealtime() - start < duration * 1000L) {
                val image = robot.image
                if (image != null && image !== prior) {
                    prior = image
                    received++
                }
                check(robot.connected && robot.telemetry != null) { "Live connection dropped" }
                SystemClock.sleep(10)
            }
            check(received >= duration * 5) { "Decoded too few frames: $received" }
            if (snapshot) java.io.File(targetContext.cacheDir, "robot-check.jpg").outputStream().use {
                checkNotNull(prior).compress(Bitmap.CompressFormat.JPEG, 92, it)
            }
            val batteryEnd = checkNotNull(robot.telemetry)
            val power = if (batteryEnd.charging) "charging" else if (batteryEnd.onCharger) "on charger, idle" else "off charger"
            return "Battery ${"%.2f".format(batteryStart.voltage)} to ${"%.2f".format(batteryEnd.voltage)} V ($power). Physical ${robot.status} · ${prior?.width}×${prior?.height} · $received camera frames in $duration s · ${robot.cubeIds.size} cubes connected · ${robot.discoveredCubes} advertised · ${robot.rememberedCubes} remembered · ${if (robot.tap == null) "no cube taps" else "cube tap received"}.$moves$mediaResult$demoResult"
        } catch (failure: Throwable) {
            error("${failure.message}; ${robot.status}")
        } finally { robot.close() }
    }

    private fun soundSelection(): List<Triple<String, Mood, List<ByteArray>>> {
        val reactions = Mood.entries.map { Triple(it.label, it, chirp(it)) }
        return reactions + SoundCue.entries
            .map { Triple(it.title, it.mood, it.frames()) }
    }

    private fun playAllChirps(robot: LiveRobot): String {
        val sounds = soundSelection()
        robot.setSpeakerVolume(volume)
        robot.speakSamples(List(4) { ByteArray(744) })
        SystemClock.sleep(500)
        val results = mutableListOf<String>()
        for ((name, mood, frames) in sounds) {
            check(robot.connected) { "Robot disconnected before $name" }
            robot.express(mood)
            val sent = robot.audioFramesSent
            val played = robot.audioFramesPlayed
            robot.speakSamples(frames)
            check(observe(frames.size * 34L + 2200) { robot.audioFramesSent - sent >= frames.size }) {
                "$name sent ${robot.audioFramesSent - sent}/${frames.size} frames"
            }
            val confirmed = observe(1000) { robot.audioFramesPlayed - played >= frames.size - 1 }
            results += "$name (${frames.size} frames${if (confirmed) ", playback reported" else ", playback unconfirmed"})"
            SystemClock.sleep(350)
        }
        val count = results.count { it.endsWith(", playback reported)") }
        return "Chirp sequence complete: ${sounds.size} sounds at $volume%. $count reported playback. " +
            results.joinToString(" · ")
    }

    private fun verifyPhysicalCubes(robot: LiveRobot): String {
        robot.discoverCubes()
        observe(8000) { robot.cubeIds.size == 3 }
        val count = robot.cubeIds.size
        check(count > 0) { "No cubes connected; ${robot.discoveredCubes} advertised." }
        val connectionEvents = robot.tapEvents
        SystemClock.sleep(3500)
        val idleEvents = robot.tapEvents - connectionEvents
        val colors = listOf(0xff3d38, 0x2dff94, 0x389cff)
        val lightAck = robot.cubeLightAcknowledgements
        repeat(count) { index -> robot.lightCube(index, colors[index]) }
        try {
            val acknowledged = observe(2800) { robot.cubeLightAcknowledgements - lightAck >= count }
            val eventsAtLights = robot.tapEvents
            SystemClock.sleep(5000)
            val activeEvents = robot.tapEvents - eventsAtLights
            return "Cube check: $count connected, ${robot.discoveredCubes} advertised, " +
                "${robot.cubeLightAcknowledgements - lightAck} LED messages acknowledged; all acknowledged=$acknowledged. " +
                "Reported tap events: $connectionEvents during connection, $idleEvents while idle, $activeEvents after LED acknowledgement." +
                (robot.tapIntensity?.let { " Last intensity: $it." } ?: "")
        } finally {
            repeat(count) { index -> robot.lightCube(index, 0) }
            SystemClock.sleep(500)
        }
    }

    private fun exportPreview(): Int {
        val sounds = soundSelection()
        val pauseFrames = 14
        val samples = sounds.sumOf { (it.third.size + pauseFrames) * 744 }
        val header = little(44).put("RIFF".encodeToByteArray()).putInt(samples * 2 + 36)
            .put("WAVEfmt ".encodeToByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(22050).putInt(44100).putShort(2).putShort(16)
            .put("data".encodeToByteArray()).putInt(samples * 2).array()
        java.io.File(targetContext.cacheDir, "chirp-preview.wav").outputStream().buffered().use { output ->
            output.write(header)
            val silence = ByteArray(pauseFrames * 744 * 2)
            for ((_, _, frames) in sounds) {
                for (frame in frames) {
                    val pcm = little(frame.size * 2)
                    for (sample in frame) {
                        val value = sample.toInt() and 255
                        val exponent = (value ushr 4) and 7
                        val mantissa = value and 15
                        val magnitude = if (exponent == 0) mantissa shl 4 else (16 + mantissa) shl (exponent + 3)
                        pcm.putShort((if (value and 0x80 == 0) magnitude else -magnitude).toShort())
                    }
                    output.write(pcm.array())
                }
                output.write(silence)
            }
        }
        return sounds.size
    }

    private fun verifyPhysicalMedia(robot: LiveRobot): String {
        robot.setSpeakerVolume(100)
        val visionReady = observe { robot.detection.fresh }
        val labelsReady = observe(2600) { robot.sceneLabels.isNotEmpty() }
        lateinit var speech: OfflineSpeech
        runOnMainSync { speech = OfflineSpeech(targetContext) }
        val words = try {
            SystemClock.sleep(900)
            kotlinx.coroutines.runBlocking { speech.synthesize("Hello, I am Cozmo.", Mood.HAPPY) }
        } finally { speech.close() }
        robot.playCue(SoundCue.GREETING)
        SystemClock.sleep(700)
        robot.playCue(SoundCue.WIN)
        SystemClock.sleep(700)
        val spoken = if (words.isEmpty()) "offline TTS voice did not synthesize"
        else {
            val before = robot.audioFramesPlayed
            val sent = robot.audioFramesSent
            val started = SystemClock.elapsedRealtime()
            robot.speakSamples(words)
            val finished = observe(5500) { robot.audioFramesSent - sent >= words.size && robot.audioFramesPlayed - before >= words.size - 2 }
            val elapsed = SystemClock.elapsedRealtime() - started
            "speech ${robot.audioFramesSent - sent}/${words.size} frames sent; ${robot.audioFramesPlayed - before} playback ticks in ${elapsed} ms; complete=$finished"
        }
        return " | Live vision updates: $visionReady, scene labels received: $labelsReady, $spoken."
    }

    private fun driveDemo(robot: LiveRobot): String {
        val initial = robot.telemetry ?: return " | Drive skipped: no telemetry."
        val results = mutableListOf<String>()
        if (initial.onCharger && !initial.unsafe) {
            robot.leaveCharger()
            SystemClock.sleep(3200)
            robot.stop()
            val end = robot.telemetry ?: return " | No telemetry after departure."
            val distance = kotlin.math.hypot(end.x - initial.x, end.y - initial.y)
            results += "Dock departure ${"%.1f".format(distance)} mm"
        }
        if (robot.telemetry?.blocked != false) {
            return " | Drive skipped (status ${robot.telemetry?.flags?.toString(16)}). ${results.joinToString()}"
        }
        val segments = listOf(Triple(1, 0, 620L), Triple(0, 1, 470L), Triple(1, 0, 600L))
        for ((forward, turn, duration) in segments) {
            val start = robot.telemetry ?: break
            if (start.blocked) break
            val time = SystemClock.elapsedRealtime()
            try {
                while (SystemClock.elapsedRealtime() - time < duration && robot.telemetry?.blocked == false) {
                    robot.drive(forward, turn)
                    SystemClock.sleep(60)
                }
            } finally { robot.stop() }
            val stopped = observe { robot.telemetry?.let { kotlin.math.abs(it.leftWheel) < 2 && kotlin.math.abs(it.rightWheel) < 2 } == true }
            val end = robot.telemetry ?: break
            val distance = kotlin.math.hypot(end.x - start.x, end.y - start.y)
            val heading = end.heading - start.heading
            val degrees = Math.toDegrees(kotlin.math.atan2(kotlin.math.sin(heading), kotlin.math.cos(heading)).toDouble())
            results += "${if (turn == 0) "forward" else "turn"} ${"%.1f".format(distance)} mm, ${"%.0f".format(degrees)}°"
            if (!stopped || end.blocked) return " | ${results.joinToString("; ")}. Maneuver ended early. Stop telemetry: $stopped."
        }
        return " | ${results.joinToString("; ")}. Wheel stops confirmed."
    }

    private fun verifyPhysicalActions(robot: LiveRobot): String {
        val actions = mutableListOf<String>()
        var initial = checkNotNull(robot.telemetry)
        actions += "Battery ${"%.2f".format(initial.voltage)} V, status 0x${initial.flags.toString(16)}"
        robot.express(Mood.HAPPY)
        val beforeSound = robot.audioFramesPlayed
        robot.speakChirp(Mood.HAPPY)
        actions += "Speaker: " + if (observe { robot.audioFramesPlayed > beforeSound }) "playback counter advanced" else "command sent, playback unconfirmed"
        robot.express(Mood.SURPRISED)
        if ((initial.onCharger || clearDock) && !initial.unsafe) {
            robot.leaveCharger()
            SystemClock.sleep(3200)
            robot.stop()
            val end = checkNotNull(robot.telemetry)
            val distance = kotlin.math.hypot(end.x - initial.x, end.y - initial.y)
            actions += "Dock clearance ${"%.1f".format(distance)} mm, contacts ${if (end.onCharger) "active" else "clear"}"
            initial = end
        }
        if (initial.blocked) return (actions + "Movement skipped: charger, pickup, fall, or cliff flag active.").joinToString(" | ", prefix = " | ")
        val headGoal = if (initial.headAngle > 0.15f) -0.07f else 0.27f
        val liftGoal = if (initial.liftHeight > 45f) 34f else 56f
        robot.setHead(headGoal)
        actions += "Head ${if (observe { robot.telemetry?.headAngle?.let { kotlin.math.abs(it - headGoal) < .07f } == true }) "reached target" else "target unconfirmed"}"
        robot.setLift(liftGoal)
        val lifted = observe { robot.telemetry?.liftHeight?.let { kotlin.math.abs(it - liftGoal) < 4f } == true }
        actions += "Lift ${initial.liftHeight} to ${robot.telemetry?.liftHeight} mm (target $liftGoal, ${if (lifted) "confirmed" else "unconfirmed"})"
        robot.setHead(initial.headAngle)
        robot.setLift(initial.liftHeight)
        SystemClock.sleep(450)
        val before = checkNotNull(robot.telemetry)
        if (before.blocked) return (actions + "Drive skipped: movement interlock active.").joinToString(" | ", prefix = " | ")
        val start = SystemClock.elapsedRealtime()
        var wheelSpeed = 0f
        try {
            while (SystemClock.elapsedRealtime() - start < 340 && robot.telemetry?.blocked == false) {
                robot.drive(1, 0)
                SystemClock.sleep(65)
                val latest = robot.telemetry ?: break
                wheelSpeed = maxOf(wheelSpeed, kotlin.math.abs(latest.leftWheel), kotlin.math.abs(latest.rightWheel))
            }
        } finally { robot.stop() }
        val stopped = observe { robot.telemetry?.let { kotlin.math.abs(it.leftWheel) < 2 && kotlin.math.abs(it.rightWheel) < 2 } == true }
        val after = checkNotNull(robot.telemetry)
        val distance = kotlin.math.hypot(after.x - before.x, after.y - before.y)
        actions += "Drive peak ${"%.1f".format(wheelSpeed)} mm/s, odometry ${"%.1f".format(distance)} mm, stop ${if (stopped) "confirmed" else "unconfirmed"}"
        return actions.joinToString(" | ", prefix = " | ")
    }

    private fun observe(timeout: Long = 1800, condition: () -> Boolean): Boolean {
        val end = SystemClock.elapsedRealtime() + timeout
        while (SystemClock.elapsedRealtime() < end) {
            if (condition()) return true
            SystemClock.sleep(25)
        }
        return false
    }

    private fun verifyTransport() {
        val received = LinkedBlockingQueue<Int>()
        val loopback = InetAddress.getLoopbackAddress()
        val jpg = ByteArrayOutputStream().also {
            val marker = com.google.zxing.qrcode.QRCodeWriter().encode("COZMO:4", com.google.zxing.BarcodeFormat.QR_CODE, 140, 140)
            val pixels = IntArray(320 * 240) { android.graphics.Color.WHITE }
            for (y in 0 until 140) for (x in 0 until 140) if (marker[x, y]) {
                pixels[(y + 50) * 320 + x + 90] = android.graphics.Color.BLACK
            }
            val image = Bitmap.createBitmap(pixels, 320, 240, Bitmap.Config.ARGB_8888)
            try { image.compress(Bitmap.CompressFormat.JPEG, 85, it) } finally { image.recycle() }
        }.toByteArray()
        DatagramSocket(0, loopback).use { server ->
            server.soTimeout = 100
            val pickedUp = java.util.concurrent.atomic.AtomicBoolean(false)
            val charging = java.util.concurrent.atomic.AtomicBoolean(false)
            val robot = LiveRobot { DatagramSocket().apply { connect(loopback, server.localPort) } }
            val peer = thread(isDaemon = true, name = "Cozmo test peer") {
                val packet = DatagramPacket(ByteArray(4096), 4096)
                var initial = false
                var imageSent = false
                while (!server.isClosed) {
                    try {
                        packet.length = packet.data.size
                        server.receive(packet)
                        val frame = Wire.decode(packet.data, packet.length) ?: continue
                        fun respond(sequence: Int, ack: Int, vararg packets: ByteArray) {
                            val bytes = Wire.frame(9, sequence, ack, packets.fold(byteArrayOf()) { a, b -> a + b })
                            server.send(DatagramPacket(bytes, bytes.size, packet.address, packet.port))
                        }
                        fun telemetry(): ByteArray {
                            val state = little(91)
                            state.putFloat(72, 4.0f)
                            val flags = (if (pickedUp.get()) 8 else 0) or (if (charging.get()) 0x1000 else 0)
                            state.putInt(76, flags)
                            return event(5, 0xf0, state.array())
                        }
                        when (frame.type) {
                            1 -> {
                                val firmware = "{\"version\":2457,\"build\":\"PRODUCTION\"}".encodeToByteArray()
                                respond(1, 0, byteArrayOf(2, 0, 0), event(4, 0xee, firmware))
                                initial = true
                            }
                            7 -> if (initial) {
                                val command = packet.data[17].toInt() and 255
                                received.add(command)
                                respond(0, frame.first, telemetry())
                                if (command == 0x0a) {
                                    val available = little(9).putInt(1234).putInt(1).put((-44).toByte()).array()
                                    respond(0, frame.first, event(5, 0xf3, available))
                                }
                                if (command == 0x05 && packet.data[22].toInt() == 0) {
                                    val state = little(13).putInt(7).putInt(1234).putInt(1).put(1).array()
                                    val tap = little(10).putInt(40).putInt(7).put(10).put(70).array()
                                    respond(3, frame.first, event(4, 0xd0, state), event(4, 0xb9, tap))
                                }
                                if (command == 0x4c && !imageSent) {
                                    imageSent = true
                                    val chunks = jpg.toList().chunked(850)
                                    chunks.forEachIndexed { index, chunk ->
                                        val image = little(20 + chunk.size).putInt(0).putInt(7).putInt(0)
                                            .put(5).put(4).put(if (index == chunks.lastIndex) chunks.size.toByte() else 0).put(index.toByte())
                                            .putShort(0).putShort(chunk.size.toShort()).put(chunk.toByteArray()).array()
                                        respond(0, frame.first, event(5, 0xf2, image))
                                    }
                                }
                            }
                            11 -> respond(0, 0, telemetry())
                            3 -> { received.add(0x103); break }
                        }
                    } catch (_: SocketTimeoutException) {
                        continue
                    } catch (_: java.net.SocketException) {
                        break
                    }
                }
            }
            try {
                robot.connect()
                await("telemetry") { robot.telemetry?.voltage == 4f }
                await("camera") { robot.image?.width == 320 }
                await("camera marker") { 4 in robot.detection.markers }
                await("cube connection") { robot.cubeIds == listOf(7) }
                await("cube tap") { robot.tap?.first == 0 }
                robot.lightCube(0, 0x00ff00)
                await("cube light") { received.contains(0x04) }
                robot.speakChirp(Mood.HAPPY)
                await("speaker packet") { received.contains(0x8e) }
                await("wheel command") {
                    robot.drive(1, 0)
                    received.contains(Wire.WHEELS)
                }
                pickedUp.set(true)
                await("pickup telemetry") { robot.telemetry?.pickedUp == true }
                await("stop on pickup") { received.contains(Wire.STOP) }
                pickedUp.set(false)
                charging.set(true)
                await("charger telemetry") { robot.telemetry?.onCharger == true }
                received.clear()
                robot.leaveCharger()
                await("charger departure begins") { received.contains(Wire.WHEELS) }
                received.clear()
                charging.set(false)
                await("drive continues after contacts clear") { received.contains(Wire.WHEELS) && robot.telemetry?.onCharger == false }
                robot.stop()
                await("departure stop") { received.contains(Wire.STOP) }
                robot.disconnect()
                await("disconnect") { received.contains(0x103) && !robot.connected }
            } finally { robot.close(); server.close(); peer.join(1000) }
        }
    }

    private fun event(kind: Int, id: Int, data: ByteArray) =
        little(data.size + 4).put(kind.toByte()).putShort((data.size + 1).toShort())
            .put(id.toByte()).put(data).array()

    private fun await(label: String, condition: () -> Boolean) {
        val until = SystemClock.elapsedRealtime() + 4500
        while (!condition()) {
            check(SystemClock.elapsedRealtime() < until) { "Timed out waiting for $label" }
            SystemClock.sleep(20)
        }
    }
}
