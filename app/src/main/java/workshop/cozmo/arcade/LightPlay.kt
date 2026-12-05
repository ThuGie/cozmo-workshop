package workshop.cozmo.arcade

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.*

internal fun RobotSession.followLight() = runActivity("Follow a light",1) {
    check(heldCubeId==null) { "Put down the carried cube first" }
    val token=actionEpoch
    robot.trackLight(true)
    try {
        check(headTo(-.12f)) { "Couldn't look for the light" }
        describeActivity("Move a small red light spot across the floor in Cozmo's camera view")
        check(waitUntil(20000) { robot.lightSpot!=null }) { "No small red light spot was confirmed in the camera" }
        vocal(VoiceIntent.CURIOUS,Mood.CURIOUS)
        var last=0L;var observedMs=0L;var lostAt=0L
        val deadline=SystemClock.elapsedRealtime()+45000
        while(SystemClock.elapsedRealtime()<deadline && observedMs<12000) {
            if(!owns(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
            check(robot.telemetryFresh && robot.telemetry?.blocked==false) { "Light play interrupted" }
            val now=SystemClock.elapsedRealtime();val spot=robot.lightSpot
            if(spot==null) {
                robot.stop()
                if(lostAt==0L) lostAt=now
                check(now-lostAt<5000) { "The light left Cozmo's view" }
            } else {
                lostAt=0L
                val state=robot.telemetry ?: error("Robot state lost")
                val c=robot.cameraCalibration ?: error("Camera calibration unavailable")
                val bearing=atan((spot.x*c.width-c.cx)/c.fx)
                val elevation=atan((spot.y*c.height-c.cy)/c.fy)
                faceAt(Mood.CURIOUS,(spot.x-.5f)*2,1.05f,250)
                robot.setHead((state.headAngle-elevation).toFloat())
                // No translation: a monocular bright point does not establish a safe distance.
                if(robot.detection.fresh && robot.detection.navigationReady && abs(bearing)>.08)
                    robot.driveVelocity(0f,(-bearing*2).toFloat().coerceIn(-1f,1f))
                else robot.stop()
                if(spot.at>last) {
                    if(last>0) observedMs+=(spot.at-last).coerceIn(0,200)
                    last=spot.at
                }
            }
            delay(65)
        }
        check(observedMs>=12000) { "Not enough fresh light observations to complete play" }
        performReaction(Reactions.proud)
        describeActivity("Caught sight of your light!")
    } finally { if(owns(token,ControlOwner.ACTIVITY)) { robot.trackLight(false);robot.stop() } }
}
