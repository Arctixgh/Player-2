package com.prismplay.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.viewmodel.AppDestination
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Tracks a pair of lead/trail indices so liquid metaballs and magnetic underlines stretch
 * organically while transitioning between destinations, then snap into a unified shape.
 */
@Composable
private fun rememberDualSpringNavIndices(selectedIndex: Int): Pair<Float, Float> {
    val swipeOverride = LocalNavSwipeOverrideIndex.current
    val prefersReducedMotion = PrismTheme.prefersReducedMotion
    val lead = remember { Animatable(selectedIndex.toFloat()) }
    val trail = remember { Animatable(selectedIndex.toFloat()) }

    LaunchedEffect(selectedIndex, prefersReducedMotion) {
        if (swipeOverride == null) {
            val target = selectedIndex.toFloat()
            if (prefersReducedMotion) {
                lead.snapTo(target)
                trail.snapTo(target)
            } else {
                launch {
                    lead.animateTo(
                        targetValue = target,
                        animationSpec = spring(
                            dampingRatio = 0.78f,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
                launch {
                    trail.animateTo(
                        targetValue = target,
                        animationSpec = spring(
                            dampingRatio = 0.74f,
                            stiffness = 210f
                        )
                    )
                }
            }
        }
    }

    LaunchedEffect(swipeOverride) {
        if (swipeOverride != null) {
            lead.snapTo(swipeOverride)
            trail.snapTo(swipeOverride)
        } else {
            val target = selectedIndex.toFloat()
            if (prefersReducedMotion) {
                lead.snapTo(target)
                trail.snapTo(target)
            } else {
                launch {
                    lead.animateTo(
                        targetValue = target,
                        animationSpec = spring(
                            dampingRatio = 0.8f,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
                launch {
                    trail.animateTo(
                        targetValue = target,
                        animationSpec = spring(
                            dampingRatio = 0.74f,
                            stiffness = 210f
                        )
                    )
                }
            }
        }
    }

    return if (swipeOverride != null) {
        swipeOverride to swipeOverride
    } else {
        lead.value to trail.value
    }
}

/**
 * Design 03: Liquid Navigation — Stadium pill rail featuring a gooey metaball bridge that
 * stretches smoothly between destinations as a curved liquid droplet before settling.
 */
@Composable
internal fun LiquidNavigationNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val height = if (compactMode || !showLabels) 56.dp else 64.dp
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val (leadIndex, trailIndex) = rememberDualSpringNavIndices(selectedIndex)
    val liquidPath = remember { Path() }

    Surface(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = CircleShape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 3.dp
            )
            .height(height)
            .testTag("prism_nav_liquid_navigation"),
        shape = CircleShape,
        color = styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.border, visualStyle, colors.isDark, colors.textPrimary),
        shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 10.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            if (items.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(height)
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    val count = items.size
                    val slotWidth = size.width / count.toFloat()
                    val visualLead = if (isRtl) (count - 1 - leadIndex) else leadIndex
                    val visualTrail = if (isRtl) (count - 1 - trailIndex) else trailIndex
                    val c1 = slotWidth * (min(visualLead, visualTrail) + 0.5f)
                    val c2 = slotWidth * (max(visualLead, visualTrail) + 0.5f)
                    val dist = (c2 - c1).coerceAtLeast(0f)
                    val cy = size.height / 2f
                    val halfW = (slotWidth * 0.46f).coerceAtLeast(20.dp.toPx())
                    val halfH = (size.height * 0.48f).coerceAtLeast(14.dp.toPx())

                    val liquidBrush = Brush.horizontalGradient(
                        colors = listOf(
                            colors.accent.copy(alpha = 0.94f),
                            colors.accent
                        )
                    )

                    if (dist < 1.5f) {
                        val center = (c1 + c2) * 0.5f
                        val left = (center - halfW).coerceAtLeast(0f)
                        val right = (center + halfW).coerceAtMost(size.width)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.16f),
                                    Color.Transparent
                                ),
                                center = Offset(center, cy),
                                radius = halfW * 1.15f
                            ),
                            radius = halfW * 1.15f,
                            center = Offset(center, cy)
                        )
                        drawRoundRect(
                            brush = liquidBrush,
                            topLeft = Offset(left, cy - halfH),
                            size = Size((right - left).coerceAtLeast(1f), halfH * 2f),
                            cornerRadius = CornerRadius(halfH, halfH)
                        )
                    } else {
                        val midX = (c1 + c2) * 0.5f
                        val stretchRatio = (dist / (slotWidth * 1.35f)).coerceIn(0f, 1f)
                        val neckHalfH = halfH * (1f - 0.56f * stretchRatio)
                        val capReach = halfW * (1f - 0.08f * stretchRatio)
                        val leftOuter = (c1 - capReach).coerceAtLeast(0f)
                        val rightOuter = (c2 + capReach).coerceAtMost(size.width)

                        liquidPath.reset()
                        liquidPath.moveTo(c1, cy - halfH)
                        liquidPath.cubicTo(
                            c1 + (midX - c1) * 0.46f, cy - halfH,
                            midX - (midX - c1) * 0.36f, cy - neckHalfH,
                            midX, cy - neckHalfH
                        )
                        liquidPath.cubicTo(
                            midX + (c2 - midX) * 0.36f, cy - neckHalfH,
                            c2 - (c2 - midX) * 0.46f, cy - halfH,
                            c2, cy - halfH
                        )
                        liquidPath.cubicTo(
                            rightOuter, cy - halfH,
                            rightOuter, cy + halfH,
                            c2, cy + halfH
                        )
                        liquidPath.cubicTo(
                            c2 - (c2 - midX) * 0.46f, cy + halfH,
                            midX + (c2 - midX) * 0.36f, cy + neckHalfH,
                            midX, cy + neckHalfH
                        )
                        liquidPath.cubicTo(
                            midX - (midX - c1) * 0.36f, cy + neckHalfH,
                            c1 + (midX - c1) * 0.46f, cy + halfH,
                            c1, cy + halfH
                        )
                        liquidPath.cubicTo(
                            leftOuter, cy + halfH,
                            leftOuter, cy - halfH,
                            c1, cy - halfH
                        )
                        liquidPath.close()

                        drawPath(
                            path = liquidPath,
                            brush = liquidBrush
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { idx, item ->
                    val selected = currentDestination == item.destination
                    val avgLiquidPos = (leadIndex + trailIndex) * 0.5f
                    val coveredByLiquid = selected || abs(avgLiquidPos - idx.toFloat()) < 0.42f
                    val fgColor by animateColorAsState(
                        targetValue = if (coveredByLiquid) colors.onAccent else colors.textSecondary,
                        animationSpec = tween(180),
                        label = "liquidFg_${item.id}"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "liquidScale_${item.id}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .height(height - 10.dp)
                            .clip(CircleShape)
                            .clickable { onSelectDestination(item.destination) }
                            .testTag("nav_${item.id.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                                contentDescription = item.label,
                                tint = fgColor,
                                modifier = Modifier
                                    .size(if (compactMode) 19.dp else 20.dp)
                                    .scale(iconScale)
                            )
                            if (showLabels && !compactMode) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    color = fgColor,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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
    }
}

/**
 * Design 02: Magnetic Underline — Sleek floating rail with a continuous subtle bottom baseline
 * and an elastic accent bar that stretches dynamically while gliding between tabs.
 */
@Composable
internal fun MagneticUnderlineNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val height = if (compactMode || !showLabels) 54.dp else 62.dp
    val shape = RoundedCornerShape(16.dp)
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val (leadIndex, trailIndex) = rememberDualSpringNavIndices(selectedIndex)

    Surface(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = shape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 3.dp
            )
            .height(height)
            .testTag("prism_nav_magnetic_underline"),
        shape = shape,
        color = styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.border, visualStyle, colors.isDark, colors.textPrimary),
        shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 8.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            if (items.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(height)
                        .padding(horizontal = 8.dp)
                ) {
                    val count = items.size
                    val slotWidth = size.width / count.toFloat()
                    val visualLead = if (isRtl) (count - 1 - leadIndex) else leadIndex
                    val visualTrail = if (isRtl) (count - 1 - trailIndex) else trailIndex

                    val baseHalfW = (slotWidth * 0.28f).coerceAtLeast(13.dp.toPx())
                    val c1 = slotWidth * (min(visualLead, visualTrail) + 0.5f)
                    val c2 = slotWidth * (max(visualLead, visualTrail) + 0.5f)
                    val barLeft = (c1 - baseHalfW).coerceAtLeast(2.dp.toPx())
                    val barRight = (c2 + baseHalfW).coerceAtMost(size.width - 2.dp.toPx())
                    val lineH = 3.dp.toPx()
                    val lineY = size.height - lineH - 4.dp.toPx()

                    // Baseline hairline track
                    drawRoundRect(
                        color = colors.borderSubtle.copy(alpha = 0.7f),
                        topLeft = Offset(0f, lineY + 0.75.dp.toPx()),
                        size = Size(size.width, 1.5.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )

                    // Subtle upward magnetic wash centered on active bar
                    val barCenterX = (barLeft + barRight) * 0.5f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = if (colors.isDark) 0.20f else 0.12f),
                                Color.Transparent
                            ),
                            center = Offset(barCenterX, lineY),
                            radius = 44.dp.toPx()
                        ),
                        radius = 44.dp.toPx(),
                        center = Offset(barCenterX, lineY)
                    )

                    // Elastic stretching underline
                    drawRoundRect(
                        color = colors.accent,
                        topLeft = Offset(barLeft, lineY),
                        size = Size((barRight - barLeft).coerceAtLeast(baseHalfW * 2f), lineH),
                        cornerRadius = CornerRadius(lineH / 2f, lineH / 2f)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = currentDestination == item.destination
                    val fgColor by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        animationSpec = tween(200),
                        label = "magUnderlineFg_${item.id}"
                    )
                    val iconLift by animateDpAsState(
                        targetValue = if (selected) (-1.5).dp else 0.dp,
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        label = "magUnderlineLift_${item.id}"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.07f else 1f,
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        label = "magUnderlineScale_${item.id}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .height(height)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectDestination(item.destination) }
                            .testTag("nav_${item.id.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.offset(y = iconLift),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                                contentDescription = item.label,
                                tint = fgColor,
                                modifier = Modifier
                                    .size(if (compactMode) 19.dp else 20.dp)
                                    .scale(iconScale)
                            )
                            if (showLabels && !compactMode) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    color = fgColor,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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
    }
}

/**
 * Design 05: Floating Dock — Rounded dock tray housing raised individual icon tiles where the
 * selected tile lifts upward with crisp accent framing and a floating label tooltip pill above it.
 */
@Composable
internal fun MacosFloatingDockNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val prefersReducedMotion = PrismTheme.prefersReducedMotion
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current

    val showTooltip = showLabels && !compactMode
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val activeItem = items.getOrNull(selectedIndex) ?: items.firstOrNull()
    val slideIndex = rememberActiveNavSlideIndex(selectedIndex, "macosDockSlide")

    val trayShape = RoundedCornerShape(22.dp)
    val tileSize = if (compactMode) 48.dp else 50.dp
    val trayPaddingH = 8.dp
    val trayPaddingV = 6.dp
    val tooltipBandHeight = if (showTooltip) 28.dp else 6.dp

    var trayWidthPx by remember { mutableFloatStateOf(0f) }
    var tooltipWidthPx by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .testTag("prism_nav_macos_floating_dock")
    ) {
        // Floating Dock Tray positioned below the tooltip clearance band
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = tooltipBandHeight)
                .onSizeChanged { trayWidthPx = it.width.toFloat() }
                .prismVisualShadow(
                    visualStyle = visualStyle,
                    shape = trayShape,
                    shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                    offsetDp = 3.dp
                ),
            shape = trayShape,
            color = styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark, PrismGlassTier.FLOATING),
            border = styledBorderStroke(colors.border, visualStyle, colors.isDark, colors.textPrimary),
            shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 10.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = trayPaddingH, vertical = trayPaddingV),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items.forEach { item ->
                    val selected = currentDestination == item.destination
                    val liftY by animateDpAsState(
                        targetValue = if (selected) (-7).dp else 0.dp,
                        animationSpec = if (prefersReducedMotion) snap() else spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "dockTileLift_${item.id}"
                    )
                    val tileScale by animateFloatAsState(
                        targetValue = if (selected) 1.06f else 1f,
                        animationSpec = if (prefersReducedMotion) snap() else spring(
                            dampingRatio = 0.72f,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "dockTileScale_${item.id}"
                    )
                    val tileBg by animateColorAsState(
                        targetValue = if (selected) {
                            colors.accentSoft
                        } else {
                            styledSurfaceColor(colors.surface, visualStyle, colors.isDark)
                        },
                        animationSpec = tween(200),
                        label = "dockTileBg_${item.id}"
                    )
                    val tileBorderColor by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.borderSubtle,
                        animationSpec = tween(200),
                        label = "dockTileBorder_${item.id}"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        animationSpec = tween(180),
                        label = "dockTileIcon_${item.id}"
                    )
                    val tileShape = RoundedCornerShape(14.dp)

                    Surface(
                        onClick = { onSelectDestination(item.destination) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .height(tileSize)
                            .offset(y = liftY)
                            .scale(tileScale)
                            .testTag("nav_${item.id.lowercase()}"),
                        shape = tileShape,
                        color = tileBg,
                        border = BorderStroke(if (selected) 1.3.dp else 0.8.dp, tileBorderColor),
                        shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else if (selected) 8.dp else 2.dp
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                                contentDescription = item.label,
                                tint = iconTint,
                                modifier = Modifier.size(if (compactMode) 20.dp else 22.dp)
                            )
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 4.dp)
                                        .size(width = 10.dp, height = 2.5.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating Tooltip Pill hovering cleanly above the raised active tile
        if (showTooltip && activeItem != null && items.isNotEmpty()) {
            val padHPx = with(density) { trayPaddingH.toPx() }
            val gapPx = with(density) { 6.dp.toPx() }
            val edgeMarginPx = with(density) { 6.dp.toPx() }
            val count = items.size
            val innerW = (trayWidthPx - padHPx * 2f).coerceAtLeast(1f)
            val totalGapPx = gapPx * (count - 1).coerceAtLeast(0)
            val slotW = ((innerW - totalGapPx) / count.toFloat()).coerceAtLeast(1f)
            val visualIdx = if (isRtl) (count - 1 - slideIndex) else slideIndex
            val centerX = padHPx + visualIdx * (slotW + gapPx) + slotW * 0.5f
            val maxLeft = (trayWidthPx - tooltipWidthPx.toFloat() - edgeMarginPx).coerceAtLeast(edgeMarginPx)
            val tooltipOffsetX = if (trayWidthPx > 0f && tooltipWidthPx > 0) {
                (centerX - tooltipWidthPx * 0.5f).coerceIn(edgeMarginPx, maxLeft).roundToInt()
            } else {
                0
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(x = tooltipOffsetX, y = 0) }
                    .onSizeChanged { tooltipWidthPx = it.width }
                    .testTag("macos_dock_active_tooltip"),
                shape = CircleShape,
                color = colors.accent,
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = if (colors.isDark) 0.28f else 0.45f)),
                shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 6.dp
            ) {
                AnimatedContent(
                    targetState = activeItem.label,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                    label = "dockTooltipText"
                ) { labelText ->
                    Text(
                        text = labelText,
                        color = colors.onAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PlusJakartaFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
