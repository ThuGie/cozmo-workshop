package workshop.cozmo.arcade

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale

internal fun speechLanguage(context: Context): String {
    val default=if(Locale.getDefault().language=="nl") "nl" else "en"
    return context.getSharedPreferences("workshop",0).getString("speech-language",default) ?: default
}

internal class OfflineSpeech(private val context: Context) : AutoCloseable {
    private lateinit var engine: TextToSpeech
    @Volatile private var ready = false
    private val initialized=CompletableDeferred<Boolean>()
    private val synthesis=Mutex()
    private val callbacks = Channel<Pair<String, Boolean>>(Channel.BUFFERED)

    init {
        engine = TextToSpeech(context.applicationContext) { status ->
            ready=status==TextToSpeech.SUCCESS
            initialized.complete(ready)
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit
            override fun onDone(id: String) { callbacks.trySend(id to true) }
            @Deprecated("Required by Android's UtteranceProgressListener")
            override fun onError(id: String) { callbacks.trySend(id to false) }
        })
    }

    private fun configure(mood: Mood): Boolean {
        val language=speechLanguage(context)
        val current=engine.voice
        if(current==null || current.locale.language!=language || current.isNetworkConnectionRequired) {
            val voice=engine.voices.orEmpty().filter { it.locale.language==language && !it.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }.maxByOrNull { it.quality } ?: return false
            if(engine.setVoice(voice)!=TextToSpeech.SUCCESS) return false
        }
        engine.setPitch(mood.pitch)
        engine.setSpeechRate(if (mood == Mood.SAD || mood == Mood.SLEEPY) 0.8f else 1.08f)
        return true
    }

    fun say(text: String, mood: Mood) {
        if (!ready) return
        if(!configure(mood)) return
        engine.speak(text.take(160), TextToSpeech.QUEUE_FLUSH, null, "cozmo-companion")
    }

    suspend fun synthesize(text: String, mood: Mood): List<ByteArray> = synthesis.withLock { withContext(Dispatchers.IO) {
        if(KittenVoice.model(context).length()==VoiceDownload.SIZE) {
            try {
                return@withContext KittenVoice.robotFrames(KittenVoice.render(context,text.take(160),speechLanguage(context),mood))
            } catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch(failure: Exception) { android.util.Log.w("CozmoVoice","Neural synthesis failed",failure) }
            catch(failure: LinkageError) { android.util.Log.w("CozmoVoice","Neural runtime unavailable",failure) }
        }
        if(withTimeoutOrNull(2000) { initialized.await() }!=true || !ready) return@withContext emptyList()
        val file = File.createTempFile("cozmo-voice-", ".wav", context.cacheDir)
        try {
            if(!configure(mood)) return@withContext emptyList()
            if (engine.synthesizeToFile(text.take(160), null, file, file.name) != TextToSpeech.SUCCESS)
                return@withContext emptyList()
            var succeeded = false
            withTimeoutOrNull(5000) {
                for ((id, success) in callbacks) if (id == file.name) {
                    succeeded = success
                    break
                }
            }
            if (succeeded && file.length() in 44..2_500_000) encodeWave(file.readBytes()) else emptyList()
        } finally { engine.stop();file.delete() }
    } }

    override fun close() { initialized.complete(false);ready = false; engine.stop(); engine.shutdown(); callbacks.close() }
}

internal fun encodeWave(bytes: ByteArray): List<ByteArray> {
    if (bytes.size < 44 || bytes.decodeToString(0, 4) != "RIFF" ||
        bytes.decodeToString(8, 12) != "WAVE") return emptyList()
    val data = bytes.reader()
    var rate = 0
    var channels = 0
    var offset = 12
    while (offset + 8 <= bytes.size) {
        val format = bytes.decodeToString(offset, offset + 4)
        val count = data.getInt(offset + 4)
        offset += 8
        if (count < 0 || count > bytes.size - offset) return emptyList()
        if (format == "fmt " && count >= 16) {
            if (data.getShort(offset).toInt() != 1 || data.getShort(offset + 14).toInt() != 16)
                return emptyList()
            channels = data.getShort(offset + 2).toInt()
            rate = data.getInt(offset + 4)
        } else if (format == "data") {
            if (channels !in 1..2 || rate !in 8000..96000) return emptyList()
            val samples = count / (channels * 2)
            val converted = (samples * 22050L / rate).toInt().coerceAtMost(22050 * 12)
            if (converted == 0) return emptyList()
            val pcm = IntArray(converted) { index ->
                val source = index.toLong() * rate
                val input = (source / 22050).toInt()
                val next = (input + 1).coerceAtMost(samples - 1)
                val fraction = source % 22050
                fun mono(at: Int): Int {
                    val base = offset + at * channels * 2
                    val left = data.getShort(base).toInt()
                    return if (channels == 1) left else (left + data.getShort(base + 2).toInt()) / 2
                }
                ((mono(input) * (22050 - fraction) + mono(next) * fraction) / 22050).toInt()
            }
            return packLeveledSpeech(pcm)
        }
        offset += count + (count and 1)
    }
    return emptyList()
}
