package com.prismplay.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.prismplay.R
import com.prismplay.data.preferences.PipSubtitleStyle
import com.prismplay.player.ApexPlayerManager
import com.prismplay.player.PipPlaybackProgressIndicator
import com.prismplay.player.PipSubtitleOverlayHost
import com.prismplay.player.PlayerUiState
import com.prismplay.player.configurePlayerViewSubtitles
import com.prismplay.player.formatDuration
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

data class PipFloatingPosition(
    val relativeX: Float = 1f,
    val relativeY: Float = 1f,
    val hasCustomPosition: Boolean = false
)

internal data class PipCoordinateBounds(
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float
) {
    fun clamp(x: Float, y: Float): Pair<Float, Float> {
        val safeMaxX = maxX.coerceAtLeast(minX)
        val safeMaxY = maxY.coerceAtLeast(minY)
        return x.coerceIn(minX, safeMaxX) to y.coerceIn(minY, safeMaxY)
    }

    fun toRelative(x: Float, y: Float): Pair<Float, Float> {
        val (clampedX, clampedY) = clamp(x, y)
        val spanX = maxX - minX
        val spanY = maxY - minY
        val relX = if (spanX > 0.5f) ((clampedX - minX) / spanX).coerceIn(0f, 1f) else 1f
        val relY = if (spanY > 0.5f) ((clampedY - minY) / spanY).coerceIn(0f, 1f) else 1f
        return relX to relY
    }

    fun fromRelative(relX: Float, relY: Float): Pair<Float, Float> {
        val safeMaxX = maxX.coerceAtLeast(minX)
        val safeMaxY = maxY.coerceAtLeast(minY)
        val x = minX + relX.coerceIn(0f, 1f) * (safeMaxX - minX)
        val y = minY + relY.coerceIn(0f, 1f) * (safeMaxY - minY)
        return clamp(x, y)
    }
}

internal fun resolvePipPositionAfterBoundsChange(
    currentX: Float,
    currentY: Float,
    savedRelX: Float,
    savedRelY: Float,
    hasCustomPosition: Boolean,
    containerSizeChanged: Boolean,
    bounds: PipCoordinateBounds
): Pair<Float, Float> = when {
    !hasCustomPosition -> bounds.fromRelative(1f, 1f)
    containerSizeChanged -> bounds.fromRelative(savedRelX, savedRelY)
    else -> bounds.clamp(currentX, currentY)
}

enum class PipWindowSizePreset {
    COMPACT,
    EXPANDED;

    fun toggled(): PipWindowSizePreset = if (this == COMPACT) EXPANDED else COMPACT
}

internal fun calculatePipWindowDimensions(
    containerWidth: Dp,
    containerHeight: Dp,
    aspectRatio: Float,
    sizePreset: PipWindowSizePreset
): Pair<Dp, Dp> {
    val safeAspect = aspectRatio.coerceIn(0.75f, 2.4f)
    val isLandscape = containerWidth > containerHeight
    if (isLandscape) {
        val maxHeight = (containerHeight * if (sizePreset == PipWindowSizePreset.EXPANDED) 0.56f else 0.44f)
            .coerceAtLeast(112.dp)
        val maxWidth = (containerWidth * if (sizePreset == PipWindowSizePreset.EXPANDED) 0.44f else 0.34f)
            .coerceIn(192.dp, 340.dp)
        val preferredWidth = if (sizePreset == PipWindowSizePreset.EXPANDED) 300.dp else 232.dp
        val clampedWidth = minOf(preferredWidth, maxWidth)
        val rawHeight = clampedWidth / safeAspect
        return if (rawHeight > maxHeight) {
            val fittedHeight = maxHeight
            val fittedWidth = (fittedHeight * safeAspect).coerceIn(180.dp, maxWidth)
            fittedWidth to fittedHeight
        } else {
            clampedWidth to rawHeight
        }
    } else {
        val maxWidth = (containerWidth - 28.dp).coerceAtLeast(180.dp)
        val maxHeight = (containerHeight * if (sizePreset == PipWindowSizePreset.EXPANDED) 0.42f else 0.32f)
            .coerceAtLeast(120.dp)
        val preferredWidth = if (sizePreset == PipWindowSizePreset.EXPANDED) 304.dp else 232.dp
        val clampedWidth = minOf(preferredWidth, maxWidth)
        val rawHeight = clampedWidth / safeAspect
        return if (rawHeight > maxHeight) {
            val fittedHeight = maxHeight
            val fittedWidth = (fittedHeight * safeAspect).coerceIn(180.dp, maxWidth)
            fittedWidth to fittedHeight
        } else {
            clampedWidth to rawHeight
        }
    }
}

/**
 * Interactive, free-position in-app floating Picture-in-Picture window.
 * Supports smooth boundary-clamped dragging across the entire usable screen area without corner
 * snapping, compact/expanded size toggle, 10-second seek controls & double-tap seeking,
 * and automatic position preservation across navigation and orientation changes.
 */
@OptIn(UnstableApi::class)
@Composable
fun InAppFloatingPipWindow(
    playerManager: ApexPlayerManager,
    state: PlayerUiState,
    bottomClearance: Dp,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    pipSubtitleStyle: PipSubtitleStyle = PipSubtitleStyle.DEFAULT,
    nightModeDimAlpha: Float = 0f,
    initialPosition: PipFloatingPosition = PipFloatingPosition(),
    onPositionChanged: ((PipFloatingPosition) -> Unit)? = null,
    onVideoBoundsChanged: ((Rect) -> Unit)? = null,
    onSeekBy: ((Long) -> Unit)? = null,
    onPlayPause: (() -> Unit)? = null,
    renderVideoSurface: Boolean = true,
    onOpenQueueHub: (() -> Unit)? = null,
    suppressChrome: Boolean = false,
    initialShowControls: Boolean = true
) {
    var showControls by remember(initialShowControls) { mutableStateOf(initialShowControls && !suppressChrome) }
    var userInteractedAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var savedRelX by rememberSaveable { mutableFloatStateOf(initialPosition.relativeX) }
    var savedRelY by rememberSaveable { mutableFloatStateOf(initialPosition.relativeY) }
    var hasCustomPosition by rememberSaveable { mutableStateOf(initialPosition.hasCustomPosition) }
    var sizePreset by rememberSaveable { mutableStateOf(PipWindowSizePreset.COMPACT) }
    var seekFeedbackLabel by remember { mutableStateOf<String?>(null) }
    var seekFeedbackToken by remember { mutableLongStateOf(0L) }
    var isDragging by remember { mutableStateOf(false) }
    var lastContainerRect by remember { mutableStateOf<Rect?>(null) }
    val latestOnVideoBoundsChanged by rememberUpdatedState(onVideoBoundsChanged)
    LaunchedEffect(state.videoWidthPx, state.videoHeightPx, lastContainerRect) {
        val rect = lastContainerRect ?: return@LaunchedEffect
        val callback = latestOnVideoBoundsChanged ?: return@LaunchedEffect
        if (!rect.isEmpty) {
            callback(
                com.prismplay.computeFittedVideoRectInWindow(
                    containerRect = rect,
                    videoWidthPx = state.videoWidthPx,
                    videoHeightPx = state.videoHeightPx,
                    fitContent = true
                )
            )
        }
    }

    val performPlayPause: () -> Unit = {
        if (onPlayPause != null) {
            onPlayPause()
        } else {
            playerManager.togglePlayPause()
        }
        userInteractedAt = System.currentTimeMillis()
    }

    val performSeekBy: (Long) -> Unit = { deltaMs ->
        if (!state.isLiveStream) {
            if (onSeekBy != null) {
                onSeekBy(deltaMs)
            } else {
                playerManager.seekBy(deltaMs)
            }
            seekFeedbackLabel = if (deltaMs < 0L) "« 10s" else "10s »"
            seekFeedbackToken = System.currentTimeMillis()
            userInteractedAt = System.currentTimeMillis()
        }
    }

    LaunchedEffect(suppressChrome) {
        if (suppressChrome) {
            showControls = false
            seekFeedbackLabel = null
        }
    }

    // Auto-hide controls after 3 seconds
    LaunchedEffect(showControls, userInteractedAt, state.isPlaying, isDragging, suppressChrome) {
        if (showControls && state.isPlaying && !isDragging && !suppressChrome) {
            delay(3000L)
            showControls = false
        }
    }

    // Auto-clear transient seek feedback pill
    LaunchedEffect(seekFeedbackToken) {
        if (seekFeedbackLabel != null) {
            delay(850L)
            seekFeedbackLabel = null
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val screenWidthPx = with(density) { maxWidth.toPx() }
        val screenHeightPx = with(density) { maxHeight.toPx() }
        val bottomClearancePx = with(density) { bottomClearance.toPx() }

        val rawAspectRatio = if (state.videoWidthPx > 0 && state.videoHeightPx > 0) {
            state.videoWidthPx.toFloat() / state.videoHeightPx.toFloat()
        } else {
            1.777f
        }
        val (targetWidthDp, targetHeightDp) = calculatePipWindowDimensions(
            containerWidth = maxWidth,
            containerHeight = maxHeight,
            aspectRatio = rawAspectRatio,
            sizePreset = sizePreset
        )

        val windowWidthDp by animateDpAsState(
            targetValue = targetWidthDp,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "pipWindowWidth"
        )
        val windowHeightDp by animateDpAsState(
            targetValue = targetHeightDp,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "pipWindowHeight"
        )

        val targetWidthPx = with(density) { targetWidthDp.toPx() }
        val targetHeightPx = with(density) { targetHeightDp.toPx() }

        val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
        val layoutDirection = LocalLayoutDirection.current
        val edgeMarginDp = 8.dp
        val leftInsetPx = with(density) { maxOf(edgeMarginDp, safeInsets.calculateLeftPadding(layoutDirection)).toPx() }
        val rightInsetPx = with(density) { maxOf(edgeMarginDp, safeInsets.calculateRightPadding(layoutDirection)).toPx() }
        val topInsetPx = with(density) {
            val fallbackTop = if (maxWidth > maxHeight) 12.dp else 24.dp
            maxOf(fallbackTop, safeInsets.calculateTopPadding() + 6.dp).toPx()
        }
        val bottomInsetPx = with(density) {
            maxOf(bottomClearance + edgeMarginDp, safeInsets.calculateBottomPadding() + edgeMarginDp).toPx()
        }

        val minXPx = leftInsetPx
        val maxXPx = (screenWidthPx - targetWidthPx - rightInsetPx).coerceAtLeast(minXPx)
        val minYPx = topInsetPx
        val maxYPx = (screenHeightPx - targetHeightPx - bottomInsetPx).coerceAtLeast(minYPx)
        val coordinateBounds = PipCoordinateBounds(
            minX = minXPx,
            maxX = maxXPx,
            minY = minYPx,
            maxY = maxYPx
        )

        val initialCoords = remember { coordinateBounds.fromRelative(savedRelX, savedRelY) }
        var offsetXPx by remember { mutableFloatStateOf(initialCoords.first) }
        var offsetYPx by remember { mutableFloatStateOf(initialCoords.second) }
        var lastLayoutWidthPx by remember { mutableFloatStateOf(screenWidthPx) }
        var lastLayoutHeightPx by remember { mutableFloatStateOf(screenHeightPx) }
        var hasInitializedOffset by remember { mutableStateOf(false) }

        LaunchedEffect(isDragging, coordinateBounds, screenWidthPx, screenHeightPx) {
            if (isDragging) return@LaunchedEffect
            if (!hasInitializedOffset) {
                val (initX, initY) = coordinateBounds.fromRelative(savedRelX, savedRelY)
                offsetXPx = initX
                offsetYPx = initY
                lastLayoutWidthPx = screenWidthPx
                lastLayoutHeightPx = screenHeightPx
                hasInitializedOffset = true
                return@LaunchedEffect
            }

            val containerSizeChanged =
                abs(lastLayoutWidthPx - screenWidthPx) > 1f ||
                    abs(lastLayoutHeightPx - screenHeightPx) > 1f

            val (goalX, goalY) = resolvePipPositionAfterBoundsChange(
                currentX = offsetXPx,
                currentY = offsetYPx,
                savedRelX = savedRelX,
                savedRelY = savedRelY,
                hasCustomPosition = hasCustomPosition,
                containerSizeChanged = containerSizeChanged,
                bounds = coordinateBounds
            )

            if (containerSizeChanged) {
                lastLayoutWidthPx = screenWidthPx
                lastLayoutHeightPx = screenHeightPx
                offsetXPx = goalX
                offsetYPx = goalY
            } else {
                val settleSpec = spring<Float>(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
                val deltaX = abs(goalX - offsetXPx)
                val deltaY = abs(goalY - offsetYPx)
                if (deltaX > 0.5f) {
                    launch {
                        animate(
                            initialValue = offsetXPx,
                            targetValue = goalX,
                            animationSpec = settleSpec
                        ) { value, _ ->
                            if (!isDragging) offsetXPx = value
                        }
                    }
                } else {
                    offsetXPx = goalX
                }
                if (deltaY > 0.5f) {
                    launch {
                        animate(
                            initialValue = offsetYPx,
                            targetValue = goalY,
                            animationSpec = settleSpec
                        ) { value, _ ->
                            if (!isDragging) offsetYPx = value
                        }
                    }
                } else {
                    offsetYPx = goalY
                }
            }
        }

        val latestBounds by rememberUpdatedState(coordinateBounds)
        val latestOnPositionChanged by rememberUpdatedState(onPositionChanged)

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = offsetXPx.roundToInt(),
                        y = offsetYPx.roundToInt()
                    )
                }
                .size(width = windowWidthDp, height = windowHeightDp)
                .then(
                    if (suppressChrome) {
                        Modifier
                    } else {
                        Modifier
                            .shadow(elevation = 16.dp, shape = RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp))
                    }
                )
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            showControls = true
                            userInteractedAt = System.currentTimeMillis()
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val (clampedX, clampedY) = latestBounds.clamp(
                                x = offsetXPx + dragAmount.x,
                                y = offsetYPx + dragAmount.y
                            )
                            offsetXPx = clampedX
                            offsetYPx = clampedY
                            userInteractedAt = System.currentTimeMillis()
                        },
                        onDragEnd = {
                            val bounds = latestBounds
                            val (clampedX, clampedY) = bounds.clamp(offsetXPx, offsetYPx)
                            offsetXPx = clampedX
                            offsetYPx = clampedY
                            val (relX, relY) = bounds.toRelative(clampedX, clampedY)
                            savedRelX = relX
                            savedRelY = relY
                            hasCustomPosition = true
                            isDragging = false
                            latestOnPositionChanged?.invoke(
                                PipFloatingPosition(
                                    relativeX = relX,
                                    relativeY = relY,
                                    hasCustomPosition = true
                                )
                            )
                        },
                        onDragCancel = {
                            val bounds = latestBounds
                            val (clampedX, clampedY) = bounds.clamp(offsetXPx, offsetYPx)
                            offsetXPx = clampedX
                            offsetYPx = clampedY
                            val (relX, relY) = bounds.toRelative(clampedX, clampedY)
                            savedRelX = relX
                            savedRelY = relY
                            hasCustomPosition = true
                            isDragging = false
                            latestOnPositionChanged?.invoke(
                                PipFloatingPosition(
                                    relativeX = relX,
                                    relativeY = relY,
                                    hasCustomPosition = true
                                )
                            )
                        }
                    )
                }
                .pointerInput(state.isLiveStream) {
                    detectTapGestures(
                        onTap = {
                            showControls = !showControls
                            userInteractedAt = System.currentTimeMillis()
                        },
                        onDoubleTap = { tapOffset ->
                            val currentWidthPx = size.width.toFloat()
                            if (!state.isLiveStream) {
                                val deltaMs = if (tapOffset.x < currentWidthPx * 0.5f) -10_000L else 10_000L
                                performSeekBy(deltaMs)
                                showControls = true
                            } else {
                                performPlayPause()
                            }
                        }
                    )
                }
                .onGloballyPositioned { coordinates ->
                    if (onVideoBoundsChanged != null) {
                        val bounds = coordinates.boundsInWindow()
                        if (bounds.width > 0f && bounds.height > 0f) {
                            val containerRect = Rect(
                                bounds.left.roundToInt(),
                                bounds.top.roundToInt(),
                                bounds.right.roundToInt(),
                                bounds.bottom.roundToInt()
                            )
                            lastContainerRect = containerRect
                            onVideoBoundsChanged(
                                com.prismplay.computeFittedVideoRectInWindow(
                                    containerRect = containerRect,
                                    videoWidthPx = state.videoWidthPx,
                                    videoHeightPx = state.videoHeightPx,
                                    fitContent = true
                                )
                            )
                        }
                    }
                }
                .testTag("in_app_pip_window")
        ) {
            if (renderVideoSurface) {
                val isDrmProtected = state.stats.drmStatus != "None" &&
                    state.stats.drmStatus.isNotBlank() &&
                    state.stats.drmStatus != "N/A"
                androidx.compose.runtime.key(isDrmProtected) {
                    AndroidView(
                        factory = { ctx ->
                            val createdView = if (!isDrmProtected) {
                                runCatching {
                                    LayoutInflater.from(ctx).inflate(
                                        R.layout.prism_texture_player_view,
                                        null,
                                        false
                                    ) as? PlayerView
                                }.getOrNull() ?: PlayerView(ctx)
                            } else {
                                PlayerView(ctx)
                            }
                            createdView.apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                useController = false
                                isClickable = false
                                isFocusable = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                setShutterBackgroundColor(if (isDrmProtected) AndroidColor.BLACK else AndroidColor.TRANSPARENT)
                                player = playerManager.player
                                configurePlayerViewSubtitles(
                                    subtitleView = subtitleView,
                                    isInPiP = true,
                                    hasBitmapOnlyCues = state.hasBitmapSubtitleCues && state.currentSubtitleText.isBlank(),
                                    pipStyle = pipSubtitleStyle,
                                    context = ctx,
                                    useComposeOverlayInPiP = state.currentSubtitleText.isNotBlank()
                                )
                            }
                        },
                        update = { pv ->
                            if (pv.player != playerManager.player) {
                                pv.player = playerManager.player
                            }
                            pv.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            pv.setShutterBackgroundColor(if (isDrmProtected) AndroidColor.BLACK else AndroidColor.TRANSPARENT)
                            configurePlayerViewSubtitles(
                                subtitleView = pv.subtitleView,
                                isInPiP = true,
                                hasBitmapOnlyCues = state.hasBitmapSubtitleCues && state.currentSubtitleText.isBlank(),
                                pipStyle = pipSubtitleStyle,
                                context = pv.context,
                                useComposeOverlayInPiP = state.currentSubtitleText.isNotBlank()
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Independent Night Mode low-brightness dimming in floating PiP (beneath subtitles & controls)
            val effectiveDimAlpha = if (!state.isAudioOnlyMode) {
                nightModeDimAlpha.coerceIn(0f, com.prismplay.player.VideoEnhancementEngine.MAX_NIGHT_MODE_REDUCTION)
            } else {
                0f
            }
            if (effectiveDimAlpha > 0.001f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = effectiveDimAlpha))
                        .testTag("in_app_pip_night_mode_dim")
                )
            }

            // Independent PiP Subtitles (active even when floating window controls auto-hide)
            if (state.currentSubtitleText.isNotBlank()) {
                PipSubtitleOverlayHost(
                    text = state.currentSubtitleText,
                    styledText = state.currentSubtitleStyledText,
                    pipStyle = pipSubtitleStyle
                )
            }

            // Slim non-interactive PiP playback progress indicator
            if (!suppressChrome) {
                PipPlaybackProgressIndicator(
                    positionMs = state.currentPositionMs,
                    durationMs = state.durationMs,
                    isLiveStream = state.isLiveStream,
                    isPlaying = state.isPlaying,
                    isBuffering = state.isBuffering,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                )
            }

            // Sleek Outer Border (hidden during system PiP transition for clean video morph)
            if (!suppressChrome) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.5.dp, PlayerPalette.accent.copy(alpha = 0.55f))
                ) {}
            }

            // Transient seek feedback badge (double-tap or seek button)
            AnimatedVisibility(
                visible = !suppressChrome && seekFeedbackLabel != null,
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.9f),
                exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.9f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(PlayerPalette.accent.copy(alpha = 0.92f))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                        .testTag("in_app_pip_seek_feedback")
                ) {
                    Text(
                        text = seekFeedbackLabel.orEmpty(),
                        color = Color.Black,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }

            // Controls Overlay (removed immediately when suppressChrome is active so OS PiP morph is pure video)
            if (!suppressChrome) {
                AnimatedVisibility(
                    visible = showControls,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.96f, animationSpec = tween(180)),
                    exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.96f, animationSpec = tween(220)),
                    modifier = Modifier.fillMaxSize()
                ) {
                val isCompactWindow = sizePreset == PipWindowSizePreset.COMPACT || windowHeightDp < 145.dp
                val topBtnVisualSize = if (isCompactWindow) 26.dp else 30.dp
                val topBtnIconSize = if (isCompactWindow) 13.dp else 15.dp
                val playBtnSize = if (isCompactWindow) 32.dp else 38.dp
                val playIconSize = if (isCompactWindow) 16.dp else 20.dp
                val seekBtnVisualSize = if (isCompactWindow) 26.dp else 32.dp
                val seekBtnIconSize = if (isCompactWindow) 14.dp else 18.dp

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.76f),
                                    Color.Black.copy(alpha = 0.28f),
                                    Color.Black.copy(alpha = 0.84f)
                                )
                            )
                        )
                ) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = if (isCompactWindow) 4.dp else 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top Bar: Expand (Left) | Queue + Resize + Close (Right)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PipControlIconButton(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_open_in_full),
                                contentDescription = "Expand to fullscreen player",
                                visualSize = topBtnVisualSize,
                                iconSize = topBtnIconSize,
                                onClick = onExpand,
                                testTag = "in_app_pip_expand"
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (windowWidthDp < 210.dp) 0.dp else 2.dp)
                            ) {
                                if (onOpenQueueHub != null) {
                                    PipControlIconButton(
                                        icon = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                                        contentDescription = "Open PiP & background queue hub",
                                        visualSize = topBtnVisualSize,
                                        iconSize = topBtnIconSize,
                                        onClick = {
                                            onOpenQueueHub()
                                            userInteractedAt = System.currentTimeMillis()
                                        },
                                        testTag = "in_app_pip_queue_hub"
                                    )
                                }

                                PipControlIconButton(
                                    icon = if (sizePreset == PipWindowSizePreset.COMPACT) {
                                        ImageVector.vectorResource(R.drawable.ic_m_zoom_in)
                                    } else {
                                        ImageVector.vectorResource(R.drawable.ic_m_zoom_out_map)
                                    },
                                    contentDescription = if (sizePreset == PipWindowSizePreset.COMPACT) {
                                        "Expand floating window size"
                                    } else {
                                        "Shrink floating window size"
                                    },
                                    visualSize = topBtnVisualSize,
                                    iconSize = topBtnIconSize,
                                    onClick = {
                                        sizePreset = sizePreset.toggled()
                                        userInteractedAt = System.currentTimeMillis()
                                    },
                                    testTag = "in_app_pip_resize"
                                )

                                PipControlIconButton(
                                    icon = Icons.Default.Close,
                                    contentDescription = "Close floating player",
                                    visualSize = topBtnVisualSize,
                                    iconSize = topBtnIconSize,
                                    onClick = onClose,
                                    testTag = "in_app_pip_close"
                                )
                            }
                        }

                        // Center Transport Row: [-10s] [Play/Pause] [+10s]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = if (isCompactWindow) 2.dp else 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(if (isCompactWindow) 8.dp else 12.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!state.isLiveStream) {
                                PipControlIconButton(
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_replay10),
                                    contentDescription = "Seek backward 10 seconds",
                                    containerColor = Color.Black.copy(alpha = 0.62f),
                                    visualSize = seekBtnVisualSize,
                                    iconSize = seekBtnIconSize,
                                    onClick = { performSeekBy(-10_000L) },
                                    testTag = "in_app_pip_seek_back"
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(playBtnSize)
                                    .clip(CircleShape)
                                    .background(PlayerPalette.accent.copy(alpha = 0.94f))
                                    .semantics {
                                        contentDescription = if (state.isPlaying) "Pause" else "Play"
                                    }
                                    .clickable { performPlayPause() }
                                    .testTag("in_app_pip_play_pause"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) {
                                        ImageVector.vectorResource(R.drawable.ic_m_pause)
                                    } else {
                                        Icons.Default.PlayArrow
                                    },
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(playIconSize)
                                )
                            }

                            if (!state.isLiveStream) {
                                PipControlIconButton(
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_forward10),
                                    contentDescription = "Seek forward 10 seconds",
                                    containerColor = Color.Black.copy(alpha = 0.62f),
                                    visualSize = seekBtnVisualSize,
                                    iconSize = seekBtnIconSize,
                                    onClick = { performSeekBy(10_000L) },
                                    testTag = "in_app_pip_seek_forward"
                                )
                            }
                        }

                        // Bottom Bar: Title & compact time / LIVE pill
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 2.dp)
                                .testTag("in_app_pip_bottom_bar"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.title.ifBlank { "Playing" },
                                color = PlayerPalette.textPrimary,
                                fontSize = if (isCompactWindow) 10.sp else 11.5.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("in_app_pip_title")
                            )
                            val timeText = when {
                                state.isLiveStream -> "LIVE"
                                state.durationMs > 0L -> "${formatDuration(state.currentPositionMs)}/${formatDuration(state.durationMs)}"
                                else -> formatDuration(state.currentPositionMs)
                            }
                            Box(
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .then(
                                        if (state.isLiveStream) {
                                            Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(PlayerPalette.accent.copy(alpha = 0.22f))
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .testTag("in_app_pip_status_badge")
                            ) {
                                Text(
                                    text = timeText,
                                    color = if (state.isLiveStream) PlayerPalette.accent else PlayerPalette.textSecondary,
                                    fontSize = if (isCompactWindow) 9.sp else 10.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1,
                                    softWrap = false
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
private fun PipControlIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    containerColor: Color = Color.Black.copy(alpha = 0.65f),
    tint: Color = PlayerPalette.textPrimary,
    visualSize: Dp = 30.dp,
    iconSize: Dp = 15.dp
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(visualSize)
            .clip(CircleShape)
            .background(containerColor)
            .semantics { this.contentDescription = contentDescription }
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}
