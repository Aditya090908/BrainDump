package com.example.braindump

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** How a reminder repeats. Stored implicitly: the kind is re-derived from the reminder text. */
enum class RepeatKind { NONE, DAILY, WEEKLY }

data class ParsedReminder(
    val title: String,
    val reminderTime: Long,
    val repeat: RepeatKind = RepeatKind.NONE
)

/** Outcome of analysing a thought for a reminder. Nothing is ever dropped silently. */
sealed class ReminderParseResult {
    /** Ordinary thought: no identifiable reminder. */
    object NoReminder : ReminderParseResult()

    /** A reminder with an unambiguous future date and time. */
    data class Found(val reminder: ParsedReminder) : ReminderParseResult()

    /** Reminder intent was detected but cannot be scheduled; [reason] explains why. */
    data class Rejected(val title: String, val reason: String) : ReminderParseResult()
}

/**
 * Natural-language reminder detection. Pure JVM (no Android classes) so it is unit-testable.
 *
 * A reminder is recognised when the text contains an explicit trigger ("remind me", "reminder",
 * "don't forget"...) or an unambiguous clock time together with a date word, a repeat rule or
 * "at". Plain numbers never create a reminder.
 */
object ReminderParser {

    /** Convenience wrapper: only fully valid reminders. Use [analyze] to see rejections. */
    fun parse(text: String): ParsedReminder? =
        (analyze(text) as? ReminderParseResult.Found)?.reminder

    private val ic = RegexOption.IGNORE_CASE

    private val DAYS = mapOf(
        "sunday" to Calendar.SUNDAY, "monday" to Calendar.MONDAY, "tuesday" to Calendar.TUESDAY,
        "wednesday" to Calendar.WEDNESDAY, "thursday" to Calendar.THURSDAY,
        "friday" to Calendar.FRIDAY, "saturday" to Calendar.SATURDAY
    )
    private val DAY_ABBR = mapOf(
        "sun" to Calendar.SUNDAY, "mon" to Calendar.MONDAY, "tue" to Calendar.TUESDAY,
        "tues" to Calendar.TUESDAY, "wed" to Calendar.WEDNESDAY, "thu" to Calendar.THURSDAY,
        "thur" to Calendar.THURSDAY, "thurs" to Calendar.THURSDAY, "fri" to Calendar.FRIDAY,
        "sat" to Calendar.SATURDAY
    )
    private val MONTHS = mapOf(
        "jan" to 0, "january" to 0, "feb" to 1, "february" to 1, "mar" to 2, "march" to 2,
        "apr" to 3, "april" to 3, "may" to 4, "jun" to 5, "june" to 5, "jul" to 6, "july" to 6,
        "aug" to 7, "august" to 7, "sep" to 8, "sept" to 8, "september" to 8, "oct" to 9,
        "october" to 9, "nov" to 10, "november" to 10, "dec" to 11, "december" to 11
    )
    private val MONTH_NAMES = listOf(
        "January", "February", "March", "April", "May", "June", "July", "August",
        "September", "October", "November", "December"
    )
    private val NUMBER_WORDS = mapOf(
        "a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
        "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10
    )

    private val monthAlt = MONTHS.keys.sortedByDescending { it.length }.joinToString("|")
    private const val MER = """(a\.?m\.?|p\.?m\.?)(?![a-z])"""

    private val triggerRegex = Regex(
        """\b(?:remind\s+me|remind\s+us|reminder|set\s+an?\s+alarm|don'?t\s+forget|do\s+not\s+forget|remember\s+to)\b""", ic
    )
    private val weeklyRegex = Regex(
        """\bevery\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday)s?\b""", ic
    )
    private val dailyRegex = Regex("""\b(?:every\s*day|everyday|daily)\b""", ic)
    private val relativeRegex = Regex(
        """\b(?:in|after)\s+(\d{1,3}|an?|one|two|three|four|five|six|seven|eight|nine|ten)\s*(minutes?|mins?|hours?|hrs?|days?)\b""", ic
    )
    private val halfHourRegex = Regex("""\b(?:in|after)\s+half\s+an?\s+hour\b""", ic)

    private val colonTime = Regex("""(?<![\d:.])(\d{1,2}):(\d{2})\s*(?:$MER)?""", ic)
    private val dotTime = Regex("""(?<![\d:.])(\d{1,2})\.(\d{2})\s*$MER""", ic)
    private val hourMer = Regex("""(?<![\d:.])(\d{1,2})\s*$MER""", ic)
    private val atHour = Regex(
        """(?:\bat|@)\s*(\d{1,2})\b(?![:.]\d)(?!\s*(?:a\.?m|p\.?m)\b)(?:\s*o'?clock)?""", ic
    )
    private val noonRegex = Regex("""\b(noon|midday|midnight)\b""", ic)
    private val periodRegex = Regex("""\b(morning|afternoon|evening|tonight|night)\b""", ic)
    private val atRestOk = Regex(
        """^(?:today|tomorrow|tonight|on\b|every\b|daily|and\b|sharp|please|morning|afternoon|evening|night|next\b|this\b|to\b|in\s+the\b)""", ic
    )

    private val dayAfterRegex = Regex("""\bday\s+after\s+tomorrow\b""", ic)
    private val tomorrowRegex = Regex("""\btomorrow\b""", ic)
    private val todayRegex = Regex("""\b(?:today|tonight)\b""", ic)
    private val weekdayRegex = Regex(
        """\b(?:(next|this|on|coming)\s+)?(sunday|monday|tuesday|wednesday|thursday|friday|saturday)\b""", ic
    )
    private val weekdayAbbrRegex = Regex(
        """\b(next|this|on)\s+(sun|mon|tues?|wed|thur?s?|fri|sat)\b""", ic
    )
    private val dayMonth1 = Regex(
        """\b(\d{1,2})(?:st|nd|rd|th)?\s+(?:of\s+)?($monthAlt)\b\.?(?:\s*,?\s*(\d{4})\b)?""", ic
    )
    private val dayMonth2 = Regex(
        """\b($monthAlt)\b\.?\s+(\d{1,2})(?:st|nd|rd|th)?\b(?![:.]\d)(?:\s*,?\s*(\d{4})\b)?""", ic
    )
    private val numericDate = Regex(
        """\b(\d{1,2})[/\-](\d{1,2})(?:[/\-](\d{2,4}))?\b(?!\s*(?:a\.?m|p\.?m)\b)""", ic
    )
    private val leadTrigger = Regex(
        """^\W*(?:please\s+)?(?:(?:set\s+)?(?:a\s+)?reminder(?:\s+(?:to|for|about|that))?|remind\s+(?:me|us)(?:\s+(?:to|about|that))?|don'?t\s+forget(?:\s+to)?|do\s+not\s+forget(?:\s+to)?|remember\s+to)\b""", ic
    )
    private val edgeWord = Regex(
        """^(?:at|on|in|by|for|every|next|this|to|and|the)\b[\s,.:;\-]*""", ic
    )
    private val edgeWordEnd = Regex(
        """[\s,.:;\-]*\b(?:at|on|in|by|for|every|next|this|to|and|the)$""", ic
    )

    private enum class ClockKind { COLON, DOT, HOUR_MER, AT_HOUR, NOON }

    private class Clock(
        val range: IntRange, val hour: Int, val minute: Int, val mer: Char?,
        val afterAt: Boolean, val kind: ClockKind
    )

    private sealed class DateSpec {
        data class Offset(val days: Int) : DateSpec()
        data class Weekday(val day: Int, val next: Boolean) : DateSpec()
        data class Exact(val year: Int?, val month: Int, val day: Int) : DateSpec()
    }

    /** Repeat rule written in the text ("every Monday", "daily"), without computing any date. */
    fun detectRepeat(text: String): RepeatKind = when {
        // Relative delays are one-shot in analyze(), even when a task mentions "daily".
        triggerRegex.containsMatchIn(text.replace('\u2019', '\'')) &&
            (relativeRegex.containsMatchIn(text) || halfHourRegex.containsMatchIn(text)) -> RepeatKind.NONE
        weeklyRegex.containsMatchIn(text) -> RepeatKind.WEEKLY
        dailyRegex.containsMatchIn(text) -> RepeatKind.DAILY
        else -> RepeatKind.NONE
    }

    /** Next occurrence strictly after [now], keeping the time of day of [from]. */
    fun nextRepeat(from: Long, repeat: RepeatKind, now: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        if (repeat == RepeatKind.NONE) return from
        if (from > now) return from
        val zoneId = zone.toZoneId()
        val start = java.time.Instant.ofEpochMilli(from).atZone(zoneId)
        val today = java.time.Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        val interval = if (repeat == RepeatKind.DAILY) 1L else 7L
        val days = today.toEpochDay() - start.toLocalDate().toEpochDay()
        val offset = days / interval * interval
        // Compute from the original wall time, even if an intervening DST gap skipped it.
        val candidate = start.plusDays(offset).toInstant().toEpochMilli()
        return if (candidate > now) candidate
        else start.plusDays(offset + interval).toInstant().toEpochMilli()
    }

    fun analyze(
        text: String,
        now: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault()
    ): ReminderParseResult {
        val src = text.replace('\u2019', '\'').trim()
        if (src.isEmpty()) return ReminderParseResult.NoReminder

        val spans = mutableListOf<IntRange>()
        val trigger = triggerRegex.find(src)
        val hasTrigger = trigger != null
        fun title() = buildTitle(src, spans)

        // ---- repeat rule ----
        var repeat = RepeatKind.NONE
        var repeatDay = -1
        val weekly = weeklyRegex.find(src)
        if (weekly != null) {
            repeat = RepeatKind.WEEKLY
            repeatDay = DAYS[weekly.groupValues[1].lowercase(Locale.ENGLISH)] ?: -1
            spans += weekly.range
        } else {
            val daily = dailyRegex.find(src)
            if (daily != null) {
                repeat = RepeatKind.DAILY
                spans += daily.range
            }
        }

        // ---- relative ("in 30 minutes"), only with an explicit trigger ----
        if (hasTrigger) {
            val rel = relativeRegex.find(src)
            val half = halfHourRegex.find(src)
            if (rel != null || half != null) {
                val minutes: Long
                if (rel != null) {
                    val raw = rel.groupValues[1].lowercase(Locale.ENGLISH)
                    val n = raw.toIntOrNull() ?: NUMBER_WORDS[raw] ?: 0
                    val unit = rel.groupValues[2].lowercase(Locale.ENGLISH)
                    minutes = when {
                        unit.startsWith("m") -> n.toLong()
                        unit.startsWith("h") -> n * 60L
                        else -> n * 1440L
                    }
                    spans += rel.range
                } else {
                    minutes = 30
                    spans += half!!.range
                }
                if (minutes <= 0) {
                    return ReminderParseResult.Rejected(title(), "The reminder delay must be longer than zero.")
                }
                if (minutes > 366L * 1440L) {
                    return ReminderParseResult.Rejected(title(), "That is more than a year away. Please use a date instead.")
                }
                return ReminderParseResult.Found(
                    ParsedReminder(title(), now + minutes * 60_000L, RepeatKind.NONE)
                )
            }
        }

        // ---- clock time ----
        val candidates = mutableListOf<Clock>()
        fun afterAt(start: Int): Boolean {
            val before = src.substring(0, start).trimEnd()
            return before.endsWith("@") ||
                Regex("""(?:^|[^a-z])(?:at|by)$""", ic).containsMatchIn(before)
        }
        for (m in colonTime.findAll(src)) {
            val mer = m.groups[3]?.value?.get(0)?.lowercaseChar()
            candidates += Clock(m.range, m.groupValues[1].toInt(), m.groupValues[2].toInt(), mer, afterAt(m.range.first), ClockKind.COLON)
        }
        for (m in dotTime.findAll(src)) {
            candidates += Clock(m.range, m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3][0].lowercaseChar(), afterAt(m.range.first), ClockKind.DOT)
        }
        for (m in hourMer.findAll(src)) {
            candidates += Clock(m.range, m.groupValues[1].toInt(), 0, m.groupValues[2][0].lowercaseChar(), afterAt(m.range.first), ClockKind.HOUR_MER)
        }
        for (m in atHour.findAll(src)) {
            val rest = src.substring(m.range.last + 1).trimStart()
            val okRest = rest.isEmpty() || rest[0] in ",.;!?)" || atRestOk.containsMatchIn(rest) ||
                m.value.contains("clock", ignoreCase = true)
            if (okRest) candidates += Clock(m.range, m.groupValues[1].toInt(), 0, null, true, ClockKind.AT_HOUR)
        }
        for (m in noonRegex.findAll(src)) {
            val h = if (m.value.equals("midnight", ignoreCase = true)) 0 else 12
            candidates += Clock(m.range, h, 0, null, afterAt(m.range.first), ClockKind.NOON)
        }
        val clock = candidates.minByOrNull { it.range.first }

        // ---- date ----
        var spec: DateSpec? = null
        fun takeDate(r: IntRange, s: DateSpec) {
            spans += r
            spec = s
        }
        val dayAfter = dayAfterRegex.find(src)
        val tomorrow = tomorrowRegex.find(src)
        val today = todayRegex.find(src)
        when {
            dayAfter != null -> takeDate(dayAfter.range, DateSpec.Offset(2))
            tomorrow != null -> takeDate(tomorrow.range, DateSpec.Offset(1))
            today != null -> takeDate(today.range, DateSpec.Offset(0))
        }
        if (spec == null) {
            val dm1 = dayMonth1.find(src)
            val dm2 = dayMonth2.find(src)
            val pick = listOfNotNull(dm1?.let { it to 1 }, dm2?.let { it to 2 }).minByOrNull { it.first.range.first }
            if (pick != null) {
                val (mm, form) = pick
                val day = (if (form == 1) mm.groupValues[1] else mm.groupValues[2]).toInt()
                val monName = (if (form == 1) mm.groupValues[2] else mm.groupValues[1]).lowercase(Locale.ENGLISH)
                val year = mm.groupValues[3].toIntOrNull()
                takeDate(mm.range, DateSpec.Exact(year, MONTHS.getValue(monName), day))
            }
        }
        if (spec == null) {
            val wd = weekdayRegex.find(src)
            val wa = weekdayAbbrRegex.find(src)
            if (wd != null && (wa == null || wd.range.first <= wa.range.first)) {
                val q = wd.groupValues[1].lowercase(Locale.ENGLISH)
                takeDate(wd.range, DateSpec.Weekday(DAYS.getValue(wd.groupValues[2].lowercase(Locale.ENGLISH)), q == "next"))
            } else if (wa != null) {
                val d = DAY_ABBR[wa.groupValues[2].lowercase(Locale.ENGLISH)]
                if (d != null) takeDate(wa.range, DateSpec.Weekday(d, wa.groupValues[1].equals("next", ignoreCase = true)))
            }
        }
        val hasDate = spec != null || repeat != RepeatKind.NONE

        // Ambiguous numeric dates such as 20/11 are never guessed.
        val numeric = numericDate.find(src)
        if (numeric != null && (hasTrigger || clock != null)) {
            spans += numeric.range
            return ReminderParseResult.Rejected(
                title(),
                "\"${numeric.value}\" could be day/month or month/day. Write the month as a word, for example 20 November."
            )
        }

        if (clock == null) {
            return if (hasTrigger) {
                ReminderParseResult.Rejected(
                    title(),
                    "I couldn't find a time for this reminder. Add one such as \"at 6 PM\", \"tomorrow at 10 AM\" or \"in 30 minutes\"."
                )
            } else ReminderParseResult.NoReminder
        }

        // ---- resolve the hour ----
        var h = clock.hour
        val m = clock.minute
        spans += clock.range
        if (m !in 0..59) {
            return ReminderParseResult.Rejected(title(), "\"${src.substring(clock.range)}\" is not a valid time.")
        }
        var needsMeridiem = false
        when (clock.mer) {
            'p' -> if (h in 1..12) { if (h < 12) h += 12 } else return invalidTime(src, clock, title())
            'a' -> if (h in 1..12) { if (h == 12) h = 0 } else return invalidTime(src, clock, title())
            else -> when {
                clock.kind == ClockKind.NOON -> Unit
                h !in 0..23 -> return invalidTime(src, clock, title())
                h in 1..12 -> {
                    val period = periodRegex.find(src)
                    if (period != null) {
                        val word = period.value.lowercase(Locale.ENGLISH)
                        if (word == "morning") { if (h == 12) h = 0 } else if (h < 12) h += 12
                        spans += period.range
                    } else needsMeridiem = true
                }
            }
        }
        if (needsMeridiem) {
            return if (hasTrigger || hasDate || (clock.afterAt && clock.kind != ClockKind.AT_HOUR)) {
                ReminderParseResult.Rejected(
                    title(),
                    "Is ${src.substring(clock.range).trim()} in the morning or evening? Add AM or PM, for example \"${h} PM\"."
                )
            } else ReminderParseResult.NoReminder
        }

        // Without an explicit trigger we need more than just a number.
        if (!hasTrigger && !(hasDate || clock.afterAt)) return ReminderParseResult.NoReminder

        // ---- build the date ----
        val base = Calendar.getInstance(zone)
        base.timeInMillis = now
        fun atTime(c: Calendar): Long {
            c.set(Calendar.HOUR_OF_DAY, h)
            c.set(Calendar.MINUTE, m)
            c.set(Calendar.SECOND, 0)
            c.set(Calendar.MILLISECOND, 0)
            return c.timeInMillis
        }
        val label = friendlyTime(h, m)
        val s = spec
        val target: Long = when {
            repeat == RepeatKind.DAILY -> {
                val c = base.clone() as Calendar
                var t = atTime(c)
                if (t <= now) { c.add(Calendar.DAY_OF_YEAR, 1); t = atTime(c) }
                t
            }
            repeat == RepeatKind.WEEKLY && repeatDay > 0 -> {
                val c = base.clone() as Calendar
                val d = (repeatDay - c.get(Calendar.DAY_OF_WEEK) + 7) % 7
                c.add(Calendar.DAY_OF_YEAR, d)
                var t = atTime(c)
                if (t <= now) { c.add(Calendar.DAY_OF_YEAR, 7); t = atTime(c) }
                t
            }
            s is DateSpec.Offset -> {
                val c = base.clone() as Calendar
                c.add(Calendar.DAY_OF_YEAR, s.days)
                val t = atTime(c)
                if (t <= now) {
                    return ReminderParseResult.Rejected(
                        title(),
                        "$label has already passed${if (s.days == 0) " today" else ""}. Add \"tomorrow\" or a date, or edit the time."
                    )
                }
                t
            }
            s is DateSpec.Weekday -> {
                val c = base.clone() as Calendar
                var d = (s.day - c.get(Calendar.DAY_OF_WEEK) + 7) % 7
                if (d == 0 && s.next) d = 7
                c.add(Calendar.DAY_OF_YEAR, d)
                var t = atTime(c)
                if (t <= now) { c.add(Calendar.DAY_OF_YEAR, 7); t = atTime(c) }
                t
            }
            s is DateSpec.Exact -> {
                val year = s.year ?: base.get(Calendar.YEAR)
                val c = Calendar.getInstance(zone)
                c.isLenient = false
                c.clear()
                c.set(year, s.month, s.day, h, m, 0)
                val t = try {
                    c.timeInMillis
                } catch (e: IllegalArgumentException) {
                    return ReminderParseResult.Rejected(title(), "${s.day} ${MONTH_NAMES[s.month]} is not a valid date.")
                }
                if (t <= now) {
                    val sameDay = Calendar.getInstance(zone).also { it.timeInMillis = now }.let {
                        it.get(Calendar.YEAR) == year && it.get(Calendar.MONTH) == s.month && it.get(Calendar.DAY_OF_MONTH) == s.day
                    }
                    return ReminderParseResult.Rejected(
                        title(),
                        when {
                            sameDay -> "$label on ${s.day} ${MONTH_NAMES[s.month]} has already passed."
                            s.year == null -> "${s.day} ${MONTH_NAMES[s.month]} has already passed this year. Add a year, for example ${s.day} ${MONTH_NAMES[s.month]} ${year + 1}."
                            else -> "${s.day} ${MONTH_NAMES[s.month]} $year is in the past."
                        }
                    )
                }
                t
            }
            else -> {
                val c = base.clone() as Calendar
                val t = atTime(c)
                if (t <= now) {
                    return ReminderParseResult.Rejected(
                        title(),
                        "$label today has already passed. Add \"tomorrow\" or a date, or edit the time."
                    )
                }
                t
            }
        }
        // Calendar normalizes a time inside a DST gap to a different wall time.
        val resolved = Calendar.getInstance(zone).apply { timeInMillis = target }
        if (resolved.get(Calendar.HOUR_OF_DAY) != h || resolved.get(Calendar.MINUTE) != m) {
            return ReminderParseResult.Rejected(title(), "$label doesn't exist on that date in this time zone. Pick another time.")
        }
        return ReminderParseResult.Found(ParsedReminder(title(), target, repeat))
    }

    private fun invalidTime(src: String, clock: Clock, title: String) =
        ReminderParseResult.Rejected(title, "\"${src.substring(clock.range).trim()}\" is not a valid time.")

    private fun friendlyTime(h: Int, m: Int): String {
        val h12 = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return String.format(Locale.ENGLISH, "%d:%02d %s", h12, m, if (h < 12) "AM" else "PM")
    }

    private fun buildTitle(src: String, spans: List<IntRange>): String {
        val sb = StringBuilder(src)
        // A weekday can match both "Monday" and "every Monday". Keep original offsets.
        for (range in spans) for (i in range) sb[i] = ' '
        var t = sb.toString().replace(Regex("""\s+"""), " ").trim()
        t = leadTrigger.replace(t, "").trim()
        var guard = 0
        while (guard < 6) {
            val before = t
            t = edgeWord.replace(t, "").trim()
            t = edgeWordEnd.replace(t, "").trim()
            if (t == before) break
            guard++
        }
        t = t.trim(' ', ',', '.', ':', ';', '-')
        if (t.isEmpty()) return "Reminder"
        if (t.length > 80) t = t.take(77).trimEnd() + "…"
        return t.replaceFirstChar { it.uppercaseChar() }
    }
}
