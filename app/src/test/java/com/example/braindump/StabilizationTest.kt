package com.example.braindump

import com.example.braindump.ai.AiPrompts
import com.example.braindump.ai.ThoughtContext
import com.example.braindump.ui.components.OverlayGate
import com.example.braindump.ui.components.shouldDismissSheet
import com.example.braindump.ui.library.LibraryFilter
import com.example.braindump.ui.library.matching
import com.example.braindump.ui.theme.ThemeMode
import org.junit.Assert.*
import org.junit.Test

class StabilizationTest {
    private val row = Reminder(7, 3, "Call", "Remind me to call daily at 4 PM", 1000L)

    @Test fun pendingIntentAloneCannotKeepAFailedEditScheduled() {
        val accepted = emptyMap<Int, Long>().afterSubmission(row, ReminderScheduler.Result.Scheduled)
        assertEquals(1000L, accepted[7])
        val edit = row.copy(reminderTime = 2000L)
        for (failure in listOf(ReminderScheduler.Result.ExactAlarmDenied,
            ReminderScheduler.Result.TimeInPast, ReminderScheduler.Result.Failed("offline"))) {
            assertFalse(accepted.afterSubmission(edit, failure).containsKey(7))
        }
        assertEquals(2000L, accepted.afterSubmission(edit, ReminderScheduler.Result.Scheduled)[7])
    }

    @Test fun staleBroadcastCannotFireAnEditedOrCompletedReminder() {
        assertFalse(row.isDue(500L, null))
        assertFalse(row.isDue(1200L, 900L))
        assertFalse(row.copy(completed = true).isDue(1200L, 1000L))
        assertTrue(row.isDue(1000L, null))
        assertTrue(row.isDue(1200L, 1000L))
    }

    @Test fun relativeDelayNeverTurnsIntoARepeatAfterSaving() {
        listOf("Remind me to read daily in 10 minutes", "Remind me every Monday in half an hour").forEach {
            val parsed = ReminderParser.analyze(it, 1000L) as ReminderParseResult.Found
            assertEquals(RepeatKind.NONE, parsed.reminder.repeat)
            assertEquals(parsed.reminder.repeat, ReminderParser.detectRepeat(it))
            assertNull(row.copy(originalText = it).nextOccurrence(2000L))
        }
    }

    @Test fun advancingPreservesIdentityAndSkipsPastOccurrences() {
        val next = checkNotNull(row.nextOccurrence(200000000L))
        assertTrue(next.reminderTime > 200000000L)
        assertEquals(row, next.copy(reminderTime = row.reminderTime))
    }

    @Test fun rapidConfirmAndDismissFireOnlyOnce() {
        val gate = OverlayGate()
        var count = 0
        repeat(3) { gate.perform { count++; gate.beginClose() } }
        assertEquals(1, count)
        assertFalse(gate.beginClose())
    }

    @Test fun cancelledOrUnmeasuredSheetNeverDismisses() {
        assertFalse(shouldDismissSheet(200f, 400, true))
        assertFalse(shouldDismissSheet(200f, 0, false))
        assertFalse(shouldDismissSheet(100f, 400, false))
        assertTrue(shouldDismissSheet(101f, 400, false))
    }

    @Test fun singleThoughtAndQuestionHaveBoundsAndKeepInstructions() {
        val long = "x".repeat(10000) + "OUT_OF_BUDGET"
        val summary = AiPrompts.summariseOne(long)
        assertTrue(summary.contains("x".repeat(ThoughtContext.DEFAULT_MAX_CHARS)))
        assertTrue(summary.endsWith("Summary:"))
        val general = AiPrompts.general(long, emptyList())
        val answer = AiPrompts.answerFromThoughts(long, ThoughtContext.build(emptyList()))
        assertTrue(general.endsWith("Assistant:"))
        assertTrue(answer.endsWith("Answer:"))
        listOf(summary, general, answer).forEach { assertFalse(it.contains("OUT_OF_BUDGET")) }
    }

    @Test fun libraryCombinesRealCategoriesWithSearchAndKeepsOrder() {
        val rows = listOf(Dump(4, "Order tea"), Dump(3, "Coffee"), Dump(2, "Tea time"))
        fun results(query: String, filter: LibraryFilter) =
            rows.matching(query, filter, setOf(2, 3), setOf(4)).map { it.id }
        assertEquals(listOf(4, 2), results(" TEA ", LibraryFilter.All))
        assertEquals(listOf(2), results("tea", LibraryFilter.Favorites))
        assertEquals(listOf(4), results("", LibraryFilter.Reminders))
        assertTrue(results("coffee", LibraryFilter.Reminders).isEmpty())
    }

    @Test fun themeOverridesRespectDeviceSelection() {
        for (dark in listOf(true, false)) {
            assertEquals(dark, ThemeMode.System.resolveDark(dark))
            assertFalse(ThemeMode.Light.resolveDark(dark))
            assertTrue(ThemeMode.Dark.resolveDark(dark))
        }
    }
}
