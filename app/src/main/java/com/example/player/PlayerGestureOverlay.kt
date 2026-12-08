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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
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
import com.example.ui.components.GlassSurface
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiquidAccent
import com.example.ui.theme.LiquidAccentBright
import com.example.ui.theme.LiquidAmber
import com.example.ui.theme.LiquidTextPrimary
import com.example.ui.theme.LiquidTextSecondary
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PrismMint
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

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PlayerGestureOverlay(
    isLocked: Boolean,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    isTemporarySpeedActive: Boolean,
    temporarySpeedValue: Float,
    volumePercent: Float,
    brightnessPercent: Float,
    seekStepSec: Int,
    enableBrightnessGesture: Boolean,
    enableVolumeGesture: Boolean,
    enableSeekGesture: Boolean,
    onToggleControls: () -> Unit,
    onDoubleTapSeek: (Long) -> Unit,
    onDoubleTapPlayPause: () -> Unit,
    onTemporarySpeed: (Boolean) -> Unit,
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
    var isDragging by remember { mutableStateOf(false) }
    var dragDirection by remember { mutableIntStateOf(0) } // 0: None, 1: Horizontal seek, 2: Left vertical, 3: Right vertical
    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var initialPositionOnDrag by remember { mutableLongStateOf(0L) }
    var initialBrightnessOnDrag by remember { mutableFloatStateOf(brightnessPercent) }
    var initialVolumeOnDrag by remember { mutableFloatStateOf(volumePercent) }

    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }
    var pendingSingleTap by remember { mutableStateOf(false) }
    var longPressJob by remember { mutableStateOf<Job?>(null) }
    var longPressTriggered by remember { mutableStateOf(false) }
    var accumulatedSeekSec by remember { mutableIntStateOf(0) }
    var lastDoubleTapTime by remember { mutableLongStateOf(0L) }
    var lastDoubleTapSide by remember { mutableIntStateOf(0) } // 1: left, 2: right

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
                onToggleControls()
            }
        }
    }

    val latestIsLocked by rememberUpdatedState(isLocked)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestCurrentPositionMs by rememberUpdatedState(currentPositionMs)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestIsTemporarySpeedActive by rememberUpdatedState(isTemporarySpeedActive)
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
    val latestOnAdjustBrightness by rememberUpdatedState(onAdjustBrightness)
    val latestOnAdjustVolume by rememberUpdatedState(onAdjustVolume)
    val latestOnSeekConfirm by rememberUpdatedState(onSeekConfirm)

    var layoutWidth by remember { mutableFloatStateOf(1000f) }
    var layoutHeight by remember { mutableFloatStateOf(1000f) }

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
                    if (motionEvent.actionMasked == MotionEvent.ACTION_DOWN) {
                        latestOnToggleControls()
                    }
                    return@pointerInteropFilter true
                }

                val width = layoutWidth
                val height = layoutHeight

                when (motionEvent.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = motionEvent.x
                        startY = motionEvent.y
                        isDragging = false
                        dragDirection = 0
                        seekDeltaMs = 0L
                        longPressTriggered = false
                        initialPositionOnDrag = latestCurrentPositionMs
                        initialBrightnessOnDrag = latestBrightnessPercent
                        initialVolumeOnDrag = latestVolumePercent

                        longPressJob?.cancel()
                        longPressJob = coroutineScope.launch {
                            delay(360L)
                            if (!isDragging) {
                                longPressTriggered = true
                                pendingSingleTap = false
                                latestOnTemporarySpeed(true)
                            }
                        }
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = motionEvent.x - startX
                        val dy = motionEvent.y - startY

                        if (!longPressTriggered && !isDragging) {
                            val touchSlop = 28f
                            if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.25f) {
                                if (latestEnableSeek) {
                                    isDragging = true
                                    dragDirection = 1
                                    pendingSingleTap = false
                                    longPressJob?.cancel()
                                }
                            } else if (abs(dy) > touchSlop && abs(dy) > abs(dx) * 1.25f) {
                                val isLeftSide = startX < width / 2f
                                if ((isLeftSide && latestEnableBrightness) || (!isLeftSide && latestEnableVolume)) {
                                    isDragging = true
                                    pendingSingleTap = false
                                    longPressJob?.cancel()
                                    dragDirection = if (isLeftSide) 2 else 3
                                }
                            }
                        }

                        if (isDragging) {
                            when (dragDirection) {
                                1 -> { // Horizontal seek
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

                                2 -> { // Vertical left: Brightness
                                    val deltaRatio = -dy / (height * 0.6f)
                                    val newBrightness = (initialBrightnessOnDrag + deltaRatio).coerceIn(0.01f, 1f)
                                    latestOnAdjustBrightness(newBrightness)
                                    activeHud = GestureHudType.BRIGHTNESS
                                    val pct = (newBrightness * 100).toInt()
                                    hudText = "$pct%"
                                    hudProgress = newBrightness
                                }

                                3 -> { // Vertical right: Volume (0..100%) + Audio Boost (101..200%)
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

                        if (longPressTriggered || latestIsTemporarySpeedActive) {
                            latestOnTemporarySpeed(false)
                            longPressTriggered = false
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

                            // Rapid consecutive tap while seek HUD is already active on same side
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
        // 1. TOP PRISM GLASS PILL FOR HOLD-TO-2X SPEED
        AnimatedVisibility(
            visible = isTemporarySpeedActive,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 18.dp)
        ) {
            GlassSurface(
                shape = CircleShape,
                fillColor = GlassFillDark,
                accentHighlight = true
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(LiquidAccent, PrismMint)))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${temporarySpeedValue}x Speed",
                        color = LiquidTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        fontFamily = OutfitFontFamily
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = null,
                        tint = LiquidAccentBright,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // 2. LEFT-EDGE VERTICAL GLASS BRIGHTNESS PILL
        AnimatedVisibility(
            visible = activeHud == GestureHudType.BRIGHTNESS,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut() + scaleOut(targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .safeDrawingPadding()
                .padding(start = 24.dp)
        ) {
            GlassVerticalMeter(
                valueText = hudText,
                progress = hudProgress,
                accentColor = LiquidAmber,
                icon = {
                    Icon(
                        imageVector = Icons.Default.BrightnessMedium,
                        contentDescription = "Brightness",
                        tint = LiquidAmber,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }

        // 3. RIGHT-EDGE VERTICAL GLASS VOLUME / AUDIO BOOSTER PILL (0% - 200%)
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
                hudProgress <= 0.01f -> Icons.Default.VolumeMute
                hudProgress < 0.5f -> Icons.Default.VolumeDown
                else -> Icons.Default.VolumeUp
            }
            val volColor = if (isBoosted) LiquidAmber else LiquidAccentBright
            GlassVerticalMeter(
                valueText = hudText,
                subBadge = if (isBoosted) "BOOST" else null,
                progress = hudProgress,
                accentColor = LiquidAccentBright,
                boostColor = LiquidAmber,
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

        // 4. LEFT DOUBLE-TAP REWIND PRISM RIPPLE
        AnimatedVisibility(
            visible = activeHud == GestureHudType.DOUBLE_TAP_REWIND,
            enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            DoubleTapSeekRipple(
                isForward = false,
                text = hudText
            )
        }

        // 5. RIGHT DOUBLE-TAP FORWARD PRISM RIPPLE
        AnimatedVisibility(
            visible = activeHud == GestureHudType.DOUBLE_TAP_FORWARD,
            enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.92f),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            DoubleTapSeekRipple(
                isForward = true,
                text = hudText
            )
        }

        // 6. CENTER SEEK / PLAY-PAUSE PRISM GLASS READOUT
        AnimatedVisibility(
            visible = activeHud == GestureHudType.SEEK || activeHud == GestureHudType.DOUBLE_TAP_PLAY_PAUSE,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            if (activeHud == GestureHudType.SEEK) {
                GlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    fillColor = Color(0xD4061220),
                    accentHighlight = true
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = hudText,
                            color = LiquidAccentBright,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = hudSubText,
                            color = LiquidTextSecondary,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val seekStartColor = LiquidAccent
                        val seekEndColor = PrismMint
                        Canvas(
                            modifier = Modifier
                                .width(164.dp)
                                .height(4.dp)
                        ) {
                            val r = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            drawRoundRect(
                                color = Color(0x33FFFFFF),
                                size = size,
                                cornerRadius = r
                            )
                            drawRoundRect(
                                brush = Brush.horizontalGradient(listOf(seekStartColor, seekEndColor)),
                                size = Size(size.width * hudProgress.coerceIn(0f, 1f), size.height),
                                cornerRadius = r
                            )
                        }
                    }
                }
            } else {
                GlassSurface(
                    modifier = Modifier.size(58.dp),
                    shape = CircleShape,
                    fillColor = Color(0xD4061220),
                    accentHighlight = true
                ) {
                    Icon(
                        imageVector = if (hudText == "Paused") Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = hudText,
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassVerticalMeter(
    valueText: String,
    progress: Float,
    accentColor: Color,
    subBadge: String? = null,
    boostColor: Color = LiquidAmber,
    icon: @Composable () -> Unit
) {
    GlassSurface(
        shape = CircleShape,
        fillColor = Color(0xCC061220)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 14.dp)
        ) {
            icon()
            Canvas(
                modifier = Modifier
                    .width(5.dp)
                    .height(108.dp)
            ) {
                val r = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                drawRoundRect(
                    color = Color(0x30FFFFFF),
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
                color = if (progress > 1.005f) boostColor else LiquidTextPrimary,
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

    val gradientBrush = if (isForward) {
        Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                LiquidAccent.copy(alpha = 0.08f),
                PrismMint.copy(alpha = 0.24f)
            )
        )
    } else {
        Brush.horizontalGradient(
            colors = listOf(
                PrismMint.copy(alpha = 0.24f),
                LiquidAccent.copy(alpha = 0.08f),
                Color.Transparent
            )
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
                    val scale = if (diff < 1.15f) 1.25f else 0.95f
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = LiquidAccentBright.copy(alpha = alpha),
                        modifier = Modifier
                            .size(30.dp)
                            .scale(scale)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = text,
                color = LiquidTextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                fontFamily = OutfitFontFamily,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Format milliseconds into HH:MM:SS or MM:SS strings.
 */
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
