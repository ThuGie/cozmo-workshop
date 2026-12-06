package workshop.cozmo.arcade

/** Pure, replayable policy. All timestamps use elapsed realtime, never wall time. */
internal enum class ControlOwner { SAFETY, MANUAL, ACTIVITY, AUTONOMY }
internal data class WorldSnapshot(
    val now: Long, val connected: Boolean, val telemetryAt: Long,
    val pickedUp: Boolean = false, val unsafe: Boolean = false,
    val charging: Boolean = false, val onCharger: Boolean = false,
    val faces: Int = 0, val familiar: String? = null, val cubes: Int = 0,
    val tapAt: Long = 0, val trackedCube: Boolean = false, val social: Float = 0f, val excitement: Float = 0f, val hand: Boolean = false, val unidentified: Boolean = false, val rememberedCube: Boolean = false, val carryingCube: Boolean = false, val bored: Boolean = false, val pet: PetKind? = null, val movingCube: Boolean=false, val nearbyMotion: Boolean=false, val navigationReady: Boolean=false,val cubeSearchReady: Boolean=true
) {
    val fresh get() = connected && telemetryAt > 0 && now - telemetryAt in 0..299
    val safe get() = fresh && !unsafe && !pickedUp
}
internal data class Needs(val energy: Float = 100f, val play: Float = 100f, val tune: Float = 100f)

internal enum class Behavior(val title: String, val cooldown: Long) {
    PEEKABOO("Playing peekaboo",300000), GUARD("Guarding my cube",300000),
    MOTION("Noticing movement",12000), POUNCE("Pouncing on a moving cube",30000), PET("Reacting to a pet", 90000), BORED("Looking for company", 120000), PLACE_CUBE("Putting my cube down", 15000), SEEK_CUBE("Looking for my cube", 10000), STRETCH("Stretching", 30000), HAND("Playing with your hand", 8000), IDENTIFY("Finding my cubes", 30000),
    CUBE_PLAY("Playing with a cube", 18_000), SONG("Singing to myself", 150_000),
    GREET("Greeting a face", 60_000), CUBE("Noticing a cube", 35_000),
    LOOK("Looking around", 12_000), EXPLORE("Exploring", 5_000),
    INVITE("Would you like to play?", 45_000), REST("Resting", 25_000),
    TAP("Reacting to a cube tap", 8_000), CHARGE("Resting on charger", 30_000)
}
internal class BehaviorPolicy {
    private var placementDispatch=false
    fun placed() { placementDispatch=true }
    private var nextSong=0L
    // Keep an ordinary activity together across decisions. A new sensor event
    // or an unavailable action can always take priority over continuity.
    private var ordinaryActivity=""
    private var ordinaryUntil=0L
    private fun activityOf(behavior: Behavior)=when(behavior) {
        Behavior.GREET,Behavior.PEEKABOO -> "Socialize"
        Behavior.CUBE_PLAY,Behavior.GUARD,Behavior.CUBE -> "PlayAlone"
        Behavior.EXPLORE,Behavior.SEEK_CUBE,Behavior.LOOK -> "Hiking"
        Behavior.INVITE -> "PlayWithHumans"
        Behavior.SONG -> "Singing"
        else -> ""
    }
    private fun songDelay(play: Float): Long {
        val fraction=(play/100f).coerceIn(0f,1f)
        val base=when {
            fraction<.2f -> 1500-1500*fraction
            fraction<.8f -> 1200-500*(fraction-.2f)
            else -> 900-1500*(fraction-.8f)
        }
        return (base*1000).toLong()+kotlin.random.Random.nextLong(900001)
    }
    private val last = mutableMapOf<Behavior, Long>()
    private val deferredUntil = mutableMapOf<Behavior, Long>()
    fun reconsider(behavior: Behavior) { last.remove(behavior) }
    fun defer(behavior: Behavior, until: Long) { deferredUntil[behavior]=until }
    fun available(behavior: Behavior,now: Long)=now>=(deferredUntil[behavior] ?: 0L) &&
        (last[behavior]?.let { now-it>=behavior.cooldown } ?: true)
    var explanation="Waiting for a session";private set
    private var lastTap = 0L
    private var previous: Behavior? = null
    fun select(world: WorldSnapshot, needs: Needs, movement: Boolean, preference: Behavior?=null): Behavior? {
        if(!world.safe) {
            explanation=when { !world.connected->"Disconnected";!world.fresh->"Robot state is stale";world.pickedUp->"Picked up";else->"Safety sensor active" }
            return null
        }
        val candidates = mutableListOf<Pair<Behavior, Int>>()
        val moving=movement && world.navigationReady
        if(nextSong==0L) nextSong=world.now+songDelay(needs.play)
        if (world.charging || world.onCharger) candidates += Behavior.CHARGE to 100
        else if(world.carryingCube) {
            if(moving) candidates += Behavior.PLACE_CUBE to 120
            candidates += Behavior.LOOK to 20
        } else {
            if (world.unidentified && !world.trackedCube) candidates += Behavior.IDENTIFY to 65
            if(world.pet!=null) candidates += Behavior.PET to 74
            if(world.nearbyMotion && !world.movingCube && !world.hand && world.pet==null) candidates += Behavior.MOTION to 31
            if (world.hand) candidates += Behavior.HAND to 110
            if (world.faces > 0) candidates += Behavior.GREET to (70 + (world.social*10).toInt())
            if(world.faces>0 && world.social<=.3f && last.containsKey(Behavior.GREET))
                candidates += Behavior.PEEKABOO to 46
            if (world.tapAt > lastTap && world.now - world.tapAt in 0..1000) candidates += Behavior.TAP to 95
            if(world.cubes>0 && !world.trackedCube && (world.cubeSearchReady || world.rememberedCube) && moving && needs.energy>3.1 && needs.tune>3.1)
                candidates += Behavior.SEEK_CUBE to if(world.rememberedCube) 69 else 68
            if(world.movingCube && world.trackedCube && moving && needs.energy>25 && needs.tune>27) candidates += Behavior.POUNCE to 57
            if (world.trackedCube) candidates += Behavior.CUBE to 35
            if(moving && world.trackedCube && last.containsKey(Behavior.CUBE_PLAY) && needs.energy>25)
                candidates += Behavior.GUARD to 49
            if (world.trackedCube && moving && needs.energy > 3.1 && needs.tune > 3.1) candidates += Behavior.CUBE_PLAY to (48 + (world.excitement*10).toInt())
            if(world.bored && needs.energy>25) candidates += Behavior.BORED to 26
            if (needs.energy>25) candidates += Behavior.STRETCH to 28
            if (world.now>=nextSong && needs.energy>25) candidates += Behavior.SONG to 58
            candidates += Behavior.INVITE to if (needs.play < 60) 40 else 22
            if (needs.energy < 25 || needs.tune < 15) candidates += Behavior.REST to 55
            if(moving && needs.energy>3 && needs.tune>3) candidates += Behavior.EXPLORE to if(needs.energy<25 || needs.tune<15) 25 else 30
            candidates += Behavior.LOOK to 20
        }
        val placedChoice=if(placementDispatch && moving && !world.onCharger && !world.charging) {
            placementDispatch=false
            when { world.faces>0 -> Behavior.GREET;world.trackedCube -> Behavior.CUBE_PLAY;else -> Behavior.EXPLORE }
        } else null
        val available=candidates.filter { (b,_) -> available(b,world.now) || b==placedChoice }
        val ranked=available.map { (b,score) ->
            val continuity=if(ordinaryActivity.isNotEmpty() && world.now<ordinaryUntil && activityOf(b)==ordinaryActivity) 8 else 0
            val preferenceBonus=if(b==preference && !world.carryingCube) 16 else 0
            b to (score+continuity+preferenceBonus-if(b==previous) 15 else 0)
        }.sortedByDescending { it.second }
        val selected=placedChoice?.takeIf { choice -> available.any { it.first==choice } } ?: ranked.firstOrNull()?.first
        val limits=buildList {
            if(!movement) add("Movement disabled")
            else if(!world.navigationReady) add("Navigation waiting for calibrated vision")
            if(world.cubes==0) add("No cubes connected")
            else if(!world.trackedCube) add("${world.cubes} cubes on radio; no fresh cube pose")
        }
        explanation=(if(selected==null) "Waiting for activity cooldowns" else "${selected.title}: ${ranked.take(3).joinToString { "${it.first.title} ${it.second}" }}")+
            if(limits.isEmpty()) "" else ". "+limits.joinToString("; ")
        if(selected==null) return null
        val activity=activityOf(selected)
        if(activity.isNotEmpty() && (ordinaryActivity!=activity || world.now>=ordinaryUntil)) {
            ordinaryActivity=activity
            ordinaryUntil=world.now+when(activity) {
                "Socialize" -> 300000L
                "PlayAlone" -> 25000L
                "Hiking" -> 60000L
                "Singing" -> 5000L
                else -> 0L
            }
        }
        if(activity.isNotEmpty()) explanation="$activity · $explanation"
        last[selected] = world.now
        if(selected==Behavior.SONG) nextSong=world.now+songDelay(needs.play)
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
