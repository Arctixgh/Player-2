package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.NavigationPosition
import com.example.data.preferences.NavigationStyle
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismTheme
import com.example.ui.theme.PrismVisualStyle
import com.example.ui.viewmodel.AppDestination

data class PrismNavItem(
    val id: String,
    val destination: AppDestination,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val canHide: Boolean = true
)

val ALL_PRISM_NAV_ITEMS = listOf(
    PrismNavItem("HOME", AppDestination.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, canHide = false),
    PrismNavItem("LIBRARY", AppDestination.LIBRARY, "Library", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary),
    PrismNavItem("ONLINE", AppDestination.ONLINE, "Stream", Icons.Filled.Public, Icons.Outlined.Public),
    PrismNavItem("IPTV", AppDestination.IPTV, "IPTV", Icons.Filled.LiveTv, Icons.Outlined.LiveTv)
)

fun resolveVisibleNavItems(order: List<String>, hiddenIds: Set<String>): List<PrismNavItem> {
    val map = ALL_PRISM_NAV_ITEMS.associateBy { it.id }
    val ordered = order.mapNotNull { map[it] }
    val missing = ALL_PRISM_NAV_ITEMS.filter { item -> ordered.none { it.id == item.id } }
    return (ordered + missing).filter { item -> !item.canHide || item.id !in hiddenIds }
}

fun prismNavClearance(
    style: NavigationStyle,
    compactMode: Boolean,
    showLabels: Boolean
): Dp {
    return when (style) {
        NavigationStyle.EXPANDABLE_BAR -> 76.dp
        NavigationStyle.FLOATING_DOCK -> if (compactMode || !showLabels) 68.dp else 78.dp
        NavigationStyle.FLOATING_PILL -> if (compactMode || !showLabels) 80.dp else 90.dp
        NavigationStyle.GLASS_CAPSULE -> if (compactMode || !showLabels) 78.dp else 86.dp
        NavigationStyle.NEON_HORIZON -> if (compactMode || !showLabels) 78.dp else 88.dp
        NavigationStyle.DETACHED_ISLANDS -> if (compactMode || !showLabels) 78.dp else 86.dp
        NavigationStyle.ELEVATED_ORBIT -> if (compactMode || !showLabels) 86.dp else 94.dp
        NavigationStyle.MINIMAL_LINE -> if (compactMode || !showLabels) 66.dp else 76.dp
        NavigationStyle.CYBER_BRACKET -> if (compactMode || !showLabels) 78.dp else 88.dp
        NavigationStyle.HALO_RING -> if (compactMode || !showLabels) 80.dp else 88.dp
        NavigationStyle.SPLIT_DOCK -> if (compactMode || !showLabels) 78.dp else 86.dp
        NavigationStyle.CURVED_WAVE -> if (compactMode || !showLabels) 82.dp else 90.dp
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

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(insetModifier),
        contentAlignment = Alignment.Center
    ) {
        when (style) {
            NavigationStyle.FLOATING_PILL -> FloatingPillNav(
                items = visibleItems,
                currentDestination = currentDestination,
                compactMode = compactMode,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination
            )

            NavigationStyle.FLOATING_DOCK -> DockedNavBar(
                items = visibleItems,
                currentDestination = currentDestination,
                position = position,
                compactMode = compactMode,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination,
                applySystemInsets = applySystemInsets
            )

            NavigationStyle.GLASS_CAPSULE -> GlassCapsuleNav(
                items = visibleItems,
                currentDestination = currentDestination,
                compactMode = compactMode,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination
            )

            NavigationStyle.NEON_HORIZON -> NeonHorizonNav(
                items = visibleItems,
                currentDestination = currentDestination,
                compactMode = compactMode,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination
            )

            NavigationStyle.DETACHED_ISLANDS -> DetachedIslandsNav(
                items = visibleItems,
                currentDestination = currentDestination,
                compactMode = compactMode,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination
            )

            NavigationStyle.ELEVATED_ORBIT -> ElevatedOrbitNav(
                items = visibleItems,
                currentDestination = currentDestination,
                compactMode = compactMode,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination
            )

            NavigationStyle.MINIMAL_LINE -> MinimalLineNav(
                items = visibleItems,
                currentDestination = currentDestination,
                position = position,
                compactMode = compactMode,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination,
                applySystemInsets = applySystemInsets
            )

            NavigationStyle.CYBER_BRACKET -> CyberBracketNav(
                items = visibleItems,
                currentDestination = currentDestination,
                compactMode = compactMode,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination
            )

            NavigationStyle.HALO_RING -> HaloRingNav(
                items = visibleItems,
                currentDestination = currentDestination,
                compactMode = compactMode,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination
            )

            NavigationStyle.SPLIT_DOCK -> SplitDockNav(
                items = visibleItems,
                currentDestination = currentDestination,
                compactMode = compactMode,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination
            )

            NavigationStyle.CURVED_WAVE -> CurvedWaveNav(
                items = visibleItems,
                currentDestination = currentDestination,
                compactMode = compactMode,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination
            )

            NavigationStyle.EXPANDABLE_BAR -> ExpandableSwitcherNav(
                items = visibleItems,
                currentDestination = currentDestination,
                showLabels = showLabels,
                onSelectDestination = onSelectDestination
            )
        }
    }
}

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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEach { item ->
                val selected = currentDestination == item.destination
                val itemBg = if (selected) colors.accentSoft else Color.Transparent
                val itemTint = if (selected) colors.accent else colors.textSecondary

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(height - 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(itemBg)
                        .clickable { onSelectDestination(item.destination) }
                        .testTag("nav_${item.id.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            tint = itemTint,
                            modifier = Modifier.size(if (compactMode) 20.dp else 21.dp)
                        )
                        if (showLabels && !compactMode) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                color = itemTint,
                                fontSize = 11.sp,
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
    val activeWeight = if (expandActiveLabel && items.size > 1) 1.85f else 1f
    val totalWeight = (items.size - 1).coerceAtLeast(0) * 1f + activeWeight
    val targetCenterFraction = if (items.isNotEmpty() && totalWeight > 0f) {
        (selectedIndex.toFloat() + (activeWeight / 2f)) / totalWeight
    } else {
        0.5f
    }
    val animatedCenterFraction by animateFloatAsState(
        targetValue = targetCenterFraction,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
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
    val dockTopColor = styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark)
    val dockBottomColor = styledSurfaceColor(colors.surface, visualStyle, colors.isDark)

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
            colors.textPrimary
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
                .prismGlassSheen(visualStyle, colors.isDark)
                .then(internalInsetModifier),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .height(barHeight)
            ) {
                // Spring-gliding luminous accent beam & ambient spotlight wash
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                ) {
                    val horizontalInsetPx = 12.dp.toPx()
                    val trackWidth = (size.width - horizontalInsetPx * 2f).coerceAtLeast(1f)
                    val centerX = horizontalInsetPx + trackWidth * animatedCenterFraction
                    val beamWidth = 34.dp.toPx()
                    val beamHeight = 3.dp.toPx()
                    val beamY = if (position == NavigationPosition.BOTTOM) 0f else size.height - beamHeight

                    val glowRadius = 56.dp.toPx()
                    val glowCenterY = if (position == NavigationPosition.BOTTOM) 6.dp.toPx() else size.height - 6.dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(centerX, glowCenterY),
                            radius = glowRadius
                        ),
                        radius = glowRadius,
                        center = Offset(centerX, glowCenterY)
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
                            animationSpec = spring(
                                dampingRatio = 0.78f,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "dockTabWeight_${item.id}"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.06f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "dockIconScale_${item.id}"
                        )
                        val iconLift by animateDpAsState(
                            targetValue = if (selected && !expandActiveLabel) (-1.5).dp else 0.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "dockIconLift_${item.id}"
                        )
                        val pillContainerColor by animateColorAsState(
                            targetValue = when {
                                selected && expandActiveLabel -> colors.accent
                                selected -> colors.accentSoft
                                else -> Color.Transparent
                            },
                            animationSpec = tween(200),
                            label = "dockPillBg_${item.id}"
                        )
                        val activeForegroundColor by animateColorAsState(
                            targetValue = when {
                                selected && expandActiveLabel -> colors.onAccent
                                selected -> colors.accent
                                else -> colors.textSecondary
                            },
                            animationSpec = tween(180),
                            label = "dockFg_${item.id}"
                        )

                        Box(
                            modifier = Modifier
                                .weight(animatedWeight.coerceAtLeast(0.5f))
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(pillContainerColor)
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
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                        tint = activeForegroundColor,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .scale(iconScale)
                                    )
                                    AnimatedVisibility(
                                        visible = selected,
                                        enter = fadeIn(tween(180)) + expandHorizontally(
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                        ),
                                        exit = fadeOut(tween(110)) + shrinkHorizontally(tween(140))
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
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                        tint = activeForegroundColor,
                                        modifier = Modifier
                                            .size(21.dp)
                                            .scale(iconScale)
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(width = if (selected) 14.dp else 0.dp, height = 3.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent)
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
                        imageVector = activeItem.selectedIcon,
                        contentDescription = "Open navigation menu",
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    if (showLabels) {
                        Text(
                            text = activeItem.label,
                            color = colors.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items.forEach { item ->
                        val selected = currentDestination == item.destination
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (selected) colors.accentSoft else Color.Transparent)
                                .clickable {
                                    onSelectDestination(item.destination)
                                    expanded = false
                                }
                                .testTag("nav_${item.id.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = if (selected) colors.accent else colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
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
 * Style 3: Sliding Capsule — Full stadium capsule rail with a spring-gliding filled accent pill
 * that travels smoothly behind the active tab.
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
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.76f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glassCapsuleSlide"
    )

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
                        animationSpec = tween(180),
                        label = "capsuleFg_${item.id}"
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
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = fgColor,
                                modifier = Modifier.size(if (compactMode) 19.dp else 20.dp)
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
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "neonHorizonSlide"
    )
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
                    val slotWidth = size.width / items.size.toFloat()
                    val centerX = slotWidth * (animatedIndex + 0.5f)
                    val laserWidth = (slotWidth * 0.48f).coerceAtLeast(24.dp.toPx())
                    val laserHeight = 3.5.dp.toPx()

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
                        animationSpec = tween(180),
                        label = "neonFg_${item.id}"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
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
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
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
                                    fontSize = 11.sp,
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
 * expands horizontally into a vibrant accent pill while inactive tabs sit in separate circular/squircle islands.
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

    Row(
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .testTag("prism_nav_detached_islands"),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            val selected = currentDestination == item.destination
            val expandWeight by animateFloatAsState(
                targetValue = if (selected && showLabels && !compactMode) 1.65f else 1f,
                animationSpec = spring(
                    dampingRatio = 0.76f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "islandWeight_${item.id}"
            )
            val podShape = RoundedCornerShape(18.dp)
            val podBg = if (selected) {
                colors.accent
            } else {
                styledSurfaceColor(colors.surfaceElevated, visualStyle, colors.isDark)
            }
            val podBorder = if (selected) {
                BorderStroke(1.5.dp, colors.accent)
            } else {
                styledBorderStroke(colors.border, visualStyle, colors.isDark, colors.textPrimary)
            }
            val contentTint = if (selected) colors.onAccent else colors.textSecondary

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
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                        tint = contentTint,
                        modifier = Modifier.size(20.dp)
                    )
                    if (selected && showLabels && !compactMode) {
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

/**
 * Style 6: Elevated Orbit — Architectural floating bar where the selected destination
 * lifts upward into a glowing circular orb with its label anchored underneath.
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
                        targetValue = if (selected) (-8).dp else 0.dp,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "orbitLift_${item.id}"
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
                                    .size(if (selected) 38.dp else 32.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) colors.accent else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = if (selected) colors.onAccent else colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (showLabels && !compactMode) {
                                Text(
                                    text = item.label,
                                    color = if (selected) colors.accent else colors.textSecondary,
                                    fontSize = 11.sp,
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
 * Style 7: Minimal Line — Ultra-clean edge-to-edge architectural bar with a crisp top hairline
 * and an animated accent line + indicator dot.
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
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.8f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "minimalLineSlide"
    )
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
                    .height(2.dp)
                    .background(colors.borderSubtle)
            ) {
                if (items.isNotEmpty()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    ) {
                        val slotWidth = size.width / items.size.toFloat()
                        val lineWidth = slotWidth * 0.55f
                        val startX = slotWidth * animatedIndex + (slotWidth - lineWidth) / 2f
                        drawRect(
                            color = colors.accent,
                            topLeft = Offset(startX, 0f),
                            size = Size(lineWidth, size.height)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .height(height)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = currentDestination == item.destination
                    val tint = if (selected) colors.accent else colors.textSecondary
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
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier.size(20.dp)
                            )
                            if (showLabels && !compactMode) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = item.label,
                                    color = tint,
                                    fontSize = 11.sp,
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
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.75f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "cyberBracketSlide"
    )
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
                    val tint = if (selected) colors.accent else colors.textSecondary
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
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier.size(if (compactMode) 19.dp else 20.dp)
                            )
                            if (showLabels && !compactMode) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    color = tint,
                                    fontSize = 11.sp,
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
 * Style 9: Halo Ring — Frosted stadium bar with a luminous dual-ring halo around the active icon.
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = currentDestination == item.destination
                val ringScale by animateFloatAsState(
                    targetValue = if (selected) 1f else 0.85f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "haloScale_${item.id}"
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
                                .size(if (compactMode) 34.dp else 36.dp)
                                .scale(ringScale)
                                .clip(CircleShape)
                                .background(if (selected) colors.accentSoft else Color.Transparent)
                                .then(
                                    if (selected) {
                                        Modifier.padding(2.dp)
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Canvas(modifier = Modifier.matchParentSize()) {
                                    drawCircle(
                                        color = colors.accent,
                                        radius = size.minDimension / 2f,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8.dp.toPx())
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = if (selected) colors.accent else colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        if (showLabels && !compactMode) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                color = if (selected) colors.accent else colors.textSecondary,
                                fontSize = 10.sp,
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

/**
 * Style 10: Split Twin Dock — Symmetrical twin floating wing pods joined by a glowing center accent bridge.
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

    Row(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .testTag("prism_nav_split_dock"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        @Composable
        fun WingPod(wingItems: List<PrismNavItem>, modifier: Modifier) {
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
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(height - 8.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(if (selected) colors.accent else Color.Transparent)
                                .clickable { onSelectDestination(item.destination) }
                                .testTag("nav_${item.id.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = if (selected) colors.onAccent else colors.textSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                                if (showLabels && !compactMode) {
                                    Text(
                                        text = item.label,
                                        color = if (selected) colors.onAccent else colors.textSecondary,
                                        fontSize = 10.sp,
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

        if (leftWing.isNotEmpty()) {
            WingPod(leftWing, Modifier.weight(leftWing.size.toFloat()))
        }
        if (rightWing.isNotEmpty()) {
            // Center luminous connector node
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
            )
            WingPod(rightWing, Modifier.weight(rightWing.size.toFloat()))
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
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.74f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "curvedWaveSlide"
    )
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
                    val slotWidth = size.width / items.size.toFloat()
                    val centerX = slotWidth * (animatedIndex + 0.5f)
                    val waveHalf = (slotWidth * 0.48f).coerceAtLeast(24.dp.toPx())
                    val peakHeight = 14.dp.toPx()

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
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "waveLift_${item.id}"
                    )
                    val tint = if (selected) colors.accent else colors.textSecondary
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
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier.size(20.dp)
                            )
                            if (showLabels && !compactMode) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.label,
                                    color = tint,
                                    fontSize = 11.sp,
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


