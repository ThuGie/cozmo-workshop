package workshop.cozmo.arcade

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal data class ReactionBeat(val atMs: Long,val head: Float?=null,val lift: Float?=null,
    val gaze: Float?=null,val light: Int?=null)
internal data class ReactionPerformance(val voice: VoiceIntent,val mood: Mood,val beats: List<ReactionBeat>)

/** Authored replacements: one monotonic clock, no wheel movement, cancellable ownership. */
internal object Reactions {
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
        }
        awaitVoiceFinish()
    } finally {
        if(owns(token,owner)) robot.cubeIds.indices.forEach { robot.lightCube(it,0) }
    }
}
