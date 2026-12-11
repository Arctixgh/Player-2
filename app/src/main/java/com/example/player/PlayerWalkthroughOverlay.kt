package com.example.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.TouchApp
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PlusJakartaFontFamily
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

private enum class TooltipPlacement {
    BELOW_TARGET,
    ABOVE_TARGET,
    RIGHT_OF_TARGET,
    LEFT_OF_TARGET
}

internal fun resolveFallbackTargetRect(
    targetId: WalkthroughTargetId,
    containerWidthPx: Float,
    containerHeightPx: Float
): Rect {
    val w = containerWidthPx.coerceAtLeast(360f)
    val h = containerHeightPx.coerceAtLeast(360f)
    return when (targetId) {
        WalkthroughTargetId.BRIGHTNESS_EDGE_SLIDER ->
            Rect(left = w * 0.015f, top = h * 0.34f, right = w * 0.14f, bottom = h * 0.66f)
        WalkthroughTargetId.VOLUME_EDGE_SLIDER ->
            Rect(left = w * 0.86f, top = h * 0.34f, right = w * 0.985f, bottom = h * 0.66f)
        WalkthroughTargetId.EQUALIZER_BUTTON ->
            Rect(left = w * 0.03f, top = h * 0.84f, right = w * 0.19f, bottom = h * 0.96f)
        WalkthroughTargetId.LOCK_BUTTON ->
            Rect(left = w * 0.67f, top = h * 0.04f, right = w * 0.77f, bottom = h * 0.13f)
        WalkthroughTargetId.PIP_BUTTON ->
            Rect(left = w * 0.75f, top = h * 0.04f, right = w * 0.84f, bottom = h * 0.13f)
        WalkthroughTargetId.MORE_OPTIONS_BUTTON ->
            Rect(left = w * 0.89f, top = h * 0.04f, right = w * 0.98f, bottom = h * 0.13f)
        WalkthroughTargetId.LIVE_EDGE_PILL ->
            Rect(left = w * 0.05f, top = h * 0.12f, right = w * 0.30f, bottom = h * 0.18f)
        WalkthroughTargetId.TRANSPORT_CENTER ->
            Rect(left = w * 0.34f, top = h * 0.42f, right = w * 0.66f, bottom = h * 0.58f)
        WalkthroughTargetId.SEEK_SLIDER ->
            Rect(left = w * 0.12f, top = h * 0.74f, right = w * 0.84f, bottom = h * 0.83f)
        WalkthroughTargetId.ROTATE_BUTTON ->
            Rect(left = w * 0.86f, top = h * 0.74f, right = w * 0.97f, bottom = h * 0.83f)
        WalkthroughTargetId.AUDIO_DOCK_BUTTON ->
            Rect(left = w * 0.03f, top = h * 0.84f, right = w * 0.19f, bottom = h * 0.96f)
        WalkthroughTargetId.SUBTITLES_DOCK_BUTTON ->
            Rect(left = w * 0.19f, top = h * 0.84f, right = w * 0.35f, bottom = h * 0.96f)
        WalkthroughTargetId.SPEED_DOCK_BUTTON ->
            Rect(left = w * 0.35f, top = h * 0.84f, right = w * 0.51f, bottom = h * 0.96f)
        WalkthroughTargetId.QUALITY_DOCK_BUTTON ->
            Rect(left = w * 0.51f, top = h * 0.84f, right = w * 0.67f, bottom = h * 0.96f)
        WalkthroughTargetId.DISPLAY_DOCK_BUTTON ->
            Rect(left = w * 0.67f, top = h * 0.84f, right = w * 0.83f, bottom = h * 0.96f)
        WalkthroughTargetId.TOOLS_DOCK_BUTTON ->
            Rect(left = w * 0.83f, top = h * 0.84f, right = w * 0.97f, bottom = h * 0.96f)
        WalkthroughTargetId.LEFT_GESTURE_ZONE ->
            Rect(left = w * 0.03f, top = h * 0.28f, right = w * 0.36f, bottom = h * 0.72f)
        WalkthroughTargetId.RIGHT_GESTURE_ZONE ->
            Rect(left = w * 0.64f, top = h * 0.28f, right = w * 0.97f, bottom = h * 0.72f)
        WalkthroughTargetId.CENTER_GESTURE_ZONE ->
            Rect(left = w * 0.26f, top = h * 0.30f, right = w * 0.74f, bottom = h * 0.66f)
    }
}

private fun chooseBestTooltipPlacement(
    targetRect: Rect,
    containerWidthPx: Float,
    containerHeightPx: Float
): TooltipPlacement {
    val spaceAbove = targetRect.top
    val spaceBelow = containerHeightPx - targetRect.bottom
    val spaceRight = containerWidthPx - targetRect.right
    val spaceLeft = targetRect.left

    val isNarrowVerticalEdge = targetRect.height > targetRect.width * 1.4f &&
        (spaceRight > containerWidthPx * 0.52f || spaceLeft > containerWidthPx * 0.52f)
    if (isNarrowVerticalEdge) {
        return if (spaceRight >= spaceLeft) TooltipPlacement.RIGHT_OF_TARGET else TooltipPlacement.LEFT_OF_TARGET
    }
    return if (spaceBelow >= spaceAbove) TooltipPlacement.BELOW_TARGET else TooltipPlacement.ABOVE_TARGET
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
    modifier: Modifier = Modifier
) {
    val safeSteps = remember(steps) { steps.filter { it.isWalkthroughEligible } }
    val currentFeature = safeSteps.getOrNull(currentIndex)

    // When a feature's live settings sheet (Equalizer, Audio, Speed, etc.) is opened during a walkthrough step,
    // step aside cleanly into a slim top resume banner so the user can interact freely with the real sheet.
    if (isSubSheetOpen && !isCompleted && currentFeature != null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                shape = CircleShape,
                color = PlayerPalette.overlayPill,
                border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.65f)),
                shadowElevation = 8.dp,
                modifier = Modifier.testTag("walkthrough_subsheet_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.TouchApp,
                        contentDescription = null,
                        tint = PlayerPalette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Guide Demo: ${currentFeature.displayName} • Close sheet to resume",
                        color = PlayerPalette.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = PlusJakartaFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    TextButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("walkthrough_banner_exit")
                    ) {
                        Text(
                            text = "Exit",
                            color = PlayerPalette.danger,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }
                }
            }
        }
        return
    }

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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("player_walkthrough_overlay")
    ) {
        val density = LocalDensity.current
        val containerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val containerHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val isWide = maxWidth >= 600.dp || maxWidth > maxHeight
        val isCompactHeight = maxHeight < 460.dp

        val rawRect = targetBounds[currentFeature.targetId]
            ?.takeIf { it.width > 4f && it.height > 4f }
            ?: resolveFallbackTargetRect(currentFeature.targetId, containerWidthPx, containerHeightPx)

        val padPx = with(density) { 8.dp.toPx() }
        val targetLeft = (rawRect.left - padPx).coerceIn(0f, containerWidthPx - 16f)
        val targetTop = (rawRect.top - padPx).coerceIn(0f, containerHeightPx - 16f)
        val targetRight = (rawRect.right + padPx).coerceIn(targetLeft + 16f, containerWidthPx)
        val targetBottom = (rawRect.bottom + padPx).coerceIn(targetTop + 16f, containerHeightPx)

        val animLeft by animateFloatAsState(targetLeft, tween(260), label = "spotLeft")
        val animTop by animateFloatAsState(targetTop, tween(260), label = "spotTop")
        val animRight by animateFloatAsState(targetRight, tween(260), label = "spotRight")
        val animBottom by animateFloatAsState(targetBottom, tween(260), label = "spotBottom")
        val animatedCutout = Rect(animLeft, animTop, animRight, animBottom)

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
            // Outer animated pulse aura
            val auraGrow = (2.dp + 5.dp * pulseFactor).toPx()
            drawRoundRect(
                color = spotlightAccentColor.copy(alpha = 0.25f + 0.35f * (1f - pulseFactor)),
                topLeft = Offset(animatedCutout.left - auraGrow, animatedCutout.top - auraGrow),
                size = Size(animatedCutout.width + auraGrow * 2f, animatedCutout.height + auraGrow * 2f),
                cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )
            // Crisp spotlight rim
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

        // 3. Directional arrow + Intelligent positioned explanation card
        val placement = chooseBestTooltipPlacement(
            targetRect = animatedCutout,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx
        )

        var cardWidthPx by remember { mutableIntStateOf(with(density) { 320.dp.toPx() }.roundToInt()) }
        var cardHeightPx by remember { mutableIntStateOf(with(density) { 240.dp.toPx() }.roundToInt()) }

        val marginPx = with(density) { 14.dp.toPx() }
        val gapPx = with(density) { 12.dp.toPx() }

        val desiredOffset = when (placement) {
            TooltipPlacement.BELOW_TARGET -> {
                val x = (animatedCutout.center.x - cardWidthPx * 0.5f)
                    .coerceIn(marginPx, (containerWidthPx - cardWidthPx - marginPx).coerceAtLeast(marginPx))
                val rawY = animatedCutout.bottom + gapPx
                val y = rawY.coerceIn(marginPx, (containerHeightPx - cardHeightPx - marginPx).coerceAtLeast(marginPx))
                Offset(x, y)
            }
            TooltipPlacement.ABOVE_TARGET -> {
                val x = (animatedCutout.center.x - cardWidthPx * 0.5f)
                    .coerceIn(marginPx, (containerWidthPx - cardWidthPx - marginPx).coerceAtLeast(marginPx))
                val rawY = animatedCutout.top - gapPx - cardHeightPx
                val y = rawY.coerceIn(marginPx, (containerHeightPx - cardHeightPx - marginPx).coerceAtLeast(marginPx))
                Offset(x, y)
            }
            TooltipPlacement.RIGHT_OF_TARGET -> {
                val x = (animatedCutout.right + gapPx)
                    .coerceIn(marginPx, (containerWidthPx - cardWidthPx - marginPx).coerceAtLeast(marginPx))
                val y = (animatedCutout.center.y - cardHeightPx * 0.5f)
                    .coerceIn(marginPx, (containerHeightPx - cardHeightPx - marginPx).coerceAtLeast(marginPx))
                Offset(x, y)
            }
            TooltipPlacement.LEFT_OF_TARGET -> {
                val x = (animatedCutout.left - gapPx - cardWidthPx)
                    .coerceIn(marginPx, (containerWidthPx - cardWidthPx - marginPx).coerceAtLeast(marginPx))
                val y = (animatedCutout.center.y - cardHeightPx * 0.5f)
                    .coerceIn(marginPx, (containerHeightPx - cardHeightPx - marginPx).coerceAtLeast(marginPx))
                Offset(x, y)
            }
        }

        // Visual connector line & arrow pointing from tooltip toward target center
        val cardCenter = Offset(
            desiredOffset.x + cardWidthPx * 0.5f,
            desiredOffset.y + cardHeightPx * 0.5f
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val start = when (placement) {
                TooltipPlacement.BELOW_TARGET -> Offset(
                    animatedCutout.center.x.coerceIn(desiredOffset.x + 28f, desiredOffset.x + cardWidthPx - 28f),
                    desiredOffset.y
                )
                TooltipPlacement.ABOVE_TARGET -> Offset(
                    animatedCutout.center.x.coerceIn(desiredOffset.x + 28f, desiredOffset.x + cardWidthPx - 28f),
                    desiredOffset.y + cardHeightPx
                )
                TooltipPlacement.RIGHT_OF_TARGET -> Offset(
                    desiredOffset.x,
                    animatedCutout.center.y.coerceIn(desiredOffset.y + 28f, desiredOffset.y + cardHeightPx - 28f)
                )
                TooltipPlacement.LEFT_OF_TARGET -> Offset(
                    desiredOffset.x + cardWidthPx,
                    animatedCutout.center.y.coerceIn(desiredOffset.y + 28f, desiredOffset.y + cardHeightPx - 28f)
                )
            }
            val end = when (placement) {
                TooltipPlacement.BELOW_TARGET -> Offset(animatedCutout.center.x, animatedCutout.bottom + 2.dp.toPx())
                TooltipPlacement.ABOVE_TARGET -> Offset(animatedCutout.center.x, animatedCutout.top - 2.dp.toPx())
                TooltipPlacement.RIGHT_OF_TARGET -> Offset(animatedCutout.right + 2.dp.toPx(), animatedCutout.center.y)
                TooltipPlacement.LEFT_OF_TARGET -> Offset(animatedCutout.left - 2.dp.toPx(), animatedCutout.center.y)
            }
            // Only draw pointer when card does not overlap target bounds
            val cardRect = Rect(
                desiredOffset.x,
                desiredOffset.y,
                desiredOffset.x + cardWidthPx,
                desiredOffset.y + cardHeightPx
            )
            if (!cardRect.overlaps(animatedCutout)) {
                drawLine(
                    color = spotlightAccentColor,
                    start = start,
                    end = end,
                    strokeWidth = 2.dp.toPx()
                )
                val triSize = 6.dp.toPx()
                val dir = Offset(end.x - start.x, end.y - start.y)
                val len = kotlin.math.hypot(dir.x.toDouble(), dir.y.toDouble()).toFloat().coerceAtLeast(1f)
                val ux = dir.x / len
                val uy = dir.y / len
                val px = -uy
                val py = ux
                val triangle = Path().apply {
                    moveTo(end.x, end.y)
                    lineTo(end.x - ux * triSize * 1.4f + px * triSize, end.y - uy * triSize * 1.4f + py * triSize)
                    lineTo(end.x - ux * triSize * 1.4f - px * triSize, end.y - uy * triSize * 1.4f - py * triSize)
                    close()
                }
                drawPath(triangle, color = spotlightAccentColor)
            } else {
                // Edge indicator dot inside card margin if screen is ultra-compact
                drawCircle(
                    color = spotlightAccentColor.copy(alpha = 0.2f),
                    radius = 3.dp.toPx(),
                    center = cardCenter
                )
            }
        }

        val maxCardWidth = if (isWide) 400.dp else (maxWidth - 28.dp).coerceAtLeast(260.dp)
        val maxCardHeight = if (isCompactHeight) (maxHeight - 24.dp) else (maxHeight * 0.56f).coerceAtLeast(240.dp)
        val isLast = currentIndex >= safeSteps.lastIndex
        val stepNumber = currentIndex + 1
        val total = safeSteps.size

        Box(
            modifier = Modifier
                .offset { IntOffset(desiredOffset.x.roundToInt(), desiredOffset.y.roundToInt()) }
                .widthIn(max = maxCardWidth)
                .heightIn(max = maxCardHeight)
                .onSizeChanged {
                    cardWidthPx = it.width
                    cardHeightPx = it.height
                }
        ) {
            AnimatedContent(
                targetState = currentFeature.id,
                transitionSpec = {
                    (fadeIn(tween(200)) + scaleIn(initialScale = 0.96f)) togetherWith
                        (fadeOut(tween(150)) + scaleOut(targetScale = 0.96f))
                },
                label = "walkthroughCardTransition"
            ) { _ ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = PlayerPalette.surfaceElevated,
                    border = BorderStroke(1.2.dp, PlayerPalette.accent.copy(alpha = 0.55f)),
                    shadowElevation = 14.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Top Step Counter + Progress + Cancel/Exit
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
                                    fontSize = 11.sp,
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
                                    fontSize = 10.sp,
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
                                .height(5.dp)
                                .clip(CircleShape)
                                .testTag("walkthrough_progress_bar"),
                            color = PlayerPalette.accent,
                            trackColor = PlayerPalette.trackInactive
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = currentFeature.displayName,
                                color = PlayerPalette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily,
                                modifier = Modifier.testTag("walkthrough_feature_title")
                            )
                            Text(
                                text = currentFeature.associatedControlName,
                                color = PlayerPalette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }

                        // Structured explanations: What, Where, How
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
                                    .heightIn(min = 40.dp)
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

                        // Walkthrough Navigation Bar: Previous | Skip | Next Guide / Finish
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
                                    .heightIn(min = 42.dp)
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
                                    .heightIn(min = 42.dp)
                                    .testTag("walkthrough_skip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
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
                                    .heightIn(min = 42.dp)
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

    // Top shield
    if (topH > 0.dp) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(topH)
                .then(consumeAllModifier)
        )
    }
    // Bottom shield
    if (bottomH > 0.dp) {
        Box(
            modifier = Modifier
                .offset(y = bottomTop)
                .fillMaxWidth()
                .height(bottomH)
                .then(consumeAllModifier)
        )
    }
    // Left shield beside cutout
    if (leftW > 0.dp && midH > 0.dp) {
        Box(
            modifier = Modifier
                .offset(y = midTop)
                .width(leftW)
                .height(midH)
                .then(consumeAllModifier)
        )
    }
    // Right shield beside cutout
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
                fontSize = 9.sp,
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
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = OutfitFontFamily,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "You toured $completedCount of $totalVerified verified player features" +
                        if (skippedCount > 0) " ($skippedCount skipped)." else ".",
                    color = PlayerPalette.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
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
                            fontSize = 13.sp,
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
                            fontSize = 13.sp,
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
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily
        )
        Text(
            text = label,
            color = PlayerPalette.textSecondary,
            fontSize = 10.sp,
            fontFamily = PlusJakartaFontFamily
        )
    }
}
