package com.prismplay.updater

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import com.prismplay.BuildConfig
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Outcome of a background update check cycle.
 */
sealed class BackgroundUpdateCheckOutcome {
    data object NotificationsDisabled : BackgroundUpdateCheckOutcome()
    data object RateLimited : BackgroundUpdateCheckOutcome()
    data object UpToDate : BackgroundUpdateCheckOutcome()
    data class AlreadyNotified(val versionName: String) : BackgroundUpdateCheckOutcome()
    data class Notified(val versionName: String) : BackgroundUpdateCheckOutcome()
    data class NotificationBlockedBySystem(val versionName: String) : BackgroundUpdateCheckOutcome()
    data class Failed(val reason: String) : BackgroundUpdateCheckOutcome()
}

/**
 * Pure, testable background update evaluator used by [AppUpdateBackgroundJobService].
 * Checks GitHub Releases using ETag conditional requests (HTTP 304 uses zero rate limit)
 * and immediately sends a system notification whenever a newer version is published.
 */
object AppUpdateBackgroundEvaluator {

    suspend fun checkAndNotify(
        prefs: SharedPreferences,
        transport: GitHubUpdateTransport,
        notifier: AppUpdateNotifier,
        installedVersionName: String = BuildConfig.VERSION_NAME,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList() ?: listOf("arm64-v8a", "armeabi-v7a"),
        nowMs: Long = System.currentTimeMillis()
    ): BackgroundUpdateCheckOutcome {
        val notificationsEnabled = prefs.getBoolean(AppUpdateManager.KEY_UPDATE_NOTIFICATIONS_ENABLED, true)
        if (!notificationsEnabled) {
            return BackgroundUpdateCheckOutcome.NotificationsDisabled
        }

        val rateLimitResetMs = prefs.getLong(AppUpdateManager.KEY_RATE_LIMIT_RESET_MS, 0L)
        if (rateLimitResetMs > nowMs) {
            return BackgroundUpdateCheckOutcome.RateLimited
        }

        val cachedJson = prefs.getString(AppUpdateManager.KEY_CACHED_RELEASE_JSON, null)
        val hasValidCache = cachedJson?.let { GitHubReleaseParser.parseReleaseJson(it) } != null
        val cachedEtag = if (hasValidCache) prefs.getString(AppUpdateManager.KEY_CACHED_ETAG, null) else null

        val release: GitHubReleaseInfo? = when (
            val response = transport.fetchLatestReleaseJson(
                apiUrl = AppUpdateConfig.LATEST_RELEASE_API_URL,
                etag = cachedEtag
            )
        ) {
            is UpdateHttpResponse.Success -> {
                val parsed = GitHubReleaseParser.parseReleaseJson(response.body)
                    ?: return BackgroundUpdateCheckOutcome.Failed("Could not parse GitHub release JSON")
                prefs.edit()
                    .putLong(AppUpdateManager.KEY_LAST_CHECKED_MS, nowMs)
                    .putString(AppUpdateManager.KEY_CACHED_RELEASE_JSON, response.body)
                    .putString(AppUpdateManager.KEY_CACHED_ETAG, response.etag)
                    .remove(AppUpdateManager.KEY_RATE_LIMIT_RESET_MS)
                    .apply()
                parsed
            }

            is UpdateHttpResponse.NotModified -> {
                prefs.edit().putLong(AppUpdateManager.KEY_LAST_CHECKED_MS, nowMs).apply()
                cachedJson?.let { GitHubReleaseParser.parseReleaseJson(it) }
            }

            is UpdateHttpResponse.HttpError -> {
                if (response.isRateLimited && response.rateLimitResetEpochMs != null) {
                    prefs.edit().putLong(AppUpdateManager.KEY_RATE_LIMIT_RESET_MS, response.rateLimitResetEpochMs).apply()
                }
                return if (response.isRateLimited) {
                    BackgroundUpdateCheckOutcome.RateLimited
                } else {
                    BackgroundUpdateCheckOutcome.Failed(response.message)
                }
            }

            is UpdateHttpResponse.NetworkError -> {
                return BackgroundUpdateCheckOutcome.Failed(response.message)
            }
        }

        if (release == null || release.isDraft || release.isPrerelease) {
            return BackgroundUpdateCheckOutcome.UpToDate
        }

        if (!SemanticVersion.isNewerVersion(installedVersionName, release.versionName)) {
            notifier.cancelUpdateNotification()
            return BackgroundUpdateCheckOutcome.UpToDate
        }

        val lastNotified = prefs.getString(AppUpdateManager.KEY_LAST_NOTIFIED_VERSION, null)
        val alreadyNotified = !lastNotified.isNullOrBlank() &&
            !SemanticVersion.isNewerVersion(lastNotified, release.versionName)
        if (alreadyNotified) {
            return BackgroundUpdateCheckOutcome.AlreadyNotified(release.versionName)
        }

        val hasCompatibleApk = ApkAssetSelector.selectBestApkAsset(release.assets, supportedAbis) != null
        val posted = notifier.notifyUpdateAvailable(release = release, hasCompatibleApk = hasCompatibleApk)
        return if (posted) {
            prefs.edit().putString(AppUpdateManager.KEY_LAST_NOTIFIED_VERSION, release.versionName).apply()
            BackgroundUpdateCheckOutcome.Notified(release.versionName)
        } else {
            BackgroundUpdateCheckOutcome.NotificationBlockedBySystem(release.versionName)
        }
    }
}

/**
 * Schedules or cancels the periodic Android [JobScheduler] background update checker.
 * Uses Android's minimum periodic interval (15 minutes) with network constraint so newly published
 * GitHub releases automatically trigger a notification even when PrismPlay is closed.
 */
object AppUpdateBackgroundScheduler {
    const val JOB_ID = 42019
    private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1000L // Android JobScheduler minimum periodic interval
    private const val FLEX_INTERVAL_MS = 5L * 60L * 1000L

    fun syncWithPreferences(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(
            AppUpdateManager.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        val enabled = prefs.getBoolean(AppUpdateManager.KEY_UPDATE_NOTIFICATIONS_ENABLED, true)
        syncSchedule(context, enabled)
    }

    fun syncSchedule(context: Context, enabled: Boolean) {
        if (enabled) {
            schedule(context)
        } else {
            cancel(context)
        }
    }

    fun schedule(context: Context): Boolean {
        val appContext = context.applicationContext
        val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return false

        // Avoid rescheduling if an identical periodic job is already pending
        val existing = scheduler.allPendingJobs.firstOrNull { it.id == JOB_ID }
        if (existing != null) {
            return true
        }

        val component = ComponentName(appContext, AppUpdateBackgroundJobService::class.java)
        val builder = JobInfo.Builder(JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .setPeriodic(PERIODIC_INTERVAL_MS, FLEX_INTERVAL_MS)

        return try {
            scheduler.schedule(builder.build()) == JobScheduler.RESULT_SUCCESS
        } catch (_: Throwable) {
            // Fallback without setPersisted if a device restricts boot persistence
            try {
                val fallback = JobInfo.Builder(JOB_ID, component)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(PERIODIC_INTERVAL_MS, FLEX_INTERVAL_MS)
                    .build()
                scheduler.schedule(fallback) == JobScheduler.RESULT_SUCCESS
            } catch (_: Throwable) {
                false
            }
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        try {
            scheduler.cancel(JOB_ID)
        } catch (_: Throwable) {
        }
    }
}

/**
 * Android [JobService] that periodically checks GitHub Releases in the background and sends a
 * system notification when a newer release is available.
 */
class AppUpdateBackgroundJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val appContext = applicationContext
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            try {
                val prefs = appContext.getSharedPreferences(
                    AppUpdateManager.PREFS_NAME,
                    Context.MODE_PRIVATE
                )
                val outcome = AppUpdateBackgroundEvaluator.checkAndNotify(
                    prefs = prefs,
                    transport = OkHttpGitHubUpdateTransport(),
                    notifier = AndroidAppUpdateNotifier(appContext)
                )
                if (outcome is BackgroundUpdateCheckOutcome.Notified) {
                    AppLogger.info(
                        category = LogCategory.SYSTEM,
                        component = "AppUpdateBackgroundJob",
                        message = "Background update check notified user about v${outcome.versionName}"
                    )
                }
            } catch (t: Throwable) {
                AppLogger.warn(
                    category = LogCategory.NETWORK,
                    component = "AppUpdateBackgroundJob",
                    message = "Background update check failed: ${t.message}"
                )
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}

/**
 * Re-registers the background update checker after device reboot or app update.
 */
class AppUpdateBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            AppUpdateBackgroundScheduler.syncWithPreferences(ctx)
        }
    }
}
