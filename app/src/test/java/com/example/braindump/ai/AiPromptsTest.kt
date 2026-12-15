package com.example.braindump.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AiPromptsTest {

    private val zone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    private val ctx = ContextBundle("1. Buy milk\n2. Submit report on 20 November", 2, 2, false, listOf(2, 1))

    @Test fun everyThoughtPromptEmbedsTheActualThoughts() {
        listOf(
            AiPrompts.savedSummary(ctx).prompt,
            AiPrompts.extractTasks(ctx),
            AiPrompts.deadlines(ctx, 0L, zone),
            AiPrompts.categorise(ctx),
            AiPrompts.answerFromThoughts("What do I need to buy?", ctx)
        ).forEach { assertTrue(it, it.contains("2. Submit report on 20 November")) }
    }

    @Test fun promptsConstrainTheModelToTheProvidedThoughts() {
        assertTrue(AiPrompts.savedSummary(ctx).prompt.contains("Use only these thoughts"))
        assertTrue(AiPrompts.extractTasks(ctx).contains("No tasks found."))
        assertTrue(AiPrompts.answerFromThoughts("q", ctx).contains("could not find it in the saved thoughts"))
    }

    @Test fun singleSavedExcerptCannotInventAnUpgradePlan() {
        val summary = AiPrompts.savedSummary(ThoughtContext.build(listOf(ThoughtItem(1, "AtlasUpgradeFixture"))))
        assertFalse(summary.needsSelection)
        assertEquals("• AtlasUpgradeFixture", summary.render("Need an upgrade plan."))
    }

    @Test fun summaryOnlyDisplaysValidSourceLines() {
        val summary = AiPrompts.savedSummary(ctx)
        assertTrue(summary.needsSelection)
        assertEquals("• Submit report on 20 November", summary.render("99, 2, 2"))
        assertEquals("• Buy milk", summary.render("Invented 2 tasks"))
    }

    @Test fun citationsFollowSelectedSentencesEvenWithDuplicates() {
        val summary = AiPrompts.savedSummary(ThoughtContext.build(listOf(
            ThoughtItem(42, "Plan. Review draft."),
            ThoughtItem(41, "Plan. Ship Friday."),
            ThoughtItem(40, "Unrelated.")
        )))
        assertEquals(listOf(41), summary.sourcesFor("3").map { it.id })
        assertEquals(listOf(42), summary.sourcesFor("1, 2").map { it.id })
        assertEquals(listOf(42), summary.sourcesFor("invented").map { it.id })
        assertEquals("• Ship Friday.", summary.render("3"))
    }

    @Test fun deadlinesPromptGivesTodaysDate() {
        val now = Calendar.getInstance(zone).apply { clear(); set(2026, 10, 18, 14, 0, 0) }.timeInMillis
        assertTrue(AiPrompts.deadlines(ctx, now, zone).contains("Today is Wednesday, 18 November 2026."))
    }

    @Test fun summariseOneUsesOnlyThatThought() {
        val p = AiPrompts.summariseOne("  Call the bank about the card  ")
        assertTrue(p.contains("Call the bank about the card"))
        assertFalse(p.contains("Thoughts:"))
    }

    @Test fun generalPromptDoesNotPretendToSeeSavedThoughts() {
        val p = AiPrompts.general("What is Kotlin?", emptyList())
        assertTrue(p.contains("You cannot see the user's saved thoughts"))
        assertTrue(p.endsWith("Assistant:"))
        assertFalse(p.contains("Conversation so far"))
    }

    @Test fun generalPromptKeepsRecentHistoryWithinBudget() {
        val history = (1..30).map { ChatTurn(it % 2 == 1, "message $it " + "y".repeat(200)) }
        val p = AiPrompts.general("next?", history, maxHistoryChars = 700)
        assertTrue(p.contains("Conversation so far"))
        assertTrue(p.contains("message 30"))
        assertFalse(p.contains("message 1 "))
        assertTrue(p.contains("User: next?"))
    }

    @Test fun intentClassifier() {
        fun c(t: String) = AssistantIntentClassifier.classify(t)
        assertEquals(AssistantIntent.SUMMARISE, c("Summarise my thoughts"))
        assertEquals(AssistantIntent.SUMMARISE, c("summarize"))
        assertEquals(AssistantIntent.TASKS, c("Extract tasks from my thoughts"))
        assertEquals(AssistantIntent.TASKS, c("what tasks do I have?"))
        assertEquals(AssistantIntent.DEADLINES, c("Find deadlines and dates"))
        assertEquals(AssistantIntent.CATEGORISE, c("Organise my thoughts into categories"))
        assertEquals(AssistantIntent.ABOUT_THOUGHTS, c("What did I write about pricing?"))
        assertEquals(AssistantIntent.GENERAL, c("Explain how photosynthesis works"))
        assertEquals(
            AssistantIntent.GENERAL,
            c("Summarise this article for me: " + "long pasted text ".repeat(5))
        )
    }
}
