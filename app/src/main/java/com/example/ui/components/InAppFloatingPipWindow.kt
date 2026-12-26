package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.preferences.PipSubtitleStyle
import com.example.player.ApexPlayerManager
import com.example.player.PipPlaybackProgressIndicator
import com.example.player.PipSubtitleOverlayHost
import com.example.player.PlayerUiState
import com.example.player.configurePlayerViewSubtitles
import com.example.player.formatDuration
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class PipCorner {
    TOP_START,
    TOP_END,
    BOTTOM_START,
    BOTTOM_END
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

internal fun resolveNearestPipCorner(
    currentX: Float,
    currentY: Float,
    dragDeltaX: Float,
    dragDeltaY: Float,
    minX: Float,
    maxX: Float,
    minY: Float,
    maxY: Float
): PipCorner {
    val projectedX = currentX + dragDeltaX * 0.22f
    val projectedY = currentY + dragDeltaY * 0.22f
    val midX = (minX + maxX) * 0.5f
    val midY = (minY + maxY) * 0.5f
    val isEnd = projectedX >= midX
    val isBottom = projectedY >= midY
    return when {
        !isBottom && !isEnd -> PipCorner.TOP_START
        !isBottom && isEnd -> PipCorner.TOP_END
        isBottom && !isEnd -> PipCorner.BOTTOM_START
        else -> PipCorner.BOTTOM_END
    }
}

internal fun cornerCoordinates(
    corner: PipCorner,
    minX: Float,
    maxX: Float,
    minY: Float,
    maxY: Float
): Pair<Float, Float> = when (corner) {
    PipCorner.TOP_START -> minX to minY
    PipCorner.TOP_END -> maxX to minY
    PipCorner.BOTTOM_START -> minX to maxY
    PipCorner.BOTTOM_END -> maxX to maxY
}

/**
 * Interactive, corner-snapping in-app floating Picture-in-Picture window.
 * Supports free drag with magnetic corner snap, compact/expanded size toggle,
 * 10-second seek back/forward controls & double-tap seeking, and tidy landscape bounds.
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
    onVideoBoundsChanged: ((Rect) -> Unit)? = null,
    onSeekBy: ((Long) -> Unit)? = null,
    onPlayPause: (() -> Unit)? = null,
    renderVideoSurface: Boolean = true,
    onOpenQueueHub: (() -> Unit)? = null
) {
    var showControls by remember { mutableStateOf(true) }
    var userInteractedAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var activeCorner by rememberSaveable { mutableStateOf(PipCorner.BOTTOM_END) }
    var sizePreset by rememberSaveable { mutableStateOf(PipWindowSizePreset.COMPACT) }
    var seekFeedbackLabel by remember { mutableStateOf<String?>(null) }
    var seekFeedbackToken by remember { mutableLongStateOf(0L) }
    var isDragging by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()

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

    // Auto-hide controls after 3 seconds
    LaunchedEffect(showControls, userInteractedAt, state.isPlaying, isDragging) {
        if (showControls && state.isPlaying && !isDragging) {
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

        val minPaddingPx = with(density) { 14.dp.toPx() }
        val minXPx = minPaddingPx
        val maxXPx = (screenWidthPx - targetWidthPx - minPaddingPx).coerceAtLeast(minXPx)
        val minYPx = with(density) { if (maxWidth > maxHeight) 16.dp.toPx() else 36.dp.toPx() }
        val maxYPx = (screenHeightPx - targetHeightPx - bottomClearancePx - minPaddingPx).coerceAtLeast(minYPx)

        val initialCoords = remember { cornerCoordinates(activeCorner, minXPx, maxXPx, minYPx, maxYPx) }
        val offsetXAnim = remember { Animatable(initialCoords.first) }
        val offsetYAnim = remember { Animatable(initialCoords.second) }
        var hasInitializedOffset by remember { mutableStateOf(false) }

        LaunchedEffect(activeCorner, minXPx, maxXPx, minYPx, maxYPx) {
            if (isDragging) return@LaunchedEffect
            val (goalX, goalY) = cornerCoordinates(activeCorner, minXPx, maxXPx, minYPx, maxYPx)
            if (!hasInitializedOffset) {
                offsetXAnim.snapTo(goalX)
                offsetYAnim.snapTo(goalY)
                hasInitializedOffset = true
            } else {
                val snapSpec = spring<Float>(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
                launch { offsetXAnim.animateTo(goalX, snapSpec) }
                launch { offsetYAnim.animateTo(goalY, snapSpec) }
            }
        }

        val liveWindowWidthPx = with(density) { windowWidthDp.toPx() }
        var totalDragX by remember { mutableFloatStateOf(0f) }
        var totalDragY by remember { mutableFloatStateOf(0f) }

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = offsetXAnim.value.roundToInt(),
                        y = offsetYAnim.value.roundToInt()
                    )
                }
                .size(width = windowWidthDp, height = windowHeightDp)
                .shadow(elevation = 16.dp, shape = RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .pointerInput(minXPx, maxXPx, minYPx, maxYPx) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            totalDragX = 0f
                            totalDragY = 0f
                            showControls = true
                            userInteractedAt = System.currentTimeMillis()
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            totalDragX += dragAmount.x
                            totalDragY += dragAmount.y
                            coroutineScope.launch {
                                offsetXAnim.snapTo((offsetXAnim.value + dragAmount.x).coerceIn(minXPx, maxXPx))
                                offsetYAnim.snapTo((offsetYAnim.value + dragAmount.y).coerceIn(minYPx, maxYPx))
                            }
                            userInteractedAt = System.currentTimeMillis()
                        },
                        onDragEnd = {
                            isDragging = false
                            activeCorner = resolveNearestPipCorner(
                                currentX = offsetXAnim.value,
                                currentY = offsetYAnim.value,
                                dragDeltaX = totalDragX,
                                dragDeltaY = totalDragY,
                                minX = minXPx,
                                maxX = maxXPx,
                                minY = minYPx,
                                maxY = maxYPx
                            )
                            val (goalX, goalY) = cornerCoordinates(activeCorner, minXPx, maxXPx, minYPx, maxYPx)
                            coroutineScope.launch {
                                val snapSpec = spring<Float>(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                                launch { offsetXAnim.animateTo(goalX, snapSpec) }
                                launch { offsetYAnim.animateTo(goalY, snapSpec) }
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            activeCorner = resolveNearestPipCorner(
                                currentX = offsetXAnim.value,
                                currentY = offsetYAnim.value,
                                dragDeltaX = 0f,
                                dragDeltaY = 0f,
                                minX = minXPx,
                                maxX = maxXPx,
                                minY = minYPx,
                                maxY = maxYPx
                            )
                        }
                    )
                }
                .pointerInput(state.isLiveStream, liveWindowWidthPx) {
                    detectTapGestures(
                        onTap = {
                            showControls = !showControls
                            userInteractedAt = System.currentTimeMillis()
                        },
                        onDoubleTap = { tapOffset ->
                            if (!state.isLiveStream) {
                                val deltaMs = if (tapOffset.x < liveWindowWidthPx * 0.5f) -10_000L else 10_000L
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
                            onVideoBoundsChanged(
                                Rect(
                                    bounds.left.roundToInt(),
                                    bounds.top.roundToInt(),
                                    bounds.right.roundToInt(),
                                    bounds.bottom.roundToInt()
                                )
                            )
                        }
                    }
                }
                .testTag("in_app_pip_window")
        ) {
            if (renderVideoSurface) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            useController = false
                            setShutterBackgroundColor(AndroidColor.TRANSPARENT)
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

            // Independent Night Mode low-brightness dimming in floating PiP (beneath subtitles & controls)
            val effectiveDimAlpha = if (!state.isAudioOnlyMode) {
                nightModeDimAlpha.coerceIn(0f, com.example.player.VideoEnhancementEngine.MAX_NIGHT_MODE_REDUCTION)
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

            // Sleek Outer Border
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(16.dp),
                color = Color.Transparent,
                border = BorderStroke(1.5.dp, PlayerPalette.accent.copy(alpha = 0.55f))
            ) {}

            // Transient seek feedback badge (double-tap or seek button)
            AnimatedVisibility(
                visible = seekFeedbackLabel != null,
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
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }

            // Controls Overlay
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
                                lineHeight = 13.sp,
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
                                    lineHeight = 12.sp,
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
