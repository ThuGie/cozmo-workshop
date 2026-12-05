package workshop.cozmo.arcade

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal data class ReactionBeat(val atMs: Long,val head: Float?=null,val lift: Float?=null,
    val gaze: Float?=null,val light: Int?=null,val backpack: Int?=null)
internal data class ReactionPerformance(val voice: VoiceIntent,val mood: Mood,val beats: List<ReactionBeat>)

/** Authored replacements: one monotonic clock, no wheel movement, cancellable ownership. */
internal object Reactions {
    val firetruck=ReactionPerformance(VoiceIntent.FIRETRUCK,Mood.EXCITED,
        (0..13).map { beat -> ReactionBeat(beat*250L,
            head=if(beat%2==0) .28f else .43f,
            lift=if(beat%4==0) 58f else if(beat%4==2) 32f else null,
            gaze=if(beat%2==0) -.3f else .3f,
            light=if(beat%2==0) 0xff4422 else 0x3366ff) } +
            ReactionBeat(3600,head=.25f,lift=32f,gaze=0f,light=0))
    val greeting=ReactionPerformance(VoiceIntent.GREETING,Mood.HAPPY,listOf(
        ReactionBeat(0,head=.22f,lift=48f,gaze=0f),ReactionBeat(180,head=.46f,lift=76f),
        ReactionBeat(520,head=.3f,gaze=-.18f),ReactionBeat(800,head=.38f,gaze=.18f),
        ReactionBeat(1100,lift=32f,gaze=0f)))
    val invitation=ReactionPerformance(VoiceIntent.REQUEST,Mood.EXCITED,listOf(
        ReactionBeat(0,head=.3f,lift=56f),ReactionBeat(320,head=.48f,gaze=-.2f),
        ReactionBeat(650,head=.24f,gaze=.2f),ReactionBeat(1080,lift=32f,gaze=0f)))
    val bored=ReactionPerformance(VoiceIntent.BORED,Mood.SAD,listOf(
        ReactionBeat(0,head=.12f,gaze=-.35f),ReactionBeat(550,head=-.12f),
        ReactionBeat(1100,head=.18f,gaze=.35f),ReactionBeat(1700,gaze=0f)))
    val rest=ReactionPerformance(VoiceIntent.YAWN,Mood.SLEEPY,listOf(
        ReactionBeat(0,head=.12f,lift=32f),ReactionBeat(450,head=.56f,lift=60f),
        ReactionBeat(1600,head=.35f,lift=44f),ReactionBeat(2600,head=-.15f,lift=32f)))
    val frustrated=ReactionPerformance(VoiceIntent.FRUSTRATION,Mood.ANGRY,listOf(
        ReactionBeat(0,head=.08f,gaze=-.3f),ReactionBeat(240,head=.22f,gaze=.3f),
        ReactionBeat(530,head=.1f,gaze=-.2f),ReactionBeat(1000,head=.2f,gaze=0f)))
    val curious=ReactionPerformance(VoiceIntent.CURIOUS,Mood.CURIOUS,listOf(
        ReactionBeat(0,head=.12f,gaze=-.18f),ReactionBeat(280,head=.38f,gaze=.2f),
        ReactionBeat(780,head=.25f,gaze=0f)))
    val win=ReactionPerformance(VoiceIntent.WIN,Mood.EXCITED,listOf(
        ReactionBeat(0,head=.3f,lift=48f,light=0x48ff99),
        ReactionBeat(300,head=.12f,gaze=-.25f),ReactionBeat(580,head=.4f,gaze=.25f),
        ReactionBeat(900,head=.25f,lift=32f,gaze=0f),ReactionBeat(1350,light=0)))
    val lose=ReactionPerformance(VoiceIntent.LOSE,Mood.SAD,listOf(
        ReactionBeat(0,head=.12f,lift=32f,light=0xff9944),
        ReactionBeat(350,head=-.12f,gaze=-.2f),ReactionBeat(950,head=.1f,gaze=.2f),
        ReactionBeat(1500,head=.25f,gaze=0f,light=0)))
    val proud=ReactionPerformance(VoiceIntent.PRIDE,Mood.HAPPY,listOf(
        ReactionBeat(0,head=.35f),ReactionBeat(350,head=.15f),ReactionBeat(650,head=.3f)))
    val repaired=ReactionPerformance(VoiceIntent.CHECKUP,Mood.HAPPY,listOf(
        ReactionBeat(0,head=.2f,light=0x48ff99),ReactionBeat(330,head=.4f),
        ReactionBeat(700,head=.2f,light=0)))
}
internal suspend fun RobotSession.performReaction(performance: ReactionPerformance) {
    val token=actionEpoch
    val owner=actionOwner
    if(!owns(token,owner)) throw CancellationException("Control changed")
    vocal(performance.voice,performance.mood)
    awaitVoiceStart()
    val started=SystemClock.elapsedRealtime()
    try {
        for(beat in performance.beats.sortedBy { it.atMs }) {
            delay((started+beat.atMs-SystemClock.elapsedRealtime()).coerceAtLeast(0))
            if(!owns(token,owner)) throw CancellationException("Control changed")
            check(robot.telemetryFresh && robot.telemetry?.unsafe==false) { "Expression interrupted by robot state" }
            // Never lower a known carried cube merely to express an emotion.
            if(robot.telemetry?.onCharger==false) {
                beat.head?.let(robot::setHead)
                if(heldCubeId==null) beat.lift?.let(robot::setLift)
            }
            beat.gaze?.let { faceAt(performance.mood,it,duration=350) }
            beat.light?.let { color -> robot.cubeIds.indices.forEach { robot.lightCube(it,color) } }
            (beat.backpack ?: beat.light)?.let(robot::backpack)
        }
        awaitVoiceFinish()
    } finally {
        if(owns(token,owner)) {
            robot.cubeIds.indices.forEach { robot.lightCube(it,0) }
            robot.restoreBackpack()
        }
    }
}
