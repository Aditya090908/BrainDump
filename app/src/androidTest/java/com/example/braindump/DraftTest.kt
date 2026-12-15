package com.example.braindump

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.example.braindump.ai.AiRuntime
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class DraftTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    // Only the explicitly opted-in disposable fixture may receive a synthetic saved row.
    @Test fun confirmedSaveSurvivesActivityRecreationExactlyOnce() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("syntheticFixture") == "true")
        val db = DatabaseProvider.getDatabase(compose.activity)
        val note = "Rotation fixture ${UUID.randomUUID()}"
        compose.onNode(hasSetTextAction()).performTextInput(note)
        compose.onNodeWithText("Save thought").performScrollTo().performClick()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Capture a thought…").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText("Save thought").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Save thought").assertIsNotEnabled()
        assertEquals(1, runBlocking { db.dumpDao().getAllDumps().count { it.text == note } })
    }

    @Test fun missingModelStillAllowsReadOnlyReminderQuery() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("syntheticFixture") == "true")
        compose.onNodeWithText("Summarise").performScrollTo().performClick()
        compose.waitUntil(10_000) { (AiRuntime.state.value as? AiRuntime.ModelState.Failed)?.modelMissing == true }
        compose.onNode(hasSetTextAction()).performTextInput("Write a poem")
        compose.onNodeWithText("Send").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("List reminders")
        compose.onNodeWithText("Send").assertIsEnabled().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("No upcoming reminders.").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun dismissedReminderStaysOffUntilDraftChanges() {
        compose.onNode(hasSetTextAction()).performTextInput("Remind me tomorrow at 7 PM to study")
        compose.onNodeWithText("Save thought").assertIsEnabled()
        compose.onNodeWithText("Don’t remind").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Reminder removed. Undo").assertExists()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Reminder removed. Undo").assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement("Remind me tomorrow at 8 PM to read")
        compose.onNodeWithText("Reminder detected").assertExists()
        compose.onNodeWithText("Reminder removed. Undo").assertDoesNotExist()
    }
}
