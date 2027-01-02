package com.prismplay.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismMotion
import com.prismplay.ui.theme.PrismTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

// =========================================================================
// 01. Animated Theme Switching — Click-Origin Radial Reveal
// =========================================================================

@Stable
class ThemeRevealController {
    private val revealEasing = CubicBezierEasing(0.22f, 0.0f, 0.12f, 1.0f)

    internal var lastRootOrigin by mutableStateOf<Offset?>(null)
        private set

    internal var lastLocalOrigin by mutableStateOf<Offset?>(null)
        private set

    internal var activeOrigin by mutableStateOf<Offset?>(null)
        private set

    internal var activeAccentColor by mutableStateOf<Color?>(null)
        private set

    internal var snapshotBitmap by mutableStateOf<ImageBitmap?>(null)
        private set

    internal var revealGeneration by mutableIntStateOf(0)
        private set

    internal var isAnimating by mutableStateOf(false)
        private set

    internal var targetMaxRadiusPx by mutableStateOf(0f)
        private set

    internal val revealProgress = Animatable(1f)

    internal var captureLayer: GraphicsLayer? = null
    internal var viewportSize: IntSize = IntSize.Zero
    internal var hostPositionInRoot: Offset = Offset.Zero

    /** Records exact root-window pointer coordinates before invoking a theme switch. */
    fun recordTapOrigin(rootOffset: Offset) {
        lastRootOrigin = rootOffset
        if (lastLocalOrigin == null) {
            lastLocalOrigin = rootOffset - hostPositionInRoot
        }
    }

    /** Records exact ThemeRevealHost-local pointer coordinates (zero offset error under scroll/transforms). */
    fun recordHostLocalOrigin(localOffset: Offset) {
        lastLocalOrigin = localOffset
        lastRootOrigin = localOffset + hostPositionInRoot
    }

    /**
     * Synchronously captures and clears the most recent tap origin in ThemeRevealHost-local
     * coordinates at click time so coroutine scheduling cannot overwrite it.
     */
    fun consumePendingOrigin(): Offset? {
        val resolved = lastLocalOrigin ?: lastRootOrigin?.let { it - hostPositionInRoot }
        lastLocalOrigin = null
        lastRootOrigin = null
        return resolved
    }

    private suspend fun awaitNextFrameIfAvailable() {
        if (coroutineContext[MonotonicFrameClock] != null) {
            withFrameNanos { }
        }
    }

    /**
     * Triggers a circular reveal expanding from [origin] (in host-local coordinates) while
     * running [applyTheme]. Rapid repeated calls increment [revealGeneration] so the
     * latest theme wins cleanly without flickering or stuck overlays.
     */
    suspend fun triggerReveal(
        origin: Offset?,
        prefersReducedMotion: Boolean,
        accentColor: Color? = null,
        applyTheme: () -> Unit
    ) {
        val resolvedOrigin = origin
            ?: consumePendingOrigin()
            ?: Offset(
                viewportSize.width * 0.5f,
                viewportSize.height * 0.5f
            )
        activeOrigin = resolvedOrigin

        val myGen = revealGeneration + 1
        revealGeneration = myGen

        if (prefersReducedMotion || viewportSize.width <= 0 || viewportSize.height <= 0) {
            isAnimating = false
            snapshotBitmap = null
            activeAccentColor = null
            revealProgress.snapTo(1f)
            applyTheme()
            return
        }

        // Compute dynamic radius to the farthest viewport corner from exact click origin.
        val maxX = max(resolvedOrigin.x, viewportSize.width.toFloat() - resolvedOrigin.x)
        val maxY = max(resolvedOrigin.y, viewportSize.height.toFloat() - resolvedOrigin.y)
        targetMaxRadiusPx = hypot(maxX.toDouble(), maxY.toDouble()).toFloat() + 16f

        val layer = captureLayer
        // If interrupting an in-progress reveal, let one clean frame record the current
        // theme into captureLayer before taking the new snapshot so we never capture
        // a stale pre-animation frame or flash an old overlay at the new origin.
        if (isAnimating) {
            isAnimating = false
            snapshotBitmap = null
            activeAccentColor = null
            awaitNextFrameIfAvailable()
            if (myGen != revealGeneration) return
        }

        val captured = if (layer != null && layer.size.width > 0 && layer.size.height > 0) {
            try {
                layer.toImageBitmap()
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }

        if (myGen != revealGeneration) return

        if (captured == null) {
            isAnimating = false
            snapshotBitmap = null
            activeAccentColor = null
            revealProgress.snapTo(1f)
            applyTheme()
            return
        }

        // Place the full-screen old-theme snapshot BEFORE changing theme state so frame 0
        // never flashes a mixed or unmasked frame.
        activeAccentColor = accentColor
        snapshotBitmap = captured
        revealProgress.snapTo(0f)
        isAnimating = true

        applyTheme()
        // Wait one frame for the incoming theme to compose and draw beneath the snapshot.
        awaitNextFrameIfAvailable()
        if (myGen != revealGeneration) return

        try {
            revealProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 480,
                    easing = revealEasing
                )
            )
        } finally {
            if (myGen == revealGeneration) {
                isAnimating = false
                snapshotBitmap = null
                activeAccentColor = null
            }
        }
    }

    internal fun clearResources(disposedLayer: GraphicsLayer?) {
        if (captureLayer === disposedLayer) {
            captureLayer = null
        }
        isAnimating = false
        snapshotBitmap = null
        activeAccentColor = null
    }
}

val LocalThemeRevealController = staticCompositionLocalOf<ThemeRevealController?> { null }

/**
 * Captures the pointer coordinate in root space on pointer down (Initial pass) without
 * consuming the event, so downstream click handlers retain normal ripple and tap behavior.
 */
private class CoordinatesHolder {
    var value: LayoutCoordinates? = null
}

fun Modifier.captureThemeRevealOrigin(
    controller: ThemeRevealController?
): Modifier = composed {
    if (controller == null) return@composed this
    val coordsHolder = remember { CoordinatesHolder() }
    this
        .onGloballyPositioned { coords ->
            coordsHolder.value = coords
        }
        .pointerInput(controller) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val coords = coordsHolder.value
                if (coords != null && coords.isAttached) {
                    controller.recordTapOrigin(coords.localToRoot(down.position))
                }
            }
        }
}

@Composable
fun ThemeRevealHost(
    controller: ThemeRevealController,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val graphicsLayer = rememberGraphicsLayer()
    controller.captureLayer = graphicsLayer
    DisposableEffect(controller, graphicsLayer) {
        onDispose {
            controller.clearResources(graphicsLayer)
        }
    }
    val clipPath = remember { Path() }
    val density = LocalDensity.current
    val ringStrokePx = remember(density) { with(density) { 2.dp.toPx() } }
    val haloStrokePx = remember(density) { with(density) { 10.dp.toPx() } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                controller.viewportSize = coords.size
                controller.hostPositionInRoot = coords.positionInRoot()
            }
            .pointerInput(controller) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    controller.recordHostLocalOrigin(down.position)
                }
            }
            .drawWithContent {
                val bitmap = controller.snapshotBitmap
                val origin = controller.activeOrigin
                val showOverlay = controller.isAnimating && bitmap != null && origin != null

                if (showOverlay) {
                    // Draw live new theme directly without re-recording the full-screen
                    // captureLayer (and any RenderEffect blurs) on every animation frame.
                    this@drawWithContent.drawContent()

                    val progress = controller.revealProgress.value.coerceIn(0f, 1f)
                    val radius = (controller.targetMaxRadiusPx * progress).coerceAtLeast(0.5f)
                    clipPath.reset()
                    clipPath.addOval(
                        Rect(
                            left = origin.x - radius,
                            top = origin.y - radius,
                            right = origin.x + radius,
                            bottom = origin.y + radius
                        )
                    )
                    clipPath(clipPath, clipOp = ClipOp.Difference) {
                        drawImage(
                            image = bitmap,
                            srcSize = IntSize(bitmap.width, bitmap.height),
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            filterQuality = FilterQuality.Low
                        )
                    }

                    // Subtle accent-tinted leading ring so transitions between similar
                    // dark-to-dark or light-to-light themes read cleanly from the tap spot.
                    val accent = controller.activeAccentColor
                    if (accent != null && progress > 0.005f && progress < 0.995f) {
                        val fadeInFactor = (progress / 0.08f).coerceIn(0f, 1f)
                        val fadeOutFactor = (1f - progress).coerceIn(0f, 1f)
                        val edgeAlpha = fadeInFactor * fadeOutFactor
                        drawCircle(
                            color = accent.copy(alpha = 0.16f * edgeAlpha),
                            radius = radius,
                            center = origin,
                            style = Stroke(width = haloStrokePx)
                        )
                        drawCircle(
                            color = accent.copy(alpha = 0.52f * edgeAlpha),
                            radius = radius,
                            center = origin,
                            style = Stroke(width = ringStrokePx)
                        )
                    }
                } else {
                    graphicsLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(graphicsLayer)
                }
            }
            .testTag("theme_reveal_host")
    ) {
        content()
    }
}

// =========================================================================
// 02. Connected Progress Indicator
// =========================================================================

sealed interface ConnectedProgressState {
    data object Idle : ConnectedProgressState
    data class Loading(val progress: Float? = null) : ConnectedProgressState
    data object Success : ConnectedProgressState
    data object Failure : ConnectedProgressState
}

@Composable
fun PrismConnectedProgressBar(
    state: ConnectedProgressState,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val reducedMotion = PrismTheme.prefersReducedMotion
    val visible = state !is ConnectedProgressState.Idle

    val targetColor = when (state) {
        ConnectedProgressState.Success -> colors.success
        ConnectedProgressState.Failure -> colors.danger
        else -> colors.accent
    }
    val barColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(PrismMotion.duration(PrismMotion.StandardMs, reducedMotion)),
        label = "connected_progress_color"
    )
    val determinateTarget = when (state) {
        is ConnectedProgressState.Loading -> state.progress?.coerceIn(0f, 1f)
        ConnectedProgressState.Success,
        ConnectedProgressState.Failure -> 1f
        ConnectedProgressState.Idle -> 0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = determinateTarget ?: 0f,
        animationSpec = tween(
            durationMillis = PrismMotion.duration(PrismMotion.EmphasizedMs, reducedMotion),
            easing = FastOutSlowInEasing
        ),
        label = "connected_progress_value"
    )

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))) +
            fadeIn(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))),
        exit = shrinkVertically(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))) +
            fadeOut(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))),
        modifier = modifier
    ) {
        if (state is ConnectedProgressState.Loading && state.progress == null) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = barColor,
                trackColor = colors.surfaceContainer
            )
        } else {
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = barColor,
                trackColor = colors.surfaceContainer
            )
        }
    }
}

// =========================================================================
// 05. Elastic Overscroll (Subtle, GPU-only translationY, nested-safe)
// =========================================================================

fun Modifier.prismElasticOverscroll(
    maxPullDp: Float = 28f
): Modifier = composed {
    val reducedMotion = PrismTheme.prefersReducedMotion
    if (reducedMotion) return@composed this
    val density = LocalDensity.current
    val maxPullPx = remember(density, maxPullDp) { with(density) { maxPullDp.dp.toPx() } }
    val offsetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val connection = remember(maxPullPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val current = offsetY.value
                if (source == NestedScrollSource.UserInput && current != 0f) {
                    val pullsBack = (current > 0f && available.y < 0f) || (current < 0f && available.y > 0f)
                    if (pullsBack) {
                        val next = if (current > 0f) {
                            (current + available.y).coerceAtLeast(0f)
                        } else {
                            (current + available.y).coerceAtMost(0f)
                        }
                        val consumedY = next - current
                        scope.launch { offsetY.snapTo(next) }
                        return Offset(0f, consumedY)
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) {
                    val current = offsetY.value
                    val damping = 0.24f * (1f - (abs(current) / maxPullPx).coerceIn(0f, 0.85f))
                    val next = (current + available.y * damping).coerceIn(-maxPullPx, maxPullPx)
                    scope.launch { offsetY.snapTo(next) }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (offsetY.value != 0f) {
                    offsetY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.72f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
                return Velocity.Zero
            }
        }
    }

    this
        .nestedScroll(connection)
        .graphicsLayer { translationY = offsetY.value }
}

// =========================================================================
// 06. Swipe-to-Action Row (RTL-aware, vertical-scroll safe, accessible)
// =========================================================================

@Composable
fun PrismSwipeToActionRow(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    endActionsWidthDp: Float = 112f,
    accessibilityActions: List<CustomAccessibilityAction> = emptyList(),
    backgroundActions: @Composable BoxScope.(close: () -> Unit) -> Unit,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val reducedMotion = PrismTheme.prefersReducedMotion
    val revealPx = remember(density, endActionsWidthDp) { with(density) { endActionsWidthDp.dp.toPx() } }
    val dirSign = if (layoutDirection == LayoutDirection.Rtl) 1f else -1f
    val offsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(enabled) {
        if (!enabled && offsetX.value != 0f) {
            offsetX.snapTo(0f)
        }
    }

    val closeRow: () -> Unit = remember(scope, reducedMotion) {
        {
            scope.launch {
                if (reducedMotion) {
                    offsetX.snapTo(0f)
                } else {
                    offsetX.animateTo(
                        0f,
                        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
                    )
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(
                if (accessibilityActions.isNotEmpty()) {
                    Modifier.semantics {
                        customActions = accessibilityActions
                    }
                } else Modifier
            )
    ) {
        if (abs(offsetX.value) > 1f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .align(Alignment.CenterEnd),
                contentAlignment = Alignment.CenterEnd
            ) {
                backgroundActions(closeRow)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .then(
                    if (enabled) {
                        Modifier.pointerInput(revealPx, dirSign, reducedMotion) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, dragAmount ->
                                    val target = offsetX.value + dragAmount
                                    val clamped = if (dirSign < 0f) {
                                        target.coerceIn(-revealPx * 1.12f, 0f)
                                    } else {
                                        target.coerceIn(0f, revealPx * 1.12f)
                                    }
                                    if (abs(clamped - offsetX.value) > 0.1f) {
                                        change.consume()
                                        scope.launch { offsetX.snapTo(clamped) }
                                    }
                                },
                                onDragEnd = {
                                    val shouldOpen = abs(offsetX.value) >= revealPx * 0.45f
                                    val target = if (shouldOpen) dirSign * revealPx else 0f
                                    scope.launch {
                                        if (reducedMotion) {
                                            offsetX.snapTo(target)
                                        } else {
                                            offsetX.animateTo(
                                                target,
                                                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
                                            )
                                        }
                                    }
                                },
                                onDragCancel = { closeRow() }
                            )
                        }
                    } else Modifier
                )
        ) {
            content()
        }
    }
}

// =========================================================================
// 07. Hold-to-Confirm Button (Destructive actions, accessible fallback)
// =========================================================================

@Composable
fun PrismHoldToConfirmButton(
    text: String,
    holdingText: String = "Keep holding…",
    holdDurationMs: Int = 900,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = PrismTheme.colors
    val haptics = LocalHapticFeedback.current
    val reducedMotion = PrismTheme.prefersReducedMotion
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var isHolding by remember { mutableStateOf(false) }
    var hasConfirmed by remember { mutableStateOf(false) }

    val triggerConfirmOnce: () -> Unit = {
        if (!hasConfirmed && enabled) {
            hasConfirmed = true
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onConfirm()
        }
    }

    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .semantics {
                role = Role.Button
                // Accessible alternative for keyboard / screen-reader users without holding
                onClick(label = text) {
                    if (enabled) {
                        triggerConfirmOnce()
                        true
                    } else false
                }
            }
            .pointerInput(enabled, holdDurationMs, reducedMotion) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (hasConfirmed) return@awaitEachGesture
                    isHolding = true
                    val job = scope.launch {
                        progress.snapTo(0f)
                        val duration = if (reducedMotion) 250 else holdDurationMs
                        progress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
                        )
                        if (isHolding) {
                            triggerConfirmOnce()
                        }
                    }
                    // Wait until pointer release or cancel
                    do {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                    } while (anyPressed)
                    isHolding = false
                    job.cancel()
                    if (!hasConfirmed) {
                        scope.launch {
                            progress.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))
                            )
                        }
                    }
                }
            },
        shape = shape,
        color = colors.dangerSoft,
        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            contentAlignment = Alignment.Center
        ) {
            // Smooth GPU progress fill start-to-end (RTL-aware)
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = progress.value
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (isRtl) 1f else 0f, 0.5f)
                    }
                    .background(colors.danger)
            )
            Text(
                text = if (isHolding && progress.value < 1f) holdingText else text,
                color = if (progress.value > 0.52f) colors.onAccent else colors.danger,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}

// =========================================================================
// 09. Lightweight Particle Burst Feedback (Meaningful success actions only)
// =========================================================================

@Stable
class ParticleBurstController {
    internal var burstTrigger by mutableIntStateOf(0)
        private set

    fun trigger() {
        burstTrigger += 1
    }
}

private data class BurstParticle(
    val angleRad: Float,
    val speedPx: Float,
    val radiusPx: Float,
    val colorIndex: Int
)

@Composable
fun PrismParticleBurstOverlay(
    controller: ParticleBurstController,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val reducedMotion = PrismTheme.prefersReducedMotion
    val density = LocalDensity.current
    val palette = remember(colors) {
        listOf(colors.accent, colors.secondaryAccent, colors.success, colors.warning)
    }
    val progress = remember { Animatable(1f) }
    var active by remember { mutableStateOf(false) }

    val particles = remember(density) {
        val count = 16
        List(count) { i ->
            val baseAngle = (i.toFloat() / count) * (Math.PI * 2.0).toFloat()
            val speedDp = 64f + ((i * 29) % 48)
            val radiusDp = 2.5f + ((i * 13) % 3) * 0.8f
            BurstParticle(
                angleRad = baseAngle,
                speedPx = with(density) { speedDp.dp.toPx() },
                radiusPx = with(density) { radiusDp.dp.toPx() },
                colorIndex = i % 4
            )
        }
    }

    val trigger = controller.burstTrigger
    LaunchedEffect(trigger, reducedMotion) {
        if (trigger == 0 || reducedMotion) return@LaunchedEffect
        active = true
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
        )
        active = false
    }

    if (active && !reducedMotion) {
        Canvas(
            modifier = modifier
                .fillMaxSize()
                .testTag("particle_burst_overlay")
        ) {
            val t = progress.value
            val alpha = (1f - t).coerceIn(0f, 1f)
            val cx = size.width * 0.5f
            val cy = size.height * 0.22f
            val gravity = t * t * 38.dp.toPx()
            particles.forEach { p ->
                val dist = p.speedPx * t
                val x = cx + cos(p.angleRad) * dist
                val y = cy + sin(p.angleRad) * dist + gravity
                drawCircle(
                    color = palette[p.colorIndex].copy(alpha = alpha),
                    radius = p.radiusPx * (1f - t * 0.35f),
                    center = Offset(x, y)
                )
            }
        }
    }
}
