package com.prismplay.ui.screens

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.data.model.FavoriteVideoEntity
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.PlaylistEntity
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.player.QueueSourceType
import com.prismplay.player.formatDuration
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismChip
import com.prismplay.ui.components.PrismEmptyState
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismMediaListRow
import com.prismplay.ui.components.PrismMediaListRowSkeleton
import com.prismplay.ui.components.PrismPopupMenu
import androidx.compose.ui.semantics.CustomAccessibilityAction
import com.prismplay.ui.components.PrismSearchField
import com.prismplay.ui.components.PrismSegmentedControl
import com.prismplay.ui.components.PrismSwipeToActionRow
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.components.VideoThumbnailPreview
import com.prismplay.ui.components.rememberPrismShimmerBrush
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismMotion
import com.prismplay.ui.theme.PrismTheme

private data class LibrarySearchEntry(
    val item: MediaItemModel,
    val titleLower: String,
    val folderLower: String,
    val formatLower: String
)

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
    onPlayQueue: ((List<MediaItemModel>, Int, QueueSourceType, String) -> Unit)? = null,
    watchHistory: List<WatchHistoryEntity> = emptyList(),
    onResumeQueue: ((List<MediaItemModel>, Int, QueueSourceType, String, Long) -> Unit)? = null,
    onMediaDeleted: (Set<String>) -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val colors = PrismTheme.colors

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedMediaFilter by remember {
        mutableStateOf(
            requestedFilterIndex?.let { LibraryMediaFilter.entries.getOrNull(it) } ?: LibraryMediaFilter.ALL
        )
    }
    var viewMode by rememberSaveable { mutableStateOf(LibraryViewMode.GRID) }
    var selectedFolder by rememberSaveable { mutableStateOf("All Folders") }
    var openedFromFoldersView by rememberSaveable { mutableStateOf(false) }
    var sortOption by rememberSaveable { mutableStateOf(LibrarySortOption.RECENT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var playlistTargetMedia by remember { mutableStateOf<MediaItemModel?>(null) }

    var selectedUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedUris.isNotEmpty()
    var confirmDeleteItems by remember { mutableStateOf<List<MediaItemModel>?>(null) }
    var pendingDeleteItems by remember { mutableStateOf<List<MediaItemModel>>(emptyList()) }
    var pendingDeleteIsTrash by remember { mutableStateOf(false) }
    var activeRecoverableItem by remember { mutableStateOf<MediaItemModel?>(null) }
    var recoverableDeleteQueue by remember { mutableStateOf<List<Pair<MediaItemModel, RecoverableSecurityException>>>(emptyList()) }

    val deleteIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val currentRecoverable = activeRecoverableItem
        if (currentRecoverable != null) {
            activeRecoverableItem = null
            if (result.resultCode == Activity.RESULT_OK) {
                coroutineScope.launch {
                    val retryResult = deleteLocalMediaItemsDirect(context, listOf(currentRecoverable))
                    if (retryResult.deletedItems.isNotEmpty()) {
                        val deletedSet = retryResult.deletedItems.map { it.uri }.toSet()
                        withContext(Dispatchers.Main) {
                            selectedUris = selectedUris - deletedSet
                            onMediaDeleted(deletedSet)
                            Toast.makeText(context, "Deleted ${currentRecoverable.title}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        } else {
            val batch = pendingDeleteItems
            val wasTrash = pendingDeleteIsTrash
            pendingDeleteItems = emptyList()
            pendingDeleteIsTrash = false
            if (result.resultCode == Activity.RESULT_OK && batch.isNotEmpty()) {
                val deletedSet = batch.map { it.uri }.toSet()
                selectedUris = selectedUris - deletedSet
                onMediaDeleted(deletedSet)
                val label = if (wasTrash) {
                    if (batch.size == 1) "Moved to Trash (30 days)" else "Moved ${batch.size} files to Trash"
                } else {
                    if (batch.size == 1) "Deleted 1 file" else "Deleted ${batch.size} files"
                }
                Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchMediaStoreSystemRequest(items: List<MediaItemModel>, moveToTrash: Boolean) {
        if (items.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val uris = items.mapNotNull { runCatching { Uri.parse(it.uri) }.getOrNull() }
        if (uris.isEmpty()) return
        try {
            pendingDeleteItems = items
            pendingDeleteIsTrash = moveToTrash
            val pendingIntent = if (moveToTrash) {
                MediaStore.createTrashRequest(context.contentResolver, uris, true)
            } else {
                MediaStore.createDeleteRequest(context.contentResolver, uris)
            }
            deleteIntentLauncher.launch(
                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
            )
        } catch (_: Exception) {
            pendingDeleteItems = emptyList()
            pendingDeleteIsTrash = false
            val errorMsg = if (moveToTrash) {
                "Unable to move selected media to Trash"
            } else {
                "Unable to delete selected media"
            }
            Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(activeRecoverableItem, recoverableDeleteQueue) {
        if (activeRecoverableItem == null && recoverableDeleteQueue.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val (nextItem, nextEx) = recoverableDeleteQueue.first()
            recoverableDeleteQueue = recoverableDeleteQueue.drop(1)
            activeRecoverableItem = nextItem
            val request = IntentSenderRequest.Builder(nextEx.userAction.actionIntent.intentSender).build()
            deleteIntentLauncher.launch(request)
        }
    }

    LaunchedEffect(requestedFilterIndex) {
        val idx = requestedFilterIndex
        if (idx != null && idx in LibraryMediaFilter.entries.indices) {
            selectedMediaFilter = LibraryMediaFilter.entries[idx]
            selectedFolder = "All Folders"
            openedFromFoldersView = false
            selectedUris = emptySet()
            onFilterRequestConsumed()
        }
    }

    // Back press exits multi-select mode first
    BackHandler(enabled = isSelectionMode) {
        selectedUris = emptySet()
    }

    // Back press from a drilled-in folder returns cleanly to Folder cards
    BackHandler(enabled = !isSelectionMode && selectedFolder != "All Folders" && openedFromFoldersView) {
        selectedFolder = "All Folders"
        openedFromFoldersView = false
        viewMode = LibraryViewMode.FOLDERS
    }

    val favoriteUris = remember(favorites) { favorites.map { it.uri }.toSet() }
    val historyByUri = remember(watchHistory) {
        watchHistory.associateBy { it.uri }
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

    val searchIndex = remember(combinedItems) {
        combinedItems.map { item ->
            LibrarySearchEntry(
                item = item,
                titleLower = item.title.lowercase(),
                folderLower = item.folderName?.lowercase().orEmpty(),
                formatLower = item.format.lowercase()
            )
        }
    }

    val querySortedItems = remember(searchIndex, searchQuery, sortOption) {
        val query = searchQuery.trim().lowercase()
        val matched = if (query.isEmpty()) {
            searchIndex
        } else {
            searchIndex.filter { entry ->
                entry.titleLower.contains(query) ||
                    entry.folderLower.contains(query) ||
                    entry.formatLower.contains(query)
            }
        }
        val sorted = when (sortOption) {
            LibrarySortOption.RECENT -> matched.sortedByDescending { it.item.dateAddedSec }
            LibrarySortOption.NAME -> matched.sortedBy { it.titleLower }
            LibrarySortOption.DURATION -> matched.sortedByDescending { it.item.durationMs }
            LibrarySortOption.SIZE -> matched.sortedByDescending { it.item.sizeBytes }
        }
        sorted.map { it.item }
    }

    val filteredItems = remember(querySortedItems, selectedFolder) {
        if (selectedFolder == "All Folders") querySortedItems
        else querySortedItems.filter {
            (it.folderName?.takeIf { name -> name.isNotBlank() } ?: "Device Storage") == selectedFolder
        }
    }

    val timelineGroups = remember(filteredItems, viewMode) {
        if (viewMode == LibraryViewMode.TIMELINE) buildLibraryTimelineGroups(filteredItems) else emptyList()
    }
    val timelineIndexByUri = remember(filteredItems, viewMode) {
        if (viewMode == LibraryViewMode.TIMELINE) {
            filteredItems.withIndex().associate { it.value.uri to it.index }
        } else {
            emptyMap()
        }
    }

    val folderSummaries = remember(querySortedItems, historyByUri) {
        buildLibraryFolderSummaries(querySortedItems, historyByUri)
    }

    val continueSuggestion = remember(
        filteredItems,
        querySortedItems,
        watchHistory,
        selectedFolder,
        selectedMediaFilter
    ) {
        resolveLibraryContinueSuggestion(
            scopedItems = filteredItems,
            allItems = querySortedItems,
            watchHistory = watchHistory,
            selectedFolder = selectedFolder,
            selectedMediaFilter = selectedMediaFilter
        )
    }

    fun launchPlayback(
        queue: List<MediaItemModel>,
        index: Int,
        sourceType: QueueSourceType,
        sourceLabel: String,
        explicitStartPosMs: Long? = null
    ) {
        val item = queue.getOrNull(index) ?: return
        val historyEntry = historyByUri[item.uri]
        val startPos = explicitStartPosMs ?: if (
            historyEntry != null && !historyEntry.isCompleted && historyEntry.lastPositionMs > 0L
        ) {
            historyEntry.lastPositionMs
        } else 0L

        when {
            onResumeQueue != null -> onResumeQueue(queue, index, sourceType, sourceLabel, startPos)
            onPlayQueue != null -> onPlayQueue(queue, index, sourceType, sourceLabel)
            else -> onPlayVideo(item.uri, item.title, queue, index)
        }
    }

    fun resolveSourceContext(): Pair<QueueSourceType, String> {
        val isFolderFiltered = selectedFolder != "All Folders"
        val srcType = if (isFolderFiltered) QueueSourceType.FOLDER else QueueSourceType.LOCAL_LIBRARY
        val srcLabel = if (isFolderFiltered) selectedFolder else when (selectedMediaFilter) {
            LibraryMediaFilter.ALL -> "Local Library"
            LibraryMediaFilter.VIDEOS -> "Local Videos"
            LibraryMediaFilter.AUDIO -> "Audio Library"
        }
        return srcType to srcLabel
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = topNavClearance)
            .testTag("library_screen")
    ) {
        val availableWidth = maxWidth
        val isCompactHeight = maxHeight < 480.dp
        val isLandscapeCompact = isCompactHeight && availableWidth > maxHeight
        val columnCount = computeLibraryGridColumns(availableWidth, viewMode)
        val gridState = rememberLazyGridState()
        var isScrolledDown by remember { mutableStateOf(false) }
        LaunchedEffect(gridState) {
            snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .collect { (index, offset) ->
                    isScrolledDown = when {
                        isScrolledDown -> index > 0 || offset > 24
                        else -> index > 0 || offset > 120
                    }
                }
        }

        val librarySubtitle = if (hasMediaPermission && isLoadingMedia && videos.isEmpty() && audioItems.isEmpty()) {
            "Scanning device media..."
        } else {
            "${videos.size} videos • ${audioItems.size} audio"
        }

        val selectedItems = remember(combinedItems, selectedUris) {
            if (selectedUris.isEmpty()) emptyList()
            else combinedItems.filter { it.uri in selectedUris }
        }

        LaunchedEffect(combinedItems) {
            if (selectedUris.isNotEmpty()) {
                val existing = combinedItems.map { it.uri }.toSet()
                val pruned = selectedUris.intersect(existing)
                if (pruned.size != selectedUris.size) {
                    selectedUris = pruned
                }
            }
        }

        fun toggleSelection(uri: String) {
            selectedUris = if (uri in selectedUris) selectedUris - uri else selectedUris + uri
        }

        fun enterSelectionWith(uri: String) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            selectedUris = selectedUris + uri
        }

        fun requestDeleteItems(items: List<MediaItemModel>) {
            if (items.isEmpty()) return
            confirmDeleteItems = items
        }

        val reducedMotion = PrismTheme.prefersReducedMotion
        Column(modifier = Modifier.fillMaxSize()) {
            // Contextual Selection Action Bar animates in/out cleanly during multi-select
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = expandVertically(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))) +
                    fadeIn(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))),
                exit = shrinkVertically(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion))) +
                    fadeOut(tween(PrismMotion.duration(PrismMotion.FastMs, reducedMotion)))
            ) {
                LibrarySelectionActionBar(
                    selectedCount = selectedItems.size,
                    totalCount = filteredItems.size,
                    sizeSummary = formatSelectionSizeSummary(selectedItems),
                    isLandscapeCompact = isLandscapeCompact,
                    onClose = { selectedUris = emptySet() },
                    onToggleSelectAll = {
                        val allUris = filteredItems.map { it.uri }.toSet()
                        selectedUris = if (allUris.isNotEmpty() && selectedUris.containsAll(allUris)) {
                            emptySet()
                        } else {
                            allUris
                        }
                    },
                    onShareSelected = {
                        launchShareMediaChooser(context, selectedItems)
                    },
                    onDeleteSelected = {
                        requestDeleteItems(selectedItems)
                    }
                )
            }
            if (isSelectionMode) {
                // Header replaced by animated selection bar above
            } else if (isLandscapeCompact) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("library_compact_landscape_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedFolder != "All Folders") {
                        PrismIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "All Folders",
                            onClick = {
                                selectedFolder = "All Folders"
                                if (openedFromFoldersView) {
                                    openedFromFoldersView = false
                                    viewMode = LibraryViewMode.FOLDERS
                                }
                            },
                            size = 44.dp
                        )
                    }
                    Column(modifier = Modifier.width(104.dp)) {
                        Text(
                            text = if (selectedFolder != "All Folders") selectedFolder else "Library",
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = librarySubtitle,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    PrismSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search library...",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("library_search_input")
                    )

                    LibraryViewModeToggle(
                        selectedMode = viewMode,
                        onSelectMode = { mode ->
                            viewMode = mode
                            selectedUris = emptySet()
                            if (mode == LibraryViewMode.FOLDERS) {
                                selectedFolder = "All Folders"
                                openedFromFoldersView = false
                            }
                        },
                        compact = true
                    )

                    LibraryToolbarActions(
                        showSortMenu = showSortMenu,
                        onToggleSortMenu = { showSortMenu = it },
                        sortOption = sortOption,
                        onSelectSort = { sortOption = it },
                        onOpenVault = onOpenVault,
                        onRefresh = onRefresh,
                        onOpenFile = { openDocumentLauncher.launch(arrayOf("video/*", "audio/*")) }
                    )
                }

                // Collapsible secondary filter & folder strip in tight landscape height
                AnimatedVisibility(
                    visible = !isScrolledDown,
                    enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LibraryMediaFilter.entries.forEach { filter ->
                            PrismChip(
                                label = filter.label,
                                selected = selectedMediaFilter == filter,
                                onClick = {
                                    selectedMediaFilter = filter
                                    selectedFolder = "All Folders"
                                    openedFromFoldersView = false
                                },
                                modifier = Modifier.testTag("library_filter_${filter.label.lowercase()}")
                            )
                        }
                        if (viewMode != LibraryViewMode.FOLDERS && folders.size > 1) {
                            folders.drop(1).forEach { folder ->
                                PrismChip(
                                    label = folder,
                                    selected = selectedFolder == folder,
                                    onClick = {
                                        selectedFolder = if (selectedFolder == folder) "All Folders" else folder
                                        openedFromFoldersView = false
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                // Portrait / Medium / Expanded layout
                AnimatedVisibility(
                    visible = !isScrolledDown,
                    enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)) + fadeIn(),
                    exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)) + fadeOut()
                ) {
                    PrismTopBar(
                        title = "Library",
                        subtitle = librarySubtitle,
                        applyStatusBarPadding = false,
                        titleStyle = MaterialTheme.typography.titleLarge,
                        titleMaxLines = 2,
                        subtitleMaxLines = 3,
                        actions = {
                            LibraryToolbarActions(
                                showSortMenu = showSortMenu,
                                onToggleSortMenu = { showSortMenu = it },
                                sortOption = sortOption,
                                onSelectSort = { sortOption = it },
                                onOpenVault = onOpenVault,
                                onRefresh = onRefresh,
                                onOpenFile = { openDocumentLauncher.launch(arrayOf("video/*", "audio/*")) }
                            )
                        }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PrismSearchField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = "Search videos, audio, or folders...",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("library_search_input")
                        )
                        LibraryViewModeToggle(
                            selectedMode = viewMode,
                            onSelectMode = { mode ->
                                viewMode = mode
                                selectedUris = emptySet()
                                if (mode == LibraryViewMode.FOLDERS) {
                                    selectedFolder = "All Folders"
                                    openedFromFoldersView = false
                                }
                            },
                            compact = availableWidth < 460.dp
                        )
                    }

                    PrismSegmentedControl(
                        items = LibraryMediaFilter.entries,
                        selectedItem = selectedMediaFilter,
                        labelProvider = { it.label },
                        onSelect = {
                            selectedMediaFilter = it
                            selectedFolder = "All Folders"
                            openedFromFoldersView = false
                        },
                        testTagPrefix = "library_filter"
                    )
                }

                AnimatedVisibility(
                    visible = viewMode != LibraryViewMode.FOLDERS && folders.size > 1 && !isScrolledDown,
                    enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)) + fadeIn(),
                    exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)) + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        folders.forEach { folder ->
                            PrismChip(
                                label = folder,
                                selected = selectedFolder == folder,
                                onClick = {
                                    selectedFolder = folder
                                    openedFromFoldersView = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            if (viewMode != LibraryViewMode.FOLDERS && filteredItems.isNotEmpty()) {
                val (srcType, srcLabel) = resolveSourceContext()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .testTag("library_quick_action_bar"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PrismButton(
                        text = "Play All",
                        icon = Icons.Default.PlayArrow,
                        style = PrismButtonStyle.PRIMARY,
                        onClick = {
                            launchPlayback(filteredItems, 0, srcType, srcLabel)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("library_play_all_button")
                    )
                    PrismButton(
                        text = "Shuffle",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_repeat),
                        style = PrismButtonStyle.TONAL,
                        onClick = {
                            val shuffled = filteredItems.shuffled()
                            launchPlayback(shuffled, 0, srcType, srcLabel)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("library_shuffle_all_button")
                    )
                    PrismChip(
                        label = sortOption.label,
                        selected = true,
                        onClick = {
                            sortOption = sortOption.next()
                        },
                        leadingIcon = ImageVector.vectorResource(R.drawable.ic_m_sort),
                        modifier = Modifier.testTag("library_quick_sort_chip")
                    )
                }
            }

            // Main content region with spring-driven state transitions
            val contentStateKey = when {
                !hasMediaPermission -> "permission"
                isLoadingMedia && filteredItems.isEmpty() && searchQuery.isBlank() -> "loading_${viewMode.name}"
                viewMode == LibraryViewMode.FOLDERS && folderSummaries.isEmpty() -> "empty"
                viewMode != LibraryViewMode.FOLDERS && filteredItems.isEmpty() -> "empty"
                else -> "content_${viewMode.name}"
            }

            AnimatedContent(
                targetState = contentStateKey,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                    } else {
                        (fadeIn(tween(PrismMotion.EmphasizedMs)) +
                            slideInVertically(
                                initialOffsetY = { 18 },
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                            ) +
                            scaleIn(initialScale = 0.985f, animationSpec = spring(stiffness = Spring.StiffnessMedium)))
                            .togetherWith(fadeOut(tween(PrismMotion.FastMs)))
                    }
                },
                label = "library_content_transition",
                modifier = Modifier.weight(1f)
            ) { stateKey ->
                when {
                    stateKey == "permission" -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            PrismEmptyState(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_video_library),
                                title = "Media Permission Required",
                                description = "Allow PrismPlay to scan your device videos and audio tracks, or open files manually.",
                                actionLabel = "Grant Permission",
                                onActionClick = onRequestMediaPermission
                            )
                        }
                    }

                    stateKey.startsWith("loading_") -> {
                        val shimmerBrush = rememberPrismShimmerBrush()
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columnCount),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("library_loading_state"),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 4.dp,
                                bottom = bottomNavClearance + 40.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            userScrollEnabled = false
                        ) {
                            items(count = 6, key = { "library_skeleton_$it" }) {
                                if (viewMode == LibraryViewMode.LIST) {
                                    PrismMediaListRowSkeleton(shimmerBrush = shimmerBrush)
                                } else {
                                    LibraryGridSkeletonCard(shimmerBrush = shimmerBrush)
                                }
                            }
                        }
                    }

                    stateKey == "empty" -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            PrismEmptyState(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_folder_open),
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
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columnCount),
                            state = gridState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("library_media_grid"),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 4.dp,
                                bottom = bottomNavClearance + 40.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Resume Session & One-Tap Play Next Hero Strip
                            if (continueSuggestion != null) {
                                item(
                                    key = "library_continue_hero",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = { "continue_hero" }
                                ) {
                                    LibraryBingeContinueCard(
                                        suggestion = continueSuggestion,
                                        isLandscapeCompact = isLandscapeCompact,
                                        onResumeCurrent = {
                                            launchPlayback(
                                                queue = continueSuggestion.currentQueue,
                                                index = continueSuggestion.currentIndex,
                                                sourceType = continueSuggestion.sourceType,
                                                sourceLabel = continueSuggestion.sourceLabel,
                                                explicitStartPosMs = continueSuggestion.historyEntry.lastPositionMs
                                            )
                                        },
                                        onPlayNext = {
                                            if (continueSuggestion.nextItem != null) {
                                                launchPlayback(
                                                    queue = continueSuggestion.currentQueue,
                                                    index = continueSuggestion.nextIndex,
                                                    sourceType = continueSuggestion.sourceType,
                                                    sourceLabel = continueSuggestion.sourceLabel,
                                                    explicitStartPosMs = 0L
                                                )
                                            }
                                        }
                                    )
                                }
                            }

                            // Active Folder Breadcrumb Header when drilled into a folder
                            if (selectedFolder != "All Folders" && viewMode != LibraryViewMode.FOLDERS) {
                                item(
                                    key = "library_folder_breadcrumb",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = { "folder_breadcrumb" }
                                ) {
                                    LibraryActiveFolderBanner(
                                        folderName = selectedFolder,
                                        itemCount = filteredItems.size,
                                        onBackToFolders = {
                                            selectedFolder = "All Folders"
                                            if (openedFromFoldersView) {
                                                openedFromFoldersView = false
                                                viewMode = LibraryViewMode.FOLDERS
                                            }
                                        },
                                        onPlayAll = {
                                            val (srcType, srcLabel) = resolveSourceContext()
                                            launchPlayback(filteredItems, 0, srcType, srcLabel)
                                        }
                                    )
                                }
                            }

                            when (viewMode) {
                                LibraryViewMode.FOLDERS -> {
                                    itemsIndexed(
                                        items = folderSummaries,
                                        key = { _, summary -> "folder_${summary.folderName}" },
                                        contentType = { _, _ -> "folder_card" }
                                    ) { _, summary ->
                                        LibraryFolderCard(
                                            summary = summary,
                                            onOpenFolder = {
                                                selectedFolder = summary.folderName
                                                openedFromFoldersView = true
                                                viewMode = LibraryViewMode.GRID
                                            },
                                            onPlayFolder = {
                                                launchPlayback(
                                                    queue = summary.items,
                                                    index = summary.nextPlayIndex,
                                                    sourceType = QueueSourceType.FOLDER,
                                                    sourceLabel = summary.folderName
                                                )
                                            }
                                        )
                                    }
                                }

                                LibraryViewMode.GRID -> {
                                    itemsIndexed(
                                        items = filteredItems,
                                        key = { _, item -> item.uri },
                                        contentType = { _, item -> if (item.isAudio) "audio_grid" else "video_grid" }
                                    ) { index, item ->
                                        val isFav = item.uri in favoriteUris
                                        val entry = historyByUri[item.uri]
                                        val progressData = remember(
                                            item.durationMs,
                                            entry?.durationMs,
                                            entry?.lastPositionMs,
                                            entry?.isCompleted,
                                            entry?.progressPercent
                                        ) {
                                            val effectiveDur = maxOf(item.durationMs, entry?.durationMs ?: 0L)
                                            val progress = when {
                                                entry == null -> null
                                                entry.isCompleted -> 1f
                                                effectiveDur > 0L -> (entry.lastPositionMs.toFloat() / effectiveDur.toFloat()).coerceIn(0f, 1f)
                                                else -> entry.progressPercent
                                            }
                                            val remainingMs = if (entry != null && !entry.isCompleted && effectiveDur > 0L) {
                                                (effectiveDur - entry.lastPositionMs).coerceAtLeast(0L)
                                            } else 0L
                                            progress to remainingMs
                                        }
                                        val progress = progressData.first
                                        val remainingMs = progressData.second
                                        var menuOpen by remember(item.uri) { mutableStateOf(false) }

                                        val isSelected = item.uri in selectedUris
                                        CinematicMediaGridCard(
                                            item = item,
                                            progressFraction = progress,
                                            remainingMs = remainingMs,
                                            isCompleted = entry?.isCompleted == true,
                                            isFavorite = isFav,
                                            compactMeta = isLandscapeCompact,
                                            isSelectionMode = isSelectionMode,
                                            isSelected = isSelected,
                                            onLongClick = { enterSelectionWith(item.uri) },
                                            onFavoriteClick = { onToggleFavorite(item) },
                                            onMoreClick = { menuOpen = true },
                                            menuContent = {
                                                MediaItemOverflowMenu(
                                                    expanded = menuOpen,
                                                    onDismiss = { menuOpen = false },
                                                    isFavorite = isFav,
                                                    canResume = entry != null && !entry.isCompleted && entry.lastPositionMs > 0L,
                                                    onPlayNow = {
                                                        menuOpen = false
                                                        val (srcType, srcLabel) = resolveSourceContext()
                                                        launchPlayback(filteredItems, index, srcType, srcLabel, explicitStartPosMs = 0L)
                                                    },
                                                    onResume = {
                                                        menuOpen = false
                                                        val (srcType, srcLabel) = resolveSourceContext()
                                                        launchPlayback(filteredItems, index, srcType, srcLabel)
                                                    },
                                                    onAddToPlaylist = {
                                                        menuOpen = false
                                                        playlistTargetMedia = item
                                                    },
                                                    onToggleFavorite = {
                                                        menuOpen = false
                                                        onToggleFavorite(item)
                                                    },
                                                    onShare = {
                                                        menuOpen = false
                                                        launchShareMediaChooser(context, listOf(item))
                                                    },
                                                    onSelect = {
                                                        menuOpen = false
                                                        enterSelectionWith(item.uri)
                                                    },
                                                    onDelete = {
                                                        menuOpen = false
                                                        requestDeleteItems(listOf(item))
                                                    }
                                                )
                                            },
                                            onClick = {
                                                if (isSelectionMode) {
                                                    toggleSelection(item.uri)
                                                } else {
                                                    val (srcType, srcLabel) = resolveSourceContext()
                                                    launchPlayback(filteredItems, index, srcType, srcLabel)
                                                }
                                            },
                                            modifier = Modifier.testTag("library_grid_item_${index}")
                                        )
                                    }
                                }

                                LibraryViewMode.LIST -> {
                                    itemsIndexed(
                                        items = filteredItems,
                                        key = { _, item -> item.uri },
                                        contentType = { _, item -> if (item.isAudio) "audio_row" else "video_row" }
                                    ) { index, item ->
                                        val isFav = item.uri in favoriteUris
                                        val entry = historyByUri[item.uri]
                                        val rowMeta = remember(
                                            item.uri,
                                            item.folderName,
                                            item.format,
                                            item.sizeBytes,
                                            item.durationMs,
                                            entry?.durationMs,
                                            entry?.lastPositionMs,
                                            entry?.isCompleted,
                                            entry?.progressPercent
                                        ) {
                                            val effectiveDur = maxOf(item.durationMs, entry?.durationMs ?: 0L)
                                            val progress = when {
                                                entry == null -> null
                                                entry.isCompleted -> 1f
                                                effectiveDur > 0L -> (entry.lastPositionMs.toFloat() / effectiveDur.toFloat()).coerceIn(0f, 1f)
                                                else -> entry.progressPercent
                                            }
                                            val remainingStr = if (entry != null && !entry.isCompleted && entry.progressPercent > 0.01f && effectiveDur > 0L) {
                                                formatLibraryRemainingTime(effectiveDur, entry.lastPositionMs)
                                            } else if (entry?.isCompleted == true) {
                                                "Watched"
                                            } else ""
                                            val subtitle = listOfNotNull(
                                                remainingStr.takeIf { it.isNotBlank() },
                                                item.folderName?.takeIf { it.isNotBlank() },
                                                item.format.takeIf { it.isNotBlank() },
                                                formatLibraryFileSize(item.sizeBytes).takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            progress to subtitle
                                        }
                                        val progress = rowMeta.first
                                        var menuOpen by remember(item.uri) { mutableStateOf(false) }

                                        val isSelected = item.uri in selectedUris
                                        PrismSwipeToActionRow(
                                            enabled = !isSelectionMode,
                                            endActionsWidthDp = 112f,
                                            accessibilityActions = listOf(
                                                CustomAccessibilityAction(
                                                    label = if (isFav) "Remove favorite" else "Add to favorites"
                                                ) {
                                                    onToggleFavorite(item)
                                                    true
                                                },
                                                CustomAccessibilityAction(label = "Delete") {
                                                    requestDeleteItems(listOf(item))
                                                    true
                                                }
                                            ),
                                            backgroundActions = { closeRow ->
                                                Row(
                                                    modifier = Modifier
                                                        .padding(end = 6.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    PrismIconButton(
                                                        icon = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                        contentDescription = if (isFav) "Remove favorite" else "Add to favorites",
                                                        onClick = {
                                                            closeRow()
                                                            onToggleFavorite(item)
                                                        },
                                                        containerColor = colors.accentSoft,
                                                        contentColor = colors.accent,
                                                        borderColor = colors.accent.copy(alpha = 0.3f),
                                                        size = 48.dp
                                                    )
                                                    PrismIconButton(
                                                        icon = Icons.Default.Delete,
                                                        contentDescription = "Delete item",
                                                        onClick = {
                                                            closeRow()
                                                            requestDeleteItems(listOf(item))
                                                        },
                                                        containerColor = colors.dangerSoft,
                                                        contentColor = colors.danger,
                                                        borderColor = colors.danger.copy(alpha = 0.35f),
                                                        size = 48.dp
                                                    )
                                                }
                                            }
                                        ) {
                                            PrismMediaListRow(
                                                title = item.title,
                                                subtitle = rowMeta.second,
                                                uriString = item.uri,
                                                durationMs = item.durationMs,
                                                isStream = false,
                                                isAudio = item.isAudio,
                                                progressFraction = progress,
                                                isFavorite = isFav,
                                                isSelectionMode = isSelectionMode,
                                                isSelected = isSelected,
                                                onLongClick = { enterSelectionWith(item.uri) },
                                                onFavoriteClick = { onToggleFavorite(item) },
                                                onMoreClick = { menuOpen = true },
                                                trailing = {
                                                    MediaItemOverflowMenu(
                                                        expanded = menuOpen,
                                                        onDismiss = { menuOpen = false },
                                                        isFavorite = isFav,
                                                        canResume = entry != null && !entry.isCompleted && entry.lastPositionMs > 0L,
                                                        onPlayNow = {
                                                            menuOpen = false
                                                            val (srcType, srcLabel) = resolveSourceContext()
                                                            launchPlayback(filteredItems, index, srcType, srcLabel, explicitStartPosMs = 0L)
                                                        },
                                                        onResume = {
                                                            menuOpen = false
                                                            val (srcType, srcLabel) = resolveSourceContext()
                                                            launchPlayback(filteredItems, index, srcType, srcLabel)
                                                        },
                                                        onAddToPlaylist = {
                                                            menuOpen = false
                                                            playlistTargetMedia = item
                                                        },
                                                        onToggleFavorite = {
                                                            menuOpen = false
                                                            onToggleFavorite(item)
                                                        },
                                                        onShare = {
                                                            menuOpen = false
                                                            launchShareMediaChooser(context, listOf(item))
                                                        },
                                                        onSelect = {
                                                            menuOpen = false
                                                            enterSelectionWith(item.uri)
                                                        },
                                                        onDelete = {
                                                            menuOpen = false
                                                            requestDeleteItems(listOf(item))
                                                        }
                                                    )
                                                },
                                                onClick = {
                                                    if (isSelectionMode) {
                                                        toggleSelection(item.uri)
                                                    } else {
                                                        val (srcType, srcLabel) = resolveSourceContext()
                                                        launchPlayback(filteredItems, index, srcType, srcLabel)
                                                    }
                                                },
                                                modifier = Modifier.testTag("library_list_item_${index}")
                                            )
                                        }
                                    }
                                }

                                LibraryViewMode.CAROUSEL -> {
                                    item(
                                        key = "library_carousel_deck",
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = { "library_carousel_deck" }
                                    ) {
                                        val deckPagerState = rememberPagerState(
                                            initialPage = 0
                                        ) { filteredItems.size }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("library_carousel_deck"),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            HorizontalPager(
                                                state = deckPagerState,
                                                contentPadding = PaddingValues(horizontal = 24.dp),
                                                pageSpacing = 14.dp,
                                                beyondViewportPageCount = 1,
                                                modifier = Modifier.fillMaxWidth()
                                            ) { pageIndex ->
                                                val item = filteredItems[pageIndex]
                                                val isFav = item.uri in favoriteUris
                                                val entry = historyByUri[item.uri]
                                                val effectiveDur = maxOf(item.durationMs, entry?.durationMs ?: 0L)
                                                val progress = when {
                                                    entry == null -> null
                                                    entry.isCompleted -> 1f
                                                    effectiveDur > 0L -> (entry.lastPositionMs.toFloat() / effectiveDur.toFloat()).coerceIn(0f, 1f)
                                                    else -> entry.progressPercent
                                                }
                                                PrismCard(
                                                    shape = RoundedCornerShape(20.dp),
                                                    borderColor = colors.accent.copy(alpha = 0.35f),
                                                    onClick = {
                                                        val (srcType, srcLabel) = resolveSourceContext()
                                                        launchPlayback(filteredItems, pageIndex, srcType, srcLabel)
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .graphicsLayer {
                                                            val offset = abs(
                                                                (deckPagerState.currentPage - pageIndex) +
                                                                    deckPagerState.currentPageOffsetFraction
                                                            ).coerceIn(0f, 1f)
                                                            val scale = 0.93f + (0.07f * (1f - offset))
                                                            scaleX = scale
                                                            scaleY = scale
                                                            alpha = 0.72f + (0.28f * (1f - offset))
                                                        }
                                                        .testTag("library_carousel_item_${pageIndex}")
                                                ) {
                                                    Column(modifier = Modifier.fillMaxWidth()) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(210.dp)
                                                                .background(colors.surfaceSubtle)
                                                        ) {
                                                            VideoThumbnailPreview(
                                                                uriString = item.uri,
                                                                isStream = false,
                                                                isAudio = item.isAudio,
                                                                title = item.title,
                                                                contentDescription = item.title,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .background(
                                                                        Brush.verticalGradient(
                                                                            colors = listOf(
                                                                                colors.background.copy(alpha = 0.08f),
                                                                                colors.background.copy(alpha = 0.88f)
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
                                                                    text = "${pageIndex + 1} / ${filteredItems.size}",
                                                                    color = colors.accent,
                                                                    containerColor = colors.background.copy(alpha = 0.82f)
                                                                )
                                                                if (item.format.isNotBlank()) {
                                                                    PrismBadge(
                                                                        text = item.format,
                                                                        color = colors.textPrimary,
                                                                        containerColor = colors.background.copy(alpha = 0.82f)
                                                                    )
                                                                }
                                                            }
                                                            if (item.durationMs > 0L) {
                                                                PrismBadge(
                                                                    text = formatDuration(item.durationMs),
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
                                                                    .padding(start = 14.dp, end = 86.dp, bottom = 12.dp)
                                                            ) {
                                                                Text(
                                                                    text = item.title,
                                                                    color = colors.textPrimary,
                                                                    fontFamily = OutfitFontFamily,
                                                                    fontSize = 18.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                val folderLine = remember(item.folderName, item.resolution, item.sizeBytes) {
                                                                    listOfNotNull(
                                                                        item.folderName?.takeIf { it.isNotBlank() },
                                                                        item.resolution?.takeIf { it.isNotBlank() },
                                                                        formatLibraryFileSize(item.sizeBytes).takeIf { it.isNotBlank() }
                                                                    ).joinToString(" · ")
                                                                }
                                                                if (folderLine.isNotBlank()) {
                                                                    Text(
                                                                        text = folderLine,
                                                                        color = colors.textSecondary,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        if (progress != null) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(3.dp)
                                                                    .background(colors.surfaceSubtle)
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .fillMaxWidth(progress)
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
                                                                text = if (entry != null && !entry.isCompleted && entry.lastPositionMs > 0L) "Resume" else "Play",
                                                                icon = Icons.Default.PlayArrow,
                                                                onClick = {
                                                                    val (srcType, srcLabel) = resolveSourceContext()
                                                                    launchPlayback(filteredItems, pageIndex, srcType, srcLabel)
                                                                },
                                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                                            )
                                                            Spacer(modifier = Modifier.weight(1f))
                                                            PrismIconButton(
                                                                icon = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                                contentDescription = if (isFav) "Remove favorite" else "Add favorite",
                                                                onClick = { onToggleFavorite(item) },
                                                                size = 48.dp,
                                                                contentColor = if (isFav) colors.danger else colors.textSecondary
                                                            )
                                                            PrismIconButton(
                                                                icon = ImageVector.vectorResource(R.drawable.ic_m_playlist_add),
                                                                contentDescription = "Add to playlist",
                                                                size = 48.dp,
                                                                onClick = { playlistTargetMedia = item }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "Swipe deck cards horizontally to browse queue (${deckPagerState.currentPage + 1} of ${filteredItems.size})",
                                                color = colors.textSecondary,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.align(Alignment.CenterHorizontally)
                                            )
                                        }
                                    }
                                }

                                LibraryViewMode.TIMELINE -> {
                                    timelineGroups.forEach { group ->
                                        item(
                                            key = "timeline_header_${group.title}",
                                            span = { GridItemSpan(maxLineSpan) },
                                            contentType = { "timeline_header" }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 6.dp, bottom = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = group.title,
                                                    color = colors.textPrimary,
                                                    fontFamily = OutfitFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp
                                                )
                                                PrismBadge(
                                                    text = "${group.items.size}",
                                                    color = colors.accent,
                                                    containerColor = colors.accentSoft
                                                )
                                            }
                                        }

                                        itemsIndexed(
                                            items = group.items,
                                            key = { _, item -> "timeline_${group.title}_${item.uri}" },
                                            contentType = { _, item -> if (item.isAudio) "timeline_audio" else "timeline_video" }
                                        ) { _, item ->
                                            val index = timelineIndexByUri[item.uri] ?: 0
                                            val isFav = item.uri in favoriteUris
                                            val entry = historyByUri[item.uri]
                                            val rowMeta = remember(
                                                item.uri,
                                                item.folderName,
                                                item.format,
                                                item.sizeBytes,
                                                item.durationMs,
                                                entry?.durationMs,
                                                entry?.lastPositionMs,
                                                entry?.isCompleted,
                                                entry?.progressPercent
                                            ) {
                                                val effectiveDur = maxOf(item.durationMs, entry?.durationMs ?: 0L)
                                                val progress = when {
                                                    entry == null -> null
                                                    entry.isCompleted -> 1f
                                                    effectiveDur > 0L -> (entry.lastPositionMs.toFloat() / effectiveDur.toFloat()).coerceIn(0f, 1f)
                                                    else -> entry.progressPercent
                                                }
                                                val subtitle = listOfNotNull(
                                                    item.folderName?.takeIf { it.isNotBlank() },
                                                    item.format.takeIf { it.isNotBlank() },
                                                    formatLibraryFileSize(item.sizeBytes).takeIf { it.isNotBlank() }
                                                ).joinToString(" • ")
                                                progress to subtitle
                                            }
                                            val progress = rowMeta.first
                                            var menuOpen by remember(item.uri) { mutableStateOf(false) }
                                            PrismMediaListRow(
                                                title = item.title,
                                                subtitle = rowMeta.second,
                                                uriString = item.uri,
                                                durationMs = item.durationMs,
                                                isStream = false,
                                                isAudio = item.isAudio,
                                                progressFraction = progress,
                                                isFavorite = isFav,
                                                isSelectionMode = isSelectionMode,
                                                isSelected = item.uri in selectedUris,
                                                onLongClick = { enterSelectionWith(item.uri) },
                                                onFavoriteClick = { onToggleFavorite(item) },
                                                onMoreClick = { menuOpen = true },
                                                trailing = {
                                                    MediaItemOverflowMenu(
                                                        expanded = menuOpen,
                                                        onDismiss = { menuOpen = false },
                                                        isFavorite = isFav,
                                                        canResume = entry != null && !entry.isCompleted && entry.lastPositionMs > 0L,
                                                        onPlayNow = {
                                                            menuOpen = false
                                                            val (srcType, srcLabel) = resolveSourceContext()
                                                            launchPlayback(filteredItems, index, srcType, srcLabel, explicitStartPosMs = 0L)
                                                        },
                                                        onResume = {
                                                            menuOpen = false
                                                            val (srcType, srcLabel) = resolveSourceContext()
                                                            launchPlayback(filteredItems, index, srcType, srcLabel)
                                                        },
                                                        onAddToPlaylist = {
                                                            menuOpen = false
                                                            playlistTargetMedia = item
                                                        },
                                                        onToggleFavorite = {
                                                            menuOpen = false
                                                            onToggleFavorite(item)
                                                        },
                                                        onShare = {
                                                            menuOpen = false
                                                            launchShareMediaChooser(context, listOf(item))
                                                        },
                                                        onSelect = {
                                                            menuOpen = false
                                                            enterSelectionWith(item.uri)
                                                        },
                                                        onDelete = {
                                                            menuOpen = false
                                                            requestDeleteItems(listOf(item))
                                                        }
                                                    )
                                                },
                                                onClick = {
                                                    if (isSelectionMode) {
                                                        toggleSelection(item.uri)
                                                    } else {
                                                        val (srcType, srcLabel) = resolveSourceContext()
                                                        launchPlayback(filteredItems, index, srcType, srcLabel)
                                                    }
                                                },
                                                modifier = Modifier.testTag("library_timeline_item_${index}")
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

    confirmDeleteItems?.let { itemsToDelete ->
        val canMoveToTrash = remember(itemsToDelete) { supportsMediaStoreTrash(itemsToDelete) }
        DeleteMediaConfirmationDialog(
            items = itemsToDelete,
            supportsTrash = canMoveToTrash,
            onMoveToTrash = if (canMoveToTrash) {
                {
                    confirmDeleteItems = null
                    launchMediaStoreSystemRequest(itemsToDelete, moveToTrash = true)
                }
            } else null,
            onConfirm = {
                confirmDeleteItems = null
                coroutineScope.launch {
                    val result = deleteLocalMediaItemsDirect(context, itemsToDelete)
                    withContext(Dispatchers.Main) {
                        if (result.deletedItems.isNotEmpty()) {
                            val deletedSet = result.deletedItems.map { it.uri }.toSet()
                            selectedUris = selectedUris - deletedSet
                            onMediaDeleted(deletedSet)
                            val msg = if (result.deletedItems.size == 1) "Deleted 1 file"
                            else "Deleted ${result.deletedItems.size} files"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                        if (result.failedItems.isNotEmpty()) {
                            Toast.makeText(
                                context,
                                "Could not delete ${result.failedItems.size} file(s)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        if (result.recoverableExceptions.isNotEmpty()) {
                            recoverableDeleteQueue = result.recoverableExceptions
                        }
                        if (result.requiresSystemApprovalItems.isNotEmpty()) {
                            launchMediaStoreSystemRequest(
                                result.requiresSystemApprovalItems,
                                moveToTrash = false
                            )
                        }
                    }
                }
            },
            onDismiss = { confirmDeleteItems = null }
        )
    }
}

@Composable
private fun LibraryToolbarActions(
    showSortMenu: Boolean,
    onToggleSortMenu: (Boolean) -> Unit,
    sortOption: LibrarySortOption,
    onSelectSort: (LibrarySortOption) -> Unit,
    onOpenVault: () -> Unit,
    onRefresh: () -> Unit,
    onOpenFile: () -> Unit
) {
    val colors = PrismTheme.colors
    PrismIconButton(
        icon = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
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
            icon = ImageVector.vectorResource(R.drawable.ic_m_sort),
            contentDescription = "Sort media",
            onClick = { onToggleSortMenu(true) },
            modifier = Modifier.testTag("library_sort_button")
        )
        PrismPopupMenu(
            expanded = showSortMenu,
            onDismissRequest = { onToggleSortMenu(false) }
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
                        onSelectSort(option)
                        onToggleSortMenu(false)
                    }
                )
            }
        }
    }
    PrismIconButton(
        icon = ImageVector.vectorResource(R.drawable.ic_m_folder_open),
        contentDescription = "Open file from storage",
        onClick = onOpenFile,
        containerColor = colors.accentSoft,
        contentColor = colors.accent,
        borderColor = colors.accent.copy(alpha = 0.3f),
        modifier = Modifier.testTag("library_open_file_button")
    )
}

@Composable
private fun LibraryActiveFolderBanner(
    folderName: String,
    itemCount: Int,
    onBackToFolders: () -> Unit,
    onPlayAll: () -> Unit
) {
    val colors = PrismTheme.colors
    PrismCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_folder_breadcrumb"),
        shape = RoundedCornerShape(14.dp),
        containerColor = colors.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onBackToFolders,
                modifier = Modifier.minimumInteractiveComponentSize(),
                shape = RoundedCornerShape(10.dp),
                color = colors.surface
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "All Folders",
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Folders",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folderName,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OutfitFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$itemCount item${if (itemCount == 1) "" else "s"}",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }
            PrismButton(
                text = "Play All",
                icon = Icons.Default.PlayArrow,
                onClick = onPlayAll,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun MediaItemOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isFavorite: Boolean,
    canResume: Boolean,
    onPlayNow: () -> Unit,
    onResume: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = PrismTheme.colors
    PrismPopupMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        if (canResume) {
            DropdownMenuItem(
                text = { Text("Resume Playback", color = colors.textPrimary) },
                leadingIcon = { Icon(Icons.Default.PlayArrow, null, tint = colors.accent) },
                onClick = onResume
            )
        }
        DropdownMenuItem(
            text = { Text(if (canResume) "Play From Start" else "Play Now", color = colors.textPrimary) },
            leadingIcon = { Icon(Icons.Default.PlayArrow, null, tint = colors.textSecondary) },
            onClick = onPlayNow
        )
        DropdownMenuItem(
            text = { Text("Share", color = colors.textPrimary) },
            leadingIcon = { Icon(Icons.Default.Share, null, tint = colors.accent) },
            onClick = onShare
        )
        DropdownMenuItem(
            text = { Text("Select", color = colors.textPrimary) },
            leadingIcon = { Icon(Icons.Default.CheckCircle, null, tint = colors.textSecondary) },
            onClick = onSelect
        )
        DropdownMenuItem(
            text = { Text("Add to Playlist", color = colors.textPrimary) },
            leadingIcon = {
                Icon(ImageVector.vectorResource(R.drawable.ic_m_playlist_add), null, tint = colors.textSecondary)
            },
            onClick = onAddToPlaylist
        )
        DropdownMenuItem(
            text = { Text(if (isFavorite) "Remove Favorite" else "Add to Favorites", color = colors.textPrimary) },
            leadingIcon = {
                Icon(
                    if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    null,
                    tint = if (isFavorite) colors.danger else colors.textSecondary
                )
            },
            onClick = onToggleFavorite
        )
        DropdownMenuItem(
            text = { Text("Delete", color = colors.danger) },
            leadingIcon = { Icon(Icons.Default.Delete, null, tint = colors.danger) },
            onClick = onDelete
        )
    }
}
