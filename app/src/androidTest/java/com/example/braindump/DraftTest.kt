package com.example.braindump

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test

class DraftTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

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
