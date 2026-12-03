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
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        hardware = arguments?.getString("hardware") == "true"
        duration = arguments?.getString("seconds")?.toIntOrNull()?.coerceIn(10, 1200) ?: 10
        start()
    }

    override fun onStart() {
        val result = Bundle()
        try {
            if (hardware) {
                result.putString("stream", verifyLiveRobot())
            } else {
                verifyTransport()
                verifyVisionModels()
                result.putString("stream", "UDP handshake, telemetry, camera, wheel command, pickup stop, cube discovery and taps, cube lights, speaker packets, disconnect and vision model loading passed.")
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
        val robot = LiveRobot(targetContext) {
            DatagramSocket().apply { connect(InetAddress.getByName("10.0.2.2"), 15551) }
        }
        try {
            robot.connect()
            await("physical telemetry") { robot.telemetry != null }
            await("physical camera") { robot.image != null }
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
            return "Physical ${robot.status} · ${prior?.width}×${prior?.height} · $received camera frames in $duration s · ${robot.cubeIds.size} cubes connected · ${robot.discoveredCubes} advertised · ${robot.rememberedCubes} remembered · ${if (robot.tap == null) "no cube taps" else "cube tap received"}."
        } catch (failure: Throwable) {
            error("${failure.message}; ${robot.status}")
        } finally { robot.close() }
    }

    private fun verifyTransport() {
        val received = LinkedBlockingQueue<Int>()
        val loopback = InetAddress.getLoopbackAddress()
        val jpg = ByteArrayOutputStream().also {
            Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 75, it)
        }.toByteArray()
        DatagramSocket(0, loopback).use { server ->
            server.soTimeout = 100
            val pickedUp = java.util.concurrent.atomic.AtomicBoolean(false)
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
                            if (pickedUp.get()) state.putInt(76, 8)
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
