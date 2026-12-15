package com.example.braindump.ai

import android.content.Context
import android.util.Log
import android.os.SystemClock
import com.example.braindump.BrainDumpDatabase
import com.example.braindump.ParsedReminder
import com.example.braindump.ReminderOutcome
import com.example.braindump.ReminderParseResult
import com.example.braindump.ReminderParser
import com.example.braindump.ReminderRepository
import com.example.braindump.ReminderScheduler
import com.example.braindump.RepeatKind
import com.example.braindump.getTimestamp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** UI actions and transcript mutations run on Main. Only the worker touches the engine. */
object AiRuntime {

    private const val TAG = "AiRuntime"

    sealed class ModelState {
        object NotLoaded : ModelState()
        object Loading : ModelState()
        object Ready : ModelState()
        data class Failed(val message: String, val modelMissing: Boolean) : ModelState()

        fun accepts(text: String): Boolean = when (this) {
            Ready -> true
            is Failed -> when (AssistantIntentClassifier.classify(text.trim())) {
                AssistantIntent.REMIND, AssistantIntent.UPCOMING -> true
                else -> false
            }
            else -> false
        }
    }

    enum class Role { User, Assistant }

    data class ChatMessage(
        val id: Long,
        val role: Role,
        val text: String,
        val note: String? = null,
        val isError: Boolean = false,
        val sources: List<ThoughtItem> = emptyList(),
        val proposal: Proposal? = null
    )

    enum class QuickTask(val label: String) {
        SUMMARISE("Summarise my thoughts"),
        EXTRACT_TASKS("Extract tasks from my thoughts"),
        DEADLINES("Find deadlines and dates"),
        CATEGORISE("Organise my thoughts into categories")
    }

    enum class Phase(val label: String) {
        Preparing("Preparing your answer..."),
        Searching("Searching your memories..."),
        Thinking("BrainDump AI is thinking..."),
        Scheduling("Creating your reminder..."),
        Stopping("Stopping...")
    }

    data class Proposal(val original: String, val parsed: ParsedReminder)
    private data class Request(val text: String, val task: QuickTask?, val database: BrainDumpDatabase)
    private data class Answer(
        val text: String,
        val note: String? = null,
        val sources: List<ThoughtItem> = emptyList(),
        val proposal: Proposal? = null
    )

    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val generationLock = Mutex()
    private val manager by lazy { LocalAIManager(appContext) }
    private val _state = MutableStateFlow<ModelState>(ModelState.NotLoaded)
    val state = _state.asStateFlow()
    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages = _messages.asStateFlow()
    private val _phase = MutableStateFlow<Phase?>(null)
    val phase = _phase.asStateFlow()
    private val _scopeIds = MutableStateFlow<Set<Int>>(emptySet())
    val scopeIds = _scopeIds.asStateFlow()

    private var nextId = 1L
    private var historyStart = 0
    private var lastRun: Request? = null
    private var active: Job? = null
    private var loading: Job? = null
    private var token = Any()

    fun attach(context: Context) {
        if (!::appContext.isInitialized) appContext = context.applicationContext
    }

    fun ensureLoaded() = load(false)
    fun retryLoad() = load(true)

    private fun load(retry: Boolean) {
        if (loading?.isActive == true) return
        loading = scope.launch {
            generationLock.withLock {
                val current = state.value
                if (current != ModelState.NotLoaded && !(retry && current is ModelState.Failed)) return@withLock
                _state.value = ModelState.Loading
                val start = SystemClock.elapsedRealtime()
                try {
                    _state.value = withContext(Dispatchers.IO) {
                        val file = manager.modelFile() ?: error("Storage unavailable")
                        when {
                            !file.isFile -> ModelState.Failed("Local model required.\n${file.absolutePath}", true)
                            !validModel(file) -> ModelState.Failed(
                                "The model does not match the supported Gemma file. Check its SHA-256 against the README.", false)
                            else -> {
                                currentCoroutineContext().ensureActive()
                                manager.initialize(file)
                                Log.i(TAG, "Verified and initialized ms=${SystemClock.elapsedRealtime() - start}")
                                ModelState.Ready
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: LinkageError) {
                    Log.e(TAG, "Native engine unavailable", e)
                    _state.value = ModelState.Failed("This device cannot load the local AI engine.", false)
                } catch (e: Exception) {
                    Log.e(TAG, "Initialization failed", e)
                    _state.value = ModelState.Failed("Check the local model file and available memory, then retry.", false)
                }
            }
        }
    }

    fun release() {
        loading?.cancel()
        cancel()
        scope.launch {
            generationLock.withLock {
                try {
                    withContext(Dispatchers.IO) { manager.close() }
                    Log.i(TAG, "Released")
                } catch (e: Exception) {
                    Log.w(TAG, "Cleanup failed", e)
                } catch (e: LinkageError) {
                    Log.w(TAG, "Native cleanup unavailable", e)
                } finally {
                    _state.value = ModelState.NotLoaded
                }
            }
        }
    }

    fun cancel() {
        val job = active ?: return
        if (phase.value == Phase.Stopping || phase.value == null) return
        val current = token
        _phase.value = Phase.Stopping
        job.cancel()
        scope.launch(Dispatchers.IO) {
            try {
                manager.cancel(current)
            } catch (e: Exception) {
                Log.w(TAG, "Cancellation pending", e)
            } catch (e: LinkageError) {
                Log.w(TAG, "Native cancellation unavailable", e)
            }
        }
    }

    fun newConversation() {
        if (phase.value != null) return
        _messages.value = emptyList()
        historyStart = 0
        lastRun = null
    }

    fun setScope(ids: Set<Int>) {
        if (phase.value != null || ids == scopeIds.value) return
        _scopeIds.value = ids
        // Previous context may include sources outside the new selection.
        historyStart = messages.value.size
    }

    fun sendUserMessage(text: String, database: BrainDumpDatabase): Boolean {
        if (text.isBlank() || text.trim().length > AiPrompts.MAX_QUESTION_CHARS) return false
        return start(Request(text.trim(), null, database))
    }

    fun runQuickTask(task: QuickTask, database: BrainDumpDatabase) = start(Request(task.label, task, database))

    fun retryLast() {
        if (messages.value.lastOrNull()?.isError == true) lastRun?.let { start(it, retry = true) }
    }

    private fun start(request: Request, retry: Boolean = false): Boolean {
        if (phase.value != null || !generationLock.tryLock()) return false
        if (!state.value.accepts(request.text) || (request.task != null && state.value != ModelState.Ready)) {
            generationLock.unlock()
            return false
        }
        lastRun = request
        val current = Any().also { token = it }
        _phase.value = Phase.Preparing
        if (retry) {
            _messages.value = messages.value.dropLast(1)
        } else {
            _messages.value = messages.value + ChatMessage(nextId++, Role.User, request.text)
        }
        val historySize = (messages.value.size - historyStart).coerceIn(1, 15)
        val history = messages.value.takeLast(historySize).dropLast(1)
        active = scope.launch {
            try {
                val result = withContext(Dispatchers.Default) { answer(request, history, current) }
                add(result)
            } catch (e: CancellationException) {
                Log.i(TAG, "Cancelled")
                add(Answer("Request stopped."))
            } catch (e: Exception) {
                if (phase.value == Phase.Stopping) add(Answer("Request stopped.")) else failed(e)
            } catch (e: LinkageError) {
                failed(e)
            } finally {
                generationLock.unlock()
                if (messages.value.lastOrNull()?.isError != true) lastRun = null
                active = null
                _phase.value = null
            }
        }
        return true
    }

    private fun failed(error: Throwable) {
        Log.e(TAG, "Request failed (${error.javaClass.simpleName})")
        add(Answer("BrainDump AI couldn't complete that request."), error = true)
    }

    private fun add(answer: Answer, error: Boolean = false) {
        _messages.value = messages.value + ChatMessage(nextId++, Role.Assistant, answer.text,
            answer.note, error, answer.sources, answer.proposal)
    }

    private fun date(time: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

    fun resolveProposal(id: Long, confirm: Boolean, database: BrainDumpDatabase) {
        if (phase.value != null) return
        val proposal = messages.value.lastOrNull()?.takeIf { it.id == id }?.proposal ?: return
        if (!confirm) {
            add(Answer("Reminder cancelled."))
            return
        }
        _phase.value = Phase.Scheduling
        scope.launch {
            try {
                val parsed = proposal.parsed
                val outcome = ReminderRepository.createAndSchedule(
                    appContext, database, 0, parsed.title, proposal.original, parsed.reminderTime,
                    preventDuplicate = true
                )
                val text = when (outcome) {
                    is ReminderOutcome.Scheduled -> "Reminder scheduled for ${date(parsed.reminderTime)}." +
                        if (ReminderScheduler.notificationsAllowed(appContext)) "" else " Notifications are off. Enable them in Settings."
                    is ReminderOutcome.NotScheduled -> outcome.message
                }
                add(Answer(text))
            } catch (e: Exception) {
                add(Answer("I couldn't verify scheduling. Check Reminders before trying again."))
            } finally {
                _phase.value = null
            }
        }
    }

    private suspend fun stage(next: Phase) {
        currentCoroutineContext().ensureActive()
        _phase.value?.takeUnless { it == Phase.Stopping }?.let { _phase.compareAndSet(it, next) }
    }

    private suspend fun generate(prompt: String, token: Any): String {
        stage(Phase.Thinking)
        val start = SystemClock.elapsedRealtime()
        val text = manager.generateOnce(prompt, token)
        currentCoroutineContext().ensureActive()
        Log.i(TAG, "Generated ms=${SystemClock.elapsedRealtime() - start}")
        return text
    }

    private suspend fun answer(req: Request, history: List<ChatMessage>, token: Any): Answer {
        val question = req.text
        val intent = AssistantIntentClassifier.classify(question)
        when (intent) {
            AssistantIntent.REMIND -> return when (val result = ReminderParser.analyze(question)) {
                is ReminderParseResult.Found -> {
                    val reminder = result.reminder
                    val repeat = if (reminder.repeat == RepeatKind.NONE) "" else " · ${reminder.repeat.name.lowercase()}"
                    Answer("Create this reminder?\n${reminder.title}\n${date(reminder.reminderTime)}$repeat",
                        proposal = Proposal(question, reminder))
                }
                is ReminderParseResult.Rejected -> Answer(result.reason)
                ReminderParseResult.NoReminder -> Answer("Include a time, for example “Remind me tomorrow at 7 PM to study.”")
            }
            AssistantIntent.UPCOMING -> {
                val rows = req.database.reminderDao().upcoming(System.currentTimeMillis())
                if (rows.isEmpty()) return Answer("No upcoming reminders.")
                return Answer(rows.take(5).joinToString("\n") { "${date(it.reminderTime)} · ${it.title}" },
                    if (rows.size > 5) "First five upcoming reminders" else "Upcoming reminders")
            }
            else -> Unit
        }
        if (intent == AssistantIntent.GENERAL && AssistantIntentClassifier.inlineWriting(question)) {
            AiPrompts.inlineSummary(question)?.let { summary ->
                return Answer(summary.render(generate(summary.prompt, token)), "Summary · original sentences")
            }
            return Answer(generate(AiPrompts.writing(question), token), "Supplied text only")
        }
        val prior = history.lastOrNull()?.sources.orEmpty()
        val follow = intent == AssistantIntent.GENERAL && prior.isNotEmpty() &&
            AssistantIntentClassifier.isFollowUp(question)
        if (!follow && req.task == null && intent == AssistantIntent.GENERAL) {
            val turns = history.filterNot { it.isError || it.proposal != null }
                .map { ChatTurn(it.role == Role.User, it.text) }
            return Answer(generate(AiPrompts.general(question, turns), token), "Conversation only")
        }
        val task = req.task ?: when (intent) {
            AssistantIntent.SUMMARISE -> QuickTask.SUMMARISE
            AssistantIntent.TASKS -> QuickTask.EXTRACT_TASKS
            AssistantIntent.DEADLINES -> QuickTask.DEADLINES
            AssistantIntent.CATEGORISE -> QuickTask.CATEGORISE
            else -> null
        }
        stage(Phase.Searching)
        val ids = if (follow) prior.map { it.id }.toSet() else scopeIds.value
        val query = question.takeIf { !follow && intent == AssistantIntent.ABOUT_THOUGHTS && task == null }
        val items = retrieve(req.database, ids, query)
        stage(Phase.Preparing)
        if (items.isEmpty()) return Answer(if (ids.isEmpty()) "I couldn't find any matching saved thoughts."
            else "No matching thoughts in this selection.")
        val context = ThoughtContext.build(items, perThoughtMax =
            if (items.size == 1 && task == QuickTask.SUMMARISE) 2300 else ThoughtContext.PER_THOUGHT_MAX)
        val sources = context.sources()
        val prompt = when (task) {
            QuickTask.SUMMARISE -> {
                val summary = AiPrompts.savedSummary(context)
                val selection = if (summary.needsSelection) generate(summary.prompt, token) else ""
                return Answer(summary.render(selection), "Summary · saved excerpts", summary.sourcesFor(selection))
            }
            QuickTask.EXTRACT_TASKS -> AiPrompts.extractTasks(context)
            QuickTask.DEADLINES -> AiPrompts.deadlines(context, System.currentTimeMillis())
            QuickTask.CATEGORISE -> AiPrompts.categorise(context)
            null -> AiPrompts.answerFromThoughts(question, context)
        }
        return Answer(generate(prompt, token), "Draft · check against ${sources.size} supplied notes", sources)
    }

    private suspend fun retrieve(db: BrainDumpDatabase, ids: Set<Int>, query: String?): List<ThoughtItem> {
        val prefs = appContext.getSharedPreferences("brain_dump_settings", Context.MODE_PRIVATE)
        var before = Long.MAX_VALUE
        var best = emptyList<ThoughtItem>()
        do {
            currentCoroutineContext().ensureActive()
            val page = db.dumpDao().memoryPage(before, 64)
            if (page.isEmpty()) break
            before = page.last().id.toLong()
            val candidates = page.filter { (ids.isEmpty() || it.id in ids) && it.text.isNotBlank() }
                .map { ThoughtItem(it.id, it.text) }
            best = if (query == null) (best + candidates).take(10)
                else ThoughtContext.select(query, best + candidates)
            if (query == null && best.size == 10) break
        } while (page.size == 64)
        return best.map {
            val item = if (query == null) it else ThoughtContext.excerpt(it, query)
            item.copy(createdAt = getTimestamp(prefs, it.id))
        }
    }
}
