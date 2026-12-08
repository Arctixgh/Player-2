package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.preferences.NavigationPosition
import com.example.data.preferences.NavigationStyle
import com.example.data.preferences.PlayerSettings
import com.example.data.preferences.StreamBufferMode
import com.example.data.preferences.StreamingQualityLimit
import com.example.diagnostics.DiagnosticsShareHelper
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassDialog
import com.example.ui.components.GlassSurface
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.GlassFillSubtle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiquidAccent
import com.example.ui.theme.LiquidAccentBright
import com.example.ui.theme.LiquidAccentSoft
import com.example.ui.theme.LiquidAmber
import com.example.ui.theme.LiquidOnAccent
import com.example.ui.theme.LiquidTextMuted
import com.example.ui.theme.LiquidTextPrimary
import com.example.ui.theme.LiquidTextSecondary
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismMagenta
import com.example.ui.theme.PrismMint
import com.example.ui.theme.SubtitleFontOption

@Composable
fun SettingsScreen(
    settings: PlayerSettings,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    // Theme Appearance
    onUpdateThemeMode: (AppThemeMode) -> Unit,
    // Swappable Navigation Customization
    onUpdateNavStyle: (NavigationStyle) -> Unit,
    onUpdateNavPosition: (NavigationPosition) -> Unit,
    onUpdateNavCompactMode: (Boolean) -> Unit,
    onUpdateNavShowLabels: (Boolean) -> Unit,
    onMoveNavItem: (id: String, direction: Int) -> Unit,
    onToggleNavItemVisibility: (id: String) -> Unit,
    // Playback & Gesture Settings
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
    onUpdateStreamingQualityLimit: (StreamingQualityLimit) -> Unit = {},
    logCount: Int = 0,
    crashReportCount: Int = 0,
    onOpenDiagnostics: () -> Unit = {},
    onOpenCrashReports: () -> Unit = {},
    onClearDiagnosticLogs: () -> Unit = {},
    onNavigateToAbout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showClearLogsConfirm by remember { mutableStateOf(false) }

    val exportLogsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            DiagnosticsShareHelper.writeDiagnosticToUri(context, uri, useJson = false)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(
            top = topNavClearance + 14.dp,
            bottom = bottomNavClearance + 24.dp,
            start = 20.dp,
            end = 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Prism Settings",
                    color = LiquidTextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = OutfitFontFamily
                )
                Text(
                    text = "Navigation dock, gestures, subtitles & cinema engine",
                    color = LiquidTextSecondary,
                    fontSize = 12.sp,
                    fontFamily = PlusJakartaFontFamily
                )
            }
        }

        // 0. APPEARANCE & THEME MODE (SYSTEM / DARK / LIGHT)
        item {
            SettingsSectionTitle("Appearance & Theme", Icons.Default.DarkMode, LiquidAccentBright)
            Spacer(modifier = Modifier.height(8.dp))
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                fillColor = GlassFillLight,
                accentHighlight = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Prism Glass Theme",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Text(
                        text = "Choose Dark Cinema Glass, Crisp Light Glass, or follow your device system theme",
                        color = LiquidTextSecondary,
                        fontSize = 11.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            GlassChipOption(
                                label = mode.label,
                                selected = settings.themeMode == mode,
                                onClick = { onUpdateThemeMode(mode) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // 1. SWAPPABLE NAVIGATION SYSTEM CUSTOMIZER
        item {
            SettingsSectionTitle("Navigation Bar Customizer", Icons.Default.Navigation, LiquidAccentBright)
            Spacer(modifier = Modifier.height(8.dp))
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                fillColor = GlassFillLight,
                accentHighlight = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Navigation Style (Live Swap)",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NavigationStyle.entries.forEach { style ->
                            val selected = settings.navStyle == style
                            GlassSurface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onUpdateNavStyle(style) }
                                    .testTag("nav_style_${style.name.lowercase()}"),
                                shape = RoundedCornerShape(16.dp),
                                fillColor = if (selected) LiquidAccentSoft else GlassFillSubtle,
                                accentHighlight = selected
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 11.dp)
                                ) {
                                    Text(
                                        text = style.label,
                                        color = if (selected) LiquidAccentBright else LiquidTextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        fontFamily = OutfitFontFamily
                                    )
                                    Text(
                                        text = style.description,
                                        color = LiquidTextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = PlusJakartaFontFamily
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "Bar Position",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NavigationPosition.entries.forEach { pos ->
                            val selected = settings.navPosition == pos
                            GlassChipOption(
                                label = pos.label,
                                selected = selected,
                                onClick = { onUpdateNavPosition(pos) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    SettingsToggleRow(
                        title = "Compact Navigation Mode",
                        subtitle = "Tighter bar height and spacing",
                        checked = settings.navCompactMode,
                        onCheckedChange = onUpdateNavCompactMode
                    )

                    SettingsToggleRow(
                        title = "Show Destination Labels",
                        subtitle = "Switch between icon + label or icon-only",
                        checked = settings.navShowLabels,
                        onCheckedChange = onUpdateNavShowLabels
                    )

                    Text(
                        text = "Order & Visibility",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        settings.navOrder.forEachIndexed { idx, navId ->
                            val isCore = navId == "HOME" || navId == "SETTINGS"
                            val isHidden = navId in settings.navHiddenItems
                            GlassSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                fillColor = GlassFillSubtle
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = navId.lowercase().replaceFirstChar { it.uppercase() },
                                        color = if (isHidden) LiquidTextSecondary else LiquidTextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = OutfitFontFamily,
                                        modifier = Modifier.weight(1f)
                                    )

                                    IconButton(
                                        onClick = { onMoveNavItem(navId, -1) },
                                        enabled = idx > 0,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowUpward,
                                            contentDescription = "Move Up",
                                            tint = if (idx > 0) LiquidTextPrimary else LiquidTextMuted.copy(alpha = 0.45f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { onMoveNavItem(navId, 1) },
                                        enabled = idx < settings.navOrder.lastIndex,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDownward,
                                            contentDescription = "Move Down",
                                            tint = if (idx < settings.navOrder.lastIndex) LiquidTextPrimary else LiquidTextMuted.copy(alpha = 0.45f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(6.dp))

                                    if (!isCore) {
                                        Switch(
                                            checked = !isHidden,
                                            onCheckedChange = { onToggleNavItemVisibility(navId) },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = LiquidOnAccent,
                                                checkedTrackColor = LiquidAccent
                                            )
                                        )
                                    } else {
                                        Text(
                                            text = "Pinned",
                                            color = PrismMint,
                                            fontSize = 11.sp,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. PLAYBACK ENGINE SETTINGS
        item {
            SettingsSectionTitle("Playback Engine", Icons.Default.Speed, PrismMint)
            Spacer(modifier = Modifier.height(8.dp))
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                fillColor = GlassFillSubtle
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Online Stream Buffer & Low-Internet Mode",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StreamBufferMode.entries.forEach { mode ->
                            val selected = settings.streamBufferMode == mode
                            GlassSurface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onUpdateStreamBufferMode(mode) }
                                    .testTag("stream_buffer_mode_${mode.name.lowercase()}"),
                                shape = RoundedCornerShape(15.dp),
                                fillColor = if (selected) LiquidAccentSoft else GlassFillSubtle,
                                accentHighlight = selected
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 13.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = mode.label,
                                        color = if (selected) LiquidAccentBright else LiquidTextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        fontFamily = OutfitFontFamily
                                    )
                                    Text(
                                        text = mode.description,
                                        color = LiquidTextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = PlusJakartaFontFamily
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "Default Speed",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                            GlassChipOption(
                                label = "${speed}x",
                                selected = settings.defaultSpeed == speed,
                                onClick = { onUpdateSpeed(speed) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = "Long-Press Temporary Speed",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1.5f, 2.0f, 3.0f).forEach { speed ->
                            GlassChipOption(
                                label = "${speed}x",
                                selected = settings.temporarySpeed == speed,
                                onClick = { onUpdateTempSpeed(speed) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = "Double-Tap Seek Step",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(5, 10, 15, 30).forEach { sec ->
                            GlassChipOption(
                                label = "${sec}s",
                                selected = settings.seekDurationSec == sec,
                                onClick = { onUpdateSeekDuration(sec) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = "Default Aspect Ratio",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "BEST_FIT" to "Best Fit",
                                "FIT_SCREEN" to "Fit Screen",
                                "FILL" to "Fill"
                            ).forEach { (key, label) ->
                                GlassChipOption(
                                    label = label,
                                    selected = settings.defaultAspectRatio == key,
                                    onClick = { onUpdateAspectRatio(key) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "16:9" to "16:9",
                                "4:3" to "4:3",
                                "CENTER" to "Center"
                            ).forEach { (key, label) ->
                                GlassChipOption(
                                    label = label,
                                    selected = settings.defaultAspectRatio == key,
                                    onClick = { onUpdateAspectRatio(key) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    SettingsToggleRow(
                        title = "Notch Display (Video Under Notch)",
                        subtitle = "Extend playback into display cutout areas",
                        checked = settings.videoUnderNotch,
                        onCheckedChange = onUpdateVideoUnderNotch
                    )

                    Text(
                        text = "Controls Auto-Hide Delay",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(3, 4, 6, 8).forEach { sec ->
                            GlassChipOption(
                                label = "${sec}s",
                                selected = settings.controlsTimeoutSec == sec,
                                onClick = { onUpdateControlsTimeout(sec) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    SettingsToggleRow(
                        title = "Resume From Last Position",
                        subtitle = "Automatically restore saved playback progress",
                        checked = settings.resumePlayback,
                        onCheckedChange = onUpdateResumePlayback
                    )

                    SettingsToggleRow(
                        title = "Keep Screen Awake",
                        subtitle = "Prevent display sleep during playback",
                        checked = settings.keepScreenAwake,
                        onCheckedChange = onUpdateKeepAwake
                    )
                }
            }
        }

        // 3. GESTURE CONTROLS
        item {
            SettingsSectionTitle("Gesture Controls", Icons.Default.TouchApp, LiquidAmber)
            Spacer(modifier = Modifier.height(8.dp))
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                fillColor = GlassFillSubtle
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsToggleRow(
                        title = "Brightness Swipe (Left Edge)",
                        subtitle = "Slide up or down on left side to adjust brightness",
                        checked = settings.gestureBrightness,
                        onCheckedChange = onUpdateBrightnessGesture
                    )
                    SettingsToggleRow(
                        title = "Volume Swipe (Right Edge)",
                        subtitle = "Slide up or down on right side to adjust volume",
                        checked = settings.gestureVolume,
                        onCheckedChange = onUpdateVolumeGesture
                    )
                    SettingsToggleRow(
                        title = "Horizontal Timeline Swipe",
                        subtitle = "Swipe left or right across video to scrub position",
                        checked = settings.gestureSeek,
                        onCheckedChange = onUpdateSeekGesture
                    )
                }
            }
        }

        // 4. SUBTITLES
        item {
            SettingsSectionTitle("Subtitle Appearance", Icons.Default.Subtitles, PrismMagenta)
            Spacer(modifier = Modifier.height(8.dp))
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                fillColor = GlassFillSubtle
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Subtitle Font (Bold Styles)",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SubtitleFontOption.entries.chunked(2).forEach { rowFonts ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowFonts.forEach { fontOpt ->
                                    val active = settings.subtitleFont.equals(fontOpt.id, ignoreCase = true)
                                    GlassSurface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onUpdateSubtitleFont(fontOpt.id) }
                                            .testTag("subtitle_font_${fontOpt.id.lowercase()}"),
                                        shape = RoundedCornerShape(13.dp),
                                        fillColor = if (active) LiquidAccentSoft else GlassFillSubtle,
                                        accentHighlight = active
                                    ) {
                                        Text(
                                            text = fontOpt.label,
                                            color = if (active) LiquidAccentBright else LiquidTextSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = fontOpt.fontWeight,
                                            fontFamily = fontOpt.fontFamily,
                                            maxLines = 1,
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                                if (rowFonts.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Live Bold Subtitle Preview Strip
                    val previewFont = SubtitleFontOption.fromId(settings.subtitleFont)
                    val previewFg = try { Color(android.graphics.Color.parseColor(settings.subtitleTextColor)) } catch (_: Exception) { Color.White }
                    val previewBg = try { Color(android.graphics.Color.parseColor(settings.subtitleBackgroundColor)) } catch (_: Exception) { Color(0x99090B10) }
                    val previewShadow = when (settings.subtitleEdgeType) {
                        "DROP_SHADOW" -> Shadow(color = Color.Black.copy(alpha = 0.9f), offset = Offset(3f, 3f), blurRadius = 4f)
                        "NONE" -> null
                        else -> Shadow(color = Color.Black.copy(alpha = 0.95f), offset = Offset(0f, 0f), blurRadius = 6f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0A1420))
                            .padding(vertical = 12.dp, horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(previewBg)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "PrismPlay Bold Subtitle Preview",
                                color = previewFg,
                                fontSize = (settings.subtitleFontSize.coerceIn(14, 22)).sp,
                                fontFamily = previewFont.fontFamily,
                                fontWeight = previewFont.fontWeight,
                                textAlign = TextAlign.Center,
                                style = previewShadow?.let { TextStyle(shadow = it) } ?: TextStyle.Default
                            )
                        }
                    }

                    Text(
                        text = "Font Size",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(14, 18, 24, 30).forEach { spSize ->
                            GlassChipOption(
                                label = "${spSize}sp",
                                selected = settings.subtitleFontSize == spSize,
                                onClick = { onUpdateSubtitleFontSize(spSize) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = "Text Color",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green").forEach { (hex, label) ->
                            GlassChipOption(
                                label = label,
                                selected = settings.subtitleTextColor.equals(hex, ignoreCase = true),
                                onClick = { onUpdateSubtitleTextColor(hex) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = "Backdrop Style",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "#99090B10" to "Glass",
                            "#CC040A12" to "Dark",
                            "#00000000" to "Clear"
                        ).forEach { (hex, label) ->
                            GlassChipOption(
                                label = label,
                                selected = settings.subtitleBackgroundColor.equals(hex, ignoreCase = true),
                                onClick = { onUpdateSubtitleBackgroundColor(hex) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = "Position",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("TOP" to "Top", "CENTER" to "Center", "BOTTOM" to "Bottom").forEach { (pos, label) ->
                            GlassChipOption(
                                label = label,
                                selected = settings.subtitlePosition.equals(pos, ignoreCase = true),
                                onClick = { onUpdateSubtitlePosition(pos) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = "Edge Style",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("OUTLINE" to "Outline", "DROP_SHADOW" to "Shadow", "NONE" to "None").forEach { (edge, label) ->
                            GlassChipOption(
                                label = label,
                                selected = settings.subtitleEdgeType.equals(edge, ignoreCase = true),
                                onClick = { onUpdateSubtitleEdgeType(edge) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 5. PLAYBACK & DIAGNOSTICS (STREAMING QUALITY CAP, BUFFER, LOGS, CRASH REPORTS)
        item {
            SettingsSectionTitle("Playback & Diagnostics", Icons.Default.Terminal, LiquidAccentBright)
            Spacer(modifier = Modifier.height(8.dp))
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("playback_diagnostics_section"),
                shape = RoundedCornerShape(22.dp),
                fillColor = GlassFillLight,
                accentHighlight = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Streaming Quality Limit",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Text(
                        text = settings.streamingQualityLimit.description,
                        color = LiquidTextSecondary,
                        fontSize = 11.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StreamingQualityLimit.entries.forEach { limit ->
                            GlassChipOption(
                                label = limit.shortLabel,
                                selected = settings.streamingQualityLimit == limit,
                                onClick = { onUpdateStreamingQualityLimit(limit) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quality_limit_${limit.name.lowercase()}")
                            )
                        }
                    }

                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        fillColor = GlassFillSubtle
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Buffer Configuration: ${settings.streamBufferMode.label}",
                                color = PrismMint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                            Text(
                                text = "Memory-bounded loader (${settings.streamBufferMode.minBufferMs / 1000}s–${settings.streamBufferMode.maxBufferMs / 1000}s) with auto network recovery",
                                color = LiquidTextSecondary,
                                fontSize = 11.sp,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                    }

                    DiagnosticsActionRow(
                        title = "Logs & Diagnostics",
                        subtitle = "$logCount diagnostic events recorded locally",
                        icon = Icons.Default.Terminal,
                        accent = LiquidAccentBright,
                        onClick = onOpenDiagnostics,
                        testTag = "open_logs_diagnostics_button"
                    )

                    DiagnosticsActionRow(
                        title = "View Crash Reports",
                        subtitle = if (crashReportCount > 0) "$crashReportCount crash report(s) captured on device" else "No uncaught crashes recorded",
                        icon = Icons.Default.BugReport,
                        accent = if (crashReportCount > 0) PrismMagenta else PrismMint,
                        onClick = onOpenCrashReports,
                        testTag = "view_crash_reports_button"
                    )

                    DiagnosticsActionRow(
                        title = "Export Logs",
                        subtitle = "Save structured diagnostic TXT report via Android file picker",
                        icon = Icons.Default.Download,
                        accent = PrismMint,
                        onClick = { exportLogsLauncher.launch("prismplay_diagnostics.txt") },
                        testTag = "export_logs_button"
                    )

                    DiagnosticsActionRow(
                        title = "Share Diagnostic Report",
                        subtitle = "Send local playback & crash report via Android share sheet",
                        icon = Icons.Default.Share,
                        accent = LiquidAccentBright,
                        onClick = { DiagnosticsShareHelper.shareDiagnosticReport(context, useJson = false) },
                        testTag = "share_diagnostic_report_button"
                    )

                    DiagnosticsActionRow(
                        title = "Clear Logs",
                        subtitle = "Delete all local playback logs and crash reports",
                        icon = Icons.Default.DeleteSweep,
                        accent = com.example.ui.theme.LiquidCoral,
                        onClick = { showClearLogsConfirm = true },
                        testTag = "clear_logs_settings_button"
                    )
                }
            }
        }

        // 6. ABOUT PRISMPLAY
        item {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToAbout)
                    .testTag("about_navigation_card"),
                shape = RoundedCornerShape(20.dp),
                fillColor = GlassFillLight,
                accentHighlight = true
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(LiquidAccentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = LiquidAccentBright,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "About PrismPlay",
                                color = LiquidTextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily
                            )
                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Aurora Prism Edition",
                                color = PrismMint,
                                fontSize = 11.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = LiquidTextSecondary
                    )
                }
            }
        }
    }

    if (showClearLogsConfirm) {
        GlassDialog(onDismissRequest = { showClearLogsConfirm = false }) {
            Text(
                text = "Clear Diagnostic Logs?",
                color = LiquidTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "This permanently deletes all local diagnostic logs and crash reports stored on your device.",
                color = LiquidTextSecondary,
                fontSize = 13.sp,
                fontFamily = PlusJakartaFontFamily
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    text = "Cancel",
                    isPrimary = false,
                    onClick = { showClearLogsConfirm = false },
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = "Clear Logs",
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
private fun SettingsSectionTitle(title: String, icon: ImageVector, accentColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(16.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(accentColor, PrismMint)))
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            color = LiquidTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = OutfitFontFamily
        )
    }
}

@Composable
private fun GlassChipOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        fillColor = if (selected) LiquidAccentSoft else GlassFillSubtle,
        accentHighlight = selected
    ) {
        Text(
            text = label,
            color = if (selected) LiquidAccentBright else LiquidTextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 8.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = LiquidTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = OutfitFontFamily
            )
            Text(
                text = subtitle,
                color = LiquidTextSecondary,
                fontSize = 11.sp,
                fontFamily = PlusJakartaFontFamily
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LiquidOnAccent,
                checkedTrackColor = LiquidAccent
            )
        )
    }
}

@Composable
private fun DiagnosticsActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(15.dp),
        fillColor = GlassFillSubtle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = title,
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OutfitFontFamily
                    )
                    Text(
                        text = subtitle,
                        color = LiquidTextSecondary,
                        fontSize = 11.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = LiquidTextSecondary
            )
        }
    }
}

