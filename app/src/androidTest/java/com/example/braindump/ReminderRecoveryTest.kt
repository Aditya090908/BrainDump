package com.example.braindump

import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Use only on a disposable emulator with exact alarms and notifications denied. */
class ReminderRecoveryTest {
    @Test fun deniedAlarmIsStoredOnceAndCanBeRearmedAfterGrant() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("deniedAlarmFixture") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertFalse(ReminderScheduler.canScheduleExactAlarms(context))
        assertFalse(ReminderScheduler.notificationsAllowed(context))
        val db = DatabaseProvider.getDatabase(context)
        val title = "Synthetic recovery ${UUID.randomUUID()}"
        val time = System.currentTimeMillis() + 120_000L
        suspend fun submit() = ReminderRepository.createAndSchedule(
            context, db, 0, title, title, time, preventDuplicate = true
        ) as ReminderOutcome.NotScheduled
        val saved = submit()
        assertEquals(ReminderProblem.EXACT_ALARM_PERMISSION, saved.problem)
        assertEquals(ReminderProblem.DUPLICATE, submit().problem)
        assertEquals(0, ReminderRepository.ensureScheduled(context, db, force = true))
        val row = db.reminderDao().getPendingReminders().single { it.title == title }
        assertEquals(saved.reminder, row)
        assertTrue(row.id !in ReminderScheduler.scheduledTimes.value)
    }
}
