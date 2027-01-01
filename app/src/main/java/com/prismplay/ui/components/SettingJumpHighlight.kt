package com.prismplay.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.prismplay.ui.theme.PrismTheme

/**
 * Provides the target setting identifier (typically matching a control's testTag / targetId)
 * that should be auto-scrolled into view and visually highlighted when navigating from search.
 */
internal val LocalHighlightedSettingId = compositionLocalOf<String?> { null }

/**
 * Semantic marker exposed on a setting card or toggle while its search-jump highlight is active.
 */
internal val SearchHighlightActiveKey = SemanticsPropertyKey<Boolean>("SearchHighlightActive")

/**
 * Automatically scrolls the decorated setting row/card into the center-safe viewport
 * and applies a smooth fading + pulsing glowing border highlight overlay whenever
 * [LocalHighlightedSettingId] matches [targetId].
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
    val reducedMotion = PrismTheme.prefersReducedMotion

    val presenceAlpha by animateFloatAsState(
        targetValue = if (isHighlighted) 1f else 0f,
        animationSpec = tween(
            durationMillis = PrismTheme.motion.duration(
                if (isHighlighted) PrismTheme.motion.EmphasizedMs else PrismTheme.motion.EmphasizedMs,
                reducedMotion
            ),
            easing = FastOutSlowInEasing
        ),
        label = "setting_jump_presence"
    )

    val entryScale = remember { Animatable(1f) }
    LaunchedEffect(isHighlighted, reducedMotion) {
        if (isHighlighted && !reducedMotion) {
            entryScale.snapTo(1f)
            entryScale.animateTo(
                targetValue = 1.015f,
                animationSpec = tween(durationMillis = PrismTheme.motion.StandardMs, easing = FastOutSlowInEasing)
            )
            entryScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = PrismTheme.motion.EmphasizedMs, easing = FastOutSlowInEasing)
            )
        } else {
            entryScale.snapTo(1f)
        }
    }

    LaunchedEffect(isHighlighted, laidOutSize) {
        if (isHighlighted && laidOutSize.width > 0 && laidOutSize.height > 0) {
            withFrameNanos { }
            val marginPx = with(density) { 84.dp.toPx() }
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

    val pulseFactor = if (isHighlighted || presenceAlpha > 0.01f) {
        if (reducedMotion) {
            1f
        } else {
            val transition = rememberInfiniteTransition(label = "setting_jump_highlight")
            val animated by transition.animateFloat(
                initialValue = 0.42f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 680, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "setting_jump_pulse"
            )
            animated
        }
    } else {
        0f
    }

    this
        .onSizeChanged { laidOutSize = it }
        .bringIntoViewRequester(bringIntoViewRequester)
        .semantics {
            if (isHighlighted) {
                this[SearchHighlightActiveKey] = true
            }
        }
        .then(
            if (presenceAlpha > 0.005f) {
                Modifier
                    .graphicsLayer {
                        val s = entryScale.value
                        scaleX = s
                        scaleY = s
                    }
                    .drawWithContent {
                        drawContent()
                        val outline = shape.createOutline(size, layoutDirection, this)
                        val combinedAlpha = (presenceAlpha * pulseFactor).coerceIn(0f, 1f)
                        drawOutline(
                            outline = outline,
                            color = accentColor.copy(alpha = highlightFillAlpha * presenceAlpha * (0.55f + 0.45f * pulseFactor))
                        )
                        drawOutline(
                            outline = outline,
                            color = accentColor.copy(alpha = 0.28f * combinedAlpha),
                            style = Stroke(width = 4.5.dp.toPx())
                        )
                        drawOutline(
                            outline = outline,
                            color = accentColor.copy(alpha = 0.95f * combinedAlpha),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
            } else {
                Modifier
            }
        )
}
