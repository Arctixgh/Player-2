package com.prismplay.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.cast.CastDisconnectBehavior
import com.prismplay.cast.CastPlaybackUiState
import com.prismplay.cast.CastProtocolPreference
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.SwipeScreenStyle
import com.prismplay.diagnostics.DiagnosticsShareHelper
import com.prismplay.ui.components.ALL_PRISM_NAV_ITEMS
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismDivider
import com.prismplay.ui.components.SwipeScreenMiniPreviewGraphic
import com.prismplay.ui.components.settingJumpHighlight
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.updater.AppUpdateUiState
import com.prismplay.updater.SettingsUpdateSectionCard
import com.prismplay.updater.WhatsNewCallbacks
import com.prismplay.updater.WhatsNewRecentUpdatesCard

internal enum class SettingsPage(
    val id: String,
    val title: String,
    val subtitle: String
) {
    HUB(
        id = "hub",
        title = "Settings",
        subtitle = "Appearance, player & device setup"
    ),
    APPEARANCE_NAV(
        id = "appearance_nav",
        title = "Navigation Bar & Tabs",
        subtitle = "Bar style, swappable screen motion & tab sequence"
    ),
    CASTING(
        id = "casting",
        title = "TV Casting",
        subtitle = "Chromecast, DLNA / UPnP & local media server"
    ),
    BACKUP_DIAGNOSTICS(
        id = "backup_diagnostics",
        title = "Backup & Diagnostics",
        subtitle = "Settings JSON, IPTV M3U links & logs"
    ),
    UPDATES(
        id = "updates",
        title = "Software Updates",
        subtitle = "Release channel, downloads & alerts"
    )
}

internal fun LazyListScope.settingsNavigationSubPage(
    settings: PlayerSettings,
    showNavOrderEditor: Boolean,
    onToggleNavOrderEditor: () -> Unit,
    onOpenNavBarStyles: () -> Unit,
    onUpdateNavCompactMode: (Boolean) -> Unit,
    onUpdateNavShowLabels: (Boolean) -> Unit,
    onMoveNavItem: (String, Int) -> Unit,
    onToggleNavItemVisibility: (String) -> Unit,
    onUpdateSwipeScreenStyle: (SwipeScreenStyle) -> Unit = {}
) {
    item(key = "subpage_nav_bar") {
        val colors = PrismTheme.colors
        val reducedMotion = PrismTheme.prefersReducedMotion
        SettingsGroup(title = "Navigation Bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .settingJumpHighlight(
                        targetId = "settings_bar_style_row",
                        accentColor = colors.accent,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable(onClick = onOpenNavBarStyles)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("settings_bar_style_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .width(54.dp)
                            .height(34.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        NavStyleMiniPreviewGraphic(
                            style = settings.navStyle,
                            selected = true
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bar Style",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${settings.navStyle.label} · ${settings.navStyle.description}",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Choose Navigation Bar Style",
                    tint = colors.textSecondary
                )
            }

            PrismDivider()
            SettingsSwitchRow(
                title = "Compact Mode",
                subtitle = "Use slimmer bar height without extra padding",
                checked = settings.navCompactMode,
                onCheckedChange = onUpdateNavCompactMode,
                testTag = "settings_nav_compact_switch"
            )
            PrismDivider()
            SettingsSwitchRow(
                title = "Show Labels",
                subtitle = "Display destination names under navigation icons",
                checked = settings.navShowLabels,
                onCheckedChange = onUpdateNavShowLabels,
                testTag = "settings_nav_labels_switch"
            )
            PrismDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .settingJumpHighlight(
                        targetId = "settings_nav_reorder_toggle",
                        accentColor = colors.accent,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable(onClick = onToggleNavOrderEditor)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .testTag("settings_nav_reorder_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reorder & Hide Tabs",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Customize tab sequence and visibility",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Icon(
                    imageVector = if (showNavOrderEditor) {
                        ImageVector.vectorResource(R.drawable.ic_m_expand_less)
                    } else {
                        ImageVector.vectorResource(R.drawable.ic_m_expand_more)
                    },
                    contentDescription = "Toggle tab order editor",
                    tint = colors.textSecondary
                )
            }

            AnimatedVisibility(
                visible = showNavOrderEditor,
                enter = expandVertically(
                    tween(PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion))
                ) + fadeIn(
                    tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                ),
                exit = shrinkVertically(
                    tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                ) + fadeOut(
                    tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                )
            ) {
                val itemMap = remember { ALL_PRISM_NAV_ITEMS.associateBy { it.id } }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    settings.navOrder.forEachIndexed { idx, id ->
                        val navItem = itemMap[id] ?: return@forEachIndexed
                        val isHidden = id in settings.navHiddenItems
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceSubtle)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(navItem.selectedIconRes),
                                    contentDescription = null,
                                    tint = if (isHidden) colors.textMuted else colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = navItem.label,
                                    color = if (isHidden) colors.textMuted else colors.textPrimary,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                SmallSquareIconAction(
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_arrow_upward),
                                    contentDescription = "Move up",
                                    enabled = idx > 0,
                                    onClick = { onMoveNavItem(id, -1) }
                                )
                                SmallSquareIconAction(
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_arrow_downward),
                                    contentDescription = "Move down",
                                    enabled = idx < settings.navOrder.lastIndex,
                                    onClick = { onMoveNavItem(id, 1) }
                                )
                                if (navItem.canHide) {
                                    SmallSquareIconAction(
                                        icon = if (isHidden) {
                                            ImageVector.vectorResource(R.drawable.ic_m_visibility_off)
                                        } else {
                                            ImageVector.vectorResource(R.drawable.ic_m_visibility)
                                        },
                                        contentDescription = if (isHidden) "Show tab" else "Hide tab",
                                        enabled = true,
                                        tint = if (isHidden) colors.textMuted else colors.accent,
                                        onClick = { onToggleNavItemVisibility(id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    item(key = "subpage_swipe_screen_styles") {
        val colors = PrismTheme.colors
        val styleRows = remember { SwipeScreenStyle.entries.chunked(2) }
        Spacer(modifier = Modifier.height(6.dp))
        SettingsGroup(title = "Swappable Screen Transitions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .settingJumpHighlight(
                        targetId = "settings_swipe_screen_style_section",
                        accentColor = colors.accent,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(14.dp)
                    .testTag("settings_swipe_screen_style_section"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Swipe Screen Mode: ${settings.swipeScreenStyle.label}",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = settings.swipeScreenStyle.description,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    PrismBadge(text = "${SwipeScreenStyle.entries.size} TYPES")
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    styleRows.forEach { rowStyles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowStyles.forEach { style ->
                                val selected = settings.swipeScreenStyle == style
                                PrismCard(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 96.dp)
                                        .testTag("swipe_screen_card_${style.name.lowercase()}"),
                                    shape = RoundedCornerShape(14.dp),
                                    containerColor = if (selected) colors.accentSoft else colors.surfaceSubtle,
                                    borderColor = if (selected) colors.accent else colors.borderSubtle,
                                    onClick = { onUpdateSwipeScreenStyle(style) }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SwipeScreenMiniPreviewGraphic(
                                            style = style,
                                            selected = selected
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = style.label,
                                                    color = if (selected) colors.accent else colors.textPrimary,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = style.description,
                                                    color = colors.textSecondary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (selected) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = colors.accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (rowStyles.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.settingsCastingSubPage(
    settings: PlayerSettings,
    castState: CastPlaybackUiState,
    onUpdateCastDiscoveryEnabled: (Boolean) -> Unit,
    onUpdateCastAutoDiscoverOnOpen: (Boolean) -> Unit,
    onUpdateCastStopDiscoveryOnClose: (Boolean) -> Unit,
    onUpdateCastPreferredProtocol: (CastProtocolPreference) -> Unit,
    onUpdateCastDisconnectBehavior: (CastDisconnectBehavior) -> Unit,
    onOpenCastDiagnostics: () -> Unit,
    onOpenCastQuickActions: () -> Unit = {},
    onOpenCastDevicePicker: () -> Unit = {}
) {
    item(key = "subpage_casting") {
        val colors = PrismTheme.colors
        val selectedProtocol = settings.resolvedCastProtocolPreference()
        val selectedDisconnectBehavior = settings.resolvedCastDisconnectBehavior()
        val activeDevice = castState.activeDevice
        val isCasting = castState.isCastingActive && activeDevice != null

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SettingsGroup(title = "Wireless Device Sync") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .settingJumpHighlight(
                            targetId = "settings_cast_overview_card",
                            accentColor = colors.accent,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(14.dp)
                        .testTag("settings_cast_overview_card"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        !castState.wifiConnected -> colors.warningSoft
                                        isCasting -> colors.accentSoft
                                        else -> colors.surfaceSubtle
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(
                                    when {
                                        !castState.wifiConnected -> R.drawable.ic_m_wifi_off
                                        isCasting -> R.drawable.ic_m_cast_connected
                                        else -> R.drawable.ic_m_cast
                                    }
                                ),
                                contentDescription = "TV Casting status",
                                tint = when {
                                    !castState.wifiConnected -> colors.warning
                                    isCasting -> colors.accent
                                    else -> colors.textSecondary
                                },
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isCasting && activeDevice != null -> "Casting to ${activeDevice.name}"
                                    !castState.wifiConnected -> "Wi-Fi Network Disconnected"
                                    castState.discoveredDevices.isNotEmpty() ->
                                        "${castState.discoveredDevices.size} Receiver(s) Ready"
                                    else -> "Ready on Local Wi-Fi"
                                },
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val netSummary = buildString {
                                append(castState.localHostIp?.let { "LAN $it" } ?: "Wi-Fi required")
                                append(" · ")
                                append(
                                    if (isCasting && activeDevice != null) {
                                        "${activeDevice.protocol.badge} ${castState.connectionState.label}"
                                    } else {
                                        selectedProtocol.label
                                    }
                                )
                            }
                            Text(
                                text = netSummary,
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        PrismBadge(
                            text = when {
                                !castState.wifiConnected -> "OFFLINE"
                                isCasting -> activeDevice?.protocol?.badge ?: "LIVE"
                                castState.isDiscovering -> "SCANNING"
                                else -> "READY"
                            },
                            color = when {
                                !castState.wifiConnected -> colors.warning
                                isCasting -> colors.accent
                                else -> colors.success
                            },
                            containerColor = when {
                                !castState.wifiConnected -> colors.warningSoft
                                isCasting -> colors.accentSoft
                                else -> colors.successSoft
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrismButton(
                            text = "Quick Controls",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_tune),
                            style = PrismButtonStyle.PRIMARY,
                            onClick = onOpenCastQuickActions,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_cast_quick_actions_button")
                        )
                        PrismButton(
                            text = "Pick TV / Scan",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_cast),
                            style = PrismButtonStyle.TONAL,
                            onClick = onOpenCastDevicePicker,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_cast_pick_device_button")
                        )
                    }
                }
            }

            SettingsGroup(title = "Discovery & Connection") {
                SettingsSwitchRow(
                    title = "Enable TV Discovery",
                    subtitle = "Scan local Wi-Fi for Chromecast and DLNA / UPnP TVs",
                    checked = settings.castDiscoveryEnabled,
                    onCheckedChange = onUpdateCastDiscoveryEnabled,
                    testTag = "settings_cast_discovery_switch"
                )
                PrismDivider()
                SettingsSwitchRow(
                    title = "Auto-Discover on Open",
                    subtitle = "Start scanning automatically when the Cast dialog opens",
                    checked = settings.castAutoDiscoverOnOpen,
                    onCheckedChange = onUpdateCastAutoDiscoverOnOpen,
                    testTag = "settings_cast_auto_discover_switch"
                )
                PrismDivider()
                SettingsSwitchRow(
                    title = "Stop Discovery on Close",
                    subtitle = "Shut down SSDP and Cast discovery sockets when picker closes",
                    checked = settings.castStopDiscoveryOnClose,
                    onCheckedChange = onUpdateCastStopDiscoveryOnClose,
                    testTag = "settings_cast_stop_on_close_switch"
                )
            }

            SettingsGroup(title = "Protocol & Handoff") {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsChipRow(
                            label = "Preferred Casting Protocol",
                            options = CastProtocolPreference.entries,
                            selected = selectedProtocol,
                            labelOf = { it.shortLabel },
                            onSelect = onUpdateCastPreferredProtocol,
                            useMonospace = false,
                            targetId = "settings_cast_protocol_row"
                        )
                        Text(
                            text = selectedProtocol.description,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    PrismDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsChipRow(
                            label = "Disconnect Behavior",
                            options = CastDisconnectBehavior.entries,
                            selected = selectedDisconnectBehavior,
                            labelOf = { it.shortLabel },
                            onSelect = onUpdateCastDisconnectBehavior,
                            useMonospace = false,
                            targetId = "settings_cast_disconnect_row"
                        )
                        Text(
                            text = selectedDisconnectBehavior.description,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            SettingsGroup(title = "Local Relay & Diagnostics") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("settings_cast_server_status_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val serverRunning = castState.serverStatus.isRunning
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (serverRunning) colors.successSoft else colors.surfaceSubtle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (castState.isCastingActive) {
                                ImageVector.vectorResource(R.drawable.ic_m_cast_connected)
                            } else {
                                ImageVector.vectorResource(R.drawable.ic_m_dns)
                            },
                            contentDescription = "Local media server status",
                            tint = if (serverRunning) colors.success else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Local HTTP Media Server",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        val activeDeviceInfo = castState.activeDevice?.let { dev ->
                            "Casting to ${dev.name} (${dev.protocol.badge})"
                        } ?: castState.localHostIp?.let { ip ->
                            "Wi-Fi LAN IP: $ip"
                        } ?: "Wi-Fi standby"
                        Text(
                            text = "${castState.serverStatus.displaySummary()} · $activeDeviceInfo",
                            color = if (serverRunning) colors.success else colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                PrismDivider()
                SettingsActionRow(
                    title = "Cast Diagnostics",
                    subtitle = "Inspect SSDP discovery, Chromecast session & local HTTP server logs",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_cast),
                    accent = colors.accent,
                    accentSoft = colors.accentSoft,
                    onClick = onOpenCastDiagnostics,
                    testTag = "settings_cast_diagnostics_row"
                )
            }
        }
    }
}

internal fun LazyListScope.settingsBackupDiagnosticsSubPage(
    backupBanner: Pair<Boolean, String>?,
    onDismissBackupBanner: () -> Unit,
    remoteM3uPlaylistCount: Int,
    libraryBackupItemCount: Int = remoteM3uPlaylistCount,
    onLaunchExportSettings: () -> Unit,
    onLaunchImportSettings: () -> Unit,
    onLaunchExportM3uLinks: () -> Unit,
    onLaunchImportM3uLinks: () -> Unit,
    onShowEmptyM3uNotice: () -> Unit,
    logCount: Int,
    crashReportCount: Int,
    onOpenDiagnostics: () -> Unit,
    onOpenCrashReports: () -> Unit,
    onLaunchExportLogs: () -> Unit,
    onShareDiagnosticReport: () -> Unit,
    onRequestClearLogs: () -> Unit
) {
    item(key = "subpage_backup_diagnostics") {
        val colors = PrismTheme.colors
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsGroup(title = "Backup & Transfer") {
            backupBanner?.let { (isOk, msg) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isOk) colors.successSoft else colors.dangerSoft)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = msg,
                        color = if (isOk) colors.success else colors.danger,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Dismiss",
                        color = if (isOk) colors.success else colors.danger,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onDismissBackupBanner)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                PrismDivider()
            }

            SettingsActionRow(
                title = "Export Settings",
                subtitle = "Save theme, HUD, gestures, subtitles, scrub thumbnails & update alerts",
                icon = ImageVector.vectorResource(R.drawable.ic_m_upload),
                accent = colors.accent,
                accentSoft = colors.accentSoft,
                onClick = onLaunchExportSettings,
                testTag = "settings_export_settings_row"
            )
            PrismDivider()
            SettingsActionRow(
                title = "Import Settings",
                subtitle = "Restore app preferences from a PrismPlay JSON backup",
                icon = ImageVector.vectorResource(R.drawable.ic_m_download),
                accent = colors.success,
                accentSoft = colors.successSoft,
                onClick = onLaunchImportSettings,
                testTag = "settings_import_settings_row"
            )
            PrismDivider()
            SettingsActionRow(
                title = "Export Playlists & Library",
                subtitle = if (libraryBackupItemCount > 0) {
                    "Save $libraryBackupItemCount item(s): IPTV, local channels, playlists, bookmarks & history"
                } else {
                    "No playlists, bookmarks, favorites, or history saved yet"
                },
                icon = ImageVector.vectorResource(R.drawable.ic_m_link),
                accent = colors.secondaryAccent,
                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                onClick = {
                    if (libraryBackupItemCount == 0) {
                        onShowEmptyM3uNotice()
                    } else {
                        onLaunchExportM3uLinks()
                    }
                },
                testTag = "settings_export_m3u_links_row"
            )
            PrismDivider()
            SettingsActionRow(
                title = "Import Playlists & Library",
                subtitle = "Load v2 library backup, v1 M3U JSON, or plain-text link list",
                icon = ImageVector.vectorResource(R.drawable.ic_m_cloud_download),
                accent = colors.accent,
                accentSoft = colors.accentSoft,
                onClick = onLaunchImportM3uLinks,
                testTag = "settings_import_m3u_links_row"
            )
        }

        SettingsGroup(title = "Diagnostics & Logs") {
            SettingsActionRow(
                title = "Playback Logs",
                subtitle = "$logCount events stored locally on device",
                icon = ImageVector.vectorResource(R.drawable.ic_m_description),
                accent = colors.accent,
                accentSoft = colors.accentSoft,
                onClick = onOpenDiagnostics,
                testTag = "view_logs_button"
            )
            PrismDivider()
            SettingsActionRow(
                title = "Crash Reports",
                subtitle = if (crashReportCount == 0) "No crashes recorded" else "$crashReportCount report(s) captured",
                icon = ImageVector.vectorResource(R.drawable.ic_m_bug_report),
                accent = if (crashReportCount > 0) colors.danger else colors.success,
                accentSoft = if (crashReportCount > 0) colors.dangerSoft else colors.successSoft,
                onClick = onOpenCrashReports,
                testTag = "view_crash_reports_button"
            )
            PrismDivider()
            SettingsActionRow(
                title = "Export TXT Report",
                subtitle = "Save diagnostic report via Android file picker",
                icon = ImageVector.vectorResource(R.drawable.ic_m_download),
                accent = colors.success,
                accentSoft = colors.successSoft,
                onClick = onLaunchExportLogs,
                testTag = "export_logs_button"
            )
            PrismDivider()
            SettingsActionRow(
                title = "Share Diagnostic Report",
                subtitle = "Send sanitized playback & crash logs",
                icon = Icons.Default.Share,
                accent = colors.accent,
                accentSoft = colors.accentSoft,
                onClick = onShareDiagnosticReport,
                testTag = "share_diagnostic_report_button"
            )
            PrismDivider()
            SettingsActionRow(
                title = "Clear Local Logs",
                subtitle = "Delete all diagnostic events and crash reports",
                icon = ImageVector.vectorResource(R.drawable.ic_m_delete_sweep),
                accent = colors.danger,
                accentSoft = colors.dangerSoft,
                onClick = onRequestClearLogs,
                testTag = "clear_logs_settings_button"
            )
        }
        }
    }
}

internal fun LazyListScope.settingsUpdatesSubPage(
    updateState: AppUpdateUiState,
    onCheckForUpdates: () -> Unit,
    onStartUpdateDownload: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onOpenGitHubReleasePage: () -> Unit,
    onToggleUpdateNotifications: (Boolean) -> Unit,
    onNotifyLatestVersion: () -> Unit,
    onCancelUpdateDownload: () -> Unit = {},
    onRestartFreshUpdateDownload: () -> Unit = onStartUpdateDownload,
    whatsNewCallbacks: WhatsNewCallbacks = WhatsNewCallbacks(
        onCheckForUpdates = onCheckForUpdates,
        onOpenGitHubReleases = onOpenGitHubReleasePage
    )
) {
    item(key = "subpage_updates") {
        val colors = PrismTheme.colors
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "SOFTWARE UPDATES",
                color = colors.textMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .settingJumpHighlight(
                        targetId = "settings_updates_card",
                        accentColor = colors.accent,
                        shape = RoundedCornerShape(16.dp),
                        highlightFillAlpha = 0.08f
                    )
                    .testTag("settings_updates_card")
            ) {
                SettingsUpdateSectionCard(
                    updateState = updateState,
                    onCheckForUpdates = onCheckForUpdates,
                    onUpdateNow = onStartUpdateDownload,
                    onOpenReleaseDialog = onOpenUpdateDialog,
                    onOpenGitHubReleasePage = onOpenGitHubReleasePage,
                    onToggleUpdateNotifications = onToggleUpdateNotifications,
                    onNotifyLatestVersion = onNotifyLatestVersion,
                    onCancelDownload = onCancelUpdateDownload,
                    onRestartFreshDownload = onRestartFreshUpdateDownload,
                    whatsNewCallbacks = whatsNewCallbacks
                )
            }

            Text(
                text = "RECENT UPDATES & CHANGELOG",
                color = colors.textMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .settingJumpHighlight(
                        targetId = "settings_whats_new_card",
                        accentColor = colors.accent,
                        shape = RoundedCornerShape(16.dp),
                        highlightFillAlpha = 0.08f
                    )
                    .testTag("settings_whats_new_card")
            ) {
                WhatsNewRecentUpdatesCard(
                    updateState = updateState,
                    callbacks = whatsNewCallbacks
                )
            }
        }
    }
}
