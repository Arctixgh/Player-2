package com.prismplay.player

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class GestureHudType {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK,
    DOUBLE_TAP_REWIND,
    DOUBLE_TAP_FORWARD,
    DOUBLE_TAP_PLAY_PAUSE,
    ZOOM,
    CHANNEL_SWITCH
}

internal fun formatCompactSpeedLabel(speed: Float): String {
    val rounded = (speed * 100f).roundToInt() / 100f
    return if (rounded % 1f == 0f) {
        "${rounded.toInt()}x"
    } else if ((rounded * 10f) % 1f == 0f) {
        "${String.format(java.util.Locale.US, "%.1f", rounded)}x"
    } else {
        "${rounded}x"
    }
}

/**
 * Determines whether a downward gesture during a touch-and-hold should engage and lock 2x playback speed
 * instead of vertical brightness/volume drag.
 */
internal fun shouldEngage2xDownwardHoldGesture(
    startX: Float,
    layoutWidth: Float,
    dx: Float,
    dy: Float,
    heldDurationMs: Long,
    hasBriefStationaryHold: Boolean,
    downwardEngageSlopPx: Float = 20f
): Boolean {
    if (dy <= downwardEngageSlopPx) return false
    if (abs(dy) <= abs(dx) * 1.15f) return false
    val safeWidth = layoutWidth.coerceAtLeast(1f)
    val inCenterZone = startX in (safeWidth * 0.32f)..(safeWidth * 0.68f)
    return inCenterZone && (hasBriefStationaryHold || heldDurationMs >= 40L || dy >= downwardEngageSlopPx)
}

/**
 * Determines whether a downward swipe while 2x hold is active locks 2x speed hands-free
 * so lifting the finger keeps playback at 2x speed.
 */
internal fun shouldLock2xSpeedOnDownwardSwipe(
    dyFromStart: Float,
    dyFromHoldOrigin: Float,
    dx: Float,
    downwardLockSlopPx: Float = 18f
): Boolean {
    val maxDownDelta = maxOf(dyFromStart, dyFromHoldOrigin)
    if (maxDownDelta < downwardLockSlopPx) return false
    return maxDownDelta >= abs(dx) * 0.9f
}

/**
 * Determines whether an upward swipe while 2x speed is active/locked releases 2x speed
 * and restores the user's previous playback speed.
 */
internal fun shouldRelease2xSpeedOnUpwardSwipe(
    upwardDelta: Float,
    dx: Float,
    upwardReleaseSlopPx: Float = 22f
): Boolean {
    if (upwardDelta < upwardReleaseSlopPx) return false
    return upwardDelta >= abs(dx) * 0.9f
}

internal fun computeBrightnessGestureTravelPx(
    layoutHeightPx: Float,
    density: Float
): Float {
    val safeHeight = layoutHeightPx.coerceAtLeast(1f)
    val safeDensity = density.coerceAtLeast(1f)
    return (safeHeight * 0.52f).coerceIn(160f * safeDensity, 300f * safeDensity)
}

internal fun computeVolumeGestureTravelPx(
    layoutHeightPx: Float,
    density: Float
): Float {
    val safeHeight = layoutHeightPx.coerceAtLeast(1f)
    val safeDensity = density.coerceAtLeast(1f)
    // Travel distance per 1.0f unit (so full 0%..200% boost spans 2x this distance)
    return (safeHeight * 0.36f).coerceIn(115f * safeDensity, 200f * safeDensity)
}

internal fun applyIncrementalBrightnessDelta(
    current: Float,
    deltaY: Float,
    layoutHeightPx: Float,
    density: Float,
    isNightMode: Boolean
): Float {
    val minBrightness = if (isNightMode) 0.05f else 0.01f
    val maxBrightness = if (isNightMode) 0.95f else 1.0f
    val travelPx = computeBrightnessGestureTravelPx(layoutHeightPx, density).coerceAtLeast(1f)
    return (current + (-deltaY / travelPx)).coerceIn(minBrightness, maxBrightness)
}

internal fun applyIncrementalVolumeDelta(
    current: Float,
    deltaY: Float,
    layoutHeightPx: Float,
    density: Float
): Float {
    val travelPerUnitPx = computeVolumeGestureTravelPx(layoutHeightPx, density).coerceAtLeast(1f)
    return (current + (-deltaY / travelPerUnitPx)).coerceIn(0f, 2f)
}

internal fun resolveEdgeSliderValueFromY(
    localY: Float,
    trackHeightPx: Float,
    minValue: Float,
    maxValue: Float
): Float {
    val safeHeight = trackHeightPx.coerceAtLeast(1f)
    val ratio = (1f - (localY / safeHeight)).coerceIn(0f, 1f)
    return (minValue + ratio * (maxValue - minValue)).coerceIn(minValue, maxValue)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PlayerGestureOverlay(
    isLocked: Boolean,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    isTemporarySpeedActive: Boolean,
    isTemporarySpeedLocked: Boolean = false,
    temporarySpeedValue: Float,
    volumePercent: Float,
    brightnessPercent: Float,
    seekStepSec: Int,
    enableBrightnessGesture: Boolean,
    enableVolumeGesture: Boolean,
    enableSeekGesture: Boolean,
    enableZoomGesture: Boolean = true,
    zoomScale: Float = VideoZoomState.MIN_ZOOM_SCALE,
    controlsVisible: Boolean = false,
    controlsTimeoutSec: Int = 4,
    isNightMode: Boolean = false,
    isAudioOnlyMode: Boolean = false,
    onToggleControls: () -> Unit,
    onDoubleTapSeek: (Long) -> Unit,
    onDoubleTapPlayPause: () -> Unit,
    onTemporarySpeed: (Boolean) -> Unit,
    onLockTemporarySpeed: (Boolean) -> Unit = {},
    onAdjustBrightness: (Float) -> Unit,
    onAdjustVolume: (Float) -> Unit,
    onSeekConfirm: (Long) -> Unit,
    onPinchZoom: (scaleFactor: Float, focusX: Float, focusY: Float, panDx: Float, panDy: Float) -> Unit = { _, _, _, _, _ -> },
    onPinchEnd: () -> Unit = {},
    onPanZoom: (panDx: Float, panDy: Float) -> Unit = { _, _ -> },
    onDoubleTapZoomToggle: (tapX: Float, tapY: Float) -> Unit = { _, _ -> },
    onResetZoom: () -> Unit = {},
    onGestureInteraction: () -> Unit = {},
    onGestureActiveChange: (Boolean) -> Unit = {},
    gestureSensitivity: Float = 1.0f,
    allowLockedFastSpeed: Boolean = true,
    doubleTapLeftAction: GestureAction = GestureAction.SEEK_BACKWARD,
    doubleTapCenterAction: GestureAction = GestureAction.PLAY_PAUSE,
    doubleTapRightAction: GestureAction = GestureAction.SEEK_FORWARD,
    verticalLeftAction: GestureAction = GestureAction.BRIGHTNESS,
    verticalRightAction: GestureAction = GestureAction.VOLUME,
    longPressAction: GestureAction = GestureAction.TEMP_SPEED,
    showSideBrightnessPill: Boolean = true,
    showSideVolumePill: Boolean = true,
    onToggleMute: () -> Unit = {},
    onToggleLock: () -> Unit = {},
    isIptvLiveSession: Boolean = false,
    enableIptvChannelSwipe: Boolean = false,
    iptvHasNextChannel: Boolean = false,
    iptvHasPreviousChannel: Boolean = false,
    iptvNextChannelLabel: String? = null,
    iptvPreviousChannelLabel: String? = null,
    onIptvChannelUp: () -> Unit = {},
    onIptvChannelDown: () -> Unit = {},
    activeWalkthroughTargetId: WalkthroughTargetId? = null,
    activeWalkthroughFeatureId: String? = null,
    onRegisterTargetBounds: (WalkthroughTargetId, Rect) -> Unit = { _, _ -> },
    onClearTargetBounds: (WalkthroughTargetId) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current

    var activeHud by remember { mutableStateOf(GestureHudType.NONE) }
    var hudText by remember { mutableStateOf("") }
    var hudSubText by remember { mutableStateOf("") }
    var hudProgress by remember { mutableFloatStateOf(0f) }
    var hudDismissToken by remember { mutableIntStateOf(0) }

    var startX by remember { mutableFloatStateOf(0f) }
    var startY by remember { mutableFloatStateOf(0f) }
    var currentTouchY by remember { mutableFloatStateOf(0f) }
    var lastVerticalDragY by remember { mutableFloatStateOf(0f) }
    var holdOriginY by remember { mutableFloatStateOf(0f) }
    var touchDownTimeMs by remember { mutableLongStateOf(0L) }
    var isDragging by remember { mutableStateOf(false) }
    var dragDirection by remember { mutableIntStateOf(0) }
    var isBrightnessRailDragging by remember { mutableStateOf(false) }
    var isVolumeRailDragging by remember { mutableStateOf(false) }
    val isEdgeRailDragging = isBrightnessRailDragging || isVolumeRailDragging
    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var initialPositionOnDrag by remember { mutableLongStateOf(0L) }
    var liveDragBrightness by remember { mutableFloatStateOf(brightnessPercent) }
    var liveDragVolume by remember { mutableFloatStateOf(volumePercent) }

    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }
    var lastTapY by remember { mutableFloatStateOf(0f) }
    var pendingSingleTap by remember { mutableStateOf(false) }
    var longPressJob by remember { mutableStateOf<Job?>(null) }
    var longPressTriggered by remember { mutableStateOf(false) }
    var speedHoldSessionActive by remember { mutableStateOf(false) }
    var speedLockedInThisGesture by remember { mutableStateOf(false) }
    var wasSpeedLockedAtTouchDown by remember { mutableStateOf(false) }
    var speedReleasedByUpwardGesture by remember { mutableStateOf(false) }
    var maxDownYDuringHold by remember { mutableFloatStateOf(0f) }
    var minUpYDuringHold by remember { mutableFloatStateOf(0f) }
    var speedActivityToken by remember { mutableIntStateOf(0) }
    var accumulatedSeekSec by remember { mutableIntStateOf(0) }
    var lastDoubleTapTime by remember { mutableLongStateOf(0L) }
    var lastDoubleTapSide by remember { mutableIntStateOf(0) }

    // Auto-hide state for the circular 2x indicator following the player overlay timeout
    var showCircularSpeedIndicator by remember { mutableStateOf(false) }
    LaunchedEffect(
        isTemporarySpeedActive,
        isTemporarySpeedLocked,
        controlsVisible,
        isLocked,
        speedActivityToken,
        controlsTimeoutSec
    ) {
        if (!isTemporarySpeedActive) {
            showCircularSpeedIndicator = false
        } else {
            showCircularSpeedIndicator = true
            val baseTimeoutMs = controlsTimeoutSec.coerceAtLeast(2) * 1000L
            val effectiveTimeoutMs = if (isLocked) minOf(baseTimeoutMs, 2600L) else baseTimeoutMs
            delay(effectiveTimeoutMs)
            showCircularSpeedIndicator = false
        }
    }

    val isActivelySlidingVertical =
        (isDragging && (dragDirection == 2 || dragDirection == 3)) || isEdgeRailDragging

    LaunchedEffect(activeHud, hudDismissToken, isActivelySlidingVertical) {
        if (activeHud != GestureHudType.NONE && activeHud != GestureHudType.SEEK && !isActivelySlidingVertical) {
            val lingerMs = if (activeHud == GestureHudType.BRIGHTNESS || activeHud == GestureHudType.VOLUME) {
                650L
            } else {
                800L
            }
            delay(lingerMs)
            activeHud = GestureHudType.NONE
            accumulatedSeekSec = 0
            lastDoubleTapSide = 0
        }
    }

    LaunchedEffect(pendingSingleTap) {
        if (pendingSingleTap) {
            delay(250L)
            if (pendingSingleTap) {
                pendingSingleTap = false
                if (isTemporarySpeedActive) {
                    speedActivityToken++
                }
                onToggleControls()
            }
        }
    }

    val latestIsLocked by rememberUpdatedState(isLocked)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestCurrentPositionMs by rememberUpdatedState(currentPositionMs)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestIsTemporarySpeedActive by rememberUpdatedState(isTemporarySpeedActive)
    val latestIsTemporarySpeedLocked by rememberUpdatedState(isTemporarySpeedLocked)
    val latestVolumePercent by rememberUpdatedState(volumePercent)
    val latestBrightnessPercent by rememberUpdatedState(brightnessPercent)
    val latestSeekStepSec by rememberUpdatedState(seekStepSec)
    val latestEnableBrightness by rememberUpdatedState(enableBrightnessGesture)
    val latestEnableVolume by rememberUpdatedState(enableVolumeGesture)
    val latestEnableSeek by rememberUpdatedState(enableSeekGesture)
    val latestEnableZoom by rememberUpdatedState(enableZoomGesture)
    val latestZoomScale by rememberUpdatedState(zoomScale)
    val latestIsNightMode by rememberUpdatedState(isNightMode)
    val latestOnToggleControls by rememberUpdatedState(onToggleControls)
    val latestOnDoubleTapSeek by rememberUpdatedState(onDoubleTapSeek)
    val latestOnDoubleTapPlayPause by rememberUpdatedState(onDoubleTapPlayPause)
    val latestOnTemporarySpeed by rememberUpdatedState(onTemporarySpeed)
    val latestOnLockTemporarySpeed by rememberUpdatedState(onLockTemporarySpeed)
    val latestOnAdjustBrightness by rememberUpdatedState(onAdjustBrightness)
    val latestOnAdjustVolume by rememberUpdatedState(onAdjustVolume)
    val latestOnSeekConfirm by rememberUpdatedState(onSeekConfirm)
    val latestOnPinchZoom by rememberUpdatedState(onPinchZoom)
    val latestOnPinchEnd by rememberUpdatedState(onPinchEnd)
    val latestOnPanZoom by rememberUpdatedState(onPanZoom)
    val latestOnDoubleTapZoomToggle by rememberUpdatedState(onDoubleTapZoomToggle)
    val latestOnResetZoom by rememberUpdatedState(onResetZoom)
    val latestOnGestureInteraction by rememberUpdatedState(onGestureInteraction)
    val latestOnGestureActiveChange by rememberUpdatedState(onGestureActiveChange)
    val latestGestureSensitivity by rememberUpdatedState(gestureSensitivity.coerceIn(0.5f, 2.0f))
    val latestAllowLockedFastSpeed by rememberUpdatedState(allowLockedFastSpeed)
    val latestDoubleTapLeftAction by rememberUpdatedState(doubleTapLeftAction)
    val latestDoubleTapCenterAction by rememberUpdatedState(doubleTapCenterAction)
    val latestDoubleTapRightAction by rememberUpdatedState(doubleTapRightAction)
    val latestVerticalLeftAction by rememberUpdatedState(verticalLeftAction)
    val latestVerticalRightAction by rememberUpdatedState(verticalRightAction)
    val latestLongPressAction by rememberUpdatedState(longPressAction)
    val latestOnToggleMute by rememberUpdatedState(onToggleMute)
    val latestOnToggleLock by rememberUpdatedState(onToggleLock)
    val latestIsIptvLiveSession by rememberUpdatedState(isIptvLiveSession)
    val latestEnableIptvChannelSwipe by rememberUpdatedState(enableIptvChannelSwipe)
    val latestIptvHasNextChannel by rememberUpdatedState(iptvHasNextChannel)
    val latestIptvHasPreviousChannel by rememberUpdatedState(iptvHasPreviousChannel)
    val latestIptvNextChannelLabel by rememberUpdatedState(iptvNextChannelLabel)
    val latestIptvPreviousChannelLabel by rememberUpdatedState(iptvPreviousChannelLabel)
    val latestOnIptvChannelUp by rememberUpdatedState(onIptvChannelUp)
    val latestOnIptvChannelDown by rememberUpdatedState(onIptvChannelDown)
    var channelSwipePendingUp by remember { mutableStateOf(true) }

    var layoutWidth by remember { mutableFloatStateOf(1000f) }
    var layoutHeight by remember { mutableFloatStateOf(1000f) }

    // Native multi-touch pinch-to-zoom & zoomed pan tracking state (zero-allocation primitives)
    var isPinching by remember { mutableStateOf(false) }
    var pinchOccurredInGesture by remember { mutableStateOf(false) }
    var lastPinchSpan by remember { mutableFloatStateOf(0f) }
    var lastPinchFocusX by remember { mutableFloatStateOf(0f) }
    var lastPinchFocusY by remember { mutableFloatStateOf(0f) }
    var isPanningZoomed by remember { mutableStateOf(false) }
    var lastPanX by remember { mutableFloatStateOf(0f) }
    var lastPanY by remember { mutableFloatStateOf(0f) }
    var activePanPointerId by remember { mutableIntStateOf(MotionEvent.INVALID_POINTER_ID) }
    var livePinchScale by remember { mutableFloatStateOf(zoomScale) }
    var zoomHudPulseToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(zoomScale, isPinching) {
        if (!isPinching) {
            livePinchScale = zoomScale
        }
    }

    // Keep zoom HUD visible briefly whenever zoomScale updates during pinch/double-tap
    LaunchedEffect(zoomHudPulseToken) {
        if (zoomHudPulseToken > 0) {
            delay(900L)
            if (activeHud == GestureHudType.ZOOM && !isPinching) {
                activeHud = GestureHudType.NONE
            }
        }
    }

    LaunchedEffect(isLocked) {
        if (isLocked) {
            isDragging = false
            dragDirection = 0
            isBrightnessRailDragging = false
            isVolumeRailDragging = false
            isPinching = false
            isPanningZoomed = false
        }
    }

    LaunchedEffect(controlsVisible) {
        if (!controlsVisible) {
            isBrightnessRailDragging = false
            isVolumeRailDragging = false
        }
    }

    val isGestureActive = isDragging || isEdgeRailDragging || isPinching || isPanningZoomed
    LaunchedEffect(isGestureActive) {
        latestOnGestureActiveChange(isGestureActive)
    }
    DisposableEffect(Unit) {
        onDispose {
            latestOnGestureActiveChange(false)
        }
    }

    val tapSlopPx = 12f * density
    val doubleTapMaxDistPx = 56f * density
    val pinchMinSpanPx = 8f * density
    val panSlopPx = 8f * density
    val upwardReleaseSlopPx = 12f * density
    val downwardEngageSlopPx = 10f * density
    val downwardLockSlopPx = 10f * density
    var hasBriefStationaryHold by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                val newW = size.width.toFloat().coerceAtLeast(1f)
                val newH = size.height.toFloat().coerceAtLeast(1f)
                val wasWide = layoutWidth > layoutHeight
                val isNowWide = newW > newH
                val orientationFlipped = (layoutWidth > 1f && layoutHeight > 1f && wasWide != isNowWide)
                layoutWidth = newW
                layoutHeight = newH
                if (orientationFlipped) {
                    longPressJob?.cancel()
                    pendingSingleTap = false
                    lastTapTime = 0L
                    lastDoubleTapSide = 0
                    isDragging = false
                    dragDirection = 0
                    seekDeltaMs = 0L
                    isPinching = false
                    pinchOccurredInGesture = false
                    isPanningZoomed = false
                    isBrightnessRailDragging = false
                    isVolumeRailDragging = false
                    activePanPointerId = MotionEvent.INVALID_POINTER_ID
                    if (activeHud == GestureHudType.SEEK ||
                        activeHud == GestureHudType.CHANNEL_SWITCH ||
                        activeHud == GestureHudType.BRIGHTNESS ||
                        activeHud == GestureHudType.VOLUME
                    ) {
                        activeHud = GestureHudType.NONE
                    }
                    if (speedHoldSessionActive && !speedLockedInThisGesture) {
                        latestOnLockTemporarySpeed(false)
                        latestOnTemporarySpeed(false)
                    }
                    speedHoldSessionActive = false
                    longPressTriggered = false
                }
            }
    ) {
        val isWideViewport = maxWidth > maxHeight || maxWidth >= 600.dp
        val isSliderTargetedByWalkthrough =
            activeWalkthroughTargetId == WalkthroughTargetId.BRIGHTNESS_EDGE_SLIDER ||
                activeWalkthroughTargetId == WalkthroughTargetId.VOLUME_EDGE_SLIDER
        val showEdgeSliders = controlsVisible && !isLocked && (maxHeight >= 240.dp || isSliderTargetedByWalkthrough)
        val isCompactEdgeSlider = maxHeight < 440.dp

        val gestureEdgeZoneHeight = (maxHeight * 0.34f).coerceIn(104.dp, 168.dp)
        val isLeftZoneActive = activeWalkthroughTargetId == WalkthroughTargetId.LEFT_GESTURE_ZONE
        val isRightZoneActive = activeWalkthroughTargetId == WalkthroughTargetId.RIGHT_GESTURE_ZONE
        val centerAnchorWidth = if (isWideViewport) {
            (maxWidth * 0.34f).coerceIn(192.dp, 248.dp)
        } else {
            (maxWidth * 0.62f).coerceIn(192.dp, 248.dp)
        }
        val centerAnchorHeight = 52.dp

        // Measured compact anchors for walkthrough gesture targets (never full-screen cutouts)
        DisposableEffect(Unit) {
            onDispose {
                onClearTargetBounds(WalkthroughTargetId.LEFT_GESTURE_ZONE)
                onClearTargetBounds(WalkthroughTargetId.RIGHT_GESTURE_ZONE)
                onClearTargetBounds(WalkthroughTargetId.CENTER_GESTURE_ZONE)
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .safeDrawingPadding()
                .padding(start = 10.dp)
                .width(if (isLeftZoneActive) 88.dp else 64.dp)
                .height(if (isLeftZoneActive) 76.dp else gestureEdgeZoneHeight)
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInWindow()
                    if (b.width > 1f && b.height > 1f) {
                        onRegisterTargetBounds(WalkthroughTargetId.LEFT_GESTURE_ZONE, b)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (isLeftZoneActive) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PlayerPalette.overlayPill.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, PlayerPalette.warning.copy(alpha = 0.55f)),
                    shadowElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_brightness_medium),
                            contentDescription = null,
                            tint = PlayerPalette.warning,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Swipe ↑↓\nBrightness",
                            color = PlayerPalette.textPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .safeDrawingPadding()
                .padding(end = 10.dp)
                .width(if (isRightZoneActive) 88.dp else 64.dp)
                .height(if (isRightZoneActive) 76.dp else gestureEdgeZoneHeight)
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInWindow()
                    if (b.width > 1f && b.height > 1f) {
                        onRegisterTargetBounds(WalkthroughTargetId.RIGHT_GESTURE_ZONE, b)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (isRightZoneActive) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PlayerPalette.overlayPill.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.55f)),
                    shadowElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_volume_up),
                            contentDescription = null,
                            tint = PlayerPalette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Swipe ↑↓\nVolume",
                            color = PlayerPalette.textPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(centerAnchorWidth)
                .height(centerAnchorHeight)
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInWindow()
                    if (b.width > 1f && b.height > 1f) {
                        onRegisterTargetBounds(WalkthroughTargetId.CENTER_GESTURE_ZONE, b)
                    }
                }
                .testTag("gesture_zone_center"),
            contentAlignment = Alignment.Center
        ) {
            if (activeWalkthroughTargetId == WalkthroughTargetId.CENTER_GESTURE_ZONE) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PlayerPalette.overlayPill.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.55f)),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (activeWalkthroughFeatureId == "zoom_control") {
                                ImageVector.vectorResource(R.drawable.ic_m_zoom_out_map)
                            } else {
                                ImageVector.vectorResource(R.drawable.ic_m_fast_forward)
                            },
                            contentDescription = null,
                            tint = PlayerPalette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = when (activeWalkthroughFeatureId) {
                                "zoom_control" -> "Pinch 1.0x–4.0x • Pan"
                                "playback_speed" -> "Hold ${formatCompactSpeedLabel(temporarySpeedValue)} • Swipe ↓ Lock"
                                else -> "Swipe Seek • Double-Tap ±${seekStepSec}s"
                            },
                            color = PlayerPalette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("gesture_overlay")
                .pointerInteropFilter { motionEvent ->
                    if (latestIsLocked) {
                        if (!latestAllowLockedFastSpeed) {
                            when (motionEvent.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    startX = motionEvent.x
                                    startY = motionEvent.y
                                }
                                MotionEvent.ACTION_UP -> {
                                    val dx = abs(motionEvent.x - startX)
                                    val dy = abs(motionEvent.y - startY)
                                    if (dx < tapSlopPx && dy < tapSlopPx) {
                                        latestOnToggleControls()
                                    }
                                }
                            }
                            return@pointerInteropFilter true
                        }
                        when (motionEvent.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            startX = motionEvent.x
                            startY = motionEvent.y
                            currentTouchY = motionEvent.y
                            holdOriginY = motionEvent.y
                            touchDownTimeMs = System.currentTimeMillis()
                            hasBriefStationaryHold = false
                            longPressTriggered = false
                            speedHoldSessionActive = false
                            speedLockedInThisGesture = false
                            wasSpeedLockedAtTouchDown = latestIsTemporarySpeedLocked || latestIsTemporarySpeedActive
                            speedReleasedByUpwardGesture = false
                            maxDownYDuringHold = motionEvent.y
                            minUpYDuringHold = motionEvent.y
                            longPressJob?.cancel()
                            longPressJob = coroutineScope.launch {
                                delay(200L)
                                if (!speedHoldSessionActive && !speedReleasedByUpwardGesture) {
                                    longPressTriggered = true
                                    speedHoldSessionActive = true
                                    holdOriginY = currentTouchY
                                    maxDownYDuringHold = currentTouchY
                                    minUpYDuringHold = currentTouchY
                                    speedActivityToken++
                                    latestOnTemporarySpeed(true)
                                    if (currentTouchY - startY >= downwardLockSlopPx) {
                                        speedLockedInThisGesture = true
                                        latestOnLockTemporarySpeed(true)
                                    }
                                }
                            }
                        }

                        MotionEvent.ACTION_MOVE -> {
                            currentTouchY = motionEvent.y
                            val dx = motionEvent.x - startX
                            val dy = motionEvent.y - startY

                            if (
                                wasSpeedLockedAtTouchDown &&
                                !speedHoldSessionActive &&
                                shouldRelease2xSpeedOnUpwardSwipe(-dy, dx, upwardReleaseSlopPx)
                            ) {
                                longPressJob?.cancel()
                                speedHoldSessionActive = true
                                speedLockedInThisGesture = false
                                speedReleasedByUpwardGesture = true
                                minUpYDuringHold = motionEvent.y
                                longPressTriggered = false
                                latestOnLockTemporarySpeed(false)
                                latestOnTemporarySpeed(false)
                                return@pointerInteropFilter true
                            }

                            if (
                                !speedHoldSessionActive &&
                                dy > downwardEngageSlopPx &&
                                abs(dy) > abs(dx) * 1.15f
                            ) {
                                longPressJob?.cancel()
                                longPressTriggered = true
                                speedHoldSessionActive = true
                                speedLockedInThisGesture = true
                                speedReleasedByUpwardGesture = false
                                holdOriginY = startY
                                maxDownYDuringHold = motionEvent.y
                                minUpYDuringHold = motionEvent.y
                                speedActivityToken++
                                latestOnTemporarySpeed(true)
                                latestOnLockTemporarySpeed(true)
                            } else if (speedHoldSessionActive) {
                                if (!speedReleasedByUpwardGesture) {
                                    if (motionEvent.y > maxDownYDuringHold) {
                                        maxDownYDuringHold = motionEvent.y
                                    }
                                    if (
                                        !speedLockedInThisGesture &&
                                        shouldLock2xSpeedOnDownwardSwipe(
                                            dyFromStart = dy,
                                            dyFromHoldOrigin = motionEvent.y - holdOriginY,
                                            dx = dx,
                                            downwardLockSlopPx = downwardLockSlopPx
                                        )
                                    ) {
                                        speedLockedInThisGesture = true
                                        speedActivityToken++
                                        latestOnLockTemporarySpeed(true)
                                    }
                                    if (
                                        shouldRelease2xSpeedOnUpwardSwipe(
                                            upwardDelta = maxDownYDuringHold - motionEvent.y,
                                            dx = dx,
                                            upwardReleaseSlopPx = upwardReleaseSlopPx
                                        )
                                    ) {
                                        speedReleasedByUpwardGesture = true
                                        speedLockedInThisGesture = false
                                        minUpYDuringHold = motionEvent.y
                                        longPressTriggered = false
                                        latestOnLockTemporarySpeed(false)
                                        latestOnTemporarySpeed(false)
                                    }
                                } else {
                                    if (motionEvent.y < minUpYDuringHold) {
                                        minUpYDuringHold = motionEvent.y
                                    }
                                    if (motionEvent.y - minUpYDuringHold >= downwardEngageSlopPx) {
                                        speedReleasedByUpwardGesture = false
                                        speedLockedInThisGesture = true
                                        maxDownYDuringHold = motionEvent.y
                                        longPressTriggered = true
                                        speedActivityToken++
                                        latestOnTemporarySpeed(true)
                                        latestOnLockTemporarySpeed(true)
                                    }
                                }
                            }
                        }

                        MotionEvent.ACTION_UP -> {
                            longPressJob?.cancel()
                            if (speedHoldSessionActive || longPressTriggered) {
                                if (speedLockedInThisGesture && !speedReleasedByUpwardGesture) {
                                    latestOnLockTemporarySpeed(true)
                                    speedActivityToken++
                                } else {
                                    latestOnLockTemporarySpeed(false)
                                    latestOnTemporarySpeed(false)
                                }
                                longPressTriggered = false
                                speedHoldSessionActive = false
                                speedLockedInThisGesture = false
                                speedReleasedByUpwardGesture = false
                            } else {
                                val dx = abs(motionEvent.x - startX)
                                val dy = abs(motionEvent.y - startY)
                                if (dx < tapSlopPx && dy < tapSlopPx) {
                                    if (latestIsTemporarySpeedActive) {
                                        speedActivityToken++
                                    }
                                    latestOnToggleControls()
                                }
                            }
                        }

                        MotionEvent.ACTION_CANCEL -> {
                            longPressJob?.cancel()
                            if (speedHoldSessionActive || longPressTriggered) {
                                if (!speedLockedInThisGesture) {
                                    latestOnLockTemporarySpeed(false)
                                    latestOnTemporarySpeed(false)
                                }
                            }
                            longPressTriggered = false
                            speedHoldSessionActive = false
                            speedLockedInThisGesture = false
                            speedReleasedByUpwardGesture = false
                        }
                    }
                    return@pointerInteropFilter true
                }

                val width = layoutWidth
                val height = layoutHeight

                when (motionEvent.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = motionEvent.x
                        startY = motionEvent.y
                        lastPanX = motionEvent.x
                        lastPanY = motionEvent.y
                        activePanPointerId = motionEvent.getPointerId(0)
                        isPinching = false
                        pinchOccurredInGesture = false
                        isPanningZoomed = false
                        currentTouchY = motionEvent.y
                        lastVerticalDragY = motionEvent.y
                        holdOriginY = motionEvent.y
                        touchDownTimeMs = System.currentTimeMillis()
                        hasBriefStationaryHold = false
                        isDragging = false
                        dragDirection = 0
                        seekDeltaMs = 0L
                        longPressTriggered = false
                        speedHoldSessionActive = false
                        speedLockedInThisGesture = false
                        wasSpeedLockedAtTouchDown = latestIsTemporarySpeedLocked || latestIsTemporarySpeedActive
                        speedReleasedByUpwardGesture = false
                        maxDownYDuringHold = motionEvent.y
                        minUpYDuringHold = motionEvent.y
                        initialPositionOnDrag = latestCurrentPositionMs
                        liveDragBrightness = latestBrightnessPercent
                        liveDragVolume = latestVolumePercent

                        val isCurrentlyZoomed = latestEnableZoom &&
                            latestZoomScale > VideoZoomState.ZOOM_ACTIVE_THRESHOLD
                        val inCenterZoneAtDown = motionEvent.x in (width * 0.32f)..(width * 0.68f)
                        longPressJob?.cancel()
                        if (inCenterZoneAtDown && !isCurrentlyZoomed && latestLongPressAction != GestureAction.NONE) {
                            longPressJob = coroutineScope.launch {
                                delay(if (latestLongPressAction == GestureAction.TEMP_SPEED) 200L else 420L)
                                if (!isDragging && !isPinching && !isPanningZoomed && !speedHoldSessionActive && !speedReleasedByUpwardGesture) {
                                    longPressTriggered = true
                                    pendingSingleTap = false
                                    when (latestLongPressAction) {
                                        GestureAction.TEMP_SPEED -> {
                                            speedHoldSessionActive = true
                                            holdOriginY = currentTouchY
                                            maxDownYDuringHold = currentTouchY
                                            minUpYDuringHold = currentTouchY
                                            activeHud = GestureHudType.NONE
                                            speedActivityToken++
                                            latestOnTemporarySpeed(true)
                                            if (currentTouchY - startY >= downwardLockSlopPx) {
                                                speedLockedInThisGesture = true
                                                latestOnLockTemporarySpeed(true)
                                            }
                                        }
                                        GestureAction.PLAY_PAUSE -> {
                                            latestOnDoubleTapPlayPause()
                                            activeHud = GestureHudType.DOUBLE_TAP_PLAY_PAUSE
                                            hudText = if (latestIsPlaying) "Paused" else "Playing"
                                            hudDismissToken++
                                        }
                                        GestureAction.TOGGLE_LOCK -> {
                                            latestOnToggleLock()
                                        }
                                        else -> Unit
                                    }
                                }
                            }
                        }
                        true
                    }

                    MotionEvent.ACTION_POINTER_DOWN -> {
                        if (latestEnableZoom && motionEvent.pointerCount >= 2) {
                            // Immediately cancel any single-finger gesture when a second finger lands
                            longPressJob?.cancel()
                            pendingSingleTap = false
                            hasBriefStationaryHold = false
                            seekDeltaMs = 0L
                            if (speedHoldSessionActive || longPressTriggered) {
                                if (!speedLockedInThisGesture) {
                                    latestOnLockTemporarySpeed(false)
                                    latestOnTemporarySpeed(false)
                                }
                                longPressTriggered = false
                                speedHoldSessionActive = false
                            }
                            isDragging = false
                            dragDirection = 0
                            isPanningZoomed = false
                            if (activeHud == GestureHudType.SEEK ||
                                activeHud == GestureHudType.BRIGHTNESS ||
                                activeHud == GestureHudType.VOLUME ||
                                activeHud == GestureHudType.CHANNEL_SWITCH
                            ) {
                                activeHud = GestureHudType.NONE
                            }
                            isPinching = true
                            pinchOccurredInGesture = true
                            livePinchScale = latestZoomScale

                            val x0 = motionEvent.getX(0)
                            val y0 = motionEvent.getY(0)
                            val x1 = motionEvent.getX(1)
                            val y1 = motionEvent.getY(1)
                            lastPinchSpan = hypot(x1 - x0, y1 - y0)
                            lastPinchFocusX = (x0 + x1) * 0.5f
                            lastPinchFocusY = (y0 + y1) * 0.5f
                        }
                        true
                    }

                    MotionEvent.ACTION_POINTER_UP -> {
                        if (isPinching) {
                            val liftedIndex = motionEvent.actionIndex
                            if (motionEvent.pointerCount <= 2) {
                                // Transition cleanly from 2-finger pinch to 1-finger pan on the remaining pointer
                                isPinching = false
                                val remainingIndex = if (liftedIndex == 0) 1 else 0
                                if (remainingIndex < motionEvent.pointerCount) {
                                    activePanPointerId = motionEvent.getPointerId(remainingIndex)
                                    lastPanX = motionEvent.getX(remainingIndex)
                                    lastPanY = motionEvent.getY(remainingIndex)
                                    startX = lastPanX
                                    startY = lastPanY
                                }
                            } else {
                                // 3+ fingers -> pick first two remaining pointers for continuous pinch
                                var firstIdx = -1
                                var secondIdx = -1
                                for (i in 0 until motionEvent.pointerCount) {
                                    if (i == liftedIndex) continue
                                    if (firstIdx == -1) firstIdx = i else if (secondIdx == -1) {
                                        secondIdx = i
                                        break
                                    }
                                }
                                if (firstIdx >= 0 && secondIdx >= 0) {
                                    val x0 = motionEvent.getX(firstIdx)
                                    val y0 = motionEvent.getY(firstIdx)
                                    val x1 = motionEvent.getX(secondIdx)
                                    val y1 = motionEvent.getY(secondIdx)
                                    lastPinchSpan = hypot(x1 - x0, y1 - y0)
                                    lastPinchFocusX = (x0 + x1) * 0.5f
                                    lastPinchFocusY = (y0 + y1) * 0.5f
                                }
                            }
                        } else if (motionEvent.pointerCount > 1) {
                            val liftedId = motionEvent.getPointerId(motionEvent.actionIndex)
                            if (liftedId == activePanPointerId) {
                                val newIdx = if (motionEvent.actionIndex == 0) 1 else 0
                                if (newIdx < motionEvent.pointerCount) {
                                    activePanPointerId = motionEvent.getPointerId(newIdx)
                                    lastPanX = motionEvent.getX(newIdx)
                                    lastPanY = motionEvent.getY(newIdx)
                                }
                            }
                        }
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        // Priority 1: Active two-finger pinch-to-zoom + two-finger pan
                        if (latestEnableZoom && isPinching && motionEvent.pointerCount >= 2) {
                            val x0 = motionEvent.getX(0)
                            val y0 = motionEvent.getY(0)
                            val x1 = motionEvent.getX(1)
                            val y1 = motionEvent.getY(1)
                            val currentSpan = hypot(x1 - x0, y1 - y0)
                            val focusX = (x0 + x1) * 0.5f
                            val focusY = (y0 + y1) * 0.5f

                            if (lastPinchSpan > pinchMinSpanPx && currentSpan > pinchMinSpanPx) {
                                val scaleFactor = (currentSpan / lastPinchSpan).coerceIn(0.6f, 1.8f)
                                val panDx = focusX - lastPinchFocusX
                                val panDy = focusY - lastPinchFocusY
                                latestOnPinchZoom(scaleFactor, focusX, focusY, panDx, panDy)
                                val projectedScale = (livePinchScale * scaleFactor).coerceIn(
                                    VideoZoomState.MIN_ZOOM_SCALE,
                                    VideoZoomState.MAX_ZOOM_SCALE
                                )
                                livePinchScale = projectedScale
                                activeHud = GestureHudType.ZOOM
                                hudText = VideoZoomMath.formatZoomLabel(projectedScale)
                                hudSubText = if (projectedScale <= VideoZoomState.ZOOM_SNAP_RESET_THRESHOLD) {
                                    "Fit to Screen"
                                } else {
                                    "Pinch or drag to adjust"
                                }
                                zoomHudPulseToken++
                            }
                            lastPinchSpan = currentSpan
                            lastPinchFocusX = focusX
                            lastPinchFocusY = focusY
                            return@pointerInteropFilter true
                        }

                        val singlePointerIdx = motionEvent.findPointerIndex(activePanPointerId)
                            .takeIf { it >= 0 } ?: 0
                        val activeCurX = motionEvent.getX(singlePointerIdx)
                        val activeCurY = motionEvent.getY(singlePointerIdx)

                        // Priority 2: Single-finger pan while video is zoomed in (prevents conflict with seek/brightness/volume)
                        val isCurrentlyZoomed = latestEnableZoom &&
                            latestZoomScale > VideoZoomState.ZOOM_ACTIVE_THRESHOLD
                        if (isCurrentlyZoomed && !speedHoldSessionActive && !isDragging) {
                            val totalDx = activeCurX - startX
                            val totalDy = activeCurY - startY

                            if (!isPanningZoomed && (abs(totalDx) > panSlopPx || abs(totalDy) > panSlopPx)) {
                                isPanningZoomed = true
                                pendingSingleTap = false
                                longPressJob?.cancel()
                            }
                            if (isPanningZoomed) {
                                val stepDx = activeCurX - lastPanX
                                val stepDy = activeCurY - lastPanY
                                latestOnPanZoom(stepDx, stepDy)
                                lastPanX = activeCurX
                                lastPanY = activeCurY
                                return@pointerInteropFilter true
                            }
                        } else if (pinchOccurredInGesture) {
                            // After pinching back down to 1.0x, ignore residual single-finger movement until finger lifts
                            return@pointerInteropFilter true
                        }

                        currentTouchY = activeCurY
                        val dx = activeCurX - startX
                        val dy = activeCurY - startY
                        val heldDurationMs = System.currentTimeMillis() - touchDownTimeMs
                        val inCenterZone = startX in (width * 0.32f)..(width * 0.68f)
                        val isLeftBrightnessZone = startX <= width * 0.40f
                        val isRightVolumeZone = startX >= width * 0.60f

                        if (!isDragging && !speedHoldSessionActive && abs(dx) < tapSlopPx * 2f && abs(dy) < tapSlopPx * 2f && heldDurationMs >= 45L) {
                            hasBriefStationaryHold = true
                        }

                        // If 2x speed was already locked from a previous gesture, an upward swipe in center (or after brief hold) unlocks it
                        if (
                            wasSpeedLockedAtTouchDown &&
                            !speedHoldSessionActive &&
                            !isDragging &&
                            (inCenterZone || hasBriefStationaryHold || heldDurationMs >= 55L) &&
                            shouldRelease2xSpeedOnUpwardSwipe(-dy, dx, upwardReleaseSlopPx)
                        ) {
                            longPressJob?.cancel()
                            pendingSingleTap = false
                            activeHud = GestureHudType.NONE
                            speedHoldSessionActive = true
                            speedLockedInThisGesture = false
                            speedReleasedByUpwardGesture = true
                            minUpYDuringHold = motionEvent.y
                            longPressTriggered = false
                            latestOnLockTemporarySpeed(false)
                            latestOnTemporarySpeed(false)
                            return@pointerInteropFilter true
                        }

                        // Tap & hold with a downward gesture engages AND locks 2x playback speed reliably (when long-press is TEMP_SPEED)
                        // Skip during IPTV live channel swipe sessions so vertical center swipes cleanly switch channels instead.
                        if (
                            latestLongPressAction == GestureAction.TEMP_SPEED &&
                            !(latestIsIptvLiveSession && latestEnableIptvChannelSwipe) &&
                            !speedHoldSessionActive &&
                            !isDragging &&
                            shouldEngage2xDownwardHoldGesture(
                                startX = startX,
                                layoutWidth = width,
                                dx = dx,
                                dy = dy,
                                heldDurationMs = heldDurationMs,
                                hasBriefStationaryHold = hasBriefStationaryHold,
                                downwardEngageSlopPx = downwardEngageSlopPx
                            )
                        ) {
                            longPressJob?.cancel()
                            longPressTriggered = true
                            speedHoldSessionActive = true
                            speedLockedInThisGesture = true
                            speedReleasedByUpwardGesture = false
                            holdOriginY = startY
                            maxDownYDuringHold = motionEvent.y
                            minUpYDuringHold = motionEvent.y
                            pendingSingleTap = false
                            activeHud = GestureHudType.NONE
                            speedActivityToken++
                            latestOnTemporarySpeed(true)
                            latestOnLockTemporarySpeed(true)
                            return@pointerInteropFilter true
                        }

                        // While 2x hold session is active: downward swipe LOCKS 2x speed, upward swipe UNLOCKS & releases 2x speed
                        if (speedHoldSessionActive || longPressTriggered) {
                            pendingSingleTap = false
                            isDragging = false
                            dragDirection = 0
                            activeHud = GestureHudType.NONE

                            if (!speedReleasedByUpwardGesture) {
                                if (motionEvent.y > maxDownYDuringHold) {
                                    maxDownYDuringHold = motionEvent.y
                                }
                                // Swiping downward during 2x hold locks 2x speed so lifting finger keeps 2x active
                                if (
                                    !speedLockedInThisGesture &&
                                    shouldLock2xSpeedOnDownwardSwipe(
                                        dyFromStart = dy,
                                        dyFromHoldOrigin = motionEvent.y - holdOriginY,
                                        dx = dx,
                                        downwardLockSlopPx = downwardLockSlopPx
                                    )
                                ) {
                                    speedLockedInThisGesture = true
                                    speedActivityToken++
                                    latestOnLockTemporarySpeed(true)
                                }

                                val upwardDelta = maxDownYDuringHold - motionEvent.y
                                if (
                                    shouldRelease2xSpeedOnUpwardSwipe(
                                        upwardDelta = upwardDelta,
                                        dx = dx,
                                        upwardReleaseSlopPx = upwardReleaseSlopPx
                                    )
                                ) {
                                    speedReleasedByUpwardGesture = true
                                    speedLockedInThisGesture = false
                                    minUpYDuringHold = motionEvent.y
                                    longPressTriggered = false
                                    latestOnLockTemporarySpeed(false)
                                    latestOnTemporarySpeed(false)
                                }
                            } else {
                                if (motionEvent.y < minUpYDuringHold) {
                                    minUpYDuringHold = motionEvent.y
                                }
                                val downwardDelta = motionEvent.y - minUpYDuringHold
                                if (downwardDelta >= downwardEngageSlopPx) {
                                    speedReleasedByUpwardGesture = false
                                    speedLockedInThisGesture = true
                                    maxDownYDuringHold = motionEvent.y
                                    longPressTriggered = true
                                    speedActivityToken++
                                    latestOnTemporarySpeed(true)
                                    latestOnLockTemporarySpeed(true)
                                }
                            }
                            return@pointerInteropFilter true
                        }

                        if (!longPressTriggered && !isDragging && !speedHoldSessionActive) {
                            val touchSlop = (24f / latestGestureSensitivity).coerceIn(12f, 40f)
                            if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.25f) {
                                if (latestEnableSeek) {
                                    isDragging = true
                                    dragDirection = 1
                                    pendingSingleTap = false
                                    longPressJob?.cancel()
                                }
                            } else if (abs(dy) > touchSlop && abs(dy) > abs(dx) * 1.15f) {
                                val resolvedVerticalAction = when {
                                    isLeftBrightnessZone -> latestVerticalLeftAction
                                    isRightVolumeZone -> latestVerticalRightAction
                                    else -> GestureAction.NONE
                                }
                                if (resolvedVerticalAction == GestureAction.BRIGHTNESS && latestEnableBrightness) {
                                    isDragging = true
                                    pendingSingleTap = false
                                    longPressJob?.cancel()
                                    dragDirection = 2
                                } else if (resolvedVerticalAction == GestureAction.VOLUME && latestEnableVolume) {
                                    isDragging = true
                                    pendingSingleTap = false
                                    longPressJob?.cancel()
                                    dragDirection = 3
                                } else if (latestIsIptvLiveSession && latestEnableIptvChannelSwipe) {
                                    isDragging = true
                                    pendingSingleTap = false
                                    longPressJob?.cancel()
                                    dragDirection = 4
                                }
                            }
                        }

                        if (isDragging) {
                            when (dragDirection) {
                                1 -> {
                                    val delta = ((dx / width) * 90_000f * latestGestureSensitivity).toLong()
                                    seekDeltaMs = delta
                                    val dur = latestDurationMs
                                    val target = if (dur > 0L) {
                                        (initialPositionOnDrag + delta).coerceIn(0L, dur)
                                    } else {
                                        (initialPositionOnDrag + delta).coerceAtLeast(0L)
                                    }
                                    activeHud = GestureHudType.SEEK
                                    val sign = if (delta >= 0) "+" else "-"
                                    val absMs = abs(delta)
                                    hudText = "$sign${formatDuration(absMs)}"
                                    hudSubText = "${formatDuration(target)} / ${formatDuration(dur)}"
                                    hudProgress = if (dur > 0L) target.toFloat() / dur.toFloat() else 0f
                                }

                                2 -> {
                                    val deltaY = (activeCurY - lastVerticalDragY) * latestGestureSensitivity
                                    lastVerticalDragY = activeCurY
                                    val prevBrightness = liveDragBrightness
                                    val newBrightness = applyIncrementalBrightnessDelta(
                                        current = prevBrightness,
                                        deltaY = deltaY,
                                        layoutHeightPx = height,
                                        density = density,
                                        isNightMode = latestIsNightMode
                                    )
                                    liveDragBrightness = newBrightness
                                    latestOnAdjustBrightness(newBrightness)
                                    latestOnGestureInteraction()
                                    val minB = if (latestIsNightMode) 0.05f else 0.01f
                                    val maxB = if (latestIsNightMode) 0.95f else 1.0f
                                    if ((prevBrightness > minB && newBrightness <= minB) ||
                                        (prevBrightness < maxB && newBrightness >= maxB)
                                    ) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    activeHud = GestureHudType.BRIGHTNESS
                                    val pct = (newBrightness * 100f).roundToInt().coerceIn(1, 100)
                                    hudText = "$pct%"
                                    hudSubText = if (latestIsNightMode) "NIGHT" else ""
                                    hudProgress = newBrightness
                                }

                                3 -> {
                                    val deltaY = (activeCurY - lastVerticalDragY) * latestGestureSensitivity
                                    lastVerticalDragY = activeCurY
                                    val prevVol = liveDragVolume
                                    val newVol = applyIncrementalVolumeDelta(
                                        current = prevVol,
                                        deltaY = deltaY,
                                        layoutHeightPx = height,
                                        density = density
                                    )
                                    liveDragVolume = newVol
                                    latestOnAdjustVolume(newVol)
                                    latestOnGestureInteraction()
                                    val crossedBoostBoundary =
                                        (prevVol < 1.0f && newVol >= 1.0f) || (prevVol > 1.0f && newVol <= 1.0f)
                                    val hitEndBoundary =
                                        (prevVol > 0f && newVol <= 0f) || (prevVol < 2.0f && newVol >= 2.0f)
                                    if (crossedBoostBoundary || hitEndBoundary) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    activeHud = GestureHudType.VOLUME
                                    val pct = (newVol * 100f).roundToInt().coerceIn(0, 200)
                                    hudText = "$pct%"
                                    hudSubText = if (pct > 100) "BOOST" else ""
                                    hudProgress = newVol
                                }

                                4 -> {
                                    val swipeThresholdPx = (48f * density / latestGestureSensitivity)
                                        .coerceIn(32f * density, 90f * density)
                                    val isUp = dy < 0f
                                    channelSwipePendingUp = isUp
                                    val progress = (abs(dy) / swipeThresholdPx).coerceIn(0f, 1f)
                                    val canSwitch = if (isUp) latestIptvHasNextChannel else latestIptvHasPreviousChannel
                                    val targetLabel = if (isUp) latestIptvNextChannelLabel else latestIptvPreviousChannelLabel
                                    activeHud = GestureHudType.CHANNEL_SWITCH
                                    hudText = when {
                                        isUp && canSwitch -> "Channel Up"
                                        !isUp && canSwitch -> "Channel Down"
                                        isUp -> "Last Channel"
                                        else -> "First Channel"
                                    }
                                    hudSubText = when {
                                        !canSwitch -> "End of playlist"
                                        !targetLabel.isNullOrBlank() -> targetLabel
                                        progress >= 1f -> "Release to switch"
                                        else -> "Swipe to switch"
                                    }
                                    hudProgress = progress
                                }
                            }
                        }
                        true
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        // System interruption (notification shade, edge-back, or mid-drag rotation):
                        // abort in-flight gestures cleanly without committing seeks, switching channels,
                        // or stranding 2x speed/HUD overlays.
                        longPressJob?.cancel()
                        activePanPointerId = MotionEvent.INVALID_POINTER_ID
                        val wasPinch = isPinching || pinchOccurredInGesture
                        isPinching = false
                        pinchOccurredInGesture = false
                        isPanningZoomed = false
                        pendingSingleTap = false
                        isDragging = false
                        dragDirection = 0
                        seekDeltaMs = 0L
                        hasBriefStationaryHold = false
                        if (speedHoldSessionActive || longPressTriggered) {
                            if (!speedLockedInThisGesture) {
                                latestOnLockTemporarySpeed(false)
                                latestOnTemporarySpeed(false)
                            }
                        }
                        longPressTriggered = false
                        speedHoldSessionActive = false
                        speedLockedInThisGesture = false
                        speedReleasedByUpwardGesture = false
                        if (activeHud == GestureHudType.SEEK ||
                            activeHud == GestureHudType.CHANNEL_SWITCH
                        ) {
                            activeHud = GestureHudType.NONE
                        } else if (activeHud == GestureHudType.BRIGHTNESS || activeHud == GestureHudType.VOLUME) {
                            hudDismissToken++
                        }
                        if (wasPinch) {
                            latestOnPinchEnd()
                            zoomHudPulseToken++
                        }
                        true
                    }

                    MotionEvent.ACTION_UP -> {
                        longPressJob?.cancel()
                        activePanPointerId = MotionEvent.INVALID_POINTER_ID

                        if (isPinching || pinchOccurredInGesture || isPanningZoomed) {
                            val wasPinch = isPinching || pinchOccurredInGesture
                            isPinching = false
                            pinchOccurredInGesture = false
                            isPanningZoomed = false
                            pendingSingleTap = false
                            if (wasPinch) {
                                latestOnPinchEnd()
                                zoomHudPulseToken++
                            }
                            return@pointerInteropFilter true
                        }

                        if (speedHoldSessionActive || longPressTriggered) {
                            if (speedLockedInThisGesture && !speedReleasedByUpwardGesture) {
                                // Downward swipe locked 2x speed -> keep 2x speed active when finger lifts!
                                latestOnLockTemporarySpeed(true)
                                speedActivityToken++
                            } else {
                                // Normal hold release (or upward swipe release) -> unlock and restore original speed
                                latestOnLockTemporarySpeed(false)
                                latestOnTemporarySpeed(false)
                            }
                            longPressTriggered = false
                            speedHoldSessionActive = false
                            speedLockedInThisGesture = false
                            speedReleasedByUpwardGesture = false
                            pendingSingleTap = false
                            return@pointerInteropFilter true
                        }

                        if (isDragging) {
                            val finishedDirection = dragDirection
                            isDragging = false
                            dragDirection = 0
                            if (finishedDirection == 1) {
                                val dur = latestDurationMs
                                val target = if (dur > 0L) {
                                    (initialPositionOnDrag + seekDeltaMs).coerceIn(0L, dur)
                                } else {
                                    (initialPositionOnDrag + seekDeltaMs).coerceAtLeast(0L)
                                }
                                latestOnSeekConfirm(target)
                                activeHud = GestureHudType.NONE
                            } else if (finishedDirection == 2 || finishedDirection == 3) {
                                // Linger briefly on release so user can read final Brightness / Volume level
                                hudDismissToken++
                                latestOnGestureInteraction()
                            } else if (finishedDirection == 4) {
                                val swipeThresholdPx = (48f * density / latestGestureSensitivity)
                                    .coerceIn(32f * density, 90f * density)
                                val swipeDir = com.prismplay.iptv.IptvZapperLogic.resolveChannelSwipeDirection(
                                    dx = motionEvent.x - startX,
                                    dy = motionEvent.y - startY,
                                    thresholdPx = swipeThresholdPx
                                )
                                when (swipeDir) {
                                    com.prismplay.iptv.ChannelSwitchDirection.UP -> {
                                        if (latestIptvHasNextChannel) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnIptvChannelUp()
                                            activeHud = GestureHudType.NONE
                                        } else {
                                            hudDismissToken++
                                        }
                                    }
                                    com.prismplay.iptv.ChannelSwitchDirection.DOWN -> {
                                        if (latestIptvHasPreviousChannel) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnIptvChannelDown()
                                            activeHud = GestureHudType.NONE
                                        } else {
                                            hudDismissToken++
                                        }
                                    }
                                    else -> {
                                        activeHud = GestureHudType.NONE
                                    }
                                }
                                latestOnGestureInteraction()
                            } else {
                                activeHud = GestureHudType.NONE
                            }
                        } else if (motionEvent.actionMasked == MotionEvent.ACTION_UP) {
                            val now = System.currentTimeMillis()
                            val tapX = motionEvent.x
                            val tapY = motionEvent.y
                            val timeSinceLast = now - lastTapTime
                            val distSinceLast = hypot(tapX - lastTapX, tapY - lastTapY)
                            val timeSinceDoubleTap = now - lastDoubleTapTime
                            val stepSec = latestSeekStepSec

                            if (timeSinceDoubleTap < 750L && lastDoubleTapSide != 0) {
                                val isLeft = tapX < width * 0.35f && lastDoubleTapSide == 1
                                val isRight = tapX > width * 0.65f && lastDoubleTapSide == 2
                                if (isLeft || isRight) {
                                    pendingSingleTap = false
                                    val seekMs = stepSec * 1000L
                                    accumulatedSeekSec += stepSec
                                    lastDoubleTapTime = now
                                    if (isLeft) {
                                        latestOnDoubleTapSeek(-seekMs)
                                        activeHud = GestureHudType.DOUBLE_TAP_REWIND
                                        hudText = "$accumulatedSeekSec seconds"
                                        hudDismissToken++
                                    } else {
                                        latestOnDoubleTapSeek(seekMs)
                                        activeHud = GestureHudType.DOUBLE_TAP_FORWARD
                                        hudText = "$accumulatedSeekSec seconds"
                                        hudDismissToken++
                                    }
                                    return@pointerInteropFilter true
                                }
                            }

                            if (timeSinceLast < 280L && distSinceLast < doubleTapMaxDistPx) {
                                pendingSingleTap = false
                                val seekMs = stepSec * 1000L
                                val action = when {
                                    tapX < width * 0.35f -> latestDoubleTapLeftAction
                                    tapX > width * 0.65f -> latestDoubleTapRightAction
                                    else -> latestDoubleTapCenterAction
                                }
                                when (action) {
                                    GestureAction.SEEK_BACKWARD -> {
                                        accumulatedSeekSec = stepSec
                                        lastDoubleTapSide = if (tapX < width * 0.35f) 1 else 0
                                        lastDoubleTapTime = now
                                        latestOnDoubleTapSeek(-seekMs)
                                        activeHud = GestureHudType.DOUBLE_TAP_REWIND
                                        hudText = "$accumulatedSeekSec seconds"
                                        hudDismissToken++
                                    }
                                    GestureAction.SEEK_FORWARD -> {
                                        accumulatedSeekSec = stepSec
                                        lastDoubleTapSide = if (tapX > width * 0.65f) 2 else 0
                                        lastDoubleTapTime = now
                                        latestOnDoubleTapSeek(seekMs)
                                        activeHud = GestureHudType.DOUBLE_TAP_FORWARD
                                        hudText = "$accumulatedSeekSec seconds"
                                        hudDismissToken++
                                    }
                                    GestureAction.PLAY_PAUSE -> {
                                        lastDoubleTapSide = 0
                                        accumulatedSeekSec = 0
                                        if (tapX in (width * 0.35f)..(width * 0.65f) && latestEnableZoom && latestZoomScale > VideoZoomState.ZOOM_ACTIVE_THRESHOLD) {
                                            latestOnDoubleTapZoomToggle(tapX, tapY)
                                            activeHud = GestureHudType.ZOOM
                                            hudText = "1.0x"
                                            hudSubText = "Fit to Screen"
                                            zoomHudPulseToken++
                                        } else {
                                            latestOnDoubleTapPlayPause()
                                            activeHud = GestureHudType.DOUBLE_TAP_PLAY_PAUSE
                                            hudText = if (latestIsPlaying) "Paused" else "Playing"
                                            hudDismissToken++
                                        }
                                    }
                                    GestureAction.TOGGLE_MUTE -> {
                                        lastDoubleTapSide = 0
                                        accumulatedSeekSec = 0
                                        latestOnToggleMute()
                                    }
                                    GestureAction.TOGGLE_LOCK -> {
                                        lastDoubleTapSide = 0
                                        accumulatedSeekSec = 0
                                        latestOnToggleLock()
                                    }
                                    else -> {
                                        lastDoubleTapSide = 0
                                        accumulatedSeekSec = 0
                                    }
                                }
                                lastTapTime = 0L
                            } else {
                                lastTapTime = now
                                lastTapX = tapX
                                lastTapY = tapY
                                pendingSingleTap = true
                            }
                        }
                        true
                    }

                    else -> false
                }
            }
        )

        // 1. Clean circular 2x Speed Indicator (subtle circle at top-center, auto-hides with player overlay timeout; tap to unlock when locked)
        AnimatedVisibility(
            visible = isTemporarySpeedActive && showCircularSpeedIndicator && (!isLocked || !controlsVisible),
            enter = fadeIn() + scaleIn(initialScale = 0.88f),
            exit = fadeOut() + scaleOut(targetScale = 0.88f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 18.dp)
        ) {
            Surface(
                onClick = {
                    onLockTemporarySpeed(false)
                    onTemporarySpeed(false)
                },
                shape = CircleShape,
                color = if (isTemporarySpeedLocked) {
                    PlayerPalette.accent.copy(alpha = 0.24f)
                } else {
                    PlayerPalette.overlayPill
                },
                border = BorderStroke(
                    1.3.dp,
                    if (isTemporarySpeedLocked) PlayerPalette.accent else PlayerPalette.accent.copy(alpha = 0.68f)
                ),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_temp_speed_circle_indicator")
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = formatCompactSpeedLabel(temporarySpeedValue),
                        color = if (isTemporarySpeedLocked) PlayerPalette.accent else PlayerPalette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isTemporarySpeedLocked) 13.sp else 14.sp,
                        fontFamily = OutfitFontFamily
                    )
                    if (isTemporarySpeedLocked) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "2x Speed Locked",
                            tint = PlayerPalette.accent,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
            }
        }

        // 2. Left Brightness Vertical Meter (Gesture Slide HUD)
        AnimatedVisibility(
            visible = activeHud == GestureHudType.BRIGHTNESS,
            enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .safeDrawingPadding()
                .padding(start = 24.dp)
                .testTag("gesture_brightness_hud")
        ) {
            val brightnessIcon = when {
                isNightMode -> ImageVector.vectorResource(R.drawable.ic_m_bedtime)
                hudProgress < 0.34f -> ImageVector.vectorResource(R.drawable.ic_m_brightness_low)
                hudProgress < 0.72f -> ImageVector.vectorResource(R.drawable.ic_m_brightness_medium)
                else -> ImageVector.vectorResource(R.drawable.ic_m_brightness_high)
            }
            PrismVerticalMeter(
                valueText = hudText,
                subBadge = if (isNightMode) "NIGHT" else null,
                progress = hudProgress,
                maxRange = 1f,
                accentColor = PlayerPalette.warning,
                icon = {
                    Icon(
                        imageVector = brightnessIcon,
                        contentDescription = "Brightness $hudText",
                        tint = PlayerPalette.warning,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }

        // 3. Right Volume / 200% Audio Booster Vertical Meter (Gesture Slide HUD)
        AnimatedVisibility(
            visible = activeHud == GestureHudType.VOLUME,
            enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .safeDrawingPadding()
                .padding(end = if (isAudioOnlyMode) 10.dp else 24.dp)
                .testTag("gesture_volume_hud")
        ) {
            val isBoosted = hudProgress > 1.005f
            val volIcon = when {
                hudProgress <= 0.005f -> ImageVector.vectorResource(R.drawable.ic_m_volume_off)
                hudProgress < 0.35f -> ImageVector.vectorResource(R.drawable.ic_m_volume_mute)
                hudProgress < 0.75f -> ImageVector.vectorResource(R.drawable.ic_m_volume_down)
                else -> ImageVector.vectorResource(R.drawable.ic_m_volume_up)
            }
            val volColor = if (isBoosted) PlayerPalette.warning else PlayerPalette.accent
            PrismVerticalMeter(
                valueText = hudText,
                subBadge = if (isBoosted) "BOOST" else null,
                progress = hudProgress,
                maxRange = 2f,
                showBoostThresholdTick = true,
                accentColor = PlayerPalette.accent,
                boostColor = PlayerPalette.warning,
                icon = {
                    Icon(
                        imageVector = volIcon,
                        contentDescription = "Volume $hudText",
                        tint = volColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }

        // 2b. Interactive On-Overlay Edge Vertical Sliders when player controls are visible
        val showBrightnessRail = showEdgeSliders && showSideBrightnessPill && enableBrightnessGesture && !isAudioOnlyMode && activeHud != GestureHudType.BRIGHTNESS
        if (showBrightnessRail) {
            DisposableEffect(Unit) {
                onDispose { onClearTargetBounds(WalkthroughTargetId.BRIGHTNESS_EDGE_SLIDER) }
            }
        }
        AnimatedVisibility(
            visible = showBrightnessRail,
            enter = fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.96f, animationSpec = tween(240, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(260, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 0.96f, animationSpec = tween(260, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .safeDrawingPadding()
                .padding(start = 8.dp)
        ) {
            val minBrightness = if (isNightMode) 0.05f else 0.01f
            val maxBrightness = if (isNightMode) 0.95f else 1.0f
            val brightPct = (brightnessPercent * 100f).roundToInt().coerceIn(1, 100)
            val brightIcon = when {
                isNightMode -> ImageVector.vectorResource(R.drawable.ic_m_bedtime)
                brightnessPercent < 0.34f -> ImageVector.vectorResource(R.drawable.ic_m_brightness_low)
                brightnessPercent < 0.72f -> ImageVector.vectorResource(R.drawable.ic_m_brightness_medium)
                else -> ImageVector.vectorResource(R.drawable.ic_m_brightness_high)
            }
            EdgeVerticalSliderRail(
                isLeftSide = true,
                value = brightnessPercent,
                minValue = minBrightness,
                maxValue = maxBrightness,
                valueLabel = "$brightPct%",
                subBadge = if (isNightMode) "NIGHT" else null,
                accentColor = PlayerPalette.warning,
                boostColor = PlayerPalette.warning,
                showBoostThresholdTick = false,
                compactHeight = isCompactEdgeSlider,
                contentDescription = "Brightness slider",
                testTagName = "brightness_edge_slider",
                badgeTagName = "brightness_edge_value_badge",
                icon = brightIcon,
                onSurfaceBoundsChanged = { bounds ->
                    onRegisterTargetBounds(WalkthroughTargetId.BRIGHTNESS_EDGE_SLIDER, bounds)
                },
                onDragActiveChange = { dragging -> isBrightnessRailDragging = dragging },
                onValueChange = { nextBrightness ->
                    onAdjustBrightness(nextBrightness)
                    onGestureInteraction()
                }
            )
        }

        val showVolumeRail = showEdgeSliders && showSideVolumePill && enableVolumeGesture && activeHud != GestureHudType.VOLUME
        if (showVolumeRail) {
            DisposableEffect(Unit) {
                onDispose { onClearTargetBounds(WalkthroughTargetId.VOLUME_EDGE_SLIDER) }
            }
        }
        AnimatedVisibility(
            visible = showVolumeRail,
            enter = fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.96f, animationSpec = tween(240, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(260, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 0.96f, animationSpec = tween(260, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .safeDrawingPadding()
                .padding(end = 8.dp)
        ) {
            val isBoosted = volumePercent > 1.005f
            val volPct = (volumePercent * 100f).roundToInt().coerceIn(0, 200)
            val volIcon = when {
                volumePercent <= 0.005f -> ImageVector.vectorResource(R.drawable.ic_m_volume_off)
                volumePercent < 0.35f -> ImageVector.vectorResource(R.drawable.ic_m_volume_mute)
                volumePercent < 0.75f -> ImageVector.vectorResource(R.drawable.ic_m_volume_down)
                else -> ImageVector.vectorResource(R.drawable.ic_m_volume_up)
            }
            EdgeVerticalSliderRail(
                isLeftSide = false,
                value = volumePercent,
                minValue = 0f,
                maxValue = 2f,
                valueLabel = "$volPct%",
                subBadge = if (isBoosted) "BOOST" else null,
                accentColor = PlayerPalette.accent,
                boostColor = PlayerPalette.warning,
                showBoostThresholdTick = true,
                compactHeight = isCompactEdgeSlider,
                contentDescription = "Volume slider",
                testTagName = "volume_edge_slider",
                badgeTagName = "volume_edge_value_badge",
                icon = volIcon,
                onSurfaceBoundsChanged = { bounds ->
                    onRegisterTargetBounds(WalkthroughTargetId.VOLUME_EDGE_SLIDER, bounds)
                },
                onDragActiveChange = { dragging -> isVolumeRailDragging = dragging },
                onValueChange = { nextVol ->
                    onAdjustVolume(nextVol)
                    onGestureInteraction()
                }
            )
        }

        // 4. Left Double-Tap Rewind Indicator
        AnimatedVisibility(
            visible = activeHud == GestureHudType.DOUBLE_TAP_REWIND,
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(210, easing = FastOutSlowInEasing)),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            DoubleTapSeekRipple(isForward = false, text = hudText)
        }

        // 5. Right Double-Tap Forward Indicator
        AnimatedVisibility(
            visible = activeHud == GestureHudType.DOUBLE_TAP_FORWARD,
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(210, easing = FastOutSlowInEasing)),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            DoubleTapSeekRipple(isForward = true, text = hudText)
        }

        // 6. Center Seek / Play-Pause HUD
        AnimatedVisibility(
            visible = activeHud == GestureHudType.SEEK || activeHud == GestureHudType.DOUBLE_TAP_PLAY_PAUSE,
            enter = fadeIn(tween(190, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.95f, animationSpec = tween(190, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(210, easing = FastOutSlowInEasing)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            if (activeHud == GestureHudType.SEEK) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PlayerPalette.overlayPill,
                    border = BorderStroke(1.dp, PlayerPalette.borderStrong)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = hudText,
                            color = PlayerPalette.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = hudSubText,
                            color = PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val seekTrackInactive = PlayerPalette.trackInactive
                        val seekTrackAccent = PlayerPalette.accent
                        Canvas(
                            modifier = Modifier
                                .width(164.dp)
                                .height(4.dp)
                        ) {
                            val r = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            drawRoundRect(
                                color = seekTrackInactive,
                                size = size,
                                cornerRadius = r
                            )
                            drawRoundRect(
                                color = seekTrackAccent,
                                size = Size(size.width * hudProgress.coerceIn(0f, 1f), size.height),
                                cornerRadius = r
                            )
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.size(58.dp),
                    shape = CircleShape,
                    color = PlayerPalette.overlayPill,
                    border = BorderStroke(1.dp, PlayerPalette.borderStrong)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (hudText == "Paused") ImageVector.vectorResource(R.drawable.ic_m_pause) else Icons.Default.PlayArrow,
                            contentDescription = hudText,
                            tint = PlayerPalette.textPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        // 7. Broadcast Channel Swipe HUD (shown during center vertical swipe in IPTV sessions)
        AnimatedVisibility(
            visible = activeHud == GestureHudType.CHANNEL_SWITCH,
            enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(170)) + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.Center)
                .testTag("player_iptv_channel_swipe_hud")
        ) {
            val isThresholdReached = hudProgress >= 1f
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PlayerPalette.surface.copy(alpha = 0.95f),
                border = BorderStroke(
                    1.2.dp,
                    if (isThresholdReached) PlayerPalette.accent else PlayerPalette.borderStrong
                ),
                shadowElevation = 14.dp
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isThresholdReached) {
                                    PlayerPalette.accent.copy(alpha = 0.22f)
                                } else {
                                    PlayerPalette.surfaceElevated
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (channelSwipePendingUp) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = hudText,
                            tint = if (isThresholdReached) PlayerPalette.accent else PlayerPalette.textPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = hudText,
                        color = PlayerPalette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        fontFamily = OutfitFontFamily
                    )
                    if (hudSubText.isNotBlank()) {
                        Text(
                            text = hudSubText,
                            color = if (isThresholdReached) PlayerPalette.accent else PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = JetBrainsMonoFontFamily,
                            textAlign = TextAlign.Center
                        )
                    }
                    val trackInactive = PlayerPalette.trackInactive
                    val trackAccent = PlayerPalette.accent
                    Canvas(
                        modifier = Modifier
                            .width(136.dp)
                            .height(4.dp)
                    ) {
                        val r = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        drawRoundRect(color = trackInactive, size = size, cornerRadius = r)
                        drawRoundRect(
                            color = trackAccent,
                            size = Size(size.width * hudProgress.coerceIn(0f, 1f), size.height),
                            cornerRadius = r
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = activeHud == GestureHudType.ZOOM,
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.Center)
                .testTag("player_zoom_hud")
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PlayerPalette.overlayPill,
                border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.6f)),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_zoom_in),
                        contentDescription = "Zoom Level",
                        tint = PlayerPalette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = hudText.ifBlank { VideoZoomMath.formatZoomLabel(zoomScale) },
                            color = PlayerPalette.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                        if (hudSubText.isNotBlank()) {
                            Text(
                                text = hudSubText,
                                color = PlayerPalette.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = OutfitFontFamily
                            )
                        }
                    }
                }
            }
        }

        // 8. Floating Reset Zoom Pill (visible when zoomed in so users can return to Fit-to-Screen with one tap)
        AnimatedVisibility(
            visible = enableZoomGesture && zoomScale > VideoZoomState.ZOOM_ACTIVE_THRESHOLD && !isLocked,
            enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.9f),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(bottom = if (controlsVisible) (if (isCompactEdgeSlider) 84.dp else 118.dp) else 24.dp)
        ) {
            Surface(
                onClick = {
                    activeHud = GestureHudType.ZOOM
                    hudText = "1.0x"
                    hudSubText = "Fit to Screen"
                    zoomHudPulseToken++
                    latestOnResetZoom()
                },
                shape = CircleShape,
                color = PlayerPalette.overlayPill,
                border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.65f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("player_zoom_reset_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_center_focus_strong),
                        contentDescription = "Reset video zoom",
                        tint = PlayerPalette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Reset Zoom • ${VideoZoomMath.formatZoomLabel(zoomScale)}",
                        color = PlayerPalette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OutfitFontFamily
                    )
                }
            }
        }
    }
}

@Composable
private fun PrismVerticalMeter(
    valueText: String,
    progress: Float,
    accentColor: Color,
    maxRange: Float = 1f,
    showBoostThresholdTick: Boolean = false,
    subBadge: String? = null,
    boostColor: Color = PlayerPalette.warning,
    icon: @Composable () -> Unit
) {
    val isBoosted = maxRange > 1f && progress > 1.005f
    val activeColor by animateColorAsState(
        targetValue = if (isBoosted || subBadge == "NIGHT") boostColor else accentColor,
        animationSpec = tween(140),
        label = "verticalMeterColor"
    )
    val animatedFillRatio by animateFloatAsState(
        targetValue = (progress / maxRange.coerceAtLeast(0.01f)).coerceIn(0f, 1f),
        animationSpec = tween(45),
        label = "verticalMeterFill"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = PlayerPalette.overlayPill,
        border = BorderStroke(1.dp, activeColor.copy(alpha = 0.45f)),
        shadowElevation = 8.dp
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier
                .width(54.dp)
                .padding(horizontal = 10.dp, vertical = 14.dp)
        ) {
            icon()

            val meterTrackInactive = PlayerPalette.trackInactive
            val thumbRingColor = Color.White
            Canvas(
                modifier = Modifier
                    .width(12.dp)
                    .height(126.dp)
            ) {
                val trackWidth = 6.dp.toPx()
                val trackLeft = (size.width - trackWidth) * 0.5f
                val corner = CornerRadius(trackWidth * 0.5f, trackWidth * 0.5f)
                drawRoundRect(
                    color = meterTrackInactive,
                    topLeft = Offset(trackLeft, 0f),
                    size = Size(trackWidth, size.height),
                    cornerRadius = corner
                )

                if (showBoostThresholdTick && maxRange > 1f) {
                    val midY = size.height * 0.5f
                    drawLine(
                        color = thumbRingColor.copy(alpha = 0.5f),
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }

                if (maxRange > 1f) {
                    val baseRatio = (progress.coerceIn(0f, 1f)) / maxRange
                    val baseFillHeight = size.height * baseRatio
                    if (baseFillHeight > 0f) {
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset(trackLeft, size.height - baseFillHeight),
                            size = Size(trackWidth, baseFillHeight),
                            cornerRadius = corner
                        )
                    }
                    val boostRatio = ((progress - 1f).coerceIn(0f, 1f)) / maxRange
                    if (boostRatio > 0f) {
                        val totalFillHeight = size.height * ((1f / maxRange) + boostRatio)
                        val boostFillHeight = size.height * boostRatio
                        drawRoundRect(
                            color = boostColor,
                            topLeft = Offset(trackLeft, size.height - totalFillHeight),
                            size = Size(trackWidth, boostFillHeight),
                            cornerRadius = corner
                        )
                    }
                } else {
                    val fillHeight = size.height * animatedFillRatio
                    if (fillHeight > 0f) {
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset(trackLeft, size.height - fillHeight),
                            size = Size(trackWidth, fillHeight),
                            cornerRadius = corner
                        )
                    }
                }

                // Glowing thumb knob aligned cleanly within track bounds
                val thumbRadius = 5.5.dp.toPx()
                val rawThumbY = size.height * (1f - animatedFillRatio)
                val thumbY = rawThumbY.coerceIn(thumbRadius, size.height - thumbRadius)
                val center = Offset(size.width * 0.5f, thumbY)
                drawCircle(
                    color = activeColor.copy(alpha = 0.34f),
                    radius = thumbRadius + 3.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = thumbRingColor,
                    radius = thumbRadius,
                    center = center
                )
                drawCircle(
                    color = activeColor,
                    radius = thumbRadius * 0.45f,
                    center = center
                )
            }

            Text(
                text = valueText,
                color = if (isBoosted || subBadge == "NIGHT") boostColor else PlayerPalette.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
                maxLines = 1
            )
            if (subBadge != null) {
                Text(
                    text = subBadge,
                    color = boostColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun EdgeVerticalSliderRail(
    isLeftSide: Boolean,
    value: Float,
    minValue: Float,
    maxValue: Float,
    valueLabel: String,
    subBadge: String?,
    accentColor: Color,
    boostColor: Color,
    showBoostThresholdTick: Boolean,
    compactHeight: Boolean,
    contentDescription: String,
    testTagName: String,
    badgeTagName: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onSurfaceBoundsChanged: (Rect) -> Unit = {},
    onDragActiveChange: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var isRailPressed by remember { mutableStateOf(false) }
    var boxTopInWindow by remember { mutableFloatStateOf(0f) }
    var trackTopInWindow by remember { mutableFloatStateOf(0f) }
    var trackHeightPx by remember { mutableFloatStateOf(1f) }
    val latestValue by rememberUpdatedState(value)
    val latestMin by rememberUpdatedState(minValue)
    val latestMax by rememberUpdatedState(maxValue)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnDragActiveChange by rememberUpdatedState(onDragActiveChange)

    val isBoosted = maxValue > 1f && value > 1.005f
    val activeColor by animateColorAsState(
        targetValue = if (isBoosted || subBadge == "NIGHT") boostColor else accentColor,
        animationSpec = tween(140),
        label = "edgeSliderActiveColor"
    )
    val pillWidth by animateDpAsState(
        targetValue = if (isRailPressed) 40.dp else 30.dp,
        animationSpec = tween(140),
        label = "edgeSliderWidth"
    )
    val trackHeight = if (compactHeight) 82.dp else 102.dp
    val normProgress = ((value - minValue) / (maxValue - minValue).coerceAtLeast(0.01f)).coerceIn(0f, 1f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!isLeftSide) {
            AnimatedVisibility(
                visible = isRailPressed,
                enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.9f),
                exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.9f)
            ) {
                EdgeSliderFloatingReadout(
                    valueLabel = valueLabel,
                    subBadge = subBadge,
                    tint = activeColor,
                    modifier = Modifier.testTag(badgeTagName)
                )
            }
        }

        DisposableEffect(Unit) {
            onDispose {
                isRailPressed = false
                latestOnDragActiveChange(false)
            }
        }

        // 48.dp minimum accessible touch target width for comfortable edge scrubbing
        Box(
            modifier = Modifier
                .width(48.dp)
                .semantics { this.contentDescription = contentDescription }
                .testTag(testTagName)
                .onGloballyPositioned { coords ->
                    boxTopInWindow = coords.positionInWindow().y
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        isRailPressed = true
                        latestOnDragActiveChange(true)
                        try {
                            val trackOffsetInBox = (trackTopInWindow - boxTopInWindow).coerceAtLeast(0f)
                            var currentTrackValue = resolveEdgeSliderValueFromY(
                                localY = down.position.y - trackOffsetInBox,
                                trackHeightPx = trackHeightPx,
                                minValue = latestMin,
                                maxValue = latestMax
                            )
                            latestOnValueChange(currentTrackValue)

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) {
                                    change?.consume()
                                    break
                                }
                                change.consume()
                                val nextVal = resolveEdgeSliderValueFromY(
                                    localY = change.position.y - trackOffsetInBox,
                                    trackHeightPx = trackHeightPx,
                                    minValue = latestMin,
                                    maxValue = latestMax
                                )
                                if (latestMax > 1f) {
                                    val crossedBoost =
                                        (currentTrackValue < 1.0f && nextVal >= 1.0f) ||
                                            (currentTrackValue > 1.0f && nextVal <= 1.0f)
                                    val hitBound =
                                        (currentTrackValue > latestMin && nextVal <= latestMin) ||
                                            (currentTrackValue < latestMax && nextVal >= latestMax)
                                    if (crossedBoost || hitBound) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                } else {
                                    val hitBound =
                                        (currentTrackValue > latestMin && nextVal <= latestMin) ||
                                            (currentTrackValue < latestMax && nextVal >= latestMax)
                                    if (hitBound) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                                currentTrackValue = nextVal
                                latestOnValueChange(nextVal)
                            }
                        } finally {
                            isRailPressed = false
                            latestOnDragActiveChange(false)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .width(pillWidth)
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInWindow()
                        if (b.width > 1f && b.height > 1f) {
                            onSurfaceBoundsChanged(b)
                        }
                    },
                shape = RoundedCornerShape(22.dp),
                color = if (isRailPressed) {
                    PlayerPalette.overlayPill
                } else {
                    PlayerPalette.overlayPill.copy(alpha = 0.72f)
                },
                border = BorderStroke(
                    width = if (isRailPressed) 1.3.dp else 1.dp,
                    color = if (isRailPressed) activeColor.copy(alpha = 0.72f) else PlayerPalette.border
                ),
                shadowElevation = if (isRailPressed) 8.dp else 3.dp
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = activeColor,
                        modifier = Modifier.size(16.dp)
                    )

                    val trackInactive = PlayerPalette.trackInactive
                    val thumbWhite = Color.White
                    Canvas(
                        modifier = Modifier
                            .width(12.dp)
                            .height(trackHeight)
                            .onGloballyPositioned { coords ->
                                trackTopInWindow = coords.positionInWindow().y
                                trackHeightPx = coords.size.height.toFloat().coerceAtLeast(1f)
                            }
                    ) {
                        val barW = 5.dp.toPx()
                        val barLeft = (size.width - barW) * 0.5f
                        val r = CornerRadius(barW * 0.5f, barW * 0.5f)
                        drawRoundRect(
                            color = trackInactive,
                            topLeft = Offset(barLeft, 0f),
                            size = Size(barW, size.height),
                            cornerRadius = r
                        )

                        if (showBoostThresholdTick && maxValue > 1f) {
                            val midY = size.height * 0.5f
                            drawLine(
                                color = thumbWhite.copy(alpha = 0.55f),
                                start = Offset(1.dp.toPx(), midY),
                                end = Offset(size.width - 1.dp.toPx(), midY),
                                strokeWidth = 1.4.dp.toPx()
                            )
                        }

                        if (maxValue > 1f) {
                            val baseFrac = value.coerceIn(0f, 1f) / maxValue
                            val baseH = size.height * baseFrac
                            if (baseH > 0f) {
                                drawRoundRect(
                                    color = accentColor,
                                    topLeft = Offset(barLeft, size.height - baseH),
                                    size = Size(barW, baseH),
                                    cornerRadius = r
                                )
                            }
                            val boostFrac = (value - 1f).coerceIn(0f, 1f) / maxValue
                            if (boostFrac > 0f) {
                                val totalH = size.height * ((1f / maxValue) + boostFrac)
                                val boostH = size.height * boostFrac
                                drawRoundRect(
                                    color = boostColor,
                                    topLeft = Offset(barLeft, size.height - totalH),
                                    size = Size(barW, boostH),
                                    cornerRadius = r
                                )
                            }
                        } else {
                            val fillH = size.height * normProgress
                            if (fillH > 0f) {
                                drawRoundRect(
                                    color = activeColor,
                                    topLeft = Offset(barLeft, size.height - fillH),
                                    size = Size(barW, fillH),
                                    cornerRadius = r
                                )
                            }
                        }

                        val thumbR = if (isRailPressed) 5.5.dp.toPx() else 4.5.dp.toPx()
                        val thumbY = (size.height * (1f - normProgress)).coerceIn(thumbR, size.height - thumbR)
                        val thumbCenter = Offset(size.width * 0.5f, thumbY)
                        if (isRailPressed) {
                            drawCircle(
                                color = activeColor.copy(alpha = 0.35f),
                                radius = thumbR + 2.5.dp.toPx(),
                                center = thumbCenter
                            )
                        }
                        drawCircle(
                            color = thumbWhite,
                            radius = thumbR,
                            center = thumbCenter
                        )
                    }

                    Text(
                        text = valueLabel,
                        color = if (isBoosted || subBadge == "NIGHT") boostColor else PlayerPalette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1
                    )
                }
            }
        }

        if (isLeftSide) {
            AnimatedVisibility(
                visible = isRailPressed,
                enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.9f),
                exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.9f)
            ) {
                EdgeSliderFloatingReadout(
                    valueLabel = valueLabel,
                    subBadge = subBadge,
                    tint = activeColor,
                    modifier = Modifier.testTag(badgeTagName)
                )
            }
        }
    }
}

@Composable
private fun EdgeSliderFloatingReadout(
    valueLabel: String,
    subBadge: String?,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = PlayerPalette.overlayPill,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.55f)),
        shadowElevation = 6.dp
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = valueLabel,
                color = tint,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
                maxLines = 1
            )
            if (subBadge != null) {
                Text(
                    text = subBadge,
                    color = tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun DoubleTapSeekRipple(
    isForward: Boolean,
    text: String,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "seekChevronWave")
    val waveStep by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "chevronWaveStep"
    )

    val arcShape = if (isForward) {
        RoundedCornerShape(topStartPercent = 100, bottomStartPercent = 100)
    } else {
        RoundedCornerShape(topEndPercent = 100, bottomEndPercent = 100)
    }

    val rippleBackdrop = PlayerPalette.background.copy(alpha = 0.28f)
    val gradientBrush = if (isForward) {
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, rippleBackdrop)
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(rippleBackdrop, Color.Transparent)
        )
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(0.38f)
            .clip(arcShape)
            .background(gradientBrush),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((-8).dp)
            ) {
                val icon = if (isForward) ImageVector.vectorResource(R.drawable.ic_m_navigate_next) else ImageVector.vectorResource(R.drawable.ic_m_navigate_before)
                for (i in 0..2) {
                    val chevronIndex = if (isForward) i else (2 - i)
                    val diff = (waveStep - chevronIndex + 3f) % 3f
                    val alpha = if (diff < 1.15f) 1f else 0.3f
                    val scale = if (diff < 1.15f) 1.2f else 0.95f
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = PlayerPalette.accent.copy(alpha = alpha),
                        modifier = Modifier
                            .size(28.dp)
                            .scale(scale)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = text,
                color = PlayerPalette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                fontFamily = OutfitFontFamily,
                textAlign = TextAlign.Center
            )
        }
    }
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSeconds = ms / 1000
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
