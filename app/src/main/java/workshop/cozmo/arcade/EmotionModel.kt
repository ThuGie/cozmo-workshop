package workshop.cozmo.arcade

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.*
import org.json.JSONObject
import kotlin.math.*

internal class EmotionModel(context: Context) {
    private val data = JSONObject(context.assets.open("personality/mood-rules.json").bufferedReader().use { it.readText() })
    private data class Impulse(val type: String, val value: Float, val at: Long)
    private val impulses = mutableListOf<Impulse>()
    private val last = mutableMapOf<String, Long>()
    var social by mutableFloatStateOf(0f); private set
    var confidence by mutableFloatStateOf(0f); private set
    var excitement by mutableFloatStateOf(0f); private set
    fun event(name: String) {
        val now = SystemClock.elapsedRealtime()
        val penalty = last[name]?.let { ((now-it)/30000f).coerceIn(0f,1f) } ?: 1f
        last[name]=now
        val events=data.getJSONArray("events")
        for (i in 0 until events.length()) {
            val e=events.getJSONObject(i)
            if (e.getString("name")!=name) continue
            val a=e.optJSONArray("emotionAffectors") ?: continue
            for (j in 0 until a.length()) {
                val effect=a.getJSONObject(j)
                impulses+=Impulse(effect.getString("emotionType"),effect.getDouble("value").toFloat()*penalty,now)
            }
        }
        tick(now)
    }
    fun tick(now: Long) {
        val graphs=data.getJSONArray("decay")
        fun decay(type: String, age: Double): Double {
            val graph=(0 until graphs.length()).map { graphs.getJSONObject(it) }.firstOrNull { it.getString("emotionType")==type }
                ?: (0 until graphs.length()).map { graphs.getJSONObject(it) }.firstOrNull { it.getString("emotionType")=="default" }
                ?: return 0.0
            val nodes=graph.getJSONArray("nodes")
            for (i in 1 until nodes.length()) {
                val a=nodes.getJSONObject(i-1);val b=nodes.getJSONObject(i)
                if (age<=b.getDouble("x")) {
                    val f=((age-a.getDouble("x"))/(b.getDouble("x")-a.getDouble("x"))).coerceIn(0.0,1.0)
                    return a.getDouble("y")+(b.getDouble("y")-a.getDouble("y"))*f
                }
            }
            return nodes.getJSONObject(nodes.length()-1).getDouble("y")
        }
        impulses.removeAll { now-it.at>300_000 }
        fun value(type: String)=impulses.filter { it.type==type }.sumOf { it.value*decay(type,(now-it.at)/1000.0) }.toFloat().coerceIn(-1f,1f)
        social=value("Social");confidence=value("Confident");excitement=value("Excited")
    }
}
