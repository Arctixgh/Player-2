package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.IptvChannelEntity
import com.example.data.model.IptvChannelSort
import com.example.data.model.IptvEpgProgramEntity
import com.example.data.model.IptvPlaylistEntity
import com.example.data.model.IptvViewMode
import com.example.iptv.IptvController
import com.example.iptv.IptvXmltvParser
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismChip
import com.example.ui.components.PrismEmptyState
import com.example.ui.components.PrismIconButton
import com.example.ui.components.PrismSearchField
import com.example.ui.components.PrismSegmentedControl
import com.example.ui.theme.PrismTheme
import java.util.Locale

private enum class IptvPrimaryView(val label: String) {
    CHANNELS("Channels"),
    GUIDE("TV Guide"),
    PLAYLISTS("Playlists")
}

private const val MAX_INLINE_CATEGORY_CHIPS = 12

@Composable
fun IptvScreen(
    controller: IptvController,
    topNavClearance: Dp,
    bottomNavClearance: Dp
) {
    val colors = PrismTheme.colors
    val playlists by controller.playlists.collectAsState()
    val allChannels by controller.allChannels.collectAsState()
    val favorites by controller.favorites.collectAsState()
    val recentChannels by controller.recentChannels.collectAsState()
    val epgPrograms by controller.epgPrograms.collectAsState()
    val selectedPlaylistId by controller.selectedPlaylistId.collectAsState()
    val isBusy by controller.isBusy.collectAsState()
    val busyLabel by controller.busyLabel.collectAsState()
    val statusMessage by controller.statusMessage.collectAsState()
    val errorMessage by controller.errorMessage.collectAsState()

    var activeView by rememberSaveable { mutableStateOf(IptvPrimaryView.CHANNELS) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var sortMode by rememberSaveable { mutableStateOf(IptvChannelSort.DEFAULT) }
    var viewMode by rememberSaveable { mutableStateOf(IptvViewMode.COMPACT) }

    var showAddDialog by remember { mutableStateOf(false) }
    var showPlaylistSwitcher by remember { mutableStateOf(false) }
    var showCategorySheet by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var detailPlaylist by remember { mutableStateOf<IptvPlaylistEntity?>(null) }
    var renamePlaylist by remember { mutableStateOf<IptvPlaylistEntity?>(null) }
    var deletePlaylistTarget by remember { mutableStateOf<IptvPlaylistEntity?>(null) }
    var epgConfigPlaylist by remember { mutableStateOf<IptvPlaylistEntity?>(null) }
    var detailChannel by remember { mutableStateOf<IptvChannelEntity?>(null) }

    val favoriteUrls = remember(favorites) { favorites.map { it.streamUrl }.toSet() }
    val activePlaylist = remember(playlists, selectedPlaylistId) {
        playlists.firstOrNull { it.id == selectedPlaylistId }
    }

    // Channels scoped to selected playlist (or all playlists)
    val scopedChannels = remember(allChannels, selectedPlaylistId) {
        if (selectedPlaylistId == null) {
            allChannels
        } else {
            allChannels.filter { it.playlistId == selectedPlaylistId }
        }
    }

    // Categories computed reactively with channel counts
    val categories = remember(scopedChannels) {
        scopedChannels.groupingBy { it.groupTitle }.eachCount()
            .entries
            .sortedBy { it.key.lowercase(Locale.US) }
    }

    // Channels filtered by favorites, category, search query, and sort order
    val filteredChannels = remember(
        scopedChannels,
        favorites,
        favoriteUrls,
        favoritesOnly,
        selectedCategory,
        searchQuery,
        sortMode,
        selectedPlaylistId
    ) {
        val baseList = if (favoritesOnly) {
            val matchedFromScope = scopedChannels.filter { it.streamUrl in favoriteUrls }
            // Also include persisted favorites even if their source playlist was removed
            val presentUrls = matchedFromScope.map { it.streamUrl }.toSet()
            val orphanFavorites = if (selectedPlaylistId == null) {
                favorites
                    .filter { it.streamUrl !in presentUrls }
                    .map { fav ->
                        IptvChannelEntity(
                            id = -fav.id,
                            playlistId = fav.playlistId,
                            channelKey = fav.channelKey,
                            name = fav.name,
                            streamUrl = fav.streamUrl,
                            logoUrl = fav.logoUrl,
                            groupTitle = fav.groupTitle,
                            tvgId = fav.tvgId,
                            country = fav.country,
                            language = fav.language
                        )
                    }
            } else {
                emptyList()
            }
            matchedFromScope + orphanFavorites
        } else {
            scopedChannels
        }

        val q = searchQuery.trim().lowercase(Locale.US)
        val filtered = baseList.filter { ch ->
            val catOk = selectedCategory == null || ch.groupTitle == selectedCategory
            val qOk = q.isEmpty() ||
                ch.name.lowercase(Locale.US).contains(q) ||
                ch.groupTitle.lowercase(Locale.US).contains(q) ||
                (ch.country?.lowercase(Locale.US)?.contains(q) == true) ||
                (ch.language?.lowercase(Locale.US)?.contains(q) == true) ||
                (ch.tvgId?.lowercase(Locale.US)?.contains(q) == true)
            catOk && qOk
        }

        when (sortMode) {
            IptvChannelSort.DEFAULT -> filtered
            IptvChannelSort.NAME_ASC -> filtered.sortedBy { it.name.lowercase(Locale.US) }
            IptvChannelSort.NAME_DESC -> filtered.sortedByDescending { it.name.lowercase(Locale.US) }
            IptvChannelSort.CATEGORY -> filtered.sortedWith(
                compareBy<IptvChannelEntity> { it.groupTitle.lowercase(Locale.US) }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
        }
    }

    // Group channels by category when sorted by category for crisp section headings
    val groupedChannels = remember(filteredChannels, sortMode) {
        if (sortMode == IptvChannelSort.CATEGORY) {
            filteredChannels.groupBy { it.groupTitle }.entries.toList()
        } else {
            emptyList()
        }
    }

    val epgByTvgId = remember(epgPrograms) {
        epgPrograms.groupBy { it.channelTvgId.trim().lowercase(Locale.US) }
    }
    val nowMs = remember(epgPrograms, activeView) { System.currentTimeMillis() }

    val refreshTargetPlaylist = activePlaylist ?: playlists.firstOrNull()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("iptv_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        val gridColumns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 560.dp -> 3
            else -> 2
        }
        val horizontalInset = if (maxWidth >= 600.dp) 20.dp else 16.dp

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = horizontalInset,
                end = horizontalInset,
                top = topNavClearance + 8.dp,
                bottom = bottomNavClearance + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Compact Header (Title, Playlist Selector, Refresh Indicator, Manage & Add actions)
            item(key = "iptv_compact_header") {
                IptvCompactHeader(
                    playlists = playlists,
                    activePlaylist = activePlaylist,
                    totalChannelCount = scopedChannels.size,
                    favoriteCount = favorites.size,
                    isBusy = isBusy,
                    onOpenPlaylistSwitcher = { showPlaylistSwitcher = true },
                    onRefresh = {
                        refreshTargetPlaylist?.let { controller.refreshPlaylist(it.id) }
                    },
                    onManagePlaylists = { activeView = IptvPrimaryView.PLAYLISTS },
                    onAddPlaylist = {
                        controller.clearFeedback()
                        showAddDialog = true
                    }
                )
            }

            // 2. Inline Progress / Status / Error Feedback
            item(key = "iptv_feedback_strip") {
                AnimatedVisibility(
                    visible = isBusy || !statusMessage.isNullOrBlank() || !errorMessage.isNullOrBlank(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    IptvFeedbackStrip(
                        isBusy = isBusy,
                        busyLabel = busyLabel,
                        statusMessage = statusMessage,
                        errorMessage = errorMessage,
                        onDismiss = { controller.clearFeedback() }
                    )
                }
            }

            // 3. Clean 3-Segment View Switcher (Channels / TV Guide / Playlists — zero horizontal scroll)
            if (playlists.isNotEmpty() || favorites.isNotEmpty()) {
                item(key = "iptv_view_switcher") {
                    PrismSegmentedControl(
                        items = IptvPrimaryView.entries,
                        selectedItem = activeView,
                        labelProvider = { tab ->
                            when (tab) {
                                IptvPrimaryView.CHANNELS -> "Channels"
                                IptvPrimaryView.GUIDE -> "TV Guide"
                                IptvPrimaryView.PLAYLISTS -> "Playlists (${playlists.size})"
                            }
                        },
                        onSelect = { activeView = it },
                        testTagPrefix = "iptv_tab"
                    )
                }
            }

            when (activeView) {
                IptvPrimaryView.CHANNELS -> {
                    if (playlists.isEmpty() && favorites.isEmpty()) {
                        item(key = "iptv_empty_landing") {
                            PrismEmptyState(
                                icon = Icons.Default.LiveTv,
                                title = "Set Up Live IPTV",
                                description = "Add a remote M3U/M3U8 subscription URL or import a local playlist file to browse live TV channels and optional program guides.",
                                actionLabel = "Add IPTV Playlist",
                                onActionClick = {
                                    controller.clearFeedback()
                                    showAddDialog = true
                                }
                            )
                        }
                    } else {
                        // Recently Watched compact strip (shown when browsing unfiltered home view)
                        if (
                            recentChannels.isNotEmpty() &&
                            searchQuery.isBlank() &&
                            selectedCategory == null &&
                            !favoritesOnly
                        ) {
                            item(key = "iptv_recent_strip") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Recently Watched",
                                            color = colors.textPrimary,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Clear",
                                            color = colors.textMuted,
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { controller.clearRecentChannels() }
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("iptv_recent_row")
                                    ) {
                                        items(recentChannels.take(10), key = { "rec_${it.id}" }) { rec ->
                                            IptvRecentChannelTile(
                                                recent = rec,
                                                onPlay = {
                                                    controller.playSavedChannel(
                                                        streamUrl = rec.streamUrl,
                                                        name = rec.name,
                                                        playlistId = rec.playlistId,
                                                        channelKey = rec.channelKey,
                                                        logoUrl = rec.logoUrl,
                                                        groupTitle = rec.groupTitle,
                                                        tvgId = rec.tvgId,
                                                        country = rec.country,
                                                        language = rec.language,
                                                        drmLicenseType = rec.drmLicenseType,
                                                        drmLicenseKey = rec.drmLicenseKey
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Search Bar + Favorites Shortcut/Filter + Categories + Sort + List/Grid Toolbar
                        item(key = "iptv_browser_toolbar") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PrismSearchField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = "Search channels, category, country...",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("iptv_channel_search")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Favorites shortcut & filter toggle
                                    Surface(
                                        onClick = { favoritesOnly = !favoritesOnly },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (favoritesOnly) colors.accentSoft else colors.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (favoritesOnly) colors.accent else colors.borderSubtle
                                        ),
                                        modifier = Modifier.testTag("iptv_favorites_filter")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (favoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = null,
                                                tint = if (favoritesOnly) colors.danger else colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = if (favorites.isNotEmpty()) "Favorites (${favorites.size})" else "Favorites",
                                                color = if (favoritesOnly) colors.accent else colors.textPrimary,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (favoritesOnly) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    // Category drawer trigger
                                    if (categories.isNotEmpty()) {
                                        Surface(
                                            onClick = { showCategorySheet = true },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selectedCategory != null) colors.accentSoft else colors.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (selectedCategory != null) colors.accent else colors.borderSubtle
                                            ),
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .testTag("iptv_categories_drawer_btn")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Category,
                                                    contentDescription = null,
                                                    tint = if (selectedCategory != null) colors.accent else colors.textSecondary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = selectedCategory ?: "Categories",
                                                    color = if (selectedCategory != null) colors.accent else colors.textPrimary,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (selectedCategory != null) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.KeyboardArrowDown,
                                                    contentDescription = null,
                                                    tint = if (selectedCategory != null) colors.accent else colors.textMuted,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.weight(1f))

                                    // Sort menu
                                    Box {
                                        IconButton(
                                            onClick = { showSortMenu = true },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("iptv_sort_toggle")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                                contentDescription = "Sort channels (${sortMode.label})",
                                                tint = if (sortMode != IptvChannelSort.DEFAULT) colors.accent else colors.textSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showSortMenu,
                                            onDismissRequest = { showSortMenu = false },
                                            containerColor = colors.surfaceElevated
                                        ) {
                                            IptvChannelSort.entries.forEach { option ->
                                                val active = option == sortMode
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = option.label,
                                                            color = if (active) colors.accent else colors.textPrimary,
                                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                                        )
                                                    },
                                                    trailingIcon = if (active) {
                                                        {
                                                            Icon(
                                                                Icons.Default.Check,
                                                                contentDescription = null,
                                                                tint = colors.accent,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                        }
                                                    } else null,
                                                    onClick = {
                                                        sortMode = option
                                                        showSortMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    // List / Grid view toggle
                                    IconButton(
                                        onClick = {
                                            viewMode = if (viewMode == IptvViewMode.COMPACT) {
                                                IptvViewMode.GRID
                                            } else {
                                                IptvViewMode.COMPACT
                                            }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("iptv_view_mode_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (viewMode == IptvViewMode.COMPACT) {
                                                Icons.Default.GridView
                                            } else {
                                                Icons.AutoMirrored.Filled.ViewList
                                            },
                                            contentDescription = if (viewMode == IptvViewMode.COMPACT) {
                                                "Switch to grid view"
                                            } else {
                                                "Switch to list view"
                                            },
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                // Compact horizontal category chips (capped to avoid excessive scrolling)
                                if (categories.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .testTag("iptv_category_chips"),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PrismChip(
                                            label = "All Channels (${scopedChannels.size})",
                                            selected = selectedCategory == null,
                                            onClick = { selectedCategory = null }
                                        )
                                        val inlineCategories = categories.take(MAX_INLINE_CATEGORY_CHIPS)
                                        inlineCategories.forEach { (group, count) ->
                                            PrismChip(
                                                label = "$group ($count)",
                                                selected = selectedCategory == group,
                                                onClick = {
                                                    selectedCategory = if (selectedCategory == group) null else group
                                                }
                                            )
                                        }
                                        if (categories.size > MAX_INLINE_CATEGORY_CHIPS) {
                                            PrismChip(
                                                label = "+${categories.size - MAX_INLINE_CATEGORY_CHIPS} more",
                                                selected = selectedCategory != null &&
                                                    inlineCategories.none { it.key == selectedCategory },
                                                onClick = { showCategorySheet = true }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Channel Results or Empty State
                        if (filteredChannels.isEmpty()) {
                            item(key = "iptv_channels_empty_match") {
                                val emptyTitle = when {
                                    favoritesOnly && favorites.isEmpty() -> "No Favorite Channels Yet"
                                    favoritesOnly -> "No Matching Favorites"
                                    else -> "No Matching Channels"
                                }
                                val emptyDesc = when {
                                    favoritesOnly && favorites.isEmpty() ->
                                        "Tap the heart icon on any channel to save it here. Favorites stay preserved when playlists refresh."
                                    else ->
                                        "Try a different search keyword or reset your active filters."
                                }
                                PrismEmptyState(
                                    icon = if (favoritesOnly) Icons.Default.FavoriteBorder else Icons.Default.LiveTv,
                                    title = emptyTitle,
                                    description = emptyDesc,
                                    actionLabel = if (searchQuery.isNotBlank() || selectedCategory != null || favoritesOnly) {
                                        "Show All Channels"
                                    } else null,
                                    onActionClick = {
                                        searchQuery = ""
                                        selectedCategory = null
                                        favoritesOnly = false
                                    }
                                )
                            }
                        } else if (sortMode == IptvChannelSort.CATEGORY && selectedCategory == null) {
                            // Grouped by category with clear category headings
                            groupedChannels.forEach { (groupTitle, groupItems) ->
                                item(key = "cat_header_$groupTitle") {
                                    IptvCategoryHeading(
                                        title = groupTitle,
                                        count = groupItems.size
                                    )
                                }
                                renderChannelCollection(
                                    channels = groupItems,
                                    viewMode = viewMode,
                                    gridColumns = gridColumns,
                                    favoriteUrls = favoriteUrls,
                                    epgByTvgId = epgByTvgId,
                                    nowMs = nowMs,
                                    keyPrefix = "grp_${groupTitle.hashCode()}",
                                    onPlay = { ch -> controller.playChannel(ch, filteredChannels) },
                                    onToggleFavorite = { ch -> controller.toggleFavorite(ch) },
                                    onShowDetails = { ch -> detailChannel = ch }
                                )
                            }
                        } else {
                            // Active section heading + channel list/grid
                            item(key = "active_channels_heading") {
                                val headingTitle = when {
                                    favoritesOnly && selectedCategory != null -> "Favorites · $selectedCategory"
                                    favoritesOnly -> "Favorite Channels"
                                    selectedCategory != null -> selectedCategory!!
                                    else -> "All Channels"
                                }
                                IptvCategoryHeading(
                                    title = headingTitle,
                                    count = filteredChannels.size
                                )
                            }
                            renderChannelCollection(
                                channels = filteredChannels,
                                viewMode = viewMode,
                                gridColumns = gridColumns,
                                favoriteUrls = favoriteUrls,
                                epgByTvgId = epgByTvgId,
                                nowMs = nowMs,
                                keyPrefix = "ch",
                                onPlay = { ch -> controller.playChannel(ch, filteredChannels) },
                                onToggleFavorite = { ch -> controller.toggleFavorite(ch) },
                                onShowDetails = { ch -> detailChannel = ch }
                            )
                        }
                    }
                }

                IptvPrimaryView.GUIDE -> {
                    val targetPlaylist = activePlaylist ?: playlists.firstOrNull()
                    if (targetPlaylist == null) {
                        item(key = "guide_no_playlist") {
                            PrismEmptyState(
                                icon = Icons.Default.Schedule,
                                title = "Optional TV Guide (EPG)",
                                description = "Import an IPTV playlist first, then optionally link an XMLTV guide URL to see Now & Next program schedules.",
                                actionLabel = "Add IPTV Playlist",
                                onActionClick = {
                                    controller.clearFeedback()
                                    showAddDialog = true
                                }
                            )
                        }
                    } else {
                        item(key = "guide_config_bar") {
                            PrismCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "XMLTV Guide · ${targetPlaylist.name}",
                                            color = colors.textPrimary,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = when {
                                                !targetPlaylist.epgLastError.isNullOrBlank() -> targetPlaylist.epgLastError
                                                targetPlaylist.epgLastRefreshedAt > 0L ->
                                                    "Updated ${formatIptvTimestamp(targetPlaylist.epgLastRefreshedAt)}"
                                                !targetPlaylist.epgUrl.isNullOrBlank() -> "EPG URL linked · tap Sync Guide"
                                                else -> "Link an optional XMLTV URL to display live schedules"
                                            },
                                            color = if (!targetPlaylist.epgLastError.isNullOrBlank()) colors.danger else colors.textSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        PrismButton(
                                            text = if (targetPlaylist.epgUrl.isNullOrBlank()) "Add EPG URL" else "Edit EPG URL",
                                            icon = Icons.Default.Schedule,
                                            onClick = { epgConfigPlaylist = targetPlaylist },
                                            style = PrismButtonStyle.TONAL,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("iptv_epg_configure_button")
                                        )
                                        if (!targetPlaylist.epgUrl.isNullOrBlank()) {
                                            PrismButton(
                                                text = "Sync Guide",
                                                icon = Icons.Default.Refresh,
                                                onClick = { controller.refreshEpg(targetPlaylist.id) },
                                                enabled = !isBusy,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("iptv_epg_sync_button")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val guideChannels = scopedChannels.mapNotNull { ch ->
                            val key = ch.tvgId?.trim()?.lowercase(Locale.US) ?: return@mapNotNull null
                            val progs = epgByTvgId[key] ?: return@mapNotNull null
                            val nowNext = IptvXmltvParser.resolveNowAndNext(progs, nowMs)
                            if (nowNext.current != null || nowNext.next != null) {
                                ch to nowNext
                            } else null
                        }

                        if (guideChannels.isEmpty()) {
                            item(key = "guide_empty_matches") {
                                PrismEmptyState(
                                    icon = Icons.Default.Schedule,
                                    title = if (targetPlaylist.epgUrl.isNullOrBlank()) "No TV Guide Linked" else "No Matching Programs",
                                    description = if (targetPlaylist.epgUrl.isNullOrBlank()) {
                                        "EPG is optional. Add an XMLTV URL matching your channels' tvg-id attributes to view live schedules."
                                    } else {
                                        "Tap Sync Guide or verify that your playlist channels include matching tvg-id values."
                                    }
                                )
                            }
                        } else {
                            item(key = "guide_section_heading") {
                                IptvCategoryHeading(
                                    title = "On Now & Up Next",
                                    count = guideChannels.size
                                )
                            }
                            itemsIndexed(
                                items = guideChannels,
                                key = { _, (ch, _) -> "guide_${ch.id}" }
                            ) { index, (channel, nowNext) ->
                                IptvGuideChannelRow(
                                    channel = channel,
                                    nowNext = nowNext,
                                    nowMs = nowMs,
                                    showDivider = index < guideChannels.lastIndex,
                                    onPlay = { controller.playChannel(channel, scopedChannels) },
                                    onShowDetails = { detailChannel = channel }
                                )
                            }
                        }
                    }
                }

                IptvPrimaryView.PLAYLISTS -> {
                    if (playlists.isEmpty()) {
                        item(key = "playlists_empty") {
                            PrismEmptyState(
                                icon = Icons.Default.LiveTv,
                                title = "No Saved IPTV Playlists",
                                description = "Add a remote M3U/M3U8 URL or import a local playlist file to start watching live channels.",
                                actionLabel = "Add IPTV Playlist",
                                onActionClick = {
                                    controller.clearFeedback()
                                    showAddDialog = true
                                }
                            )
                        }
                    } else {
                        item(key = "playlists_summary_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Saved Playlists (${playlists.size})",
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${allChannels.size} total channels",
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        items(playlists, key = { "pl_${it.id}" }) { playlist ->
                            IptvPlaylistCompactCard(
                                playlist = playlist,
                                isActive = selectedPlaylistId == playlist.id,
                                isBusy = isBusy,
                                onSelectAndBrowse = {
                                    controller.selectPlaylist(playlist.id)
                                    selectedCategory = null
                                    favoritesOnly = false
                                    activeView = IptvPrimaryView.CHANNELS
                                },
                                onRefresh = { controller.refreshPlaylist(playlist.id) },
                                onRename = { renamePlaylist = playlist },
                                onConfigureEpg = { epgConfigPlaylist = playlist },
                                onOpenDetails = { detailPlaylist = playlist },
                                onDeleteRequest = { deletePlaylistTarget = playlist }
                            )
                        }
                    }
                }
            }
        }
    }

    // Dialogs & Sheets
    if (showAddDialog) {
        AddIptvPlaylistDialog(
            isBusy = isBusy,
            busyLabel = busyLabel,
            errorMessage = errorMessage,
            onAddRemote = { name, url, ua, ref, auth, custom, epg ->
                controller.addRemotePlaylist(
                    name = name,
                    url = url,
                    userAgent = ua,
                    referer = ref,
                    authHeader = auth,
                    customHeadersRaw = custom,
                    epgUrl = epg,
                    onComplete = { ok ->
                        if (ok) {
                            showAddDialog = false
                            selectedCategory = null
                            favoritesOnly = false
                            activeView = IptvPrimaryView.CHANNELS
                        }
                    }
                )
            },
            onImportLocal = { name, uri, ua, ref, auth, custom, epg ->
                controller.importLocalPlaylist(
                    name = name,
                    contentUri = uri,
                    userAgent = ua,
                    referer = ref,
                    authHeader = auth,
                    customHeadersRaw = custom,
                    epgUrl = epg,
                    onComplete = { ok ->
                        if (ok) {
                            showAddDialog = false
                            selectedCategory = null
                            favoritesOnly = false
                            activeView = IptvPrimaryView.CHANNELS
                        }
                    }
                )
            },
            onDismiss = { showAddDialog = false }
        )
    }

    if (showPlaylistSwitcher) {
        IptvPlaylistSwitcherSheet(
            playlists = playlists,
            selectedPlaylistId = selectedPlaylistId,
            totalChannelCount = allChannels.size,
            isBusy = isBusy,
            onSelectPlaylist = { id ->
                controller.selectPlaylist(id)
                selectedCategory = null
            },
            onRefreshPlaylist = { id -> controller.refreshPlaylist(id) },
            onOpenPlaylistDetails = { pl -> detailPlaylist = pl },
            onAddPlaylist = {
                controller.clearFeedback()
                showAddDialog = true
            },
            onManageAllPlaylists = { activeView = IptvPrimaryView.PLAYLISTS },
            onDismiss = { showPlaylistSwitcher = false }
        )
    }

    if (showCategorySheet) {
        IptvCategoryDrawerSheet(
            categories = categories,
            totalChannelCount = scopedChannels.size,
            selectedCategory = selectedCategory,
            onSelectCategory = { selectedCategory = it },
            onDismiss = { showCategorySheet = false }
        )
    }

    renamePlaylist?.let { pl ->
        RenameIptvPlaylistDialog(
            playlist = pl,
            onRename = { newName -> controller.renamePlaylist(pl.id, newName) },
            onDismiss = { renamePlaylist = null }
        )
    }

    deletePlaylistTarget?.let { pl ->
        DeleteIptvPlaylistDialog(
            playlist = pl,
            onConfirmDelete = { controller.deletePlaylist(pl.id) },
            onDismiss = { deletePlaylistTarget = null }
        )
    }

    epgConfigPlaylist?.let { pl ->
        IptvEpgConfigDialog(
            playlist = pl,
            onSaveAndRefresh = { url -> controller.saveAndRefreshEpg(pl.id, url) },
            onDismiss = { epgConfigPlaylist = null }
        )
    }

    detailPlaylist?.let { pl ->
        IptvPlaylistDetailSheet(
            playlist = pl,
            onRefresh = { controller.refreshPlaylist(pl.id) },
            onRenameClick = { renamePlaylist = pl },
            onSaveConfig = { ua, ref, auth, custom, epg, refreshEpgNow ->
                controller.updatePlaylistHeadersAndEpg(
                    playlistId = pl.id,
                    userAgent = ua,
                    referer = ref,
                    authHeader = auth,
                    customHeadersRaw = custom,
                    epgUrl = epg,
                    refreshEpgNow = refreshEpgNow
                )
            },
            onRequestDelete = { deletePlaylistTarget = pl },
            onDismiss = { detailPlaylist = null }
        )
    }

    detailChannel?.let { ch ->
        val channelProgs = remember(ch.tvgId, epgByTvgId) {
            ch.tvgId?.trim()?.lowercase(Locale.US)?.let { epgByTvgId[it] }.orEmpty()
        }
        IptvChannelDetailSheet(
            channel = ch,
            isFavorite = ch.streamUrl in favoriteUrls,
            epgPrograms = channelProgs,
            onPlay = { controller.playChannel(ch, filteredChannels) },
            onToggleFavorite = { controller.toggleFavorite(ch) },
            onDismiss = { detailChannel = null }
        )
    }
}

/**
 * Compact, high-clarity IPTV landing header with title, inline playlist selector,
 * channel count, refresh indicator, playlist management shortcut, and Add Playlist button.
 */
@Composable
private fun IptvCompactHeader(
    playlists: List<IptvPlaylistEntity>,
    activePlaylist: IptvPlaylistEntity?,
    totalChannelCount: Int,
    favoriteCount: Int,
    isBusy: Boolean,
    onOpenPlaylistSwitcher: () -> Unit,
    onRefresh: () -> Unit,
    onManagePlaylists: () -> Unit,
    onAddPlaylist: () -> Unit
) {
    val colors = PrismTheme.colors

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "IPTV",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                val summary = when {
                    playlists.isEmpty() -> "Live TV Playlist Manager"
                    activePlaylist != null && activePlaylist.lastRefreshedAt > 0L ->
                        "$totalChannelCount channels · Updated ${formatIptvTimestamp(activePlaylist.lastRefreshedAt)}"
                    else -> buildString {
                        append("$totalChannelCount channels")
                        if (favoriteCount > 0) append(" · $favoriteCount favorites")
                    }
                }
                Text(
                    text = summary,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (playlists.isNotEmpty()) {
                // Refresh indicator / action
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !isBusy, onClick = onRefresh)
                        .testTag("iptv_header_refresh_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.accent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh active playlist",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Manage playlists access
                IconButton(
                    onClick = onManagePlaylists,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("iptv_manage_playlists_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Subscriptions,
                        contentDescription = "Manage IPTV playlists",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            PrismIconButton(
                icon = Icons.Default.Add,
                contentDescription = "Add IPTV Playlist",
                onClick = onAddPlaylist,
                containerColor = colors.accentSoft,
                contentColor = colors.accent,
                borderColor = colors.accent.copy(alpha = 0.35f),
                size = 48.dp,
                modifier = Modifier.testTag("iptv_add_playlist_button")
            )
        }

        // Compact playlist selector pill when at least 1 playlist exists
        if (playlists.isNotEmpty()) {
            Surface(
                onClick = onOpenPlaylistSwitcher,
                shape = RoundedCornerShape(10.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("iptv_playlist_selector_pill")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = activePlaylist?.name ?: "All Playlists (${playlists.size})",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "$totalChannelCount ch",
                        color = colors.textMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Switch playlist",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Helper to render a list or responsive multi-column grid of IPTV channels inside LazyColumn.
 */
private fun LazyListScope.renderChannelCollection(
    channels: List<IptvChannelEntity>,
    viewMode: IptvViewMode,
    gridColumns: Int,
    favoriteUrls: Set<String>,
    epgByTvgId: Map<String, List<IptvEpgProgramEntity>>,
    nowMs: Long,
    keyPrefix: String,
    onPlay: (IptvChannelEntity) -> Unit,
    onToggleFavorite: (IptvChannelEntity) -> Unit,
    onShowDetails: (IptvChannelEntity) -> Unit
) {
    if (viewMode == IptvViewMode.COMPACT) {
        itemsIndexed(
            items = channels,
            key = { _, ch -> "${keyPrefix}_row_${ch.id}_${ch.streamUrl.hashCode()}" }
        ) { index, channel ->
            val epgNowNext = remember(channel.tvgId, epgByTvgId, nowMs) {
                val key = channel.tvgId?.trim()?.lowercase(Locale.US)
                val list = if (key != null) epgByTvgId[key] else null
                if (list != null) IptvXmltvParser.resolveNowAndNext(list, nowMs) else null
            }
            IptvChannelListItem(
                channel = channel,
                isFavorite = channel.streamUrl in favoriteUrls,
                nowNext = epgNowNext,
                showDivider = index < channels.lastIndex,
                onPlay = { onPlay(channel) },
                onToggleFavorite = { onToggleFavorite(channel) },
                onShowDetails = { onShowDetails(channel) }
            )
        }
    } else {
        val rows = channels.chunked(gridColumns)
        itemsIndexed(
            items = rows,
            key = { rowIndex, row -> "${keyPrefix}_grid_${rowIndex}_${row.first().id}" }
        ) { _, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { channel ->
                    val epgNowNext = remember(channel.tvgId, epgByTvgId, nowMs) {
                        val key = channel.tvgId?.trim()?.lowercase(Locale.US)
                        val list = if (key != null) epgByTvgId[key] else null
                        if (list != null) IptvXmltvParser.resolveNowAndNext(list, nowMs) else null
                    }
                    IptvChannelGridCard(
                        channel = channel,
                        isFavorite = channel.streamUrl in favoriteUrls,
                        nowNext = epgNowNext,
                        onPlay = { onPlay(channel) },
                        onToggleFavorite = { onToggleFavorite(channel) },
                        onShowDetails = { onShowDetails(channel) },
                        modifier = Modifier.weight(1f)
                    )
                }
                val emptySlots = gridColumns - row.size
                repeat(emptySlots) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
