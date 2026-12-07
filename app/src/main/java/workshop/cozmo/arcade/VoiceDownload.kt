package workshop.cozmo.arcade

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import java.io.File
import java.security.MessageDigest
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal class VoiceDownload(private val context: Context) {
    private val manager=context.getSystemService(DownloadManager::class.java)
    private val prefs=context.getSharedPreferences("voice-transfer",0)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var job: Job?=null
    var installed by mutableStateOf(KittenVoice.model(context).length()==SIZE); private set
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf(if(installed) "English and Dutch voices ready" else "One download for English and Dutch"); private set
    var progress by mutableFloatStateOf(0f); private set
    init {
        val id=prefs.getLong("id",-1)
        if(id>=0) monitor(id)
    }
    fun start() {
        if(busy || installed) return
        try {
            val directory=context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: error("Download storage unavailable")
            val file=File(directory,"workshop-kitten-mini-2.onnx")
            if(file.exists()) check(file.delete()) { "Could not restart voice download" }
            val request=DownloadManager.Request(Uri.parse(URL)).setTitle("Cozmo · English & Dutch voices")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setAllowedOverRoaming(false).setDestinationUri(Uri.fromFile(file))
            val id=manager.enqueue(request)
            if(!prefs.edit().putLong("id",id).commit()) { manager.remove(id);error("Could not save download progress") }
            monitor(id)
        } catch(e: Exception) { message=e.message ?: "Could not start voice download" }
    }
    private fun monitor(id: Long) {
        busy=true
        job=scope.launch {
            try {
                while(isActive) {
                    val (status,bytes)=withContext(Dispatchers.IO) {
                        manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                            check(cursor!=null && cursor.moveToFirst()) { "Voice download was removed. Retry the download." }
                            cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) to
                                cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        }
                    }
                    progress=(bytes.toFloat()/SIZE).coerceIn(0f,1f)
                    when(status) {
                        DownloadManager.STATUS_FAILED -> error("Voice download failed. Check internet and storage, then retry.")
                        DownloadManager.STATUS_SUCCESSFUL -> break
                        DownloadManager.STATUS_PAUSED -> message="Download paused by Android"
                        DownloadManager.STATUS_PENDING -> message="Waiting for internet"
                        else -> message="Downloading voices · ${(progress*100).toInt()}%"
                    }
                    delay(450)
                }
                message="Checking voice model"
                withContext(Dispatchers.IO) {
                    val partial=File(context.filesDir,"kitten-mini-install.tmp")
                    try {
                        val digest=MessageDigest.getInstance("SHA-256")
                        val uri=manager.getUriForDownloadedFile(id) ?: error("Voice download unavailable")
                        context.contentResolver.openInputStream(uri)!!.use { input ->
                            java.security.DigestInputStream(input,digest).use { stream ->
                                partial.outputStream().use { output -> stream.copyTo(output);output.fd.sync() }
                            }
                        }
                        check(partial.length()==SIZE && digest.digest().joinToString("") { "%02x".format(it) }==SHA) { "Voice file failed verification. Retry the download." }
                        currentCoroutineContext().ensureActive()
                        Files.move(partial.toPath(),KittenVoice.model(context).toPath(),StandardCopyOption.ATOMIC_MOVE)
                    } finally { partial.delete() }
                }
                installed=true;message="KittenTTS ready · English and Dutch"
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { message=e.message ?: "Voice setup failed" }
            finally { manager.remove(id);prefs.edit().remove("id").apply();busy=false }
        }
    }
    fun cancel() { job?.cancel();message="Voice download cancelled" }
    companion object {
        const val SIZE=82711386L
        private const val SHA="fa821c1cdd8f7fbfdbd5d1cae0a767673871d62696b85af7db059a9bd26b42d2"
        private const val URL="https://huggingface.co/KittenML/kitten-tts-2-mini/resolve/8e89ae2a718ee4bb893c67d67657e520e6112faf/kitten_tts_2_mini.onnx"
    }
}

@androidx.compose.runtime.Composable
internal fun VoiceSetup() {
    val context=androidx.compose.ui.platform.LocalContext.current
    val download=(context.applicationContext as WorkshopApplication).voiceDownload
    val scope=rememberCoroutineScope()
    var preview by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf("") }
    androidx.compose.material3.Text(download.message)
    if(download.busy) {
        androidx.compose.material3.LinearProgressIndicator(progress={download.progress})
        androidx.compose.material3.TextButton(onClick=download::cancel) { androidx.compose.material3.Text("Cancel voice download") }
    } else if(!download.installed) {
        androidx.compose.material3.Button(onClick=download::start) { androidx.compose.material3.Text("Download English & Dutch voices · 83 MB") }
    } else {
        androidx.compose.material3.OutlinedButton(enabled=!preview,onClick={
            preview=true;previewError=""
            scope.launch {
                try {
                    val language=speechLanguage(context)
                    withContext(Dispatchers.IO) {
                        val words=if(language=="nl") "Hoi, ik ben Cozmo! Zullen we spelen?" else "Hi, I'm Cozmo! Shall we play?"
                        val audio=KittenVoice.render(context,words,language,Mood.HAPPY)
                        val track=android.media.AudioTrack.Builder().setAudioFormat(android.media.AudioFormat.Builder()
                            .setEncoding(android.media.AudioFormat.ENCODING_PCM_FLOAT)
                            .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).setSampleRate(24000).build())
                            .setTransferMode(android.media.AudioTrack.MODE_STATIC).setBufferSizeInBytes(audio.size*4).build()
                        try {
                            check(track.write(audio,0,audio.size,android.media.AudioTrack.WRITE_BLOCKING)==audio.size)
                            track.play()
                            delay(audio.size*1000L/24000+100)
                        } finally { track.release() }
                    }
                } catch(e: CancellationException) { throw e }
                catch(e: Exception) { previewError="Voice preview failed: ${e.message.orEmpty().take(100)}" }
                catch(e: LinkageError) { previewError="Voice runtime unavailable on this device" }
                finally { preview=false }
            }
        }) { androidx.compose.material3.Text(if(preview) "Playing voice…" else "Hear Cozmo on this phone") }
        if(previewError.isNotEmpty()) androidx.compose.material3.Text(previewError)
    }
}
