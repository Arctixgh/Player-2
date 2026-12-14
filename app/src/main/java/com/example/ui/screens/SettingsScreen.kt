package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.cast.CastDisconnectBehavior
import com.example.cast.CastPlaybackUiState
import com.example.cast.CastProtocolPreference
import com.example.data.preferences.NavigationStyle
import com.example.data.preferences.PlayerSettings
import com.example.data.preferences.StreamBufferMode
import com.example.data.preferences.StreamingQualityLimit
import com.example.diagnostics.DiagnosticsShareHelper
import com.example.player.AspectRatioMode
import com.example.player.PlayerGuideSheet
import com.example.player.PlayerUiState
import com.example.ui.components.ALL_PRISM_NAV_ITEMS
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismChip
import com.example.ui.components.PrismDialog
import com.example.ui.components.PrismDivider
import com.example.ui.components.PrismIconButton
import com.example.ui.components.PrismSegmentedControl
import com.example.ui.components.PrismTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PrismColorTheme
import com.example.ui.theme.PrismTheme
import com.example.ui.theme.PrismVisualStyle
import com.example.ui.theme.SubtitleFontOption
import com.example.updater.AppUpdateUiState
import com.example.updater.SettingsUpdateSectionCard

@Composable
fun SettingsScreen(
    settings: PlayerSettings,
    selectedColorTheme: PrismColorTheme,
    selectedVisualStyle: PrismVisualStyle,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    onOpenColorThemes: () -> Unit,
    onOpenNavBarStyles: () -> Unit = {},
    onOpenPlayerCustomization: () -> Unit = {},
    onUpdateNavStyle: (NavigationStyle) -> Unit,
    onUpdateNavCompactMode: (Boolean) -> Unit,
    onUpdateNavShowLabels: (Boolean) -> Unit,
    onMoveNavItem: (String, Int) -> Unit,
    onToggleNavItemVisibility: (String) -> Unit,
    onUpdateStreamBufferMode: (StreamBufferMode) -> Unit,
    onUpdateSpeed: (Float) -> Unit,
    onUpdateTempSpeed: (Float) -> Unit,
    onUpdateSeekDuration: (Int) -> Unit,
    onUpdateBrightnessGesture: (Boolean) -> Unit,
    onUpdateVolumeGesture: (Boolean) -> Unit,
    onUpdateSeekGesture: (Boolean) -> Unit,
    onUpdateKeepAwake: (Boolean) -> Unit,
    onUpdateResumePlayback: (Boolean) -> Unit,
    onUpdateControlsTimeout: (Int) -> Unit,
    onOpenMainSubtitleSettings: () -> Unit = {},
    onOpenPipSubtitleSettings: () -> Unit = {},
    onUpdateAspectRatio: (String) -> Unit,
    onUpdateVideoUnderNotch: (Boolean) -> Unit,
    onUpdateStreamingQualityLimit: (StreamingQualityLimit) -> Unit,
    logCount: Int,
    crashReportCount: Int,
    onOpenDiagnostics: () -> Unit,
    onOpenCrashReports: () -> Unit,
    onClearDiagnosticLogs: () -> Unit,
    onNavigateToAbout: () -> Unit,
    updateState: AppUpdateUiState = AppUpdateUiState(),
    onCheckForUpdates: () -> Unit = {},
    onStartUpdateDownload: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {},
    onOpenGitHubReleasePage: () -> Unit = {},
    onToggleUpdateNotifications: (Boolean) -> Unit = {},
    onNotifyLatestVersion: () -> Unit = {},
    remoteM3uPlaylistCount: Int = 0,
    onExportSettings: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    onImportSettings: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    onExportM3uLinks: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    onImportM3uLinks: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    playerState: PlayerUiState = PlayerUiState(),
    hasCompletedWalkthrough: Boolean = false,
    onPlayWalkthrough: (String?) -> Unit = {},
    castState: CastPlaybackUiState = CastPlaybackUiState(),
    onUpdateCastDiscoveryEnabled: (Boolean) -> Unit = {},
    onUpdateCastAutoDiscoverOnOpen: (Boolean) -> Unit = {},
    onUpdateCastStopDiscoveryOnClose: (Boolean) -> Unit = {},
    onUpdateCastPreferredProtocol: (CastProtocolPreference) -> Unit = {},
    onUpdateCastDisconnectBehavior: (CastDisconnectBehavior) -> Unit = {},
    onOpenCastDiagnostics: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors
    var showNavOrderEditor by remember { mutableStateOf(false) }
    var showClearLogsConfirm by remember { mutableStateOf(false) }
    var showGuideSheet by remember { mutableStateOf(false) }
    var backupBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val exportLogsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            DiagnosticsShareHelper.writeDiagnosticToUri(context, uri, useJson = false)
        }
    }

    val exportSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            onExportSettings(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportSettings(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportM3uLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            onExportM3uLinks(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importM3uLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportM3uLinks(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    BackHandler(onBack = onBack)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = topNavClearance + 4.dp,
            bottom = bottomNavClearance + 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            PrismTopBar(
                title = "Settings",
                subtitle = "Appearance, playback engine, subtitles & diagnostics",
                applyStatusBarPadding = false,
                horizontalPadding = 0.dp,
                leading = {
                    PrismIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    )
                }
            )
        }

        // 1. APPEARANCE
        item {
            SettingsGroup(title = "Appearance") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenColorThemes)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("settings_color_theme_row"),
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
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(selectedColorTheme.palette.background)
                                .border(
                                    1.dp,
                                    selectedColorTheme.palette.border,
                                    RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(selectedColorTheme.palette.accent)
                            )
                        }
                        Column {
                            Text(
                                text = "Color Theme",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${selectedColorTheme.label} · ${selectedVisualStyle.label}",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Choose Color Theme",
                        tint = colors.textSecondary
                    )
                }
            }
        }

        // 1B. PLAYER CUSTOMIZATION CENTER
        item {
            SettingsGroup(title = "Player Customization Center") {
                SettingsActionRow(
                    title = "Customize Player",
                    subtitle = "HUD layout, gestures, screen lock, video enhance, audio EQ & playback",
                    icon = Icons.Default.Tune,
                    accent = colors.accent,
                    accentSoft = colors.accentSoft,
                    onClick = onOpenPlayerCustomization,
                    testTag = "settings_player_customization_row"
                )
            }
        }

        // 2. NAVIGATION BAR
        item {
            SettingsGroup(title = "Navigation Bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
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
                    onCheckedChange = onUpdateNavCompactMode
                )
                PrismDivider()
                SettingsSwitchRow(
                    title = "Show Labels",
                    subtitle = "Display destination names under navigation icons",
                    checked = settings.navShowLabels,
                    onCheckedChange = onUpdateNavShowLabels
                )
                PrismDivider()

                // Collapsible Tab Order & Visibility Customizer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showNavOrderEditor = !showNavOrderEditor }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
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
                        imageVector = if (showNavOrderEditor) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Toggle tab order editor",
                        tint = colors.textSecondary
                    )
                }

                AnimatedVisibility(visible = showNavOrderEditor) {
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
                                        imageVector = navItem.selectedIcon,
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
                                        icon = Icons.Default.ArrowUpward,
                                        contentDescription = "Move up",
                                        enabled = idx > 0,
                                        onClick = { onMoveNavItem(id, -1) }
                                    )
                                    SmallSquareIconAction(
                                        icon = Icons.Default.ArrowDownward,
                                        contentDescription = "Move down",
                                        enabled = idx < settings.navOrder.lastIndex,
                                        onClick = { onMoveNavItem(id, 1) }
                                    )
                                    if (navItem.canHide) {
                                        SmallSquareIconAction(
                                            icon = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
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

        // 3. PLAYBACK & STREAMING
        item {
            SettingsGroup(title = "Playback & Streaming") {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SettingsChipRow(
                        label = "Default Speed",
                        options = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f),
                        selected = settings.defaultSpeed,
                        labelOf = { "${it}x" },
                        onSelect = onUpdateSpeed
                    )

                    SettingsChipRow(
                        label = "Hold-to-Speed",
                        options = listOf(1.5f, 2.0f, 2.5f, 3.0f),
                        selected = settings.temporarySpeed,
                        labelOf = { "${it}x" },
                        onSelect = onUpdateTempSpeed
                    )

                    SettingsChipRow(
                        label = "Double-Tap Seek Step",
                        options = listOf(5, 10, 15, 30),
                        selected = settings.seekDurationSec,
                        labelOf = { "${it}s" },
                        onSelect = onUpdateSeekDuration
                    )

                    SettingsChipRow(
                        label = "Controls Auto-Hide",
                        options = listOf(3, 4, 6, 8),
                        selected = settings.controlsTimeoutSec,
                        labelOf = { "${it}s" },
                        onSelect = onUpdateControlsTimeout
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Default Aspect Ratio",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleSmall
                        )
                        AspectRatioMode.entries.chunked(3).forEach { rowModes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowModes.forEach { mode ->
                                    PrismChip(
                                        label = mode.label,
                                        selected = settings.defaultAspectRatio == mode.name,
                                        onClick = { onUpdateAspectRatio(mode.name) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Stream Buffer Profile",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StreamBufferMode.entries.forEach { mode ->
                                PrismChip(
                                    label = mode.shortLabel,
                                    selected = settings.streamBufferMode == mode,
                                    onClick = { onUpdateStreamBufferMode(mode) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Text(
                            text = settings.streamBufferMode.description,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Adaptive Quality Cap",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StreamingQualityLimit.entries.forEach { limit ->
                                PrismChip(
                                    label = limit.shortLabel,
                                    selected = settings.streamingQualityLimit == limit,
                                    onClick = { onUpdateStreamingQualityLimit(limit) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Text(
                            text = settings.streamingQualityLimit.description,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                PrismDivider()
                SettingsSwitchRow(
                    title = "Video Under Notch",
                    subtitle = "Extend landscape video into display cutout area",
                    checked = settings.videoUnderNotch,
                    onCheckedChange = onUpdateVideoUnderNotch
                )
                PrismDivider()
                SettingsSwitchRow(
                    title = "Resume Playback",
                    subtitle = "Continue local videos and streams from last position",
                    checked = settings.resumePlayback,
                    onCheckedChange = onUpdateResumePlayback
                )
                PrismDivider()
                SettingsSwitchRow(
                    title = "Keep Screen Awake",
                    subtitle = "Prevent display sleep during active playback",
                    checked = settings.keepScreenAwake,
                    onCheckedChange = onUpdateKeepAwake
                )
            }
        }

        // 4. GESTURE CONTROLS
        item {
            SettingsGroup(title = "Player Gestures") {
                SettingsSwitchRow(
                    title = "Brightness Swipe (Left)",
                    subtitle = "Slide vertically on the left edge to adjust brightness",
                    checked = settings.gestureBrightness,
                    onCheckedChange = onUpdateBrightnessGesture
                )
                PrismDivider()
                SettingsSwitchRow(
                    title = "Volume & Boost Swipe (Right)",
                    subtitle = "Slide vertically on the right edge (up to 200% boost)",
                    checked = settings.gestureVolume,
                    onCheckedChange = onUpdateVolumeGesture
                )
                PrismDivider()
                SettingsSwitchRow(
                    title = "Horizontal Seek Scrub",
                    subtitle = "Swipe horizontally across video to scrub timeline",
                    checked = settings.gestureSeek,
                    onCheckedChange = onUpdateSeekGesture
                )
            }
        }

        // 5. SUBTITLES (SEPARATED INTO DEDICATED CUSTOMIZATION SCREENS)
        item {
            val mainFont = SubtitleFontOption.fromId(settings.subtitleFont)
            val mainWeightLabel = when {
                settings.subtitleFontWeight.equals("BOLD", ignoreCase = true) -> "Bold"
                settings.subtitleFontWeight.equals("NORMAL", ignoreCase = true) -> "Normal"
                else -> "Default"
            }
            val pipStyle = settings.toPipSubtitleStyle()
            val pipFont = SubtitleFontOption.fromId(pipStyle.subtitleFontId)
            val pipWeightLabel = if (pipStyle.isBoldWeight) "Bold" else "Normal"

            SettingsGroup(title = "Subtitles") {
                SettingsActionRow(
                    title = "Main Player Subtitles",
                    subtitle = "${mainFont.label} · ${settings.subtitleFontSize}sp · $mainWeightLabel",
                    icon = Icons.Default.Subtitles,
                    accent = colors.accent,
                    accentSoft = colors.accentSoft,
                    onClick = onOpenMainSubtitleSettings,
                    testTag = "settings_main_subtitles_row"
                )
                PrismDivider()
                SettingsActionRow(
                    title = "PiP Subtitles",
                    subtitle = "${pipFont.label} · ${pipStyle.fontSizeSp}sp · $pipWeightLabel · ${pipStyle.backgroundOpacityPercent}% backdrop",
                    icon = Icons.Default.PictureInPictureAlt,
                    accent = colors.secondaryAccent,
                    accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                    onClick = onOpenPipSubtitleSettings,
                    testTag = "settings_pip_subtitles_row"
                )
            }
        }

        // 5B. TV CASTING (CHROMECAST & DLNA / UPnP)
        item {
            val selectedProtocol = settings.resolvedCastProtocolPreference()
            val selectedDisconnectBehavior = settings.resolvedCastDisconnectBehavior()
            SettingsGroup(title = "TV Casting (Chromecast & DLNA)") {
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
                PrismDivider()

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
                            useMonospace = false
                        )
                        Text(
                            text = selectedProtocol.description,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsChipRow(
                            label = "Disconnect Behavior",
                            options = CastDisconnectBehavior.entries,
                            selected = selectedDisconnectBehavior,
                            labelOf = { it.shortLabel },
                            onSelect = onUpdateCastDisconnectBehavior,
                            useMonospace = false
                        )
                        Text(
                            text = selectedDisconnectBehavior.description,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                PrismDivider()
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
                            imageVector = if (castState.isCastingActive) Icons.Default.CastConnected else Icons.Default.Dns,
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
                    icon = Icons.Default.Cast,
                    accent = colors.accent,
                    accentSoft = colors.accentSoft,
                    onClick = onOpenCastDiagnostics,
                    testTag = "settings_cast_diagnostics_row"
                )
            }
        }

        // 6. BACKUP & TRANSFER (SETTINGS & M3U PLAYLIST LINKS)
        item {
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
                                .clickable { backupBanner = null }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    PrismDivider()
                }

                SettingsActionRow(
                    title = "Export Settings",
                    subtitle = "Save theme, navigation, playback, gestures & subtitles to JSON",
                    icon = Icons.Default.Upload,
                    accent = colors.accent,
                    accentSoft = colors.accentSoft,
                    onClick = { exportSettingsLauncher.launch("prismplay_settings.json") },
                    testTag = "settings_export_settings_row"
                )
                PrismDivider()
                SettingsActionRow(
                    title = "Import Settings",
                    subtitle = "Restore app preferences from a PrismPlay JSON backup",
                    icon = Icons.Default.Download,
                    accent = colors.success,
                    accentSoft = colors.successSoft,
                    onClick = {
                        importSettingsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    testTag = "settings_import_settings_row"
                )
                PrismDivider()
                SettingsActionRow(
                    title = "Export M3U Playlist Links",
                    subtitle = if (remoteM3uPlaylistCount > 0) {
                        "Save $remoteM3uPlaylistCount remote IPTV M3U link(s), EPG & headers"
                    } else {
                        "No remote M3U links added yet"
                    },
                    icon = Icons.Default.Link,
                    accent = colors.secondaryAccent,
                    accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                    onClick = {
                        if (remoteM3uPlaylistCount == 0) {
                            val msg = "No remote M3U playlist links to export. Add an M3U link in IPTV first."
                            backupBanner = false to msg
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        } else {
                            exportM3uLinksLauncher.launch("prismplay_m3u_links.json")
                        }
                    },
                    testTag = "settings_export_m3u_links_row"
                )
                PrismDivider()
                SettingsActionRow(
                    title = "Import M3U Playlist Links",
                    subtitle = "Load remote M3U URLs from JSON backup or plain-text list",
                    icon = Icons.Default.CloudDownload,
                    accent = colors.accent,
                    accentSoft = colors.accentSoft,
                    onClick = {
                        importM3uLinksLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    testTag = "settings_import_m3u_links_row"
                )
            }
        }

        // 7. DIAGNOSTICS & LOGS
        item {
            SettingsGroup(title = "Diagnostics & Logs") {
                SettingsActionRow(
                    title = "Playback Logs",
                    subtitle = "$logCount events stored locally on device",
                    icon = Icons.Default.Description,
                    accent = colors.accent,
                    accentSoft = colors.accentSoft,
                    onClick = onOpenDiagnostics,
                    testTag = "view_logs_button"
                )
                PrismDivider()
                SettingsActionRow(
                    title = "Crash Reports",
                    subtitle = if (crashReportCount == 0) "No crashes recorded" else "$crashReportCount report(s) captured",
                    icon = Icons.Default.BugReport,
                    accent = if (crashReportCount > 0) colors.danger else colors.success,
                    accentSoft = if (crashReportCount > 0) colors.dangerSoft else colors.successSoft,
                    onClick = onOpenCrashReports,
                    testTag = "view_crash_reports_button"
                )
                PrismDivider()
                SettingsActionRow(
                    title = "Export TXT Report",
                    subtitle = "Save diagnostic report via Android file picker",
                    icon = Icons.Default.Download,
                    accent = colors.success,
                    accentSoft = colors.successSoft,
                    onClick = { exportLogsLauncher.launch("prismplay_diagnostics.txt") },
                    testTag = "export_logs_button"
                )
                PrismDivider()
                SettingsActionRow(
                    title = "Share Diagnostic Report",
                    subtitle = "Send sanitized playback & crash logs",
                    icon = Icons.Default.Share,
                    accent = colors.accent,
                    accentSoft = colors.accentSoft,
                    onClick = { DiagnosticsShareHelper.shareDiagnosticReport(context, useJson = false) },
                    testTag = "share_diagnostic_report_button"
                )
                PrismDivider()
                SettingsActionRow(
                    title = "Clear Local Logs",
                    subtitle = "Delete all diagnostic events and crash reports",
                    icon = Icons.Default.DeleteSweep,
                    accent = colors.danger,
                    accentSoft = colors.dangerSoft,
                    onClick = { showClearLogsConfirm = true },
                    testTag = "clear_logs_settings_button"
                )
            }
        }

        // 7. SOFTWARE UPDATES
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SOFTWARE UPDATES",
                    color = colors.textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                SettingsUpdateSectionCard(
                    updateState = updateState,
                    onCheckForUpdates = onCheckForUpdates,
                    onUpdateNow = onStartUpdateDownload,
                    onOpenReleaseDialog = onOpenUpdateDialog,
                    onOpenGitHubReleasePage = onOpenGitHubReleasePage,
                    onToggleUpdateNotifications = onToggleUpdateNotifications,
                    onNotifyLatestVersion = onNotifyLatestVersion
                )
            }
        }

        // 8. FEATURE GUIDE & ABOUT
        item {
            SettingsGroup(title = "Help & About") {
                SettingsActionRow(
                    title = "PrismPlay Feature Guide",
                    subtitle = "Interactive walkthrough, TV casting, IPTV guide, equalizer & live HUD audit",
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    accent = colors.accent,
                    accentSoft = colors.accentSoft,
                    onClick = { showGuideSheet = true },
                    testTag = "settings_open_guide_button"
                )
                PrismDivider()
                SettingsActionRow(
                    title = "About PrismPlay",
                    subtitle = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    icon = Icons.Default.Info,
                    accent = colors.secondaryAccent,
                    accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                    onClick = onNavigateToAbout,
                    testTag = "about_navigation_card"
                )
            }
        }
    }

    if (showGuideSheet) {
        PlayerGuideSheet(
            playerState = playerState,
            settings = settings,
            isInteractivePreviewFallback = playerState.uri.isBlank(),
            hasCompletedWalkthrough = hasCompletedWalkthrough,
            castState = castState,
            onPlayWalkthrough = { startFeatureId ->
                showGuideSheet = false
                onPlayWalkthrough(startFeatureId)
            },
            onDismiss = { showGuideSheet = false }
        )
    }

    if (showClearLogsConfirm) {
        PrismDialog(onDismissRequest = { showClearLogsConfirm = false }) {
            Text(
                text = "Clear Diagnostic Logs?",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "This permanently removes all local diagnostic logs and crash reports stored on this device.",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    style = PrismButtonStyle.TONAL,
                    onClick = { showClearLogsConfirm = false },
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Clear Logs",
                    style = PrismButtonStyle.DESTRUCTIVE,
                    onClick = {
                        showClearLogsConfirm = false
                        onClearDiagnosticLogs()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = PrismTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            color = colors.textMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        PrismCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            content = content
        )
    }
}

@Composable
private fun <T> SettingsChipRow(
    label: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    useMonospace: Boolean = true
) {
    val colors = PrismTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleSmall
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                PrismChip(
                    label = labelOf(option),
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    useMonospace = useMonospace,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.surfaceContainer,
                uncheckedBorderColor = colors.border
            )
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    accentSoft: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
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
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary
        )
    }
}

@Composable
private fun SmallSquareIconAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tint: Color = PrismTheme.colors.textPrimary
) {
    val colors = PrismTheme.colors
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surface)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else colors.textMuted.copy(alpha = 0.35f),
            modifier = Modifier.size(16.dp)
        )
    }
}
