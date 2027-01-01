package com.prismplay.updater

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.FileProvider
import com.prismplay.BuildConfig
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import com.prismplay.streaming.StreamingHttpClientFactory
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

enum class UpdateErrorKind(val shortLabel: String) {
    NETWORK("Connection Dropped"),
    LOW_STORAGE("Low Storage"),
    CHECKSUM_MISMATCH("Checksum Failed"),
    CORRUPTED_PACKAGE("Corrupted APK"),
    SIGNATURE_MISMATCH("Signature Mismatch"),
    DOWNGRADE_BLOCKED("Downgrade Blocked"),
    INSTALLER_FAILED("Installer Error"),
    UNKNOWN("Update Error")
}

sealed class ApkStreamResponse {
    data class Success(
        val inputStream: InputStream,
        val contentLength: Long,
        val closeable: AutoCloseable,
        val isPartialResumed: Boolean = false,
        val totalExpectedBytes: Long = contentLength
    ) : ApkStreamResponse()

    data object RangeNotSatisfiable : ApkStreamResponse()

    data class Failure(
        val message: String,
        val isRetryable: Boolean = true
    ) : ApkStreamResponse()
}

interface GitHubUpdateTransport {
    suspend fun fetchLatestReleaseJson(apiUrl: String, etag: String?): UpdateHttpResponse
    suspend fun openApkDownloadStream(downloadUrl: String): ApkStreamResponse
    suspend fun openApkDownloadStream(downloadUrl: String, resumeFromByte: Long): ApkStreamResponse =
        openApkDownloadStream(downloadUrl)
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
        openApkDownloadStream(downloadUrl, resumeFromByte = 0L)

    override suspend fun openApkDownloadStream(downloadUrl: String, resumeFromByte: Long): ApkStreamResponse =
        withContext(Dispatchers.IO) {
            try {
                val requestBuilder = Request.Builder()
                    .url(downloadUrl)
                    .header("Accept", "application/octet-stream")
                    .header("User-Agent", "PrismPlay/${BuildConfig.VERSION_NAME} (Android)")

                if (resumeFromByte > 0L) {
                    requestBuilder.header("Range", "bytes=$resumeFromByte-")
                }

                val response = client.newCall(requestBuilder.build()).execute()
                val code = response.code
                if (code == 416 && resumeFromByte > 0L) {
                    response.close()
                    return@withContext ApkStreamResponse.RangeNotSatisfiable
                }
                if (!response.isSuccessful) {
                    response.close()
                    val isRetryable = code == 408 || code == 429 || code in 500..599
                    return@withContext ApkStreamResponse.Failure(
                        message = "Failed to download APK asset (HTTP $code).",
                        isRetryable = isRetryable
                    )
                }
                val body = response.body
                if (body == null) {
                    response.close()
                    return@withContext ApkStreamResponse.Failure(
                        message = "Server returned an empty APK stream.",
                        isRetryable = true
                    )
                }
                val isPartialResumed = resumeFromByte > 0L && code == 206
                val contentLength = body.contentLength()
                val totalExpectedBytes = if (isPartialResumed) {
                    parseContentRangeTotal(response.header("Content-Range"))
                        ?: if (contentLength > 0L) resumeFromByte + contentLength else -1L
                } else {
                    contentLength
                }
                ApkStreamResponse.Success(
                    inputStream = body.byteStream(),
                    contentLength = contentLength,
                    closeable = response,
                    isPartialResumed = isPartialResumed,
                    totalExpectedBytes = totalExpectedBytes
                )
            } catch (e: Exception) {
                ApkStreamResponse.Failure(
                    message = e.message?.takeIf { it.isNotBlank() }
                        ?: "Download interrupted due to a network error.",
                    isRetryable = true
                )
            }
        }

    private fun parseContentRangeTotal(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slashIndex = header.lastIndexOf('/')
        if (slashIndex < 0 || slashIndex == header.lastIndex) return null
        val totalToken = header.substring(slashIndex + 1).trim()
        return totalToken.toLongOrNull()?.takeIf { it > 0L }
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
        val apkAsset: GitHubReleaseAsset,
        val resumableBytes: Long = 0L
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
        val progressPercent: Int,
        val retryAttempt: Int = 0,
        val maxRetries: Int = 0,
        val isResuming: Boolean = false,
        val statusMessage: String? = null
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
        val errorMessage: String,
        val errorKind: UpdateErrorKind = UpdateErrorKind.UNKNOWN,
        val resumableBytes: Long = 0L,
        val retryAttemptsExhausted: Int = 0,
        val canResume: Boolean = false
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
    val notificationFeedbackMessage: String? = null,
    val whatsNewState: WhatsNewCatalogState = WhatsNewCatalogState()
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
            is UpdateCheckStatus.UpdateAvailable ->
                if (s.resumableBytes > 0L) {
                    "New update v${s.release.versionName} ready to resume (${formatFileSizeMb(s.resumableBytes)} saved)."
                } else {
                    "New update v${s.release.versionName} is ready to download."
                }
            is UpdateCheckStatus.NoCompatibleApk -> s.reason
            is UpdateCheckStatus.Downloading ->
                s.statusMessage ?: if (s.isResuming) {
                    "Resuming download (${s.progressPercent}%)..."
                } else {
                    "Downloading update (${s.progressPercent}%)..."
                }
            is UpdateCheckStatus.Verifying -> "Verifying APK checksum, signature, and package compatibility..."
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
    private val notifier: AppUpdateNotifier = AndroidAppUpdateNotifier(context),
    private val availableBytesProvider: (File) -> Long = { dir ->
        try {
            val target = if (dir.exists()) dir else context.cacheDir
            val statBytes = StatFs(target.absolutePath).availableBytes
            if (statBytes > 0L) statBytes else target.usableSpace
        } catch (_: Exception) {
            try {
                dir.usableSpace.takeIf { it > 0L } ?: Long.MAX_VALUE
            } catch (_: Exception) {
                Long.MAX_VALUE
            }
        }
    },
    private val maxAutoRetries: Int = DEFAULT_MAX_AUTO_RETRIES,
    private val retryDelayMs: (Int) -> Long = { attempt -> 800L * attempt.coerceAtLeast(1) }
) {

    companion object {
        const val PREFS_NAME = "prismplay_github_updater_prefs"
        internal const val DEFAULT_MAX_AUTO_RETRIES = 2
        internal const val MIN_FALLBACK_FREE_BYTES = 16L * 1024L * 1024L
        internal const val MIN_STORAGE_HEADROOM_BYTES = 8L * 1024L * 1024L
        private const val STALE_CACHE_MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L
        internal const val KEY_LAST_CHECKED_MS = "last_checked_epoch_ms"
        internal const val KEY_CACHED_RELEASE_JSON = "cached_release_json"
        internal const val KEY_CACHED_ETAG = "cached_release_etag"
        internal const val KEY_RATE_LIMIT_RESET_MS = "rate_limit_reset_epoch_ms"
        internal const val KEY_UPDATE_NOTIFICATIONS_ENABLED = "update_notifications_enabled"
        internal const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
        internal const val KEY_WHATS_NEW_CACHED_JSON = "whats_new_cached_releases_json"
        internal const val KEY_WHATS_NEW_ETAG = "whats_new_releases_etag"
        internal const val KEY_WHATS_NEW_LAST_SYNC_MS = "whats_new_last_sync_ms"
        internal const val KEY_WHATS_NEW_CURRENT_PAGE = "whats_new_current_page"
        internal const val KEY_WHATS_NEW_HAS_MORE = "whats_new_has_more"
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
    private var activeWhatsNewJob: Job? = null
    private var activeDownloadJob: Job? = null
    private var periodicCheckJob: Job? = null
    private var hasPerformedLaunchCheck = false
    private var cachedGitHubReleases: List<GitHubReleaseInfo> = emptyList()

    init {
        cleanupStaleUpdatesCache()
        restoreCachedReleaseStateOnInit()
    }

    private fun updatesCacheDir(): File = File(context.cacheDir, "updates").apply { mkdirs() }

    private fun safeAssetFileName(release: GitHubReleaseInfo, apkAsset: GitHubReleaseAsset): String {
        return apkAsset.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "prismplay-update-${release.versionName}.apk" }
    }

    private fun getResumableBytes(release: GitHubReleaseInfo, apkAsset: GitHubReleaseAsset): Long {
        val partFile = File(File(context.cacheDir, "updates"), "${safeAssetFileName(release, apkAsset)}.part")
        if (!partFile.exists() || !partFile.isFile) return 0L
        val len = partFile.length()
        if (len <= 0L) return 0L
        if (apkAsset.sizeBytes > 0L && len > apkAsset.sizeBytes) {
            partFile.delete()
            return 0L
        }
        return len
    }

    internal fun cleanupStaleUpdatesCache(keepPrefix: String? = null) {
        val dir = File(context.cacheDir, "updates")
        if (!dir.exists() || !dir.isDirectory) return
        val now = clockMs()
        dir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val isKeepMatch = keepPrefix != null && (file.name == keepPrefix || file.name == "$keepPrefix.part")
            if (!isKeepMatch && (now - file.lastModified()) > STALE_CACHE_MAX_AGE_MS) {
                file.delete()
            }
        }
    }

    private fun restoreCachedReleaseStateOnInit() {
        val cachedWhatsNewJson = prefs.getString(KEY_WHATS_NEW_CACHED_JSON, null)
        val cachedPage = prefs.getInt(KEY_WHATS_NEW_CURRENT_PAGE, 0).coerceAtLeast(0)
        val cachedHasMore = prefs.getBoolean(KEY_WHATS_NEW_HAS_MORE, false)
        val cachedSyncMs = prefs.getLong(KEY_WHATS_NEW_LAST_SYNC_MS, 0L)
        val parsedWhatsNew = cachedWhatsNewJson
            ?.let { GitHubReleaseParser.parseReleasesArrayJson(it) }
            ?.releases
            .orEmpty()

        val cachedJson = prefs.getString(KEY_CACHED_RELEASE_JSON, null)
        val release = cachedJson?.let { GitHubReleaseParser.parseReleaseJson(it) }
        val mergedInitialReleases = mergeReleaseLists(
            incoming = if (release != null && !release.isDraft && !release.isPrerelease) listOf(release) else emptyList(),
            existing = parsedWhatsNew,
            prependIncoming = true
        )
        cachedGitHubReleases = mergedInitialReleases

        if (mergedInitialReleases.isNotEmpty()) {
            val mapped = mapVisibleWhatsNewReleases(mergedInitialReleases)
            _uiState.update {
                it.copy(
                    whatsNewState = WhatsNewCatalogState(
                        releases = mapped,
                        isLoading = false,
                        isLoadingMore = false,
                        hasLoadedRemoteOnce = parsedWhatsNew.isNotEmpty(),
                        currentPage = if (parsedWhatsNew.isNotEmpty()) cachedPage.coerceAtLeast(1) else 0,
                        hasMorePages = if (parsedWhatsNew.isNotEmpty()) cachedHasMore else true,
                        lastSyncedEpochMs = cachedSyncMs,
                        source = WhatsNewCatalogSource.CACHED,
                        errorMessage = null
                    )
                )
            }
        }

        if (release == null || release.isDraft || release.isPrerelease) return
        if (SemanticVersion.isNewerVersion(installedVersionName, release.versionName)) {
            val asset = ApkAssetSelector.selectBestApkAsset(release.assets, supportedAbis)
            val status = if (asset != null) {
                UpdateCheckStatus.UpdateAvailable(
                    release = release,
                    apkAsset = asset,
                    resumableBytes = getResumableBytes(release, asset)
                )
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

    private fun mergeReleaseLists(
        incoming: List<GitHubReleaseInfo>,
        existing: List<GitHubReleaseInfo>,
        prependIncoming: Boolean
    ): List<GitHubReleaseInfo> {
        val result = mutableListOf<GitHubReleaseInfo>()
        val seenKeys = mutableSetOf<String>()

        fun keyFor(r: GitHubReleaseInfo): String {
            return SemanticVersion.parseOrNull(r.versionName)?.normalizedDisplay
                ?: r.tagName.lowercase(Locale.US)
        }

        val ordered = if (prependIncoming) incoming + existing else existing + incoming
        for (item in ordered) {
            if (item.isDraft || item.isPrerelease) continue
            val k = keyFor(item)
            if (seenKeys.add(k)) {
                result.add(item)
            }
        }
        return result.sortedWith { a, b ->
            val sa = SemanticVersion.parseOrNull(a.versionName)
            val sb = SemanticVersion.parseOrNull(b.versionName)
            when {
                sa != null && sb != null && sa != sb -> sb.compareTo(sa)
                else -> b.publishedAtIso.compareTo(a.publishedAtIso)
            }
        }
    }

    private fun mapVisibleWhatsNewReleases(releases: List<GitHubReleaseInfo>): List<RecentUpdateRelease> {
        return releases
            .filter { RecentUpdatesCatalog.isVersionAtOrBelowInstalled(it.versionName, installedVersionName) }
            .map { WhatsNewReleaseMapper.fromGitHubRelease(it) }
    }

    private fun mergeLatestReleaseIntoWhatsNew(release: GitHubReleaseInfo) {
        if (release.isDraft || release.isPrerelease) return
        val merged = mergeReleaseLists(
            incoming = listOf(release),
            existing = cachedGitHubReleases,
            prependIncoming = true
        )
        cachedGitHubReleases = merged
        val mapped = mapVisibleWhatsNewReleases(merged)
        _uiState.update { state ->
            state.copy(
                whatsNewState = state.whatsNewState.copy(
                    releases = mapped,
                    source = if (state.whatsNewState.source == WhatsNewCatalogSource.LOCAL_FALLBACK &&
                        mapped.isNotEmpty()
                    ) {
                        WhatsNewCatalogSource.GITHUB_LIVE
                    } else {
                        state.whatsNewState.source
                    }
                )
            )
        }
    }

    fun ensureWhatsNewLoaded() {
        val ws = _uiState.value.whatsNewState
        if (ws.isLoading) return
        val now = clockMs()
        val lastSync = prefs.getLong(KEY_WHATS_NEW_LAST_SYNC_MS, ws.lastSyncedEpochMs)
        val isFreshCache = ws.hasLoadedRemoteOnce &&
            cachedGitHubReleases.isNotEmpty() &&
            lastSync > 0L &&
            (now - lastSync) < AppUpdateConfig.AUTO_CHECK_MIN_INTERVAL_MS
        if (!isFreshCache) {
            refreshWhatsNewCatalog(force = false)
        }
    }

    fun refreshWhatsNewCatalog(force: Boolean = true) {
        val now = clockMs()
        val lastSync = prefs.getLong(KEY_WHATS_NEW_LAST_SYNC_MS, 0L)
        if (!force &&
            cachedGitHubReleases.isNotEmpty() &&
            _uiState.value.whatsNewState.hasLoadedRemoteOnce &&
            lastSync > 0L &&
            (now - lastSync) < AppUpdateConfig.AUTO_CHECK_MIN_INTERVAL_MS
        ) {
            _uiState.update { state ->
                state.copy(
                    whatsNewState = state.whatsNewState.copy(
                        releases = cachedGitHubReleases.map { WhatsNewReleaseMapper.fromGitHubRelease(it) },
                        isLoading = false,
                        source = WhatsNewCatalogSource.CACHED,
                        errorMessage = null
                    )
                )
            }
            return
        }

        activeWhatsNewJob?.cancel()
        activeWhatsNewJob = scope.launch {
            _uiState.update { state ->
                state.copy(
                    whatsNewState = state.whatsNewState.copy(
                        isLoading = true,
                        errorMessage = null
                    )
                )
            }

            val rateLimitResetMs = prefs.getLong(KEY_RATE_LIMIT_RESET_MS, 0L)
            if (rateLimitResetMs > now) {
                val msg = if (cachedGitHubReleases.isNotEmpty()) {
                    "GitHub API rate limit active — showing cached release notes."
                } else {
                    "GitHub API rate limit active — showing offline archive until limit resets."
                }
                _uiState.update { state ->
                    state.copy(
                        whatsNewState = state.whatsNewState.copy(
                            releases = cachedGitHubReleases.map { WhatsNewReleaseMapper.fromGitHubRelease(it) },
                            isLoading = false,
                            source = if (cachedGitHubReleases.isNotEmpty()) {
                                WhatsNewCatalogSource.CACHED
                            } else {
                                WhatsNewCatalogSource.LOCAL_FALLBACK
                            },
                            errorMessage = msg
                        )
                    )
                }
                return@launch
            }

            val cachedEtag = if (force || cachedGitHubReleases.isEmpty()) {
                null
            } else {
                prefs.getString(KEY_WHATS_NEW_ETAG, null)
            }

            val response = transport.fetchLatestReleaseJson(
                apiUrl = AppUpdateConfig.releasesPageApiUrl(
                    page = 1,
                    perPage = AppUpdateConfig.WHATS_NEW_PAGE_SIZE
                ),
                etag = cachedEtag
            )
            val finishedAt = clockMs()

            when (response) {
                is UpdateHttpResponse.Success -> {
                    val parsedPage = GitHubReleaseParser.parseReleasesArrayJson(response.body)
                    if (parsedPage == null) {
                        _uiState.update { state ->
                            state.copy(
                                whatsNewState = state.whatsNewState.copy(
                                    isLoading = false,
                                    source = if (cachedGitHubReleases.isNotEmpty()) {
                                        WhatsNewCatalogSource.CACHED
                                    } else {
                                        WhatsNewCatalogSource.LOCAL_FALLBACK
                                    },
                                    errorMessage = "Could not parse GitHub Releases catalog."
                                )
                            )
                        }
                        return@launch
                    }

                    val existingLatest = _uiState.value.latestRelease
                    val incomingWithLatest = if (existingLatest != null && !existingLatest.isDraft && !existingLatest.isPrerelease) {
                        mergeReleaseLists(
                            incoming = listOf(existingLatest),
                            existing = parsedPage.releases,
                            prependIncoming = true
                        )
                    } else {
                        mergeReleaseLists(
                            incoming = parsedPage.releases,
                            existing = emptyList(),
                            prependIncoming = true
                        )
                    }

                    val hasMore = parsedPage.rawItemCount >= AppUpdateConfig.WHATS_NEW_PAGE_SIZE
                    cachedGitHubReleases = incomingWithLatest
                    prefs.edit()
                        .putString(KEY_WHATS_NEW_CACHED_JSON, GitHubReleaseParser.serializeReleasesToJson(incomingWithLatest))
                        .putString(KEY_WHATS_NEW_ETAG, response.etag)
                        .putLong(KEY_WHATS_NEW_LAST_SYNC_MS, finishedAt)
                        .putInt(KEY_WHATS_NEW_CURRENT_PAGE, 1)
                        .putBoolean(KEY_WHATS_NEW_HAS_MORE, hasMore)
                        .remove(KEY_RATE_LIMIT_RESET_MS)
                        .apply()

                    val mapped = mapVisibleWhatsNewReleases(incomingWithLatest)
                    _uiState.update { state ->
                        state.copy(
                            whatsNewState = WhatsNewCatalogState(
                                releases = mapped,
                                isLoading = false,
                                isLoadingMore = false,
                                hasLoadedRemoteOnce = true,
                                currentPage = 1,
                                hasMorePages = hasMore,
                                lastSyncedEpochMs = finishedAt,
                                source = WhatsNewCatalogSource.GITHUB_LIVE,
                                errorMessage = null
                            )
                        )
                    }
                }

                is UpdateHttpResponse.NotModified -> {
                    prefs.edit().putLong(KEY_WHATS_NEW_LAST_SYNC_MS, finishedAt).apply()
                    val mapped = mapVisibleWhatsNewReleases(cachedGitHubReleases)
                    _uiState.update { state ->
                        state.copy(
                            whatsNewState = state.whatsNewState.copy(
                                releases = mapped,
                                isLoading = false,
                                hasLoadedRemoteOnce = cachedGitHubReleases.isNotEmpty(),
                                lastSyncedEpochMs = finishedAt,
                                source = if (mapped.isNotEmpty()) WhatsNewCatalogSource.GITHUB_LIVE else WhatsNewCatalogSource.LOCAL_FALLBACK,
                                errorMessage = null
                            )
                        )
                    }
                }

                is UpdateHttpResponse.HttpError -> {
                    if (response.isRateLimited && response.rateLimitResetEpochMs != null) {
                        prefs.edit().putLong(KEY_RATE_LIMIT_RESET_MS, response.rateLimitResetEpochMs).apply()
                    }
                    val mapped = mapVisibleWhatsNewReleases(cachedGitHubReleases)
                    _uiState.update { state ->
                        state.copy(
                            whatsNewState = state.whatsNewState.copy(
                                releases = mapped,
                                isLoading = false,
                                source = if (mapped.isNotEmpty()) WhatsNewCatalogSource.CACHED else WhatsNewCatalogSource.LOCAL_FALLBACK,
                                errorMessage = if (mapped.isNotEmpty()) {
                                    "${response.message} Showing cached releases."
                                } else {
                                    "${response.message} Showing offline archive."
                                }
                            )
                        )
                    }
                }

                is UpdateHttpResponse.NetworkError -> {
                    val mapped = mapVisibleWhatsNewReleases(cachedGitHubReleases)
                    _uiState.update { state ->
                        state.copy(
                            whatsNewState = state.whatsNewState.copy(
                                releases = mapped,
                                isLoading = false,
                                source = if (mapped.isNotEmpty()) WhatsNewCatalogSource.CACHED else WhatsNewCatalogSource.LOCAL_FALLBACK,
                                errorMessage = if (mapped.isNotEmpty()) {
                                    "Offline — showing cached GitHub releases."
                                } else {
                                    "Offline — showing archived release notes until connected."
                                }
                            )
                        )
                    }
                }
            }
        }
    }

    fun loadMoreWhatsNewReleases() {
        val currentState = _uiState.value.whatsNewState
        if (currentState.isLoading || currentState.isLoadingMore || !currentState.hasMorePages) return
        val nextPage = currentState.currentPage.coerceAtLeast(1) + 1

        activeWhatsNewJob?.cancel()
        activeWhatsNewJob = scope.launch {
            _uiState.update { state ->
                state.copy(
                    whatsNewState = state.whatsNewState.copy(
                        isLoadingMore = true,
                        errorMessage = null
                    )
                )
            }

            val response = transport.fetchLatestReleaseJson(
                apiUrl = AppUpdateConfig.releasesPageApiUrl(
                    page = nextPage,
                    perPage = AppUpdateConfig.WHATS_NEW_PAGE_SIZE
                ),
                etag = null
            )

            when (response) {
                is UpdateHttpResponse.Success -> {
                    val parsedPage = GitHubReleaseParser.parseReleasesArrayJson(response.body)
                    if (parsedPage == null) {
                        _uiState.update { state ->
                            state.copy(
                                whatsNewState = state.whatsNewState.copy(
                                    isLoadingMore = false,
                                    errorMessage = "Could not parse older releases page."
                                )
                            )
                        }
                        return@launch
                    }

                    val combined = mergeReleaseLists(
                        incoming = parsedPage.releases,
                        existing = cachedGitHubReleases,
                        prependIncoming = false
                    )
                    val hasMore = parsedPage.rawItemCount >= AppUpdateConfig.WHATS_NEW_PAGE_SIZE
                    cachedGitHubReleases = combined
                    prefs.edit()
                        .putString(KEY_WHATS_NEW_CACHED_JSON, GitHubReleaseParser.serializeReleasesToJson(combined))
                        .putInt(KEY_WHATS_NEW_CURRENT_PAGE, nextPage)
                        .putBoolean(KEY_WHATS_NEW_HAS_MORE, hasMore)
                        .apply()

                    val mapped = mapVisibleWhatsNewReleases(combined)
                    _uiState.update { state ->
                        state.copy(
                            whatsNewState = state.whatsNewState.copy(
                                releases = mapped,
                                isLoadingMore = false,
                                hasLoadedRemoteOnce = true,
                                currentPage = nextPage,
                                hasMorePages = hasMore,
                                source = WhatsNewCatalogSource.GITHUB_LIVE,
                                errorMessage = null
                            )
                        )
                    }
                }

                is UpdateHttpResponse.NotModified -> {
                    _uiState.update { state ->
                        state.copy(
                            whatsNewState = state.whatsNewState.copy(
                                isLoadingMore = false,
                                hasMorePages = false
                            )
                        )
                    }
                }

                is UpdateHttpResponse.HttpError -> {
                    _uiState.update { state ->
                        state.copy(
                            whatsNewState = state.whatsNewState.copy(
                                isLoadingMore = false,
                                errorMessage = response.message
                            )
                        )
                    }
                }

                is UpdateHttpResponse.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            whatsNewState = state.whatsNewState.copy(
                                isLoadingMore = false,
                                errorMessage = "Unable to load older releases: ${response.message}"
                            )
                        )
                    }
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

        mergeLatestReleaseIntoWhatsNew(release)

        val isNewer = SemanticVersion.isNewerVersion(
            installedVersion = installedVersionName,
            candidateVersion = release.versionName
        )

        if (!isNewer) {
            notifier.cancelUpdateNotification()
            cleanupStaleUpdatesCache()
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
                    apkAsset = bestApk,
                    resumableBytes = getResumableBytes(release, bestApk)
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
     * Restarts the update download cleanly from byte 0 after deleting any saved partial file.
     */
    fun restartUpdateDownloadFromScratch() {
        val state = _uiState.value
        val release = state.latestRelease
        val asset = state.selectedApkAsset
            ?: release?.let { ApkAssetSelector.selectBestApkAsset(it.assets, supportedAbis) }
        if (release != null && asset != null) {
            val partFile = File(File(context.cacheDir, "updates"), "${safeAssetFileName(release, asset)}.part")
            if (partFile.exists()) partFile.delete()
        }
        startUpdateDownloadAndInstall(forceFreshDownload = true)
    }

    /**
     * Starts or resumes downloading the selected APK asset for the latest release, verifies storage
     * headroom, automatically retries transient drops via HTTP Range resume, verifies SHA-256
     * digest / package / signature, checks installation permission, and launches Android's installer.
     */
    fun startUpdateDownloadAndInstall(forceFreshDownload: Boolean = false) {
        val state = _uiState.value
        val release = state.latestRelease ?: return

        // If the APK was already downloaded and verified, proceed straight to permission check & install
        if (!forceFreshDownload) {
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
        } else if (state.status is UpdateCheckStatus.Downloading || state.status is UpdateCheckStatus.Verifying) {
            return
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
            val updatesDir = updatesCacheDir()
            val safeFileName = safeAssetFileName(release, apkAsset)
            val tempFile = File(updatesDir, "$safeFileName.part")
            val finalApkFile = File(updatesDir, safeFileName)

            cleanupStaleUpdatesCache(keepPrefix = safeFileName)

            if (forceFreshDownload && tempFile.exists()) {
                tempFile.delete()
            }
            // Discard corrupt oversized partial files before resuming
            if (tempFile.exists() && apkAsset.sizeBytes > 0L && tempFile.length() > apkAsset.sizeBytes) {
                tempFile.delete()
            }

            val existingPartBytes = if (tempFile.exists()) tempFile.length() else 0L
            val initialTotalBytes = apkAsset.sizeBytes.coerceAtLeast(existingPartBytes)
            val initialPercent = if (initialTotalBytes > 0L) {
                ((existingPartBytes * 100L) / initialTotalBytes).toInt().coerceIn(0, 100)
            } else {
                0
            }

            // Storage pre-flight check before touching the network
            val availableBytes = withContext(ioDispatcher) { availableBytesProvider(updatesDir) }
            val remainingBytes = if (apkAsset.sizeBytes > 0L) {
                (apkAsset.sizeBytes - existingPartBytes).coerceAtLeast(0L)
            } else {
                MIN_FALLBACK_FREE_BYTES
            }
            val headroomBytes = if (apkAsset.sizeBytes > 0L) {
                maxOf(MIN_STORAGE_HEADROOM_BYTES, remainingBytes / 10L)
            } else {
                0L
            }
            val requiredBytes = remainingBytes + headroomBytes
            if (availableBytes < requiredBytes) {
                _uiState.update {
                    it.copy(
                        selectedApkAsset = apkAsset,
                        status = UpdateCheckStatus.DownloadOrVerifyFailed(
                            release = release,
                            apkAsset = apkAsset,
                            errorMessage = "Need at least ${formatFileSizeMb(requiredBytes)} free storage to download this update (${formatFileSizeMb(availableBytes.coerceAtLeast(0L))} available). Free up space and tap Retry.",
                            errorKind = UpdateErrorKind.LOW_STORAGE,
                            resumableBytes = existingPartBytes,
                            canResume = existingPartBytes > 0L
                        ),
                        showUpdatePromptDialog = true
                    )
                }
                AppLogger.warn(
                    category = LogCategory.SYSTEM,
                    component = "AppUpdateManager",
                    message = "Skipped APK download due to low storage (available=$availableBytes, required=$requiredBytes)"
                )
                return@launch
            }

            _uiState.update {
                it.copy(
                    selectedApkAsset = apkAsset,
                    status = UpdateCheckStatus.Downloading(
                        release = release,
                        apkAsset = apkAsset,
                        bytesDownloaded = existingPartBytes,
                        totalBytes = initialTotalBytes,
                        progressPercent = initialPercent,
                        retryAttempt = 0,
                        maxRetries = maxAutoRetries,
                        isResuming = existingPartBytes > 0L,
                        statusMessage = if (existingPartBytes > 0L) {
                            "Resuming from ${formatFileSizeMb(existingPartBytes)}..."
                        } else {
                            null
                        }
                    ),
                    showUpdatePromptDialog = true
                )
            }

            val outcome = withContext(ioDispatcher) {
                downloadApkWithResumeAndRetry(
                    release = release,
                    apkAsset = apkAsset,
                    tempFile = tempFile,
                    finalApkFile = finalApkFile
                )
            }

            when (outcome) {
                is DownloadAttemptOutcome.Success -> {
                    _uiState.update {
                        it.copy(
                            status = UpdateCheckStatus.Verifying(
                                release = release,
                                apkAsset = apkAsset
                            )
                        )
                    }

                    val verification = withContext(ioDispatcher) {
                        apkVerifier.verifyDownloadedApk(outcome.apkFile, apkAsset.sha256Digest)
                    }

                    when (verification) {
                        is ApkVerificationResult.Invalid -> {
                            outcome.apkFile.delete()
                            tempFile.delete()
                            _uiState.update {
                                it.copy(
                                    status = UpdateCheckStatus.DownloadOrVerifyFailed(
                                        release = release,
                                        apkAsset = apkAsset,
                                        errorMessage = verification.reason,
                                        errorKind = verification.errorKind,
                                        resumableBytes = 0L,
                                        canResume = false
                                    )
                                )
                            }
                            AppLogger.error(
                                category = LogCategory.SYSTEM,
                                component = "AppUpdateManager",
                                message = "APK verification failed (${verification.errorKind}): ${verification.reason}"
                            )
                        }

                        is ApkVerificationResult.Valid -> {
                            // Clean up any older APK or partial files in cacheDir/updates
                            withContext(ioDispatcher) {
                                updatesDir.listFiles()?.forEach { f ->
                                    if (f.absolutePath != outcome.apkFile.absolutePath) {
                                        f.delete()
                                    }
                                }
                            }
                            proceedToInstallVerifiedApk(
                                release = release,
                                apkAsset = apkAsset,
                                apkFile = outcome.apkFile
                            )
                        }
                    }
                }

                is DownloadAttemptOutcome.Failure -> {
                    val savedBytes = if (outcome.keepPartial && tempFile.exists()) tempFile.length() else 0L
                    _uiState.update {
                        it.copy(
                            status = UpdateCheckStatus.DownloadOrVerifyFailed(
                                release = release,
                                apkAsset = apkAsset,
                                errorMessage = outcome.message,
                                errorKind = outcome.errorKind,
                                resumableBytes = savedBytes,
                                retryAttemptsExhausted = outcome.retriesUsed,
                                canResume = savedBytes > 0L
                            )
                        )
                    }
                    AppLogger.warn(
                        category = LogCategory.NETWORK,
                        component = "AppUpdateManager",
                        message = "APK download failed (${outcome.errorKind}, saved=$savedBytes, retries=${outcome.retriesUsed}): ${outcome.message}"
                    )
                }
            }
        }
    }

    private sealed class DownloadAttemptOutcome {
        data class Success(val apkFile: File) : DownloadAttemptOutcome()
        data class Failure(
            val message: String,
            val errorKind: UpdateErrorKind,
            val keepPartial: Boolean,
            val retriesUsed: Int
        ) : DownloadAttemptOutcome()
    }

    private suspend fun downloadApkWithResumeAndRetry(
        release: GitHubReleaseInfo,
        apkAsset: GitHubReleaseAsset,
        tempFile: File,
        finalApkFile: File
    ): DownloadAttemptOutcome {
        var attempt = 0
        var rangeResetRetried = false
        var lastErrorMessage = "Download failed. Please check your connection and retry."
        var lastErrorKind = UpdateErrorKind.NETWORK
        var keepPartial = true

        while (attempt <= maxAutoRetries) {
            val resumeOffset = if (tempFile.exists() && tempFile.length() > 0L) tempFile.length() else 0L

            if (attempt > 0) {
                val delayMs = retryDelayMs(attempt).coerceAtLeast(0L)
                _uiState.update { current ->
                    val totalBytes = apkAsset.sizeBytes.coerceAtLeast(resumeOffset)
                    val percent = if (totalBytes > 0L) {
                        ((resumeOffset * 100L) / totalBytes).toInt().coerceIn(0, 100)
                    } else {
                        0
                    }
                    current.copy(
                        status = UpdateCheckStatus.Downloading(
                            release = release,
                            apkAsset = apkAsset,
                            bytesDownloaded = resumeOffset,
                            totalBytes = totalBytes,
                            progressPercent = percent,
                            retryAttempt = attempt,
                            maxRetries = maxAutoRetries,
                            isResuming = resumeOffset > 0L,
                            statusMessage = if (resumeOffset > 0L) {
                                "Reconnecting ($attempt/$maxAutoRetries) • resuming from ${formatFileSizeMb(resumeOffset)}..."
                            } else {
                                "Reconnecting ($attempt/$maxAutoRetries)..."
                            }
                        )
                    )
                }
                if (delayMs > 0L) {
                    delay(delayMs)
                }
            }

            try {
                when (val streamResp = transport.openApkDownloadStream(apkAsset.downloadUrl, resumeOffset)) {
                    is ApkStreamResponse.RangeNotSatisfiable -> {
                        if (tempFile.exists()) tempFile.delete()
                        if (!rangeResetRetried) {
                            rangeResetRetried = true
                            continue
                        }
                        return DownloadAttemptOutcome.Failure(
                            message = "Server rejected the saved partial download. Please retry to start fresh.",
                            errorKind = UpdateErrorKind.NETWORK,
                            keepPartial = false,
                            retriesUsed = attempt
                        )
                    }

                    is ApkStreamResponse.Failure -> {
                        lastErrorMessage = streamResp.message
                        lastErrorKind = UpdateErrorKind.NETWORK
                        if (!streamResp.isRetryable || attempt >= maxAutoRetries) {
                            return DownloadAttemptOutcome.Failure(
                                message = streamResp.message,
                                errorKind = lastErrorKind,
                                keepPartial = tempFile.exists() && tempFile.length() > 0L,
                                retriesUsed = attempt
                            )
                        }
                        attempt++
                    }

                    is ApkStreamResponse.Success -> {
                        val isResumed = resumeOffset > 0L && streamResp.isPartialResumed
                        var bytesReadTotal = if (isResumed) resumeOffset else 0L
                        val expectedBytes = when {
                            streamResp.totalExpectedBytes > 0L -> streamResp.totalExpectedBytes
                            apkAsset.sizeBytes > 0L -> apkAsset.sizeBytes
                            !isResumed && streamResp.contentLength > 0L -> streamResp.contentLength
                            isResumed && streamResp.contentLength > 0L -> resumeOffset + streamResp.contentLength
                            else -> 0L
                        }

                        var streamError: Exception? = null
                        try {
                            streamResp.closeable.use {
                                streamResp.inputStream.use { input ->
                                    FileOutputStream(tempFile, isResumed).use { output ->
                                        val buffer = ByteArray(16 * 1024)
                                        var lastEmittedPercent = -1

                                        while (true) {
                                            if (!kotlinx.coroutines.currentCoroutineContext().isActive) {
                                                throw CancellationException("Download canceled")
                                            }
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
                                                            progressPercent = percent,
                                                            retryAttempt = attempt,
                                                            maxRetries = maxAutoRetries,
                                                            isResuming = isResumed
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                        output.flush()
                                    }
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            streamError = e
                        }

                        if (streamError != null) {
                            val isSpaceError = isOutOfSpaceError(streamError)
                            lastErrorKind = if (isSpaceError) UpdateErrorKind.LOW_STORAGE else UpdateErrorKind.NETWORK
                            lastErrorMessage = if (isSpaceError) {
                                "Storage ran out while saving the update APK. Free up space and tap Resume."
                            } else {
                                streamError.message?.takeIf { it.isNotBlank() }
                                    ?: "Connection dropped during download."
                            }
                            if (isSpaceError || attempt >= maxAutoRetries) {
                                return DownloadAttemptOutcome.Failure(
                                    message = lastErrorMessage,
                                    errorKind = lastErrorKind,
                                    keepPartial = tempFile.exists() && tempFile.length() > 0L,
                                    retriesUsed = attempt
                                )
                            }
                            attempt++
                            continue
                        }

                        // Detect truncated streams that ended cleanly (EOF) before expected byte count
                        if (expectedBytes > 0L && bytesReadTotal < expectedBytes) {
                            lastErrorKind = UpdateErrorKind.NETWORK
                            lastErrorMessage = "Download ended early (${formatFileSizeMb(bytesReadTotal)} of ${formatFileSizeMb(expectedBytes)}). Tap Resume to finish."
                            if (attempt >= maxAutoRetries) {
                                return DownloadAttemptOutcome.Failure(
                                    message = lastErrorMessage,
                                    errorKind = lastErrorKind,
                                    keepPartial = true,
                                    retriesUsed = attempt
                                )
                            }
                            attempt++
                            continue
                        }

                        // If already fully downloaded from a resume check, avoid deleting valid content
                        if (finalApkFile.exists()) finalApkFile.delete()
                        if (!tempFile.renameTo(finalApkFile)) {
                            tempFile.copyTo(finalApkFile, overwrite = true)
                            tempFile.delete()
                        }
                        return DownloadAttemptOutcome.Success(finalApkFile)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val isSpaceError = isOutOfSpaceError(e)
                lastErrorKind = if (isSpaceError) UpdateErrorKind.LOW_STORAGE else UpdateErrorKind.NETWORK
                lastErrorMessage = e.message?.takeIf { it.isNotBlank() }
                    ?: "Download interrupted. Please check your connection and retry."
                keepPartial = tempFile.exists() && tempFile.length() > 0L
                if (isSpaceError || attempt >= maxAutoRetries) {
                    return DownloadAttemptOutcome.Failure(
                        message = lastErrorMessage,
                        errorKind = lastErrorKind,
                        keepPartial = keepPartial,
                        retriesUsed = attempt
                    )
                }
                attempt++
            }
        }

        return DownloadAttemptOutcome.Failure(
            message = lastErrorMessage,
            errorKind = lastErrorKind,
            keepPartial = keepPartial && tempFile.exists() && tempFile.length() > 0L,
            retriesUsed = maxAutoRetries
        )
    }

    private fun isOutOfSpaceError(error: Throwable): Boolean {
        val msg = error.message.orEmpty().lowercase(Locale.US)
        return msg.contains("enospc") || msg.contains("no space left") || msg.contains("disk full")
    }

    fun cancelActiveDownload(discardPartial: Boolean = false) {
        val current = _uiState.value
        val release = current.latestRelease
        val asset = current.selectedApkAsset
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        if (release != null && asset != null) {
            if (discardPartial) {
                val partFile = File(File(context.cacheDir, "updates"), "${safeAssetFileName(release, asset)}.part")
                if (partFile.exists()) partFile.delete()
            }
            val savedBytes = if (discardPartial) 0L else getResumableBytes(release, asset)
            _uiState.update {
                it.copy(
                    status = UpdateCheckStatus.UpdateAvailable(
                        release = release,
                        apkAsset = asset,
                        resumableBytes = savedBytes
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
                        errorMessage = "Unable to launch Android's package installer on this device.",
                        errorKind = UpdateErrorKind.INSTALLER_FAILED,
                        resumableBytes = 0L,
                        canResume = false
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
        activeWhatsNewJob?.cancel()
        activeWhatsNewJob = null
        activeDownloadJob?.cancel()
        activeDownloadJob = null
    }
}
