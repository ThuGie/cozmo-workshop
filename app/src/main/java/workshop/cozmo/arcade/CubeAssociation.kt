package workshop.cozmo.arcade

import android.graphics.Bitmap
import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlin.math.*

/** Correlates a radio-addressed LED pulse with a visible printed square.
 * No identity is assigned from a square alone or from course QR markers. */
internal object CubeAssociation {
    fun brightnessResponse(dark: Bitmap, lit: Bitmap, marker: MarkerCandidate): Double {
        if(dark.width!=lit.width || dark.height!=lit.height) return 0.0
        val q=marker.corners
        val width=q.maxOf { it.x }-q.minOf { it.x }
        val height=q.maxOf { it.y }-q.minOf { it.y }
        val left=(q.minOf { it.x }-width*.4).toInt().coerceIn(0,dark.width-1)
        val right=(q.maxOf { it.x }+width*.4).toInt().coerceIn(left+1,dark.width)
        val top=(q.minOf { it.y }-height*.9).toInt().coerceIn(0,dark.height-1)
        val bottom=(q.minOf { it.y }+height*.45).toInt().coerceIn(top+1,dark.height)
        fun luma(c: Int)=(((c shr 16) and 255)*30+((c shr 8) and 255)*59+(c and 255)*11)/100.0
        var global=0.0;var globalCount=0
        for(y in 0 until dark.height step 12) for(x in 0 until dark.width step 12) {
            global+=luma(lit.getPixel(x,y))-luma(dark.getPixel(x,y));globalCount++
        }
        global/=globalCount.coerceAtLeast(1)
        var gain=0.0;var bright=0;var count=0
        for(y in top until bottom step 2) for(x in left until right step 2) {
            val delta=luma(lit.getPixel(x,y))-luma(dark.getPixel(x,y))-global
            gain+=delta.coerceAtLeast(0.0);if(delta>22) bright++;count++
        }
        return if(count>0 && bright.toDouble()/count>.018) gain/count else 0.0
    }
    fun identify(dark: Bitmap,lit: Bitmap,markers: List<MarkerCandidate>): MarkerCandidate? {
        val scored=markers.map { it to brightnessResponse(dark,lit,it) }.sortedByDescending { it.second }
        val best=scored.firstOrNull() ?: return null
        if(best.second<2.5) return null
        val rival=scored.firstOrNull { (m,_) -> hypot(m.centerX-best.first.centerX,m.centerY-best.first.centerY)>25 }
        if(rival!=null && rival.second>best.second*.7) return null
        return best.first
    }
}
internal suspend fun RobotSession.associateVisibleCubes(): Int {
    val vision=robot.cubeVision ?: return 0
    val token=actionEpoch;val owner=actionOwner
    fun safe() {
        check(owns(token,owner) && robot.telemetryFresh && robot.telemetry?.blocked==false) { "Cube identification interrupted" }
    }
    suspend fun frameAfter(after: Long): Bitmap {
        check(waitUntil(1400) { robot.cameraFresh && robot.cameraImageAt>after }) { "Waiting for a new cube camera view" }
        safe()
        return robot.image ?: error("Cube camera unavailable")
    }
    check(headTo(-.1f)) { "Couldn't look toward the cubes" }
    robot.stop();delay(300)
    var learned=0
    try {
        for((index,id) in robot.cubeIds.withIndex()) {
            safe()
            val type=robot.cubeType(id) ?: continue
            // Native marker recognition runs continuously; do not interrupt a tracked
            // cube just because another rectangle is visible elsewhere in the image.
            if(freshCube(id)!=null) continue
            robot.cubeIds.indices.forEach { robot.lightCube(it,0) }
            delay(220)
            val dark=frameAfter(SystemClock.elapsedRealtime())
            val candidates=vision.visibleMarkers.filter { SystemClock.elapsedRealtime()-it.at in 0..650 }
            if(candidates.isEmpty()) break
            val head=robot.telemetry?.headAngle ?: continue
            val litAt=SystemClock.elapsedRealtime()
            robot.lightCube(index,0xffffff);delay(260)
            val lit=frameAfter(litAt+100)
            safe()
            if(abs((robot.telemetry?.headAngle ?: head)-head)>.025f) continue
            val first=CubeAssociation.identify(dark,lit,candidates)
            robot.lightCube(index,0)
            if(first==null) continue
            delay(220)
            val secondDark=frameAfter(SystemClock.elapsedRealtime())
            val secondAt=SystemClock.elapsedRealtime()
            robot.lightCube(index,0xffffff);delay(260)
            val secondLit=frameAfter(secondAt+100)
            val second=CubeAssociation.identify(secondDark,secondLit,vision.visibleMarkers)
            robot.lightCube(index,0)
            if(second!=null) {
                val tolerance=max(3.0,(first.corners.maxOf { it.x }-first.corners.minOf { it.x })*.15)
                val differences=first.pixels.indices.count { first.pixels[it]!=second.pixels[it] }
                if(hypot(first.centerX-second.centerX,first.centerY-second.centerY)<=tolerance &&
                    differences<=100 && vision.learnFromPulse(first,type)) learned++
            }
        }
    } finally { if(owns(token,owner)) robot.cubeIds.indices.forEach { robot.lightCube(it,0) } }
    return learned
}

internal fun RobotSession.identifyCubes() = runActivity("Recognizing my cubes") {
    // A failed LED association is not evidence that every visible rectangle is
    // a cube. Back off this optional fallback while native recognition continues.
    deferCubeIdentification(300000)
    val learned=associateVisibleCubes()
    deferCubeIdentification(if(learned>0) 30000 else 300000)
    trace("Cube LED association: $learned matched; native marker recognition remains active")
    describeActivity(if(learned>0) "Recognized $learned cube(s)" else "Looking for a clear view of my cubes")
    delay(350)
}
