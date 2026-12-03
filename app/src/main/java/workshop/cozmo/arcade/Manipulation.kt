package workshop.cozmo.arcade

import android.os.SystemClock
import kotlinx.coroutines.delay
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
private suspend fun RobotSession.driveDistance(mm: Float, maxMs: Long = 3500) {
    val start=robot.telemetry ?: error("No robot state")
    val deadline=SystemClock.elapsedRealtime()+maxMs
    while (true) {
        val state=robot.telemetry ?: error("Robot state lost")
        check(!state.blocked && SystemClock.elapsedRealtime()-robot.telemetryAt in 0..299) { "Movement interrupted" }
        if (hypot(state.x-start.x,state.y-start.y)>=abs(mm)) break
        check(SystemClock.elapsedRealtime()<deadline) { "No confirmed driving progress" }
        robot.drive(if(mm>0) 1 else -1,0); delay(65)
    }
    robot.stop()
}
internal suspend fun RobotSession.approachCube(id: Int, stopMm: Double = 85.0) {
    val deadline=SystemClock.elapsedRealtime()+12000
    var stable=0
    while (stable<3) {
        check(SystemClock.elapsedRealtime()<deadline) { "Cube alignment timed out" }
        val pose=freshCube(id) ?: error("Cube marker lost. Turn a learned printed face toward Cozmo.")
        val bearing=atan2(pose.rightMm,pose.forwardMm)
        when {
            abs(bearing)>0.09 -> { robot.drive(0,if(bearing>0) -1 else 1);stable=0 }
            pose.forwardMm>stopMm+8 -> { robot.drive(1,0);stable=0 }
            else -> { robot.stop();stable++ }
        }
        delay(90)
    }
    robot.stop()
}
internal fun RobotSession.cubeTrick(trick: CubeTrick, sparked: Boolean = true) = runActivity(trick.title, if (sparked) 1 else 0) {
    val ids=robot.cubeIds
    check(ids.isNotEmpty()) { "Connect a cube first" }
    val first=robot.cubeVision?.poses?.firstOrNull { freshCube(it.cubeId)!=null }?.cubeId
        ?: error("Show Cozmo a learned cube marker first. Use Cube setup in Care.")
    check(headTo(-0.15f)) { "Head position unavailable" }
    val before=freshCube(first) ?: error("Cube not visible")
    suspend fun pickup() {
        describeActivity("Aligning with the cube")
        check(liftTo(32f)) { "Lift could not lower" }
        approachCube(first,75.0)
        driveDistance(20f,1600)
        check(liftTo(60f)) { "Lift did not rise" }
        delay(350)
        val after=freshCube(first)
        check(after!=null && before.downMm-after.downMm>8 || robot.telemetry!!.flags and 2 != 0) {
            "Lift moved, but cube pickup was not confirmed. Reposition the cube and retry."
        }
    }
    when(trick) {
        CubeTrick.PICKUP -> pickup()
        CubeTrick.CARRY -> { pickup();describeActivity("Carrying the cube");driveDistance(45f);check(freshCube(first)!=null) { "Carried cube no longer visible" } }
        CubeTrick.PLACE -> { check(liftTo(32f));driveDistance(-20f);check(freshCube(first)!=null) { "Placement not visually confirmed" } }
        CubeTrick.WORKOUT -> { pickup();repeat(3) { check(liftTo(70f));check(liftTo(50f)) } }
        CubeTrick.ROLL -> {
            check(liftTo(32f));approachCube(first,75.0);driveDistance(18f)
            check(liftTo(90f));delay(450)
            val after=freshCube(first) ?: error("Cube roll not visually confirmed")
            check(abs(after.yaw-before.yaw)>0.35 || robot.cubeMotion?.objectId==first && robot.cubeMotion?.moving==true) { "No confirmed cube rotation" }
            liftTo(32f)
        }
        CubeTrick.KNOCK -> {
            check(liftTo(55f));approachCube(first,85.0)
            val motion=robot.cubeMotion?.at ?: 0
            driveDistance(20f);check(liftTo(32f));driveDistance(-20f)
            check(robot.cubeMotion?.let { it.at>motion }==true) { "No cube movement confirmed" }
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
            check(top!=null && bottom!=null && bottom.downMm-top.downMm>25) { "Pyramid not visually confirmed" }
        }
        CubeTrick.STACK -> {
            check(ids.size>=2) { "Connect two cubes" }
            val second=robot.cubeVision?.poses?.firstOrNull { it.cubeId!=first && freshCube(it.cubeId)!=null }?.cubeId ?: error("Show both learned cubes")
            pickup();check(liftTo(82f));approachCube(second,85.0);driveDistance(15f)
            check(liftTo(72f));driveDistance(-25f);check(liftTo(32f));delay(350)
            val top=freshCube(first);val bottom=freshCube(second)
            check(top!=null && bottom!=null && bottom.downMm-top.downMm>25 && abs(top.rightMm-bottom.rightMm)<25) { "Stack not visually confirmed" }
        }
    }
    emotions.event(when(trick) { CubeTrick.STACK -> "StackSucceeded"; CubeTrick.ROLL -> "RollSucceeded"; else -> "PickupSucceeded" })
    care.apply(trick.action);cue(Mood.EXCITED,Behavior.GREET);describeActivity("${trick.title} completed")
}
