package com.prismplay.player

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Snapshot of mutable player state captured right before entering an interactive walkthrough
 * so ending or cancelling cleanly restores the viewer's previous experience.
 */
data class WalkthroughPlayerSnapshot(
    val controlsVisible: Boolean,
    val isLocked: Boolean,
    val isNightMode: Boolean,
    val playbackSpeed: Float,
    val isTemporarySpeedActive: Boolean,
    val isTemporarySpeedLocked: Boolean,
    val brightnessPercent: Float,
    val nightModeBrightness: Float,
    val volumePercent: Float,
    val audioBoostPercent: Int,
    val aspectRatio: AspectRatioMode,
    val equalizerState: EqualizerState,
    val zoomState: VideoZoomState
)

/**
 * Pure Kotlin state machine managing step progression, skips, completion, and progress counts
 * derived exclusively from verified features returned by [PlayerFeatureRegistry].
 */
class WalkthroughSessionController(
    steps: List<RegisteredPlayerFeature>,
    initialFeatureId: String? = null
) {
    private val verifiedSteps: List<RegisteredPlayerFeature> = steps.filter { it.isWalkthroughEligible }

    var currentIndex: Int = if (initialFeatureId != null) {
        verifiedSteps.indexOfFirst { it.id == initialFeatureId }.takeIf { it >= 0 } ?: 0
    } else {
        0
    }
        private set

    private val _skippedFeatureIds = linkedSetOf<String>()
    val skippedFeatureIds: Set<String> get() = _skippedFeatureIds.toSet()

    private val _visitedFeatureIds = linkedSetOf<String>()
    val visitedFeatureIds: Set<String> get() = _visitedFeatureIds.toSet()

    var isCompleted: Boolean = verifiedSteps.isEmpty()
        private set

    init {
        currentFeature?.let { _visitedFeatureIds += it.id }
    }

    val totalSteps: Int get() = verifiedSteps.size
    val allSteps: List<RegisteredPlayerFeature> get() = verifiedSteps

    val currentFeature: RegisteredPlayerFeature?
        get() = verifiedSteps.getOrNull(currentIndex)

    val currentStepNumber: Int
        get() = if (verifiedSteps.isEmpty()) 0 else (currentIndex + 1).coerceIn(1, verifiedSteps.size)

    val hasPrevious: Boolean
        get() = !isCompleted && currentIndex > 0

    val isLastStep: Boolean
        get() = verifiedSteps.isNotEmpty() && currentIndex == verifiedSteps.lastIndex

    val progressFraction: Float
        get() = when {
            verifiedSteps.isEmpty() -> 1f
            isCompleted -> 1f
            else -> currentStepNumber.toFloat() / verifiedSteps.size.toFloat()
        }

    val completedCount: Int
        get() = _visitedFeatureIds.count { it !in _skippedFeatureIds }

    val skippedCount: Int
        get() = _skippedFeatureIds.size

    fun next(): Boolean {
        if (verifiedSteps.isEmpty() || isCompleted) return false
        currentFeature?.let { _visitedFeatureIds += it.id }
        return if (currentIndex < verifiedSteps.lastIndex) {
            currentIndex++
            currentFeature?.let { _visitedFeatureIds += it.id }
            true
        } else {
            isCompleted = true
            true
        }
    }

    fun previous(): Boolean {
        if (verifiedSteps.isEmpty()) return false
        if (isCompleted) {
            isCompleted = false
            currentIndex = verifiedSteps.lastIndex.coerceAtLeast(0)
            return true
        }
        return if (currentIndex > 0) {
            currentIndex--
            currentFeature?.let { _visitedFeatureIds += it.id }
            true
        } else {
            false
        }
    }

    fun skip(): Boolean {
        if (verifiedSteps.isEmpty() || isCompleted) return false
        currentFeature?.let { _skippedFeatureIds += it.id }
        return if (currentIndex < verifiedSteps.lastIndex) {
            currentIndex++
            currentFeature?.let { _visitedFeatureIds += it.id }
            true
        } else {
            isCompleted = true
            true
        }
    }

    fun finish() {
        currentFeature?.let { _visitedFeatureIds += it.id }
        isCompleted = true
    }

    fun jumpToFeature(featureId: String): Boolean {
        val idx = verifiedSteps.indexOfFirst { it.id == featureId }
        if (idx < 0) return false
        isCompleted = false
        currentIndex = idx
        _skippedFeatureIds.remove(featureId)
        _visitedFeatureIds += featureId
        return true
    }

    fun replay() {
        isCompleted = verifiedSteps.isEmpty()
        currentIndex = 0
        _skippedFeatureIds.clear()
        _visitedFeatureIds.clear()
        currentFeature?.let { _visitedFeatureIds += it.id }
    }
}

internal enum class TooltipPlacement {
    BELOW_TARGET,
    ABOVE_TARGET,
    RIGHT_OF_TARGET,
    LEFT_OF_TARGET
}

internal data class WalkthroughSafeBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
}

internal data class WalkthroughCardPlacementResult(
    val placement: TooltipPlacement,
    val cardRect: Rect,
    val maxAllowedWidthPx: Float,
    val maxAllowedHeightPx: Float,
    val overlapsCutout: Boolean
)

internal fun resolveFallbackTargetRect(
    targetId: WalkthroughTargetId,
    containerWidthPx: Float,
    containerHeightPx: Float,
    safeBounds: WalkthroughSafeBounds? = null
): Rect {
    val w = containerWidthPx.coerceAtLeast(320f)
    val h = containerHeightPx.coerceAtLeast(320f)
    val sLeft = safeBounds?.left ?: 0f
    val sTop = safeBounds?.top ?: 0f
    val sRight = safeBounds?.right ?: w
    val sBottom = safeBounds?.bottom ?: h
    val sw = (sRight - sLeft).coerceAtLeast(200f)
    val sh = (sBottom - sTop).coerceAtLeast(200f)
    val isWide = w > h

    return if (isWide) {
        when (targetId) {
            WalkthroughTargetId.BRIGHTNESS_EDGE_SLIDER ->
                Rect(left = sLeft + sw * 0.01f, top = sTop + sh * 0.28f, right = sLeft + sw * 0.07f, bottom = sTop + sh * 0.72f)
            WalkthroughTargetId.VOLUME_EDGE_SLIDER ->
                Rect(left = sLeft + sw * 0.93f, top = sTop + sh * 0.28f, right = sLeft + sw * 0.99f, bottom = sTop + sh * 0.72f)
            WalkthroughTargetId.EQUALIZER_BUTTON,
            WalkthroughTargetId.VIDEO_ENHANCEMENT_DOCK_BUTTON,
            WalkthroughTargetId.STATS_DOCK_BUTTON,
            WalkthroughTargetId.AUDIO_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.04f, top = sTop + sh * 0.85f, right = sLeft + sw * 0.19f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.CAST_BUTTON ->
                Rect(left = sLeft + sw * 0.62f, top = sTop + sh * 0.02f, right = sLeft + sw * 0.69f, bottom = sTop + sh * 0.14f)
            WalkthroughTargetId.LOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.69f, top = sTop + sh * 0.02f, right = sLeft + sw * 0.76f, bottom = sTop + sh * 0.14f)
            WalkthroughTargetId.PIP_BUTTON ->
                Rect(left = sLeft + sw * 0.76f, top = sTop + sh * 0.02f, right = sLeft + sw * 0.83f, bottom = sTop + sh * 0.14f)
            WalkthroughTargetId.UP_NEXT_QUEUE_BUTTON ->
                Rect(left = sLeft + sw * 0.83f, top = sTop + sh * 0.02f, right = sLeft + sw * 0.89f, bottom = sTop + sh * 0.14f)
            WalkthroughTargetId.MORE_OPTIONS_BUTTON ->
                Rect(left = sLeft + sw * 0.90f, top = sTop + sh * 0.02f, right = sLeft + sw * 0.97f, bottom = sTop + sh * 0.14f)
            WalkthroughTargetId.LIVE_EDGE_PILL ->
                Rect(left = sLeft + sw * 0.04f, top = sTop + sh * 0.15f, right = sLeft + sw * 0.18f, bottom = sTop + sh * 0.23f)
            WalkthroughTargetId.TRANSPORT_CENTER ->
                Rect(left = sLeft + sw * 0.37f, top = sTop + sh * 0.40f, right = sLeft + sw * 0.63f, bottom = sTop + sh * 0.59f)
            WalkthroughTargetId.IPTV_CHANNEL_BROWSER_BUTTON ->
                Rect(left = sLeft + sw * 0.32f, top = sTop + sh * 0.58f, right = sLeft + sw * 0.52f, bottom = sTop + sh * 0.70f)
            WalkthroughTargetId.IPTV_LIVE_EPG_BUTTON ->
                Rect(left = sLeft + sw * 0.52f, top = sTop + sh * 0.58f, right = sLeft + sw * 0.68f, bottom = sTop + sh * 0.70f)
            WalkthroughTargetId.SEEK_SLIDER ->
                Rect(left = sLeft + sw * 0.10f, top = sTop + sh * 0.73f, right = sLeft + sw * 0.85f, bottom = sTop + sh * 0.83f)
            WalkthroughTargetId.ROTATE_BUTTON ->
                Rect(left = sLeft + sw * 0.91f, top = sTop + sh * 0.73f, right = sLeft + sw * 0.97f, bottom = sTop + sh * 0.83f)
            WalkthroughTargetId.SUBTITLES_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.19f, top = sTop + sh * 0.85f, right = sLeft + sw * 0.35f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.SPEED_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.35f, top = sTop + sh * 0.85f, right = sLeft + sw * 0.50f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.QUALITY_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.50f, top = sTop + sh * 0.85f, right = sLeft + sw * 0.65f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.DISPLAY_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.65f, top = sTop + sh * 0.85f, right = sLeft + sw * 0.81f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.TOOLS_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.81f, top = sTop + sh * 0.85f, right = sLeft + sw * 0.96f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.LEFT_GESTURE_ZONE ->
                Rect(left = sLeft + sw * 0.02f, top = sTop + sh * 0.32f, right = sLeft + sw * 0.12f, bottom = sTop + sh * 0.68f)
            WalkthroughTargetId.RIGHT_GESTURE_ZONE ->
                Rect(left = sLeft + sw * 0.88f, top = sTop + sh * 0.32f, right = sLeft + sw * 0.98f, bottom = sTop + sh * 0.68f)
            WalkthroughTargetId.CENTER_GESTURE_ZONE ->
                Rect(left = w * 0.35f, top = h * 0.42f, right = w * 0.65f, bottom = h * 0.58f)
        }
    } else {
        when (targetId) {
            WalkthroughTargetId.BRIGHTNESS_EDGE_SLIDER ->
                Rect(left = sLeft + sw * 0.02f, top = sTop + sh * 0.37f, right = sLeft + sw * 0.12f, bottom = sTop + sh * 0.63f)
            WalkthroughTargetId.VOLUME_EDGE_SLIDER ->
                Rect(left = sLeft + sw * 0.88f, top = sTop + sh * 0.37f, right = sLeft + sw * 0.98f, bottom = sTop + sh * 0.63f)
            WalkthroughTargetId.EQUALIZER_BUTTON,
            WalkthroughTargetId.VIDEO_ENHANCEMENT_DOCK_BUTTON,
            WalkthroughTargetId.STATS_DOCK_BUTTON,
            WalkthroughTargetId.AUDIO_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.03f, top = sTop + sh * 0.88f, right = sLeft + sw * 0.19f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.CAST_BUTTON ->
                Rect(left = sLeft + sw * 0.41f, top = sTop + sh * 0.01f, right = sLeft + sw * 0.52f, bottom = sTop + sh * 0.08f)
            WalkthroughTargetId.LOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.52f, top = sTop + sh * 0.01f, right = sLeft + sw * 0.63f, bottom = sTop + sh * 0.08f)
            WalkthroughTargetId.PIP_BUTTON ->
                Rect(left = sLeft + sw * 0.63f, top = sTop + sh * 0.01f, right = sLeft + sw * 0.74f, bottom = sTop + sh * 0.08f)
            WalkthroughTargetId.UP_NEXT_QUEUE_BUTTON ->
                Rect(left = sLeft + sw * 0.74f, top = sTop + sh * 0.01f, right = sLeft + sw * 0.85f, bottom = sTop + sh * 0.08f)
            WalkthroughTargetId.MORE_OPTIONS_BUTTON ->
                Rect(left = sLeft + sw * 0.86f, top = sTop + sh * 0.01f, right = sLeft + sw * 0.97f, bottom = sTop + sh * 0.08f)
            WalkthroughTargetId.LIVE_EDGE_PILL ->
                Rect(left = sLeft + sw * 0.04f, top = sTop + sh * 0.11f, right = sLeft + sw * 0.32f, bottom = sTop + sh * 0.16f)
            WalkthroughTargetId.TRANSPORT_CENTER ->
                Rect(left = sLeft + sw * 0.24f, top = sTop + sh * 0.43f, right = sLeft + sw * 0.76f, bottom = sTop + sh * 0.55f)
            WalkthroughTargetId.IPTV_CHANNEL_BROWSER_BUTTON ->
                Rect(left = sLeft + sw * 0.24f, top = sTop + sh * 0.70f, right = sLeft + sw * 0.52f, bottom = sTop + sh * 0.77f)
            WalkthroughTargetId.IPTV_LIVE_EPG_BUTTON ->
                Rect(left = sLeft + sw * 0.52f, top = sTop + sh * 0.70f, right = sLeft + sw * 0.76f, bottom = sTop + sh * 0.77f)
            WalkthroughTargetId.SEEK_SLIDER ->
                Rect(left = sLeft + sw * 0.14f, top = sTop + sh * 0.80f, right = sLeft + sw * 0.80f, bottom = sTop + sh * 0.86f)
            WalkthroughTargetId.ROTATE_BUTTON ->
                Rect(left = sLeft + sw * 0.86f, top = sTop + sh * 0.80f, right = sLeft + sw * 0.97f, bottom = sTop + sh * 0.86f)
            WalkthroughTargetId.SUBTITLES_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.19f, top = sTop + sh * 0.88f, right = sLeft + sw * 0.35f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.SPEED_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.35f, top = sTop + sh * 0.88f, right = sLeft + sw * 0.51f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.QUALITY_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.51f, top = sTop + sh * 0.88f, right = sLeft + sw * 0.67f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.DISPLAY_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.67f, top = sTop + sh * 0.88f, right = sLeft + sw * 0.83f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.TOOLS_DOCK_BUTTON ->
                Rect(left = sLeft + sw * 0.83f, top = sTop + sh * 0.88f, right = sLeft + sw * 0.97f, bottom = sTop + sh * 0.97f)
            WalkthroughTargetId.LEFT_GESTURE_ZONE ->
                Rect(left = sLeft + sw * 0.03f, top = sTop + sh * 0.34f, right = sLeft + sw * 0.19f, bottom = sTop + sh * 0.64f)
            WalkthroughTargetId.RIGHT_GESTURE_ZONE ->
                Rect(left = sLeft + sw * 0.81f, top = sTop + sh * 0.34f, right = sLeft + sw * 0.97f, bottom = sTop + sh * 0.64f)
            WalkthroughTargetId.CENTER_GESTURE_ZONE ->
                Rect(left = w * 0.22f, top = h * 0.45f, right = w * 0.78f, bottom = h * 0.55f)
        }
    }
}

internal fun computePaddedCutoutRect(
    rawRect: Rect,
    containerWidthPx: Float,
    containerHeightPx: Float,
    padPx: Float
): Rect {
    val maxW = containerWidthPx.coerceAtLeast(32f)
    val maxH = containerHeightPx.coerceAtLeast(32f)
    val edgeGuardPx = 2f
    val minCutoutSpan = 20f

    // Prevent accidental full-screen cutouts when a broad container is mistakenly measured
    val clampedRaw = if (rawRect.width > maxW * 0.86f && rawRect.height > maxH * 0.68f) {
        val cw = (maxW * 0.38f).coerceAtMost(rawRect.width)
        val ch = (maxH * 0.24f).coerceAtMost(rawRect.height)
        val cx = rawRect.center.x.coerceIn(cw * 0.5f, maxW - cw * 0.5f)
        val cy = rawRect.center.y.coerceIn(ch * 0.5f, maxH - ch * 0.5f)
        Rect(cx - cw * 0.5f, cy - ch * 0.5f, cx + cw * 0.5f, cy + ch * 0.5f)
    } else {
        rawRect
    }

    val left = (clampedRaw.left - padPx).coerceIn(edgeGuardPx, maxW - minCutoutSpan - edgeGuardPx)
    val top = (clampedRaw.top - padPx).coerceIn(edgeGuardPx, maxH - minCutoutSpan - edgeGuardPx)
    val right = (clampedRaw.right + padPx).coerceIn(left + minCutoutSpan, maxW - edgeGuardPx)
    val bottom = (clampedRaw.bottom + padPx).coerceIn(top + minCutoutSpan, maxH - edgeGuardPx)
    return Rect(left, top, right, bottom)
}

private fun rectOverlapArea(a: Rect, b: Rect): Float {
    val overlapW = (minOf(a.right, b.right) - maxOf(a.left, b.left)).coerceAtLeast(0f)
    val overlapH = (minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)).coerceAtLeast(0f)
    return overlapW * overlapH
}

internal fun solveWalkthroughCardPlacement(
    cutout: Rect,
    safeBounds: WalkthroughSafeBounds,
    isWideLayout: Boolean,
    preferredCardWidthPx: Float,
    measuredCardWidthPx: Float,
    measuredCardHeightPx: Float,
    minCardWidthPx: Float,
    minCardHeightPx: Float,
    gapPx: Float
): WalkthroughCardPlacementResult {
    val safeMinW = minCardWidthPx.coerceAtMost(safeBounds.width)
    val safeMinH = minCardHeightPx.coerceAtMost(safeBounds.height)
    val targetDesiredW = preferredCardWidthPx.coerceIn(safeMinW, safeBounds.width)
    val estCardH = measuredCardHeightPx.coerceAtLeast(safeMinH)

    data class CandidateEval(
        val result: WalkthroughCardPlacementResult,
        val availWidth: Float,
        val availHeight: Float,
        val isViable: Boolean,
        val fitsFullHeight: Boolean,
        val orientationBonus: Float
    )

    fun buildCandidate(placement: TooltipPlacement): CandidateEval {
        val availW: Float
        val availH: Float
        when (placement) {
            TooltipPlacement.BELOW_TARGET -> {
                availW = safeBounds.width
                availH = (safeBounds.bottom - (cutout.bottom + gapPx)).coerceAtLeast(0f)
            }
            TooltipPlacement.ABOVE_TARGET -> {
                availW = safeBounds.width
                availH = ((cutout.top - gapPx) - safeBounds.top).coerceAtLeast(0f)
            }
            TooltipPlacement.RIGHT_OF_TARGET -> {
                availW = (safeBounds.right - (cutout.right + gapPx)).coerceAtLeast(0f)
                availH = safeBounds.height
            }
            TooltipPlacement.LEFT_OF_TARGET -> {
                availW = ((cutout.left - gapPx) - safeBounds.left).coerceAtLeast(0f)
                availH = safeBounds.height
            }
        }

        val viable = availW >= safeMinW && availH >= safeMinH
        val maxAllowedW = if (viable) {
            targetDesiredW.coerceAtMost(availW)
        } else {
            targetDesiredW.coerceAtMost(safeBounds.width)
        }
        val maxAllowedH = if (viable) {
            availH
        } else {
            safeBounds.height
        }

        val usedW = if (measuredCardWidthPx > 0f) {
            measuredCardWidthPx.coerceIn(minOf(safeMinW, maxAllowedW), maxAllowedW)
        } else {
            maxAllowedW
        }
        val usedH = estCardH.coerceAtMost(maxAllowedH)

        val x: Float
        val y: Float
        when (placement) {
            TooltipPlacement.BELOW_TARGET -> {
                x = (cutout.center.x - usedW * 0.5f)
                    .coerceIn(safeBounds.left, (safeBounds.right - usedW).coerceAtLeast(safeBounds.left))
                y = (cutout.bottom + gapPx)
                    .coerceIn(safeBounds.top, (safeBounds.bottom - usedH).coerceAtLeast(safeBounds.top))
            }
            TooltipPlacement.ABOVE_TARGET -> {
                x = (cutout.center.x - usedW * 0.5f)
                    .coerceIn(safeBounds.left, (safeBounds.right - usedW).coerceAtLeast(safeBounds.left))
                y = (cutout.top - gapPx - usedH)
                    .coerceIn(safeBounds.top, (safeBounds.bottom - usedH).coerceAtLeast(safeBounds.top))
            }
            TooltipPlacement.RIGHT_OF_TARGET -> {
                x = (cutout.right + gapPx)
                    .coerceIn(safeBounds.left, (safeBounds.right - usedW).coerceAtLeast(safeBounds.left))
                y = (cutout.center.y - usedH * 0.5f)
                    .coerceIn(safeBounds.top, (safeBounds.bottom - usedH).coerceAtLeast(safeBounds.top))
            }
            TooltipPlacement.LEFT_OF_TARGET -> {
                x = (cutout.left - gapPx - usedW)
                    .coerceIn(safeBounds.left, (safeBounds.right - usedW).coerceAtLeast(safeBounds.left))
                y = (cutout.center.y - usedH * 0.5f)
                    .coerceIn(safeBounds.top, (safeBounds.bottom - usedH).coerceAtLeast(safeBounds.top))
            }
        }

        val rect = Rect(x, y, x + usedW, y + usedH)
        val overlap = rectOverlapArea(rect, cutout) > 0.5f
        val isHorizontal = placement == TooltipPlacement.LEFT_OF_TARGET || placement == TooltipPlacement.RIGHT_OF_TARGET
        val bonus = when {
            isWideLayout && isHorizontal -> 1.25f
            !isWideLayout && !isHorizontal -> 1.25f
            else -> 1.0f
        }
        return CandidateEval(
            result = WalkthroughCardPlacementResult(
                placement = placement,
                cardRect = rect,
                maxAllowedWidthPx = maxAllowedW,
                maxAllowedHeightPx = maxAllowedH,
                overlapsCutout = overlap
            ),
            availWidth = availW,
            availHeight = availH,
            isViable = viable && !overlap,
            fitsFullHeight = availH >= estCardH,
            orientationBonus = bonus
        )
    }

    val candidates = TooltipPlacement.entries.map(::buildCandidate)
    val best = candidates.maxWithOrNull(
        compareBy<CandidateEval>(
            { if (it.isViable) 1 else 0 },
            { if (!it.result.overlapsCutout) 1 else 0 },
            { if (it.fitsFullHeight) 1 else 0 },
            {
                val clippedW = minOf(it.availWidth, targetDesiredW)
                val clippedH = minOf(it.availHeight, estCardH.coerceAtLeast(safeMinH))
                (clippedW * clippedH) * it.orientationBonus
            },
            { it.availWidth * it.availHeight }
        )
    ) ?: candidates.first()

    return best.result
}

@Composable
fun InteractiveWalkthroughOverlay(
    steps: List<RegisteredPlayerFeature>,
    currentIndex: Int,
    isCompleted: Boolean,
    skippedIds: Set<String>,
    completedCount: Int,
    targetBounds: Map<WalkthroughTargetId, Rect>,
    isSubSheetOpen: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    onReplay: () -> Unit,
    onRunFeatureDemo: (RegisteredPlayerFeature) -> Unit,
    modifier: Modifier = Modifier,
    targetBoundsAreWindowCoords: Boolean = false
) {
    val safeSteps = remember(steps) { steps.filter { it.isWalkthroughEligible } }
    val currentFeature = safeSteps.getOrNull(currentIndex)



    if (isCompleted || currentFeature == null) {
        WalkthroughCompletionOverlay(
            totalVerified = safeSteps.size,
            completedCount = completedCount.coerceAtLeast(0),
            skippedCount = skippedIds.size,
            onReplay = onReplay,
            onDone = onCancel,
            modifier = modifier
        )
        return
    }

    var overlayWindowOrigin by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                overlayWindowOrigin = coords.positionInWindow()
            }
            .testTag("player_walkthrough_overlay")
    ) {
        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val containerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val containerHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val isWide = maxWidth >= 600.dp || maxWidth > maxHeight
        val isCompactHeight = maxHeight < 460.dp

        val safeDrawingInsets = WindowInsets.safeDrawing
        val insetLeftPx = safeDrawingInsets.getLeft(density, layoutDirection).toFloat()
        val insetTopPx = safeDrawingInsets.getTop(density).toFloat()
        val insetRightPx = safeDrawingInsets.getRight(density, layoutDirection).toFloat()
        val insetBottomPx = safeDrawingInsets.getBottom(density).toFloat()
        val marginPx = with(density) { 12.dp.toPx() }

        val safeLeft = (insetLeftPx + marginPx).coerceAtMost(containerWidthPx * 0.22f)
        val safeTop = (insetTopPx + marginPx).coerceAtMost(containerHeightPx * 0.22f)
        val safeRight = (containerWidthPx - insetRightPx - marginPx).coerceAtLeast(safeLeft + 180f).coerceAtMost(containerWidthPx)
        val safeBottom = (containerHeightPx - insetBottomPx - marginPx).coerceAtLeast(safeTop + 180f).coerceAtMost(containerHeightPx)
        val safeBounds = WalkthroughSafeBounds(
            left = safeLeft,
            top = safeTop,
            right = safeRight,
            bottom = safeBottom
        )

        val measuredTargetRect = targetBounds[currentFeature.targetId]?.takeIf { it.width > 4f && it.height > 4f }
        val localRawRect = when {
            measuredTargetRect != null && targetBoundsAreWindowCoords ->
                measuredTargetRect.translate(-overlayWindowOrigin.x, -overlayWindowOrigin.y)
            measuredTargetRect != null ->
                measuredTargetRect
            else ->
                resolveFallbackTargetRect(currentFeature.targetId, containerWidthPx, containerHeightPx, safeBounds)
        }

        val padPx = with(density) { 8.dp.toPx() }
        val targetCutout = computePaddedCutoutRect(
            rawRect = localRawRect,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx,
            padPx = padPx
        )

        val orientationKey = remember(
            isWide,
            containerWidthPx.roundToInt(),
            containerHeightPx.roundToInt()
        ) {
            Triple(isWide, containerWidthPx.roundToInt(), containerHeightPx.roundToInt())
        }

        val spotLeftAnim = remember { Animatable(targetCutout.left) }
        val spotTopAnim = remember { Animatable(targetCutout.top) }
        val spotRightAnim = remember { Animatable(targetCutout.right) }
        val spotBottomAnim = remember { Animatable(targetCutout.bottom) }
        var lastSnappedOrientationKey by remember { mutableStateOf<Triple<Boolean, Int, Int>?>(null) }

        LaunchedEffect(targetCutout, orientationKey) {
            if (lastSnappedOrientationKey != orientationKey) {
                lastSnappedOrientationKey = orientationKey
                spotLeftAnim.snapTo(targetCutout.left)
                spotTopAnim.snapTo(targetCutout.top)
                spotRightAnim.snapTo(targetCutout.right)
                spotBottomAnim.snapTo(targetCutout.bottom)
            } else {
                val spec = tween<Float>(durationMillis = 240, easing = FastOutSlowInEasing)
                launch { spotLeftAnim.animateTo(targetCutout.left, spec) }
                launch { spotTopAnim.animateTo(targetCutout.top, spec) }
                launch { spotRightAnim.animateTo(targetCutout.right, spec) }
                launch { spotBottomAnim.animateTo(targetCutout.bottom, spec) }
            }
        }

        val animatedCutout = Rect(
            spotLeftAnim.value,
            spotTopAnim.value,
            spotRightAnim.value,
            spotBottomAnim.value
        )

        val infinitePulse = rememberInfiniteTransition(label = "spotlightPulse")
        val pulseFactor by infinitePulse.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "spotlightGlow"
        )

        // 1. Animated spotlight scrim with BlendMode.Clear cutout exposing ONLY the highlighted HUD control
        val spotlightAccentColor = PlayerPalette.accent
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            drawRect(color = Color(0xFF04070D).copy(alpha = 0.78f))
            val radius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
            drawRoundRect(
                color = Color.Transparent,
                topLeft = animatedCutout.topLeft,
                size = animatedCutout.size,
                cornerRadius = radius,
                blendMode = BlendMode.Clear
            )
            val auraGrow = (2.dp + 5.dp * pulseFactor).toPx()
            drawRoundRect(
                color = spotlightAccentColor.copy(alpha = 0.25f + 0.35f * (1f - pulseFactor)),
                topLeft = Offset(animatedCutout.left - auraGrow, animatedCutout.top - auraGrow),
                size = Size(animatedCutout.width + auraGrow * 2f, animatedCutout.height + auraGrow * 2f),
                cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )
            drawRoundRect(
                color = spotlightAccentColor,
                topLeft = animatedCutout.topLeft,
                size = animatedCutout.size,
                cornerRadius = radius,
                style = Stroke(width = 2.2.dp.toPx())
            )
        }

        // 2. Pointer shield strips surrounding the cutout:
        //    Prevents accidental taps on unrelated HUD controls while leaving the highlighted control live & clickable!
        SpotlightSurroundingShield(
            cutout = animatedCutout,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx
        )

        // 3. Exact 2D non-overlapping tutorial card placement with dynamic width/height budgets
        val preferredCardWidthPx = with(density) {
            if (isWide) {
                minOf(safeBounds.width * 0.48f, 380.dp.toPx())
            } else {
                minOf(safeBounds.width, 380.dp.toPx())
            }
        }
        val initialCardHeightPx = with(density) {
            if (isCompactHeight) 188.dp.toPx() else 236.dp.toPx()
        }
        val minCardWidthPx = with(density) { 216.dp.toPx() }
        val minCardHeightPx = with(density) { 148.dp.toPx() }
        val gapPx = with(density) { 12.dp.toPx() }

        var measuredCardWidthPx by remember(orientationKey) {
            mutableIntStateOf(preferredCardWidthPx.roundToInt())
        }
        var measuredCardHeightPx by remember(orientationKey, currentFeature.id) {
            mutableIntStateOf(initialCardHeightPx.roundToInt())
        }

        val solvedLayout = solveWalkthroughCardPlacement(
            cutout = targetCutout,
            safeBounds = safeBounds,
            isWideLayout = isWide,
            preferredCardWidthPx = preferredCardWidthPx,
            measuredCardWidthPx = measuredCardWidthPx.toFloat(),
            measuredCardHeightPx = measuredCardHeightPx.toFloat(),
            minCardWidthPx = minCardWidthPx,
            minCardHeightPx = minCardHeightPx,
            gapPx = gapPx
        )

        val cardLeftAnim = remember { Animatable(solvedLayout.cardRect.left) }
        val cardTopAnim = remember { Animatable(solvedLayout.cardRect.top) }
        var lastCardOrientationKey by remember { mutableStateOf<Triple<Boolean, Int, Int>?>(null) }

        LaunchedEffect(solvedLayout.cardRect.topLeft, orientationKey) {
            if (lastCardOrientationKey != orientationKey) {
                lastCardOrientationKey = orientationKey
                cardLeftAnim.snapTo(solvedLayout.cardRect.left)
                cardTopAnim.snapTo(solvedLayout.cardRect.top)
            } else {
                val spec = tween<Float>(durationMillis = 200, easing = FastOutSlowInEasing)
                launch { cardLeftAnim.animateTo(solvedLayout.cardRect.left, spec) }
                launch { cardTopAnim.animateTo(solvedLayout.cardRect.top, spec) }
            }
        }

        val currentCardOffset = Offset(cardLeftAnim.value, cardTopAnim.value)
        val liveCardW = measuredCardWidthPx.toFloat().coerceIn(1f, solvedLayout.maxAllowedWidthPx)
        val liveCardH = measuredCardHeightPx.toFloat().coerceIn(1f, solvedLayout.maxAllowedHeightPx)
        val liveCardRect = Rect(
            currentCardOffset.x,
            currentCardOffset.y,
            currentCardOffset.x + liveCardW,
            currentCardOffset.y + liveCardH
        )

        // Visual connector line & arrow pointing from tooltip toward target center
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (!liveCardRect.overlaps(animatedCutout)) {
                val start = when (solvedLayout.placement) {
                    TooltipPlacement.BELOW_TARGET -> Offset(
                        animatedCutout.center.x.coerceIn(liveCardRect.left + 28f, (liveCardRect.right - 28f).coerceAtLeast(liveCardRect.left + 28f)),
                        liveCardRect.top
                    )
                    TooltipPlacement.ABOVE_TARGET -> Offset(
                        animatedCutout.center.x.coerceIn(liveCardRect.left + 28f, (liveCardRect.right - 28f).coerceAtLeast(liveCardRect.left + 28f)),
                        liveCardRect.bottom
                    )
                    TooltipPlacement.RIGHT_OF_TARGET -> Offset(
                        liveCardRect.left,
                        animatedCutout.center.y.coerceIn(liveCardRect.top + 28f, (liveCardRect.bottom - 28f).coerceAtLeast(liveCardRect.top + 28f))
                    )
                    TooltipPlacement.LEFT_OF_TARGET -> Offset(
                        liveCardRect.right,
                        animatedCutout.center.y.coerceIn(liveCardRect.top + 28f, (liveCardRect.bottom - 28f).coerceAtLeast(liveCardRect.top + 28f))
                    )
                }
                val end = when (solvedLayout.placement) {
                    TooltipPlacement.BELOW_TARGET -> Offset(animatedCutout.center.x, animatedCutout.bottom + 2.dp.toPx())
                    TooltipPlacement.ABOVE_TARGET -> Offset(animatedCutout.center.x, animatedCutout.top - 2.dp.toPx())
                    TooltipPlacement.RIGHT_OF_TARGET -> Offset(animatedCutout.right + 2.dp.toPx(), animatedCutout.center.y)
                    TooltipPlacement.LEFT_OF_TARGET -> Offset(animatedCutout.left - 2.dp.toPx(), animatedCutout.center.y)
                }
                val dist = hypot(end.x - start.x, end.y - start.y)
                if (dist > 6.dp.toPx()) {
                    drawLine(
                        color = spotlightAccentColor,
                        start = start,
                        end = end,
                        strokeWidth = 2.dp.toPx()
                    )
                    val triSize = 5.5.dp.toPx()
                    val ux = (end.x - start.x) / dist
                    val uy = (end.y - start.y) / dist
                    val px = -uy
                    val py = ux
                    val triangle = Path().apply {
                        moveTo(end.x, end.y)
                        lineTo(end.x - ux * triSize * 1.4f + px * triSize, end.y - uy * triSize * 1.4f + py * triSize)
                        lineTo(end.x - ux * triSize * 1.4f - px * triSize, end.y - uy * triSize * 1.4f - py * triSize)
                        close()
                    }
                    drawPath(triangle, color = spotlightAccentColor)
                }
            }
        }

        val maxCardWidthDp = with(density) { solvedLayout.maxAllowedWidthPx.toDp() }
        val maxCardHeightDp = with(density) { solvedLayout.maxAllowedHeightPx.toDp() }
        val isLast = currentIndex >= safeSteps.lastIndex
        val stepNumber = currentIndex + 1
        val total = safeSteps.size

        Box(
            modifier = Modifier
                .offset { IntOffset(currentCardOffset.x.roundToInt(), currentCardOffset.y.roundToInt()) }
                .widthIn(max = maxCardWidthDp)
                .heightIn(max = maxCardHeightDp)
                .onSizeChanged {
                    measuredCardWidthPx = it.width
                    measuredCardHeightPx = it.height
                }
        ) {
            AnimatedContent(
                targetState = currentFeature.id,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.96f)) togetherWith
                        (fadeOut(tween(140)) + scaleOut(targetScale = 0.96f))
                },
                label = "walkthroughCardTransition"
            ) { _ ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = PlayerPalette.surfaceElevated,
                    border = BorderStroke(1.2.dp, PlayerPalette.accent.copy(alpha = 0.55f)),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("walkthrough_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (isCompactHeight) 14.dp else 16.dp,
                                vertical = if (isCompactHeight) 10.dp else 13.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 7.dp else 9.dp)
                    ) {
                        // Pinned Header: Step Counter + Category + Close + Progress + Title
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = PlayerPalette.accentSoft,
                                border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "$stepNumber of $total",
                                    color = PlayerPalette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    modifier = Modifier
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                        .testTag("walkthrough_step_counter")
                                )
                            }

                            Surface(
                                shape = CircleShape,
                                color = PlayerPalette.surfaceSubtle
                            ) {
                                Text(
                                    text = currentFeature.category.label,
                                    color = PlayerPalette.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            IconButton(
                                onClick = onCancel,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("walkthrough_cancel_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cancel walkthrough",
                                    tint = PlayerPalette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { (stepNumber.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .testTag("walkthrough_progress_bar"),
                            color = PlayerPalette.accent,
                            trackColor = PlayerPalette.trackInactive
                        )

                        // Scrollable Explanation Body (shrinks cleanly when lane height is tight without hiding nav buttons)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 8.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = currentFeature.displayName,
                                    color = PlayerPalette.textPrimary,
                                    fontSize = if (isCompactHeight) 15.sp else 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = OutfitFontFamily,
                                    modifier = Modifier.testTag("walkthrough_feature_title")
                                )
                                Text(
                                    text = currentFeature.associatedControlName,
                                    color = PlayerPalette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            WalkthroughDetailRow(
                                badge = "WHAT",
                                body = currentFeature.whatItDoes
                            )
                            WalkthroughDetailRow(
                                badge = "WHERE",
                                body = currentFeature.whereToFind
                            )
                            WalkthroughDetailRow(
                                badge = "HOW",
                                body = currentFeature.howToUse
                            )

                            if (currentFeature.interactiveActionLabel != null) {
                                OutlinedButton(
                                    onClick = { onRunFeatureDemo(currentFeature) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.6f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = PlayerPalette.accentSoft.copy(alpha = 0.45f),
                                        contentColor = PlayerPalette.accent
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 38.dp)
                                        .testTag("walkthrough_demo_action_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = currentFeature.interactiveActionLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = PlusJakartaFontFamily
                                    )
                                }
                            }
                        }

                        // Pinned Walkthrough Navigation Bar: Previous | Skip | Next Guide / Finish
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onPrevious,
                                enabled = currentIndex > 0,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (currentIndex > 0) PlayerPalette.borderStrong else PlayerPalette.border
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("walkthrough_previous_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Previous",
                                    tint = if (currentIndex > 0) PlayerPalette.textPrimary else PlayerPalette.textSecondary.copy(alpha = 0.4f),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Prev",
                                    color = if (currentIndex > 0) PlayerPalette.textPrimary else PlayerPalette.textSecondary.copy(alpha = 0.4f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = PlusJakartaFontFamily
                                )
                            }

                            TextButton(
                                onClick = onSkip,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("walkthrough_skip_button")
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_skip_next),
                                    contentDescription = null,
                                    tint = PlayerPalette.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "Skip",
                                    color = PlayerPalette.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = PlusJakartaFontFamily
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            Button(
                                onClick = { if (isLast) onFinish() else onNext() },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PlayerPalette.accent,
                                    contentColor = PlayerPalette.onAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag(if (isLast) "walkthrough_finish_button" else "walkthrough_next_button")
                            ) {
                                Text(
                                    text = if (isLast) "Finish" else "Next Guide",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = PlusJakartaFontFamily
                                )
                                if (!isLast) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightSurroundingShield(
    cutout: Rect,
    containerWidthPx: Float,
    containerHeightPx: Float
) {
    val density = LocalDensity.current
    val topH = with(density) { cutout.top.coerceAtLeast(0f).toDp() }
    val bottomTop = with(density) { cutout.bottom.coerceIn(0f, containerHeightPx).toDp() }
    val bottomH = with(density) { (containerHeightPx - cutout.bottom).coerceAtLeast(0f).toDp() }
    val midTop = topH
    val midH = with(density) { (cutout.bottom - cutout.top).coerceAtLeast(0f).toDp() }
    val leftW = with(density) { cutout.left.coerceAtLeast(0f).toDp() }
    val rightLeft = with(density) { cutout.right.coerceIn(0f, containerWidthPx).toDp() }
    val rightW = with(density) { (containerWidthPx - cutout.right).coerceAtLeast(0f).toDp() }

    val consumeAllModifier = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            while (true) {
                val event = awaitPointerEvent()
                event.changes.forEach { it.consume() }
                if (event.changes.none { it.pressed }) break
            }
        }
    }

    if (topH > 0.dp) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(topH)
                .then(consumeAllModifier)
        )
    }
    if (bottomH > 0.dp) {
        Box(
            modifier = Modifier
                .offset(y = bottomTop)
                .fillMaxWidth()
                .height(bottomH)
                .then(consumeAllModifier)
        )
    }
    if (leftW > 0.dp && midH > 0.dp) {
        Box(
            modifier = Modifier
                .offset(y = midTop)
                .width(leftW)
                .height(midH)
                .then(consumeAllModifier)
        )
    }
    if (rightW > 0.dp && midH > 0.dp) {
        Box(
            modifier = Modifier
                .offset(x = rightLeft, y = midTop)
                .width(rightW)
                .height(midH)
                .then(consumeAllModifier)
        )
    }
}

@Composable
private fun WalkthroughDetailRow(
    badge: String,
    body: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = PlayerPalette.surfaceSubtle
        ) {
            Text(
                text = badge,
                color = PlayerPalette.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Text(
            text = body,
            color = PlayerPalette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = PlusJakartaFontFamily,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun WalkthroughCompletionOverlay(
    totalVerified: Int,
    completedCount: Int,
    skippedCount: Int,
    onReplay: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF04070D).copy(alpha = 0.84f))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                }
            }
            .safeDrawingPadding()
            .padding(20.dp)
            .testTag("walkthrough_completion_screen"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = PlayerPalette.surfaceElevated,
            border = BorderStroke(1.2.dp, PlayerPalette.accent.copy(alpha = 0.6f)),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = PlayerPalette.success.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, PlayerPalette.success.copy(alpha = 0.45f)),
                    modifier = Modifier.size(58.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Walkthrough completed",
                            tint = PlayerPalette.success,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Text(
                    text = "Interactive Guide Complete",
                    color = PlayerPalette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = OutfitFontFamily,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "You toured $completedCount of $totalVerified verified player features" +
                        if (skippedCount > 0) " ($skippedCount skipped)." else ".",
                    color = PlayerPalette.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontFamily = PlusJakartaFontFamily,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PlayerPalette.surfaceSubtle.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, PlayerPalette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CompletionStat(label = "Verified", value = "$totalVerified", tint = PlayerPalette.accent)
                        CompletionStat(label = "Reviewed", value = "$completedCount", tint = PlayerPalette.success)
                        CompletionStat(label = "Skipped", value = "$skippedCount", tint = PlayerPalette.warning)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReplay,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, PlayerPalette.borderStrong),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("walkthrough_replay_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = PlayerPalette.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Replay",
                            color = PlayerPalette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }

                    Button(
                        onClick = onDone,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PlayerPalette.accent,
                            contentColor = PlayerPalette.onAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("walkthrough_done_button")
                    ) {
                        Text(
                            text = "Done",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletionStat(
    label: String,
    value: String,
    tint: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = tint,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily
        )
        Text(
            text = label,
            color = PlayerPalette.textSecondary,
            fontSize = 12.sp,
            fontFamily = PlusJakartaFontFamily
        )
    }
}
