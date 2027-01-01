package com.prismplay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.data.model.FavoriteVideoEntity
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.PlaylistEntity
import com.prismplay.data.model.StreamBookmarkEntity
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.player.QueueSourceType
import com.prismplay.player.formatDuration
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismChip
import com.prismplay.ui.components.PrismDialog
import com.prismplay.ui.components.PrismEmptyState
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismMediaCard
import com.prismplay.ui.components.PrismMediaListRow
import com.prismplay.ui.components.PrismSearchField
import com.prismplay.ui.components.PrismSectionHeader
import com.prismplay.ui.components.PrismSegmentedControl
import com.prismplay.ui.components.PrismTextField
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.components.VideoThumbnailPreview
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PrismTheme
import kotlinx.coroutines.launch

enum class DiscoverViewMode(val label: String) {
    SPOTLIGHT("Spotlight"),
    SHELVES("Shelves"),
    COLLECTIONS("Folders"),
    CHANNELS("Streams")
}

enum class DiscoverFilterChip(val label: String) {
    ALL("All"),
    UNWATCHED("Unwatched"),
    HD_ONLY("HD / 4K"),
    AUDIO("Audio"),
    LONG_FORM("Long 10m+"),
    STREAMS("Streams")
}

@Composable
fun DiscoverScreen(
    localVideos: List<MediaItemModel>,
    localAudio: List<MediaItemModel>,
    favorites: List<FavoriteVideoEntity>,
    playlists: List<PlaylistEntity>,
    history: List<WatchHistoryEntity>,
    bookmarks: List<StreamBookmarkEntity>,
    curatedStreams: List<MediaItemModel>,
    iptvChannels: List<IptvChannelEntity>,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    onPlayQueue: (List<MediaItemModel>, Int, QueueSourceType, String, Long) -> Unit,
    onPlayStream: (String, String, Map<String, String>, String?, String?) -> Unit,
    onPlayIptvChannel: (IptvChannelEntity) -> Unit,
    onToggleFavorite: (String, String, Long, String, Boolean) -> Unit,
    onAddToPlaylist: (Long, String, String, Long) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onNavigateToLibrary: () -> Unit,
    onNavigateToVault: () -> Unit,
    onNavigateToOnline: () -> Unit,
    onNavigateToIptv: () -> Unit
) {
    val colors = PrismTheme.colors
    val reducedMotion = PrismTheme.prefersReducedMotion
    val scope = rememberCoroutineScope()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedViewMode by rememberSaveable { mutableStateOf(DiscoverViewMode.SPOTLIGHT) }
    var selectedFilter by rememberSaveable { mutableStateOf(DiscoverFilterChip.ALL) }
    var playlistPickerTarget by remember { mutableStateOf<MediaItemModel?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    val pagerState = rememberPagerState(
        initialPage = DiscoverViewMode.entries.indexOf(selectedViewMode).coerceAtLeast(0)
    ) {
        DiscoverViewMode.entries.size
    }

    LaunchedEffect(selectedViewMode, reducedMotion) {
        val target = DiscoverViewMode.entries.indexOf(selectedViewMode)
        if (target >= 0 && target != pagerState.currentPage) {
            if (reducedMotion) {
                pagerState.scrollToPage(target)
            } else {
                pagerState.animateScrollToPage(target)
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            DiscoverViewMode.entries.getOrNull(page)?.let { mode ->
                if (mode != selectedViewMode) selectedViewMode = mode
            }
        }
    }

    val favoriteUris = remember(favorites) { favorites.map { it.uri }.toSet() }
    val historyByUri = remember(history) { history.associateBy { it.uri } }

    val bookmarkItems = remember(bookmarks) {
        bookmarks.map { b ->
            MediaItemModel(
                uri = b.url,
                title = b.title.ifBlank { b.url },
                format = "STREAM",
                isStream = true,
                folderName = "Saved Bookmarks"
            )
        }
    }

    val allCatalogMedia = remember(localVideos, localAudio, curatedStreams, bookmarkItems) {
        (localVideos + localAudio + curatedStreams + bookmarkItems).distinctBy { it.uri }
    }

    val queryTrimmed = searchQuery.trim()
    val spotlightFilteredItems = remember(
        allCatalogMedia,
        queryTrimmed,
        selectedFilter,
        historyByUri
    ) {
        allCatalogMedia.filter { item ->
            val matchesQuery = queryTrimmed.isEmpty() ||
                item.title.contains(queryTrimmed, ignoreCase = true) ||
                (item.folderName?.contains(queryTrimmed, ignoreCase = true) == true) ||
                item.format.contains(queryTrimmed, ignoreCase = true)
            if (!matchesQuery) return@filter false

            when (selectedFilter) {
                DiscoverFilterChip.ALL -> true
                DiscoverFilterChip.UNWATCHED -> {
                    val h = historyByUri[item.uri]
                    h == null || !h.isCompleted
                }
                DiscoverFilterChip.HD_ONLY -> {
                    val res = item.resolution.orEmpty()
                    val parsedHeight = res.substringAfter('x', res)
                        .filter { it.isDigit() }
                        .toIntOrNull() ?: 0
                    !item.isAudio && (
                        parsedHeight >= 720 ||
                            res.contains("1080") ||
                            res.contains("720") ||
                            res.contains("1440") ||
                            res.contains("4K", ignoreCase = true) ||
                            res.contains("UHD", ignoreCase = true) ||
                            res.contains("HD", ignoreCase = true)
                        )
                }
                DiscoverFilterChip.AUDIO -> item.isAudio
                DiscoverFilterChip.LONG_FORM -> item.durationMs >= 10 * 60_000L
                DiscoverFilterChip.STREAMS -> item.isStream
            }
        }
    }

    val filteredIptvChannels = remember(iptvChannels, queryTrimmed) {
        if (queryTrimmed.isEmpty()) iptvChannels.take(24)
        else iptvChannels.filter {
            it.name.contains(queryTrimmed, ignoreCase = true) ||
                it.groupTitle.contains(queryTrimmed, ignoreCase = true)
        }.take(24)
    }

    val folderGroups = remember(localVideos, localAudio, historyByUri, queryTrimmed) {
        val matchingLocal = (localVideos + localAudio).filter {
            queryTrimmed.isEmpty() ||
                it.title.contains(queryTrimmed, ignoreCase = true) ||
                (it.folderName?.contains(queryTrimmed, ignoreCase = true) == true)
        }
        buildLibraryFolderSummaries(matchingLocal, historyByUri)
            .sortedByDescending { it.items.size }
    }

    fun playDiscoveredItem(
        item: MediaItemModel,
        queue: List<MediaItemModel>,
        index: Int,
        sourceType: QueueSourceType,
        sourceLabel: String
    ) {
        val resumeMs = historyByUri[item.uri]
            ?.takeIf { !it.isCompleted && it.lastPositionMs > 0L }
            ?.lastPositionMs ?: 0L
        if (item.isStream) {
            onPlayStream(item.uri, item.title, item.headers, item.drmLicenseType, item.drmLicenseKey)
        } else {
            onPlayQueue(queue, index, sourceType, sourceLabel, resumeMs)
        }
    }

    val isImeVisible = WindowInsets.ime.asPaddingValues().calculateBottomPadding() > 0.dp
    val effectiveBottomClearance = if (isImeVisible) 0.dp else bottomNavClearance

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .padding(top = topNavClearance)
            .testTag("discover_screen")
    ) {
        PrismTopBar(
            title = "Discover",
            subtitle = "${allCatalogMedia.size} media items · ${iptvChannels.size} live channels",
            applyStatusBarPadding = false,
            actions = {
                if (allCatalogMedia.isNotEmpty()) {
                    PrismButton(
                        text = "Shuffle",
                        onClick = {
                            val pool = spotlightFilteredItems.ifEmpty { allCatalogMedia }
                            val shuffled = pool.shuffled()
                            val first = shuffled.firstOrNull() ?: return@PrismButton
                            playDiscoveredItem(
                                item = first,
                                queue = shuffled,
                                index = 0,
                                sourceType = QueueSourceType.LOCAL_LIBRARY,
                                sourceLabel = "Discovery Shuffle"
                            )
                        },
                        style = PrismButtonStyle.TONAL,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("discover_shuffle_button")
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PrismSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search media, folders & channels",
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("discover_search_input")
            )

            PrismSegmentedControl(
                items = DiscoverViewMode.entries,
                selectedItem = selectedViewMode,
                labelProvider = { it.label },
                onSelect = { mode ->
                    selectedViewMode = mode
                    val idx = DiscoverViewMode.entries.indexOf(mode)
                    if (idx >= 0) {
                        scope.launch {
                            if (reducedMotion) {
                                pagerState.scrollToPage(idx)
                            } else {
                                pagerState.animateScrollToPage(idx)
                            }
                        }
                    }
                },
                testTagPrefix = "discover_view_tab"
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .testTag("discover_view_pager")
        ) { page ->
            when (DiscoverViewMode.entries[page]) {
                DiscoverViewMode.SPOTLIGHT -> {
                    DiscoverSpotlightView(
                        items = spotlightFilteredItems,
                        selectedFilter = selectedFilter,
                        onSelectFilter = { selectedFilter = it },
                        favoriteUris = favoriteUris,
                        historyByUri = historyByUri,
                        bottomNavClearance = effectiveBottomClearance,
                        onPlayItem = { item, index ->
                            playDiscoveredItem(
                                item = item,
                                queue = spotlightFilteredItems,
                                index = index,
                                sourceType = if (item.isStream) QueueSourceType.ONLINE_STREAM else QueueSourceType.LOCAL_LIBRARY,
                                sourceLabel = "Discover Spotlight"
                            )
                        },
                        onToggleFavorite = { item ->
                            onToggleFavorite(
                                item.uri,
                                item.title,
                                item.durationMs,
                                item.resolution.orEmpty(),
                                item.isStream
                            )
                        },
                        onAddToPlaylist = { item -> playlistPickerTarget = item },
                        onResetFilter = {
                            searchQuery = ""
                            selectedFilter = DiscoverFilterChip.ALL
                        }
                    )
                }

                DiscoverViewMode.SHELVES -> {
                    DiscoverShelvesView(
                        localVideos = localVideos,
                        localAudio = localAudio,
                        curatedStreams = curatedStreams,
                        bookmarkItems = bookmarkItems,
                        historyByUri = historyByUri,
                        favoriteUris = favoriteUris,
                        query = queryTrimmed,
                        bottomNavClearance = effectiveBottomClearance,
                        onPlayItem = { item, queue, idx, srcType, srcLabel ->
                            playDiscoveredItem(item, queue, idx, srcType, srcLabel)
                        },
                        onToggleFavorite = { item ->
                            onToggleFavorite(
                                item.uri,
                                item.title,
                                item.durationMs,
                                item.resolution.orEmpty(),
                                item.isStream
                            )
                        },
                        onNavigateToLibrary = onNavigateToLibrary,
                        onNavigateToOnline = onNavigateToOnline
                    )
                }

                DiscoverViewMode.COLLECTIONS -> {
                    DiscoverCollectionsView(
                        folderGroups = folderGroups,
                        playlists = playlists,
                        bottomNavClearance = effectiveBottomClearance,
                        onPlayFolder = { summary ->
                            val first = summary.items.firstOrNull() ?: return@DiscoverCollectionsView
                            playDiscoveredItem(
                                item = first,
                                queue = summary.items,
                                index = 0,
                                sourceType = QueueSourceType.FOLDER,
                                sourceLabel = summary.folderName
                            )
                        },
                        onOpenLibrary = onNavigateToLibrary,
                        onOpenVault = onNavigateToVault,
                        onCreatePlaylist = { showCreatePlaylistDialog = true }
                    )
                }

                DiscoverViewMode.CHANNELS -> {
                    DiscoverStreamsAndLiveView(
                        curatedStreams = curatedStreams.filter {
                            queryTrimmed.isEmpty() || it.title.contains(queryTrimmed, ignoreCase = true)
                        },
                        bookmarks = bookmarks.filter {
                            queryTrimmed.isEmpty() ||
                                it.title.contains(queryTrimmed, ignoreCase = true) ||
                                it.url.contains(queryTrimmed, ignoreCase = true)
                        },
                        iptvChannels = filteredIptvChannels,
                        bottomNavClearance = effectiveBottomClearance,
                        onPlayStreamItem = { item ->
                            onPlayStream(item.uri, item.title, item.headers, item.drmLicenseType, item.drmLicenseKey)
                        },
                        onPlayIptvChannel = onPlayIptvChannel,
                        onNavigateToOnline = onNavigateToOnline,
                        onNavigateToIptv = onNavigateToIptv
                    )
                }
            }
        }
    }

    val targetForPlaylist = playlistPickerTarget
    if (targetForPlaylist != null) {
        PrismBottomSheet(
            title = "Add to Playlist",
            subtitle = targetForPlaylist.title,
            onDismiss = { playlistPickerTarget = null }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    PrismButton(
                        text = "New Playlist",
                        onClick = { showCreatePlaylistDialog = true },
                        style = PrismButtonStyle.TONAL,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                if (playlists.isEmpty()) {
                    PrismEmptyState(
                        icon = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                        title = "No Playlists Yet",
                        description = "Create a playlist to save discovered videos and streams.",
                        actionLabel = "Create Playlist",
                        onActionClick = { showCreatePlaylistDialog = true }
                    )
                } else {
                    playlists.forEach { playlist ->
                        PrismCard(
                            shape = RoundedCornerShape(12.dp),
                            onClick = {
                                onAddToPlaylist(
                                    playlist.id,
                                    targetForPlaylist.uri,
                                    targetForPlaylist.title,
                                    targetForPlaylist.durationMs
                                )
                                playlistPickerTarget = null
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = playlist.name,
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Add to ${playlist.name}",
                                    tint = colors.accent
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showCreatePlaylistDialog) {
        var playlistName by remember { mutableStateOf("") }
        PrismDialog(onDismissRequest = { showCreatePlaylistDialog = false }) {
            Text(
                text = "Create Playlist",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(10.dp))
            PrismTextField(
                value = playlistName,
                onValueChange = { playlistName = it },
                placeholder = "e.g. Weekend Watchlist",
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    style = PrismButtonStyle.TONAL,
                    onClick = { showCreatePlaylistDialog = false },
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Create",
                    enabled = playlistName.trim().isNotEmpty(),
                    onClick = {
                        val trimmed = playlistName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreatePlaylist(trimmed)
                            showCreatePlaylistDialog = false
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DiscoverSpotlightView(
    items: List<MediaItemModel>,
    selectedFilter: DiscoverFilterChip,
    onSelectFilter: (DiscoverFilterChip) -> Unit,
    favoriteUris: Set<String>,
    historyByUri: Map<String, WatchHistoryEntity>,
    bottomNavClearance: Dp,
    onPlayItem: (MediaItemModel, Int) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    onAddToPlaylist: (MediaItemModel) -> Unit,
    onResetFilter: () -> Unit
) {
    val colors = PrismTheme.colors

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("discover_spotlight_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = bottomNavClearance + 40.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "discover_filter_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DiscoverFilterChip.entries.forEach { chip ->
                    PrismChip(
                        label = chip.label,
                        selected = chip == selectedFilter,
                        onClick = { onSelectFilter(chip) },
                        modifier = Modifier.testTag("discover_filter_${chip.name.lowercase()}")
                    )
                }
            }
        }

        if (items.isEmpty()) {
            item(key = "discover_empty") {
                PrismEmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_explore),
                    title = "No Matching Media",
                    description = "Try clearing your search or switching discovery filter chips.",
                    actionLabel = "Reset Filters",
                    onActionClick = onResetFilter
                )
            }
        } else {
            val featured = items.first()
            item(key = "discover_featured_hero") {
                val isFav = featured.uri in favoriteUris
                val historyEntry = historyByUri[featured.uri]
                val progressFraction = if (
                    historyEntry != null && !historyEntry.isCompleted && featured.durationMs > 0L
                ) {
                    (historyEntry.lastPositionMs.toFloat() / featured.durationMs.toFloat()).coerceIn(0f, 1f)
                } else null

                PrismCard(
                    shape = RoundedCornerShape(18.dp),
                    borderColor = colors.accent.copy(alpha = 0.45f),
                    onClick = { onPlayItem(featured, 0) },
                    modifier = Modifier.testTag("discover_spotlight_hero")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(156.dp)
                                .background(colors.surfaceSubtle)
                        ) {
                            VideoThumbnailPreview(
                                uriString = featured.uri,
                                isStream = featured.isStream,
                                isAudio = featured.isAudio,
                                title = featured.title,
                                contentDescription = featured.title,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                colors.background.copy(alpha = 0.15f),
                                                colors.background.copy(alpha = 0.85f)
                                            )
                                        )
                                    )
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PrismBadge(
                                    text = if (featured.isStream) "STREAM SPOTLIGHT" else "TOP PICK",
                                    color = colors.accent,
                                    containerColor = colors.background.copy(alpha = 0.82f)
                                )
                                if (featured.resolution?.isNotBlank() == true) {
                                    PrismBadge(
                                        text = featured.resolution,
                                        color = colors.textPrimary,
                                        containerColor = colors.background.copy(alpha = 0.78f)
                                    )
                                }
                            }
                            if (featured.durationMs > 0L) {
                                PrismBadge(
                                    text = formatDuration(featured.durationMs),
                                    color = colors.textPrimary,
                                    containerColor = colors.background.copy(alpha = 0.82f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(12.dp)
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 14.dp, end = 88.dp, bottom = 12.dp)
                            ) {
                                Text(
                                    text = featured.title,
                                    color = colors.textPrimary,
                                    fontFamily = OutfitFontFamily,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = listOfNotNull(
                                    featured.folderName?.takeIf { it.isNotBlank() },
                                    featured.format.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        color = colors.textSecondary,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (progressFraction != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(colors.surfaceSubtle)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progressFraction)
                                        .height(3.dp)
                                        .background(colors.accent)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PrismButton(
                                text = if (progressFraction != null) "Resume" else "Play Now",
                                icon = Icons.Default.PlayArrow,
                                onClick = { onPlayItem(featured, 0) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            PrismIconButton(
                                icon = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isFav) "Remove favorite" else "Add favorite",
                                onClick = { onToggleFavorite(featured) },
                                size = 48.dp,
                                contentColor = if (isFav) colors.danger else colors.textSecondary
                            )
                            PrismIconButton(
                                icon = Icons.Default.Add,
                                contentDescription = "Add to playlist",
                                size = 48.dp,
                                onClick = { onAddToPlaylist(featured) }
                            )
                        }
                    }
                }
            }

            itemsIndexed(
                items = items.drop(1),
                key = { _, item -> "discover_item_${item.uri}" }
            ) { idx, item ->
                val actualIndex = idx + 1
                val isFav = item.uri in favoriteUris
                val entry = historyByUri[item.uri]
                val progress = if (entry != null && !entry.isCompleted && item.durationMs > 0L) {
                    (entry.lastPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
                } else null
                val meta = listOfNotNull(
                    item.folderName?.takeIf { it.isNotBlank() },
                    item.format.takeIf { it.isNotBlank() },
                    item.resolution?.takeIf { it.isNotBlank() }
                ).joinToString(" • ")

                PrismMediaListRow(
                    title = item.title,
                    subtitle = meta,
                    uriString = item.uri,
                    durationMs = item.durationMs,
                    isStream = item.isStream,
                    isAudio = item.isAudio,
                    progressFraction = progress,
                    isFavorite = isFav,
                    onFavoriteClick = { onToggleFavorite(item) },
                    onMoreClick = { onAddToPlaylist(item) },
                    onClick = { onPlayItem(item, actualIndex) }
                )
            }
        }
    }
}

@Composable
private fun DiscoverShelvesView(
    localVideos: List<MediaItemModel>,
    localAudio: List<MediaItemModel>,
    curatedStreams: List<MediaItemModel>,
    bookmarkItems: List<MediaItemModel>,
    historyByUri: Map<String, WatchHistoryEntity>,
    favoriteUris: Set<String>,
    query: String,
    bottomNavClearance: Dp,
    onPlayItem: (MediaItemModel, List<MediaItemModel>, Int, QueueSourceType, String) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    onNavigateToLibrary: () -> Unit,
    onNavigateToOnline: () -> Unit
) {
    val matchesQuery: (MediaItemModel) -> Boolean = { item ->
        query.isEmpty() || item.title.contains(query, ignoreCase = true)
    }

    val unwatchedVideos = remember(localVideos, historyByUri, query) {
        localVideos.filter { item ->
            matchesQuery(item) && (historyByUri[item.uri]?.isCompleted != true)
        }.take(12)
    }
    val audioMix = remember(localAudio, query) {
        localAudio.filter(matchesQuery).take(12)
    }
    val filteredCurated = remember(curatedStreams, query) {
        curatedStreams.filter(matchesQuery)
    }
    val filteredBookmarks = remember(bookmarkItems, query) {
        bookmarkItems.filter(matchesQuery)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("discover_shelves_list"),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomNavClearance + 40.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (unwatchedVideos.isNotEmpty()) {
            item(key = "shelf_unwatched") {
                DiscoverShelfSection(
                    title = "Fresh & Unwatched Videos",
                    subtitle = "${unwatchedVideos.size} ready to play",
                    actionLabel = "Library",
                    onAction = onNavigateToLibrary,
                    items = unwatchedVideos,
                    favoriteUris = favoriteUris,
                    onPlay = { idx ->
                        onPlayItem(unwatchedVideos[idx], unwatchedVideos, idx, QueueSourceType.LOCAL_LIBRARY, "Unwatched Picks")
                    },
                    onToggleFavorite = onToggleFavorite
                )
            }
        }

        if (audioMix.isNotEmpty()) {
            item(key = "shelf_audio") {
                DiscoverShelfSection(
                    title = "Audio & Music Mix",
                    subtitle = "${audioMix.size} audio tracks",
                    actionLabel = "Library",
                    onAction = onNavigateToLibrary,
                    items = audioMix,
                    favoriteUris = favoriteUris,
                    onPlay = { idx ->
                        onPlayItem(audioMix[idx], audioMix, idx, QueueSourceType.LOCAL_LIBRARY, "Audio Mix")
                    },
                    onToggleFavorite = onToggleFavorite
                )
            }
        }

        if (filteredCurated.isNotEmpty()) {
            item(key = "shelf_curated") {
                DiscoverShelfSection(
                    title = "Curated Adaptive Streams",
                    subtitle = "HLS, DASH & MP4 test streams",
                    actionLabel = "Stream Hub",
                    onAction = onNavigateToOnline,
                    items = filteredCurated,
                    favoriteUris = favoriteUris,
                    onPlay = { idx ->
                        onPlayItem(filteredCurated[idx], filteredCurated, idx, QueueSourceType.ONLINE_STREAM, "Curated Streams")
                    },
                    onToggleFavorite = onToggleFavorite
                )
            }
        }

        if (filteredBookmarks.isNotEmpty()) {
            item(key = "shelf_bookmarks") {
                DiscoverShelfSection(
                    title = "Saved Stream Bookmarks",
                    subtitle = "${filteredBookmarks.size} saved URLs",
                    actionLabel = "Stream Hub",
                    onAction = onNavigateToOnline,
                    items = filteredBookmarks,
                    favoriteUris = favoriteUris,
                    onPlay = { idx ->
                        onPlayItem(filteredBookmarks[idx], filteredBookmarks, idx, QueueSourceType.ONLINE_STREAM, "Bookmarked Streams")
                    },
                    onToggleFavorite = onToggleFavorite
                )
            }
        }

        if (unwatchedVideos.isEmpty() && audioMix.isEmpty() && filteredCurated.isEmpty() && filteredBookmarks.isEmpty()) {
            item(key = "shelves_empty") {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    PrismEmptyState(
                        icon = ImageVector.vectorResource(R.drawable.ic_m_explore),
                        title = "Nothing in Shelves Yet",
                        description = "Add local videos, audio, or stream bookmarks to build curated shelves."
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverShelfSection(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
    items: List<MediaItemModel>,
    favoriteUris: Set<String>,
    onPlay: (Int) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PrismSectionHeader(
            title = title,
            subtitle = subtitle,
            actionLabel = actionLabel,
            onActionClick = onAction,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> "${title}_${item.uri}" }
            ) { idx, item ->
                PrismMediaCard(
                    title = item.title,
                    subtitle = item.folderName ?: item.format,
                    uriString = item.uri,
                    durationMs = item.durationMs,
                    isStream = item.isStream,
                    isAudio = item.isAudio,
                    badgeLabel = item.format.takeIf { it.isNotBlank() },
                    isFavorite = item.uri in favoriteUris,
                    onFavoriteClick = { onToggleFavorite(item) },
                    onClick = { onPlay(idx) },
                    modifier = Modifier.width(204.dp)
                )
            }
        }
    }
}

@Composable
private fun DiscoverCollectionsView(
    folderGroups: List<LibraryFolderSummary>,
    playlists: List<PlaylistEntity>,
    bottomNavClearance: Dp,
    onPlayFolder: (LibraryFolderSummary) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenVault: () -> Unit,
    onCreatePlaylist: () -> Unit
) {
    val colors = PrismTheme.colors

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("discover_collections_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = bottomNavClearance + 40.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "collections_playlists_header") {
            PrismSectionHeader(
                title = "Your Playlists",
                subtitle = "${playlists.size} collections in Vault",
                actionLabel = "New Playlist",
                onActionClick = onCreatePlaylist
            )
        }

        if (playlists.isEmpty()) {
            item(key = "collections_playlists_empty") {
                PrismCard(
                    shape = RoundedCornerShape(14.dp),
                    onClick = onCreatePlaylist
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Create Your First Playlist",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Group videos, audio albums, or favorite streams",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Create playlist",
                            tint = colors.accent
                        )
                    }
                }
            }
        } else {
            item(key = "collections_playlists_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    playlists.forEach { playlist ->
                        PrismCard(
                            shape = RoundedCornerShape(14.dp),
                            onClick = onOpenVault,
                            modifier = Modifier.width(172.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = playlist.name,
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Open in Vault",
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "collections_folders_header") {
            Spacer(modifier = Modifier.height(4.dp))
            PrismSectionHeader(
                title = "Device Folders",
                subtitle = "${folderGroups.size} indexed folders",
                actionLabel = "All Library",
                onActionClick = onOpenLibrary
            )
        }

        if (folderGroups.isEmpty()) {
            item(key = "collections_folders_empty") {
                PrismEmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_folder),
                    title = "No Folders Found",
                    description = "Grant storage access or switch folders in Library to explore directories.",
                    actionLabel = "Open Library",
                    onActionClick = onOpenLibrary
                )
            }
        } else {
            items(
                items = folderGroups,
                key = { "discover_folder_${it.folderName}" }
            ) { summary ->
                PrismCard(
                    shape = RoundedCornerShape(14.dp),
                    onClick = { onPlayFolder(summary) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_folder),
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = summary.folderName,
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${summary.videoCount} videos • ${summary.audioCount} audio • ${formatDuration(summary.totalDurationMs)}",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        PrismIconButton(
                            icon = Icons.Default.PlayArrow,
                            contentDescription = "Play ${summary.folderName}",
                            onClick = { onPlayFolder(summary) },
                            containerColor = colors.accentSoft,
                            contentColor = colors.accent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverStreamsAndLiveView(
    curatedStreams: List<MediaItemModel>,
    bookmarks: List<StreamBookmarkEntity>,
    iptvChannels: List<IptvChannelEntity>,
    bottomNavClearance: Dp,
    onPlayStreamItem: (MediaItemModel) -> Unit,
    onPlayIptvChannel: (IptvChannelEntity) -> Unit,
    onNavigateToOnline: () -> Unit,
    onNavigateToIptv: () -> Unit
) {
    val colors = PrismTheme.colors

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("discover_channels_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = bottomNavClearance + 40.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "streams_radar_header") {
            PrismSectionHeader(
                title = "Live TV & IPTV Radar",
                subtitle = "${iptvChannels.size} channels ready",
                actionLabel = "IPTV Hub",
                onActionClick = onNavigateToIptv
            )
        }

        if (iptvChannels.isEmpty()) {
            item(key = "streams_iptv_empty") {
                PrismCard(
                    shape = RoundedCornerShape(14.dp),
                    onClick = onNavigateToIptv
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                contentDescription = null,
                                tint = colors.accent
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Import M3U Playlists in IPTV",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Live channels from your M3U sources appear here automatically",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        } else {
            items(
                items = iptvChannels.take(10),
                key = { "discover_iptv_${it.id}" }
            ) { channel ->
                PrismCard(
                    shape = RoundedCornerShape(14.dp),
                    onClick = { onPlayIptvChannel(channel) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = channel.name,
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = channel.groupTitle.ifBlank { "Live Channel" },
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        PrismBadge(text = "LIVE", color = colors.success, containerColor = colors.successSoft)
                    }
                }
            }
        }

        if (bookmarks.isNotEmpty()) {
            item(key = "streams_bookmarks_header") {
                Spacer(modifier = Modifier.height(4.dp))
                PrismSectionHeader(
                    title = "Bookmarked Streams",
                    subtitle = "${bookmarks.size} saved URLs",
                    actionLabel = "Open Stream",
                    onActionClick = onNavigateToOnline
                )
            }
            items(
                items = bookmarks.take(8),
                key = { "discover_bm_${it.id}" }
            ) { bookmark ->
                PrismCard(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        onPlayStreamItem(
                            MediaItemModel(
                                uri = bookmark.url,
                                title = bookmark.title.ifBlank { bookmark.url },
                                format = "STREAM",
                                isStream = true
                            )
                        )
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_bookmark),
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bookmark.title.ifBlank { "Saved Stream" },
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = bookmark.url,
                                color = colors.textSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play bookmark",
                            tint = colors.accent
                        )
                    }
                }
            }
        }

        if (curatedStreams.isNotEmpty()) {
            item(key = "streams_curated_header") {
                Spacer(modifier = Modifier.height(4.dp))
                PrismSectionHeader(
                    title = "Featured Adaptive Streams",
                    subtitle = "Instant HLS / DASH playback",
                    actionLabel = "All Streams",
                    onActionClick = onNavigateToOnline
                )
            }
            items(
                items = curatedStreams,
                key = { "discover_curated_${it.uri}" }
            ) { item ->
                PrismMediaListRow(
                    title = item.title,
                    subtitle = "${item.format} • ${item.resolution ?: "HD"}",
                    uriString = item.uri,
                    durationMs = item.durationMs,
                    isStream = true,
                    isAudio = false,
                    onClick = { onPlayStreamItem(item) }
                )
            }
        }
    }
}
