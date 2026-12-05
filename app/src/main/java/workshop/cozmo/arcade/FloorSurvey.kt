package workshop.cozmo.arcade

import android.os.SystemClock
import kotlinx.coroutines.CancellationException

/** Actual head parallax, not synthetic floor observations or a claimed clear room. */
internal suspend fun RobotSession.surveyFloor(): Boolean {
    val token=actionEpoch;val owner=actionOwner
    robot.stop()
    for(angle in listOf(-.41f,-.12f,-.36f)) {
        if(!owns(token,owner)) throw CancellationException("Control changed")
        val requested=SystemClock.elapsedRealtime()
        check(headTo(angle)) { "Head could not reach its floor-survey position" }
        check(waitUntil(1600) {
            robot.cameraFresh && robot.cameraPoseMatched && robot.detection.fresh && robot.detection.measuredAt>requested
        }) { "Floor survey is waiting for a camera frame matched to the head position" }
        val state=robot.telemetry ?: error("Robot state lost during floor survey")
        if(navigationWorld.runway(state,SystemClock.elapsedRealtime())>=90) return true
    }
    return robot.telemetry?.let { navigationWorld.runway(it,SystemClock.elapsedRealtime())>=65 }==true
}
