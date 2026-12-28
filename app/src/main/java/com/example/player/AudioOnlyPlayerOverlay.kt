package com.example.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.prismGlassBackdropBlur
import com.example.ui.components.prismGlassSheen
import com.example.ui.components.styledBorderStroke
import com.example.ui.components.styledSurfaceColor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PrismVisualStyle
import kotlin.math.roundToInt

internal val QUICK_AUDIO_SPEED_PRESETS = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.75f)
internal val QUICK_SLEEP_PRESETS_MIN = listOf(0, 15, 30, 60)

/**
 * Snapshot of audio metadata surfaced on tap inside [AudioOnlyQuickControlsOverlay]
 * so the resting audio-only view remains minimal and uncluttered.
 */
internal data class AudioTrackQuickDetails(
    val audioFormat: String = "--",
    val audioCodec: String = "N/A",
    val audioBitrateKbps: Int = 0,
    val audioSampleRateHz: Int = 0,
    val audioChannelConfig: String = "N/A",
    val isStream: Boolean = false,
    val durationMs: Long = 0L
)

internal fun nextQuickAudioSpeed(current: Float): Float {
    val idx = QUICK_AUDIO_SPEED_PRESETS.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
    return if (idx < 0) 1.25f else QUICK_AUDIO_SPEED_PRESETS[(idx + 1) % QUICK_AUDIO_SPEED_PRESETS.size]
}

internal fun nextQuickSleepMinutes(remainingSec: Long?): Int {
    if (remainingSec == null || remainingSec <= 0L) return 15
    val minsLeft = (remainingSec + 59L) / 60L
    return when {
        minsLeft <= 15L -> 30
        minsLeft <= 30L -> 60
        else -> 0
    }
}

internal fun nextQuickRepeatOption(current: RepeatOption): RepeatOption {
    return when (current) {
        RepeatOption.OFF -> RepeatOption.ONE
        RepeatOption.ONE -> RepeatOption.ALL
        RepeatOption.ALL -> RepeatOption.OFF
    }
}

internal fun formatQuickSpeedLabel(speed: Float): String {
    return if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"
}

internal fun formatQuickSleepLabel(
    remainingSec: Long?,
    sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF
): String {
    if (sleepTimerMode == SleepTimerMode.END_OF_TRACK) return "Track"
    if (remainingSec == null || remainingSec <= 0L) return "Sleep"
    val mins = (remainingSec + 59L) / 60L
    return "${mins}m"
}

private fun isMeaningfulAudioMeta(value: String): Boolean {
    return value.isNotBlank() && value != "--" && !value.equals("N/A", ignoreCase = true)
}

/**
 * Full-screen frosted-glass visual backdrop for Audio-Only playback, positioned beneath
 * [PlayerGestureOverlay] so all touch gestures and floating gesture HUDs layer cleanly above it.
 *
 * Uses a decorative blurred aurora layer behind sharp foreground rings, typography, and
 * equalizer bars. When a video track is present and controls are unlocked, reserves an exact
 * layout slot for the interactive "Return to Video" button rendered above the gesture surface.
 */
@Composable
internal fun AudioOnlyPlayerBackdrop(
    title: String,
    isPlaying: Boolean,
    audioFormat: String,
    hasVideoTrack: Boolean,
    controlsVisible: Boolean = false,
    isLocked: Boolean = false,
    isIptvLiveSession: Boolean = false,
    reserveReturnToVideoSlot: Boolean = hasVideoTrack && !isLocked,
    returnToVideoButtonSize: IntSize = IntSize.Zero,
    onReturnToVideoSlotPositioned: (Offset?) -> Unit = {},
    reserveQuickControlsSlot: Boolean = false,
    quickControlsSize: IntSize = IntSize.Zero,
    onQuickControlsSlotPositioned: (Offset?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "audioPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "audioRingScale"
    )
    val glowBreath by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "audioGlowBreath"
    )
    val barPhase by infiniteTransition.animateFloat(
        initialValue = 0.24f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(720, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eqPhase"
    )

    DisposableEffect(reserveReturnToVideoSlot, reserveQuickControlsSlot) {
        if (!reserveReturnToVideoSlot) {
            onReturnToVideoSlotPositioned(null)
        }
        if (!reserveQuickControlsSlot) {
            onQuickControlsSlotPositioned(null)
        }
        onDispose {
            onReturnToVideoSlotPositioned(null)
            onQuickControlsSlotPositioned(null)
        }
    }

    val density = LocalDensity.current
    val slotWidthDp: Dp = if (returnToVideoButtonSize.width > 0) {
        with(density) { returnToVideoButtonSize.width.toDp() }
    } else {
        176.dp
    }
    val slotHeightDp: Dp = if (returnToVideoButtonSize.height > 0) {
        with(density) { returnToVideoButtonSize.height.toDp() }
    } else {
        48.dp
    }
    val quickWidthDp: Dp = if (quickControlsSize.width > 0) {
        with(density) { quickControlsSize.width.toDp() }
    } else {
        260.dp
    }
    val quickHeightDp: Dp = if (quickControlsSize.height > 0) {
        with(density) { quickControlsSize.height.toDp() }
    } else {
        48.dp
    }

    val activeGlowScale = if (isPlaying) glowBreath else 0.42f
    val glassOuterBorder = styledBorderStroke(
        baseBorderColor = PlayerPalette.accent.copy(alpha = if (isPlaying) 0.42f else 0.22f),
        visualStyle = PrismVisualStyle.GLASSY,
        isDark = true,
        emphasizeBorder = false
    )
    val glassInnerBorder = styledBorderStroke(
        baseBorderColor = PlayerPalette.accent.copy(alpha = if (isPlaying) 0.72f else 0.34f),
        visualStyle = PrismVisualStyle.GLASSY,
        isDark = true,
        emphasizeBorder = isPlaying
    )
    val glassDiscFill = styledSurfaceColor(
        baseColor = PlayerPalette.surfaceElevated.copy(alpha = 0.78f),
        visualStyle = PrismVisualStyle.GLASSY,
        isDark = true
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(PlayerPalette.background)
            .safeDrawingPadding()
            .testTag("audio_only_backdrop")
    ) {
        val accentColor = PlayerPalette.accent
        val secondaryColor = PlayerPalette.secondaryAccent
        val backdropWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val backdropHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        // Decorative blurred aurora glow behind the audio disc (never blurs foreground text or controls)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .prismGlassBackdropBlur(radius = 72.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.16f * activeGlowScale),
                            accentColor.copy(alpha = 0.05f * activeGlowScale),
                            Color.Transparent
                        ),
                        center = Offset(backdropWidthPx * 0.48f, backdropHeightPx * 0.38f),
                        radius = backdropWidthPx.coerceAtLeast(backdropHeightPx * 0.65f) * 0.56f
                    )
                )
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            secondaryColor.copy(alpha = 0.11f * activeGlowScale),
                            Color.Transparent
                        ),
                        center = Offset(backdropWidthPx * 0.72f, backdropHeightPx * 0.62f),
                        radius = backdropWidthPx.coerceAtLeast(backdropHeightPx * 0.55f) * 0.44f
                    )
                )
        )

        val isCompactHeight = maxHeight < 460.dp
        val hudActiveAndUnlocked = controlsVisible && !isLocked

        val targetTopClearance = if (hudActiveAndUnlocked) {
            if (isCompactHeight) 56.dp else 104.dp
        } else {
            0.dp
        }
        val targetBottomClearance = if (hudActiveAndUnlocked) {
            val barHeight = if (isCompactHeight) {
                if (isIptvLiveSession) 144.dp else 108.dp
            } else {
                if (isIptvLiveSession) 172.dp else 124.dp
            }
            val transportHeight = if (isCompactHeight) 62.dp else 72.dp
            barHeight + transportHeight
        } else {
            0.dp
        }

        val topClearance by animateDpAsState(
            targetValue = targetTopClearance,
            animationSpec = tween(durationMillis = 220),
            label = "audioBackdropTopClearance"
        )
        val bottomClearance by animateDpAsState(
            targetValue = targetBottomClearance,
            animationSpec = tween(durationMillis = 220),
            label = "audioBackdropBottomClearance"
        )

        val availableMiddleHeight = (maxHeight - targetTopClearance - targetBottomClearance).coerceAtLeast(0.dp)
        val useCompactHorizontalLayout = hudActiveAndUnlocked && availableMiddleHeight < 260.dp
        val sideGestureRailClearance = if (hudActiveAndUnlocked) 64.dp else 52.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = topClearance,
                    bottom = bottomClearance,
                    start = sideGestureRailClearance,
                    end = sideGestureRailClearance
                ),
            contentAlignment = Alignment.Center
        ) {
            if (useCompactHorizontalLayout) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val cardShape = RoundedCornerShape(22.dp)
                    Surface(
                        shape = cardShape,
                        color = glassDiscFill,
                        border = glassOuterBorder,
                        modifier = Modifier.widthIn(max = 560.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(cardShape)
                                .prismGlassSheen(visualStyle = PrismVisualStyle.GLASSY, isDark = true)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .scale(if (isPlaying) pulse else 1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        modifier = Modifier.size(48.dp),
                                        shape = CircleShape,
                                        color = PlayerPalette.accentSoft.copy(alpha = 0.28f),
                                        border = glassInnerBorder
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .prismGlassSheen(
                                                    visualStyle = PrismVisualStyle.GLASSY,
                                                    isDark = true
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_headphones),
                                                contentDescription = "Audio Only Mode",
                                                tint = PlayerPalette.accent,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f, fill = false),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = title.ifEmpty { "Media Stream" },
                                        color = PlayerPalette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    AudioFormatBadge(
                                        audioFormat = audioFormat,
                                        isPlaying = isPlaying
                                    )
                                }

                                if (reserveReturnToVideoSlot) {
                                    ReturnToVideoSlotAnchor(
                                        width = slotWidthDp,
                                        height = slotHeightDp,
                                        onPositioned = onReturnToVideoSlotPositioned
                                    )
                                }
                            }
                        }
                    }

                    if (reserveQuickControlsSlot) {
                        QuickControlsSlotAnchor(
                            width = quickWidthDp,
                            height = quickHeightDp,
                            onPositioned = onQuickControlsSlotPositioned
                        )
                    }
                }
            } else {
                val outerRingSize = when {
                    isCompactHeight -> 96.dp
                    hudActiveAndUnlocked && availableMiddleHeight < 340.dp -> 112.dp
                    hudActiveAndUnlocked -> 132.dp
                    else -> 162.dp
                }
                val innerRingSize = when {
                    isCompactHeight -> 68.dp
                    hudActiveAndUnlocked && availableMiddleHeight < 340.dp -> 80.dp
                    hudActiveAndUnlocked -> 94.dp
                    else -> 116.dp
                }
                val headphonesIconSize = when {
                    isCompactHeight -> 28.dp
                    hudActiveAndUnlocked -> 34.dp
                    else -> 44.dp
                }
                val eqHeight = if (isCompactHeight || hudActiveAndUnlocked) 18.dp else 24.dp
                val postRingGap = if (isCompactHeight || hudActiveAndUnlocked) 14.dp else 22.dp
                val postEqGap = if (isCompactHeight || hudActiveAndUnlocked) 12.dp else 18.dp
                val postBadgeGap = if (isCompactHeight || hudActiveAndUnlocked) 12.dp else 18.dp

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(outerRingSize)
                            .scale(if (isPlaying) pulse else 1f),
                        contentAlignment = Alignment.Center
                    ) {
                        // Frosted translucent outer halo ring
                        Surface(
                            modifier = Modifier.size(outerRingSize),
                            shape = CircleShape,
                            color = Color.Transparent,
                            border = glassOuterBorder
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                accentColor.copy(alpha = 0.22f * activeGlowScale),
                                                accentColor.copy(alpha = 0.06f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }

                        // Frosted specular inner audio disc
                        Surface(
                            modifier = Modifier.size(innerRingSize),
                            shape = CircleShape,
                            color = glassDiscFill,
                            border = glassInnerBorder
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .prismGlassSheen(
                                        visualStyle = PrismVisualStyle.GLASSY,
                                        isDark = true
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_headphones),
                                    contentDescription = "Audio Only Mode",
                                    tint = PlayerPalette.accent,
                                    modifier = Modifier.size(headphonesIconSize)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(postRingGap))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.height(eqHeight)
                    ) {
                        val weights = listOf(0.45f, 0.9f, 0.65f, 1.0f, 0.7f, 0.85f, 0.5f)
                        val barBrush = Brush.verticalGradient(
                            colors = listOf(PlayerPalette.accent, PlayerPalette.secondaryAccent)
                        )
                        weights.forEachIndexed { idx, base ->
                            val factor = if (!isPlaying) {
                                0.26f
                            } else if (idx % 2 == 0) {
                                (base * barPhase).coerceIn(0.24f, 1f)
                            } else {
                                (base * (1.25f - barPhase)).coerceIn(0.24f, 1f)
                            }
                            Box(
                                modifier = Modifier
                                    .width(3.5.dp)
                                    .height((eqHeight * 0.92f * factor).coerceAtLeast(4.dp))
                                    .clip(CircleShape)
                                    .then(
                                        if (isPlaying) {
                                            Modifier.background(barBrush)
                                        } else {
                                            Modifier.background(PlayerPalette.textMuted.copy(alpha = 0.55f))
                                        }
                                    )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(postEqGap))

                    Text(
                        text = title.ifEmpty { "Media Stream" },
                        color = PlayerPalette.textPrimary,
                        fontSize = if (isCompactHeight) 16.sp else 20.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily,
                        maxLines = if (isCompactHeight) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 9.dp))

                    AudioFormatBadge(
                        audioFormat = audioFormat,
                        isPlaying = isPlaying
                    )

                    if (reserveReturnToVideoSlot) {
                        Spacer(modifier = Modifier.height(postBadgeGap))
                        ReturnToVideoSlotAnchor(
                            width = slotWidthDp,
                            height = slotHeightDp,
                            onPositioned = onReturnToVideoSlotPositioned
                        )
                    }

                    if (reserveQuickControlsSlot) {
                        Spacer(modifier = Modifier.height(12.dp))
                        QuickControlsSlotAnchor(
                            width = quickWidthDp,
                            height = quickHeightDp,
                            onPositioned = onQuickControlsSlotPositioned
                        )
                    }
                }
            }
        }
    }
}

/**
 * Interactive overlay placed above [PlayerGestureOverlay] and [PlayerControlsOverlay] so the
 * "Return to Video" button is directly clickable whether player HUD controls are shown or hidden,
 * without interfering with touch gestures anywhere else on screen.
 */
@Composable
internal fun AudioOnlyReturnToVideoOverlay(
    visible: Boolean,
    rootTopLeftInWindow: Offset,
    slotTopLeftInWindow: Offset?,
    onMeasuredSize: (IntSize) -> Unit,
    onSwitchToVideo: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        if (slotTopLeftInWindow != null) {
            val offsetX = (slotTopLeftInWindow.x - rootTopLeftInWindow.x).roundToInt()
            val offsetY = (slotTopLeftInWindow.y - rootTopLeftInWindow.y).roundToInt()

            PrismButton(
                text = "Return to Video",
                icon = ImageVector.vectorResource(R.drawable.ic_m_videocam),
                style = PrismButtonStyle.TONAL,
                onClick = onSwitchToVideo,
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .onSizeChanged { size -> onMeasuredSize(size) }
                    .testTag("audio_only_return_to_video_button")
            )
        }
    }
}

@Composable
private fun ReturnToVideoSlotAnchor(
    width: Dp,
    height: Dp,
    onPositioned: (Offset?) -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .onGloballyPositioned { coords ->
                if (coords.isAttached && coords.size.width > 0 && coords.size.height > 0) {
                    onPositioned(coords.positionInWindow())
                }
            }
            .testTag("audio_only_return_to_video_slot")
    )
}

/**
 * Interactive frosted-glass quick controls row (Speed, Sleep Timer, Repeat, Hub, Mini, and
 * optional tap-to-reveal Audio Specs pill) rendered above [PlayerGestureOverlay] so taps respond
 * reliably while audio gestures remain active across the rest of the screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioOnlyQuickControlsOverlay(
    visible: Boolean,
    rootTopLeftInWindow: Offset,
    slotTopLeftInWindow: Offset?,
    playbackSpeed: Float,
    sleepTimerRemainingSec: Long?,
    repeatOption: RepeatOption,
    onMeasuredSize: (IntSize) -> Unit,
    onCycleSpeed: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onCycleRepeat: () -> Unit,
    onMinimizeToMiniBar: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenQueueHub: (() -> Unit)? = null,
    audioDetails: AudioTrackQuickDetails? = null,
    sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF
) {
    if (!visible) return

    var detailsExpanded by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (slotTopLeftInWindow != null) {
            val offsetX = (slotTopLeftInWindow.x - rootTopLeftInWindow.x).roundToInt()
            val offsetY = (slotTopLeftInWindow.y - rootTopLeftInWindow.y).roundToInt()
            val maxSafeRowWidth = (maxWidth - 128.dp).coerceAtLeast(220.dp)
            val speedActive = kotlin.math.abs(playbackSpeed - 1.0f) >= 0.05f
            val sleepActive = sleepTimerMode != SleepTimerMode.OFF ||
                (sleepTimerRemainingSec != null && sleepTimerRemainingSec > 0L)
            val repeatActive = repeatOption != RepeatOption.OFF

            Column(
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .widthIn(max = maxSafeRowWidth)
                    .onSizeChanged { size -> onMeasuredSize(size) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    modifier = Modifier.testTag("audio_only_quick_controls"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickAudioActionChip(
                        icon = ImageVector.vectorResource(R.drawable.ic_m_speed),
                        label = formatQuickSpeedLabel(playbackSpeed),
                        contentDescription = "Playback speed ${formatQuickSpeedLabel(playbackSpeed)}",
                        active = speedActive,
                        onClick = onCycleSpeed,
                        testTag = "audio_quick_speed"
                    )
                    QuickAudioActionChip(
                        icon = ImageVector.vectorResource(R.drawable.ic_m_bedtime),
                        label = formatQuickSleepLabel(sleepTimerRemainingSec, sleepTimerMode),
                        contentDescription = if (sleepActive) {
                            "Sleep timer ${formatQuickSleepLabel(sleepTimerRemainingSec, sleepTimerMode)}"
                        } else {
                            "Set sleep timer"
                        },
                        active = sleepActive,
                        onClick = onCycleSleepTimer,
                        testTag = "audio_quick_sleep"
                    )
                    QuickAudioActionChip(
                        icon = ImageVector.vectorResource(
                            if (repeatOption == RepeatOption.ONE) R.drawable.ic_m_repeat_one else R.drawable.ic_m_repeat
                        ),
                        label = repeatOption.shortLabel,
                        contentDescription = repeatOption.label,
                        active = repeatActive,
                        onClick = onCycleRepeat,
                        testTag = "audio_quick_repeat"
                    )
                    if (onOpenQueueHub != null) {
                        QuickAudioActionChip(
                            icon = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                            label = "Hub",
                            contentDescription = "Open PiP and background queue hub",
                            active = false,
                            onClick = onOpenQueueHub,
                            testTag = "audio_quick_queue_hub"
                        )
                    }
                    QuickAudioActionChip(
                        icon = ImageVector.vectorResource(R.drawable.ic_m_expand_more),
                        label = "Mini",
                        contentDescription = "Minimize to mini audio player",
                        active = false,
                        onClick = onMinimizeToMiniBar,
                        testTag = "audio_quick_minimize"
                    )
                    if (audioDetails != null) {
                        QuickAudioActionChip(
                            icon = ImageVector.vectorResource(R.drawable.ic_m_graphic_eq),
                            label = if (detailsExpanded) "Hide" else "Info",
                            contentDescription = if (detailsExpanded) "Hide audio track details" else "Show audio track details",
                            active = detailsExpanded,
                            onClick = { detailsExpanded = !detailsExpanded },
                            testTag = "audio_quick_details_toggle"
                        )
                    }
                }

                if (audioDetails != null) {
                    AnimatedVisibility(
                        visible = detailsExpanded,
                        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                    ) {
                        AudioDetailsGlassPanel(
                            details = audioDetails,
                            playbackSpeed = playbackSpeed,
                            repeatOption = repeatOption,
                            sleepTimerRemainingSec = sleepTimerRemainingSec
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioDetailsGlassPanel(
    details: AudioTrackQuickDetails,
    playbackSpeed: Float,
    repeatOption: RepeatOption,
    sleepTimerRemainingSec: Long?
) {
    val panelShape = RoundedCornerShape(16.dp)
    val panelSurface = styledSurfaceColor(
        baseColor = PlayerPalette.surfaceElevated.copy(alpha = 0.80f),
        visualStyle = PrismVisualStyle.GLASSY,
        isDark = true
    )
    val panelBorder = styledBorderStroke(
        baseBorderColor = PlayerPalette.accent.copy(alpha = 0.36f),
        visualStyle = PrismVisualStyle.GLASSY,
        isDark = true,
        emphasizeBorder = false
    )

    val specs = buildList {
        if (isMeaningfulAudioMeta(details.audioFormat)) {
            add("Format" to details.audioFormat)
        }
        if (isMeaningfulAudioMeta(details.audioCodec)) {
            add("Codec" to details.audioCodec)
        }
        if (details.audioBitrateKbps > 0) {
            add("Bitrate" to "${details.audioBitrateKbps} kbps")
        }
        if (details.audioSampleRateHz > 0) {
            val khz = details.audioSampleRateHz / 1000f
            val rateLabel = if (khz % 1f == 0f) "${khz.toInt()} kHz" else "%.1f kHz".format(khz)
            add("Rate" to rateLabel)
        }
        if (isMeaningfulAudioMeta(details.audioChannelConfig)) {
            add("Channels" to details.audioChannelConfig)
        }
        add("Source" to if (details.isStream) "Stream" else "Local")
        if (details.durationMs > 0L) {
            add("Duration" to formatDuration(details.durationMs))
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("audio_quick_details_panel"),
        shape = panelShape,
        color = panelSurface,
        border = panelBorder
    ) {
        Column(
            modifier = Modifier
                .clip(panelShape)
                .prismGlassSheen(visualStyle = PrismVisualStyle.GLASSY, isDark = true)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AUDIO DETAILS",
                    color = PlayerPalette.accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 0.8.sp
                )
                val sleepSummary = if (sleepTimerRemainingSec != null && sleepTimerRemainingSec > 0L) {
                    " • ${formatQuickSleepLabel(sleepTimerRemainingSec)}"
                } else {
                    ""
                }
                Text(
                    text = "${formatQuickSpeedLabel(playbackSpeed)} • ${repeatOption.shortLabel}$sleepSummary",
                    color = PlayerPalette.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1
                )
            }
            HorizontalDivider(
                thickness = 0.6.dp,
                color = PlayerPalette.border.copy(alpha = 0.45f)
            )
            specs.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { (label, value) ->
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = label,
                                color = PlayerPalette.textMuted,
                                fontSize = 9.5.sp,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1
                            )
                            Text(
                                text = value,
                                color = PlayerPalette.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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

@Composable
private fun QuickAudioActionChip(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val chipShape = RoundedCornerShape(14.dp)
    val chipColor = if (active) {
        PlayerPalette.accentSoft.copy(alpha = 0.72f)
    } else {
        styledSurfaceColor(
            baseColor = PlayerPalette.surfaceElevated.copy(alpha = 0.80f),
            visualStyle = PrismVisualStyle.GLASSY,
            isDark = true
        )
    }
    val chipBorder = styledBorderStroke(
        baseBorderColor = if (active) PlayerPalette.accent.copy(alpha = 0.72f) else PlayerPalette.border,
        visualStyle = PrismVisualStyle.GLASSY,
        isDark = true,
        emphasizeBorder = active
    )

    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(chipShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = chipShape,
        color = chipColor,
        border = chipBorder
    ) {
        Row(
            modifier = Modifier
                .clip(chipShape)
                .prismGlassSheen(visualStyle = PrismVisualStyle.GLASSY, isDark = true)
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) PlayerPalette.accent else PlayerPalette.textPrimary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = if (active) PlayerPalette.accent else PlayerPalette.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = JetBrainsMonoFontFamily,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickControlsSlotAnchor(
    width: Dp,
    height: Dp,
    onPositioned: (Offset?) -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .onGloballyPositioned { coords ->
                if (coords.isAttached && coords.size.width > 0 && coords.size.height > 0) {
                    onPositioned(coords.positionInWindow())
                }
            }
            .testTag("audio_only_quick_controls_slot")
    )
}

@Composable
private fun AudioFormatBadge(
    audioFormat: String,
    isPlaying: Boolean
) {
    val badgeShape = RoundedCornerShape(10.dp)
    val badgeSurface = styledSurfaceColor(
        baseColor = PlayerPalette.surfaceElevated.copy(alpha = 0.72f),
        visualStyle = PrismVisualStyle.GLASSY,
        isDark = true
    )
    val badgeBorder = styledBorderStroke(
        baseBorderColor = if (isPlaying) PlayerPalette.success.copy(alpha = 0.36f) else PlayerPalette.border,
        visualStyle = PrismVisualStyle.GLASSY,
        isDark = true,
        emphasizeBorder = false
    )
    val label = if (isMeaningfulAudioMeta(audioFormat)) "AUDIO • $audioFormat" else "AUDIO ENGINE"

    Surface(
        shape = badgeShape,
        color = badgeSurface,
        border = badgeBorder
    ) {
        Row(
            modifier = Modifier
                .clip(badgeShape)
                .prismGlassSheen(visualStyle = PrismVisualStyle.GLASSY, isDark = true)
                .padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (isPlaying) PlayerPalette.success else PlayerPalette.textMuted)
            )
            Text(
                text = label,
                color = if (isPlaying) PlayerPalette.success else PlayerPalette.textSecondary,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
