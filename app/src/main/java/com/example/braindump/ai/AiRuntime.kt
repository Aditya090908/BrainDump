package com.example.braindump.ai

import android.content.Context
import android.util.Log
import com.example.braindump.BrainDumpDatabase
import com.example.braindump.getTimestamp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/**
 * Process-wide owner of the local Gemma model and the chat transcript.
 *
 * - The model is loaded once, on demand ([ensureLoaded]); a single mutex
 *   serializes native initialization, generation and release. Navigating between screens never reloads it.
 * - Every answer is generated in a fresh one-shot conversation from a self-contained prompt.
 * - Saved thoughts are read from Room for each request and embedded in the prompt; the answer
 *   carries a note saying exactly how many thoughts the model could see.
 */
object AiRuntime {

    private const val TAG = "AiRuntime"

    sealed class ModelState {
        object NotLoaded : ModelState()
        object Loading : ModelState()
        object Ready : ModelState()
        data class Failed(val message: String, val modelMissing: Boolean) : ModelState()
    }

    enum class Role { User, Assistant }

    data class ChatMessage(
        val id: Long,
        val role: Role,
        val text: String,
        /** Honest provenance line, e.g. "Based on 4 of 9 saved thoughts". */
        val note: String? = null,
        val isError: Boolean = false
    )

    enum class QuickTask(val label: String) {
        SUMMARISE("Summarise my thoughts"),
        EXTRACT_TASKS("Extract tasks from my thoughts"),
        DEADLINES("Find deadlines and dates"),
        CATEGORISE("Organise my thoughts into categories")
    }

    private class Plan(val prompt: String?, val direct: String? = null, val note: String? = null)

    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val generationLock = Mutex()

    private val _state = MutableStateFlow<ModelState>(ModelState.NotLoaded)
    val state: StateFlow<ModelState> = _state.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** Thoughts the user restricted the assistant to. Empty means "all saved thoughts". */
    private val _scopeIds = MutableStateFlow<Set<Int>>(emptySet())
    val scopeIds: StateFlow<Set<Int>> = _scopeIds.asStateFlow()

    private var manager: LocalAIManager? = null
    private var nextId = 1L
    private var lastRun: Pair<String, suspend () -> Plan>? = null

    fun attach(context: Context) {
        if (!::appContext.isInitialized) appContext = context.applicationContext
    }

    fun modelPath(): String? = managerFor().modelPath()

    private fun managerFor(): LocalAIManager =
        synchronized(this) { manager ?: LocalAIManager(appContext).also { manager = it } }

    // ------------------------------------------------------------------ model lifecycle

    fun ensureLoaded() = load(retry = false)

    fun retryLoad() = load(retry = true)

    private fun load(retry: Boolean) {
        scope.launch {
            generationLock.withLock {
                val current = _state.value
                if (current != ModelState.NotLoaded && !(retry && current is ModelState.Failed)) return@withLock
                _state.value = ModelState.Loading
                try {
                    if (retry) closeManager()
                    val mgr = managerFor()
                    _state.value = if (!mgr.isModelPresent()) {
                        ModelState.Failed("The Gemma model file was not found. Expected at:\n${mgr.modelPath()}", true)
                    } else {
                        mgr.initialize().getOrThrow()
                        ModelState.Ready
                    }
                } catch (e: LinkageError) {
                    Log.e(TAG, "Native engine unavailable", e)
                    _state.value = ModelState.Failed("This device cannot load the local AI engine.", false)
                } catch (e: Exception) {
                    Log.e(TAG, "Model initialisation failed", e)
                    _state.value = ModelState.Failed(e.message ?: e.javaClass.simpleName, false)
                }
            }
        }
    }

    private fun closeManager() {
        val previous = synchronized(this) { manager.also { manager = null } }
        try {
            previous?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Model cleanup failed", e)
        }
    }

    // Native initialization may block even when a coroutine is cancelled. Wait for it and
    // any active inference to finish before closing the engine, off the main thread.
    fun release() {
        scope.launch {
            generationLock.withLock {
                closeManager()
                _state.value = ModelState.NotLoaded
            }
        }
    }

    // ------------------------------------------------------------------ conversation

    fun newConversation() {
        if (_busy.value) return
        _messages.value = emptyList()
        lastRun = null
    }

    fun setScope(ids: Set<Int>) {
        _scopeIds.value = ids
    }

    fun sendUserMessage(text: String, database: BrainDumpDatabase) {
        val question = AiPrompts.question(text)
        if (question.isEmpty()) return
        launchPlan(question, { planForTyped(question, database) }, addUserMessage = true)
    }

    fun runQuickTask(task: QuickTask, database: BrainDumpDatabase) {
        launchPlan(task.label, { planForTask(task, database) }, addUserMessage = true)
    }

    fun retryLast() {
        val (label, plan) = lastRun ?: return
        if (_busy.value) return
        _messages.value = _messages.value.dropLastWhile { it.isError }
        launchPlan(label, plan, addUserMessage = false)
    }

    // ------------------------------------------------------------------ internals

    private fun launchPlan(label: String, plan: suspend () -> Plan, addUserMessage: Boolean) {
        if (_state.value !is ModelState.Ready) return // the UI blocks sending until Ready
        if (!generationLock.tryLock()) return           // one generation at a time
        if (_state.value !is ModelState.Ready) {
            generationLock.unlock()
            return
        }
        lastRun = label to plan
        _busy.value = true
        scope.launch {
            try {
                if (addUserMessage) add(Role.User, label)
                val p = try {
                    plan()
                } catch (e: Exception) {
                    Log.e(TAG, "Could not read saved thoughts", e)
                    add(Role.Assistant, "I couldn't read your saved thoughts: ${e.message ?: e.javaClass.simpleName}", isError = true)
                    return@launch
                }
                if (p.direct != null) {
                    add(Role.Assistant, p.direct, p.note)
                    return@launch
                }
                val result = managerFor().generateOnce(checkNotNull(p.prompt))
                result.fold(
                    onSuccess = { out ->
                        add(Role.Assistant, out.trim().ifEmpty { "The model returned an empty answer. Try rephrasing." }, p.note)
                    },
                    onFailure = { e ->
                        Log.e(TAG, "Inference failed", e)
                        add(Role.Assistant, "The model couldn't finish that answer: ${e.message ?: e.javaClass.simpleName}", isError = true)
                    }
                )
            } finally {
                generationLock.unlock()
                _busy.value = false
            }
        }
    }

    private fun add(role: Role, text: String, note: String? = null, isError: Boolean = false) {
        _messages.value = _messages.value + ChatMessage(nextId++, role, text, note, isError)
    }

    private suspend fun loadThoughts(database: BrainDumpDatabase): Pair<List<ThoughtItem>, Boolean> {
        val prefs = appContext.getSharedPreferences("brain_dump_settings", Context.MODE_PRIVATE)
        val all = database.dumpDao().getAllDumps()
            .sortedByDescending { it.id }
            .map { ThoughtItem(it.id, it.text, getTimestamp(prefs, it.id)) }
        val selected = _scopeIds.value
        return if (selected.isEmpty()) all to false else all.filter { it.id in selected } to true
    }

    private fun describe(ctx: ContextBundle, restricted: Boolean): String {
        val kind = if (restricted) "selected" else "saved"
        val plural = if (ctx.totalCount == 1) "thought" else "thoughts"
        val base = "Based on ${ctx.usedCount} of ${ctx.totalCount} $kind $plural"
        return if (ctx.usedCount < ctx.totalCount) "$base (newest first; the rest didn't fit)" else base
    }

    private suspend fun planForTask(task: QuickTask, database: BrainDumpDatabase): Plan {
        val (items, restricted) = loadThoughts(database)
        if (items.isEmpty()) {
            return Plan(null, direct = if (restricted) "None of the selected thoughts exist any more. Change the selection and try again." else "You haven't saved any thoughts yet, so there is nothing to work with.")
        }
        if (task == QuickTask.SUMMARISE && items.size == 1) {
            return Plan(AiPrompts.summariseOne(items[0].text), note = "Based on 1 ${if (restricted) "selected" else "saved"} thought" +
                if (items[0].text.length > ThoughtContext.DEFAULT_MAX_CHARS) " (shortened)" else "")
        }
        val ctx = ThoughtContext.build(items)
        val prompt = when (task) {
            QuickTask.SUMMARISE -> AiPrompts.summariseAll(ctx)
            QuickTask.EXTRACT_TASKS -> AiPrompts.extractTasks(ctx)
            QuickTask.DEADLINES -> AiPrompts.deadlines(ctx, System.currentTimeMillis())
            QuickTask.CATEGORISE -> AiPrompts.categorise(ctx)
        }
        return Plan(prompt, note = describe(ctx, restricted))
    }

    private suspend fun planForTyped(question: String, database: BrainDumpDatabase): Plan =
        when (AssistantIntentClassifier.classify(question)) {
            AssistantIntent.SUMMARISE -> planForTask(QuickTask.SUMMARISE, database)
            AssistantIntent.TASKS -> planForTask(QuickTask.EXTRACT_TASKS, database)
            AssistantIntent.DEADLINES -> planForTask(QuickTask.DEADLINES, database)
            AssistantIntent.CATEGORISE -> planForTask(QuickTask.CATEGORISE, database)
            AssistantIntent.ABOUT_THOUGHTS -> {
                val (items, restricted) = loadThoughts(database)
                val relevant = ThoughtContext.select(question, items)
                if (relevant.isEmpty()) {
                    Plan(null, direct = "I couldn't find any ${if (restricted) "selected" else "saved"} thoughts related to that.", note = "Searched ${items.size} ${if (restricted) "selected" else "saved"} thoughts")
                } else {
                    val ctx = ThoughtContext.build(relevant)
                    Plan(AiPrompts.answerFromThoughts(question, ctx), note = "Based on ${ctx.usedCount} matching thought${if (ctx.usedCount == 1) "" else "s"} out of ${items.size}")
                }
            }
            AssistantIntent.GENERAL -> {
                val history = _messages.value
                    .filter { !it.isError }
                    .dropLast(1) // the question itself was just added
                    .map { ChatTurn(it.role == Role.User, it.text) }
                Plan(AiPrompts.general(question, history), note = "No saved thoughts were used")
            }
        }
}
