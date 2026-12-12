package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FavoriteVideoEntity
import com.example.data.model.MediaItemModel
import com.example.data.model.PlaylistEntity
import com.example.player.QueueSourceType
import com.example.ui.components.PrismBottomSheet
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismChip
import com.example.ui.components.PrismEmptyState
import com.example.ui.components.PrismIconButton
import com.example.ui.components.PrismMediaListRow
import com.example.ui.components.PrismMediaListRowSkeleton
import com.example.ui.components.PrismPopupMenu
import com.example.ui.components.PrismSearchField
import com.example.ui.components.PrismSegmentedControl
import com.example.ui.components.PrismTextField
import com.example.ui.components.PrismTopBar
import com.example.ui.components.rememberPrismShimmerBrush
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PrismTheme

private enum class LibrarySortOption(val label: String) {
    RECENT("Recently Added"),
    NAME("Title (A-Z)"),
    DURATION("Duration"),
    SIZE("File Size")
}

private enum class LibraryMediaFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    AUDIO("Audio")
}

@Composable
fun VideoLibraryScreen(
    videos: List<MediaItemModel>,
    audioItems: List<MediaItemModel>,
    favorites: List<FavoriteVideoEntity>,
    playlists: List<PlaylistEntity>,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    hasMediaPermission: Boolean,
    onRequestMediaPermission: () -> Unit,
    onPlayVideo: (String, String, List<MediaItemModel>, Int) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    onAddToPlaylist: (Long, MediaItemModel) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenVault: () -> Unit = {},
    requestedFilterIndex: Int? = null,
    onFilterRequestConsumed: () -> Unit = {},
    isLoadingMedia: Boolean = false,
    onPlayQueue: ((List<MediaItemModel>, Int, QueueSourceType, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors

    var searchQuery by remember { mutableStateOf("") }
    var selectedMediaFilter by remember {
        mutableStateOf(
            requestedFilterIndex?.let { LibraryMediaFilter.entries.getOrNull(it) } ?: LibraryMediaFilter.ALL
        )
    }
    var selectedFolder by remember { mutableStateOf("All Folders") }
    var sortOption by remember { mutableStateOf(LibrarySortOption.RECENT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var playlistTargetMedia by remember { mutableStateOf<MediaItemModel?>(null) }

    androidx.compose.runtime.LaunchedEffect(requestedFilterIndex) {
        val idx = requestedFilterIndex
        if (idx != null && idx in LibraryMediaFilter.entries.indices) {
            selectedMediaFilter = LibraryMediaFilter.entries[idx]
            selectedFolder = "All Folders"
            onFilterRequestConsumed()
        }
    }

    val favoriteUris = remember(favorites) { favorites.map { it.uri }.toSet() }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            val title = uri.lastPathSegment?.substringAfterLast("/") ?: "Local File"
            val single = listOf(MediaItemModel(uri = uri.toString(), title = title, isStream = false))
            if (onPlayQueue != null) {
                onPlayQueue(single, 0, QueueSourceType.SINGLE, "Local File")
            } else {
                onPlayVideo(uri.toString(), title, emptyList(), 0)
            }
        }
    }

    val combinedItems = remember(videos, audioItems, selectedMediaFilter) {
        when (selectedMediaFilter) {
            LibraryMediaFilter.ALL -> videos + audioItems
            LibraryMediaFilter.VIDEOS -> videos
            LibraryMediaFilter.AUDIO -> audioItems
        }
    }

    val folders = remember(combinedItems) {
        val names = combinedItems.mapNotNull { it.folderName?.takeIf { name -> name.isNotBlank() } }
            .distinct()
            .sorted()
        listOf("All Folders") + names
    }

    val filteredItems = remember(combinedItems, searchQuery, selectedFolder, sortOption) {
        val query = searchQuery.trim().lowercase()
        val matched = combinedItems.filter { item ->
            val folderOk = selectedFolder == "All Folders" || item.folderName == selectedFolder
            val queryOk = query.isEmpty() ||
                item.title.lowercase().contains(query) ||
                (item.folderName?.lowercase()?.contains(query) == true) ||
                item.format.lowercase().contains(query)
            folderOk && queryOk
        }
        when (sortOption) {
            LibrarySortOption.RECENT -> matched.sortedByDescending { it.dateAddedSec }
            LibrarySortOption.NAME -> matched.sortedBy { it.title.lowercase() }
            LibrarySortOption.DURATION -> matched.sortedByDescending { it.durationMs }
            LibrarySortOption.SIZE -> matched.sortedByDescending { it.sizeBytes }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = topNavClearance)
            .testTag("library_screen")
    ) {
        val librarySubtitle = if (hasMediaPermission && isLoadingMedia && videos.isEmpty() && audioItems.isEmpty()) {
            "Scanning device media..."
        } else {
            "${videos.size} videos • ${audioItems.size} audio"
        }
        PrismTopBar(
            title = "Library",
            subtitle = librarySubtitle,
            applyStatusBarPadding = false,
            actions = {
                PrismIconButton(
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = "Open Media Vault",
                    onClick = onOpenVault,
                    modifier = Modifier.testTag("library_vault_button")
                )
                PrismIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Rescan library",
                    onClick = onRefresh,
                    modifier = Modifier.testTag("library_refresh_button")
                )
                Box {
                    PrismIconButton(
                        icon = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Sort media",
                        onClick = { showSortMenu = true },
                        modifier = Modifier.testTag("library_sort_button")
                    )
                    PrismPopupMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        LibrarySortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        color = if (sortOption == option) colors.accent else colors.textPrimary,
                                        fontWeight = if (sortOption == option) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                trailingIcon = if (sortOption == option) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    sortOption = option
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
                PrismIconButton(
                    icon = Icons.Default.FolderOpen,
                    contentDescription = "Open file from storage",
                    onClick = { openDocumentLauncher.launch(arrayOf("video/*", "audio/*")) },
                    containerColor = colors.accentSoft,
                    contentColor = colors.accent,
                    borderColor = colors.accent.copy(alpha = 0.3f),
                    modifier = Modifier.testTag("library_open_file_button")
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PrismSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search videos, audio, or folders...",
                modifier = Modifier.testTag("library_search_input")
            )

            PrismSegmentedControl(
                items = LibraryMediaFilter.entries,
                selectedItem = selectedMediaFilter,
                labelProvider = { it.label },
                onSelect = {
                    selectedMediaFilter = it
                    selectedFolder = "All Folders"
                },
                testTagPrefix = "library_filter"
            )
        }

        if (folders.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                folders.forEach { folder ->
                    PrismChip(
                        label = folder,
                        selected = selectedFolder == folder,
                        onClick = { selectedFolder = folder }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (!hasMediaPermission) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                PrismEmptyState(
                    icon = Icons.Default.VideoLibrary,
                    title = "Media Permission Required",
                    description = "Allow PrismPlay to scan your device videos and audio tracks, or open files manually.",
                    actionLabel = "Grant Permission",
                    onActionClick = onRequestMediaPermission
                )
            }
        } else if (isLoadingMedia && filteredItems.isEmpty() && searchQuery.isBlank()) {
            val shimmerBrush = rememberPrismShimmerBrush()
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("library_loading_state"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = bottomNavClearance + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                userScrollEnabled = false
            ) {
                items(count = 6, key = { "library_skeleton_$it" }) {
                    PrismMediaListRowSkeleton(shimmerBrush = shimmerBrush)
                }
            }
        } else if (filteredItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                PrismEmptyState(
                    icon = Icons.Default.FolderOpen,
                    title = if (searchQuery.isNotBlank()) "No Matching Media" else "Library is Empty",
                    description = if (searchQuery.isNotBlank()) {
                        "Try another search term or switch the active folder filter."
                    } else {
                        "No local media files were found on this device. You can open files directly from storage."
                    },
                    actionLabel = "Open File",
                    onActionClick = { openDocumentLauncher.launch(arrayOf("video/*", "audio/*")) }
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = bottomNavClearance + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = filteredItems,
                    key = { _, item -> item.uri },
                    contentType = { _, item -> if (item.isAudio) "audio_row" else "video_row" }
                ) { index, item ->
                    val isFav = item.uri in favoriteUris
                    var menuOpen by remember(item.uri) { mutableStateOf(false) }

                    val metaParts = listOfNotNull(
                        item.folderName?.takeIf { it.isNotBlank() },
                        item.format.takeIf { it.isNotBlank() },
                        formatFileSize(item.sizeBytes).takeIf { it.isNotBlank() }
                    )

                    PrismMediaListRow(
                        title = item.title,
                        subtitle = metaParts.joinToString(" • "),
                        uriString = item.uri,
                        durationMs = item.durationMs,
                        isStream = false,
                        isAudio = item.isAudio,
                        isFavorite = isFav,
                        onFavoriteClick = { onToggleFavorite(item) },
                        onMoreClick = { menuOpen = true },
                        trailing = {
                            PrismPopupMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Play Now", color = colors.textPrimary) },
                                    leadingIcon = {
                                        Icon(Icons.Default.PlayArrow, null, tint = colors.accent)
                                    },
                                    onClick = {
                                        menuOpen = false
                                        val isFolderFiltered = selectedFolder != "All Folders"
                                        val srcType = if (isFolderFiltered) QueueSourceType.FOLDER else QueueSourceType.LOCAL_LIBRARY
                                        val srcLabel = if (isFolderFiltered) selectedFolder else when (selectedMediaFilter) {
                                            LibraryMediaFilter.ALL -> "Local Library"
                                            LibraryMediaFilter.VIDEOS -> "Local Videos"
                                            LibraryMediaFilter.AUDIO -> "Audio Library"
                                        }
                                        if (onPlayQueue != null) {
                                            onPlayQueue(filteredItems, index, srcType, srcLabel)
                                        } else {
                                            onPlayVideo(item.uri, item.title, filteredItems, index)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Add to Playlist", color = colors.textPrimary) },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, tint = colors.textSecondary)
                                    },
                                    onClick = {
                                        menuOpen = false
                                        playlistTargetMedia = item
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (isFav) "Remove Favorite" else "Add to Favorites",
                                            color = colors.textPrimary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            null,
                                            tint = if (isFav) colors.danger else colors.textSecondary
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        onToggleFavorite(item)
                                    }
                                )
                            }
                        },
                        onClick = {
                            val isFolderFiltered = selectedFolder != "All Folders"
                            val srcType = if (isFolderFiltered) QueueSourceType.FOLDER else QueueSourceType.LOCAL_LIBRARY
                            val srcLabel = if (isFolderFiltered) selectedFolder else when (selectedMediaFilter) {
                                LibraryMediaFilter.ALL -> "Local Library"
                                LibraryMediaFilter.VIDEOS -> "Local Videos"
                                LibraryMediaFilter.AUDIO -> "Audio Library"
                            }
                            if (onPlayQueue != null) {
                                onPlayQueue(filteredItems, index, srcType, srcLabel)
                            } else {
                                onPlayVideo(item.uri, item.title, filteredItems, index)
                            }
                        }
                    )
                }
            }
        }
    }

    playlistTargetMedia?.let { media ->
        AddToPlaylistSheet(
            media = media,
            playlists = playlists,
            onSelectPlaylist = { playlistId ->
                onAddToPlaylist(playlistId, media)
                playlistTargetMedia = null
            },
            onCreatePlaylist = onCreatePlaylist,
            onDismiss = { playlistTargetMedia = null }
        )
    }
}

@Composable
private fun AddToPlaylistSheet(
    media: MediaItemModel,
    playlists: List<PlaylistEntity>,
    onSelectPlaylist: (Long) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    var newPlaylistName by remember { mutableStateOf("") }

    PrismBottomSheet(
        title = "Add to Playlist",
        subtitle = media.title,
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PrismTextField(
                value = newPlaylistName,
                onValueChange = { newPlaylistName = it },
                placeholder = "New playlist name...",
                modifier = Modifier.weight(1f)
            )
            PrismButton(
                text = "Create",
                icon = Icons.Default.Add,
                onClick = {
                    val trimmed = newPlaylistName.trim()
                    if (trimmed.isNotEmpty()) {
                        onCreatePlaylist(trimmed)
                        newPlaylistName = ""
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (playlists.isEmpty()) {
            Text(
                text = "No playlists yet. Create one above to organize your media.",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    PrismCard(
                        shape = RoundedCornerShape(12.dp),
                        containerColor = colors.surfaceSubtle,
                        onClick = { onSelectPlaylist(playlist.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = playlist.name,
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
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

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format("%.1f GB", mb / 1024.0)
    } else {
        String.format("%.1f MB", mb)
    }
}
