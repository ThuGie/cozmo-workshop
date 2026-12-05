package workshop.cozmo.arcade

import android.content.Context
import java.io.DataInputStream

internal data class StockMarkerMatch(val markerType: Int,val quarterTurns: Int,val similarity: Double) {
    val cubeType get()=when(markerType) { in 4..9->1;in 10..15->2;in 16..21->3;else->null }
    val identity get()=cubeType ?: 100+markerType
}
/** Functional printed-marker descriptors from the supplied 3.6.6 reference.
 * This independent matcher bundles no stock recordings or expressive artwork. */
internal class StockMarkers(context: Context) {
    private data class Template(val type: Int,val turn: Int,val bits: LongArray,val pixels: ByteArray) {
        val identity get()=when(type) { in 4..9->1;in 10..15->2;in 16..21->3;else->100+type }
    }
    private val templates=context.assets.open("vision/stock-marker-dictionary.bin").use { raw ->
        val input=DataInputStream(raw)
        val magic=ByteArray(4);input.readFully(magic)
        require(magic.decodeToString()=="CMRK")
        fun word()=input.readUnsignedByte() or (input.readUnsignedByte() shl 8)
        require(word()==1)
        val count=word();require(count in 1..4096)
        List(count) {
            val type=input.readUnsignedByte();val turn=input.readUnsignedByte();word()
            val native=ByteArray(1024);input.readFully(native)
            // Native ProbeCenters_X holds X fixed while Y advances: the dictionary
            // is column-major. OpenCV image patches below are row-major.
            val pixels=ByteArray(1024) { i -> native[(i%32)*32+i/32] }
            Template(type,turn,fingerprint(pixels,128),pixels)
        }.filter { it.type !in setOf(3,39) }
    }
    private val families=templates.groupBy { it.identity }.values.toList()
    private fun fingerprint(pixels: ByteArray,threshold: Int): LongArray {
        val result=LongArray(4)
        for(y in 0..15) for(x in 0..15) {
            val index=y*16+x
            if((pixels[(y*2+1)*32+x*2+1].toInt() and 255)>threshold)
                result[index/64]=result[index/64] or (1L shl (index%64))
        }
        return result
    }
    private fun threshold(pixels: ByteArray): Int {
        val histogram=IntArray(256);pixels.forEach { histogram[it.toInt() and 255]++ }
        val sum=histogram.indices.sumOf { it.toLong()*histogram[it] }
        var left=0;var weighted=0L;var best=0.0;var cutoff=127
        for(i in 0..254) {
            left+=histogram[i];weighted+=i.toLong()*histogram[i]
            val right=pixels.size-left
            if(left==0 || right==0) continue
            val delta=weighted.toDouble()/left-(sum-weighted).toDouble()/right
            val variance=left.toDouble()*right*delta*delta
            if(variance>best) { best=variance;cutoff=i }
        }
        return cutoff
    }
    fun match(probes: ByteArray): StockMarkerMatch? {
        if(probes.size!=1024) return null
        // The native nearest-neighbour path uses NORM_MINMAX to 0..255, then
        // mean absolute grayscale error, rather than thresholding every probe.
        val low=probes.minOf { it.toInt() and 255 }
        val high=probes.maxOf { it.toInt() and 255 }
        if(high-low<20) return null
        val normalized=ByteArray(1024) { (((probes[it].toInt() and 255)-low)*255/(high-low)).toByte() }
        val cutoff=threshold(normalized)
        val count=normalized.count { (it.toInt() and 255)>cutoff }
        if(count !in 35..989) return null
        var winner: Template?=null
        var best=0.0
        var runnerUp=0.0
        for(family in families) {
            var familyBest=0.0
            var familyWinner: Template?=null
            // Match all native orientations. A binary shortlist can discard the
            // correct grayscale descriptor under uneven lighting.
            for(template in family) {
                var errors=0
                val limit=((1-familyBest)*1024*255).toInt()
                for(i in normalized.indices) {
                    errors+=kotlin.math.abs((normalized[i].toInt() and 255)-(template.pixels[i].toInt() and 255))
                    if(errors>limit) break
                }
                val similarity=1-errors/(1024.0*255)
                if(similarity>familyBest) { familyBest=similarity;familyWinner=template }
            }
            if(familyBest>best) { runnerUp=best;best=familyBest;winner=familyWinner }
            else if(familyBest>runnerUp) runnerUp=familyBest
        }
        val selected=winner ?: return null
        // DetectFiducialMarkers passes 50 as the maximum mean absolute error
        // to VisionMarker::Extract (3.6.6 ARM64 0x10b3468).
        // Identity separation is an additional Workshop safety gate.
        if((1-best)*255>=50 || best-runnerUp<.055) return null
        return StockMarkerMatch(selected.type,selected.turn,best)
    }
}
