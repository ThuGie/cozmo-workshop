package workshop.cozmo.arcade

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.util.PriorityQueue
import kotlin.math.*

/** A bounded route through the observed local map. Unknown cells are not
 * certified free: fresh perception and sensor interlocks remain mandatory. */
internal fun LocalWorld.route(start: MapPoint,goal: MapPoint,now: Long,clearance: Double): List<MapPoint>? {
    data class Cell(val x: Int,val y: Int)
    data class Entry(val cell: Cell,val cost: Double,val score: Double)
    val step=35.0
    fun point(cell: Cell)=MapPoint(start.x+cell.x*step,start.y+cell.y*step)
    val origin=Cell(0,0)
    val destination=Cell(((goal.x-start.x)/step).roundToInt(),((goal.y-start.y)/step).roundToInt())
    if(abs(destination.x)>28 || abs(destination.y)>28 || occupied(goal,now,clearance)) return null
    val open=PriorityQueue<Entry>(compareBy { it.score })
    val costs=mutableMapOf(origin to 0.0)
    val previous=mutableMapOf<Cell,Cell>()
    open.add(Entry(origin,0.0,0.0))
    var expanded=0
    while(open.isNotEmpty() && expanded++<3000) {
        val entry=open.remove();val current=entry.cell
        if(entry.cost>(costs[current] ?: Double.POSITIVE_INFINITY)) continue
        if(current==destination) {
            val cells=mutableListOf(current);var cursor=current
            while(cursor!=origin) { cursor=previous[cursor] ?: return null;cells+=cursor }
            val raw=cells.asReversed().map(::point)+goal
            val simplified=mutableListOf<MapPoint>();var from=0
            while(from<raw.lastIndex) {
                var to=raw.lastIndex
                while(to>from+1 && !segmentClear(raw[from],raw[to],now,clearance)) to--
                if(!segmentClear(raw[from],raw[to],now,clearance)) return null
                simplified+=raw[to];from=to
            }
            return simplified
        }
        for(dx in -1..1) for(dy in -1..1) {
            if(dx==0 && dy==0) continue
            val next=Cell(current.x+dx,current.y+dy)
            if(abs(next.x)>28 || abs(next.y)>28 || !segmentClear(point(current),point(next),now,clearance)) continue
            val cost=entry.cost+hypot(dx.toDouble(),dy.toDouble())*(if(groundKnown(point(next),now)) 1.0 else 1.4)
            if(cost>=(costs[next] ?: Double.POSITIVE_INFINITY)) continue
            costs[next]=cost;previous[next]=current
            open.add(Entry(next,cost,cost+hypot((next.x-destination.x).toDouble(),(next.y-destination.y).toDouble())))
        }
    }
    return null
}
/** Acquire floor evidence before rejecting a requested physical route. */
internal suspend fun RobotSession.planObservedRoute(goal: MapPoint,clearance: Double): List<MapPoint>? {
    fun route(): List<MapPoint>? {
        val state=robot.telemetry ?: return null
        return navigationWorld.route(navigationWorld.robotPosition(state),goal,SystemClock.elapsedRealtime(),clearance)
    }
    route()?.let { return it }
    val token=actionEpoch
    check(headTo(-.36f)) { "Couldn't inspect the route's floor" }
    val deadline=SystemClock.elapsedRealtime()+3500
    try {
        while(SystemClock.elapsedRealtime()<deadline) {
            if(!owns(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
            check(robot.telemetryFresh && robot.telemetry?.blocked==false && robot.cameraFresh) { "Route observation interrupted" }
            val state=robot.telemetry!!;val origin=navigationWorld.robotPosition(state)
            val desired=navigationWorld.rawHeading(atan2(goal.y-origin.y,goal.x-origin.x))
            val error=atan2(sin(desired-state.heading),cos(desired-state.heading))
            if(abs(error)<.08) break
            robot.driveVelocity(0f,(error*2).toFloat().coerceIn(-1f,1f));delay(65)
        }
        robot.stop();delay(180)
        if(surveyFloor()) route()?.let { return it }
        val state=robot.telemetry ?: return null
        check(robot.detection.fresh && robot.detection.navigationReady) { "Fresh calibrated floor observations required" }
        if(navigationWorld.takeProbe(state,SystemClock.elapsedRealtime())) {
            describeActivity("Looking closely at the floor before choosing a route")
            driveDistance(12f,1000)
        }
        var planned: List<MapPoint>?=null
        waitUntil(1500) { planned=route();planned!=null }
        return planned
    } finally { if(owns(token,ControlOwner.ACTIVITY)) robot.stop() }
}

internal suspend fun RobotSession.stageForCube(id: Int, forceStaging: Boolean = false) {
    val pose=freshCube(id) ?: error("Cube not visible for route planning")
    val relative=pose.robotPoint() ?: error("Cube pose lacks matching robot state")
    var goal=navigationWorld.approachGoal(pose,150.0) ?: error("Show a side marker to approach the cube")
    val initialHeading=robot.telemetry?.heading?.toDouble() ?: error("Robot state lost")
    val facing=navigationWorld.rawHeading(goal.second)-initialHeading
    if(!forceStaging && relative.forward in 65.0..180.0 && abs(relative.right)<6 && abs(atan2(sin(facing),cos(facing)))<.10) return
    var targetMovement=robot.lastCubeMovement(id)?.at ?: 0L
    val token=actionEpoch
    val deadline=SystemClock.elapsedRealtime()+25000
    val clearance=if(heldCubeId==null) 60.0 else 75.0
    fun state(): Telemetry {
        if(!owns(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
        check(SystemClock.elapsedRealtime()<deadline) { "Cube route timed out" }
        check(robot.telemetryFresh && robot.telemetry?.blocked==false) { "Movement interrupted" }
        check(robot.detection.fresh) { "Camera observations stopped during navigation" }
        return robot.telemetry!!
    }
    try {
        for(attempt in 0..2) {
            val movement=robot.lastCubeMovement(id)?.at ?: 0L
            if(movement>targetMovement) {
                robot.stop()
                check(waitUntil(1200) { freshCube(id)?.at?.let { it>=movement }==true }) { "Moved cube was not reacquired" }
                goal=navigationWorld.approachGoal(freshCube(id) ?: error("Moved cube lost"),150.0)
                    ?: error("Moved cube has no visible side marker")
                targetMovement=movement
            }
            val initial=state()
            val route=navigationWorld.route(navigationWorld.robotPosition(initial),goal.first,SystemClock.elapsedRealtime(),clearance)
                ?: error("No route around the observed objects")
            describeActivity(if(attempt==0) "Approaching the cube around observed objects" else "Choosing another route to the cube")
            var replan=false
            for(target in route) {
                var progressAt=SystemClock.elapsedRealtime()
                var previous=navigationWorld.robotPosition(state())
                var turnProgressAt=SystemClock.elapsedRealtime()
                var previousHeading=state().heading
                while(true) {
                    val current=state();val now=SystemClock.elapsedRealtime()
                    if((robot.lastCubeMovement(id)?.at ?: 0L)>targetMovement) { robot.stop();replan=true;break }
                    val position=navigationWorld.robotPosition(current)
                    val distance=hypot(target.x-position.x,target.y-position.y)
                    if(distance<18) { robot.stop();break }
                    if(!navigationWorld.segmentClear(position,target,now,clearance)) { robot.stop();replan=true;break }
                    val heading=navigationWorld.rawHeading(atan2(target.y-position.y,target.x-position.x))
                    val error=atan2(sin(heading-current.heading),cos(heading-current.heading))
                    if(abs(error)>.13) {
                        val changed=atan2(sin((current.heading-previousHeading).toDouble()),cos((current.heading-previousHeading).toDouble()))
                        if(abs(changed)>.02) { previousHeading=current.heading;turnProgressAt=now }
                        check(now-turnProgressAt<1000) { "No observed turning progress along the cube route" }
                        robot.driveVelocity(0f,(error*2.4).toFloat().coerceIn(-1.5f,1.5f))
                        progressAt=now;previous=position
                    } else {
                        turnProgressAt=now;previousHeading=current.heading
                        if(hypot(position.x-previous.x,position.y-previous.y)>3) { progressAt=now;previous=position }
                        check(now-progressAt<850) { "No observed progress along the cube route" }
                        robot.driveVelocity((distance*1.3).toFloat().coerceIn(20f,RobotMotion.MAX_WHEEL_MMPS),(error*2.4).toFloat())
                    }
                    delay(65)
                }
                if(replan) break
            }
            if(replan) { delay(250);continue }
            var turnProgressAt=SystemClock.elapsedRealtime()
            var previousHeading=state().heading
            while(true) {
                val current=state()
                val changed=atan2(sin((current.heading-previousHeading).toDouble()),cos((current.heading-previousHeading).toDouble()))
                if(abs(changed)>.02) { previousHeading=current.heading;turnProgressAt=SystemClock.elapsedRealtime() }
                val error=navigationWorld.rawHeading(goal.second)-current.heading
                val wrapped=atan2(sin(error),cos(error))
                if(abs(wrapped)<.12) break
                check(SystemClock.elapsedRealtime()-turnProgressAt<1000) { "Final cube alignment made no observed progress" }
                robot.drive(0,if(wrapped>0) 1 else -1,40f);delay(65)
            }
            robot.stop()
            check(waitUntil(1600) { freshCube(id)!=null }) { "Cube not reacquired at the end of its route" }
            return
        }
        error("Cube route remained obstructed after two replans")
    } finally { if(owns(token,ControlOwner.ACTIVITY)) robot.stop() }
}
