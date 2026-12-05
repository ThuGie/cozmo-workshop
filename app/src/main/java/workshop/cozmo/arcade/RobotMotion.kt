package workshop.cozmo.arcade

/** Functional reference limits; activity profiles choose rates below these bounds. */
internal object RobotMotion {
    const val MIN_HEAD=-.436332f
    const val MAX_HEAD=.776672f
    const val MIN_LIFT=32f
    const val MAX_LIFT=92f
    const val MAX_WHEEL_MMPS=200f
    const val TRACK_MM=45f
}
