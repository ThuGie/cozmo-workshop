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

/** Learns the real cube's printed faces locally; never treats course QR codes as cube poses. */
internal class CubeVision(context: Context) {
    private val prefs = context.getSharedPreferences("cube-markers", 0)
    private data class Template(val type: Int, val pixels: ByteArray, val widthMm: Double)
    private val templates = mutableListOf<Template>()
    @Volatile var poses: List<CubePose> = emptyList(); private set
    @Volatile var status = "Teach a printed cube face to enable visual approaches"; private set
    private val lock = Any()
    private var generation = 0L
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
    fun count(type: Int) = synchronized(lock) { templates.count { it.type == type } }
    fun clear() = synchronized(lock) { generation++; templates.clear(); poses = emptyList(); persist() }
    fun invalidate() = synchronized(lock) { generation++; poses = emptyList() }
    private fun persist() {
        val a = JSONArray()
        templates.forEach { a.put(JSONObject().put("type", it.type).put("width", it.widthMm)
            .put("pixels", Base64.encodeToString(it.pixels, Base64.NO_WRAP))) }
        prefs.edit().putString("templates", a.toString()).apply()
    }
    fun teach(bitmap: Bitmap, type: Int, widthMm: Double): String = synchronized(lock) {
        require(type in 1..3 && widthMm in 10.0..50.0)
        check(OpenCVLoader.initLocal()) { "Vision unavailable" }
        val candidates = candidates(bitmap)
        try {
            val candidate = candidates.minByOrNull { (quad, _) -> hypot(quad.map { it.x }.average() - bitmap.width / 2.0, quad.map { it.y }.average() - bitmap.height / 2.0) }
                ?: return@synchronized "No square marker found. Face a single cube toward the camera."
            if (templates.count { it.type == type } >= 6) return@synchronized "Six faces already saved for this cube. Clear templates to start over."
            templates += Template(type, candidate.second, widthMm)
            generation++; persist()
            "Saved cube $type face ${templates.count { it.type == type }}"
        } finally { }
    }
    fun scan(bitmap: Bitmap, calibration: CameraCalibration?, idsByType: Map<Int, Int>) {
        if (calibration == null || !OpenCVLoader.initLocal()) { poses = emptyList(); return }
        val (known, token) = synchronized(lock) { templates.toList() to generation }
        if (known.isEmpty()) return
        val result = mutableListOf<CubePose>()
        for ((quad, pixels) in candidates(bitmap)) {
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
            estimate(ordered, best.first.widthMm, calibration, id, best.second)?.let { result += it }
        }
        synchronized(lock) {
            if (token == generation) {
                poses = result.groupBy { it.cubeId }.map { (_, matches) -> matches.maxBy { it.confidence } }
                status = if (poses.isEmpty()) "Searching for learned cube faces" else "Tracking ${poses.size} cube(s)"
            }
        }
    }
    private fun candidates(bitmap: Bitmap): List<Pair<List<Point>, ByteArray>> {
        val rgba = Mat(); val gray = Mat(); val binary = Mat(); val hierarchy = Mat()
        val contours = mutableListOf<MatOfPoint>()
        val found = mutableListOf<Pair<List<Point>, ByteArray>>()
        try {
            Utils.bitmapToMat(bitmap, rgba); Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.adaptiveThreshold(gray, binary, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY_INV, 15, 5.0)
            Imgproc.findContours(binary, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
            for (c in contours.sortedByDescending { Imgproc.contourArea(it) }.take(50)) {
                val area = Imgproc.contourArea(c)
                if (area !in 225.0..(bitmap.width * bitmap.height * 0.65)) continue
                val curve = MatOfPoint2f(*c.toArray()); val approx = MatOfPoint2f()
                try {
                    Imgproc.approxPolyDP(curve, approx, Imgproc.arcLength(curve, true)*0.035, true)
                    val pts = approx.toArray().toList()
                    if (pts.size != 4) continue
                    val hull = MatOfPoint(*approx.toArray())
                    val convex = Imgproc.isContourConvex(hull); hull.release()
                    if (!convex) continue
                    val tl = pts.minBy { it.x+it.y }; val br = pts.maxBy { it.x+it.y }
                    val tr = pts.maxBy { it.x-it.y }; val bl = pts.minBy { it.x-it.y }
                    val ordered = listOf(tl,tr,br,bl)
                    if (ordered.distinct().size != 4) continue
                    val edges = (0..3).map { i -> hypot(ordered[i].x-ordered[(i+1)%4].x, ordered[i].y-ordered[(i+1)%4].y) }
                    if (edges.min() / edges.max() < 0.45) continue
                    val src = MatOfPoint2f(*ordered.toTypedArray())
                    val dst = MatOfPoint2f(Point(0.0,0.0),Point(31.0,0.0),Point(31.0,31.0),Point(0.0,31.0))
                    val transform = Imgproc.getPerspectiveTransform(src,dst); val patch = Mat()
                    try {
                        Imgproc.warpPerspective(gray,patch,transform,Size(32.0,32.0))
                        Imgproc.threshold(patch,patch,0.0,255.0,Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
                        val bytes=ByteArray(1024); patch.get(0,0,bytes)
                        val white=bytes.count { (it.toInt() and 255)>127 }
                        if (white in 120..900) found += ordered to bytes
                    } finally { src.release();dst.release();transform.release();patch.release() }
                } finally { curve.release();approx.release() }
            }
        } finally { rgba.release();gray.release();binary.release();hierarchy.release();contours.forEach { it.release() } }
        return found
    }
    private fun estimate(q: List<Point>, width: Double, c: CameraCalibration, id: Int, confidence: Double): CubePose? {
        val s=width/2
        val objectPoints=MatOfPoint3f(Point3(-s,s,0.0),Point3(s,s,0.0),Point3(s,-s,0.0),Point3(-s,-s,0.0))
        val imagePoints=MatOfPoint2f(*q.toTypedArray())
        val camera=Mat.eye(3,3,CvType.CV_64F)
        camera.put(0,0,c.fx);camera.put(1,1,c.fy);camera.put(0,2,c.cx);camera.put(1,2,c.cy)
        val distortion=MatOfDouble(0.0,0.0,0.0,0.0); val rotation=Mat();val translation=Mat();val projected=MatOfPoint2f();val matrix=Mat()
        try {
            if (!Calib3d.solvePnP(objectPoints,imagePoints,camera,distortion,rotation,translation,false,Calib3d.SOLVEPNP_IPPE_SQUARE)) return null
            val forward=translation.get(2,0)[0];val right=translation.get(0,0)[0]
            if (!forward.isFinite() || forward !in 30.0..1500.0) return null
            Calib3d.projectPoints(objectPoints,rotation,translation,camera,distortion,projected)
            val error=projected.toArray().zip(q).map { (a,b) -> hypot(a.x-b.x,a.y-b.y) }.average()
            if (error>3.0) return null
            Calib3d.Rodrigues(rotation,matrix)
            return CubePose(id,right,forward,atan2(matrix.get(0,2)[0],matrix.get(2,2)[0]),confidence,SystemClock.elapsedRealtime(),translation.get(1,0)[0])
        } finally { listOf(objectPoints,imagePoints,camera,distortion,rotation,translation,projected,matrix).forEach { it.release() } }
    }
}
