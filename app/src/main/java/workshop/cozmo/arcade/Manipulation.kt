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
    it.cubeId == id && SystemClock.elapsedRealtime() - it.at in 0..499 && it.reliable
}
private suspend fun RobotSession.cubeAfter(id: Int, after: Long, timeout: Long = 1100): CubePose? {
    var result: CubePose?=null
    waitUntil(timeout) {
        result=freshCube(id)?.takeIf { it.at>after }
        result!=null
    }
    return result
}
internal suspend fun RobotSession.driveDistance(mm: Float, maxMs: Long = 3500) {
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
internal suspend fun RobotSession.approachCube(id: Int, stopMm: Double = 85.0, forceStaging: Boolean = false) {
    stageForCube(id, forceStaging)
    val token=actionEpoch
    val deadline=SystemClock.elapsedRealtime()+12000
    var stable=0
    var stableFrame=0L
    var lostAt=0L
    var lastBearing=0.0
    try {
        while (stable<3) {
            if(!owns(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
            val now=SystemClock.elapsedRealtime()
            check(now<deadline) { "Cube alignment timed out" }
            check(robot.telemetryFresh && robot.telemetry?.blocked==false) { "Movement interrupted" }
            if(robot.detection.handsFresh && robot.detection.hands.any { now-it.at in 0..650 && it.span>.18f }) {
                robot.stop();stable=0
                describeActivity("Waiting for the hand beside the cube to move away")
                delay(70);continue
            }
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
                abs(bearing)>0.09 -> { robot.driveVelocity(0f,(-bearing*2.8).toFloat().coerceIn(-1.2f,1.2f));stable=0 }
                relative.forward>stopMm+8 -> {
                    check(!navigationWorld.pathBlocked(robot.telemetry!!,now,80.0,target=pose)) { "Approach blocked: ${navigationWorld.pathBlockReason}" }
                    val speed=((relative.forward-stopMm)*1.3).toFloat().coerceIn(20f,75f)
                    robot.driveVelocity(speed,(-bearing*2.2).toFloat());stable=0
                }
                else -> { robot.stop();if(pose.at!=stableFrame) { stable++;stableFrame=pose.at } }
            }
            delay(70)
        }
    } finally { if(owns(token,ControlOwner.ACTIVITY)) robot.stop() }
}

private suspend fun RobotSession.insertForks(id: Int): CubePose {
    for (attempt in 1..2) {
        check(liftTo(RobotMotion.MIN_LIFT)) { "Forks did not reach their floor position" }
        approachCube(id,75.0,forceStaging=attempt==2)
        val pose=cubeAfter(id,SystemClock.elapsedRealtime()) ?: error("Cube disappeared before docking")
        val face=pose.robotPoint() ?: error("Cube face position unavailable")
        val center=pose.robotPoint(center=true) ?: error("Cube height unavailable")
        val goal=navigationWorld.approachGoal(pose,75.0)
        val state=robot.telemetry ?: error("Robot state lost")
        val yaw=goal?.let { navigationWorld.rawHeading(it.second)-state.heading }
        check(center.height in 8.0..38.0) { "Cube is outside floor docking height" }
        if(yaw!=null && abs(atan2(sin(yaw),cos(yaw)))<.12 && abs(face.right)<5 &&
            face.forward in 53.0..85.0 && abs(state.liftHeight-RobotMotion.MIN_LIFT)<1.5f) {
            val stroke=(face.forward-53.0).toFloat()
            if(stroke>2f) driveDistance(stroke,1800)
            return pose
        }
        trace("Cube $id docking attempt $attempt: forward=${face.forward}, right=${face.right}, yaw=$yaw, lift=${state.liftHeight}")
    }
    error("Could not square the lowered forks with the cube face")
}

internal suspend fun RobotSession.reacquireCube(id: Int) {
    if(freshCube(id)!=null) return
    check(searchForCube(id)!=null) { "Cube could not be reacquired from the searched views" }
}

internal fun RobotSession.cubeTrick(trick: CubeTrick, sparked: Boolean = true, targetId: Int? = null) = runActivity(trick.title, if (sparked && trick!=CubeTrick.PLACE) 1 else 0) {
    val ids=robot.cubeIds
    check(ids.isNotEmpty()) { "Connect a cube first" }
    val first=heldCubeId ?: (if(targetId!=null) {
        freshCube(targetId) ?: searchForCube(targetId)
    } else {
        robot.cubeVision?.poses.orEmpty().filter { freshCube(it.cubeId)!=null }
            .minByOrNull { hypot(it.rightMm,it.forwardMm) } ?: searchForCube()
    })?.cubeId ?: error("No cube found after looking around. Cozmo needs a clear route and a visible cube face.")
    try {
    check(heldCubeId==null || trick in setOf(CubeTrick.PICKUP,CubeTrick.CARRY,CubeTrick.PLACE,CubeTrick.WORKOUT,CubeTrick.STACK,CubeTrick.PYRAMID)) { "Put down the carried cube first" }
    check(headTo(-0.15f)) { "Head position unavailable" }
    suspend fun raiseToCarryHeight() {
        check(liftTo(RobotMotion.MAX_LIFT)) { "Lift did not reach the 92 mm carry position" }
    }
    suspend fun pickup(id: Int=first) {
        if(heldCubeId==id) {
            raiseToCarryHeight()
            return
        }
        reacquireCube(id)
        for(attempt in 1..2) {
            describeActivity(if(attempt==1) "Aligning with the cube" else "Trying the pickup from a fresh alignment")
            val atLift=insertForks(id)
            val floorHeight=atLift.robotPoint(center=true)!!.height
            vocal(VoiceIntent.EFFORT,Mood.CURIOUS)
            check(liftTo(76f)) { "Lift did not rise" }
            check(headTo(.22f)) { "Couldn't look at the raised cube" }
            var observedAt=SystemClock.elapsedRealtime()
            var raisedFrames=0
            if(waitUntil(1600) {
                val observation=freshCube(id)
                if(observation!=null && observation.at>observedAt) {
                    observedAt=observation.at
                    val raised=observation.robotPoint(center=true)
                    raisedFrames=if(raised!=null && raised.height>floorHeight+15 && abs(raised.right)<30 && raised.forward in 30.0..115.0) raisedFrames+1 else 0
                }
                raisedFrames>=2
            }) {
                confirmGrasp(id,atLift)
                raiseToCarryHeight()
                vocal(VoiceIntent.PRIDE,Mood.HAPPY)
                return
            }
            robot.stop()
            check(liftTo(32f)) { "Lift could not lower after the missed pickup" }
            check(headTo(-.15f)) { "Couldn't look for the cube after the missed pickup" }
            if(attempt==1) {
                emotions.event("PickingOrPlacingActionFailedWithRetry")
                driveDistance(-18f)
                check(cubeAfter(id,SystemClock.elapsedRealtime())!=null) { "Cube lost after the missed pickup" }
            }
        }
        error("Cube pickup was not confirmed after two attempts")
    }
    suspend fun place(id: Int=first) {
        check(heldCubeId==id) { "No confirmed cube in the lift" }
        val raised=freshCube(id)
        check(liftTo(32f)) { "Couldn't lower the cube" }
        check(headTo(-.15f)) { "Couldn't inspect the placed cube" }
        val lowered=cubeAfter(id,SystemClock.elapsedRealtime())
        driveDistance(-25f)
        val leftBehind=cubeAfter(id,SystemClock.elapsedRealtime())
        check(leftBehind!=null && leftBehind.robotPoint(center=true)?.height?.let { it in 8.0..36.0 }==true &&
            (lowered!=null && leftBehind.forwardMm-lowered.forwardMm>10 ||
             raised!=null && leftBehind.robotPoint(center=true)?.let { placed -> raised.robotPoint(center=true)?.let { it.height-placed.height>8 } }==true)) { "Cube placement not visually confirmed" }
        val settledAt=leftBehind.at
        var stableFrames=0;var seenAt=settledAt
        val center=navigationWorld.cubeCenter(leftBehind) ?: error("Placed cube position unavailable")
        check(waitUntil(1600) {
            val pose=freshCube(id)
            if(pose!=null && pose.at>seenAt) {
                seenAt=pose.at
                val point=navigationWorld.cubeCenter(pose)
                val height=pose.robotPoint(center=true)?.height
                stableFrames=if(point!=null && height!=null && height in 8.0..36.0 && hypot(point.x-center.x,point.y-center.y)<12) stableFrames+1 else 0
            }
            stableFrames>=3
        }) { "Placed cube did not settle on the floor" }
        confirmRelease(id)
    }
    suspend fun placeOn(baseIds: List<Int>) {
            val carried=freshCube(first)?.robotPoint(center=true) ?: error("Show the carried cube before stacking")
            val initialBases=baseIds.map { freshCube(it)?.robotPoint(center=true) ?: error("Base cube geometry unavailable") }
            check(initialBases.maxOf { it.height }-initialBases.minOf { it.height }<10) { "Base cubes are at different heights" }
            val baseHeight=initialBases.map { it.height }.average()
            val lift=robot.telemetry?.liftHeight ?: error("Lift position unavailable")
            // Measure the grasp offset instead of assuming where a cube sits on the forks.
            val releaseHeight=lift+baseHeight+44.0-carried.height
            check(releaseHeight in 32.0..80.0) { "This stack is beyond the measured lift range" }
            check(liftTo((releaseHeight+12).toFloat())) { "Couldn't raise the cube above the base" }
            check(headTo(.22f)) { "Couldn't view the carried cube and base" }
            val token=actionEpoch
            val deadline=SystemClock.elapsedRealtime()+15000
            var aligned=0
            var lastFrame=0L
            try {
                while(aligned<3) {
                    if(!owns(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
                    check(robot.telemetryFresh && robot.telemetry?.blocked==false) { "Stack approach interrupted" }
                    check(SystemClock.elapsedRealtime()<deadline) { "Stack alignment timed out" }
                    val top=freshCube(first) ?: error("Carried cube lost during alignment")
                    val bases=baseIds.map { freshCube(it) ?: error("Base cube lost during alignment") }
                    val points=bases.map { it.robotPoint(center=true) ?: error("Base cube pose unavailable") }
                    val t=top.robotPoint(center=true) ?: error("Carried cube pose unavailable")
                    val forward=points.map { it.forward }.average()-t.forward
                    val right=points.map { it.right }.average()-t.right
                    val baseFrame=bases.minOf { it.at }
                    check(forward> -8 && abs(right)<40) { "Stack alignment exceeded its correction range" }
                    if(abs(forward)<=6 && abs(right)<=6) {
                        robot.stop()
                        if(baseFrame!=lastFrame) { aligned++;lastFrame=baseFrame }
                    } else {
                        aligned=0
                        val yaw=(-atan2(right,points.map { it.forward }.average())*2.5).toFloat().coerceIn(-.65f,.65f)
                        robot.driveVelocity(if(abs(right)>10) 0f else (forward*.8).toFloat().coerceIn(0f,20f),yaw)
                    }
                    delay(65)
                }
            } finally { if(owns(token,ControlOwner.ACTIVITY)) robot.stop() }
            check(liftTo(releaseHeight.toFloat())) { "Couldn't lower the cube onto the base" }
            driveDistance(-25f);check(liftTo(32f));check(headTo(.1f))
            val verificationAfter=SystemClock.elapsedRealtime()
            var stable=0;var seen=0L
            check(waitUntil(2500) {
                val top=freshCube(first)
                val bases=baseIds.mapNotNull { freshCube(it) }
                val points=bases.mapNotNull { it.robotPoint(center=true) }
                val t=top?.robotPoint(center=true)
                if(top!=null && bases.size==baseIds.size && points.size==baseIds.size && t!=null &&
                    top.at>verificationAfter && bases.all { it.at>verificationAfter } &&
                    t.height-points.map { it.height }.average() in 34.0..54.0 &&
                    hypot(t.right-points.map { it.right }.average(),t.forward-points.map { it.forward }.average())<14) {
                    if(top.at!=seen) { stable++;seen=top.at }
                } else stable=0
                stable>=3
            }) { "Stack not confirmed across fresh camera frames" }
            confirmRelease(first)
    }
    when(trick) {
        CubeTrick.PICKUP -> pickup()
        CubeTrick.CARRY -> {
            pickup()
            describeActivity("Taking my cube for a walk")
            var walked=0
            for(step in 1..5) {
                val state=robot.telemetry ?: error("Robot state lost")
                val now=SystemClock.elapsedRealtime()
                if(!robot.cameraFresh || !robot.detection.fresh || !robot.detection.navigationReady ||
                    robot.detection.depth?.nearbyMm!=null || robot.detection.depth?.caution==true ||
                    navigationWorld.pathBlocked(state,now,100.0,target=freshCube(first))) break
                driveDistance(25f)
                walked+=25
                check(freshCube(first)!=null) { "Carried cube no longer visible" }
                if(step==3) vocal(VoiceIntent.PRIDE,Mood.HAPPY)
            }
            if(walked==0 && !sparked) {
                place();recordCubePlay(trick,first,false);describeActivity("Set my cube down here");return@runActivity
            }
            check(walked>0) { "No clear floor ahead to carry the cube" }
        }
        CubeTrick.PLACE -> place()
        CubeTrick.WORKOUT -> {
            pickup()
            for(height in listOf(70f,80f,RobotMotion.MAX_LIFT)) {
                vocal(VoiceIntent.EFFORT,Mood.CURIOUS)
                check(liftTo(height));delay(300);check(liftTo(50f));delay(250)
            }
            emotions.event("StrongWorkoutCompleted")
        }
        CubeTrick.ROLL -> {
            val before=insertForks(first)
            val rollStarted=SystemClock.elapsedRealtime()
            check(liftTo(90f));delay(450)
            check(liftTo(RobotMotion.MIN_LIFT))
            driveDistance(-20f,1600)
            val after=cubeAfter(first,SystemClock.elapsedRealtime(),1800) ?: error("Cube roll not visually confirmed")
            check(before.markerFace!=null && after.markerFace!=null && before.markerFace!=after.markerFace &&
                after.at>rollStarted && after.robotPoint(center=true)?.height?.let { it in 8.0..38.0 }==true &&
                robot.lastCubeMovement(first)?.let { it.at>=rollStarted }==true) { "A different cube face and floor placement were not confirmed after the roll" }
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
            var bases=robot.cubeVision?.poses.orEmpty().filter { it.cubeId!=first && freshCube(it.cubeId)!=null }
            check(bases.size>=2) { "Show three identified cubes for the pyramid" }
            val baseId=bases[0].cubeId
            val movingId=bases[1].cubeId
            var baseCenter=navigationWorld.cubeCenter(bases[0]) ?: error("Base location unavailable")
            val baseApproach=navigationWorld.approachGoal(bases[0],150.0) ?: error("Show the front of a base cube")
            val baseHeading=baseApproach.second
            val needsBasePlacement=abs(bases[0].forwardMm-bases[1].forwardMm)>=15 || abs(bases[0].rightMm-bases[1].rightMm) !in 39.0..51.0
            if(needsBasePlacement) {
                describeActivity("Arranging the pyramid base cubes")
                // Move one actual cube beside a stationary base, then verify both.
                pickup(movingId)
                check(liftTo(58f)) { "Couldn't hold the second base cube" }
                val held=freshCube(movingId)?.robotPoint(center=true) ?: error("Held cube geometry unavailable")
                val side=MapPoint(-sin(baseHeading)*45,cos(baseHeading)*45)
                val targets=listOf(MapPoint(baseCenter.x+side.x,baseCenter.y+side.y),MapPoint(baseCenter.x-side.x,baseCenter.y-side.y))
                val goal=targets.map { center ->
                    center to MapPoint(center.x-held.forward*cos(baseHeading)-held.right*sin(baseHeading),
                        center.y-held.forward*sin(baseHeading)+held.right*cos(baseHeading))
                }.firstOrNull { (_,body) -> !navigationWorld.occupied(body,SystemClock.elapsedRealtime(),75.0) }
                    ?: error("No clear space beside the base cube")
                navigateToPose(goal.second,baseHeading)
                place(movingId)
                check(waitUntil(2000) {
                    val a=freshCube(baseId)?.let { navigationWorld.cubeCenter(it) }
                    val b=freshCube(movingId)?.let { navigationWorld.cubeCenter(it) }
                    a!=null && b!=null && hypot(a.x-b.x,a.y-b.y) in 39.0..53.0 && hypot(b.x-goal.first.x,b.y-goal.first.y)<15
                }) { "Side-by-side base placement was not visually confirmed" }
            }
            bases=listOfNotNull(freshCube(baseId),freshCube(movingId))
            check(bases.size==2) { "Pyramid bases no longer visible" }
            val centers=bases.map { navigationWorld.cubeCenter(it) ?: error("Pyramid base position lost") }
            val midpoint=MapPoint(centers.map { it.x }.average(),centers.map { it.y }.average())
            pickup();check(liftTo(60f))
            val staging=MapPoint(midpoint.x-cos(baseHeading)*140,midpoint.y-sin(baseHeading)*140)
            navigateToPose(staging,baseHeading)
            placeOn(listOf(baseId,movingId))
        }
        CubeTrick.STACK -> {
            check(ids.size>=2) { "Connect two cubes" }
            val second=robot.cubeVision?.poses?.firstOrNull { it.cubeId!=first && freshCube(it.cubeId)!=null }?.cubeId ?: error("Show both learned cubes")
            pickup();check(liftTo(60f));approachCube(second,100.0)
            placeOn(listOf(second))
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
    care.apply(trick.action,freeplay=!sparked);performReaction(Reactions.proud);describeActivity("${trick.title} completed")
    recordCubePlay(trick,first,true)
    } catch(cancelled: CancellationException) {
        throw cancelled
    } catch(failure: Exception) {
        recordCubePlay(trick,first,false)
        throw failure
    }
}
