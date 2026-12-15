package com.example.braindump.ai

import com.example.braindump.Reminder
import com.example.braindump.ReminderParser
import com.example.braindump.matchesRequest
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAssistantTest {
    private fun route(text: String) = AssistantIntentClassifier.classify(text)

    @Test fun personalQuestionFindsAppAndExcludesApples() {
        val question = "What ideas did I save about my app?"
        assertEquals(AssistantIntent.ABOUT_THOUGHTS, route(question))
        val items = listOf(ThoughtItem(1, "Buy apples"), ThoughtItem(2, "Application layout"))
        assertEquals(listOf(2), ThoughtContext.select(question, items).map { it.id })
    }

    @Test fun topicsAndConfusablePrefixes() {
        val items = listOf(ThoughtItem(1, "AI feature"), ThoughtItem(2, "प्रोजेक्ट UI"),
            ThoughtItem(3, "Atlas costs"))
        assertEquals(2, ThoughtContext.select("प्रोजेक्ट", items).single().id)
        assertEquals(1, ThoughtContext.select("AI", items).single().id)
        assertTrue(ThoughtContext.select("Atlantis", items).isEmpty())
    }

    @Test fun lateRelevanceSurvivesPageBoundaryAndClipping() {
        val newer = (1..64).map { ThoughtItem(it, "Atlas idea") }
        val old = ThoughtItem(99, "x ".repeat(800) + "Atlas prototype")
        val query = "Atlas prototype"
        val hits = ThoughtContext.select(query, ThoughtContext.select(query, newer) + old)
        assertEquals(10, hits.size)
        assertEquals(99, hits.first().id)
        val ctx = ThoughtContext.build(hits.map { ThoughtContext.excerpt(it, query) })
        assertTrue(ctx.sources().first().text.contains("Atlas prototype"))
        assertEquals(ctx.usedIds, ctx.sources().map { it.id })
    }

    @Test fun sourcesNeverIncludeExcludedOrClippedText() {
        val ctx = ThoughtContext.build(listOf(ThoughtItem(1, "abc def"), ThoughtItem(2, "ghi")),
            maxChars = 8, perThoughtMax = 3)
        assertEquals(listOf(ThoughtItem(1, "abc…")), ctx.sources())
        assertTrue(ThoughtContext.build(emptyList()).sources().isEmpty())
    }

    @Test fun inlineWritingStaysOutOfMemoryAndScheduling() {
        listOf("Summarize: buy milk", "Rewrite: remind me tomorrow at 7 PM to study",
            "Fix grammar: we was here", "Extract tasks: call Ron", "Create a title: my notes",
            "Convert to bullet points: my thoughts", "Extract important information: notes"
        ).forEach { assertEquals(it, AssistantIntent.GENERAL, route(it)) }
    }

    @Test fun inlineEditingPreservesTenseAndSeparatesContent() {
        val text = "Rewrite this correctly. She are my friend."
        assertTrue(AssistantIntentClassifier.inlineWriting(text))
        val prompt = AiPrompts.writing(text)
        assertTrue("tense" in prompt)
        assertTrue("Text:\nShe are my friend." in prompt)
        assertFalse(AssistantIntentClassifier.inlineWriting("Summarize my notes."))
    }

    @Test fun inlineSummaryCannotChangePeopleOrDates() {
        val summary = AiPrompts.inlineSummary("Summarize this text. Maya found an error on Monday. The team fixed it on Tuesday. Launch is planned for Friday.")!!
        assertEquals("The team fixed it on Tuesday. Launch is planned for Friday.", summary.render("3, 2, 3, 99"))
        assertEquals("Launch is planned for Friday.", summary.render("Maya fixed it on Monday."))
        assertEquals(null, AiPrompts.inlineSummary("Rewrite this: A brief summary."))
    }

    @Test fun inlineTitleRequestsOnlyAHeadline() {
        assertTrue("headline" in AiPrompts.writing("Generate a title. A small team builds software."))
    }

    @Test fun clockSeparatorIsNotAnInlineEdit() {
        assertEquals(AssistantIntent.REMIND, route("Create a reminder tomorrow at 7:30 PM to study"))
        assertEquals(AssistantIntent.PLAN, route("Suggest a plan based on my saved notes"))
    }

    @Test fun followUpsAndBoundedHistory() {
        assertTrue(AssistantIntentClassifier.isFollowUp("Turn those into tasks"))
        assertFalse(AssistantIntentClassifier.isFollowUp("Rewrite this: I saved money."))
        val prompt = AiPrompts.general("Next?", listOf(ChatTurn(true, "A".repeat(500)), ChatTurn(false, "reply")))
        assertTrue("reply" in prompt)
        assertFalse("A".repeat(301) in prompt)
    }

    @Test fun actionAndReadOnlyReminderQueriesAreDistinct() {
        val input = "Remind me tomorrow at 7 PM to study."
        assertEquals(AssistantIntent.REMIND, route(input))
        assertTrue(ReminderParser.parse(input)!!.title.contains("study", ignoreCase = true))
        assertEquals(AssistantIntent.UPCOMING, route("Summarize my upcoming reminders"))
        assertEquals(AssistantIntent.GENERAL, route("How do I set a reminder?"))
        assertEquals(null, ReminderParser.parse("Remind me to study"))
    }

    @Test fun repeatsAfterDelayAndCaseChangesAreBlocked() {
        val saved = Reminder(1, 0, "Test Atlas", "Remind me in 1 minute to test Atlas", 125000)
        assertTrue(saved.matchesRequest(saved.copy(title = "test atlas.", reminderTime = 186000), 120000))
        assertTrue(saved.matchesRequest(saved.copy(originalText = "different words", reminderTime = 126000), 120000))
        assertFalse(saved.matchesRequest(saved.copy(originalText = "tomorrow", reminderTime = 212000), 120000))
        assertFalse(saved.copy(completed = true).matchesRequest(saved, 120000))
    }

    @Test fun expiredRequestDoesNotBlockAnotherRelativeReminder() {
        val old = Reminder(1, 0, "Tea", "Remind me in 1 minute to make tea", 125000)
        val fresh = old.copy(id = 0, reminderTime = 185000)
        assertFalse(old.matchesRequest(fresh, 125000))
        assertFalse(old.matchesRequest(fresh, 126000))
    }

    @Test fun overdueRecurringRowStillBlocksADuplicateUntilRearmed() {
        val original = Reminder(1, 0, "Call", "Remind me daily at 7 PM to call", 125000)
        assertTrue(original.matchesRequest(original.copy(id = 0, reminderTime = 86525000), 126000))
        assertFalse(original.copy(completed = true).matchesRequest(original, 126000))
    }

    @Test fun onlyDeterministicReminderCommandsWorkWithoutGemma() {
        val missing = AiRuntime.ModelState.Failed("Missing", true)
        assertTrue(missing.accepts("Remind me tomorrow at 7 PM to study"))
        assertTrue(missing.accepts("Summarize my upcoming reminders"))
        assertFalse(missing.accepts("What are my thoughts about school?"))
        assertFalse(missing.accepts("How do I set a reminder?"))
        assertFalse(AiRuntime.ModelState.Loading.accepts("List my upcoming reminders"))
        assertTrue(AiRuntime.ModelState.Ready.accepts("Write a poem"))
    }

    @Test fun digestDetectsSameSizeCorruption() = runBlocking {
        val fixture = File.createTempFile("digest", ".bin")
        try {
            val expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
            fixture.writeText("abc")
            assertTrue(matchesDigest(fixture, expected))
            fixture.writeText("abd")
            assertFalse(matchesDigest(fixture, expected))
        } finally {
            fixture.delete()
        }
    }

    @Test fun preflightRejectsMissingAndIncompleteModel() = runBlocking {
        val f = File.createTempFile("model", ".litertlm")
        try {
            assertFalse(validModel(f))
            f.writeText("LITERTLM")
            assertFalse(validModel(f))
        } finally {
            f.delete()
        }
        assertFalse(validModel(f))
    }

    @Test fun activityLabelsUseProductIdentity() {
        assertEquals("BrainDump AI is thinking...", AiRuntime.Phase.Thinking.label)
        assertEquals("Searching your memories...", AiRuntime.Phase.Searching.label)
        assertEquals("Creating your reminder...", AiRuntime.Phase.Scheduling.label)
    }
}
