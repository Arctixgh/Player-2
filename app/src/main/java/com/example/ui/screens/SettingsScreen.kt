package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.preferences.NavigationStyle
import com.example.data.preferences.PlayerSettings
import com.example.data.preferences.StreamBufferMode
import com.example.data.preferences.StreamingQualityLimit
import com.example.diagnostics.DiagnosticsShareHelper
import com.example.player.AspectRatioMode
import com.example.ui.components.ALL_PRISM_NAV_ITEMS
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismChip
import com.example.ui.components.PrismDialog
import com.example.ui.components.PrismDivider
import com.example.ui.components.PrismSegmentedControl
import com.example.ui.components.PrismTopBar
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PrismColorTheme
import com.example.ui.theme.PrismColorTokens
import com.example.ui.theme.PrismTheme
import com.example.ui.theme.SubtitleFontOption
import com.example.ui.theme.previewTokensForTheme

@Composable
fun SettingsScreen(
    settings: PlayerSettings,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    onUpdateThemeMode: (AppThemeMode) -> Unit,
    onUpdateColorTheme: (PrismColorTheme) -> Unit,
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
    onUpdateSubtitleFontSize: (Int) -> Unit,
    onUpdateSubtitleTextColor: (String) -> Unit,
    onUpdateSubtitleBackgroundColor: (String) -> Unit,
    onUpdateSubtitlePosition: (String) -> Unit,
    onUpdateSubtitleEdgeType: (String) -> Unit,
    onUpdateSubtitleFont: (String) -> Unit,
    onUpdateAspectRatio: (String) -> Unit,
    onUpdateVideoUnderNotch: (Boolean) -> Unit,
    onUpdateStreamingQualityLimit: (StreamingQualityLimit) -> Unit,
    logCount: Int,
    crashReportCount: Int,
    onOpenDiagnostics: () -> Unit,
    onOpenCrashReports: () -> Unit,
    onClearDiagnosticLogs: () -> Unit,
    onNavigateToAbout: () -> Unit
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors
    var showNavOrderEditor by remember { mutableStateOf(false) }
    var showClearLogsConfirm by remember { mutableStateOf(false) }

    val exportLogsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            DiagnosticsShareHelper.writeDiagnosticToUri(context, uri, useJson = false)
        }
    }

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
                modifier = Modifier.padding(horizontal = 0.dp)
            )
        }

        // 1. APPEARANCE
        item {
            val systemDark = isSystemInDarkTheme()
            SettingsGroup(title = "Appearance") {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Color Theme",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Tap any palette to recolor the entire app",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        PrismBadge(text = settings.colorTheme.label)
                    }

                    val themeRows = remember { PrismColorTheme.entries.chunked(2) }
                    Column(
                        modifier = Modifier.testTag("color_theme_grid"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        themeRows.forEach { rowThemes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowThemes.forEach { theme ->
                                    val preview = previewTokensForTheme(
                                        colorTheme = theme,
                                        systemDark = systemDark,
                                        themeMode = settings.themeMode
                                    )
                                    ColorThemePreviewCard(
                                        theme = theme,
                                        preview = preview,
                                        selected = settings.colorTheme == theme,
                                        onClick = { onUpdateColorTheme(theme) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowThemes.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                PrismDivider()

                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Theme Mode",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    PrismSegmentedControl(
                        items = AppThemeMode.entries,
                        selectedItem = settings.themeMode,
                        labelProvider = { it.label },
                        onSelect = onUpdateThemeMode,
                        testTagPrefix = "theme_mode"
                    )
                }
            }
        }

        // 2. NAVIGATION BAR
        item {
            SettingsGroup(title = "Navigation Bar") {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Bar Style",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NavigationStyle.entries.forEach { style ->
                            val selected = settings.navStyle == style
                            PrismCard(
                                shape = RoundedCornerShape(12.dp),
                                containerColor = if (selected) colors.accentSoft else colors.surfaceSubtle,
                                borderColor = if (selected) colors.accent else colors.borderSubtle,
                                onClick = { onUpdateNavStyle(style) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = style.label,
                                            color = if (selected) colors.accent else colors.textPrimary,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = style.description,
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    if (selected) {
                                        PrismBadge(text = "Active")
                                    }
                                }
                            }
                        }
                    }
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

        // 5. SUBTITLE APPEARANCE
        item {
            val previewFont = SubtitleFontOption.fromId(settings.subtitleFont)
            val previewFg = try {
                Color(android.graphics.Color.parseColor(settings.subtitleTextColor))
            } catch (_: Exception) { Color.White }
            val previewBg = try {
                Color(android.graphics.Color.parseColor(settings.subtitleBackgroundColor))
            } catch (_: Exception) { Color(0x80000000) }
            val previewShadow = when (settings.subtitleEdgeType) {
                "DROP_SHADOW" -> Shadow(Color.Black.copy(alpha = 0.9f), Offset(3f, 3f), 4f)
                "NONE" -> null
                else -> Shadow(Color.Black.copy(alpha = 0.95f), Offset(0f, 0f), 6f)
            }

            SettingsGroup(title = "Subtitle Appearance") {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Live Cinema Preview Box
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(78.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PlayerPalette.background),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(previewBg)
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Subtitles look crisp and legible",
                                color = previewFg,
                                fontSize = settings.subtitleFontSize.coerceIn(13, 24).sp,
                                fontFamily = previewFont.fontFamily,
                                fontWeight = previewFont.fontWeight,
                                textAlign = TextAlign.Center,
                                style = previewShadow?.let { TextStyle(shadow = it) } ?: TextStyle.Default
                            )
                        }
                    }

                    SettingsChipRow(
                        label = "Text Size",
                        options = listOf(14, 18, 22, 28),
                        selected = settings.subtitleFontSize,
                        labelOf = { "${it}sp" },
                        onSelect = onUpdateSubtitleFontSize
                    )

                    SettingsChipRow(
                        label = "Text Color",
                        options = listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green"),
                        selected = listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green")
                            .firstOrNull { it.first.equals(settings.subtitleTextColor, ignoreCase = true) }
                            ?: ("#FFFFFF" to "White"),
                        labelOf = { it.second },
                        onSelect = { onUpdateSubtitleTextColor(it.first) },
                        useMonospace = false
                    )

                    SettingsChipRow(
                        label = "Backdrop",
                        options = listOf("#80000000" to "Soft", "#CC040A12" to "Solid", "#00000000" to "None"),
                        selected = listOf("#80000000" to "Soft", "#CC040A12" to "Solid", "#00000000" to "None")
                            .firstOrNull { it.first.equals(settings.subtitleBackgroundColor, ignoreCase = true) }
                            ?: ("#80000000" to "Soft"),
                        labelOf = { it.second },
                        onSelect = { onUpdateSubtitleBackgroundColor(it.first) },
                        useMonospace = false
                    )

                    SettingsChipRow(
                        label = "Position",
                        options = listOf("TOP" to "Top", "CENTER" to "Center", "BOTTOM" to "Bottom"),
                        selected = listOf("TOP" to "Top", "CENTER" to "Center", "BOTTOM" to "Bottom")
                            .firstOrNull { it.first.equals(settings.subtitlePosition, ignoreCase = true) }
                            ?: ("BOTTOM" to "Bottom"),
                        labelOf = { it.second },
                        onSelect = { onUpdateSubtitlePosition(it.first) },
                        useMonospace = false
                    )

                    SettingsChipRow(
                        label = "Edge Style",
                        options = listOf("OUTLINE" to "Outline", "DROP_SHADOW" to "Shadow", "NONE" to "None"),
                        selected = listOf("OUTLINE" to "Outline", "DROP_SHADOW" to "Shadow", "NONE" to "None")
                            .firstOrNull { it.first.equals(settings.subtitleEdgeType, ignoreCase = true) }
                            ?: ("OUTLINE" to "Outline"),
                        labelOf = { it.second },
                        onSelect = { onUpdateSubtitleEdgeType(it.first) },
                        useMonospace = false
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Subtitle Typeface",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleSmall
                        )
                        SubtitleFontOption.entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { fontOpt ->
                                    val active = settings.subtitleFont.equals(fontOpt.id, ignoreCase = true)
                                    PrismCard(
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("settings_subtitle_font_${fontOpt.id.lowercase()}"),
                                        shape = RoundedCornerShape(10.dp),
                                        containerColor = if (active) colors.accentSoft else colors.surfaceSubtle,
                                        borderColor = if (active) colors.accent else colors.borderSubtle,
                                        onClick = { onUpdateSubtitleFont(fontOpt.id) }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 10.dp, horizontal = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = fontOpt.label,
                                                color = if (active) colors.accent else colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontFamily = fontOpt.fontFamily,
                                                fontWeight = fontOpt.fontWeight,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. DIAGNOSTICS & LOGS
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

        // 7. ABOUT
        item {
            PrismCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("about_navigation_card"),
                shape = RoundedCornerShape(16.dp),
                onClick = onNavigateToAbout
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "About PrismPlay",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily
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
        }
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
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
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

@Composable
private fun ColorThemePreviewCard(
    theme: PrismColorTheme,
    preview: PrismColorTokens,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors

    PrismCard(
        modifier = modifier
            .heightIn(min = 84.dp)
            .testTag("color_theme_${theme.name.lowercase()}"),
        shape = RoundedCornerShape(12.dp),
        containerColor = if (selected) colors.accentSoft else colors.surfaceSubtle,
        borderColor = if (selected) colors.accent else colors.borderSubtle,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact palette preview strip: background, surface card, primary accent & secondary accent
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(preview.background)
                    .border(1.dp, preview.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 5.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(preview.surfaceElevated)
                        .border(0.5.dp, preview.borderSubtle, RoundedCornerShape(4.dp))
                )
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(preview.accent)
                )
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(preview.secondaryAccent)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = theme.label,
                        color = if (selected) colors.accent else colors.textPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = theme.subtitle,
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (selected) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Selected theme",
                        tint = colors.accent,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

