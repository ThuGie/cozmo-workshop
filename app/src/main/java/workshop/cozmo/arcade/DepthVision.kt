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

internal data class DepthScaleAnchor(val x: Double,val y: Double,val height: Double,val at: Long)
internal data class DepthObservation(val at: Long,val nearbyMm: Double?,val calibrated: Boolean,val anchors: Int,val caution: Boolean=false)

/** MiDaS supplies relative inverse depth. Metric scale is fitted only to fresh,
 * positively tracked cubes at different ranges; relative output is never mm. */
internal class DepthVision(private val context: Context) {
    private var net: Net?=null
    private var retryAt=0L
    private var previousNear: Pair<Long,Double>?=null
    @Volatile var status="Waiting for depth vision";private set
    fun scan(bitmap: Bitmap,at: Long,pose: CameraRobotPose?,calibration: CameraCalibration?,cubes: List<CubePose>,markers: Map<Int,MarkerCandidate>,geometry: List<DepthScaleAnchor>): DepthObservation? {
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
            val sorted=values.filterIndexed { i,v -> i%16==0 && v.isFinite() }.sorted()
            val low=sorted[sorted.size/10];val high=sorted[sorted.size*9/10]
            val foreground=(3..8).flatMap { y -> (5..10).map { x -> sample((x+.5)*bitmap.width/16,(y+.5)*bitmap.height/12) } }
            val caution=high-low>20 && foreground.count { it>low+(high-low)*.72 }>foreground.size*.5
            val cubeAnchors=cubes.filter { it.reliable && at-it.at in 0..200 && it.forwardMm in 60.0..1200.0 }.mapNotNull { cube ->
                val marker=markers[cube.cubeId]?.takeIf { at-it.at in 0..200 } ?: return@mapNotNull null
                (1/cube.forwardMm) to sample(marker.centerX,marker.centerY)
            }.filter { it.second.isFinite() }
            val measured=mutableListOf<Pair<Double,Double>>()
            if(pose!=null && calibration!=null) {
                val camera=calibration.forImage(bitmap.width,bitmap.height)
                val origin=pose.cameraPoint(0.0,0.0,0.0)
                fun basis(f: Double,d: Double,r: Double)=pose.cameraPoint(f,d,r).let { doubleArrayOf(it.forward-origin.forward,it.right-origin.right,it.height-origin.height) }
                val forward=basis(1.0,0.0,0.0);val down=basis(0.0,1.0,0.0);val right=basis(0.0,0.0,1.0)
                val h=pose.heading.toDouble()
                for(anchor in geometry) {
                    if(at-anchor.at !in 0..250) continue
                    val dx=anchor.x-pose.x;val dy=anchor.y-pose.y
                    val delta=doubleArrayOf(dx*cos(h)+dy*sin(h)-origin.forward,dx*sin(h)-dy*cos(h)-origin.right,anchor.height-origin.height)
                    fun dot(axis: DoubleArray)=delta.indices.sumOf { delta[it]*axis[it] }
                    val z=dot(forward)
                    if(z !in 60.0..1200.0) continue
                    val x=dot(right)/z;val y=dot(down)/z
                    val px=camera.fx*x+camera.fx*camera.skew*y+camera.cx;val py=camera.fy*y+camera.cy
                    if(px !in 8.0..bitmap.width-8.0 || py !in 8.0..bitmap.height-8.0) continue
                    measured+=(1/z) to sample(px,py)
                }
            }
            val anchors=cubeAnchors+measured
            if((cubeAnchors.size<2 && measured.size<8) || pose==null || calibration==null || anchors.size<2 ||
                anchors.maxOf { 1/it.first }-anchors.minOf { 1/it.first }<100) {
                previousNear=null;status=if(caution) "AI foreground caution · relative depth; metric scale not established" else "Depth live · relative depth; waiting for measured camera-motion scale"
                return DepthObservation(at,null,false,anchors.size,caution)
            }
            val mx=anchors.map { it.first }.average();val my=anchors.map { it.second }.average()
            val variance=anchors.sumOf { (it.first-mx).pow(2) }
            val slope=anchors.sumOf { (it.first-mx)*(it.second-my) }/variance
            val offset=my-slope*mx
            val spread=anchors.maxOf { it.second }-anchors.minOf { it.second }
            val error=anchors.map { abs(it.second-(slope*it.first+offset)) }.average()
            if(!slope.isFinite() || slope<=0 || spread<5 || error>spread*.12) {
                previousNear=null;status="Depth live · scale fit uncertain";return DepthObservation(at,null,false,anchors.size,caution)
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
            status=if(confirmed!=null) "AI nearby obstacle estimate: ${confirmed.toInt()} mm · ${anchors.size} visual scale anchors" else "Depth live · visually scaled estimate; no confirmed nearby obstacle"
            DepthObservation(at,confirmed,true,anchors.size,caution)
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
