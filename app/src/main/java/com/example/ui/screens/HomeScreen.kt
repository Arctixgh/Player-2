package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.FavoriteVideoEntity
import com.example.data.model.MediaItemModel
import com.example.data.model.WatchHistoryEntity
import com.example.data.model.isAudioMediaRef
import com.example.player.formatDuration
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.GlassVideoCard
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.GlassFillMedium
import com.example.ui.theme.GlassFillSubtle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiquidAccent
import com.example.ui.theme.LiquidAccentBright
import com.example.ui.theme.LiquidAccentSoft
import com.example.ui.theme.LiquidTextPrimary
import com.example.ui.theme.LiquidTextSecondary
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismMagenta
import com.example.ui.theme.PrismMint

@Composable
fun HomeScreen(
    continueWatching: List<WatchHistoryEntity>,
    history: List<WatchHistoryEntity>,
    localVideos: List<MediaItemModel>,
    localAudio: List<MediaItemModel>,
    favorites: List<FavoriteVideoEntity>,
    curatedStreams: List<MediaItemModel>,
    isDarkTheme: Boolean,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    hasMediaPermission: Boolean = true,
    onRequestMediaPermission: () -> Unit = {},
    onToggleTheme: () -> Unit,
    onPlayMedia: (uri: String, title: String, startPosMs: Long, isStream: Boolean) -> Unit,
    onToggleFavorite: (uri: String, title: String, durationMs: Long, resolution: String?, isStream: Boolean) -> Unit,
    onNavigateToOnline: () -> Unit,
    onNavigateToLibrary: () -> Unit,
    onNavigateToPlaylists: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val favoriteUris = remember(favorites) { favorites.map { it.uri }.toSet() }
    val recentlyAddedLocal = remember(localVideos) {
        localVideos.sortedByDescending { it.dateAddedSec }
    }

    val openMediaPicker = rememberLauncherForActivityResult(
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
            val title = uri.lastPathSegment?.substringAfterLast("/") ?: "Local Media"
            onPlayMedia(uri.toString(), title, 0L, false)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("home_screen"),
        contentPadding = PaddingValues(
            top = topNavClearance + 14.dp,
            bottom = bottomNavClearance + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // 1. PrismPlay Frosted Crystal Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassSurface(
                        modifier = Modifier.size(46.dp),
                        shape = RoundedCornerShape(15.dp),
                        fillColor = GlassFillMedium,
                        accentHighlight = true
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_app_logo),
                            contentDescription = "PrismPlay",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column {
                        Text(
                            text = "PrismPlay",
                            color = LiquidTextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = OutfitFontFamily
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(listOf(LiquidAccent, PrismMint))
                                    )
                            )
                            Text(
                                text = "AURORA PRISM ENGINE",
                                color = LiquidAccentBright,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSurface(
                        modifier = Modifier
                            .size(46.dp)
                            .clickable { onToggleTheme() }
                            .testTag("quick_theme_toggle_button"),
                        shape = CircleShape,
                        fillColor = GlassFillLight
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = if (isDarkTheme) "Switch to Light Theme" else "Switch to Dark Theme",
                            tint = if (isDarkTheme) Color(0xFFFFD166) else LiquidAccentBright,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(20.dp)
                        )
                    }

                    GlassSurface(
                        modifier = Modifier
                            .size(46.dp)
                            .clickable { openMediaPicker.launch(arrayOf("video/*", "audio/*")) }
                            .testTag("quick_open_file_button"),
                        shape = CircleShape,
                        fillColor = GlassFillLight
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = "Open Local File",
                            tint = LiquidTextPrimary,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(20.dp)
                        )
                    }

                    GlassSurface(
                        modifier = Modifier
                            .size(46.dp)
                            .clickable { onNavigateToOnline() }
                            .testTag("quick_online_button"),
                        shape = CircleShape,
                        fillColor = LiquidAccentSoft,
                        accentHighlight = true
                    ) {
                        Icon(
                            imageVector = Icons.Default.Public,
                            contentDescription = "Online Streaming",
                            tint = LiquidAccentBright,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(20.dp)
                        )
                    }
                }
            }
        }

        // 2. Refractive Glass Cinema Stage Card
        item {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clickable { onNavigateToOnline() }
                    .testTag("home_online_banner"),
                shape = RoundedCornerShape(26.dp),
                fillColor = LiquidAccentSoft,
                accentHighlight = true
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(178.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_default_video_thumb_1796633410732),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.56f,
                        modifier = Modifier.fillMaxSize()
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xE0040B14),
                                        Color(0x99071726),
                                        Color(0x4400D4FF)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x3814F195))
                                    .border(0.75.dp, Color(0xAA14F195), CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "PRISM NETWORK STAGE",
                                    color = Color(0xFF14F195),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(listOf(LiquidAccent, PrismMint))
                                    )
                                    .border(1.dp, Color(0xAAFFFFFF), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Open Online Streamer",
                                    tint = Color(0xFF031520),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column {
                            Text(
                                text = "Stream Any Cinema URL",
                                color = Color(0xFFF6FBFF),
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = OutfitFontFamily
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "HLS, DASH, MKV & lossless audio with custom headers and 200% boost",
                                color = Color(0xFFC4DEEE),
                                fontSize = 12.sp,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }

        // 3. Frosted Media Telemetry Bento Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismBentoStatTile(
                    label = "Videos",
                    count = localVideos.size,
                    icon = Icons.Default.VideoLibrary,
                    accentColor = LiquidAccentBright,
                    onClick = onNavigateToLibrary,
                    modifier = Modifier.weight(1f)
                )
                PrismBentoStatTile(
                    label = "Audio",
                    count = localAudio.size,
                    icon = Icons.Default.MusicNote,
                    accentColor = PrismMint,
                    onClick = onNavigateToLibrary,
                    modifier = Modifier.weight(1f)
                )
                PrismBentoStatTile(
                    label = "Favorites",
                    count = favorites.size,
                    icon = Icons.Default.Favorite,
                    accentColor = PrismMagenta,
                    onClick = onNavigateToPlaylists,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 4. Continue Watching Carousel
        if (continueWatching.isNotEmpty()) {
            item {
                HomeSectionHeader(
                    title = "Continue Watching",
                    accentColor = LiquidAccent,
                    actionLabel = "Vault",
                    onAction = onNavigateToPlaylists
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(continueWatching, key = { "cw_${it.uri}" }) { item ->
                        GlassVideoCard(
                            title = item.title,
                            uri = item.uri,
                            durationMs = item.durationMs,
                            isStream = item.isStream,
                            isAudio = isAudioMediaRef(item.uri, item.title),
                            progressPercent = item.progressPercent,
                            resolution = if (item.lastPositionMs > 0) "Resume ${formatDuration(item.lastPositionMs)}" else null,
                            isFavorite = item.uri in favoriteUris,
                            onToggleFavorite = {
                                onToggleFavorite(item.uri, item.title, item.durationMs, null, item.isStream)
                            },
                            onClick = {
                                onPlayMedia(item.uri, item.title, item.lastPositionMs, item.isStream)
                            }
                        )
                    }
                }
            }
        }

        // 5. Recently Played Carousel
        if (history.isNotEmpty()) {
            item {
                HomeSectionHeader(
                    title = "Recently Played",
                    accentColor = PrismMint,
                    actionLabel = "All",
                    onAction = onNavigateToPlaylists
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(history.take(12), key = { "hist_${it.uri}" }) { item ->
                        GlassVideoCard(
                            title = item.title,
                            uri = item.uri,
                            durationMs = item.durationMs,
                            isStream = item.isStream,
                            isAudio = isAudioMediaRef(item.uri, item.title),
                            progressPercent = item.progressPercent,
                            resolution = if (item.isStream) "STREAM" else "LOCAL",
                            isFavorite = item.uri in favoriteUris,
                            onToggleFavorite = {
                                onToggleFavorite(item.uri, item.title, item.durationMs, null, item.isStream)
                            },
                            onClick = {
                                onPlayMedia(item.uri, item.title, item.lastPositionMs, item.isStream)
                            },
                            width = 186.dp,
                            thumbnailHeight = 104.dp
                        )
                    }
                }
            }
        }

        // 6. Local Videos Carousel
        item {
            HomeSectionHeader(
                title = "Local Videos",
                accentColor = LiquidAccentBright,
                actionLabel = if (localVideos.isNotEmpty()) "Browse All" else "Open File",
                onAction = {
                    if (localVideos.isNotEmpty()) onNavigateToLibrary()
                    else openMediaPicker.launch(arrayOf("video/*", "audio/*"))
                }
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (localVideos.isEmpty()) {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    shape = RoundedCornerShape(22.dp),
                    fillColor = GlassFillSubtle
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            GlassSurface(
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(13.dp),
                                fillColor = LiquidAccentSoft,
                                accentHighlight = true
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VideoLibrary,
                                    contentDescription = null,
                                    tint = LiquidAccentBright,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (!hasMediaPermission) "Allow Media Access" else "Open Local Video or Audio",
                                    color = LiquidTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = OutfitFontFamily
                                )
                                Text(
                                    text = if (!hasMediaPermission) {
                                        "Grant library permission to auto-index all device videos, audio & thumbnails"
                                    } else {
                                        "MP4, MKV, E-AC-3, FLAC, WAV, AAC & Opus ready"
                                    },
                                    color = LiquidTextSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 2
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        GlassButton(
                            text = if (!hasMediaPermission) "Allow" else "Browse",
                            onClick = {
                                if (!hasMediaPermission) {
                                    onRequestMediaPermission()
                                } else {
                                    openMediaPicker.launch(arrayOf("video/*", "audio/*"))
                                }
                            },
                            isPrimary = !hasMediaPermission
                        )
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(localVideos.take(15), key = { "loc_${it.uri}" }) { video ->
                        GlassVideoCard(
                            title = video.title,
                            uri = video.uri,
                            durationMs = video.durationMs,
                            isStream = false,
                            resolution = video.resolution,
                            isFavorite = video.uri in favoriteUris,
                            onToggleFavorite = {
                                onToggleFavorite(video.uri, video.title, video.durationMs, video.resolution, false)
                            },
                            onClick = {
                                onPlayMedia(video.uri, video.title, 0L, false)
                            }
                        )
                    }
                }
            }
        }

        // 7. Local Audio Carousel
        if (localAudio.isNotEmpty()) {
            item {
                HomeSectionHeader(
                    title = "Local Audio",
                    accentColor = PrismMint,
                    actionLabel = "Library",
                    onAction = onNavigateToLibrary
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(localAudio.take(15), key = { "aud_${it.uri}" }) { audio ->
                        GlassVideoCard(
                            title = audio.title,
                            uri = audio.uri,
                            durationMs = audio.durationMs,
                            isStream = false,
                            isAudio = true,
                            albumId = audio.albumId,
                            resolution = audio.format ?: audio.folderName ?: "AUDIO",
                            isFavorite = audio.uri in favoriteUris,
                            onToggleFavorite = {
                                onToggleFavorite(audio.uri, audio.title, audio.durationMs, audio.format, false)
                            },
                            onClick = {
                                onPlayMedia(audio.uri, audio.title, 0L, false)
                            },
                            width = 186.dp,
                            thumbnailHeight = 104.dp
                        )
                    }
                }
            }
        }

        // 8. Recently Added Local Videos
        if (recentlyAddedLocal.isNotEmpty()) {
            item {
                HomeSectionHeader(
                    title = "Recently Added",
                    accentColor = LiquidAccent,
                    actionLabel = "Library",
                    onAction = onNavigateToLibrary
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(recentlyAddedLocal.take(12), key = { "new_${it.uri}" }) { video ->
                        GlassVideoCard(
                            title = video.title,
                            uri = video.uri,
                            durationMs = video.durationMs,
                            isStream = false,
                            resolution = video.folderName,
                            isFavorite = video.uri in favoriteUris,
                            onToggleFavorite = {
                                onToggleFavorite(video.uri, video.title, video.durationMs, video.resolution, false)
                            },
                            onClick = {
                                onPlayMedia(video.uri, video.title, 0L, false)
                            },
                            width = 186.dp,
                            thumbnailHeight = 104.dp
                        )
                    }
                }
            }
        }

        // 9. Favorite Videos
        if (favorites.isNotEmpty()) {
            item {
                HomeSectionHeader(
                    title = "Favorite Videos",
                    accentColor = PrismMagenta,
                    actionLabel = "Vault",
                    onAction = onNavigateToPlaylists
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(favorites, key = { "fav_${it.uri}" }) { fav ->
                        GlassVideoCard(
                            title = fav.title,
                            uri = fav.uri,
                            durationMs = fav.durationMs,
                            isStream = fav.isStream,
                            isAudio = isAudioMediaRef(fav.uri, fav.title),
                            resolution = fav.resolution,
                            isFavorite = true,
                            onToggleFavorite = {
                                onToggleFavorite(fav.uri, fav.title, fav.durationMs, fav.resolution, fav.isStream)
                            },
                            onClick = {
                                onPlayMedia(fav.uri, fav.title, 0L, fav.isStream)
                            }
                        )
                    }
                }
            }
        }

        // 10. Curated Test Streams
        item {
            HomeSectionHeader(
                title = "Featured Test Streams",
                accentColor = PrismMint,
                actionLabel = "Online",
                onAction = onNavigateToOnline
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(curatedStreams, key = { "cur_${it.uri}" }) { stream ->
                    GlassVideoCard(
                        title = stream.title,
                        uri = stream.uri,
                        durationMs = stream.durationMs,
                        isStream = true,
                        resolution = "${stream.format} • ${stream.resolution ?: "HD"}",
                        isFavorite = stream.uri in favoriteUris,
                        onToggleFavorite = {
                            onToggleFavorite(stream.uri, stream.title, stream.durationMs, stream.resolution, true)
                        },
                        onClick = {
                            onPlayMedia(stream.uri, stream.title, 0L, true)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PrismBentoStatTile(
    label: String,
    count: Int,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        fillColor = GlassFillSubtle
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = "$count",
                    color = LiquidTextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }
            Text(
                text = label,
                color = LiquidTextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HomeSectionHeader(
    title: String,
    accentColor: Color = LiquidAccent,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(listOf(accentColor, PrismMint))
                    )
            )
            Text(
                text = title,
                color = LiquidTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (actionLabel != null && onAction != null) {
            GlassSurface(
                modifier = Modifier.clickable(onClick = onAction),
                shape = CircleShape,
                fillColor = GlassFillSubtle
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = actionLabel,
                        color = LiquidAccentBright,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                }
            }
        }
    }
}
