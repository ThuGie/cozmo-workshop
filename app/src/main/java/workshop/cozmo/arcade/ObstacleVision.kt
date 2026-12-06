package workshop.cozmo.arcade

import android.graphics.Bitmap
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.calib3d.Calib3d
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import org.opencv.video.Video
import kotlin.math.*

/** Temporal triangulation from real camera frames and measured robot poses.
 * Empty output means insufficient evidence, never that the floor is clear.
 * Operating thresholds require physical calibration; cliff protection is separate. */
internal class ObstacleVision: AutoCloseable {
    private data class V(val x: Double,val y: Double,val z: Double) {
        operator fun plus(b: V)=V(x+b.x,y+b.y,z+b.z)
        operator fun minus(b: V)=V(x-b.x,y-b.y,z-b.z)
        operator fun times(t: Double)=V(x*t,y*t,z*t)
        fun dot(b: V)=x*b.x+y*b.y+z*b.z
        fun length()=sqrt(dot(this))
        fun unit()=this*(1/length().coerceAtLeast(1e-9))
    }
    @Volatile var available=false;private set
    @Volatile var ground: List<GroundRegion> = emptyList();private set
    @Volatile var depthAnchors: List<DepthScaleAnchor> = emptyList();private set
    private var anchor: Mat?=null
    private var anchorPose: CameraRobotPose?=null
    private var anchorAt=0L
    @Volatile private var resetPending=true
    fun invalidate() { resetPending=true }
    private fun reset() { anchor?.release();anchor=null;anchorPose=null;anchorAt=0;available=false;ground=emptyList();depthAnchors=emptyList() }
    private fun replace(gray: Mat,pose: CameraRobotPose,at: Long) {
        anchor?.release();anchor=gray.clone();anchorPose=pose;anchorAt=at
    }
    private fun world(pose: CameraRobotPose,f: Double,d: Double,r: Double): V {
        val p=pose.cameraPoint(f,d,r);val h=pose.heading.toDouble()
        return V(pose.x+p.forward*cos(h)+p.right*sin(h),pose.y+p.forward*sin(h)-p.right*cos(h),p.height)
    }
    private fun rays(points: MatOfPoint2f,c: CameraCalibration,pose: CameraRobotPose): List<V> {
        val matrix=Mat.eye(3,3,CvType.CV_64F)
        val distortion=MatOfDouble(*(if(c.distortion.isEmpty()) List(8) { 0.0 } else c.distortion).toDoubleArray())
        val normalized=MatOfPoint2f()
        // Explicitly remove skew: OpenCV's pinhole functions use fx/fy/cx/cy.
        val deskewed=MatOfPoint2f(*points.toArray().map { Point(it.x-c.fx*c.skew*(it.y-c.cy)/c.fy,it.y) }.toTypedArray())
        try {
            matrix.put(0,0,c.fx);matrix.put(1,1,c.fy);matrix.put(0,2,c.cx);matrix.put(1,2,c.cy)
            Calib3d.undistortPoints(deskewed,normalized,matrix,distortion)
            val origin=world(pose,0.0,0.0,0.0)
            return normalized.toArray().map { (world(pose,1.0,it.y,it.x)-origin).unit() }
        } finally { matrix.release();distortion.release();normalized.release();deskewed.release() }
    }
    private fun rotationSeeds(directions: List<V>,c: CameraCalibration,pose: CameraRobotPose): Array<Point> {
        val origin=world(pose,0.0,0.0,0.0)
        val forward=(world(pose,1.0,0.0,0.0)-origin).unit()
        val down=(world(pose,0.0,1.0,0.0)-origin).unit()
        val right=(world(pose,0.0,0.0,1.0)-origin).unit()
        fun d(i: Int)=c.distortion.getOrElse(i) { 0.0 }
        return directions.map { ray ->
            val z=ray.dot(forward)
            if(z<=.05) Point(-1000.0,-1000.0) else {
                val x=ray.dot(right)/z;val y=ray.dot(down)/z
                val r2=x*x+y*y;val r4=r2*r2;val r6=r4*r2
                val radial=(1+d(0)*r2+d(1)*r4+d(4)*r6)/(1+d(5)*r2+d(6)*r4+d(7)*r6)
                val xd=x*radial+2*d(2)*x*y+d(3)*(r2+2*x*x)
                val yd=y*radial+d(2)*(r2+2*y*y)+2*d(3)*x*y
                Point(c.fx*xd+c.fx*c.skew*yd+c.cx,c.fy*yd+c.cy)
            }
        }.toTypedArray()
    }
    fun scan(bitmap: Bitmap,calibration: CameraCalibration?,pose: CameraRobotPose?,at: Long,ignored: List<MarkerCandidate> = emptyList()): List<VisualObstacle> {
        if(resetPending) { resetPending=false;reset() }
        ground=emptyList();available=false
        if(calibration==null || pose==null || abs(at-pose.at)>150 || !OpenCVLoader.initLocal()) return emptyList()
        available=true
        val rgba=Mat();val gray=Mat()
        try {
            Utils.bitmapToMat(bitmap,rgba);Imgproc.cvtColor(rgba,gray,Imgproc.COLOR_RGBA2GRAY)
            val previous=anchor;val before=anchorPose
            if(previous==null || before==null || previous.size()!=gray.size() || at-anchorAt>2200) {
                replace(gray,pose,at);return emptyList()
            }
            val originA=world(before,0.0,0.0,0.0);val originB=world(pose,0.0,0.0,0.0)
            val baseline=(originB-originA).length()
            val yaw=atan2(sin((pose.heading-before.heading).toDouble()),cos((pose.heading-before.heading).toDouble()))
            if(baseline>60 || abs(yaw)>.35 || abs(pose.headAngle-before.headAngle)>.65 || abs(pose.pitch-before.pitch)>.1) {
                replace(gray,pose,at);return emptyList()
            }
            if(baseline<12) return emptyList()
            val corners=MatOfPoint();val source=MatOfPoint2f();val target=MatOfPoint2f();val back=MatOfPoint2f()
            val status=MatOfByte();val backStatus=MatOfByte();val error=MatOfFloat();val backError=MatOfFloat()
            try {
                Imgproc.goodFeaturesToTrack(previous,corners,180,.008,4.0)
                source.fromArray(*corners.toArray())
                if(source.empty()) { replace(gray,pose,at);return emptyList() }
                val c=calibration.forImage(bitmap.width,bitmap.height)
                val raysA=rays(source,c,before)
                target.fromArray(*rotationSeeds(raysA,c,pose))
                back.fromArray(*source.toArray())
                val criteria=TermCriteria(TermCriteria.COUNT+TermCriteria.EPS,30,.01)
                Video.calcOpticalFlowPyrLK(previous,gray,source,target,status,error,Size(21.0,21.0),3,criteria,Video.OPTFLOW_USE_INITIAL_FLOW,1e-4)
                Video.calcOpticalFlowPyrLK(gray,previous,target,back,backStatus,backError,Size(21.0,21.0),3,criteria,Video.OPTFLOW_USE_INITIAL_FLOW,1e-4)
                val a=source.toArray();val b=target.toArray();val returned=back.toArray()
                val ok=status.toArray();val reverseOk=backStatus.toArray();val errors=error.toArray()
                val raysB=rays(target,c,pose)
                val samples=mutableListOf<Pair<V,Double>>()
                val groundSamples=mutableListOf<V>()
                val scaleSamples=mutableListOf<DepthScaleAnchor>()
                for(i in a.indices) {
                    if(i>=b.size || i>=returned.size || i>=ok.size || i>=reverseOk.size || i>=errors.size || ok[i].toInt()==0 || reverseOk[i].toInt()==0 || errors[i]>15) continue
                    if(hypot(a[i].x-returned[i].x,a[i].y-returned[i].y)>1.0) continue
                    if(b[i].x !in 3.0..bitmap.width-4.0 || b[i].y !in 3.0..bitmap.height-4.0) continue
                    // The robot's positively identified carried cube is not a static scene obstacle.
                    if(ignored.any { marker ->
                        val minX=marker.corners.minOf { it.x };val maxX=marker.corners.maxOf { it.x }
                        val minY=marker.corners.minOf { it.y };val maxY=marker.corners.maxOf { it.y }
                        val px=(maxX-minX)*.3;val py=(maxY-minY)*.3
                        b[i].x in minX-px..maxX+px && b[i].y in minY-py..maxY+py
                    }) continue
                    val u=raysA[i];val v=raysB[i];val cosine=u.dot(v)
                    val denominator=1-cosine*cosine
                    if(denominator<.0003) continue
                    val w=originA-originB;val d=u.dot(w);val e=v.dot(w)
                    val ta=(cosine*e-d)/denominator;val tb=(e-cosine*d)/denominator
                    if(ta !in 30.0..700.0 || tb !in 30.0..700.0) continue
                    val pointA=originA+u*ta;val pointB=originB+v*tb;val gap=(pointA-pointB).length()
                    if(gap>5) continue
                    val point=(pointA+pointB)*.5
                    if(hypot(point.x-pose.x,point.y-pose.y)>450) continue
                    val heading=pose.heading.toDouble()
                    val robotForward=(point.x-pose.x)*cos(heading)+(point.y-pose.y)*sin(heading)
                    val robotSide=(point.x-pose.x)*sin(heading)-(point.y-pose.y)*cos(heading)
                    // Head parallax also sees the robot's own fixed body/forks.
                    // Its occupied body footprint must not become a scene obstacle.
                    if(robotForward in -43.0..32.1 && abs(robotSide)<37 && point.z in 0.0..90.0) continue
                    // A half-pixel bearing error grows drastically at weak
                    // parallax. Do not turn uncertain floor into raised obstacles.
                    val depthError=ta*.75/c.fx/sqrt(denominator)
                    val heightError=depthError*abs(u.z)+ta*.75/c.fy+gap/2
                    if(gap<3 && depthError<30 && heightError<12)
                        scaleSamples+=DepthScaleAnchor(point.x,point.y,point.z,at)
                    if(point.z in -7.0..10.0 && gap<3 && heightError<10) groundSamples+=point
                    if(point.z !in 16.0..220.0 || point.z-heightError<16 || depthError>35) continue
                    samples+=point to (1-gap/8).coerceIn(0.0,1.0)
                }
                depthAnchors=scaleSamples.take(80)
                val obstacles=samples.groupBy { floor(it.first.x/25).toInt() to floor(it.first.y/25).toInt() }.values.mapNotNull { group ->
                    if(group.size<3) return@mapNotNull null
                    val confidence=group.map { it.second }.average()
                    if(confidence<.75) return@mapNotNull null
                    VisualObstacle(group.map { it.first.x }.average(),group.map { it.first.y }.average(),
                        group.map { it.first.z }.average(),25.0,confidence,at)
                }
                if(groundSamples.size>=6) {
                    val points=MatOfPoint(*groundSamples.map { Point(it.x,it.y) }.toTypedArray())
                    val hull=MatOfInt()
                    try {
                        Imgproc.convexHull(points,hull)
                        val polygon=hull.toArray().map { groundSamples[it] }.map { MapPoint(it.x,it.y) }
                        if(polygon.size>=3) ground=listOf(GroundRegion(polygon,.85,at))
                    } finally { points.release();hull.release() }
                }
                replace(gray,pose,at)
                return obstacles
            } finally { listOf(corners,source,target,back,status,backStatus,error,backError).forEach { it.release() } }
        } finally { rgba.release();gray.release() }
    }
    override fun close() { reset() }
}
