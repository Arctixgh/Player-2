package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FavoriteVideoEntity
import com.example.data.model.MediaItemModel
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistItemEntity
import com.example.data.model.WatchHistoryEntity
import com.example.data.model.isAudioMediaRef
import com.example.player.formatDuration
import com.example.ui.components.GlassBottomSheet
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassDialog
import com.example.ui.components.GlassSurface
import com.example.ui.components.VideoThumbnailPreview
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.GlassFillMedium
import com.example.ui.theme.GlassFillSubtle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiquidAccent
import com.example.ui.theme.LiquidAccentBright
import com.example.ui.theme.LiquidAccentSoft
import com.example.ui.theme.LiquidCoral
import com.example.ui.theme.LiquidTextMuted
import com.example.ui.theme.LiquidTextPrimary
import com.example.ui.theme.LiquidTextSecondary
import com.example.ui.theme.LocalPrismColors
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismMagenta
import com.example.ui.theme.PrismMint
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalFoundationApi::class)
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
    onAddToPlaylist: (playlistId: Long, uri: String, title: String, durationMs: Long) -> Unit,
    onRemovePlaylistItem: (Long) -> Unit,
    onPlayMedia: (uri: String, title: String, startPosMs: Long, isStream: Boolean, queue: List<MediaItemModel>?, index: Int) -> Unit,
    onToggleFavorite: (uri: String, title: String, durationMs: Long, resolution: String?, isStream: Boolean) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearAllHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current

    var activeTab by remember { mutableIntStateOf(0) } // 0: Playlists, 1: Favorites, 2: History
    var selectedPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showAddItemsSheet by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    fun copyUrl(uri: String) {
        clipboard.setText(AnnotatedString(uri))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        Toast.makeText(context, "URL copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    if (selectedPlaylist != null) {
        val currentPlaylist = playlists.firstOrNull { it.id == selectedPlaylist!!.id } ?: selectedPlaylist!!
        val items by getPlaylistItems(currentPlaylist.id).collectAsState(initial = emptyList())
        val queueModels = remember(items) {
            items.map { item ->
                MediaItemModel(
                    uri = item.uri,
                    title = item.title,
                    durationMs = item.durationMs,
                    isStream = item.uri.startsWith("http://") || item.uri.startsWith("https://")
                )
            }
        }

        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding()
                .testTag("playlist_detail_screen"),
            contentPadding = PaddingValues(
                top = topNavClearance + 14.dp,
                bottom = bottomNavClearance + 24.dp,
                start = 20.dp,
                end = 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    fillColor = GlassFillLight,
                    accentHighlight = true
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            GlassSurface(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clickable { selectedPlaylist = null },
                                shape = CircleShape,
                                fillColor = GlassFillMedium
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to Playlists",
                                    tint = LiquidTextPrimary,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = currentPlaylist.name,
                                    color = LiquidTextPrimary,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = OutfitFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${items.size} items in queue",
                                    color = PrismMint,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                        }

                        GlassSurface(
                            modifier = Modifier
                                .size(44.dp)
                                .clickable { showAddItemsSheet = true },
                            shape = CircleShape,
                            fillColor = LiquidAccentSoft,
                            accentHighlight = true
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlaylistAdd,
                                contentDescription = "Add Videos",
                                tint = LiquidAccentBright,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(20.dp)
                            )
                        }
                    }
                }
            }

            if (items.isNotEmpty()) {
                item {
                    GlassButton(
                        text = "Play Queue (${items.size})",
                        icon = Icons.Default.PlayArrow,
                        onClick = {
                            val first = queueModels.first()
                            onPlayMedia(first.uri, first.title, 0L, first.isStream, queueModels, 0)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                itemsIndexed(items, key = { _, it -> it.id }) { index, entry ->
                    val model = queueModels[index]
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPlayMedia(model.uri, model.title, 0L, model.isStream, queueModels, index)
                            },
                        shape = RoundedCornerShape(18.dp),
                        fillColor = GlassFillSubtle
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 74.dp, height = 46.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .border(0.6.dp, GlassBorderTop, RoundedCornerShape(11.dp))
                            ) {
                                VideoThumbnailPreview(
                                    uri = model.uri,
                                    isStream = model.isStream,
                                    isAudio = isAudioMediaRef(model.uri, model.title),
                                    showFallbackBadge = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xB805101B))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = String.format("%02d", index + 1),
                                        color = Color(0xFF7BF2FF),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    color = LiquidTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = OutfitFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (entry.durationMs > 0) {
                                    Text(
                                        text = formatDuration(entry.durationMs),
                                        color = LiquidTextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            }
                            IconButton(onClick = { onRemovePlaylistItem(entry.id) }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Remove Item",
                                    tint = LiquidCoral,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        fillColor = GlassFillSubtle
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "This playlist is empty",
                                color = LiquidTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Add local files or online streams for continuous queue playback.",
                                color = LiquidTextSecondary,
                                fontSize = 12.sp,
                                fontFamily = PlusJakartaFontFamily
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            GlassButton(
                                text = "Add Media",
                                icon = Icons.Default.Add,
                                onClick = { showAddItemsSheet = true }
                            )
                        }
                    }
                }
            }
        }

        if (showAddItemsSheet) {
            val allCandidates = remember(localVideos, curatedStreams) { localVideos + curatedStreams }
            GlassBottomSheet(onDismissRequest = { showAddItemsSheet = false }) {
                Text(
                    text = "Add Media to ${currentPlaylist.name}",
                    color = LiquidTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = OutfitFontFamily
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(allCandidates, key = { "cand_${it.uri}" }) { candidate ->
                        GlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddToPlaylist(
                                        currentPlaylist.id,
                                        candidate.uri,
                                        candidate.title,
                                        candidate.durationMs
                                    )
                                },
                            shape = RoundedCornerShape(14.dp),
                            fillColor = GlassFillMedium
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
                                        text = candidate.title,
                                        color = LiquidTextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (candidate.isStream) "Stream • ${candidate.format}" else "Local Media",
                                        color = LiquidTextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Add",
                                    tint = PrismMint
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // Main Prism Vault View: Playlists, Favorites, Watch History
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("playlists_screen"),
        contentPadding = PaddingValues(
            top = topNavClearance + 14.dp,
            bottom = bottomNavClearance + 24.dp,
            start = 20.dp,
            end = 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Media Vault",
                        color = LiquidTextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = OutfitFontFamily
                    )
                    Text(
                        text = "Playlists, pinned favorites & playback history",
                        color = LiquidTextSecondary,
                        fontSize = 12.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                }

                if (activeTab == 0) {
                    GlassSurface(
                        modifier = Modifier
                            .size(46.dp)
                            .clickable { showCreateDialog = true }
                            .testTag("create_playlist_button"),
                        shape = CircleShape,
                        fillColor = LiquidAccentSoft,
                        accentHighlight = true
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Create Playlist",
                            tint = LiquidAccentBright,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(22.dp)
                        )
                    }
                }
            }
        }

        // Prism Segmented Switcher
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
                    listOf(
                        Triple(0, "Playlists (${playlists.size})", Icons.Default.QueueMusic),
                        Triple(1, "Favorites (${favorites.size})", Icons.Default.Favorite),
                        Triple(2, "History (${history.size})", Icons.Default.History)
                    ).forEach { (tabIdx, label, icon) ->
                        val selected = activeTab == tabIdx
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
                                    } else Modifier
                                )
                                .clickable { activeTab = tabIdx }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) LiquidAccentBright else LiquidTextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = label,
                                    color = if (selected) LiquidTextPrimary else LiquidTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontFamily = OutfitFontFamily,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        when (activeTab) {
            0 -> {
                if (playlists.isEmpty()) {
                    item {
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            fillColor = GlassFillSubtle
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(26.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(LiquidAccentSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QueueMusic,
                                        contentDescription = null,
                                        tint = LiquidAccentBright,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Create Your First Playlist",
                                    color = LiquidTextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = OutfitFontFamily
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Queue local files and network streams for continuous playback.",
                                    color = LiquidTextSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = PlusJakartaFontFamily
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                GlassButton(
                                    text = "New Playlist",
                                    icon = Icons.Default.Add,
                                    onClick = { showCreateDialog = true }
                                )
                            }
                        }
                    }
                } else {
                    items(playlists, key = { "pl_${it.id}" }) { pl ->
                        GlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPlaylist = pl },
                            shape = RoundedCornerShape(20.dp),
                            fillColor = GlassFillSubtle
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlassSurface(
                                    modifier = Modifier.size(44.dp),
                                    shape = RoundedCornerShape(13.dp),
                                    fillColor = LiquidAccentSoft,
                                    accentHighlight = true
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QueueMusic,
                                        contentDescription = null,
                                        tint = LiquidAccentBright,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        color = LiquidTextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = OutfitFontFamily
                                    )
                                    Text(
                                        text = "Tap to open & queue media",
                                        color = LiquidTextSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = PlusJakartaFontFamily
                                    )
                                }
                                IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete Playlist",
                                        tint = LiquidCoral,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                if (favorites.isEmpty()) {
                    item {
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            fillColor = GlassFillSubtle
                        ) {
                            Text(
                                text = "No favorite items yet. Tap the heart on any card to pin it here.",
                                color = LiquidTextSecondary,
                                fontSize = 13.sp,
                                fontFamily = PlusJakartaFontFamily,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(favorites, key = { "fav_${it.uri}" }) { fav ->
                        GlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onPlayMedia(fav.uri, fav.title, 0L, fav.isStream, null, -1)
                                },
                            shape = RoundedCornerShape(18.dp),
                            fillColor = GlassFillSubtle
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 74.dp, height = 46.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .border(0.6.dp, GlassBorderTop, RoundedCornerShape(11.dp))
                                ) {
                                    VideoThumbnailPreview(
                                        uri = fav.uri,
                                        isStream = fav.isStream,
                                        isAudio = isAudioMediaRef(fav.uri, fav.title),
                                        showFallbackBadge = false,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fav.title,
                                        color = LiquidTextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (fav.isStream) "Stream" else "Local Media",
                                        color = LiquidTextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onToggleFavorite(fav.uri, fav.title, fav.durationMs, fav.resolution, fav.isStream)
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Remove Favorite",
                                        tint = LiquidTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                if (history.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            GlassButton(
                                text = "Clear History",
                                onClick = onClearAllHistory,
                                isPrimary = false
                            )
                        }
                    }
                    items(history, key = { "h_${it.uri}" }) { item ->
                        GlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        onPlayMedia(item.uri, item.title, item.lastPositionMs, item.isStream, null, -1)
                                    },
                                    onLongClick = if (item.isStream) {
                                        { copyUrl(item.uri) }
                                    } else null
                                ),
                            shape = RoundedCornerShape(18.dp),
                            fillColor = GlassFillSubtle
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 74.dp, height = 46.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .border(0.6.dp, GlassBorderTop, RoundedCornerShape(11.dp))
                                ) {
                                    VideoThumbnailPreview(
                                        uri = item.uri,
                                        isStream = item.isStream,
                                        isAudio = isAudioMediaRef(item.uri, item.title),
                                        showFallbackBadge = false,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = LiquidTextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Resume ${formatDuration(item.lastPositionMs)} / ${formatDuration(item.durationMs)}",
                                        color = PrismMint,
                                        fontSize = 11.sp,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                                if (item.isStream) {
                                    IconButton(
                                        onClick = { copyUrl(item.uri) },
                                        modifier = Modifier.testTag("copy_history_url_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copy URL",
                                            tint = LiquidAccentBright,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteHistoryItem(item.uri) }) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete History Item",
                                        tint = LiquidCoral,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item {
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            fillColor = GlassFillSubtle
                        ) {
                            Text(
                                text = "Watch history is empty.",
                                color = LiquidTextSecondary,
                                fontSize = 13.sp,
                                fontFamily = PlusJakartaFontFamily,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        GlassDialog(onDismissRequest = { showCreateDialog = false }) {
            Text(
                text = "Create Playlist",
                color = LiquidTextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily
            )
            Spacer(modifier = Modifier.height(12.dp))
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                fillColor = GlassFillSubtle
            ) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    if (newPlaylistName.isEmpty()) {
                        Text(
                            text = "Playlist name (e.g. Prism Cinema)",
                            color = LiquidTextMuted,
                            fontSize = 14.sp
                        )
                    }
                    BasicTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        textStyle = TextStyle(
                            color = LiquidTextPrimary,
                            fontSize = 14.sp,
                            fontFamily = OutfitFontFamily
                        ),
                        cursorBrush = SolidColor(LiquidAccent),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    text = "Cancel",
                    isPrimary = false,
                    onClick = { showCreateDialog = false },
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = "Create",
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            onCreatePlaylist(newPlaylistName)
                            newPlaylistName = ""
                            showCreateDialog = false
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
