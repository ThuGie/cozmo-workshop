package workshop.cozmo.arcade

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal fun little(size: Int): ByteBuffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
internal fun ByteArray.reader(): ByteBuffer = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
internal fun ByteBuffer.u8(): Int = get().toInt() and 255
internal fun ByteBuffer.u16(): Int = short.toInt() and 65535

internal data class WirePacket(val kind: Int, val id: Int, val data: ByteArray)
internal data class WireFrame(val type: Int, val first: Int, val ack: Int, val packets: List<WirePacket>)

internal object Wire {
    private val magic = byteArrayOf(67, 79, 90, 3, 82, 69, 1)
    const val STOP = 0x3b
    const val WHEELS = 0x32
    private const val SEQUENCES = 65534

    fun next(value: Int): Int = value % SEQUENCES + 1
    fun distance(first: Int, second: Int): Int = (second - first + SEQUENCES) % SEQUENCES

    fun frame(type: Int, sequence: Int = 0, ack: Int = 0, payload: ByteArray = byteArrayOf()): ByteArray =
        little(14 + payload.size).put(magic).put(type.toByte()).putShort(sequence.toShort())
            .putShort(sequence.toShort()).putShort(ack.toShort()).put(payload).array()

    fun command(sequence: Int, ack: Int, id: Int, data: ByteArray): ByteArray =
        frame(7, sequence, ack, little(4 + data.size).put(4).putShort((data.size + 1).toShort())
            .put(id.toByte()).put(data).array())

    fun decode(raw: ByteArray, length: Int): WireFrame? {
        if (length !in 14..raw.size || !magic.indices.all { raw[it] == magic[it] }) return null
        val input = raw.reader()
        input.limit(length)
        input.position(7)
        val type = input.u8()
        val first = input.u16()
        input.u16()
        val ack = input.u16()
        val packets = mutableListOf<WirePacket>()
        if (type == 9) while (input.hasRemaining()) {
            if (input.remaining() < 3) return null
            val kind = input.u8()
            val size = input.u16()
            if (size > input.remaining()) return null
            val hasId = kind == 4 || kind == 5
            if (hasId && size == 0) return null
            val id = if (hasId) input.u8() else -1
            val data = ByteArray(size - if (hasId) 1 else 0)
            input.get(data)
            packets += WirePacket(kind, id, data)
        }
        return WireFrame(type, first, ack, packets)
    }
}
