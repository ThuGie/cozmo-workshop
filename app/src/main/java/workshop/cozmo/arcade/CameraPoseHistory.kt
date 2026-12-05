package workshop.cozmo.arcade

import kotlin.math.*

/** Robot/image timestamps share a clock; interpolation does not assume its tick unit. */
internal class CameraPoseHistory {
    private data class Sample(val tick: Long,val pose: CameraRobotPose)
    private val samples=java.util.ArrayDeque<Sample>()
    private var frame: Pair<Int,Int>?=null
    private fun delta(a: Long,b: Long)=(a-b).toInt().toLong()
    fun clear() { samples.clear();frame=null }
    fun add(tick: Long,state: Telemetry,at: Long) {
        val current=state.poseFrame to state.poseOrigin
        if(frame!=null && frame!=current) samples.clear()
        frame=current
        val previous=samples.peekLast()
        if(previous!=null && delta(tick,previous.tick)<=0) return
        samples.addLast(Sample(tick,CameraRobotPose(state.x,state.y,state.heading,state.headAngle,state.pitch,at)))
        while(samples.size>96 || samples.peekFirst()?.let { at-it.pose.at>3000 }==true) samples.removeFirst()
    }
    fun at(tick: Long): CameraRobotPose? {
        if(samples.size<2) return null
        val values=samples.toList()
        val before=values.lastOrNull { delta(tick,it.tick)>=0 }
        val after=values.firstOrNull { delta(it.tick,tick)>=0 }
        if(before!=null && after!=null) {
            val ticks=delta(after.tick,before.tick)
            if(ticks==0L) return before.pose
            val amount=(delta(tick,before.tick).toDouble()/ticks).coerceIn(0.0,1.0)
            val a=before.pose;val b=after.pose
            fun interpolate(x: Float,y: Float)=(x+(y-x)*amount).toFloat()
            val angle=atan2(sin((b.heading-a.heading).toDouble()),cos((b.heading-a.heading).toDouble()))
            return CameraRobotPose(interpolate(a.x,b.x),interpolate(a.y,b.y),(a.heading+angle*amount).toFloat(),
                interpolate(a.headAngle,b.headAngle),interpolate(a.pitch,b.pitch),(a.at+(b.at-a.at)*amount).toLong())
        }
        // A frame just newer than the latest state may use that adjacent sample.
        // Never attach an old queued frame to the current robot position.
        val nearest=if(before!=null) values.takeLast(2) else values.take(2)
        val interval=delta(nearest[1].tick,nearest[0].tick)
        val pose=before ?: after ?: return null
        return pose.pose.takeIf { interval>0 && abs(delta(tick,pose.tick))<=interval }
    }
}
