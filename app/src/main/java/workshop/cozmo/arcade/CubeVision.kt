package workshop.cozmo.arcade

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.calib3d.Calib3d
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

internal data class MarkerCandidate(val corners: List<Point>, val pixels: ByteArray, val at: Long) {
    val centerX get() = corners.map { it.x }.average()
    val centerY get() = corners.map { it.y }.average()
}

/** Learns the real cube's printed faces locally; never treats course QR codes as cube poses. */
internal class CubeVision(context: Context) {
    private val prefs = context.getSharedPreferences("cube-markers", 0)
    private data class Template(val type: Int, val pixels: ByteArray, val widthMm: Double)
    private val templates = mutableListOf<Template>()
    @Volatile var unknownVisible = 0; private set
    @Volatile var visibleMarkers: List<MarkerCandidate> = emptyList(); private set
    @Volatile var poses: List<CubePose> = emptyList(); private set
    @Volatile var identifiedMarkers: Map<Int,MarkerCandidate> = emptyMap();private set
    @Volatile var status = "Looking for cube markers"; private set
    private val lock = Any()
    private var generation = 0L
    private var invalidatedAt = 0L
    private data class Track(val pose: CubePose,val point: MapPoint,val height: Double,val streak: Int)
    private val tracks=mutableMapOf<Int,Track>()
    private fun worldCenter(pose: CubePose): Pair<MapPoint,Double>? {
        val camera=pose.observer ?: return null
        val center=pose.robotPoint(center=true) ?: return null
        val h=camera.heading.toDouble()
        return MapPoint(camera.x+center.forward*cos(h)+center.right*sin(h),
            camera.y+center.forward*sin(h)-center.right*cos(h)) to center.height
    }
    init {
        runCatching {
            val a = JSONArray(prefs.getString("templates", "[]"))
            for (i in 0 until a.length()) {
                val t = a.getJSONObject(i)
                val data = Base64.decode(t.getString("pixels"), Base64.NO_WRAP)
                if (data.size == 1024) templates += Template(t.getInt("type"), data, t.getDouble("width"))
            }
        }
    }
    fun excludeCharger(seen: ChargerObservation?,width: Int,height: Int) {
        if(seen==null) return
        val removed=visibleMarkers.filter { kotlin.math.hypot(it.centerX-seen.imageX*width,it.centerY-seen.imageY*height)<12 }
        if(removed.isNotEmpty()) {
            visibleMarkers=visibleMarkers.filterNot { it in removed }
            unknownVisible=(unknownVisible-removed.size).coerceAtLeast(0)
        }
    }
    fun count(type: Int) = synchronized(lock) { templates.count { it.type == type } }
    fun clear() = synchronized(lock) { generation++; templates.clear();tracks.clear(); poses = emptyList();identifiedMarkers=emptyMap(); persist() }
    fun invalidate() = synchronized(lock) { generation++; invalidatedAt=SystemClock.elapsedRealtime();tracks.clear();poses=emptyList();identifiedMarkers=emptyMap();visibleMarkers=emptyList();unknownVisible=0 }
    private fun persist() {
        val a = JSONArray()
        templates.forEach { a.put(JSONObject().put("type", it.type).put("width", it.widthMm)
            .put("pixels", Base64.encodeToString(it.pixels, Base64.NO_WRAP))) }
        prefs.edit().putString("templates", a.toString()).apply()
    }
    fun teach(bitmap: Bitmap, type: Int, widthMm: Double): String = synchronized(lock) {
        require(type in 1..3 && widthMm in 10.0..50.0)
        check(OpenCVLoader.initLocal()) { "Vision unavailable" }
        val candidates = MarkerGeometry.candidates(bitmap)
        try {
            val candidate = candidates.minByOrNull { (quad, _) -> hypot(quad.map { it.x }.average() - bitmap.width / 2.0, quad.map { it.y }.average() - bitmap.height / 2.0) }
                ?: return@synchronized "No square marker found. Face a single cube toward the camera."
            if (templates.count { it.type == type } >= 6) return@synchronized "Six faces already saved for this cube. Clear templates to start over."
            templates += Template(type, candidate.second, widthMm)
            generation++; persist()
            "Saved cube $type face ${templates.count { it.type == type }}"
        } finally { }
    }
    fun learnFromPulse(candidate: MarkerCandidate, type: Int): Boolean = synchronized(lock) {
        if(type !in 1..3) return@synchronized false
        val duplicate=templates.any { template -> template.type==type && template.pixels.indices.count {
            template.pixels[it]!=candidate.pixels[it] } < 60 }
        if(duplicate) return@synchronized true
        if(templates.count { it.type==type }>=6) return@synchronized false
        templates+=Template(type,candidate.pixels.copyOf(),30.0)
        generation++;persist();status="Recognized cube $type automatically"
        true
    }
    fun scan(bitmap: Bitmap, calibration: CameraCalibration?, idsByType: Map<Int, Int>, observedAt: Long = SystemClock.elapsedRealtime(), observer: CameraRobotPose? = null, panels: List<MarkerPanel>? = null) {
        val (known, token) = synchronized(lock) {
            if(observedAt<=invalidatedAt) return
            templates.toList() to generation
        }
        if (!OpenCVLoader.initLocal()) { poses = emptyList(); return }
        val detected=panels ?: MarkerGeometry.candidates(bitmap)
        val candidates=mutableListOf<MarkerCandidate>()
        for((corners,pixels) in detected.filterNot { it.tracked }) {
            val candidate=MarkerCandidate(corners,pixels,observedAt)
            if(candidates.none { hypot(it.centerX-candidate.centerX,it.centerY-candidate.centerY)<18 }) candidates+=candidate
        }
        if(synchronized(lock) { token!=generation || observedAt<=invalidatedAt }) return
        visibleMarkers=candidates
        if(calibration==null) { poses=emptyList();return }
        val calibrated=calibration.forImage(bitmap.width,bitmap.height)
        val result = mutableListOf<CubePose>()
        val recognized=mutableListOf<Point>()
        val identifiedPanels=mutableMapOf<Int,MarkerCandidate>()
        for(panel in detected) {
            val quad=panel.corners;val pixels=panel.pixels
            val stock=panel.match
            if(stock!=null) {
                recognized+=Point(quad.map { it.x }.average(),quad.map { it.y }.average())
                val type=stock.cubeType
                val id=type?.let { idsByType[it] }
                if(id!=null) {
                    val ordered=List(4) { quad[(it-stock.quarterTurns+4)%4] }
                    MarkerGeometry.estimate(ordered,30.0,calibrated,stock.similarity,observedAt)?.let {
                        result+=it.copy(observer=observer).cube(id).copy(markerFace=stock.markerType)
                        identifiedPanels[id]=MarkerCandidate(quad,pixels,observedAt)
                    }
                }
                continue
            }
            val comparisons = known.map { t ->
                var best = Double.MAX_VALUE; var rotation = 0
                for (turn in 0..3) {
                    var error = 0.0
                    for (y in 0..31) for (x in 0..31) {
                        val (xx, yy) = when (turn) { 0 -> x to y; 1 -> y to 31-x; 2 -> 31-x to 31-y; else -> 31-y to x }
                        error += abs((pixels[y*32+x].toInt() and 255) - (t.pixels[yy*32+xx].toInt() and 255))
                    }
                    if (error < best) { best = error; rotation = turn }
                }
                Triple(t, 1.0 - best / (1024*255), rotation)
            }.sortedByDescending { it.second }
            val best = comparisons.firstOrNull() ?: continue
            val rival = comparisons.firstOrNull { it.first.type != best.first.type }
            if (best.second < 0.85 || rival != null && best.second - rival.second < 0.07) continue
            val id = idsByType[best.first.type] ?: continue
            val ordered = List(4) { quad[(it + best.third) % 4] }
            MarkerGeometry.estimate(ordered, best.first.widthMm, calibrated, best.second, observedAt)?.let {
                result += it.copy(observer=observer).cube(id);identifiedPanels[id]=MarkerCandidate(quad,pixels,observedAt);recognized+=Point(quad.map { p -> p.x }.average(),quad.map { p -> p.y }.average())
            }
        }
        synchronized(lock) {
            if (token == generation) {
                unknownVisible=candidates.count { candidate -> recognized.none { hypot(it.x-candidate.centerX,it.y-candidate.centerY)<18 } }
                val identified=result.groupBy { it.cubeId }.map { (_, matches) -> matches.maxBy { it.confidence } }
                tracks.entries.removeAll { observedAt-it.value.pose.at>700 }
                poses=identified.mapNotNull { pose ->
                    val (point,height)=worldCenter(pose) ?: return@mapNotNull null
                    val prior=tracks[pose.cubeId]
                    val consistent=prior!=null && pose.at-prior.pose.at in 1..700 &&
                        hypot(point.x-prior.point.x,point.y-prior.point.y)<maxOf(30.0,pose.forwardMm*.12) && abs(height-prior.height)<30
                    val streak=if(consistent) prior!!.streak+1 else 1
                    tracks[pose.cubeId]=Track(pose,point,height,streak)
                    pose.copy(stableFrames=streak).takeIf { streak>=if(pose.markerFace!=null) 3 else 2 }
                }
                identifiedMarkers=identifiedPanels
                status = if(poses.isEmpty()) "${detected.size} squares; ${detected.count { it.match?.cubeType!=null }} cube markers decoded; ${result.size} poses; waiting for stable tracking"
                    else "Tracking ${poses.size} cube(s)"
            }
        }
    }
}
