package workshop.cozmo.arcade

import android.content.Context
import android.net.Uri
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

internal class LocalCompanion(private val context: Context) {
    private val lock = Mutex()
    private val model = File(context.filesDir, "companion.litertlm")
    private var engine: Engine? = null
    val installed get() = model.isFile

    suspend fun importModel(uri: Uri): Unit = withContext(Dispatchers.IO) {
        lock.withLock {
            val partial = File(context.filesDir, "companion.part")
            try {
                val input = context.contentResolver.openInputStream(uri) ?: error("Model file is unavailable")
                input.use { stream -> partial.outputStream().use { output -> stream.copyTo(output) } }
                require(partial.length() >= 1024 * 1024) { "Select a .litertlm model file." }
                engine?.close()
                engine = null
                java.nio.file.Files.move(partial.toPath(), model.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            } finally { partial.delete() }
        }
    }

    suspend fun prepare() = withContext(Dispatchers.IO) {
        lock.withLock {
            if (engine == null) {
                val candidate = Engine(EngineConfig(modelPath = model.path, maxNumTokens = 512,
                    cacheDir = context.cacheDir.path))
                try {
                    candidate.initialize()
                    engine = candidate
                } catch (failure: Exception) {
                    candidate.close()
                    throw failure
                }
            }
        }
    }

    suspend fun reply(message: String, mood: Mood, scene: String): String? =
        withTimeoutOrNull(2800) {
            withContext(Dispatchers.Default) {
                lock.withLock {
                    val runtime = engine ?: return@withLock null
                    try {
                        runtime.createConversation().use { conversation ->
                            val prompt = "You are Cozmo, a playful tabletop robot. Give one short, kind reply. " +
                                "Never invent observations. Mood: ${mood.label}. Scene facts: $scene. " +
                                "User: ${message.take(160)}"
                            val text = StringBuilder()
                            conversation.sendMessageAsync(Message.of(prompt)).collect { chunk ->
                                chunk.contents.filterIsInstance<Content.Text>().forEach {
                                    if (text.length < 160) text.append(it.text)
                                }
                            }
                            text.toString().trim().take(160).takeIf { it.isNotBlank() }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) { null }
                }
            }
        }

    suspend fun close() = withContext(Dispatchers.IO) {
        lock.withLock { engine?.close(); engine = null }
    }
}
