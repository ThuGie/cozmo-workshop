package workshop.cozmo.arcade

/** Pure, replayable policy. All timestamps use elapsed realtime, never wall time. */
internal enum class ControlOwner { SAFETY, MANUAL, ACTIVITY, AUTONOMY }
internal data class WorldSnapshot(
    val now: Long, val connected: Boolean, val telemetryAt: Long,
    val pickedUp: Boolean = false, val unsafe: Boolean = false,
    val charging: Boolean = false, val onCharger: Boolean = false,
    val faces: Int = 0, val familiar: String? = null, val cubes: Int = 0,
    val tapAt: Long = 0, val trackedCube: Boolean = false, val social: Float = 0f, val excitement: Float = 0f
) {
    val fresh get() = connected && telemetryAt > 0 && now - telemetryAt in 0..299
    val safe get() = fresh && !unsafe && !pickedUp
}
internal data class Needs(val energy: Float = 100f, val play: Float = 100f, val tune: Float = 100f)

internal enum class Behavior(val title: String, val cooldown: Long) {
    CUBE_PLAY("Playing with a cube", 60_000), SONG("Singing to myself", 150_000),
    GREET("Greeting a face", 60_000), CUBE("Noticing a cube", 35_000),
    LOOK("Looking around", 7_000), EXPLORE("Exploring", 16_000),
    INVITE("Would you like to play?", 45_000), REST("Resting", 25_000),
    TAP("Reacting to a cube tap", 2_000), CHARGE("Resting on charger", 30_000)
}
internal class BehaviorPolicy {
    private val last = mutableMapOf<Behavior, Long>()
    private var lastTap = 0L
    private var previous: Behavior? = null
    fun select(world: WorldSnapshot, needs: Needs, movement: Boolean): Behavior? {
        if (!world.safe) return null
        val candidates = mutableListOf<Pair<Behavior, Int>>()
        if (world.charging || world.onCharger) candidates += Behavior.CHARGE to 100
        else {
            if (world.faces > 0) candidates += Behavior.GREET to (70 + (world.social*10).toInt())
            if (world.tapAt > lastTap && world.now - world.tapAt in 0..1000) candidates += Behavior.TAP to 95
            if (world.cubes > 0) candidates += Behavior.CUBE to 35
            if (world.trackedCube && movement && needs.energy > 21 && needs.tune > 27) candidates += Behavior.CUBE_PLAY to (32 + (world.excitement*10).toInt())
            if (needs.play > 50 && needs.energy > 40) candidates += Behavior.SONG to 21
            candidates += Behavior.INVITE to if (needs.play < 60) 40 else 22
            if (needs.energy < 25 || needs.tune < 15) candidates += Behavior.REST to 80
            else if (movement) candidates += Behavior.EXPLORE to 25
            candidates += Behavior.LOOK to 20
        }
        val selected = candidates.filter { (b, _) -> last[b]?.let { world.now - it >= b.cooldown } ?: true }
            .maxByOrNull { (b, score) -> score - if (b == previous) 15 else 0 }?.first ?: return null
        last[selected] = world.now
        if (selected == Behavior.TAP) lastTap = world.tapAt
        previous = selected
        return selected
    }
}
/** An epoch invalidates every pending timeline when control or safety changes. */
internal class ActionLease {
    var epoch: Long = 0; private set
    var owner: ControlOwner = ControlOwner.SAFETY; private set
    fun take(next: ControlOwner): Long { epoch++; owner = next; return epoch }
    fun valid(token: Long, expected: ControlOwner) = token == epoch && owner == expected
}
