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
private fun RobotSession.lightAll(color: Int) = robot.cubeIds.indices.forEach { robot.lightCube(it, color) }
private fun RobotSession.result(won: Boolean) = cue(if (won) Mood.EXCITED else Mood.SAD, if (won) Behavior.INVITE else Behavior.REST)

/** A round is never credited to Cozmo merely because his lift was commanded. */
private suspend fun RobotSession.quickTap(friend: Boolean) = coroutineScope {
    var human = 0; var cozmo = 0; var second = 0
    var skill = settings.getInt("skill-quicktap", 1).coerceIn(0, 5)
    describeActivity("Place cube 1 directly beneath Cozmo's lift. You use cube 2${if (friend) "; your friend uses cube 3" else ""}. Match colors to tap; different colors mean wait.")
    robot.lightCube(0,0xffffff);robot.lightCube(1,0x48ff99)
    if(friend) robot.lightCube(2,0xffcc22)
    val readyTap=robot.tap?.second ?: 0
    describeActivity("Cozmo uses the white cube beneath his lift. You use green${if(friend) "; your friend uses yellow" else ""}. Tap green when everyone is ready.")
    check(waitUntil(30000) { robot.tap?.let { it.first==1 && it.second>readyTap }==true }) { "Game setup timed out." }
    repeat(15) {
        if (human >= 5 || cozmo >= 5 || second >= 5) return@repeat
        check(liftTo(55f)) { "Lift did not reach ready position. Reposition Cozmo and retry." }
        cue(Mood.CURIOUS, Behavior.LOOK)
        lightAll(0)
        delay(Random.nextLong(800, 2000))
        val match = Random.nextInt(4) != 0
        val color = listOf(0xff5a44, 0x48ff99, 0x5599ff).random()
        robot.lightCube(0, color); robot.lightCube(1, if (match) color else 0xffcc22)
        if (friend) robot.lightCube(2, if (match) color else 0xaa44ff)
        val startTap = robot.tap?.second ?: 0L
        val attempt = launch {
            if (match) { delay((1150 - skill * 120 + Random.nextInt(200)).toLong()); robot.setLift(32f) }
        }
        val gotTap = waitUntil(if (match) 2600 else 1500) { (robot.tap?.second ?: 0) > startTap }
        attempt.cancel()
        lightAll(0)
        if (gotTap) {
            val who = robot.tap?.first
            if (match) {
                when (who) { 0 -> cozmo++; 1 -> human++; 2 -> if (friend) second++ }
                result(who != 0)
            } else { if (who != 0) cozmo++; cue(Mood.SURPRISED) }
        } else if (match) { cue(Mood.CURIOUS); describeActivity("No tap detected. Reposition Cozmo's cube; this round was not scored.") }
        describeActivity("You $human · Cozmo $cozmo${if (friend) " · Friend $second" else ""}")
        delay(1000)
    }
    val won = human > cozmo || second > cozmo
    result(won)
    settings.edit().putInt("skill-quicktap", (skill + if (won) 1 else -1).coerceIn(0, 5)).apply()
    care.apply(if (won) "QuickTapLose" else "QuickTapWin")
    describeActivity("${if (won) "You won!" else if (cozmo > human && cozmo > second) "Cozmo won!" else "Session ended."} You $human · Cozmo $cozmo${if (friend) " · Friend $second" else ""}")
}
private suspend fun RobotSession.keepaway() {
    var human = 0; var cozmo = 0
    val cube = robot.cubeIds.first()
    val skill = settings.getInt("skill-keepaway", 1).coerceIn(0,5)
    describeActivity("Slide cube 1 toward Cozmo's lift, then pull it away when he pounces. Keep fingers clear of the lift.")
    repeat(12) {
        if (human >= 5 || cozmo >= 5) return@repeat
        check(liftTo(55f)) { "Lift did not reach ready position." }
        robot.lightCube(0, 0x48ff99)
        cue(Mood.CURIOUS, Behavior.LOOK)
        val baseline = robot.cubeMotion?.at ?: 0
        if (!waitUntil(15000) { robot.cubeMotion?.let { it.objectId == cube && it.at > baseline && it.moving } == true }) {
            describeActivity("No cube movement detected. Slide the cube and try again."); return
        }
        delay(Random.nextLong((850-skill*90).toLong(), (1600-skill*110).toLong()))
        val tap = robot.tap?.second ?: 0
        val motion = robot.cubeMotion?.at ?: 0
        robot.lightCube(0, 0xff5a44)
        robot.setLift(32f)
        val hit = waitUntil(650) { robot.tap?.let { it.first == 0 && it.second > tap } == true }
        val withdrew = robot.cubeMotion?.let { it.objectId == cube && it.at > motion && it.moving } == true
        when { hit -> { cozmo++; result(false) }; withdrew -> { human++; result(true) }; else -> cue(Mood.CURIOUS) }
        describeActivity("You $human · Cozmo $cozmo${if (!hit && !withdrew) " · No confirmed catch or withdrawal" else ""}")
        delay(1100)
    }
    settings.edit().putInt("skill-keepaway", (skill+if(human>cozmo) 1 else -1).coerceIn(0,5)).apply()
    care.apply(if (cozmo > human) "KeepAwayWin" else "KeepAwayLose")
    describeActivity("${if (human > cozmo) "You won!" else if (cozmo > human) "Cozmo won!" else "Draw."} You $human · Cozmo $cozmo")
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
            lightAll(0);robot.lightCube(cube,colors[cube]);robot.faceFrame(Mood.CURIOUS,(cube-1)*0.6f,1f)
            delay(550);robot.lightCube(cube,0);delay(220)
        }
        describeActivity(if(friend && round%2==0) "Friend's turn · repeat the sequence" else "Your turn · repeat the sequence")
        var last=robot.tap?.second ?: 0L
        var correct=true
        for(expected in pattern) {
            if(!waitUntil(7000) { (robot.tap?.second ?: 0)>last } || robot.tap?.first!=expected) { correct=false;break }
            last=robot.tap!!.second;robot.lightCube(expected,colors[expected]);delay(120);robot.lightCube(expected,0)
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
                robot.faceFrame(Mood.CURIOUS,(cube-1)*0.6f,1f);robot.lightCube(cube,colors[cube])
                robot.setHead(if(cube==1) 0.3f else 0.2f)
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
    care.apply(if(human>cozmo) "MemoryMatchLose" else "MemoryMatchWin")
    describeActivity("${if(human>cozmo) "You won!" else if(cozmo>human) "Cozmo won!" else "Draw."} You $human · Cozmo $cozmo · longest pattern $best")
}
internal fun RobotSession.feed() = runActivity("Feeding") {
    val cube = robot.cubeIds.firstOrNull() ?: error("Connect a cube to feed Cozmo.")
    cue(Mood.CURIOUS, Behavior.CUBE)
    val started = SystemClock.elapsedRealtime()
    describeActivity("Shake cube 1 to charge the snack.")
    var shakes = 0; var last = started
    check(waitUntil(20000) {
        val event = robot.cubeMotion
        if (event != null && event.objectId == cube && event.at > last && event.moving) {
            last = event.at; shakes++; robot.lightCube(0, if (shakes >= 3) 0x48ff99 else 0xffcc22)
        }
        shakes >= 3
    }) { "Cube charging timed out. Try shaking it again." }
    describeActivity("Set cube 1 in front of Cozmo and tap it to offer the snack.")
    val tap = robot.tap?.second ?: 0
    check(waitUntil(15000) { robot.tap?.let { it.first == 0 && it.second > tap } == true }) { "Snack offer timed out." }
    cue(Mood.HAPPY, Behavior.TAP)
    repeat(3) { robot.faceFrame(Mood.HAPPY, 0f, if (it % 2 == 0) 0.6f else 1f); delay(300) }
    care.apply("Feed")
    describeActivity("Snack accepted · energy ${needs.energy.toInt()}%")
}
internal fun RobotSession.tuneUp() = runActivity("Tune Up") {
    describeActivity("Checking head movement")
    check(headTo(0.5f) && headTo(-0.15f) && headTo(0.25f)) { "Head did not reach its positions. Clear any obstruction." }
    care.apply("RepairHead")
    describeActivity("Checking lift movement · keep the lift clear")
    check(liftTo(65f) && liftTo(32f)) { "Lift did not reach its positions. Clear any obstruction." }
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
    cue(Mood.HAPPY, Behavior.GREET)
    describeActivity("Tune Up complete · ${needs.tune.toInt()}%")
}
internal fun RobotSession.fistBump() = runActivity("Fist bump", 1) {
    check(liftTo(58f)) { "Lift did not reach its position." }
    describeActivity("Gently bump the raised lift")
    val initial = robot.telemetry!!.liftHeight
    val poke = robot.pokedAt
    check(waitUntil(10000) { robot.pokedAt > poke || abs((robot.telemetry?.liftHeight ?: initial) - initial) > 4f }) { "No bump sensed." }
    cue(Mood.EXCITED, Behavior.GREET); care.apply("FistBump")
    liftTo(32f); describeActivity("Fist bump!")
}
internal fun RobotSession.peekaboo() = runActivity("Peekaboo", 1) {
    describeActivity("Let Cozmo see your face")
    check(waitUntil(12000) { robot.detection.fresh && robot.detection.faces > 0 }) { "No face seen." }
    describeActivity("Hide your face")
    check(waitUntil(12000) { robot.detection.fresh && robot.detection.faces == 0 }) { "Your face is still visible." }
    cue(Mood.CURIOUS, Behavior.LOOK)
    describeActivity("Come back into view!")
    check(waitUntil(12000) { robot.detection.fresh && robot.detection.faces > 0 }) { "Couldn't see your face again." }
    cue(Mood.EXCITED, Behavior.GREET); care.apply("PeekAboo")
    describeActivity("Peekaboo! I see you.")
}

internal fun RobotSession.guardDog() = runActivity("Guard dog", 1) {
    val id=robot.cubeIds.firstOrNull() ?: error("Connect a cube")
    describeActivity("Place cube 1 beneath the lift. Try to take it while Cozmo guards it.")
    check(liftTo(55f)) { "Lift could not reach its position" }
    val motion=robot.cubeMotion?.at ?: 0
    cue(Mood.CURIOUS,Behavior.LOOK)
    check(waitUntil(15000) { robot.cubeMotion?.let { it.objectId==id && it.at>motion && it.moving }==true }) { "No attempt to take the cube sensed" }
    val tapped=robot.tap?.second ?: 0
    robot.setLift(32f)
    val caught=waitUntil(700) { robot.tap?.let { it.first==0 && it.second>tapped }==true }
    care.apply(if(caught) "GuardDogWin" else "GuardDogLose")
    result(!caught);describeActivity(if(caught) "Cozmo caught the cube!" else "You got away with it!")
}
internal fun RobotSession.bouncer() = runActivity("Bouncer", 1) {
    val id=robot.cubeVision?.poses?.firstOrNull { freshCube(it.cubeId)!=null }?.cubeId ?: error("Show a learned cube marker first")
    check(liftTo(32f)) { "Lift could not lower" }
    describeActivity("Gently slide the cube toward Cozmo. He will push it back when it reaches him.")
    var returns=0
    repeat(5) {
        check(waitUntil(20000) { freshCube(id)?.let { it.forwardMm<105 && abs(it.rightMm)<30 }==true }) { "Cube did not reach Cozmo" }
        val before=freshCube(id) ?: error("Cube marker lost")
        robot.drive(1,0);delay(180);robot.stop();delay(300)
        val after=freshCube(id)
        if(after!=null && after.forwardMm-before.forwardMm>5) returns++
        cue(Mood.HAPPY);describeActivity("Confirmed returns: $returns")
        delay(700)
    }
    care.apply("Pounce");describeActivity("Bouncer finished · $returns confirmed returns")
}
