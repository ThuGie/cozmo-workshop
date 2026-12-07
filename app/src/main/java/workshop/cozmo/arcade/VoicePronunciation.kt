package workshop.cozmo.arcade

import android.content.Context
import org.json.JSONObject
import java.util.Locale
import java.util.zip.GZIPInputStream

/** Word pronunciations with a character-context CRF for names and unseen words. */
internal class VoicePronunciation(context: Context, private val language: String) {
    private val data=context.assets.open("voice/$language.json.gz").use { input ->
        GZIPInputStream(input).bufferedReader().use { JSONObject(it.readText()) }
    }
    private val lexicon=data.getJSONObject("lexicon")
    private val labels=data.getJSONArray("labels").let { a -> Array(a.length()) { a.getString(it) } }
    private val weights=buildMap {
        val features=data.getJSONObject("weights")
        for(key in features.keys()) {
            val row=FloatArray(labels.size)
            val a=features.getJSONArray(key)
            for(i in 0 until a.length() step 2) row[a.getInt(i)]=a.getDouble(i+1).toFloat()
            put(key,row)
        }
    }
    private val transitions=Array(labels.size) { FloatArray(labels.size) }.also { matrix ->
        val a=data.getJSONArray("transitions")
        for(i in 0 until a.length()) {
            val entry=a.getJSONArray(i)
            matrix[entry.getInt(1)][entry.getInt(0)]=entry.getDouble(2).toFloat()
        }
    }
    private val vocabulary=JSONObject(context.assets.open("voice/vocab.json").bufferedReader().use { it.readText() })
    private val units=if(language=="nl")
        "nul een twee drie vier vijf zes zeven acht negen tien elf twaalf dertien veertien vijftien zestien zeventien achttien negentien".split(' ')
        else "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(' ')
    private val tens=if(language=="nl") "twintig dertig veertig vijftig zestig zeventig tachtig negentig".split(' ')
        else "twenty thirty forty fifty sixty seventy eighty ninety".split(' ')
    private fun number(n: Int): String {
        if(n<20) return units[n]
        if(n<100) {
            val ten=tens[n/10-2]
            if(n%10==0) return ten
            return if(language=="nl") "${units[n%10]} en $ten" else "$ten ${units[n%10]}"
        }
        val scale=if(n<1000) 100 else 1000
        val word=if(scale==100) (if(language=="nl") "honderd" else "hundred")
            else (if(language=="nl") "duizend" else "thousand")
        val prefix=if(language=="nl" && n/scale==1) word else "${number(n/scale)} $word"
        return if(n%scale==0) prefix else "$prefix ${number(n%scale)}"
    }
    private fun guess(word: String): String {
        var scores=FloatArray(labels.size)
        val links=Array(word.length) { IntArray(labels.size) }
        for(i in word.indices) {
            val state=weights.getValue("bias").copyOf()
            fun feature(name: String) {
                val row=weights[name] ?: return
                for(j in row.indices) state[j]+=row[j]
            }
            feature("grapheme:${word[i]}")
            if(i==0) feature("begin")
            if(i==word.lastIndex) feature("end")
            for(n in 1..3) {
                if(i>=n) feature("grapheme-$n:${word[i-n]}")
                if(i+n<word.length) feature("grapheme+$n:${word[i+n]}")
            }
            if(i>0) for(j in state.indices) {
                val edges=transitions[j]
                var best=0
                for(k in 1 until scores.size) if(scores[k]+edges[k]>scores[best]+edges[best]) best=k
                state[j]+=scores[best]+edges[best]
                links[i][j]=best
            }
            scores=state
        }
        var best=scores.indices.maxBy { scores[it] }
        val sounds=Array(word.length){""}
        for(i in word.indices.reversed()) { sounds[i]=labels[best];best=links[i][best] }
        return sounds.joinToString("")
    }
    fun tokens(text: String): LongArray {
        val normalized=Regex("[0-9]+").replace(text.lowercase(Locale.forLanguageTag(language)).replace('’','\'') ) {
            if(it.value.length<=6 && !it.value.startsWith("0")) number(it.value.toInt())
            else it.value.map { digit -> units[digit-'0'] }.joinToString(" ")
        }
        val phrase=Regex("[\\p{L}\\p{M}]+(?:'[\\p{L}]+)*|[.,?!:;]").findAll(normalized).joinToString(" ") {
            val word=it.value
            if(word.length==1 && !word[0].isLetter()) word else lexicon.optString(word).ifEmpty { guess(word) }
        }
        val ids=phrase.replace('g','ɡ').replace('ɵ','ø').mapNotNull { c ->
            vocabulary.optInt(c.toString(),-1).takeIf { it>=0 }?.toLong()
        }
        require(ids.isNotEmpty()) { "No pronounceable text" }
        return (listOf(0L)+ids.take(507)+listOf(10L,0L)).toLongArray()
    }
}
