package com.example.braindump.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import java.io.File

/** Owned exclusively by AiRuntime's worker and lifecycle mutex, except for cancel(). */
internal class LocalAIManager(private val context: Context) {
    private var engine: Engine? = null
    private var active: Pair<Any, Conversation>? = null

    fun modelFile(): File? = context.getExternalFilesDir("models")?.let {
        File(it, "gemma3-1b-it-int4.litertlm")
    }

    fun initialize(file: File) {
        check(engine == null)
        // Reject partial copies and wrong formats before passing a memory-mapped file to JNI.
        check(validModel(file))
        val candidate = Engine(EngineConfig(
            modelPath = file.absolutePath,
            backend = Backend.CPU(),
            cacheDir = context.cacheDir.absolutePath
        ))
        try {
            candidate.initialize()
            engine = candidate
        } finally {
            if (engine == null) candidate.close()
        }
    }

    suspend fun generateOnce(prompt: String, token: Any): String {
        val job = currentCoroutineContext().job
        job.ensureActive()
        checkNotNull(engine).createConversation().use { conversation ->
            synchronized(this) { active = token to conversation }
            try {
                job.ensureActive()
                return conversation.sendMessage(prompt).toString().trim().also {
                    check(it.isNotBlank())
                }
            } finally {
                synchronized(this) { active = null }
            }
        }
    }

    // A delayed Stop must never cancel the next turn or race with close().
    @Synchronized
    fun cancel(token: Any) {
        active?.takeIf { it.first === token }?.second?.cancelProcess()
    }

    fun close() {
        val previous = engine
        engine = null
        previous?.close()
    }
}

internal fun validModel(file: File): Boolean {
    // Size of the supported Gemma 3 1B IT INT4 file. Avoid mapping truncated weights.
    if (!file.isFile || file.length() < 584_417_280L) return false
    val header = ByteArray(8)
    return file.inputStream().use { it.read(header) == header.size } &&
        header.contentEquals("LITERTLM".toByteArray())
}
