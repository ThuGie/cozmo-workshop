package workshop.cozmo.arcade

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.*
import java.io.File

internal enum class DownloadPhase { IDLE, WAITING, DOWNLOADING, VERIFYING, CANCELLING, READY, FAILED, CANCELLED }
internal data class PersonalityDownloadState(
    val phase: DownloadPhase = DownloadPhase.IDLE,
    val message: String = "Download once, then use offline.",
    val bytes: Long = 0,
    val total: Long = PersonalityDownload.SIZE
) {
    val active get()=phase in setOf(DownloadPhase.WAITING,DownloadPhase.DOWNLOADING,DownloadPhase.VERIFYING,DownloadPhase.CANCELLING)
}

/** Android owns the transfer; a persisted ID reconnects setup after process death. */
internal class PersonalityDownload(context: Context,private val local: LocalCompanion) {
    companion object {
        const val NAME="Qwen2.5 1.5B"
        const val SIZE=1597922856L
        const val SHA256="c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e"
        const val SOURCE="https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct"
        const val URL="$SOURCE/resolve/60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm"
    }
    private val app=context.applicationContext
    private val manager=app.getSystemService(DownloadManager::class.java)
    private val prefs=app.getSharedPreferences("personality-download",0)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var job: Job?=null
    private var id=prefs.getLong("id",-1L)
    var state by mutableStateOf(PersonalityDownloadState());private set
    init {
        if(id>=0) {
            state=PersonalityDownloadState(DownloadPhase.WAITING,"Resuming model setup…")
            job=scope.launch { monitor(id) }
        }
    }
    private fun target(): File {
        val directory=app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: error("Download storage is unavailable. Reopen setup and retry.")
        return File(directory,"personality-qwen25.litertlm")
    }
    fun start(allowMobile: Boolean) {
        if(job?.isActive==true) return
        state=PersonalityDownloadState(DownloadPhase.WAITING,"Starting model download…")
        job=scope.launch {
            try {
                id=withContext(Dispatchers.IO) {
                    check(app.filesDir.usableSpace>SIZE*2+64*1024*1024) { "Free at least 3.3 GB of storage, then retry." }
                    val file=target()
                    if(file.exists()) check(file.delete()) { "Could not clear the previous download. Retry setup." }
                    val request=DownloadManager.Request(Uri.parse(URL))
                        .setTitle("Cozmo personality model")
                        .setDescription("Qwen2.5 1.5B · on-device personality")
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                        .setAllowedOverRoaming(false)
                        .setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI or
                            if(allowMobile) DownloadManager.Request.NETWORK_MOBILE else 0)
                        .setDestinationUri(Uri.fromFile(file))
                    val download=manager.enqueue(request)
                    if(!prefs.edit().putLong("id",download).putBoolean("allow-mobile",allowMobile).commit()) {
                        manager.remove(download)
                        error("Could not save download progress. Retry setup.")
                    }
                    download
                }
                monitor(id)
            } catch(cancelled: CancellationException) { throw cancelled }
            catch(failure: Exception) { fail(failure.message ?: "Could not start the download. Retry or import a model.") }
        }
    }
    fun cancel() {
        if(state.phase !in setOf(DownloadPhase.WAITING,DownloadPhase.DOWNLOADING)) return
        val previous=job
        state=state.copy(phase=DownloadPhase.CANCELLING,message="Cancelling download…")
        job=scope.launch {
            previous?.cancelAndJoin()
            withContext(Dispatchers.IO) {
                val cancelledId=prefs.getLong("id",id)
                if(cancelledId>=0) manager.remove(cancelledId)
                prefs.edit().remove("id").commit();id=-1
                runCatching { target().delete() }
            }
            state=PersonalityDownloadState(DownloadPhase.CANCELLED,"Download cancelled. Your existing model is unchanged.")
        }
    }
    private data class Transfer(val status: Int,val reason: Int,val bytes: Long,val total: Long)
    private suspend fun monitor(download: Long) {
        try {
            while(currentCoroutineContext().isActive) {
                val transfer=withContext(Dispatchers.IO) {
                    manager.query(DownloadManager.Query().setFilterById(download)).use { cursor ->
                        check(cursor.moveToFirst()) { "Download was removed. Tap Retry to start again." }
                        Transfer(cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                            cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
                            cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                            cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)))
                    }
                }
                when(transfer.status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        state=PersonalityDownloadState(DownloadPhase.VERIFYING,"Checking model integrity and compatibility…",SIZE)
                        local.installDownloadedModel(target())
                        currentCoroutineContext().ensureActive()
                        local.prepare()
                        currentCoroutineContext().ensureActive()
                        state=PersonalityDownloadState(DownloadPhase.READY,"Ready · personality runs on this phone, offline.",SIZE)
                        finish(download)
                        return
                    }
                    DownloadManager.STATUS_FAILED -> error(when(transfer.reason) {
                        DownloadManager.ERROR_INSUFFICIENT_SPACE->"Not enough storage. Free at least 3.3 GB, then retry."
                        DownloadManager.ERROR_DEVICE_NOT_FOUND->"Download storage is unavailable. Reopen setup and retry."
                        401,403->"The model provider refused the download. Retry later or import a model."
                        else->"Download failed (${transfer.reason}). Check your internet connection and retry."
                    })
                    else -> {
                        val running=transfer.status==DownloadManager.STATUS_RUNNING
                        state=PersonalityDownloadState(if(running) DownloadPhase.DOWNLOADING else DownloadPhase.WAITING,
                            when {
                                running->"Downloading personality model…"
                                transfer.status==DownloadManager.STATUS_PENDING->"Android has queued the download…"
                                transfer.reason==DownloadManager.PAUSED_QUEUED_FOR_WIFI->"Android is waiting for Wi-Fi for this large download."
                                transfer.reason==DownloadManager.PAUSED_WAITING_TO_RETRY->"Connection interrupted. Android will resume the download automatically."
                                !prefs.getBoolean("allow-mobile",false)->"Wi-Fi-only download: connect to internet Wi-Fi. Mobile data is not enabled for this request."
                                else->"Waiting for an internet connection…"
                            },
                            transfer.bytes.coerceAtLeast(0),transfer.total.takeIf { it>0 } ?: SIZE)
                    }
                }
                delay(700)
            }
        } catch(cancelled: CancellationException) { throw cancelled }
        catch(failure: Exception) { fail(failure.message ?: "Model setup failed. Retry or import another model.") }
        catch(_: LinkageError) { fail("This phone could not load the AI runtime. Your existing model file is preserved.") }
    }
    private suspend fun finish(download: Long)=withContext(Dispatchers.IO) {
        prefs.edit().remove("id").commit();id=-1
        manager.remove(download)
        runCatching { target().delete() }
    }
    private suspend fun fail(message: String) {
        val failedId=id
        state=PersonalityDownloadState(DownloadPhase.FAILED,message)
        if(failedId>=0) finish(failedId)
    }
}
