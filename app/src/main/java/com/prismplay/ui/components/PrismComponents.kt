package com.prismplay.ui.components

import androidx.compose.ui.res.vectorResource
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.prismplay.R
import com.prismplay.player.formatDuration
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismMotion
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.theme.PrismVisualStyle

// ==========================================
// 1. Unified Surface & Card Primitives
// ==========================================

internal fun Modifier.prismVisualShadow(
    visualStyle: PrismVisualStyle,
    shape: Shape,
    shadowColor: Color,
    offsetDp: Dp = 3.dp
): Modifier = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) {
    this.drawBehind {
        val offsetPx = offsetDp.toPx()
        translate(left = offsetPx, top = offsetPx) {
            drawOutline(
                outline = shape.createOutline(size, layoutDirection, this),
                color = shadowColor
            )
        }
    }
} else {
    this
}

/**
 * Elevation tiers for layered glassmorphism surfaces.
 * Keeps translucency controlled across overlapping panels so foreground copy remains crisp.
 */
enum class PrismGlassTier {
    SUBTLE,
    ELEVATED,
    FLOATING
}

@Composable
internal fun styledSurfaceColor(
    baseColor: Color,
    visualStyle: PrismVisualStyle = PrismTheme.visualStyle,
    isDark: Boolean = PrismTheme.colors.isDark,
    glassTier: PrismGlassTier = PrismGlassTier.SUBTLE
): Color = when (visualStyle) {
    PrismVisualStyle.DEFAULT -> baseColor
    PrismVisualStyle.GLASSY -> if (baseColor == Color.Transparent) {
        Color.Transparent
    } else {
        val alphaMultiplier = when (glassTier) {
            PrismGlassTier.SUBTLE -> if (isDark) 0.50f else 0.62f
            PrismGlassTier.ELEVATED -> if (isDark) 0.64f else 0.76f
            PrismGlassTier.FLOATING -> if (isDark) 0.78f else 0.88f
        }
        baseColor.copy(alpha = (baseColor.alpha * alphaMultiplier).coerceIn(0.16f, 0.94f))
    }
    PrismVisualStyle.NEO_BRUTALISM -> baseColor
}

@Composable
internal fun styledBorderStroke(
    baseBorderColor: Color,
    visualStyle: PrismVisualStyle = PrismTheme.visualStyle,
    isDark: Boolean = PrismTheme.colors.isDark,
    brutalInkColor: Color = PrismTheme.colors.textPrimary,
    emphasizeBorder: Boolean = false,
    glassTier: PrismGlassTier = PrismGlassTier.SUBTLE
): BorderStroke? {
    if (baseBorderColor == Color.Transparent && visualStyle != PrismVisualStyle.NEO_BRUTALISM) return null
    return when (visualStyle) {
        PrismVisualStyle.DEFAULT -> BorderStroke(1.dp, baseBorderColor)
        PrismVisualStyle.GLASSY -> {
            val topHighlight = when (glassTier) {
                PrismGlassTier.SUBTLE -> if (isDark) 0.22f else 0.86f
                PrismGlassTier.ELEVATED -> if (isDark) 0.30f else 0.94f
                PrismGlassTier.FLOATING -> if (isDark) 0.38f else 0.98f
            }
            val midAlpha = when (glassTier) {
                PrismGlassTier.SUBTLE -> if (isDark) 0.08f else 0.26f
                PrismGlassTier.ELEVATED -> if (isDark) 0.11f else 0.34f
                PrismGlassTier.FLOATING -> if (isDark) 0.15f else 0.42f
            }
            val bottomRim = when (glassTier) {
                PrismGlassTier.SUBTLE -> if (isDark) 0.12f else 0.56f
                PrismGlassTier.ELEVATED -> if (isDark) 0.18f else 0.68f
                PrismGlassTier.FLOATING -> if (isDark) 0.22f else 0.78f
            }
            val strokeWidth = if (glassTier == PrismGlassTier.FLOATING || emphasizeBorder) 1.15.dp else 1.dp
            val brush = if (emphasizeBorder) {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.42f else 0.92f),
                        baseBorderColor.copy(alpha = if (isDark) 0.78f else 0.84f),
                        baseBorderColor.copy(alpha = if (isDark) 0.34f else 0.40f)
                    )
                )
            } else if (isDark) {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = topHighlight),
                        Color.White.copy(alpha = midAlpha),
                        Color.White.copy(alpha = bottomRim)
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = topHighlight),
                        baseBorderColor.copy(alpha = midAlpha),
                        Color.White.copy(alpha = bottomRim)
                    )
                )
            }
            BorderStroke(strokeWidth, brush)
        }
        PrismVisualStyle.NEO_BRUTALISM -> {
            val ink = if (emphasizeBorder) {
                baseBorderColor
            } else {
                brutalInkColor.copy(alpha = if (isDark) 0.82f else 0.92f)
            }
            BorderStroke(2.dp, ink)
        }
    }
}

@Composable
internal fun styledBrutalShadowColor(
    isDark: Boolean = PrismTheme.colors.isDark,
    inkColor: Color = PrismTheme.colors.textPrimary
): Color = inkColor.copy(alpha = if (isDark) 0.34f else 0.85f)

internal fun Modifier.prismGlassBackdropBlur(
    radius: Dp = 64.dp
): Modifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    this.blur(radius = radius, edgeTreatment = BlurredEdgeTreatment.Unbounded)
} else {
    this
}

/**
 * Adds a restrained diffused ambient glow inside featured cards to reinforce depth
 * without washing out text contrast.
 */
internal fun Modifier.prismGlassAmbientGlow(
    glowColor: Color,
    isDark: Boolean,
    intensity: Float = 1f,
    centerFraction: Offset = Offset(0.16f, 0.12f)
): Modifier = this.drawBehind {
    val peakAlpha = ((if (isDark) 0.14f else 0.09f) * intensity).coerceIn(0f, 0.24f)
    if (peakAlpha > 0f) {
        val radius = size.maxDimension * 0.78f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = peakAlpha),
                    glowColor.copy(alpha = peakAlpha * 0.32f),
                    Color.Transparent
                ),
                center = Offset(size.width * centerFraction.x, size.height * centerFraction.y),
                radius = radius
            ),
            radius = radius,
            center = Offset(size.width * centerFraction.x, size.height * centerFraction.y)
        )
    }
}

internal fun Modifier.prismGlassSheen(
    visualStyle: PrismVisualStyle,
    isDark: Boolean,
    glassTier: PrismGlassTier = PrismGlassTier.SUBTLE
): Modifier = if (visualStyle == PrismVisualStyle.GLASSY) {
    val topWashAlpha = when (glassTier) {
        PrismGlassTier.SUBTLE -> if (isDark) 0.10f else 0.42f
        PrismGlassTier.ELEVATED -> if (isDark) 0.14f else 0.52f
        PrismGlassTier.FLOATING -> if (isDark) 0.18f else 0.60f
    }
    val midWashAlpha = when (glassTier) {
        PrismGlassTier.SUBTLE -> if (isDark) 0.03f else 0.14f
        PrismGlassTier.ELEVATED -> if (isDark) 0.045f else 0.20f
        PrismGlassTier.FLOATING -> if (isDark) 0.06f else 0.24f
    }
    val bottomShadowAlpha = when (glassTier) {
        PrismGlassTier.SUBTLE -> if (isDark) 0.08f else 0.02f
        PrismGlassTier.ELEVATED -> if (isDark) 0.12f else 0.035f
        PrismGlassTier.FLOATING -> if (isDark) 0.16f else 0.05f
    }
    val topEdgeAlpha = when (glassTier) {
        PrismGlassTier.SUBTLE -> if (isDark) 0.20f else 0.62f
        PrismGlassTier.ELEVATED -> if (isDark) 0.30f else 0.78f
        PrismGlassTier.FLOATING -> if (isDark) 0.38f else 0.88f
    }
    val bottomEdgeColor = if (isDark) {
        Color.White.copy(
            alpha = when (glassTier) {
                PrismGlassTier.SUBTLE -> 0.06f
                PrismGlassTier.ELEVATED -> 0.09f
                PrismGlassTier.FLOATING -> 0.12f
            }
        )
    } else {
        Color.Black.copy(
            alpha = when (glassTier) {
                PrismGlassTier.SUBTLE -> 0.03f
                PrismGlassTier.ELEVATED -> 0.045f
                PrismGlassTier.FLOATING -> 0.06f
            }
        )
    }
    this
        .background(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = topWashAlpha),
                0.24f to Color.White.copy(alpha = midWashAlpha),
                0.62f to Color.Transparent,
                1f to Color.Black.copy(alpha = bottomShadowAlpha)
            )
        )
        .drawBehind {
            val strokePx = 1.dp.toPx()
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = topEdgeAlpha),
                        Color.Transparent
                    )
                ),
                start = Offset(size.width * 0.06f, strokePx * 0.5f),
                end = Offset(size.width * 0.94f, strokePx * 0.5f),
                strokeWidth = strokePx
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        bottomEdgeColor,
                        Color.Transparent
                    )
                ),
                start = Offset(size.width * 0.12f, size.height - strokePx * 0.5f),
                end = Offset(size.width * 0.88f, size.height - strokePx * 0.5f),
                strokeWidth = strokePx * 0.8f
            )
        }
} else {
    this
}

@Composable
fun PrismCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    containerColor: Color = PrismTheme.colors.surface,
    borderColor: Color = PrismTheme.colors.borderSubtle,
    glassTier: PrismGlassTier = if (containerColor == PrismTheme.colors.surfaceElevated) PrismGlassTier.ELEVATED else PrismGlassTier.SUBTLE,
    ambientGlowColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val visualStyle = PrismTheme.visualStyle
    val colors = PrismTheme.colors
    val emphasize = borderColor == colors.accent || borderColor == colors.danger
    val resolvedBg = styledSurfaceColor(containerColor, visualStyle, colors.isDark, glassTier)
    val resolvedBorder = styledBorderStroke(borderColor, visualStyle, colors.isDark, colors.textPrimary, emphasize, glassTier)
    val styledModifier = modifier.prismVisualShadow(
        visualStyle = visualStyle,
        shape = shape,
        shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
        offsetDp = 4.dp
    )
    val innerModifier = Modifier
        .then(
            if (ambientGlowColor != null) {
                Modifier.prismGlassAmbientGlow(
                    glowColor = ambientGlowColor,
                    isDark = colors.isDark,
                    intensity = if (visualStyle == PrismVisualStyle.GLASSY) 1f else 0.65f
                )
            } else Modifier
        )
        .prismGlassSheen(visualStyle, colors.isDark, glassTier)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = styledModifier,
            shape = shape,
            color = resolvedBg,
            border = resolvedBorder,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = innerModifier,
                content = content
            )
        }
    } else {
        Surface(
            modifier = styledModifier,
            shape = shape,
            color = resolvedBg,
            border = resolvedBorder,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = innerModifier,
                content = content
            )
        }
    }
}

@Composable
fun PrismDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = PrismTheme.colors.borderSubtle
    )
}

// ==========================================
// 2. Unified Screen Top Bar & Section Header
// ==========================================

@Composable
fun PrismTopBar(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    modifier: Modifier = Modifier,
    applyStatusBarPadding: Boolean = true,
    horizontalPadding: Dp = 16.dp,
    titleStyle: TextStyle = MaterialTheme.typography.headlineMedium,
    titleMaxLines: Int = 1,
    subtitleMaxLines: Int = 1
) {
    val colors = PrismTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
            .padding(horizontal = horizontalPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = titleStyle,
                maxLines = titleMaxLines,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Layout(
            content = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    content = actions
                )
            }
        ) { measurables, constraints ->
            val gapPx = 12.dp.roundToPx()
            val childMaxWidth = (constraints.maxWidth - gapPx).coerceAtLeast(0)
            val childConstraints = constraints.copy(minWidth = 0, maxWidth = childMaxWidth)
            val placeable = measurables.firstOrNull()?.measure(childConstraints)
            if (placeable == null || placeable.width == 0) {
                layout(0, 0) {}
            } else {
                layout(placeable.width + gapPx, placeable.height) {
                    placeable.placeRelative(gapPx, 0)
                }
            }
        }
    }
}

@Composable
fun PrismSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = PrismTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (actionLabel != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = colors.accent,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

// ==========================================
// 3. Buttons, Icon Buttons, Chips, Segments
// ==========================================

enum class PrismButtonStyle {
    PRIMARY,
    TONAL,
    OUTLINED,
    DESTRUCTIVE
}

@Composable
fun PrismButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: PrismButtonStyle = PrismButtonStyle.PRIMARY,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val shape = RoundedCornerShape(12.dp)
    val brutalShadowModifier = modifier.prismVisualShadow(
        visualStyle = visualStyle,
        shape = shape,
        shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
        offsetDp = 2.5.dp
    )

    when (style) {
        PrismButtonStyle.OUTLINED -> {
            OutlinedButton(
                onClick = onClick,
                enabled = enabled,
                modifier = brutalShadowModifier.height(48.dp),
                shape = shape,
                border = styledBorderStroke(colors.border, visualStyle, colors.isDark, colors.textPrimary),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (visualStyle == PrismVisualStyle.GLASSY) {
                        colors.surface.copy(alpha = if (colors.isDark) 0.40f else 0.55f)
                    } else {
                        Color.Transparent
                    },
                    contentColor = colors.textPrimary
                ),
                contentPadding = contentPadding
            ) {
                PrismButtonInner(text = text, icon = icon)
            }
        }

        else -> {
            val baseContainerColor = when (style) {
                PrismButtonStyle.PRIMARY -> colors.accent
                PrismButtonStyle.TONAL -> colors.surfaceContainer
                PrismButtonStyle.DESTRUCTIVE -> colors.danger
                PrismButtonStyle.OUTLINED -> Color.Transparent
            }
            val containerColor = if (visualStyle == PrismVisualStyle.GLASSY && style == PrismButtonStyle.TONAL) {
                styledSurfaceColor(baseContainerColor, visualStyle, colors.isDark)
            } else {
                baseContainerColor
            }
            val contentColor = when (style) {
                PrismButtonStyle.PRIMARY -> colors.onAccent
                PrismButtonStyle.TONAL -> colors.textPrimary
                PrismButtonStyle.DESTRUCTIVE -> Color.White
                PrismButtonStyle.OUTLINED -> colors.textPrimary
            }
            Button(
                onClick = onClick,
                enabled = enabled,
                modifier = brutalShadowModifier.height(48.dp),
                shape = shape,
                border = when (visualStyle) {
                    PrismVisualStyle.NEO_BRUTALISM -> BorderStroke(
                        2.dp,
                        colors.textPrimary.copy(alpha = if (colors.isDark) 0.85f else 0.92f)
                    )
                    PrismVisualStyle.GLASSY -> BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (colors.isDark) 0.28f else 0.72f),
                                Color.White.copy(alpha = if (colors.isDark) 0.10f else 0.36f)
                            )
                        )
                    )
                    PrismVisualStyle.DEFAULT -> null
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = containerColor,
                    contentColor = contentColor,
                    disabledContainerColor = colors.surfaceContainer.copy(alpha = 0.5f),
                    disabledContentColor = colors.textMuted
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp
                ),
                contentPadding = contentPadding
            ) {
                PrismButtonInner(text = text, icon = icon)
            }
        }
    }
}

@Composable
private fun PrismButtonInner(text: String, icon: ImageVector?) {
    if (icon != null) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun PrismIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = PrismTheme.colors.surface,
    contentColor: Color = PrismTheme.colors.textPrimary,
    borderColor: Color = PrismTheme.colors.borderSubtle,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    glassTier: PrismGlassTier = PrismGlassTier.SUBTLE
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val shape = RoundedCornerShape(12.dp)
    Surface(
        onClick = onClick,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = shape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 2.dp
            )
            .size(size),
        shape = shape,
        color = styledSurfaceColor(containerColor, visualStyle, colors.isDark, glassTier),
        border = if (borderColor != Color.Transparent) {
            styledBorderStroke(borderColor, visualStyle, colors.isDark, colors.textPrimary, glassTier = glassTier)
        } else null
    ) {
        Box(
            modifier = Modifier.prismGlassSheen(visualStyle, colors.isDark, glassTier),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun PrismChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    useMonospace: Boolean = false
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val shape = RoundedCornerShape(12.dp)
    val bg = styledSurfaceColor(if (selected) colors.accentSoft else colors.surface, visualStyle, colors.isDark)
    val border = if (selected) colors.accent else colors.borderSubtle
    val fg = if (selected) colors.accent else colors.textSecondary

    Surface(
        onClick = onClick,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = shape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 2.dp
            )
            .height(36.dp),
        shape = shape,
        color = bg,
        border = styledBorderStroke(border, visualStyle, colors.isDark, colors.textPrimary, emphasizeBorder = selected)
    ) {
        Row(
            modifier = Modifier
                .prismGlassSheen(visualStyle, colors.isDark)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = label,
                color = fg,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontFamily = if (useMonospace) JetBrainsMonoFontFamily else PlusJakartaFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun <T> PrismSegmentedControl(
    items: List<T>,
    selectedItem: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String? = null
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = modifier
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = shape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 2.dp
            )
            .fillMaxWidth(),
        shape = shape,
        color = styledSurfaceColor(colors.surfaceContainer, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.borderSubtle, visualStyle, colors.isDark, colors.textPrimary)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEach { item ->
                val selected = item == selectedItem
                val label = labelProvider(item)
                Surface(
                    onClick = { onSelect(item) },
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .then(
                            if (testTagPrefix != null) {
                                Modifier.testTag("${testTagPrefix}_${label.lowercase().replace(" ", "_")}")
                            } else Modifier
                        ),
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) {
                        if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) colors.accentSoft else colors.surface
                    } else Color.Transparent,
                    border = if (selected) {
                        styledBorderStroke(
                            if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) colors.accent else colors.borderSubtle,
                            visualStyle,
                            colors.isDark,
                            colors.textPrimary,
                            emphasizeBorder = visualStyle == PrismVisualStyle.NEO_BRUTALISM
                        )
                    } else null
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            color = if (selected) colors.textPrimary else colors.textSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontFamily = PlusJakartaFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// 4. Unified Search & Text Inputs
// ==========================================

@Composable
fun PrismSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    useMonospace: Boolean = false
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val reducedMotion = PrismTheme.prefersReducedMotion
    val shape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) colors.accent else colors.borderSubtle,
        animationSpec = tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)),
        label = "search_border_color"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isFocused) colors.accent else colors.textMuted,
        animationSpec = tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)),
        label = "search_icon_tint"
    )
    Surface(
        modifier = modifier
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = shape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 2.dp
            )
            .fillMaxWidth()
            .height(48.dp),
        shape = shape,
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        border = styledBorderStroke(borderColor, visualStyle, colors.isDark, colors.textPrimary, emphasizeBorder = isFocused)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = if (value.isNotEmpty()) 0.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = colors.textMuted,
                        fontSize = 14.sp,
                        fontFamily = PlusJakartaFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    interactionSource = interactionSource,
                    textStyle = TextStyle(
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontFamily = if (useMonospace) JetBrainsMonoFontFamily else PlusJakartaFontFamily
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            AnimatedVisibility(
                visible = value.isNotEmpty(),
                enter = fadeIn(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))) +
                    scaleIn(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)), initialScale = 0.8f),
                exit = fadeOut(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))) +
                    scaleOut(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)), targetScale = 0.8f)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { onValueChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear search",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PrismTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    useMonospace: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    darkSurface: Boolean = false,
    isError: Boolean = false,
    isSuccess: Boolean = false,
    supportingText: String? = null
) {
    val visualStyle = PrismTheme.visualStyle
    val reducedMotion = PrismTheme.prefersReducedMotion
    val isDarkSurface = darkSurface || PrismTheme.colors.isDark
    val bg = styledSurfaceColor(
        if (darkSurface) PlayerPalette.surfaceSubtle else PrismTheme.colors.surfaceSubtle,
        visualStyle,
        isDarkSurface
    )
    val baseBorder = if (darkSurface) PlayerPalette.border else PrismTheme.colors.border
    val textPrimary = if (darkSurface) PlayerPalette.textPrimary else PrismTheme.colors.textPrimary
    val textMuted = if (darkSurface) PlayerPalette.textMuted else PrismTheme.colors.textMuted
    val accent = if (darkSurface) PlayerPalette.accent else PrismTheme.colors.accent
    val errorColor = PrismTheme.colors.danger
    val successColor = PrismTheme.colors.success
    val shape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val targetBorder = when {
        isError -> errorColor
        isSuccess -> successColor
        isFocused -> accent
        else -> baseBorder
    }
    val border by animateColorAsState(
        targetValue = targetBorder,
        animationSpec = tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)),
        label = "textfield_border_color"
    )
    val leadingTint by animateColorAsState(
        targetValue = when {
            isError -> errorColor
            isSuccess -> successColor
            isFocused -> accent
            else -> textMuted
        },
        animationSpec = tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)),
        label = "textfield_icon_tint"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (singleLine) Modifier.height(48.dp) else Modifier),
            shape = shape,
            color = bg,
            border = styledBorderStroke(
                border,
                visualStyle,
                isDarkSurface,
                textPrimary,
                emphasizeBorder = isFocused || isError || isSuccess
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = if (singleLine) 0.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = leadingTint,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = textMuted,
                            fontSize = 14.sp,
                            fontFamily = if (useMonospace) JetBrainsMonoFontFamily else PlusJakartaFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = singleLine,
                        interactionSource = interactionSource,
                        textStyle = TextStyle(
                            color = textPrimary,
                            fontSize = 14.sp,
                            fontFamily = if (useMonospace) JetBrainsMonoFontFamily else PlusJakartaFontFamily
                        ),
                        cursorBrush = SolidColor(if (isError) errorColor else accent),
                        keyboardOptions = keyboardOptions,
                        keyboardActions = keyboardActions,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (trailing != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    trailing()
                }
            }
        }
        AnimatedVisibility(
            visible = !supportingText.isNullOrBlank(),
            enter = expandVertically(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))) +
                fadeIn(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))),
            exit = shrinkVertically(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))) +
                fadeOut(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)))
        ) {
            Text(
                text = supportingText.orEmpty(),
                color = when {
                    isError -> errorColor
                    isSuccess -> successColor
                    else -> textMuted
                },
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
        }
    }
}

// ==========================================
// 5. Dialogs, Bottom Sheets, Popups, Empty State
// ==========================================

@Suppress("DEPRECATION")
@Composable
private fun ConfigureFullBleedDialogWindow(darkSurface: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val dialogWindow = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
            dialogWindow.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            dialogWindow.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            dialogWindow.setDimAmount(0f)
            dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            dialogWindow.addFlags(
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            )
            val attrs = dialogWindow.attributes
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                attrs.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                attrs.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            dialogWindow.attributes = attrs
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                dialogWindow.statusBarColor = AndroidColor.TRANSPARENT
                dialogWindow.navigationBarColor = AndroidColor.TRANSPARENT
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                dialogWindow.isStatusBarContrastEnforced = false
                dialogWindow.isNavigationBarContrastEnforced = false
            }
            val controller = WindowCompat.getInsetsController(dialogWindow, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = !darkSurface
        }
    }
}

@Composable
fun PrismDialog(
    onDismissRequest: () -> Unit,
    darkSurface: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val visualStyle = PrismTheme.visualStyle
    val isDarkSurface = darkSurface || PrismTheme.colors.isDark
    val inkColor = if (darkSurface) PlayerPalette.textPrimary else PrismTheme.colors.textPrimary
    val bg = styledSurfaceColor(
        if (darkSurface) PlayerPalette.surface else PrismTheme.colors.surfaceElevated,
        visualStyle,
        isDarkSurface,
        PrismGlassTier.FLOATING
    )
    val border = if (darkSurface) PlayerPalette.border else PrismTheme.colors.border
    val dialogShape = RoundedCornerShape(22.dp)

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ConfigureFullBleedDialogWindow(darkSurface = darkSurface)
        val scrimColor = if (darkSurface) PlayerPalette.scrimTop else PrismTheme.colors.scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest
                )
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .prismVisualShadow(
                        visualStyle = visualStyle,
                        shape = dialogShape,
                        shadowColor = styledBrutalShadowColor(isDarkSurface, inkColor),
                        offsetDp = 4.dp
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = dialogShape,
                color = bg,
                border = styledBorderStroke(border, visualStyle, isDarkSurface, inkColor, glassTier = PrismGlassTier.FLOATING),
                shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 12.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .prismGlassSheen(visualStyle, isDarkSurface, PrismGlassTier.FLOATING)
                        .padding(22.dp),
                    content = content
                )
            }
        }
    }
}

/**
 * True when the enclosing [PrismBottomSheet] has enough safe horizontal container width
 * (e.g., landscape phone or tablet) to render a balanced multi-column weighted layout.
 */
val LocalSheetWideLayout = compositionLocalOf { false }

/**
 * When true, [PrismBottomSheet] renders directly inside the host edge-to-edge Activity root Box
 * instead of spawning a separate Android Dialog window. This guarantees 100% full-bleed notch
 * coverage and live WindowInsets / orientation responsiveness across all OEM Android devices.
 */
val LocalUseInWindowSheetOverlay = compositionLocalOf { false }

@Composable
fun PrismBottomSheet(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    darkSurface: Boolean = false,
    scrollable: Boolean = false,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit
) {
    if (LocalUseInWindowSheetOverlay.current) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(100f)
        ) {
            PrismBottomSheetContent(
                title = title,
                subtitle = subtitle,
                onDismiss = onDismiss,
                darkSurface = darkSurface,
                scrollable = scrollable,
                scrollState = scrollState,
                content = content
            )
        }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            ConfigureFullBleedDialogWindow(darkSurface = darkSurface)
            PrismBottomSheetContent(
                title = title,
                subtitle = subtitle,
                onDismiss = onDismiss,
                darkSurface = darkSurface,
                scrollable = scrollable,
                scrollState = scrollState,
                content = content
            )
        }
    }
}

@Composable
private fun PrismBottomSheetContent(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    darkSurface: Boolean = false,
    scrollable: Boolean = false,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit
) {
    val bg = if (darkSurface) PlayerPalette.surface else PrismTheme.colors.surfaceElevated
    val border = if (darkSurface) PlayerPalette.border else PrismTheme.colors.borderSubtle
    val textPrimary = if (darkSurface) PlayerPalette.textPrimary else PrismTheme.colors.textPrimary
    val textSecondary = if (darkSurface) PlayerPalette.textSecondary else PrismTheme.colors.textSecondary
    val handleColor = if (darkSurface) PlayerPalette.borderStrong else PrismTheme.colors.border
    val scrimColor = if (darkSurface) PlayerPalette.scrimTop else PrismTheme.colors.scrim

    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val safeDrawingPadding = WindowInsets.safeDrawing.asPaddingValues()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val cutoutBottom = WindowInsets.displayCutout.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()

    val topSafeInset = safeDrawingPadding.calculateTopPadding()
    val startSafeInset = safeDrawingPadding.calculateStartPadding(layoutDirection)
    val endSafeInset = safeDrawingPadding.calculateEndPadding(layoutDirection)
    val sheetBottomInset = (maxOf(navBottom, cutoutBottom) - imeBottom).coerceAtLeast(0.dp)

    val sheetOffsetY = remember { Animatable(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(with(density) { 420.dp.toPx() }) }
    var lastDragVelocityPx by remember { mutableFloatStateOf(0f) }
    val baseDismissThresholdPx = with(density) { 88.dp.toPx() }

    fun settleOrDismissSheet(velocityY: Float = 0f) {
        val thresholdPx = minOf(
            baseDismissThresholdPx,
            (sheetHeightPx * 0.22f).coerceAtLeast(with(density) { 52.dp.toPx() })
        )
        val shouldDismiss = sheetOffsetY.value >= thresholdPx ||
            (sheetOffsetY.value >= with(density) { 24.dp.toPx() } && velocityY >= 780f)
        if (shouldDismiss) {
            coroutineScope.launch {
                sheetOffsetY.animateTo(
                    targetValue = sheetHeightPx.coerceAtLeast(320f),
                    animationSpec = tween(durationMillis = 165)
                )
                onDismiss()
            }
        } else {
            coroutineScope.launch {
                sheetOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
        }
    }

    val sheetNestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && sheetOffsetY.value > 0f && available.y < 0f) {
                    val consumedY = maxOf(available.y, -sheetOffsetY.value)
                    coroutineScope.launch {
                        sheetOffsetY.snapTo((sheetOffsetY.value + consumedY).coerceAtLeast(0f))
                    }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    coroutineScope.launch {
                        sheetOffsetY.snapTo((sheetOffsetY.value + available.y).coerceAtLeast(0f))
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (sheetOffsetY.value > 0f) {
                    settleOrDismissSheet(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (sheetOffsetY.value > 0f) {
                    settleOrDismissSheet(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val dragProgress = (sheetOffsetY.value / sheetHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val dynamicScrimColor = scrimColor.copy(
        alpha = (scrimColor.alpha * (1f - dragProgress * 0.65f)).coerceIn(0.12f, 1f)
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed edge-to-edge backdrop covers behind top/side notches, status bar, and nav bar
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(dynamicScrimColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )

        // Measure responsive sheet bounds strictly inside safe drawing & IME area
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = topSafeInset,
                    start = startSafeInset,
                    end = endSafeInset
                )
                .imePadding()
        ) {
            val isLandscape = maxWidth > maxHeight
            val isWideSheet = maxWidth >= 520.dp && (isLandscape || maxWidth >= 600.dp)
            val maxSheetHeight = (maxHeight * if (isLandscape) 0.94f else 0.88f).coerceAtMost(maxHeight)
            val maxSheetWidth = if (isWideSheet) 760.dp else 560.dp
            val horizontalEdgeMargin = if (isWideSheet) 12.dp else 0.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Flexible top scrim region absorbs unused vertical space cleanly
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss
                        )
                )

                val visualStyle = PrismTheme.visualStyle
                val isDarkSurface = darkSurface || PrismTheme.colors.isDark
                val sheetBg = styledSurfaceColor(bg, visualStyle, isDarkSurface, PrismGlassTier.FLOATING)
                val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

                Surface(
                    modifier = Modifier
                        .padding(horizontal = horizontalEdgeMargin)
                        .fillMaxWidth()
                        .widthIn(max = maxSheetWidth)
                        .heightIn(max = maxSheetHeight)
                        .onSizeChanged { size ->
                            if (size.height > 0) {
                                sheetHeightPx = size.height.toFloat()
                            }
                        }
                        .offset { IntOffset(0, sheetOffsetY.value.roundToInt()) }
                        .nestedScroll(sheetNestedScrollConnection)
                        .pointerInput(scrollable) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    lastDragVelocityPx = 0f
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    val canDragSheet = !scrollable || scrollState.value == 0 || sheetOffsetY.value > 0f
                                    if (canDragSheet && (dragAmount > 0f || sheetOffsetY.value > 0f)) {
                                        change.consume()
                                        lastDragVelocityPx = dragAmount * 45f
                                        coroutineScope.launch {
                                            sheetOffsetY.snapTo((sheetOffsetY.value + dragAmount).coerceAtLeast(0f))
                                        }
                                    }
                                },
                                onDragEnd = {
                                    if (sheetOffsetY.value > 0f) {
                                        settleOrDismissSheet(lastDragVelocityPx)
                                    }
                                },
                                onDragCancel = {
                                    if (sheetOffsetY.value > 0f) {
                                        settleOrDismissSheet(0f)
                                    }
                                }
                            )
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("prism_bottom_sheet_surface"),
                    shape = sheetShape,
                    color = sheetBg,
                    border = styledBorderStroke(border, visualStyle, isDarkSurface, textPrimary, glassTier = PrismGlassTier.FLOATING),
                    shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .prismGlassSheen(visualStyle, isDarkSurface, PrismGlassTier.FLOATING)
                            .padding(bottom = sheetBottomInset)
                            .padding(
                                horizontal = if (isLandscape) 18.dp else 20.dp,
                                vertical = if (isLandscape) 10.dp else 14.dp
                            )
                    ) {
                        // Drag handle + header region (always draggable to dismiss even when inner content is scrolled)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            lastDragVelocityPx = 0f
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            if (dragAmount > 0f || sheetOffsetY.value > 0f) {
                                                change.consume()
                                                lastDragVelocityPx = dragAmount * 48f
                                                coroutineScope.launch {
                                                    sheetOffsetY.snapTo((sheetOffsetY.value + dragAmount).coerceAtLeast(0f))
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            settleOrDismissSheet(lastDragVelocityPx)
                                        },
                                        onDragCancel = {
                                            settleOrDismissSheet(0f)
                                        }
                                    )
                                }
                                .testTag("sheet_drag_header")
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .width(36.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(handleColor)
                                    .testTag("sheet_drag_handle")
                            )
                            Spacer(modifier = Modifier.height(if (isLandscape) 8.dp else 12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        color = textPrimary,
                                        fontSize = if (isLandscape) 16.sp else 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!subtitle.isNullOrBlank()) {
                                        Text(
                                            text = subtitle,
                                            color = textSecondary,
                                            fontSize = 12.sp,
                                            fontFamily = PlusJakartaFontFamily,
                                            maxLines = if (isLandscape) 1 else 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(if (darkSurface) PlayerPalette.surfaceElevated else PrismTheme.colors.surfaceContainer)
                                        .clickable(onClick = onDismiss)
                                        .testTag("sheet_close_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close",
                                        tint = textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(if (isLandscape) 10.dp else 14.dp))
                        CompositionLocalProvider(LocalSheetWideLayout provides isWideSheet) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier),
                                content = content
                            )
                        }
                        Spacer(modifier = Modifier.height(if (isLandscape) 4.dp else 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun PrismPopupMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    darkSurface: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val bg = if (darkSurface) PlayerPalette.surfaceElevated else PrismTheme.colors.surfaceElevated
    val border = if (darkSurface) PlayerPalette.border else PrismTheme.colors.border
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier
            .background(bg, RoundedCornerShape(14.dp))
            .border(1.dp, border, RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        containerColor = bg,
        shadowElevation = 8.dp,
        content = content
    )
}

@Composable
fun PrismEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = PrismTheme.colors
    val reducedMotion = PrismTheme.prefersReducedMotion
    val entranceProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            entranceProgress.snapTo(1f)
        } else {
            entranceProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = PrismMotion.EmphasizedMs, easing = FastOutSlowInEasing)
            )
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val t = entranceProgress.value
                alpha = t
                val s = 0.96f + 0.04f * t
                scaleX = s
                scaleY = s
                translationY = (1f - t) * 14f
            }
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = title,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Text(
            text = description,
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onActionClick != null) {
            Spacer(modifier = Modifier.height(4.dp))
            PrismButton(
                text = actionLabel,
                onClick = onActionClick
            )
        }
    }
}

// ==========================================
// 6. Precision Slider (Player & Settings)
// ==========================================

@Composable
fun PrismSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    bufferedValue: Float = 0f,
    accentColor: Color = PrismTheme.colors.accent,
    trackColor: Color = PrismTheme.colors.border,
    bufferedColor: Color = PrismTheme.colors.textMuted.copy(alpha = 0.45f),
    thumbColor: Color = Color.White,
    trackHeight: Dp = 4.dp
) {
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                    onValueChange(fraction)
                    onValueChangeFinished?.invoke()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        isDragging = false
                        onValueChangeFinished?.invoke()
                    },
                    onDragCancel = {
                        isDragging = false
                        onValueChangeFinished?.invoke()
                    }
                ) { change, _ ->
                    change.consume()
                    val fraction = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                    onValueChange(fraction)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val h = if (isDragging) (trackHeight + 1.5.dp).toPx() else trackHeight.toPx()
            val y = (size.height - h) / 2f
            val r = CornerRadius(h / 2f, h / 2f)

            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, y),
                size = Size(size.width, h),
                cornerRadius = r
            )

            val bufW = size.width * bufferedValue.coerceIn(0f, 1f)
            if (bufW > 0f) {
                drawRoundRect(
                    color = bufferedColor,
                    topLeft = Offset(0f, y),
                    size = Size(bufW, h),
                    cornerRadius = r
                )
            }

            val fillW = size.width * value.coerceIn(0f, 1f)
            if (fillW > 0f) {
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(0f, y),
                    size = Size(fillW, h),
                    cornerRadius = r
                )
            }

            val thumbR = if (isDragging) 8.5.dp.toPx() else 6.5.dp.toPx()
            val thumbX = fillW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
            val cy = size.height / 2f
            if (isDragging) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.25f),
                    radius = thumbR * 1.65f,
                    center = Offset(thumbX, cy)
                )
            }
            drawCircle(
                color = thumbColor,
                radius = thumbR,
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = accentColor,
                radius = thumbR * 0.45f,
                center = Offset(thumbX, cy)
            )
        }
    }
}

// ==========================================
// 7. Media Thumbnails & Cards
// ==========================================

@Composable
fun VideoThumbnailPreview(
    uriString: String,
    isStream: Boolean,
    isAudio: Boolean = false,
    title: String = "",
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    showMonogramBadge: Boolean = true
) {
    val context = LocalContext.current
    var bitmap by remember(uriString, isAudio) {
        mutableStateOf(VideoThumbnailLoader.getCached(uriString, isAudio))
    }

    LaunchedEffect(uriString, isStream, isAudio) {
        if (bitmap == null) {
            bitmap = VideoThumbnailLoader.loadThumbnail(
                context = context,
                uriString = uriString,
                isStream = isStream,
                isAudio = isAudio
            )
        }
    }

    val kind = when {
        isAudio -> MediaThumbnailKind.MUSIC
        isStream -> MediaThumbnailKind.STREAM
        else -> MediaThumbnailKind.VIDEO
    }

    Box(
        modifier = modifier.background(PrismTheme.colors.surfaceContainer),
        contentAlignment = Alignment.Center
    ) {
        val loadedBitmap = bitmap
        if (loadedBitmap != null) {
            Image(
                bitmap = loadedBitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            PrismProceduralThumbnail(
                title = title,
                uriString = uriString,
                kind = kind,
                showMonogramBadge = showMonogramBadge,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun PrismMediaCard(
    title: String,
    subtitle: String,
    uriString: String,
    durationMs: Long,
    isStream: Boolean = false,
    isAudio: Boolean = false,
    badgeLabel: String? = null,
    progressFraction: Float? = null,
    isFavorite: Boolean = false,
    onFavoriteClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    PrismCard(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        onClick = onClick
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
        ) {
            VideoThumbnailPreview(
                uriString = uriString,
                isStream = isStream,
                isAudio = isAudio,
                title = title,
                contentDescription = title,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, PlayerPalette.scrimBottom.copy(alpha = 0.72f)),
                            startY = 90f
                        )
                    )
            )

            if (!badgeLabel.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(PlayerPalette.overlayPill)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeLabel,
                        color = if (isStream) PlayerPalette.accent else PlayerPalette.success,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }

            if (onFavoriteClick != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(PlayerPalette.overlayPill)
                        .clickable(onClick = onFavoriteClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                        tint = if (isFavorite) PlayerPalette.danger else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(PlayerPalette.overlayPill)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = formatDuration(durationMs),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }

            if (progressFraction != null && progressFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(PlayerPalette.trackInactive)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(colors.accent)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PrismMediaListRow(
    title: String,
    subtitle: String,
    uriString: String,
    durationMs: Long,
    isStream: Boolean = false,
    isAudio: Boolean = false,
    progressFraction: Float? = null,
    isFavorite: Boolean? = null,
    onFavoriteClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    trailing: (@Composable BoxScope.() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val colors = PrismTheme.colors
    val reducedMotion = PrismTheme.prefersReducedMotion
    val rowShape = RoundedCornerShape(14.dp)
    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 0.985f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "media_row_selection_scale"
    )
    val animatedContainerColor by animateColorAsState(
        targetValue = if (isSelected) colors.accentSoft.copy(alpha = 0.28f) else colors.surface,
        animationSpec = tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)),
        label = "media_row_selection_bg"
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = if (isSelected) colors.accent else colors.borderSubtle,
        animationSpec = tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)),
        label = "media_row_selection_border"
    )
    PrismCard(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = selectionScale
                scaleY = selectionScale
            }
            .then(
                if (onLongClick != null) {
                    Modifier
                        .clip(rowShape)
                        .combinedClickable(
                            onClick = onClick,
                            onLongClick = onLongClick
                        )
                } else Modifier
            ),
        shape = rowShape,
        containerColor = animatedContainerColor,
        borderColor = animatedBorderColor,
        onClick = if (onLongClick == null) onClick else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = fadeIn(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))) +
                    scaleIn(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)), initialScale = 0.7f),
                exit = fadeOut(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))) +
                    scaleOut(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)), targetScale = 0.7f)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) colors.accent else colors.surfaceContainer)
                        .border(
                            width = if (isSelected) 0.dp else 1.5.dp,
                            color = if (isSelected) colors.accent else colors.border,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSelected,
                        enter = scaleIn(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)), initialScale = 0.5f) +
                            fadeIn(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))),
                        exit = scaleOut(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)), targetScale = 0.5f) +
                            fadeOut(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = colors.onAccent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .width(104.dp)
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                VideoThumbnailPreview(
                    uriString = uriString,
                    isStream = isStream,
                    isAudio = isAudio,
                    title = title,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize()
                )
                if (durationMs > 0L) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(PlayerPalette.overlayPill)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = formatDuration(durationMs),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }
                if (progressFraction != null && progressFraction > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(PlayerPalette.trackInactive)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                                .height(3.dp)
                                .background(colors.accent)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isSelectionMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isFavorite != null && onFavoriteClick != null) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onFavoriteClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                                tint = if (isFavorite) colors.danger else colors.textMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (onMoreClick != null) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onMoreClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More options",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (trailing != null) {
                        Box(content = trailing)
                    }
                }
            }
        }
    }
}

@Composable
fun rememberPrismShimmerBrush(spanPx: Float = 960f): Brush {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val reducedMotion = PrismTheme.prefersReducedMotion

    val baseColor = when (visualStyle) {
        PrismVisualStyle.GLASSY -> colors.surfaceContainer.copy(alpha = if (colors.isDark) 0.58f else 0.68f)
        else -> colors.surfaceContainer
    }
    if (reducedMotion) {
        return SolidColor(baseColor)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "prism_shimmer_transition")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "prism_shimmer_progress"
    )
    val highlightColor = if (colors.isDark) {
        lerp(colors.surfaceContainer, Color.White, 0.14f)
    } else {
        lerp(colors.surfaceContainer, Color.White, 0.68f)
    }

    val safeSpan = spanPx.coerceAtLeast(320f)
    val startX = -safeSpan + (progress * safeSpan * 2.4f)
    val endX = startX + (safeSpan * 0.72f)
    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(startX, 0f),
        end = Offset(endX, safeSpan * 0.36f)
    )
}

@Composable
fun PrismShimmerBar(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(6.dp),
    brush: Brush = rememberPrismShimmerBrush()
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

@Composable
fun PrismMediaCardSkeleton(
    modifier: Modifier = Modifier,
    shimmerBrush: Brush = rememberPrismShimmerBrush()
) {
    PrismCard(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(shimmerBrush)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .height(14.dp)
            )
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = RoundedCornerShape(5.dp),
                modifier = Modifier
                    .fillMaxWidth(0.48f)
                    .height(11.dp)
            )
        }
    }
}

@Composable
fun PrismMediaSectionShimmerRow(
    cardWidth: Dp = 216.dp,
    count: Int = 3,
    keyPrefix: String = "media_section_shimmer",
    modifier: Modifier = Modifier
) {
    val shimmerBrush = rememberPrismShimmerBrush()
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false
    ) {
        items(count = count, key = { "${keyPrefix}_$it" }) {
            PrismMediaCardSkeleton(
                modifier = Modifier.width(cardWidth),
                shimmerBrush = shimmerBrush
            )
        }
    }
}

@Composable
fun PrismMediaListRowSkeleton(
    modifier: Modifier = Modifier,
    shimmerBrush: Brush = rememberPrismShimmerBrush()
) {
    PrismCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .width(104.dp)
                    .aspectRatio(16f / 10f)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .height(15.dp)
                )
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = RoundedCornerShape(5.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.52f)
                        .height(11.dp)
                )
            }
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = CircleShape,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
fun PrismCompactEntryCardSkeleton(
    modifier: Modifier = Modifier,
    showLeadingSquare: Boolean = true,
    shimmerBrush: Brush = rememberPrismShimmerBrush()
) {
    PrismCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showLeadingSquare) {
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(44.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .height(15.dp)
                )
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = RoundedCornerShape(5.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.40f)
                        .height(11.dp)
                )
            }
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = CircleShape,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
fun PrismStreamListCardShimmer(
    rowCount: Int = 2,
    modifier: Modifier = Modifier,
    shimmerBrush: Brush = rememberPrismShimmerBrush()
) {
    PrismCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        repeat(rowCount.coerceAtLeast(1)) { idx ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PrismShimmerBar(
                        brush = shimmerBrush,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .fillMaxWidth(if (idx % 2 == 0) 0.56f else 0.68f)
                            .height(14.dp)
                    )
                    PrismShimmerBar(
                        brush = shimmerBrush,
                        shape = RoundedCornerShape(5.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .height(10.dp)
                    )
                }
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = CircleShape,
                    modifier = Modifier.size(30.dp)
                )
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = CircleShape,
                    modifier = Modifier.size(30.dp)
                )
            }
            if (idx < rowCount - 1) {
                PrismDivider(modifier = Modifier.padding(horizontal = 14.dp))
            }
        }
    }
}

@Composable
fun PrismIptvChannelListSkeleton(
    modifier: Modifier = Modifier,
    shimmerBrush: Brush = rememberPrismShimmerBrush()
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.borderSubtle, visualStyle, colors.isDark, colors.textPrimary),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .width(88.dp)
                    .height(62.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(15.dp)
                )
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = RoundedCornerShape(5.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.50f)
                        .height(11.dp)
                )
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.36f)
                        .height(9.dp)
                )
            }
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = CircleShape,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

@Composable
fun PrismIptvChannelGridCardSkeleton(
    modifier: Modifier = Modifier,
    shimmerBrush: Brush = rememberPrismShimmerBrush()
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = modifier.height(236.dp),
        shape = shape,
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.borderSubtle, visualStyle, colors.isDark, colors.textPrimary),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.82f)
                        .height(14.dp)
                )
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = RoundedCornerShape(5.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.58f)
                        .height(11.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .width(64.dp)
                        .height(16.dp)
                )
                PrismShimmerBar(
                    brush = shimmerBrush,
                    shape = CircleShape,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
fun PrismBadge(
    text: String,
    color: Color = PrismTheme.colors.accent,
    containerColor: Color = PrismTheme.colors.accentSoft,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1
        )
    }
}
