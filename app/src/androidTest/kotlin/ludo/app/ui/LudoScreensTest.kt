package ludo.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ludo.app.MainActivity
import org.junit.Rule
import org.junit.Test

class LudoScreensTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeToSetupToGame_flowRendersCleanly() {
        // Home screen
        composeTestRule.onNodeWithText("Pass and Play").assertIsDisplayed()
        composeTestRule.onNodeWithText("Play vs Bots").assertIsDisplayed()
        composeTestRule.onNodeWithText("Resume Match").assertIsDisplayed()
        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()

        // Navigate to Pass and Play Setup
        composeTestRule.onNodeWithText("Pass and Play").performClick()
        composeTestRule.onNodeWithText("Pass and Play Setup").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 Players").performClick()
        composeTestRule.onNodeWithText("Start Match").performClick()

        // Game screen active with Roll + Pause controls
        composeTestRule.onNodeWithContentDescription("Pause").assertIsDisplayed()
        composeTestRule.onNodeWithText("Roll").assertIsDisplayed()

        // Pause dialog opens and resumes cleanly
        composeTestRule.onNodeWithContentDescription("Pause").performClick()
        composeTestRule.onNodeWithText("Match Paused").assertIsDisplayed()
        composeTestRule.onNodeWithText("Auto-play single legal move").assertIsDisplayed()
        composeTestRule.onNodeWithText("Resume").performClick()
        composeTestRule.onNodeWithText("Match Paused").assertDoesNotExist()
    }

    @Test
    fun homeToVsBotsSetupToGame_flowRendersCleanly() {
        composeTestRule.onNodeWithText("Play vs Bots").performClick()
        composeTestRule.onNodeWithText("Play vs Bots Setup").assertIsDisplayed()
        composeTestRule.onNodeWithText("3 Players").performClick()
        composeTestRule.onNodeWithText("Bot 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bot 2").assertIsDisplayed()
        composeTestRule.onNodeWithText("Start Match").performClick()

        composeTestRule.onNodeWithContentDescription("Pause").assertIsDisplayed()
        composeTestRule.onNodeWithText("Roll").assertIsDisplayed()
    }
}
