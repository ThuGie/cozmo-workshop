package workshop.cozmo.arcade

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder

// Connection establishment from the public PyCozmo protocol documentation.
internal object RobotProbe {
    private val magic = byteArrayOf(0x43, 0x4f, 0x5a, 3, 0x52, 0x45, 1)
    fun frame(type: Byte, sequence: Short): ByteArray = ByteBuffer.allocate(14)
        .order(ByteOrder.LITTLE_ENDIAN).put(magic).put(type).putShort(sequence)
        .putShort(sequence).putShort(0).array()

    fun accepted(bytes: ByteArray, length: Int): Boolean =
        length >= 14 && magic.indices.all { bytes[it] == magic[it] } &&
            (bytes[7] == 2.toByte() || bytes[7] == 9.toByte())

    suspend fun check(manager: ConnectivityManager): String = withContext(Dispatchers.IO) {
        @Suppress("DEPRECATION")
        val network = manager.allNetworks.firstOrNull { candidate ->
            manager.getNetworkCapabilities(candidate)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                manager.getLinkProperties(candidate)?.linkAddresses?.any {
                    it.address.hostAddress?.startsWith("172.31.1.") == true
                } == true
        } ?: return@withContext "Join Cozmo’s Wi-Fi in Android Settings first."

        try {
            DatagramSocket().use { socket ->
                network.bindSocket(socket)
                socket.connect(InetAddress.getByAddress(byteArrayOf(172.toByte(), 31, 1, 1)), 5551)
                socket.soTimeout = 1400
                val reset = frame(1, 1)
                socket.send(DatagramPacket(reset, reset.size))
                try {
                    val response = DatagramPacket(ByteArray(2048), 2048)
                    socket.receive(response)
                    if (accepted(response.data, response.length)) "Cozmo responded. Robot controls still require hardware verification."
                    else "Cozmo returned an unrecognized response."
                } finally {
                    val disconnect = frame(3, 0)
                    runCatching { socket.send(DatagramPacket(disconnect, disconnect.size)) }
                }
            }
        } catch (_: SocketTimeoutException) {
            "Cozmo did not respond. Check its Wi-Fi and close the stock app."
        } catch (_: java.io.IOException) {
            "The Wi-Fi connection was interrupted. Rejoin Cozmo and try again."
        }
    }
}
