package com.example.braindump.ui.dump

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.braindump.BrainDumpDatabase
import com.example.braindump.Dump
import com.example.braindump.ParsedReminder
import com.example.braindump.ReminderOutcome
import com.example.braindump.ReminderProblem
import com.example.braindump.ReminderRepository
import com.example.braindump.saveTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Keep one confirmed write alive through rotation or a tab change without retaining the screen. */
internal class CaptureViewModel : ViewModel() {
    data class Completion(val id: Int?, val result: SaveResult)

    var saving by mutableStateOf(false)
        private set
    var completion by mutableStateOf<Completion?>(null)
        private set

    fun consume() = completion.also { completion = null }

    fun save(app: Context, db: BrainDumpDatabase, text: String, reminder: ParsedReminder?) {
        if (saving || completion != null || text.isBlank()) return
        saving = true
        viewModelScope.launch {
            try {
                // Once insertion starts, finish the associated writes even if the activity finishes.
                withContext(NonCancellable) {
                    var id: Int? = null
                    val result = try {
                        val row = db.dumpDao().insertDump(Dump(text = text))
                        id = row.toInt()
                        saveTimestamp(app.getSharedPreferences("brain_dump_settings", Context.MODE_PRIVATE),
                            row, System.currentTimeMillis())
                        if (reminder == null) SaveResult.ThoughtOnly else {
                            when (val outcome = ReminderRepository.createAndSchedule(
                                app, db, id, reminder.title, text, reminder.reminderTime
                            )) {
                                is ReminderOutcome.Scheduled -> SaveResult.Scheduled(outcome.reminder)
                                is ReminderOutcome.NotScheduled -> SaveResult.NotScheduled(
                                    outcome.reminder, outcome.problem, outcome.message)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val message = if (id == null) "Couldn't save your thought. Please try again."
                            else "Thought saved. Check the Library and Reminders before retrying."
                        SaveResult.NotScheduled(null, ReminderProblem.DATABASE_ERROR, message, thoughtSaved = id != null)
                    }
                    completion = Completion(id, result)
                }
            } finally {
                saving = false
            }
        }
    }
}
