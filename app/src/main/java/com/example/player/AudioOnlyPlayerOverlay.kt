package com.example.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import kotlin.math.roundToInt

internal val QUICK_AUDIO_SPEED_PRESETS = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.75f)
internal val QUICK_SLEEP_PRESETS_MIN = listOf(0, 15, 30, 60)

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

internal fun formatQuickSleepLabel(remainingSec: Long?): String {
    if (remainingSec == null || remainingSec <= 0L) return "Sleep"
    val mins = (remainingSec + 59L) / 60L
    return "${mins}m"
}

/**
 * Full-screen visual backdrop for Audio-Only playback, positioned beneath [PlayerGestureOverlay]
 * so all touch gestures and floating gesture HUDs (volume, seek, ripples) layer cleanly above it.
 *
 * When a video track is present and controls are unlocked, reserves an exact layout slot for the
 * interactive "Return to Video" button rendered by [AudioOnlyReturnToVideoOverlay] above the
 * gesture & HUD overlays so taps on the button are never swallowed by the gesture surface.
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
        initialValue = 0.98f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "audioRingScale"
    )
    val barPhase by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(680, easing = LinearEasing),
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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(PlayerPalette.background)
            .safeDrawingPadding()
            .testTag("audio_only_backdrop")
    ) {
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = PlayerPalette.surfaceElevated.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, PlayerPalette.border),
                        modifier = Modifier.widthIn(max = 560.dp)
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
                                    color = PlayerPalette.accentSoft.copy(alpha = 0.35f),
                                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.55f))
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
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
                                AudioFormatBadge(audioFormat = audioFormat)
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
                    isCompactHeight -> 92.dp
                    hudActiveAndUnlocked && availableMiddleHeight < 340.dp -> 108.dp
                    hudActiveAndUnlocked -> 124.dp
                    else -> 152.dp
                }
                val innerRingSize = when {
                    isCompactHeight -> 68.dp
                    hudActiveAndUnlocked && availableMiddleHeight < 340.dp -> 80.dp
                    hudActiveAndUnlocked -> 92.dp
                    else -> 112.dp
                }
                val headphonesIconSize = when {
                    isCompactHeight -> 28.dp
                    hudActiveAndUnlocked -> 34.dp
                    else -> 44.dp
                }
                val eqHeight = if (isCompactHeight || hudActiveAndUnlocked) 18.dp else 24.dp
                val postRingGap = if (isCompactHeight || hudActiveAndUnlocked) 12.dp else 20.dp
                val postEqGap = if (isCompactHeight || hudActiveAndUnlocked) 10.dp else 16.dp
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
                        Surface(
                            modifier = Modifier.size(outerRingSize),
                            shape = CircleShape,
                            color = PlayerPalette.accentSoft.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, PlayerPalette.border)
                        ) {}

                        Surface(
                            modifier = Modifier.size(innerRingSize),
                            shape = CircleShape,
                            color = PlayerPalette.surfaceElevated,
                            border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.6f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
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
                        weights.forEachIndexed { idx, base ->
                            val factor = if (!isPlaying) {
                                0.28f
                            } else if (idx % 2 == 0) {
                                (base * barPhase).coerceIn(0.25f, 1f)
                            } else {
                                (base * (1.25f - barPhase)).coerceIn(0.25f, 1f)
                            }
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height((eqHeight * 0.92f * factor).coerceAtLeast(5.dp))
                                    .clip(CircleShape)
                                    .background(
                                        if (isPlaying) PlayerPalette.accent else PlayerPalette.textMuted
                                    )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(postEqGap))

                    Text(
                        text = title.ifEmpty { "Media Stream" },
                        color = PlayerPalette.textPrimary,
                        fontSize = if (isCompactHeight) 16.sp else 19.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily,
                        maxLines = if (isCompactHeight) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 8.dp))

                    AudioFormatBadge(audioFormat = audioFormat)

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
 * Interactive one-tap quick controls row (Speed, Sleep Timer, Repeat, Minimize to Mini Bar)
 * rendered above [PlayerGestureOverlay] so taps respond reliably while audio gestures remain
 * active across the rest of the screen.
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
    onOpenQueueHub: (() -> Unit)? = null
) {
    if (!visible) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (slotTopLeftInWindow != null) {
            val offsetX = (slotTopLeftInWindow.x - rootTopLeftInWindow.x).roundToInt()
            val offsetY = (slotTopLeftInWindow.y - rootTopLeftInWindow.y).roundToInt()
            val maxSafeRowWidth = (maxWidth - 128.dp).coerceAtLeast(220.dp)
            val speedActive = kotlin.math.abs(playbackSpeed - 1.0f) >= 0.05f
            val sleepActive = sleepTimerRemainingSec != null && sleepTimerRemainingSec > 0L
            val repeatActive = repeatOption != RepeatOption.OFF

            FlowRow(
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .widthIn(max = maxSafeRowWidth)
                    .onSizeChanged { size -> onMeasuredSize(size) }
                    .testTag("audio_only_quick_controls"),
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
                    label = formatQuickSleepLabel(sleepTimerRemainingSec),
                    contentDescription = if (sleepActive) "Sleep timer ${formatQuickSleepLabel(sleepTimerRemainingSec)}" else "Set sleep timer",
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
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = if (active) PlayerPalette.accentSoft else PlayerPalette.surfaceElevated.copy(alpha = 0.9f),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) PlayerPalette.accent.copy(alpha = 0.65f) else PlayerPalette.border
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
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
private fun AudioFormatBadge(audioFormat: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = PlayerPalette.surfaceElevated,
        border = BorderStroke(1.dp, PlayerPalette.border)
    ) {
        Text(
            text = if (audioFormat != "--") "AUDIO • $audioFormat" else "AUDIO ENGINE",
            color = PlayerPalette.success,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}
