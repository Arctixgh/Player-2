package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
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
    PrismNavItem("PLAYLISTS", AppDestination.PLAYLISTS, "Vault", Icons.AutoMirrored.Filled.QueueMusic, Icons.AutoMirrored.Outlined.QueueMusic),
    PrismNavItem("SETTINGS", AppDestination.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, canHide = false)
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
    modifier: Modifier = Modifier
) {
    val visibleItems = remember(navOrder, hiddenItems) {
        resolveVisibleNavItems(navOrder, hiddenItems)
    }

    val insetModifier = if (position == NavigationPosition.BOTTOM) {
        Modifier
            .navigationBarsPadding()
            .padding(
                bottom = if (style == NavigationStyle.FLOATING_DOCK) 0.dp else 12.dp,
                start = if (style == NavigationStyle.FLOATING_DOCK) 0.dp else 16.dp,
                end = if (style == NavigationStyle.FLOATING_DOCK) 0.dp else 16.dp
            )
    } else {
        Modifier
            .statusBarsPadding()
            .padding(
                top = if (style == NavigationStyle.FLOATING_DOCK) 0.dp else 8.dp,
                start = if (style == NavigationStyle.FLOATING_DOCK) 0.dp else 16.dp,
                end = if (style == NavigationStyle.FLOATING_DOCK) 0.dp else 16.dp
            )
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
    val height = if (compactMode || !showLabels) 56.dp else 64.dp

    Surface(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .height(height)
            .testTag("prism_nav_pill"),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = 8.dp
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
    onSelectDestination: (AppDestination) -> Unit
) {
    val colors = PrismTheme.colors
    val height = if (compactMode || !showLabels) 56.dp else 64.dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("prism_nav_dock"),
        color = colors.surface,
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (position == NavigationPosition.BOTTOM) {
                PrismDivider()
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
                    val itemTint = if (selected) colors.accent else colors.textSecondary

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
                                    .width(44.dp)
                                    .height(28.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) colors.accentSoft else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = itemTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (showLabels && !compactMode) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = item.label,
                                    color = itemTint,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            if (position == NavigationPosition.TOP) {
                PrismDivider()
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
    var expanded by remember { mutableStateOf(false) }
    val activeItem = items.firstOrNull { it.destination == currentDestination } ?: items.first()

    Surface(
        modifier = Modifier.testTag("prism_nav_expandable"),
        shape = CircleShape,
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = 8.dp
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
