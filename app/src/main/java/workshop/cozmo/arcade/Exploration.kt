package workshop.cozmo.arcade

import android.graphics.Bitmap
import kotlin.math.*

internal data class MotionObservation(val x: Float,val y: Float,val span: Float,val at: Long)
/** Spatial foreground change. Camera movement resets the baseline so driving
 * does not masquerade as a nearby person. Never reports semantic hand identity. */
internal class MotionMonitor {
    @Volatile private var resetPending=false
    fun invalidate() { resetPending=true }
    private var previous: IntArray? = null
    private var settled = 0
    var abruptChange = false; private set
    var nearby: MotionObservation? = null; private set
    fun offer(bitmap: Bitmap, stationary: Boolean = true, at: Long = android.os.SystemClock.elapsedRealtime()) {
        if(resetPending) { resetPending=false;previous=null;settled=0;nearby=null;abruptChange=false }
        val current=IntArray(48*36)
        for(y in 0..35) for(x in 0..47) {
            val p=bitmap.getPixel(x*bitmap.width/48,y*bitmap.height/36)
            current[y*48+x]=(((p shr 16) and 255)*30+((p shr 8) and 255)*59+(p and 255)*11)/100
        }
        val before=previous
        previous=current
        nearby=null;abruptChange=false
        if(before==null || !stationary) { settled=0;return }
        if(++settled<3) return
        val deltas=current.indices.map { current[it]-before[it] }.sorted()
        val illumination=deltas[deltas.size/2]
        val changed=current.indices.filter { abs(current[it]-before[it]-illumination)>24 }
        abruptChange=changed.size>current.size*.35
        if(changed.size !in 35..(current.size*.65).toInt()) return
        val minX=changed.minOf { it%48 };val maxX=changed.maxOf { it%48 }
        val minY=changed.minOf { it/48 };val maxY=changed.maxOf { it/48 }
        if(maxX-minX<4 || maxY-minY<4) return
        nearby=MotionObservation((minX+maxX)/96f,(minY+maxY)/72f,max((maxX-minX)/48f,(maxY-minY)/36f),at)
    }
}
