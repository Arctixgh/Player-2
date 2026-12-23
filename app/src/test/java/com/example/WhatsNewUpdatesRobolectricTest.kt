package com.example

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.ApexPlayerTheme
import com.example.updater.AppUpdateUiState
import com.example.updater.RecentUpdatesCatalog
import com.example.updater.SettingsUpdateSectionCard
import com.example.updater.UpdateCheckStatus
import com.example.updater.WhatsNewCallbacks
import com.example.updater.WhatsNewRecentUpdatesCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class WhatsNewUpdatesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `whats new card lists recent updates, expands highlights, copies notes, and runs quick actions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        var openedOnline = 0
        var openedGuide = 0
        var openedGithub = 0
        var openedIptv = 0
        var openedOnlineStream = 0

        composeRule.setContent {
            ApexPlayerTheme {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    WhatsNewRecentUpdatesCard(
                        updateState = AppUpdateUiState(
                            installedVersionName = RecentUpdatesCatalog.currentRelease().version,
                            installedVersionCode = BuildConfig.VERSION_CODE,
                            status = UpdateCheckStatus.UpToDate()
                        ),
                        callbacks = WhatsNewCallbacks(
                            onOpenFeatureGuide = { openedGuide++ },
                            onOpenPlayerSettings = { openedOnline++ },
                            onOpenIptv = { openedIptv++ },
                            onOpenOnlineStream = { openedOnlineStream++ },
                            onOpenGitHubReleases = { openedGithub++ }
                        )
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_whats_new_card").assertIsDisplayed()
        composeRule.onNodeWithText("What's New").assertIsDisplayed()
        composeRule.onNodeWithTag("whats_new_action_3.62.0").performClick()
        composeRule.waitForIdle()
        assertEquals(1, openedOnlineStream)

        // Expand v3.56.0 entry, copy notes, and tap action
        composeRule.onNodeWithTag("whats_new_release_3.56.0").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("whats_new_copy_3.56.0").performScrollTo().performClick()
        composeRule.waitForIdle()

        val copiedText = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copiedText.contains("3.56.0"))
        assertTrue(copiedText.contains("Instant Lag-Free System PiP"))

        composeRule.onNodeWithTag("whats_new_action_3.56.0").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, openedOnline)

        composeRule.onNodeWithTag("whats_new_github_releases_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, openedGithub)
    }

    @Test
    fun `settings update card opens interactive whats new dialog on tap`() {
        var actionClicks = 0

        composeRule.setContent {
            ApexPlayerTheme {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    SettingsUpdateSectionCard(
                        updateState = AppUpdateUiState(
                            installedVersionName = RecentUpdatesCatalog.currentRelease().version,
                            installedVersionCode = BuildConfig.VERSION_CODE,
                            status = UpdateCheckStatus.UpToDate()
                        ),
                        onCheckForUpdates = {},
                        onUpdateNow = {},
                        onOpenReleaseDialog = {},
                        onOpenGitHubReleasePage = {},
                        whatsNewCallbacks = WhatsNewCallbacks(
                            onOpenFeatureGuide = { actionClicks++ },
                            onOpenPlayerSettings = { actionClicks++ },
                            onOpenOnlineStream = { actionClicks++ },
                            onOpenHudSettings = { actionClicks++ },
                            onOpenIptv = { actionClicks++ }
                        )
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_whats_new_trigger").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("whats_new_dialog", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("whats_new_dialog_action_button", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertEquals(1, actionClicks)
    }
}
