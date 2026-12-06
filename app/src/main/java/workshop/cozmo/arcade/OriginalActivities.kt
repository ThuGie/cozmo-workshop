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
internal enum class MemoryMode { VERSUS, SOLO }
internal fun RobotSession.startGame(game: OriginalGame, friend: Boolean = false,memoryMode: MemoryMode=MemoryMode.VERSUS) {
    if (robot.cubeIds.size < game.cubes || friend && game==OriginalGame.QUICK_TAP && robot.cubeIds.size < 3) {
        describeActivity("Connect ${if (friend) 3 else game.cubes} cubes first."); return
    }
    runActivity(game.title, if (invitation == game.title) 0 else 1) {
        when (game) {
            OriginalGame.QUICK_TAP -> quickTap(friend)
            OriginalGame.KEEPAWAY -> keepaway()
            OriginalGame.MEMORY -> memoryMatch(memoryMode)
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
    val config=originalRules.quick
    val players=if(friend) setOf(0,1,2) else setOf(0,1)
    val wins=IntArray(3)
    val rounds=config.getInt("Rounds");val pointsToWin=config.getInt("MaxScorePerRound")
    val skill=settings.getInt("skill-quicktap",1).coerceIn(0,4)
    val levels=config.getJSONObject("_SkillConfig").getJSONArray("_Levels")
    val values=levels.getJSONObject(skill).getJSONArray("SkillsArray")
    fun skillValue(name: String)=(0 until values.length()).map { values.getJSONObject(it) }.first { it.getString("name")==name }.getDouble("val")
    val ownCube=robot.cubeIds.first()
    check(headTo(-.15f) && liftTo(55f)) { "Couldn't prepare the lift for Quick Tap" }
    if(freshCube(ownCube)==null) check(searchForCube(ownCube)!=null) { "Couldn't locate Cozmo's tapping cube" }
    check(liftTo(55f));approachCube(ownCube,55.0)
    robot.lightCube(0,0xffffff);robot.lightCube(1,0x48ff99)
    if(friend) robot.lightCube(2,0xffcc22)
    val readyTap=robot.tap?.second ?: 0L
    describeActivity("Tap green when ready. Match the light patterns, but NEVER tap red. Best of $rounds rounds, first to $pointsToWin points each round.")
    check(waitUntil(60000) { robot.firstTapAfter(readyTap,setOf(1))!=null }) { "Quick Tap setup timed out" }
    for(round in 0 until rounds) {
        if(wins.any { it>rounds/2 }) break
        val scores=IntArray(3)
        val difficulty=config.getJSONArray("DifficultySettings").getJSONObject(skill.coerceAtMost(3))
        val pace=difficulty.getJSONArray("SpeedTapRoundSettings").getJSONObject(round)
        val palette=difficulty.getJSONArray("Colors").let { colors -> (0 until colors.length()).map { i ->
            val color=colors.getJSONObject(i)
            ((color.getDouble("r")*255).toInt() shl 16) or ((color.getDouble("g")*255).toInt() shl 8) or (color.getDouble("b")*255).toInt()
        } }
        var matchChance=config.getDouble("BaseMatchChance")
        var lastPoint=SystemClock.elapsedRealtime()
        describeActivity("Round ${round+1} · You ${wins[1]}, Cozmo ${wins[0]}${if(friend) ", Friend ${wins[2]}" else ""}")
        while(scores.max()<pointsToWin) {
            check(SystemClock.elapsedRealtime()-lastPoint<60000) { "Quick Tap paused: no scored cube interaction for a minute" }
            check(liftTo(55f));lightAll(0)
            val earlyStart=SystemClock.elapsedRealtimeNanos()
            val interval=pace.getDouble("SecondsBetweenHands")*1000
            delay((interval*Random.nextDouble(1-config.getDouble("MaxIdleInterval_percent"),1.0)).toLong())
            val early=robot.firstTapAfter(earlyStart,players)
            if(early!=null) {
                players.filter { it!=early.first }.forEach { scores[it]++ }
                lastPoint=SystemClock.elapsedRealtime()
                describeActivity("Too soon! You ${scores[1]} · Cozmo ${scores[0]}${if(friend) " · Friend ${scores[2]}" else ""}")
                result(early.first==0);continue
            }
            val red=Random.nextDouble()<.33
            val match=!red && Random.nextDouble()<matchChance
            val count=1 shl round.coerceAtMost(2)
            val selected=List(count) { palette.random() }
            val pattern=List(4) { selected[it%count] }
            val other=pattern.toMutableList().apply { this[0]=palette.first { it!=this[0] } }
            for(player in players) robot.lightCubePattern(player,if(red) List(4) { 0xff0000 } else if(player==0 || match) pattern else other)
            val mustTap=match && !red
            matchChance=if(mustTap) config.getDouble("BaseMatchChance") else (matchChance+config.getDouble("MatchChanceIncrease")).coerceAtMost(1.0)
            val start=SystemClock.elapsedRealtimeNanos()
            val wrong=Random.nextDouble()<skillValue("WrongTapChance")
            val attempt=launch {
                if(mustTap || wrong) {
                    delay((Random.nextDouble(skillValue("TapDelayMin"),skillValue("TapDelayMax"))*1000).toLong())
                    if(mustTap && Random.nextDouble()<config.getDouble("CozmoFakeoutChance")) {
                        robot.setLift(48f);delay(120)
                    }
                    robot.setLift(32f)
                }
            }
            val tapped=waitUntil((pace.getDouble("SecondsHandDisplayed")*1000).toLong()) { robot.firstTapAfter(start,players)!=null }
            if(tapped) delay((config.getDouble("TapResolutionDelay")*1000).toLong())
            attempt.cancel();lightAll(0)
            val tap=robot.firstTapAfter(start,players)
            if(tap!=null) {
                if(mustTap) scores[tap.first]++ else players.filter { it!=tap.first }.forEach { scores[it]++ }
                lastPoint=SystemClock.elapsedRealtime()
                result(if(mustTap) tap.first!=0 else tap.first==0)
            }
            describeActivity("Round ${round+1}: You ${scores[1]} · Cozmo ${scores[0]}${if(friend) " · Friend ${scores[2]}" else ""}")
        }
        val highest=scores.max()
        players.filter { scores[it]==highest }.forEach { wins[it]++ }
        describeActivity("Round ${round+1} finished · rounds won: You ${wins[1]} · Cozmo ${wins[0]}${if(friend) " · Friend ${wins[2]}" else ""}")
        if(round<rounds-1 && wins.none { it>rounds/2 }) delay((config.getDouble("MPTimeBetweenRoundsSec")*1000).toLong())
    }
    val won=maxOf(wins[1],wins[2])>wins[0]
    val tied=players.count { wins[it]==wins.max() }>1
    if(tied) cue(Mood.CURIOUS) else result(won)
    if(!tied) settings.edit().putInt("skill-quicktap",(skill+if(won) 1 else -1).coerceIn(0,4)).apply()
    care.apply(if(won) "QuickTapLose" else "QuickTapWin")
    recordGameResult(OriginalGame.QUICK_TAP,wins[1],wins[0],wins[2])
    describeActivity("Match finished · You ${wins[1]} · Cozmo ${wins[0]}${if(friend) " · Friend ${wins[2]}" else ""}")
}
private suspend fun RobotSession.keepaway() {
    var human=0;var cozmo=0
    val config=originalRules.keepaway
    val reach=config.getDouble("CubeDistanceBetween_mm")
    val tooClose=config.getDouble("CubeDistanceTooClose_mm")
    val angleTolerance=Math.toRadians(config.getDouble("CubeFacingAngleTolerance_deg"))
    var pounceChance=config.getDouble("BasePounceChance")
    var lastScored=SystemClock.elapsedRealtime()
    val cube=robot.cubeIds.first()
    val skill=settings.getInt("skill-keepaway",1).coerceIn(0,5)
    check(headTo(-.12f)) { "Couldn't look toward the playing cube" }
    if(freshCube(cube)==null) check(searchForCube(cube)!=null) { "Couldn't find the playing cube after looking around" }
    describeActivity("Finding a playing position beside the cube")
    approachCube(cube,reach)
    describeActivity("Bring cube 1 close, then pull it away when Cozmo pounces. Keep fingers clear.")
    while(human<config.getInt("MaxScorePerRound") && cozmo<config.getInt("MaxScorePerRound")) {
        check(SystemClock.elapsedRealtime()-lastScored<120000) { "Keepaway paused: no confirmed catch or withdrawal for two minutes" }
        check(liftTo(58f)) { "Lift did not reach ready position" }
        robot.lightCube(0,0x48ff99)
        vocal(VoiceIntent.ANTICIPATION,Mood.CURIOUS,interrupt=false)
        var readyAt=0L
        var measuredAt=0L
        var samples=0
        check(waitUntil(20000) {
            val pose=freshCube(cube)
            val point=pose?.robotPoint()
            if(pose==null || point==null || point.forward !in tooClose..(reach+20) || abs(kotlin.math.atan2(point.right,point.forward))>angleTolerance) {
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
        if(Random.nextDouble()>pounceChance) {
            robot.setLift(48f);vocal(VoiceIntent.ANTICIPATION,Mood.CURIOUS,interrupt=false)
            delay(180);check(liftTo(58f));delay((config.getDouble("FakeoutCubeMoveTime_s")*1000).toLong())
            pounceChance=(pounceChance+config.getDouble("PounceChanceIncrement")).coerceAtMost(1.0)
            continue
        }
        pounceChance=config.getDouble("BasePounceChance")
        val anticipationEnd=SystemClock.elapsedRealtime()+Random.nextLong((config.getDouble("MinAttemptDelay_s")*1000).toLong(),(config.getDouble("MaxAttemptDelay_s")*1000).toLong())
        var escapedEarly=false
        while(SystemClock.elapsedRealtime()<anticipationEnd) {
            val point=freshCube(cube)?.robotPoint()
            if(point==null || point.forward !in tooClose..(reach+30) || abs(point.right)>25) { escapedEarly=true;break }
            delay(65)
        }
        if(escapedEarly) {
            robot.lightCube(0,0xffcc22)
            describeActivity("Too soon! Bring the cube back into reach.")
            vocal(VoiceIntent.CONFUSED,Mood.CURIOUS,interrupt=false);delay(500)
            continue
        }
        val baseline=freshCube(cube)?.robotPoint() ?: error("Playing cube lost before pounce")
        val tap=SystemClock.elapsedRealtimeNanos()
        robot.lightCube(0,0xff5a44)
        robot.setLift(32f)
        var withdrew=false
        val hit=waitUntil(700) {
            val point=freshCube(cube)?.robotPoint()
            if(point!=null && (point.forward-baseline.forward>config.getDouble("CubeMovedThresholdDistance_mm") || abs(point.right-baseline.right)>config.getDouble("CubeMovedThresholdDistance_mm"))) withdrew=true
            robot.firstTapAfter(tap,setOf(0))!=null
        }
        when {
            hit -> { cozmo++;lastScored=SystemClock.elapsedRealtime();result(false) }
            withdrew -> { human++;lastScored=SystemClock.elapsedRealtime();result(true) }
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
private suspend fun RobotSession.memoryNote(cube: Int,beatMs: Long) {
    val colors=listOf(0xff3333,0xffff22,0x3377ff)
    val token=actionEpoch;val owner=actionOwner
    val started=kotlinx.coroutines.CompletableDeferred<Unit>()
    val onStart: ()->Unit={
        if(owns(token,owner)) { robot.lightCube(cube,colors[cube]);lookAtCube(cube,300);started.complete(Unit) }
    }
    if(settings.getBoolean("muted",false)) onStart()
    else {
        val frequency=listOf(523.25,659.25,783.99)[cube]
        val count=(22050*.15).toInt()
        val samples=IntArray(count) { i ->
            val t=i/22050.0;val envelope=kotlin.math.sin(Math.PI*i/count).let { it*it }
            (kotlin.math.sin(2*Math.PI*frequency*t)*6500*envelope).toInt()
        }
        check(robot.speakSamples(packLeveledSpeech(samples,targetRms=3500.0,raiseOnly=false),priority=2,onStarted=onStart)) { "Memory note audio unavailable" }
    }
    check(kotlinx.coroutines.withTimeoutOrNull(900) { started.await();true }==true) { "Memory note could not start" }
    delay(300);robot.lightCube(cube,0);delay((beatMs-300).coerceAtLeast(0))
}
private suspend fun RobotSession.memoryMatch(mode: MemoryMode) {
    val config=originalRules.memory
    val minimum=config.getInt("MinSequenceLength");val maximum=config.getInt("MaxSequenceLength")
    val skill=settings.getInt("skill-memory",1).coerceIn(0,3)
    val curves=config.getJSONArray("CozmoGuessCubeCorrectPercentagePerSkill")
    var humanLives=config.getInt("MaxLivesHuman");var cozmoLives=config.getInt("MaxLivesCozmo")
    val initialHuman=humanLives;val initialCozmo=cozmoLives
    var best=0;var length=minimum;var round=0
    var pattern=List(length) { Random.nextInt(3) }
    describeActivity(if(mode==MemoryMode.SOLO) "Solo Memory Match · $humanLives lives. Listen to each cube's note and repeat its lights." else "Memory Match · $humanLives lives each. You and Cozmo take turns remembering.")
    while(humanLives>0 && (mode==MemoryMode.SOLO || cozmoLives>0)) {
        round++
        val beat=(originalRules.curve(config.getJSONObject("TimeBetweenBeat_Sec"),round.toDouble())*1000).toLong().coerceAtLeast(300)
        describeActivity("Watch and listen · ${pattern.size} notes · Your lives $humanLives${if(mode==MemoryMode.VERSUS) " · Cozmo $cozmoLives" else ""}")
        delay((config.getDouble("TimeWaitFirstBeat")*1000).toLong())
        for(cube in pattern) memoryNote(cube,beat)
        describeActivity("Your turn · repeat ${pattern.size} notes")
        var last=SystemClock.elapsedRealtimeNanos();var correct=true
        for(expected in pattern) {
            if(!waitUntil((config.getDouble("IdleTimeoutSec")*1000).toLong()) { robot.firstTapAfter(last)!=null }) { correct=false;break }
            val event=robot.firstTapAfter(last) ?: error("Memory Match tap unavailable")
            last=event.second+(config.getDouble("TapBufferRobotTimeMS")*1_000_000).toLong()
            if(event.first!=expected) {
                robot.lightCube(event.first,0xff2222);delay(300);robot.lightCube(event.first,0)
                correct=false;break
            }
            memoryNote(expected,300)
        }
        if(correct) { best=maxOf(best,pattern.size);vocal(VoiceIntent.DELIGHT,Mood.HAPPY);awaitVoiceStart();awaitVoiceFinish() }
        else { humanLives--;result(false) }
        var robotCorrect=true
        if(mode==MemoryMode.VERSUS && humanLives>0) {
            describeActivity("Cozmo’s turn · thinking about ${pattern.size} notes")
            vocal(VoiceIntent.THINK,Mood.CURIOUS);awaitVoiceStart();awaitVoiceFinish()
            val chance=originalRules.curve(curves.getJSONObject(skill),pattern.size.toDouble()).coerceIn(0.0,1.0)
            for(expected in pattern) {
                val chosen=if(Random.nextDouble()<=chance) expected else (expected+Random.nextInt(1,3))%3
                memoryNote(chosen,beat)
                if(chosen!=expected) { robotCorrect=false;break }
            }
            if(!robotCorrect) { cozmoLives--;result(true) }
        }
        describeActivity("Your lives $humanLives${if(mode==MemoryMode.VERSUS) " · Cozmo $cozmoLives" else ""} · longest pattern $best")
        if(humanLives==0 || mode==MemoryMode.VERSUS && cozmoLives==0) break
        if(correct && robotCorrect) {
            if(length>=maximum) break
            length++;pattern=pattern+Random.nextInt(3)
        } else { length=minimum;pattern=List(length) { Random.nextInt(3) } }
        delay(1100)
    }
    settings.edit().putInt("best-original-memory",maxOf(best,settings.getInt("best-original-memory",0)))
        .putInt(if(mode==MemoryMode.SOLO) "memory-solo-last" else "memory-versus-last",best).apply()
    if(mode==MemoryMode.SOLO) {
        // Both original Memory Match outcomes have identical care deltas.
        // Solo completion restores Play without recording a competitive win.
        care.apply("MemoryMatchWin")
        settings.edit().putInt("original-memory-solo-played",settings.getInt("original-memory-solo-played",0)+1).apply()
        describeActivity("Solo finished · longest pattern $best · lives remaining $humanLives")
    } else {
        val won=humanLives>cozmoLives
        settings.edit().putInt("skill-memory",(skill+if(won) 1 else -1).coerceIn(0,3)).apply()
        care.apply(if(won) "MemoryMatchLose" else "MemoryMatchWin")
        recordGameResult(OriginalGame.MEMORY,initialCozmo-cozmoLives,initialHuman-humanLives)
        if(humanLives==cozmoLives) cue(Mood.CURIOUS) else result(won)
        describeActivity("${if(humanLives==cozmoLives) "Draw!" else if(won) "You won!" else "Cozmo won!"} · Your lives $humanLives · Cozmo $cozmoLives · longest pattern $best")
    }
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
internal fun RobotSession.peekaboo(sparked: Boolean=true) = runActivity("Peekaboo", if(sparked) 1 else 0) {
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
    vocal(VoiceIntent.SURPRISE,Mood.SURPRISED); care.apply("PeekAboo",freeplay=!sparked)
    describeActivity("Peekaboo! I see you.")
}

internal fun RobotSession.guardDog(sparked: Boolean=true) = runActivity("Guard dog", if(sparked) 1 else 0) {
    val id=robot.cubeIds.mapNotNull { freshCube(it) }.minByOrNull { it.forwardMm }?.cubeId
        ?: robot.cubeIds.firstOrNull() ?: error("Connect a cube")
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
    val caught=waitUntil(700) { robot.firstTapAfter(tapped,setOf(robot.cubeIds.indexOf(id)))!=null }
    if(!caught) check(waitUntil(1800) {
        val pose=freshCube(id)?.takeIf { it.at>started }
        val current=pose?.let { navigationWorld.cubeCenter(it) }
        guarded!=null && current!=null && kotlin.math.hypot(current.x-guarded.x,current.y-guarded.y)>25
    }) { "No confirmed catch or cube withdrawal; this attempt wasn't scored" }
    care.apply(if(caught) "GuardDogWin" else "GuardDogLose",freeplay=!sparked)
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
