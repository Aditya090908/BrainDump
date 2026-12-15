package com.example.braindump

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Pure JVM tests. "Now" is fixed: Wednesday 18 November 2026, 14:00 in Asia/Kolkata. */
class ReminderParserTest {

    private val zone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        Calendar.getInstance(zone).apply { clear(); set(y, mo - 1, d, h, mi, 0) }.timeInMillis

    private val now = at(2026, 11, 18, 14, 0)

    @Test fun weeklyPrefixDoesNotEatTheStartOfTheTask() {
        val reminder = found("Remind me every Monday to review project notes at 9 AM")
        assertEquals("Review project notes", reminder.title)
        assertEquals(RepeatKind.WEEKLY, reminder.repeat)
    }

    @Test fun nonexistentLocalTimeIsNotSilentlyMovedToAnotherHour() {
        val ny = TimeZone.getTimeZone("America/New_York")
        val beforeGap = Calendar.getInstance(ny).apply {
            clear()
            set(2026, Calendar.MARCH, 7, 13, 0)
        }.timeInMillis
        val result = ReminderParser.analyze("Remind me tomorrow at 2:30 AM to call", beforeGap, ny)
        assertTrue(result is ReminderParseResult.Rejected)
    }

    @Test fun longInactivePeriodsStillProduceTheNextDailyAndWeeklyAlarm() {
        val past = at(2010, 11, 17, 13, 30) // Wednesday
        assertEquals(at(2026, 11, 19, 13, 30), ReminderParser.nextRepeat(past, RepeatKind.DAILY, now, zone))
        assertEquals(at(2026, 11, 25, 13, 30), ReminderParser.nextRepeat(past, RepeatKind.WEEKLY, now, zone))
    }

    @Test fun interveningSpringClockChangeDoesNotShiftLaterWallTime() {
        val ny = TimeZone.getTimeZone("America/New_York")
        fun local(day: Int, hour: Int) = Calendar.getInstance(ny).apply {
            clear()
            set(2026, Calendar.MARCH, day, hour, 30)
        }.timeInMillis
        assertEquals(local(9, 2), ReminderParser.nextRepeat(local(7, 2), RepeatKind.DAILY, local(8, 4), ny))
    }

    private fun analyze(text: String) = ReminderParser.analyze(text, now, zone)

    private fun found(text: String): ParsedReminder {
        val r = analyze(text)
        assertTrue("Expected a reminder for \"$text\" but got $r", r is ReminderParseResult.Found)
        return (r as ReminderParseResult.Found).reminder
    }

    private fun rejected(text: String): ReminderParseResult.Rejected {
        val r = analyze(text)
        assertTrue("Expected a rejection for \"$text\" but got $r", r is ReminderParseResult.Rejected)
        return r as ReminderParseResult.Rejected
    }

    private fun none(text: String) =
        assertEquals("\"$text\" should be an ordinary thought", ReminderParseResult.NoReminder, analyze(text))

    // ---- the phrases from the requirements ----

    @Test fun studyAtSixPm() {
        val r = found("Remind me to study at 6 PM")
        assertEquals("Study", r.title)
        assertEquals(at(2026, 11, 18, 18, 0), r.reminderTime)
    }

    @Test fun callRahulTomorrow() {
        val r = found("Remind me to call Rahul tomorrow at 10 AM")
        assertEquals("Call Rahul", r.title)
        assertEquals(at(2026, 11, 19, 10, 0), r.reminderTime)
    }

    @Test fun meetingWithoutTriggerButWithTimeAndToday() {
        val r = found("Meeting at 4:30 PM today")
        assertEquals("Meeting", r.title)
        assertEquals(at(2026, 11, 18, 16, 30), r.reminderTime)
    }

    @Test fun explicitDateAndTime() {
        val r = found("Remind me to submit my assignment on 20 November at 9 AM")
        assertEquals("Submit my assignment", r.title)
        assertEquals(at(2026, 11, 20, 9, 0), r.reminderTime)
    }

    @Test fun relativeMinutes() {
        val r = found("Remind me to drink water in 30 minutes")
        assertEquals("Drink water", r.title)
        assertEquals(now + 30 * 60_000L, r.reminderTime)
    }

    @Test fun halfAnHour() {
        assertEquals(now + 30 * 60_000L, found("remind me to stand up in half an hour").reminderTime)
    }

    @Test fun weeklyRepeat() {
        val r = found("Remind me to attend class every Monday at 8 AM")
        assertEquals("Attend class", r.title)
        assertEquals(RepeatKind.WEEKLY, r.repeat)
        assertEquals(at(2026, 11, 23, 8, 0), r.reminderTime) // next Monday
    }

    @Test fun dailyRepeatRollsToTomorrowWhenTimeHasPassed() {
        val r = found("Remind me to wake up daily at 6:30 am")
        assertEquals(RepeatKind.DAILY, r.repeat)
        assertEquals(at(2026, 11, 19, 6, 30), r.reminderTime)
    }

    @Test fun dotTimeAndWeekday() {
        assertEquals(at(2026, 11, 20, 18, 30), found("Reminder: gym on friday at 6.30 pm").reminderTime)
        assertEquals(at(2026, 11, 18, 14, 20).let { it }, found("lunch at 2.20pm today").reminderTime)
    }

    @Test fun periodWordsResolveAmPm() {
        assertEquals(at(2026, 11, 18, 20, 0), found("Remind me to take pills at 8 in the evening").reminderTime)
        assertEquals(at(2026, 11, 18, 21, 0), found("Remind me tonight at 9 to read").reminderTime)
    }

    @Test fun noonTomorrowAndNextWeekday() {
        assertEquals(at(2026, 11, 19, 12, 0), found("Remind me to relax at noon tomorrow").reminderTime)
        assertEquals(at(2026, 11, 23, 15, 0), found("dentist next monday at 3pm").reminderTime)
    }

    @Test fun dateWithYear() {
        assertEquals(at(2026, 12, 5, 19, 0), found("Remind me on 5 Dec 2026 at 7pm to renew").reminderTime)
    }

    // ---- ordinary text must never become a reminder ----

    @Test fun numbersAloneAreNotReminders() {
        none("I have 3 tasks and 5 notes")
        none("Buy 3 apples at 5 stores")
        none("The version is 3.5 and costs 12.50")
        none("Page 3:45 of the book")
        none("look at 3 to 5 items")
        none("Study 6 PM")
        none("Call at 5")
        none("")
        none("   ")
    }

    // ---- invalid, past and ambiguous input is rejected with a reason, never dropped ----

    @Test fun pastTimeTodayIsRejected() {
        val r = rejected("Remind me to x at 1:00 PM today")
        assertTrue(r.reason, r.reason.contains("already passed"))
        assertTrue(rejected("Remind me to x at 13:45").reason.contains("already passed"))
    }

    @Test fun pastDateIsRejectedWithAdvice() {
        val r = rejected("Remind me to x on 10 November at 9 AM")
        assertTrue(r.reason, r.reason.contains("already passed this year"))
    }

    @Test fun nonexistentDateIsRejected() {
        assertTrue(rejected("Remind me to x on 31 November at 9 AM").reason.contains("not a valid date"))
    }

    @Test fun invalidTimeIsRejected() {
        assertTrue(rejected("Remind me to x at 25:00").reason.contains("not a valid time"))
    }

    @Test fun ambiguousAmPmIsRejected() {
        assertTrue(rejected("Remind me to study at 6").reason.contains("AM or PM"))
        assertTrue(rejected("Remind me at 10 to stretch").reason.contains("AM or PM"))
        assertTrue(rejected("Meeting at 4:30").reason.contains("AM or PM"))
    }

    @Test fun ambiguousNumericDateIsRejected() {
        assertTrue(rejected("Remind me to pay rent on 20/11 at 9 am").reason.contains("month as a word"))
    }

    @Test fun triggerWithoutTimeIsRejected() {
        val r = rejected("Remind me to call mom")
        assertEquals("Call mom", r.title)
        assertTrue(r.reason.contains("couldn't find a time"))
    }

    @Test fun zeroDelayIsRejected() {
        assertTrue(rejected("Remind me to x in 0 minutes").reason.contains("longer than zero"))
    }

    @Test fun parseWrapperOnlyReturnsValidReminders() {
        assertEquals(null, ReminderParser.parse("Remind me to call mom"))
        assertEquals("Study", ReminderParser.parse("Remind me to study at 11:59 PM")?.title)
    }

    // ---- repeat helpers used by the receiver and the boot receiver ----

    @Test fun detectRepeat() {
        assertEquals(RepeatKind.WEEKLY, ReminderParser.detectRepeat("class every Monday at 8"))
        assertEquals(RepeatKind.DAILY, ReminderParser.detectRepeat("take vitamins daily"))
        assertEquals(RepeatKind.NONE, ReminderParser.detectRepeat("call Rahul tomorrow"))
    }

    @Test fun nextRepeatKeepsTimeOfDayAndSkipsMissedSlots() {
        val monday8 = at(2026, 11, 16, 8, 0)
        assertEquals(at(2026, 11, 23, 8, 0), ReminderParser.nextRepeat(monday8, RepeatKind.WEEKLY, now, zone))
        val daily = at(2026, 11, 10, 9, 15)
        assertEquals(at(2026, 11, 19, 9, 15), ReminderParser.nextRepeat(daily, RepeatKind.DAILY, now, zone))
        assertEquals(daily, ReminderParser.nextRepeat(daily, RepeatKind.NONE, now, zone))
    }
}
