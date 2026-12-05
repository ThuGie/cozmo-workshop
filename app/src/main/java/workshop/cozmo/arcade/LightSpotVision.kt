package workshop.cozmo.arcade

import android.graphics.Bitmap
import kotlin.math.*

internal data class LightSpot(val x: Float,val y: Float,val confidence: Float,val at: Long)
/** Small, locally bright red components in real color frames. No inferred distance. */
internal class LightSpotVision {
    private var previous: LightSpot?=null
    private var consistent=0
    fun clear() { previous=null;consistent=0 }
    fun scan(image: Bitmap,at: Long): LightSpot? {
        val width=160;val height=120
        val pixels=IntArray(width*height) { i -> image.getPixel(i%width*image.width/width,i/width*image.height/height) }
        val mask=BooleanArray(pixels.size) { i ->
            val p=pixels[i];val red=p ushr 16 and 255;val green=p ushr 8 and 255;val blue=p and 255
            red>170 && red-green>65 && red-blue>55
        }
        val seen=BooleanArray(mask.size);val queue=IntArray(mask.size)
        val candidates=mutableListOf<LightSpot>()
        for(seed in mask.indices) {
            if(!mask[seed] || seen[seed]) continue
            var read=0;var write=1;queue[0]=seed;seen[seed]=true
            var sx=0;var sy=0;var peak=0;var minX=width;var maxX=0;var minY=height;var maxY=0
            while(read<write) {
                val i=queue[read++];val x=i%width;val y=i/width
                sx+=x;sy+=y;peak=max(peak,pixels[i] ushr 16 and 255)
                minX=min(minX,x);maxX=max(maxX,x);minY=min(minY,y);maxY=max(maxY,y)
                for(dy in -1..1) for(dx in -1..1) {
                    val nx=x+dx;val ny=y+dy
                    if(nx !in 0 until width || ny !in 0 until height) continue
                    val next=ny*width+nx
                    if(mask[next] && !seen[next]) { seen[next]=true;queue[write++]=next }
                }
            }
            if(write !in 1..45 || maxX-minX>12 || maxY-minY>12) continue
            val x=sx.toDouble()/write;val y=sy.toDouble()/write
            var background=0;var count=0
            for(dy in -7..7) for(dx in -7..7) {
                if(abs(dx)<=3 && abs(dy)<=3) continue
                val nx=x.toInt()+dx;val ny=y.toInt()+dy
                if(nx in 0 until width && ny in 0 until height) { background+=pixels[ny*width+nx] ushr 16 and 255;count++ }
            }
            val contrast=peak-background.toDouble()/count.coerceAtLeast(1)
            if(contrast<35) continue
            candidates+=LightSpot((x/width).toFloat(),(y/height).toFloat(),(contrast/140).toFloat().coerceIn(0f,1f),at)
        }
        val before=previous
        val spot=candidates.maxByOrNull { candidate -> candidate.confidence-
            if(before!=null) hypot(candidate.x-before.x,candidate.y-before.y)*.5f else 0f }
        if(spot==null) { clear();return null }
        consistent=if(before!=null && at-before.at in 1..600 && hypot(spot.x-before.x,spot.y-before.y)<.22f) consistent+1 else 1
        previous=spot
        return spot.takeIf { consistent>=2 }
    }
}
