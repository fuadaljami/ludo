package ludo.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ludo.app.MainNavigation
import ludo.app.ui.theme.LudoTheme
import org.junit.Rule
import org.junit.Test

class LudoScreensTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun homeToSetupToGame_flowRendersCleanly() {
        composeTestRule.setContent {
            LudoTheme {
                MainNavigation()
            }
        }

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
        composeTestRule.onNodeWithText("Pause").assertIsDisplayed()
        composeTestRule.onNodeWithText("Roll").assertIsDisplayed()

        // Pause dialog opens and resumes cleanly
        composeTestRule.onNodeWithText("Pause").performClick()
        composeTestRule.onNodeWithText("Match Paused").assertIsDisplayed()
        composeTestRule.onNodeWithText("Auto-play single legal move").assertIsDisplayed()
        composeTestRule.onNodeWithText("Resume").performClick()
        composeTestRule.onNodeWithText("Match Paused").assertDoesNotExist()
    }
}
