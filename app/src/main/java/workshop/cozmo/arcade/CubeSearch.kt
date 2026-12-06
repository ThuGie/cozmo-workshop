package workshop.cozmo.arcade

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.*

/** Search real camera views; radio connectivity is not a bearing or a cube pose. */
internal suspend fun RobotSession.searchForCube(preferredId: Int? = null, maxMs: Long = 12000): CubePose? {
    val token=actionEpoch
    val owner=actionOwner
    val deadline=SystemClock.elapsedRealtime()+maxMs
    fun found()=robot.cubeVision?.poses.orEmpty().filter {
        it.cubeId in robot.cubeIds && (preferredId==null || it.cubeId==preferredId) && freshCube(it.cubeId)!=null
    }.minByOrNull { hypot(it.forwardMm,it.rightMm) }
    fun checkSearch() {
        if(!owns(token,owner)) throw CancellationException("Cube search interrupted")
        check(robot.telemetryFresh && robot.telemetry?.blocked==false) { "Cube search stopped: fresh safe robot state required" }
        check(robot.cubeIds.isNotEmpty() && (preferredId==null || preferredId in robot.cubeIds)) { "Searching cube disconnected" }
        check(robot.cameraFresh && robot.cameraCalibration!=null) { "Cube search stopped: live calibrated camera required" }
    }
    suspend fun look(angle: Float): CubePose? {
        checkSearch()
        if(SystemClock.elapsedRealtime()>=deadline) return null
        check(headTo(angle)) { "Couldn't look for cubes at head angle $angle" }
        val settledAt=SystemClock.elapsedRealtime()
        // Two-frame cube confirmation must come from the new view, not an old sighting.
        while(SystemClock.elapsedRealtime()<minOf(deadline,settledAt+350)) {
            checkSearch()
            found()?.takeIf { it.at>=settledAt }?.let { return it }
            delay(45)
        }
        return null
    }
    suspend fun face(heading: Double): Boolean {
        val turnDeadline=minOf(deadline,SystemClock.elapsedRealtime()+4500)
        var previous=robot.telemetry?.heading ?: return false
        var progressAt=SystemClock.elapsedRealtime()
        try {
            while(SystemClock.elapsedRealtime()<turnDeadline) {
                checkSearch()
                if(found()!=null) return true
                val state=robot.telemetry ?: return false
                val error=atan2(sin(heading-state.heading),cos(heading-state.heading))
                if(abs(error)<.075) return true
                val change=atan2(sin((state.heading-previous).toDouble()),cos((state.heading-previous).toDouble()))
                if(abs(change)>.025) { previous=state.heading;progressAt=SystemClock.elapsedRealtime() }
                check(SystemClock.elapsedRealtime()-progressAt<900) { "Cube search turn made no measured progress" }
                val speed=(abs(error)*3.2).coerceIn(.55,Math.PI)
                robot.driveVelocity(0f,(sign(error)*speed).toFloat())
                delay(65)
            }
            return false
        } finally { if(owns(token,owner)) robot.stop() }
    }
    found()?.let { return it }
    check(heldCubeId==null) { "Put down the carried cube before searching" }
    if(owner==ControlOwner.AUTONOMY) check(movement) { "Enable movement so Cozmo can look around for cubes" }
    checkSearch()
    describeActivity("Looking around for my cubes")
    robot.stop()
    try {
        if((robot.telemetry?.liftHeight ?: 32f)>40f) check(liftTo(RobotMotion.MIN_LIFT)) { "Couldn't clear the lift from the camera view" }
        val initial=robot.telemetry ?: return null
        val now=SystemClock.elapsedRealtime()
        val remembered=if(preferredId!=null) navigationWorld.searchHint(preferredId,now)
            else navigationWorld.nearestSearchHint(initial,now,robot.cubeIds)
        if(remembered!=null) {
            describeActivity("Checking where I last saw a cube")
            face(navigationWorld.headingTo(initial,remembered))
            found()?.let { return it }
            look(-.12f)?.let { return it }
            // Return toward the last sighting while watching for a new marker.
            // A remembered position alone can never authorize fork engagement.
            val approachEnd=minOf(deadline,SystemClock.elapsedRealtime()+3500)
            try {
                while(SystemClock.elapsedRealtime()<approachEnd) {
                    checkSearch()
                    found()?.let { return it }
                    val state=robot.telemetry ?: break
                    val t=SystemClock.elapsedRealtime()
                    if(navigationWorld.searchHint(remembered.id,t)!=remembered) break
                    val here=navigationWorld.robotPosition(state)
                    val distance=hypot(remembered.x-here.x,remembered.y-here.y)
                    val error=navigationWorld.headingTo(state,remembered)-state.heading
                    val yaw=atan2(sin(error),cos(error))
                    val vision=robot.detection
                    if(distance<185 || abs(yaw)>.25 || !vision.fresh || !vision.navigationReady ||
                        vision.depth?.nearbyMm!=null || navigationWorld.pathBlocked(state,t,120.0)) break
                    robot.driveVelocity(if(vision.depth?.caution==true) 35f else ((distance-170)*1.5).toFloat().coerceIn(25f,RobotMotion.MAX_WHEEL_MMPS),(yaw*2).toFloat())
                    delay(65)
                }
            } finally { if(owns(token,owner)) robot.stop() }
            found()?.let { return it }
            navigationWorld.missedCubeView(remembered.id,SystemClock.elapsedRealtime())
        }
        val state=robot.telemetry ?: return null
        val headings=navigationWorld.cubeSearchHeadings(state,SystemClock.elapsedRealtime())
        // Original LookInPlaceMemoryMap prioritizes three sectors and remembers
        // recent scan locations. Never repeat a full circle at the same spot.
        for((sector,heading) in headings.withIndex()) {
            if(SystemClock.elapsedRealtime()>=deadline) break
            describeActivity("Checking for cubes Â· direction ${sector+1} of ${headings.size}")
            if(!face(heading)) break
            found()?.let { return it }
            val viewStarted=SystemClock.elapsedRealtime()
            for(head in listOf(-.34f,-.02f)) look(head)?.let { return it }
            if(robot.cameraPoseMatched && robot.detection.fresh && robot.detection.measuredAt>=viewStarted) {
                robot.telemetry?.let { navigationWorld.recordCubeSearchView(it,SystemClock.elapsedRealtime()) }
            }
        }
        trace("Cube search completed without a fresh identified pose; exploration will choose another viewpoint")
        return null
    } finally { if(owns(token,owner)) robot.stop() }
}
