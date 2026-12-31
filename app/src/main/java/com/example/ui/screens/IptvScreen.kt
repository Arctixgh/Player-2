package com.example.ui.screens

import androidx.compose.ui.res.vectorResource
import com.example.R
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.IptvChannelEntity
import com.example.data.model.IptvChannelSort
import com.example.data.model.IptvEpgProgramEntity
import com.example.data.model.IptvPlaylistEntity
import com.example.data.model.IptvSourceType
import com.example.data.model.IptvViewMode
import com.example.data.model.detectedLanguage
import com.example.iptv.IptvController
import com.example.iptv.IptvLanguageDetector
import com.example.iptv.IptvXmltvParser
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismChip
import com.example.ui.components.PrismEmptyState
import com.example.ui.components.PrismIconButton
import com.example.ui.components.PrismIptvChannelGridCardSkeleton
import com.example.ui.components.PrismIptvChannelListSkeleton
import com.example.ui.components.PrismSearchField
import com.example.ui.components.PrismSegmentedControl
import com.example.ui.components.PrismShimmerBar
import com.example.ui.components.rememberPrismShimmerBrush
import com.example.ui.components.styledBorderStroke
import com.example.ui.components.styledSurfaceColor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrismTheme
import java.util.Locale

private enum class IptvPrimaryView(val label: String) {
    CHANNELS("Live TV"),
    GUIDE("EPG Guide"),
    PLAYLISTS("Sources")
}

private const val MAX_INLINE_CATEGORY_CHIPS = 14
private const val ASYNC_CHANNEL_THRESHOLD = 400

private data class IndexedIptvChannel(
    val channel: IptvChannelEntity,
    val detectedLanguage: String,
    val lowerName: String,
    val lowerGroup: String,
    val lowerLanguage: String
)

private data class ScopedChannelIndex(
    val scopedChannels: List<IptvChannelEntity> = emptyList(),
    val indexedChannels: List<IndexedIptvChannel> = emptyList(),
    val categories: List<Map.Entry<String, Int>> = emptyList(),
    val languages: List<Map.Entry<String, Int>> = emptyList(),
    val isIndexing: Boolean = false
)

private data class ChannelDisplayState(
    val filteredChannels: List<IptvChannelEntity> = emptyList(),
    val groupedChannels: List<Map.Entry<String, List<IptvChannelEntity>>> = emptyList(),
    val isProcessing: Boolean = false
)

private fun buildScopedChannelIndex(
    allChannels: List<IptvChannelEntity>,
    selectedPlaylistId: Long?
): ScopedChannelIndex {
    val scoped = if (selectedPlaylistId == null) {
        allChannels
    } else {
        allChannels.filter { it.playlistId == selectedPlaylistId }
    }
    if (scoped.isEmpty()) {
        return ScopedChannelIndex()
    }

    val indexed = ArrayList<IndexedIptvChannel>(scoped.size)
    val categoryCounts = HashMap<String, Int>(64)
    val languageCounts = HashMap<String, Int>(32)

    for (ch in scoped) {
        val lang = ch.detectedLanguage()
        indexed.add(
            IndexedIptvChannel(
                channel = ch,
                detectedLanguage = lang,
                lowerName = ch.name.lowercase(Locale.US),
                lowerGroup = ch.groupTitle.lowercase(Locale.US),
                lowerLanguage = lang.lowercase(Locale.US)
            )
        )
        categoryCounts[ch.groupTitle] = (categoryCounts[ch.groupTitle] ?: 0) + 1
        languageCounts[lang] = (languageCounts[lang] ?: 0) + 1
    }

    val sortedCategories = categoryCounts.entries
        .sortedBy { it.key.lowercase(Locale.US) }
    val sortedLanguages = languageCounts.entries
        .sortedWith(
            compareByDescending<Map.Entry<String, Int>> { it.value }
                .thenBy { it.key.lowercase(Locale.US) }
        )

    return ScopedChannelIndex(
        scopedChannels = scoped,
        indexedChannels = indexed,
        categories = sortedCategories,
        languages = sortedLanguages,
        isIndexing = false
    )
}

private fun computeChannelDisplayState(
    indexedChannels: List<IndexedIptvChannel>,
    favorites: List<com.example.data.model.IptvFavoriteEntity>,
    favoriteUrls: Set<String>,
    favoritesOnly: Boolean,
    selectedCategory: String?,
    selectedLanguage: String?,
    searchQuery: String,
    sortMode: IptvChannelSort,
    selectedPlaylistId: Long?
): ChannelDisplayState {
    val baseList: List<IndexedIptvChannel> = if (favoritesOnly) {
        val matchedFromScope = indexedChannels.filter { it.channel.streamUrl in favoriteUrls }
        if (selectedPlaylistId == null && favorites.isNotEmpty()) {
            val presentUrls = HashSet<String>(matchedFromScope.size * 2)
            for (item in matchedFromScope) {
                presentUrls.add(item.channel.streamUrl)
            }
            val combined = ArrayList<IndexedIptvChannel>(matchedFromScope.size + favorites.size)
            combined.addAll(matchedFromScope)
            for (fav in favorites) {
                if (fav.streamUrl !in presentUrls) {
                    val entity = IptvChannelEntity(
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
                    val lang = entity.detectedLanguage()
                    combined.add(
                        IndexedIptvChannel(
                            channel = entity,
                            detectedLanguage = lang,
                            lowerName = entity.name.lowercase(Locale.US),
                            lowerGroup = entity.groupTitle.lowercase(Locale.US),
                            lowerLanguage = lang.lowercase(Locale.US)
                        )
                    )
                }
            }
            combined
        } else {
            matchedFromScope
        }
    } else {
        indexedChannels
    }

    val q = searchQuery.trim().lowercase(Locale.US)
    val hasQuery = q.isNotEmpty()
    val filtered = ArrayList<IndexedIptvChannel>(baseList.size)
    for (item in baseList) {
        val ch = item.channel
        if (selectedCategory != null && ch.groupTitle != selectedCategory) continue
        if (selectedLanguage != null && item.detectedLanguage != selectedLanguage) continue
        if (hasQuery) {
            val matches = item.lowerName.contains(q) ||
                item.lowerGroup.contains(q) ||
                item.lowerLanguage.contains(q) ||
                (ch.country?.lowercase(Locale.US)?.contains(q) == true) ||
                (ch.language?.lowercase(Locale.US)?.contains(q) == true) ||
                (ch.tvgId?.lowercase(Locale.US)?.contains(q) == true)
            if (!matches) continue
        }
        filtered.add(item)
    }

    when (sortMode) {
        IptvChannelSort.DEFAULT -> {
            return ChannelDisplayState(
                filteredChannels = filtered.map { it.channel },
                groupedChannels = emptyList(),
                isProcessing = false
            )
        }
        IptvChannelSort.NAME_ASC -> {
            filtered.sortWith(compareBy { it.lowerName })
            return ChannelDisplayState(
                filteredChannels = filtered.map { it.channel },
                groupedChannels = emptyList(),
                isProcessing = false
            )
        }
        IptvChannelSort.NAME_DESC -> {
            filtered.sortWith(compareByDescending { it.lowerName })
            return ChannelDisplayState(
                filteredChannels = filtered.map { it.channel },
                groupedChannels = emptyList(),
                isProcessing = false
            )
        }
        IptvChannelSort.CATEGORY -> {
            filtered.sortWith(compareBy<IndexedIptvChannel> { it.lowerGroup }.thenBy { it.lowerName })
            val flat = ArrayList<IptvChannelEntity>(filtered.size)
            val groups = LinkedHashMap<String, ArrayList<IptvChannelEntity>>()
            for (item in filtered) {
                flat.add(item.channel)
                groups.getOrPut(item.channel.groupTitle) { ArrayList() }.add(item.channel)
            }
            return ChannelDisplayState(
                filteredChannels = flat,
                groupedChannels = groups.entries.toList(),
                isProcessing = false
            )
        }
        IptvChannelSort.LANGUAGE -> {
            filtered.sortWith(
                compareBy<IndexedIptvChannel> {
                    if (it.detectedLanguage == IptvLanguageDetector.OTHER) "zzz_other" else it.lowerLanguage
                }.thenBy { it.lowerName }
            )
            val flat = ArrayList<IptvChannelEntity>(filtered.size)
            val groups = LinkedHashMap<String, ArrayList<IptvChannelEntity>>()
            for (item in filtered) {
                flat.add(item.channel)
                groups.getOrPut(item.detectedLanguage) { ArrayList() }.add(item.channel)
            }
            return ChannelDisplayState(
                filteredChannels = flat,
                groupedChannels = groups.entries.toList(),
                isProcessing = false
            )
        }
    }
}

@Composable
fun IptvScreen(
    controller: IptvController,
    topNavClearance: Dp,
    bottomNavClearance: Dp
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors
    val isInitialDataLoading by controller.isInitialDataLoading.collectAsState()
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
    val scanProgress by controller.scanProgress.collectAsState()
    val lastScanReport by controller.lastScanReport.collectAsState()
    val quarantinedChannels by controller.quarantinedChannels.collectAsState()
    val showColdStartShimmer = isInitialDataLoading &&
        playlists.isEmpty() &&
        allChannels.isEmpty() &&
        favorites.isEmpty()

    var activeView by rememberSaveable { mutableStateOf(IptvPrimaryView.CHANNELS) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedLanguage by rememberSaveable { mutableStateOf<String?>(null) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var sortMode by rememberSaveable { mutableStateOf(IptvChannelSort.DEFAULT) }
    var viewMode by rememberSaveable { mutableStateOf(IptvViewMode.COMPACT) }

    var showAddDialog by remember { mutableStateOf(false) }
    var showPlaylistSwitcher by remember { mutableStateOf(false) }
    var showCategorySheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var detailPlaylist by remember { mutableStateOf<IptvPlaylistEntity?>(null) }
    var renamePlaylist by remember { mutableStateOf<IptvPlaylistEntity?>(null) }
    var updateLinkPlaylist by remember { mutableStateOf<IptvPlaylistEntity?>(null) }
    var deletePlaylistTarget by remember { mutableStateOf<IptvPlaylistEntity?>(null) }
    var epgConfigPlaylist by remember { mutableStateOf<IptvPlaylistEntity?>(null) }
    var detailChannel by remember { mutableStateOf<IptvChannelEntity?>(null) }
    var showZapperHub by remember { mutableStateOf(false) }

    val exportM3uLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            controller.exportM3uLinksToUri(context, uri) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importM3uLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            controller.importM3uLinksFromUri(context, uri) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val hasRemoteM3uLinks = remember(playlists) {
        playlists.any { it.sourceType == IptvSourceType.REMOTE_URL }
    }
    val favoritePlaylists = remember(playlists) { playlists.filter { it.isFavorite } }
    val regularPlaylists = remember(playlists) { playlists.filter { !it.isFavorite } }
    val playlistsById = remember(playlists) { playlists.associateBy { it.id } }

    val favoriteUrls = remember(favorites) { favorites.map { it.streamUrl }.toSet() }
    val favoritePlaylistIdByUrl = remember(favorites) {
        favorites.associate { it.streamUrl to it.playlistId }
    }
    val activePlaylist = remember(playlists, selectedPlaylistId) {
        playlists.firstOrNull { it.id == selectedPlaylistId }
    }

    val channelIndex by produceState(
        initialValue = if (allChannels.size <= ASYNC_CHANNEL_THRESHOLD) {
            buildScopedChannelIndex(allChannels, selectedPlaylistId)
        } else {
            ScopedChannelIndex(isIndexing = true)
        },
        key1 = allChannels,
        key2 = selectedPlaylistId
    ) {
        if (allChannels.size <= ASYNC_CHANNEL_THRESHOLD) {
            value = buildScopedChannelIndex(allChannels, selectedPlaylistId)
        } else {
            value = value.copy(isIndexing = true)
            value = withContext(Dispatchers.Default) {
                buildScopedChannelIndex(allChannels, selectedPlaylistId)
            }
        }
    }

    val scopedChannels = channelIndex.scopedChannels
    val categories = channelIndex.categories
    val languages = channelIndex.languages

    val displayState by produceState(
        initialValue = if (channelIndex.indexedChannels.size <= ASYNC_CHANNEL_THRESHOLD) {
            computeChannelDisplayState(
                indexedChannels = channelIndex.indexedChannels,
                favorites = favorites,
                favoriteUrls = favoriteUrls,
                favoritesOnly = favoritesOnly,
                selectedCategory = selectedCategory,
                selectedLanguage = selectedLanguage,
                searchQuery = searchQuery,
                sortMode = sortMode,
                selectedPlaylistId = selectedPlaylistId
            )
        } else {
            ChannelDisplayState(isProcessing = true)
        },
        key1 = channelIndex,
        key2 = Triple(favorites, favoritesOnly, selectedPlaylistId),
        key3 = Triple(selectedCategory, selectedLanguage, searchQuery to sortMode)
    ) {
        if (channelIndex.isIndexing) {
            value = value.copy(isProcessing = true)
            return@produceState
        }
        if (channelIndex.indexedChannels.size <= ASYNC_CHANNEL_THRESHOLD) {
            value = computeChannelDisplayState(
                indexedChannels = channelIndex.indexedChannels,
                favorites = favorites,
                favoriteUrls = favoriteUrls,
                favoritesOnly = favoritesOnly,
                selectedCategory = selectedCategory,
                selectedLanguage = selectedLanguage,
                searchQuery = searchQuery,
                sortMode = sortMode,
                selectedPlaylistId = selectedPlaylistId
            )
        } else {
            value = value.copy(isProcessing = true)
            value = withContext(Dispatchers.Default) {
                computeChannelDisplayState(
                    indexedChannels = channelIndex.indexedChannels,
                    favorites = favorites,
                    favoriteUrls = favoriteUrls,
                    favoritesOnly = favoritesOnly,
                    selectedCategory = selectedCategory,
                    selectedLanguage = selectedLanguage,
                    searchQuery = searchQuery,
                    sortMode = sortMode,
                    selectedPlaylistId = selectedPlaylistId
                )
            }
        }
    }

    val filteredChannels = displayState.filteredChannels
    val groupedChannels = displayState.groupedChannels
    val isSortingChannels = channelIndex.isIndexing || displayState.isProcessing

    val epgByTvgId by controller.epgByTvgId.collectAsState()
    val nowMs = remember(epgPrograms, activeView) { System.currentTimeMillis() }
    val linkedEpgPlaylists = remember(playlists) { playlists.filter { !it.epgUrl.isNullOrBlank() } }
    val failingEpgPlaylist = remember(linkedEpgPlaylists) {
        linkedEpgPlaylists.firstOrNull { !it.epgLastError.isNullOrBlank() }
    }
    val guideChannels = remember(scopedChannels, epgByTvgId, nowMs, activeView) {
        if (activeView != IptvPrimaryView.GUIDE) {
            emptyList()
        } else {
            scopedChannels.mapNotNull { ch ->
                val key = ch.tvgId?.trim()?.lowercase(Locale.US) ?: return@mapNotNull null
                val progs = epgByTvgId[key] ?: return@mapNotNull null
                val nowNext = IptvXmltvParser.resolveNowAndNext(progs, nowMs)
                if (nowNext.current != null || nowNext.next != null) {
                    ch to nowNext
                } else null
            }
        }
    }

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
                bottom = bottomNavClearance + 40.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Broadcast Command Deck Header
            item(key = "iptv_compact_header") {
                IptvCommandDeckHeader(
                    playlists = playlists,
                    activePlaylist = activePlaylist,
                    totalChannelCount = scopedChannels.size,
                    categoryCount = categories.size,
                    favoriteCount = favorites.size,
                    epgProgramCount = epgPrograms.size,
                    favoritesOnly = favoritesOnly,
                    isBusy = isBusy,
                    onOpenPlaylistSwitcher = { showPlaylistSwitcher = true },
                    onRefresh = {
                        if (activePlaylist != null) {
                            controller.refreshPlaylist(activePlaylist.id)
                        } else if (playlists.isNotEmpty()) {
                            controller.refreshAllPlaylists()
                        }
                    },
                    onManagePlaylists = { activeView = IptvPrimaryView.PLAYLISTS },
                    onToggleFavoritesFilter = {
                        activeView = IptvPrimaryView.CHANNELS
                        favoritesOnly = !favoritesOnly
                    },
                    onOpenCategoriesSheet = {
                        if (categories.isNotEmpty()) {
                            activeView = IptvPrimaryView.CHANNELS
                            showCategorySheet = true
                        }
                    },
                    onOpenGuideView = { activeView = IptvPrimaryView.GUIDE },
                    onAddPlaylist = {
                        controller.clearFeedback()
                        showAddDialog = true
                    }
                )
            }

            // 2. Inline Telemetry / Status / Error Banner
            item(key = "iptv_feedback_strip") {
                AnimatedVisibility(
                    visible = isBusy || !statusMessage.isNullOrBlank() || !errorMessage.isNullOrBlank(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    val progressFraction = scanProgress?.let { p ->
                        if (p.total > 0) p.scanned.toFloat() / p.total.toFloat() else null
                    }
                    IptvFeedbackStrip(
                        isBusy = isBusy,
                        busyLabel = busyLabel,
                        statusMessage = statusMessage,
                        errorMessage = errorMessage,
                        onDismiss = { controller.clearFeedback() },
                        progressFraction = progressFraction,
                        onCancel = if (scanProgress != null) {
                            { controller.cancelActiveScan() }
                        } else {
                            null
                        }
                    )
                }
            }

            if (lastScanReport != null) {
                item(key = "iptv_scan_report") {
                    lastScanReport?.let { report ->
                        IptvScanReportCard(
                            report = report,
                            onDismiss = { controller.dismissScanReport() },
                            onRestoreQuarantined = if (report.autoEjected && report.ejectedCount > 0) {
                                { controller.restoreQuarantinedForReport(report) }
                            } else {
                                null
                            }
                        )
                    }
                }
            }

            // 3. 3-Segment Broadcast Deck Mode Switcher
            if (playlists.isNotEmpty() || favorites.isNotEmpty()) {
                item(key = "iptv_view_switcher") {
                    PrismSegmentedControl(
                        items = IptvPrimaryView.entries,
                        selectedItem = activeView,
                        labelProvider = { tab ->
                            when (tab) {
                                IptvPrimaryView.CHANNELS -> "Live TV (${scopedChannels.size})"
                                IptvPrimaryView.GUIDE -> "EPG Guide"
                                IptvPrimaryView.PLAYLISTS -> "Sources (${playlists.size})"
                            }
                        },
                        onSelect = { activeView = it },
                        testTagPrefix = "iptv_tab"
                    )
                }
            }

            when (activeView) {
                IptvPrimaryView.CHANNELS -> {
                    if (showColdStartShimmer) {
                        item(key = "iptv_initial_shimmer") {
                            IptvDeckChannelShimmerPlaceholder(
                                viewMode = viewMode,
                                gridColumns = gridColumns,
                                includeToolbarShimmer = true,
                                modifier = Modifier.testTag("iptv_loading_shimmer")
                            )
                        }
                    } else if (playlists.isEmpty() && favorites.isEmpty()) {
                        item(key = "iptv_empty_landing") {
                            IptvOnboardingHeroDeck(
                                onAddPlaylist = {
                                    controller.clearFeedback()
                                    showAddDialog = true
                                },
                                onImportM3uLinks = {
                                    controller.clearFeedback()
                                    importM3uLinksLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
                            )
                        }
                    } else {
                        // Adaptive Quick-Access Strip (Resume Last, Recently Tuned, Favorites)
                        if (
                            (recentChannels.isNotEmpty() || favorites.isNotEmpty()) &&
                            searchQuery.isBlank()
                        ) {
                            item(key = "iptv_quick_access_strip") {
                                IptvQuickAccessStrip(
                                    recentChannels = recentChannels,
                                    favorites = favorites,
                                    favoriteUrls = favoriteUrls,
                                    epgByTvgId = epgByTvgId,
                                    nowMs = nowMs,
                                    onPlayItem = { item ->
                                        controller.playSavedChannel(
                                            streamUrl = item.streamUrl,
                                            name = item.name,
                                            playlistId = item.playlistId,
                                            channelKey = item.channelKey,
                                            logoUrl = item.logoUrl,
                                            groupTitle = item.groupTitle,
                                            tvgId = item.tvgId,
                                            country = item.country,
                                            language = item.language,
                                            drmLicenseType = item.drmLicenseType,
                                            drmLicenseKey = item.drmLicenseKey
                                        )
                                    },
                                    onClearRecent = { controller.clearRecentChannels() }
                                )
                            }
                        }

                        // Integrated Filter, Search, Category Matrix, Language Filter, Sort & View Mode Console
                        item(key = "iptv_browser_toolbar") {
                            IptvFilterAndSearchConsole(
                                searchQuery = searchQuery,
                                onSearchQueryChange = { searchQuery = it },
                                favoritesOnly = favoritesOnly,
                                favoriteCount = favorites.size,
                                onToggleFavoritesOnly = { favoritesOnly = !favoritesOnly },
                                categories = categories,
                                totalScopedChannels = scopedChannels.size,
                                selectedCategory = selectedCategory,
                                onSelectCategory = { selectedCategory = it },
                                onOpenCategorySheet = { showCategorySheet = true },
                                languages = languages,
                                selectedLanguage = selectedLanguage,
                                onSelectLanguage = { selectedLanguage = it },
                                onOpenLanguageSheet = { showLanguageSheet = true },
                                sortMode = sortMode,
                                showSortMenu = showSortMenu,
                                onToggleSortMenu = { showSortMenu = it },
                                onSelectSortMode = {
                                    sortMode = it
                                    showSortMenu = false
                                },
                                viewMode = viewMode,
                                onToggleViewMode = {
                                    viewMode = if (viewMode == IptvViewMode.COMPACT) {
                                        IptvViewMode.GRID
                                    } else {
                                        IptvViewMode.COMPACT
                                    }
                                },
                                onOpenZapperHub = { showZapperHub = true }
                            )
                        }

                        // Background sort / language indexing progress indicator + channel shimmers for large playlists
                        if (isSortingChannels) {
                            item(key = "iptv_sorting_indicator") {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    color = colors.accent,
                                    trackColor = colors.surfaceContainer
                                )
                            }
                            if (filteredChannels.isEmpty()) {
                                item(key = "iptv_sorting_shimmer") {
                                    IptvDeckChannelShimmerPlaceholder(
                                        viewMode = viewMode,
                                        gridColumns = gridColumns,
                                        includeToolbarShimmer = false,
                                        modifier = Modifier.testTag("iptv_sorting_shimmer")
                                    )
                                }
                            }
                        }

                        // Channel Results or Empty State
                        if (filteredChannels.isEmpty() && !isSortingChannels) {
                            item(key = "iptv_channels_empty_match") {
                                val emptyTitle = when {
                                    favoritesOnly && favorites.isEmpty() -> "No Favorite Channels Saved"
                                    favoritesOnly -> "No Matching Favorites"
                                    else -> "No Matching Channels"
                                }
                                val emptyDesc = when {
                                    favoritesOnly && favorites.isEmpty() ->
                                        "Tap the heart icon on any live channel card to pin it to your Favorites deck. Favorites persist even when playlists refresh."
                                    else ->
                                        "No channels matched your active search, category, or language filter. Try another query or reset filters."
                                }
                                PrismEmptyState(
                                    icon = if (favoritesOnly) Icons.Default.FavoriteBorder else ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                    title = emptyTitle,
                                    description = emptyDesc,
                                    actionLabel = if (searchQuery.isNotBlank() || selectedCategory != null || selectedLanguage != null || favoritesOnly) {
                                        "Reset Filters"
                                    } else null,
                                    onActionClick = {
                                        searchQuery = ""
                                        selectedCategory = null
                                        selectedLanguage = null
                                        favoritesOnly = false
                                    }
                                )
                            }
                        } else if ((sortMode == IptvChannelSort.CATEGORY && selectedCategory == null) ||
                            (sortMode == IptvChannelSort.LANGUAGE && selectedLanguage == null)) {
                            groupedChannels.forEachIndexed { groupIndex, (groupTitle, groupItems) ->
                                item(key = "${sortMode.name}_header_${groupIndex}_${groupTitle.hashCode()}") {
                                    IptvCategoryHeading(
                                        title = if (sortMode == IptvChannelSort.LANGUAGE) "Language: $groupTitle" else groupTitle,
                                        count = groupItems.size
                                    )
                                }
                                renderChannelCollection(
                                    channels = groupItems,
                                    viewMode = viewMode,
                                    gridColumns = gridColumns,
                                    favoriteUrls = favoriteUrls,
                                    favoritePlaylistIdByUrl = favoritePlaylistIdByUrl,
                                    playlistsById = playlistsById,
                                    epgByTvgId = epgByTvgId,
                                    nowMs = nowMs,
                                    keyPrefix = "grp_${groupIndex}_${groupTitle.hashCode()}",
                                    onPlay = { ch -> controller.playChannel(ch, filteredChannels) },
                                    onToggleFavorite = { ch -> controller.toggleFavorite(ch) },
                                    onShowDetails = { ch -> detailChannel = ch }
                                )
                            }
                        } else if (filteredChannels.isNotEmpty()) {
                            item(key = "active_channels_heading") {
                                val headingTitle = when {
                                    favoritesOnly && selectedCategory != null -> "Favorites • $selectedCategory"
                                    favoritesOnly && selectedLanguage != null -> "Favorites • $selectedLanguage"
                                    favoritesOnly -> "Pinned Favorite Channels"
                                    selectedCategory != null && selectedLanguage != null -> "$selectedCategory • $selectedLanguage"
                                    selectedCategory != null -> selectedCategory.orEmpty()
                                    selectedLanguage != null -> "Language: $selectedLanguage"
                                    activePlaylist != null -> "${activePlaylist.name} • Channels"
                                    else -> "All Live Channels"
                                }
                                val headingSub = if (searchQuery.isNotBlank()) {
                                    "Matching \"$searchQuery\" • Sorted by ${sortMode.label}"
                                } else {
                                    "Sorted by ${sortMode.label}"
                                }
                                IptvCategoryHeading(
                                    title = headingTitle,
                                    count = filteredChannels.size,
                                    subtitle = headingSub
                                )
                            }
                            renderChannelCollection(
                                channels = filteredChannels,
                                viewMode = viewMode,
                                gridColumns = gridColumns,
                                favoriteUrls = favoriteUrls,
                                favoritePlaylistIdByUrl = favoritePlaylistIdByUrl,
                                playlistsById = playlistsById,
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
                    val isCombinedMode = activePlaylist == null
                    val targetPlaylist = activePlaylist
                        ?: failingEpgPlaylist
                        ?: linkedEpgPlaylists.firstOrNull()
                        ?: playlists.firstOrNull()
                    if (targetPlaylist == null) {
                        item(key = "guide_no_playlist") {
                            PrismEmptyState(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                                title = "XMLTV Live Program Guide",
                                description = "Add an IPTV playlist first, then link an optional XMLTV (.xml or .xml.gz) feed to see live On-Air progress and Up-Next broadcast schedules.",
                                actionLabel = "Add IPTV Source",
                                onActionClick = {
                                    controller.clearFeedback()
                                    showAddDialog = true
                                }
                            )
                        }
                    } else {
                        val hasAnyEpgUrl = if (isCombinedMode) {
                            linkedEpgPlaylists.isNotEmpty()
                        } else {
                            !targetPlaylist.epgUrl.isNullOrBlank()
                        }

                        item(key = "guide_config_bar") {
                            IptvEpgCommandCard(
                                targetPlaylist = targetPlaylist,
                                combinedEpgPlaylists = if (isCombinedMode) linkedEpgPlaylists else null,
                                matchedChannelCount = guideChannels.size,
                                isBusy = isBusy,
                                onConfigureEpg = { epgConfigPlaylist = targetPlaylist },
                                onSyncEpg = {
                                    if (isCombinedMode) {
                                        controller.refreshAllEpgFeeds()
                                    } else {
                                        controller.refreshEpg(targetPlaylist.id)
                                    }
                                }
                            )
                        }

                        if (guideChannels.isEmpty()) {
                            item(key = "guide_empty_matches") {
                                PrismEmptyState(
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                                    title = if (!hasAnyEpgUrl) "No XMLTV Guide Linked" else "No Active Program Schedules",
                                    description = if (!hasAnyEpgUrl) {
                                        "Link an optional XMLTV URL matching your channels' tvg-id attributes to unlock live On-Air progress bars and Up-Next schedules."
                                    } else {
                                        "Tap Sync Guide to fetch the latest XMLTV schedules or verify that your playlist channels include matching tvg-id tags."
                                    },
                                    actionLabel = if (!hasAnyEpgUrl) "Link XMLTV URL" else "Sync Guide Now",
                                    onActionClick = {
                                        if (!hasAnyEpgUrl) {
                                            epgConfigPlaylist = targetPlaylist
                                        } else if (isCombinedMode) {
                                            controller.refreshAllEpgFeeds()
                                        } else {
                                            controller.refreshEpg(targetPlaylist.id)
                                        }
                                    }
                                )
                            }
                        } else {
                            item(key = "guide_section_heading") {
                                IptvCategoryHeading(
                                    title = "On Air Now & Up Next",
                                    count = guideChannels.size,
                                    subtitle = "Tap any channel to launch live stream or tap the clock icon for full schedule"
                                )
                            }
                            itemsIndexed(
                                items = guideChannels,
                                key = { _, (ch, _) -> "guide_${ch.id}" },
                                contentType = { _, _ -> "iptv_guide_row" }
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
                    if (showColdStartShimmer) {
                        item(key = "playlists_initial_shimmer") {
                            IptvDeckChannelShimmerPlaceholder(
                                viewMode = IptvViewMode.COMPACT,
                                gridColumns = gridColumns,
                                includeToolbarShimmer = false,
                                modifier = Modifier.testTag("iptv_playlists_loading_shimmer")
                            )
                        }
                    } else if (playlists.isEmpty()) {
                        item(key = "playlists_empty") {
                            IptvOnboardingHeroDeck(
                                onAddPlaylist = {
                                    controller.clearFeedback()
                                    showAddDialog = true
                                },
                                onImportM3uLinks = {
                                    controller.clearFeedback()
                                    importM3uLinksLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                }
                            )
                        }
                    } else {
                        item(key = "playlists_summary_header") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                IptvCategoryHeading(
                                    title = "Connected IPTV Sources",
                                    count = allChannels.size,
                                    subtitle = "${playlists.size} active subscriptions • Auto-refreshed on startup"
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (selectedPlaylistId != null) {
                                        PrismButton(
                                            text = "Browse All Sources (${allChannels.size} CH)",
                                            icon = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                            style = PrismButtonStyle.TONAL,
                                            onClick = {
                                                controller.selectPlaylist(null)
                                                selectedCategory = null
                                                activeView = IptvPrimaryView.CHANNELS
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    PrismButton(
                                        text = "Add New Source",
                                        icon = Icons.Default.Add,
                                        onClick = {
                                            controller.clearFeedback()
                                            showAddDialog = true
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PrismButton(
                                        text = "Export M3U Links",
                                        icon = ImageVector.vectorResource(R.drawable.ic_m_upload),
                                        style = PrismButtonStyle.OUTLINED,
                                        enabled = !isBusy && hasRemoteM3uLinks,
                                        onClick = {
                                            controller.clearFeedback()
                                            exportM3uLinksLauncher.launch("prismplay_m3u_links.json")
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("iptv_export_links_button")
                                    )
                                    PrismButton(
                                        text = "Import M3U Links",
                                        icon = ImageVector.vectorResource(R.drawable.ic_m_download),
                                        style = PrismButtonStyle.TONAL,
                                        enabled = !isBusy,
                                        onClick = {
                                            controller.clearFeedback()
                                            importM3uLinksLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("iptv_import_links_button")
                                    )
                                }

                                PrismButton(
                                    text = if (activePlaylist != null) {
                                        "Verify & Quarantine \"${activePlaylist.name}\""
                                    } else {
                                        "Verify All & Quarantine Dead"
                                    },
                                    icon = Icons.Default.Refresh,
                                    style = PrismButtonStyle.TONAL,
                                    enabled = !isBusy && allChannels.isNotEmpty(),
                                    onClick = {
                                        controller.scanAndCleanSources(
                                            playlistId = activePlaylist?.id,
                                            autoEject = true
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("iptv_verify_and_clean_button")
                                )
                            }
                        }

                        if (quarantinedChannels.isNotEmpty()) {
                            item(
                                key = "iptv_quarantine_archive",
                                contentType = "iptv_quarantine_card"
                            ) {
                                IptvQuarantineCard(
                                    quarantinedChannels = quarantinedChannels,
                                    isBusy = isBusy,
                                    onRestoreAll = { controller.restoreAllQuarantined() },
                                    onRestoreOne = { key -> controller.restoreQuarantinedStream(key) },
                                    onClearAll = { controller.clearQuarantine() }
                                )
                            }
                        }

                        if (favoritePlaylists.isNotEmpty()) {
                            item(key = "fav_playlists_section_header") {
                                IptvCategoryHeading(
                                    title = "⭐ Favourite Playlists",
                                    count = favoritePlaylists.size,
                                    subtitle = "Quick access to your starred IPTV sources"
                                )
                            }
                            items(
                                items = favoritePlaylists,
                                key = { "fav_pl_${it.id}" },
                                contentType = { "iptv_playlist_card" }
                            ) { playlist ->
                                IptvPlaylistCompactCard(
                                    playlist = playlist,
                                    isActive = selectedPlaylistId == playlist.id,
                                    isBusy = isBusy,
                                    onSelectAndBrowse = {
                                        controller.selectPlaylist(playlist.id)
                                        selectedCategory = null
                                        selectedLanguage = null
                                        favoritesOnly = false
                                        activeView = IptvPrimaryView.CHANNELS
                                    },
                                    onToggleFavorite = { controller.togglePlaylistFavorite(playlist) },
                                    onRefresh = { controller.refreshPlaylist(playlist.id) },
                                    onRetryEpg = { controller.refreshEpg(playlist.id) },
                                    onUpdateLink = {
                                        controller.clearFeedback()
                                        updateLinkPlaylist = playlist
                                    },
                                    onRename = { renamePlaylist = playlist },
                                    onConfigureEpg = { epgConfigPlaylist = playlist },
                                    onOpenDetails = { detailPlaylist = playlist },
                                    onDeleteRequest = { deletePlaylistTarget = playlist }
                                )
                            }

                            item(key = "other_playlists_section_header") {
                                IptvCategoryHeading(
                                    title = "All Other Sources",
                                    count = regularPlaylists.size,
                                    subtitle = "All connected IPTV subscriptions"
                                )
                            }
                        }

                        items(
                            items = regularPlaylists,
                            key = { "pl_${it.id}" },
                            contentType = { "iptv_playlist_card" }
                        ) { playlist ->
                            IptvPlaylistCompactCard(
                                playlist = playlist,
                                isActive = selectedPlaylistId == playlist.id,
                                isBusy = isBusy,
                                onSelectAndBrowse = {
                                    controller.selectPlaylist(playlist.id)
                                    selectedCategory = null
                                    selectedLanguage = null
                                    favoritesOnly = false
                                    activeView = IptvPrimaryView.CHANNELS
                                },
                                onToggleFavorite = { controller.togglePlaylistFavorite(playlist) },
                                onRefresh = { controller.refreshPlaylist(playlist.id) },
                                onRetryEpg = { controller.refreshEpg(playlist.id) },
                                onUpdateLink = {
                                    controller.clearFeedback()
                                    updateLinkPlaylist = playlist
                                },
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
                            selectedLanguage = null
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
                            selectedLanguage = null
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
                selectedLanguage = null
            },
            onRefreshPlaylist = { id -> controller.refreshPlaylist(id) },
            onToggleFavorite = { pl -> controller.togglePlaylistFavorite(pl) },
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

    if (showLanguageSheet) {
        IptvLanguageDrawerSheet(
            languages = languages,
            totalChannelCount = scopedChannels.size,
            selectedLanguage = selectedLanguage,
            onSelectLanguage = { selectedLanguage = it },
            onDismiss = { showLanguageSheet = false }
        )
    }

    renamePlaylist?.let { pl ->
        RenameIptvPlaylistDialog(
            playlist = pl,
            onRename = { newName -> controller.renamePlaylist(pl.id, newName) },
            onDismiss = { renamePlaylist = null }
        )
    }

    updateLinkPlaylist?.let { pl ->
        UpdateIptvPlaylistLinkDialog(
            playlist = pl,
            isBusy = isBusy,
            errorMessage = errorMessage,
            onUpdateLink = { newUrl, refreshNow ->
                controller.updatePlaylistLink(
                    playlistId = pl.id,
                    newUrl = newUrl,
                    refreshNow = refreshNow,
                    onComplete = { ok ->
                        if (ok) {
                            updateLinkPlaylist = null
                        }
                    }
                )
            },
            onDismiss = { updateLinkPlaylist = null }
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
            onSaveConfig = { ua, ref, auth, custom, epg, refreshEpgNow, newSourceUri ->
                controller.updatePlaylistHeadersAndEpg(
                    playlistId = pl.id,
                    userAgent = ua,
                    referer = ref,
                    authHeader = auth,
                    customHeadersRaw = custom,
                    epgUrl = epg,
                    refreshEpgNow = refreshEpgNow,
                    sourceUri = newSourceUri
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
        val isFav = ch.streamUrl in favoriteUrls
        val sourcePlaylistId = if (isFav) {
            favoritePlaylistIdByUrl[ch.streamUrl] ?: ch.playlistId
        } else {
            ch.playlistId
        }
        IptvChannelDetailSheet(
            channel = ch,
            isFavorite = isFav,
            sourcePlaylistName = playlistsById[sourcePlaylistId]?.name,
            epgPrograms = channelProgs,
            onPlay = { controller.playChannel(ch, filteredChannels) },
            onToggleFavorite = { controller.toggleFavorite(ch) },
            onDismiss = { detailChannel = null }
        )
    }

    if (showZapperHub) {
        val recentUrls = remember(recentChannels) { recentChannels.map { it.streamUrl }.toSet() }
        com.example.iptv.IptvZapperDiscoveryHubSheet(
            channels = scopedChannels,
            favoriteStreamUrls = favoriteUrls,
            recentStreamUrls = recentUrls,
            epgByTvgId = epgByTvgId,
            darkSurface = false,
            onSelectChannel = { ch -> controller.playChannel(ch, scopedChannels) },
            onToggleFavorite = { ch -> controller.toggleFavorite(ch) },
            onDismiss = { showZapperHub = false }
        )
    }
}

/**
 * Responsive Broadcast Command Deck Header ("LIVE DECK") with radial glow canvas,
 * active source tuner bar, adaptive telemetry metric tiles, and action dock.
 *
 * Uses [BoxWithConstraints] to prevent horizontal misalignment, badge wrapping, or clipping
 * across narrow phones (320dp–360dp), standard phones (390dp–412dp), foldables, and tablets.
 */
@Composable
internal fun IptvCommandDeckHeader(
    playlists: List<IptvPlaylistEntity>,
    activePlaylist: IptvPlaylistEntity?,
    totalChannelCount: Int,
    categoryCount: Int,
    favoriteCount: Int,
    epgProgramCount: Int,
    favoritesOnly: Boolean,
    isBusy: Boolean,
    onOpenPlaylistSwitcher: () -> Unit,
    onRefresh: () -> Unit,
    onManagePlaylists: () -> Unit,
    onToggleFavoritesFilter: () -> Unit,
    onOpenCategoriesSheet: () -> Unit,
    onOpenGuideView: () -> Unit,
    onAddPlaylist: () -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val shape = RoundedCornerShape(22.dp)
    val glowColor = colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.10f)
    val subline = when {
        playlists.isEmpty() -> "M3U / M3U8 Live Tuner • XMLTV Guide • ClearKey DRM"
        activePlaylist != null && activePlaylist.lastRefreshedAt > 0L ->
            "Synced ${formatIptvTimestamp(activePlaylist.lastRefreshedAt)}"
        else -> "${playlists.size} connected sources • Ready to stream"
    }

    Surface(
        shape = shape,
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.borderSubtle, visualStyle, colors.isDark, colors.textPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_live_deck_header")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor, Color.Transparent),
                            center = Offset(size.width * 0.88f, size.height * 0.15f),
                            radius = size.maxDimension * 0.65f
                        )
                    )
                }
                .padding(14.dp)
        ) {
            val isCompactHeader = maxWidth < 460.dp
            val isCompactMetrics = maxWidth < 360.dp

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isCompactHeader) {
                    // Compact / Phone Layout:
                    // Row 1: Title + Subtitle on left, crisp non-wrapping LIVE DECK badge on right
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "IPTV Studio",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subline,
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        LiveDeckStatusPill(isBusy = isBusy)

                        if (playlists.isEmpty()) {
                            PrismIconButton(
                                icon = Icons.Default.Add,
                                contentDescription = "Add IPTV Playlist",
                                onClick = onAddPlaylist,
                                containerColor = colors.accent,
                                contentColor = colors.onAccent,
                                borderColor = colors.accent,
                                size = 48.dp,
                                modifier = Modifier.testTag("iptv_add_playlist_button")
                            )
                        }
                    }

                    // Row 2: Balanced full-width action bar when playlists exist
                    if (playlists.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiveDeckActionPill(
                                label = if (isBusy) "Syncing" else "Sync",
                                icon = Icons.Default.Refresh,
                                contentDescription = if (activePlaylist != null) "Refresh active playlist" else "Refresh all playlists",
                                isLoading = isBusy,
                                enabled = !isBusy,
                                emphasized = false,
                                onClick = onRefresh,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("iptv_header_refresh_btn")
                            )
                            LiveDeckActionPill(
                                label = "Sources",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_subscriptions),
                                contentDescription = "Manage IPTV playlists",
                                isLoading = false,
                                enabled = true,
                                emphasized = false,
                                onClick = onManagePlaylists,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("iptv_manage_playlists_btn")
                            )
                            LiveDeckActionPill(
                                label = "Add",
                                icon = Icons.Default.Add,
                                contentDescription = "Add IPTV Playlist",
                                isLoading = false,
                                enabled = true,
                                emphasized = true,
                                onClick = onAddPlaylist,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("iptv_add_playlist_button")
                            )
                        }
                    }
                } else {
                    // Wide / Tablet / Landscape Layout: Single horizontal top deck row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "IPTV Studio",
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                LiveDeckStatusPill(isBusy = isBusy)
                            }
                            Text(
                                text = subline,
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (playlists.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.surfaceContainer)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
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
                                        contentDescription = if (activePlaylist != null) "Refresh active playlist" else "Refresh all playlists",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.surfaceContainer)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                                    .clickable(onClick = onManagePlaylists)
                                    .testTag("iptv_manage_playlists_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_subscriptions),
                                    contentDescription = "Manage IPTV playlists",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        PrismIconButton(
                            icon = Icons.Default.Add,
                            contentDescription = "Add IPTV Playlist",
                            onClick = onAddPlaylist,
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                            borderColor = colors.accent,
                            size = 48.dp,
                            modifier = Modifier.testTag("iptv_add_playlist_button")
                        )
                    }
                }

                if (playlists.isNotEmpty()) {
                    // Hardware-style Source Tuner Selector Pill
                    Surface(
                        onClick = onOpenPlaylistSwitcher,
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceContainer.copy(alpha = 0.75f),
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("iptv_playlist_selector_pill")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(colors.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ACTIVE TUNER SOURCE",
                                    color = colors.textMuted,
                                    fontSize = 12.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = activePlaylist?.name ?: "All Combined Sources (${playlists.size})",
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            PrismBadge(
                                text = if (activePlaylist != null) {
                                    if (activePlaylist.sourceType == IptvSourceType.LOCAL_FILE) "FILE" else "M3U8"
                                } else {
                                    "MULTI"
                                },
                                color = colors.accent,
                                containerColor = colors.accentSoft
                            )

                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Switch playlist",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Responsive Telemetry Metrics Strip: 2x2 grid on phones, 4-column bar on wide screens
                    if (isCompactMetrics) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_metrics_grid"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IptvMetricTile(
                                    label = "CHANNELS",
                                    value = "$totalChannelCount",
                                    highlighted = false,
                                    onClick = null,
                                    modifier = Modifier.weight(1f)
                                )
                                IptvMetricTile(
                                    label = "CATEGORIES",
                                    value = "$categoryCount",
                                    highlighted = false,
                                    onClick = onOpenCategoriesSheet,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IptvMetricTile(
                                    label = "FAVORITES",
                                    value = "$favoriteCount",
                                    highlighted = favoritesOnly,
                                    onClick = onToggleFavoritesFilter,
                                    modifier = Modifier.weight(1f)
                                )
                                IptvMetricTile(
                                    label = "EPG SLOTS",
                                    value = if (epgProgramCount > 0) "$epgProgramCount" else "LINK",
                                    highlighted = false,
                                    onClick = onOpenGuideView,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("iptv_metrics_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IptvMetricTile(
                                label = "CHANNELS",
                                value = "$totalChannelCount",
                                highlighted = false,
                                onClick = null,
                                modifier = Modifier.weight(1f)
                            )
                            IptvMetricTile(
                                label = "CATEGORIES",
                                value = "$categoryCount",
                                highlighted = false,
                                onClick = onOpenCategoriesSheet,
                                modifier = Modifier.weight(1f)
                            )
                            IptvMetricTile(
                                label = "FAVORITES",
                                value = "$favoriteCount",
                                highlighted = favoritesOnly,
                                onClick = onToggleFavoritesFilter,
                                modifier = Modifier.weight(1f)
                            )
                            IptvMetricTile(
                                label = "EPG SLOTS",
                                value = if (epgProgramCount > 0) "$epgProgramCount" else "LINK",
                                highlighted = false,
                                onClick = onOpenGuideView,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveDeckStatusPill(isBusy: Boolean) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (isBusy) colors.warningSoft else colors.successSoft)
            .padding(horizontal = 9.dp, vertical = 4.dp)
            .testTag("iptv_live_deck_badge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (isBusy) colors.warning else colors.success)
        )
        Text(
            text = if (isBusy) "SYNCING" else "LIVE DECK",
            color = if (isBusy) colors.warning else colors.success,
            fontSize = 12.sp,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun LiveDeckActionPill(
    label: String,
    icon: ImageVector,
    contentDescription: String,
    isLoading: Boolean,
    enabled: Boolean,
    emphasized: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val shape = RoundedCornerShape(13.dp)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = if (emphasized) colors.accent else colors.surfaceContainer,
        border = BorderStroke(1.dp, if (emphasized) colors.accent else colors.borderSubtle),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = if (emphasized) colors.onAccent else colors.accent
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (emphasized) colors.onAccent else colors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                color = if (emphasized) colors.onAccent else colors.textPrimary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun IptvMetricTile(
    label: String,
    value: String,
    highlighted: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val shape = RoundedCornerShape(12.dp)
    val baseModifier = modifier
        .heightIn(min = 48.dp)
        .clip(shape)
        .background(
            if (highlighted) colors.accentSoft else colors.surfaceContainer.copy(alpha = 0.65f)
        )
        .border(
            1.dp,
            if (highlighted) colors.accent else colors.borderSubtle,
            shape
        )
        .let { m -> if (onClick != null) m.clickable(onClick = onClick) else m }
        .padding(horizontal = 8.dp, vertical = 8.dp)

    Column(
        modifier = baseModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Text(
            text = value,
            color = if (highlighted) colors.accent else colors.textPrimary,
            fontSize = 14.sp,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            color = if (highlighted) colors.accent else colors.textMuted,
            fontSize = 12.sp,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Integrated Search, Favorites Filter, Category Matrix Trigger, Sort Menu, View Mode Switcher,
 * and Horizontal Category Ribbon.
 */
@Composable
private fun IptvFilterAndSearchConsole(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    favoritesOnly: Boolean,
    favoriteCount: Int,
    onToggleFavoritesOnly: () -> Unit,
    categories: List<Map.Entry<String, Int>>,
    totalScopedChannels: Int,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    onOpenCategorySheet: () -> Unit,
    languages: List<Map.Entry<String, Int>> = emptyList(),
    selectedLanguage: String? = null,
    onSelectLanguage: (String?) -> Unit = {},
    onOpenLanguageSheet: () -> Unit = {},
    sortMode: IptvChannelSort,
    showSortMenu: Boolean,
    onToggleSortMenu: (Boolean) -> Unit,
    onSelectSortMode: (IptvChannelSort) -> Unit,
    viewMode: IptvViewMode,
    onToggleViewMode: () -> Unit,
    onOpenZapperHub: () -> Unit = {}
) {
    val colors = PrismTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PrismSearchField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = "Search channel name, group, country, language, or tvg-id...",
            modifier = Modifier
                .fillMaxWidth()
                .testTag("iptv_channel_search")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (totalScopedChannels > 0) {
                    Surface(
                        onClick = onOpenZapperHub,
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accentSoft,
                        border = BorderStroke(1.dp, colors.accent),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("iptv_open_zapper_hub_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                contentDescription = "Open EPG and Zapper Hub",
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Zapper Hub",
                                color = colors.accent,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Favorites Toggle Pill
                Surface(
                    onClick = onToggleFavoritesOnly,
                    shape = RoundedCornerShape(12.dp),
                    color = if (favoritesOnly) colors.accentSoft else colors.surface,
                    border = BorderStroke(
                        1.dp,
                        if (favoritesOnly) colors.accent else colors.borderSubtle
                    ),
                    modifier = Modifier.testTag("iptv_favorites_filter")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (favoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = null,
                            tint = if (favoritesOnly) colors.danger else colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (favoriteCount > 0) "Favorites ($favoriteCount)" else "Favorites",
                            color = if (favoritesOnly) colors.accent else colors.textPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (favoritesOnly) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }

                // Category Matrix Drawer Button
                if (categories.isNotEmpty()) {
                    Surface(
                        onClick = onOpenCategorySheet,
                        shape = RoundedCornerShape(12.dp),
                        color = if (selectedCategory != null) colors.accentSoft else colors.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selectedCategory != null) colors.accent else colors.borderSubtle
                        ),
                        modifier = Modifier.testTag("iptv_categories_drawer_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_category),
                                contentDescription = null,
                                tint = if (selectedCategory != null) colors.accent else colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = selectedCategory ?: "All Groups (${categories.size})",
                                color = if (selectedCategory != null) colors.accent else colors.textPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedCategory != null) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (selectedCategory != null) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear category filter",
                                    tint = colors.accent,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(15.dp)
                                        .clickable { onSelectCategory(null) }
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Language Matrix Drawer Button
                if (languages.isNotEmpty()) {
                    Surface(
                        onClick = onOpenLanguageSheet,
                        shape = RoundedCornerShape(12.dp),
                        color = if (selectedLanguage != null) colors.accentSoft else colors.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selectedLanguage != null) colors.accent else colors.borderSubtle
                        ),
                        modifier = Modifier.testTag("iptv_languages_drawer_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                contentDescription = null,
                                tint = if (selectedLanguage != null) colors.accent else colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = selectedLanguage ?: "Languages (${languages.size})",
                                color = if (selectedLanguage != null) colors.accent else colors.textPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedLanguage != null) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (selectedLanguage != null) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear language filter",
                                    tint = colors.accent,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(15.dp)
                                        .clickable { onSelectLanguage(null) }
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Sort selector
            Box {
                IconButton(
                    onClick = { onToggleSortMenu(true) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("iptv_sort_toggle")
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_sort),
                        contentDescription = "Sort channels (${sortMode.label})",
                        tint = if (sortMode != IptvChannelSort.DEFAULT) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { onToggleSortMenu(false) },
                    containerColor = colors.surfaceElevated
                ) {
                    IptvChannelSort.entries.forEach { option ->
                        val active = option == sortMode
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option.label,
                                    color = if (active) colors.accent else colors.textPrimary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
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
                            onClick = { onSelectSortMode(option) }
                        )
                    }
                }
            }

            // View Mode toggle (List vs Grid)
            IconButton(
                onClick = onToggleViewMode,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("iptv_view_mode_toggle")
            ) {
                Icon(
                    imageVector = if (viewMode == IptvViewMode.COMPACT) {
                        ImageVector.vectorResource(R.drawable.ic_m_grid_view)
                    } else {
                        ImageVector.vectorResource(R.drawable.ic_m_view_list)
                    },
                    contentDescription = if (viewMode == IptvViewMode.COMPACT) {
                        "Switch to grid view"
                    } else {
                        "Switch to list view"
                    },
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Category Ribbon Chips
        if (categories.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("iptv_category_chips"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PrismChip(
                    label = "All ($totalScopedChannels)",
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) }
                )
                val inlineCategories = categories.take(MAX_INLINE_CATEGORY_CHIPS)
                inlineCategories.forEach { (group, count) ->
                    PrismChip(
                        label = "$group ($count)",
                        selected = selectedCategory == group,
                        onClick = {
                            onSelectCategory(if (selectedCategory == group) null else group)
                        }
                    )
                }
                if (categories.size > MAX_INLINE_CATEGORY_CHIPS) {
                    PrismChip(
                        label = "+${categories.size - MAX_INLINE_CATEGORY_CHIPS} More Groups",
                        selected = selectedCategory != null &&
                            inlineCategories.none { it.key == selectedCategory },
                        onClick = onOpenCategorySheet
                    )
                }
            }
        }

        // Language Quick Ribbon Chips
        if (languages.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("iptv_language_chips"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PrismChip(
                    label = "All Languages",
                    selected = selectedLanguage == null,
                    onClick = { onSelectLanguage(null) }
                )
                val inlineLanguages = languages.take(MAX_INLINE_CATEGORY_CHIPS)
                inlineLanguages.forEach { (lang, count) ->
                    PrismChip(
                        label = "$lang ($count)",
                        selected = selectedLanguage == lang,
                        onClick = {
                            onSelectLanguage(if (selectedLanguage == lang) null else lang)
                        }
                    )
                }
                if (languages.size > MAX_INLINE_CATEGORY_CHIPS) {
                    PrismChip(
                        label = "+${languages.size - MAX_INLINE_CATEGORY_CHIPS} More",
                        selected = selectedLanguage != null &&
                            inlineLanguages.none { it.key == selectedLanguage },
                        onClick = onOpenLanguageSheet
                    )
                }
            }
        }
    }
}

/**
 * Redesigned EPG Command Banner for the TV Guide view.
 */
@Composable
private fun IptvEpgCommandCard(
    targetPlaylist: IptvPlaylistEntity,
    combinedEpgPlaylists: List<IptvPlaylistEntity>? = null,
    matchedChannelCount: Int,
    isBusy: Boolean,
    onConfigureEpg: () -> Unit,
    onSyncEpg: () -> Unit
) {
    val colors = PrismTheme.colors
    val isCombined = combinedEpgPlaylists != null
    val linkedList = combinedEpgPlaylists.orEmpty()
    val failedList = if (isCombined) linkedList.filter { !it.epgLastError.isNullOrBlank() } else emptyList()
    val healthyCount = if (isCombined) linkedList.count { it.epgLastRefreshedAt > 0L && it.epgLastError.isNullOrBlank() } else 0
    val latestRefresh = if (isCombined) linkedList.maxOfOrNull { it.epgLastRefreshedAt } ?: 0L else targetPlaylist.epgLastRefreshedAt
    val hasEpgUrl = if (isCombined) linkedList.isNotEmpty() else !targetPlaylist.epgUrl.isNullOrBlank()
    val hasAllErrors = if (isCombined) linkedList.isNotEmpty() && failedList.size == linkedList.size else !targetPlaylist.epgLastError.isNullOrBlank()
    val hasPartialErrors = isCombined && failedList.isNotEmpty() && !hasAllErrors

    val titleText = if (isCombined) {
        if (linkedList.isNotEmpty()) "XMLTV Guide • All Sources (${linkedList.size})" else "XMLTV Guide • All Sources"
    } else {
        "XMLTV Guide • ${targetPlaylist.name}"
    }

    val subtitleText = when {
        isCombined && hasPartialErrors -> {
            val preview = failedList.take(2).joinToString(", ") { it.name }
            val extra = if (failedList.size > 2) " +${failedList.size - 2}" else ""
            "$healthyCount/${linkedList.size} synced • Unreachable: $preview$extra"
        }
        isCombined && hasAllErrors -> {
            val preview = failedList.take(2).joinToString(", ") { it.name }
            "${failedList.size} guide feed(s) unreachable ($preview): ${failedList.first().epgLastError.orEmpty()}"
        }
        isCombined && latestRefresh > 0L ->
            "Last synced ${formatIptvTimestamp(latestRefresh)} • ${linkedList.size} linked feed(s)"
        isCombined && hasEpgUrl ->
            "${linkedList.size} XMLTV feed(s) linked • Tap Sync Guide to update all"
        !isCombined && hasAllErrors ->
            targetPlaylist.epgLastError.orEmpty()
        !isCombined && targetPlaylist.epgLastRefreshedAt > 0L ->
            "Last synced ${formatIptvTimestamp(targetPlaylist.epgLastRefreshedAt)}"
        hasEpgUrl ->
            "XMLTV endpoint linked • Tap Sync Guide to update schedules"
        else ->
            "Connect an XMLTV (.xml or .xml.gz) feed to display live On-Air & Up-Next schedules"
    }

    PrismCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = titleText,
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        PrismBadge(
                            text = when {
                                hasAllErrors -> "ERROR"
                                hasPartialErrors -> "${failedList.size} WARN"
                                matchedChannelCount > 0 -> "$matchedChannelCount LIVE"
                                hasEpgUrl -> "LINKED"
                                else -> "OPTIONAL"
                            },
                            color = when {
                                hasAllErrors -> colors.danger
                                hasPartialErrors -> colors.warning
                                matchedChannelCount > 0 -> colors.success
                                hasEpgUrl -> colors.accent
                                else -> colors.textSecondary
                            },
                            containerColor = when {
                                hasAllErrors -> colors.dangerSoft
                                hasPartialErrors -> colors.warningSoft
                                matchedChannelCount > 0 -> colors.successSoft
                                hasEpgUrl -> colors.accentSoft
                                else -> colors.surfaceContainer
                            }
                        )
                    }
                    Text(
                        text = subtitleText,
                        color = when {
                            hasAllErrors -> colors.danger
                            hasPartialErrors -> colors.warning
                            else -> colors.textSecondary
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrismButton(
                    text = when {
                        !hasEpgUrl -> "Link XMLTV Feed"
                        isCombined && failedList.isNotEmpty() -> "Fix Failed URL"
                        else -> "Edit XMLTV URL"
                    },
                    icon = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                    onClick = onConfigureEpg,
                    style = PrismButtonStyle.TONAL,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("iptv_epg_configure_button")
                )
                if (hasEpgUrl) {
                    PrismButton(
                        text = if (isCombined && linkedList.size > 1) "Sync All Guides" else "Sync Guide",
                        icon = Icons.Default.Refresh,
                        onClick = onSyncEpg,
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

/**
 * First-Launch Broadcast Studio Onboarding Deck with feature capability cards and action CTA.
 */
@Composable
private fun IptvOnboardingHeroDeck(
    onAddPlaylist: () -> Unit,
    onImportM3uLinks: () -> Unit = {}
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val shape = RoundedCornerShape(22.dp)

    Surface(
        shape = shape,
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.borderSubtle, visualStyle, colors.isDark, colors.textPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.accentSoft)
                        .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Launch Your Live IPTV Deck",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Connect remote M3U/M3U8 subscriptions or local playlists with full XMLTV EPG and W3C ClearKey DRM.",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Feature capability grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OnboardingFeatureBadge(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_cloud_queue),
                    title = "M3U / M3U8",
                    subtitle = "Remote URL & Local Files",
                    modifier = Modifier.weight(1f)
                )
                OnboardingFeatureBadge(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                    title = "XMLTV EPG",
                    subtitle = "Live On-Air & Up-Next",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OnboardingFeatureBadge(
                    icon = Icons.Default.Lock,
                    title = "ClearKey DRM",
                    subtitle = "#KODIPROP DASH Keys",
                    modifier = Modifier.weight(1f)
                )
                OnboardingFeatureBadge(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_settings_ethernet),
                    title = "HTTP Headers",
                    subtitle = "User-Agent & Referer",
                    modifier = Modifier.weight(1f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrismButton(
                    text = "Add IPTV Playlist Source",
                    icon = Icons.Default.Add,
                    onClick = onAddPlaylist,
                    modifier = Modifier.fillMaxWidth()
                )
                PrismButton(
                    text = "Import M3U Links Backup",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_download),
                    style = PrismButtonStyle.TONAL,
                    onClick = onImportM3uLinks,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("iptv_onboarding_import_links_button")
                )
            }
        }
    }
}

@Composable
private fun OnboardingFeatureBadge(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainer.copy(alpha = 0.65f))
            .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(20.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = colors.textMuted,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
    favoritePlaylistIdByUrl: Map<String, Long>,
    playlistsById: Map<Long, IptvPlaylistEntity>,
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
            key = { index, ch -> "${keyPrefix}_row_${index}_${ch.id}" },
            contentType = { _, _ -> "iptv_channel_compact" }
        ) { index, channel ->
            val epgNowNext = remember(channel.tvgId, epgByTvgId, nowMs) {
                val key = channel.tvgId?.trim()?.lowercase(Locale.US)
                val list = if (key != null) epgByTvgId[key] else null
                if (list != null) IptvXmltvParser.resolveNowAndNext(list, nowMs) else null
            }
            val isFav = channel.streamUrl in favoriteUrls
            val sourcePlaylistId = if (isFav) {
                favoritePlaylistIdByUrl[channel.streamUrl] ?: channel.playlistId
            } else {
                channel.playlistId
            }
            IptvChannelListItem(
                channel = channel,
                channelNumber = index + 1,
                isFavorite = isFav,
                sourcePlaylistName = playlistsById[sourcePlaylistId]?.name,
                nowNext = epgNowNext,
                nowMs = nowMs,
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
            key = { rowIndex, row -> "${keyPrefix}_grid_${rowIndex}_${row.first().id}" },
            contentType = { _, _ -> "iptv_channel_grid" }
        ) { rowIndex, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEachIndexed { colIndex, channel ->
                    val channelNum = rowIndex * gridColumns + colIndex + 1
                    val epgNowNext = remember(channel.tvgId, epgByTvgId, nowMs) {
                        val key = channel.tvgId?.trim()?.lowercase(Locale.US)
                        val list = if (key != null) epgByTvgId[key] else null
                        if (list != null) IptvXmltvParser.resolveNowAndNext(list, nowMs) else null
                    }
                    val isFav = channel.streamUrl in favoriteUrls
                    val sourcePlaylistId = if (isFav) {
                        favoritePlaylistIdByUrl[channel.streamUrl] ?: channel.playlistId
                    } else {
                        channel.playlistId
                    }
                    IptvChannelGridCard(
                        channel = channel,
                        channelNumber = channelNum,
                        isFavorite = isFav,
                        sourcePlaylistName = playlistsById[sourcePlaylistId]?.name,
                        nowNext = epgNowNext,
                        nowMs = nowMs,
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

@Composable
private fun IptvDeckChannelShimmerPlaceholder(
    viewMode: IptvViewMode,
    gridColumns: Int,
    includeToolbarShimmer: Boolean,
    modifier: Modifier = Modifier
) {
    val shimmerBrush = rememberPrismShimmerBrush()
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (includeToolbarShimmer) {
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            )
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(3) {
                    PrismShimmerBar(
                        brush = shimmerBrush,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                    )
                }
            }
        }

        if (viewMode == IptvViewMode.COMPACT) {
            repeat(5) {
                PrismIptvChannelListSkeleton(shimmerBrush = shimmerBrush)
            }
        } else {
            val cols = gridColumns.coerceAtLeast(2)
            repeat(2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    repeat(cols) {
                        PrismIptvChannelGridCardSkeleton(
                            modifier = Modifier.weight(1f),
                            shimmerBrush = shimmerBrush
                        )
                    }
                }
            }
        }
    }
}
