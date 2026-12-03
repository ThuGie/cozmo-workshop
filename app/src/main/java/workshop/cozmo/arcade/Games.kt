package workshop.cozmo.arcade

import kotlin.random.Random

enum class Game(val title: String, val category: String, val instruction: String) {
    SIGNAL("Signal Shift", "REACTION", "Tap the bright target. Decoy flashes cost a point."),
    BEAT("Beat Relay", "RHYTHM", "Follow the cube sequence, then replay it from memory."),
    LOCK("Color Lock", "PUZZLE", "Tap cubes to cycle their colors. Match the displayed combination."),
    TEAM("Team Relay", "TWO PLAYERS", "Take turns hitting the lit cube. Keep the streak alive."),
    BLUFF("Cozmo Bluff", "REACTION", "Wait for GO. A false start gives Cozmo the point."),
    DASH("Target Dash", "RACE", "Tap the target before Cozmo reaches the finish."),
    SCOUT("Scout Hunt", "DISCOVERY", "Steer to the requested marker and scan it."),
    PIT("Pit Stop", "PRECISION", "Park in the lit bay, then lift the cube."),
    CARGO("Cargo Run", "DELIVERY", "Lift cargo at pickup, drive to the requested bay, and lower it."),
    TOWER("Cube Tower", "BUILD", "Stack cubes bottom to top in the requested order, then inspect."),
    ROVER("Red Light Rover", "COURSE", "Move on green and stop on red. Reach the finish."),
    DIRECTOR("Cozmo Director", "CREATIVE", "Watch the routine, then arrange the same actions and play it back.")
}

enum class Gesture(val label: String) { NOD("Nod"), LIFT("Lift"), SMILE("Smile"), BEEP("Beep") }

interface CompanionResponder {
    fun reply(message: String, mood: String): CompanionReply
}
data class CompanionReply(val text: String, val expression: String)
object ScriptedResponder : CompanionResponder {
    override fun reply(message: String, mood: String): CompanionReply = when {
        "game" in message.lowercase() -> CompanionReply("Meet you in the arcade!", "Excited")
        "hello" in message.lowercase() || "hi" == message.trim().lowercase() ->
            CompanionReply("Hello, human! Want to make a trick?", "Happy")
        mood == "Charging" -> CompanionReply("A little recharge and I'll be ready!", "Sleepy")
        else -> CompanionReply("Beep! I'm ready to play.", "Curious")
    }
}

class Round(val game: Game, val level: Int, val cubes: Int, val practice: Boolean, private val random: Random = Random.Default) {
    var score = 0
        private set
    var round = 0
        private set
    var elapsed = 0
        private set
    var target = random.nextInt(cubes)
        private set
    val timeLimit = if (practice) 45 else 42 - level * 5
    val limit = if (practice) 3 else 5 + level
    val done get() = elapsed >= timeLimit || round >= limit
    val remaining get() = (timeLimit - elapsed).coerceAtLeast(0)
    var age = 0
        private set
    var position = 0
        private set
    var heading = 0
        private set
    var carrying = false
        private set
    var inspected = false
        private set
    var feedback = ""
        private set
    var goal = List(cubes) { random.nextInt(3) }.let { if (it.all { color -> color == 0 }) it.map { 1 } else it }
        private set
    val colors = MutableList(cubes) { 0 }
    val sequence = mutableListOf<Int>()
    var pattern = makePattern()
        private set
    val stack = mutableListOf<Int>()
    val tower = (0 until cubes).shuffled(random)
    val routine = List(3 + level) { Gesture.entries.random(random) }
    val go get() = when (game) {
        Game.BLUFF -> age >= signalDelay
        Game.ROVER -> age % 5 < 3
        else -> true
    }
    val watch get() = game == Game.BEAT && age < pattern.size
    val bay get() = 2 + target * 2
    private var signalDelay = random.nextInt(2, 5)
    private var lastMove = 0

    private fun makePattern() = List(2 + level + round / 2) { random.nextInt(cubes) }

    fun tickBetweenHeats() {
        if (!done) elapsed++
    }

    fun tick() {
        if (done) return
        elapsed++
        age++
        if (game == Game.SIGNAL && age >= (4 - level).coerceAtLeast(1)) {
            target = (target + 1) % cubes
            age = 0
        }
        if (game == Game.DASH && age >= 5 - level) advance(false, "Cozmo reached the finish")
        if (game == Game.BLUFF && age > signalDelay + 2) advance(false, "Cozmo was quicker")
    }

    private fun advance(success: Boolean, message: String) {
        if (success) score++
        round++
        feedback = message
        age = 0
        target = if (cubes == 1) 0 else (target + random.nextInt(1, cubes)) % cubes
        signalDelay = random.nextInt(2, 5)
    }

    fun tap(cube: Int) {
        if (done || cube !in 0 until cubes) return
        when (game) {
            Game.SIGNAL -> {
                val hit = cube == target && !(cubes == 1 && age % 2 == 1)
                advance(hit, if (hit) "Clean hit!" else "Decoy")
            }
            Game.TEAM, Game.DASH ->
                advance(cube == target, if (cube == target) "Clean hit!" else "Wrong cube")
            Game.BLUFF -> advance(go, if (go) "You got him!" else "False start")
            Game.BEAT -> {
                if (watch) return
                sequence += cube
                if (pattern.take(sequence.size) != sequence || sequence.size == pattern.size) {
                    advance(sequence == pattern, if (sequence == pattern) "On beat!" else "Missed beat")
                    sequence.clear()
                    pattern = makePattern()
                }
            }
            Game.LOCK -> {
                colors[cube] = (colors[cube] + 1) % 3
                if (colors == goal) {
                    advance(true, "Lock opened!")
                    goal = List(cubes) { random.nextInt(3) }
                    if (goal == colors) goal = goal.map { (it + 1) % 3 }
                }
            }
            Game.TOWER -> if (stack.size < cubes && cube !in stack) stack.add(cube) else Unit
            else -> Unit
        }
    }

    fun move(forward: Int, turn: Int) {
        if (done || (game == Game.ROVER && elapsed == lastMove && lastMove != 0)) return
        if (game == Game.ROVER) {
            lastMove = elapsed
            if (!go) {
                position = (position - 2).coerceAtLeast(0)
                feedback = "Red light! Two spaces back"
                return
            }
        }
        heading = (heading + turn).coerceIn(-2, 2)
        if (forward != 0) position = (position + forward).coerceIn(0, 10)
        if (game == Game.ROVER && position >= 4 + level * 2) {
            advance(true, "Course cleared!")
            position = 0
        }
    }

    fun interact() {
        if (done) return
        val aligned = position == bay && heading == 0
        when (game) {
            Game.SCOUT -> if (aligned) advance(true, "Marker found!") else feedback = "Center the requested marker"
            Game.PIT -> if (aligned) {
                advance(true, "Clean lift!")
                position = 0
            } else feedback = "Align in the lit bay first"
            Game.CARGO -> {
                if (!carrying && position == 0 && heading == 0) {
                    carrying = true
                    feedback = "Cargo loaded"
                } else if (carrying && aligned) {
                    carrying = false
                    advance(true, "Delivery complete!")
                } else feedback = if (carrying) "Line up in the requested bay" else "Load at space 0"
            }
            Game.TOWER -> if (stack.size == cubes) {
                inspected = stack == tower
                advance(inspected, if (inspected) "Tower verified!" else "Check the order")
                stack.clear()
            }
            else -> Unit
        }
    }

    fun robotFinished() {
        if (game == Game.DASH && !done) advance(false, "Cozmo reached the finish")
    }

    fun inspectTower(visible: List<Int>) {
        if (game != Game.TOWER || done) return
        if (visible.size != cubes) {
            feedback = "Bring all cube markers into view"
            return
        }
        advance(visible == tower, if (visible == tower) "Tower verified!" else "Check the order")
    }

    fun physicalMarker(markers: Set<Int>): Boolean {
        if (done || game !in setOf(Game.SCOUT, Game.PIT, Game.CARGO)) return false
        val destination = if (game == Game.CARGO && !carrying) 0 else bay
        if (destination !in markers) {
            feedback = "Center marker $destination in the camera"
            return false
        }
        if (game == Game.CARGO && !carrying) {
            carrying = true
            feedback = "Cargo loaded"
        } else {
            carrying = false
            advance(true, when (game) {
                Game.SCOUT -> "Marker found!"
                Game.PIT -> "Bay reached!"
                else -> "Delivery complete!"
            })
        }
        return true
    }

    private var lastFinishDistance = 0f
    fun roverDistance(distance: Float): Boolean {
        if (done || distance - lastFinishDistance < 120 + 40 * level) return false
        lastFinishDistance = distance
        advance(true, "Course checkpoint!")
        return true
    }

    fun submit(steps: List<Gesture>) {
        if (game != Game.DIRECTOR || done) return
        advance(steps == routine, if (steps == routine) "Great performance!" else "Try that sequence again")
    }
}
