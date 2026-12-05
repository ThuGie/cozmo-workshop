package workshop.cozmo.arcade

import android.content.Context
import org.json.JSONObject
import kotlin.math.*

internal data class SongPerformance(val frames: List<ByteArray>,val cues: List<Long>,val durationMs: Long)
internal class SongScores(private val context: Context) {
    private val reference by lazy { JSONObject(context.assets.open("personality/song-scores.json").bufferedReader().use { it.readText() }).getJSONObject("songs") }
    fun render(song: Song): SongPerformance {
        if(song.notes.isNotBlank()) {
            var samples=0L
            val cues=mutableListOf<Long>()
            val frames=mutableListOf<ByteArray>()
            for(note in song.notes.split(" ")) {
                val parts=note.split(":")
                cues+=samples*1000/22050
                val rendered=singingNote(parts[0].toInt(),song.beat*(parts.getOrNull(1)?.toInt() ?: 1))
                frames+=rendered;samples+=rendered.size*744L
            }
            return SongPerformance(frames,cues,samples*1000/22050)
        }
        val score=reference.getJSONObject(song.unlockKey)
        val duration=score.getLong("durationMs")
        require(duration in 100..60000) { "Invalid song duration" }
        val notes=score.getJSONArray("notes")
        val rate=22050.0
        val pcm=IntArray((duration*rate/1000).toInt())
        val lowest=(0 until notes.length()).minOf { notes.getJSONObject(it).getInt("pitch") }
        val transpose=if(lowest<55) 12 else 0
        val cues=sortedSetOf<Long>()
        for(i in 0 until notes.length()) {
            val note=notes.getJSONObject(i)
            val at=note.getLong("startMs");val length=note.getLong("durationMs")
            val offset=(at*rate/1000).toInt()
            val count=minOf((length*rate/1000).toInt(),pcm.size-offset)
            if(offset<0 || count<=0) continue
            cues+=at
            val frequency=440*2.0.pow((note.getInt("pitch")+transpose-69)/12.0)
            val gain=.65+.35*note.getInt("velocity").coerceIn(1,127)/127.0
            for(sample in 0 until count) {
                val t=sample/rate
                val envelope=min(1.0,t*35)*min(1.0,(count-sample)/rate*25)
                val phase=2*PI*frequency*t+.035*sin(2*PI*6*t)
                val voice=sin(phase)*.6+sin(phase*2)*.25+sin(phase*3)*.1
                pcm[offset+sample]+=(voice*envelope*gain*15000).toInt()
            }
        }
        val frames=packLeveledSpeech(pcm)
        return SongPerformance(frames,cues.toList(),frames.size*744L*1000/22050)
    }
}
