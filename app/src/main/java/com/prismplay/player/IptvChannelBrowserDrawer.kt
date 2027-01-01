package com.prismplay.player

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.iptv.ChannelBrowserTab
import com.prismplay.iptv.IptvPlayerSessionState
import com.prismplay.iptv.IptvZapperLogic
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily
import kotlinx.coroutines.delay

/**
 * Redesigned In-player IPTV Channel Browser Drawer.
 * Broadcast-grade glass drawer opening directly over the video with segmented tabs,
 * category filter chips, live EPG previews, and accent-highlighted playing rows.
 */
@Composable
fun IptvChannelBrowserDrawer(
    visible: Boolean,
    isLandscape: Boolean,
    sessionState: IptvPlayerSessionState,
    allChannels: List<IptvChannelEntity>,
    favorites: List<IptvFavoriteEntity>,
    recentChannels: List<IptvRecentChannelEntity>,
    epgByTvgId: Map<String, List<IptvEpgProgramEntity>>,
    onSelectChannel: (IptvChannelEntity, List<IptvChannelEntity>) -> Unit,
    onToggleFavorite: (IptvChannelEntity) -> Unit,
    onLogInteraction: (String, String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    var selectedTab by remember { mutableStateOf(ChannelBrowserTab.ALL) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        onLogInteraction("Opened in-player channel browser", "tab=${selectedTab.name}")
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(30_000L)
        }
    }

    val favoriteUrls = remember(favorites) { favorites.map { it.streamUrl }.toSet() }
    val activePlaylistId = sessionState.playlistId.takeIf { it > 0L }

    // Available channels for the current tab before category/search filtering (for category chip counts)
    val tabChannels = remember(allChannels, favorites, recentChannels, selectedTab, activePlaylistId) {
        IptvZapperLogic.filterBrowserChannels(
            allChannels = allChannels,
            favorites = favorites,
            recentChannels = recentChannels,
            tab = selectedTab,
            selectedCategory = null,
            searchQuery = "",
            playlistIdFilter = activePlaylistId
        )
    }

    val categories = remember(tabChannels) {
        IptvZapperLogic.extractBrowserCategories(tabChannels)
    }

    // Reset selected category if it no longer exists under the chosen tab
    LaunchedEffect(selectedTab, categories) {
        val currentCat = selectedCategory
        if (currentCat != null && categories.none { it.first.equals(currentCat, ignoreCase = true) }) {
            selectedCategory = null
        }
    }

    val displayedChannels = remember(
        allChannels,
        favorites,
        recentChannels,
        selectedTab,
        selectedCategory,
        searchQuery,
        activePlaylistId
    ) {
        IptvZapperLogic.filterBrowserChannels(
            allChannels = allChannels,
            favorites = favorites,
            recentChannels = recentChannels,
            tab = selectedTab,
            selectedCategory = selectedCategory,
            searchQuery = searchQuery,
            playlistIdFilter = activePlaylistId
        )
    }

    val drawerContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top atmospheric hairline
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                PlayerPalette.accent,
                                PlayerPalette.secondaryAccent.copy(alpha = 0.7f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isLandscape) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 2.dp)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(PlayerPalette.borderStrong)
                    )
                }

                // Drawer Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(PlayerPalette.accent.copy(alpha = 0.16f))
                                .border(1.dp, PlayerPalette.accent.copy(alpha = 0.42f), RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                contentDescription = null,
                                tint = PlayerPalette.accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Channel Guide",
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = OutfitFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = PlayerPalette.surfaceSubtle,
                                    border = BorderStroke(1.dp, PlayerPalette.border)
                                ) {
                                    Text(
                                        text = "${displayedChannels.size}",
                                        color = PlayerPalette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (sessionState.playlistName.isNotBlank()) {
                                Text(
                                    text = sessionState.playlistName,
                                    color = PlayerPalette.textSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                            .testTag("iptv_browser_close_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Channel Browser",
                            tint = PlayerPalette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Search Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PlayerPalette.surfaceElevated)
                        .border(
                            1.dp,
                            if (searchQuery.isNotEmpty()) PlayerPalette.accent.copy(alpha = 0.55f) else PlayerPalette.border,
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search channels",
                        tint = if (searchQuery.isNotEmpty()) PlayerPalette.accent else PlayerPalette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search channel name, group, or #",
                                color = PlayerPalette.textMuted,
                                fontSize = 14.sp,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = PlayerPalette.textPrimary,
                                fontSize = 14.sp,
                                fontFamily = PlusJakartaFontFamily
                            ),
                            cursorBrush = SolidColor(PlayerPalette.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_browser_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(PlayerPalette.surfaceSubtle)
                                .clickable { searchQuery = "" }
                                .testTag("iptv_browser_search_clear"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = PlayerPalette.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                // Segmented Pill Switcher: All Channels | Favorites | Recent
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PlayerPalette.surfaceSubtle,
                    border = BorderStroke(1.dp, PlayerPalette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ChannelBrowserTab.entries.forEach { tab ->
                            val isSelected = selectedTab == tab
                            val shortTabLabel = when (tab) {
                                ChannelBrowserTab.ALL -> "All"
                                ChannelBrowserTab.FAVORITES -> if (favorites.isNotEmpty()) "Favorites (${favorites.size})" else "Favorites"
                                ChannelBrowserTab.RECENT -> if (recentChannels.isNotEmpty()) "Recent (${recentChannels.size})" else "Recent"
                            }
                            Surface(
                                onClick = {
                                    selectedTab = tab
                                    selectedCategory = null
                                    onLogInteraction("Switched channel browser tab", "tab=${tab.name}")
                                },
                                shape = RoundedCornerShape(11.dp),
                                color = if (isSelected) PlayerPalette.accent.copy(alpha = 0.22f) else Color.Transparent,
                                border = if (isSelected) BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.55f)) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp)
                                    .testTag("iptv_browser_tab_${tab.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = shortTabLabel,
                                        color = if (isSelected) PlayerPalette.accent else PlayerPalette.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Category / Group Filter Chips
                if (categories.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("iptv_browser_categories_row"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CategoryFilterChip(
                            label = "All Groups",
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            testTag = "iptv_browser_cat_all"
                        )
                        categories.forEach { (catName, count) ->
                            CategoryFilterChip(
                                label = "$catName ($count)",
                                selected = selectedCategory.equals(catName, ignoreCase = true),
                                onClick = {
                                    selectedCategory = if (selectedCategory.equals(catName, ignoreCase = true)) null else catName
                                    onLogInteraction("Filtered channel browser category", "category=${selectedCategory ?: "ALL"}")
                                },
                                testTag = "iptv_browser_cat_${catName.lowercase().replace(" ", "_")}"
                            )
                        }
                    }
                }

                // Channel List
                if (displayedChannels.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("iptv_browser_empty_state"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 24.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(PlayerPalette.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                    contentDescription = null,
                                    tint = PlayerPalette.accent.copy(alpha = 0.7f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = when {
                                    searchQuery.isNotBlank() -> "No channels match \"$searchQuery\""
                                    selectedTab == ChannelBrowserTab.FAVORITES -> "No Favorite Channels Yet"
                                    selectedTab == ChannelBrowserTab.RECENT -> "No Recently Watched Channels"
                                    else -> "No Channels Available"
                                },
                                color = PlayerPalette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily
                            )
                            Text(
                                text = when {
                                    searchQuery.isNotBlank() -> "Try another channel name, group, or clear the search filter."
                                    selectedTab == ChannelBrowserTab.FAVORITES -> "Tap the star icon on any channel to pin it here."
                                    selectedTab == ChannelBrowserTab.RECENT -> "Channels you watch appear here for quick switching."
                                    else -> "Import or refresh an IPTV playlist to browse channels."
                                },
                                color = PlayerPalette.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("iptv_browser_channel_list"),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        itemsIndexed(
                            items = displayedChannels,
                            key = { index, ch -> "${ch.playlistId}:${ch.id}:${ch.streamUrl}:$index" }
                        ) { index, channel ->
                            val isPlayingNow = sessionState.currentChannel?.streamUrl == channel.streamUrl
                            val isFavorite = channel.streamUrl in favoriteUrls
                            val channelNumber = IptvZapperLogic.resolveChannelNumber(channel, index)
                            val epgLookup = remember(channel, epgByTvgId, nowMs) {
                                IptvZapperLogic.resolveEpgForChannel(channel, epgByTvgId, nowMs)
                            }
                            val nowProg = epgLookup.nowNext.current

                            ChannelBrowserRow(
                                channel = channel,
                                channelNumber = channelNumber,
                                nowProgram = nowProg,
                                nowMs = nowMs,
                                isCurrent = isPlayingNow,
                                isFavorite = isFavorite,
                                onSelect = {
                                    onLogInteraction(
                                        "Selected channel from browser",
                                        "channel=#$channelNumber ${channel.name}, tab=${selectedTab.name}"
                                    )
                                    onSelectChannel(channel, displayedChannels)
                                    onDismiss()
                                },
                                onToggleFavorite = {
                                    onLogInteraction(
                                        if (isFavorite) "Removed channel favorite from browser" else "Added channel favorite from browser",
                                        "channel=#$channelNumber ${channel.name}"
                                    )
                                    onToggleFavorite(channel)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            if (isLandscape) {
                AnimatedVisibility(
                    visible = visible,
                    enter = slideInHorizontally(
                        spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
                    ) { it },
                    exit = slideOutHorizontally(tween(190)) { it },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .safeDrawingPadding()
                        .padding(top = 8.dp, bottom = 8.dp, end = 8.dp)
                        .width(384.dp)
                        .fillMaxHeight()
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = PlayerPalette.surface.copy(alpha = 0.97f),
                        border = BorderStroke(1.dp, PlayerPalette.borderStrong),
                        shadowElevation = 20.dp,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                            .testTag("iptv_channel_browser_drawer")
                    ) {
                        drawerContent()
                    }
                }
            } else {
                AnimatedVisibility(
                    visible = visible,
                    enter = slideInVertically(
                        spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
                    ) { it },
                    exit = slideOutVertically(tween(190)) { it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .safeDrawingPadding()
                        .fillMaxWidth()
                        .fillMaxHeight(0.78f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = PlayerPalette.surface.copy(alpha = 0.98f),
                        border = BorderStroke(1.dp, PlayerPalette.borderStrong),
                        shadowElevation = 20.dp,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                            .testTag("iptv_channel_browser_drawer")
                    ) {
                        drawerContent()
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) PlayerPalette.accent.copy(alpha = 0.22f) else PlayerPalette.surfaceElevated.copy(alpha = 0.72f),
        border = BorderStroke(
            1.dp,
            if (selected) PlayerPalette.accent.copy(alpha = 0.65f) else PlayerPalette.border
        ),
        modifier = Modifier
            .heightIn(min = 34.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                color = if (selected) PlayerPalette.accent else PlayerPalette.textSecondary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ChannelBrowserRow(
    channel: IptvChannelEntity,
    channelNumber: Int,
    nowProgram: IptvEpgProgramEntity?,
    nowMs: Long,
    isCurrent: Boolean,
    isFavorite: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(15.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = if (isCurrent) 1.3.dp else 1.dp,
            color = if (isCurrent) PlayerPalette.accent.copy(alpha = 0.7f) else PlayerPalette.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_browser_channel_row_$channelNumber")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .background(
                    if (isCurrent) {
                        Brush.horizontalGradient(
                            colors = listOf(
                                PlayerPalette.accent.copy(alpha = 0.18f),
                                PlayerPalette.surfaceElevated.copy(alpha = 0.92f)
                            )
                        )
                    } else {
                        Brush.horizontalGradient(
                            colors = listOf(
                                PlayerPalette.surfaceElevated.copy(alpha = 0.80f),
                                PlayerPalette.surfaceSubtle.copy(alpha = 0.85f)
                            )
                        )
                    }
                )
        ) {
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .fillMaxHeight()
                        .background(PlayerPalette.accent)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (isCurrent) 9.dp else 11.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IptvChannelBadgeArtwork(
                    name = channel.name,
                    logoUrl = channel.logoUrl,
                    size = 44.dp,
                    highlighted = isCurrent
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = if (isCurrent) PlayerPalette.accent.copy(alpha = 0.22f) else PlayerPalette.surfaceSubtle
                        ) {
                            Text(
                                text = channelNumber.toString().padStart(2, '0'),
                                color = if (isCurrent) PlayerPalette.accent else PlayerPalette.textMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                        Text(
                            text = channel.name,
                            color = if (isCurrent) PlayerPalette.accent else PlayerPalette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isCurrent) {
                            LiveIndicatorBadge()
                        }
                    }

                    if (nowProgram != null) {
                        Text(
                            text = nowProgram.title,
                            color = PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        EpgLinearProgressBar(
                            progress = IptvZapperLogic.computeProgramProgress(nowProgram, nowMs),
                            height = 3.dp
                        )
                    } else {
                        Text(
                            text = channel.groupTitle.ifBlank { "Live Channel" },
                            color = PlayerPalette.textMuted,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Favorite star toggle (48dp touch target)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleFavorite)
                        .testTag("iptv_browser_fav_toggle_$channelNumber"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else ImageVector.vectorResource(R.drawable.ic_m_star_border_outlined),
                        contentDescription = if (isFavorite) "Remove ${channel.name} from favorites" else "Add ${channel.name} to favorites",
                        tint = if (isFavorite) PlayerPalette.warning else PlayerPalette.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
