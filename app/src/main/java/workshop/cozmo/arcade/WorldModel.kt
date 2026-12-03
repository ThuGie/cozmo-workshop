package workshop.cozmo.arcade

internal data class CameraCalibration(val fx: Double, val fy: Double, val cx: Double, val cy: Double) {
    companion object {
        fun fromFactory(values: FloatArray): CameraCalibration? {
            if (values.size < 4 || values.take(4).any { !it.isFinite() } || values[0] <= 0 || values[1] <= 0) return null
            return CameraCalibration(values[0].toDouble(), values[1].toDouble(), values[2].toDouble(), values[3].toDouble())
        }
    }
}
internal data class CubeMotion(val objectId: Int, val moving: Boolean, val x: Float, val y: Float, val z: Float, val at: Long)
internal data class FaceTrack(val x: Float, val y: Float, val width: Float, val name: String? = null)
internal data class CubePose(val cubeId: Int, val rightMm: Double, val forwardMm: Double,
    val yaw: Double, val confidence: Double, val at: Long, val downMm: Double = 0.0)
internal sealed interface ObservationEvent {
    val at: Long
    data class PickedUp(override val at: Long): ObservationEvent
    data class PlacedDown(override val at: Long): ObservationEvent
    data class CubeMoved(val cube: Int, override val at: Long): ObservationEvent
    data class LocalizationLost(override val at: Long): ObservationEvent
}
internal class LocalWorld {
    var generation = 0L; private set
    private val poses = mutableMapOf<Int, CubePose>()
    fun invalidate() { generation++; poses.clear() }
    fun observe(pose: CubePose) { if (pose.confidence >= 0.75) poses[pose.cubeId] = pose }
    fun cube(id: Int, now: Long) = poses[id]?.takeIf { now - it.at in 0..499 }
}

internal sealed interface ActionOutcome {
    data class Completed(val activity: String): ActionOutcome
    data class Failed(val activity: String, val reason: String): ActionOutcome
    data class Cancelled(val activity: String): ActionOutcome
}
