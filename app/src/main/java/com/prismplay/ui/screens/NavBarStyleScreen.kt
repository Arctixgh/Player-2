package com.prismplay.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.data.preferences.NavigationPosition
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismChip
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismNavigationBar
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.components.prismNavClearance
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.viewmodel.AppDestination

@Composable
fun NavBarStyleScreen(
    settings: PlayerSettings,
    onSelectNavStyle: (NavigationStyle) -> Unit,
    onUpdateCompactMode: (Boolean) -> Unit,
    onUpdateShowLabels: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val colors = PrismTheme.colors
    var previewDestinationName by rememberSaveable { mutableStateOf(AppDestination.HOME.name) }
    val previewDestination = remember(previewDestinationName) {
        AppDestination.entries.firstOrNull { it.name == previewDestinationName } ?: AppDestination.HOME
    }

    val styleRows = remember {
        NavigationStyle.entries.chunked(2)
    }

    val systemBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val liveBottomBarClearance = prismNavClearance(
        style = settings.navStyle,
        compactMode = settings.navCompactMode,
        showLabels = settings.navShowLabels
    ) + systemBottomInset + 24.dp

    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("nav_bar_style_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = liveBottomBarClearance
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                PrismTopBar(
                    title = "Navigation Bar Style",
                    subtitle = "${settings.navStyle.label} · ${if (settings.navCompactMode) "Compact" else "Standard"}",
                    applyStatusBarPadding = false,
                    horizontalPadding = 0.dp,
                    titleStyle = MaterialTheme.typography.titleLarge,
                    titleMaxLines = 2,
                    subtitleMaxLines = 2,
                    leading = {
                        PrismIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Settings",
                            onClick = onBack,
                            modifier = Modifier.testTag("nav_bar_style_back_button")
                        )
                    }
                )
            }

            // Live Interactive In-App Viewport Preview
            item {
                LiveInAppNavBarPreviewCard(
                    settings = settings,
                    previewDestination = previewDestination,
                    onSelectPreviewDestination = { dest ->
                        previewDestinationName = dest.name
                    },
                    onUpdateCompactMode = onUpdateCompactMode,
                    onUpdateShowLabels = onUpdateShowLabels
                )
            }

            // Section Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "All Bar Styles",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Tap any style to apply and preview it immediately",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    PrismBadge(text = "${NavigationStyle.entries.size}")
                }
            }

            // Compact 2-Column Virtualized Grid of all Navigation Bar Styles
            items(
                items = styleRows,
                key = { row -> "nav_row_${row.first().name}" },
                contentType = { "nav_style_row" }
            ) { rowStyles ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowStyles.forEach { style ->
                        NavBarStyleOptionCard(
                            style = style,
                            selected = settings.navStyle == style,
                            onClick = { onSelectNavStyle(style) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowStyles.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Actual 1:1 Bottom Navigation Bar pinned at the bottom of the screen for real-device preview
        PrismNavigationBar(
            currentDestination = previewDestination,
            style = settings.navStyle,
            position = NavigationPosition.BOTTOM,
            compactMode = settings.navCompactMode,
            showLabels = settings.navShowLabels,
            navOrder = settings.navOrder,
            hiddenItems = settings.navHiddenItems,
            onSelectDestination = { dest ->
                previewDestinationName = dest.name
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .testTag("nav_bar_live_bottom_preview")
        )
    }
}

@Composable
private fun LiveInAppNavBarPreviewCard(
    settings: PlayerSettings,
    previewDestination: AppDestination,
    onSelectPreviewDestination: (AppDestination) -> Unit,
    onUpdateCompactMode: (Boolean) -> Unit,
    onUpdateShowLabels: (Boolean) -> Unit
) {
    val colors = PrismTheme.colors

    PrismCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_nav_bar_preview_card"),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE IN-APP PREVIEW",
                        color = colors.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "${settings.navStyle.label} · Active tab: ${previewDestination.label}",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                PrismBadge(text = "Interactive")
            }

            // Simulated App Screen Viewport with the REAL PrismNavigationBar inside
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                colors.background,
                                colors.surfaceSubtle
                            )
                        )
                    )
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Simulated Mini App Screen Content responding to selected preview tab
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (previewDestination) {
                                        AppDestination.LIBRARY -> ImageVector.vectorResource(R.drawable.ic_m_video_library)
                                        AppDestination.ONLINE -> ImageVector.vectorResource(R.drawable.ic_m_public)
                                        AppDestination.IPTV -> ImageVector.vectorResource(R.drawable.ic_m_live_tv)
                                        else -> Icons.Default.Home
                                    },
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "PrismPlay · ${previewDestination.label}",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Tap tabs on the bar below to preview motion",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // Mini simulated Now Playing chip
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.surfaceElevated)
                                .border(0.5.dp, colors.borderSubtle, CircleShape)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "4K HDR",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }

                    // Simulated content cards above the navigation bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        repeat(3) { idx ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (idx == 0) colors.accentSoft.copy(alpha = 0.55f)
                                        else colors.surfaceElevated
                                    )
                                    .border(
                                        0.5.dp,
                                        if (idx == 0) colors.accent.copy(alpha = 0.45f) else colors.borderSubtle,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(if (idx == 0) 0.75f else 0.6f)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (idx == 0) colors.accent else colors.textMuted.copy(alpha = 0.45f)
                                        )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Exact Live PrismNavigationBar rendered inside the simulated app frame
                    PrismNavigationBar(
                        currentDestination = previewDestination,
                        style = settings.navStyle,
                        position = NavigationPosition.BOTTOM,
                        compactMode = settings.navCompactMode,
                        showLabels = settings.navShowLabels,
                        navOrder = settings.navOrder,
                        hiddenItems = settings.navHiddenItems,
                        onSelectDestination = onSelectPreviewDestination,
                        applySystemInsets = false
                    )
                }
            }

            // Quick Toggles for Compact Mode & Labels right under the live preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrismChip(
                    label = if (settings.navShowLabels) "Labels: Shown" else "Labels: Hidden",
                    selected = settings.navShowLabels,
                    onClick = { onUpdateShowLabels(!settings.navShowLabels) },
                    useMonospace = false,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_style_toggle_labels")
                )
                PrismChip(
                    label = if (settings.navCompactMode) "Height: Compact" else "Height: Standard",
                    selected = settings.navCompactMode,
                    onClick = { onUpdateCompactMode(!settings.navCompactMode) },
                    useMonospace = false,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_style_toggle_compact")
                )
            }
        }
    }
}

@Composable
private fun NavBarStyleOptionCard(
    style: NavigationStyle,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors

    PrismCard(
        modifier = modifier
            .heightIn(min = 98.dp)
            .testTag("nav_style_card_${style.name.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        containerColor = if (selected) colors.accentSoft else colors.surface,
        borderColor = if (selected) colors.accent else colors.borderSubtle,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Miniature schematic preview of the specific bar style
            NavStyleMiniPreviewGraphic(
                style = style,
                selected = selected
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = style.label,
                        color = if (selected) colors.accent else colors.textPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = style.description,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = if (selected) {
                        Icons.Default.CheckCircle
                    } else {
                        ImageVector.vectorResource(R.drawable.ic_m_radio_button_unchecked_outlined)
                    },
                    contentDescription = if (selected) "Selected" else "Not selected",
                    tint = if (selected) colors.accent else colors.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun NavStyleMiniPreviewGraphic(
    style: NavigationStyle,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val activeAccent = colors.accent
    val inactiveDot = colors.textMuted.copy(alpha = 0.55f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.background)
            .border(
                1.dp,
                if (selected) colors.accent.copy(alpha = 0.55f) else colors.borderSubtle,
                RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        when (style) {
            NavigationStyle.FLOATING_PILL -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, RoundedCornerShape(7.dp))
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                    }
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(inactiveDot)
                        )
                    }
                }
            }

            NavigationStyle.GLASS_CAPSULE -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, CircleShape)
                        .padding(horizontal = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .height(13.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(inactiveDot)
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                }
            }

            NavigationStyle.NEON_HORIZON -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, RoundedCornerShape(6.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(inactiveDot)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 10.dp)
                            .width(18.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                }
            }

            NavigationStyle.DETACHED_ISLANDS -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                ) {
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(activeAccent)
                    )
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surfaceElevated)
                                .border(0.5.dp, colors.border, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(4.5.dp)
                                    .clip(CircleShape)
                                    .background(inactiveDot)
                            )
                        }
                    }
                }
            }

            NavigationStyle.ELEVATED_ORBIT -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(15.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surfaceElevated)
                            .border(0.5.dp, colors.border, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Spacer(modifier = Modifier.width(14.dp))
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(inactiveDot)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 12.dp)
                            .offset(y = (-1).dp)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                }
            }

            NavigationStyle.MINIMAL_LINE -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .background(colors.surface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(colors.borderSubtle)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .width(20.dp)
                                .height(2.dp)
                                .background(activeAccent)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(4.5.dp)
                                    .clip(CircleShape)
                                    .background(inactiveDot)
                            )
                        }
                    }
                }
            }

            NavigationStyle.FLOATING_DOCK -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .background(colors.surfaceElevated)
                        .border(
                            0.5.dp,
                            colors.border,
                            RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 11.dp)
                            .width(14.dp)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(4.5.dp)
                                    .clip(CircleShape)
                                    .background(inactiveDot)
                            )
                        }
                    }
                }
            }

            NavigationStyle.CYBER_BRACKET -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, RoundedCornerShape(5.dp))
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(12.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, activeAccent, RoundedCornerShape(3.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                    }
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(inactiveDot)
                        )
                    }
                }
            }

            NavigationStyle.HALO_RING -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, CircleShape)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(colors.accentSoft)
                            .border(1.2.dp, activeAccent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                    }
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(inactiveDot)
                        )
                    }
                }
            }

            NavigationStyle.SPLIT_DOCK -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(colors.surfaceElevated)
                            .border(0.5.dp, colors.border, RoundedCornerShape(7.dp))
                            .padding(horizontal = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Box(
                            modifier = Modifier
                                .width(14.dp)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(activeAccent)
                        )
                        Box(
                            modifier = Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(inactiveDot)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(colors.surfaceElevated)
                            .border(0.5.dp, colors.border, RoundedCornerShape(7.dp)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        repeat(2) {
                            Box(
                                modifier = Modifier
                                    .size(4.5.dp)
                                    .clip(CircleShape)
                                    .background(inactiveDot)
                            )
                        }
                    }
                }
            }

            NavigationStyle.CURVED_WAVE -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, RoundedCornerShape(7.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Box(
                            modifier = Modifier
                                .offset(y = (-2).dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(4.5.dp)
                                    .clip(CircleShape)
                                    .background(inactiveDot)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 7.dp)
                            .width(22.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(activeAccent)
                    )
                }
            }

            NavigationStyle.EXPANDABLE_BAR -> {
                Row(
                    modifier = Modifier
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, CircleShape)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(activeAccent.copy(alpha = 0.7f))
                    )
                }
            }

            NavigationStyle.ANIMATED_GLASS_CAPSULE -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated.copy(alpha = 0.9f))
                        .border(0.8.dp, activeAccent.copy(alpha = 0.4f), CircleShape)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .height(13.dp)
                            .clip(CircleShape)
                            .background(colors.accentSoft)
                            .border(0.8.dp, activeAccent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                    }
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(inactiveDot)
                        )
                    }
                }
            }

            NavigationStyle.MINIMAL_UNDERLINE -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, RoundedCornerShape(6.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.5.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(4.5.dp)
                                    .clip(CircleShape)
                                    .background(inactiveDot)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 7.dp, bottom = 2.dp)
                            .width(18.dp)
                            .height(2.2.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                }
            }

            NavigationStyle.EXPANDING_PILL -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, CircleShape)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .width(34.dp)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(colors.accentSoft)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                        Box(
                            modifier = Modifier
                                .width(14.dp)
                                .height(3.5.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                    }
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(inactiveDot)
                        )
                    }
                }
            }

            NavigationStyle.FLOATING_ROUNDED -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(13.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                    }
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(inactiveDot)
                        )
                    }
                }
            }

            NavigationStyle.COMPACT_ICON -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .height(16.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, CircleShape)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                    }
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(inactiveDot)
                        )
                    }
                }
            }

            NavigationStyle.MODERN_FROST -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceElevated.copy(alpha = 0.85f))
                        .border(0.8.dp, activeAccent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(13.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.accentSoft)
                            .border(0.7.dp, activeAccent.copy(alpha = 0.6f), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                    }
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(inactiveDot)
                        )
                    }
                }
            }

            NavigationStyle.LIQUID_NAVIGATION -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, CircleShape)
                        .padding(horizontal = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(13.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                        Box(
                            modifier = Modifier
                                .width(6.dp)
                                .height(6.dp)
                                .offset(x = (-2).dp)
                                .clip(CircleShape)
                                .background(activeAccent.copy(alpha = 0.85f))
                        )
                    }
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(inactiveDot)
                        )
                    }
                }
            }

            NavigationStyle.MAGNETIC_UNDERLINE -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, RoundedCornerShape(6.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.5.dp)
                                .clip(CircleShape)
                                .background(activeAccent)
                        )
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(4.5.dp)
                                    .clip(CircleShape)
                                    .background(inactiveDot)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 6.dp, vertical = 2.5.dp)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(colors.borderSubtle)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 7.dp, bottom = 2.dp)
                            .width(24.dp)
                            .height(2.4.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                }
            }

            NavigationStyle.MACOS_FLOATING_DOCK -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(colors.surfaceElevated)
                            .border(0.5.dp, colors.border, RoundedCornerShape(7.dp))
                            .padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Box(
                            modifier = Modifier
                                .offset(y = (-2).dp)
                                .size(11.dp)
                                .clip(RoundedCornerShape(3.5.dp))
                                .background(colors.accentSoft)
                                .border(0.7.dp, activeAccent, RoundedCornerShape(3.5.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(activeAccent)
                            )
                        }
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(colors.surface)
                                    .border(0.5.dp, colors.borderSubtle, RoundedCornerShape(3.dp))
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 8.dp)
                            .width(16.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                }
            }
        }
    }
}
