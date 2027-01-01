package com.prismplay.player

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.data.preferences.StreamBufferMode
import com.prismplay.ui.components.LocalSheetWideLayout
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismSlider
import com.prismplay.ui.components.PrismTextField
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.SubtitleFontOption
import kotlin.math.roundToInt

enum class PlayerMenuTab(
    val id: String,
    val label: String,
    val sheetTitle: String,
    val sheetSubtitle: String
) {
    AUDIO(
        id = "audio",
        label = "Audio",
        sheetTitle = "Audio & Booster",
        sheetSubtitle = "Tracks, sync offset, 200% boost & 10-band EQ"
    ),
    SUBTITLES(
        id = "subtitles",
        label = "Subs",
        sheetTitle = "Subtitles",
        sheetSubtitle = "Tracks, sync delay, files & caption styling"
    ),
    VIDEO(
        id = "video",
        label = "Video",
        sheetTitle = "Video & Quality",
        sheetSubtitle = "Speed, resolution, aspect ratio, notch & enhance"
    ),
    TOOLS(
        id = "tools",
        label = "Tools",
        sheetTitle = "Playback Tools",
        sheetSubtitle = "HUD presets, sleep timer, loop & stream stats"
    )
}

/**
 * Targeted sub-sections inside the Video tab so Standard dock buttons
 * (Speed, Quality, Aspect Ratio / Display) jump directly to the exact control
 * the user tapped instead of always landing on Playback Speed.
 */
enum class VideoMenuSection(
    val id: String,
    val label: String,
    val sheetTitle: String,
    val sheetSubtitle: String
) {
    SPEED(
        id = "speed",
        label = "Speed",
        sheetTitle = "Playback Speed",
        sheetSubtitle = "Playback rate & temporary hold speed"
    ),
    QUALITY(
        id = "quality",
        label = "Quality",
        sheetTitle = "Video Quality",
        sheetSubtitle = "Adaptive resolution & anti-buffer mode"
    ),
    DISPLAY(
        id = "display",
        label = "Display",
        sheetTitle = "Aspect Ratio & Display",
        sheetSubtitle = "Framing, notch handling, rotation & color"
    )
}

@Composable
fun UnifiedPlayerMenuSheet(
    activeTab: PlayerMenuTab,
    onSelectTab: (PlayerMenuTab) -> Unit,
    state: PlayerUiState,
    hudPreset: HudPreset,
    quickMenuHiddenControls: Set<String> = emptySet(),
    activeVideoSection: VideoMenuSection = VideoMenuSection.SPEED,
    navigationToken: Long = 0L,
    onSelectVideoSection: (VideoMenuSection) -> Unit = {},
    videoUnderNotch: Boolean,
    streamBufferMode: StreamBufferMode,
    subtitleFontSize: Int,
    subtitleTextColor: String,
    subtitleBackgroundColor: String,
    subtitlePosition: String,
    subtitleEdgeType: String,
    subtitleFont: String,
    currentZoomScale: Float = VideoZoomState.MIN_ZOOM_SCALE,
    isStatsOverlayVisible: Boolean = false,
    isVideoEnhancementActive: Boolean = false,
    queueCount: Int = 0,
    onSelectHudPreset: (HudPreset) -> Unit = {},
    onSelectAudioTrack: (AudioTrackItem) -> Unit,
    onToggleMute: () -> Unit,
    onAdjustAudioDelay: (Long) -> Unit,
    onChangeAudioBoost: (Int) -> Unit,
    onOpenEqualizerSheet: () -> Unit,
    onSelectSubtitleTrack: (SubtitleTrackItem?) -> Unit,
    onLoadExternalSubtitle: (Uri) -> Unit,
    onLoadUrlSubtitle: (String) -> Unit,
    onAdjustSubtitleDelay: (Long) -> Unit,
    onChangeSubtitleFontSize: (Int) -> Unit,
    onChangeSubtitleTextColor: (String) -> Unit,
    onChangeSubtitleBackgroundColor: (String) -> Unit,
    onChangeSubtitlePosition: (String) -> Unit,
    onChangeSubtitleEdgeType: (String) -> Unit,
    onChangeSubtitleFont: (String) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectTempSpeed: (Float) -> Unit,
    onSelectQuality: (VideoTrackItem?) -> Unit,
    onSelectBufferMode: (StreamBufferMode) -> Unit,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    onToggleVideoUnderNotch: (Boolean) -> Unit,
    onRotateScreen: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onResetZoom: () -> Unit,
    onToggleStatsOverlay: () -> Unit,
    onOpenVideoEnhancementSheet: () -> Unit,
    onOpenCustomizationCenter: () -> Unit,
    onOpenQueueDrawer: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleLockScreen: () -> Unit,
    onCopyUrl: () -> Unit,
    onOpenGuide: () -> Unit,
    onStepFrame: (Boolean) -> Unit,
    onSetPointA: () -> Unit,
    onSetPointB: () -> Unit,
    onClearABRepeat: () -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onStartCustomSleepTimer: (Int, Int) -> Unit,
    onTogglePauseSleepTimer: () -> Unit,
    onResetSleepTimer: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onSetSleepTimerEndOfTrack: () -> Unit = {},
    onJumpToTimestamp: (Long) -> Unit,
    onOpenBackgroundQueueHub: () -> Unit = {},
    onOpenGestureSpeedHub: () -> Unit = {},
    onOpenIptvZapperHub: (() -> Unit)? = null,
    isCastingActive: Boolean = false,
    onOpenCastQuickActions: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetScrollState = rememberScrollState()
    LaunchedEffect(activeTab, activeVideoSection, navigationToken) {
        sheetScrollState.scrollTo(0)
    }

    val resolvedTitle = if (activeTab == PlayerMenuTab.VIDEO) {
        activeVideoSection.sheetTitle
    } else {
        activeTab.sheetTitle
    }
    val resolvedSubtitle = if (activeTab == PlayerMenuTab.VIDEO) {
        activeVideoSection.sheetSubtitle
    } else {
        activeTab.sheetSubtitle
    }

    PrismBottomSheet(
        title = resolvedTitle,
        subtitle = resolvedSubtitle,
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true,
        scrollState = sheetScrollState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("unified_player_menu_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            UnifiedMenuTabBar(
                activeTab = activeTab,
                onSelectTab = onSelectTab
            )

            when (activeTab) {
                PlayerMenuTab.AUDIO -> {
                    UnifiedAudioTabContent(
                        tracks = state.audioTracks,
                        isMuted = state.isMuted,
                        audioDelayMs = state.audioDelayMs,
                        audioBoostPercent = state.audioBoostPercent,
                        equalizer = state.equalizer,
                        onSelectTrack = onSelectAudioTrack,
                        onToggleMute = onToggleMute,
                        onAdjustAudioDelay = onAdjustAudioDelay,
                        onChangeAudioBoost = onChangeAudioBoost,
                        onOpenEqualizerSheet = onOpenEqualizerSheet,
                        onDismiss = onDismiss
                    )
                }

                PlayerMenuTab.SUBTITLES -> {
                    UnifiedSubtitlesTabContent(
                        tracks = state.subtitleTracks,
                        subtitleDelayMs = state.subtitleDelayMs,
                        fontSize = subtitleFontSize,
                        textColor = subtitleTextColor,
                        backgroundColor = subtitleBackgroundColor,
                        subtitlePosition = subtitlePosition,
                        subtitleEdgeType = subtitleEdgeType,
                        subtitleFont = subtitleFont,
                        onSelectTrack = onSelectSubtitleTrack,
                        onLoadExternalSubtitle = onLoadExternalSubtitle,
                        onLoadUrlSubtitle = onLoadUrlSubtitle,
                        onAdjustSubtitleDelay = onAdjustSubtitleDelay,
                        onChangeFontSize = onChangeSubtitleFontSize,
                        onChangeTextColor = onChangeSubtitleTextColor,
                        onChangeBackgroundColor = onChangeSubtitleBackgroundColor,
                        onChangePosition = onChangeSubtitlePosition,
                        onChangeEdgeType = onChangeSubtitleEdgeType,
                        onChangeSubtitleFont = onChangeSubtitleFont,
                        onDismiss = onDismiss
                    )
                }

                PlayerMenuTab.VIDEO -> {
                    UnifiedVideoTabContent(
                        state = state,
                        activeSection = activeVideoSection,
                        onSelectSection = onSelectVideoSection,
                        videoUnderNotch = videoUnderNotch,
                        streamBufferMode = streamBufferMode,
                        currentZoomScale = currentZoomScale,
                        isVideoEnhancementActive = isVideoEnhancementActive,
                        onSelectSpeed = onSelectSpeed,
                        onSelectTempSpeed = onSelectTempSpeed,
                        onSelectQuality = onSelectQuality,
                        onSelectBufferMode = onSelectBufferMode,
                        onSelectAspectRatio = onSelectAspectRatio,
                        onToggleVideoUnderNotch = onToggleVideoUnderNotch,
                        onRotateScreen = onRotateScreen,
                        onToggleRotationLock = onToggleRotationLock,
                        onResetZoom = onResetZoom,
                        onToggleNightMode = onToggleNightMode,
                        onOpenVideoEnhancementSheet = onOpenVideoEnhancementSheet,
                        onDismiss = onDismiss
                    )
                }

                PlayerMenuTab.TOOLS -> {
                    UnifiedToolsTabContent(
                        state = state,
                        hudPreset = hudPreset,
                        quickMenuHiddenControls = quickMenuHiddenControls,
                        isStatsOverlayVisible = isStatsOverlayVisible,
                        isVideoEnhancementActive = isVideoEnhancementActive,
                        queueCount = queueCount,
                        onSelectHudPreset = onSelectHudPreset,
                        onToggleStatsOverlay = onToggleStatsOverlay,
                        onOpenVideoEnhancementSheet = onOpenVideoEnhancementSheet,
                        onOpenCustomizationCenter = onOpenCustomizationCenter,
                        onOpenQueueDrawer = onOpenQueueDrawer,
                        onOpenEqualizerSheet = onOpenEqualizerSheet,
                        onToggleNightMode = onToggleNightMode,
                        onToggleAudioOnly = onToggleAudioOnly,
                        onTakeScreenshot = onTakeScreenshot,
                        onToggleRepeat = onToggleRepeat,
                        onToggleLockScreen = onToggleLockScreen,
                        onCopyUrl = onCopyUrl,
                        onOpenGuide = onOpenGuide,
                        onStepFrame = onStepFrame,
                        onSetPointA = onSetPointA,
                        onSetPointB = onSetPointB,
                        onClearABRepeat = onClearABRepeat,
                        onSetSleepTimer = onSetSleepTimer,
                        onStartCustomSleepTimer = onStartCustomSleepTimer,
                        onTogglePauseSleepTimer = onTogglePauseSleepTimer,
                        onResetSleepTimer = onResetSleepTimer,
                        onCancelSleepTimer = onCancelSleepTimer,
                        onSetSleepTimerEndOfTrack = onSetSleepTimerEndOfTrack,
                        onJumpToTimestamp = onJumpToTimestamp,
                        onOpenBackgroundQueueHub = onOpenBackgroundQueueHub,
                        onOpenGestureSpeedHub = onOpenGestureSpeedHub,
                        onOpenIptvZapperHub = onOpenIptvZapperHub,
                        isCastingActive = isCastingActive,
                        onOpenCastQuickActions = onOpenCastQuickActions,
                        onDismiss = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
private fun UnifiedMenuTabBar(
    activeTab: PlayerMenuTab,
    onSelectTab: (PlayerMenuTab) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = PlayerPalette.background,
        border = BorderStroke(1.dp, PlayerPalette.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .testTag("player_menu_tab_bar"),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerMenuTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val icon = when (tab) {
                    PlayerMenuTab.AUDIO -> ImageVector.vectorResource(R.drawable.ic_m_audiotrack)
                    PlayerMenuTab.SUBTITLES -> ImageVector.vectorResource(R.drawable.ic_m_subtitles)
                    PlayerMenuTab.VIDEO -> ImageVector.vectorResource(R.drawable.ic_m_high_quality)
                    PlayerMenuTab.TOOLS -> ImageVector.vectorResource(R.drawable.ic_m_tune)
                }
                Surface(
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("player_menu_tab_${tab.id}"),
                    shape = RoundedCornerShape(11.dp),
                    color = if (selected) PlayerPalette.accentSoft else Color.Transparent,
                    border = if (selected) BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.7f)) else null
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tab.label,
                            tint = if (selected) PlayerPalette.accent else PlayerPalette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = tab.label,
                            color = if (selected) PlayerPalette.accent else PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedAudioTabContent(
    tracks: List<AudioTrackItem>,
    isMuted: Boolean,
    audioDelayMs: Long,
    audioBoostPercent: Int,
    equalizer: EqualizerState,
    onSelectTrack: (AudioTrackItem) -> Unit,
    onToggleMute: () -> Unit,
    onAdjustAudioDelay: (Long) -> Unit,
    onChangeAudioBoost: (Int) -> Unit,
    onOpenEqualizerSheet: () -> Unit,
    onDismiss: () -> Unit
) {
    val isWide = LocalSheetWideLayout.current
    val boostActive = audioBoostPercent > 100

    PlayerAdaptiveTwoPane(
        isWide = isWide,
        primaryWeight = 1.12f,
        secondaryWeight = 0.88f,
        primary = {
            PlayerSheetCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onToggleMute,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isMuted) PlayerPalette.danger.copy(alpha = 0.2f) else PlayerPalette.surfaceElevated,
                        border = BorderStroke(1.dp, if (isMuted) PlayerPalette.danger else PlayerPalette.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                        ) {
                            Icon(
                                imageVector = if (isMuted) {
                                    ImageVector.vectorResource(R.drawable.ic_m_volume_off)
                                } else {
                                    ImageVector.vectorResource(R.drawable.ic_m_volume_up)
                                },
                                contentDescription = "Toggle mute",
                                tint = if (isMuted) PlayerPalette.danger else PlayerPalette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isMuted) "Muted" else "Audio On",
                                color = PlayerPalette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Sync ${audioDelayMs}ms",
                            color = PlayerPalette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1
                        )
                        PlayerStepButton("-50") { onAdjustAudioDelay(-50L) }
                        PlayerStepButton("+50") { onAdjustAudioDelay(50L) }
                    }
                }
            }

            PlayerSheetCard(accentBorder = boostActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_graphic_eq),
                            contentDescription = null,
                            tint = if (boostActive) PlayerPalette.warning else PlayerPalette.accent,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "Audio Booster",
                            color = PlayerPalette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (boostActive) "$audioBoostPercent% Boost" else "100% Std",
                        color = if (boostActive) PlayerPalette.warning else PlayerPalette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1,
                        modifier = Modifier.testTag("audio_booster_value")
                    )
                }

                val sliderRatio = ((audioBoostPercent - 100).coerceIn(0, 100) / 100f)
                PrismSlider(
                    value = sliderRatio,
                    onValueChange = { ratio ->
                        val nextPct = (100 + (ratio.coerceIn(0f, 1f) * 100f).roundToInt()).coerceIn(100, 200)
                        onChangeAudioBoost(nextPct)
                    },
                    accentColor = if (boostActive) PlayerPalette.warning else PlayerPalette.accent,
                    trackColor = PlayerPalette.trackInactive,
                    modifier = Modifier.testTag("audio_booster_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(100, 125, 150, 175, 200).forEach { preset ->
                        PlayerOptionChip(
                            label = "$preset%",
                            selected = audioBoostPercent == preset,
                            selectedColor = if (preset > 100) PlayerPalette.warning else PlayerPalette.accent,
                            onClick = { onChangeAudioBoost(preset) },
                            useMonospace = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("audio_boost_$preset")
                        )
                    }
                }
            }

            Surface(
                onClick = {
                    onDismiss()
                    onOpenEqualizerSheet()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("audio_sheet_open_eq_button"),
                shape = RoundedCornerShape(14.dp),
                color = if (equalizer.enabled) PlayerPalette.accentSoft else PlayerPalette.surfaceSubtle,
                border = BorderStroke(
                    1.dp,
                    if (equalizer.enabled) PlayerPalette.accent else PlayerPalette.border
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (equalizer.enabled) PlayerPalette.accent.copy(alpha = 0.22f)
                                else PlayerPalette.surfaceElevated
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_equalizer),
                            contentDescription = "Open 10-Band Audio Equalizer",
                            tint = PlayerPalette.accent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "10-Band Audio Equalizer",
                            color = PlayerPalette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (equalizer.enabled) {
                                "ON • ${equalizer.preset.label} • Bass ${equalizer.bassBoostPercent}%"
                            } else {
                                "Off • Tap to tune 10 bands, presets & Bass Boost"
                            },
                            color = if (equalizer.enabled) PlayerPalette.accent else PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Open",
                        color = PlayerPalette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }
        },
        secondary = {
            PlayerSheetSectionLabel("Audio Tracks")
            if (tracks.isEmpty()) {
                PlayerSheetCard {
                    Text(
                        text = "Single default audio track detected.",
                        color = PlayerPalette.textSecondary,
                        fontSize = 14.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tracks.forEach { item ->
                        PlayerTrackRow(
                            title = item.name,
                            subtitle = "${item.language ?: "Auto"} • ${formatAudioCodecLabel(item.format.sampleMimeType)} • ${formatChannelLayout(item.format.channelCount)}",
                            selected = item.isSelected,
                            onClick = {
                                onSelectTrack(item)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun UnifiedSubtitlesTabContent(
    tracks: List<SubtitleTrackItem>,
    subtitleDelayMs: Long,
    fontSize: Int,
    textColor: String,
    backgroundColor: String,
    subtitlePosition: String,
    subtitleEdgeType: String,
    subtitleFont: String,
    onSelectTrack: (SubtitleTrackItem?) -> Unit,
    onLoadExternalSubtitle: (Uri) -> Unit,
    onLoadUrlSubtitle: (String) -> Unit,
    onAdjustSubtitleDelay: (Long) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onChangeTextColor: (String) -> Unit,
    onChangeBackgroundColor: (String) -> Unit,
    onChangePosition: (String) -> Unit,
    onChangeEdgeType: (String) -> Unit,
    onChangeSubtitleFont: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showUrlInput by remember { mutableStateOf(false) }
    var subtitleUrl by remember { mutableStateOf("") }
    var showTypefacePicker by remember { mutableStateOf(false) }
    val isWide = LocalSheetWideLayout.current

    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onLoadExternalSubtitle(uri)
            onDismiss()
        }
    }

    PlayerAdaptiveTwoPane(
        isWide = isWide,
        primaryWeight = 0.95f,
        secondaryWeight = 1.05f,
        primary = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrismButton(
                    text = "Load File",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_folder_open),
                    style = PrismButtonStyle.TONAL,
                    onClick = { subtitlePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Load URL",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_link),
                    style = PrismButtonStyle.TONAL,
                    onClick = { showUrlInput = !showUrlInput },
                    modifier = Modifier.weight(1f)
                )
            }

            if (showUrlInput) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrismTextField(
                        value = subtitleUrl,
                        onValueChange = { subtitleUrl = it },
                        placeholder = "https://example.com/subs.vtt",
                        useMonospace = true,
                        darkSurface = true,
                        modifier = Modifier.weight(1f)
                    )
                    PrismButton(
                        text = "Load",
                        onClick = {
                            if (subtitleUrl.isNotBlank()) {
                                onLoadUrlSubtitle(subtitleUrl.trim())
                                onDismiss()
                            }
                        }
                    )
                }
            }

            PlayerSheetSectionLabel("Caption Tracks")
            val noneSelected = tracks.none { it.isSelected }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerTrackRow(
                    title = "Subtitles Off",
                    subtitle = "Disable on-screen captions",
                    selected = noneSelected,
                    onClick = {
                        onSelectTrack(null)
                        onDismiss()
                    }
                )
                tracks.forEach { item ->
                    PlayerTrackRow(
                        title = item.name,
                        subtitle = "Language: ${item.language ?: "Auto"}",
                        selected = item.isSelected,
                        onClick = {
                            onSelectTrack(item)
                            onDismiss()
                        }
                    )
                }
            }
        },
        secondary = {
            PlayerSheetSectionLabel("Sync & Appearance")
            PlayerSheetCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Sync Delay",
                        color = PlayerPalette.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${subtitleDelayMs}ms",
                            color = PlayerPalette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1
                        )
                        PlayerStepButton("-50") { onAdjustSubtitleDelay(-50L) }
                        PlayerStepButton("+50") { onAdjustSubtitleDelay(50L) }
                    }
                }

                PlayerLabeledChipRow(
                    label = "Size",
                    options = listOf(14 to "14sp", 18 to "18sp", 24 to "24sp", 30 to "30sp"),
                    isSelected = { fontSize == it.first },
                    onSelect = { onChangeFontSize(it.first) },
                    useMonospace = true
                )

                PlayerLabeledChipRow(
                    label = "Color",
                    options = listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green"),
                    isSelected = { textColor.equals(it.first, ignoreCase = true) },
                    onSelect = { onChangeTextColor(it.first) }
                )

                PlayerLabeledChipRow(
                    label = "Position",
                    options = listOf("TOP" to "Top", "CENTER" to "Center", "BOTTOM" to "Bottom"),
                    isSelected = { subtitlePosition.equals(it.first, ignoreCase = true) },
                    onSelect = { onChangePosition(it.first) }
                )

                PlayerLabeledChipRow(
                    label = "Backdrop",
                    options = listOf("#80000000" to "Soft", "#CC040A12" to "Dark", "#00000000" to "Clear"),
                    isSelected = { backgroundColor.equals(it.first, ignoreCase = true) },
                    onSelect = { onChangeBackgroundColor(it.first) }
                )

                PlayerLabeledChipRow(
                    label = "Edge",
                    options = listOf("OUTLINE" to "Outline", "DROP_SHADOW" to "Shadow", "NONE" to "None"),
                    isSelected = { subtitleEdgeType.equals(it.first, ignoreCase = true) },
                    onSelect = { onChangeEdgeType(it.first) }
                )

                var stagedFontId by remember(subtitleFont) { mutableStateOf(subtitleFont) }
                val previewOpt = SubtitleFontOption.fromId(stagedFontId)
                val isPendingFontApply = !stagedFontId.equals(subtitleFont, ignoreCase = true)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PlayerPalette.surfaceElevated)
                        .clickable { showTypefacePicker = !showTypefacePicker }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Subtitle Typeface",
                            color = PlayerPalette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily
                        )
                        Text(
                            text = if (isPendingFontApply) "Preview: ${previewOpt.label}" else "Active: ${previewOpt.label}",
                            color = if (isPendingFontApply) PlayerPalette.warning else PlayerPalette.accent,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }
                    Icon(
                        imageVector = if (showTypefacePicker) {
                            ImageVector.vectorResource(R.drawable.ic_m_expand_less)
                        } else {
                            ImageVector.vectorResource(R.drawable.ic_m_expand_more)
                        },
                        contentDescription = "Toggle typeface list",
                        tint = PlayerPalette.textSecondary
                    )
                }

                if (showTypefacePicker) {
                    var selectedFontCategory by remember { mutableStateOf("All") }
                    val fontCategories = remember { listOf("All", "Bold", "Sans", "Rounded", "Serif", "Cinema", "Mono") }
                    val displayedFonts = remember(selectedFontCategory) {
                        if (selectedFontCategory == "All") SubtitleFontOption.entries
                        else SubtitleFontOption.entries.filter { it.category == selectedFontCategory }
                    }
                    val previewFg = parseSubtitleColor(textColor, Color.White)
                    val previewBg = parseSubtitleColor(backgroundColor, Color(0x80000000))
                    val previewShadow = resolveSubtitleEdgeShadow(subtitleEdgeType)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(PlayerPalette.background)
                            .padding(vertical = 10.dp, horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(previewBg)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            SubtitleStyledText(
                                text = AnnotatedString("Subtitles look crisp & readable 123"),
                                color = previewFg,
                                fontSizeSp = fontSize.coerceIn(13, 20).toFloat(),
                                lineHeightSp = fontSize.coerceIn(13, 20) * 1.3f,
                                fontOption = previewOpt,
                                fontWeight = previewOpt.fontWeight,
                                textAlign = TextAlign.Center,
                                textShadow = previewShadow,
                                reinforceBoldStroke = shouldReinforceSubtitleBoldStroke(
                                    fontOption = previewOpt,
                                    effectiveFontWeight = previewOpt.fontWeight,
                                    fontWeightOverride = null
                                ),
                                modifier = Modifier.testTag("sheet_subtitle_preview_text")
                            )
                        }
                    }

                    if (isPendingFontApply) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PrismButton(
                                text = "Apply ${previewOpt.label}",
                                onClick = { onChangeSubtitleFont(stagedFontId) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sheet_apply_subtitle_font")
                            )
                            PrismButton(
                                text = "Cancel",
                                style = PrismButtonStyle.TONAL,
                                onClick = { stagedFontId = subtitleFont },
                                modifier = Modifier.testTag("sheet_cancel_subtitle_font")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        fontCategories.forEach { cat ->
                            PlayerOptionChip(
                                label = cat,
                                selected = selectedFontCategory == cat,
                                onClick = { selectedFontCategory = cat }
                            )
                        }
                    }

                    PlayerWeightedGrid(
                        items = displayedFonts,
                        columns = if (isWide) 3 else 2,
                        horizontalSpacing = 6.dp,
                        verticalSpacing = 6.dp
                    ) { fontOpt, cellModifier ->
                        val isApplied = subtitleFont.equals(fontOpt.id, ignoreCase = true)
                        val isPreviewed = stagedFontId.equals(fontOpt.id, ignoreCase = true)
                        Surface(
                            onClick = { stagedFontId = fontOpt.id },
                            modifier = cellModifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 44.dp)
                                .testTag("sheet_subtitle_font_${fontOpt.id.lowercase()}"),
                            shape = RoundedCornerShape(9.dp),
                            color = when {
                                isApplied -> PlayerPalette.accentSoft
                                isPreviewed -> PlayerPalette.warning.copy(alpha = 0.16f)
                                else -> PlayerPalette.surfaceElevated
                            },
                            border = BorderStroke(
                                width = if (isPreviewed) 1.5.dp else 1.dp,
                                color = when {
                                    isApplied -> PlayerPalette.accent
                                    isPreviewed -> PlayerPalette.warning
                                    else -> PlayerPalette.border
                                }
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                SubtitleStyledText(
                                    text = AnnotatedString(fontOpt.label),
                                    color = when {
                                        isApplied -> PlayerPalette.accent
                                        isPreviewed -> PlayerPalette.warning
                                        else -> PlayerPalette.textPrimary
                                    },
                                    fontSizeSp = 11f,
                                    lineHeightSp = 14f,
                                    fontOption = fontOpt,
                                    fontWeight = fontOpt.fontWeight,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    reinforceBoldStroke = shouldReinforceSubtitleBoldStroke(
                                        fontOption = fontOpt,
                                        effectiveFontWeight = fontOpt.fontWeight,
                                        fontWeightOverride = null
                                    ),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    )
}
