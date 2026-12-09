package com.example.player

import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

enum class GestureHudType {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK,
    DOUBLE_TAP_REWIND,
    DOUBLE_TAP_FORWARD,
    DOUBLE_TAP_PLAY_PAUSE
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
    controlsVisible: Boolean = false,
    controlsTimeoutSec: Int = 4,
    onToggleControls: () -> Unit,
    onDoubleTapSeek: (Long) -> Unit,
    onDoubleTapPlayPause: () -> Unit,
    onTemporarySpeed: (Boolean) -> Unit,
    onLockTemporarySpeed: (Boolean) -> Unit = {},
    onAdjustBrightness: (Float) -> Unit,
    onAdjustVolume: (Float) -> Unit,
    onSeekConfirm: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()

    var activeHud by remember { mutableStateOf(GestureHudType.NONE) }
    var hudText by remember { mutableStateOf("") }
    var hudSubText by remember { mutableStateOf("") }
    var hudProgress by remember { mutableFloatStateOf(0f) }

    var startX by remember { mutableFloatStateOf(0f) }
    var startY by remember { mutableFloatStateOf(0f) }
    var currentTouchY by remember { mutableFloatStateOf(0f) }
    var holdOriginY by remember { mutableFloatStateOf(0f) }
    var touchDownTimeMs by remember { mutableLongStateOf(0L) }
    var isDragging by remember { mutableStateOf(false) }
    var dragDirection by remember { mutableIntStateOf(0) }
    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var initialPositionOnDrag by remember { mutableLongStateOf(0L) }
    var initialBrightnessOnDrag by remember { mutableFloatStateOf(brightnessPercent) }
    var initialVolumeOnDrag by remember { mutableFloatStateOf(volumePercent) }

    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }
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

    LaunchedEffect(activeHud, hudText) {
        if (activeHud != GestureHudType.NONE && activeHud != GestureHudType.SEEK) {
            delay(800L)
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
    val latestOnToggleControls by rememberUpdatedState(onToggleControls)
    val latestOnDoubleTapSeek by rememberUpdatedState(onDoubleTapSeek)
    val latestOnDoubleTapPlayPause by rememberUpdatedState(onDoubleTapPlayPause)
    val latestOnTemporarySpeed by rememberUpdatedState(onTemporarySpeed)
    val latestOnLockTemporarySpeed by rememberUpdatedState(onLockTemporarySpeed)
    val latestOnAdjustBrightness by rememberUpdatedState(onAdjustBrightness)
    val latestOnAdjustVolume by rememberUpdatedState(onAdjustVolume)
    val latestOnSeekConfirm by rememberUpdatedState(onSeekConfirm)

    var layoutWidth by remember { mutableFloatStateOf(1000f) }
    var layoutHeight by remember { mutableFloatStateOf(1000f) }

    val upwardReleaseSlopPx = 22f
    val downwardEngageSlopPx = 20f
    val downwardLockSlopPx = 18f
    var hasBriefStationaryHold by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("gesture_overlay")
            .onSizeChanged { size ->
                layoutWidth = size.width.toFloat().coerceAtLeast(1f)
                layoutHeight = size.height.toFloat().coerceAtLeast(1f)
            }
            .pointerInteropFilter { motionEvent ->
                if (latestIsLocked) {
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
                                    // If user already moved downward before the 200ms timer elapsed, lock 2x immediately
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

                            // If 2x speed was already locked and user swipes upward, unlock and restore previous speed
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
                                    // Downward swipe during hold locks 2x speed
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
                                    // Upward swipe during hold unlocks and releases 2x speed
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

                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            longPressJob?.cancel()
                            if (speedHoldSessionActive || longPressTriggered) {
                                if (speedLockedInThisGesture && !speedReleasedByUpwardGesture) {
                                    // Keep 2x speed LOCKED after finger is lifted!
                                    latestOnLockTemporarySpeed(true)
                                    speedActivityToken++
                                } else {
                                    // Not locked (or released by upward swipe) -> restore previous speed
                                    latestOnLockTemporarySpeed(false)
                                    latestOnTemporarySpeed(false)
                                }
                                longPressTriggered = false
                                speedHoldSessionActive = false
                                speedLockedInThisGesture = false
                                speedReleasedByUpwardGesture = false
                            } else if (motionEvent.actionMasked == MotionEvent.ACTION_UP) {
                                val dx = abs(motionEvent.x - startX)
                                val dy = abs(motionEvent.y - startY)
                                if (dx < 28f && dy < 28f) {
                                    if (latestIsTemporarySpeedActive) {
                                        speedActivityToken++
                                    }
                                    latestOnToggleControls()
                                }
                            }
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
                        currentTouchY = motionEvent.y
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
                        initialBrightnessOnDrag = latestBrightnessPercent
                        initialVolumeOnDrag = latestVolumePercent

                        val inCenterZoneAtDown = motionEvent.x in (width * 0.32f)..(width * 0.68f)
                        longPressJob?.cancel()
                        if (inCenterZoneAtDown) {
                            longPressJob = coroutineScope.launch {
                                delay(200L)
                                if (!isDragging && !speedHoldSessionActive && !speedReleasedByUpwardGesture) {
                                    longPressTriggered = true
                                    speedHoldSessionActive = true
                                    holdOriginY = currentTouchY
                                    maxDownYDuringHold = currentTouchY
                                    minUpYDuringHold = currentTouchY
                                    pendingSingleTap = false
                                    activeHud = GestureHudType.NONE
                                    speedActivityToken++
                                    latestOnTemporarySpeed(true)
                                    // If the user already slid downward while holding, lock 2x speed immediately
                                    if (currentTouchY - startY >= downwardLockSlopPx) {
                                        speedLockedInThisGesture = true
                                        latestOnLockTemporarySpeed(true)
                                    }
                                }
                            }
                        }
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        currentTouchY = motionEvent.y
                        val dx = motionEvent.x - startX
                        val dy = motionEvent.y - startY
                        val heldDurationMs = System.currentTimeMillis() - touchDownTimeMs
                        val inCenterZone = startX in (width * 0.32f)..(width * 0.68f)
                        val isLeftBrightnessZone = startX <= width * 0.40f
                        val isRightVolumeZone = startX >= width * 0.60f

                        if (!isDragging && !speedHoldSessionActive && abs(dx) < 24f && abs(dy) < 24f && heldDurationMs >= 45L) {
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

                        // Tap & hold with a downward gesture engages AND locks 2x playback speed reliably
                        if (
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
                            val touchSlop = 24f
                            if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.25f) {
                                if (latestEnableSeek) {
                                    isDragging = true
                                    dragDirection = 1
                                    pendingSingleTap = false
                                    longPressJob?.cancel()
                                }
                            } else if (abs(dy) > touchSlop && abs(dy) > abs(dx) * 1.15f) {
                                if (isLeftBrightnessZone && latestEnableBrightness) {
                                    isDragging = true
                                    pendingSingleTap = false
                                    longPressJob?.cancel()
                                    dragDirection = 2
                                } else if (isRightVolumeZone && latestEnableVolume) {
                                    isDragging = true
                                    pendingSingleTap = false
                                    longPressJob?.cancel()
                                    dragDirection = 3
                                }
                            }
                        }

                        if (isDragging) {
                            when (dragDirection) {
                                1 -> {
                                    val delta = ((dx / width) * 90_000f).toLong()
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
                                    val deltaRatio = -dy / (height * 0.6f)
                                    val newBrightness = (initialBrightnessOnDrag + deltaRatio).coerceIn(0.01f, 1f)
                                    latestOnAdjustBrightness(newBrightness)
                                    activeHud = GestureHudType.BRIGHTNESS
                                    val pct = (newBrightness * 100).toInt()
                                    hudText = "$pct%"
                                    hudProgress = newBrightness
                                }

                                3 -> {
                                    val deltaRatio = -dy / (height * 0.5f)
                                    val newVol = (initialVolumeOnDrag + deltaRatio).coerceIn(0f, 2f)
                                    latestOnAdjustVolume(newVol)
                                    activeHud = GestureHudType.VOLUME
                                    val pct = (newVol * 100f).roundToInt().coerceIn(0, 200)
                                    hudText = "$pct%"
                                    hudSubText = if (pct > 100) "BOOST" else ""
                                    hudProgress = newVol
                                }
                            }
                        }
                        true
                    }

                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        longPressJob?.cancel()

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
                            if (dragDirection == 1) {
                                val dur = latestDurationMs
                                val target = if (dur > 0L) {
                                    (initialPositionOnDrag + seekDeltaMs).coerceIn(0L, dur)
                                } else {
                                    (initialPositionOnDrag + seekDeltaMs).coerceAtLeast(0L)
                                }
                                latestOnSeekConfirm(target)
                            }
                            isDragging = false
                            dragDirection = 0
                            activeHud = GestureHudType.NONE
                        } else if (motionEvent.actionMasked == MotionEvent.ACTION_UP) {
                            val now = System.currentTimeMillis()
                            val tapX = motionEvent.x
                            val timeSinceLast = now - lastTapTime
                            val distSinceLast = abs(tapX - lastTapX)
                            val timeSinceDoubleTap = now - lastDoubleTapTime
                            val stepSec = latestSeekStepSec

                            if (timeSinceDoubleTap < 750L && lastDoubleTapSide != 0) {
                                val isLeft = tapX < width * 0.38f && lastDoubleTapSide == 1
                                val isRight = tapX > width * 0.62f && lastDoubleTapSide == 2
                                if (isLeft || isRight) {
                                    pendingSingleTap = false
                                    val seekMs = stepSec * 1000L
                                    accumulatedSeekSec += stepSec
                                    lastDoubleTapTime = now
                                    if (isLeft) {
                                        latestOnDoubleTapSeek(-seekMs)
                                        activeHud = GestureHudType.DOUBLE_TAP_REWIND
                                        hudText = "$accumulatedSeekSec seconds"
                                    } else {
                                        latestOnDoubleTapSeek(seekMs)
                                        activeHud = GestureHudType.DOUBLE_TAP_FORWARD
                                        hudText = "$accumulatedSeekSec seconds"
                                    }
                                    return@pointerInteropFilter true
                                }
                            }

                            if (timeSinceLast < 280L && distSinceLast < 140f) {
                                pendingSingleTap = false
                                val seekMs = stepSec * 1000L

                                if (tapX < width * 0.38f) {
                                    accumulatedSeekSec = stepSec
                                    lastDoubleTapSide = 1
                                    lastDoubleTapTime = now
                                    latestOnDoubleTapSeek(-seekMs)
                                    activeHud = GestureHudType.DOUBLE_TAP_REWIND
                                    hudText = "$accumulatedSeekSec seconds"
                                } else if (tapX > width * 0.62f) {
                                    accumulatedSeekSec = stepSec
                                    lastDoubleTapSide = 2
                                    lastDoubleTapTime = now
                                    latestOnDoubleTapSeek(seekMs)
                                    activeHud = GestureHudType.DOUBLE_TAP_FORWARD
                                    hudText = "$accumulatedSeekSec seconds"
                                } else {
                                    lastDoubleTapSide = 0
                                    accumulatedSeekSec = 0
                                    latestOnDoubleTapPlayPause()
                                    activeHud = GestureHudType.DOUBLE_TAP_PLAY_PAUSE
                                    hudText = if (latestIsPlaying) "Paused" else "Playing"
                                }
                                lastTapTime = 0L
                            } else {
                                lastTapTime = now
                                lastTapX = tapX
                                pendingSingleTap = true
                            }
                        }
                        true
                    }

                    else -> false
                }
            }
    ) {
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

        // 2. Left Brightness Vertical Meter
        AnimatedVisibility(
            visible = activeHud == GestureHudType.BRIGHTNESS,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut() + scaleOut(targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .safeDrawingPadding()
                .padding(start = 24.dp)
        ) {
            PrismVerticalMeter(
                valueText = hudText,
                progress = hudProgress,
                accentColor = PlayerPalette.warning,
                icon = {
                    Icon(
                        imageVector = Icons.Default.BrightnessMedium,
                        contentDescription = "Brightness",
                        tint = PlayerPalette.warning,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }

        // 3. Right Volume / 200% Audio Booster Vertical Meter
        AnimatedVisibility(
            visible = activeHud == GestureHudType.VOLUME,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut() + scaleOut(targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .safeDrawingPadding()
                .padding(end = 24.dp)
        ) {
            val isBoosted = hudProgress > 1.005f
            val volIcon = when {
                hudProgress <= 0.01f -> Icons.AutoMirrored.Filled.VolumeMute
                hudProgress < 0.5f -> Icons.AutoMirrored.Filled.VolumeDown
                else -> Icons.AutoMirrored.Filled.VolumeUp
            }
            val volColor = if (isBoosted) PlayerPalette.warning else PlayerPalette.accent
            PrismVerticalMeter(
                valueText = hudText,
                subBadge = if (isBoosted) "BOOST" else null,
                progress = hudProgress,
                accentColor = PlayerPalette.accent,
                boostColor = PlayerPalette.warning,
                icon = {
                    Icon(
                        imageVector = volIcon,
                        contentDescription = "Volume",
                        tint = volColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }

        // 4. Left Double-Tap Rewind Indicator
        AnimatedVisibility(
            visible = activeHud == GestureHudType.DOUBLE_TAP_REWIND,
            enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.94f),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            DoubleTapSeekRipple(isForward = false, text = hudText)
        }

        // 5. Right Double-Tap Forward Indicator
        AnimatedVisibility(
            visible = activeHud == GestureHudType.DOUBLE_TAP_FORWARD,
            enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.94f),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            DoubleTapSeekRipple(isForward = true, text = hudText)
        }

        // 6. Center Seek / Play-Pause HUD
        AnimatedVisibility(
            visible = activeHud == GestureHudType.SEEK || activeHud == GestureHudType.DOUBLE_TAP_PLAY_PAUSE,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut(),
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
                            fontSize = 22.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = hudSubText,
                            color = PlayerPalette.textSecondary,
                            fontSize = 11.sp,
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
                            imageVector = if (hudText == "Paused") Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = hudText,
                            tint = PlayerPalette.textPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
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
    subBadge: String? = null,
    boostColor: Color = PlayerPalette.warning,
    icon: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PlayerPalette.overlayPill,
        border = BorderStroke(1.dp, PlayerPalette.border)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            icon()
            val meterTrackInactive = PlayerPalette.trackInactive
            Canvas(
                modifier = Modifier
                    .width(5.dp)
                    .height(108.dp)
            ) {
                val r = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                drawRoundRect(
                    color = meterTrackInactive,
                    size = size,
                    cornerRadius = r
                )
                val baseFillHeight = size.height * progress.coerceIn(0f, 1f)
                if (baseFillHeight > 0f) {
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(0f, size.height - baseFillHeight),
                        size = Size(size.width, baseFillHeight),
                        cornerRadius = r
                    )
                }
                val boostRatio = (progress - 1f).coerceIn(0f, 1f)
                if (boostRatio > 0f) {
                    val boostFillHeight = size.height * boostRatio
                    drawRoundRect(
                        color = boostColor,
                        topLeft = Offset(0f, size.height - boostFillHeight),
                        size = Size(size.width, boostFillHeight),
                        cornerRadius = r
                    )
                }
            }
            Text(
                text = valueText,
                color = if (progress > 1.005f) boostColor else PlayerPalette.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily
            )
            if (subBadge != null) {
                Text(
                    text = subBadge,
                    color = boostColor,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily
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
                val icon = if (isForward) Icons.AutoMirrored.Filled.NavigateNext else Icons.AutoMirrored.Filled.NavigateBefore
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
                fontSize = 13.sp,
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
