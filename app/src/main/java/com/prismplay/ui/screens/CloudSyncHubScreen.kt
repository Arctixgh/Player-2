package com.prismplay.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prismplay.R
import com.prismplay.ui.components.ConnectedProgressState
import com.prismplay.ui.components.ParticleBurstController
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismConnectedProgressBar
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismParticleBurstOverlay
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.components.prismElasticOverscroll
import com.prismplay.ui.theme.PrismTheme

@Composable
fun CloudSyncHubScreen(
    onBack: () -> Unit,
    remoteM3uPlaylistCount: Int = 0,
    libraryBackupItemCount: Int = remoteM3uPlaylistCount,
    onExportSettings: (Uri, (Boolean, String) -> Unit) -> Unit = { _, cb ->
        cb(false, "Backup export is unavailable in this preview.")
    },
    onImportSettings: (Uri, (Boolean, String) -> Unit) -> Unit = { _, cb ->
        cb(false, "Backup import is unavailable in this preview.")
    },
    onExportM3uLinks: (Uri, (Boolean, String) -> Unit) -> Unit = { _, cb ->
        cb(false, "M3U link export is unavailable in this preview.")
    },
    onImportM3uLinks: (Uri, (Boolean, String) -> Unit) -> Unit = { _, cb ->
        cb(false, "M3U link import is unavailable in this preview.")
    }
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val colors = PrismTheme.colors
    var statusBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val burstController = remember { ParticleBurstController() }

    val progressState = when (val b = statusBanner) {
        null -> ConnectedProgressState.Idle
        else -> if (b.first) ConnectedProgressState.Success else ConnectedProgressState.Failure
    }

    val exportSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            onExportSettings(uri) { ok, message ->
                statusBanner = ok to message
                if (ok) burstController.trigger()
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportSettings(uri) { ok, message ->
                statusBanner = ok to message
                if (ok) burstController.trigger()
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportM3uLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            onExportM3uLinks(uri) { ok, message ->
                statusBanner = ok to message
                if (ok) burstController.trigger()
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importM3uLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportM3uLinks(uri) { ok, message ->
                statusBanner = ok to message
                if (ok) burstController.trigger()
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .prismElasticOverscroll()
                .testTag("cloud_sync_hub_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        item {
            PrismTopBar(
                title = "Local Backup & Restore",
                subtitle = "Export or import settings, IPTV, playlists, bookmarks & history on this device",
                applyStatusBarPadding = false,
                horizontalPadding = 0.dp,
                titleStyle = MaterialTheme.typography.titleLarge,
                titleMaxLines = 2,
                subtitleMaxLines = 2,
                leading = {
                    PrismIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack,
                        modifier = Modifier.testTag("cloud_sync_back_button")
                    )
                }
            )
        }

        // Local Backup Status Card
        item {
            val banner = statusBanner
            val accentColor = when {
                banner == null -> colors.accent
                banner.first -> colors.success
                else -> colors.danger
            }
            val softColor = when {
                banner == null -> colors.accentSoft
                banner.first -> colors.successSoft
                else -> colors.dangerSoft
            }
            val statusTitle = when {
                banner == null -> "On-Device Backup Vault"
                banner.first -> "Last Action Succeeded"
                else -> "Action Needs Attention"
            }
            val statusBody = banner?.second
                ?: "Backups are saved as portable JSON files using Android's file picker."
            val badgeLabel = when {
                banner == null -> "LOCAL ONLY"
                banner.first -> "READY"
                else -> "ERROR"
            }

            PrismCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloud_sync_status_card"),
                shape = RoundedCornerShape(18.dp),
                containerColor = colors.surfaceContainer,
                borderColor = accentColor.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(softColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                banner == null -> ImageVector.vectorResource(R.drawable.ic_m_download)
                                banner.first -> Icons.Default.CheckCircle
                                else -> Icons.Default.Warning
                            },
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = statusTitle,
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = statusBody,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    PrismBadge(
                        text = badgeLabel,
                        color = accentColor,
                        containerColor = softColor
                    )
                }
                PrismConnectedProgressBar(
                    state = progressState,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                )
            }
        }

        // Settings JSON Export / Import Card
        item {
            BackupActionCard(
                title = "App Settings Backup",
                description = "Save or restore theme, visual style, subtitles, gestures, equalizer, decoder, scrub thumbnails, update alerts, and playback preferences (prismplay_settings.json).",
                badgeText = "JSON",
                primaryLabel = "Export Settings",
                secondaryLabel = "Import Settings",
                primaryTestTag = "cloud_backup_button",
                secondaryTestTag = "cloud_restore_button",
                onPrimaryClick = { exportSettingsLauncher.launch("prismplay_settings.json") },
                onSecondaryClick = {
                    importSettingsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            )
        }

        // Full Playlists, IPTV & Library Backup Card
        item {
            val backupBadge = if (libraryBackupItemCount == 1) "1 ITEM" else "$libraryBackupItemCount ITEMS"
            BackupActionCard(
                title = "Playlists, IPTV & Library Backup",
                description = if (libraryBackupItemCount > 0) {
                    "Export or restore $libraryBackupItemCount item(s): remote & local IPTV playlists, cached local channels, IPTV favorites/recents, custom playlists, stream bookmarks, favorite videos, and watch history (prismplay_library_backup.json)."
                } else {
                    "No playlists, IPTV channels, bookmarks, favorites, or watch history saved yet. You can still import a prismplay_library_backup.json, v1 M3U JSON, or plain-text link list."
                },
                badgeText = backupBadge,
                primaryLabel = "Export Backup",
                secondaryLabel = "Import Backup",
                primaryTestTag = "backup_export_m3u_button",
                secondaryTestTag = "backup_import_m3u_button",
                onPrimaryClick = {
                    if (libraryBackupItemCount == 0) {
                        val msg = "No playlists, IPTV channels, bookmarks, favorites, or history to export yet."
                        statusBanner = false to msg
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    } else {
                        exportM3uLinksLauncher.launch("prismplay_library_backup.json")
                    }
                },
                onSecondaryClick = {
                    importM3uLinksLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            )
        }

        // Honest Local-Only Notice
        item {
            PrismCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "No Account or Cloud Server Required",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "PrismPlay does not run a cloud sync server. Files stay strictly in the folder or storage provider you choose via Android's system file picker.",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        }
        PrismParticleBurstOverlay(controller = burstController)
    }
}

@Composable
private fun BackupActionCard(
    title: String,
    description: String,
    badgeText: String,
    primaryLabel: String,
    secondaryLabel: String,
    primaryTestTag: String,
    secondaryTestTag: String,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: () -> Unit
) {
    val colors = PrismTheme.colors
    PrismCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                PrismBadge(text = badgeText)
            }

            Text(
                text = description,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackVertically = maxWidth < 330.dp
                if (stackVertically) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrismButton(
                            text = primaryLabel,
                            icon = ImageVector.vectorResource(R.drawable.ic_m_upload),
                            onClick = onPrimaryClick,
                            style = PrismButtonStyle.PRIMARY,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(primaryTestTag)
                        )
                        PrismButton(
                            text = secondaryLabel,
                            icon = ImageVector.vectorResource(R.drawable.ic_m_folder_open),
                            onClick = onSecondaryClick,
                            style = PrismButtonStyle.OUTLINED,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(secondaryTestTag)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrismButton(
                            text = primaryLabel,
                            icon = ImageVector.vectorResource(R.drawable.ic_m_upload),
                            onClick = onPrimaryClick,
                            style = PrismButtonStyle.PRIMARY,
                            modifier = Modifier
                                .weight(1f)
                                .testTag(primaryTestTag)
                        )
                        PrismButton(
                            text = secondaryLabel,
                            icon = ImageVector.vectorResource(R.drawable.ic_m_folder_open),
                            onClick = onSecondaryClick,
                            style = PrismButtonStyle.OUTLINED,
                            modifier = Modifier
                                .weight(1f)
                                .testTag(secondaryTestTag)
                        )
                    }
                }
            }
        }
    }
}
