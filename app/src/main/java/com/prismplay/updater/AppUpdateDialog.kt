package com.prismplay.updater

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismDialog
import com.prismplay.ui.components.PrismDivider
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismTheme
import java.util.Locale

@Composable
fun AppUpdateNotificationDialog(
    updateState: AppUpdateUiState,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
    onRetryDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onOpenGitHubRelease: () -> Unit,
    onRestartFreshDownload: () -> Unit = onRetryDownload
) {
    val release = updateState.latestRelease ?: return
    val colors = PrismTheme.colors
    val status = updateState.status
    val isDownloading = status is UpdateCheckStatus.Downloading
    val isVerifying = status is UpdateCheckStatus.Verifying

    PrismDialog(
        onDismissRequest = {
            if (!isDownloading && !isVerifying) {
                onLater()
            }
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactHeight = maxHeight < 480.dp
            val scrollState = rememberScrollState()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_update_notification_dialog"),
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 10.dp else 12.dp)
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isCompactHeight) 36.dp else 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, colors.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_system_update),
                            contentDescription = "Update Available",
                            tint = colors.accent,
                            modifier = Modifier.size(if (isCompactHeight) 18.dp else 22.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Update Available",
                                color = colors.textPrimary,
                                style = if (isCompactHeight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            PrismBadge(
                                text = "v${release.versionName}",
                                color = colors.accent,
                                containerColor = colors.accentSoft,
                                modifier = Modifier.testTag("update_dialog_new_version")
                            )
                        }
                        Text(
                            text = release.title,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Scrollable body keeps header and primary actions accessible in landscape
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 8.dp else 12.dp)
                ) {
                    // Compact Status / Progress / Resume / Error Card (top-priority for immediate visibility)
                    UpdateStatusCompactCard(
                        status = status,
                        onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
                        onOpenGitHubRelease = onOpenGitHubRelease,
                        onRestartFresh = onRestartFreshDownload,
                        showInlineRetry = false,
                        useDialogTags = true
                    )

                    // Version & Release Date Metadata Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceSubtle)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = if (isCompactHeight) 8.dp else 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "INSTALLED",
                                color = colors.textMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                            Text(
                                text = "v${updateState.installedVersionName}",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier.testTag("update_dialog_installed_version")
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "NEW RELEASE",
                                color = colors.textMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                            Text(
                                text = "v${release.versionName}",
                                color = colors.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "RELEASE DATE",
                                color = colors.textMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                            Text(
                                text = release.formattedReleaseDate,
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier.testTag("update_dialog_release_date")
                            )
                        }
                    }

                    // Selected APK Asset summary
                    updateState.selectedApkAsset?.let { asset ->
                        val archLabel = remember(asset.name) {
                            ApkAssetSelector.describeAssetArchitecture(asset.name)
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PrismBadge(
                                    text = "Device ABI: $archLabel",
                                    color = colors.textSecondary,
                                    containerColor = colors.surfaceSubtle,
                                    modifier = Modifier.testTag("update_dialog_asset_abi")
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!asset.sha256Digest.isNullOrBlank()) {
                                        PrismBadge(
                                            text = "SHA-256",
                                            color = colors.success,
                                            containerColor = colors.successSoft
                                        )
                                    }
                                    if (asset.sizeBytes > 0L) {
                                        Text(
                                            text = formatFileSizeMb(asset.sizeBytes),
                                            color = colors.textSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    }
                                }
                            }
                            Text(
                                text = asset.name,
                                color = colors.textMuted,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Release Changelog Box
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "WHAT'S NEW IN THIS RELEASE",
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            letterSpacing = 0.6.sp
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = if (isCompactHeight) 56.dp else 72.dp, max = if (isCompactHeight) 96.dp else 156.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceSubtle)
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(if (isCompactHeight) 10.dp else 12.dp)
                        ) {
                            Text(
                                text = release.changelog,
                                color = colors.textPrimary,
                                fontSize = if (isCompactHeight) 12.sp else 13.sp,
                                lineHeight = if (isCompactHeight) 17.sp else 19.sp,
                                fontFamily = PlusJakartaFontFamily,
                                modifier = Modifier.testTag("update_dialog_changelog")
                            )
                        }
                    }
                }

                // Action Buttons Row (pinned below scroll area)
                when (status) {
                    is UpdateCheckStatus.Downloading -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PrismButton(
                                text = "Pause / Cancel",
                                style = PrismButtonStyle.TONAL,
                                onClick = onCancelDownload,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_dialog_cancel_download_button")
                            )
                        }
                    }

                    is UpdateCheckStatus.DownloadOrVerifyFailed -> {
                        if (isCompactHeight) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PrismButton(
                                    text = "Later",
                                    style = PrismButtonStyle.TONAL,
                                    onClick = onLater,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(0.75f)
                                        .testTag("update_dialog_later_button")
                                )
                                PrismButton(
                                    text = "GitHub",
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_open_in_new),
                                    style = PrismButtonStyle.TONAL,
                                    onClick = onOpenGitHubRelease,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .testTag("update_dialog_open_github_button")
                                )
                                PrismButton(
                                    text = if (status.canResume) "Resume" else "Retry",
                                    icon = Icons.Default.Refresh,
                                    style = PrismButtonStyle.PRIMARY,
                                    onClick = onRetryDownload,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .testTag("update_dialog_retry_button")
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    PrismButton(
                                        text = "Later",
                                        style = PrismButtonStyle.TONAL,
                                        onClick = onLater,
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .testTag("update_dialog_later_button")
                                    )
                                    PrismButton(
                                        text = if (status.canResume) "Resume" else "Retry",
                                        icon = Icons.Default.Refresh,
                                        style = PrismButtonStyle.PRIMARY,
                                        onClick = onRetryDownload,
                                        modifier = Modifier
                                            .weight(1.15f)
                                            .testTag("update_dialog_retry_button")
                                    )
                                }
                                PrismButton(
                                    text = "Open GitHub Release Page",
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_open_in_new),
                                    style = PrismButtonStyle.TONAL,
                                    onClick = onOpenGitHubRelease,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("update_dialog_open_github_button")
                                )
                            }
                        }
                    }

                    is UpdateCheckStatus.NoCompatibleApk -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PrismButton(
                                text = "Later",
                                style = PrismButtonStyle.TONAL,
                                onClick = onLater,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_dialog_later_button")
                            )
                        }
                    }

                    else -> {
                        val primaryButtonLabel = when (status) {
                            is UpdateCheckStatus.ReadyToInstall -> "Install Now"
                            is UpdateCheckStatus.PermissionRequired -> "Install Update"
                            is UpdateCheckStatus.UpdateAvailable ->
                                if (status.resumableBytes > 0L) "Resume Update" else "Update Now"
                            else -> "Update Now"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PrismButton(
                                text = "Later",
                                style = PrismButtonStyle.TONAL,
                                enabled = !isVerifying,
                                onClick = onLater,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(0.75f)
                                    .testTag("update_dialog_later_button")
                            )
                            PrismButton(
                                text = primaryButtonLabel,
                                icon = ImageVector.vectorResource(R.drawable.ic_m_cloud_download),
                                style = PrismButtonStyle.PRIMARY,
                                enabled = !isVerifying,
                                onClick = onUpdateNow,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .testTag("update_dialog_update_now_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun UpdateStatusCompactCard(
    status: UpdateCheckStatus,
    onRetry: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    onOpenInstallPermissionSettings: (() -> Unit)? = null,
    onOpenGitHubRelease: (() -> Unit)? = null,
    onRestartFresh: (() -> Unit)? = null,
    showInlineRetry: Boolean = true,
    useDialogTags: Boolean = false
) {
    val colors = PrismTheme.colors

    when (status) {
        is UpdateCheckStatus.Downloading -> {
            val animatedProgress by animateFloatAsState(
                targetValue = (status.progressPercent / 100f).coerceIn(0f, 1f),
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "update_download_progress"
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accentSoft)
                    .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
                    .testTag(if (useDialogTags) "update_dialog_status_card" else "settings_update_status_card"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = when {
                                status.retryAttempt > 0 -> "Reconnecting..."
                                status.isResuming -> "Resuming APK..."
                                else -> "Downloading APK..."
                            },
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (status.retryAttempt > 0 && status.maxRetries > 0) {
                            PrismBadge(
                                text = "RETRY ${status.retryAttempt}/${status.maxRetries}",
                                color = colors.warning,
                                containerColor = colors.warningSoft
                            )
                        } else if (status.isResuming) {
                            PrismBadge(
                                text = "RESUMED",
                                color = colors.accent,
                                containerColor = colors.surfaceContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${status.progressPercent}%",
                        color = colors.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        modifier = Modifier.testTag(
                            if (useDialogTags) "update_dialog_progress_text" else "settings_update_progress_text"
                        )
                    )
                }
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .testTag(
                            if (useDialogTags) "update_dialog_progress_bar" else "settings_update_progress_bar"
                        ),
                    color = colors.accent,
                    trackColor = colors.surfaceContainer
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val detailText = status.statusMessage
                        ?: if (status.totalBytes > 0L) {
                            "${formatFileSizeMb(status.bytesDownloaded)} / ${formatFileSizeMb(status.totalBytes)}"
                        } else {
                            formatFileSizeMb(status.bytesDownloaded)
                        }
                    Text(
                        text = detailText,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (onCancel != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        PrismButton(
                            text = "Cancel",
                            style = PrismButtonStyle.TONAL,
                            onClick = onCancel,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("settings_update_cancel_button")
                        )
                    }
                }
            }
        }

        is UpdateCheckStatus.Verifying -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accentSoft)
                    .border(1.dp, colors.accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
                    .testTag(if (useDialogTags) "update_dialog_status_card" else "settings_update_status_card"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.accent
                )
                Text(
                    text = "Verifying SHA-256, signature & package compatibility...",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = PlusJakartaFontFamily
                )
            }
        }

        is UpdateCheckStatus.UpdateAvailable -> {
            if (status.resumableBytes > 0L) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft.copy(alpha = 0.7f))
                        .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag(if (useDialogTags) "update_dialog_resume_banner" else "settings_update_resume_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Partial Download Saved",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OutfitFontFamily
                        )
                        Text(
                            text = "${formatFileSizeMb(status.resumableBytes)} ready to resume",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                    if (onRestartFresh != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        PrismButton(
                            text = "Start Fresh",
                            style = PrismButtonStyle.TONAL,
                            onClick = onRestartFresh,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.testTag(
                                if (useDialogTags) "update_dialog_restart_fresh_button" else "settings_update_restart_fresh_button"
                            )
                        )
                    }
                }
            }
        }

        is UpdateCheckStatus.PermissionRequired -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.warningSoft)
                    .border(1.dp, colors.warning.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
                    .testTag("update_dialog_permission_banner"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_security),
                        contentDescription = null,
                        tint = colors.warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Installation Permission Required",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                }
                Text(
                    text = "Enable 'Allow from this source' for PrismPlay in Android Settings. Your app data and playlists stay safe.",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 20.sp,
                    fontFamily = PlusJakartaFontFamily
                )
                if (onOpenInstallPermissionSettings != null) {
                    PrismButton(
                        text = "Allow in Android Settings",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_security),
                        style = PrismButtonStyle.PRIMARY,
                        onClick = onOpenInstallPermissionSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_dialog_permission_button")
                    )
                }
            }
        }

        is UpdateCheckStatus.ReadyToInstall -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.successSoft)
                    .border(1.dp, colors.success.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag(if (useDialogTags) "update_dialog_ready_banner" else "settings_update_ready_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = colors.success,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "v${status.release.versionName} verified and ready to install.",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = PlusJakartaFontFamily
                )
            }
        }

        is UpdateCheckStatus.DownloadOrVerifyFailed -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.dangerSoft)
                    .border(1.dp, colors.danger.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
                    .testTag(if (useDialogTags) "update_dialog_error_banner" else "settings_update_error_banner"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_error_outline),
                            contentDescription = null,
                            tint = colors.danger,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = status.errorKind.shortLabel,
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (status.canResume && status.resumableBytes > 0L) {
                        Spacer(modifier = Modifier.width(6.dp))
                        PrismBadge(
                            text = "SAVED ${formatFileSizeMb(status.resumableBytes)}",
                            color = colors.textPrimary,
                            containerColor = colors.surfaceContainer
                        )
                    } else if (status.retryAttemptsExhausted > 0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        PrismBadge(
                            text = "RETRIED ${status.retryAttemptsExhausted}×",
                            color = colors.danger,
                            containerColor = colors.surfaceContainer
                        )
                    }
                }
                Text(
                    text = status.errorMessage,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 20.sp,
                    fontFamily = PlusJakartaFontFamily,
                    modifier = Modifier.testTag(
                        if (useDialogTags) "update_dialog_error_message" else "settings_update_error_message"
                    )
                )
                if ((showInlineRetry && onRetry != null) || (status.canResume && onRestartFresh != null)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showInlineRetry && onRetry != null) {
                            PrismButton(
                                text = if (status.canResume) "Resume" else "Retry",
                                icon = Icons.Default.Refresh,
                                style = PrismButtonStyle.PRIMARY,
                                onClick = onRetry,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag(
                                        if (useDialogTags) "update_dialog_retry_button" else "settings_update_retry_button"
                                    )
                            )
                        }
                        if (status.canResume && onRestartFresh != null) {
                            PrismButton(
                                text = "Start Fresh",
                                style = PrismButtonStyle.TONAL,
                                onClick = onRestartFresh,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag(
                                        if (useDialogTags) "update_dialog_restart_fresh_button" else "settings_update_restart_fresh_button"
                                    )
                            )
                        }
                    }
                }
            }
        }

        is UpdateCheckStatus.NoCompatibleApk -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.warningSoft)
                    .border(1.dp, colors.warning.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
                    .testTag("update_dialog_incompatible_banner"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_error_outline),
                        contentDescription = null,
                        tint = colors.warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "No Compatible APK Found",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                }
                Text(
                    text = status.reason,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 20.sp,
                    fontFamily = PlusJakartaFontFamily
                )
                if (onOpenGitHubRelease != null) {
                    PrismButton(
                        text = "Open GitHub Release Page",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_open_in_new),
                        style = PrismButtonStyle.PRIMARY,
                        onClick = onOpenGitHubRelease,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_dialog_open_github_button")
                    )
                }
            }
        }

        else -> Unit
    }
}

@Composable
fun SettingsUpdateSectionCard(
    updateState: AppUpdateUiState,
    onCheckForUpdates: () -> Unit,
    onUpdateNow: () -> Unit,
    onOpenReleaseDialog: () -> Unit,
    onOpenGitHubReleasePage: () -> Unit,
    onToggleUpdateNotifications: (Boolean) -> Unit = {},
    onNotifyLatestVersion: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onRestartFreshDownload: () -> Unit = onUpdateNow,
    whatsNewCallbacks: WhatsNewCallbacks = WhatsNewCallbacks(
        onCheckForUpdates = onCheckForUpdates,
        onOpenGitHubReleases = onOpenGitHubReleasePage
    )
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors
    val status = updateState.status
    val isChecking = status is UpdateCheckStatus.Checking
    val isDownloading = status is UpdateCheckStatus.Downloading
    var showWhatsNewDialog by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var notificationsAllowed by remember {
        mutableStateOf(AndroidAppUpdateNotifier.areNotificationsAllowed(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsAllowed = AndroidAppUpdateNotifier.areNotificationsAllowed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsAllowed = AndroidAppUpdateNotifier.areNotificationsAllowed(context)
        if (granted && notificationsAllowed) {
            onToggleUpdateNotifications(true)
        } else if (!notificationsAllowed) {
            AndroidAppUpdateNotifier.openAppNotificationSettings(context)
        }
    }

    val notifyNowPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsAllowed = AndroidAppUpdateNotifier.areNotificationsAllowed(context)
        if (granted && notificationsAllowed) {
            onNotifyLatestVersion()
        } else if (!notificationsAllowed) {
            AndroidAppUpdateNotifier.openAppNotificationSettings(context)
        }
    }

    PrismCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_updates_card"),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val badgeColor = when {
                        updateState.isUpdateAvailable -> colors.accent
                        status is UpdateCheckStatus.UpToDate -> colors.success
                        status is UpdateCheckStatus.CheckFailed -> colors.warning
                        else -> colors.accent
                    }
                    val badgeBg = when {
                        updateState.isUpdateAvailable -> colors.accentSoft
                        status is UpdateCheckStatus.UpToDate -> colors.successSoft
                        status is UpdateCheckStatus.CheckFailed -> colors.warningSoft
                        else -> colors.accentSoft
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent
                            )
                        } else {
                            Icon(
                                imageVector = if (status is UpdateCheckStatus.UpToDate) {
                                    Icons.Default.CheckCircle
                                } else {
                                    ImageVector.vectorResource(R.drawable.ic_m_system_update)
                                },
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Automatic GitHub Updates",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${AppUpdateConfig.REPO_OWNER}/${AppUpdateConfig.REPO_NAME} · Last checked: ${updateState.formattedLastChecked}",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("settings_update_last_checked")
                        )
                    }
                }
            }

            // Installed vs Latest Version Table
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceSubtle)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "INSTALLED VERSION",
                        color = colors.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    Text(
                        text = "v${updateState.installedVersionName} (${updateState.installedVersionCode})",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = JetBrainsMonoFontFamily,
                        modifier = Modifier.testTag("settings_installed_version_text")
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "LATEST AVAILABLE",
                        color = colors.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    val latestLabel = if (updateState.isUpdateAvailable && !updateState.latestAvailableVersion.isNullOrBlank()) {
                        "v${updateState.latestAvailableVersion}"
                    } else {
                        "v${updateState.installedVersionName}"
                    }
                    Text(
                        text = latestLabel,
                        color = if (updateState.isUpdateAvailable) colors.accent else colors.success,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        modifier = Modifier.testTag("settings_latest_version_text")
                    )
                }
            }

            val resolvedReleases = remember(
                updateState.whatsNewState.releases,
                updateState.latestRelease,
                updateState.installedVersionName
            ) {
                RecentUpdatesCatalog.resolveReleases(updateState)
            }
            val currentHighlights = remember(updateState.installedVersionName, resolvedReleases) {
                RecentUpdatesCatalog.currentRelease(updateState.installedVersionName, resolvedReleases)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.accentSoft.copy(alpha = 0.45f))
                    .border(1.dp, colors.accent.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                    .clickable { showWhatsNewDialog = true }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
                    .testTag("settings_whats_new_trigger"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "What's New in v${currentHighlights.version}",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentHighlights.summary,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open What's New",
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Status Message Row & Compact Status Card
            val showCompactStatusCard = status is UpdateCheckStatus.Downloading ||
                status is UpdateCheckStatus.Verifying ||
                status is UpdateCheckStatus.DownloadOrVerifyFailed ||
                status is UpdateCheckStatus.PermissionRequired ||
                status is UpdateCheckStatus.ReadyToInstall ||
                (status is UpdateCheckStatus.UpdateAvailable && status.resumableBytes > 0L)

            if (showCompactStatusCard) {
                UpdateStatusCompactCard(
                    status = status,
                    onRetry = onUpdateNow,
                    onCancel = onCancelDownload,
                    onOpenGitHubRelease = onOpenGitHubReleasePage,
                    onRestartFresh = onRestartFreshDownload,
                    showInlineRetry = true,
                    useDialogTags = false
                )
            } else {
                Text(
                    text = updateState.statusSummaryText,
                    color = when (status) {
                        is UpdateCheckStatus.UpToDate -> colors.success
                        is UpdateCheckStatus.CheckFailed -> colors.danger
                        is UpdateCheckStatus.UpdateAvailable -> colors.accent
                        else -> colors.textSecondary
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.testTag("settings_update_status_text")
                )
            }

            // Release Details Preview if an update is available
            AnimatedVisibility(visible = updateState.isUpdateAvailable && updateState.latestRelease != null) {
                val release = updateState.latestRelease
                if (release != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.accentSoft.copy(alpha = 0.55f))
                            .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = release.title,
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = release.formattedReleaseDate,
                                color = colors.accent,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                        Text(
                            text = release.changelog,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }
                }
            }

            PrismDivider()

            // Update Notifications Toggle Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceSubtle)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            if (updateState.updateNotificationsEnabled) colors.accentSoft else colors.surfaceContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (updateState.updateNotificationsEnabled) {
                            ImageVector.vectorResource(R.drawable.ic_m_notifications_active)
                        } else {
                            ImageVector.vectorResource(R.drawable.ic_m_notifications_off)
                        },
                        contentDescription = null,
                        tint = if (updateState.updateNotificationsEnabled) colors.accent else colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Update Notifications",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append("Automatically check in the background & notify when a new release arrives")
                            updateState.lastNotifiedVersion?.takeIf { it.isNotBlank() }?.let {
                                append(" • Last alerted: v$it")
                            }
                        },
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Switch(
                    checked = updateState.updateNotificationsEnabled,
                    onCheckedChange = { enabled ->
                        onToggleUpdateNotifications(enabled)
                        if (enabled && !notificationsAllowed) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !AndroidAppUpdateNotifier.hasRuntimeNotificationPermission(context)
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                AndroidAppUpdateNotifier.openAppNotificationSettings(context)
                            }
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent,
                        uncheckedThumbColor = colors.textMuted,
                        uncheckedTrackColor = colors.surfaceContainer
                    ),
                    modifier = Modifier.testTag("settings_update_notifications_switch")
                )
            }

            if (updateState.updateNotificationsEnabled && !notificationsAllowed) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.warningSoft)
                        .border(1.dp, colors.warning.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Notifications are blocked by Android",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Allow notifications so PrismPlay can alert you whenever a new update is published.",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    PrismButton(
                        text = "Allow",
                        style = PrismButtonStyle.PRIMARY,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !AndroidAppUpdateNotifier.hasRuntimeNotificationPermission(context)
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                AndroidAppUpdateNotifier.openAppNotificationSettings(context)
                            }
                        },
                        modifier = Modifier.testTag("settings_allow_notifications_button")
                    )
                }
            }

            if (!updateState.notificationFeedbackMessage.isNullOrBlank()) {
                Text(
                    text = updateState.notificationFeedbackMessage,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .testTag("settings_update_notification_feedback")
                )
            }

            PrismDivider()

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = if (isChecking) "Checking..." else "Check Updates",
                    icon = Icons.Default.Refresh,
                    style = if (updateState.isUpdateAvailable) PrismButtonStyle.TONAL else PrismButtonStyle.PRIMARY,
                    enabled = !isChecking && !isDownloading,
                    onClick = onCheckForUpdates,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.05f)
                        .testTag("settings_check_updates_button")
                )

                if (updateState.isUpdateAvailable) {
                    if (status is UpdateCheckStatus.NoCompatibleApk) {
                        PrismButton(
                            text = "Open GitHub",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_open_in_new),
                            style = PrismButtonStyle.PRIMARY,
                            onClick = onOpenGitHubReleasePage,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(0.95f)
                                .testTag("settings_open_github_release_button")
                        )
                    } else {
                        val actionLabel = when (status) {
                            is UpdateCheckStatus.ReadyToInstall -> "Install Now"
                            is UpdateCheckStatus.Downloading -> "${status.progressPercent}%"
                            is UpdateCheckStatus.DownloadOrVerifyFailed -> if (status.canResume) "Resume" else "Retry"
                            is UpdateCheckStatus.UpdateAvailable ->
                                if (status.resumableBytes > 0L) "Resume" else "Update Now"
                            else -> "Update Now"
                        }
                        PrismButton(
                            text = actionLabel,
                            icon = ImageVector.vectorResource(R.drawable.ic_m_cloud_download),
                            style = PrismButtonStyle.PRIMARY,
                            enabled = !isDownloading,
                            onClick = {
                                onOpenReleaseDialog()
                                onUpdateNow()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(0.95f)
                                .testTag("settings_update_now_button")
                        )
                    }
                }
            }

            // Direct option to notify about the latest available version
            if (updateState.isUpdateAvailable) {
                PrismButton(
                    text = "Notify About Latest Version",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_notifications_active),
                    style = PrismButtonStyle.OUTLINED,
                    enabled = !isChecking,
                    onClick = {
                        if (!notificationsAllowed) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !AndroidAppUpdateNotifier.hasRuntimeNotificationPermission(context)
                            ) {
                                notifyNowPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                AndroidAppUpdateNotifier.openAppNotificationSettings(context)
                            }
                        } else {
                            onNotifyLatestVersion()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_notify_latest_button")
                )
            }
        }
    }

    if (showWhatsNewDialog) {
        WhatsNewDialog(
            installedVersionName = updateState.installedVersionName,
            callbacks = whatsNewCallbacks,
            onDismiss = { showWhatsNewDialog = false },
            updateState = updateState
        )
    }
}

internal fun formatFileSizeMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        val kb = bytes.toDouble() / 1024.0
        String.format(Locale.US, "%.0f KB", kb)
    }
}
