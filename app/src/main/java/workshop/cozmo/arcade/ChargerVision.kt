package workshop.cozmo.arcade

import android.content.Context
import android.graphics.Bitmap
import kotlin.math.*

/** A charger sticker is separate from radio-identified cube markers. */
internal data class ChargerObservation(val marker: MarkerPose,val imageX: Float,val imageY: Float) {
    val at get()=marker.at
    fun worldPose(): Pair<MapPoint,Double>? {
        val observer=marker.observer ?: return null
        val point=marker.robotPoint() ?: return null
        val n=marker.surfaceNormal ?: return null
        val origin=observer.cameraPoint(0.0,0.0,0.0)
        val normal=observer.cameraPoint(n.forward,n.down,n.right)
        val f=normal.forward-origin.forward;val r=normal.right-origin.right
        val c=cos(observer.heading.toDouble());val s=sin(observer.heading.toDouble())
        val heading=atan2(f*s-r*c,f*c+r*s)
        return MapPoint(observer.x+point.forward*c+point.right*s,observer.y+point.forward*s-point.right*c) to heading
    }
}
internal class ChargerVision(context: Context) {
    private val reference=context.assets.open("vision/charger-marker.bin").use { it.readBytes() }
    private val prefs=context.getSharedPreferences("workshop",0)
    private val lock=Any()
    private var generation=0L
    private var invalidatedAt=0L
    @Volatile var observation: ChargerObservation?=null;private set
    var status="Looking for charger sticker";private set
    private var previous: ChargerObservation?=null
    private var stable=0
    fun clear() = synchronized(lock) {
        generation++;invalidatedAt=android.os.SystemClock.elapsedRealtime()
        observation=null;previous=null;stable=0;status="Looking for charger sticker"
    }
    fun scan(bitmap: Bitmap,calibration: CameraCalibration?,observer: CameraRobotPose?,at: Long,panels: List<MarkerPanel>?=null) {
        val token=synchronized(lock) {
            if(at<=invalidatedAt) return
            observation=null;generation
        }
        if(calibration==null || observer==null) { status="Charger: waiting for calibration";return }
        val width=prefs.getFloat("charger-marker-width",27f).toDouble()
        val height=prefs.getFloat("charger-marker-height",20f).toDouble()
        val matches=(panels ?: MarkerGeometry.candidates(bitmap)).mapNotNull { panel ->
            val quad=panel.corners;val pixels=panel.pixels
            val stock=panel.match
            if(stock!=null && (stock.markerType!=2 || stock.quarterTurns!=0)) return@mapNotNull null
            // Fixed upright template: do not accept arbitrary cube-face rotations.
            val error=pixels.indices.count { ((pixels[it].toInt() and 255)>127) != ((reference[it].toInt() and 255)>127) }
            val confidence=stock?.similarity ?: (1.0-error/1024.0)
            if(confidence<.90) null else {
                val pose=MarkerGeometry.estimate(quad,width,calibration.forImage(bitmap.width,bitmap.height),confidence,at,height)
                    ?.copy(observer=observer) ?: return@mapNotNull null
                ChargerObservation(pose,(quad.map { it.x }.average()/bitmap.width).toFloat(),(quad.map { it.y }.average()/bitmap.height).toFloat())
            }
        }.sortedByDescending { it.marker.confidence }
        synchronized(lock) {
        if(token!=generation || at<=invalidatedAt) return
        val candidate=matches.firstOrNull()
        if(candidate==null) { previous=null;stable=0;status="Searching for charger sticker";return }
        val before=previous
        stable=if(before!=null && at-before.at in 1..700 &&
            abs(candidate.imageX-before.imageX)<.08 && abs(candidate.imageY-before.imageY)<.08) stable+1 else 1
        previous=candidate
        if(stable>=3) { observation=candidate;status="Charger sticker recognized" }
        else status="Confirming charger sticker"
        }
    }
}
