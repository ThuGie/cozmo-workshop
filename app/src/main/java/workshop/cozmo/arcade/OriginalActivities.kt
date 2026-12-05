package workshop.cozmo.arcade

import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.math.abs

internal enum class OriginalGame(val title: String, val cubes: Int) {
    QUICK_TAP("Quick Tap", 2), KEEPAWAY("Keepaway", 1), MEMORY("Memory Match", 3)
}
internal fun RobotSession.startGame(game: OriginalGame, friend: Boolean = false) {
    if (robot.cubeIds.size < game.cubes || friend && robot.cubeIds.size < 3) {
        describeActivity("Connect ${if (friend) 3 else game.cubes} cubes first."); return
    }
    runActivity(game.title, if (invitation == game.title) 0 else 1) {
        when (game) {
            OriginalGame.QUICK_TAP -> quickTap(friend)
            OriginalGame.KEEPAWAY -> keepaway()
            OriginalGame.MEMORY -> memoryMatch(friend)
        }
    }
}
private fun RobotSession.recordGameResult(game: OriginalGame,human: Int,cozmo: Int,friend: Int = 0) {
    val key="original-${game.name.lowercase()}"
    val bestHuman=maxOf(human,friend)
    val outcome=if(bestHuman>cozmo) "human-wins" else if(cozmo>bestHuman) "cozmo-wins" else "draws"
    settings.edit().putInt("$key-played",settings.getInt("$key-played",0)+1)
        .putInt("$key-$outcome",settings.getInt("$key-$outcome",0)+1)
        .putInt("$key-last-human",human).putInt("$key-last-cozmo",cozmo).putInt("$key-last-friend",friend).apply()
}
private fun RobotSession.lightAll(color: Int) = robot.cubeIds.indices.forEach { robot.lightCube(it, color) }
private suspend fun RobotSession.result(humanWon: Boolean) =
    performReaction(if(humanWon) Reactions.lose else Reactions.win)

/** A round is never credited to Cozmo merely because his lift was commanded. */
private suspend fun RobotSession.quickTap(friend: Boolean) = coroutineScope {
    var human = 0; var cozmo = 0; var second = 0
    var skill = settings.getInt("skill-quicktap", 1).coerceIn(0, 5)
    val ownCube=robot.cubeIds.first()
    check(headTo(-.15f) && liftTo(55f)) { "Couldn't prepare the lift for Quick Tap" }
    if(freshCube(ownCube)==null) check(searchForCube(ownCube)!=null) { "Couldn't locate Cozmo's tapping cube" }
    check(liftTo(55f)) { "Couldn't prepare the lift for tapping" }
    describeActivity("Cozmo is lining up his tapping cube")
    approachCube(ownCube,55.0)
    describeActivity("Cozmo uses cube 1. You use cube 2${if (friend) "; your friend uses cube 3" else ""}. Match colors to tap; different colors mean wait.")
    robot.lightCube(0,0xffffff);robot.lightCube(1,0x48ff99)
    if(friend) robot.lightCube(2,0xffcc22)
    val readyTap=robot.tap?.second ?: 0
    describeActivity("Cozmo uses the white cube beneath his lift. You use green${if(friend) "; your friend uses yellow" else ""}. Tap green when everyone is ready.")
    check(waitUntil(30000) { robot.firstTapAfter(readyTap,setOf(1))!=null }) { "Game setup timed out." }
    repeat(15) {
        if (human >= 5 || cozmo >= 5 || second >= 5) return@repeat
        check(liftTo(55f)) { "Lift did not reach ready position. Reposition Cozmo and retry." }
        vocal(VoiceIntent.ANTICIPATION,Mood.CURIOUS)
        lightAll(0)
        val anticipationStart=SystemClock.elapsedRealtimeNanos()
        delay(Random.nextLong(800, 2000))
        val early=robot.firstTapAfter(anticipationStart,if(friend) setOf(0,1,2) else setOf(0,1))
        if(early!=null) {
            if(early.first==0) human++ else cozmo++
            result(early.first==0)
            describeActivity("Too soon! Wait for matching colors. You $human · Cozmo $cozmo${if(friend) " · Friend $second" else ""}")
            delay(1100)
            return@repeat
        }
        val match = Random.nextInt(4) != 0
        val color = listOf(0xff5a44, 0x48ff99, 0x5599ff).random()
        robot.lightCube(0, color); robot.lightCube(1, if (match) color else 0xffcc22)
        if (friend) robot.lightCube(2, if (match) color else 0xaa44ff)
        val startTap = SystemClock.elapsedRealtimeNanos()
        val players=if(friend) setOf(0,1,2) else setOf(0,1)
        val attempt = launch {
            if (match) { delay((1150 - skill * 120 + Random.nextInt(200)).toLong()); robot.setLift(32f) }
        }
        val gotTap = waitUntil(if (match) 2600 else 1500) { robot.firstTapAfter(startTap,players)!=null }
        attempt.cancel()
        lightAll(0)
        if (gotTap) {
            val who = robot.firstTapAfter(startTap,players)?.first
            if (match) {
                when (who) { 0 -> cozmo++; 1 -> human++; 2 -> if (friend) second++ }
                result(who != 0)
            } else { if (who != 0) cozmo++; cue(Mood.SURPRISED) }
        } else if (match) { cue(Mood.CURIOUS); describeActivity("No tap detected. Reposition Cozmo's cube; this round was not scored.") }
        describeActivity("You $human · Cozmo $cozmo${if (friend) " · Friend $second" else ""}")
        delay(1000)
    }
    val won = human > cozmo || second > cozmo
    val decided=maxOf(human,cozmo,second)>=5
    check(decided) { "No completed Quick Tap round. Reposition Cozmo's cube and retry." }
    if(decided) {
        result(won)
        settings.edit().putInt("skill-quicktap", (skill + if (won) 1 else -1).coerceIn(0, 5)).apply()
        care.apply(if (won) "QuickTapLose" else "QuickTapWin")
        recordGameResult(OriginalGame.QUICK_TAP,human,cozmo,second)
    }
    describeActivity("${if (won) "You won!" else if (cozmo > human && cozmo > second) "Cozmo won!" else "Session ended."} You $human · Cozmo $cozmo${if (friend) " · Friend $second" else ""}")
}
private suspend fun RobotSession.keepaway() {
    var human=0;var cozmo=0
    val cube=robot.cubeIds.first()
    val skill=settings.getInt("skill-keepaway",1).coerceIn(0,5)
    check(headTo(-.12f)) { "Couldn't look toward the playing cube" }
    if(freshCube(cube)==null) check(searchForCube(cube)!=null) { "Couldn't find the playing cube after looking around" }
    describeActivity("Slide cube 1 into view beneath the raised lift, then pull it away when Cozmo pounces. Keep fingers clear.")
    repeat(16) {
        if(human>=5 || cozmo>=5) return@repeat
        check(liftTo(58f)) { "Lift did not reach ready position" }
        robot.lightCube(0,0x48ff99)
        vocal(VoiceIntent.ANTICIPATION,Mood.CURIOUS,interrupt=false)
        var readyAt=0L
        var measuredAt=0L
        var samples=0
        check(waitUntil(20000) {
            val pose=freshCube(cube)
            val point=pose?.robotPoint()
            if(pose==null || point==null || point.forward !in 65.0..160.0 || abs(point.right)>35) {
                samples=0;readyAt=0
            } else if(pose.at!=measuredAt) {
                measuredAt=pose.at
                if(readyAt==0L) readyAt=SystemClock.elapsedRealtime()
                samples++
                faceAt(Mood.CURIOUS,(point.right/70).toFloat().coerceIn(-1f,1f),duration=350)
            }
            samples>=3 && SystemClock.elapsedRealtime()-readyAt>350
        }) { "Cube was not visible within pouncing distance" }
        // Baiting depends on an actual nearby cube, never just a radio movement.
        if(Random.nextInt(4)==0) {
            robot.setLift(48f);delay(180);check(liftTo(58f))
            delay(Random.nextLong(250,650))
        }
        val anticipationEnd=SystemClock.elapsedRealtime()+Random.nextLong((500-skill*55).toLong(),(1100-skill*90).toLong())
        var escapedEarly=false
        while(SystemClock.elapsedRealtime()<anticipationEnd) {
            val point=freshCube(cube)?.robotPoint()
            if(point==null || point.forward !in 60.0..175.0 || abs(point.right)>40) { escapedEarly=true;break }
            delay(65)
        }
        if(escapedEarly) {
            robot.lightCube(0,0xffcc22)
            describeActivity("Too soon! Bring the cube back into reach.")
            vocal(VoiceIntent.CONFUSED,Mood.CURIOUS,interrupt=false);delay(500)
            return@repeat
        }
        val baseline=freshCube(cube)?.robotPoint() ?: error("Playing cube lost before pounce")
        val tap=SystemClock.elapsedRealtimeNanos()
        robot.lightCube(0,0xff5a44)
        robot.setLift(32f)
        var withdrew=false
        val hit=waitUntil(700) {
            val point=freshCube(cube)?.robotPoint()
            if(point!=null && (point.forward-baseline.forward>30 || abs(point.right-baseline.right)>35)) withdrew=true
            robot.firstTapAfter(tap,setOf(0))!=null
        }
        when {
            hit -> { cozmo++;result(false) }
            withdrew -> { human++;result(true) }
            else -> { vocal(VoiceIntent.CONFUSED,Mood.CURIOUS);describeActivity("No confirmed catch or withdrawal; reposition the cube") }
        }
        describeActivity("You $human · Cozmo $cozmo")
        delay(1400)
    }
    check(maxOf(human,cozmo)>=5) { "No completed Keepaway game; cube interaction could not be confirmed" }
    settings.edit().putInt("skill-keepaway",(skill+if(human>cozmo) 1 else -1).coerceIn(0,5)).apply()
    care.apply(if(cozmo>human) "KeepAwayWin" else "KeepAwayLose")
    recordGameResult(OriginalGame.KEEPAWAY,human,cozmo)
    result(human>cozmo)
    describeActivity("${if(human>cozmo) "You won!" else "Cozmo won!"} You $human · Cozmo $cozmo")
}
private suspend fun RobotSession.memoryMatch(friend: Boolean) {
    val colors=listOf(0xff5a44,0x48ff99,0x5599ff)
    val pattern=mutableListOf<Int>()
    val skill=settings.getInt("skill-memory",1).coerceIn(0,5)
    var human=0;var cozmo=0;var best=0
    for(round in 1..18) {
        if(human>=3 || cozmo>=3) break
        pattern+=Random.nextInt(3)
        describeActivity("You $human · Cozmo $cozmo · watch round $round")
        cue(Mood.CURIOUS,Behavior.LOOK);delay(700)
        for(cube in pattern) {
            lightAll(0);robot.lightCube(cube,colors[cube]);lookAtCube(cube,550)
            delay(550);robot.lightCube(cube,0);delay(220)
        }
        describeActivity(if(friend && round%2==0) "Friend's turn · repeat the sequence" else "Your turn · repeat the sequence")
        var last=robot.tap?.second ?: 0L
        var correct=true
        for(expected in pattern) {
            if(!waitUntil(7000) { robot.firstTapAfter(last)!=null }) { correct=false;break }
            val event=robot.firstTapAfter(last) ?: error("Tap event unavailable")
            if(event.first!=expected) { correct=false;break }
            last=event.second;robot.lightCube(expected,colors[expected]);delay(120);robot.lightCube(expected,0)
        }
        if(!correct) {
            cozmo++;result(false);pattern.clear()
        } else {
            best=maxOf(best,pattern.size)
            describeActivity("Cozmo's turn · can he remember?")
            cue(Mood.CURIOUS,Behavior.LOOK);delay(600)
            var robotCorrect=true
            val mistakeChance=(0.04+pattern.size*0.055-skill*0.025).coerceIn(0.015,0.5)
            for(expected in pattern) {
                val cube=if(Random.nextDouble()<mistakeChance) (expected+Random.nextInt(1,3))%3 else expected
                lookAtCube(cube,550);robot.lightCube(cube,colors[cube])
                delay(500);robot.lightCube(cube,0);delay(180)
                if(cube!=expected) { robotCorrect=false;break }
            }
            if(!robotCorrect) { human++;result(true);pattern.clear() }
            else { cue(Mood.HAPPY); if(pattern.size>=8) { human++;cozmo++;pattern.clear() } }
        }
        describeActivity("You $human · Cozmo $cozmo");delay(1100)
    }
    settings.edit().putInt("best-original-memory",maxOf(best,settings.getInt("best-original-memory",0)))
        .putInt("skill-memory",(skill+if(human>cozmo) 1 else -1).coerceIn(0,5)).apply()
    if(human!=cozmo) care.apply(if(human>cozmo) "MemoryMatchLose" else "MemoryMatchWin")
    recordGameResult(OriginalGame.MEMORY,human,cozmo)
    describeActivity("${if(human>cozmo) "You won!" else if(cozmo>human) "Cozmo won!" else "Draw."} You $human · Cozmo $cozmo · longest pattern $best")
}
internal fun RobotSession.feed() = runActivity("Feeding") {
    val cube = robot.cubeIds.firstOrNull() ?: error("Connect a cube to feed Cozmo.")
    cue(Mood.CURIOUS, Behavior.CUBE)
    val started = SystemClock.elapsedRealtime()
    describeActivity("Shake cube 1 to charge the snack.")
    var chargedMs=0L
    var lastMovement=started
    var lastProgress=-1
    check(waitUntil(30000) {
        val event=robot.lastCubeMovement(cube)
        if(event!=null && event.at>lastMovement) {
            val gap=event.at-lastMovement
            lastMovement=event.at
            if(event.moving && gap in 1..300) chargedMs+=gap.coerceAtMost(150)
        }
        val progress=(chargedMs*100/3000).toInt().coerceIn(0,100)
        if(progress/10!=lastProgress) {
            lastProgress=progress/10
            robot.lightCube(0,if(progress==100) 0x48ff99 else 0xffaa22)
            describeActivity("Shake the cube! Snack charge $progress%")
        }
        chargedMs>=3000
    }) { "Cube charging timed out. Keep shaking the lit cube for a few seconds." }
    robot.lightCube(0,0x48ff99)
    describeActivity("Put the green cube down. I'll look for my snack.")
    check(waitUntil(12000) {
        robot.lastCubeMovement(cube)?.let { !it.moving && SystemClock.elapsedRealtime()-it.at>=400 }==true
    }) { "Put the charged cube down so Cozmo can approach it" }
    check(headTo(-.1f)) { "Couldn't look toward the snack" }
    if(freshCube(cube)==null) searchForCube(cube)
    robot.lightCube(0,0x48ff99)
    val offerDeadline=SystemClock.elapsedRealtime()+12000
    var stableSince=0L
    var previous: CubePose?=null
    var offered=false
    while(SystemClock.elapsedRealtime()<offerDeadline) {
        check(robot.telemetryFresh && robot.telemetry?.blocked==false) { "Feeding interrupted" }
        val now=SystemClock.elapsedRealtime()
        val pose=freshCube(cube)
        if(pose==null) {
            stableSince=0L;previous=null
        } else if(pose.at!=previous?.at) {
            val before=previous
            val steady=before!=null && abs(pose.forwardMm-before.forwardMm)<10 && abs(pose.rightMm-before.rightMm)<10
            if(!steady) stableSince=now
            previous=pose
            if(steady && stableSince>0 && now-stableSince>=450 &&
                pose.robotPoint(center=true)?.let { it.height in 8.0..38.0 && kotlin.math.hypot(it.forward,it.right) in 60.0..1200.0 }==true) {
                offered=true;break
            }
        }
        delay(70)
    }
    check(offered) { "I couldn't find the green snack cube after searching. Check that it is on reachable floor." }
    describeActivity("Walking to the cube snack")
    approachCube(cube,85.0)
    describeActivity("Eating the cube snack")
    vocal(VoiceIntent.SNACK,Mood.HAPPY)
    repeat(5) {
        check(headTo(if(it%2==0) -.05f else -.15f)) { "Snack movement interrupted" }
        check(liftTo(if(it%2==0) 38f else 32f)) { "Snack lift interrupted" }
        robot.lightCube(0,if(it%2==0) 0x48ff99 else 0x16402a)
        delay(220)
    }
    robot.lightCube(0,0)
    care.apply("Feed")
    describeActivity("Snack accepted · energy ${needs.energy.toInt()}%")
}
internal fun RobotSession.tuneUp() = runActivity("Tune Up") {
    vocal(VoiceIntent.CHECKUP,Mood.CURIOUS)
    describeActivity("Checking head movement")
    check(headTo(0.5f) && headTo(-0.15f) && headTo(0.25f)) { "Head did not reach its positions. Clear any obstruction." }
    care.apply("RepairHead")
    describeActivity("Checking lift movement · keep the lift clear")
    check(liftTo(RobotMotion.MAX_LIFT) && liftTo(RobotMotion.MIN_LIFT)) { "Lift did not reach its full supported range. Clear any obstruction." }
    care.apply("RepairLift")
    describeActivity("Checking treads · keep the floor clear")
    val initial = robot.telemetry ?: error("Robot state unavailable")
    val deadline = SystemClock.elapsedRealtime() + 1000
    while (SystemClock.elapsedRealtime() < deadline) {
        robot.drive(0, 1)
        if (abs((robot.telemetry?.heading ?: initial.heading) - initial.heading) > 0.15f) break
        delay(80)
    }
    robot.stop()
    check(abs((robot.telemetry?.heading ?: initial.heading) - initial.heading) > 0.15f) { "No confirmed tread movement." }
    care.apply("RepairTreads")
    performReaction(Reactions.repaired)
    describeActivity("Tune Up complete · ${needs.tune.toInt()}%")
}
internal fun RobotSession.fistBump() = runActivity("Fist bump", 1) {
    check(liftTo(58f)) { "Lift did not reach its position." }
    describeActivity("Gently bump the raised lift")
    val initial = robot.telemetry!!.liftHeight
    val poke = robot.pokedAt
    check(waitUntil(10000) { robot.pokedAt > poke || abs((robot.telemetry?.liftHeight ?: initial) - initial) > 4f }) { "No bump sensed." }
    vocal(VoiceIntent.LAUGH,Mood.HAPPY); care.apply("FistBump")
    liftTo(32f); describeActivity("Fist bump!")
}
internal fun RobotSession.peekaboo() = runActivity("Peekaboo", 1) {
    suspend fun seeFace(present: Boolean, duration: Long): Boolean {
        var first=0L;var previous=0L;var samples=0
        return waitUntil(12000) {
            val observed=robot.detection
            if(robot.cameraFresh && observed.facesFresh && SystemClock.elapsedRealtime()-observed.faceAt in 0..1000) {
                if(observed.faceAt!=previous) {
                    previous=observed.faceAt
                    if((observed.faces>0)==present) {
                        if(first==0L) first=observed.faceAt
                        samples++
                    } else { first=0; samples=0 }
                }
            } else { first=0;samples=0 }
            samples>=2 && previous-first>=duration
        }
    }
    describeActivity("Let Cozmo see your face")
    check(seeFace(true,200)) { "No steady face seen." }
    describeActivity("Hide your face")
    check(seeFace(false,650)) { "Your face is still visible." }
    performReaction(Reactions.curious)
    describeActivity("Come back into view!")
    check(seeFace(true,200)) { "Couldn't see your face again." }
    vocal(VoiceIntent.SURPRISE,Mood.SURPRISED); care.apply("PeekAboo")
    describeActivity("Peekaboo! I see you.")
}

internal fun RobotSession.guardDog() = runActivity("Guard dog", 1) {
    val id=robot.cubeIds.firstOrNull() ?: error("Connect a cube")
    check(headTo(-.15f)) { "Couldn't look for the guarding cube" }
    if(freshCube(id)==null) check(searchForCube(id)!=null) { "Couldn't locate the guarding cube" }
    check(liftTo(55f)) { "Couldn't prepare to guard the cube" }
    approachCube(id,55.0)
    describeActivity("Try to take the cube while Cozmo guards it.")
    check(liftTo(55f)) { "Lift could not reach its position" }
    val guarded=freshCube(id)?.let { navigationWorld.cubeCenter(it) }
    val motion=robot.lastCubeMovement(id)?.at ?: 0
    cue(Mood.CURIOUS,Behavior.LOOK)
    check(waitUntil(15000) { robot.lastCubeMovement(id)?.let { it.at>motion && it.moving }==true }) { "No attempt to take the cube sensed" }
    val tapped=robot.tap?.second ?: 0
    val started=SystemClock.elapsedRealtime()
    robot.setLift(32f)
    val caught=waitUntil(700) { robot.firstTapAfter(tapped,setOf(0))!=null }
    if(!caught) check(waitUntil(1800) {
        val pose=freshCube(id)?.takeIf { it.at>started }
        val current=pose?.let { navigationWorld.cubeCenter(it) }
        guarded!=null && current!=null && kotlin.math.hypot(current.x-guarded.x,current.y-guarded.y)>25
    }) { "No confirmed catch or cube withdrawal; this attempt wasn't scored" }
    care.apply(if(caught) "GuardDogWin" else "GuardDogLose")
    result(!caught);describeActivity(if(caught) "Cozmo caught the cube!" else "You got away with it!")
}
internal fun RobotSession.bouncer() = runActivity("Bouncer", 1) {
    val id=(robot.cubeVision?.poses?.firstOrNull { freshCube(it.cubeId)!=null } ?: searchForCube())?.cubeId
        ?: error("Couldn't find a cube for Bouncer")
    check(liftTo(32f)) { "Lift could not lower" }
    describeActivity("Gently slide the cube toward Cozmo. He will push it back when it reaches him.")
    var returns=0
    repeat(5) {
        check(waitUntil(20000) { freshCube(id)?.let { it.forwardMm<105 && abs(it.rightMm)<30 }==true }) { "Cube did not reach Cozmo" }
        val before=freshCube(id) ?: error("Cube marker lost")
        val origin=navigationWorld.cubeCenter(before) ?: error("Cube position unavailable")
        val heading=robot.telemetry?.heading?.toDouble() ?: error("Robot state lost")
        val started=SystemClock.elapsedRealtime()
        driveDistance(18f,1300)
        var moved=false
        waitUntil(1600) {
            val after=freshCube(id)?.takeIf { it.at>started }
            val position=after?.let { navigationWorld.cubeCenter(it) }
            if(position!=null) {
                val h=navigationWorld.mapHeading(heading)
                moved=(position.x-origin.x)*kotlin.math.cos(h)+(position.y-origin.y)*kotlin.math.sin(h)>12
            }
            moved
        }
        if(moved) { returns++;vocal(VoiceIntent.DELIGHT,Mood.HAPPY) }
        else vocal(VoiceIntent.CONFUSED,Mood.CURIOUS)
        describeActivity("Confirmed returns: $returns")
        delay(700)
    }
    check(returns>0) { "No cube return was visually confirmed" }
    care.apply("Pounce");describeActivity("Bouncer finished - $returns confirmed returns")
}

/** Independently authored siren and choreography; no stock recording is used. */
internal fun RobotSession.fireTruck() = runActivity("Fire truck",1) {
    describeActivity("Tiny fire truck coming through!")
    performReaction(Reactions.firetruck)
    describeActivity("All clear!")
}
