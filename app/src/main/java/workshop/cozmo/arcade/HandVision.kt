package workshop.cozmo.arcade

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import kotlin.math.*

internal enum class HandGesture { OPEN_PALM, FIST, POINT, VICTORY, OTHER }
internal data class HandObservation(val x: Float, val y: Float, val span: Float,
    val gesture: HandGesture, val at: Long)
/** CPU-only bundled model; no phone camera, network or cloud service is used. */
internal class HandVision(private val context: Context): AutoCloseable {
    private var model: HandLandmarker? = null
    private var retryAt = 0L
    private var videoTimestamp=0L
    @Volatile var available=false;private set
    var status = "Loading hand vision"; private set
    fun scan(bitmap: Bitmap, at: Long): List<HandObservation> {
        if(android.os.SystemClock.elapsedRealtime()<retryAt) { available=false;return emptyList() }
        return try {
            val detector = model ?: HandLandmarker.createFromOptions(context,
                HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("vision/hand_landmarker.task").build())
                    .setRunningMode(RunningMode.VIDEO).setNumHands(2)
                    .setMinHandDetectionConfidence(0.3f).setMinHandPresenceConfidence(0.35f).setMinTrackingConfidence(0.35f).build()).also { model=it }
            // MPImage owns its bitmap and releases it on close. Keep the shared camera frame intact.
            val image=BitmapImageBuilder(bitmap.copy(Bitmap.Config.ARGB_8888,false)).build()
            // Pose interpolation may give adjacent images the same host millisecond.
            // MediaPipe still needs a strictly increasing internal video clock.
            videoTimestamp=maxOf(at,videoTimestamp+1)
            val result=try { detector.detectForVideo(image,videoTimestamp) } finally { image.close() }
            available=true
            status="Hand tracking ready · ${result.landmarks().size} seen"
            result.landmarks().mapNotNull { points ->
                if(points.size!=21) return@mapNotNull null
                fun distance(a: Int,b: Int)=hypot(points[a].x()-points[b].x(),points[a].y()-points[b].y())
                val extended=listOf(8 to 6,12 to 10,16 to 14,20 to 18).map { (tip,joint) -> distance(tip,0)>distance(joint,0)*1.12f }
                val fingers=extended.count { it }
                val gesture=when {
                    fingers>=4 -> HandGesture.OPEN_PALM
                    fingers==0 -> HandGesture.FIST
                    extended[0] && extended[1] && fingers==2 -> HandGesture.VICTORY
                    extended[0] && fingers==1 -> HandGesture.POINT
                    else -> HandGesture.OTHER
                }
                val minX=points.minOf { it.x() };val maxX=points.maxOf { it.x() }
                val minY=points.minOf { it.y() };val maxY=points.maxOf { it.y() }
                HandObservation((minX+maxX)/2,(minY+maxY)/2,max(maxX-minX,maxY-minY),gesture,at)
            }
        } catch(failure: Exception) {
            available=false
            status="Hand vision retrying: ${failure.javaClass.simpleName}: ${failure.message.orEmpty().take(160)}"
            android.util.Log.w("CozmoVision",status,failure)
            runCatching { model?.close() };model=null;videoTimestamp=0L
            retryAt=android.os.SystemClock.elapsedRealtime()+5000
            emptyList()
        } catch(failure: LinkageError) {
            available=false
            status="Hand vision unavailable on this device";retryAt=Long.MAX_VALUE;emptyList()
        }
    }
    override fun close() { available=false;model?.close();model=null }
}
