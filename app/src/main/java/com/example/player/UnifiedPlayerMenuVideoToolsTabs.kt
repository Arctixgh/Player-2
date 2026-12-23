package com.example.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.preferences.StreamBufferMode
import com.example.ui.components.LocalSheetWideLayout
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismTextField
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PlusJakartaFontFamily

private data class UnifiedToolAction(
    val label: String,
    val icon: ImageVector,
    val active: Boolean,
    val activeTint: Color? = null,
    val testTag: String? = null,
    val onClick: () -> Unit
)

@Composable
internal fun UnifiedVideoTabContent(
    state: PlayerUiState,
    activeSection: VideoMenuSection = VideoMenuSection.SPEED,
    onSelectSection: (VideoMenuSection) -> Unit = {},
    videoUnderNotch: Boolean,
    streamBufferMode: StreamBufferMode,
    currentZoomScale: Float,
    isVideoEnhancementActive: Boolean,
    onSelectSpeed: (Float) -> Unit,
    onSelectTempSpeed: (Float) -> Unit,
    onSelectQuality: (VideoTrackItem?) -> Unit,
    onSelectBufferMode: (StreamBufferMode) -> Unit,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    onToggleVideoUnderNotch: (Boolean) -> Unit,
    onRotateScreen: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onResetZoom: () -> Unit,
    onToggleNightMode: () -> Unit,
    onOpenVideoEnhancementSheet: () -> Unit,
    onDismiss: () -> Unit
) {
    val isWide = LocalSheetWideLayout.current
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
    val isZoomed = currentZoomScale > VideoZoomState.ZOOM_ACTIVE_THRESHOLD

    // Compact quick-jump sub-section pills for Speed, Quality, and Display
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("video_section_switcher"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VideoMenuSection.entries.forEach { section ->
            val selected = section == activeSection
            PlayerOptionChip(
                label = section.label,
                selected = selected,
                onClick = { onSelectSection(section) },
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .testTag("video_section_tab_${section.id}")
            )
        }
    }

    val speedSection: @Composable () -> Unit = {
        FocusedVideoSectionWrapper(
            highlighted = activeSection == VideoMenuSection.SPEED,
            testTag = "video_section_speed"
        ) {
            PlayerSheetSectionLabel("Playback Speed")
            PlayerWeightedGrid(
                items = speeds,
                columns = 3,
                horizontalSpacing = 8.dp,
                verticalSpacing = 8.dp
            ) { speed, cellModifier ->
                PlayerOptionChip(
                    label = "${speed}x",
                    selected = state.playbackSpeed == speed,
                    onClick = { onSelectSpeed(speed) },
                    useMonospace = true,
                    modifier = cellModifier.testTag("video_tab_speed_$speed")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(1.5f, 2.0f, 3.0f).forEach { speed ->
                    PlayerOptionChip(
                        label = "${speed}x Hold",
                        selected = state.temporarySpeedValue == speed,
                        onClick = { onSelectTempSpeed(speed) },
                        useMonospace = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    val displaySection: @Composable () -> Unit = {
        FocusedVideoSectionWrapper(
            highlighted = activeSection == VideoMenuSection.DISPLAY,
            testTag = "video_section_display"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerSheetSectionLabel("Aspect Ratio & Framing")
                if (isZoomed) {
                    PrismButton(
                        text = "Reset Zoom (${VideoZoomMath.formatZoomLabel(currentZoomScale)} -> 1.0x)",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_zoom_out_map),
                        style = PrismButtonStyle.PRIMARY,
                        onClick = {
                            onResetZoom()
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("display_sheet_reset_zoom_button")
                    )
                }
                PlayerWeightedGrid(
                    items = AspectRatioMode.entries,
                    columns = 3,
                    horizontalSpacing = 8.dp,
                    verticalSpacing = 8.dp
                ) { mode, cellModifier ->
                    PlayerOptionChip(
                        label = mode.label,
                        selected = state.aspectRatio == mode,
                        onClick = { onSelectAspectRatio(mode) },
                        modifier = cellModifier.testTag("video_tab_aspect_${mode.name.lowercase()}")
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerSheetSectionLabel("Display & Color")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerToolTile(
                        label = if (videoUnderNotch) "Notch: Full" else "Notch: Safe",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_smartphone),
                        active = videoUnderNotch,
                        onClick = { onToggleVideoUnderNotch(!videoUnderNotch) },
                        modifier = Modifier.weight(1f)
                    )
                    PlayerToolTile(
                        label = "Rotate",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_screen_rotation),
                        active = false,
                        onClick = onRotateScreen,
                        modifier = Modifier.weight(1f)
                    )
                    PlayerToolTile(
                        label = if (state.isRotationLocked) "Locked" else "Rot Lock",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_screen_lock_rotation),
                        active = state.isRotationLocked,
                        onClick = onToggleRotationLock,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerToolTile(
                        label = if (isVideoEnhancementActive) "Enhance: On" else "Video Enhance",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_auto_fix_high),
                        active = isVideoEnhancementActive,
                        onClick = {
                            onDismiss()
                            onOpenVideoEnhancementSheet()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PlayerToolTile(
                        label = if (state.isNightMode) "Night: On" else "Night Mode",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_bedtime),
                        active = state.isNightMode,
                        activeTint = PlayerPalette.warning,
                        onClick = onToggleNightMode,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    val qualitySection: @Composable () -> Unit = {
        FocusedVideoSectionWrapper(
            highlighted = activeSection == VideoMenuSection.QUALITY,
            testTag = "video_section_quality"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerSheetSectionLabel("Video Resolution")
                PlayerTrackRow(
                    title = "Auto (Adaptive Bitrate)",
                    subtitle = "Matches available bandwidth automatically",
                    selected = state.isAutoQuality,
                    onClick = {
                        onSelectQuality(null)
                        onDismiss()
                    }
                )
                state.videoTracks.forEach { item ->
                    val selected = !state.isAutoQuality && item.isSelected
                    PlayerTrackRow(
                        title = "${item.height}p (${item.width}x${item.height})",
                        subtitle = if (item.bitrate > 0) "${item.bitrate / 1000} kbps" else "Adaptive video track",
                        selected = selected,
                        onClick = {
                            onSelectQuality(item)
                            onDismiss()
                        }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerSheetSectionLabel("Anti-Buffer Mode")
                PlayerSheetCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StreamBufferMode.entries.forEach { mode ->
                            PlayerOptionChip(
                                label = mode.shortLabel,
                                selected = streamBufferMode == mode,
                                onClick = { onSelectBufferMode(mode) },
                                useMonospace = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sheet_buffer_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = streamBufferMode.description,
                        color = PlayerPalette.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            }
        }
    }

    when (activeSection) {
        VideoMenuSection.SPEED -> {
            PlayerAdaptiveTwoPane(
                isWide = isWide,
                primaryWeight = 1f,
                secondaryWeight = 1f,
                primary = {
                    speedSection()
                    displaySection()
                },
                secondary = {
                    qualitySection()
                }
            )
        }
        VideoMenuSection.DISPLAY -> {
            PlayerAdaptiveTwoPane(
                isWide = isWide,
                primaryWeight = 1f,
                secondaryWeight = 1f,
                primary = {
                    displaySection()
                    speedSection()
                },
                secondary = {
                    qualitySection()
                }
            )
        }
        VideoMenuSection.QUALITY -> {
            PlayerAdaptiveTwoPane(
                isWide = isWide,
                primaryWeight = 1f,
                secondaryWeight = 1f,
                primary = {
                    qualitySection()
                },
                secondary = {
                    speedSection()
                    displaySection()
                }
            )
        }
    }
}

@Composable
private fun FocusedVideoSectionWrapper(
    highlighted: Boolean,
    testTag: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) PlayerPalette.accentSoft.copy(alpha = 0.22f) else Color.Transparent,
        border = if (highlighted) BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.45f)) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (highlighted) 10.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            content()
        }
    }
}

@Composable
internal fun UnifiedToolsTabContent(
    state: PlayerUiState,
    hudPreset: HudPreset,
    quickMenuHiddenControls: Set<String>,
    isStatsOverlayVisible: Boolean,
    isVideoEnhancementActive: Boolean,
    queueCount: Int,
    onSelectHudPreset: (HudPreset) -> Unit,
    onToggleStatsOverlay: () -> Unit,
    onOpenVideoEnhancementSheet: () -> Unit,
    onOpenCustomizationCenter: () -> Unit,
    onOpenQueueDrawer: () -> Unit,
    onOpenEqualizerSheet: () -> Unit,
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
    onJumpToTimestamp: (Long) -> Unit,
    onOpenBackgroundQueueHub: () -> Unit = {},
    onOpenGestureSpeedHub: () -> Unit = {},
    onOpenIptvZapperHub: (() -> Unit)? = null,
    isCastingActive: Boolean = false,
    onOpenCastQuickActions: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isWide = LocalSheetWideLayout.current
    var jumpInput by remember { mutableStateOf("") }
    var showTelemetry by remember { mutableStateOf(false) }
    val initialHours = remember(state.sleepTimerTotalSec) {
        if (state.sleepTimerTotalSec > 0L) ((state.sleepTimerTotalSec / 3600L).toInt()).toString() else "0"
    }
    val initialMinutes = remember(state.sleepTimerTotalSec) {
        if (state.sleepTimerTotalSec > 0L) (((state.sleepTimerTotalSec % 3600L) / 60L).toInt()).toString() else "25"
    }
    var customHoursInput by remember { mutableStateOf(initialHours) }
    var customMinutesInput by remember { mutableStateOf(initialMinutes) }

    fun isQuickVisible(item: QuickMenuControlId): Boolean = item.id !in quickMenuHiddenControls
    val quickActions = buildList {
        if (!state.isStandaloneStreamOnly && isQuickVisible(QuickMenuControlId.UP_NEXT_QUEUE)) {
            add(
                UnifiedToolAction(
                    label = if (queueCount > 1) "Up Next ($queueCount)" else "Up Next",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                    active = queueCount > 1,
                    testTag = "tools_open_queue_tile",
                    onClick = {
                        onDismiss()
                        onOpenQueueDrawer()
                    }
                )
            )
        }
        if (isQuickVisible(QuickMenuControlId.PLAYBACK_STATS)) {
            add(
                UnifiedToolAction(
                    label = if (isStatsOverlayVisible) "Stats: On" else "Live Stats",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_query_stats),
                    active = isStatsOverlayVisible,
                    testTag = "tools_toggle_stats_tile",
                    onClick = {
                        onToggleStatsOverlay()
                        onDismiss()
                    }
                )
            )
        }
        if (isQuickVisible(QuickMenuControlId.AUDIO_EQUALIZER)) {
            add(
                UnifiedToolAction(
                    label = if (state.equalizer.enabled) "EQ: ${state.equalizer.preset.label}" else "Equalizer",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_equalizer),
                    active = state.equalizer.enabled,
                    testTag = "tools_open_eq_tile",
                    onClick = {
                        onDismiss()
                        onOpenEqualizerSheet()
                    }
                )
            )
        }
        if (isQuickVisible(QuickMenuControlId.VIDEO_ENHANCEMENT)) {
            add(
                UnifiedToolAction(
                    label = if (isVideoEnhancementActive) "Enhance: On" else "Video Enhance",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_auto_fix_high),
                    active = isVideoEnhancementActive,
                    testTag = "tools_open_enhance_tile",
                    onClick = {
                        onDismiss()
                        onOpenVideoEnhancementSheet()
                    }
                )
            )
        }
        if (isQuickVisible(QuickMenuControlId.NIGHT_MODE)) {
            add(
                UnifiedToolAction(
                    label = if (state.isNightMode) "Night: On" else "Night Mode",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_bedtime),
                    active = state.isNightMode,
                    activeTint = PlayerPalette.warning,
                    onClick = {
                        onToggleNightMode()
                        onDismiss()
                    }
                )
            )
        }
        if (isQuickVisible(QuickMenuControlId.AUDIO_ONLY)) {
            add(
                UnifiedToolAction(
                    label = if (state.isAudioOnlyMode) "Video Mode" else "Audio Only",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_headphones),
                    active = state.isAudioOnlyMode,
                    onClick = {
                        onToggleAudioOnly()
                        onDismiss()
                    }
                )
            )
        }
        if (isQuickVisible(QuickMenuControlId.SCREENSHOT)) {
            add(
                UnifiedToolAction(
                    label = "Screenshot",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_camera_alt),
                    active = false,
                    onClick = {
                        onDismiss()
                        onTakeScreenshot()
                    }
                )
            )
        }
        add(
            UnifiedToolAction(
                label = "Repeat: ${state.repeatOption.label}",
                icon = if (state.repeatOption == RepeatOption.ONE) {
                    ImageVector.vectorResource(R.drawable.ic_m_repeat_one)
                } else {
                    ImageVector.vectorResource(R.drawable.ic_m_repeat)
                },
                active = state.repeatOption != RepeatOption.OFF,
                onClick = onToggleRepeat
            )
        )
        add(
            UnifiedToolAction(
                label = if (state.isLocked) "Unlock Screen" else "Lock Screen",
                icon = Icons.Default.Lock,
                active = state.isLocked,
                onClick = {
                    onDismiss()
                    onToggleLockScreen()
                }
            )
        )
        if (state.uri.isNotBlank()) {
            add(
                UnifiedToolAction(
                    label = "Copy Link",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_content_copy),
                    active = false,
                    onClick = {
                        onCopyUrl()
                        onDismiss()
                    }
                )
            )
        }
        add(
            UnifiedToolAction(
                label = "Feature Guide",
                icon = ImageVector.vectorResource(R.drawable.ic_m_help_outline),
                active = false,
                onClick = {
                    onDismiss()
                    onOpenGuide()
                }
            )
        )
        if (isQuickVisible(QuickMenuControlId.CUSTOMIZATION_CENTER)) {
            add(
                UnifiedToolAction(
                    label = "Customize HUD",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_tune),
                    active = false,
                    testTag = "tools_open_customization_tile",
                    onClick = {
                        onDismiss()
                        onOpenCustomizationCenter()
                    }
                )
            )
        }
        add(
            UnifiedToolAction(
                label = "PiP & Bg Queue",
                icon = ImageVector.vectorResource(R.drawable.ic_m_picture_in_picture_alt),
                active = false,
                testTag = "tools_open_pip_bg_queue_tile",
                onClick = {
                    onDismiss()
                    onOpenBackgroundQueueHub()
                }
            )
        )
        add(
            UnifiedToolAction(
                label = "Gestures & Speed",
                icon = ImageVector.vectorResource(R.drawable.ic_m_touch_app),
                active = false,
                testTag = "tools_open_gesture_speed_hub_tile",
                onClick = {
                    onDismiss()
                    onOpenGestureSpeedHub()
                }
            )
        )
        if (state.isIptvLiveSession && onOpenIptvZapperHub != null) {
            add(
                UnifiedToolAction(
                    label = "Zapper Hub",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                    active = true,
                    testTag = "tools_open_iptv_zapper_hub_tile",
                    onClick = {
                        onDismiss()
                        onOpenIptvZapperHub()
                    }
                )
            )
        }
        if (onOpenCastQuickActions != null) {
            add(
                UnifiedToolAction(
                    label = if (isCastingActive) "Cast Controls" else "Cast Quick Sync",
                    icon = ImageVector.vectorResource(
                        if (isCastingActive) R.drawable.ic_m_cast_connected else R.drawable.ic_m_cast
                    ),
                    active = isCastingActive,
                    testTag = "tools_open_cast_quick_actions_tile",
                    onClick = {
                        onDismiss()
                        onOpenCastQuickActions()
                    }
                )
            )
        }
    }

    PlayerSheetCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "HUD Density Preset",
                color = PlayerPalette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = OutfitFontFamily
            )
            Text(
                text = hudPreset.label,
                color = PlayerPalette.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HudPreset.SELECTABLE_PRESETS.forEach { preset ->
                PlayerOptionChip(
                    label = preset.label,
                    selected = hudPreset == preset,
                    onClick = { onSelectHudPreset(preset) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("menu_hud_preset_${preset.id}")
                )
            }
        }
        Text(
            text = hudPreset.shortDescription,
            color = PlayerPalette.textSecondary,
            fontSize = 11.sp,
            fontFamily = PlusJakartaFontFamily
        )
    }

    PlayerAdaptiveTwoPane(
        isWide = isWide,
        primaryWeight = 1f,
        secondaryWeight = 1f,
        primary = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerSheetSectionLabel("Quick Utilities")
                PlayerWeightedGrid(
                    items = quickActions,
                    columns = 2,
                    horizontalSpacing = 8.dp,
                    verticalSpacing = 8.dp
                ) { tool, cellModifier ->
                    PlayerToolTile(
                        label = tool.label,
                        icon = tool.icon,
                        active = tool.active,
                        activeTint = tool.activeTint ?: PlayerPalette.accent,
                        onClick = tool.onClick,
                        modifier = if (tool.testTag != null) cellModifier.testTag(tool.testTag) else cellModifier
                    )
                }
            }

            if (isQuickVisible(QuickMenuControlId.FRAME_STEP)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerSheetSectionLabel("Frame Stepping")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PlayerToolTile(
                            label = "Previous Frame",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_skip_previous),
                            active = false,
                            onClick = { onStepFrame(false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("player_option_prev_frame")
                        )
                        PlayerToolTile(
                            label = "Next Frame",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_skip_next),
                            active = false,
                            onClick = { onStepFrame(true) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("player_option_next_frame")
                        )
                    }
                }
            }

            if (isQuickVisible(QuickMenuControlId.AB_REPEAT)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerSheetSectionLabel("A-B Repeat Loop")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrismButton(
                            text = state.abRepeat.pointA?.let { "A: ${formatDuration(it)}" } ?: "Set A",
                            style = PrismButtonStyle.TONAL,
                            onClick = onSetPointA,
                            modifier = Modifier.weight(1f)
                        )
                        PrismButton(
                            text = state.abRepeat.pointB?.let { "B: ${formatDuration(it)}" } ?: "Set B",
                            style = PrismButtonStyle.TONAL,
                            onClick = onSetPointB,
                            modifier = Modifier.weight(1f)
                        )
                        PrismButton(
                            text = "Clear",
                            style = PrismButtonStyle.TONAL,
                            onClick = onClearABRepeat,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        secondary = {
            if (isQuickVisible(QuickMenuControlId.SLEEP_TIMER)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val activeRemSec = state.sleepTimerRemainingSec
                    val isTimerActive = activeRemSec != null && activeRemSec > 0L
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        PlayerSheetSectionLabel("Sleep Timer")
                        if (isTimerActive) {
                            Text(
                                text = if (state.sleepTimerIsPaused) {
                                    "PAUSED • ${formatSleepTimerCountdown(activeRemSec)}"
                                } else {
                                    "ACTIVE • ${formatSleepTimerCountdown(activeRemSec)}"
                                },
                                color = if (state.sleepTimerIsPaused) PlayerPalette.warning else PlayerPalette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier.testTag("sleep_timer_countdown_label")
                            )
                        }
                    }

                    PlayerSheetCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h", 90 to "1.5h").forEach { (min, label) ->
                                val presetSec = min * 60L
                                PlayerOptionChip(
                                    label = label,
                                    selected = isTimerActive && state.sleepTimerTotalSec == presetSec,
                                    onClick = {
                                        customHoursInput = (min / 60).toString()
                                        customMinutesInput = (min % 60).toString()
                                        onStartCustomSleepTimer(min / 60, min % 60)
                                    },
                                    useMonospace = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sleep_timer_preset_${min}m")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "HOURS (0–24)",
                                    color = PlayerPalette.textMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                                PrismTextField(
                                    value = customHoursInput,
                                    onValueChange = { raw -> customHoursInput = raw.filter { it.isDigit() }.take(2) },
                                    placeholder = "0",
                                    useMonospace = true,
                                    darkSurface = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sleep_timer_hours_input")
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "MINUTES (0–59)",
                                    color = PlayerPalette.textMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                                PrismTextField(
                                    value = customMinutesInput,
                                    onValueChange = { raw -> customMinutesInput = raw.filter { it.isDigit() }.take(2) },
                                    placeholder = "25",
                                    useMonospace = true,
                                    darkSurface = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sleep_timer_minutes_input")
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(text = " ", fontSize = 10.sp)
                                PrismButton(
                                    text = if (isTimerActive) "Update" else "Start",
                                    onClick = {
                                        val h = (customHoursInput.toIntOrNull() ?: 0).coerceIn(0, 24)
                                        val m = (customMinutesInput.toIntOrNull() ?: 0).coerceIn(0, 59)
                                        if (h > 0 || m > 0) {
                                            onStartCustomSleepTimer(h, m)
                                        }
                                    },
                                    modifier = Modifier.testTag("sleep_timer_start_button")
                                )
                            }
                        }

                        if (isTimerActive) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PrismButton(
                                    text = if (state.sleepTimerIsPaused) "Resume" else "Pause",
                                    style = PrismButtonStyle.TONAL,
                                    onClick = onTogglePauseSleepTimer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sleep_timer_pause_resume_button")
                                )
                                PrismButton(
                                    text = "Reset",
                                    style = PrismButtonStyle.TONAL,
                                    onClick = onResetSleepTimer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sleep_timer_reset_button")
                                )
                                PrismButton(
                                    text = "Cancel",
                                    style = PrismButtonStyle.DESTRUCTIVE,
                                    onClick = onCancelSleepTimer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sleep_timer_cancel_button")
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerSheetSectionLabel("Jump to Timestamp (MM:SS)")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrismTextField(
                        value = jumpInput,
                        onValueChange = { jumpInput = it },
                        placeholder = "05:30",
                        useMonospace = true,
                        darkSurface = true,
                        modifier = Modifier.weight(1f)
                    )
                    PrismButton(
                        text = "Jump",
                        onClick = {
                            val parts = jumpInput.split(":")
                            if (parts.size == 2) {
                                val min = parts[0].trim().toLongOrNull() ?: 0L
                                val sec = parts[1].trim().toLongOrNull() ?: 0L
                                onJumpToTimestamp((min * 60 + sec) * 1000L)
                                onDismiss()
                            }
                        }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPalette.surfaceElevated)
                    .clickable { showTelemetry = !showTelemetry }
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .testTag("tools_toggle_telemetry"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Stream Information",
                        color = PlayerPalette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OutfitFontFamily
                    )
                    Text(
                        text = "${state.stats.detectedFormat} • ${state.stats.resolution} • ${state.stats.codec}",
                        color = PlayerPalette.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (showTelemetry) {
                        ImageVector.vectorResource(R.drawable.ic_m_expand_less)
                    } else {
                        ImageVector.vectorResource(R.drawable.ic_m_expand_more)
                    },
                    contentDescription = "Toggle Stream Information",
                    tint = PlayerPalette.textSecondary
                )
            }

            if (showTelemetry) {
                PlayerSheetCard {
                    TelemetryRow("Format", state.stats.detectedFormat)
                    TelemetryRow("MediaSource", state.stats.mediaSource)
                    if (state.isLiveStream) {
                        TelemetryRow("Stream Type", if (state.isAtLiveEdge) "Live (At Edge)" else "Live (Behind Edge)")
                    }
                    TelemetryRow("Resolution", state.stats.resolution)
                    TelemetryRow("Frame Rate", state.stats.fps)
                    TelemetryRow("Video Codec", state.stats.codec)
                    TelemetryRow("Audio Format", state.stats.audioFormat)
                    TelemetryRow("Bitrate", "${state.stats.bitrateKbps} kbps")
                    TelemetryRow("Buffered", formatDuration(state.stats.bufferedDurationMs))
                    TelemetryRow("DRM", state.stats.drmStatus)
                    TelemetryRow("Tracks", "${state.stats.audioTrackCount} Audio • ${state.stats.subtitleTrackCount} Subtitles")
                    if (state.stats.redirectCount > 0) {
                        TelemetryRow("Redirects Followed", "${state.stats.redirectCount}")
                    }
                    if (state.stats.droppedFrames > 0) {
                        TelemetryRow("Dropped Frames", "${state.stats.droppedFrames}")
                    }
                }
            }
        }
    )
}
