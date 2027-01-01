package com.prismplay.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.prismplay.ui.theme.PlayerPalette

/**
 * Computes a normalized 0f..1f playback progress fraction for the Picture-in-Picture
 * progress indicator. Returns 0f when duration is unknown/unset or for unseekable live streams.
 */
internal fun computePipProgressFraction(
    positionMs: Long,
    durationMs: Long,
    isLiveStream: Boolean = false
): Float {
    if (isLiveStream || durationMs <= 0L) return 0f
    return (positionMs.coerceAtLeast(0L).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

/**
 * Slim, single-line, strictly non-interactive playback progress indicator for Picture-in-Picture.
 * Displays real-time played progress in [PlayerPalette.accent] over a subtle remaining track
 * with continuous, lightweight interpolation across play, pause, resume, and buffering states,
 * without click, drag, seek, or timestamp affordances.
 */
@Composable
fun PipPlaybackProgressIndicator(
    positionMs: Long,
    durationMs: Long,
    isLiveStream: Boolean = false,
    isPlaying: Boolean = false,
    isBuffering: Boolean = false,
    modifier: Modifier = Modifier
) {
    val targetFraction = computePipProgressFraction(
        positionMs = positionMs,
        durationMs = durationMs,
        isLiveStream = isLiveStream
    )
    val durationMillis = when {
        isLiveStream || durationMs <= 0L -> 120
        isPlaying && !isBuffering -> 260
        else -> 180
    }
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(
            durationMillis = durationMillis,
            easing = if (isPlaying && !isBuffering) LinearEasing else FastOutSlowInEasing
        ),
        label = "pipPlaybackProgress"
    )
    val playedColor = PlayerPalette.accent
    val trackColor = Color.White.copy(alpha = 0.24f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .testTag("pip_playback_progress")
    ) {
        drawRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = size
        )
        val clamped = animatedFraction.coerceIn(0f, 1f)
        if (clamped > 0f) {
            drawRect(
                color = playedColor,
                topLeft = Offset.Zero,
                size = Size(width = size.width * clamped, height = size.height)
            )
        }
    }
}
