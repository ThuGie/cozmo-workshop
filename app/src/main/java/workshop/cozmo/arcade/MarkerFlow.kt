package workshop.cozmo.arcade

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.calib3d.Calib3d
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import org.opencv.video.Video
import kotlin.math.*

/** Short-lived tracking of a positively decoded cube face as its border clips.
 * Optical flow must support the homography; no pose is extrapolated from odometry. */
internal class MarkerFlow: AutoCloseable {
    private data class Anchor(val panel: MarkerPanel,val decodedAt: Long)
    private var grayBefore: Mat?=null
    private var beforeAt=0L
    private var anchors=emptyList<Anchor>()
    @Volatile private var resetPending=false
    fun invalidate() { resetPending=true }
    fun extend(bitmap: Bitmap,panels: List<MarkerPanel>,at: Long): List<MarkerPanel> {
        val rgba=Mat();val gray=Mat()
        try {
            Utils.bitmapToMat(bitmap,rgba);Imgproc.cvtColor(rgba,gray,Imgproc.COLOR_RGBA2GRAY)
            if(resetPending) { resetPending=false;close() }
            val decoded=panels.filter { it.match?.cubeType!=null }
            val retained=decoded.map { Anchor(it,at) }.toMutableList()
            val tracked=mutableListOf<MarkerPanel>()
            val previous=grayBefore
            if(previous!=null && previous.size()==gray.size() && at-beforeAt in 1..300) {
                for(anchor in anchors) {
                    if(at-anchor.decodedAt !in 0..1200 || decoded.any { it.match?.cubeType==anchor.panel.match?.cubeType }) continue
                    val corners=flow(previous,gray,anchor.panel.corners) ?: continue
                    val panel=anchor.panel.copy(corners=corners,tracked=true)
                    tracked+=panel;retained+=Anchor(panel,anchor.decodedAt)
                }
            }
            grayBefore?.release();grayBefore=gray.clone();beforeAt=at;anchors=retained.take(3)
            return panels+tracked
        } finally { rgba.release();gray.release() }
    }
    private fun flow(before: Mat,after: Mat,quad: List<Point>): List<Point>? {
        val mask=Mat.zeros(before.size(),CvType.CV_8UC1);val polygon=MatOfPoint(*quad.toTypedArray())
        val corners=MatOfPoint();val source=MatOfPoint2f();val target=MatOfPoint2f();val back=MatOfPoint2f()
        val ok=MatOfByte();val reverse=MatOfByte();val errors=MatOfFloat();val backErrors=MatOfFloat()
        val a=MatOfPoint2f();val b=MatOfPoint2f();val inliers=Mat();val projected=MatOfPoint2f();val original=MatOfPoint2f(*quad.toTypedArray())
        var transform: Mat?=null
        try {
            Imgproc.fillConvexPoly(mask,polygon,Scalar(255.0))
            Imgproc.goodFeaturesToTrack(before,corners,40,.01,3.0,mask)
            if(corners.rows()<8) return null
            source.fromArray(*corners.toArray())
            Video.calcOpticalFlowPyrLK(before,after,source,target,ok,errors)
            Video.calcOpticalFlowPyrLK(after,before,target,back,reverse,backErrors)
            val p=source.toArray();val q=target.toArray();val returned=back.toArray()
            val forwardOk=ok.toArray();val backwardOk=reverse.toArray();val error=errors.toArray()
            val indices=p.indices.filter { i -> forwardOk[i].toInt()!=0 && backwardOk[i].toInt()!=0 && error[i]<15 &&
                hypot(p[i].x-returned[i].x,p[i].y-returned[i].y)<.75 && q[i].x in 1.0..after.cols()-2.0 && q[i].y in 1.0..after.rows()-2.0 }
            if(indices.size<8) return null
            a.fromArray(*indices.map { p[it] }.toTypedArray());b.fromArray(*indices.map { q[it] }.toTypedArray())
            transform=Calib3d.findHomography(a,b,Calib3d.RANSAC,1.3,inliers)
            if(transform.empty() || Core.countNonZero(inliers)<maxOf(8,(indices.size*.75).toInt())) return null
            Core.perspectiveTransform(original,projected,transform)
            val result=projected.toArray().toList()
            if(result.size!=4 || result.any { !it.x.isFinite() || !it.y.isFinite() }) return null
            val oldArea=abs(Imgproc.contourArea(original));val area=abs(Imgproc.contourArea(projected))
            if(oldArea<100 || area/oldArea !in .6..1.65 || area>after.total()*1.5) return null
            if(result.zip(quad).any { (x,y) -> hypot(x.x-y.x,x.y-y.y)>75 }) return null
            val convex=MatOfPoint(*result.toTypedArray())
            try { if(!Imgproc.isContourConvex(convex)) return null } finally { convex.release() }
            return result
        } finally {
            listOf(mask,polygon,corners,source,target,back,ok,reverse,errors,backErrors,a,b,inliers,projected,original).forEach { it.release() }
            transform?.release()
        }
    }
    override fun close() { grayBefore?.release();grayBefore=null;anchors=emptyList();beforeAt=0 }
}
