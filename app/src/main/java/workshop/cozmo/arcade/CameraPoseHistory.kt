package workshop.cozmo.arcade

import kotlin.math.*

/** Match the robot clock when possible; stationary history is an explicit fallback. */
internal class CameraPoseHistory {
    private data class Sample(val tick: Long,val pose: CameraRobotPose,val stopped: Boolean)
    var matchMode="Waiting for robot states";private set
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
        samples.addLast(Sample(tick,CameraRobotPose(state.x,state.y,state.heading,state.headAngle,state.pitch,at),!state.pickedUp && !state.falling && !state.unsafe && abs(state.leftWheel)<3 && abs(state.rightWheel)<3 &&
            abs(state.gyroX)<.1f && abs(state.gyroY)<.1f && abs(state.gyroZ)<.1f))
        while(samples.size>96 || samples.peekFirst()?.let { at-it.pose.at>3000 }==true) samples.removeFirst()
    }
    fun at(tick: Long): CameraRobotPose? {
        match(tick)?.let { return it }
        // Firmware image/state fields can use different timestamp units. Accept
        // a conversion only when it actually lands in the measured state history.
        if(tick>0) {
            match(tick/1000)?.let { matchMode="Robot clock (image microseconds)";return it }
            match((tick*1000) and 0xffffffffL)?.let { matchMode="Robot clock (state microseconds)";return it }
        }
        matchMode="Image clock has no adjacent robot state"
        return null
    }
    private fun match(tick: Long): CameraRobotPose? {
        matchMode="Image clock has no adjacent robot state"
        if(samples.size<2) return null
        val values=samples.toList()
        val before=values.lastOrNull { delta(tick,it.tick)>=0 }
        val after=values.firstOrNull { delta(it.tick,tick)>=0 }
        if(before!=null && after!=null) {
            val ticks=delta(after.tick,before.tick)
            if(ticks==0L) { matchMode="Robot clock";return before.pose }
            val amount=(delta(tick,before.tick).toDouble()/ticks).coerceIn(0.0,1.0)
            val a=before.pose;val b=after.pose
            fun interpolate(x: Float,y: Float)=(x+(y-x)*amount).toFloat()
            val angle=atan2(sin((b.heading-a.heading).toDouble()),cos((b.heading-a.heading).toDouble()))
            matchMode="Robot clock interpolation"
            return CameraRobotPose(interpolate(a.x,b.x),interpolate(a.y,b.y),(a.heading+angle*amount).toFloat(),
                interpolate(a.headAngle,b.headAngle),interpolate(a.pitch,b.pitch),(a.at+(b.at-a.at)*amount).toLong())
        }
        // A frame just newer than the latest state may use that adjacent sample.
        // Never attach an old queued frame to the current robot position.
        val nearest=if(before!=null) values.takeLast(2) else values.take(2)
        val interval=delta(nearest[1].tick,nearest[0].tick)
        val pose=before ?: after ?: return null
        return pose.pose.takeIf { interval>0 && abs(delta(tick,pose.tick))<=interval }?.also { matchMode="Adjacent robot clock sample" }
    }
    fun stationary(arrivedAt: Long,completedAt: Long): CameraRobotPose? {
        if(completedAt-arrivedAt !in 0..150) return null
        val latest=samples.peekLast() ?: return null
        if(completedAt-latest.pose.at !in 0..100) return null
        val history=samples.filter { arrivedAt-it.pose.at in 0..800 }
        if(history.size<8 || history.last().pose.at-history.first().pose.at<600) return null
        val p=latest.pose
        if(history.any { !it.stopped || hypot(it.pose.x-p.x,it.pose.y-p.y)>1.5 ||
            abs(atan2(sin((it.pose.heading-p.heading).toDouble()),cos((it.pose.heading-p.heading).toDouble())))>.01 ||
            abs(it.pose.headAngle-p.headAngle)>.015 || abs(it.pose.pitch-p.pitch)>.015 }) return null
        matchMode="Stationary robot history (camera clock differs)"
        return p.copy(at=arrivedAt)
    }
}
