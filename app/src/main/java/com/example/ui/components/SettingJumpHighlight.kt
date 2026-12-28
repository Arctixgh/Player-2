package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Provides the target setting identifier (typically matching a control's testTag / targetId)
 * that should be auto-scrolled into view and visually highlighted when navigating from search.
 */
internal val LocalHighlightedSettingId = compositionLocalOf<String?> { null }

/**
 * Automatically scrolls the decorated setting row/card into the center-safe viewport
 * and applies a pulsing accent border + soft glow tint whenever [LocalHighlightedSettingId]
 * matches [targetId].
 */
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.settingJumpHighlight(
    targetId: String?,
    accentColor: Color,
    shape: Shape = RoundedCornerShape(10.dp),
    highlightFillAlpha: Float = 0.14f
): Modifier = composed {
    val activeId = LocalHighlightedSettingId.current
    val isHighlighted = targetId != null && activeId != null && activeId == targetId
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var laidOutSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    LaunchedEffect(isHighlighted, laidOutSize) {
        if (isHighlighted && laidOutSize.width > 0 && laidOutSize.height > 0) {
            withFrameNanos { }
            val marginPx = with(density) { 80.dp.toPx() }
            bringIntoViewRequester.bringIntoView(
                Rect(
                    left = 0f,
                    top = -marginPx,
                    right = laidOutSize.width.toFloat(),
                    bottom = laidOutSize.height.toFloat() + marginPx
                )
            )
        }
    }

    val pulseAlpha = if (isHighlighted) {
        val transition = rememberInfiniteTransition(label = "setting_jump_highlight")
        val animated by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 620, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "setting_jump_pulse"
        )
        animated
    } else {
        0f
    }

    this
        .onSizeChanged { laidOutSize = it }
        .bringIntoViewRequester(bringIntoViewRequester)
        .then(
            if (isHighlighted) {
                Modifier
                    .clip(shape)
                    .background(accentColor.copy(alpha = highlightFillAlpha * (0.65f + 0.35f * pulseAlpha)))
                    .border(2.dp, accentColor.copy(alpha = pulseAlpha), shape)
            } else {
                Modifier
            }
        )
}
