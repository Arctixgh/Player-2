package com.prismplay.updater

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.prismplay.MainActivity
import com.prismplay.R

/**
 * Abstraction for posting and cancelling Android system notifications for new app updates.
 */
interface AppUpdateNotifier {
    /**
     * Posts a system notification informing the user about [release] with a direct action to update.
     * Returns true if the notification was posted, or false if permission/system state prevented it.
     */
    fun notifyUpdateAvailable(release: GitHubReleaseInfo, hasCompatibleApk: Boolean): Boolean

    /**
     * Cancels any active app update notification.
     */
    fun cancelUpdateNotification()

    companion object {
        // v2 channel upgrades importance to HIGH so Android 13-15 and Samsung One UI display heads-up alerts
        const val CHANNEL_ID = "prismplay_app_updates_v2"
        const val LEGACY_CHANNEL_ID = "prismplay_app_updates"
        const val CHANNEL_NAME = "App Updates"
        const val NOTIFICATION_ID = 4201

        const val ACTION_OPEN_APP_UPDATE = "com.prismplay.ACTION_OPEN_APP_UPDATE"
        const val EXTRA_UPDATE_ACTION = "extra_update_action"
        const val UPDATE_ACTION_OPEN_DIALOG = "open_dialog"
        const val UPDATE_ACTION_DOWNLOAD_NOW = "download_now"
    }
}

/**
 * Production Android implementation backed by [NotificationManager] and [NotificationCompat].
 */
class AndroidAppUpdateNotifier(
    private val context: Context
) : AppUpdateNotifier {

    companion object {
        fun hasRuntimeNotificationPermission(context: Context): Boolean {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        }

        fun areNotificationsAllowed(context: Context): Boolean {
            if (!hasRuntimeNotificationPermission(context)) return false
            return try {
                NotificationManagerCompat.from(context).areNotificationsEnabled()
            } catch (_: Throwable) {
                true
            }
        }

        fun openAppNotificationSettings(context: Context): Boolean {
            return try {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(intent)
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    override fun notifyUpdateAvailable(release: GitHubReleaseInfo, hasCompatibleApk: Boolean): Boolean {
        if (!areNotificationsAllowed(context)) {
            return false
        }

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false

        ensureChannel(notificationManager)

        val openDialogIntent = Intent(context, MainActivity::class.java).apply {
            action = AppUpdateNotifier.ACTION_OPEN_APP_UPDATE
            putExtra(AppUpdateNotifier.EXTRA_UPDATE_ACTION, AppUpdateNotifier.UPDATE_ACTION_OPEN_DIALOG)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openDialogPendingIntent = PendingIntent.getActivity(
            context,
            42010,
            openDialogIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val primaryActionPendingIntent = if (hasCompatibleApk) {
            val downloadIntent = Intent(context, MainActivity::class.java).apply {
                action = AppUpdateNotifier.ACTION_OPEN_APP_UPDATE
                putExtra(AppUpdateNotifier.EXTRA_UPDATE_ACTION, AppUpdateNotifier.UPDATE_ACTION_DOWNLOAD_NOW)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            PendingIntent.getActivity(
                context,
                42011,
                downloadIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            val browserIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(release.htmlUrl.ifBlank { AppUpdateConfig.RELEASES_PAGE_URL })
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            PendingIntent.getActivity(
                context,
                42012,
                browserIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val shortSummary = if (hasCompatibleApk) {
            "New version v${release.versionName} is ready to download and install."
        } else {
            "New version v${release.versionName} is available on GitHub Releases."
        }

        val expandedBody = buildString {
            append(shortSummary)
            val cleanedNotes = release.changelog.trim()
            if (cleanedNotes.isNotBlank()) {
                append("\n\n")
                append(cleanedNotes.take(240))
                if (cleanedNotes.length > 240) append("…")
            }
        }

        val notification = NotificationCompat.Builder(context, AppUpdateNotifier.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_prism_play)
            .setContentTitle("PrismPlay v${release.versionName} Available")
            .setContentText(shortSummary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(openDialogPendingIntent)
            .addAction(
                R.drawable.ic_stat_prism_play,
                if (hasCompatibleApk) "Update Now" else "View Release",
                primaryActionPendingIntent
            )
            .addAction(
                0,
                "Details",
                openDialogPendingIntent
            )
            .build()

        return try {
            notificationManager.notify(AppUpdateNotifier.NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun cancelUpdateNotification() {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        try {
            notificationManager.cancel(AppUpdateNotifier.NOTIFICATION_ID)
        } catch (_: Throwable) {
        }
    }

    private fun ensureChannel(notificationManager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                if (notificationManager.getNotificationChannel(AppUpdateNotifier.LEGACY_CHANNEL_ID) != null) {
                    notificationManager.deleteNotificationChannel(AppUpdateNotifier.LEGACY_CHANNEL_ID)
                }
            } catch (_: Throwable) {
            }
            val existing = notificationManager.getNotificationChannel(AppUpdateNotifier.CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    AppUpdateNotifier.CHANNEL_ID,
                    AppUpdateNotifier.CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifies you automatically when a new version of PrismPlay is released."
                    enableVibration(true)
                    setShowBadge(true)
                }
                notificationManager.createNotificationChannel(channel)
            }
        }
    }
}
