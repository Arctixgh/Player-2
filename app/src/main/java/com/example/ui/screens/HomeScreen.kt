package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.example.player.formatDuration
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismEmptyState
import com.example.ui.components.PrismIconButton
import com.example.ui.components.PrismMediaCard
import com.example.ui.components.PrismMediaCardSkeleton
import com.example.ui.components.PrismSectionHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PrismTheme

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
    hasMediaPermission: Boolean,
    onRequestMediaPermission: () -> Unit,
    onToggleTheme: () -> Unit,
    onPlayMedia: (String, String, Long, Boolean, Long) -> Unit,
    onToggleFavorite: (String, String, Long, String, Boolean) -> Unit,
    onNavigateToOnline: () -> Unit,
    onNavigateToIptv: () -> Unit,
    onNavigateToLibrary: () -> Unit,
    onNavigateToPlaylists: () -> Unit,
    onNavigateToSettings: () -> Unit,
    isLoadingMedia: Boolean = false
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors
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
            val title = uri.lastPathSegment?.substringAfterLast("/") ?: "Local Media"
            onPlayMedia(uri.toString(), title, 0L, false, 0L)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("home_screen"),
        contentPadding = PaddingValues(
            top = topNavClearance + 12.dp,
            bottom = bottomNavClearance + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // 1. Responsive Editorial Header (Logo + Brand + Quick File Open + Theme + Settings)
        item {
            HomeScreenHeader(
                isDarkTheme = isDarkTheme,
                onOpenFile = { openDocumentLauncher.launch(arrayOf("video/*", "audio/*")) },
                onToggleTheme = onToggleTheme,
                onNavigateToSettings = onNavigateToSettings
            )
        }

        // 2. Concise Overview Strip (Library, Live TV, Vault, Stream)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val showMediaLoadingPlaceholder = hasMediaPermission &&
                    isLoadingMedia &&
                    localVideos.isEmpty() &&
                    localAudio.isEmpty()
                OverviewMetricCard(
                    title = "Library",
                    value = if (showMediaLoadingPlaceholder) "..." else "${localVideos.size + localAudio.size}",
                    icon = Icons.Default.VideoLibrary,
                    accent = colors.accent,
                    accentSoft = colors.accentSoft,
                    onClick = onNavigateToLibrary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_stat_library")
                )
                OverviewMetricCard(
                    title = "Live TV",
                    value = "IPTV",
                    icon = Icons.Default.LiveTv,
                    accent = colors.secondaryAccent,
                    accentSoft = colors.accentSoft,
                    onClick = onNavigateToIptv,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_stat_iptv")
                )
                OverviewMetricCard(
                    title = "Vault",
                    value = "${favorites.size + history.size}",
                    icon = Icons.Default.Favorite,
                    accent = colors.danger,
                    accentSoft = colors.dangerSoft,
                    onClick = onNavigateToPlaylists,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_stat_vault")
                )
                OverviewMetricCard(
                    title = "Stream",
                    value = "URL",
                    icon = Icons.Default.Public,
                    accent = colors.success,
                    accentSoft = colors.successSoft,
                    onClick = onNavigateToOnline,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_stat_online")
                )
            }
        }

        // 3. Continue Watching (Resume Playback)
        if (continueWatching.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrismSectionHeader(
                        title = "Continue Watching",
                        actionLabel = "History",
                        onActionClick = onNavigateToPlaylists,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = continueWatching.take(10),
                            key = { it.uri },
                            contentType = { "home_resume_card" }
                        ) { entry ->
                            val progress = if (entry.durationMs > 0L) {
                                (entry.lastPositionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            val remaining = (entry.durationMs - entry.lastPositionMs).coerceAtLeast(0L)
                            PrismMediaCard(
                                title = entry.title,
                                subtitle = if (remaining > 0L) "${formatDuration(remaining)} left" else "Resume",
                                uriString = entry.uri,
                                durationMs = entry.durationMs,
                                isStream = entry.isStream,
                                progressFraction = progress,
                                isFavorite = entry.uri in favoriteUris,
                                onFavoriteClick = {
                                    onToggleFavorite(
                                        entry.uri,
                                        entry.title,
                                        entry.durationMs,
                                        "",
                                        entry.isStream
                                    )
                                },
                                onClick = {
                                    onPlayMedia(entry.uri, entry.title, entry.lastPositionMs, entry.isStream, entry.durationMs)
                                },
                                modifier = Modifier.width(232.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. Local Device Media (Videos + Permission Prompt when needed)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PrismSectionHeader(
                    title = "On Your Device",
                    subtitle = if (localVideos.isNotEmpty()) "${localVideos.size} videos available" else null,
                    actionLabel = if (localVideos.isNotEmpty()) "See All" else null,
                    onActionClick = if (localVideos.isNotEmpty()) onNavigateToLibrary else null,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                if (!hasMediaPermission) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PrismEmptyState(
                            icon = Icons.Default.VideoLibrary,
                            title = "Access Device Media",
                            description = "Grant media access to automatically index your local videos and audio files, or open any file directly.",
                            actionLabel = "Grant Access",
                            onActionClick = onRequestMediaPermission
                        )
                    }
                } else if (isLoadingMedia && localVideos.isEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.testTag("home_loading_videos")
                    ) {
                        items(count = 3, key = { "home_skeleton_$it" }) {
                            PrismMediaCardSkeleton(
                                modifier = Modifier.width(216.dp)
                            )
                        }
                    }
                } else if (localVideos.isEmpty()) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PrismEmptyState(
                            icon = Icons.Default.FolderOpen,
                            title = "No Local Videos Found",
                            description = "Open a video or audio file from device storage using the file picker.",
                            actionLabel = "Browse Files",
                            onActionClick = { openDocumentLauncher.launch(arrayOf("video/*", "audio/*")) }
                        )
                    }
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = localVideos.take(12),
                            key = { it.uri },
                            contentType = { "home_video_card" }
                        ) { video ->
                            val subtitle = listOfNotNull(
                                video.folderName?.takeIf { it.isNotBlank() },
                                video.resolution?.takeIf { it.isNotBlank() && it != "HD" }
                            ).joinToString(" • ").ifBlank { video.format }

                            PrismMediaCard(
                                title = video.title,
                                subtitle = subtitle,
                                uriString = video.uri,
                                durationMs = video.durationMs,
                                isStream = false,
                                isAudio = video.isAudio,
                                badgeLabel = video.format.takeIf { it.isNotBlank() },
                                isFavorite = video.uri in favoriteUris,
                                onFavoriteClick = {
                                    onToggleFavorite(
                                        video.uri,
                                        video.title,
                                        video.durationMs,
                                        video.resolution.orEmpty(),
                                        false
                                    )
                                },
                                onClick = {
                                    onPlayMedia(video.uri, video.title, 0L, false, video.durationMs)
                                },
                                modifier = Modifier.width(216.dp)
                            )
                        }
                    }
                }
            }
        }

        // 5. Local Audio Tracks (only when device has audio)
        if (localAudio.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrismSectionHeader(
                        title = "Audio Library",
                        subtitle = "${localAudio.size} tracks",
                        actionLabel = "See All",
                        onActionClick = onNavigateToLibrary,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = localAudio.take(10),
                            key = { it.uri },
                            contentType = { "home_audio_card" }
                        ) { audio ->
                            PrismMediaCard(
                                title = audio.title,
                                subtitle = audio.folderName?.takeIf { it.isNotBlank() } ?: audio.format,
                                uriString = audio.uri,
                                durationMs = audio.durationMs,
                                isStream = false,
                                isAudio = true,
                                badgeLabel = audio.format,
                                isFavorite = audio.uri in favoriteUris,
                                onFavoriteClick = {
                                    onToggleFavorite(
                                        audio.uri,
                                        audio.title,
                                        audio.durationMs,
                                        audio.format,
                                        false
                                    )
                                },
                                onClick = { onPlayMedia(audio.uri, audio.title, 0L, false, audio.durationMs) },
                                modifier = Modifier.width(196.dp)
                            )
                        }
                    }
                }
            }
        }

        // 6. Favorites (only when populated)
        if (favorites.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrismSectionHeader(
                        title = "Favorites",
                        actionLabel = "Vault",
                        onActionClick = onNavigateToPlaylists,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = favorites.take(10),
                            key = { it.uri },
                            contentType = { "home_fav_card" }
                        ) { fav ->
                            PrismMediaCard(
                                title = fav.title,
                                subtitle = if (fav.isStream) "Network Stream" else fav.resolution?.takeIf { it.isNotBlank() } ?: "Saved",
                                uriString = fav.uri,
                                durationMs = fav.durationMs,
                                isStream = fav.isStream,
                                isFavorite = true,
                                onFavoriteClick = {
                                    onToggleFavorite(
                                        fav.uri,
                                        fav.title,
                                        fav.durationMs,
                                        fav.resolution.orEmpty(),
                                        fav.isStream
                                    )
                                },
                                onClick = { onPlayMedia(fav.uri, fav.title, 0L, fav.isStream, fav.durationMs) },
                                modifier = Modifier.width(210.dp)
                            )
                        }
                    }
                }
            }
        }

        // 7. Curated Reference Streams
        if (curatedStreams.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrismSectionHeader(
                        title = "Reference Streams",
                        subtitle = "Test HLS, DASH, and progressive playback",
                        actionLabel = "Custom URL",
                        onActionClick = onNavigateToOnline,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = curatedStreams,
                            key = { it.uri },
                            contentType = { "home_stream_card" }
                        ) { stream ->
                            PrismMediaCard(
                                title = stream.title,
                                subtitle = "${stream.format} • ${stream.resolution ?: "Adaptive"}",
                                uriString = stream.uri,
                                durationMs = stream.durationMs,
                                isStream = true,
                                badgeLabel = stream.format,
                                isFavorite = stream.uri in favoriteUris,
                                onFavoriteClick = {
                                    onToggleFavorite(
                                        stream.uri,
                                        stream.title,
                                        stream.durationMs,
                                        stream.resolution.orEmpty(),
                                        true
                                    )
                                },
                                onClick = { onPlayMedia(stream.uri, stream.title, 0L, true, stream.durationMs) },
                                modifier = Modifier.width(224.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewMetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    accentSoft: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    PrismCard(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = value,
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1
                )
                Text(
                    text = title,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = OutfitFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun HomeScreenHeader(
    isDarkTheme: Boolean,
    onOpenFile: () -> Unit,
    onToggleTheme: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("home_header")
    ) {
        val isCompactWidth = maxWidth < 360.dp || fontScale >= 1.2f
        val stackActionsBelow = maxWidth < 290.dp
        val logoSize = if (isCompactWidth) 36.dp else 40.dp
        val actionSpacing = if (isCompactWidth) 6.dp else 8.dp
        val brandSpacing = if (isCompactWidth) 10.dp else 12.dp

        if (stackActionsBelow) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(brandSpacing)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_app_logo),
                        contentDescription = "PrismPlay Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(logoSize)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PrismPlay",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Local media & network streams",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(actionSpacing, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PrismIconButton(
                        icon = Icons.Default.FolderOpen,
                        contentDescription = "Open local file",
                        onClick = onOpenFile,
                        containerColor = colors.accentSoft,
                        contentColor = colors.accent,
                        borderColor = colors.accent.copy(alpha = 0.3f),
                        modifier = Modifier.testTag("home_open_file_button")
                    )
                    PrismIconButton(
                        icon = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "Switch theme",
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("home_theme_toggle")
                    )
                    PrismIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = "Open Settings",
                        onClick = onNavigateToSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Weighted brand block guarantees action buttons (including Settings) are ALWAYS measured first and never pushed off-screen
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(brandSpacing)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_app_logo),
                        contentDescription = "PrismPlay Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(logoSize)
                            .clip(RoundedCornerShape(11.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PrismPlay",
                            color = colors.textPrimary,
                            style = if (isCompactWidth) {
                                MaterialTheme.typography.titleLarge
                            } else {
                                MaterialTheme.typography.headlineMedium
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Local media & network streams",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(actionSpacing),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PrismIconButton(
                        icon = Icons.Default.FolderOpen,
                        contentDescription = "Open local file",
                        onClick = onOpenFile,
                        containerColor = colors.accentSoft,
                        contentColor = colors.accent,
                        borderColor = colors.accent.copy(alpha = 0.3f),
                        modifier = Modifier.testTag("home_open_file_button")
                    )
                    PrismIconButton(
                        icon = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "Switch theme",
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("home_theme_toggle")
                    )
                    PrismIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = "Open Settings",
                        onClick = onNavigateToSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    )
                }
            }
        }
    }
}

