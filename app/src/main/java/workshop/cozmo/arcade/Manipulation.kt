package workshop.cozmo.arcade

import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlin.math.*

internal enum class CubeTrick(val title: String, val action: String) {
    PYRAMID("Build a pyramid", "PyramidCompleted"), WHEELIE("Pop a wheelie", "PopAWheelie"),
    PICKUP("Pick up a cube", "PickupCube"), CARRY("Carry a cube", "GatherCubes"),
    PLACE("Put down a cube", "PickupCube"), ROLL("Roll a cube", "RollACube"),
    STACK("Stack two cubes", "StackCube"), KNOCK("Knock over a stack", "KnockDownCubes"), WORKOUT("Cube workout", "Workout")
}
internal fun RobotSession.freshCube(id: Int): CubePose? = robot.cubeVision?.poses?.firstOrNull {
    it.cubeId == id && SystemClock.elapsedRealtime() - it.at in 0..499 && it.confidence >= 0.85
}
private suspend fun RobotSession.cubeAfter(id: Int, after: Long, timeout: Long = 1100): CubePose? {
    var result: CubePose?=null
    waitUntil(timeout) {
        result=freshCube(id)?.takeIf { it.at>after }
        result!=null
    }
    return result
}
private suspend fun RobotSession.driveDistance(mm: Float, maxMs: Long = 3500) {
    val token=actionEpoch
    val start=robot.telemetry ?: error("No robot state")
    val deadline=SystemClock.elapsedRealtime()+maxMs
    try {
        while (true) {
            if(!owns(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
            val state=robot.telemetry ?: error("Robot state lost")
            check(!state.blocked && robot.telemetryFresh) { "Movement interrupted" }
            if (hypot(state.x-start.x,state.y-start.y)>=abs(mm)) break
            check(SystemClock.elapsedRealtime()<deadline) { "No confirmed driving progress" }
            robot.drive(if(mm>0) 1 else -1,0,35f); delay(65)
        }
    } finally { if(owns(token,ControlOwner.ACTIVITY)) robot.stop() }
}
internal suspend fun RobotSession.approachCube(id: Int, stopMm: Double = 85.0) {
    stageForCube(id)
    val token=actionEpoch
    val deadline=SystemClock.elapsedRealtime()+12000
    var stable=0
    var lostAt=0L
    var lastBearing=0.0
    try {
        while (stable<3) {
            if(!owns(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
            val now=SystemClock.elapsedRealtime()
            check(now<deadline) { "Cube alignment timed out" }
            check(robot.telemetryFresh && robot.telemetry?.blocked==false) { "Movement interrupted" }
            val pose=freshCube(id)
            if(pose==null) {
                robot.stop();stable=0
                if(lostAt==0L) lostAt=now
                check(now-lostAt<1600) { "Cube lost during approach" }
                // Stop translation immediately. Look toward the last actual sighting,
                // then wait for a fresh camera pose before advancing again.
                robot.setHead(-.15f)
                if(now-lostAt in 400..900 && abs(lastBearing)>.12) {
                    robot.drive(0,if(lastBearing>0) -1 else 1,25f)
                }
                delay(70);continue
            }
            lostAt=0L
            val relative=pose.robotPoint() ?: error("Cube pose lacks matching robot state")
            val bearing=atan2(relative.right,relative.forward)
            lastBearing=bearing
            when {
                abs(bearing)>0.09 -> { robot.drive(0,if(bearing>0) -1 else 1,35f);stable=0 }
                relative.forward>stopMm+8 -> { robot.drive(1,0,if(relative.forward<150) 30f else 75f);stable=0 }
                else -> { robot.stop();stable++ }
            }
            delay(70)
        }
    } finally { if(owns(token,ControlOwner.ACTIVITY)) robot.stop() }
}

internal fun RobotSession.cubeTrick(trick: CubeTrick, sparked: Boolean = true, targetId: Int? = null) = runActivity(trick.title, if (sparked && trick!=CubeTrick.PLACE) 1 else 0) {
    val ids=robot.cubeIds
    check(ids.isNotEmpty()) { "Connect a cube first" }
    val first=heldCubeId ?: targetId?.takeIf { freshCube(it)!=null } ?: robot.cubeVision?.poses.orEmpty().filter { freshCube(it.cubeId)!=null }
        .minByOrNull { hypot(it.rightMm,it.forwardMm) }?.cubeId
        ?: error("Show Cozmo the printed face of a cube first.")
    try {
    check(heldCubeId==null || trick in setOf(CubeTrick.PICKUP,CubeTrick.CARRY,CubeTrick.PLACE,CubeTrick.WORKOUT,CubeTrick.STACK,CubeTrick.PYRAMID)) { "Put down the carried cube first" }
    check(headTo(-0.15f)) { "Head position unavailable" }
    val before=freshCube(first)
    suspend fun pickup() {
        if(heldCubeId==first) return
        for(attempt in 1..2) {
            describeActivity(if(attempt==1) "Aligning with the cube" else "Trying the pickup from a fresh alignment")
            check(liftTo(32f)) { "Lift could not lower" }
            approachCube(first,75.0)
            driveDistance(20f,1600)
            val atLift=cubeAfter(first,SystemClock.elapsedRealtime()) ?: error("Cube not visible at the lift")
            vocal(VoiceIntent.EFFORT,Mood.CURIOUS)
            check(liftTo(60f)) { "Lift did not rise" }
            val after=cubeAfter(first,SystemClock.elapsedRealtime())
            if(after!=null && after.robotPoint(center=true)?.let { raised -> atLift.robotPoint(center=true)?.let { raised.height-it.height>8 } }==true || robot.telemetry!!.flags and 2!=0) {
                confirmGrasp(first)
                return
            }
            robot.stop()
            check(liftTo(32f)) { "Lift could not lower after the missed pickup" }
            if(attempt==1) {
                emotions.event("PickingOrPlacingActionFailedWithRetry")
                driveDistance(-18f)
                check(cubeAfter(first,SystemClock.elapsedRealtime())!=null) { "Cube lost after the missed pickup" }
            }
        }
        error("Cube pickup was not confirmed after two attempts")
    }
    suspend fun place() {
        check(heldCubeId==first) { "No confirmed cube in the lift" }
        val raised=freshCube(first)
        check(liftTo(32f)) { "Couldn't lower the cube" }
        val lowered=cubeAfter(first,SystemClock.elapsedRealtime())
        driveDistance(-25f)
        val leftBehind=cubeAfter(first,SystemClock.elapsedRealtime())
        check(leftBehind!=null && robot.telemetry!!.flags and 2==0 &&
            (lowered!=null && leftBehind.forwardMm-lowered.forwardMm>10 ||
             raised!=null && leftBehind.robotPoint(center=true)?.let { placed -> raised.robotPoint(center=true)?.let { it.height-placed.height>8 } }==true)) { "Cube placement not visually confirmed" }
        confirmRelease(first)
    }
    when(trick) {
        CubeTrick.PICKUP -> pickup()
        CubeTrick.CARRY -> { pickup();describeActivity("Carrying the cube");driveDistance(45f);check(freshCube(first)!=null) { "Carried cube no longer visible" } }
        CubeTrick.PLACE -> place()
        CubeTrick.WORKOUT -> { pickup();repeat(3) { check(liftTo(70f));check(liftTo(50f)) } }
        CubeTrick.ROLL -> {
            check(liftTo(32f));approachCube(first,75.0);driveDistance(18f)
            val rollStarted=SystemClock.elapsedRealtime()
            check(liftTo(90f));delay(450)
            val after=freshCube(first) ?: error("Cube roll not visually confirmed")
            check(before!=null && abs(atan2(sin(after.yaw-before.yaw),cos(after.yaw-before.yaw)))>0.35 || robot.lastCubeMovement(first)?.let { it.moving && it.at>=rollStarted }==true) { "No confirmed cube rotation" }
            liftTo(32f)
        }
        CubeTrick.KNOCK -> {
            val base=freshCube(first)?.robotPoint(center=true) ?: error("Stack base not visible")
            val top=robot.cubeVision?.poses.orEmpty().filter { it.cubeId!=first && freshCube(it.cubeId)!=null }
                .mapNotNull { cube -> cube.robotPoint(center=true)?.let { cube to it } }
                .firstOrNull { (_,p) -> p.height-base.height>25 && hypot(p.forward-base.forward,p.right-base.right)<30 }
                ?: error("Show a stack with its base and upper cube visible")
            check(liftTo(55f));approachCube(first,85.0)
            val started=SystemClock.elapsedRealtime()
            driveDistance(20f);check(liftTo(32f));driveDistance(-20f)
            check(waitUntil(2000) {
                freshCube(top.first.cubeId)?.takeIf { it.at>started }?.robotPoint(center=true)?.let {
                    top.second.height-it.height>25 && it.height-base.height<20
                }==true
            }) { "Cube moved, but the fallen stack was not visually confirmed" }
        }
        CubeTrick.WHEELIE -> {
            check(liftTo(50f));approachCube(first,75.0)
            val pitch=robot.telemetry!!.pitch
            driveDistance(18f);check(liftTo(32f));delay(300)
            check(abs(robot.telemetry!!.pitch-pitch)>0.2f) { "No confirmed wheelie" }
            driveDistance(-18f)
        }
        CubeTrick.PYRAMID -> {
            val bases=robot.cubeVision?.poses.orEmpty().filter { it.cubeId!=first && freshCube(it.cubeId)!=null }
            check(bases.size>=2) { "Show three learned cubes. Place two base cubes side by side." }
            check(abs(bases[0].forwardMm-bases[1].forwardMm)<20 && abs(bases[0].rightMm-bases[1].rightMm) in 35.0..60.0) { "Place the two base cubes side by side, with their fronts aligned." }
            pickup();check(liftTo(82f))
            val deadline=SystemClock.elapsedRealtime()+10000
            while(true) {
                check(SystemClock.elapsedRealtime()<deadline) { "Pyramid alignment timed out" }
                val a=freshCube(bases[0].cubeId) ?: error("Base cube lost")
                val c=freshCube(bases[1].cubeId) ?: error("Base cube lost")
                val right=(a.rightMm+c.rightMm)/2;val forward=(a.forwardMm+c.forwardMm)/2
                if(abs(right)<8 && forward<90) break
                robot.drive(if(abs(right)<10) 1 else 0,if(abs(right)>10) { if(right>0) -1 else 1 } else 0)
                delay(80)
            }
            robot.stop();check(liftTo(72f));driveDistance(-25f);check(liftTo(32f));delay(400)
            val top=freshCube(first);val bottom=freshCube(bases[0].cubeId)
            check(top!=null && bottom!=null && top.robotPoint(center=true)?.let { t -> bottom.robotPoint(center=true)?.let { t.height-it.height>25 } }==true) { "Pyramid not visually confirmed" }
            confirmRelease(first)
        }
        CubeTrick.STACK -> {
            check(ids.size>=2) { "Connect two cubes" }
            val second=robot.cubeVision?.poses?.firstOrNull { it.cubeId!=first && freshCube(it.cubeId)!=null }?.cubeId ?: error("Show both learned cubes")
            pickup();check(liftTo(82f));approachCube(second,85.0);driveDistance(15f)
            check(liftTo(72f));driveDistance(-25f);check(liftTo(32f));delay(350)
            val top=freshCube(first);val bottom=freshCube(second)
            check(top!=null && bottom!=null && top.robotPoint(center=true)?.let { t -> bottom.robotPoint(center=true)?.let { t.height-it.height>25 } }==true && abs(top.rightMm-bottom.rightMm)<25) { "Stack not visually confirmed" }
            confirmRelease(first)
        }
    }
    when(trick) {
        CubeTrick.STACK,CubeTrick.PYRAMID -> "StackSucceeded"
        CubeTrick.ROLL -> "RollSucceeded"
        CubeTrick.PICKUP,CubeTrick.CARRY,CubeTrick.WORKOUT -> "PickupSucceeded"
        else -> null
    }?.let { emotions.event(it) }
    if(!sparked && trick in setOf(CubeTrick.PICKUP,CubeTrick.CARRY,CubeTrick.WORKOUT)) {
        place()
    }
    care.apply(trick.action,freeplay=!sparked);cue(Mood.EXCITED,Behavior.GREET);describeActivity("${trick.title} completed")
    recordCubePlay(trick,first,true)
    } catch(cancelled: CancellationException) {
        throw cancelled
    } catch(failure: Exception) {
        recordCubePlay(trick,first,false)
        throw failure
    }
}
