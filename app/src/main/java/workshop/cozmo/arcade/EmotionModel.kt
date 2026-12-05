package workshop.cozmo.arcade

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.*
import org.json.JSONObject
import org.json.JSONArray
import kotlin.math.*

internal class EmotionModel(context: Context) {
    private val prefs=context.getSharedPreferences("workshop",0)
    private val data = JSONObject(context.assets.open("personality/mood-rules.json").bufferedReader().use { it.readText() })
    private data class DecayNode(val time: Double,val value: Double)
    private val curves=run {
        val graphs=data.getJSONArray("decay")
        (0 until graphs.length()).associate { i ->
            val graph=graphs.getJSONObject(i);val nodes=graph.getJSONArray("nodes")
            graph.getString("emotionType") to (0 until nodes.length()).map { n ->
                nodes.getJSONObject(n).let { DecayNode(it.getDouble("x"),it.getDouble("y")) }
            }
        }
    }
    private val effects=run {
        val events=data.getJSONArray("events")
        (0 until events.length()).associate { i ->
            val event=events.getJSONObject(i);val affectors=event.optJSONArray("emotionAffectors") ?: JSONArray()
            event.getString("name") to (0 until affectors.length()).map { n ->
                affectors.getJSONObject(n).let { it.getString("emotionType") to it.getDouble("value").toFloat() }
            }
        }
    }
    private data class Impulse(val type: String, val value: Float, val at: Long)
    private val impulses = mutableListOf<Impulse>()
    private val last = mutableMapOf<String, Long>()
    var happiness by mutableFloatStateOf(0f); private set
    var calm by mutableFloatStateOf(0f); private set
    var bravery by mutableFloatStateOf(0f); private set
    var social by mutableFloatStateOf(0f); private set
    var confidence by mutableFloatStateOf(0f); private set
    var excitement by mutableFloatStateOf(0f); private set
    init {
        runCatching {
            val state=JSONObject(prefs.getString("emotion-state",null) ?: "{}")
            val offline=(System.currentTimeMillis()-state.optLong("savedAt",0)).coerceIn(0,300001)
            val now=SystemClock.elapsedRealtime()
            val saved=state.optJSONArray("impulses") ?: JSONArray()
            for(i in 0 until minOf(saved.length(),256)) {
                val item=saved.getJSONObject(i)
                val age=item.getLong("age").coerceAtLeast(0)+offline
                val value=item.getDouble("value").toFloat()
                if(age<=300000 && value.isFinite()) impulses+=Impulse(item.getString("type"),value.coerceIn(-1f,1f),now-age)
            }
            val recent=state.optJSONObject("recent") ?: JSONObject()
            for(name in recent.keys()) {
                val age=recent.getLong(name).coerceAtLeast(0)+offline
                if(age<30000) last[name]=now-age
            }
            tick(now)
        }.onFailure { impulses.clear();last.clear() }
    }
    fun save() {
        val now=SystemClock.elapsedRealtime()
        tick(now)
        val saved=JSONArray()
        impulses.takeLast(256).forEach { saved.put(JSONObject().put("type",it.type).put("value",it.value).put("age",(now-it.at).coerceAtLeast(0))) }
        val recent=JSONObject()
        last.filterValues { now-it<30000 }.forEach { (name,at) -> recent.put(name,(now-at).coerceAtLeast(0)) }
        prefs.edit().putString("emotion-state",JSONObject().put("version",1).put("savedAt",System.currentTimeMillis())
            .put("impulses",saved).put("recent",recent).toString()).apply()
    }
    fun event(name: String) {
        val now = SystemClock.elapsedRealtime()
        val penalty = last[name]?.let { ((now-it)/30000f).coerceIn(0f,1f) } ?: 1f
        last[name]=now
        for((type,value) in effects[name].orEmpty()) impulses+=Impulse(type,value*penalty,now)
        tick(now)
    }
    fun tick(now: Long) {
        fun decay(type: String,age: Double): Double {
            val nodes=curves[type] ?: curves["default"] ?: return 0.0
            for(i in 1 until nodes.size) {
                val a=nodes[i-1];val b=nodes[i]
                if(age<=b.time) {
                    val f=((age-a.time)/(b.time-a.time)).coerceIn(0.0,1.0)
                    return a.value+(b.value-a.value)*f
                }
            }
            return nodes.lastOrNull()?.value ?: 0.0
        }
        impulses.removeAll { now-it.at>300_000 }
        fun value(type: String)=impulses.filter { it.type==type }.sumOf { it.value*decay(type,(now-it.at)/1000.0) }.toFloat().coerceIn(-1f,1f)
        happiness=value("Happy");calm=value("Calm");bravery=value("Brave")
        social=value("Social");confidence=value("Confident");excitement=value("Excited")
    }
}
