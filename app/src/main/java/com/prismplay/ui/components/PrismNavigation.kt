package com.prismplay.ui.components

import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import com.prismplay.data.preferences.NavigationPosition
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.viewmodel.AppDestination

data class PrismNavItem(
    val id: String,
    val destination: AppDestination,
    val label: String,
    @androidx.annotation.DrawableRes val selectedIconRes: Int,
    @androidx.annotation.DrawableRes val unselectedIconRes: Int,
    val canHide: Boolean = true
)

val ALL_PRISM_NAV_ITEMS = listOf(
    PrismNavItem("HOME", AppDestination.HOME, "Home", com.prismplay.R.drawable.ic_m_home, com.prismplay.R.drawable.ic_m_home_outlined, canHide = false),
    PrismNavItem("DISCOVER", AppDestination.DISCOVER, "Discover", com.prismplay.R.drawable.ic_m_explore, com.prismplay.R.drawable.ic_m_explore_outlined),
    PrismNavItem("LIBRARY", AppDestination.LIBRARY, "Library", com.prismplay.R.drawable.ic_m_video_library, com.prismplay.R.drawable.ic_m_video_library_outlined),
    PrismNavItem("PLAYLISTS", AppDestination.PLAYLISTS, "Vault", com.prismplay.R.drawable.ic_m_queue_music, com.prismplay.R.drawable.ic_m_queue_music_outlined),
    PrismNavItem("ONLINE", AppDestination.ONLINE, "Stream", com.prismplay.R.drawable.ic_m_public, com.prismplay.R.drawable.ic_m_public_outlined),
    PrismNavItem("IPTV", AppDestination.IPTV, "IPTV", com.prismplay.R.drawable.ic_m_live_tv, com.prismplay.R.drawable.ic_m_live_tv_outlined)
)

fun resolveVisibleNavItems(order: List<String>, hiddenIds: Set<String>): List<PrismNavItem> {
    val map = ALL_PRISM_NAV_ITEMS.associateBy { it.id }
    val ordered = order.mapNotNull { map[it] }
    val missing = ALL_PRISM_NAV_ITEMS.filter { item -> ordered.none { it.id == item.id } }
    return (ordered + missing).filter { item -> !item.canHide || item.id !in hiddenIds }
}

/**
 * Computes a continuous fractional item index [0f .. (itemCount - 1).toFloat()]
 * from a horizontal finger coordinate [touchX] inside a navigation bar of [barWidthPx].
 */
fun computeContinuousSwipeNavIndex(touchX: Float, barWidthPx: Float, itemCount: Int): Float {
    if (itemCount <= 1) return 0f
    val safeWidth = barWidthPx.coerceAtLeast(1f)
    val clampedX = touchX.coerceIn(0f, safeWidth)
    val normalized = (clampedX / safeWidth) * itemCount.toFloat() - 0.5f
    return normalized.coerceIn(0f, (itemCount - 1).toFloat())
}

/**
 * Resolves the nearest discrete navigation item index [0 .. itemCount - 1]
 * when a horizontal swipe across the navigation bar finishes or crosses item boundaries.
 */
fun resolveNearestSwipeNavIndex(continuousIndex: Float, itemCount: Int): Int {
    if (itemCount <= 1) return 0
    return continuousIndex.roundToInt().coerceIn(0, itemCount - 1)
}

internal val LocalNavSwipeOverrideIndex = compositionLocalOf<Float?> { null }

@Composable
internal fun rememberActiveNavSlideIndex(selectedIndex: Int, label: String): Float {
    val swipeOverride = LocalNavSwipeOverrideIndex.current
    val animatable = remember { Animatable(selectedIndex.toFloat()) }

    LaunchedEffect(selectedIndex) {
        if (swipeOverride == null) {
            animatable.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = NavSlideSpec
            )
        }
    }

    LaunchedEffect(swipeOverride) {
        if (swipeOverride != null) {
            animatable.snapTo(swipeOverride)
        } else {
            animatable.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = NavSlideSpec
            )
        }
    }

    return swipeOverride ?: animatable.value
}

fun prismNavClearance(
    style: NavigationStyle,
    compactMode: Boolean,
    showLabels: Boolean
): Dp {
    return when (style) {
        NavigationStyle.EXPANDABLE_BAR -> 84.dp
        NavigationStyle.FLOATING_DOCK -> if (compactMode || !showLabels) 76.dp else 88.dp
        NavigationStyle.FLOATING_PILL -> if (compactMode || !showLabels) 88.dp else 98.dp
        NavigationStyle.GLASS_CAPSULE -> if (compactMode || !showLabels) 86.dp else 96.dp
        NavigationStyle.NEON_HORIZON -> if (compactMode || !showLabels) 86.dp else 96.dp
        NavigationStyle.DETACHED_ISLANDS -> if (compactMode || !showLabels) 86.dp else 96.dp
        NavigationStyle.ELEVATED_ORBIT -> if (compactMode || !showLabels) 94.dp else 102.dp
        NavigationStyle.MINIMAL_LINE -> if (compactMode || !showLabels) 74.dp else 84.dp
        NavigationStyle.CYBER_BRACKET -> if (compactMode || !showLabels) 86.dp else 96.dp
        NavigationStyle.HALO_RING -> if (compactMode || !showLabels) 88.dp else 96.dp
        NavigationStyle.SPLIT_DOCK -> if (compactMode || !showLabels) 86.dp else 96.dp
        NavigationStyle.CURVED_WAVE -> if (compactMode || !showLabels) 90.dp else 98.dp
        NavigationStyle.ANIMATED_GLASS_CAPSULE -> if (compactMode || !showLabels) 86.dp else 96.dp
        NavigationStyle.MINIMAL_UNDERLINE -> if (compactMode || !showLabels) 84.dp else 92.dp
        NavigationStyle.EXPANDING_PILL -> if (compactMode || !showLabels) 84.dp else 92.dp
        NavigationStyle.FLOATING_ROUNDED -> if (compactMode || !showLabels) 88.dp else 96.dp
        NavigationStyle.COMPACT_ICON -> if (compactMode || !showLabels) 80.dp else 88.dp
        NavigationStyle.MODERN_FROST -> if (compactMode || !showLabels) 88.dp else 96.dp
        NavigationStyle.LIQUID_NAVIGATION -> if (compactMode || !showLabels) 88.dp else 96.dp
        NavigationStyle.MAGNETIC_UNDERLINE -> if (compactMode || !showLabels) 84.dp else 92.dp
        NavigationStyle.MACOS_FLOATING_DOCK -> if (compactMode || !showLabels) 90.dp else 112.dp
    }
}

@Composable
fun PrismNavigationBar(
    currentDestination: AppDestination,
    style: NavigationStyle,
    position: NavigationPosition,
    compactMode: Boolean,
    showLabels: Boolean,
    navOrder: List<String>,
    hiddenItems: Set<String>,
    onSelectDestination: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
    applySystemInsets: Boolean = true
) {
    val visibleItems = remember(navOrder, hiddenItems) {
        resolveVisibleNavItems(navOrder, hiddenItems)
    }
    val colors = PrismTheme.colors

    var barWidthPx by remember { mutableFloatStateOf(1f) }
    var swipeContinuousIndex by remember { mutableStateOf<Float?>(null) }
    val latestOnSelectDestination by rememberUpdatedState(onSelectDestination)
    val latestVisibleItems by rememberUpdatedState(visibleItems)
    val latestCurrentDestination by rememberUpdatedState(currentDestination)

    val effectiveDestination = remember(currentDestination, swipeContinuousIndex, visibleItems) {
        val overrideIdx = swipeContinuousIndex
        if (overrideIdx != null && visibleItems.isNotEmpty()) {
            val nearest = resolveNearestSwipeNavIndex(overrideIdx, visibleItems.size)
            visibleItems[nearest].destination
        } else {
            currentDestination
        }
    }

    val insetModifier = when {
        style == NavigationStyle.FLOATING_DOCK || style == NavigationStyle.MINIMAL_LINE -> Modifier
        !applySystemInsets -> Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        position == NavigationPosition.BOTTOM -> Modifier
            .navigationBarsPadding()
            .padding(bottom = 12.dp, start = 16.dp, end = 16.dp)
        else -> Modifier
            .statusBarsPadding()
            .padding(top = 8.dp, start = 16.dp, end = 16.dp)
    }

    val swipeGestureModifier = if (visibleItems.size > 1 && style != NavigationStyle.EXPANDABLE_BAR) {
        Modifier
            .onSizeChanged { size ->
                barWidthPx = size.width.toFloat().coerceAtLeast(1f)
            }
            .pointerInput(visibleItems, style) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val startX = down.position.x
                    val startY = down.position.y
                    var isHorizontalSwipe = false

                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                            ?: break

                        if (!change.pressed) {
                            if (isHorizontalSwipe) {
                                change.consume()
                                val finalContinuous = swipeContinuousIndex
                                    ?: computeContinuousSwipeNavIndex(change.position.x, barWidthPx, latestVisibleItems.size)
                                val targetIdx = resolveNearestSwipeNavIndex(finalContinuous, latestVisibleItems.size)
                                swipeContinuousIndex = null
                                latestVisibleItems.getOrNull(targetIdx)?.let { targetItem ->
                                    if (targetItem.destination != latestCurrentDestination) {
                                        latestOnSelectDestination(targetItem.destination)
                                    }
                                }
                            } else {
                                swipeContinuousIndex = null
                            }
                            break
                        }

                        val dx = change.position.x - startX
                        val dy = change.position.y - startY

                        if (!isHorizontalSwipe && abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.15f) {
                            isHorizontalSwipe = true
                        }

                        if (isHorizontalSwipe) {
                            change.consume()
                            val continuous = computeContinuousSwipeNavIndex(
                                touchX = change.position.x,
                                barWidthPx = barWidthPx,
                                itemCount = latestVisibleItems.size
                            )
                            swipeContinuousIndex = continuous
                        }
                    }
                }
            }
    } else {
        Modifier
    }

    CompositionLocalProvider(LocalNavSwipeOverrideIndex provides swipeContinuousIndex) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .then(insetModifier),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(swipeGestureModifier),
                contentAlignment = Alignment.Center
            ) {
                when (style) {
                    NavigationStyle.FLOATING_PILL -> FloatingPillNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.FLOATING_DOCK -> DockedNavBar(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        position = position,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination,
                        applySystemInsets = applySystemInsets
                    )

                    NavigationStyle.GLASS_CAPSULE -> GlassCapsuleNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.NEON_HORIZON -> NeonHorizonNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.DETACHED_ISLANDS -> DetachedIslandsNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.ELEVATED_ORBIT -> ElevatedOrbitNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.MINIMAL_LINE -> MinimalLineNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        position = position,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination,
                        applySystemInsets = applySystemInsets
                    )

                    NavigationStyle.CYBER_BRACKET -> CyberBracketNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.HALO_RING -> HaloRingNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.SPLIT_DOCK -> SplitDockNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.CURVED_WAVE -> CurvedWaveNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.EXPANDABLE_BAR -> ExpandableSwitcherNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.ANIMATED_GLASS_CAPSULE -> AnimatedGlassCapsuleNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.MINIMAL_UNDERLINE -> MinimalUnderlineNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.EXPANDING_PILL -> ExpandingPillNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.FLOATING_ROUNDED -> FloatingRoundedNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.COMPACT_ICON -> CompactIconNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.MODERN_FROST -> ModernFrostNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.LIQUID_NAVIGATION -> LiquidNavigationNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.MAGNETIC_UNDERLINE -> MagneticUnderlineNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )

                    NavigationStyle.MACOS_FLOATING_DOCK -> MacosFloatingDockNav(
                        items = visibleItems,
                        currentDestination = effectiveDestination,
                        compactMode = compactMode,
                        showLabels = showLabels,
                        onSelectDestination = onSelectDestination
                    )
                }
            }
        }
    }
}

private val NavSlideSpec = tween<Float>(
    durationMillis = 250,
    easing = FastOutSlowInEasing
)

@Composable
private fun FloatingPillNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 56.dp else 64.dp
    val pillShape = RoundedCornerShape(20.dp)
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "floatingPillSlide")

    Surface(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = pillShape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 3.dp
            )
            .height(height)
            .testTag("prism_nav_pill"),
        shape = pillShape,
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
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    val count = items.size
                    val spacingPx = 4.dp.toPx()
                    val totalSpacing = spacingPx * (count - 1).coerceAtLeast(0)
                    val slotWidth = ((size.width - totalSpacing) / count.toFloat()).coerceAtLeast(1f)
                    val pillLeft = animatedIndex * (slotWidth + spacingPx)
                    val corner = 14.dp.toPx()

                    drawRoundRect(
                        color = colors.accentSoft,
                        topLeft = Offset(pillLeft, 0f),
                        size = Size(slotWidth, size.height),
                        cornerRadius = CornerRadius(corner, corner)
                    )
                    drawRoundRect(
                        color = colors.accent.copy(alpha = 0.30f),
                        topLeft = Offset(pillLeft, 0f),
                        size = Size(slotWidth, size.height),
                        cornerRadius = CornerRadius(corner, corner),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items.forEach { item ->
                    val selected = currentDestination == item.destination
                    val itemTint by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        animationSpec = tween(220),
                        label = "floatingPillTint_${item.id}"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.07f else 1f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "floatingPillScale_${item.id}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height - 10.dp)
                            .clip(RoundedCornerShape(14.dp))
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
                                tint = itemTint,
                                modifier = Modifier
                                    .size(if (compactMode) 20.dp else 21.dp)
                                    .scale(iconScale)
                            )
                            if (showLabels && !compactMode) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    color = itemTint,
                                    fontSize = 12.sp,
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
    }
}

@Composable
private fun DockedNavBar(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    position: NavigationPosition,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit,
    applySystemInsets: Boolean = true
) {
    val colors = PrismTheme.colors
    val expandActiveLabel = showLabels && !compactMode
    val barHeight = if (expandActiveLabel) 66.dp else 58.dp
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val activeSlideIndex = rememberActiveNavSlideIndex(selectedIndex, "dockSlideIdx")
    val activeWeight = if (expandActiveLabel && items.size > 1) 1.85f else 1f
    val totalWeight = ((items.size - 1).coerceAtLeast(0) * 1f + activeWeight).coerceAtLeast(1f)
    val targetStartFraction = if (items.isNotEmpty()) {
        activeSlideIndex / totalWeight
    } else {
        0f
    }
    val targetWidthFraction = if (items.isNotEmpty()) {
        activeWeight / totalWeight
    } else {
        1f
    }
    val targetCenterFraction = targetStartFraction + (targetWidthFraction / 2f)

    val animatedStartFraction by animateFloatAsState(
        targetValue = targetStartFraction,
        animationSpec = NavSlideSpec,
        label = "dockPillStartFraction"
    )
    val animatedWidthFraction by animateFloatAsState(
        targetValue = targetWidthFraction,
        animationSpec = NavSlideSpec,
        label = "dockPillWidthFraction"
    )
    val animatedCenterFraction by animateFloatAsState(
        targetValue = targetCenterFraction,
        animationSpec = NavSlideSpec,
        label = "dockSpotlightCenter"
    )

    val dockShape = if (position == NavigationPosition.BOTTOM) {
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    } else {
        RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
    }
    val internalInsetModifier = when {
        !applySystemInsets -> Modifier
        position == NavigationPosition.BOTTOM -> Modifier.navigationBarsPadding()
        else -> Modifier.statusBarsPadding()
    }

    val visualStyle = PrismTheme.visualStyle
    val dockTopColor = styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark, PrismGlassTier.FLOATING)
    val dockBottomColor = styledSurfaceColor(colors.surface, visualStyle, colors.isDark, PrismGlassTier.ELEVATED)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("prism_nav_dock"),
        shape = dockShape,
        color = dockTopColor,
        border = styledBorderStroke(
            colors.border.copy(alpha = if (colors.isDark) 0.85f else 0.7f),
            visualStyle,
            colors.isDark,
            colors.textPrimary,
            glassTier = PrismGlassTier.FLOATING
        ),
        shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 14.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(dockTopColor, dockBottomColor)
                    )
                )
                .prismGlassSheen(visualStyle, colors.isDark, PrismGlassTier.FLOATING)
                .then(internalInsetModifier),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .height(barHeight)
            ) {
                // Smoothly sliding pill background + luminous accent beam & ambient spotlight wash
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                ) {
                    val horizontalInsetPx = 12.dp.toPx()
                    val verticalInsetPx = 8.dp.toPx()
                    val trackWidth = (size.width - horizontalInsetPx * 2f).coerceAtLeast(1f)
                    val centerX = horizontalInsetPx + trackWidth * animatedCenterFraction
                    val beamWidth = 34.dp.toPx()
                    val beamHeight = 3.dp.toPx()
                    val beamY = if (position == NavigationPosition.BOTTOM) 0f else size.height - beamHeight

                    val glowRadius = 68.dp.toPx()
                    val glowCenterY = if (position == NavigationPosition.BOTTOM) 4.dp.toPx() else size.height - 4.dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = if (colors.isDark) 0.19f else 0.12f),
                                colors.accent.copy(alpha = if (colors.isDark) 0.06f else 0.04f),
                                Color.Transparent
                            ),
                            center = Offset(centerX, glowCenterY),
                            radius = glowRadius
                        ),
                        radius = glowRadius,
                        center = Offset(centerX, glowCenterY)
                    )

                    val pillLeft = horizontalInsetPx + trackWidth * animatedStartFraction + 2.dp.toPx()
                    val pillWidth = (trackWidth * animatedWidthFraction - 4.dp.toPx()).coerceAtLeast(1f)
                    val pillHeight = (size.height - verticalInsetPx * 2f).coerceAtLeast(1f)
                    val pillCorner = 16.dp.toPx()
                    drawRoundRect(
                        color = if (expandActiveLabel) colors.accent else colors.accentSoft,
                        topLeft = Offset(pillLeft, verticalInsetPx),
                        size = Size(pillWidth, pillHeight),
                        cornerRadius = CornerRadius(pillCorner, pillCorner)
                    )

                    drawRoundRect(
                        color = colors.accent,
                        topLeft = Offset(centerX - beamWidth / 2f, beamY),
                        size = Size(beamWidth, beamHeight),
                        cornerRadius = CornerRadius(beamHeight / 2f, beamHeight / 2f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items.forEach { item ->
                        val selected = currentDestination == item.destination
                        val targetItemWeight = if (selected) activeWeight else 1f
                        val animatedWeight by animateFloatAsState(
                            targetValue = targetItemWeight,
                            animationSpec = NavSlideSpec,
                            label = "dockTabWeight_${item.id}"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.07f else 1f,
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            label = "dockIconScale_${item.id}"
                        )
                        val iconLift by animateDpAsState(
                            targetValue = if (selected && !expandActiveLabel) (-1.5).dp else 0.dp,
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            label = "dockIconLift_${item.id}"
                        )
                        val activeForegroundColor by animateColorAsState(
                            targetValue = when {
                                selected && expandActiveLabel -> colors.onAccent
                                selected -> colors.accent
                                else -> colors.textSecondary
                            },
                            animationSpec = tween(220),
                            label = "dockFg_${item.id}"
                        )

                        Box(
                            modifier = Modifier
                                .weight(animatedWeight.coerceAtLeast(0.5f))
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectDestination(item.destination) }
                                .padding(horizontal = if (selected && expandActiveLabel) 12.dp else 6.dp)
                                .testTag("nav_${item.id.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (expandActiveLabel) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                                        contentDescription = item.label,
                                        tint = activeForegroundColor,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .scale(iconScale)
                                    )
                                    AnimatedVisibility(
                                        visible = selected,
                                        enter = fadeIn(tween(200)) + expandHorizontally(
                                            animationSpec = tween(240, easing = FastOutSlowInEasing)
                                        ),
                                        exit = fadeOut(tween(130)) + shrinkHorizontally(tween(170))
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = item.label,
                                                color = activeForegroundColor,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = PlusJakartaFontFamily,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.offset(y = iconLift),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                                        contentDescription = item.label,
                                        tint = activeForegroundColor,
                                        modifier = Modifier
                                            .size(21.dp)
                                            .scale(iconScale)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandableSwitcherNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    var expanded by remember { mutableStateOf(false) }
    val activeItem = items.firstOrNull { it.destination == currentDestination } ?: items.first()
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "expandablePillSlide")

    Surface(
        modifier = Modifier
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = CircleShape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 3.dp
            )
            .testTag("prism_nav_expandable"),
        shape = CircleShape,
        color = styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.border, visualStyle, colors.isDark, colors.textPrimary),
        shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 8.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!expanded) {
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(colors.accentSoft)
                        .clickable { expanded = true }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(activeItem.selectedIconRes),
                        contentDescription = "Open navigation menu",
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    if (showLabels) {
                        Text(
                            text = activeItem.label,
                            color = colors.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(200)) + expandHorizontally(tween(240, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(150)) + shrinkHorizontally(tween(200, easing = FastOutSlowInEasing))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (items.isNotEmpty()) {
                            Canvas(
                                modifier = Modifier
                                    .width((items.size * 44 + (items.size - 1).coerceAtLeast(0) * 4).dp)
                                    .height(44.dp)
                            ) {
                                val slotSizePx = 44.dp.toPx()
                                val spacingPx = 4.dp.toPx()
                                val centerX = animatedIndex * (slotSizePx + spacingPx) + slotSizePx / 2f
                                val centerY = size.height / 2f
                                drawCircle(
                                    color = colors.accentSoft,
                                    radius = slotSizePx / 2f,
                                    center = Offset(centerX, centerY)
                                )
                                drawCircle(
                                    color = colors.accent.copy(alpha = 0.40f),
                                    radius = slotSizePx / 2f,
                                    center = Offset(centerX, centerY),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items.forEach { item ->
                                val selected = currentDestination == item.destination
                                val iconTint by animateColorAsState(
                                    targetValue = if (selected) colors.accent else colors.textSecondary,
                                    animationSpec = tween(220),
                                    label = "expandableTint_${item.id}"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            onSelectDestination(item.destination)
                                            expanded = false
                                        }
                                        .testTag("nav_${item.id.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                                        contentDescription = item.label,
                                        tint = iconTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceContainer)
                            .clickable { expanded = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Collapse navigation",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Style 3: Sliding Capsule — Full stadium capsule rail with a smooth-gliding filled accent pill
 * that travels behind the active tab.
 */
@Composable
private fun GlassCapsuleNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode) 54.dp else 60.dp
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "glassCapsuleSlide")

    Surface(
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = CircleShape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 3.dp
            )
            .height(height)
            .testTag("prism_nav_glass_capsule"),
        shape = CircleShape,
        color = styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.border, visualStyle, colors.isDark, colors.textPrimary),
        shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 10.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .prismGlassSheen(visualStyle, colors.isDark)
        ) {
            if (items.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(height)
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    val slotWidth = size.width / items.size.toFloat()
                    val pillLeft = slotWidth * animatedIndex
                    val corner = size.height / 2f
                    drawRoundRect(
                        color = colors.accent,
                        topLeft = Offset(pillLeft + 2.dp.toPx(), 0f),
                        size = Size((slotWidth - 4.dp.toPx()).coerceAtLeast(1f), size.height),
                        cornerRadius = CornerRadius(corner, corner)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = currentDestination == item.destination
                    val fgColor by animateColorAsState(
                        targetValue = if (selected) colors.onAccent else colors.textSecondary,
                        animationSpec = tween(220),
                        label = "capsuleFg_${item.id}"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.06f else 1f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "capsuleScale_${item.id}"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height - 10.dp)
                            .clip(CircleShape)
                            .clickable { onSelectDestination(item.destination) }
                            .testTag("nav_${item.id.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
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
                                Spacer(modifier = Modifier.width(6.dp))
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
 * Style 4: Neon Horizon — Sleek floating bar with a glowing bottom laser indicator
 * and upward ambient light wash that tracks the selected destination.
 */
@Composable
private fun NeonHorizonNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 56.dp else 64.dp
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "neonHorizonSlide")
    val shape = RoundedCornerShape(18.dp)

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
            .testTag("prism_nav_neon_horizon"),
        shape = shape,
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
                ) {
                    val horizontalPadPx = 6.dp.toPx()
                    val trackW = (size.width - horizontalPadPx * 2f).coerceAtLeast(1f)
                    val slotWidth = trackW / items.size.toFloat()
                    val centerX = horizontalPadPx + slotWidth * (animatedIndex + 0.5f)
                    val laserWidth = (slotWidth * 0.52f).coerceAtLeast(24.dp.toPx())
                    val laserHeight = 3.5.dp.toPx()

                    drawRoundRect(
                        color = colors.accentSoft.copy(alpha = 0.55f),
                        topLeft = Offset(horizontalPadPx + slotWidth * animatedIndex + 3.dp.toPx(), 6.dp.toPx()),
                        size = Size((slotWidth - 6.dp.toPx()).coerceAtLeast(1f), (size.height - 12.dp.toPx()).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                    )

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = if (colors.isDark) 0.28f else 0.18f),
                                Color.Transparent
                            ),
                            center = Offset(centerX, size.height),
                            radius = 58.dp.toPx()
                        ),
                        radius = 58.dp.toPx(),
                        center = Offset(centerX, size.height)
                    )

                    drawRoundRect(
                        color = colors.accent,
                        topLeft = Offset(centerX - laserWidth / 2f, size.height - laserHeight),
                        size = Size(laserWidth, laserHeight),
                        cornerRadius = CornerRadius(laserHeight / 2f, laserHeight / 2f)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = currentDestination == item.destination
                    val itemTint by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        animationSpec = tween(220),
                        label = "neonFg_${item.id}"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.07f else 1f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "neonScale_${item.id}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height)
                            .clip(RoundedCornerShape(14.dp))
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
                                tint = itemTint,
                                modifier = Modifier
                                    .size(if (compactMode) 20.dp else 21.dp)
                                    .scale(iconScale)
                            )
                            if (showLabels && !compactMode) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = item.label,
                                    color = itemTint,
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
 * Style 5: Floating Islands — Detached individual glass pods where the active pod
 * expands horizontally into a vibrant accent pill while a sliding luminous carrier tracks across pods.
 */
@Composable
private fun DetachedIslandsNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val podHeight = if (compactMode) 48.dp else 54.dp
    val expandActive = showLabels && !compactMode
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val activeSlideIndex = rememberActiveNavSlideIndex(selectedIndex, "detachedIslandsIdx")
    val activeWeight = if (expandActive && items.size > 1) 1.65f else 1f
    val totalWeight = ((items.size - 1).coerceAtLeast(0) * 1f + activeWeight).coerceAtLeast(1f)
    val targetCenterFraction = if (items.isNotEmpty()) {
        (activeSlideIndex + (activeWeight / 2f)) / totalWeight
    } else {
        0.5f
    }
    val animatedCenterFraction by animateFloatAsState(
        targetValue = targetCenterFraction,
        animationSpec = NavSlideSpec,
        label = "detachedIslandsSlideCenter"
    )

    Box(
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .height(podHeight + 6.dp)
            .testTag("prism_nav_detached_islands"),
        contentAlignment = Alignment.Center
    ) {
        if (items.isNotEmpty()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(podHeight + 6.dp)
            ) {
                val centerX = size.width * animatedCenterFraction
                val indicatorW = 28.dp.toPx()
                val indicatorH = 3.dp.toPx()
                drawRoundRect(
                    color = colors.accent,
                    topLeft = Offset(centerX - indicatorW / 2f, size.height - indicatorH),
                    size = Size(indicatorW, indicatorH),
                    cornerRadius = CornerRadius(indicatorH / 2f, indicatorH / 2f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = currentDestination == item.destination
                val expandWeight by animateFloatAsState(
                    targetValue = if (selected && expandActive) 1.65f else 1f,
                    animationSpec = NavSlideSpec,
                    label = "islandWeight_${item.id}"
                )
                val podShape = RoundedCornerShape(18.dp)
                val podBg by animateColorAsState(
                    targetValue = if (selected) {
                        colors.accent
                    } else {
                        styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark)
                    },
                    animationSpec = tween(240),
                    label = "islandBg_${item.id}"
                )
                val borderColor by animateColorAsState(
                    targetValue = if (selected) colors.accent else colors.border,
                    animationSpec = tween(240),
                    label = "islandBorder_${item.id}"
                )
                val podBorder = if (selected) {
                    BorderStroke(1.5.dp, borderColor)
                } else {
                    styledBorderStroke(borderColor, visualStyle, colors.isDark, colors.textPrimary)
                }
                val contentTint by animateColorAsState(
                    targetValue = if (selected) colors.onAccent else colors.textSecondary,
                    animationSpec = tween(220),
                    label = "islandTint_${item.id}"
                )

                Surface(
                    onClick = { onSelectDestination(item.destination) },
                    modifier = Modifier
                        .weight(expandWeight)
                        .height(podHeight)
                        .prismVisualShadow(
                            visualStyle = visualStyle,
                            shape = podShape,
                            shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                            offsetDp = 2.5.dp
                        )
                        .testTag("nav_${item.id.lowercase()}"),
                    shape = podShape,
                    color = podBg,
                    border = podBorder,
                    shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                            contentDescription = item.label,
                            tint = contentTint,
                            modifier = Modifier.size(20.dp)
                        )
                        AnimatedVisibility(
                            visible = selected && expandActive,
                            enter = fadeIn(tween(200)) + expandHorizontally(
                                animationSpec = tween(240, easing = FastOutSlowInEasing)
                            ),
                            exit = fadeOut(tween(130)) + shrinkHorizontally(tween(170))
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = item.label,
                                    color = contentTint,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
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
 * Style 6: Elevated Orbit — Architectural floating bar where a sliding orbital highlight
 * glides across the bar while the selected destination lifts upward into a glowing circular orb.
 */
@Composable
private fun ElevatedOrbitNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val barHeight = if (compactMode || !showLabels) 56.dp else 64.dp
    val barShape = RoundedCornerShape(22.dp)
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "elevatedOrbitSlide")

    Box(
        modifier = Modifier
            .widthIn(max = 450.dp)
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("prism_nav_elevated_orbit"),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .prismVisualShadow(
                    visualStyle = visualStyle,
                    shape = barShape,
                    shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                    offsetDp = 3.dp
                )
                .height(barHeight),
            shape = barShape,
            color = styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark),
            border = styledBorderStroke(colors.border, visualStyle, colors.isDark, colors.textPrimary),
            shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 10.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
            ) {
                if (items.isNotEmpty()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(barHeight)
                            .padding(horizontal = 8.dp)
                    ) {
                        val slotWidth = size.width / items.size.toFloat()
                        val centerX = slotWidth * (animatedIndex + 0.5f)
                        val glowRadius = 38.dp.toPx()
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.16f),
                                    Color.Transparent
                                ),
                                center = Offset(centerX, size.height * 0.35f),
                                radius = glowRadius
                            ),
                            radius = glowRadius,
                            center = Offset(centerX, size.height * 0.35f)
                        )
                        val indicatorW = 24.dp.toPx()
                        val indicatorH = 3.dp.toPx()
                        drawRoundRect(
                            color = colors.accent,
                            topLeft = Offset(centerX - indicatorW / 2f, size.height - indicatorH - 3.dp.toPx()),
                            size = Size(indicatorW, indicatorH),
                            cornerRadius = CornerRadius(indicatorH / 2f, indicatorH / 2f)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        val selected = currentDestination == item.destination
                        val liftOffset by animateDpAsState(
                            targetValue = if (selected) (-7).dp else 0.dp,
                            animationSpec = tween(250, easing = FastOutSlowInEasing),
                            label = "orbitLift_${item.id}"
                        )
                        val orbSize by animateDpAsState(
                            targetValue = if (selected) 38.dp else 32.dp,
                            animationSpec = tween(250, easing = FastOutSlowInEasing),
                            label = "orbitSize_${item.id}"
                        )
                        val orbBg by animateColorAsState(
                            targetValue = if (selected) colors.accent else Color.Transparent,
                            animationSpec = tween(240),
                            label = "orbitBg_${item.id}"
                        )
                        val iconTint by animateColorAsState(
                            targetValue = if (selected) colors.onAccent else colors.textSecondary,
                            animationSpec = tween(220),
                            label = "orbitIconTint_${item.id}"
                        )
                        val labelTint by animateColorAsState(
                            targetValue = if (selected) colors.accent else colors.textSecondary,
                            animationSpec = tween(220),
                            label = "orbitLabelTint_${item.id}"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(barHeight)
                                .clickable { onSelectDestination(item.destination) }
                                .testTag("nav_${item.id.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .offset(y = liftOffset)
                                        .size(orbSize)
                                        .clip(CircleShape)
                                        .background(orbBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                                        contentDescription = item.label,
                                        tint = iconTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (showLabels && !compactMode) {
                                    Text(
                                        text = item.label,
                                        color = labelTint,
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
}

/**
 * Style 7: Minimal Line — Ultra-clean edge-to-edge architectural bar with a crisp top hairline
 * and a smoothly sliding accent line + soft highlight wash.
 */
@Composable
private fun MinimalLineNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    position: NavigationPosition,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit,
    applySystemInsets: Boolean = true
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 54.dp else 62.dp
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "minimalLineSlide")
    val insetMod = when {
        !applySystemInsets -> Modifier
        position == NavigationPosition.BOTTOM -> Modifier.navigationBarsPadding()
        else -> Modifier.statusBarsPadding()
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("prism_nav_minimal_line"),
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(insetMod)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(colors.borderSubtle)
            ) {
                if (items.isNotEmpty()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                    ) {
                        val slotWidth = size.width / items.size.toFloat()
                        val lineWidth = slotWidth * 0.58f
                        val startX = slotWidth * animatedIndex + (slotWidth - lineWidth) / 2f
                        drawRoundRect(
                            color = colors.accent,
                            topLeft = Offset(startX, 0f),
                            size = Size(lineWidth, size.height),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .height(height)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 8.dp)
            ) {
                if (items.isNotEmpty()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(height)
                    ) {
                        val slotWidth = size.width / items.size.toFloat()
                        val pillW = (slotWidth - 8.dp.toPx()).coerceAtLeast(1f)
                        val pillH = (size.height - 10.dp.toPx()).coerceAtLeast(1f)
                        drawRoundRect(
                            color = colors.accentSoft.copy(alpha = 0.65f),
                            topLeft = Offset(slotWidth * animatedIndex + 4.dp.toPx(), 5.dp.toPx()),
                            size = Size(pillW, pillH),
                            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(height),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        val selected = currentDestination == item.destination
                        val tint by animateColorAsState(
                            targetValue = if (selected) colors.accent else colors.textSecondary,
                            animationSpec = tween(220),
                            label = "minimalLineTint_${item.id}"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.06f else 1f,
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            label = "minimalLineScale_${item.id}"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(height)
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
                                    tint = tint,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .scale(iconScale)
                                )
                                if (showLabels && !compactMode) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = item.label,
                                        color = tint,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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
}

/**
 * Style 8: Cyber Framing — Futuristic tech bar with glowing corner target brackets
 * that glide and lock around the active destination.
 */
@Composable
private fun CyberBracketNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 56.dp else 64.dp
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "cyberBracketSlide")
    val shape = RoundedCornerShape(14.dp)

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
            .testTag("prism_nav_cyber_bracket"),
        shape = shape,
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
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    val slotWidth = size.width / items.size.toFloat()
                    val left = slotWidth * animatedIndex + 4.dp.toPx()
                    val right = slotWidth * (animatedIndex + 1f) - 4.dp.toPx()
                    val top = 2.dp.toPx()
                    val bottom = size.height - 2.dp.toPx()
                    val arm = 8.dp.toPx()
                    val stroke = 2.dp.toPx()

                    drawRoundRect(
                        color = colors.accentSoft,
                        topLeft = Offset(left, top),
                        size = Size((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )

                    // Top-left corner bracket
                    drawRect(colors.accent, Offset(left, top), Size(arm, stroke))
                    drawRect(colors.accent, Offset(left, top), Size(stroke, arm))
                    // Top-right corner bracket
                    drawRect(colors.accent, Offset(right - arm, top), Size(arm, stroke))
                    drawRect(colors.accent, Offset(right - stroke, top), Size(stroke, arm))
                    // Bottom-left corner bracket
                    drawRect(colors.accent, Offset(left, bottom - stroke), Size(arm, stroke))
                    drawRect(colors.accent, Offset(left, bottom - arm), Size(stroke, arm))
                    // Bottom-right corner bracket
                    drawRect(colors.accent, Offset(right - arm, bottom - stroke), Size(arm, stroke))
                    drawRect(colors.accent, Offset(right - stroke, bottom - arm), Size(stroke, arm))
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
                    val tint by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        animationSpec = tween(220),
                        label = "cyberBracketTint_${item.id}"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.07f else 1f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "cyberBracketScale_${item.id}"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height)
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
                                tint = tint,
                                modifier = Modifier
                                    .size(if (compactMode) 19.dp else 20.dp)
                                    .scale(iconScale)
                            )
                            if (showLabels && !compactMode) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    color = tint,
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
 * Style 9: Halo Ring — Frosted stadium bar with a luminous dual-ring halo that glides smoothly
 * across the bar to frame the active icon.
 */
@Composable
private fun HaloRingNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 58.dp else 66.dp
    val shape = RoundedCornerShape(24.dp)
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "haloRingSlide")
    val ringDiameter = if (compactMode) 34.dp else 36.dp

    Surface(
        modifier = Modifier
            .widthIn(max = 450.dp)
            .fillMaxWidth()
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = shape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 3.dp
            )
            .height(height)
            .testTag("prism_nav_halo_ring"),
        shape = shape,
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
                        .padding(horizontal = 8.dp)
                ) {
                    val slotWidth = size.width / items.size.toFloat()
                    val centerX = slotWidth * (animatedIndex + 0.5f)
                    val radiusPx = (ringDiameter.toPx() / 2f)
                    val centerY = if (showLabels && !compactMode) {
                        size.height / 2f - 7.dp.toPx()
                    } else {
                        size.height / 2f
                    }
                    drawCircle(
                        color = colors.accentSoft,
                        radius = radiusPx,
                        center = Offset(centerX, centerY)
                    )
                    drawCircle(
                        color = colors.accent,
                        radius = radiusPx - 1.dp.toPx(),
                        center = Offset(centerX, centerY),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8.dp.toPx())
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
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.06f else 0.94f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "haloScale_${item.id}"
                    )
                    val itemTint by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        animationSpec = tween(220),
                        label = "haloTint_${item.id}"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height)
                            .clickable { onSelectDestination(item.destination) }
                            .testTag("nav_${item.id.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(ringDiameter)
                                    .scale(iconScale),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                                    contentDescription = item.label,
                                    tint = itemTint,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            if (showLabels && !compactMode) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    color = itemTint,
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
 * Style 10: Split Twin Dock — Symmetrical twin floating wing pods joined by a glowing center accent bridge
 * with a continuous sliding active pill that glides across the wings.
 */
@Composable
private fun SplitDockNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 54.dp else 62.dp
    val midpoint = (items.size + 1) / 2
    val leftWing = items.take(midpoint)
    val rightWing = items.drop(midpoint)
    val podShape = RoundedCornerShape(20.dp)
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "splitDockSlide")

    Row(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .testTag("prism_nav_split_dock"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        @Composable
        fun WingPod(
            wingItems: List<PrismNavItem>,
            wingStartIndex: Int,
            modifier: Modifier
        ) {
            Surface(
                modifier = modifier
                    .height(height)
                    .prismVisualShadow(
                        visualStyle = visualStyle,
                        shape = podShape,
                        shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                        offsetDp = 3.dp
                    ),
                shape = podShape,
                color = styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark),
                border = styledBorderStroke(colors.border, visualStyle, colors.isDark, colors.textPrimary),
                shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 8.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(height)
                ) {
                    if (wingItems.isNotEmpty()) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(height)
                                .padding(horizontal = 5.dp, vertical = 4.dp)
                        ) {
                            val count = wingItems.size
                            val spacingPx = 4.dp.toPx()
                            val totalSpacing = spacingPx * (count - 1).coerceAtLeast(0)
                            val slotW = ((size.width - totalSpacing) / count.toFloat()).coerceAtLeast(1f)
                            val localIndex = animatedIndex - wingStartIndex.toFloat()

                            // Only draw the sliding pill when it intersects this wing
                            if (localIndex > -0.95f && localIndex < count.toFloat() - 0.05f) {
                                val rawLeft = localIndex * (slotW + spacingPx)
                                val clampedLeft = rawLeft.coerceIn(0f, size.width)
                                val clampedRight = (rawLeft + slotW).coerceIn(0f, size.width)
                                val visibleW = clampedRight - clampedLeft
                                if (visibleW > 1f) {
                                    val corner = 15.dp.toPx()
                                    drawRoundRect(
                                        color = colors.accent,
                                        topLeft = Offset(clampedLeft, 0f),
                                        size = Size(visibleW, size.height),
                                        cornerRadius = CornerRadius(corner, corner)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(height)
                            .padding(horizontal = 5.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        wingItems.forEach { item ->
                            val selected = currentDestination == item.destination
                            val fgTint by animateColorAsState(
                                targetValue = if (selected) colors.onAccent else colors.textSecondary,
                                animationSpec = tween(220),
                                label = "splitDockTint_${item.id}"
                            )
                            val iconScale by animateFloatAsState(
                                targetValue = if (selected) 1.06f else 1f,
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                label = "splitDockScale_${item.id}"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(height - 8.dp)
                                    .clip(RoundedCornerShape(15.dp))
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
                                        tint = fgTint,
                                        modifier = Modifier
                                            .size(19.dp)
                                            .scale(iconScale)
                                    )
                                    if (showLabels && !compactMode) {
                                        Text(
                                            text = item.label,
                                            color = fgTint,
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

        if (leftWing.isNotEmpty()) {
            WingPod(
                wingItems = leftWing,
                wingStartIndex = 0,
                modifier = Modifier.weight(leftWing.size.toFloat())
            )
        }
        if (rightWing.isNotEmpty()) {
            // Center luminous connector node
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
            )
            WingPod(
                wingItems = rightWing,
                wingStartIndex = leftWing.size,
                modifier = Modifier.weight(rightWing.size.toFloat())
            )
        }
    }
}

/**
 * Style 11: Curved Wave — Sculpted floating bar with a smooth rising wave arch under the active tab.
 */
@Composable
private fun CurvedWaveNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 58.dp else 66.dp
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "curvedWaveSlide")
    val shape = RoundedCornerShape(22.dp)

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
            .testTag("prism_nav_curved_wave"),
        shape = shape,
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
                ) {
                    val horizontalPadPx = 6.dp.toPx()
                    val trackW = (size.width - horizontalPadPx * 2f).coerceAtLeast(1f)
                    val slotWidth = trackW / items.size.toFloat()
                    val centerX = horizontalPadPx + slotWidth * (animatedIndex + 0.5f)
                    val waveHalf = (slotWidth * 0.48f).coerceAtLeast(24.dp.toPx())
                    val peakHeight = 14.dp.toPx()

                    drawRoundRect(
                        color = colors.accentSoft.copy(alpha = 0.48f),
                        topLeft = Offset(horizontalPadPx + slotWidth * animatedIndex + 3.dp.toPx(), 5.dp.toPx()),
                        size = Size((slotWidth - 6.dp.toPx()).coerceAtLeast(1f), (size.height - 16.dp.toPx()).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                    )

                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(centerX - waveHalf, size.height)
                        cubicTo(
                            centerX - waveHalf * 0.45f,
                            size.height,
                            centerX - waveHalf * 0.35f,
                            size.height - peakHeight,
                            centerX,
                            size.height - peakHeight
                        )
                        cubicTo(
                            centerX + waveHalf * 0.35f,
                            size.height - peakHeight,
                            centerX + waveHalf * 0.45f,
                            size.height,
                            centerX + waveHalf,
                            size.height
                        )
                        close()
                    }
                    drawPath(path = path, color = colors.accent)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = currentDestination == item.destination
                    val lift by animateDpAsState(
                        targetValue = if (selected) (-3).dp else 0.dp,
                        animationSpec = tween(250, easing = FastOutSlowInEasing),
                        label = "waveLift_${item.id}"
                    )
                    val tint by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        animationSpec = tween(220),
                        label = "waveTint_${item.id}"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.06f else 1f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "waveScale_${item.id}"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height)
                            .clickable { onSelectDestination(item.destination) }
                            .testTag("nav_${item.id.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.offset(y = lift),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier
                                    .size(20.dp)
                                    .scale(iconScale)
                            )
                            if (showLabels && !compactMode) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    color = tint,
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
 * Style 13: Animated Glass Capsule — Frosted glassmorphism rail with a luminous sliding prism capsule
 * and specular top-edge sheen.
 */
@Composable
private fun AnimatedGlassCapsuleNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 56.dp else 64.dp
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "animatedGlassCapsuleSlide")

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
            .testTag("prism_nav_animated_glass_capsule"),
        shape = CircleShape,
        color = styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark),
        border = BorderStroke(
            0.85.dp,
            Brush.linearGradient(
                colors = listOf(
                    colors.accent.copy(alpha = if (colors.isDark) 0.42f else 0.34f),
                    Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.65f),
                    colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.18f)
                )
            )
        ),
        shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 12.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .prismGlassSheen(visualStyle, colors.isDark)
        ) {
            if (items.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(height)
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    val slotWidth = size.width / items.size.toFloat()
                    val pillLeft = slotWidth * animatedIndex
                    val corner = size.height / 2f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = if (colors.isDark) 0.28f else 0.20f),
                                colors.accentSoft.copy(alpha = if (colors.isDark) 0.56f else 0.62f)
                            )
                        ),
                        topLeft = Offset(pillLeft + 2.dp.toPx(), 0f),
                        size = Size((slotWidth - 4.dp.toPx()).coerceAtLeast(1f), size.height),
                        cornerRadius = CornerRadius(corner, corner)
                    )
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (colors.isDark) 0.35f else 0.72f),
                                colors.accent.copy(alpha = 0.45f)
                            )
                        ),
                        topLeft = Offset(pillLeft + 2.dp.toPx(), 0f),
                        size = Size((slotWidth - 4.dp.toPx()).coerceAtLeast(1f), size.height),
                        cornerRadius = CornerRadius(corner, corner),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.9.dp.toPx())
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = currentDestination == item.destination
                    val fgColor by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        animationSpec = tween(220),
                        label = "animGlassFg_${item.id}"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.07f else 1f,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "animGlassScale_${item.id}"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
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
                                    .size(20.dp)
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
 * Style 14: Minimal Underline — Clean floating bar with a precision sliding bottom underline & active glow.
 */
@Composable
private fun MinimalUnderlineNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 54.dp else 62.dp
    val shape = RoundedCornerShape(16.dp)
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "minimalUnderlineSlide")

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
            .testTag("prism_nav_minimal_underline"),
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
                    val slotWidth = size.width / items.size.toFloat()
                    val lineW = (slotWidth * 0.56f).coerceAtLeast(22.dp.toPx())
                    val lineH = 3.dp.toPx()
                    val left = slotWidth * animatedIndex + (slotWidth - lineW) / 2f
                    drawRoundRect(
                        color = colors.accent,
                        topLeft = Offset(left, size.height - lineH - 4.dp.toPx()),
                        size = Size(lineW, lineH),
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
                        animationSpec = tween(220),
                        label = "minUnderlineFg_${item.id}"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height)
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
                                modifier = Modifier.size(20.dp)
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
 * Style 15: Expanding Active Pill — Dynamic pill where the selected tab expands into a horizontal icon + label badge.
 */
@Composable
private fun ExpandingPillNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode) 56.dp else 62.dp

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
            .testTag("prism_nav_expanding_pill"),
        shape = CircleShape,
        color = styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.border, visualStyle, colors.isDark, colors.textPrimary),
        shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 9.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEach { item ->
                val selected = currentDestination == item.destination
                val animatedWeight by animateFloatAsState(
                    targetValue = if (selected && showLabels && !compactMode) 1.75f else 1f,
                    animationSpec = spring(
                        dampingRatio = 0.8f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "expPillWeight_${item.id}"
                )
                val pillBg by animateColorAsState(
                    targetValue = if (selected) colors.accentSoft else Color.Transparent,
                    animationSpec = tween(220),
                    label = "expPillBg_${item.id}"
                )
                val fgColor by animateColorAsState(
                    targetValue = if (selected) colors.accent else colors.textSecondary,
                    animationSpec = tween(220),
                    label = "expPillFg_${item.id}"
                )
                Box(
                    modifier = Modifier
                        .weight(animatedWeight.coerceAtLeast(0.5f))
                        .heightIn(min = 48.dp)
                        .height(height - 10.dp)
                        .clip(CircleShape)
                        .background(pillBg)
                        .clickable { onSelectDestination(item.destination) }
                        .testTag("nav_${item.id.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                            contentDescription = item.label,
                            tint = fgColor,
                            modifier = Modifier.size(20.dp)
                        )
                        AnimatedVisibility(
                            visible = selected && showLabels && !compactMode,
                            enter = fadeIn(tween(180)) + expandHorizontally(tween(220, easing = FastOutSlowInEasing)),
                            exit = fadeOut(tween(120)) + shrinkHorizontally(tween(160))
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = item.label,
                                    color = fgColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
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
 * Style 16: Floating Rounded — Sculpted soft-cornered bar with a smooth radial backdrop highlight.
 */
@Composable
private fun FloatingRoundedNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 56.dp else 64.dp
    val shape = RoundedCornerShape(26.dp)
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "floatingRoundedSlide")

    Surface(
        modifier = Modifier
            .widthIn(max = 450.dp)
            .fillMaxWidth()
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = shape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 3.dp
            )
            .height(height)
            .testTag("prism_nav_floating_rounded"),
        shape = shape,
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
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    val slotWidth = size.width / items.size.toFloat()
                    val left = slotWidth * animatedIndex
                    drawRoundRect(
                        color = colors.accentSoft,
                        topLeft = Offset(left + 3.dp.toPx(), 0f),
                        size = Size((slotWidth - 6.dp.toPx()).coerceAtLeast(1f), size.height),
                        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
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
                        animationSpec = tween(220),
                        label = "floatRoundFg_${item.id}"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height)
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
                                modifier = Modifier.size(20.dp)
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
 * Style 17: Compact Icon Focus — High-density icon-centric rail with crisp active ring & micro-dot.
 */
@Composable
private fun CompactIconNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 50.dp else 56.dp
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "compactIconSlide")

    Surface(
        modifier = Modifier
            .widthIn(max = 390.dp)
            .fillMaxWidth()
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = CircleShape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 3.dp
            )
            .height(height)
            .testTag("prism_nav_compact_icon"),
        shape = CircleShape,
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
                    val slotWidth = size.width / items.size.toFloat()
                    val centerX = slotWidth * (animatedIndex + 0.5f)
                    drawCircle(
                        color = colors.accentSoft,
                        radius = 18.dp.toPx(),
                        center = Offset(centerX, size.height / 2f - 2.dp.toPx())
                    )
                    drawCircle(
                        color = colors.accent,
                        radius = 2.4.dp.toPx(),
                        center = Offset(centerX, size.height - 5.dp.toPx())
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
                        animationSpec = tween(220),
                        label = "compactIconFg_${item.id}"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height)
                            .clickable { onSelectDestination(item.destination) }
                            .testTag("nav_${item.id.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(if (selected) item.selectedIconRes else item.unselectedIconRes),
                            contentDescription = item.label,
                            tint = fgColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Style 18: Modern Frosted Glass — Layered translucent frosted bar with dual specular borders & sliding lens.
 */
@Composable
private fun ModernFrostNav(
    items: List<PrismNavItem>,
    currentDestination: AppDestination,
    compactMode: Boolean,
    showLabels: Boolean,
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val height = if (compactMode || !showLabels) 56.dp else 64.dp
    val shape = RoundedCornerShape(22.dp)
    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val animatedIndex = rememberActiveNavSlideIndex(selectedIndex, "modernFrostSlide")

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
            .testTag("prism_nav_modern_frost"),
        shape = shape,
        color = styledSurfaceColor(colors.surfaceElevated, PrismVisualStyle.GLASSY, colors.isDark, PrismGlassTier.FLOATING),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (colors.isDark) 0.36f else 0.90f),
                    colors.accent.copy(alpha = if (colors.isDark) 0.30f else 0.26f),
                    Color.White.copy(alpha = if (colors.isDark) 0.18f else 0.64f)
                )
            )
        ),
        shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else 14.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .prismGlassSheen(PrismVisualStyle.GLASSY, colors.isDark, PrismGlassTier.FLOATING)
        ) {
            if (items.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(height)
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    val slotWidth = size.width / items.size.toFloat()
                    val left = slotWidth * animatedIndex + 2.dp.toPx()
                    val lensW = (slotWidth - 4.dp.toPx()).coerceAtLeast(1f)
                    val corner = 16.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (colors.isDark) 0.16f else 0.38f),
                                colors.accentSoft.copy(alpha = if (colors.isDark) 0.54f else 0.62f)
                            )
                        ),
                        topLeft = Offset(left, 0f),
                        size = Size(lensW, size.height),
                        cornerRadius = CornerRadius(corner, corner)
                    )
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (colors.isDark) 0.34f else 0.72f),
                                colors.accent.copy(alpha = 0.42f)
                            )
                        ),
                        topLeft = Offset(left, 0f),
                        size = Size(lensW, size.height),
                        cornerRadius = CornerRadius(corner, corner),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.9.dp.toPx())
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = currentDestination == item.destination
                    val fgColor by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        animationSpec = tween(220),
                        label = "modernFrostFg_${item.id}"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height - 10.dp)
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
                                modifier = Modifier.size(20.dp)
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
