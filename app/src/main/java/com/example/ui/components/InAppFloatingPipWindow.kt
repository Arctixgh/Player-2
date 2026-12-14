package com.example.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.example.R
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import android.graphics.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.example.data.preferences.PipSubtitleStyle
import com.example.player.ApexPlayerManager
import com.example.player.PipPlaybackProgressIndicator
import com.example.player.PipSubtitleOverlayHost
import com.example.player.PlayerUiState
import com.example.player.configurePlayerViewSubtitles
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * An interactive, draggable in-app floating Picture-in-Picture window.
 * Allows users to keep watching the current video while browsing and interacting with
 * Home, Library, Playlists, Online Streams, IPTV, and Settings.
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
    onVideoBoundsChanged: ((Rect) -> Unit)? = null
) {
    var showControls by remember { mutableStateOf(true) }
    var userInteractedAt by remember { mutableStateOf(System.currentTimeMillis()) }

    // Auto-hide controls after 3 seconds
    LaunchedEffect(showControls, userInteractedAt, state.isPlaying) {
        if (showControls && state.isPlaying) {
            delay(3000L)
            showControls = false
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val screenWidthPx = with(density) { maxWidth.toPx() }
        val screenHeightPx = with(density) { maxHeight.toPx() }
        val bottomClearancePx = with(density) { bottomClearance.toPx() }

        // Adaptive window sizing based on video aspect ratio
        val rawAspectRatio = if (state.videoWidthPx > 0 && state.videoHeightPx > 0) {
            state.videoWidthPx.toFloat() / state.videoHeightPx.toFloat()
        } else {
            1.777f // 16:9 fallback
        }
        val aspectRatio = rawAspectRatio.coerceIn(0.75f, 2.4f)

        val windowWidthDp = if (maxWidth > 600.dp) 260.dp else 220.dp
        val windowHeightDp = windowWidthDp / aspectRatio

        val windowWidthPx = with(density) { windowWidthDp.toPx() }
        val windowHeightPx = with(density) { windowHeightDp.toPx() }

        val minPaddingPx = with(density) { 14.dp.toPx() }
        val minXPx = minPaddingPx
        val maxXPx = (screenWidthPx - windowWidthPx - minPaddingPx).coerceAtLeast(minXPx)
        val minYPx = with(density) { 36.dp.toPx() }
        val maxYPx = (screenHeightPx - windowHeightPx - bottomClearancePx - minPaddingPx).coerceAtLeast(minYPx)

        // Default position: bottom-right
        var offsetX by remember { mutableFloatStateOf(maxXPx) }
        var offsetY by remember { mutableFloatStateOf(maxYPx) }

        // Keep inside bounds if screen size or clearance changes
        LaunchedEffect(maxXPx, maxYPx) {
            offsetX = offsetX.coerceIn(minXPx, maxXPx)
            offsetY = offsetY.coerceIn(minYPx, maxYPx)
        }

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = offsetX.roundToInt(),
                        y = offsetY.roundToInt()
                    )
                }
                .size(width = windowWidthDp, height = windowHeightDp)
                .shadow(elevation = 16.dp, shape = RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(minXPx, maxXPx)
                        offsetY = (offsetY + dragAmount.y).coerceIn(minYPx, maxYPx)
                        showControls = true
                        userInteractedAt = System.currentTimeMillis()
                    }
                }
                .clickable {
                    showControls = !showControls
                    userInteractedAt = System.currentTimeMillis()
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
            // Video Surface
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

            // Controls Overlay
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.96f, animationSpec = tween(180)),
                exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.96f, animationSpec = tween(220)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.72f),
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Black.copy(alpha = 0.75f)
                                )
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    // Top Bar: Expand (Left) & Close (Right)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                                .clickable {
                                    onExpand()
                                }
                                .testTag("in_app_pip_expand"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_open_in_full),
                                contentDescription = "Expand to fullscreen player",
                                tint = PlayerPalette.textPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                                .clickable {
                                    onClose()
                                }
                                .testTag("in_app_pip_close"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close floating player",
                                tint = PlayerPalette.textPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    // Center: Play / Pause Button
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .background(PlayerPalette.accent.copy(alpha = 0.9f))
                            .clickable {
                                playerManager.togglePlayPause()
                                userInteractedAt = System.currentTimeMillis()
                            }
                            .testTag("in_app_pip_play_pause"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) ImageVector.vectorResource(R.drawable.ic_m_pause) else Icons.Default.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Bottom Bar: Stream Title
                    if (state.title.isNotBlank()) {
                        Text(
                            text = state.title,
                            color = PlayerPalette.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth(0.9f)
                        )
                    }
                }
            }
        }
    }
}
