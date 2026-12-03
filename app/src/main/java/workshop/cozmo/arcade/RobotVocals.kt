package workshop.cozmo.arcade

import kotlin.math.*
import kotlin.random.Random

internal enum class VoiceIntent(val duration: Double, val pitch: Double, val syllables: Int, val breath: Double) {
    GREETING(1.05, 290.0, 3, 0.02), CURIOUS(0.85, 240.0, 2, 0.02),
    ANTICIPATION(0.75, 220.0, 2, 0.01), EFFORT(0.65, 165.0, 2, 0.06),
    SURPRISE(0.55, 390.0, 1, 0.04), DELIGHT(0.95, 360.0, 4, 0.02),
    FRUSTRATION(1.05, 175.0, 3, 0.06), DISAPPOINTMENT(1.3, 190.0, 2, 0.08),
    LAUGH(0.9, 325.0, 5, 0.045), GIGGLE(0.65, 390.0, 4, 0.03),
    SIGH(1.35, 155.0, 1, 0.14), YAWN(3.1, 170.0, 1, 0.1),
    SNORE(1.8, 95.0, 2, 0.25), SLEEP(1.4, 145.0, 1, 0.12),
    SNACK(1.0, 250.0, 4, 0.04), CHECKUP(0.85, 270.0, 3, 0.02)
}
internal fun vocalize(behavior: Behavior, seed: Int): List<ByteArray> = vocalize(when (behavior) {
    Behavior.REST -> VoiceIntent.YAWN
    Behavior.CHARGE -> VoiceIntent.SLEEP
    Behavior.GREET -> VoiceIntent.GREETING
    Behavior.TAP -> VoiceIntent.GIGGLE
    Behavior.INVITE -> VoiceIntent.DELIGHT
    Behavior.EXPLORE -> VoiceIntent.ANTICIPATION
    Behavior.CUBE_PLAY -> VoiceIntent.EFFORT
    else -> VoiceIntent.CURIOUS
}, seed)
/** Original formant-synthesized vocal language. No stock media or model is required. */
internal fun vocalize(intent: VoiceIntent, seed: Int): List<ByteArray> {
    val random = Random(seed)
    val variation = 0.94 + random.nextDouble() * 0.12
    val duration = intent.duration * variation
    val rate = 22320.0
    var phase = 0.0
    val pcm = IntArray((duration * rate).toInt()) { i ->
        val t = i / rate
        val progress = t / duration
        val local = (progress * intent.syllables) % 1.0
        val envelope = sin(PI * local).coerceAtLeast(0.0).pow(if (intent.breath > 0.09) 0.7 else 1.8) * sin(PI * progress).coerceAtLeast(0.0).pow(0.35)
        val contour = when (intent) {
            VoiceIntent.SIGH, VoiceIntent.DISAPPOINTMENT -> 1.3 - progress * 0.65
            VoiceIntent.SURPRISE -> 0.8 + progress * 0.75
            VoiceIntent.YAWN -> 0.85 + 0.5 * sin(progress * PI)
            VoiceIntent.SNORE -> 0.9 + 0.15 * sin(progress * PI * 4)
            else -> 1.0 + 0.22 * sin(progress * PI * 2)
        }
        val pitch = intent.pitch * variation * contour * (1 + 0.04 * sin(t * 40))
        phase += 2 * PI * pitch / rate
        val f1 = 650 + 200 * sin(progress * PI * 3)
        val f2 = if (intent.breath > 0.09) 1100.0 else 1700.0 + 350 * sin(progress * PI * 2)
        var voice = 0.0
        for (h in 1..16) {
            val frequency = pitch * h
            val gain = exp(-((frequency - f1) / 230).pow(2)) + 0.55 * exp(-((frequency - f2) / 350).pow(2)) + 0.12 / h
            voice += sin(phase * h) * gain
        }
        val breath = (random.nextDouble() * 2 - 1) * intent.breath
        (tanh((voice * 0.5 + breath) * envelope) * 17000).toInt()
    }
    return packLeveledSpeech(pcm)
}
