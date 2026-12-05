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
        val started=now-(seconds*1000).toLong()
        fun decay(value: Float,type: String,slot: Int): Float {
            var remaining=((now-maxOf(started,fullUntil[slot])).coerceAtLeast(0)/1000.0)
            if(remaining<=0) return value
            val rates=rules.getJSONObject("decay").getJSONArray((if(connected) "Connected" else "Unconnected")+"DecayRates"+type)
            var amount=value/100.0
            // Integrate each configured band separately. An offline interval can
            // cross several thresholds, including the unconnected decay floor.
            for(i in 0 until rates.length()) {
                val band=rates.getJSONObject(i)
                val threshold=band.getDouble("Threshold").coerceAtLeast(.03)
                val rate=band.getDouble("DecayPerMinute")/60
                if(amount<threshold || rate<=0) continue
                val timeToBoundary=(amount-threshold)/rate
                val used=minOf(remaining,timeToBoundary)
                amount-=used*rate
                remaining-=used
                if(remaining<=0) break
            }
            return (amount*100).toFloat().coerceIn(3f,100f)
        }
        needs = Needs(decay(needs.energy, "Energy", 0), decay(needs.play, "Play", 1), decay(needs.tune, "Repair", 2))
    }
    init {
        val saved = prefs.getLong("care-saved-at", System.currentTimeMillis())
        elapsed(((System.currentTimeMillis() - saved).coerceIn(0, 30L * 86400_000) / 1000f), false)
    }
    fun apply(action: String, freeplay: Boolean = false): Boolean {
        val now = SystemClock.elapsedRealtime()
        val r = (0 until events.length()).map { events.getJSONObject(it) }.firstOrNull { it.getString("actionId") == action } ?: return false
        val cooldown=r.getLong("cooldownSecs")*1000
        val wall=System.currentTimeMillis()
        val saved=prefs.getLong("care-action-$action",0)
        if(lastAction[action]?.let { now-it<cooldown }==true) return false
        if(lastAction[action]==null && saved>0 && wall-saved<cooldown) {
            if(wall<saved) prefs.edit().putLong("care-action-$action",wall).apply()
            return false
        }
        lastAction[action] = now
        prefs.edit().putLong("care-action-$action",wall).apply()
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
        if (freeplay && r.optInt("freeplaySparksRewardWeight") > 0) sparks = (sparks + 1).coerceAtMost(999)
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
