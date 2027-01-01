package com.prismplay

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.prismplay.player.PlayerUiState
import com.prismplay.player.SleepTimerControlSection
import com.prismplay.player.SleepTimerMode
import com.prismplay.ui.theme.ApexPlayerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SleepTimerControlUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `shared SleepTimerControlSection shows presets End of Track status and actions`() {
        var endOfTrackClicked = false
        var cancelClicked = false
        composeRule.setContent {
            ApexPlayerTheme {
                SleepTimerControlSection(
                    state = PlayerUiState(
                        uri = "file:///test.mp4",
                        sleepTimerMode = SleepTimerMode.END_OF_TRACK,
                        sleepTimerEndOfTrackUri = "file:///test.mp4"
                    ),
                    customHoursInput = "0",
                    customMinutesInput = "25",
                    onCustomHoursChange = {},
                    onCustomMinutesChange = {},
                    onStartCustomSleepTimer = { _, _ -> },
                    onSetSleepTimerEndOfTrack = { endOfTrackClicked = true },
                    onTogglePauseSleepTimer = {},
                    onResetSleepTimer = {},
                    onCancelSleepTimer = { cancelClicked = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sleep_timer_countdown_label", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("END OF TRACK • Waiting", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("sleep_timer_preset_15m", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("sleep_timer_preset_30m", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("sleep_timer_preset_60m", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("sleep_timer_preset_end_of_track", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("sleep_timer_cancel_button", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()

        assertTrue(endOfTrackClicked)
        assertTrue(cancelClicked)
    }
}
