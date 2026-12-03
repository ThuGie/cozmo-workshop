package workshop.cozmo.arcade

import kotlin.math.*
import kotlin.random.Random

internal enum class VocalEffect { YAWN, SIGH, GIGGLE, SNORE, GRUMBLE, GASP, BABBLE, WHIMPER }

private data class VoiceShape(val pitch: Double, val first: Double, val second: Double, val breath: Double)
private data class VoiceBeat(val ms: Int, val start: VoiceShape, val end: VoiceShape, val volume: Double = 1.0)

private fun shape(pitch: Int, first: Int, second: Int, breath: Double = .14) =
    VoiceShape(pitch.toDouble(), first.toDouble(), second.toDouble(), breath)

private fun beat(ms: Int, start: VoiceShape, end: VoiceShape = start, volume: Double = 1.0) =
    VoiceBeat(ms, start, end, volume)

private val silence = shape(0, 400, 900, 0.0)

internal fun vocalize(effect: VocalEffect, variant: Int = Random.nextInt(3)): List<ByteArray> {
    val beats = when (effect) {
        VocalEffect.YAWN -> listOf(
            beat(460, shape(0, 570, 1700, .93), shape(0, 640, 1510, .85), .48),
            beat(1440, shape(270, 810, 1540, .28), shape(165, 540, 1020, .25)),
            beat(1120, shape(165, 540, 1020, .26), shape(125, 390, 790, .72), .61)
        )
        VocalEffect.SIGH -> listOf(
            beat(120, shape(0, 770, 1600, 1.0), volume = .35),
            beat(780, shape(185, 660, 1540, .34), shape(90, 365, 1020, .97), .68)
        )
        VocalEffect.GIGGLE -> listOf(
            beat(120, shape(360, 530, 2100), shape(510, 650, 2000)), beat(50, silence, volume = 0.0),
            beat(110, shape(405, 590, 2200), shape(590, 550, 1960)), beat(60, silence, volume = 0.0),
            beat(130, shape(480, 610, 1900), shape(330, 530, 1820)), beat(60, silence, volume = 0.0),
            beat(195, shape(330, 470, 1600, .3), shape(240, 430, 1600, .7), .75)
        )
        VocalEffect.SNORE -> listOf(
            beat(700, shape(110, 340, 790, .58), shape(75, 270, 625, .38), .8),
            beat(160, silence, volume = 0.0),
            beat(535, shape(85, 420, 950, .27), shape(0, 280, 680, .95), .64)
        )
        VocalEffect.GRUMBLE -> listOf(
            beat(490, shape(128, 480, 1060, .2), shape(95, 360, 850, .5)),
            beat(130, silence, volume = 0.0),
            beat(300, shape(150, 500, 1280, .24), shape(110, 360, 920, .37), .83)
        )
        VocalEffect.GASP -> listOf(
            beat(185, shape(0, 840, 2200, 1.0), shape(420, 720, 1850, .33), .78),
            beat(280, shape(490, 570, 1200, .13), shape(270, 385, 850, .37))
        )
        VocalEffect.BABBLE -> listOf(
            beat(145, shape(250, 380, 920), shape(305, 650, 1520)), beat(35, silence, volume = 0.0),
            beat(205, shape(330, 480, 2050), shape(245, 610, 1320)), beat(60, silence, volume = 0.0),
            beat(220, shape(270, 580, 1500), shape(350, 370, 850))
        )
        VocalEffect.WHIMPER -> listOf(
            beat(340, shape(330, 490, 1910, .27), shape(214, 365, 1210, .49)),
            beat(110, silence, volume = 0.0),
            beat(365, shape(200, 465, 1590, .31), shape(150, 300, 920, .6), .6)
        )
    }

    val random = Random(effect.ordinal * 17 + variant)
    val pitchShift = listOf(.92, 1.0, 1.09)[variant.coerceIn(0, 2)]
    val samples = ArrayList<Int>()
    var phase = 0.0
    var noise = 0.0
    var previousSource = 0.0
    val low = Resonance()
    val high = Resonance()
    for (segment in beats) {
        val count = segment.ms * 22050 / 1000
        for (index in 0 until count) {
            val p = index.toDouble() / count
            fun blend(a: Double, b: Double) = a + p * (b - a)
            val fundamental = blend(segment.start.pitch, segment.end.pitch) * pitchShift
            phase = (phase + fundamental / 22050.0) % 1.0
            val glottal = if (phase < .57 && fundamental > 25) sin(PI * phase / .57).pow(2) else 0.0
            val air = random.nextDouble(-1.0, 1.0)
            noise = .35 * noise + .65 * air
            val breath = blend(segment.start.breath, segment.end.breath)
            val source = glottal * (1 - breath * .78) + noise * breath * .12
            val impulse = source - .78 * previousSource
            previousSource = source
            val filtered = low.apply(impulse, blend(segment.start.first, segment.end.first), 105.0) +
                .66 * high.apply(impulse, blend(segment.start.second, segment.end.second), 150.0)
            val swell = minOf(index / 370.0, (count - index - 1) / 610.0, 1.0)
            samples += ((filtered * .93 + impulse * .15 + glottal * .20) * swell * segment.volume * 16000).toInt()
        }
    }
    return packLeveledSpeech(samples.toIntArray())
}

private class Resonance {
    private var previous = 0.0
    private var older = 0.0

    fun apply(input: Double, frequency: Double, bandwidth: Double): Double {
        val radius = exp(-PI * bandwidth / 22050.0)
        val output = (1 - radius) * input + 2 * radius * cos(2 * PI * frequency / 22050.0) * previous -
            radius * radius * older
        older = previous
        previous = output
        return output
    }
}
