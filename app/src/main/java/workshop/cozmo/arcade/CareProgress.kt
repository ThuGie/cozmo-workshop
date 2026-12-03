package workshop.cozmo.arcade

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.*
import org.json.JSONObject

/** Numeric action/decay rules derived from the supplied 3.6.6 configuration. */
internal class CareProgress(context: Context) {
    private val prefs = context.getSharedPreferences("workshop", 0)
    private val rules = JSONObject(context.assets.open("personality/care-rules.json").bufferedReader().use { it.readText() })
    private val events = rules.getJSONArray("actions")
    private val lastAction = mutableMapOf<String, Long>()
    var needs by mutableStateOf(Needs(prefs.getFloat("needs-energy", 100f), prefs.getFloat("needs-play", 100f), prefs.getFloat("needs-tune", 100f))); private set
    var sparks by mutableIntStateOf(prefs.getInt("sparks", 5)); private set
    var boxes by mutableIntStateOf(prefs.getInt("bonus-boxes", 0)); private set
    var tokens by mutableIntStateOf(prefs.getInt("care-tokens", 0)); private set
    var unlocked by mutableStateOf(prefs.getStringSet("unlocked", null)?.toSet() ?: run {
        val a = rules.getJSONArray("defaultUnlocks"); (0 until a.length()).map { a.getString(it) }.toSet()
    }); private set
    private var fullUntil = longArrayOf(prefs.getLong("full-energy", 0), prefs.getLong("full-play", 0), prefs.getLong("full-tune", 0))
    fun elapsed(seconds: Float, connected: Boolean = true) {
        if (seconds <= 0) return
        val now = System.currentTimeMillis()
        fun decay(value: Float, type: String, slot: Int): Float {
            if (now < fullUntil[slot]) return value
            val rates = rules.getJSONObject("decay").getJSONArray((if (connected) "Connected" else "Unconnected") + "DecayRates" + type)
            var rate = 0.0
            for (i in 0 until rates.length()) {
                val r = rates.getJSONObject(i)
                if (value / 100 >= r.getDouble("Threshold")) { rate = r.getDouble("DecayPerMinute"); break }
            }
            return (value - rate * 100 * seconds / 60).toFloat().coerceIn(3f, 100f)
        }
        needs = Needs(decay(needs.energy, "Energy", 0), decay(needs.play, "Play", 1), decay(needs.tune, "Repair", 2))
    }
    init {
        val saved = prefs.getLong("care-saved-at", System.currentTimeMillis())
        elapsed(((System.currentTimeMillis() - saved).coerceIn(0, 30L * 86400_000) / 1000f), false)
    }
    fun apply(action: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        val r = (0 until events.length()).map { events.getJSONObject(it) }.firstOrNull { it.getString("actionId") == action } ?: return false
        if (lastAction[action]?.let { now - it < r.getLong("cooldownSecs") * 1000 } == true) return false
        lastAction[action] = now
        val before = listOf(needs.energy, needs.play, needs.tune)
        needs = Needs((needs.energy + r.getDouble("energyDelta") * 100).toFloat().coerceIn(3f, 100f),
            (needs.play + r.getDouble("playDelta") * 100).toFloat().coerceIn(3f, 100f),
            (needs.tune + r.getDouble("repairDelta") * 100).toFloat().coerceIn(3f, 100f))
        val after = listOf(needs.energy, needs.play, needs.tune)
        for (i in 0..2) if (before[i] < 99 && after[i] >= 99) {
            fullUntil[i] = System.currentTimeMillis() + 1200_000
            tokens++
        }
        if (tokens >= 3) { tokens -= 3; boxes++ }
        if (r.optInt("freeplaySparksRewardWeight") > 0) sparks = (sparks + 1).coerceAtMost(999)
        save()
        return true
    }
    fun spend(cost: Int): Boolean {
        require(cost >= 0)
        if (sparks < cost) return false
        sparks -= cost; save(); return true
    }
    fun openBox() {
        if (boxes == 0) return
        boxes--; sparks = (sparks + 5).coerceAtMost(999)
        val songs = Song.entries.map { it.unlockKey }.filter { it !in unlocked }
        songs.firstOrNull()?.let { unlocked = unlocked + it }
        save()
    }
    fun save() {
        prefs.edit().putInt("state-version", 2).putFloat("needs-energy", needs.energy).putFloat("needs-play", needs.play)
            .putFloat("needs-tune", needs.tune).putInt("sparks", sparks).putInt("bonus-boxes", boxes)
            .putInt("care-tokens", tokens).putStringSet("unlocked", unlocked)
            .putLong("care-saved-at", System.currentTimeMillis()).putLong("full-energy", fullUntil[0])
            .putLong("full-play", fullUntil[1]).putLong("full-tune", fullUntil[2]).apply()
    }
}
