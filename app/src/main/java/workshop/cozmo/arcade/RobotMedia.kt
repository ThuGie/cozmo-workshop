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

internal fun packLeveledSpeech(pcm: IntArray): List<ByteArray> {
    val peak = pcm.maxOfOrNull { kotlin.math.abs(it) } ?: return emptyList()
    val threshold = maxOf(128, peak / 18)
    var active = 0
    var energy = 0.0
    for (sample in pcm) {
        if (kotlin.math.abs(sample) < threshold) continue
        energy += sample.toDouble() * sample
        active++
    }
    val rms = if (active == 0) 0.0 else kotlin.math.sqrt(energy / active)
    val scale = if (rms == 0.0) 1.0 else (15000.0 / rms).coerceIn(1.0, 10.0)
    return List((pcm.size + 743) / 744) { frame ->
        ByteArray(744) { index ->
            val sample = pcm.getOrElse(frame * 744 + index) { 0 }
            // Soft limiting raises speech level without hard clipping its transients.
            encodeCozmoSample((29000.0 * kotlin.math.tanh(sample * scale / 29000.0)).toInt())
        }
    }
}

private data class ChirpNote(val from: Double, val to: Double, val frames: Int)

internal fun chirp(mood: Mood): List<ByteArray> = when (mood) {
    Mood.HAPPY -> vocalize(VocalEffect.GIGGLE)
    Mood.SAD -> vocalize(VocalEffect.SIGH)
    Mood.ANGRY -> vocalize(VocalEffect.GRUMBLE)
    Mood.SURPRISED -> vocalize(VocalEffect.GASP)
    Mood.SLEEPY -> vocalize(VocalEffect.YAWN)
    Mood.CURIOUS -> vocalize(VocalEffect.BABBLE)
    Mood.EXCITED -> SoundCue.WIN.frames()
}

internal enum class SoundCue(val title: String, val mood: Mood, val voice: VocalEffect? = null) {
    GREETING("Greeting", Mood.HAPPY), GOODBYE("Goodbye", Mood.SAD), THINKING("Thinking", Mood.CURIOUS),
    WIN("Win", Mood.EXCITED), MISS("Miss", Mood.SAD), TIE("Tie", Mood.CURIOUS),
    CUBE_FOUND("Cube found", Mood.SURPRISED), CUBE_TAP("Cube tap", Mood.HAPPY),
    SNACK("Snack", Mood.HAPPY), CHARGING("Charging", Mood.SLEEPY), PICKED_UP("Picked up", Mood.SURPRISED),
    READY("Ready", Mood.EXCITED), WARNING("Warning", Mood.ANGRY), CHECKUP("Checkup", Mood.CURIOUS),
    YAWN("Yawn", Mood.SLEEPY, VocalEffect.YAWN), SIGH("Sigh", Mood.SAD, VocalEffect.SIGH),
    GIGGLE("Giggle", Mood.HAPPY, VocalEffect.GIGGLE), SNORE("Snore", Mood.SLEEPY, VocalEffect.SNORE),
    GRUMBLE("Grumble", Mood.ANGRY, VocalEffect.GRUMBLE), GASP("Gasp", Mood.SURPRISED, VocalEffect.GASP),
    BABBLE("Babble", Mood.CURIOUS, VocalEffect.BABBLE), WHIMPER("Whimper", Mood.SAD, VocalEffect.WHIMPER);

    fun frames(): List<ByteArray> = voice?.let { vocalize(it) } ?: synthesizeChirp(when (this) {
        GREETING -> listOf(ChirpNote(520.0, 765.0, 4), ChirpNote(610.0, 890.0, 5))
        GOODBYE -> listOf(ChirpNote(700.0, 560.0, 5), ChirpNote(520.0, 390.0, 7))
        THINKING -> listOf(ChirpNote(355.0, 410.0, 4), ChirpNote(415.0, 460.0, 4), ChirpNote(440.0, 615.0, 6))
        WIN -> listOf(ChirpNote(560.0, 590.0, 3), ChirpNote(785.0, 820.0, 4), ChirpNote(980.0, 1350.0, 7))
        MISS -> listOf(ChirpNote(770.0, 510.0, 5), ChirpNote(490.0, 300.0, 5))
        TIE -> listOf(ChirpNote(610.0, 700.0, 5), ChirpNote(700.0, 610.0, 5))
        CUBE_FOUND -> listOf(ChirpNote(500.0, 920.0, 5), ChirpNote(1060.0, 940.0, 5))
        CUBE_TAP -> listOf(ChirpNote(880.0, 530.0, 3))
        SNACK -> listOf(ChirpNote(380.0, 580.0, 3), ChirpNote(450.0, 600.0, 3), ChirpNote(510.0, 810.0, 5))
        CHARGING -> listOf(ChirpNote(390.0, 320.0, 5), ChirpNote(300.0, 250.0, 8))
        PICKED_UP -> listOf(ChirpNote(330.0, 1120.0, 8))
        READY -> listOf(ChirpNote(610.0, 610.0, 3), ChirpNote(610.0, 610.0, 3), ChirpNote(840.0, 1000.0, 4))
        WARNING -> listOf(ChirpNote(450.0, 385.0, 4), ChirpNote(450.0, 385.0, 4))
        CHECKUP -> listOf(ChirpNote(680.0, 850.0, 3), ChirpNote(530.0, 1020.0, 5))
        YAWN, SIGH, GIGGLE, SNORE, GRUMBLE, GASP, BABBLE, WHIMPER -> error("Voice cue without a voice effect")
    })
}

private fun synthesizeChirp(notes: List<ChirpNote>): List<ByteArray> {
    var phase = 0.0
    return buildList {
        for ((index, note) in notes.withIndex()) {
            if (index > 0) add(ByteArray(744))
            val samples = note.frames * 744
            repeat(note.frames) { frame ->
                add(ByteArray(744) { sample ->
                    val progress = (frame * 744 + sample).toDouble() / samples
                    val frequency = note.from + (note.to - note.from) * progress
                    phase += 2 * Math.PI * frequency / 22050.0
                    val envelope = sin(Math.PI * progress)
                    val tone = sin(phase) + 0.24 * sin(phase * 2)
                    encodeCozmoSample((tone * envelope * 12200).toInt())
                })
            }
        }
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
