package com.example.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.IptvChannelEntity
import com.example.data.model.IptvEpgProgramEntity
import com.example.data.model.IptvFavoriteEntity
import com.example.data.model.IptvRecentChannelEntity
import com.example.iptv.ChannelBrowserTab
import com.example.iptv.IptvPlayerSessionState
import com.example.iptv.IptvZapperLogic
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PlusJakartaFontFamily
import kotlinx.coroutines.delay

/**
 * In-player IPTV Channel Browser Drawer.
 * Opens directly over the video without leaving the player, reusing the app's existing
 * IPTV channels, favorites, recently watched channels, categories, and cached XMLTV EPG data.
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Drawer Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = PlayerPalette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Channel Browser",
                            color = PlayerPalette.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildString {
                            if (sessionState.playlistName.isNotBlank()) {
                                append(sessionState.playlistName)
                                append(" • ")
                            }
                            append("${displayedChannels.size} channels")
                        }
                        Text(
                            text = subtitle,
                            color = PlayerPalette.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = PlusJakartaFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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

            // Search Input
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPalette.surfaceElevated)
                    .border(1.dp, PlayerPalette.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search channels",
                    tint = PlayerPalette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search channels, group, or number...",
                            color = PlayerPalette.textMuted,
                            fontSize = 13.sp,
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
                            fontSize = 13.sp,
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
                            .clickable { searchQuery = "" }
                            .testTag("iptv_browser_search_clear"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear search",
                            tint = PlayerPalette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Tabs: All Channels | Favorites | Recent
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ChannelBrowserTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    val countSuffix = when (tab) {
                        ChannelBrowserTab.ALL -> ""
                        ChannelBrowserTab.FAVORITES -> if (favorites.isNotEmpty()) " (${favorites.size})" else ""
                        ChannelBrowserTab.RECENT -> if (recentChannels.isNotEmpty()) " (${recentChannels.size})" else ""
                    }
                    Surface(
                        onClick = {
                            selectedTab = tab
                            selectedCategory = null
                            onLogInteraction("Switched channel browser tab", "tab=${tab.name}")
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) PlayerPalette.accent.copy(alpha = 0.22f) else PlayerPalette.surfaceSubtle,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) PlayerPalette.accent.copy(alpha = 0.65f) else PlayerPalette.border
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .testTag("iptv_browser_tab_${tab.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "${tab.label}$countSuffix",
                                color = if (isSelected) PlayerPalette.accent else PlayerPalette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LiveTv,
                            contentDescription = null,
                            tint = PlayerPalette.textMuted,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = when {
                                searchQuery.isNotBlank() -> "No channels match \"$searchQuery\""
                                selectedTab == ChannelBrowserTab.FAVORITES -> "No Favorite Channels Yet"
                                selectedTab == ChannelBrowserTab.RECENT -> "No Recently Watched Channels"
                                else -> "No Channels Available"
                            },
                            color = PlayerPalette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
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
                    verticalArrangement = Arrangement.spacedBy(6.dp),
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

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            if (isLandscape) {
                AnimatedVisibility(
                    visible = visible,
                    enter = slideInHorizontally(tween(240)) { it },
                    exit = slideOutHorizontally(tween(200)) { it },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .safeDrawingPadding()
                        .padding(top = 8.dp, bottom = 8.dp, end = 8.dp)
                        .width(370.dp)
                        .fillMaxHeight()
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = PlayerPalette.surface.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, PlayerPalette.borderStrong),
                        shadowElevation = 18.dp,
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
                    enter = slideInVertically(tween(240)) { it },
                    exit = slideOutVertically(tween(200)) { it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .safeDrawingPadding()
                        .fillMaxWidth()
                        .fillMaxHeight(0.76f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                        color = PlayerPalette.surface.copy(alpha = 0.97f),
                        border = BorderStroke(1.dp, PlayerPalette.borderStrong),
                        shadowElevation = 18.dp,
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
        color = if (selected) PlayerPalette.accent.copy(alpha = 0.22f) else PlayerPalette.surfaceSubtle,
        border = BorderStroke(
            1.dp,
            if (selected) PlayerPalette.accent.copy(alpha = 0.6f) else PlayerPalette.border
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
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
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
        shape = RoundedCornerShape(14.dp),
        color = if (isCurrent) {
            PlayerPalette.accent.copy(alpha = 0.16f)
        } else {
            PlayerPalette.surfaceElevated.copy(alpha = 0.85f)
        },
        border = BorderStroke(
            width = if (isCurrent) 1.3.dp else 1.dp,
            color = if (isCurrent) PlayerPalette.accent.copy(alpha = 0.65f) else PlayerPalette.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_browser_channel_row_$channelNumber")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IptvChannelBadgeArtwork(
                name = channel.name,
                logoUrl = channel.logoUrl,
                size = 42.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$channelNumber",
                        color = if (isCurrent) PlayerPalette.accent else PlayerPalette.textMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1
                    )
                    Text(
                        text = channel.name,
                        color = if (isCurrent) PlayerPalette.accent else PlayerPalette.textPrimary,
                        fontSize = 13.sp,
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
                        fontSize = 11.sp,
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
                        fontSize = 11.sp,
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
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (isFavorite) "Remove ${channel.name} from favorites" else "Add ${channel.name} to favorites",
                    tint = if (isFavorite) PlayerPalette.warning else PlayerPalette.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
