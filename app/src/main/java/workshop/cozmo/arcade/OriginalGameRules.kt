package workshop.cozmo.arcade

import android.content.Context
import org.json.JSONObject

/** Functional numerical configuration extracted from the supplied 3.6.6 bundles. */
internal class OriginalGameRules(context: Context) {
    private val source=JSONObject(context.assets.open("personality/original-game-rules.json").bufferedReader().use { it.readText() })
    val quick=source.getJSONObject("SpeedTapGameChallenge_Config")
    val memory=source.getJSONObject("MemoryMatchGameChallenge_Config")
    val keepaway=source.getJSONObject("CubePounceGame_Config")
    fun curve(graph: JSONObject,x: Double): Double {
        val keys=graph.getJSONArray("m_Curve")
        val first=keys.getJSONObject(0);val last=keys.getJSONObject(keys.length()-1)
        if(x<=first.getDouble("time")) return first.getDouble("value")
        if(x>=last.getDouble("time")) return last.getDouble("value")
        for(i in 1 until keys.length()) {
            val a=keys.getJSONObject(i-1);val b=keys.getJSONObject(i)
            if(x>b.getDouble("time")) continue
            val duration=b.getDouble("time")-a.getDouble("time")
            val t=(x-a.getDouble("time"))/duration;val t2=t*t;val t3=t2*t
            return (2*t3-3*t2+1)*a.getDouble("value")+(t3-2*t2+t)*duration*a.getDouble("outSlope")+
                (-2*t3+3*t2)*b.getDouble("value")+(t3-t2)*duration*b.getDouble("inSlope")
        }
        return last.getDouble("value")
    }
}
