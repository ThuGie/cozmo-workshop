package workshop.cozmo.arcade

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.dnn.Dnn
import org.opencv.dnn.Net
import org.opencv.imgproc.Imgproc
import kotlin.math.*

internal data class DepthObservation(val at: Long,val nearbyMm: Double?,val calibrated: Boolean,val anchors: Int)

/** MiDaS supplies relative inverse depth. Metric scale is fitted only to fresh,
 * positively tracked cubes at different ranges; relative output is never mm. */
internal class DepthVision(private val context: Context) {
    private var net: Net?=null
    private var retryAt=0L
    private var previousNear: Pair<Long,Double>?=null
    @Volatile var status="Waiting for depth vision";private set
    fun scan(bitmap: Bitmap,at: Long,pose: CameraRobotPose?,calibration: CameraCalibration?,cubes: List<CubePose>,markers: Map<Int,MarkerCandidate>): DepthObservation? {
        if(SystemClock.elapsedRealtime()<retryAt) return null
        val loaded=try { org.opencv.android.OpenCVLoader.initLocal() } catch(failure: LinkageError) {
            status="Depth vision unavailable: native library";retryAt=Long.MAX_VALUE;false
        }
        if(!loaded) { status="Depth vision waiting for OpenCV";return null }
        val rgba=Mat();val rgb=Mat();var blob: Mat?=null;var output: Mat?=null;var plane: Mat?=null
        return try {
            val model=net ?: run {
                val file=context.cacheDir.resolve("vision/midas-small-v21.onnx")
                if(file.length()!=66764249L) {
                    file.parentFile?.mkdirs()
                    context.assets.open("vision/midas-small.onnx").use { input -> file.outputStream().use { input.copyTo(it) } }
                }
                Dnn.readNetFromONNX(file.absolutePath).also { it.setPreferableBackend(Dnn.DNN_BACKEND_OPENCV);it.setPreferableTarget(Dnn.DNN_TARGET_CPU);net=it }
            }
            Utils.bitmapToMat(bitmap,rgba);Imgproc.cvtColor(rgba,rgb,Imgproc.COLOR_RGBA2RGB)
            rgb.convertTo(rgb,CvType.CV_32FC3,1.0/255)
            Core.subtract(rgb,Scalar(.485,.456,.406),rgb);Core.divide(rgb,Scalar(.229,.224,.225),rgb)
            blob=Dnn.blobFromImage(rgb,1.0,Size(256.0,256.0),Scalar(0.0),false,false)
            model.setInput(blob);output=model.forward();plane=output.reshape(1,intArrayOf(256,256))
            val values=FloatArray(256*256);plane.get(0,0,values)
            fun sample(x: Double,y: Double): Double {
                val px=(x/bitmap.width*255).roundToInt().coerceIn(1,254)
                val py=(y/bitmap.height*255).roundToInt().coerceIn(1,254)
                return (-1..1).flatMap { dy -> (-1..1).map { dx -> values[(py+dy)*256+px+dx].toDouble() } }.sorted()[4]
            }
            val anchors=cubes.filter { it.reliable && at-it.at in 0..200 && it.forwardMm in 60.0..1200.0 }.mapNotNull { cube ->
                val marker=markers[cube.cubeId]?.takeIf { at-it.at in 0..200 } ?: return@mapNotNull null
                (1/cube.forwardMm) to sample(marker.centerX,marker.centerY)
            }.filter { it.second.isFinite() }
            if(anchors.size<2 || pose==null || calibration==null ||
                anchors.maxOf { 1/it.first }-anchors.minOf { 1/it.first }<100) {
                previousNear=null;status="Depth live · relative only; waiting for cubes at different ranges"
                return DepthObservation(at,null,false,anchors.size)
            }
            val mx=anchors.map { it.first }.average();val my=anchors.map { it.second }.average()
            val variance=anchors.sumOf { (it.first-mx).pow(2) }
            val slope=anchors.sumOf { (it.first-mx)*(it.second-my) }/variance
            val offset=my-slope*mx
            val spread=anchors.maxOf { it.second }-anchors.minOf { it.second }
            val error=anchors.map { abs(it.second-(slope*it.first+offset)) }.average()
            if(!slope.isFinite() || slope<=0 || spread<5 || error>spread*.12) {
                previousNear=null;status="Depth live · scale fit uncertain";return DepthObservation(at,null,false,anchors.size)
            }
            val c=calibration.forImage(bitmap.width,bitmap.height)
            val nearby=mutableListOf<Double>()
            for(y in 3..8) for(x in 5..10) {
                val px=(x+.5)*bitmap.width/16;val py=(y+.5)*bitmap.height/12
                // Known cubes are handled by metric marker vision, including intentional contact.
                if(markers.values.any { marker -> px in marker.corners.minOf { it.x }..marker.corners.maxOf { it.x } && py in marker.corners.minOf { it.y }..marker.corners.maxOf { it.y } }) continue
                val denominator=sample(px,py)-offset
                if(denominator<=0) continue
                val z=slope/denominator
                if(z !in 30.0..600.0) continue
                val down=(py-c.cy)/c.fy
                val right=(px-c.cx-c.fx*c.skew*down)/c.fx
                val point=pose.cameraPoint(z,z*down,z*right)
                if(point.forward in 35.0..140.0 && abs(point.right)<70 && point.height in 20.0..200.0) nearby+=point.forward
            }
            val distance=nearby.takeIf { it.size>=8 }?.sorted()?.let { it[it.size/2] }
            val prior=previousNear
            val confirmed=distance?.takeIf { prior!=null && at-prior.first in 1..1000 && abs(it-prior.second)<maxOf(20.0,it*.25) }
            previousNear=distance?.let { at to it }
            status=if(confirmed!=null) "AI nearby obstacle estimate: ${confirmed.toInt()} mm · ${anchors.size} cube anchors" else "Depth live · cube-scaled estimate; no confirmed nearby obstacle"
            DepthObservation(at,confirmed,true,anchors.size)
        } catch(failure: Exception) {
            net=null;previousNear=null;retryAt=SystemClock.elapsedRealtime()+5000
            status="Depth vision retrying: ${failure.javaClass.simpleName}";android.util.Log.w("CozmoVision",status,failure);null
        } catch(failure: LinkageError) {
            net=null;previousNear=null;retryAt=Long.MAX_VALUE;status="Depth vision unavailable: native runtime"
            android.util.Log.w("CozmoVision",status,failure);null
        } finally { rgba.release();rgb.release();plane?.release();output?.release();blob?.release() }
    }
    fun invalidate() { previousNear=null }
}
