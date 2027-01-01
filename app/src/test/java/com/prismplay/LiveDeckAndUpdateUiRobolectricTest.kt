package com.prismplay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.ui.screens.HomeScreenHeader
import com.prismplay.ui.screens.IptvCommandDeckHeader
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.updater.AppUpdateUiState
import com.prismplay.updater.GitHubReleaseAsset
import com.prismplay.updater.GitHubReleaseInfo
import com.prismplay.updater.SettingsUpdateSectionCard
import com.prismplay.updater.UpdateCheckStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveDeckAndUpdateUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun samplePlaylists(): List<IptvPlaylistEntity> = listOf(
        IptvPlaylistEntity(
            id = 1L,
            name = "Global Sports & Movies Ultra HD 4K Master Playlist",
            sourceType = "REMOTE_URL",
            sourceUri = "https://example.com/playlist.m3u8",
            channelCount = 1284,
            lastRefreshedAt = 1_760_000_000_000L
        ),
        IptvPlaylistEntity(
            id = 2L,
            name = "Regional News Pack",
            sourceType = "REMOTE_URL",
            sourceUri = "https://example.com/news.m3u8",
            channelCount = 240,
            lastRefreshedAt = 1_760_000_000_000L
        )
    )

    private fun assertNodeWithinContainer(tag: String, containerLeft: Dp, containerRight: Dp, label: String) {
        val node = composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)
        node.assertIsDisplayed()
        val bounds = node.getUnclippedBoundsInRoot()
        assertTrue(
            "$label ($tag) left edge (${bounds.left}) overflows container left ($containerLeft)",
            bounds.left >= containerLeft - 1.dp
        )
        assertTrue(
            "$label ($tag) right edge (${bounds.right}) overflows container right ($containerRight)",
            bounds.right <= containerRight + 1.dp
        )
        assertTrue(
            "$label ($tag) must have positive width, got ${bounds.right - bounds.left}",
            (bounds.right - bounds.left) > 12.dp
        )
    }

    private fun verifyLiveDeckAtScreenWidth(screenLabel: String, horizontalInset: Dp, expectCompactMetricsGrid: Boolean) {
        val playlists = samplePlaylists()

        composeTestRule.setContent {
            ApexPlayerTheme {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalInset)
                ) {
                    IptvCommandDeckHeader(
                        playlists = playlists,
                        activePlaylist = playlists.first(),
                        totalChannelCount = 1284,
                        categoryCount = 42,
                        favoriteCount = 18,
                        epgProgramCount = 960,
                        favoritesOnly = false,
                        isBusy = false,
                        onOpenPlaylistSwitcher = {},
                        onRefresh = {},
                        onManagePlaylists = {},
                        onToggleFavoritesFilter = {},
                        onOpenCategoriesSheet = {},
                        onOpenGuideView = {},
                        onAddPlaylist = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val headerNode = composeTestRule.onNodeWithTag("iptv_live_deck_header", useUnmergedTree = true)
        headerNode.assertIsDisplayed()
        val headerBounds = headerNode.getUnclippedBoundsInRoot()

        // Verify LIVE DECK badge stays single-line and strictly inside container bounds
        val badgeNode = composeTestRule.onNodeWithTag("iptv_live_deck_badge", useUnmergedTree = true)
        badgeNode.assertIsDisplayed()
        val badgeBounds = badgeNode.getUnclippedBoundsInRoot()
        val badgeHeight = badgeBounds.bottom - badgeBounds.top
        assertTrue(
            "LIVE DECK badge wrapped vertically on $screenLabel (height=$badgeHeight)",
            badgeHeight <= 36.dp
        )
        assertTrue(
            "LIVE DECK badge overflows right bound on $screenLabel (${badgeBounds.right} > ${headerBounds.right})",
            badgeBounds.right <= headerBounds.right + 1.dp
        )
        assertTrue(
            "LIVE DECK badge overflows left bound on $screenLabel (${badgeBounds.left} < ${headerBounds.left})",
            badgeBounds.left >= headerBounds.left - 1.dp
        )

        // Verify action buttons and playlist selector fit cleanly inside header bounds without horizontal overflow
        assertNodeWithinContainer("iptv_header_refresh_btn", headerBounds.left, headerBounds.right, "Refresh on $screenLabel")
        assertNodeWithinContainer("iptv_manage_playlists_btn", headerBounds.left, headerBounds.right, "Sources on $screenLabel")
        assertNodeWithinContainer("iptv_add_playlist_button", headerBounds.left, headerBounds.right, "Add on $screenLabel")
        assertNodeWithinContainer("iptv_playlist_selector_pill", headerBounds.left, headerBounds.right, "Playlist selector on $screenLabel")

        // Verify touch targets meet 48dp minimum height
        val addBounds = composeTestRule.onNodeWithTag("iptv_add_playlist_button", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Add button touch height (${addBounds.bottom - addBounds.top}) must be >= 48dp on $screenLabel",
            (addBounds.bottom - addBounds.top) >= 47.dp
        )

        // Verify adaptive metrics container switches cleanly between 2x2 grid on phones and 4-column row on wide screens
        if (expectCompactMetricsGrid) {
            assertNodeWithinContainer("iptv_metrics_grid", headerBounds.left, headerBounds.right, "Metrics 2x2 grid on $screenLabel")
        } else {
            assertNodeWithinContainer("iptv_metrics_row", headerBounds.left, headerBounds.right, "Metrics 4-col row on $screenLabel")
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun `live deck header aligns cleanly on narrow 320dp phone screen`() {
        verifyLiveDeckAtScreenWidth(screenLabel = "320dp narrow phone", horizontalInset = 16.dp, expectCompactMetricsGrid = true)
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun `live deck header aligns cleanly on standard 360dp phone screen`() {
        verifyLiveDeckAtScreenWidth(screenLabel = "360dp phone", horizontalInset = 16.dp, expectCompactMetricsGrid = true)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    fun `live deck header aligns cleanly on large 412dp phone screen`() {
        verifyLiveDeckAtScreenWidth(screenLabel = "412dp large phone", horizontalInset = 16.dp, expectCompactMetricsGrid = true)
    }

    @Test
    @Config(qualifiers = "w600dp-h900dp-xxhdpi")
    fun `live deck header aligns cleanly on 600dp foldable screen`() {
        verifyLiveDeckAtScreenWidth(screenLabel = "600dp foldable", horizontalInset = 20.dp, expectCompactMetricsGrid = false)
    }

    @Test
    @Config(qualifiers = "w840dp-h1200dp-xxhdpi")
    fun `live deck header aligns cleanly on 840dp tablet screen`() {
        verifyLiveDeckAtScreenWidth(screenLabel = "840dp tablet", horizontalInset = 20.dp, expectCompactMetricsGrid = false)
    }

    private fun verifySettingsUpdateCard(screenLabel: String) {
        val sampleAsset = GitHubReleaseAsset(
            name = "PrismPlay-v3.17.0-universal.apk",
            downloadUrl = "https://github.com/Arctixgh/PrismPlay/releases/download/v3.17.0/PrismPlay-v3.17.0-universal.apk",
            contentType = "application/vnd.android.package-archive",
            sizeBytes = 28_500_000L
        )
        val sampleRelease = GitHubReleaseInfo(
            tagName = "v3.17.0",
            versionName = "3.17.0",
            title = "PrismPlay v3.17.0",
            changelog = "- Automatic update notifications\n- Responsive Live Deck header",
            publishedAtIso = "2026-12-10T12:00:00Z",
            formattedReleaseDate = "Dec 10, 2026",
            htmlUrl = "https://github.com/Arctixgh/PrismPlay/releases/tag/v3.17.0",
            isDraft = false,
            isPrerelease = false,
            assets = listOf(sampleAsset)
        )

        val notificationsEnabledState = mutableStateOf(true)
        var toggleEvents = 0
        var updateNowEvents = 0

        composeTestRule.setContent {
            ApexPlayerTheme {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                    SettingsUpdateSectionCard(
                        updateState = AppUpdateUiState(
                            installedVersionName = "3.16.0",
                            installedVersionCode = 39,
                            latestAvailableVersion = "3.17.0",
                            latestRelease = sampleRelease,
                            selectedApkAsset = sampleAsset,
                            status = UpdateCheckStatus.UpdateAvailable(sampleRelease, sampleAsset),
                            updateNotificationsEnabled = notificationsEnabledState.value,
                            lastNotifiedVersion = "3.17.0",
                            notificationFeedbackMessage = "Update notification sent for v3.17.0."
                        ),
                        onCheckForUpdates = {},
                        onUpdateNow = { updateNowEvents++ },
                        onOpenReleaseDialog = {},
                        onOpenGitHubReleasePage = {},
                        onToggleUpdateNotifications = { enabled ->
                            toggleEvents++
                            notificationsEnabledState.value = enabled
                        },
                        onNotifyLatestVersion = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val cardBounds = composeTestRule.onNodeWithTag("settings_updates_card", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        assertNodeWithinContainer("settings_update_notifications_switch", cardBounds.left, cardBounds.right, "Notifications toggle on $screenLabel")
        assertNodeWithinContainer("settings_update_notification_feedback", cardBounds.left, cardBounds.right, "Notification feedback on $screenLabel")

        composeTestRule.onNodeWithTag("settings_notify_latest_button", useUnmergedTree = true).performScrollTo()
        composeTestRule.waitForIdle()

        assertNodeWithinContainer("settings_check_updates_button", cardBounds.left, cardBounds.right, "Check updates button on $screenLabel")
        assertNodeWithinContainer("settings_update_now_button", cardBounds.left, cardBounds.right, "Update now button on $screenLabel")
        assertNodeWithinContainer("settings_notify_latest_button", cardBounds.left, cardBounds.right, "Notify latest button on $screenLabel")

        // Toggle switch disables update notifications
        composeTestRule.onNodeWithTag("settings_update_notifications_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, toggleEvents)
        assertEquals(false, notificationsEnabledState.value)

        // Tap Update Now triggers direct update callback
        composeTestRule.onNodeWithTag("settings_update_now_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, updateNowEvents)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun `settings update notifications card renders cleanly on compact 320dp phone screen`() {
        verifySettingsUpdateCard(screenLabel = "320dp compact phone")
    }

    @Test
    @Config(qualifiers = "w600dp-h900dp-xxhdpi")
    fun `settings update notifications card renders cleanly on 600dp tablet screen`() {
        verifySettingsUpdateCard(screenLabel = "600dp tablet")
    }

    private fun verifyHomeHeaderSettingsVisible(screenLabel: String, fontScaleOverride: Float = 1.0f) {
        var settingsClicks = 0
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = fontScaleOverride
                )
            ) {
                ApexPlayerTheme {
                    HomeScreenHeader(
                        isDarkTheme = true,
                        onOpenFile = {},
                        onToggleTheme = {},
                        onNavigateToSettings = { settingsClicks++ }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val headerBounds = composeTestRule.onNodeWithTag("home_header", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        assertNodeWithinContainer("home_open_file_button", headerBounds.left, headerBounds.right, "Open File on $screenLabel")
        assertNodeWithinContainer("home_theme_toggle", headerBounds.left, headerBounds.right, "Theme toggle on $screenLabel")
        assertNodeWithinContainer("home_settings_button", headerBounds.left, headerBounds.right, "Settings button on $screenLabel")

        val settingsBounds = composeTestRule.onNodeWithTag("home_settings_button", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Settings button width (${settingsBounds.right - settingsBounds.left}) must be >= 44dp on $screenLabel",
            (settingsBounds.right - settingsBounds.left) >= 43.dp
        )

        composeTestRule.onNodeWithTag("home_settings_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, settingsClicks)
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun `home settings button is fully visible and clickable on Samsung 360dp screen`() {
        verifyHomeHeaderSettingsVisible(screenLabel = "Samsung 360dp")
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun `home settings button is fully visible and clickable on Samsung 360dp with 1_35x large font scale`() {
        verifyHomeHeaderSettingsVisible(screenLabel = "Samsung 360dp 1.35x font", fontScaleOverride = 1.35f)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun `home settings button is fully visible and clickable on narrow 320dp zoomed Samsung screen`() {
        verifyHomeHeaderSettingsVisible(screenLabel = "Zoomed 320dp", fontScaleOverride = 1.2f)
    }

    @Test
    @Config(qualifiers = "w280dp-h640dp-xhdpi")
    fun `home settings button stacks cleanly and stays clickable on ultra-narrow 280dp split-screen`() {
        verifyHomeHeaderSettingsVisible(screenLabel = "Ultra-narrow 280dp", fontScaleOverride = 1.2f)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun `update notification dialog displays device ABI badge and full action buttons on 320dp phone`() {
        val asset = GitHubReleaseAsset(
            name = "PrismPlay-v3.41.2-armeabi-v7a-release-build-95.apk",
            downloadUrl = "https://github.com/Arctixgh/PrismPlay/releases/download/v3.41.2/PrismPlay-v3.41.2-armeabi-v7a-release-build-95.apk",
            contentType = "application/vnd.android.package-archive",
            sizeBytes = 6_180_000L
        )
        val release = GitHubReleaseInfo(
            tagName = "v3.41.2",
            versionName = "3.41.2",
            title = "PrismPlay v3.41.2 (Build #95)",
            changelog = "- Fixed release signing key consistency\n- Improved updater dialog layout",
            publishedAtIso = "2026-12-16T05:00:00Z",
            formattedReleaseDate = "Dec 16, 2026",
            htmlUrl = "https://github.com/Arctixgh/PrismPlay/releases/tag/v3.41.2",
            isDraft = false,
            isPrerelease = false,
            assets = listOf(asset)
        )

        composeTestRule.setContent {
            ApexPlayerTheme {
                com.prismplay.updater.AppUpdateNotificationDialog(
                    updateState = AppUpdateUiState(
                        installedVersionName = "3.41.1",
                        installedVersionCode = 94,
                        latestAvailableVersion = "3.41.2",
                        latestRelease = release,
                        selectedApkAsset = asset,
                        status = UpdateCheckStatus.UpdateAvailable(release, asset),
                        showUpdatePromptDialog = true
                    ),
                    onUpdateNow = {},
                    onLater = {},
                    onRetryDownload = {},
                    onCancelDownload = {},
                    onOpenInstallPermissionSettings = {},
                    onOpenGitHubRelease = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        val dialogBounds = composeTestRule.onNodeWithTag("app_update_notification_dialog", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        assertNodeWithinContainer("update_dialog_asset_abi", dialogBounds.left, dialogBounds.right, "Device ABI badge")
        assertNodeWithinContainer("update_dialog_later_button", dialogBounds.left, dialogBounds.right, "Later button")
        assertNodeWithinContainer("update_dialog_update_now_button", dialogBounds.left, dialogBounds.right, "Update Now button")
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-xhdpi")
    fun `update notification dialog keeps compact status card and Resume button visible on landscape phone`() {
        val asset = GitHubReleaseAsset(
            name = "PrismPlay-v3.49.0-arm64-v8a-release.apk",
            downloadUrl = "https://github.com/Arctixgh/PrismPlay/releases/download/v3.49.0/PrismPlay-v3.49.0-arm64-v8a-release.apk",
            contentType = "application/vnd.android.package-archive",
            sizeBytes = 12_000_000L,
            sha256Digest = "a".repeat(64)
        )
        val release = GitHubReleaseInfo(
            tagName = "v3.49.0",
            versionName = "3.49.0",
            title = "PrismPlay v3.49.0",
            changelog = "- Resumable downloads\n- Automatic retry\n- Storage checks\n- SHA-256 verification",
            publishedAtIso = "2026-12-22T10:00:00Z",
            formattedReleaseDate = "Dec 22, 2026",
            htmlUrl = "https://github.com/Arctixgh/PrismPlay/releases/tag/v3.49.0",
            isDraft = false,
            isPrerelease = false,
            assets = listOf(asset)
        )

        composeTestRule.setContent {
            ApexPlayerTheme {
                com.prismplay.updater.AppUpdateNotificationDialog(
                    updateState = AppUpdateUiState(
                        installedVersionName = "3.40.0",
                        installedVersionCode = 90,
                        latestAvailableVersion = "3.49.0",
                        latestRelease = release,
                        selectedApkAsset = asset,
                        status = UpdateCheckStatus.DownloadOrVerifyFailed(
                            release = release,
                            apkAsset = asset,
                            errorMessage = "Connection dropped during download. Tap Resume to finish.",
                            errorKind = com.prismplay.updater.UpdateErrorKind.NETWORK,
                            resumableBytes = 4_500_000L,
                            retryAttemptsExhausted = 2,
                            canResume = true
                        ),
                        showUpdatePromptDialog = true
                    ),
                    onUpdateNow = {},
                    onLater = {},
                    onRetryDownload = {},
                    onCancelDownload = {},
                    onOpenInstallPermissionSettings = {},
                    onOpenGitHubRelease = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        val dialogBounds = composeTestRule.onNodeWithTag("app_update_notification_dialog", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        assertNodeWithinContainer("update_dialog_later_button", dialogBounds.left, dialogBounds.right, "Later button")
        assertNodeWithinContainer("update_dialog_retry_button", dialogBounds.left, dialogBounds.right, "Resume button")
        composeTestRule.onNodeWithTag("update_dialog_error_banner", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("update_dialog_error_message", useUnmergedTree = true).assertIsDisplayed()
    }
}
