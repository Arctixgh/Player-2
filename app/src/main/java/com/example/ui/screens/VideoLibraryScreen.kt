package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FavoriteVideoEntity
import com.example.data.model.MediaItemModel
import com.example.data.model.PlaylistEntity
import com.example.data.model.isAudioMediaRef
import com.example.player.formatDuration
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassMenuItem
import com.example.ui.components.GlassPopupMenu
import com.example.ui.components.GlassSurface
import com.example.ui.components.VideoThumbnailLoader
import com.example.ui.components.VideoThumbnailPreview
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.GlassFillMedium
import com.example.ui.theme.GlassFillSubtle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiquidAccent
import com.example.ui.theme.LiquidAccentBright
import com.example.ui.theme.LiquidAccentSoft
import com.example.ui.theme.LiquidTextMuted
import com.example.ui.theme.LiquidTextPrimary
import com.example.ui.theme.LiquidTextSecondary
import com.example.ui.theme.LocalPrismColors
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismMagenta
import com.example.ui.theme.PrismMint

private enum class LibrarySortOption(val label: String) {
    RECENT("Recent"),
    NAME("Name"),
    DURATION("Duration"),
    SIZE("Size")
}

private enum class LibraryMediaFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    AUDIO("Audio")
}

@Composable
fun VideoLibraryScreen(
    videos: List<MediaItemModel>,
    audioItems: List<MediaItemModel> = emptyList(),
    favorites: List<FavoriteVideoEntity>,
    playlists: List<PlaylistEntity>,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    hasMediaPermission: Boolean = true,
    onRequestMediaPermission: () -> Unit = {},
    onPlayVideo: (uri: String, title: String, queue: List<MediaItemModel>, index: Int) -> Unit,
    onToggleFavorite: (MediaItemModel) -> Unit,
    onAddToPlaylist: (playlistId: Long, video: MediaItemModel) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var mediaFilter by remember { mutableStateOf(LibraryMediaFilter.ALL) }
    var selectedFolder by remember { mutableStateOf("All") }
    var sortOption by remember { mutableStateOf(LibrarySortOption.RECENT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var playlistTargetVideo by remember { mutableStateOf<MediaItemModel?>(null) }

    val favoriteUris = remember(favorites) { favorites.map { it.uri }.toSet() }

    val openSafMediaPicker = rememberLauncherForActivityResult(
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
            val title = uri.lastPathSegment?.substringAfterLast("/") ?: "Selected Media"
            val item = MediaItemModel(
                uri = uri.toString(),
                title = title,
                isStream = false,
                isAudio = isAudioMediaRef(uri.toString(), title)
            )
            onPlayVideo(item.uri, item.title, listOf(item), 0)
        }
    }

    val allMediaItems = remember(videos, audioItems, mediaFilter) {
        when (mediaFilter) {
            LibraryMediaFilter.ALL -> videos + audioItems
            LibraryMediaFilter.VIDEOS -> videos
            LibraryMediaFilter.AUDIO -> audioItems
        }
    }

    val folders = remember(allMediaItems) {
        listOf("All") + allMediaItems.mapNotNull { it.folderName }.distinct().sorted()
    }

    val filteredVideos = remember(allMediaItems, searchQuery, selectedFolder, sortOption) {
        val base = allMediaItems.filter { item ->
            val matchesSearch = searchQuery.isBlank() || item.title.contains(searchQuery, ignoreCase = true)
            val matchesFolder = selectedFolder == "All" || item.folderName == selectedFolder
            matchesSearch && matchesFolder
        }
        when (sortOption) {
            LibrarySortOption.RECENT -> base.sortedByDescending { it.dateAddedSec }
            LibrarySortOption.NAME -> base.sortedBy { it.title.lowercase() }
            LibrarySortOption.DURATION -> base.sortedByDescending { it.durationMs }
            LibrarySortOption.SIZE -> base.sortedByDescending { it.sizeBytes }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("video_library_screen"),
        contentPadding = PaddingValues(
            top = topNavClearance + 14.dp,
            bottom = bottomNavClearance + 24.dp,
            start = 20.dp,
            end = 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // Frosted Library Header Deck
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                fillColor = GlassFillLight,
                accentHighlight = true
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Prism Library",
                            color = LiquidTextPrimary,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = OutfitFontFamily
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "${filteredVideos.size} media files • ${sortOption.label}",
                            color = PrismMint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassSurface(
                            modifier = Modifier
                                .size(46.dp)
                                .clickable {
                                    VideoThumbnailLoader.clearFailures()
                                    if (!hasMediaPermission) onRequestMediaPermission()
                                    onRefresh()
                                }
                                .testTag("refresh_library_button"),
                            shape = CircleShape,
                            fillColor = GlassFillMedium
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh Library",
                                tint = LiquidTextPrimary,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(20.dp)
                            )
                        }

                        Box {
                            GlassSurface(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clickable { showSortMenu = true }
                                    .testTag("sort_library_button"),
                                shape = CircleShape,
                                fillColor = GlassFillMedium
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Sort,
                                    contentDescription = "Sort Library",
                                    tint = LiquidAccentBright,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(20.dp)
                                )
                            }
                            GlassPopupMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                items = LibrarySortOption.entries.map { opt ->
                                    GlassMenuItem(
                                        label = "Sort: ${opt.label}" + if (opt == sortOption) " ✓" else "",
                                        onClick = { sortOption = opt }
                                    )
                                }
                            )
                        }

                        GlassSurface(
                            modifier = Modifier
                                .size(46.dp)
                                .clickable { openSafMediaPicker.launch(arrayOf("video/*", "audio/*")) }
                                .testTag("saf_picker_button"),
                            shape = CircleShape,
                            fillColor = LiquidAccentSoft,
                            accentHighlight = true
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = "Open File",
                                tint = LiquidAccentBright,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Translucent Search Capsule
        item {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input"),
                shape = RoundedCornerShape(18.dp),
                fillColor = GlassFillSubtle,
                accentHighlight = searchQuery.isNotEmpty()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = LiquidAccentBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search videos, lossless audio, or folders...",
                                color = LiquidTextMuted,
                                fontSize = 13.sp,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            textStyle = TextStyle(
                                color = LiquidTextPrimary,
                                fontSize = 14.sp,
                                fontFamily = PlusJakartaFontFamily
                            ),
                            cursorBrush = SolidColor(LiquidAccent),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear Search",
                                tint = LiquidTextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Segmented Media Type Deck
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                fillColor = GlassFillSubtle
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val palette = LocalPrismColors.current
                    LibraryMediaFilter.entries.forEach { filter ->
                        val selected = mediaFilter == filter
                        val count = when (filter) {
                            LibraryMediaFilter.ALL -> videos.size + audioItems.size
                            LibraryMediaFilter.VIDEOS -> videos.size
                            LibraryMediaFilter.AUDIO -> audioItems.size
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .then(
                                    if (selected) {
                                        Modifier
                                            .background(
                                                Brush.linearGradient(
                                                    colors = listOf(
                                                        palette.accent.copy(alpha = if (palette.isDark) 0.28f else 0.18f),
                                                        palette.mint.copy(alpha = if (palette.isDark) 0.20f else 0.14f)
                                                    )
                                                )
                                            )
                                            .border(0.8.dp, GlassBorderTop, RoundedCornerShape(14.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable {
                                    mediaFilter = filter
                                    selectedFolder = "All"
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${filter.label} ($count)",
                                color = if (selected) LiquidTextPrimary else LiquidTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = OutfitFontFamily
                            )
                        }
                    }
                }
            }
        }

        // Folder Crystal Chips
        if (folders.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    folders.forEach { folder ->
                        val selected = selectedFolder == folder
                        GlassSurface(
                            modifier = Modifier.clickable { selectedFolder = folder },
                            shape = CircleShape,
                            fillColor = if (selected) LiquidAccentSoft else GlassFillSubtle,
                            accentHighlight = selected
                        ) {
                            Text(
                                text = folder,
                                color = if (selected) LiquidAccentBright else LiquidTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = PlusJakartaFontFamily,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        // Empty State or Frosted Media Rows
        if (filteredVideos.isEmpty()) {
            item {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    fillColor = GlassFillSubtle
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GlassSurface(
                            modifier = Modifier.size(60.dp),
                            shape = CircleShape,
                            fillColor = LiquidAccentSoft,
                            accentHighlight = true
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoLibrary,
                                contentDescription = null,
                                tint = LiquidAccentBright,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = when {
                                !hasMediaPermission -> "Media Permission Required"
                                videos.isEmpty() && audioItems.isEmpty() -> "No Indexed Media Yet"
                                else -> "No Matching Media"
                            },
                            color = LiquidTextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OutfitFontFamily
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = if (!hasMediaPermission) {
                                "Allow video & audio access so PrismPlay can list your local files and extract thumbnails."
                            } else {
                                "Open any MP4, MKV, MP3, FLAC, WAV, OGG, AAC, or Opus file via system picker."
                            },
                            color = LiquidTextSecondary,
                            fontSize = 13.sp,
                            fontFamily = PlusJakartaFontFamily
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        if (!hasMediaPermission) {
                            GlassButton(
                                text = "Grant Media Access",
                                onClick = onRequestMediaPermission,
                                modifier = Modifier.testTag("grant_media_permission_button")
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        GlassButton(
                            text = "Open Media File",
                            icon = Icons.Default.FolderOpen,
                            onClick = { openSafMediaPicker.launch(arrayOf("video/*", "audio/*")) },
                            isPrimary = hasMediaPermission,
                            modifier = Modifier.testTag("empty_open_file_button")
                        )
                    }
                }
            }
        } else {
            itemsIndexed(filteredVideos, key = { _, v -> v.uri }) { index, video ->
                var showItemMenu by remember { mutableStateOf(false) }
                val isFav = video.uri in favoriteUris
                val sizeMb = if (video.sizeBytes > 0) "${video.sizeBytes / (1024 * 1024)} MB" else ""

                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayVideo(video.uri, video.title, filteredVideos, index) },
                    shape = RoundedCornerShape(20.dp),
                    fillColor = GlassFillSubtle
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(110.dp)
                                .height(66.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(0.6.dp, GlassBorderTop, RoundedCornerShape(14.dp))
                        ) {
                            VideoThumbnailPreview(
                                uri = video.uri,
                                isStream = false,
                                isAudio = video.isAudio,
                                albumId = video.albumId,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (video.durationMs > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(5.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xBA040A12))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = formatDuration(video.durationMs),
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = video.title,
                                color = LiquidTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val metaParts = listOfNotNull(
                                video.resolution ?: if (video.isAudio) (video.format ?: "AUDIO") else null,
                                video.folderName,
                                sizeMb.takeIf { it.isNotEmpty() }
                            )
                            Text(
                                text = metaParts.joinToString(" • "),
                                color = if (video.isAudio) PrismMint else LiquidTextSecondary,
                                fontSize = 11.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { onToggleFavorite(video) },
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (isFav) PrismMagenta else LiquidTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { showItemMenu = true },
                                modifier = Modifier.size(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More Options",
                                    tint = LiquidTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            GlassPopupMenu(
                                expanded = showItemMenu,
                                onDismissRequest = { showItemMenu = false },
                                items = listOf(
                                    GlassMenuItem(
                                        label = "Play Now",
                                        icon = Icons.Default.PlayArrow,
                                        onClick = {
                                            onPlayVideo(video.uri, video.title, filteredVideos, index)
                                        }
                                    ),
                                    GlassMenuItem(
                                        label = if (isFav) "Remove Favorite" else "Add to Favorites",
                                        icon = Icons.Default.Favorite,
                                        onClick = { onToggleFavorite(video) }
                                    ),
                                    GlassMenuItem(
                                        label = "Add to Playlist",
                                        icon = Icons.Default.QueueMusic,
                                        onClick = { playlistTargetVideo = video }
                                    )
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    playlistTargetVideo?.let { video ->
        GlassBottomSheet(onDismissRequest = { playlistTargetVideo = null }) {
            Text(
                text = "Add to Playlist",
                color = LiquidTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily
            )
            Text(
                text = video.title,
                color = LiquidTextSecondary,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (playlists.isEmpty()) {
                Text(
                    text = "No playlists created yet.",
                    color = LiquidTextSecondary,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                GlassButton(
                    text = "Create 'Watch Later' & Add",
                    onClick = {
                        onCreatePlaylist("Watch Later")
                        playlistTargetVideo = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    playlists.forEach { playlist ->
                        GlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddToPlaylist(playlist.id, video)
                                    playlistTargetVideo = null
                                },
                            shape = RoundedCornerShape(14.dp),
                            fillColor = GlassFillMedium
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QueueMusic,
                                    contentDescription = null,
                                    tint = LiquidAccentBright,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = playlist.name,
                                    color = LiquidTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = OutfitFontFamily
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
