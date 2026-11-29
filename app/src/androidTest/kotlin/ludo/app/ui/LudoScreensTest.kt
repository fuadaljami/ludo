package ludo.app.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import ludo.app.MainActivity
import org.junit.Rule
import org.junit.Test

class LudoScreensTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeToSetupToGame_flowRendersCleanly_withSingleMuteAndBackDismissPause() {
        // Home screen sharp copy
        composeTestRule.onNodeWithText("Roll. Race. Rule the Board.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pass and Play").assertIsDisplayed()
        composeTestRule.onNodeWithText("Up to 4 players").assertIsDisplayed()
        composeTestRule.onNodeWithText("Play vs AI").assertIsDisplayed()
        composeTestRule.onNodeWithText("Easy • Medium • Hard").assertIsDisplayed()
        composeTestRule.onNodeWithText("Resume Match").assertIsDisplayed()
        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
        composeTestRule.onNodeWithText("Themes, avatars, sound & speed").assertIsDisplayed()

        // Navigate to Pass and Play Setup (court-color default names)
        composeTestRule.onNodeWithText("Pass and Play").performClick()
        composeTestRule.onNodeWithText("Pass and Play Setup").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 Players").performClick()
        composeTestRule.onNodeWithText("Red").assertIsDisplayed()
        composeTestRule.onNodeWithText("Green").assertIsDisplayed()
        composeTestRule.onNodeWithText("Start Match").performClick()

        // Game screen active with Roll + Pause + single Mute/Unmute toggle
        composeTestRule.onNodeWithContentDescription("Pause").assertIsDisplayed()
        composeTestRule.onNodeWithText("Roll").assertIsDisplayed()
        composeTestRule.onAllNodes(
            hasContentDescription("Mute sound").or(hasContentDescription("Unmute sound")),
        ).assertCountEquals(1)

        // Pause dialog opens with short Restart/Home labels, dismisses on Back press, and resumes cleanly
        composeTestRule.onNodeWithContentDescription("Pause").performClick()
        composeTestRule.onNodeWithText("Match Paused").assertIsDisplayed()
        composeTestRule.onNodeWithText("Restart").assertIsDisplayed()
        composeTestRule.onNodeWithText("Home").assertIsDisplayed()
        composeTestRule.onNodeWithText("Auto-play single legal move").assertIsDisplayed()
        Espresso.pressBack()
        composeTestRule.onNodeWithText("Match Paused").assertDoesNotExist()

        // Re-open Pause and dismiss via Resume button
        composeTestRule.onNodeWithContentDescription("Pause").performClick()
        composeTestRule.onNodeWithText("Match Paused").assertIsDisplayed()
        composeTestRule.onNodeWithText("Resume").performClick()
        composeTestRule.onNodeWithText("Match Paused").assertDoesNotExist()

        // Rolling the die keeps the Roll/board interaction responsive
        composeTestRule.onNodeWithText("Roll").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Pause").assertIsDisplayed()
    }

    @Test
    fun homeToVsAiSetupToGame_andSettingsAvatarStyle_flowRendersCleanly() {
        composeTestRule.onNodeWithText("Settings").performClick()
        composeTestRule.onNodeWithText("Avatar Style").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cute Mascots").assertIsDisplayed()
        composeTestRule.onNodeWithText("Human Portraits").performClick()
        composeTestRule.onNodeWithContentDescription("Back").performClick()

        composeTestRule.onNodeWithText("Play vs AI").performClick()
        composeTestRule.onNodeWithText("Play vs AI Setup").assertIsDisplayed()
        composeTestRule.onNodeWithText("3 Players").performClick()
        composeTestRule.onNodeWithText("You (Human)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Green").assertIsDisplayed()
        composeTestRule.onNodeWithText("Gold").assertIsDisplayed()
        composeTestRule.onNodeWithText("Start Match").performClick()

        composeTestRule.onNodeWithContentDescription("Pause").assertIsDisplayed()
        composeTestRule.onNodeWithText("Roll").assertIsDisplayed()
        composeTestRule.onAllNodes(
            hasContentDescription("Mute sound").or(hasContentDescription("Unmute sound")),
        ).assertCountEquals(1)
    }
}
