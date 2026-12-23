package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.player.PlayerUiState
import com.example.player.formatDuration
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PrismTheme

/**
 * Height reserved above bottom navigation when [MiniAudioPlayerBar] is visible
 * so scrollable screens keep their final row accessible above the bar.
 */
internal val MINI_AUDIO_BAR_CLEARANCE_DP: Dp = 74.dp

/**
 * Spring entrance transition: slides up from below its resting edge with a gentle settle,
 * subtle bottom-anchored scale, and soft spring fade.
 */
internal fun miniAudioEnterTransition(): EnterTransition {
    val slideSpec = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
    val scaleSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
    val fadeSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
    return slideInVertically(
        animationSpec = slideSpec,
        initialOffsetY = { fullHeight -> fullHeight + (fullHeight / 4) }
    ) + scaleIn(
        animationSpec = scaleSpec,
        initialScale = 0.94f,
        transformOrigin = TransformOrigin(0.5f, 1f)
    ) + fadeIn(animationSpec = fadeSpec)
}

/**
 * Spring exit transition: glides cleanly downward with a critically damped spring
 * so dismissal feels crisp without bouncing on exit.
 */
internal fun miniAudioExitTransition(): ExitTransition {
    val slideSpec = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )
    val scaleSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )
    val fadeSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )
    return slideOutVertically(
        animationSpec = slideSpec,
        targetOffsetY = { fullHeight -> fullHeight + (fullHeight / 4) }
    ) + scaleOut(
        animationSpec = scaleSpec,
        targetScale = 0.95f,
        transformOrigin = TransformOrigin(0.5f, 1f)
    ) + fadeOut(animationSpec = fadeSpec)
}

/**
 * Docked mini audio player bar displayed above the bottom navigation bar in portrait,
 * or as a compact centered bottom pill clearing navigation bars in landscape.
 *
 * Exposes one-tap Play/Pause, Skip Next, Close, a live progress indicator, and tap-to-expand.
 */
@Composable
internal fun MiniAudioPlayerBar(
    visible: Boolean,
    playerState: PlayerUiState,
    hasNext: Boolean,
    isLandscapeCompact: Boolean,
    bottomClearance: Dp,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenQueueHub: (() -> Unit)? = null
) {
    val colors = PrismTheme.colors
    val progressTarget = if (playerState.durationMs > 0L) {
        (playerState.currentPositionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(durationMillis = 220),
        label = "miniAudioProgress"
    )
    val targetBottomPadding = bottomClearance + if (isLandscapeCompact) 6.dp else 8.dp
    val animatedBottomPadding by animateDpAsState(
        targetValue = targetBottomPadding,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "miniAudioBottomPadding"
    )

    val timeLine = remember(playerState.currentPositionMs, playerState.durationMs, playerState.stats.audioFormat) {
        val pos = formatDuration(playerState.currentPositionMs)
        when {
            playerState.durationMs > 0L -> "$pos / ${formatDuration(playerState.durationMs)}"
            playerState.stats.audioFormat != "--" -> "Audio • ${playerState.stats.audioFormat}"
            else -> "Now Playing"
        }
    }

    val enterTransition = remember { miniAudioEnterTransition() }
    val exitTransition = remember { miniAudioExitTransition() }

    AnimatedVisibility(
        visible = visible,
        enter = enterTransition,
        exit = exitTransition,
        modifier = modifier
            .padding(
                start = 12.dp,
                end = 12.dp,
                bottom = animatedBottomPadding
            )
    ) {
        val barShape = RoundedCornerShape(if (isLandscapeCompact) 18.dp else 16.dp)

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isLandscapeCompact) 520.dp else 600.dp)
                .clip(barShape)
                .clickable(onClick = onExpand)
                .testTag("mini_audio_player_bar"),
            shape = barShape,
            color = colors.surfaceElevated.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f)),
            shadowElevation = 10.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 10.dp,
                            end = 2.dp,
                            top = if (isLandscapeCompact) 6.dp else 8.dp,
                            bottom = if (isLandscapeCompact) 5.dp else 7.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isLandscapeCompact) 38.dp else 44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.accentSoft)
                    ) {
                        VideoThumbnailPreview(
                            uriString = playerState.uri,
                            isStream = playerState.isStream,
                            isAudio = true,
                            title = playerState.title,
                            contentDescription = playerState.title,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = playerState.title.ifBlank { "Audio Track" },
                            color = colors.textPrimary,
                            fontSize = if (isLandscapeCompact) 13.sp else 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = timeLine,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onPlayPause,
                        modifier = Modifier.testTag("mini_audio_play_pause")
                    ) {
                        Icon(
                            imageVector = if (playerState.isPlaying) {
                                ImageVector.vectorResource(R.drawable.ic_m_pause)
                            } else {
                                Icons.Default.PlayArrow
                            },
                            contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                            tint = colors.accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    if (onOpenQueueHub != null) {
                        IconButton(
                            onClick = onOpenQueueHub,
                            modifier = Modifier.testTag("mini_audio_queue_hub_button")
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                                contentDescription = "Background queue and PiP hub",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onSkipNext,
                        enabled = hasNext,
                        modifier = Modifier.testTag("mini_audio_next")
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_skip_next),
                            contentDescription = "Skip to next track",
                            tint = if (hasNext) colors.textPrimary else colors.textMuted.copy(alpha = 0.45f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("mini_audio_close")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close mini audio player",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Slim live progress bar along the bottom edge
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(colors.accent.copy(alpha = 0.14f))
                ) {
                    if (animatedProgress > 0.002f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress)
                                .height(3.dp)
                                .background(colors.accent)
                        )
                    }
                }
            }
        }
    }
}
