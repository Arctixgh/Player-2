package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.NavigationPosition
import com.example.data.preferences.NavigationStyle
import com.example.data.preferences.PlayerSettings
import com.example.ui.theme.GlassFillNav
import com.example.ui.theme.LiquidAccent
import com.example.ui.theme.LiquidAccentBright
import com.example.ui.theme.LiquidAccentSoft
import com.example.ui.theme.LiquidTextPrimary
import com.example.ui.theme.LiquidTextSecondary
import com.example.ui.theme.LocalPrismColors
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PrismMint
import com.example.ui.viewmodel.AppDestination

data class GlassNavDestination(
    val destination: AppDestination,
    val label: String,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
    val testTag: String
)

private val ALL_NAV_DESTINATIONS = mapOf(
    "HOME" to GlassNavDestination(
        destination = AppDestination.HOME,
        label = "Home",
        activeIcon = Icons.Filled.Home,
        inactiveIcon = Icons.Outlined.Home,
        testTag = "nav_home"
    ),
    "LIBRARY" to GlassNavDestination(
        destination = AppDestination.LIBRARY,
        label = "Library",
        activeIcon = Icons.Filled.VideoLibrary,
        inactiveIcon = Icons.Outlined.VideoLibrary,
        testTag = "nav_library"
    ),
    "ONLINE" to GlassNavDestination(
        destination = AppDestination.ONLINE,
        label = "Stream",
        activeIcon = Icons.Filled.Public,
        inactiveIcon = Icons.Outlined.Public,
        testTag = "nav_online"
    ),
    "PLAYLISTS" to GlassNavDestination(
        destination = AppDestination.PLAYLISTS,
        label = "Vault",
        activeIcon = Icons.Filled.QueueMusic,
        inactiveIcon = Icons.Outlined.QueueMusic,
        testTag = "nav_playlists"
    ),
    "SETTINGS" to GlassNavDestination(
        destination = AppDestination.SETTINGS,
        label = "Settings",
        activeIcon = Icons.Filled.Settings,
        inactiveIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    )
)

@Composable
fun GlassNavigationBar(
    currentDestination: AppDestination,
    settings: PlayerSettings,
    onNavigate: (AppDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleItems = remember(settings.navOrder, settings.navHiddenItems) {
        settings.navOrder
            .filter { it !in settings.navHiddenItems || it == "HOME" || it == "SETTINGS" }
            .mapNotNull { ALL_NAV_DESTINATIONS[it] }
    }

    val safeItems = visibleItems.ifEmpty {
        listOfNotNull(ALL_NAV_DESTINATIONS["HOME"], ALL_NAV_DESTINATIONS["SETTINGS"])
    }

    val positionModifier = when (settings.navPosition) {
        NavigationPosition.BOTTOM -> Modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
        NavigationPosition.TOP -> Modifier
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(positionModifier),
        contentAlignment = Alignment.Center
    ) {
        when (settings.navStyle) {
            NavigationStyle.FLOATING_PILL -> {
                FloatingPrismPillNav(
                    items = safeItems,
                    currentDestination = currentDestination,
                    compact = settings.navCompactMode,
                    showLabels = settings.navShowLabels,
                    onNavigate = onNavigate
                )
            }

            NavigationStyle.FLOATING_DOCK -> {
                FloatingPrismDockNav(
                    items = safeItems,
                    currentDestination = currentDestination,
                    compact = settings.navCompactMode,
                    showLabels = settings.navShowLabels,
                    onNavigate = onNavigate
                )
            }

            NavigationStyle.EXPANDABLE_BAR -> {
                ExpandablePrismNav(
                    items = safeItems,
                    currentDestination = currentDestination,
                    compact = settings.navCompactMode,
                    showLabels = settings.navShowLabels,
                    onNavigate = onNavigate
                )
            }
        }
    }
}

/**
 * Style A – Floating Prism Capsule with luminous cyan-mint sliding crystal tab.
 */
@Composable
private fun FloatingPrismPillNav(
    items: List<GlassNavDestination>,
    currentDestination: AppDestination,
    compact: Boolean,
    showLabels: Boolean,
    onNavigate: (AppDestination) -> Unit
) {
    val barHeight = when {
        compact && !showLabels -> 50.dp
        compact -> 56.dp
        !showLabels -> 56.dp
        else -> 64.dp
    }

    val selectedIndex = items.indexOfFirst { it.destination == currentDestination }.coerceAtLeast(0)
    val palette = LocalPrismColors.current

    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .height(barHeight),
        shape = RoundedCornerShape(32.dp),
        fillColor = GlassFillNav,
        accentHighlight = true
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(4.dp)
        ) {
            val itemWidth = maxWidth / items.size.coerceAtLeast(1)
            val indicatorOffset by animateDpAsState(
                targetValue = itemWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "prismPillOffset"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                palette.accent.copy(alpha = if (palette.isDark) 0.30f else 0.18f),
                                palette.mint.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                if (palette.isDark) Color(0xAAFFFFFF) else Color(0xFFFFFFFF),
                                LiquidAccent.copy(alpha = 0.45f)
                            )
                        ),
                        shape = RoundedCornerShape(28.dp)
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val isSelected = item.destination == currentDestination
                    GlassNavigationItem(
                        item = item,
                        selected = isSelected,
                        showLabel = showLabels,
                        compact = compact,
                        onClick = { onNavigate(item.destination) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

/**
 * Style B – Floating Crystal Dock with luminous top prism light bar.
 */
@Composable
private fun FloatingPrismDockNav(
    items: List<GlassNavDestination>,
    currentDestination: AppDestination,
    compact: Boolean,
    showLabels: Boolean,
    onNavigate: (AppDestination) -> Unit
) {
    val barHeight = if (compact) 54.dp else 64.dp
    val palette = LocalPrismColors.current

    GlassSurface(
        modifier = Modifier
            .height(barHeight)
            .animateContentSize(animationSpec = tween(240)),
        shape = RoundedCornerShape(24.dp),
        fillColor = GlassFillNav,
        accentHighlight = true
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = if (compact) 10.dp else 14.dp)
                .fillMaxHeight(),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = item.destination == currentDestination
                val iconScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.16f else 1f,
                    animationSpec = tween(220),
                    label = "prismDockScale"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) LiquidAccentBright else LiquidTextSecondary,
                    animationSpec = tween(220),
                    label = "prismDockTint"
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSelected) palette.accentSoft else Color.Transparent
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onNavigate(item.destination) }
                        .padding(horizontal = if (compact) 10.dp else 13.dp, vertical = 5.dp)
                        .testTag(item.testTag)
                ) {
                    Icon(
                        imageVector = if (isSelected) item.activeIcon else item.inactiveIcon,
                        contentDescription = item.label,
                        tint = iconTint,
                        modifier = Modifier
                            .size(if (compact) 20.dp else 22.dp)
                            .scale(iconScale)
                    )
                    if (showLabels && !compact) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            color = if (isSelected) LiquidTextPrimary else LiquidTextSecondary,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 18.dp else 0.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(listOf(LiquidAccent, PrismMint))
                            )
                    )
                }
            }
        }
    }
}

/**
 * Style C – Expandable Prism Orb Launcher.
 */
@Composable
private fun ExpandablePrismNav(
    items: List<GlassNavDestination>,
    currentDestination: AppDestination,
    compact: Boolean,
    showLabels: Boolean,
    onNavigate: (AppDestination) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val activeItem = items.firstOrNull { it.destination == currentDestination } ?: items.first()
    val palette = LocalPrismColors.current

    GlassSurface(
        modifier = Modifier
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .height(if (compact) 50.dp else 56.dp),
        shape = RoundedCornerShape(28.dp),
        fillColor = GlassFillNav,
        accentHighlight = true
    ) {
        if (!expanded) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable { expanded = true }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .testTag("expandable_nav_collapsed")
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(LiquidAccent, PrismMint))
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = activeItem.activeIcon,
                    contentDescription = activeItem.label,
                    tint = LiquidAccentBright,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = activeItem.label,
                    color = LiquidTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = OutfitFontFamily
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Expand Navigation",
                        tint = LiquidAccentBright,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                items.forEach { item ->
                    val isSelected = item.destination == currentDestination
                    GlassNavigationItem(
                        item = item,
                        selected = isSelected,
                        showLabel = showLabels,
                        compact = true,
                        onClick = {
                            onNavigate(item.destination)
                            expanded = false
                        },
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                if (isSelected) palette.accentSoft else Color.Transparent
                            )
                            .padding(horizontal = 8.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.glassFillSubtle)
                        .clickable { expanded = false },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Collapse Navigation",
                        tint = LiquidTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun GlassNavigationItem(
    item: GlassNavDestination,
    selected: Boolean,
    showLabel: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = tween(220),
        label = "navItemScale"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) LiquidTextPrimary else LiquidTextSecondary,
        animationSpec = tween(220),
        label = "navItemColor"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) LiquidAccentBright else LiquidTextSecondary,
        animationSpec = tween(220),
        label = "navIconTint"
    )

    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .testTag(item.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) item.activeIcon else item.inactiveIcon,
            contentDescription = item.label,
            tint = iconTint,
            modifier = Modifier
                .size(if (compact) 19.dp else 21.dp)
                .scale(iconScale)
        )
        AnimatedVisibility(
            visible = showLabel,
            enter = fadeIn(tween(180)) + expandHorizontally(tween(180)),
            exit = fadeOut(tween(150)) + shrinkHorizontally(tween(150))
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(if (compact) 1.dp else 2.dp))
                Text(
                    text = item.label,
                    color = contentColor,
                    fontSize = if (compact) 9.sp else 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = OutfitFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
