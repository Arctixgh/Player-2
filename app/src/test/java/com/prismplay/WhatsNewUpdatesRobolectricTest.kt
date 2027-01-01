package com.prismplay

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
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.updater.AppUpdateConfig
import com.prismplay.updater.AppUpdateUiState
import com.prismplay.updater.RecentUpdatesCatalog
import com.prismplay.updater.SettingsUpdateSectionCard
import com.prismplay.updater.UpdateCheckStatus
import com.prismplay.updater.WhatsNewCallbacks
import com.prismplay.updater.WhatsNewRecentUpdatesCard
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
        composeRule.onNodeWithTag("whats_new_action_3.77.0").performClick()
        composeRule.waitForIdle()
        assertEquals(1, openedOnline)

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
        assertEquals(2, openedOnline)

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

    @Test
    fun `dynamic catalog fetches releases newer than 3_77_0, caches with etag, paginates, and handles failures gracefully`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("whats_new_dynamic_test_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        var clockNow = 1_700_000_000_000L
        val requestedUrls = mutableListOf<String>()
        val sentEtags = mutableListOf<String?>()

        fun releaseJson(tag: String, title: String, body: String, date: String = "2026-12-28T00:00:00Z", draft: Boolean = false, prerelease: Boolean = false): String {
            return """
                {
                  "tag_name": "$tag",
                  "name": "$title",
                  "body": ${org.json.JSONObject.quote(body)},
                  "published_at": "$date",
                  "html_url": "https://github.com/Arctixgh/PrismPlay/releases/tag/$tag",
                  "draft": $draft,
                  "prerelease": $prerelease,
                  "assets": []
                }
            """.trimIndent()
        }

        val page1Items = buildList {
            add(releaseJson("v4.5.0", "PrismPlay v4.5.0 — Dynamic Live Hub", "- **Added** dynamic GitHub Releases What's New feed\n- Fixed audio-only gesture spacing"))
            add(releaseJson("v4.4.0", "v4.4.0 - Notification Media Artwork", "- Replaced static app logo in notifications with bespoke cover art"))
            add(releaseJson("v4.4.1-rc.1", "v4.4.1-rc.1 Pre-release", "- Should be filtered out", prerelease = true))
            for (minor in 87 downTo 82) {
                add(releaseJson("v3.$minor.0", "PrismPlay v3.$minor.0", "- Stream & playback improvements for 3.$minor.0"))
            }
        }
        assertEquals(AppUpdateConfig.WHATS_NEW_PAGE_SIZE - 1, page1Items.size)
        // Include a draft item so raw array length == WHATS_NEW_PAGE_SIZE (10) triggers hasMorePages = true
        val page1FullJson = (page1Items + releaseJson("v3.80.0-draft", "Draft", "- Hidden draft", draft = true))
            .joinToString(prefix = "[", postfix = "]", separator = ",")

        val page2Json = listOf(
            releaseJson("v3.79.0", "PrismPlay v3.79.0", "- Improved IPTV channel caching"),
            releaseJson("v3.78.0", "PrismPlay v3.78.0", "- Enhanced HLS adaptive buffering")
        ).joinToString(prefix = "[", postfix = "]", separator = ",")

        var mode = "FAIL_OFFLINE"
        val transport = object : com.prismplay.updater.GitHubUpdateTransport {
            override suspend fun fetchLatestReleaseJson(apiUrl: String, etag: String?): com.prismplay.updater.UpdateHttpResponse {
                requestedUrls.add(apiUrl)
                sentEtags.add(etag)
                return when (mode) {
                    "FAIL_OFFLINE" -> com.prismplay.updater.UpdateHttpResponse.NetworkError("No internet connection")
                    "NOT_MODIFIED" -> com.prismplay.updater.UpdateHttpResponse.NotModified
                    "PUBLISHED_NEW_RELEASE" -> {
                        val updatedJson = listOf(
                            releaseJson("v4.6.0", "PrismPlay v4.6.0 — Instant Live Releases", "- Automatically published on GitHub\n- Zero manual catalog edits"),
                            releaseJson("v4.5.0", "PrismPlay v4.5.0 — Dynamic Live Hub", "- Added dynamic GitHub Releases What's New feed")
                        ).joinToString(prefix = "[", postfix = "]", separator = ",")
                        com.prismplay.updater.UpdateHttpResponse.Success(updatedJson, etag = "\"etag-v460\"")
                    }
                    else -> {
                        if (apiUrl.contains("page=2")) {
                            com.prismplay.updater.UpdateHttpResponse.Success(page2Json, etag = "\"etag-p2\"")
                        } else {
                            com.prismplay.updater.UpdateHttpResponse.Success(page1FullJson, etag = "\"etag-p1\"")
                        }
                    }
                }
            }

            override suspend fun openApkDownloadStream(downloadUrl: String) =
                com.prismplay.updater.ApkStreamResponse.Failure("Unused in test")
        }

        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
        val manager = com.prismplay.updater.AppUpdateManager(
            context = context,
            scope = scope,
            transport = transport,
            prefs = prefs,
            installedVersionName = "4.4.0",
            installedVersionCode = 150,
            ioDispatcher = kotlinx.coroutines.Dispatchers.Main.immediate,
            clockMs = { clockNow }
        )

        try {
            // 1. Offline on initial launch -> graceful fallback + error message
            manager.refreshWhatsNewCatalog(force = true)
            val offlineState = manager.uiState.value.whatsNewState
            assertEquals(com.prismplay.updater.WhatsNewCatalogSource.LOCAL_FALLBACK, offlineState.source)
            assertTrue(offlineState.releases.isEmpty())
            assertTrue(offlineState.errorMessage?.contains("Offline") == true)
            val fallbackResolved = RecentUpdatesCatalog.resolveReleases(manager.uiState.value)
            assertEquals("3.77.0", fallbackResolved.first().version)

            // 2. Recover online -> page 1 loads releases > 3.77.0 up to installedVersionName (4.4.0) and excludes uninstalled v4.5.0 & draft/prerelease
            mode = "ONLINE"
            manager.refreshWhatsNewCatalog(force = true)
            val liveState = manager.uiState.value.whatsNewState
            assertEquals(com.prismplay.updater.WhatsNewCatalogSource.GITHUB_LIVE, liveState.source)
            assertEquals("4.4.0", liveState.releases.first().version)
            assertTrue(liveState.releases.none { it.version == "4.5.0" })
            assertTrue(liveState.releases.any { it.version == "4.4.0" })
            assertTrue(liveState.releases.any { it.version == "3.82.0" })
            assertTrue(liveState.releases.none { it.version.contains("rc") || it.version.contains("draft") })
            assertTrue(liveState.hasMorePages)
            assertEquals(1, liveState.currentPage)

            // 3. Pagination -> load page 2 appends older releases without duplicates and clears hasMorePages
            manager.loadMoreWhatsNewReleases()
            val page2State = manager.uiState.value.whatsNewState
            assertEquals(2, page2State.currentPage)
            assertTrue(page2State.releases.any { it.version == "3.79.0" })
            assertTrue(page2State.releases.any { it.version == "3.78.0" })
            assertEquals(false, page2State.hasMorePages)

            // 4. Caching -> ensureWhatsNewLoaded within TTL makes zero extra network calls
            val callsBeforeCacheHit = requestedUrls.size
            manager.ensureWhatsNewLoaded()
            assertEquals(callsBeforeCacheHit, requestedUrls.size)

            // Advance clock beyond 15m TTL & test ETag 304 NotModified preserves cached list (still capped at installed 4.4.0)
            clockNow += com.prismplay.updater.AppUpdateConfig.AUTO_CHECK_MIN_INTERVAL_MS + 1_000L
            mode = "NOT_MODIFIED"
            manager.ensureWhatsNewLoaded()
            assertEquals(callsBeforeCacheHit + 1, requestedUrls.size)
            assertEquals("\"etag-p1\"", sentEtags.last())
            assertTrue(manager.uiState.value.whatsNewState.releases.any { it.version == "4.4.0" })
            assertTrue(manager.uiState.value.whatsNewState.releases.none { it.version == "4.5.0" })

            // 5. Network failure when cache exists -> preserves cached releases rather than wiping them
            mode = "FAIL_OFFLINE"
            manager.refreshWhatsNewCatalog(force = true)
            val cachedErrorState = manager.uiState.value.whatsNewState
            assertEquals(com.prismplay.updater.WhatsNewCatalogSource.CACHED, cachedErrorState.source)
            assertTrue(cachedErrorState.releases.any { it.version == "4.4.0" })
            assertTrue(cachedErrorState.errorMessage?.contains("cached") == true)

            // 6. New GitHub release v4.6.0 published while still on 4.4.0 -> NOT shown in What's New before user updates
            mode = "PUBLISHED_NEW_RELEASE"
            manager.refreshWhatsNewCatalog(force = true)
            assertTrue(manager.uiState.value.whatsNewState.releases.none { it.version == "4.6.0" || it.version == "4.5.0" })

            // 7. After user updates to 4.6.0 (cold restart with installedVersionName = "4.6.0"), cached 4.6.0 & 4.5.0 appear immediately
            val coldManager = com.prismplay.updater.AppUpdateManager(
                context = context,
                scope = scope,
                transport = transport,
                prefs = prefs,
                installedVersionName = "4.6.0",
                installedVersionCode = 160,
                ioDispatcher = kotlinx.coroutines.Dispatchers.Main.immediate,
                clockMs = { clockNow }
            )
            try {
                assertEquals("4.6.0", coldManager.uiState.value.whatsNewState.releases.first().version)
                assertTrue(coldManager.uiState.value.whatsNewState.releases.any { it.version == "4.5.0" })
                assertEquals(com.prismplay.updater.WhatsNewCatalogSource.CACHED, coldManager.uiState.value.whatsNewState.source)
            } finally {
                coldManager.shutdown()
            }
        } finally {
            manager.shutdown()
        }
    }

    @Test
    fun `whats new UI hides uninstalled future release changelog, shows installed releases, pagination, and retry banner`() {
        var refreshCalls = 0
        var loadMoreCalls = 0
        val unreleasedRemote = com.prismplay.updater.GitHubReleaseInfo(
            tagName = "v4.5.0",
            versionName = "4.5.0",
            title = "PrismPlay v4.5.0",
            changelog = "- Uninstalled future changelog should not appear in What's New",
            publishedAtIso = "2026-12-28T00:00:00Z",
            formattedReleaseDate = "Dec 28, 2026",
            htmlUrl = "https://github.com/Arctixgh/PrismPlay/releases/tag/v4.5.0",
            isDraft = false,
            isPrerelease = false,
            assets = emptyList()
        )
        val dynamicState = AppUpdateUiState(
            installedVersionName = "4.4.0",
            installedVersionCode = 150,
            latestAvailableVersion = "4.5.0",
            latestRelease = unreleasedRemote,
            status = UpdateCheckStatus.UpdateAvailable(
                release = unreleasedRemote,
                apkAsset = com.prismplay.updater.GitHubReleaseAsset(
                    name = "PrismPlay-v4.5.0-universal.apk",
                    downloadUrl = "https://github.com/Arctixgh/PrismPlay/releases/download/v4.5.0/PrismPlay-v4.5.0-universal.apk",
                    contentType = "application/vnd.android.package-archive",
                    sizeBytes = 1024L
                )
            ),
            whatsNewState = com.prismplay.updater.WhatsNewCatalogState(
                releases = listOf(
                    com.prismplay.updater.RecentUpdateRelease(
                        version = "4.5.0",
                        tagLabel = "FEATURE",
                        title = "Dynamic GitHub Catalog",
                        summary = "Releases stream straight from GitHub",
                        highlights = listOf("Fetched live without manual catalog edits."),
                        actionType = com.prismplay.updater.RecentUpdateActionType.CHECK_UPDATES,
                        formattedDate = "Dec 28, 2026",
                        htmlUrl = "https://github.com/Arctixgh/PrismPlay/releases/tag/v4.5.0",
                        isRemote = true
                    ),
                    com.prismplay.updater.RecentUpdateRelease(
                        version = "4.4.0",
                        tagLabel = "IMPROVED",
                        title = "Media Notification Artwork",
                        summary = "Music, video & stream cover artwork",
                        highlights = listOf("Extracted real media thumbnails for lockscreen and shade."),
                        actionType = com.prismplay.updater.RecentUpdateActionType.OPEN_PLAYER_SETTINGS,
                        formattedDate = "Dec 27, 2026",
                        htmlUrl = "https://github.com/Arctixgh/PrismPlay/releases/tag/v4.4.0",
                        isRemote = true
                    )
                ),
                hasLoadedRemoteOnce = true,
                currentPage = 1,
                hasMorePages = true,
                source = com.prismplay.updater.WhatsNewCatalogSource.GITHUB_LIVE,
                errorMessage = "Cached snapshot — tap Retry to refresh"
            )
        )

        composeRule.setContent {
            ApexPlayerTheme {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    WhatsNewRecentUpdatesCard(
                        updateState = dynamicState,
                        callbacks = WhatsNewCallbacks(
                            onRefreshCatalog = { refreshCalls++ },
                            onLoadMoreReleases = { loadMoreCalls++ }
                        )
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("whats_new_source_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("whats_new_release_4.5.0").assertDoesNotExist()
        composeRule.onNodeWithTag("whats_new_release_4.4.0").assertIsDisplayed()
        composeRule.onNodeWithTag("whats_new_error_banner").assertIsDisplayed()

        composeRule.onNodeWithTag("whats_new_retry_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, refreshCalls)

        composeRule.onNodeWithTag("whats_new_load_more_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, loadMoreCalls)
    }
}
