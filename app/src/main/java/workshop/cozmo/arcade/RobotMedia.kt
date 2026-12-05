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
    val pixels=ProceduralEyes.render(mood)
    return encodeDisplayFrame(pixels)
}

internal fun encodeDisplayFrame(pixels: BooleanArray): ByteArray {
    require(pixels.size==128*32)
    for(columns in intArrayOf(1,2,4,8)) {
        val encoded=encodeFacePixels { x,y -> pixels[y*128+(x/columns*columns+columns/2).coerceAtMost(127)] }
        if(encoded.size<=188) return encoded
    }
    // The compressed firmware message has a fixed limit. Retain readable eyes
    // if a future authored frame is too detailed for that limit.
    return encodeFacePixels { x,y -> (x in 31..52 || x in 75..96) && y in 7..24 }
}

internal fun encodeFacePixels(pixel: (Int, Int) -> Boolean): ByteArray {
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
            val color = pixel(at, y)
            val start = y
            while (y < HEIGHT && pixel(at, y) == color) y++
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

internal fun packLeveledSpeech(pcm: IntArray, targetRms: Double = 15000.0, raiseOnly: Boolean = true): List<ByteArray> {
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
    val scale = if (rms == 0.0) 1.0 else (targetRms / rms).coerceIn(if(raiseOnly) 1.0 else 0.1, if(raiseOnly) 10.0 else 2.0)
    return List((pcm.size + 743) / 744) { frame ->
        ByteArray(744) { index ->
            val sample = pcm.getOrElse(frame * 744 + index) { 0 }
            // Soft limiting raises speech level without hard clipping its transients.
            encodeCozmoSample((29000.0 * kotlin.math.tanh(sample * scale / 29000.0)).toInt())
        }
    }
}

internal fun chirp(mood: Mood): List<ByteArray> = vocalize(when (mood) {
    Mood.HAPPY -> VoiceIntent.GIGGLE
    Mood.SAD -> VoiceIntent.DISAPPOINTMENT
    Mood.ANGRY -> VoiceIntent.FRUSTRATION
    Mood.SURPRISED -> VoiceIntent.SURPRISE
    Mood.SLEEPY -> VoiceIntent.YAWN
    Mood.CURIOUS -> VoiceIntent.CURIOUS
    Mood.EXCITED -> VoiceIntent.DELIGHT
}, System.nanoTime().toInt())
internal enum class SoundCue(val title: String, val mood: Mood) {
    GREETING("Greeting", Mood.HAPPY), GOODBYE("Goodbye", Mood.SAD), THINKING("Thinking", Mood.CURIOUS),
    WIN("Win", Mood.EXCITED), MISS("Miss", Mood.SAD), TIE("Tie", Mood.CURIOUS),
    CUBE_FOUND("Cube found", Mood.SURPRISED), CUBE_TAP("Cube tap", Mood.HAPPY),
    SNACK("Snack", Mood.HAPPY), CHARGING("Charging", Mood.SLEEPY), PICKED_UP("Picked up", Mood.SURPRISED),
    READY("Ready", Mood.EXCITED), WARNING("Warning", Mood.ANGRY), CHECKUP("Checkup", Mood.CURIOUS);

    fun frames(): List<ByteArray> = vocalize(when (this) {
        GREETING -> VoiceIntent.GREETING
        GOODBYE -> VoiceIntent.GOODBYE
        THINKING, TIE -> VoiceIntent.THINK
        WIN -> VoiceIntent.WIN
        READY -> VoiceIntent.ANTICIPATION
        MISS -> VoiceIntent.LOSE
        CUBE_FOUND -> VoiceIntent.SURPRISE
        PICKED_UP -> VoiceIntent.PICKUP
        CUBE_TAP -> VoiceIntent.GIGGLE
        SNACK -> VoiceIntent.SNACK
        CHARGING -> VoiceIntent.CHARGING
        WARNING -> VoiceIntent.FRUSTRATION
        CHECKUP -> VoiceIntent.CHECKUP
    }, System.nanoTime().toInt())
}
internal class CameraAssembler {
    var status="Waiting for first image chunk";private set
    private var frameWidth=320
    private var frameHeight=240
    fun reset() { completed=null;next=0;count=0;bytes.reset();status="Restarting image assembly" }
    var lastFrameTimestamp=0L;private set
    var frameArrivedAt=0L;private set
    var nativeWidth=0;private set
    var nativeHeight=0;private set
    var color=false;private set
    private var completed: Int?=null
    private var frameEncoding=0
    private var frameResolution=0
    private var frame = 0
    private var next = 0
    private var count = 0
    private val bytes = ByteArrayOutputStream()

    fun append(payload: ByteArray): Bitmap? {
        if (payload.size < 20) { status="Camera chunk header is truncated";return null }
        val header = payload.reader()
        val timestamp=header.int.toLong() and 0xffffffffL
        val id = header.int
        header.int
        val encoding = header.u8()
        val resolution = header.u8()
        val total = header.u8()
        val index = header.u8()
        header.short
        val length = header.u16()
        if ((total != 0 && index >= total) || length != header.remaining()) { status="Camera chunk length or sequence is invalid";return null }
        if(index==0) {
            val size=when(resolution) { 0->16 to 16;1->40 to 30;2->80 to 60;3->160 to 120;4->320 to 240;5->400 to 296;6->640 to 480;else->null }
            if(size==null) { status="Unsupported camera resolution $resolution";return null }
            frameWidth=size.first;frameHeight=size.second
        }
        if(index==0 && completed?.let { (id-it).toInt()<=0 }==true) return null
        if (index == 0) {
            lastFrameTimestamp=timestamp
            frameArrivedAt=android.os.SystemClock.elapsedRealtime()
            frameEncoding=encoding;frameResolution=resolution
            frame = id
            count = total
            next = 0
            bytes.reset()
        }
        // Some firmware reports the chunk count only in the final chunk.
        if (id != frame || index != next || count != 0 && total != 0 && count != total ||
            bytes.size() + length > frameWidth * frameHeight * 3) { status="Camera frame lost a chunk";return null }
        // Firmware 2457 supplies count and capture time on the final chunk;
        // earlier chunks can legitimately contain zero in both fields.
        // Only accept metadata after this chunk's image ID/order was validated.
        if (timestamp != 0L) lastFrameTimestamp=timestamp
        if (total > 0) count = total
        bytes.write(payload, 20, length)
        next++
        if (count == 0 || next != count) { status="Receiving image $id: $next/${if(count==0) "?" else count} chunks";return null }
        val data = bytes.toByteArray()
        val jpeg = when (frameEncoding) {
            5, 6, 7 -> data
            8, 9 -> minimizedJpeg(data,frameWidth,frameHeight) ?: run { status="Invalid minimized JPEG";return null }
            else -> { status="Unsupported camera encoding $frameEncoding";return null }
        }
        val bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: run { status="JPEG decode failed: encoding $frameEncoding, ${jpeg.size} bytes";return null }
        status="Decoded image $id (${bitmap.width}x${bitmap.height})"
        completed=id;nativeWidth=bitmap.width;nativeHeight=bitmap.height
        color=when(frameEncoding) { 5->false;6,7->true;else->data.firstOrNull()?.toInt()!=0 }
        return if (bitmap.width == frameWidth/2 && bitmap.height == frameHeight) Bitmap.createScaledBitmap(bitmap, frameWidth, frameHeight, true)
        else bitmap
    }

    private fun minimizedJpeg(data: ByteArray,fullWidth: Int,height: Int): ByteArray? {
        if (data.size < 2) return null
        val color = data[0].toInt() != 0
        val header = CameraHeaders.header(color)
        val width = if (color) fullWidth/2 else fullWidth
        header[0x5e] = (height shr 8).toByte()
        header[0x5f] = height.toByte()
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
