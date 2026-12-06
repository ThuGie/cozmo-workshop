package workshop.cozmo.arcade

import android.graphics.Bitmap
import kotlin.math.*

/** Detect textured views staying fixed while wheel odometry claims translation.
 * This is a conservative slip/stall signal, not a general obstacle detector. */
internal class VisualProgress {
    @Volatile private var resetPending=false
    fun invalidate() { resetPending=true }
    private var pixels: IntArray?=null
    private var pose: CameraRobotPose?=null
    private var evidence=0
    @Volatile var disagreementAt=0L;private set
    fun clear() { pixels=null;pose=null;evidence=0;disagreementAt=0L }
    fun offer(bitmap: Bitmap,current: CameraRobotPose?,moving: Boolean,at: Long) {
        if(resetPending) { resetPending=false;clear() }
        if(current==null || !moving) { pixels=null;pose=null;evidence=0;return }
        val frame=IntArray(48*36) { i ->
            val p=bitmap.getPixel((i%48)*bitmap.width/48,(i/48)*bitmap.height/36)
            (((p shr 16) and 255)*30+((p shr 8) and 255)*59+(p and 255)*11)/100
        }
        val before=pixels;val origin=pose
        if(before==null || origin==null) { pixels=frame;pose=current;return }
        val yaw=atan2(sin((current.heading-origin.heading).toDouble()),cos((current.heading-origin.heading).toDouble()))
        if(at-origin.at>1000 || abs(yaw)>.035 || abs(current.headAngle-origin.headAngle)>.025 || abs(current.pitch-origin.pitch)>.025) {
            pixels=frame;pose=current;evidence=0;return
        }
        if(hypot(current.x-origin.x,current.y-origin.y)<18) return
        val delta=frame.indices.map { frame[it]-before[it] }.sorted()
        val illumination=delta[delta.size/2]
        val change=frame.indices.map { abs(frame[it]-before[it]-illumination) }.average()
        val mean=before.average()
        val texture=sqrt(before.map { (it-mean)*(it-mean) }.average())
        evidence=if(texture>10 && change<2.0 || texture<=10 && change<.5 && current.headAngle>-.2f) evidence+1 else 0
        if(evidence>=2) disagreementAt=at
        pixels=frame;pose=current
    }
}
