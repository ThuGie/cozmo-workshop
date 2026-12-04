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
import kotlinx.coroutines.CancellationException

internal enum class PetKind { CAT,DOG }
internal data class PetObservation(val kind: PetKind,val confidence: Float,val at: Long)
internal data class Detection(val faces: Int = 0, val markers: Set<Int> = emptySet(), val tower: List<Int> = emptyList(), val familiar: List<String> = emptyList(), val measuredAt: Long = 0L, val tracks: List<FaceTrack> = emptyList(), val abruptChange: Boolean = false, val hands: List<HandObservation> = emptyList(), val nearbyMotion: MotionObservation? = null, val obstacles: List<VisualObstacle> = emptyList()) {
    val fresh get() = SystemClock.elapsedRealtime() - measuredAt <= 650
}

internal class FastVision(private val scope: CoroutineScope, context: Context?) {
    private val hands = context?.let(::HandVision)
    val handStatus get() = hands?.status ?: "No hand detector"
    val cubes = context?.let(::CubeVision)
    @Volatile var cameraMoving = false
    @Volatile var headAngle = 0f
    private var lastHeadAngle = 0f
    @Volatile var calibration: CameraCalibration? = null
    @Volatile var idsByType: Map<Int, Int> = emptyMap()
    val people = context?.let(::FamiliarFaces)
    private val labeler = context?.let { lazy { ImageLabeling.getClient(
        ImageLabelerOptions.Builder().setConfidenceThreshold(0.65f).build()) } }
    private var labelTime = 0L
    private var labelledAt = 0L
    private var previousLabels = emptySet<String>()
    private var groundedLabels = emptyList<String>()
    val freshLabels get() = groundedLabels.takeIf { SystemClock.elapsedRealtime()-labelledAt in 0..2500 }.orEmpty()
    private var petCandidate: PetObservation?=null
    private var confirmedPet by mutableStateOf<PetObservation?>(null)
    val pet get()=confirmedPet?.takeIf { SystemClock.elapsedRealtime()-it.at in 0..2500 }
    @Volatile private var labelling = false
    var labels by mutableStateOf<List<String>>(emptyList())
        private set
    private var worker: Job? = null
    private var last = 0L
    var status by mutableStateOf("Waiting for camera"); private set
    @Volatile private var generation=0L
    @Volatile private var closed=false
    private val motion = MotionMonitor()
    private val obstacles=ObstacleVision()
    var result by mutableStateOf(Detection())
        private set

    fun offer(bitmap: Bitmap, observer: CameraRobotPose? = null) {
        val time = SystemClock.elapsedRealtime()
        if (closed || worker?.isCompleted == false || time - last < 180) return
        last = time
        val token=generation
        worker = scope.launch {
            try {
            val stationary = !cameraMoving && kotlin.math.abs(headAngle-lastHeadAngle)<0.025f
            lastHeadAngle = headAngle
            motion.offer(bitmap,stationary,time)
            val handObservations = hands?.scan(bitmap,time).orEmpty()
            if(token!=generation || closed) return@launch
            cubes?.scan(bitmap, calibration, idsByType,time,observer)
            val observedObstacles=obstacles.scan(bitmap,calibration,observer,time)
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
            if(token!=generation || closed) return@launch
            status="Vision ready"
            result = Detection(faces, markers, tower, recognized?.names.orEmpty(), time, tracks, motion.abruptChange, handObservations, motion.nearby,observedObstacles)
            if (labeler != null && !labelling && time - labelTime >= 1300) {
                labelTime = time
                labelling = true
                runCatching {
                    labeler.value.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener { predictions ->
                            if(!closed && token==generation && time==labelTime) {
                                labels=predictions.take(3).map { it.text }
                                val confident=predictions.filter { it.confidence>=.8f }.map { it.text }.toSet()
                                groundedLabels=confident.intersect(previousLabels).take(3)
                                previousLabels=confident
                                labelledAt=time
                                val label=predictions.firstOrNull { it.confidence>=.8f && it.text.lowercase() in setOf("cat","dog") }
                                val current=label?.let { PetObservation(if(it.text.equals("cat",true)) PetKind.CAT else PetKind.DOG,it.confidence,time) }
                                val before=petCandidate
                                if(current!=null && before!=null && before.kind==current.kind && current.at-before.at in 500..3500)
                                    confirmedPet=current.copy(confidence=minOf(current.confidence,before.confidence))
                                petCandidate=current
                            }
                        }
                        .addOnCompleteListener { labelling = false }
                }.onFailure { labelling = false }
            }
            } catch(cancelled: CancellationException) {
                throw cancelled
            } catch(failure: Exception) {
                if(token==generation && !closed) {
                    result=Detection();cubes?.invalidate();obstacles.invalidate()
                    status="Vision frame failed: ${failure.javaClass.simpleName}"
                }
            } catch(failure: LinkageError) {
                if(token==generation && !closed) {
                    result=Detection();cubes?.invalidate();obstacles.invalidate()
                    status="Vision library unavailable: ${failure.javaClass.simpleName}"
                }
            }
        }
    }

    fun close() {
        closed=true;generation++
        val pending=worker
        pending?.cancel()
        fun release() { obstacles.close();hands?.close();if(labeler?.isInitialized()==true) labeler.value.close() }
        if(pending?.isCompleted==false) pending.invokeOnCompletion { release() } else release()
    }

    fun clear() {
        motion.invalidate()
        obstacles.invalidate()
        generation++
        worker?.cancel()
        labelTime = 0L
        previousLabels=emptySet();groundedLabels=emptyList();labelledAt=0L
        labels = emptyList();petCandidate=null;confirmedPet=null
        people?.clearFrame()
        cubes?.invalidate()
        result = Detection()
        status="Waiting for camera"
    }
}
