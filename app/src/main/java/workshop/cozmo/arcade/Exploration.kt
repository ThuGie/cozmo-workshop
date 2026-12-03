package workshop.cozmo.arcade
import android.graphics.Bitmap
import kotlin.math.*
/** Image change is a conservative interruption cue, never a metric depth sensor. */
internal class MotionMonitor {
    private var previous: IntArray? = null
    var abruptChange = false; private set
    fun offer(bitmap: Bitmap) {
        val current=IntArray(32*24)
        for(y in 0..23) for(x in 0..31) {
            val p=bitmap.getPixel(x*bitmap.width/32,y*bitmap.height/24)
            current[y*32+x]=(((p shr 16) and 255)*30+((p shr 8) and 255)*59+(p and 255)*11)/100
        }
        val before=previous
        abruptChange=before!=null && (8..23).sumOf { y -> (8..23).count { x -> abs(current[y*32+x]-before[y*32+x])>45 } }>100
        previous=current
    }
}
