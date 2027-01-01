package com.prismplay.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.data.model.FavoriteVideoEntity
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.PlaylistEntity
import com.prismplay.data.model.PlaylistItemEntity
import com.prismplay.data.model.StreamBookmarkEntity
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.player.QueueSourceType
import com.prismplay.player.formatDuration
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismCompactEntryCardSkeleton
import com.prismplay.ui.components.PrismDialog
import com.prismplay.ui.components.PrismEmptyState
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismMediaListRow
import com.prismplay.ui.components.PrismMediaListRowSkeleton
import com.prismplay.ui.components.PrismSegmentedControl
import com.prismplay.ui.components.PrismTextField
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.components.rememberPrismShimmerBrush
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PrismTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

private enum class VaultTab(val label: String) {
    PLAYLISTS("Playlists"),
    FAVORITES("Favorites"),
    HISTORY("History"),
    BOOKMARKS("Bookmarks")
}

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistEntity>,
    favorites: List<FavoriteVideoEntity>,
    history: List<WatchHistoryEntity>,
    localVideos: List<MediaItemModel>,
    curatedStreams: List<MediaItemModel>,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    getPlaylistItems: (Long) -> Flow<List<PlaylistItemEntity>>,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddToPlaylist: (Long, String, String, Long) -> Unit,
    onRemovePlaylistItem: (Long) -> Unit,
    onPlayMedia: (String, String, Long, Boolean, List<MediaItemModel>, Int) -> Unit,
    onToggleFavorite: (String, String, Long, String, Boolean) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearAllHistory: () -> Unit,
    bookmarks: List<StreamBookmarkEntity> = emptyList(),
    onDeleteBookmark: (Long) -> Unit = {},
    showBackButton: Boolean = true,
    requestedTabIndex: Int? = null,
    onTabRequestConsumed: () -> Unit = {},
    onBack: () -> Unit = {},
    isLoadingData: Boolean = false,
    onPlayMediaWithSource: ((String, String, Long, Boolean, List<MediaItemModel>, Int, QueueSourceType, String) -> Unit)? = null
) {
    val colors = PrismTheme.colors
    val reducedMotion = PrismTheme.prefersReducedMotion
    val scope = rememberCoroutineScope()
    var activeTab by remember {
        mutableStateOf(
            requestedTabIndex?.let { VaultTab.entries.getOrNull(it) } ?: VaultTab.PLAYLISTS
        )
    }
    var selectedPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    val vaultPagerState = rememberPagerState(
        initialPage = VaultTab.entries.indexOf(activeTab).coerceAtLeast(0)
    ) {
        VaultTab.entries.size
    }

    LaunchedEffect(requestedTabIndex) {
        val idx = requestedTabIndex
        if (idx != null && idx in VaultTab.entries.indices) {
            selectedPlaylist = null
            activeTab = VaultTab.entries[idx]
            onTabRequestConsumed()
        }
    }

    LaunchedEffect(activeTab, reducedMotion) {
        val idx = VaultTab.entries.indexOf(activeTab)
        if (idx >= 0 && idx != vaultPagerState.currentPage) {
            if (reducedMotion) {
                vaultPagerState.scrollToPage(idx)
            } else {
                vaultPagerState.animateScrollToPage(idx)
            }
        }
    }

    LaunchedEffect(vaultPagerState) {
        snapshotFlow { vaultPagerState.settledPage }.collect { page ->
            VaultTab.entries.getOrNull(page)?.let { tab ->
                if (tab != activeTab) activeTab = tab
            }
        }
    }

    val activePlaylist = selectedPlaylist?.let { current ->
        playlists.firstOrNull { it.id == current.id }
    }

    if (activePlaylist != null) {
        BackHandler { selectedPlaylist = null }
        PlaylistDetailView(
            playlist = activePlaylist,
            localVideos = localVideos,
            curatedStreams = curatedStreams,
            topNavClearance = topNavClearance,
            bottomNavClearance = bottomNavClearance,
            getPlaylistItems = getPlaylistItems,
            onBack = { selectedPlaylist = null },
            onAddToPlaylist = { uri, title, dur -> onAddToPlaylist(activePlaylist.id, uri, title, dur) },
            onRemoveItem = onRemovePlaylistItem,
            onPlayQueue = { items, index ->
                val queue = items.map {
                    MediaItemModel(
                        uri = it.uri,
                        title = it.title,
                        durationMs = it.durationMs,
                        isStream = it.uri.startsWith("http")
                    )
                }
                val target = queue.getOrNull(index) ?: return@PlaylistDetailView
                if (onPlayMediaWithSource != null) {
                    onPlayMediaWithSource(
                        target.uri,
                        target.title,
                        0L,
                        target.isStream,
                        queue,
                        index,
                        QueueSourceType.PLAYLIST,
                        activePlaylist.name
                    )
                } else {
                    onPlayMedia(target.uri, target.title, 0L, target.isStream, queue, index)
                }
            }
        )
        return
    }

    BackHandler(onBack = onBack)

    val isImeVisible = WindowInsets.ime.asPaddingValues().calculateBottomPadding() > 0.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .padding(top = topNavClearance)
            .testTag("playlists_screen")
    ) {
        val vaultSubtitle = if (isLoadingData && playlists.isEmpty() && favorites.isEmpty() && history.isEmpty()) {
            "Syncing media vault..."
        } else {
            "${playlists.size} playlists • ${favorites.size} favorites • ${bookmarks.size} bookmarks"
        }
        PrismTopBar(
            title = "Media Vault",
            subtitle = vaultSubtitle,
            applyStatusBarPadding = false,
            subtitleMaxLines = 2,
            leading = if (showBackButton) {
                {
                    PrismIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack,
                        modifier = Modifier.testTag("vault_back_button")
                    )
                }
            } else null,
            actions = {
                when (activeTab) {
                    VaultTab.PLAYLISTS -> {
                        PrismIconButton(
                            icon = Icons.Default.Add,
                            contentDescription = "Create playlist",
                            onClick = { showCreateDialog = true },
                            containerColor = colors.accentSoft,
                            contentColor = colors.accent,
                            borderColor = colors.accent.copy(alpha = 0.3f),
                            modifier = Modifier.testTag("create_playlist_button")
                        )
                    }

                    VaultTab.HISTORY -> {
                        if (history.isNotEmpty()) {
                            PrismIconButton(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_delete_sweep),
                                contentDescription = "Clear history",
                                onClick = { showClearHistoryDialog = true },
                                containerColor = colors.dangerSoft,
                                contentColor = colors.danger,
                                borderColor = colors.danger.copy(alpha = 0.3f),
                                modifier = Modifier.testTag("clear_history_button")
                            )
                        }
                    }

                    VaultTab.FAVORITES,
                    VaultTab.BOOKMARKS -> Unit
                }
            }
        )

        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            PrismSegmentedControl(
                items = VaultTab.entries,
                selectedItem = activeTab,
                labelProvider = { it.label },
                onSelect = { tab ->
                    activeTab = tab
                    val idx = VaultTab.entries.indexOf(tab)
                    if (idx >= 0) {
                        scope.launch {
                            if (reducedMotion) {
                                vaultPagerState.scrollToPage(idx)
                            } else {
                                vaultPagerState.animateScrollToPage(idx)
                            }
                        }
                    }
                },
                testTagPrefix = "vault_tab"
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        val favoritesQueue = remember(favorites) {
            favorites.filter { !it.isStream }.map {
                MediaItemModel(
                    uri = it.uri,
                    title = it.title,
                    durationMs = it.durationMs,
                    resolution = it.resolution,
                    isStream = false
                )
            }
        }

        HorizontalPager(
            state = vaultPagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .testTag("vault_tab_pager")
        ) { page ->
            val tabForPage = VaultTab.entries[page]
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 2.dp,
                    bottom = if (isImeVisible) 16.dp else bottomNavClearance + 40.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (tabForPage) {
                VaultTab.PLAYLISTS -> {
                    if (playlists.isEmpty() && isLoadingData) {
                        items(count = 4, key = { "vault_pl_shimmer_$it" }) { idx ->
                            PrismCompactEntryCardSkeleton(
                                modifier = if (idx == 0) Modifier.testTag("playlists_loading_shimmer") else Modifier
                            )
                        }
                    } else if (playlists.isEmpty()) {
                        item {
                            PrismEmptyState(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                                title = "No Playlists Yet",
                                description = "Create custom queues for local videos, audio albums, or online streams.",
                                actionLabel = "Create Playlist",
                                onActionClick = { showCreateDialog = true }
                            )
                        }
                    } else {
                        items(
                            items = playlists,
                            key = { it.id },
                            contentType = { "vault_playlist_card" }
                        ) { playlist ->
                            PrismCard(
                                shape = RoundedCornerShape(14.dp),
                                onClick = { selectedPlaylist = playlist }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(colors.accentSoft),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                                                contentDescription = null,
                                                tint = colors.accent,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = playlist.name,
                                                color = colors.textPrimary,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Tap to view queue",
                                                color = colors.textSecondary,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .clickable { onDeletePlaylist(playlist.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_delete_outline),
                                            contentDescription = "Delete playlist",
                                            tint = colors.danger,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                VaultTab.FAVORITES -> {
                    if (favorites.isEmpty() && isLoadingData) {
                        items(count = 5, key = { "vault_fav_shimmer_$it" }) { idx ->
                            PrismMediaListRowSkeleton(
                                modifier = if (idx == 0) Modifier.testTag("favorites_loading_shimmer") else Modifier
                            )
                        }
                    } else if (favorites.isEmpty()) {
                        item {
                            PrismEmptyState(
                                icon = Icons.Default.Favorite,
                                title = "No Favorites Saved",
                                description = "Tap the heart icon on any video, audio track, or stream to pin it here."
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = favorites,
                            key = { _, it -> it.uri },
                            contentType = { _, _ -> "vault_fav_row" }
                        ) { _, fav ->
                            PrismMediaListRow(
                                title = fav.title,
                                subtitle = if (fav.isStream) "Network Stream" else fav.resolution?.takeIf { it.isNotBlank() } ?: "Local Media",
                                uriString = fav.uri,
                                durationMs = fav.durationMs,
                                isStream = fav.isStream,
                                isFavorite = true,
                                onFavoriteClick = {
                                    onToggleFavorite(fav.uri, fav.title, fav.durationMs, fav.resolution.orEmpty(), fav.isStream)
                                },
                                onClick = {
                                    if (fav.isStream) {
                                        onPlayMedia(fav.uri, fav.title, 0L, true, emptyList(), 0)
                                    } else {
                                        val localIdx = favoritesQueue.indexOfFirst { it.uri == fav.uri }.coerceAtLeast(0)
                                        if (onPlayMediaWithSource != null) {
                                            onPlayMediaWithSource(
                                                fav.uri,
                                                fav.title,
                                                0L,
                                                false,
                                                favoritesQueue,
                                                localIdx,
                                                QueueSourceType.FAVORITES,
                                                "Favorites"
                                            )
                                        } else {
                                            onPlayMedia(fav.uri, fav.title, 0L, false, favoritesQueue, localIdx)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                VaultTab.HISTORY -> {
                    if (history.isEmpty() && isLoadingData) {
                        items(count = 5, key = { "vault_hist_shimmer_$it" }) { idx ->
                            PrismMediaListRowSkeleton(
                                modifier = if (idx == 0) Modifier.testTag("history_loading_shimmer") else Modifier
                            )
                        }
                    } else if (history.isEmpty()) {
                        item {
                            PrismEmptyState(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_history),
                                title = "Watch History is Empty",
                                description = "Videos and streams you watch appear here so you can resume right where you left off."
                            )
                        }
                    } else {
                        items(
                            items = history,
                            key = { it.uri },
                            contentType = { "vault_history_row" }
                        ) { item ->
                            val progress = if (item.durationMs > 0L) {
                                (item.lastPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            val historySubtitle = when {
                                item.isStream && item.durationMs <= 0L && item.lastPositionMs <= 0L -> "Stream • Recently played"
                                item.isCompleted -> "Watched • ${if (item.isStream) "Stream" else "Local"}"
                                else -> "Paused at ${formatDuration(item.lastPositionMs)} • ${if (item.isStream) "Stream" else "Local"}"
                            }
                            PrismMediaListRow(
                                title = item.title,
                                subtitle = historySubtitle,
                                uriString = item.uri,
                                durationMs = item.durationMs,
                                isStream = item.isStream,
                                progressFraction = progress,
                                trailing = {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .clickable { onDeleteHistoryItem(item.uri) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_delete_outline),
                                            contentDescription = "Remove from history",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    val single = listOf(
                                        MediaItemModel(
                                            uri = item.uri,
                                            title = item.title,
                                            durationMs = item.durationMs,
                                            isStream = item.isStream
                                        )
                                    )
                                    if (onPlayMediaWithSource != null) {
                                        onPlayMediaWithSource(
                                            item.uri,
                                            item.title,
                                            item.lastPositionMs,
                                            item.isStream,
                                            single,
                                            0,
                                            QueueSourceType.SINGLE,
                                            "Watch History"
                                        )
                                    } else {
                                        onPlayMedia(item.uri, item.title, item.lastPositionMs, item.isStream, emptyList(), 0)
                                    }
                                }
                            )
                        }
                    }
                }

                VaultTab.BOOKMARKS -> {
                    if (bookmarks.isEmpty()) {
                        item {
                            PrismEmptyState(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_bookmark),
                                title = "No Saved Stream Bookmarks",
                                description = "Bookmark stream URLs in the Stream tab to organize and launch them quickly here."
                            )
                        }
                    } else {
                        items(
                            items = bookmarks,
                            key = { "vault_bookmark_${it.id}" },
                            contentType = { "vault_bookmark_row" }
                        ) { bookmark ->
                            PrismCard(
                                shape = RoundedCornerShape(14.dp),
                                onClick = {
                                    onPlayMedia(
                                        bookmark.url,
                                        bookmark.title.ifBlank { bookmark.url },
                                        0L,
                                        true,
                                        emptyList(),
                                        0
                                    )
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.accentSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_bookmark),
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bookmark.title.ifBlank { "Saved Stream" },
                                            color = colors.textPrimary,
                                            style = MaterialTheme.typography.titleMedium,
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
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable { onDeleteBookmark(bookmark.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_delete_outline),
                                            contentDescription = "Delete bookmark",
                                            tint = colors.danger,
                                            modifier = Modifier.size(19.dp)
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
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        PrismDialog(onDismissRequest = { showCreateDialog = false }) {
            Text(
                text = "New Playlist",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Give your media queue a short, recognizable name.",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(14.dp))
            PrismTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = "e.g. Weekend Cinema",
                modifier = Modifier.testTag("new_playlist_name_input")
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    style = PrismButtonStyle.TONAL,
                    onClick = { showCreateDialog = false },
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Create",
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreatePlaylist(trimmed)
                            showCreateDialog = false
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showClearHistoryDialog) {
        PrismDialog(onDismissRequest = { showClearHistoryDialog = false }) {
            Text(
                text = "Clear Watch History?",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "All saved resume positions and watch history entries will be removed.",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    style = PrismButtonStyle.TONAL,
                    onClick = { showClearHistoryDialog = false },
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Clear All",
                    style = PrismButtonStyle.DESTRUCTIVE,
                    onClick = {
                        showClearHistoryDialog = false
                        onClearAllHistory()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PlaylistDetailView(
    playlist: PlaylistEntity,
    localVideos: List<MediaItemModel>,
    curatedStreams: List<MediaItemModel>,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    getPlaylistItems: (Long) -> Flow<List<PlaylistItemEntity>>,
    onBack: () -> Unit,
    onAddToPlaylist: (String, String, Long) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onPlayQueue: (List<PlaylistItemEntity>, Int) -> Unit
) {
    val colors = PrismTheme.colors
    val itemsFlow = remember(playlist.id) { getPlaylistItems(playlist.id) }
    val playlistItems by itemsFlow.collectAsState(initial = emptyList())
    var showAddMediaSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = topNavClearance)
    ) {
        PrismTopBar(
            title = playlist.name,
            subtitle = "${playlistItems.size} items",
            applyStatusBarPadding = false,
            titleStyle = MaterialTheme.typography.titleLarge,
            titleMaxLines = 2,
            subtitleMaxLines = 2,
            leading = {
                PrismIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Vault",
                    onClick = onBack
                )
            },
            actions = {
                PrismIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Add media to playlist",
                    onClick = { showAddMediaSheet = true },
                    containerColor = colors.accentSoft,
                    contentColor = colors.accent,
                    borderColor = colors.accent.copy(alpha = 0.3f)
                )
            }
        )

        if (playlistItems.isNotEmpty()) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                PrismButton(
                    text = "Play Queue",
                    icon = Icons.Default.PlayArrow,
                    onClick = { onPlayQueue(playlistItems, 0) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = bottomNavClearance + 40.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (playlistItems.isEmpty()) {
                item {
                    PrismEmptyState(
                        icon = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                        title = "Playlist is Empty",
                        description = "Add local videos, audio tracks, or reference streams to start building this queue.",
                        actionLabel = "Add Media",
                        onActionClick = { showAddMediaSheet = true }
                    )
                }
            } else {
                itemsIndexed(
                    items = playlistItems,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> "vault_playlist_item_row" }
                ) { index, item ->
                    PrismCard(
                        shape = RoundedCornerShape(14.dp),
                        onClick = { onPlayQueue(playlistItems, index) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = String.format("%02d", index + 1),
                                color = colors.textMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = OutfitFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.durationMs > 0L) {
                                    Text(
                                        text = formatDuration(item.durationMs),
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .clickable { onRemoveItem(item.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_delete_outline),
                                    contentDescription = "Remove item",
                                    tint = colors.danger,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddMediaSheet) {
        val candidates = remember(localVideos, curatedStreams) { localVideos + curatedStreams }
        PrismBottomSheet(
            title = "Add Media",
            subtitle = "Tap any item to add it to ${playlist.name}",
            onDismiss = { showAddMediaSheet = false }
        ) {
            if (candidates.isEmpty()) {
                Text(
                    text = "No local media or streams available to add.",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(candidates, key = { it.uri }) { media ->
                        PrismCard(
                            shape = RoundedCornerShape(12.dp),
                            containerColor = colors.surfaceSubtle,
                            onClick = {
                                onAddToPlaylist(media.uri, media.title, media.durationMs)
                                showAddMediaSheet = false
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = media.title,
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (media.isStream) "${media.format} Stream" else media.folderName?.takeIf { it.isNotBlank() } ?: media.format,
                                        color = colors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Add",
                                    tint = colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
