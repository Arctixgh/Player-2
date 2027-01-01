package com.prismplay

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.prismplay.updater.AndroidApkPackageVerifier
import com.prismplay.updater.ApkAssetSelector
import com.prismplay.updater.ApkStreamResponse
import com.prismplay.updater.ApkVerificationResult
import com.prismplay.updater.ApkVerifier
import com.prismplay.updater.AppUpdateBackgroundEvaluator
import com.prismplay.updater.AppUpdateConfig
import com.prismplay.updater.AppUpdateManager
import com.prismplay.updater.AppUpdateNotifier
import com.prismplay.updater.BackgroundUpdateCheckOutcome
import com.prismplay.updater.GitHubReleaseInfo
import com.prismplay.updater.GitHubReleaseParser
import com.prismplay.updater.GitHubUpdateTransport
import com.prismplay.updater.PackageInstallPermissionChecker
import com.prismplay.updater.SemanticVersion
import com.prismplay.updater.UpdateCheckStatus
import com.prismplay.updater.UpdateHttpResponse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateRobolectricTest {

    private class FakeUpdateTransport(
        var releaseResponse: UpdateHttpResponse = UpdateHttpResponse.NetworkError("Not configured"),
        var apkResponse: ApkStreamResponse = ApkStreamResponse.Failure("Not configured")
    ) : GitHubUpdateTransport {
        var fetchCallCount = 0
        var lastRequestedUrl: String? = null
        var lastRequestedEtag: String? = null
        var lastRequestedDownloadUrl: String? = null

        override suspend fun fetchLatestReleaseJson(apiUrl: String, etag: String?): UpdateHttpResponse {
            fetchCallCount++
            lastRequestedUrl = apiUrl
            lastRequestedEtag = etag
            return releaseResponse
        }

        override suspend fun openApkDownloadStream(downloadUrl: String): ApkStreamResponse {
            lastRequestedDownloadUrl = downloadUrl
            return apkResponse
        }
    }

    private class FakePermissionChecker(var granted: Boolean = true) : PackageInstallPermissionChecker {
        override fun canRequestPackageInstalls(): Boolean = granted
    }

    private class FakeApkVerifier(
        var result: ApkVerificationResult = ApkVerificationResult.Valid(
            packageName = "com.prismplay",
            versionName = "4.2.0",
            versionCode = 30L
        )
    ) : ApkVerifier {
        override fun verifyDownloadedApk(apkFile: File): ApkVerificationResult {
            if (!apkFile.exists() || !AndroidApkPackageVerifier.hasValidZipMagicHeader(apkFile)) {
                return ApkVerificationResult.Invalid("Invalid APK archive magic header.")
            }
            return result
        }
    }

    private fun sampleReleaseJson(
        tagName: String = "v4.2.0",
        title: String = "PrismPlay v4.2.0 Release",
        body: String = "- Automatic GitHub updates\n- Faster IPTV channel switching",
        publishedAt: String = "2026-12-09T02:00:00Z",
        draft: Boolean = false,
        prerelease: Boolean = false,
        assetsJson: String = """
            [
              {
                "name": "PrismPlay-v4.2.0-universal-release.apk",
                "browser_download_url": "https://github.com/Arctixgh/PrismPlay/releases/download/v4.2.0/PrismPlay-v4.2.0-universal-release.apk",
                "content_type": "application/vnd.android.package-archive",
                "size": 1024
              }
            ]
        """.trimIndent()
    ): String {
        return """
            {
              "tag_name": "$tagName",
              "name": "$title",
              "body": ${org.json.JSONObject.quote(body)},
              "published_at": "$publishedAt",
              "html_url": "https://github.com/Arctixgh/PrismPlay/releases/tag/$tagName",
              "draft": $draft,
              "prerelease": $prerelease,
              "assets": $assetsJson
            }
        """.trimIndent()
    }

    private fun validZipPayload(sizeBytes: Int = 512): ByteArray {
        val bytes = ByteArray(sizeBytes.coerceAtLeast(64))
        // PK\x03\x04 ZIP header
        bytes[0] = 0x50
        bytes[1] = 0x4B
        bytes[2] = 0x03
        bytes[3] = 0x04
        return bytes
    }

    @Test
    fun `test github repository configuration and semantic version comparison`() {
        assertEquals("Arctixgh", AppUpdateConfig.REPO_OWNER)
        assertEquals("PrismPlay", AppUpdateConfig.REPO_NAME)
        assertEquals("https://github.com/Arctixgh/PrismPlay", AppUpdateConfig.REPO_URL)
        assertEquals("https://github.com/Arctixgh/PrismPlay/releases", AppUpdateConfig.RELEASES_PAGE_URL)
        assertEquals(
            "https://api.github.com/repos/Arctixgh/PrismPlay/releases/latest",
            AppUpdateConfig.LATEST_RELEASE_API_URL
        )
        assertEquals(
            "https://api.github.com/repos/Arctixgh/PrismPlay/releases",
            AppUpdateConfig.RELEASES_LIST_API_URL
        )

        // Numeric semantic comparison (NOT alphabetical: 3.10.0 > 3.9.0 and 1.2.10 > 1.2.2)
        assertTrue(SemanticVersion.isNewerVersion("3.9.0", "v3.10.0"))
        assertTrue(SemanticVersion.isNewerVersion("1.2.2", "v1.2.10"))
        assertFalse(SemanticVersion.isNewerVersion("3.10.0", "v3.9.0"))
        assertFalse(SemanticVersion.isNewerVersion("3.10.0", "v3.10.0"))
        assertTrue(SemanticVersion.isNewerVersion("3.10.0-beta.1", "v3.10.0"))
        assertFalse(SemanticVersion.isNewerVersion("3.10.0", "v3.10.0-rc.1"))
    }

    @Test
    fun `test scenario 1 and 2 - fresh installation and no newer version available`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_updater_scen1_2", Context.MODE_PRIVATE).apply {
            edit().clear().apply()
        }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val transport = FakeUpdateTransport(
            releaseResponse = UpdateHttpResponse.Success(sampleReleaseJson(tagName = "v3.10.0"))
        )
        val manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            prefs = prefs,
            installedVersionName = "3.10.0",
            installedVersionCode = 24,
            ioDispatcher = dispatcher
        )

        // Fresh installation initial state
        assertEquals(0L, manager.uiState.value.lastCheckedEpochMs)
        assertEquals("Not checked yet", manager.uiState.value.formattedLastChecked)
        assertFalse(manager.uiState.value.showUpdatePromptDialog)

        // Launch check when already on latest version
        manager.onApplicationLaunch()
        assertEquals(1, transport.fetchCallCount)
        assertEquals(AppUpdateConfig.LATEST_RELEASE_API_URL, transport.lastRequestedUrl)
        assertTrue(manager.uiState.value.status is UpdateCheckStatus.UpToDate)
        assertEquals("You are using the latest version.", manager.uiState.value.statusSummaryText)
        assertFalse(manager.uiState.value.showUpdatePromptDialog)

        // Draft and prerelease releases are ignored
        transport.releaseResponse = UpdateHttpResponse.Success(
            sampleReleaseJson(tagName = "v5.0.0-beta.1", prerelease = true)
        )
        manager.checkForUpdates(isManual = true)
        assertTrue(manager.uiState.value.status is UpdateCheckStatus.UpToDate)
        assertFalse(manager.uiState.value.showUpdatePromptDialog)
        manager.shutdown()
    }

    @Test
    fun `test scenario 3 and 4 - newer release available and session dismissal`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_updater_scen3_4", Context.MODE_PRIVATE).apply {
            edit().clear().apply()
        }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        var fakeNow = 1_700_000_000_000L
        val transport = FakeUpdateTransport(
            releaseResponse = UpdateHttpResponse.Success(sampleReleaseJson(tagName = "v4.2.0"))
        )
        val manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            prefs = prefs,
            installedVersionName = "3.10.0",
            installedVersionCode = 24,
            ioDispatcher = dispatcher,
            clockMs = { fakeNow }
        )

        manager.onApplicationLaunch()
        val stateAfterLaunch = manager.uiState.value
        assertTrue(stateAfterLaunch.isUpdateAvailable)
        assertEquals("4.2.0", stateAfterLaunch.latestAvailableVersion)
        assertTrue(stateAfterLaunch.showUpdatePromptDialog)
        assertNotNull(stateAfterLaunch.selectedApkAsset)

        // Dismiss notification during session ("Later")
        manager.dismissUpdateDialogForSession()
        assertFalse(manager.uiState.value.showUpdatePromptDialog)
        assertEquals("4.2.0", manager.uiState.value.dismissedVersionInSession)

        // Subsequent automatic check during the same session must NOT re-show the dismissed dialog
        // and must respect the 15-minute throttle without making a redundant network request
        fakeNow += 60_000L
        manager.checkForUpdates(isManual = false)
        assertEquals(1, transport.fetchCallCount)
        assertFalse(manager.uiState.value.showUpdatePromptDialog)

        // Even after 20 minutes, automatic check does not re-prompt the dismissed version in the same session
        fakeNow += 20 * 60_000L
        manager.checkForUpdates(isManual = false)
        assertEquals(2, transport.fetchCallCount)
        assertFalse(manager.uiState.value.showUpdatePromptDialog)

        // Manual check from Settings re-opens the prompt
        manager.checkForUpdates(isManual = true)
        assertTrue(manager.uiState.value.showUpdatePromptDialog)
        manager.shutdown()
    }

    @Test
    fun `test scenario 5, 9, 10, 11 - download, permission handling, installer launch, cancel and data preservation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_updater_scen5_9_10_11", Context.MODE_PRIVATE).apply {
            edit().clear().apply()
        }
        // Seed existing user preference to verify application data is untouched during update flow
        val appDataPrefs = context.getSharedPreferences("user_existing_app_data", Context.MODE_PRIVATE)
        appDataPrefs.edit().putString("saved_playlist", "My IPTV Favorites").commit()

        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val payload = validZipPayload(1024)
        val transport = FakeUpdateTransport(
            releaseResponse = UpdateHttpResponse.Success(sampleReleaseJson(tagName = "v4.2.0")),
            apkResponse = ApkStreamResponse.Success(
                inputStream = ByteArrayInputStream(payload),
                contentLength = payload.size.toLong(),
                closeable = AutoCloseable {}
            )
        )
        val permissionChecker = FakePermissionChecker(granted = false)
        val verifier = FakeApkVerifier()
        val launchedIntents = mutableListOf<Intent>()

        val manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            apkVerifier = verifier,
            permissionChecker = permissionChecker,
            prefs = prefs,
            installedVersionName = "3.10.0",
            installedVersionCode = 24,
            ioDispatcher = dispatcher,
            installerLauncher = { intent ->
                launchedIntents.add(intent)
                true
            }
        )

        manager.checkForUpdates(isManual = true)
        assertTrue(manager.uiState.value.status is UpdateCheckStatus.UpdateAvailable)

        // Scenario 9: Start download when install unknown apps permission is initially denied
        manager.startUpdateDownloadAndInstall()
        val permStatus = manager.uiState.value.status
        assertTrue(permStatus is UpdateCheckStatus.PermissionRequired)
        val downloadedFile = (permStatus as UpdateCheckStatus.PermissionRequired).downloadedApkFile
        assertTrue(downloadedFile.exists())

        // Guide user to unknown app sources settings
        assertTrue(manager.openUnknownAppSourcesSettings())
        assertEquals(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, launchedIntents.last().action)

        // User grants permission and returns to app -> automatically launches official package installer
        permissionChecker.granted = true
        manager.onActivityResumed()
        val readyStatus = manager.uiState.value.status
        assertTrue(readyStatus is UpdateCheckStatus.ReadyToInstall)
        assertTrue((readyStatus as UpdateCheckStatus.ReadyToInstall).installerLaunched)
        assertEquals(Intent.ACTION_VIEW, launchedIntents.last().action)
        assertEquals("application/vnd.android.package-archive", launchedIntents.last().type)

        // Scenario 10: User cancels installation and taps Install Now again without re-downloading
        val countBeforeReinstall = launchedIntents.size
        manager.startUpdateDownloadAndInstall()
        assertEquals(countBeforeReinstall + 1, launchedIntents.size)
        assertEquals(Intent.ACTION_VIEW, launchedIntents.last().action)

        // Scenario 11: Existing user data and settings remain intact
        assertEquals("My IPTV Favorites", appDataPrefs.getString("saved_playlist", null))
    }

    @Test
    fun `test scenario 6, 7, 8, 12 - interrupted download, no internet, rate limit, and incompatible or badly signed APK`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_updater_scen6_7_8_12", Context.MODE_PRIVATE).apply {
            edit().clear().apply()
        }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)

        // Scenario 7: No internet connection on check
        val transport = FakeUpdateTransport(
            releaseResponse = UpdateHttpResponse.NetworkError("Unable to resolve host api.github.com")
        )
        val verifier = FakeApkVerifier()
        val manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            apkVerifier = verifier,
            permissionChecker = FakePermissionChecker(granted = true),
            prefs = prefs,
            installedVersionName = "3.10.0",
            installedVersionCode = 24,
            supportedAbis = listOf("arm64-v8a"),
            ioDispatcher = dispatcher,
            installerLauncher = { true },
            retryDelayMs = { 0L }
        )

        manager.checkForUpdates(isManual = true)
        assertTrue(manager.uiState.value.status is UpdateCheckStatus.CheckFailed)

        // Scenario 8: GitHub API rate-limited (HTTP 403/429)
        transport.releaseResponse = UpdateHttpResponse.HttpError(
            code = 403,
            message = "GitHub API rate limit reached.",
            isRateLimited = true,
            rateLimitResetEpochMs = System.currentTimeMillis() + 60_000L
        )
        manager.checkForUpdates(isManual = true)
        val rateLimitStatus = manager.uiState.value.status as UpdateCheckStatus.CheckFailed
        assertTrue(rateLimitStatus.isRateLimited)

        // Clear rate limit and return valid release
        prefs.edit().clear().commit()
        transport.releaseResponse = UpdateHttpResponse.Success(sampleReleaseJson(tagName = "v4.3.0"))
        manager.checkForUpdates(isManual = true)
        assertTrue(manager.uiState.value.status is UpdateCheckStatus.UpdateAvailable)

        // Scenario 6: Download interrupted mid-stream
        val failingStream = object : InputStream() {
            private var bytesGiven = 0
            override fun read(): Int {
                if (bytesGiven++ < 16) return 0x50
                throw java.io.IOException("Connection reset by peer during APK download")
            }
        }
        transport.apkResponse = ApkStreamResponse.Success(
            inputStream = failingStream,
            contentLength = 4096L,
            closeable = AutoCloseable {}
        )
        manager.startUpdateDownloadAndInstall()
        val interruptedStatus = manager.uiState.value.status
        assertTrue(interruptedStatus is UpdateCheckStatus.DownloadOrVerifyFailed)
        assertTrue((interruptedStatus as UpdateCheckStatus.DownloadOrVerifyFailed).errorMessage.contains("Connection reset"))

        // Scenario 12a: Incorrectly signed APK rejected before launching installer
        val validZip = validZipPayload(512)
        transport.apkResponse = ApkStreamResponse.Success(
            inputStream = ByteArrayInputStream(validZip),
            contentLength = validZip.size.toLong(),
            closeable = AutoCloseable {}
        )
        verifier.result = ApkVerificationResult.Invalid(
            "Incompatible signing certificate: The downloaded APK was signed with a different key than the installed app."
        )
        manager.startUpdateDownloadAndInstall()
        val badSigStatus = manager.uiState.value.status as UpdateCheckStatus.DownloadOrVerifyFailed
        assertTrue(badSigStatus.errorMessage.contains("signing certificate"))

        // Scenario 12b: Release with only incompatible ABI APK (e.g., x86_64 only on arm64-v8a device)
        val x86OnlyJson = sampleReleaseJson(
            tagName = "v4.4.0",
            assetsJson = """
                [
                  {
                    "name": "PrismPlay-v4.4.0-x86_64.apk",
                    "browser_download_url": "https://github.com/Arctixgh/PrismPlay/releases/download/v4.4.0/PrismPlay-v4.4.0-x86_64.apk",
                    "content_type": "application/vnd.android.package-archive",
                    "size": 1024
                  }
                ]
            """.trimIndent()
        )
        val parsedX86Release = GitHubReleaseParser.parseReleaseJson(x86OnlyJson)!!
        assertNull(ApkAssetSelector.selectBestApkAsset(parsedX86Release.assets, listOf("arm64-v8a")))

        transport.releaseResponse = UpdateHttpResponse.Success(x86OnlyJson)
        manager.checkForUpdates(isManual = true)
        assertTrue(manager.uiState.value.status is UpdateCheckStatus.NoCompatibleApk)
        manager.shutdown()
    }

    @Test
    fun `test live github actions build tag release metadata parses cleanly without error`() = runTest {
        val liveGitHubActionsReleaseJson = """
            {
              "tag_name": "debug-apk-build-18-1",
              "name": "Debug APK Build #18",
              "draft": false,
              "prerelease": false,
              "published_at": "2026-04-06T22:55:21Z",
              "html_url": "https://github.com/Arctixgh/PrismPlay/releases/tag/debug-apk-build-18-1",
              "body": "## Debug APK Release\n\n- **Commit:** `87c32bc`\n- **Branch / Ref:** `main`\n- **Workflow Run Number:** `18`\n\n### Attached File\n- `prismplay-debug-build-18.apk`",
              "assets": [
                {
                  "name": "prismplay-debug-build-18.apk",
                  "content_type": "application/vnd.android.package-archive",
                  "size": 31838932,
                  "browser_download_url": "https://github.com/Arctixgh/PrismPlay/releases/download/debug-apk-build-18-1/prismplay-debug-build-18.apk"
                }
              ]
            }
        """.trimIndent()

        val parsedLive = GitHubReleaseParser.parseReleaseJson(liveGitHubActionsReleaseJson)
        assertNotNull("Live GitHub Actions release JSON must parse without error", parsedLive)
        assertEquals("0.0.18", parsedLive!!.versionName)
        assertEquals(1, parsedLive.assets.size)
        assertEquals("prismplay-debug-build-18.apk", parsedLive.assets.first().name)

        // CI semantic version tag with -build.N.M suffix is treated as a stable release, not a prerelease
        val ciSemverParsed = SemanticVersion.parseOrNull("v3.10.1-build.19.1")
        assertNotNull(ciSemverParsed)
        assertEquals("3.10.1", ciSemverParsed?.normalizedDisplay)
        assertNull(ciSemverParsed?.preRelease)

        // Verify AppUpdateManager evaluates the live debug-apk-build-18-1 release cleanly as UpToDate when installed is 3.10.1
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_updater_live_ci_tag", Context.MODE_PRIVATE).apply {
            edit().clear().apply()
        }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val transport = FakeUpdateTransport(
            releaseResponse = UpdateHttpResponse.Success(liveGitHubActionsReleaseJson)
        )
        val manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            prefs = prefs,
            installedVersionName = "3.10.1",
            installedVersionCode = 25,
            ioDispatcher = dispatcher
        )

        manager.checkForUpdates(isManual = true)
        assertTrue(
            "Expected UpToDate status instead of parse failure, got: ${manager.uiState.value.status}",
            manager.uiState.value.status is UpdateCheckStatus.UpToDate
        )
        assertEquals("You are using the latest version.", manager.uiState.value.statusSummaryText)

        // Now simulate GitHub Actions publishing v3.10.2-build.20.1 and verify installed v3.10.1 detects it immediately
        val v3102ReleaseJson = sampleReleaseJson(
            tagName = "v3.10.2-build.20.1",
            title = "PrismPlay v3.10.2 (Build #26)",
            assetsJson = """
                [
                  {
                    "name": "PrismPlay-v3.10.2-universal-build-20.apk",
                    "browser_download_url": "https://github.com/Arctixgh/PrismPlay/releases/download/v3.10.2-build.20.1/PrismPlay-v3.10.2-universal-build-20.apk",
                    "content_type": "application/vnd.android.package-archive",
                    "size": 31838932
                  }
                ]
            """.trimIndent()
        )
        transport.releaseResponse = UpdateHttpResponse.Success(v3102ReleaseJson, etag = "\"v3102-etag\"")
        manager.checkForUpdates(isManual = true)
        assertTrue(manager.uiState.value.isUpdateAvailable)
        assertEquals("3.10.2", manager.uiState.value.latestAvailableVersion)
        assertEquals("PrismPlay-v3.10.2-universal-build-20.apk", manager.uiState.value.selectedApkAsset?.name)
        assertTrue(manager.uiState.value.showUpdatePromptDialog)
        manager.shutdown()
    }

    @Test
    fun `test every fresh app launch checks for updates after closing without being blocked by in-session throttle`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_updater_every_fresh_launch", Context.MODE_PRIVATE).apply {
            edit().clear().commit()
        }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        var fakeNow = 1_750_000_000_000L

        val transport = FakeUpdateTransport(
            releaseResponse = UpdateHttpResponse.Success(
                body = sampleReleaseJson(tagName = "v3.11.2"),
                etag = "\"etag-3112\""
            )
        )

        // Launch #1: Installed version matches latest release -> checks GitHub, stays silent (no dialog)
        val launch1Manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            prefs = prefs,
            installedVersionName = "3.11.2",
            installedVersionCode = 30,
            ioDispatcher = dispatcher,
            clockMs = { fakeNow }
        )
        launch1Manager.onApplicationLaunch(isFreshLaunch = true)
        assertEquals(1, transport.fetchCallCount)
        assertNull(transport.lastRequestedEtag)
        assertTrue(launch1Manager.uiState.value.status is UpdateCheckStatus.UpToDate)
        assertFalse(launch1Manager.uiState.value.showUpdatePromptDialog)
        launch1Manager.shutdown()

        // User closes app and reopens it 10 seconds later (well under 15-minute in-session throttle)
        // after a newer release v3.12.0 is published on GitHub.
        fakeNow += 10_000L
        transport.releaseResponse = UpdateHttpResponse.Success(
            body = sampleReleaseJson(tagName = "v3.12.0", title = "PrismPlay v3.12.0 Release"),
            etag = "\"etag-3120\""
        )
        val launch2Manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            prefs = prefs,
            installedVersionName = "3.11.2",
            installedVersionCode = 30,
            ioDispatcher = dispatcher,
            clockMs = { fakeNow }
        )
        launch2Manager.onApplicationLaunch(isFreshLaunch = true)
        assertEquals(2, transport.fetchCallCount)
        assertEquals("\"etag-3112\"", transport.lastRequestedEtag)
        assertTrue(launch2Manager.uiState.value.isUpdateAvailable)
        assertEquals("3.12.0", launch2Manager.uiState.value.latestAvailableVersion)
        assertTrue(launch2Manager.uiState.value.showUpdatePromptDialog)

        // User taps Later -> dismissed for the remainder of this session; configuration change must NOT re-check or re-show
        launch2Manager.dismissUpdateDialogForSession()
        assertFalse(launch2Manager.uiState.value.showUpdatePromptDialog)
        fakeNow += 5_000L
        launch2Manager.onApplicationLaunch(isFreshLaunch = false)
        assertEquals(2, transport.fetchCallCount)
        assertFalse(launch2Manager.uiState.value.showUpdatePromptDialog)
        launch2Manager.shutdown()

        // Launch #3: User closes app and opens it freshly 15 seconds later; server responds 304 Not Modified
        // -> must send ETag, stay rate-limit-safe, and prompt for the still-available v3.12.0 update on fresh launch.
        fakeNow += 15_000L
        transport.releaseResponse = UpdateHttpResponse.NotModified
        val launch3Manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            prefs = prefs,
            installedVersionName = "3.11.2",
            installedVersionCode = 30,
            ioDispatcher = dispatcher,
            clockMs = { fakeNow }
        )
        launch3Manager.onApplicationLaunch(isFreshLaunch = true)
        assertEquals(3, transport.fetchCallCount)
        assertEquals("\"etag-3120\"", transport.lastRequestedEtag)
        assertTrue(launch3Manager.uiState.value.isUpdateAvailable)
        assertEquals("3.12.0", launch3Manager.uiState.value.latestAvailableVersion)
        assertTrue(launch3Manager.uiState.value.showUpdatePromptDialog)
        launch3Manager.shutdown()

        // Launch #4: User opens app freshly while offline -> must not crash or show an intrusive dialog
        fakeNow += 15_000L
        transport.releaseResponse = UpdateHttpResponse.NetworkError("Offline")
        val launch4Manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            prefs = prefs,
            installedVersionName = "3.11.2",
            installedVersionCode = 30,
            ioDispatcher = dispatcher,
            clockMs = { fakeNow }
        )
        launch4Manager.onApplicationLaunch(isFreshLaunch = true)
        assertEquals(4, transport.fetchCallCount)
        assertTrue(launch4Manager.uiState.value.status is UpdateCheckStatus.CheckFailed)
        assertFalse(launch4Manager.uiState.value.showUpdatePromptDialog)
        launch4Manager.shutdown()
    }

    private class FakeUpdateNotifier(
        var allowPost: Boolean = true
    ) : AppUpdateNotifier {
        val postedVersions = mutableListOf<String>()
        val postedHasCompatibleApk = mutableListOf<Boolean>()
        var cancelCount = 0

        override fun notifyUpdateAvailable(release: GitHubReleaseInfo, hasCompatibleApk: Boolean): Boolean {
            if (!allowPost) return false
            postedVersions.add(release.versionName)
            postedHasCompatibleApk.add(hasCompatibleApk)
            return true
        }

        override fun cancelUpdateNotification() {
            cancelCount++
        }
    }

    @Test
    fun `test update notifications fire once per new version, avoid duplicates, respect toggle, and support direct notify and update actions`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_updater_notifications_flow", Context.MODE_PRIVATE).apply {
            edit().clear().commit()
        }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        var fakeNow = 1_760_000_000_000L
        val payload = validZipPayload(512)
        val transport = FakeUpdateTransport(
            releaseResponse = UpdateHttpResponse.Success(sampleReleaseJson(tagName = "v4.2.0")),
            apkResponse = ApkStreamResponse.Success(
                inputStream = ByteArrayInputStream(payload),
                contentLength = payload.size.toLong(),
                closeable = AutoCloseable {}
            )
        )
        val notifier = FakeUpdateNotifier()
        val launchedIntents = mutableListOf<Intent>()

        val manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            apkVerifier = FakeApkVerifier(),
            permissionChecker = FakePermissionChecker(granted = true),
            notifier = notifier,
            prefs = prefs,
            installedVersionName = "3.15.1",
            installedVersionCode = 38,
            ioDispatcher = dispatcher,
            clockMs = { fakeNow },
            installerLauncher = { intent ->
                launchedIntents.add(intent)
                true
            }
        )

        // Default toggle state is enabled
        assertTrue(manager.uiState.value.updateNotificationsEnabled)
        assertNull(manager.uiState.value.lastNotifiedVersion)

        // 1. First check discovers v4.2.0 -> sends notification automatically
        manager.onApplicationLaunch(isFreshLaunch = true)
        assertEquals(listOf("4.2.0"), notifier.postedVersions)
        assertEquals(listOf(true), notifier.postedHasCompatibleApk)
        assertEquals("4.2.0", manager.uiState.value.lastNotifiedVersion)

        // 2. Subsequent check / restart for the SAME version v4.2.0 -> must NOT duplicate notification
        fakeNow += 30 * 60_000L
        manager.checkForUpdates(isManual = true)
        assertEquals(listOf("4.2.0"), notifier.postedVersions)

        // 3. A newer version v4.3.0 is released -> triggers a new notification automatically
        transport.releaseResponse = UpdateHttpResponse.Success(sampleReleaseJson(tagName = "v4.3.0"))
        fakeNow += 30 * 60_000L
        manager.checkForUpdates(isManual = true)
        assertEquals(listOf("4.2.0", "4.3.0"), notifier.postedVersions)
        assertEquals("4.3.0", manager.uiState.value.lastNotifiedVersion)

        // 4. Disabling toggle cancels active notifications and prevents automatic alerts for even newer v4.4.0
        manager.setUpdateNotificationsEnabled(false)
        assertFalse(manager.uiState.value.updateNotificationsEnabled)
        assertTrue(notifier.cancelCount >= 1)

        transport.releaseResponse = UpdateHttpResponse.Success(sampleReleaseJson(tagName = "v4.4.0"))
        manager.checkForUpdates(isManual = true)
        assertEquals(listOf("4.2.0", "4.3.0"), notifier.postedVersions)

        // 5. Re-enabling toggle notifies for the un-notified latest release v4.4.0
        manager.setUpdateNotificationsEnabled(true)
        assertTrue(manager.uiState.value.updateNotificationsEnabled)
        assertEquals(listOf("4.2.0", "4.3.0", "4.4.0"), notifier.postedVersions)

        // 6. Explicit "Notify About Latest Version" option notifies immediately even if already alerted once
        assertTrue(manager.notifyAboutLatestVersion())
        assertEquals(listOf("4.2.0", "4.3.0", "4.4.0", "4.4.0"), notifier.postedVersions)
        assertTrue(manager.uiState.value.notificationFeedbackMessage?.contains("4.4.0") == true)

        // 7. Tapping notification "Details" opens the update dialog
        manager.dismissUpdateDialogForSession()
        assertFalse(manager.uiState.value.showUpdatePromptDialog)
        manager.handleNotificationAction(AppUpdateNotifier.UPDATE_ACTION_OPEN_DIALOG)
        assertTrue(manager.uiState.value.showUpdatePromptDialog)

        // 8. Tapping notification "Update Now" opens the dialog and triggers direct APK download/install
        manager.handleNotificationAction(AppUpdateNotifier.UPDATE_ACTION_DOWNLOAD_NOW)
        assertTrue(manager.uiState.value.showUpdatePromptDialog)
        assertTrue(manager.uiState.value.status is UpdateCheckStatus.ReadyToInstall)
        assertTrue(launchedIntents.any { it.action == Intent.ACTION_VIEW })

        manager.shutdown()
    }

    @Test
    fun `test background update evaluator pushes notifications when new release arrives and permission grant delivers pending alert`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bgPrefs = context.getSharedPreferences("test_bg_updater_eval", Context.MODE_PRIVATE).apply {
            edit().clear().commit()
        }
        val transport = FakeUpdateTransport(
            releaseResponse = UpdateHttpResponse.Success(
                body = sampleReleaseJson(tagName = "v4.5.0"),
                etag = "\"etag-450\""
            )
        )
        val notifier = FakeUpdateNotifier()

        // 1. Background check finds v4.5.0 while app is closed -> posts notification once
        val firstOutcome = AppUpdateBackgroundEvaluator.checkAndNotify(
            prefs = bgPrefs,
            transport = transport,
            notifier = notifier,
            installedVersionName = "3.16.2"
        )
        assertEquals(BackgroundUpdateCheckOutcome.Notified("4.5.0"), firstOutcome)
        assertEquals(listOf("4.5.0"), notifier.postedVersions)

        // 2. Subsequent background check returns 304 Not Modified -> sends ETag and avoids duplicate alert
        transport.releaseResponse = UpdateHttpResponse.NotModified
        val secondOutcome = AppUpdateBackgroundEvaluator.checkAndNotify(
            prefs = bgPrefs,
            transport = transport,
            notifier = notifier,
            installedVersionName = "3.16.2"
        )
        assertEquals("\"etag-450\"", transport.lastRequestedEtag)
        assertEquals(BackgroundUpdateCheckOutcome.AlreadyNotified("4.5.0"), secondOutcome)
        assertEquals(listOf("4.5.0"), notifier.postedVersions)

        // 3. New release v4.6.0 arrives -> immediately sends a new notification
        transport.releaseResponse = UpdateHttpResponse.Success(
            body = sampleReleaseJson(tagName = "v4.6.0"),
            etag = "\"etag-460\""
        )
        val thirdOutcome = AppUpdateBackgroundEvaluator.checkAndNotify(
            prefs = bgPrefs,
            transport = transport,
            notifier = notifier,
            installedVersionName = "3.16.2"
        )
        assertEquals(BackgroundUpdateCheckOutcome.Notified("4.6.0"), thirdOutcome)
        assertEquals(listOf("4.5.0", "4.6.0"), notifier.postedVersions)

        // 4. When notifications toggle is disabled -> background check skips cleanly
        bgPrefs.edit().putBoolean(AppUpdateManager.KEY_UPDATE_NOTIFICATIONS_ENABLED, false).commit()
        transport.releaseResponse = UpdateHttpResponse.Success(sampleReleaseJson(tagName = "v4.7.0"))
        val disabledOutcome = AppUpdateBackgroundEvaluator.checkAndNotify(
            prefs = bgPrefs,
            transport = transport,
            notifier = notifier,
            installedVersionName = "3.16.2"
        )
        assertEquals(BackgroundUpdateCheckOutcome.NotificationsDisabled, disabledOutcome)
        assertEquals(listOf("4.5.0", "4.6.0"), notifier.postedVersions)

        // 5. Permission grant race condition: if POST_NOTIFICATIONS is initially denied at launch,
        // granting permission immediately posts the pending update notification
        val racePrefs = context.getSharedPreferences("test_perm_grant_race", Context.MODE_PRIVATE).apply {
            edit().clear().commit()
        }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val raceNotifier = FakeUpdateNotifier(allowPost = false)
        val raceTransport = FakeUpdateTransport(
            releaseResponse = UpdateHttpResponse.Success(sampleReleaseJson(tagName = "v4.8.0"))
        )
        val raceManager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = raceTransport,
            notifier = raceNotifier,
            prefs = racePrefs,
            installedVersionName = "3.16.2",
            installedVersionCode = 41,
            ioDispatcher = dispatcher
        )

        raceManager.onApplicationLaunch(isFreshLaunch = true)
        assertTrue(raceNotifier.postedVersions.isEmpty())
        assertNull(raceManager.uiState.value.lastNotifiedVersion)

        // User taps Allow on Android 13+ notification dialog -> immediately delivers v4.8.0 alert
        raceNotifier.allowPost = true
        raceManager.onNotificationPermissionGranted()
        assertEquals(listOf("4.8.0"), raceNotifier.postedVersions)
        assertEquals("4.8.0", raceManager.uiState.value.lastNotifiedVersion)
        raceManager.shutdown()
    }

    @Test
    fun `test ABI asset selection picks matching architecture for 64-bit, 32-bit, and x86 devices`() {
        val multiAbiJson = sampleReleaseJson(
            tagName = "v3.41.2-build.95.1",
            assetsJson = """
                [
                  {
                    "name": "PrismPlay-v3.41.2-universal-release-build-95.apk",
                    "browser_download_url": "https://github.com/Arctixgh/PrismPlay/releases/download/v3.41.2/PrismPlay-v3.41.2-universal-release-build-95.apk",
                    "content_type": "application/vnd.android.package-archive",
                    "size": 8700000
                  },
                  {
                    "name": "PrismPlay-v3.41.2-arm64-v8a-release-build-95.apk",
                    "browser_download_url": "https://github.com/Arctixgh/PrismPlay/releases/download/v3.41.2/PrismPlay-v3.41.2-arm64-v8a-release-build-95.apk",
                    "content_type": "application/vnd.android.package-archive",
                    "size": 6000000
                  },
                  {
                    "name": "PrismPlay-v3.41.2-armeabi-v7a-release-build-95.apk",
                    "browser_download_url": "https://github.com/Arctixgh/PrismPlay/releases/download/v3.41.2/PrismPlay-v3.41.2-armeabi-v7a-release-build-95.apk",
                    "content_type": "application/vnd.android.package-archive",
                    "size": 5900000
                  }
                ]
            """.trimIndent()
        )
        val assets = GitHubReleaseParser.parseReleaseJson(multiAbiJson)!!.assets

        val arm64Pick = ApkAssetSelector.selectBestApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("PrismPlay-v3.41.2-arm64-v8a-release-build-95.apk", arm64Pick?.name)
        assertEquals("arm64-v8a (64-bit)", ApkAssetSelector.describeAssetArchitecture(arm64Pick!!.name))

        val arm32Pick = ApkAssetSelector.selectBestApkAsset(assets, listOf("armeabi-v7a", "armeabi"))
        assertEquals("PrismPlay-v3.41.2-armeabi-v7a-release-build-95.apk", arm32Pick?.name)
        assertEquals("armeabi-v7a (32-bit)", ApkAssetSelector.describeAssetArchitecture(arm32Pick!!.name))

        val x86Pick = ApkAssetSelector.selectBestApkAsset(assets, listOf("x86_64", "x86"))
        assertEquals("PrismPlay-v3.41.2-universal-release-build-95.apk", x86Pick?.name)
        assertEquals("Universal", ApkAssetSelector.describeAssetArchitecture(x86Pick!!.name))
    }

    @Test
    fun `release parser extracts sha256 digest and verifier rejects checksum mismatch`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payload = validZipPayload(256)
        val expectedDigest = AndroidApkPackageVerifier.sha256Hex(payload)
        val wrongDigest = "0".repeat(64)

        val jsonWithDigest = sampleReleaseJson(
            assetsJson = """
                [
                  {
                    "name": "PrismPlay-v4.2.0-universal-release.apk",
                    "browser_download_url": "https://github.com/Arctixgh/PrismPlay/releases/download/v4.2.0/PrismPlay-v4.2.0-universal-release.apk",
                    "content_type": "application/vnd.android.package-archive",
                    "size": ${payload.size},
                    "digest": "sha256:$expectedDigest"
                  }
                ]
            """.trimIndent()
        )
        val parsed = GitHubReleaseParser.parseReleaseJson(jsonWithDigest)
        assertNotNull(parsed)
        assertEquals(expectedDigest, parsed!!.assets.single().sha256Digest)

        val apkFile = File(context.cacheDir, "checksum_test.apk").apply { writeBytes(payload) }
        try {
            val verifier = AndroidApkPackageVerifier(context)
            val mismatch = verifier.verifyDownloadedApk(apkFile, wrongDigest)
            assertTrue(mismatch is ApkVerificationResult.Invalid)
            assertEquals(
                com.prismplay.updater.UpdateErrorKind.CHECKSUM_MISMATCH,
                (mismatch as ApkVerificationResult.Invalid).errorKind
            )
        } finally {
            apkFile.delete()
        }
    }

    @Test
    fun `download resumes with Range offset after mid-stream drop and completes verification`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fullPayload = validZipPayload(512)
        val splitPoint = 200
        val resumeOffsets = mutableListOf<Long>()
        var callIndex = 0

        val transport = object : GitHubUpdateTransport {
            override suspend fun fetchLatestReleaseJson(apiUrl: String, etag: String?): UpdateHttpResponse {
                return UpdateHttpResponse.Success(
                    body = sampleReleaseJson(
                        assetsJson = """
                            [
                              {
                                "name": "PrismPlay-v4.2.0-resume-test.apk",
                                "browser_download_url": "https://github.com/Arctixgh/PrismPlay/releases/download/v4.2.0/PrismPlay-v4.2.0-resume-test.apk",
                                "content_type": "application/vnd.android.package-archive",
                                "size": ${fullPayload.size}
                              }
                            ]
                        """.trimIndent()
                    )
                )
            }

            override suspend fun openApkDownloadStream(downloadUrl: String): ApkStreamResponse =
                openApkDownloadStream(downloadUrl, 0L)

            override suspend fun openApkDownloadStream(downloadUrl: String, resumeFromByte: Long): ApkStreamResponse {
                resumeOffsets.add(resumeFromByte)
                callIndex++
                return if (callIndex == 1) {
                    // Emit first 200 bytes then simulate dropped TCP stream
                    val failingStream = object : InputStream() {
                        private var idx = 0
                        override fun read(): Int {
                            if (idx >= splitPoint) throw java.io.IOException("Connection reset by peer")
                            return fullPayload[idx++].toInt() and 0xFF
                        }
                        override fun read(b: ByteArray, off: Int, len: Int): Int {
                            if (idx >= splitPoint) throw java.io.IOException("Connection reset by peer")
                            val count = minOf(len, splitPoint - idx)
                            System.arraycopy(fullPayload, idx, b, off, count)
                            idx += count
                            return count
                        }
                    }
                    ApkStreamResponse.Success(
                        inputStream = failingStream,
                        contentLength = fullPayload.size.toLong(),
                        closeable = AutoCloseable {},
                        isPartialResumed = false,
                        totalExpectedBytes = fullPayload.size.toLong()
                    )
                } else {
                    val start = resumeFromByte.toInt().coerceIn(0, fullPayload.size)
                    val remaining = fullPayload.copyOfRange(start, fullPayload.size)
                    ApkStreamResponse.Success(
                        inputStream = ByteArrayInputStream(remaining),
                        contentLength = remaining.size.toLong(),
                        closeable = AutoCloseable {},
                        isPartialResumed = start > 0,
                        totalExpectedBytes = fullPayload.size.toLong()
                    )
                }
            }
        }

        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val prefs = context.getSharedPreferences("updater_resume_test_${System.nanoTime()}", Context.MODE_PRIVATE)
        val manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            apkVerifier = FakeApkVerifier(),
            permissionChecker = FakePermissionChecker(granted = true),
            prefs = prefs,
            installedVersionName = "3.49.0",
            installedVersionCode = 105,
            ioDispatcher = dispatcher,
            installerLauncher = { true },
            availableBytesProvider = { 500L * 1024L * 1024L },
            retryDelayMs = { 0L }
        )

        try {
            manager.checkForUpdates(isManual = true)
            manager.startUpdateDownloadAndInstall()
            assertEquals(listOf(0L, splitPoint.toLong()), resumeOffsets)
            val status = manager.uiState.value.status
            assertTrue("Expected ReadyToInstall but got $status", status is UpdateCheckStatus.ReadyToInstall)
            val ready = status as UpdateCheckStatus.ReadyToInstall
            assertTrue(ready.downloadedApkFile.exists())
            assertTrue(fullPayload.contentEquals(ready.downloadedApkFile.readBytes()))
            ready.downloadedApkFile.delete()
        } finally {
            manager.shutdown()
        }
    }

    @Test
    fun `download resets partial file on HTTP 416 and blocks download when storage is low`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fullPayload = validZipPayload(256)
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val assetName = "PrismPlay-v4.2.0-416-test.apk"
        val partFile = File(updatesDir, "$assetName.part").apply { writeBytes(ByteArray(128)) }

        var requestIndex = 0
        val resumeOffsets = mutableListOf<Long>()
        val transport = object : GitHubUpdateTransport {
            override suspend fun fetchLatestReleaseJson(apiUrl: String, etag: String?): UpdateHttpResponse {
                return UpdateHttpResponse.Success(
                    body = sampleReleaseJson(
                        assetsJson = """
                            [
                              {
                                "name": "$assetName",
                                "browser_download_url": "https://github.com/Arctixgh/PrismPlay/releases/download/v4.2.0/$assetName",
                                "content_type": "application/vnd.android.package-archive",
                                "size": ${fullPayload.size}
                              }
                            ]
                        """.trimIndent()
                    )
                )
            }

            override suspend fun openApkDownloadStream(downloadUrl: String): ApkStreamResponse =
                openApkDownloadStream(downloadUrl, 0L)

            override suspend fun openApkDownloadStream(downloadUrl: String, resumeFromByte: Long): ApkStreamResponse {
                resumeOffsets.add(resumeFromByte)
                requestIndex++
                return if (requestIndex == 1) {
                    ApkStreamResponse.RangeNotSatisfiable
                } else {
                    ApkStreamResponse.Success(
                        inputStream = ByteArrayInputStream(fullPayload),
                        contentLength = fullPayload.size.toLong(),
                        closeable = AutoCloseable {},
                        isPartialResumed = false,
                        totalExpectedBytes = fullPayload.size.toLong()
                    )
                }
            }
        }

        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val prefs = context.getSharedPreferences("updater_low_storage_test_${System.nanoTime()}", Context.MODE_PRIVATE)
        var simulatedFreeBytes = 1024L // way below headroom requirement
        val manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            apkVerifier = FakeApkVerifier(),
            permissionChecker = FakePermissionChecker(granted = true),
            prefs = prefs,
            installedVersionName = "3.49.0",
            installedVersionCode = 105,
            ioDispatcher = dispatcher,
            installerLauncher = { true },
            availableBytesProvider = { simulatedFreeBytes },
            retryDelayMs = { 0L }
        )

        try {
            manager.checkForUpdates(isManual = true)
            manager.startUpdateDownloadAndInstall()
            val lowStorageStatus = manager.uiState.value.status
            assertTrue(lowStorageStatus is UpdateCheckStatus.DownloadOrVerifyFailed)
            lowStorageStatus as UpdateCheckStatus.DownloadOrVerifyFailed
            assertEquals(com.prismplay.updater.UpdateErrorKind.LOW_STORAGE, lowStorageStatus.errorKind)
            assertTrue(lowStorageStatus.canResume)
            assertEquals(128L, lowStorageStatus.resumableBytes)
            assertEquals(0, requestIndex)

            // Free up space; updater retries resumeOffset=128, receives 416, deletes stale part, downloads from 0
            simulatedFreeBytes = 500L * 1024L * 1024L
            manager.startUpdateDownloadAndInstall()
            assertEquals(listOf(128L, 0L), resumeOffsets)
            val ready = manager.uiState.value.status as UpdateCheckStatus.ReadyToInstall
            assertTrue(fullPayload.contentEquals(ready.downloadedApkFile.readBytes()))
            ready.downloadedApkFile.delete()
        } finally {
            partFile.delete()
            manager.shutdown()
        }
    }

    @Test
    fun `corrupt verification error deletes partial artifact and disables resume`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fullPayload = validZipPayload(256)
        val assetName = "PrismPlay-v4.2.0-corrupt-test.apk"

        val transport = object : GitHubUpdateTransport {
            override suspend fun fetchLatestReleaseJson(apiUrl: String, etag: String?): UpdateHttpResponse {
                return UpdateHttpResponse.Success(
                    body = sampleReleaseJson(
                        assetsJson = """
                            [
                              {
                                "name": "$assetName",
                                "browser_download_url": "https://github.com/Arctixgh/PrismPlay/releases/download/v4.2.0/$assetName",
                                "content_type": "application/vnd.android.package-archive",
                                "size": ${fullPayload.size}
                              }
                            ]
                        """.trimIndent()
                    )
                )
            }

            override suspend fun openApkDownloadStream(downloadUrl: String): ApkStreamResponse =
                ApkStreamResponse.Success(
                    inputStream = ByteArrayInputStream(fullPayload),
                    contentLength = fullPayload.size.toLong(),
                    closeable = AutoCloseable {},
                    isPartialResumed = false,
                    totalExpectedBytes = fullPayload.size.toLong()
                )
        }

        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val prefs = context.getSharedPreferences("updater_corrupt_test_${System.nanoTime()}", Context.MODE_PRIVATE)
        val manager = AppUpdateManager(
            context = context,
            scope = kotlinx.coroutines.CoroutineScope(dispatcher),
            transport = transport,
            apkVerifier = FakeApkVerifier(
                result = ApkVerificationResult.Invalid(
                    reason = "Digest mismatch",
                    errorKind = com.prismplay.updater.UpdateErrorKind.CHECKSUM_MISMATCH
                )
            ),
            permissionChecker = FakePermissionChecker(granted = true),
            prefs = prefs,
            installedVersionName = "3.49.0",
            installedVersionCode = 105,
            ioDispatcher = dispatcher,
            availableBytesProvider = { 500L * 1024L * 1024L },
            retryDelayMs = { 0L }
        )

        try {
            manager.checkForUpdates(isManual = true)
            manager.startUpdateDownloadAndInstall()
            val status = manager.uiState.value.status as UpdateCheckStatus.DownloadOrVerifyFailed
            assertEquals(com.prismplay.updater.UpdateErrorKind.CHECKSUM_MISMATCH, status.errorKind)
            assertFalse(status.canResume)
            assertEquals(0L, status.resumableBytes)
            assertFalse(File(File(context.cacheDir, "updates"), assetName).exists())
            assertFalse(File(File(context.cacheDir, "updates"), "$assetName.part").exists())
        } finally {
            manager.shutdown()
        }
    }
}
