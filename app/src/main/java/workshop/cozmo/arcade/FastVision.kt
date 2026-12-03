package workshop.cozmo.arcade

import android.graphics.Bitmap
import android.content.Context
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import android.media.FaceDetector
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal data class Detection(val faces: Int = 0, val markers: Set<Int> = emptySet(), val tower: List<Int> = emptyList(), val familiar: List<String> = emptyList(), val measuredAt: Long = 0L, val tracks: List<FaceTrack> = emptyList(), val abruptChange: Boolean = false) {
    val fresh get() = SystemClock.elapsedRealtime() - measuredAt <= 650
}

internal class FastVision(private val scope: CoroutineScope, context: Context?) {
    val cubes = context?.let(::CubeVision)
    @Volatile var calibration: CameraCalibration? = null
    @Volatile var idsByType: Map<Int, Int> = emptyMap()
    val people = context?.let(::FamiliarFaces)
    private val labeler = context?.let { lazy { ImageLabeling.getClient(
        ImageLabelerOptions.Builder().setConfidenceThreshold(0.65f).build()) } }
    private var labelTime = 0L
    @Volatile private var labelling = false
    var labels by mutableStateOf<List<String>>(emptyList())
        private set
    private var worker: Job? = null
    private var last = 0L
    private val motion = MotionMonitor()
    var result by mutableStateOf(Detection())
        private set

    fun offer(bitmap: Bitmap) {
        val time = SystemClock.elapsedRealtime()
        if (worker?.isCompleted == false || time - last < 180) return
        last = time
        worker = scope.launch {
            motion.offer(bitmap)
            cubes?.scan(bitmap, calibration, idsByType)
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            val source = RGBLuminanceSource(width, height, pixels)
            val readers = com.google.zxing.multi.qrcode.QRCodeMultiReader()
            val found = runCatching { readers.decodeMultiple(BinaryBitmap(HybridBinarizer(source))) }.getOrNull()
            val positioned = found.orEmpty().mapNotNull { match ->
                val id = if (match.text.startsWith("COZMO:")) match.text.substringAfter(':').toIntOrNull() else null
                if (id == null || id !in 0..6 || match.resultPoints.isNullOrEmpty()) null
                else id to match.resultPoints.map { it.y }.average()
            }
            val markers = positioned.map { it.first }.toSet()
            val tower = positioned.filter { it.first in 1..3 }.sortedByDescending { it.second }.map { it.first - 1 }
            val recognized = if (people?.needed == true) people.scan(bitmap) else null
            var tracks = recognized?.tracks.orEmpty()
            val faces = recognized?.count ?: runCatching {
                val faceWidth = 160
                val faceHeight = 120
                val scaled = Bitmap.createScaledBitmap(bitmap, faceWidth, faceHeight, true)
                val frame = scaled.copy(Bitmap.Config.RGB_565, false)
                val detected = arrayOfNulls<FaceDetector.Face>(4)
                val count = FaceDetector(faceWidth, faceHeight, 4).findFaces(frame, detected)
                tracks = detected.filterNotNull().map { face ->
                    val middle = android.graphics.PointF(); face.getMidPoint(middle)
                    FaceTrack(middle.x / faceWidth, middle.y / faceHeight, face.eyesDistance() * 2 / faceWidth)
                }
                frame.recycle()
                if (scaled !== bitmap) scaled.recycle()
                count
            }.getOrDefault(0)
            result = Detection(faces, markers, tower, recognized?.names.orEmpty(), time, tracks, motion.abruptChange)
            if (labeler != null && !labelling && time - labelTime >= 1300) {
                labelTime = time
                labelling = true
                runCatching {
                    labeler.value.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener { predictions ->
                            if (time == labelTime) labels = predictions.take(3).map { it.text }
                        }
                        .addOnCompleteListener { labelling = false }
                }.onFailure { labelling = false }
            }
        }
    }

    fun close() { if (labeler?.isInitialized() == true) labeler.value.close() }

    fun clear() {
        worker?.cancel()
        labelTime = 0L
        labels = emptyList()
        people?.clearFrame()
        cubes?.invalidate()
        result = Detection()
    }
}
