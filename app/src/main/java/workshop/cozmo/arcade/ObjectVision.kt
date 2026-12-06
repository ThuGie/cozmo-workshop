package workshop.cozmo.arcade

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector

/** Image-normalized bounds from an actual detector, never whole-image labels. */
internal data class SeenObject(val label: String,val confidence: Float,val left: Float,val top: Float,
    val right: Float,val bottom: Float,val at: Long)

internal class ObjectVision(private val context: Context): AutoCloseable {
    private var detector: ObjectDetector?=null
    private var retryAt=0L
    @Volatile var status="Waiting for object vision";private set
    fun scan(bitmap: Bitmap,at: Long): List<SeenObject> {
        if(SystemClock.elapsedRealtime()<retryAt) return emptyList()
        return try {
            val model=detector ?: ObjectDetector.createFromOptions(context,
                ObjectDetector.ObjectDetectorOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("vision/efficientdet_lite2.tflite").build())
                    .setRunningMode(RunningMode.IMAGE).setScoreThreshold(.43f).setMaxResults(10).build()).also { detector=it }
            val image=BitmapImageBuilder(bitmap.copy(Bitmap.Config.ARGB_8888,false)).build()
            val found=try { model.detect(image) } finally { image.close() }
            val objects=found.detections().mapNotNull { detection ->
                val category=detection.categories().maxByOrNull { it.score() } ?: return@mapNotNull null
                val box=detection.boundingBox()
                if(box.width()<=0 || box.height()<=0 || category.categoryName() in setOf("","???")) return@mapNotNull null
                SeenObject(category.categoryName(),category.score(),(box.left/bitmap.width).coerceIn(0f,1f),
                    (box.top/bitmap.height).coerceIn(0f,1f),(box.right/bitmap.width).coerceIn(0f,1f),
                    (box.bottom/bitmap.height).coerceIn(0f,1f),at)
            }
            status="Object vision ready · ${objects.size} seen"
            objects
        } catch(failure: Exception) {
            status="Object vision retrying: ${failure.javaClass.simpleName}"
            runCatching { detector?.close() };detector=null;retryAt=SystemClock.elapsedRealtime()+5000
            android.util.Log.w("CozmoVision",status,failure);emptyList()
        } catch(failure: LinkageError) {
            status="Object vision unavailable on this device";retryAt=Long.MAX_VALUE;emptyList()
        }
    }
    override fun close() { detector?.close();detector=null }
}
