package workshop.cozmo.arcade

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.calib3d.Calib3d
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/** Shared planar geometry; object identity belongs to its own detector. */
internal data class MarkerPanel(val corners: List<Point>,val pixels: ByteArray,val probes: ByteArray,
    val match: StockMarkerMatch?=null,val tracked: Boolean=false) {
    val first get()=corners
    val second get()=pixels
}
internal object MarkerGeometry {
    fun candidates(bitmap: Bitmap): List<MarkerPanel> {
        check(org.opencv.android.OpenCVLoader.initLocal()) { "Marker vision unavailable" }
        val rgba = Mat(); val gray = Mat(); val binary = Mat(); val hierarchy = Mat()
        val contours = mutableListOf<MatOfPoint>()
        val found = mutableListOf<MarkerPanel>()
        try {
            Utils.bitmapToMat(bitmap, rgba); Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            // Small windows split a nearby cube's thick border into strips.
            // Collect both scales before ranking so texture cannot exhaust the cap.
            for(window in listOf(15,31,61)) {
                val scaleContours=mutableListOf<MatOfPoint>()
                Imgproc.adaptiveThreshold(gray, binary, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY_INV, window, 3.0)
                Imgproc.findContours(binary, scaleContours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
                contours.addAll(scaleContours)
            }
            for (c in contours.sortedByDescending { Imgproc.contourArea(it) }) {
                // Limit accepted quads, not the first fifty raw contours: carpet
                // and furniture edges must not crowd small cube faces out.
                if(found.size>=64) break
                val area = Imgproc.contourArea(c)
                if (area !in 100.0..(bitmap.width * bitmap.height * 0.65)) continue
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
                    if(found.any { panel -> panel.corners.zip(ordered).all { (a,b) -> hypot(a.x-b.x,a.y-b.y)<2.0 } }) continue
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
                        if(white in 120..900) {
                            // Same normalized inner sampling window as the functional
                            // 3.6.6 descriptor grid (Q15 7149..25619, 32 probes/axis).
                            val first=7149.0/32768;val last=25619.0/32768
                            val step=(last-first)/31
                            val lo=-first/step;val hi=(1-first)/step
                            val sum=IntArray(1024)
                            // Original GetProbeValues averages the center and four
                            // Q15 offsets (+/-205), using nearest-pixel sampling.
                            for((dx,dy) in listOf(0 to 0,205 to 0,-205 to 0,0 to 205,0 to -205)) {
                                val ox=dx/32768.0/step;val oy=dy/32768.0/step
                                val probeDest=MatOfPoint2f(Point(lo-ox,lo-oy),Point(hi-ox,lo-oy),Point(hi-ox,hi-oy),Point(lo-ox,hi-oy))
                                val probeTransform=Imgproc.getPerspectiveTransform(src,probeDest)
                                val probe=Mat()
                                try {
                                    Imgproc.warpPerspective(gray,probe,probeTransform,Size(32.0,32.0),Imgproc.INTER_NEAREST)
                                    val values=ByteArray(1024);probe.get(0,0,values)
                                    for(i in values.indices) sum[i]+=values[i].toInt() and 255
                                } finally { probeDest.release();probeTransform.release();probe.release() }
                            }
                            found+=MarkerPanel(ordered,bytes,ByteArray(1024) { (sum[it]/5).toByte() })
                        }
                    } finally { src.release();dst.release();transform.release();patch.release() }
                } finally { curve.release();approx.release() }
            }
        } finally { rgba.release();gray.release();binary.release();hierarchy.release();contours.forEach { it.release() } }
        return found
    }
    fun estimate(q: List<Point>, width: Double, c: CameraCalibration, confidence: Double, observedAt: Long, height: Double = width): MarkerPose? {
        val s=width/2
        val h=height/2
        val objectPoints=MatOfPoint3f(Point3(-s,h,0.0),Point3(s,h,0.0),Point3(s,-h,0.0),Point3(-s,-h,0.0))
        val deskewed=q.map { Point(it.x-c.fx*c.skew*(it.y-c.cy)/c.fy,it.y) }
        val imagePoints=MatOfPoint2f(*deskewed.toTypedArray())
        val camera=Mat.eye(3,3,CvType.CV_64F)
        camera.put(0,0,c.fx);camera.put(1,1,c.fy);camera.put(0,2,c.cx);camera.put(1,2,c.cy)
        val distortion=MatOfDouble(*(if(c.distortion.isEmpty()) List(8) { 0.0 } else c.distortion).toDoubleArray()); val rotation=Mat();val translation=Mat();val projected=MatOfPoint2f();val matrix=Mat()
        try {
            if (!Calib3d.solvePnP(objectPoints,imagePoints,camera,distortion,rotation,translation,false,if(height==width) Calib3d.SOLVEPNP_IPPE_SQUARE else Calib3d.SOLVEPNP_IPPE)) return null
            val forward=translation.get(2,0)[0];val right=translation.get(0,0)[0]
            if (!forward.isFinite() || forward !in 30.0..1500.0) return null
            Calib3d.projectPoints(objectPoints,rotation,translation,camera,distortion,projected)
            val error=projected.toArray().zip(deskewed).map { (a,b) -> hypot(a.x-b.x,a.y-b.y) }.average()
            val edge=(0..3).minOf { i -> hypot(q[i].x-q[(i+1)%4].x,q[i].y-q[(i+1)%4].y) }
            if(error>minOf(3.0,maxOf(.75,edge*.08))) return null
            Calib3d.Rodrigues(rotation,matrix)
            val down=translation.get(1,0)[0]
            val nx=matrix.get(0,2)[0];val ny=matrix.get(1,2)[0];val nz=matrix.get(2,2)[0]
            val facing=if(nx*right+ny*down+nz*forward<0) 1.0 else -1.0
            val normal=CameraVector(nx*facing,ny*facing,nz*facing)
            return MarkerPose(right,forward,atan2(normal.right,normal.forward),confidence,observedAt,down,surfaceNormal=normal)
        } finally { listOf(objectPoints,imagePoints,camera,distortion,rotation,translation,projected,matrix).forEach { it.release() } }
    }
}
