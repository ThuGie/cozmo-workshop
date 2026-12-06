package workshop.cozmo.arcade

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.objdetect.FaceDetectorYN
import org.opencv.objdetect.FaceRecognizerSF
import java.io.File
import kotlin.math.sqrt

internal data class FaceScan(val count: Int, val descriptor: FloatArray?, val names: List<String>, val tracks: List<FaceTrack> = emptyList())

internal class FamiliarFaces(private val context: Context) {
    private val preferences = context.getSharedPreferences("face_profiles", Context.MODE_PRIVATE)
    private var detector: FaceDetectorYN? = null
    private var recognizer: FaceRecognizerSF? = null
    private val lock = Any()
    private var frameGeneration=0L
    @Volatile private var profiles = restore()
    private val enrollmentSamples=ArrayDeque<Pair<Long,FloatArray>>()
    @Volatile private var recent: Pair<Long, FloatArray>? = null
    @Volatile var enrollmentEnabled = false

    val names get() = profiles.keys.sorted()
    val needed get() = enrollmentEnabled || profiles.isNotEmpty()

    fun scan(bitmap: Bitmap,capturedAt: Long=SystemClock.elapsedRealtime()): FaceScan? {
        val token=synchronized(lock) { frameGeneration }
        return runCatching {
            if (detector == null) {
                check(OpenCVLoader.initLocal()) { "OpenCV unavailable" }
                org.opencv.core.Core.setNumThreads(2)
                detector = FaceDetectorYN.create(asset("yunet.onnx"), "", Size(320.0, 240.0), 0.88f, 0.3f, 30)
            }
            val model = detector ?: return null
            val faceModel = if(needed) (recognizer ?: FaceRecognizerSF.create(asset("sface.onnx"), "").also { recognizer=it }) else null
            val rgba = Mat()
            val bgr = Mat()
            val boxes = Mat()
            val aligned = Mat()
            val feature = Mat()
            val visible = profiles
            try {
                Utils.bitmapToMat(bitmap, rgba)
                Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
                model.setInputSize(bgr.size())
                model.detect(bgr, boxes)
                val identified = mutableListOf<String>()
                val tracks = mutableListOf<FaceTrack>()
                var descriptor: FloatArray? = null
                for (i in 0 until boxes.rows().coerceAtMost(4)) {
                    val face = boxes.row(i)
                    try {
                        if(faceModel==null) {
                            tracks+=FaceTrack(((face.get(0,0)[0]+face.get(0,2)[0]/2)/bitmap.width).toFloat(),
                                ((face.get(0,1)[0]+face.get(0,3)[0]/2)/bitmap.height).toFloat(),
                                (face.get(0,2)[0]/bitmap.width).toFloat(),height=(face.get(0,3)[0]/bitmap.height).toFloat())
                            continue
                        }
                        faceModel.alignCrop(bgr, face, aligned)
                        faceModel.feature(aligned, feature)
                        val values = FloatArray(feature.total().toInt())
                        feature.get(0, 0, values)
                        val normalized = normalize(values) ?: continue
                        if (boxes.rows() == 1) descriptor = normalized
                        val match = visible.map { (name, vector) ->
                            name to cosine(vector, normalized)
                        }.sortedByDescending { it.second }
                        val best = match.firstOrNull()
                        tracks += FaceTrack(((face.get(0, 0)[0] + face.get(0, 2)[0] / 2) / bitmap.width).toFloat(),
                            ((face.get(0, 1)[0] + face.get(0, 3)[0] / 2) / bitmap.height).toFloat(),
                            (face.get(0, 2)[0] / bitmap.width).toFloat(), best?.takeIf { it.second >= 0.48f && it.second-(match.getOrNull(1)?.second ?: 0f)>.08f }?.first,(face.get(0, 3)[0] / bitmap.height).toFloat())
                        if (best != null && best.second >= 0.48f &&
                            best.second - (match.getOrNull(1)?.second ?: 0f) > 0.08f) identified.add(best.first)
                    } finally { face.release() }
                }
                synchronized(lock) {
                    if(token!=frameGeneration || SystemClock.elapsedRealtime()-capturedAt !in 0..1000) return@runCatching null
                    recent = descriptor?.let { capturedAt to it }
                    if(!enrollmentEnabled || recent==null) enrollmentSamples.clear()
                    else {
                        val sample=recent!!
                        if(enrollmentSamples.lastOrNull()?.let { cosine(it.second,sample.second)<.6f }==true) enrollmentSamples.clear()
                        enrollmentSamples.addLast(sample)
                        while(enrollmentSamples.size>8 || enrollmentSamples.firstOrNull()?.let { sample.first-it.first>5000 }==true) enrollmentSamples.removeFirst()
                    }
                }
                FaceScan(boxes.rows(), descriptor, identified.distinct(), tracks)
            } finally {
                for (mat in listOf(rgba, bgr, boxes, aligned, feature)) mat.release()
            }
        }.getOrNull()
    }

    fun enroll(raw: String): String = synchronized(lock) {
        val name = raw.trim().take(24)
        if (name.isBlank()) return@synchronized "Enter a name."
        val scan = recent?.takeIf { SystemClock.elapsedRealtime() - it.first < 1000 }
            ?: return@synchronized "Put one face in the camera view and try again."
        if (profiles.size >= 8 && name !in profiles) return@synchronized "Remove a profile before saving another."
        val samples=enrollmentSamples.filter { scan.first-it.first in 0..5000 && cosine(it.second,scan.second)>=.6f }
        if(samples.size<4) return@synchronized "Keep one face in view for a moment, then save again."
        val mean=FloatArray(scan.second.size) { i -> samples.map { it.second[i].toDouble() }.average().toFloat() }
        val profile=normalize(mean) ?: return@synchronized "Could not capture that face. Try again."
        profiles = profiles + (name to profile)
        persist()
        "Saved $name on this phone."
    }

    fun rename(old: String,raw: String): String = synchronized(lock) {
        val name=raw.trim().take(24)
        if(name.isBlank()) return@synchronized "Enter a name."
        val profile=profiles[old] ?: return@synchronized "Profile no longer exists."
        if(name!=old && name in profiles) return@synchronized "That name is already saved."
        profiles=(profiles-old)+(name to profile)
        persist()
        "Renamed to $name."
    }
    fun remove(name: String) = synchronized(lock) {
        profiles = profiles - name
        persist()
    }

    fun clearFrame() = synchronized(lock) { frameGeneration++;recent = null;enrollmentSamples.clear() }

    private fun persist() {
        val json = JSONObject()
        profiles.forEach { (name, vector) -> json.put(name, JSONArray(vector.toList())) }
        preferences.edit().putString("profiles", json.toString()).apply()
    }

    private fun restore(): Map<String, FloatArray> = runCatching {
        val json = JSONObject(preferences.getString("profiles", "{}") ?: "{}")
        json.keys().asSequence().take(8).associateWith { key ->
            val values = json.getJSONArray(key)
            FloatArray(values.length()) { values.getDouble(it).toFloat() }
        }
    }.getOrDefault(emptyMap())

    private fun asset(name: String): String {
        val target = File(context.noBackupFilesDir, name)
        if (!target.isFile) {
            val part = File(context.noBackupFilesDir, "$name.part")
            context.assets.open("vision/$name").use { input -> part.outputStream().use { input.copyTo(it) } }
            java.nio.file.Files.move(part.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
        return target.path
    }

    private fun normalize(values: FloatArray): FloatArray? {
        val length = sqrt(values.sumOf { (it * it).toDouble() }).toFloat()
        if (!length.isFinite() || length <= 0f) return null
        return FloatArray(values.size) { values[it] / length }
    }

    private fun cosine(left: FloatArray, right: FloatArray): Float =
        if (left.size != right.size) 0f else left.indices.sumOf { (left[it] * right[it]).toDouble() }.toFloat()
}
