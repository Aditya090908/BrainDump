package com.example.braindump.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ThoughtContextTest {

    private val zone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    private fun day(y: Int, mo: Int, d: Int): Long =
        Calendar.getInstance(zone).apply { clear(); set(y, mo - 1, d, 12, 0, 0) }.timeInMillis

    @Test fun buildNumbersThoughtsAndShowsDates() {
        val ctx = ThoughtContext.build(
            listOf(ThoughtItem(2, "Buy milk", day(2026, 11, 18)), ThoughtItem(1, "Call Rahul")),
            zone = zone
        )
        assertEquals("1. (18 Nov 2026) Buy milk\n2. Call Rahul", ctx.text)
        assertEquals(2, ctx.usedCount)
        assertEquals(2, ctx.totalCount)
        assertFalse(ctx.truncated)
        assertEquals(listOf(2, 1), ctx.usedIds)
    }

    @Test fun buildStopsAtTheBudgetAndSaysSo() {
        val thoughts = (1..20).map { ThoughtItem(it, "thought number $it with some extra words") }
        val ctx = ThoughtContext.build(thoughts, maxChars = 200)
        assertTrue(ctx.usedCount in 1..19)
        assertEquals(20, ctx.totalCount)
        assertTrue(ctx.truncated)
        assertTrue(ctx.text.length <= 200)
    }

    @Test fun buildClipsVeryLongThoughtsAndFlagsIt() {
        val ctx = ThoughtContext.build(listOf(ThoughtItem(1, "x".repeat(2000))))
        assertTrue(ctx.truncated)
        assertTrue(ctx.text.endsWith("…"))
    }

    @Test fun buildSkipsBlankThoughtsAndHandlesEmpty() {
        val ctx = ThoughtContext.build(listOf(ThoughtItem(1, "   "), ThoughtItem(2, "Real")))
        assertEquals(1, ctx.usedCount)
        assertEquals(1, ctx.totalCount)
        val empty = ThoughtContext.build(emptyList())
        assertEquals(0, empty.usedCount)
        assertEquals("", empty.text)
    }

    @Test fun selectFindsRelevantThoughtsOnly() {
        val thoughts = listOf(
            ThoughtItem(1, "Pricing page can wait until onboarding ships"),
            ThoughtItem(2, "Lunch with Priya at 2 PM"),
            ThoughtItem(3, "Two pricing plans: Free and Pro")
        )
        val hits = ThoughtContext.select("What did I decide about the pricing plans?", thoughts)
        assertEquals(listOf(3, 1), hits.map { it.id }) // 3 matches "pricing" and "plans"
    }

    @Test fun selectReturnsNothingWhenNothingMatches() {
        val thoughts = listOf(ThoughtItem(1, "Lunch with Priya"))
        assertTrue(ThoughtContext.select("What did I say about the visa?", thoughts).isEmpty())
        assertTrue(ThoughtContext.select("the and of", thoughts).isEmpty())
    }
}
