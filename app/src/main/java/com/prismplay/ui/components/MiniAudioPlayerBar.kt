package com.prismplay.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.player.PlayerUiState
import com.prismplay.player.RepeatOption
import com.prismplay.player.formatDuration
import com.prismplay.player.formatQuickSleepLabel
import com.prismplay.player.formatQuickSpeedLabel
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.theme.PrismVisualStyle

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
 * Docked frosted-glass mini audio player bar displayed above the bottom navigation bar in portrait,
 * or as a compact centered bottom pill clearing navigation bars in landscape.
 *
 * Keeps the resting state sleek and uncluttered with one-tap Play/Pause, Queue Hub, Skip Next,
 * Close, and tap-to-expand. Tapping the thumbnail toggles an inline frosted-glass details strip
 * revealing codec, playback speed, repeat/sleep state, and a quick Fullscreen button.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val isDark = colors.isDark
    val reducedMotion = PrismTheme.prefersReducedMotion
    var showDetails by rememberSaveable { mutableStateOf(false) }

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

    val activeGlow = if (!playerState.isPlaying) {
        0.35f
    } else if (reducedMotion) {
        0.85f
    } else {
        val pulseTransition = rememberInfiniteTransition(label = "miniAudioGlow")
        val glowPulse by pulseTransition.animateFloat(
            initialValue = 0.7f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "miniAudioGlowPulse"
        )
        glowPulse
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (showDetails) 180f else 0f,
        animationSpec = tween(
            durationMillis = PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion)
        ),
        label = "miniAudioDetailsChevron"
    )

    val timeLine = remember(
        playerState.currentPositionMs,
        playerState.durationMs,
        playerState.stats.audioFormat
    ) {
        val pos = formatDuration(playerState.currentPositionMs)
        when {
            playerState.durationMs > 0L -> "$pos / ${formatDuration(playerState.durationMs)}"
            playerState.stats.audioFormat != "--" -> "Audio • ${playerState.stats.audioFormat}"
            else -> "Now Playing"
        }
    }

    val enterTransition = remember { miniAudioEnterTransition() }
    val exitTransition = remember { miniAudioExitTransition() }

    val glassSurfaceColor = styledSurfaceColor(
        baseColor = colors.surfaceElevated.copy(alpha = if (isDark) 0.90f else 0.94f),
        visualStyle = PrismVisualStyle.GLASSY,
        isDark = isDark,
        glassTier = PrismGlassTier.FLOATING
    )
    val glassBorder = styledBorderStroke(
        baseBorderColor = colors.accent.copy(alpha = if (playerState.isPlaying) 0.54f else 0.34f),
        visualStyle = PrismVisualStyle.GLASSY,
        isDark = isDark,
        emphasizeBorder = false,
        glassTier = PrismGlassTier.FLOATING
    )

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
        val barShape = RoundedCornerShape(if (isLandscapeCompact) 20.dp else 18.dp)

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isLandscapeCompact) 520.dp else 600.dp)
                .clip(barShape)
                .clickable(onClick = onExpand)
                .testTag("mini_audio_player_bar"),
            shape = barShape,
            color = glassSurfaceColor,
            border = glassBorder,
            shadowElevation = if (isDark) 12.dp else 8.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .prismGlassSheen(visualStyle = PrismVisualStyle.GLASSY, isDark = isDark, glassTier = PrismGlassTier.FLOATING)
            ) {
                // Soft blurred aurora glow behind the thumbnail (decorative layer only; text stays sharp)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .prismGlassBackdropBlur(radius = 36.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    colors.accent.copy(alpha = (if (isDark) 0.22f else 0.14f) * activeGlow),
                                    Color.Transparent
                                ),
                                center = Offset(64f, 48f),
                                radius = 260f
                            )
                        )
                )

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 8.dp,
                                end = 2.dp,
                                top = if (isLandscapeCompact) 5.dp else 7.dp,
                                bottom = if (isLandscapeCompact) 4.dp else 6.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        // Thumbnail acts as a clean tap-to-reveal details trigger without crowding the row
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(if (isLandscapeCompact) 38.dp else 44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = if (showDetails) "Hide audio details" else "Show audio details"
                                ) { showDetails = !showDetails }
                                .testTag("mini_audio_details_toggle"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(12.dp),
                                color = colors.accentSoft.copy(alpha = if (isDark) 0.55f else 0.72f),
                                border = BorderStroke(
                                    0.85.dp,
                                    colors.accent.copy(alpha = if (showDetails) 0.70f else 0.28f)
                                )
                            ) {
                                VideoThumbnailPreview(
                                    uriString = playerState.uri,
                                    isStream = playerState.isStream,
                                    isAudio = true,
                                    title = playerState.title,
                                    contentDescription = if (showDetails) "Hide audio details" else "Show audio details",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Subtle corner disclosure pill signaling tap-for-details
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(2.dp)
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceElevated.copy(alpha = 0.88f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_expand_more),
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier
                                        .size(11.dp)
                                        .rotate(chevronRotation)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (playerState.isPlaying) {
                                                colors.accent.copy(alpha = activeGlow.coerceIn(0.6f, 1f))
                                            } else {
                                                colors.textMuted.copy(alpha = 0.6f)
                                            }
                                        )
                                )
                                Text(
                                    text = timeLine,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = onPlayPause,
                            modifier = Modifier.testTag("mini_audio_play_pause")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent.copy(alpha = if (isDark) 0.18f else 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (playerState.isPlaying) {
                                        ImageVector.vectorResource(R.drawable.ic_m_pause)
                                    } else {
                                        Icons.Default.PlayArrow
                                    },
                                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                    tint = colors.accent,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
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
                                    modifier = Modifier.size(20.dp)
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
                                tint = if (hasNext) colors.textPrimary else colors.textMuted.copy(alpha = 0.42f),
                                modifier = Modifier.size(21.dp)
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
                                    .background(colors.surfaceContainer.copy(alpha = if (isDark) 0.65f else 0.78f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close mini audio player",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    // Progressive-disclosure details strip revealed on tap
                    AnimatedVisibility(
                        visible = showDetails,
                        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mini_audio_details_panel")
                        ) {
                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = colors.borderSubtle.copy(alpha = if (isDark) 0.42f else 0.62f)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                FlowRow(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MiniAudioMetaChip(
                                        label = if (playerState.isPlaying) "PLAYING" else "PAUSED",
                                        accent = playerState.isPlaying
                                    )
                                    if (playerState.stats.audioFormat != "--") {
                                        MiniAudioMetaChip(label = playerState.stats.audioFormat)
                                    }
                                    MiniAudioMetaChip(
                                        label = formatQuickSpeedLabel(playerState.playbackSpeed),
                                        accent = kotlin.math.abs(playerState.playbackSpeed - 1.0f) >= 0.05f
                                    )
                                    if (playerState.repeatOption != RepeatOption.OFF) {
                                        MiniAudioMetaChip(
                                            label = playerState.repeatOption.shortLabel,
                                            accent = true
                                        )
                                    }
                                    val sleepChipLabel = when {
                                        playerState.sleepTimerMode == com.prismplay.player.SleepTimerMode.END_OF_TRACK -> "Sleep Track"
                                        playerState.sleepTimerRemainingSec != null && playerState.sleepTimerRemainingSec > 0L ->
                                            "Sleep ${formatQuickSleepLabel(playerState.sleepTimerRemainingSec)}"
                                        else -> null
                                    }
                                    if (sleepChipLabel != null) {
                                        MiniAudioMetaChip(
                                            label = sleepChipLabel,
                                            accent = true
                                        )
                                    }
                                    MiniAudioMetaChip(
                                        label = if (playerState.isStream) "STREAM" else "LOCAL"
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Surface(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(onClick = onExpand)
                                        .testTag("mini_audio_expand_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.accent.copy(alpha = if (isDark) 0.18f else 0.14f),
                                    border = BorderStroke(0.85.dp, colors.accent.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "Open",
                                        color = colors.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Slim frosted progress hairline along the bottom edge
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(colors.accent.copy(alpha = 0.12f))
                    ) {
                        if (animatedProgress > 0.002f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress)
                                    .height(2.5.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                colors.accent.copy(alpha = 0.80f),
                                                colors.accent
                                            )
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniAudioMetaChip(
    label: String,
    accent: Boolean = false
) {
    val colors = PrismTheme.colors
    val isDark = colors.isDark
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (accent) {
            colors.accent.copy(alpha = if (isDark) 0.18f else 0.14f)
        } else {
            colors.surfaceContainer.copy(alpha = if (isDark) 0.56f else 0.72f)
        },
        border = BorderStroke(
            0.75.dp,
            if (accent) {
                colors.accent.copy(alpha = 0.45f)
            } else {
                colors.borderSubtle.copy(alpha = if (isDark) 0.48f else 0.72f)
            }
        )
    ) {
        Text(
            text = label,
            color = if (accent) colors.accent else colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}
