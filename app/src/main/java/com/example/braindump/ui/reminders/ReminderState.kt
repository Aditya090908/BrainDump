package com.example.braindump.ui.reminders

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.braindump.Reminder
import com.example.braindump.ui.common.AppSignals
import kotlinx.coroutines.delay

/** Room invalidations cover writes. Time passing also moves rows between Upcoming and Past. */
@Composable
internal fun rememberReminderTime(rows: List<Reminder>): Long {
    val resumed by AppSignals.resumed.collectAsState()
    var now by remember(rows, resumed) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(rows, resumed) {
        while (true) {
            val next = rows.firstOrNull { !it.completed && it.reminderTime > now } ?: break
            delay((next.reminderTime - System.currentTimeMillis()).coerceAtLeast(1))
            now = System.currentTimeMillis()
        }
    }
    return now
}
