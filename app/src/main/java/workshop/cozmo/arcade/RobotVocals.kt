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
    SNACK(1.0, 250.0, 4, 0.04), CHECKUP(0.85, 270.0, 3, 0.02),
    REQUEST(1.15,275.0,3,.025), REFUSAL(.65,190.0,2,.035),
    BORED(1.8,180.0,2,.1), CONFUSED(1.1,230.0,3,.035),
    REWARD(1.2,330.0,4,.02), ALARM(.6,400.0,2,.035),
    CAT(1.6,320.0,2,.05), DOG(1.5,160.0,2,.12),
    WAKE(3.15,180.0,1,.08), CONNECT(.75,300.0,3,.015), GOODBYE(1.3,235.0,3,.04),
    WIN(1.65,345.0,5,.025), LOSE(1.9,170.0,3,.09), PRIDE(1.1,270.0,3,.025),
    FEAR(.85,360.0,3,.11), PAIN(.45,410.0,1,.12), DIZZY(1.7,210.0,4,.09),
    PICKUP(.9,350.0,2,.04), PUTDOWN(.8,265.0,2,.025), THINK(1.15,205.0,3,.035),
    CHARGING(1.4,175.0,3,.035), LOW_BATTERY(1.7,145.0,2,.12),
    HICCUP(.35,280.0,1,.07), SNEEZE(1.05,290.0,3,.2), FIRETRUCK(3.6,420.0,6,.01)
}
internal fun behaviorVoice(behavior: Behavior): VoiceIntent = when (behavior) {
    Behavior.REST -> VoiceIntent.YAWN
    Behavior.CHARGE -> VoiceIntent.CHARGING
    Behavior.GREET -> VoiceIntent.GREETING
    Behavior.TAP -> VoiceIntent.GIGGLE
    Behavior.INVITE -> VoiceIntent.REQUEST
    Behavior.BORED -> VoiceIntent.BORED
    Behavior.EXPLORE -> VoiceIntent.ANTICIPATION
    Behavior.CUBE_PLAY -> VoiceIntent.EFFORT
    else -> VoiceIntent.CURIOUS
}
internal fun vocalize(behavior: Behavior, seed: Int): List<ByteArray> = vocalize(behaviorVoice(behavior),seed)
/** Original formant-synthesized vocal language. No stock media or model is required. */
internal fun vocalize(intent: VoiceIntent, seed: Int): List<ByteArray> {
    when(intent) {
        VoiceIntent.WAKE,VoiceIntent.YAWN,VoiceIntent.SIGH,
        VoiceIntent.GIGGLE,VoiceIntent.LAUGH,VoiceIntent.GREETING -> return socialVocal(intent,Random(seed))
        else -> Unit
    }
    if(intent==VoiceIntent.FIRETRUCK) {
        var phase=0.0
        val pcm=IntArray((intent.duration*22050).toInt()) { i ->
            val t=i/22050.0
            val hz=430+210*(.5-.5*cos(t*PI*3.3))
            phase+=2*PI*hz/22050
            val fade=minOf(1.0,t/.035,(intent.duration-t)/.09).coerceIn(0.0,1.0)
            ((sin(phase)+.17*sin(phase*2))*7500*fade).toInt()
        }
        return packLeveledSpeech(pcm,targetRms=5500.0,raiseOnly=false)
    }
    val random = Random(seed)
    val variation = 0.94 + random.nextDouble() * 0.12
    // These five duration ranges come from measured reference-family recordings;
    // synthesis and articulation remain independently authored replacements.
    val duration = when(intent) {
        VoiceIntent.YAWN->random.nextDouble(3.13,3.18)
        VoiceIntent.SIGH->random.nextDouble(.89,1.77)
        VoiceIntent.GIGGLE->random.nextDouble(.43,1.33)
        VoiceIntent.LAUGH->random.nextDouble(.43,.82)
        VoiceIntent.SNORE->random.nextDouble(.51,2.60)
        else->intent.duration*variation
    }
    val articulation=DoubleArray(intent.syllables) { random.nextDouble(.78,1.18) }
    // Authored vowel articulation and melodic syllables give each intent its
    // own cadence instead of repeating one oscillator contour at new pitches.
    val vowels=when(intent) {
        VoiceIntent.GREETING -> intArrayOf(0,2,1)
        VoiceIntent.CURIOUS -> intArrayOf(3,0)
        VoiceIntent.ANTICIPATION -> intArrayOf(4,1)
        VoiceIntent.EFFORT -> intArrayOf(3,4)
        VoiceIntent.SURPRISE -> intArrayOf(0)
        VoiceIntent.DELIGHT -> intArrayOf(1,0,1,2)
        VoiceIntent.FRUSTRATION -> intArrayOf(4,0,4)
        VoiceIntent.DISAPPOINTMENT -> intArrayOf(0,3)
        VoiceIntent.LAUGH -> intArrayOf(0,0,0,0,0)
        VoiceIntent.GIGGLE -> intArrayOf(1,1,2,1)
        VoiceIntent.SIGH,VoiceIntent.SLEEP -> intArrayOf(3)
        VoiceIntent.YAWN -> intArrayOf(0)
        VoiceIntent.SNORE -> intArrayOf(4,3)
        VoiceIntent.SNACK -> intArrayOf(4,4,3,4)
        VoiceIntent.CHECKUP -> intArrayOf(1,3,2)
        VoiceIntent.REQUEST -> intArrayOf(3,0,1)
        VoiceIntent.REFUSAL -> intArrayOf(4,3)
        VoiceIntent.BORED -> intArrayOf(0,3)
        VoiceIntent.CONFUSED -> intArrayOf(3,1,3)
        VoiceIntent.REWARD -> intArrayOf(0,1,2,1)
        VoiceIntent.ALARM -> intArrayOf(0,1)
        VoiceIntent.CAT -> intArrayOf(1,3)
        VoiceIntent.DOG -> intArrayOf(4,3)
        VoiceIntent.WAKE -> intArrayOf(3,0,1)
        VoiceIntent.CONNECT -> intArrayOf(2,1,0)
        VoiceIntent.GOODBYE -> intArrayOf(0,2,3)
        VoiceIntent.WIN -> intArrayOf(0,1,2,0,1)
        VoiceIntent.LOSE -> intArrayOf(0,4,3)
        VoiceIntent.PRIDE -> intArrayOf(4,0,2)
        VoiceIntent.FEAR -> intArrayOf(1,1,3)
        VoiceIntent.PAIN -> intArrayOf(0)
        VoiceIntent.DIZZY -> intArrayOf(3,0,3,4)
        VoiceIntent.PICKUP -> intArrayOf(0,1)
        VoiceIntent.PUTDOWN -> intArrayOf(3,2)
        VoiceIntent.THINK -> intArrayOf(4,3,4)
        VoiceIntent.CHARGING -> intArrayOf(3,2,4)
        VoiceIntent.LOW_BATTERY -> intArrayOf(3,4)
        VoiceIntent.HICCUP -> intArrayOf(1)
        VoiceIntent.SNEEZE -> intArrayOf(0,1,4)
        VoiceIntent.FIRETRUCK -> intArrayOf(0,1)
    }
    val formants=arrayOf(700.0 to 1150.0,300.0 to 2300.0,450.0 to 1800.0,350.0 to 850.0,500.0 to 1300.0)
    val melody=when(intent) {
        VoiceIntent.GREETING -> doubleArrayOf(1.0,1.22,1.08)
        VoiceIntent.CURIOUS -> doubleArrayOf(.85,1.25)
        VoiceIntent.DELIGHT -> doubleArrayOf(1.0,1.2,1.35,1.15)
        VoiceIntent.CHECKUP -> doubleArrayOf(1.0,.9,1.2)
        VoiceIntent.LAUGH,VoiceIntent.GIGGLE -> doubleArrayOf(1.15,1.07,1.0,.95,.9)
        VoiceIntent.FRUSTRATION -> doubleArrayOf(1.05,1.0,.8)
        VoiceIntent.REQUEST -> doubleArrayOf(.85,1.0,1.3)
        VoiceIntent.REFUSAL -> doubleArrayOf(1.1,.75)
        VoiceIntent.BORED -> doubleArrayOf(1.15,.8)
        VoiceIntent.CONFUSED -> doubleArrayOf(1.0,.8,1.25)
        VoiceIntent.REWARD -> doubleArrayOf(.9,1.05,1.2,1.5)
        VoiceIntent.ALARM -> doubleArrayOf(1.0,1.35)
        VoiceIntent.CAT -> doubleArrayOf(1.25,.8)
        VoiceIntent.DOG -> doubleArrayOf(.95,.8)
        VoiceIntent.WAKE -> doubleArrayOf(.65,.9,1.3)
        VoiceIntent.CONNECT -> doubleArrayOf(.85,1.1,1.35)
        VoiceIntent.GOODBYE -> doubleArrayOf(1.2,1.0,.75)
        VoiceIntent.WIN -> doubleArrayOf(1.0,1.25,1.0,1.4,1.6)
        VoiceIntent.LOSE -> doubleArrayOf(1.3,.9,.65)
        VoiceIntent.PRIDE -> doubleArrayOf(.8,1.2,1.0)
        VoiceIntent.FEAR -> doubleArrayOf(1.1,1.35,1.2)
        VoiceIntent.DIZZY -> doubleArrayOf(1.3,.7,1.15,.8)
        VoiceIntent.PICKUP -> doubleArrayOf(.8,1.5)
        VoiceIntent.PUTDOWN -> doubleArrayOf(1.2,.9)
        VoiceIntent.THINK -> doubleArrayOf(.9,1.05,.8)
        VoiceIntent.CHARGING -> doubleArrayOf(1.1,.9,.8)
        VoiceIntent.LOW_BATTERY -> doubleArrayOf(1.1,.7)
        VoiceIntent.SNEEZE -> doubleArrayOf(.6,1.1,1.5)
        else -> doubleArrayOf(1.0)
    }
    val rate = 22050.0
    var phase = 0.0
    val pcm = IntArray((duration * rate).toInt()) { i ->
        val t = i / rate
        val progress = t / duration
        val syllable=(progress*intent.syllables).toInt().coerceAtMost(intent.syllables-1)
        val local = (progress * intent.syllables) % 1.0
        val envelope = sin(PI * local).coerceAtLeast(0.0).pow(if (intent.breath > 0.09) 0.7 else 1.8) * sin(PI * progress).coerceAtLeast(0.0).pow(0.35)
        val contour = when (intent) {
            VoiceIntent.SIGH, VoiceIntent.DISAPPOINTMENT -> 1.3 - progress * 0.65
            VoiceIntent.SURPRISE -> 0.8 + progress * 0.75
            VoiceIntent.YAWN -> 0.85 + 0.5 * sin(progress * PI)
            VoiceIntent.SNORE -> 0.9 + 0.15 * sin(progress * PI * 4)
            VoiceIntent.DIZZY -> 1.0+.3*sin(progress*PI*7)
            VoiceIntent.FEAR -> 1.1+.08*sin(t*95)
            VoiceIntent.HICCUP -> .7+.8*sin(progress*PI).pow(3)
            VoiceIntent.SNEEZE -> if(progress<.7) .65+progress*.5 else 1.5-(progress-.7)*2
            VoiceIntent.WAKE -> .65+progress*.5
            VoiceIntent.LOW_BATTERY -> 1.2-progress*.55
            else -> 1.0 + 0.22 * sin(progress * PI * 2)
        }
        val pitch = intent.pitch * variation * articulation[syllable] * melody[syllable % melody.size] * contour * (1 + 0.025 * sin(t * 40))
        phase += 2 * PI * pitch / rate
        val vowel=formants[vowels[syllable % vowels.size]]
        val f1=vowel.first+50*sin(local*PI)
        val f2=vowel.second+80*sin(local*PI*2)
        var voice = 0.0
        for (h in 1..16) {
            val frequency = pitch * h
            val gain = exp(-((frequency - f1) / 230).pow(2)) + 0.55 * exp(-((frequency - f2) / 350).pow(2)) + 0.12 / h
            voice += sin(phase * h) * gain
        }
        val breath = (random.nextDouble() * 2 - 1) * intent.breath
        (tanh((voice * 0.5 + breath) * envelope) * 17000).toInt()
    }
    if(intent==VoiceIntent.SNORE) shapeReferenceDynamics(pcm,intent)
    return packLeveledSpeech(pcm,targetRms=6500.0,raiseOnly=false)
}

/** Separate breath, glottal pulses and mouth resonances for sustained and social calls. */
private fun socialVocal(intent: VoiceIntent,random: Random): List<ByteArray> {
    val laughing=intent==VoiceIntent.GIGGLE || intent==VoiceIntent.LAUGH
    val hello=intent==VoiceIntent.GREETING
    val sigh=intent==VoiceIntent.SIGH
    val duration=when(intent) {
        VoiceIntent.GIGGLE -> random.nextDouble(.55,1.05)
        VoiceIntent.LAUGH -> random.nextDouble(.58,.82)
        VoiceIntent.GREETING -> random.nextDouble(.75,1.1)
        VoiceIntent.SIGH -> random.nextDouble(1.05,1.55)
        VoiceIntent.WAKE -> random.nextDouble(1.25,1.55)
        else -> random.nextDouble(3.13,3.18)
    }
    val base=when(intent) {
        VoiceIntent.GIGGLE -> 355.0
        VoiceIntent.LAUGH -> 245.0
        VoiceIntent.GREETING -> 285.0
        VoiceIntent.WAKE -> 220.0
        else -> 178.0
    }*random.nextDouble(.92,1.08)
    val beats=if(laughing) random.nextInt(3,6) else 1
    var phase=0.0
    var previousNoise=0.0
    var low=0.0
    var mid=0.0
    var lowPrev=0.0
    var midPrev=0.0
    val samples=IntArray((duration*22050).toInt()) { i ->
        val t=i/22050.0
        val x=t/duration
        val cycle=if(laughing) (x*beats+.11*sin(2*PI*x))%1.0 else x
        val mouth: Double
        val voice: Double
        val air: Double
        val pitch: Double
        when {
            laughing -> {
                mouth=sin(PI*cycle)
                voice=mouth.pow(2.4)
                air=.32*(1-cycle).pow(6)
                pitch=base*(1.22-.38*cycle-.12*x)
            }
            hello -> {
                val first=x<.38
                val syllable=if(first) x/.38 else ((x-.45)/.55).coerceIn(0.0,1.0)
                mouth=if(first) .25+.25*syllable else .85-.55*syllable
                voice=sin(PI*syllable).coerceAtLeast(0.0).pow(.65)
                air=.09*voice
                pitch=base*(if(first) .83+.38*syllable else 1.24-.24*syllable)
            }
            else -> {
                val vowel=((x-.18)/.77).coerceIn(0.0,1.0)
                mouth=sin(PI*vowel)
                voice=mouth.pow(if(sigh) 1.8 else .8)
                val inhale=sin(PI*(x/.25).coerceIn(0.0,1.0))
                val exhale=sin(PI*((x-.67)/.33).coerceIn(0.0,1.0))
                air=.53*inhale+.35*exhale+.09*voice
                pitch=base*(if(sigh) 1.26-.58*x else .82+.56*mouth-.23*x)
            }
        }
        phase=(phase+pitch*(1+.012*sin(2*PI*5*t))/22050)%1.0
        val noise=random.nextDouble(-1.0,1.0)
        val excitation=voice*(exp(-phase*9)-1.0/9)+air*(noise-.65*previousNoise)
        previousNoise=noise
        val f1=310+475*mouth
        val f2=if(hello || intent==VoiceIntent.GIGGLE) 1880+430*(1-mouth) else 890+360*mouth
        val nextLow=.05*excitation+1.94*cos(2*PI*f1/22050)*low-.9409*lowPrev
        val nextMid=.09*excitation+1.90*cos(2*PI*f2/22050)*mid-.9025*midPrev
        lowPrev=low;low=nextLow;midPrev=mid;mid=nextMid
        val fade=minOf(1.0,t/.015,(duration-t)/.035)
        (tanh(1.7*(low+.8*mid+.18*air*noise))*19000*fade).toInt()
    }
    if(intent!=VoiceIntent.WAKE) shapeReferenceDynamics(samples,intent)
    return packLeveledSpeech(samples,targetRms=5500.0,raiseOnly=false)
}

/** Median RMS over twelve equal time windows of each reference family. */
private fun shapeReferenceDynamics(samples: IntArray,intent: VoiceIntent) {
    val levels=when(intent) {
        VoiceIntent.WAKE,VoiceIntent.YAWN -> doubleArrayOf(.71,1.0,.69,.45,.37,.19,.68,.95,.69,.37,.08,0.0)
        VoiceIntent.GIGGLE -> doubleArrayOf(.86,.89,.75,.77,.72,.64,.53,.59,.48,.42,.04,0.0)
        VoiceIntent.LAUGH -> doubleArrayOf(.98,.76,.70,.62,.73,.55,.71,.63,.38,.20,.03,0.0)
        VoiceIntent.SIGH -> doubleArrayOf(.30,.87,.98,.89,.83,.80,.82,.80,.50,.26,0.0,0.0)
        VoiceIntent.SNORE -> doubleArrayOf(.32,.81,.96,.88,.88,.85,.83,.77,.59,.32,.05,0.0)
        else -> return
    }
    val power=DoubleArray(levels.size)
    for(i in samples.indices) power[i*levels.size/samples.size]+=samples[i].toDouble()*samples[i]
    val peak=power.max()
    if(peak<=0) return
    val gains=DoubleArray(levels.size) { i -> (levels[i]/sqrt((power[i]/peak).coerceAtLeast(.01))).coerceAtMost(3.0) }
    for(i in samples.indices) {
        val index=(i.toDouble()*levels.size/samples.size-.5).coerceIn(0.0,levels.lastIndex.toDouble())
        val left=index.toInt()
        val right=minOf(left+1,levels.lastIndex)
        samples[i]=(samples[i]*(gains[left]+(gains[right]-gains[left])*(index-left))).toInt()
    }
}
