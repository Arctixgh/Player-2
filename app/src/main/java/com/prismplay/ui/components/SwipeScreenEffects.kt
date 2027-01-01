package com.prismplay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.prismplay.data.preferences.SwipeScreenStyle
import com.prismplay.ui.theme.PrismTheme
import kotlin.math.abs

@Immutable
data class SwipePageTransform(
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val alpha: Float = 1f,
    val translationXFraction: Float = 0f,
    val translationYFraction: Float = 0f,
    val rotationY: Float = 0f,
    val rotationZ: Float = 0f,
    val pivotFractionX: Float = 0.5f,
    val pivotFractionY: Float = 0.5f,
    val cameraDistanceMultiplier: Float = 12f,
    val zIndex: Float = 0f
)

/**
 * Computes hardware-accelerated page transformation parameters for a given [SwipeScreenStyle]
 * and signed [pageOffset] (`(currentPage - page) + currentPageOffsetFraction`).
 */
fun computeSwipeScreenTransform(
    style: SwipeScreenStyle,
    pageOffset: Float
): SwipePageTransform {
    val clampedOffset = pageOffset.coerceIn(-1.5f, 1.5f)
    val absOffset = abs(clampedOffset).coerceIn(0f, 1f)
    val progress = 1f - absOffset

    return when (style) {
        SwipeScreenStyle.DEPTH_ZOOM -> SwipePageTransform(
            scaleX = 0.94f + (0.06f * progress),
            scaleY = 0.94f + (0.06f * progress),
            alpha = 0.65f + (0.35f * progress)
        )

        SwipeScreenStyle.SMOOTH_SLIDE,
        SwipeScreenStyle.TAP_ONLY -> SwipePageTransform()

        SwipeScreenStyle.CUBE_3D -> SwipePageTransform(
            rotationY = (-52f * clampedOffset).coerceIn(-68f, 68f),
            pivotFractionX = if (clampedOffset >= 0f) 1f else 0f,
            alpha = (0.75f + 0.25f * progress).coerceIn(0f, 1f),
            cameraDistanceMultiplier = 16f
        )

        SwipeScreenStyle.CARD_STACK -> if (clampedOffset > 0f) {
            SwipePageTransform(
                translationXFraction = -clampedOffset * 0.72f,
                scaleX = 1f - (0.09f * absOffset),
                scaleY = 1f - (0.09f * absOffset),
                alpha = (1f - 0.45f * absOffset).coerceIn(0f, 1f),
                zIndex = -1f
            )
        } else {
            SwipePageTransform(
                zIndex = 1f
            )
        }

        SwipeScreenStyle.PARALLAX_FADE -> SwipePageTransform(
            translationXFraction = -clampedOffset * 0.28f,
            scaleX = 0.92f + (0.08f * progress),
            scaleY = 0.92f + (0.08f * progress),
            alpha = (0.55f + 0.45f * progress).coerceIn(0f, 1f)
        )

        SwipeScreenStyle.TILT_CAROUSEL -> SwipePageTransform(
            rotationY = (-20f * clampedOffset).coerceIn(-28f, 28f),
            scaleX = 0.87f + (0.13f * progress),
            scaleY = 0.87f + (0.13f * progress),
            alpha = (0.68f + 0.32f * progress).coerceIn(0f, 1f),
            cameraDistanceMultiplier = 13f
        )

        SwipeScreenStyle.VERTICAL_LIFT -> SwipePageTransform(
            translationYFraction = 0.09f * absOffset,
            scaleX = 0.94f + (0.06f * progress),
            scaleY = 0.94f + (0.06f * progress),
            alpha = (0.55f + 0.45f * progress).coerceIn(0f, 1f)
        )

        SwipeScreenStyle.ACCORDION_FOLD -> SwipePageTransform(
            scaleX = (1f - absOffset * 0.92f).coerceIn(0.08f, 1f),
            pivotFractionX = if (clampedOffset >= 0f) 1f else 0f,
            alpha = (0.72f + 0.28f * progress).coerceIn(0f, 1f)
        )

        SwipeScreenStyle.FLIP_3D -> {
            val isVisibleFace = abs(clampedOffset) <= 0.5f
            SwipePageTransform(
                translationXFraction = clampedOffset,
                rotationY = (-180f * clampedOffset).coerceIn(-180f, 180f),
                alpha = if (isVisibleFace) 1f else 0f,
                scaleX = 0.90f + (0.10f * progress),
                scaleY = 0.90f + (0.10f * progress),
                cameraDistanceMultiplier = 14f
            )
        }
        SwipeScreenStyle.ROTATING_WHEEL -> SwipePageTransform(
            rotationZ = (-10f * clampedOffset).coerceIn(-14f, 14f),
            translationYFraction = 0.08f * absOffset,
            scaleX = 0.92f + (0.08f * progress),
            scaleY = 0.92f + (0.08f * progress),
            pivotFractionX = 0.5f,
            pivotFractionY = 1.15f,
            alpha = (0.68f + 0.32f * progress).coerceIn(0f, 1f)
        )

        SwipeScreenStyle.BOOK_PAGE_CURL -> SwipePageTransform(
            rotationY = (-36f * clampedOffset).coerceIn(-48f, 48f),
            scaleX = 0.90f + (0.10f * progress),
            scaleY = 0.95f + (0.05f * progress),
            pivotFractionX = if (clampedOffset >= 0f) 0f else 1f,
            alpha = (0.62f + 0.38f * progress).coerceIn(0f, 1f),
            cameraDistanceMultiplier = 18f
        )

        SwipeScreenStyle.GLIDE_CROSSFADE -> SwipePageTransform(
            translationXFraction = clampedOffset * 0.85f,
            scaleX = 0.95f + (0.05f * progress),
            scaleY = 0.95f + (0.05f * progress),
            alpha = (progress * progress).coerceIn(0f, 1f)
        )

        SwipeScreenStyle.ZOOM_OUT_DECK -> {
            val deckScale = 0.84f + (0.16f * progress)
            SwipePageTransform(
                scaleX = deckScale,
                scaleY = deckScale,
                alpha = (0.58f + 0.42f * progress).coerceIn(0f, 1f)
            )
        }
    }
}

/**
 * Applies smooth frame-by-frame [SwipeScreenStyle] graphics transformations inside `HorizontalPager`
 * without triggering recomposition on scroll.
 */
fun Modifier.swipeScreenPageEffect(
    style: SwipeScreenStyle,
    pageOffsetProvider: () -> Float
): Modifier = this
    .zIndex(
        if (style == SwipeScreenStyle.CARD_STACK && pageOffsetProvider() > 0f) -1f else 0f
    )
    .graphicsLayer {
        val t = computeSwipeScreenTransform(style, pageOffsetProvider())
        scaleX = t.scaleX
        scaleY = t.scaleY
        alpha = t.alpha
        translationX = size.width * t.translationXFraction
        translationY = size.height * t.translationYFraction
        rotationY = t.rotationY
        rotationZ = t.rotationZ
        transformOrigin = TransformOrigin(t.pivotFractionX, t.pivotFractionY)
        cameraDistance = t.cameraDistanceMultiplier * density
    }

@Composable
internal fun SwipeScreenMiniPreviewGraphic(
    style: SwipeScreenStyle,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val activeAccent = colors.accent
    val inactiveCard = colors.surfaceElevated
    val borderColor = if (selected) colors.accent.copy(alpha = 0.6f) else colors.borderSubtle

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(colors.background)
            .border(1.dp, borderColor, RoundedCornerShape(9.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        when (style) {
            SwipeScreenStyle.DEPTH_ZOOM -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(inactiveCard)
                            .border(0.5.dp, colors.border, RoundedCornerShape(3.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(21.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, activeAccent, RoundedCornerShape(4.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(inactiveCard)
                            .border(0.5.dp, colors.border, RoundedCornerShape(3.dp))
                    )
                }
            }

            SwipeScreenStyle.SMOOTH_SLIDE -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    repeat(3) { index ->
                        Box(
                            modifier = Modifier
                                .width(19.dp)
                                .height(19.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (index == 1) activeAccent else inactiveCard)
                                .border(0.5.dp, colors.border, RoundedCornerShape(4.dp))
                        )
                    }
                }
            }

            SwipeScreenStyle.CUBE_3D -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(20.dp)
                            .graphicsLayer {
                                rotationY = 32f
                                cameraDistance = 8f * density
                            }
                            .clip(RoundedCornerShape(4.dp))
                            .background(inactiveCard)
                            .border(0.8.dp, colors.border, RoundedCornerShape(4.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(21.dp)
                            .graphicsLayer {
                                rotationY = -24f
                                cameraDistance = 8f * density
                            }
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, activeAccent, RoundedCornerShape(4.dp))
                    )
                }
            }

            SwipeScreenStyle.CARD_STACK -> {
                Box(
                    modifier = Modifier.width(46.dp).height(22.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(inactiveCard)
                            .border(0.6.dp, colors.border, RoundedCornerShape(4.dp))
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(28.dp)
                            .height(21.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, activeAccent, RoundedCornerShape(4.dp))
                    )
                }
            }

            SwipeScreenStyle.PARALLAX_FADE -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((-6).dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(inactiveCard.copy(alpha = 0.7f))
                            .border(0.5.dp, colors.border, RoundedCornerShape(4.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .height(21.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, activeAccent, RoundedCornerShape(4.dp))
                    )
                }
            }

            SwipeScreenStyle.TILT_CAROUSEL -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(17.dp)
                            .graphicsLayer {
                                rotationY = 26f
                                cameraDistance = 8f * density
                            }
                            .clip(RoundedCornerShape(3.dp))
                            .background(inactiveCard)
                    )
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(21.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(activeAccent)
                    )
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(17.dp)
                            .graphicsLayer {
                                rotationY = -26f
                                cameraDistance = 8f * density
                            }
                            .clip(RoundedCornerShape(3.dp))
                            .background(inactiveCard)
                    )
                }
            }

            SwipeScreenStyle.VERTICAL_LIFT -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .offset(y = 3.dp)
                            .width(18.dp)
                            .height(15.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(inactiveCard)
                            .border(0.5.dp, colors.border, RoundedCornerShape(3.dp))
                    )
                    Box(
                        modifier = Modifier
                            .offset(y = (-2).dp)
                            .width(24.dp)
                            .height(19.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, activeAccent, RoundedCornerShape(4.dp))
                    )
                }
            }

            SwipeScreenStyle.ACCORDION_FOLD -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(9.dp)
                            .height(20.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(inactiveCard)
                            .border(0.5.dp, colors.border, RoundedCornerShape(3.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(20.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, activeAccent, RoundedCornerShape(4.dp))
                    )
                }
            }

            SwipeScreenStyle.FLIP_3D -> {
                Box(
                    modifier = Modifier
                        .width(26.dp)
                        .height(21.dp)
                        .graphicsLayer {
                            rotationY = 38f
                            cameraDistance = 8f * density
                        }
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.accentSoft)
                        .border(1.2.dp, activeAccent, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                }
            }

            SwipeScreenStyle.ROTATING_WHEEL -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(16.dp)
                            .graphicsLayer { rotationZ = -14f }
                            .clip(RoundedCornerShape(3.dp))
                            .background(inactiveCard)
                            .border(0.5.dp, colors.border, RoundedCornerShape(3.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(19.dp)
                            .graphicsLayer { rotationZ = 6f }
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, activeAccent, RoundedCornerShape(4.dp))
                    )
                }
            }

            SwipeScreenStyle.BOOK_PAGE_CURL -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(20.dp)
                            .clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp))
                            .background(inactiveCard)
                            .border(0.5.dp, colors.border, RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(20.dp)
                            .height(20.dp)
                            .graphicsLayer {
                                rotationY = -28f
                                cameraDistance = 10f * density
                            }
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, activeAccent, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                    )
                }
            }

            SwipeScreenStyle.GLIDE_CROSSFADE -> {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .offset(x = (-6).dp)
                            .width(24.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(inactiveCard.copy(alpha = 0.7f))
                            .border(0.5.dp, colors.border, RoundedCornerShape(4.dp))
                    )
                    Box(
                        modifier = Modifier
                            .offset(x = 6.dp)
                            .width(24.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accentSoft.copy(alpha = 0.85f))
                            .border(1.dp, activeAccent, RoundedCornerShape(4.dp))
                    )
                }
            }

            SwipeScreenStyle.ZOOM_OUT_DECK -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(15.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(inactiveCard)
                            .border(0.5.dp, colors.border, RoundedCornerShape(3.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, activeAccent, RoundedCornerShape(4.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(15.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(inactiveCard)
                            .border(0.5.dp, colors.border, RoundedCornerShape(3.dp))
                    )
                }
            }

            SwipeScreenStyle.TAP_ONLY -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = activeAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(inactiveCard)
                    )
                }
            }
        }
    }
}
