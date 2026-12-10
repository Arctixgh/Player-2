package com.example.updater

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.diagnostics.AppLogger
import com.example.diagnostics.LogCategory
import com.example.streaming.StreamingHttpClientFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class UpdateHttpResponse {
    data class Success(
        val body: String,
        val etag: String? = null
    ) : UpdateHttpResponse()

    data object NotModified : UpdateHttpResponse()

    data class HttpError(
        val code: Int,
        val message: String,
        val isRateLimited: Boolean = false,
        val rateLimitResetEpochMs: Long? = null
    ) : UpdateHttpResponse()

    data class NetworkError(val message: String) : UpdateHttpResponse()
}

sealed class ApkStreamResponse {
    data class Success(
        val inputStream: InputStream,
        val contentLength: Long,
        val closeable: AutoCloseable
    ) : ApkStreamResponse()

    data class Failure(val message: String) : ApkStreamResponse()
}

interface GitHubUpdateTransport {
    suspend fun fetchLatestReleaseJson(apiUrl: String, etag: String?): UpdateHttpResponse
    suspend fun openApkDownloadStream(downloadUrl: String): ApkStreamResponse
}

class OkHttpGitHubUpdateTransport(
    private val client: OkHttpClient = StreamingHttpClientFactory.baseClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) : GitHubUpdateTransport {

    override suspend fun fetchLatestReleaseJson(apiUrl: String, etag: String?): UpdateHttpResponse =
        withContext(Dispatchers.IO) {
            try {
                val requestBuilder = Request.Builder()
                    .url(apiUrl)
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .header("Cache-Control", "no-cache")
                    .header("User-Agent", "PrismPlay/${BuildConfig.VERSION_NAME} (Android; +${AppUpdateConfig.REPO_URL})")

                if (!etag.isNullOrBlank()) {
                    requestBuilder.header("If-None-Match", etag)
                }

                client.newCall(requestBuilder.build()).execute().use { response ->
                    val code = response.code
                    if (code == 304) {
                        return@withContext UpdateHttpResponse.NotModified
                    }
                    if (!response.isSuccessful) {
                        val remaining = response.header("X-RateLimit-Remaining")?.toIntOrNull()
                        val resetSec = response.header("X-RateLimit-Reset")?.toLongOrNull()
                        val isRateLimited = code == 429 || (code == 403 && remaining == 0)
                        val msg = when {
                            isRateLimited ->
                                "GitHub API rate limit reached. Using cached release information or try again shortly."
                            code == 404 ->
                                "No published GitHub release found for ${AppUpdateConfig.REPO_OWNER}/${AppUpdateConfig.REPO_NAME}."
                            code in 500..599 ->
                                "GitHub Releases service is temporarily unavailable (HTTP $code)."
                            else ->
                                "Unable to check for updates (HTTP $code)."
                        }
                        return@withContext UpdateHttpResponse.HttpError(
                            code = code,
                            message = msg,
                            isRateLimited = isRateLimited,
                            rateLimitResetEpochMs = resetSec?.times(1000L)
                        )
                    }

                    val bodyText = response.body?.string().orEmpty()
                    if (bodyText.isBlank()) {
                        return@withContext UpdateHttpResponse.NetworkError("GitHub returned an empty release response.")
                    }
                    UpdateHttpResponse.Success(
                        body = bodyText,
                        etag = response.header("ETag")
                    )
                }
            } catch (e: Exception) {
                UpdateHttpResponse.NetworkError(
                    e.message?.takeIf { it.isNotBlank() }
                        ?: "Network connection unavailable. Please check your internet connection."
                )
            }
        }

    override suspend fun openApkDownloadStream(downloadUrl: String): ApkStreamResponse =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(downloadUrl)
                    .header("Accept", "application/octet-stream")
                    .header("User-Agent", "PrismPlay/${BuildConfig.VERSION_NAME} (Android)")
                    .build()

                val response = client.newCall(request).execute()
                if (!response.isSuccessful) {
                    val code = response.code
                    response.close()
                    return@withContext ApkStreamResponse.Failure(
                        "Failed to download APK asset (HTTP $code)."
                    )
                }
                val body = response.body
                if (body == null) {
                    response.close()
                    return@withContext ApkStreamResponse.Failure("Server returned an empty APK stream.")
                }
                ApkStreamResponse.Success(
                    inputStream = body.byteStream(),
                    contentLength = body.contentLength(),
                    closeable = response
                )
            } catch (e: Exception) {
                ApkStreamResponse.Failure(
                    e.message?.takeIf { it.isNotBlank() }
                        ?: "Download interrupted due to a network error."
                )
            }
        }
}

interface PackageInstallPermissionChecker {
    fun canRequestPackageInstalls(): Boolean
}

class AndroidPackageInstallPermissionChecker(private val context: Context) : PackageInstallPermissionChecker {
    override fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }
}

sealed class UpdateCheckStatus {
    data object Idle : UpdateCheckStatus()
    data object Checking : UpdateCheckStatus()
    data class UpToDate(val message: String = "You are using the latest version.") : UpdateCheckStatus()
    data class UpdateAvailable(
        val release: GitHubReleaseInfo,
        val apkAsset: GitHubReleaseAsset
    ) : UpdateCheckStatus()

    data class NoCompatibleApk(
        val release: GitHubReleaseInfo,
        val reason: String
    ) : UpdateCheckStatus()

    data class Downloading(
        val release: GitHubReleaseInfo,
        val apkAsset: GitHubReleaseAsset,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progressPercent: Int
    ) : UpdateCheckStatus()

    data class Verifying(
        val release: GitHubReleaseInfo,
        val apkAsset: GitHubReleaseAsset
    ) : UpdateCheckStatus()

    data class PermissionRequired(
        val release: GitHubReleaseInfo,
        val apkAsset: GitHubReleaseAsset,
        val downloadedApkFile: File
    ) : UpdateCheckStatus()

    data class ReadyToInstall(
        val release: GitHubReleaseInfo,
        val apkAsset: GitHubReleaseAsset,
        val downloadedApkFile: File,
        val installerLaunched: Boolean = false
    ) : UpdateCheckStatus()

    data class DownloadOrVerifyFailed(
        val release: GitHubReleaseInfo,
        val apkAsset: GitHubReleaseAsset?,
        val errorMessage: String
    ) : UpdateCheckStatus()

    data class CheckFailed(
        val errorMessage: String,
        val isRateLimited: Boolean = false
    ) : UpdateCheckStatus()
}

data class AppUpdateUiState(
    val installedVersionName: String = BuildConfig.VERSION_NAME,
    val installedVersionCode: Int = BuildConfig.VERSION_CODE,
    val latestAvailableVersion: String? = null,
    val latestRelease: GitHubReleaseInfo? = null,
    val selectedApkAsset: GitHubReleaseAsset? = null,
    val status: UpdateCheckStatus = UpdateCheckStatus.Idle,
    val lastCheckedEpochMs: Long = 0L,
    val showUpdatePromptDialog: Boolean = false,
    val dismissedVersionInSession: String? = null,
    val updateNotificationsEnabled: Boolean = true,
    val lastNotifiedVersion: String? = null,
    val notificationFeedbackMessage: String? = null
) {
    val isUpdateAvailable: Boolean
        get() = when (status) {
            is UpdateCheckStatus.UpdateAvailable,
            is UpdateCheckStatus.Downloading,
            is UpdateCheckStatus.Verifying,
            is UpdateCheckStatus.PermissionRequired,
            is UpdateCheckStatus.ReadyToInstall,
            is UpdateCheckStatus.DownloadOrVerifyFailed,
            is UpdateCheckStatus.NoCompatibleApk -> true
            else -> false
        }

    val formattedLastChecked: String
        get() {
            if (lastCheckedEpochMs <= 0L) return "Not checked yet"
            val now = System.currentTimeMillis()
            val diffSec = ((now - lastCheckedEpochMs) / 1000L).coerceAtLeast(0L)
            return when {
                diffSec < 60L -> "Just now"
                diffSec < 3600L -> "${diffSec / 60L}m ago"
                else -> {
                    val fmt = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US)
                    fmt.format(Date(lastCheckedEpochMs))
                }
            }
        }

    val statusSummaryText: String
        get() = when (val s = status) {
            is UpdateCheckStatus.Idle -> "Tap Check for Updates to query GitHub Releases."
            is UpdateCheckStatus.Checking -> "Checking GitHub Releases..."
            is UpdateCheckStatus.UpToDate -> s.message
            is UpdateCheckStatus.UpdateAvailable -> "New update v${s.release.versionName} is ready to download."
            is UpdateCheckStatus.NoCompatibleApk -> s.reason
            is UpdateCheckStatus.Downloading -> "Downloading update (${s.progressPercent}%)..."
            is UpdateCheckStatus.Verifying -> "Verifying APK signature and package compatibility..."
            is UpdateCheckStatus.PermissionRequired ->
                "Please allow 'Install unknown apps' permission in Android Settings to install v${s.release.versionName}."
            is UpdateCheckStatus.ReadyToInstall ->
                if (s.installerLaunched) {
                    "Android package installer launched for v${s.release.versionName}. Tap Install Now if you canceled."
                } else {
                    "Update v${s.release.versionName} verified and ready to install."
                }
            is UpdateCheckStatus.DownloadOrVerifyFailed -> s.errorMessage
            is UpdateCheckStatus.CheckFailed -> s.errorMessage
        }
}

class AppUpdateManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val transport: GitHubUpdateTransport = OkHttpGitHubUpdateTransport(),
    private val apkVerifier: ApkVerifier = AndroidApkPackageVerifier(context),
    private val permissionChecker: PackageInstallPermissionChecker = AndroidPackageInstallPermissionChecker(context),
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    private val installedVersionName: String = BuildConfig.VERSION_NAME,
    private val installedVersionCode: Int = BuildConfig.VERSION_CODE,
    private val supportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList() ?: listOf("arm64-v8a", "armeabi-v7a"),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val installerLauncher: ((Intent) -> Boolean)? = null,
    private val notifier: AppUpdateNotifier = AndroidAppUpdateNotifier(context)
) {

    companion object {
        const val PREFS_NAME = "prismplay_github_updater_prefs"
        internal const val KEY_LAST_CHECKED_MS = "last_checked_epoch_ms"
        internal const val KEY_CACHED_RELEASE_JSON = "cached_release_json"
        internal const val KEY_CACHED_ETAG = "cached_release_etag"
        internal const val KEY_RATE_LIMIT_RESET_MS = "rate_limit_reset_epoch_ms"
        internal const val KEY_UPDATE_NOTIFICATIONS_ENABLED = "update_notifications_enabled"
        internal const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
    }

    private val _uiState = MutableStateFlow(
        AppUpdateUiState(
            installedVersionName = installedVersionName,
            installedVersionCode = installedVersionCode,
            lastCheckedEpochMs = prefs.getLong(KEY_LAST_CHECKED_MS, 0L),
            updateNotificationsEnabled = prefs.getBoolean(KEY_UPDATE_NOTIFICATIONS_ENABLED, true),
            lastNotifiedVersion = prefs.getString(KEY_LAST_NOTIFIED_VERSION, null)
        )
    )
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    private var activeCheckJob: Job? = null
    private var activeDownloadJob: Job? = null
    private var periodicCheckJob: Job? = null
    private var hasPerformedLaunchCheck = false

    init {
        restoreCachedReleaseStateOnInit()
    }

    private fun restoreCachedReleaseStateOnInit() {
        val cachedJson = prefs.getString(KEY_CACHED_RELEASE_JSON, null) ?: return
        val release = GitHubReleaseParser.parseReleaseJson(cachedJson) ?: return
        if (release.isDraft || release.isPrerelease) return
        if (SemanticVersion.isNewerVersion(installedVersionName, release.versionName)) {
            val asset = ApkAssetSelector.selectBestApkAsset(release.assets, supportedAbis)
            val status = if (asset != null) {
                UpdateCheckStatus.UpdateAvailable(release, asset)
            } else {
                UpdateCheckStatus.NoCompatibleApk(
                    release = release,
                    reason = "Release v${release.versionName} does not include an APK asset compatible with this device."
                )
            }
            _uiState.update {
                it.copy(
                    latestAvailableVersion = release.versionName,
                    latestRelease = release,
                    selectedApkAsset = asset,
                    status = status
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    latestAvailableVersion = release.versionName,
                    latestRelease = release,
                    status = UpdateCheckStatus.UpToDate()
                )
            }
        }
    }

    /**
     * Triggers an automatic update check on every fresh application launch and starts the background
     * periodic recheck loop.
     *
     * Fresh app launches bypass the in-session throttle and perform an ETag-conditional check against
     * GitHub Releases (HTTP 304 Not Modified does not count against rate limits) so newly published
     * updates are detected immediately whenever the user closes and reopens the app. Configuration
     * changes that retain the same [AppUpdateManager] instance do not re-trigger the launch check.
     */
    fun onApplicationLaunch(isFreshLaunch: Boolean = true) {
        val notificationsEnabled = prefs.getBoolean(KEY_UPDATE_NOTIFICATIONS_ENABLED, true)
        AppUpdateBackgroundScheduler.syncSchedule(context, notificationsEnabled)
        if (!hasPerformedLaunchCheck) {
            hasPerformedLaunchCheck = true
            checkForUpdates(isManual = false, bypassThrottle = true)
        } else if (isFreshLaunch && activeCheckJob?.isActive != true) {
            // Defensive path if a fresh launch explicitly reuses the same manager instance
            _uiState.update { it.copy(dismissedVersionInSession = null) }
            checkForUpdates(isManual = false, bypassThrottle = true)
        }
        startPeriodicRecheckLoop()
    }

    private fun startPeriodicRecheckLoop() {
        if (periodicCheckJob?.isActive == true) return
        periodicCheckJob = scope.launch {
            while (isActive) {
                delay(AppUpdateConfig.PERIODIC_RECHECK_INTERVAL_MS)
                checkForUpdates(isManual = false)
            }
        }
    }

    /**
     * Checks GitHub Releases for a newer version.
     * - If [isManual] is false and [bypassThrottle] is false, respects [AppUpdateConfig.AUTO_CHECK_MIN_INTERVAL_MS]
     *   to prevent redundant repeated checks during the same session.
     * - If [isManual] is false and [bypassThrottle] is true (fresh app launch), always performs an
     *   ETag-conditional check against GitHub Releases without interrupting the user unless a newer
     *   version is available.
     * - If [isManual] is true, forces a fresh check and displays the result in Settings (and opens the
     *   dialog if an update is found).
     */
    fun checkForUpdates(isManual: Boolean, bypassThrottle: Boolean = false) {
        val currentStatus = _uiState.value.status
        if (currentStatus is UpdateCheckStatus.Downloading || currentStatus is UpdateCheckStatus.Verifying) {
            if (isManual) {
                _uiState.update { it.copy(showUpdatePromptDialog = true) }
            }
            return
        }

        val now = clockMs()
        val lastChecked = prefs.getLong(KEY_LAST_CHECKED_MS, 0L)

        // Avoid redundant automatic API requests during the same session if we checked recently.
        // Fresh app launches (bypassThrottle = true) and manual checks always query GitHub Releases.
        if (!isManual && !bypassThrottle && lastChecked > 0L && (now - lastChecked) < AppUpdateConfig.AUTO_CHECK_MIN_INTERVAL_MS) {
            val cachedJson = prefs.getString(KEY_CACHED_RELEASE_JSON, null)
            val cachedRelease = cachedJson?.let { GitHubReleaseParser.parseReleaseJson(it) }
            if (cachedRelease != null) {
                applyEvaluatedRelease(cachedRelease, isManual = false, checkedAtMs = lastChecked)
                return
            }
        }

        activeCheckJob?.cancel()
        activeCheckJob = scope.launch {
            _uiState.update {
                it.copy(status = UpdateCheckStatus.Checking)
            }

            val rateLimitResetMs = prefs.getLong(KEY_RATE_LIMIT_RESET_MS, 0L)
            if (rateLimitResetMs > now) {
                val cachedJson = prefs.getString(KEY_CACHED_RELEASE_JSON, null)
                val cachedRelease = cachedJson?.let { GitHubReleaseParser.parseReleaseJson(it) }
                if (cachedRelease != null) {
                    applyEvaluatedRelease(cachedRelease, isManual = isManual, checkedAtMs = lastChecked.coerceAtLeast(now))
                } else {
                    _uiState.update {
                        it.copy(
                            status = UpdateCheckStatus.CheckFailed(
                                errorMessage = "GitHub API rate limit is active. Please try again in a few minutes.",
                                isRateLimited = true
                            )
                        )
                    }
                }
                return@launch
            }

            val hasValidCachedRelease = prefs.getString(KEY_CACHED_RELEASE_JSON, null)
                ?.let { GitHubReleaseParser.parseReleaseJson(it) } != null
            val cachedEtag = if (isManual || !hasValidCachedRelease) null else prefs.getString(KEY_CACHED_ETAG, null)
            val response = transport.fetchLatestReleaseJson(
                apiUrl = AppUpdateConfig.LATEST_RELEASE_API_URL,
                etag = cachedEtag
            )

            val finishedAt = clockMs()
            when (response) {
                is UpdateHttpResponse.Success -> {
                    val release = GitHubReleaseParser.parseReleaseJson(response.body)
                    if (release == null) {
                        _uiState.update {
                            it.copy(
                                status = UpdateCheckStatus.CheckFailed(
                                    errorMessage = "Could not parse the GitHub Release metadata."
                                )
                            )
                        }
                        return@launch
                    }

                    prefs.edit()
                        .putLong(KEY_LAST_CHECKED_MS, finishedAt)
                        .putString(KEY_CACHED_RELEASE_JSON, response.body)
                        .putString(KEY_CACHED_ETAG, response.etag)
                        .remove(KEY_RATE_LIMIT_RESET_MS)
                        .apply()

                    applyEvaluatedRelease(release, isManual = isManual, checkedAtMs = finishedAt)
                }

                is UpdateHttpResponse.NotModified -> {
                    prefs.edit().putLong(KEY_LAST_CHECKED_MS, finishedAt).apply()
                    val cachedJson = prefs.getString(KEY_CACHED_RELEASE_JSON, null)
                    val cachedRelease = cachedJson?.let { GitHubReleaseParser.parseReleaseJson(it) }
                    if (cachedRelease != null) {
                        applyEvaluatedRelease(cachedRelease, isManual = isManual, checkedAtMs = finishedAt)
                    } else {
                        _uiState.update {
                            it.copy(
                                lastCheckedEpochMs = finishedAt,
                                status = UpdateCheckStatus.UpToDate()
                            )
                        }
                    }
                }

                is UpdateHttpResponse.HttpError -> {
                    if (response.isRateLimited && response.rateLimitResetEpochMs != null) {
                        prefs.edit().putLong(KEY_RATE_LIMIT_RESET_MS, response.rateLimitResetEpochMs).apply()
                    }
                    val cachedJson = prefs.getString(KEY_CACHED_RELEASE_JSON, null)
                    val cachedRelease = cachedJson?.let { GitHubReleaseParser.parseReleaseJson(it) }
                    if (response.isRateLimited && cachedRelease != null && !isManual) {
                        applyEvaluatedRelease(cachedRelease, isManual = false, checkedAtMs = lastChecked)
                    } else {
                        _uiState.update {
                            it.copy(
                                status = UpdateCheckStatus.CheckFailed(
                                    errorMessage = response.message,
                                    isRateLimited = response.isRateLimited
                                )
                            )
                        }
                    }
                    AppLogger.warn(
                        category = LogCategory.NETWORK,
                        component = "AppUpdateManager",
                        message = "GitHub release check returned HTTP ${response.code}: ${response.message}"
                    )
                }

                is UpdateHttpResponse.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            status = UpdateCheckStatus.CheckFailed(
                                errorMessage = response.message,
                                isRateLimited = false
                            )
                        )
                    }
                    AppLogger.warn(
                        category = LogCategory.NETWORK,
                        component = "AppUpdateManager",
                        message = "GitHub release check network error: ${response.message}"
                    )
                }
            }
        }
    }

    private fun applyEvaluatedRelease(
        release: GitHubReleaseInfo,
        isManual: Boolean,
        checkedAtMs: Long
    ) {
        // Ignore draft and prerelease versions
        if (release.isDraft || release.isPrerelease) {
            _uiState.update {
                it.copy(
                    latestAvailableVersion = installedVersionName,
                    lastCheckedEpochMs = checkedAtMs,
                    status = UpdateCheckStatus.UpToDate(),
                    showUpdatePromptDialog = false
                )
            }
            return
        }

        val isNewer = SemanticVersion.isNewerVersion(
            installedVersion = installedVersionName,
            candidateVersion = release.versionName
        )

        if (!isNewer) {
            notifier.cancelUpdateNotification()
            _uiState.update {
                it.copy(
                    latestAvailableVersion = release.versionName,
                    latestRelease = release,
                    selectedApkAsset = null,
                    lastCheckedEpochMs = checkedAtMs,
                    status = UpdateCheckStatus.UpToDate("You are using the latest version."),
                    showUpdatePromptDialog = false
                )
            }
            return
        }

        val bestApk = ApkAssetSelector.selectBestApkAsset(
            assets = release.assets,
            supportedAbis = supportedAbis
        )

        val currentDismissed = _uiState.value.dismissedVersionInSession
        val shouldShowPrompt = isManual || !release.versionName.equals(currentDismissed, ignoreCase = true)

        if (bestApk == null) {
            _uiState.update {
                it.copy(
                    latestAvailableVersion = release.versionName,
                    latestRelease = release,
                    selectedApkAsset = null,
                    lastCheckedEpochMs = checkedAtMs,
                    status = UpdateCheckStatus.NoCompatibleApk(
                        release = release,
                        reason = "Release v${release.versionName} has no compatible APK asset for this device architecture."
                    ),
                    showUpdatePromptDialog = shouldShowPrompt
                )
            }
            maybePostUpdateNotification(release = release, hasCompatibleApk = false, force = false)
            return
        }

        _uiState.update {
            it.copy(
                latestAvailableVersion = release.versionName,
                latestRelease = release,
                selectedApkAsset = bestApk,
                lastCheckedEpochMs = checkedAtMs,
                status = UpdateCheckStatus.UpdateAvailable(
                    release = release,
                    apkAsset = bestApk
                ),
                showUpdatePromptDialog = shouldShowPrompt
            )
        }
        maybePostUpdateNotification(release = release, hasCompatibleApk = true, force = false)
    }

    /**
     * Enables or disables automatic system notifications when new GitHub releases are found.
     */
    fun setUpdateNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_UPDATE_NOTIFICATIONS_ENABLED, enabled).apply()
        AppUpdateBackgroundScheduler.syncSchedule(context, enabled)
        _uiState.update {
            it.copy(
                updateNotificationsEnabled = enabled,
                notificationFeedbackMessage = if (enabled) {
                    "Automatic background update notifications enabled."
                } else {
                    "Update notifications paused."
                }
            )
        }
        if (!enabled) {
            notifier.cancelUpdateNotification()
        } else {
            val state = _uiState.value
            val release = state.latestRelease
            if (release != null && SemanticVersion.isNewerVersion(installedVersionName, release.versionName)) {
                maybePostUpdateNotification(
                    release = release,
                    hasCompatibleApk = state.selectedApkAsset != null,
                    force = false
                )
            }
        }
    }

    /**
     * Called when the user grants Android notification permission (on launch or returning from Settings).
     * Immediately posts any pending un-notified update alert and ensures background checks are scheduled.
     */
    fun onNotificationPermissionGranted() {
        val enabled = prefs.getBoolean(KEY_UPDATE_NOTIFICATIONS_ENABLED, true)
        AppUpdateBackgroundScheduler.syncSchedule(context, enabled)
        if (!enabled) return
        val state = _uiState.value
        val release = state.latestRelease
        if (release != null && SemanticVersion.isNewerVersion(installedVersionName, release.versionName)) {
            maybePostUpdateNotification(
                release = release,
                hasCompatibleApk = state.selectedApkAsset != null,
                force = false
            )
        }
    }

    /**
     * Explicitly notifies the user about the latest available version (providing a direct update
     * notification on demand, or checking GitHub Releases if not yet fetched).
     */
    fun notifyAboutLatestVersion(): Boolean {
        val state = _uiState.value
        val release = state.latestRelease
        if (release != null && SemanticVersion.isNewerVersion(installedVersionName, release.versionName)) {
            val posted = maybePostUpdateNotification(
                release = release,
                hasCompatibleApk = state.selectedApkAsset != null,
                force = true
            )
            _uiState.update {
                it.copy(
                    notificationFeedbackMessage = if (posted) {
                        "Update notification sent for v${release.versionName}."
                    } else {
                        "Allow notification permission in Android Settings to show update alerts."
                    }
                )
            }
            return posted
        }

        if (state.status is UpdateCheckStatus.UpToDate) {
            _uiState.update {
                it.copy(
                    notificationFeedbackMessage = "You're already on the latest version (v$installedVersionName)."
                )
            }
            return false
        }

        checkForUpdates(isManual = true)
        return false
    }

    /**
     * Handles notification tap actions ("Update Now" or "Details") routed from [MainActivity].
     */
    fun handleNotificationAction(actionType: String?) {
        notifier.cancelUpdateNotification()
        val state = _uiState.value
        val hasRelease = state.latestRelease != null && state.isUpdateAvailable
        when (actionType) {
            AppUpdateNotifier.UPDATE_ACTION_DOWNLOAD_NOW -> {
                if (hasRelease) {
                    _uiState.update { it.copy(showUpdatePromptDialog = true) }
                    if (state.status is UpdateCheckStatus.NoCompatibleApk) {
                        openGitHubReleaseInBrowser()
                    } else {
                        startUpdateDownloadAndInstall()
                    }
                } else {
                    checkForUpdates(isManual = true)
                }
            }
            else -> {
                if (hasRelease) {
                    openUpdateDialog()
                } else {
                    checkForUpdates(isManual = true)
                }
            }
        }
    }

    private fun maybePostUpdateNotification(
        release: GitHubReleaseInfo,
        hasCompatibleApk: Boolean,
        force: Boolean
    ): Boolean {
        val enabled = prefs.getBoolean(KEY_UPDATE_NOTIFICATIONS_ENABLED, true)
        if (!force && !enabled) return false

        val lastNotified = prefs.getString(KEY_LAST_NOTIFIED_VERSION, null)
        val alreadyNotifiedSameOrNewer = !lastNotified.isNullOrBlank() &&
            !SemanticVersion.isNewerVersion(lastNotified, release.versionName)
        if (!force && alreadyNotifiedSameOrNewer) {
            return false
        }

        val posted = notifier.notifyUpdateAvailable(release, hasCompatibleApk)
        if (posted) {
            prefs.edit().putString(KEY_LAST_NOTIFIED_VERSION, release.versionName).apply()
            _uiState.update { it.copy(lastNotifiedVersion = release.versionName) }
        }
        return posted
    }

    /**
     * Dismisses the update notification dialog for the current application session.
     * It will not reappear automatically during the same session unless the user manually triggers it from Settings.
     */
    fun dismissUpdateDialogForSession() {
        val currentVersion = _uiState.value.latestAvailableVersion
        _uiState.update {
            it.copy(
                showUpdatePromptDialog = false,
                dismissedVersionInSession = currentVersion ?: it.dismissedVersionInSession
            )
        }
    }

    fun openUpdateDialog() {
        if (_uiState.value.latestRelease != null) {
            _uiState.update { it.copy(showUpdatePromptDialog = true) }
        }
    }

    /**
     * Starts downloading the selected APK asset for the latest release, verifies its package and signature,
     * checks installation permission, and launches Android's official package installer.
     */
    fun startUpdateDownloadAndInstall() {
        val state = _uiState.value
        val release = state.latestRelease ?: return

        // If the APK was already downloaded and verified, proceed straight to permission check & install
        when (val currentStatus = state.status) {
            is UpdateCheckStatus.ReadyToInstall -> {
                if (currentStatus.downloadedApkFile.exists()) {
                    proceedToInstallVerifiedApk(
                        release = currentStatus.release,
                        apkAsset = currentStatus.apkAsset,
                        apkFile = currentStatus.downloadedApkFile
                    )
                    return
                }
            }
            is UpdateCheckStatus.PermissionRequired -> {
                if (currentStatus.downloadedApkFile.exists()) {
                    proceedToInstallVerifiedApk(
                        release = currentStatus.release,
                        apkAsset = currentStatus.apkAsset,
                        apkFile = currentStatus.downloadedApkFile
                    )
                    return
                }
            }
            is UpdateCheckStatus.Downloading, is UpdateCheckStatus.Verifying -> return
            else -> Unit
        }

        val apkAsset = state.selectedApkAsset
            ?: ApkAssetSelector.selectBestApkAsset(release.assets, supportedAbis)

        if (apkAsset == null) {
            _uiState.update {
                it.copy(
                    status = UpdateCheckStatus.NoCompatibleApk(
                        release = release,
                        reason = "No compatible APK asset was found in GitHub Release v${release.versionName}."
                    ),
                    showUpdatePromptDialog = true
                )
            }
            return
        }

        activeDownloadJob?.cancel()
        activeDownloadJob = scope.launch {
            _uiState.update {
                it.copy(
                    selectedApkAsset = apkAsset,
                    status = UpdateCheckStatus.Downloading(
                        release = release,
                        apkAsset = apkAsset,
                        bytesDownloaded = 0L,
                        totalBytes = apkAsset.sizeBytes,
                        progressPercent = 0
                    ),
                    showUpdatePromptDialog = true
                )
            }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeFileName = apkAsset.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "prismplay-update-${release.versionName}.apk" }
            val tempFile = File(updatesDir, "$safeFileName.part")
            val finalApkFile = File(updatesDir, safeFileName)

            val downloadResult = withContext(ioDispatcher) {
                try {
                    if (tempFile.exists()) tempFile.delete()
                    when (val streamResp = transport.openApkDownloadStream(apkAsset.downloadUrl)) {
                        is ApkStreamResponse.Failure -> Result.failure(IllegalStateException(streamResp.message))
                        is ApkStreamResponse.Success -> {
                            streamResp.closeable.use {
                                streamResp.inputStream.use { input ->
                                    FileOutputStream(tempFile).use { output ->
                                        val buffer = ByteArray(16 * 1024)
                                        var bytesReadTotal = 0L
                                        val expectedBytes = if (streamResp.contentLength > 0L) {
                                            streamResp.contentLength
                                        } else {
                                            apkAsset.sizeBytes
                                        }
                                        var lastEmittedPercent = -1

                                        while (true) {
                                            if (!isActive) throw CancellationException("Download canceled")
                                            val read = input.read(buffer)
                                            if (read == -1) break
                                            output.write(buffer, 0, read)
                                            bytesReadTotal += read

                                            val percent = if (expectedBytes > 0L) {
                                                ((bytesReadTotal * 100L) / expectedBytes).toInt().coerceIn(0, 100)
                                            } else {
                                                0
                                            }
                                            if (percent != lastEmittedPercent) {
                                                lastEmittedPercent = percent
                                                _uiState.update { current ->
                                                    current.copy(
                                                        status = UpdateCheckStatus.Downloading(
                                                            release = release,
                                                            apkAsset = apkAsset,
                                                            bytesDownloaded = bytesReadTotal,
                                                            totalBytes = expectedBytes,
                                                            progressPercent = percent
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                        output.flush()
                                    }
                                }
                            }
                            if (finalApkFile.exists()) finalApkFile.delete()
                            if (!tempFile.renameTo(finalApkFile)) {
                                tempFile.copyTo(finalApkFile, overwrite = true)
                                tempFile.delete()
                            }
                            Result.success(finalApkFile)
                        }
                    }
                } catch (ce: CancellationException) {
                    tempFile.delete()
                    throw ce
                } catch (e: Exception) {
                    tempFile.delete()
                    Result.failure(e)
                }
            }

            downloadResult.fold(
                onSuccess = { downloadedFile ->
                    _uiState.update {
                        it.copy(
                            status = UpdateCheckStatus.Verifying(
                                release = release,
                                apkAsset = apkAsset
                            )
                        )
                    }

                    val verification = withContext(ioDispatcher) {
                        apkVerifier.verifyDownloadedApk(downloadedFile)
                    }

                    when (verification) {
                        is ApkVerificationResult.Invalid -> {
                            downloadedFile.delete()
                            _uiState.update {
                                it.copy(
                                    status = UpdateCheckStatus.DownloadOrVerifyFailed(
                                        release = release,
                                        apkAsset = apkAsset,
                                        errorMessage = verification.reason
                                    )
                                )
                            }
                            AppLogger.error(
                                category = LogCategory.SYSTEM,
                                component = "AppUpdateManager",
                                message = "APK verification failed: ${verification.reason}"
                            )
                        }

                        is ApkVerificationResult.Valid -> {
                            // Clean up any older APK files in cacheDir/updates
                            withContext(ioDispatcher) {
                                updatesDir.listFiles()?.forEach { f ->
                                    if (f.absolutePath != downloadedFile.absolutePath) {
                                        f.delete()
                                    }
                                }
                            }
                            proceedToInstallVerifiedApk(
                                release = release,
                                apkAsset = apkAsset,
                                apkFile = downloadedFile
                            )
                        }
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            status = UpdateCheckStatus.DownloadOrVerifyFailed(
                                release = release,
                                apkAsset = apkAsset,
                                errorMessage = error.message?.takeIf { m -> m.isNotBlank() }
                                    ?: "Download failed. Please check your connection and retry."
                            )
                        )
                    }
                }
            )
        }
    }

    fun cancelActiveDownload() {
        val current = _uiState.value
        val release = current.latestRelease
        val asset = current.selectedApkAsset
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        if (release != null && asset != null) {
            _uiState.update {
                it.copy(
                    status = UpdateCheckStatus.UpdateAvailable(
                        release = release,
                        apkAsset = asset
                    )
                )
            }
        }
    }

    private fun proceedToInstallVerifiedApk(
        release: GitHubReleaseInfo,
        apkAsset: GitHubReleaseAsset,
        apkFile: File
    ) {
        if (!permissionChecker.canRequestPackageInstalls()) {
            _uiState.update {
                it.copy(
                    status = UpdateCheckStatus.PermissionRequired(
                        release = release,
                        apkAsset = apkAsset,
                        downloadedApkFile = apkFile
                    ),
                    showUpdatePromptDialog = true
                )
            }
            return
        }

        val launched = launchAndroidPackageInstaller(apkFile)
        if (launched) {
            _uiState.update {
                it.copy(
                    status = UpdateCheckStatus.ReadyToInstall(
                        release = release,
                        apkAsset = apkAsset,
                        downloadedApkFile = apkFile,
                        installerLaunched = true
                    )
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    status = UpdateCheckStatus.DownloadOrVerifyFailed(
                        release = release,
                        apkAsset = apkAsset,
                        errorMessage = "Unable to launch Android's package installer on this device."
                    )
                )
            }
        }
    }

    /**
     * Called when the Activity resumes (for example, after the user returns from Android's
     * "Install unknown apps" settings screen or after canceling the package installer).
     */
    fun onActivityResumed() {
        val currentStatus = _uiState.value.status
        if (currentStatus is UpdateCheckStatus.PermissionRequired) {
            if (permissionChecker.canRequestPackageInstalls() && currentStatus.downloadedApkFile.exists()) {
                proceedToInstallVerifiedApk(
                    release = currentStatus.release,
                    apkAsset = currentStatus.apkAsset,
                    apkFile = currentStatus.downloadedApkFile
                )
            }
        }
    }

    fun buildUnknownAppSourcesSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openUnknownAppSourcesSettings(): Boolean {
        return try {
            val intent = buildUnknownAppSourcesSettingsIntent()
            if (installerLauncher != null) {
                installerLauncher.invoke(intent)
            } else {
                context.startActivity(intent)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun buildPackageInstallerIntent(apkFile: File): Intent {
        val apkUri: Uri = try {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
        } catch (_: Exception) {
            Uri.fromFile(apkFile)
        }

        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
        }
    }

    private fun launchAndroidPackageInstaller(apkFile: File): Boolean {
        return try {
            val intent = buildPackageInstallerIntent(apkFile)
            if (installerLauncher != null) {
                installerLauncher.invoke(intent)
            } else {
                context.startActivity(intent)
                true
            }
        } catch (e: Exception) {
            AppLogger.error(
                category = LogCategory.SYSTEM,
                component = "AppUpdateManager",
                message = "Failed to start package installer",
                details = e.message.orEmpty()
            )
            false
        }
    }

    fun openGitHubReleaseInBrowser(url: String = _uiState.value.latestRelease?.htmlUrl ?: AppUpdateConfig.RELEASES_PAGE_URL): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (installerLauncher != null) {
                installerLauncher.invoke(intent)
            } else {
                context.startActivity(intent)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun shutdown() {
        periodicCheckJob?.cancel()
        periodicCheckJob = null
        activeCheckJob?.cancel()
        activeCheckJob = null
        activeDownloadJob?.cancel()
        activeDownloadJob = null
    }
}
