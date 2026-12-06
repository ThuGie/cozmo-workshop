package workshop.cozmo.arcade

import kotlin.math.*

internal data class CameraCalibration(
    val fx: Double,val fy: Double,val cx: Double,val cy: Double,
    val skew: Double=0.0,val width: Int=320,val height: Int=240,
    val distortion: List<Double> = emptyList()
) {
    fun forImage(imageWidth: Int,imageHeight: Int): CameraCalibration {
        val sx=imageWidth.toDouble()/width;val sy=imageHeight.toDouble()/height
        return copy(fx=fx*sx,fy=fy*sy,cx=cx*sx,cy=cy*sy,width=imageWidth,height=imageHeight)
    }
    companion object {
        fun fromFactory(values: FloatArray): CameraCalibration? {
            // NV CameraCalibration::Pack in 3.6.6: five floats, uint16 rows/cols,
            // then eight OpenCV distortion coefficients (56 bytes total).
            if(values.size!=14 || values.take(5).any { !it.isFinite() } || values[0]<=0 || values[1]<=0) return null
            val dimensions=values[5].toRawBits()
            val rows=dimensions and 65535;val cols=dimensions ushr 16
            val distortion=values.drop(6).map { it.toDouble() }
            if(rows !in 1..4096 || cols !in 1..4096 || distortion.any { !it.isFinite() }) return null
            return CameraCalibration(values[0].toDouble(),values[1].toDouble(),values[2].toDouble(),values[3].toDouble(),
                values[4].toDouble(),cols,rows,distortion)
        }
    }
}
internal data class CubeMotion(val objectId: Int, val moving: Boolean, val x: Float, val y: Float, val z: Float, val at: Long)
internal data class FaceTrack(val x: Float, val y: Float, val width: Float, val name: String? = null,val height: Float=width*1.3f)
internal data class CameraRobotPose(val x: Float,val y: Float,val heading: Float,val headAngle: Float,val pitch: Float,val at: Long)
internal data class CameraVector(val right: Double,val down: Double,val forward: Double)
internal data class MarkerPose(val rightMm: Double,val forwardMm: Double,val yaw: Double,
    val confidence: Double,val at: Long,val downMm: Double=0.0,
    val observer: CameraRobotPose?=null,val surfaceNormal: CameraVector?=null) {
    fun robotPoint(): RobotRelativePoint? {
        val pose=observer ?: return null
        if(kotlin.math.abs(at-pose.at)>150) return null
        return pose.cameraPoint(forwardMm,downMm,rightMm)
    }
    fun cube(id: Int)=CubePose(id,rightMm,forwardMm,yaw,confidence,at,downMm,observer,surfaceNormal)
}
internal data class GroundRegion(val points: List<MapPoint>,val confidence: Double,val at: Long)
internal data class CubePose(val cubeId: Int, val rightMm: Double, val forwardMm: Double,
    val yaw: Double, val confidence: Double, val at: Long, val downMm: Double = 0.0, val observer: CameraRobotPose? = null, val surfaceNormal: CameraVector? = null,val markerFace: Int? = null,val stableFrames: Int=0) {
    // Native SAD similarity is not a probability. Require the native cutoff plus
    // three consistent metric poses, instead of silently reapplying a .85 gate.
    val reliable get()=if(markerFace!=null) confidence>1-50.0/255 && stableFrames>=3 else confidence>=.85
}
internal data class RobotRelativePoint(val forward: Double,val right: Double,val height: Double)
internal fun CubePose.robotPoint(center: Boolean = false): RobotRelativePoint? {
    val state=observer ?: return null
    if(kotlin.math.abs(at-state.at)>150) return null
    val normal=if(center) surfaceNormal ?: return null else CameraVector(0.0,0.0,0.0)
    return state.cameraPoint(forwardMm-normal.forward*22,downMm-normal.down*22,rightMm-normal.right*22)
}
internal fun CameraRobotPose.cameraPoint(forward: Double,down: Double,right: Double): RobotRelativePoint {
    // Functional geometry from 3.6.6 Robot constructor / GetCameraPose.
    val cameraForward=17.52+.9976*forward-.0698*down
    val cameraUp=-8-.9976*down-.0698*forward
    val h=headAngle.toDouble()
    val bodyForward=-13+kotlin.math.cos(h)*cameraForward-kotlin.math.sin(h)*cameraUp
    val bodyUp=49+kotlin.math.sin(h)*cameraForward+kotlin.math.cos(h)*cameraUp
    val p=pitch.toDouble()
    return RobotRelativePoint(kotlin.math.cos(p)*bodyForward-kotlin.math.sin(p)*bodyUp,
        right,kotlin.math.sin(p)*bodyForward+kotlin.math.cos(p)*bodyUp)
}
internal data class VisualObstacle(val x: Double,val y: Double,val height: Double,val radius: Double,val confidence: Double,val at: Long)

internal sealed interface ObservationEvent {
    val at: Long
    data class PickedUp(override val at: Long): ObservationEvent
    data class PlacedDown(override val at: Long): ObservationEvent
    data class CubeMoved(val cube: Int, override val at: Long): ObservationEvent
    data class LocalizationLost(override val at: Long): ObservationEvent
}
internal data class RememberedCube(val id: Int,val x: Double,val y: Double,val seenAt: Long,val confidence: Double,val anchoredAt: Long=seenAt)
internal data class MapPoint(val x: Double,val y: Double)
internal class VisualFrameCorrection {
    var rotation=0.0; private set
    private var x=0.0;private var y=0.0
    fun reset() { rotation=0.0;x=0.0;y=0.0 }
    fun point(px: Double,py: Double)=MapPoint(px*cos(rotation)-py*sin(rotation)+x,px*sin(rotation)+py*cos(rotation)+y)
    fun correct(matches: List<Pair<MapPoint,MapPoint>>,robot: CameraRobotPose): Boolean {
        if(matches.size<2) return false
        val spread=matches.maxOf { a -> matches.maxOf { b -> hypot(a.first.x-b.first.x,a.first.y-b.first.y) } }
        if(spread<100) return false
        val raw=MapPoint(matches.map { it.first.x }.average(),matches.map { it.first.y }.average())
        val known=MapPoint(matches.map { it.second.x }.average(),matches.map { it.second.y }.average())
        var dot=0.0;var cross=0.0
        for((a,b) in matches) {
            val ax=a.x-raw.x;val ay=a.y-raw.y;val bx=b.x-known.x;val by=b.y-known.y
            dot+=ax*bx+ay*by;cross+=ax*by-ay*bx
        }
        val angle=atan2(cross,dot)
        val delta=atan2(sin(angle-rotation),cos(angle-rotation))
        if(abs(delta)>.15) return false
        val tx=known.x-raw.x*cos(angle)+raw.y*sin(angle)
        val ty=known.y-raw.x*sin(angle)-raw.y*cos(angle)
        val residual=matches.maxOf { (a,b) -> hypot(a.x*cos(angle)-a.y*sin(angle)+tx-b.x,a.x*sin(angle)+a.y*cos(angle)+ty-b.y) }
        val current=point(robot.x.toDouble(),robot.y.toDouble())
        val proposed=MapPoint(robot.x*cos(angle)-robot.y*sin(angle)+tx,robot.x*sin(angle)+robot.y*cos(angle)+ty)
        if(residual>12 || hypot(current.x-proposed.x,current.y-proposed.y)>60) return false
        val oldCenter=point(raw.x,raw.y)
        rotation+=delta*.2
        val center=MapPoint(oldCenter.x+(known.x-oldCenter.x)*.2,oldCenter.y+(known.y-oldCenter.y)*.2)
        x=center.x-raw.x*cos(rotation)+raw.y*sin(rotation)
        y=center.y-raw.x*sin(rotation)-raw.y*cos(rotation)
        return true
    }
}
internal class LocalWorld {
    var generation = 0L; private set
    private val correction=VisualFrameCorrection()
    private var lastVisualFrame=0L
    private val positions = mutableMapOf<Int, RememberedCube>()
    private val obstacles=mutableMapOf<Pair<Int,Int>,VisualObstacle>()
    private var carriedPose: CubePose?=null
    private fun carriedObstacle(obstacle: VisualObstacle,now: Long): Boolean {
        val pose=carriedPose?.takeIf { now-it.at in 0..499 && it.reliable } ?: return false
        val center=cubeCenter(pose) ?: return false
        val height=pose.robotPoint(center=true)?.height ?: return false
        return hypot(center.x-obstacle.x,center.y-obstacle.y)<28 && abs(height-obstacle.height)<28
    }
    fun removeCubeVolume(pose: CubePose) {
        val center=cubeCenter(pose) ?: return
        val height=pose.robotPoint(center=true)?.height ?: return
        obstacles.entries.removeAll { (_,obstacle) -> hypot(center.x-obstacle.x,center.y-obstacle.y)<28 && abs(height-obstacle.height)<28 }
    }
    fun observeObstacles(observed: List<VisualObstacle>,now: Long) {
        obstacles.entries.removeAll { now-it.value.at>8000 }
        observed.filter { it.confidence>=.75 && now-it.at in 0..650 }.forEach { obstacle ->
            val p=correction.point(obstacle.x,obstacle.y)
            val cell=floor(p.x/25).toInt() to floor(p.y/25).toInt()
            obstacles[cell]=obstacle.copy(x=p.x,y=p.y)
        }
        while(obstacles.size>256) obstacles.remove(obstacles.minByOrNull { it.value.at }!!.key)
    }
    private val floorCells=mutableMapOf<Pair<Int,Int>,Long>()
    private val probes=mutableMapOf<Triple<Int,Int,Int>,Long>()
    private fun cell(point: MapPoint)=floor(point.x/25).toInt() to floor(point.y/25).toInt()
    private fun inside(point: MapPoint,polygon: List<MapPoint>): Boolean {
        var sign=0
        for(i in polygon.indices) {
            val a=polygon[i];val b=polygon[(i+1)%polygon.size]
            val cross=(b.x-a.x)*(point.y-a.y)-(b.y-a.y)*(point.x-a.x)
            if(abs(cross)<1e-6) continue
            val direction=if(cross>0) 1 else -1
            if(sign!=0 && sign!=direction) return false
            sign=direction
        }
        return polygon.size>=3
    }
    fun observeGround(regions: List<GroundRegion>,now: Long) {
        floorCells.entries.removeAll { now-it.value>20000 }
        for(region in regions) {
            if(region.confidence<.8 || now-region.at !in 0..650) continue
            val polygon=region.points.map { correction.point(it.x,it.y) }
            if(polygon.size<3) continue
            val minX=floor(polygon.minOf { it.x }/25).toInt();val maxX=floor(polygon.maxOf { it.x }/25).toInt()
            val minY=floor(polygon.minOf { it.y }/25).toInt();val maxY=floor(polygon.maxOf { it.y }/25).toInt()
            if(maxX-minX>40 || maxY-minY>40) continue
            for(x in minX..maxX) for(y in minY..maxY) {
                val point=MapPoint(x*25.0+12.5,y*25.0+12.5)
                if(inside(point,polygon)) floorCells[x to y]=region.at
            }
        }
        while(floorCells.size>1000) floorCells.remove(floorCells.minByOrNull { it.value }!!.key)
    }
    fun groundKnown(point: MapPoint,now: Long): Boolean {
        val origin=cell(point)
        return (-1..1).any { dx -> (-1..1).any { dy ->
            val key=(origin.first+dx) to (origin.second+dy)
            val at=floorCells[key]
            at!=null && now-at in 0..20000 && hypot(key.first*25+12.5-point.x,key.second*25+12.5-point.y)<=22
        } }
    }
    fun runway(robot: Telemetry,now: Long,maxDistance: Double=250.0): Double {
        val origin=robotPosition(robot);val heading=mapHeading(robot.heading.toDouble())
        val c=cos(heading);val sn=sin(heading)
        var free=0.0
        for(distance in 10..maxDistance.toInt() step 10) {
            val center=MapPoint(origin.x+c*distance,origin.y+sn*distance)
            if(occupied(center,now,45.0) || !listOf(-25.0,0.0,25.0).all { side ->
                groundKnown(MapPoint(center.x-sn*side,center.y+c*side),now)
            }) break
            free=distance.toDouble()
        }
        return free
    }
    fun takeProbe(robot: Telemetry,now: Long): Boolean {
        probes.entries.removeAll { now-it.value>60000 }
        val key=Triple(floor(robot.x/60).toInt(),floor(robot.y/60).toInt(),floor((robot.heading+Math.PI)/(Math.PI/4)).toInt())
        if(probes.containsKey(key) || pathBlocked(robot,now,100.0)) return false
        probes[key]=now
        return true
    }
    fun robotPosition(robot: Telemetry)=correction.point(robot.x.toDouble(),robot.y.toDouble())
    fun mapPoint(raw: MapPoint)=correction.point(raw.x,raw.y)
    fun mapHeading(raw: Double)=raw+correction.rotation
    fun rawHeading(mapHeading: Double)=mapHeading-correction.rotation
    fun cubeCenter(pose: CubePose): MapPoint? {
        val observer=pose.observer ?: return null
        val p=pose.robotPoint(center=true) ?: return null
        val h=observer.heading.toDouble()
        return correction.point(observer.x+p.forward*cos(h)+p.right*sin(h),observer.y+p.forward*sin(h)-p.right*cos(h))
    }
    fun approachGoal(pose: CubePose,standoff: Double): Pair<MapPoint,Double>? {
        val observer=pose.observer ?: return null
        val face=pose.robotPoint() ?: return null
        val n=pose.surfaceNormal ?: return null
        val zero=observer.cameraPoint(0.0,0.0,0.0)
        val direction=observer.cameraPoint(n.forward,n.down,n.right)
        val nf=direction.forward-zero.forward;val nr=direction.right-zero.right
        val length=hypot(nf,nr)
        if(length<.6) return null
        val h=observer.heading.toDouble()
        val surface=correction.point(observer.x+face.forward*cos(h)+face.right*sin(h),observer.y+face.forward*sin(h)-face.right*cos(h))
        val heading=h+correction.rotation
        val nx=(nf*cos(heading)+nr*sin(heading))/length
        val ny=(nf*sin(heading)-nr*cos(heading))/length
        return MapPoint(surface.x+nx*standoff,surface.y+ny*standoff) to atan2(-ny,-nx)
    }
    fun occupied(point: MapPoint,now: Long,clearance: Double=60.0): Boolean =
        cliffEdges.any { hypot(it.x-point.x,it.y-point.y)<maxOf(45.0,clearance-15) } || positions.values.any { it.confidence>=.8 && now-it.seenAt in 0..45000 && hypot(it.x-point.x,it.y-point.y)<clearance } ||
            obstacles.values.any { !carriedObstacle(it,now) && now-it.at in 0..8000 && hypot(it.x-point.x,it.y-point.y)<it.radius+clearance-25 }
    fun segmentClear(a: MapPoint,b: MapPoint,now: Long,clearance: Double=60.0): Boolean {
        val steps=kotlin.math.ceil(hypot(b.x-a.x,b.y-a.y)/15).toInt().coerceAtLeast(1)
        return (0..steps).all { i ->
            val t=i.toDouble()/steps
            val point=MapPoint(a.x+(b.x-a.x)*t,a.y+(b.y-a.y)*t)
            !occupied(point,now,clearance)
        }
    }
    var pathBlockReason="No measured blocker";private set
    fun pathBlocked(robot: Telemetry,now: Long,distance: Double=140.0,target: CubePose?=null): Boolean {
        val position=correction.point(robot.x.toDouble(),robot.y.toDouble())
        val heading=robot.heading+correction.rotation
        val c=cos(heading);val s=sin(heading)
        val targetCenter=target?.takeIf { it.reliable && now-it.at in 0..499 }?.let(::cubeCenter)
        val targetHeight=target?.robotPoint(center=true)?.height
        if(cliffEdges.any { edge ->
            val x=edge.x-position.x;val y=edge.y-position.y
            x*c+y*s in 0.0..distance+35 && abs(x*s-y*c)<65
        }) { pathBlockReason="Previously sensed cliff ahead";return true }
        return obstacles.values.any {
            val x=it.x-position.x;val y=it.y-position.y
            // Intentional cube contact may ignore only that fresh cube's footprint,
            // not a corridor beyond it, a neighboring object or a taller obstacle.
            val belongsToTarget=targetCenter!=null && targetHeight!=null &&
                hypot(it.x-targetCenter.x,it.y-targetCenter.y)<=36 && it.height<=targetHeight+28
            val blocked=!belongsToTarget && !carriedObstacle(it,now) && now-it.at in 0..8000 && x*c+y*s in 0.0..distance && kotlin.math.abs(x*s-y*c)<it.radius+30
            if(blocked) pathBlockReason="obstacle forward=${(x*c+y*s).toInt()} mm, side=${(x*s-y*c).toInt()} mm, height=${it.height.toInt()} mm"+
                (targetCenter?.let { target -> "; distance from target center=${hypot(it.x-target.x,it.y-target.y).toInt()} mm" } ?: "")
            blocked
        }
    }
    private data class SearchView(val point: MapPoint,val heading: Double,val at: Long)
    private val searchViews=java.util.ArrayDeque<SearchView>()
    fun cubeSearchHeadings(robot: Telemetry,now: Long,limit: Int=3): List<Double> {
        val origin=robotPosition(robot)
        val current=mapHeading(robot.heading.toDouble())
        return (0 until 12).map { -Math.PI+it*Math.PI/6 }.filter { angle ->
            searchViews.none { previous ->
                now-previous.at in 0..60000 && hypot(origin.x-previous.point.x,origin.y-previous.point.y)<30 &&
                    abs(atan2(sin(angle-previous.heading),cos(angle-previous.heading)))<.26
            }
        }.sortedBy { abs(atan2(sin(it-current),cos(it-current))) }.take(limit).map(::rawHeading)
    }
    fun recordCubeSearchView(robot: Telemetry,at: Long) {
        searchViews.addLast(SearchView(robotPosition(robot),mapHeading(robot.heading.toDouble()),at))
        while(searchViews.size>36) searchViews.removeFirst()
    }
    private val visited = mutableMapOf<Pair<Int,Int>,Int>()
    private var lastVisited: Pair<Int,Int>?=null
    private val cliffEdges=mutableListOf<MapPoint>()
    fun observeCliff(robot: Telemetry) {
        val origin=robotPosition(robot);val heading=mapHeading(robot.heading.toDouble())
        val edge=MapPoint(origin.x+35*cos(heading),origin.y+35*sin(heading))
        if(cliffEdges.none { hypot(it.x-edge.x,it.y-edge.y)<25 }) cliffEdges+=edge
        while(cliffEdges.size>128) cliffEdges.removeAt(0)
        traversalFailed(robot,android.os.SystemClock.elapsedRealtime())
    }
    private val movedAt=mutableMapOf<Int,Long>()
    // Bearings for looking only. Movement invalidates a cube's metric landmark,
    // but does not erase where to start visual reacquisition.
    private val searchHints=mutableMapOf<Int,RememberedCube>()
    private val missedViews=mutableMapOf<Int,Long>()
    fun missedCubeView(id: Int,now: Long) { missedViews[id]=now }
    fun searchHint(id: Int,now: Long)=positions[id]?.takeIf { it.confidence>=.8 && it.seenAt<=now } ?: searchHints[id]?.takeIf { now-it.seenAt in 0..60000 }
    fun nearestSearchHint(robot: Telemetry,now: Long,ids: List<Int>): RememberedCube? {
        val origin=robotPosition(robot)
        return ids.filter { id -> missedViews[id]?.let { now-it<20000 }!=true }
            .mapNotNull { searchHint(it,now) }.minByOrNull { hypot(it.x-origin.x,it.y-origin.y) }
    }
    private var explorationGoal: MapPoint?=null
    private var explorationGoalAt=0L
    private data class FailedTraversal(val x: Float,val y: Float,val heading: Float,val at: Long)
    private val failedTraversals=java.util.ArrayDeque<FailedTraversal>()
    fun traversalFailed(robot: Telemetry,now: Long) {
        explorationGoal=null
        failedTraversals.addLast(FailedTraversal(robot.x,robot.y,robot.heading,now))
        while(failedTraversals.size>16) failedTraversals.removeFirst()
    }
    fun invalidate() { carriedPose=null;generation++;correction.reset();lastVisualFrame=0L;positions.clear();obstacles.clear();floorCells.clear();probes.clear();searchViews.clear();visited.clear();failedTraversals.clear();movedAt.clear();searchHints.clear();missedViews.clear();cliffEdges.clear();explorationGoal=null;lastVisited=null }
    fun forget(id: Int, observedAt: Long? = null) {
        positions.remove(id)?.let { searchHints[id]=it }
        if(observedAt!=null) movedAt[id]=observedAt
    }
    fun observeFrame(poses: List<CubePose>,now: Long,held: Int?) {
        carriedPose=poses.firstOrNull { it.cubeId==held && now-it.at in 0..499 }
        val frameAt=poses.maxOfOrNull { it.at } ?: return
        if(frameAt<=lastVisualFrame) return
        lastVisualFrame=frameAt
        val raw=poses.filter { it.cubeId!=held && it.reliable && now-it.at in 0..499 && it.at>=(movedAt[it.cubeId] ?: 0L) }.mapNotNull { pose ->
            val observer=pose.observer ?: return@mapNotNull null
            val relative=pose.robotPoint(center=true) ?: return@mapNotNull null
            val h=observer.heading.toDouble()
            pose to MapPoint(observer.x+relative.forward*cos(h)+relative.right*sin(h),observer.y+relative.forward*sin(h)-relative.right*cos(h))
        }
        val anchors=raw.filter { (pose,_) ->
            val known=positions[pose.cubeId]
            pose.confidence>=.9 && known!=null && now-known.seenAt<10000 && now-known.anchoredAt<45000 && now-(movedAt[pose.cubeId] ?: 0L)>1500
        }.map { (pose,point) -> point to positions.getValue(pose.cubeId).let { MapPoint(it.x,it.y) } }
        raw.firstOrNull()?.first?.observer?.let {
            val before=correction.point(it.x.toDouble(),it.y.toDouble())
            val angle=correction.rotation
            if(correction.correct(anchors,it)) {
                val after=correction.point(it.x.toDouble(),it.y.toDouble())
                if(hypot(before.x-after.x,before.y-after.y)>5 || abs(angle-correction.rotation)>.02) {
                    floorCells.clear();obstacles.clear()
                }
            }
        }
        for((pose,point) in raw) {
            missedViews.remove(pose.cubeId)
            val observed=correction.point(point.x,point.y)
            val known=positions[pose.cubeId]
            positions[pose.cubeId]=if(known==null || known.confidence<.8 || now-known.anchoredAt>45000) {
                RememberedCube(pose.cubeId,observed.x,observed.y,pose.at,pose.confidence)
            } else {
                val error=hypot(observed.x-known.x,observed.y-known.y)
                known.copy(seenAt=pose.at,confidence=if(error<=40) pose.confidence else .5)
            }
        }
    }
    fun headingTo(robot: Telemetry,cube: RememberedCube): Double {
        val p=correction.point(robot.x.toDouble(),robot.y.toDouble())
        return atan2(cube.y-p.y,cube.x-p.x)-correction.rotation
    }
    fun remembered(id: Int,now: Long)=positions[id]?.takeIf { it.confidence>=.8 && now-it.seenAt in 0..45000 }
    fun nearest(robot: Telemetry,now: Long,ids: List<Int>): RememberedCube? {
        val p=correction.point(robot.x.toDouble(),robot.y.toDouble())
        return positions.values.filter { it.id in ids && it.confidence>=.8 && now-it.seenAt in 0..45000 && hypot(it.x-p.x,it.y-p.y)<1200 }
            .minByOrNull { hypot(it.x-p.x,it.y-p.y) }
    }
    fun visit(robot: Telemetry) {
        val p=correction.point(robot.x.toDouble(),robot.y.toDouble())
        val now=android.os.SystemClock.elapsedRealtime()
        // Only the floor under the robot is established by current contact.
        if(!robot.unsafe && !robot.onCharger) {
            val heading=mapHeading(robot.heading.toDouble());val c=cos(heading);val sn=sin(heading)
            for(forward in -35..35 step 10) for(side in -25..25 step 10) {
                if((forward/40.0).pow(2)+(side/30.0).pow(2)>1) continue
                floorCells[cell(MapPoint(p.x+c*forward-sn*side,p.y+sn*forward+c*side))]=now
            }
        }
        val cell=floor(p.x/100).toInt() to floor(p.y/100).toInt()
        if(cell==lastVisited) return
        lastVisited=cell
        visited[cell]=(visited[cell] ?: 0)+1
        if(visited.size>1000) visited.clear()
    }
    fun explorationHeading(robot: Telemetry,now: Long): Double {
        while(failedTraversals.peekFirst()?.let { now-it.at>60000 }==true) failedTraversals.removeFirst()
        val position=correction.point(robot.x.toDouble(),robot.y.toDouble())
        val heading=robot.heading+correction.rotation
        if(explorationGoal?.let { hypot(it.x-position.x,it.y-position.y)<120 || now-explorationGoalAt>180000 }==true) explorationGoal=null
        val goalHeading=explorationGoal?.let { atan2(it.y-position.y,it.x-position.x) }
        val headings=(listOf(0.0,-.45,.45,-.9,.9,-1.5,1.5,-2.3,2.3,Math.PI).map { heading+it }+listOfNotNull(goalHeading)).distinct()
        val cubes=positions.values.filter { it.confidence>=.8 && now-it.seenAt in 0..45000 }
        val selected=headings.minBy { angle ->
            val dx=kotlin.math.cos(angle);val dy=kotlin.math.sin(angle)
            val revisits=listOf(150,350,600).sumOf { distance ->
                val cell=floor((position.x+distance*dx)/100).toInt() to floor((position.y+distance*dy)/100).toInt()
                minOf(visited[cell] ?: 0,20)
            }
            val goalPenalty=goalHeading?.let { abs(atan2(sin(angle-it),cos(angle-it)))*24 } ?: 0.0
            val occupied=cubes.count { cube ->
                val x=cube.x-position.x;val y=cube.y-position.y
                val along=x*dx+y*dy
                along in 0.0..300.0 && kotlin.math.abs(x*dy-y*dx)<75
            }
            val failed=failedTraversals.count { previous ->
                val delta=angle-correction.rotation-previous.heading
                kotlin.math.hypot((previous.x-robot.x).toDouble(),(previous.y-robot.y).toDouble())<130 &&
                    kotlin.math.abs(kotlin.math.atan2(kotlin.math.sin(delta),kotlin.math.cos(delta)))<.5
            }
            val blocked=obstacles.values.count {
                val x=it.x-position.x;val y=it.y-position.y
                now-it.at in 0..8000 && x*dx+y*dy in 0.0..300.0 && kotlin.math.abs(x*dy-y*dx)<it.radius+35
            }
            val known=groundKnown(MapPoint(position.x+100*dx,position.y+100*dy),now)
            blocked*3000+occupied*2000+failed*1000+(if(known) 0 else 12)+revisits*28+goalPenalty+kotlin.math.abs(angle-heading)*4
        }
        if(explorationGoal==null || goalHeading?.let { abs(atan2(sin(selected-it),cos(selected-it)))>.6 }==true) {
            // A destination expresses intent, not a certificate of free floor.
            explorationGoal=MapPoint(position.x+900*cos(selected),position.y+900*sin(selected));explorationGoalAt=now
        }
        return selected-correction.rotation
    }

}

internal sealed interface ActionOutcome {
    data class Completed(val activity: String): ActionOutcome
    data class Failed(val activity: String, val reason: String): ActionOutcome
    data class Cancelled(val activity: String): ActionOutcome
}
