package workshop.cozmo.arcade

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.sin

private const val WIDTH = 128
private const val HEIGHT = 32

enum class Mood(val label: String, val pitch: Float) {
    HAPPY("Happy", 1.35f), SAD("Sad", 0.83f), ANGRY("Angry", 0.95f),
    SURPRISED("Surprised", 1.65f), SLEEPY("Sleepy", 0.78f),
    CURIOUS("Curious", 1.22f), EXCITED("Excited", 1.52f);

    fun lit(x: Int, y: Int): Boolean {
        val eye = if (x < 64) 41 else 86
        val dx = x - eye
        val dy = y - 15
        return when (this) {
            HAPPY -> abs(dx) <= 11 && y in (10 + abs(dx) / 3)..(15 + abs(dx) / 3)
            SAD -> abs(dx) <= 11 && dy in ((if (x < 64) -dx else dx) / 2)..((if (x < 64) -dx else dx) / 2 + 8)
            ANGRY -> abs(dx) <= 11 && dy in ((if (x < 64) dx else -dx) / 2 - 2)..9
            SURPRISED -> dx * dx + dy * dy <= 82
            SLEEPY -> abs(dx) <= 10 && y in 18..20
            CURIOUS -> (if (x < 64) dx * dx * 2 + dy * dy else dx * dx + dy * dy * 2) <= 115
            EXCITED -> abs(dx) <= 11 && abs(dy) <= 11 && abs(dx) + abs(dy) < 19
        }
    }
}

internal fun encodeFace(mood: Mood): ByteArray {
    val bytes = mutableListOf<Int>()
    var previous: List<Int>? = null
    var x = 0
    fun omitTrailingSkip() {
        val last = bytes.lastOrNull() ?: return
        if (last and 0x83 == 0x80) bytes.removeAt(bytes.lastIndex)
    }
    fun column(at: Int): List<Int> {
        val runs = mutableListOf<Int>()
        var y = 0
        while (y < HEIGHT) {
            val color = mood.lit(at, y)
            val start = y
            while (y < HEIGHT && mood.lit(at, y) == color) y++
            val count = y - start - 1
            if (count == 31 && !color) return emptyList()
            val control = if (color) { if (y == HEIGHT) 2 else 1 } else 0
            runs += 0x80 + (count shl 2) + control
        }
        return runs
    }
    while (x < WIDTH) {
        val runs = column(x)
        if (runs.isNotEmpty() && runs != previous) {
            bytes.addAll(runs)
            previous = runs
            x++
            continue
        }
        omitTrailingSkip()
        val start = x
        while (x < WIDTH && x - start < 64 && column(x) == runs) x++
        bytes += (if (runs.isEmpty()) 0 else 0x40) + x - start - 1
        previous = runs
    }
    return bytes.map(Int::toByte).toByteArray()
}

internal fun encodeCozmoSample(sample: Int): Byte {
    // Cozmo uses sign-magnitude companding rather than the complemented G.711 code.
    val pcm = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
    val magnitude = if (pcm < 0) pcm.inv() else pcm
    val exponent = 32 - Integer.numberOfLeadingZeros(magnitude ushr 8)
    val mantissa = (magnitude ushr (if (exponent == 0) 4 else exponent + 3)) and 15
    return ((if (pcm < 0) 0x80 else 0) or (exponent shl 4) or mantissa).toByte()
}

internal fun chirp(mood: Mood): List<ByteArray> = List(5) { packet ->
    ByteArray(744) { index ->
        val t = (packet * 744 + index) / 22050.0
        val frequency = 620 * mood.pitch + 170 * sin(t * 15)
        val envelope = sin(index * Math.PI / 744)
        encodeCozmoSample((sin(2 * Math.PI * frequency * t) * 2200 * envelope).toInt())
    }
}

internal class CameraAssembler {
    private var frame = 0
    private var next = 0
    private var count = 0
    private val bytes = ByteArrayOutputStream()

    fun append(payload: ByteArray): Bitmap? {
        if (payload.size < 20) return null
        val header = payload.reader()
        header.position(4)
        val id = header.int
        header.int
        val encoding = header.u8()
        val resolution = header.u8()
        val total = header.u8()
        val index = header.u8()
        header.short
        val length = header.u16()
        if ((total != 0 && index >= total) || length != header.remaining() || resolution != 4) return null
        if (index == 0) {
            frame = id
            count = total
            next = 0
            bytes.reset()
        }
        // Some firmware reports the chunk count only in the final chunk.
        if (id != frame || index != next || count != 0 && total != 0 && count != total ||
            bytes.size() + length > 320 * 240 * 3) return null
        if (total > 0) count = total
        bytes.write(payload, 20, length)
        next++
        if (count == 0 || next != count) return null
        val data = bytes.toByteArray()
        val jpeg = when (encoding) {
            5, 6, 7 -> data
            8, 9 -> minimizedJpeg(data) ?: return null
            else -> return null
        }
        val bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return null
        return if (bitmap.width == 160 && bitmap.height == 240) Bitmap.createScaledBitmap(bitmap, 320, 240, true)
        else bitmap
    }

    private fun minimizedJpeg(data: ByteArray): ByteArray? {
        if (data.size < 2) return null
        val color = data[0].toInt() != 0
        val header = CameraHeaders.header(color)
        val width = if (color) 160 else 320
        header[0x5e] = 0
        header[0x5f] = 240.toByte()
        header[0x60] = (width shr 8).toByte()
        header[0x61] = width.toByte()
        val last = data.indexOfLast { it.toInt() != -1 }
        if (last < 1) return null
        val output = ByteArrayOutputStream(header.size + last + 2)
        output.write(header)
        for (index in 1..last) {
            output.write(data[index].toInt())
            if (data[index].toInt() == -1) output.write(0)
        }
        output.write(255)
        output.write(217)
        return output.toByteArray()
    }
}
