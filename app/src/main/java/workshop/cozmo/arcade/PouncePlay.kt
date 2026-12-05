package workshop.cozmo.arcade

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.*

/** A sensed moving-cube version of the reference PounceOnMotion activity. */
internal fun RobotSession.pounceOnMotion(sparked: Boolean=true) = runActivity("Pounce on motion",if(sparked) 1 else 0) {
    val completed=withTimeoutOrNull(60000) {
    check(robot.cubeIds.isNotEmpty()) { "Connect a cube for pouncing" }
    check(headTo(-.15f) && liftTo(55f)) { "Couldn't get ready to pounce" }
    if(robot.cubeVision?.poses.orEmpty().none { freshCube(it.cubeId)!=null }) associateVisibleCubes()
    describeActivity("Slide a cube in front of Cozmo. He will follow its printed face and pounce when it comes close.")
    val token=actionEpoch
    val deadline=SystemClock.elapsedRealtime()+60000
    var catches=0
    var attempts=0
    var lastMotion=SystemClock.elapsedRealtime()-1500
    while(attempts<3 && SystemClock.elapsedRealtime()<deadline) {
        var target: Int?=null
        check(waitUntil((deadline-SystemClock.elapsedRealtime()).coerceIn(1,20000)) {
            target=robot.cubeIds.firstOrNull { id ->
                val movement=robot.lastCubeMovement(id)
                val point=freshCube(id)?.robotPoint(center=true)
                movement!=null && movement.moving && movement.at>lastMotion &&
                    point!=null && point.height in 8.0..38.0 && point.forward in 70.0..300.0 && abs(point.right)<110
            }
            target!=null && robot.detection.takeIf { it.fresh && it.handsFresh }?.hands?.isEmpty()==true
        }) { "No moving cube was observed within reach" }
        val id=target ?: error("Moving cube lost")
        val index=robot.cubeIds.indexOf(id)
        check(index>=0) { "Playing cube disconnected" }
        lastMotion=robot.lastCubeMovement(id)?.at ?: SystemClock.elapsedRealtime()
        describeActivity("Watching the moving cube")
        vocal(VoiceIntent.ANTICIPATION,Mood.CURIOUS,interrupt=false)
        approachCube(id,85.0)
        check(robot.detection.takeIf { it.fresh && it.handsFresh }?.hands?.isEmpty()==true) { "Pounce paused while a hand is near the cube" }
        val origin=robot.telemetry ?: error("Robot state lost")
        val tap=SystemClock.elapsedRealtimeNanos()
        val started=SystemClock.elapsedRealtime()
        var hit=false
        robot.lightCube(index,0xff9944)
        try {
            robot.setLift(32f)
            while(SystemClock.elapsedRealtime()-started<900) {
                if(!owns(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
                check(robot.telemetryFresh && robot.telemetry?.blocked==false) { "Pounce interrupted" }
                check(robot.detection.fresh && robot.detection.handsFresh && robot.detection.hands.isEmpty()) { "Pounce view changed" }
                if(robot.firstTapAfter(tap,setOf(index))!=null) { hit=true;break }
                val point=freshCube(id)?.robotPoint(center=true) ?: break
                if(point.forward>130 || abs(point.right)>35) break
                val state=robot.telemetry!!
                if(hypot(state.x-origin.x,state.y-origin.y)>=18) break
                robot.drive(1,0,45f);delay(50)
            }
        } finally { if(owns(token,ControlOwner.ACTIVITY)) robot.stop() }
        if(!hit) hit=waitUntil(400) { robot.firstTapAfter(tap,setOf(index))!=null }
        attempts++
        if(hit) {
            catches++
            care.apply(if(sparked) "Pounce_Sparked" else "Pounce",freeplay=!sparked)
            performReaction(Reactions.win)
        } else performReaction(Reactions.lose)
        check(liftTo(55f)) { "Lift could not prepare for the next pounce" }
        describeActivity("Confirmed catches: $catches / $attempts")
        if(!sparked) break
        delay(700)
    }
    check(catches>0) { "No pounce contact was confirmed" }
    describeActivity("Pounce play complete · $catches confirmed catches")
    true
    }
    check(completed==true) { "Pounce play timed out" }
}
