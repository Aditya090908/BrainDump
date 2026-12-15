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
import java.security.MessageDigest

/** Owned exclusively by AiRuntime's worker and lifecycle mutex, except for cancel(). */
internal class LocalAIManager(private val context: Context) {
    private var engine: Engine? = null
    private var active: Pair<Any, Conversation>? = null

    fun modelFile(): File? = context.getExternalFilesDir("models")?.let {
        File(it, "gemma3-1b-it-int4.litertlm")
    }

    fun initialize(file: File) {
        check(engine == null)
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

private const val MODEL_SHA256 = "1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be"

/** Verify the supported file on the IO dispatcher before LiteRT memory-maps it. */
internal suspend fun validModel(file: File): Boolean =
    file.isFile && file.length() == 584_417_280L && matchesDigest(file, MODEL_SHA256)

internal suspend fun matchesDigest(file: File, expected: String): Boolean {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(128 * 1024)
    val context = currentCoroutineContext()
    file.inputStream().use { input ->
        while (true) {
            context.ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) } == expected
}
