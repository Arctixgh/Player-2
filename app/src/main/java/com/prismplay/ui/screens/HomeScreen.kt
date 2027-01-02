package com.prismplay.ui.screens

import androidx.compose.ui.res.vectorResource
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.data.model.FavoriteVideoEntity
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.data.preferences.StartupUiHints
import com.prismplay.player.QueueSourceType
import com.prismplay.player.formatDuration
import com.prismplay.ui.components.LocalThemeRevealController
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismDialog
import com.prismplay.ui.components.PrismEmptyState
import com.prismplay.ui.components.PrismGlassTier
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismMediaCard
import com.prismplay.ui.components.PrismMediaSectionShimmerRow
import com.prismplay.ui.components.PrismSectionHeader
import com.prismplay.ui.components.PrismShimmerBar
import com.prismplay.ui.components.VideoThumbnailPreview
import com.prismplay.ui.components.captureThemeRevealOrigin
import com.prismplay.ui.components.prismGlassBackdropBlur
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.theme.QuickThemeSlot
import com.prismplay.ui.theme.ThemeProvider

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
    onNavigateToHistory: () -> Unit = onNavigateToPlaylists,
    onNavigateToFavorites: () -> Unit = onNavigateToPlaylists,
    onNavigateToVideos: () -> Unit = onNavigateToLibrary,
    onNavigateToAudio: () -> Unit = onNavigateToLibrary,
    selectedColorTheme: PrismColorTheme = if (isDarkTheme) PrismColorTheme.ClassicDark else PrismColorTheme.MinimalWhite,
    userStoreTheme: PrismColorTheme = PrismColorTheme.default,
    isLoadingMedia: Boolean = false,
    isLoadingLibraryData: Boolean = false,
    startupHints: StartupUiHints = StartupUiHints(),
    onPlayFromQueue: ((List<MediaItemModel>, Int, QueueSourceType, String, Long) -> Unit)? = null,
    onDismissContinueWatching: (String) -> Unit = {},
    onRestartContinueWatching: ((WatchHistoryEntity) -> Unit)? = null,
    onClearContinueWatching: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors
    var showClearContinueWatchingDialog by remember { mutableStateOf(false) }
    val favoriteUris = remember(favorites) { favorites.map { it.uri }.toSet() }
    val localVideoUriSet = remember(localVideos, hasMediaPermission, isLoadingMedia) {
        if (hasMediaPermission && !isLoadingMedia && localVideos.isNotEmpty()) {
            localVideos.mapTo(HashSet(localVideos.size)) { it.uri }
        } else {
            emptySet()
        }
    }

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

    val heroBackdropEntry = continueWatching.firstOrNull()
    val listState = rememberLazyListState()
    val statusBarTopInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val reducedMotion = PrismTheme.prefersReducedMotion
    val scrollProgress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 520f).coerceIn(0f, 1f)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed edge-to-edge hero atmospheric backdrop behind status bar, header, and top hero card
        HomeFullBleedHeroBackdrop(
            heroEntry = heroBackdropEntry,
            scrollProgress = scrollProgress,
            reducedMotion = reducedMotion,
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp + statusBarTopInset)
                .align(Alignment.TopCenter)
                .testTag("home_full_bleed_hero_backdrop")
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_screen"),
            contentPadding = PaddingValues(
                top = statusBarTopInset + topNavClearance + 16.dp,
                bottom = bottomNavClearance + 40.dp
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
        // 1. Responsive Editorial Header (Logo + Brand + Quick File Open + Theme + Settings)
        item(key = "home_header", contentType = "home_header") {
            HomeScreenHeader(
                isDarkTheme = isDarkTheme,
                selectedColorTheme = selectedColorTheme,
                userStoreTheme = userStoreTheme,
                onOpenFile = { openDocumentLauncher.launch(arrayOf("video/*", "audio/*")) },
                onToggleTheme = onToggleTheme,
                onNavigateToSettings = onNavigateToSettings
            )
        }

        // 2. Concise Overview Strip (Library, Live TV, Vault, Stream)
        item(key = "home_overview_strip", contentType = "home_overview_strip") {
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
                val showVaultLoadingPlaceholder = isLoadingLibraryData &&
                    favorites.isEmpty() &&
                    history.isEmpty()
                OverviewMetricCard(
                    title = "Library",
                    value = "${localVideos.size + localAudio.size}",
                    isLoadingValue = showMediaLoadingPlaceholder,
                    icon = ImageVector.vectorResource(R.drawable.ic_m_video_library),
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
                    icon = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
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
                    isLoadingValue = showVaultLoadingPlaceholder,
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
                    icon = ImageVector.vectorResource(R.drawable.ic_m_public),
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
        val showContinueWatchingShimmer = continueWatching.isEmpty() &&
            isLoadingLibraryData &&
            startupHints.continueWatchingCount > 0
        if (continueWatching.isNotEmpty() || showContinueWatchingShimmer) {
            item(key = "home_continue_watching", contentType = "home_continue_watching") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Continue Watching",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (continueWatching.isNotEmpty()) {
                                Text(
                                    text = if (continueWatching.size == 1) "1 in progress" else "${continueWatching.size} in progress",
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (continueWatching.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (onClearContinueWatching != null) {
                                    TextButton(
                                        onClick = { showClearContinueWatchingDialog = true },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .semantics {
                                                contentDescription = "Clear all Continue Watching items"
                                            }
                                            .testTag("home_cw_clear_all_button")
                                    ) {
                                        Text(
                                            text = "Clear all",
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = onNavigateToHistory,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "History",
                                        color = colors.accent,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    if (showContinueWatchingShimmer) {
                        PrismMediaSectionShimmerRow(
                            cardWidth = 228.dp,
                            count = startupHints.continueWatchingCount.coerceIn(1, 3),
                            keyPrefix = "home_cw_shimmer",
                            modifier = Modifier.testTag("home_loading_continue_watching")
                        )
                    } else {
                        val heroEntry = continueWatching.first()
                        val heroMissing = !heroEntry.isStream &&
                            localVideoUriSet.isNotEmpty() &&
                            heroEntry.uri.startsWith("content://media/external/video/") &&
                            heroEntry.uri !in localVideoUriSet
                        val remainingEntries = remember(continueWatching) {
                            continueWatching.drop(1).take(9)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ResumeLastHeroCard(
                                entry = heroEntry,
                                isFavorite = heroEntry.uri in favoriteUris,
                                isMissing = heroMissing,
                                onResume = {
                                    launchContinueWatchingEntry(
                                        entry = heroEntry,
                                        startPositionMs = heroEntry.lastPositionMs,
                                        onPlayMedia = onPlayMedia,
                                        onPlayFromQueue = onPlayFromQueue
                                    )
                                },
                                onRestart = {
                                    if (onRestartContinueWatching != null) {
                                        onRestartContinueWatching(heroEntry)
                                    } else {
                                        launchContinueWatchingEntry(
                                            entry = heroEntry,
                                            startPositionMs = 0L,
                                            onPlayMedia = onPlayMedia,
                                            onPlayFromQueue = onPlayFromQueue
                                        )
                                    }
                                },
                                onDismiss = { onDismissContinueWatching(heroEntry.uri) },
                                onToggleFavorite = {
                                    onToggleFavorite(
                                        heroEntry.uri,
                                        heroEntry.title,
                                        heroEntry.durationMs,
                                        "",
                                        heroEntry.isStream
                                    )
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )

                            if (remainingEntries.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.testTag("home_continue_watching_row")
                                ) {
                                    itemsIndexed(
                                        items = remainingEntries,
                                        key = { _, entry -> entry.uri },
                                        contentType = { _, _ -> "home_resume_card" }
                                    ) { idx, entry ->
                                        val entryMissing = !entry.isStream &&
                                            localVideoUriSet.isNotEmpty() &&
                                            entry.uri.startsWith("content://media/external/video/") &&
                                            entry.uri !in localVideoUriSet
                                        ContinueWatchingQueueCard(
                                            entry = entry,
                                            index = idx,
                                            isFavorite = entry.uri in favoriteUris,
                                            isMissing = entryMissing,
                                            onResume = {
                                                launchContinueWatchingEntry(
                                                    entry = entry,
                                                    startPositionMs = entry.lastPositionMs,
                                                    onPlayMedia = onPlayMedia,
                                                    onPlayFromQueue = onPlayFromQueue
                                                )
                                            },
                                            onRestart = {
                                                if (onRestartContinueWatching != null) {
                                                    onRestartContinueWatching(entry)
                                                } else {
                                                    launchContinueWatchingEntry(
                                                        entry = entry,
                                                        startPositionMs = 0L,
                                                        onPlayMedia = onPlayMedia,
                                                        onPlayFromQueue = onPlayFromQueue
                                                    )
                                                }
                                            },
                                            onDismiss = { onDismissContinueWatching(entry.uri) },
                                            onToggleFavorite = {
                                                onToggleFavorite(
                                                    entry.uri,
                                                    entry.title,
                                                    entry.durationMs,
                                                    "",
                                                    entry.isStream
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Local Device Media (Videos + Permission Prompt when needed)
        item(key = "home_local_videos", contentType = "home_local_videos") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PrismSectionHeader(
                    title = "On Your Device",
                    subtitle = if (localVideos.isNotEmpty()) "${localVideos.size} videos available" else null,
                    actionLabel = if (localVideos.isNotEmpty()) "See All" else null,
                    onActionClick = if (localVideos.isNotEmpty()) onNavigateToVideos else null,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                if (!hasMediaPermission) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PrismEmptyState(
                            icon = ImageVector.vectorResource(R.drawable.ic_m_video_library),
                            title = "Access Device Media",
                            description = "Grant media access to automatically index your local videos and audio files, or open any file directly.",
                            actionLabel = "Grant Access",
                            onActionClick = onRequestMediaPermission
                        )
                    }
                } else if (isLoadingMedia && localVideos.isEmpty()) {
                    PrismMediaSectionShimmerRow(
                        cardWidth = 216.dp,
                        count = 3,
                        keyPrefix = "home_skeleton",
                        modifier = Modifier.testTag("home_loading_videos")
                    )
                } else if (localVideos.isEmpty()) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PrismEmptyState(
                            icon = ImageVector.vectorResource(R.drawable.ic_m_folder_open),
                            title = "No Local Videos Found",
                            description = "Open a video or audio file from device storage using the file picker.",
                            actionLabel = "Browse Files",
                            onActionClick = { openDocumentLauncher.launch(arrayOf("video/*", "audio/*")) }
                        )
                    }
                } else {
                    val homeVideos = remember(localVideos) { localVideos.take(12) }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = homeVideos,
                            key = { _, video -> video.uri },
                            contentType = { _, _ -> "home_video_card" }
                        ) { idx, video ->
                            val subtitle = remember(video.folderName, video.resolution, video.format) {
                                listOfNotNull(
                                    video.folderName?.takeIf { it.isNotBlank() },
                                    video.resolution?.takeIf { it.isNotBlank() && it != "HD" }
                                ).joinToString(" • ").ifBlank { video.format }
                            }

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
                                    if (onPlayFromQueue != null) {
                                        onPlayFromQueue(
                                            homeVideos,
                                            idx,
                                            QueueSourceType.LOCAL_LIBRARY,
                                            "On Your Device",
                                            0L
                                        )
                                    } else {
                                        onPlayMedia(video.uri, video.title, 0L, false, video.durationMs)
                                    }
                                },
                                modifier = Modifier.width(216.dp)
                            )
                        }
                    }
                }
            }
        }

        // 5. Local Audio Tracks (only when device has audio or expected audio from startup hints)
        val showAudioShimmer = localAudio.isEmpty() &&
            hasMediaPermission &&
            isLoadingMedia &&
            startupHints.localAudioCount > 0
        if (localAudio.isNotEmpty() || showAudioShimmer) {
            item(key = "home_audio_library", contentType = "home_audio_library") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrismSectionHeader(
                        title = "Audio Library",
                        subtitle = if (localAudio.isNotEmpty()) "${localAudio.size} tracks" else null,
                        actionLabel = if (localAudio.isNotEmpty()) "See All" else null,
                        onActionClick = if (localAudio.isNotEmpty()) onNavigateToAudio else null,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    if (showAudioShimmer) {
                        PrismMediaSectionShimmerRow(
                            cardWidth = 196.dp,
                            count = startupHints.localAudioCount.coerceIn(1, 3),
                            keyPrefix = "home_audio_shimmer",
                            modifier = Modifier.testTag("home_loading_audio")
                        )
                    } else {
                        val homeAudio = remember(localAudio) { localAudio.take(10) }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = homeAudio,
                                key = { _, audio -> audio.uri },
                                contentType = { _, _ -> "home_audio_card" }
                            ) { idx, audio ->
                                val subtitle = remember(audio.folderName, audio.format) {
                                    audio.folderName?.takeIf { it.isNotBlank() } ?: audio.format
                                }
                                PrismMediaCard(
                                    title = audio.title,
                                    subtitle = subtitle,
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
                                    onClick = {
                                        if (onPlayFromQueue != null) {
                                            onPlayFromQueue(
                                                homeAudio,
                                                idx,
                                                QueueSourceType.LOCAL_LIBRARY,
                                                "Audio Library",
                                                0L
                                            )
                                        } else {
                                            onPlayMedia(audio.uri, audio.title, 0L, false, audio.durationMs)
                                        }
                                    },
                                    modifier = Modifier.width(196.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Favorites (only when populated or expected from startup hints)
        val showFavoritesShimmer = favorites.isEmpty() &&
            isLoadingLibraryData &&
            startupHints.favoritesCount > 0
        if (favorites.isNotEmpty() || showFavoritesShimmer) {
            item(key = "home_favorites", contentType = "home_favorites") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrismSectionHeader(
                        title = "Favorites",
                        actionLabel = if (favorites.isNotEmpty()) "Vault" else null,
                        onActionClick = if (favorites.isNotEmpty()) onNavigateToFavorites else null,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    if (showFavoritesShimmer) {
                        PrismMediaSectionShimmerRow(
                            cardWidth = 210.dp,
                            count = startupHints.favoritesCount.coerceIn(1, 3),
                            keyPrefix = "home_fav_shimmer",
                            modifier = Modifier.testTag("home_loading_favorites")
                        )
                    } else {
                        val homeFavorites = remember(favorites) { favorites.take(10) }
                        val homeFavQueue = remember(homeFavorites) {
                            homeFavorites.filter { !it.isStream }.map { fav ->
                                MediaItemModel(
                                    uri = fav.uri,
                                    title = fav.title,
                                    durationMs = fav.durationMs,
                                    resolution = fav.resolution,
                                    isStream = false
                                )
                            }
                        }
                        val homeFavIndexByUri = remember(homeFavQueue) {
                            homeFavQueue.withIndex().associate { it.value.uri to it.index }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = homeFavorites,
                                key = { it.uri },
                                contentType = { "home_fav_card" }
                            ) { fav ->
                                val subtitle = remember(fav.isStream, fav.resolution) {
                                    if (fav.isStream) "Network Stream" else fav.resolution?.takeIf { it.isNotBlank() } ?: "Saved"
                                }
                                PrismMediaCard(
                                    title = fav.title,
                                    subtitle = subtitle,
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
                                    onClick = {
                                        if (fav.isStream || onPlayFromQueue == null) {
                                            onPlayMedia(fav.uri, fav.title, 0L, fav.isStream, fav.durationMs)
                                        } else {
                                            val idx = homeFavIndexByUri[fav.uri] ?: 0
                                            onPlayFromQueue(
                                                homeFavQueue,
                                                idx,
                                                QueueSourceType.FAVORITES,
                                                "Favorites",
                                                0L
                                            )
                                        }
                                    },
                                    modifier = Modifier.width(210.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7. Curated Reference Streams
        if (curatedStreams.isNotEmpty()) {
            item(key = "home_reference_streams", contentType = "home_reference_streams") {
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
                            val subtitle = remember(stream.format, stream.resolution) {
                                "${stream.format} • ${stream.resolution ?: "Adaptive"}"
                            }
                            PrismMediaCard(
                                title = stream.title,
                                subtitle = subtitle,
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
                                onClick = {
                                    onPlayMedia(stream.uri, stream.title, 0L, true, stream.durationMs)
                                },
                                modifier = Modifier.width(224.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showClearContinueWatchingDialog && continueWatching.isNotEmpty() && onClearContinueWatching != null) {
        val count = continueWatching.size
        PrismDialog(onDismissRequest = { showClearContinueWatchingDialog = false }) {
            Text(
                text = "Clear Continue Watching?",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (count == 1) {
                    "This in-progress item will be removed from Continue Watching. Your watch history will be kept."
                } else {
                    "All $count in-progress items will be removed from Continue Watching. Your watch history will be kept."
                },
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
                    onClick = { showClearContinueWatchingDialog = false },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_cw_clear_cancel_button")
                )
                PrismButton(
                    text = "Clear All",
                    style = PrismButtonStyle.DESTRUCTIVE,
                    onClick = {
                        showClearContinueWatchingDialog = false
                        onClearContinueWatching()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_cw_clear_confirm_button")
                )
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
    modifier: Modifier = Modifier,
    isLoadingValue: Boolean = false
) {
    val colors = PrismTheme.colors
    PrismCard(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        glassTier = PrismGlassTier.SUBTLE,
        ambientGlowColor = accent,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (isLoadingValue) {
                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .fillMaxWidth(0.55f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        PrismShimmerBar(
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp)
                        )
                    }
                } else {
                    Text(
                        text = value,
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1
                    )
                }
                Text(
                    text = title,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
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
    modifier: Modifier = Modifier,
    selectedColorTheme: PrismColorTheme = if (isDarkTheme) PrismColorTheme.ClassicDark else PrismColorTheme.MinimalWhite,
    userStoreTheme: PrismColorTheme = PrismColorTheme.default
) {
    val colors = PrismTheme.colors
    val revealController = LocalThemeRevealController.current
    val fontScale = LocalDensity.current.fontScale
    val activeSlot = ThemeProvider.quickSlotForTheme(selectedColorTheme)
    val themeToggleIcon = when (activeSlot) {
        QuickThemeSlot.LIGHT -> ImageVector.vectorResource(R.drawable.ic_m_light_mode)
        QuickThemeSlot.DARK -> ImageVector.vectorResource(R.drawable.ic_m_dark_mode)
        QuickThemeSlot.CUSTOM -> ImageVector.vectorResource(R.drawable.ic_m_palette)
    }
    val themeToggleDescription = when (activeSlot) {
        QuickThemeSlot.LIGHT -> "Theme: Light. Switch to Classic Dark"
        QuickThemeSlot.DARK -> "Theme: Classic Dark. Switch to ${userStoreTheme.label}"
        QuickThemeSlot.CUSTOM -> "Theme: ${selectedColorTheme.label}. Switch to Light"
    }
    val isCustomSlot = activeSlot == QuickThemeSlot.CUSTOM

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("home_header")
    ) {
        val isCompactWidth = maxWidth < 360.dp || fontScale >= 1.2f
        val stackActionsBelow = maxWidth < 290.dp
        val logoSize = if (isCompactWidth) 36.dp else 40.dp
        val actionSpacing = if (isCompactWidth) 4.dp else 8.dp
        val brandSpacing = if (isCompactWidth) 8.dp else 12.dp

        if (stackActionsBelow) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                            .clip(RoundedCornerShape(12.dp))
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
                        icon = ImageVector.vectorResource(R.drawable.ic_m_folder_open),
                        contentDescription = "Open local file",
                        onClick = onOpenFile,
                        containerColor = colors.accentSoft,
                        contentColor = colors.accent,
                        borderColor = colors.accent.copy(alpha = 0.35f),
                        glassTier = PrismGlassTier.ELEVATED,
                        modifier = Modifier.testTag("home_open_file_button")
                    )
                    PrismIconButton(
                        icon = themeToggleIcon,
                        contentDescription = themeToggleDescription,
                        onClick = onToggleTheme,
                        containerColor = if (isCustomSlot) colors.accentSoft else colors.surfaceElevated,
                        contentColor = if (isCustomSlot) colors.accent else colors.textPrimary,
                        borderColor = if (isCustomSlot) colors.accent.copy(alpha = 0.38f) else colors.borderSubtle,
                        glassTier = PrismGlassTier.ELEVATED,
                        modifier = Modifier
                            .captureThemeRevealOrigin(revealController)
                            .testTag("home_theme_toggle")
                    )
                    PrismIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = "Open Settings",
                        onClick = onNavigateToSettings,
                        containerColor = colors.surfaceElevated,
                        glassTier = PrismGlassTier.ELEVATED,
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
                            .clip(RoundedCornerShape(12.dp))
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
                        icon = ImageVector.vectorResource(R.drawable.ic_m_folder_open),
                        contentDescription = "Open local file",
                        onClick = onOpenFile,
                        containerColor = colors.accentSoft,
                        contentColor = colors.accent,
                        borderColor = colors.accent.copy(alpha = 0.35f),
                        glassTier = PrismGlassTier.ELEVATED,
                        modifier = Modifier.testTag("home_open_file_button")
                    )
                    PrismIconButton(
                        icon = themeToggleIcon,
                        contentDescription = themeToggleDescription,
                        onClick = onToggleTheme,
                        containerColor = if (isCustomSlot) colors.accentSoft else colors.surfaceElevated,
                        contentColor = if (isCustomSlot) colors.accent else colors.textPrimary,
                        borderColor = if (isCustomSlot) colors.accent.copy(alpha = 0.38f) else colors.borderSubtle,
                        glassTier = PrismGlassTier.ELEVATED,
                        modifier = Modifier
                            .captureThemeRevealOrigin(revealController)
                            .testTag("home_theme_toggle")
                    )
                    PrismIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = "Open Settings",
                        onClick = onNavigateToSettings,
                        containerColor = colors.surfaceElevated,
                        glassTier = PrismGlassTier.ELEVATED,
                        modifier = Modifier.testTag("home_settings_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeFullBleedHeroBackdrop(
    heroEntry: WatchHistoryEntity?,
    scrollProgress: Float,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val isDark = colors.isDark
    val isGlassy = visualStyle == PrismVisualStyle.GLASSY

    Box(
        modifier = modifier.graphicsLayer {
            alpha = (1f - scrollProgress * 0.72f).coerceIn(0f, 1f)
            if (!reducedMotion) {
                translationY = -scrollProgress * 64.dp.toPx()
            }
        }
    ) {
        if (heroEntry != null) {
            VideoThumbnailPreview(
                uriString = heroEntry.uri,
                isStream = heroEntry.isStream,
                isAudio = false,
                title = heroEntry.title,
                contentDescription = null,
                showMonogramBadge = false,
                modifier = Modifier
                    .fillMaxSize()
                    .prismGlassBackdropBlur(radius = if (isGlassy) 26.dp else 18.dp)
                    .graphicsLayer {
                        alpha = when {
                            visualStyle == PrismVisualStyle.NEO_BRUTALISM -> if (isDark) 0.16f else 0.10f
                            isDark -> if (isGlassy) 0.46f else 0.30f
                            else -> if (isGlassy) 0.24f else 0.16f
                        }
                    }
            )
        } else {
            // Signature full-bleed prism aurora wash when no resume media is queued
            val primaryGlow = colors.accent.copy(alpha = if (isDark) (if (isGlassy) 0.30f else 0.18f) else (if (isGlassy) 0.22f else 0.12f))
            val secondaryGlow = colors.secondaryAccent.copy(alpha = if (isDark) (if (isGlassy) 0.24f else 0.14f) else (if (isGlassy) 0.16f else 0.10f))
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .prismGlassBackdropBlur(radius = 36.dp)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(primaryGlow, Color.Transparent),
                                center = Offset(size.width * 0.24f, size.height * 0.16f),
                                radius = size.width * 0.85f
                            ),
                            radius = size.width * 0.85f,
                            center = Offset(size.width * 0.24f, size.height * 0.16f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(secondaryGlow, Color.Transparent),
                                center = Offset(size.width * 0.82f, size.height * 0.28f),
                                radius = size.width * 0.72f
                            ),
                            radius = size.width * 0.72f,
                            center = Offset(size.width * 0.82f, size.height * 0.28f)
                        )
                    }
            )
        }

        // Seamless vertical fade from subtle status-bar contrast veil into app background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to colors.background.copy(alpha = if (isDark) 0.42f else 0.56f),
                        0.28f to Color.Transparent,
                        0.68f to colors.background.copy(alpha = if (isDark) 0.58f else 0.68f),
                        1f to colors.background
                    )
                )
        )
    }
}
