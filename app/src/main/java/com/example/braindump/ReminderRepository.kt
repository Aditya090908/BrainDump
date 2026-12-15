package com.example.braindump

import android.app.NotificationManager
import android.content.Context
import android.util.Log
import androidx.room3.withWriteTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class ReminderProblem { TIME_IN_PAST, EXACT_ALARM_PERMISSION, SCHEDULING_FAILED, DATABASE_ERROR, DUPLICATE }

/** Result of creating or editing a reminder. [Scheduled] means AlarmManager accepted the alarm. */
sealed class ReminderOutcome {
    data class Scheduled(val reminder: Reminder) : ReminderOutcome()
    data class NotScheduled(
        val reminder: Reminder?,
        val problem: ReminderProblem,
        val message: String
    ) : ReminderOutcome()
}

/**
 * All reminder persistence + alarm operations. Room is the source of truth; the alarm is always
 * (re)derived from the stored row, which is what makes reboot and permission recovery work.
 */
object ReminderRepository {
    private const val TAG = "ReminderRepository"

    // One writer for alarm, UI and boot operations, including their post-commit effects.
    private val lock = Mutex()
    val deliveryTick = MutableStateFlow(0)

    private suspend fun <T> serialized(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        lock.withLock { withContext(NonCancellable) { block() } }
    }

    suspend fun createAndSchedule(
        context: Context,
        database: BrainDumpDatabase,
        thoughtId: Int,
        title: String,
        originalText: String,
        time: Long,
        preventDuplicate: Boolean = false
    ): ReminderOutcome = serialized {
        val now = System.currentTimeMillis()
        if (time <= now) {
            return@serialized ReminderOutcome.NotScheduled(null, ReminderProblem.TIME_IN_PAST, "That time has already passed.")
        }
        val draft = Reminder(thoughtId = thoughtId, title = title, originalText = originalText, reminderTime = time)
        val saved = try {
            // Check and insert under the same writer lock, including after a permission failure.
            if (preventDuplicate && database.reminderDao().getPendingReminders().any { it.matchesRequest(draft, now) }) {
                return@serialized ReminderOutcome.NotScheduled(null, ReminderProblem.DUPLICATE,
                    "That reminder is already saved. Check Reminders for its status.")
            }
            check(thoughtId == 0 || database.dumpDao().exists(thoughtId)) { "Thought no longer exists" }
            val id = database.reminderDao().insertReminder(draft)
            draft.copy(id = id.toInt())
        } catch (e: Exception) {
            Log.e(TAG, "Could not store reminder", e)
            return@serialized ReminderOutcome.NotScheduled(null, ReminderProblem.DATABASE_ERROR, "Couldn't save the reminder: ${e.message ?: e.javaClass.simpleName}")
        }
        schedule(context, saved)
    }

    suspend fun retry(context: Context, database: BrainDumpDatabase, id: Int): ReminderOutcome = serialized {
        val current = database.reminderDao().getReminder(id)
        if (current == null || current.completed) {
            ReminderOutcome.NotScheduled(null, ReminderProblem.DATABASE_ERROR, "This reminder is no longer active.")
        } else schedule(context, current)
    }

    private fun schedule(context: Context, reminder: Reminder): ReminderOutcome =
        when (val result = ReminderScheduler.scheduleChecked(context, reminder)) {
            is ReminderScheduler.Result.Scheduled -> ReminderOutcome.Scheduled(reminder)
            is ReminderScheduler.Result.TimeInPast ->
                ReminderOutcome.NotScheduled(reminder, ReminderProblem.TIME_IN_PAST, "That time has already passed.")
            is ReminderScheduler.Result.ExactAlarmDenied ->
                ReminderOutcome.NotScheduled(
                    reminder, ReminderProblem.EXACT_ALARM_PERMISSION,
                    "The reminder is saved but not scheduled: Android needs the \"Alarms & reminders\" permission for BrainDump."
                )
            is ReminderScheduler.Result.Failed ->
                ReminderOutcome.NotScheduled(reminder, ReminderProblem.SCHEDULING_FAILED, "Android could not schedule the alarm: ${result.message}")
        }

    /** Edit title and/or time. The same PendingIntent replaces the old alarm only after a successful write. */
    suspend fun edit(
        context: Context,
        database: BrainDumpDatabase,
        reminder: Reminder,
        newTitle: String,
        newTime: Long
    ): ReminderOutcome = serialized {
        if (newTime <= System.currentTimeMillis()) {
            return@serialized ReminderOutcome.NotScheduled(reminder, ReminderProblem.TIME_IN_PAST, "Pick a time in the future.")
        }
        val updated = reminder.copy(title = newTitle.ifBlank { reminder.title }, reminderTime = newTime, completed = false)
        try {
            check(database.reminderDao().updateReminder(updated) == 1) { "Reminder no longer exists" }
        } catch (e: Exception) {
            Log.e(TAG, "Could not update reminder ${reminder.id}", e)
            return@serialized ReminderOutcome.NotScheduled(reminder, ReminderProblem.DATABASE_ERROR, "Couldn't update the reminder: ${e.message ?: e.javaClass.simpleName}")
        }
        val outcome = schedule(context, updated)
        if (outcome is ReminderOutcome.NotScheduled) ReminderScheduler.cancel(context, updated.id)
        outcome
    }

    private fun cancel(context: Context, id: Int) {
        ReminderScheduler.cancel(context, id)
        context.getSystemService(NotificationManager::class.java)?.cancel(id)
    }

    suspend fun complete(context: Context, database: BrainDumpDatabase, reminder: Reminder) = serialized {
        database.reminderDao().completeReminder(reminder.id)
        cancel(context, reminder.id)
    }

    suspend fun delete(context: Context, database: BrainDumpDatabase, reminder: Reminder) = serialized {
        database.reminderDao().deleteReminder(reminder)
        cancel(context, reminder.id)
    }

    suspend fun deleteThought(context: Context, database: BrainDumpDatabase, dump: Dump) = serialized {
        require(dump.id > 0)
        val linked = database.withWriteTransaction {
            val rows = database.reminderDao().forThought(dump.id)
            rows.forEach { database.reminderDao().deleteReminder(it) }
            database.dumpDao().deleteDump(dump)
            rows
        }
        linked.forEach { cancel(context, it.id) }
    }

    /** Real reminder that fires about 60 seconds from now through the normal alarm path. */
    suspend fun scheduleTest(context: Context, database: BrainDumpDatabase): ReminderOutcome =
        createAndSchedule(
            context, database,
            thoughtId = 0,
            title = "Test reminder",
            originalText = "BrainDump test notification. If you can read this, reminders work on this phone.",
            time = System.currentTimeMillis() + 60_000L
        )

    /**
     * Makes sure every upcoming reminder has an alarm. Called on app resume, after boot and
     * when the exact-alarm permission changes. Returns how many alarms were (re)armed.
     */
    suspend fun ensureScheduled(context: Context, database: BrainDumpDatabase, force: Boolean = false): Int =
        serialized {
            val now = System.currentTimeMillis()
            var armed = 0
            val allowed = ReminderScheduler.canScheduleExactAlarms(context)
            for (row in database.reminderDao().getPendingReminders()) {
                var reminder = row
                if (!allowed) {
                    ReminderScheduler.forget(row.id)
                    continue
                }
                if (row.reminderTime <= now) {
                    // Leave an in-flight broadcast alone during an ordinary foreground refresh.
                    if (!force && now - row.reminderTime < 60_000L) continue
                    ReminderScheduler.forget(row.id)
                    val next = row.nextOccurrence(now) ?: continue
                    database.reminderDao().updateReminder(next)
                    reminder = next
                }
                if (!force && ReminderScheduler.scheduledTimes.value[reminder.id] == reminder.reminderTime) continue
                if (schedule(context, reminder) is ReminderOutcome.Scheduled) armed++
            }
            armed
        }

    suspend fun deliver(context: Context, database: BrainDumpDatabase, id: Int, occurrence: Long?) = serialized {
        val row = database.reminderDao().getReminder(id) ?: return@serialized
        val now = System.currentTimeMillis()
        if (!row.isDue(now, occurrence)) return@serialized
        ReminderScheduler.forget(id)
        try {
            ReminderNotifier.show(context, row)
        } finally {
            deliveryTick.update { it + 1 }
            val next = row.nextOccurrence(now)
            if (next != null && database.reminderDao().updateReminder(next) == 1) {
                if (schedule(context, next) is ReminderOutcome.NotScheduled) {
                    Log.w(TAG, "Could not re-arm reminder ${row.id}")
                }
            }
        }
    }
}

// Existing Phase 3.5 broadcasts have no occurrence extra. A future row is never due.
internal fun Reminder.isDue(now: Long, occurrence: Long?) =
    !completed && reminderTime <= now && (occurrence == null || occurrence == reminderTime)

internal fun Reminder.nextOccurrence(now: Long): Reminder? {
    val repeat = ReminderParser.detectRepeat(originalText)
    if (repeat == RepeatKind.NONE) return null
    val next = ReminderParser.nextRepeat(reminderTime, repeat, now)
    return if (next > now) copy(reminderTime = next) else null
}

internal fun Reminder.matchesRequest(draft: Reminder, now: Long): Boolean {
    fun normalized(text: String) = text.trim().trimEnd('.', '!', '?')
        .replace(Regex("""\s+"""), " ").lowercase()
    return !completed && normalized(title) == normalized(draft.title) &&
        (reminderTime > now || ReminderParser.detectRepeat(originalText) != RepeatKind.NONE) &&
        (reminderTime / 60_000 == draft.reminderTime / 60_000 ||
            (originalText.isNotBlank() && normalized(originalText) == normalized(draft.originalText)))
}
