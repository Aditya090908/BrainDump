
package com.example.braindump.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Conversation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class LocalAIManager(private val context: Context) {

    companion object {
        private const val MODEL_FILE =
            "gemma3-1b-it-int4.litertlm"
    }

    private var engine: Engine? = null
    private var conversation: Conversation? = null

    // Serialises initialisation so the model is never loaded twice concurrently.
    private val initLock = Mutex()

    val isInitialized: Boolean
        get() = engine != null

    /** Absolute path where the model file is expected (app-specific external files dir). */
    fun modelPath(): String? =
        context.getExternalFilesDir("models")?.let { File(it, MODEL_FILE).absolutePath }

    fun isModelPresent(): Boolean =
        context.getExternalFilesDir("models")?.let { File(it, MODEL_FILE).exists() } ?: false

    // Initialize the local Gemma model (safe to call repeatedly and concurrently)
    suspend fun initialize(): Result<Unit> =
        initLock.withLock { initializeLocked() }

    private suspend fun initializeLocked(): Result<Unit> =
        withContext(Dispatchers.IO) {

            try {
                if (engine != null && conversation != null) {
                    return@withContext Result.success(Unit)
                }

                val modelDirectory =
                    context.getExternalFilesDir("models")
                        ?: error("Model directory unavailable")

                val modelFile = File(modelDirectory, MODEL_FILE)

                check(modelFile.exists()) {
                    "Gemma model not found: ${modelFile.absolutePath}"
                }

                val newEngine = Engine(
                    EngineConfig(
                        modelPath = modelFile.absolutePath,
                        backend = Backend.CPU(),
                        cacheDir = context.cacheDir.absolutePath
                    )
                )

                try {
                    newEngine.initialize()

                    val newConversation =
                        newEngine.createConversation()

                    engine = newEngine
                    conversation = newConversation

                    Result.success(Unit)

                } catch (error: Exception) {
                    newEngine.close()
                    throw error
                }

            } catch (error: Exception) {
                Result.failure(error)
            }
        }

    // Generate a response using Gemma
    suspend fun generateResponse(
        prompt: String
    ): Result<String> = withContext(Dispatchers.IO) {

        try {
            require(prompt.isNotBlank()) {
                "Prompt cannot be empty"
            }

            val activeConversation =
                checkNotNull(conversation) {
                    "AI model is not initialized"
                }

            val response =
                activeConversation.sendMessage(prompt)

            Result.success(response.toString())

        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /**
     * Generates one self-contained answer in a fresh conversation, so earlier prompts never
     * fill the model's context window. Callers must serialise calls (see AiRuntime).
     */
    suspend fun generateOnce(prompt: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            require(prompt.isNotBlank()) { "Prompt cannot be empty" }
            val activeEngine = checkNotNull(engine) { "AI model is not initialized" }
            val oneShot = activeEngine.createConversation()
            try {
                Result.success(oneShot.sendMessage(prompt).toString())
            } finally {
                oneShot.close()
            }
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    // Release native model resources
    fun close() {
        try {
            conversation?.close()
        } finally {
            conversation = null
            val previous = engine
            engine = null
            previous?.close()
        }
    }
}
