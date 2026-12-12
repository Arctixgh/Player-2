package com.example.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.model.MediaItemModel
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistItemEntity
import com.example.data.model.StreamBookmarkEntity
import com.example.ui.components.LocalSheetWideLayout
import com.example.ui.components.PrismBottomSheet
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.VideoThumbnailPreview
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PlusJakartaFontFamily
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpNextQueueDrawer(
    queueState: PlaybackQueueState,
    currentPositionMs: Long,
    currentDurationMs: Long,
    localMediaItems: List<MediaItemModel>,
    playlists: List<PlaylistEntity>,
    getPlaylistItems: (Long) -> Flow<List<PlaylistItemEntity>>,
    bookmarks: List<StreamBookmarkEntity>,
    onPlayItemAt: (Int) -> Unit,
    onReorderUpcoming: (Int, Int) -> Unit,
    onRemoveItemAt: (Int) -> Unit,
    onClearUpcoming: () -> Unit,
    onAddItemsToQueue: (List<MediaItemModel>) -> Unit,
    onDismiss: () -> Unit
) {
    var showAddPicker by remember { mutableStateOf(false) }

    if (showAddPicker) {
        BackHandler { showAddPicker = false }
        AddVideosToQueueSheet(
            existingQueueUris = remember(queueState.items) { queueState.items.map { it.uri }.toSet() },
            localMediaItems = localMediaItems,
            playlists = playlists,
            getPlaylistItems = getPlaylistItems,
            bookmarks = bookmarks,
            onAddItems = { selected ->
                onAddItemsToQueue(selected)
                showAddPicker = false
            },
            onDismiss = { showAddPicker = false }
        )
        return
    }

    val isWide = LocalSheetWideLayout.current
    val currentItem = queueState.currentItem
    val upcomingItems = queueState.upcomingItems
    val latestUpcoming by rememberUpdatedState(upcomingItems)
    var draggingItemKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowSwapThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }

    val subtitleText = buildString {
        append(queueState.sourceLabel.ifBlank { queueState.sourceType.label })
        if (queueState.positionLabel.isNotBlank()) {
            append(" • ")
            append(queueState.positionLabel)
        }
        if (upcomingItems.isNotEmpty()) {
            append(" • ${upcomingItems.size} upcoming")
        }
    }

    PrismBottomSheet(
        title = "Up Next",
        subtitle = subtitleText,
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("up_next_queue_drawer"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Queue Source + Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = PlayerPalette.surfaceSubtle,
                    border = BorderStroke(1.dp, PlayerPalette.border)
                ) {
                    Text(
                        text = queueState.sourceLabel.ifBlank { queueState.sourceType.label },
                        color = PlayerPalette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                if (!queueState.isLiveChannelQueue) {
                    Surface(
                        onClick = { showAddPicker = true },
                        shape = RoundedCornerShape(10.dp),
                        color = PlayerPalette.accentSoft,
                        border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("queue_add_videos_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add videos to queue",
                                tint = PlayerPalette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Add Videos",
                                color = PlayerPalette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                    }
                }

                if (upcomingItems.isNotEmpty()) {
                    Surface(
                        onClick = onClearUpcoming,
                        shape = RoundedCornerShape(10.dp),
                        color = PlayerPalette.surfaceSubtle,
                        border = BorderStroke(1.dp, PlayerPalette.border),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("queue_clear_upcoming_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Clear upcoming queue",
                                tint = PlayerPalette.danger,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Clear",
                                color = PlayerPalette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                    }
                }
            }

            // Now Playing Card
            if (currentItem != null) {
                val displayDur = currentDurationMs.takeIf { it > 0L } ?: currentItem.durationMs
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PlayerPalette.accentSoft,
                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("queue_now_playing_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 76.dp, height = 46.dp)
                                .clip(RoundedCornerShape(8.dp))
                        ) {
                            VideoThumbnailPreview(
                                uriString = currentItem.uri,
                                isStream = currentItem.isStream,
                                isAudio = currentItem.isAudio,
                                title = currentItem.title,
                                contentDescription = currentItem.title,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(PlayerPalette.scrimBottom)
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = if (queueState.isLiveChannelQueue) "LIVE" else if (displayDur > 0L) formatDuration(displayDur) else "STREAM",
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 9.sp,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = "Now playing",
                                    tint = PlayerPalette.accent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "NOW PLAYING • #${queueState.currentIndex + 1}",
                                    color = PlayerPalette.accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                            Text(
                                text = currentItem.title,
                                color = PlayerPalette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (displayDur > 0L && !queueState.isLiveChannelQueue) {
                                Text(
                                    text = "${formatDuration(currentPositionMs)} / ${formatDuration(displayDur)}",
                                    color = PlayerPalette.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                        }
                    }
                }
            }

            // Upcoming Queue List or Empty State
            val listMaxHeight = if (isWide) 240.dp else 360.dp
            if (upcomingItems.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PlayerPalette.surfaceSubtle,
                    border = BorderStroke(1.dp, PlayerPalette.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("queue_empty_state")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            tint = PlayerPalette.textMuted,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = if (queueState.isLiveChannelQueue) "No Upcoming Channels" else "Nothing Up Next",
                            color = PlayerPalette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily
                        )
                        Text(
                            text = if (queueState.isLiveChannelQueue) {
                                "You are on the last channel in this playlist slice."
                            } else {
                                "Add videos from your device library, playlists, or stream bookmarks to keep watching automatically."
                            },
                            color = PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily
                        )
                        if (!queueState.isLiveChannelQueue) {
                            Spacer(modifier = Modifier.height(4.dp))
                            PrismButton(
                                text = "Add Videos",
                                onClick = { showAddPicker = true },
                                modifier = Modifier.testTag("queue_empty_add_button")
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = listMaxHeight)
                        .testTag("queue_upcoming_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 6.dp)
                ) {
                    itemsIndexed(
                        items = upcomingItems,
                        key = { upcomingIdx, item -> "${queueState.currentIndex + 1 + upcomingIdx}_${item.uri}" }
                    ) { upcomingIdx, item ->
                        val absoluteIndex = queueState.currentIndex + 1 + upcomingIdx
                        val itemKey = "${item.uri}_$upcomingIdx"
                        val isDragging = draggingItemKey == item.uri

                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value == SwipeToDismissBoxValue.EndToStart || value == SwipeToDismissBoxValue.StartToEnd) {
                                    onRemoveItemAt(absoluteIndex)
                                    true
                                } else {
                                    false
                                }
                            }
                        )

                        SwipeToDismissBox(
                            state = dismissState,
                            backgroundContent = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PlayerPalette.danger.copy(alpha = 0.22f))
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Text(
                                        text = "Remove",
                                        color = PlayerPalette.danger,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = PlusJakartaFontFamily
                                    )
                                }
                            }
                        ) {
                            Surface(
                                onClick = {
                                    onPlayItemAt(absoluteIndex)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isDragging) PlayerPalette.surfaceElevated else PlayerPalette.surfaceSubtle,
                                border = BorderStroke(
                                    1.dp,
                                    if (isDragging) PlayerPalette.accent else PlayerPalette.border
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragging) 2f else 0f)
                                    .graphicsLayer {
                                        if (isDragging) {
                                            translationY = dragOffsetY
                                            scaleX = 1.02f
                                            scaleY = 1.02f
                                        }
                                    }
                                    .testTag("queue_item_row_$upcomingIdx")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Drag Handle for Reordering Upcoming Items
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .pointerInput(item.uri) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        draggingItemKey = item.uri
                                                        dragOffsetY = 0f
                                                    },
                                                    onDragEnd = {
                                                        draggingItemKey = null
                                                        dragOffsetY = 0f
                                                    },
                                                    onDragCancel = {
                                                        draggingItemKey = null
                                                        dragOffsetY = 0f
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragOffsetY += dragAmount.y
                                                        val currentIdx = latestUpcoming.indexOfFirst { it.uri == item.uri }
                                                        if (currentIdx >= 0) {
                                                            if (dragOffsetY > rowSwapThresholdPx && currentIdx < latestUpcoming.lastIndex) {
                                                                onReorderUpcoming(currentIdx, currentIdx + 1)
                                                                dragOffsetY -= rowSwapThresholdPx
                                                            } else if (dragOffsetY < -rowSwapThresholdPx && currentIdx > 0) {
                                                                onReorderUpcoming(currentIdx, currentIdx - 1)
                                                                dragOffsetY += rowSwapThresholdPx
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                            .testTag("queue_drag_handle_$upcomingIdx"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DragHandle,
                                            contentDescription = "Reorder ${item.title}",
                                            tint = if (isDragging) PlayerPalette.accent else PlayerPalette.textMuted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(width = 68.dp, height = 42.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    ) {
                                        VideoThumbnailPreview(
                                            uriString = item.uri,
                                            isStream = item.isStream,
                                            isAudio = item.isAudio,
                                            title = item.title,
                                            contentDescription = item.title,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            color = PlayerPalette.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = OutfitFontFamily,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "#${absoluteIndex + 1}",
                                                color = PlayerPalette.accent,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = JetBrainsMonoFontFamily
                                            )
                                            val durLabel = when {
                                                queueState.isLiveChannelQueue -> "LIVE"
                                                item.durationMs > 0L -> formatDuration(item.durationMs)
                                                item.isStream -> "Stream"
                                                else -> item.format.ifBlank { "Media" }
                                            }
                                            Text(
                                                text = "• $durLabel",
                                                color = PlayerPalette.textSecondary,
                                                fontSize = 11.sp,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = { onRemoveItemAt(absoluteIndex) },
                                        shape = CircleShape,
                                        color = Color.Transparent,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("queue_remove_button_$upcomingIdx")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Remove ${item.title} from queue",
                                                tint = PlayerPalette.textMuted,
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
        }
    }
}

private enum class QueueAddSourceTab(val label: String) {
    LOCAL("Library"),
    PLAYLISTS("Playlists"),
    BOOKMARKS("Bookmarks")
}

@Composable
private fun AddVideosToQueueSheet(
    existingQueueUris: Set<String>,
    localMediaItems: List<MediaItemModel>,
    playlists: List<PlaylistEntity>,
    getPlaylistItems: (Long) -> Flow<List<PlaylistItemEntity>>,
    bookmarks: List<StreamBookmarkEntity>,
    onAddItems: (List<MediaItemModel>) -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableStateOf(QueueAddSourceTab.LOCAL) }
    var selectedPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var selectedUris by remember { mutableStateOf<Set<String>>(emptySet()) }

    val availablePool = remember(localMediaItems, bookmarks) {
        buildMap<String, MediaItemModel> {
            localMediaItems.forEach { put(it.uri, it) }
            bookmarks.forEach { bm ->
                val headers = buildMap<String, String> {
                    bm.userAgent?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
                    bm.referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
                    bm.authHeader?.takeIf { it.isNotBlank() }?.let { put("Authorization", it) }
                }
                put(bm.url, MediaItemModel(uri = bm.url, title = bm.title, isStream = true, headers = headers))
            }
        }
    }
    var selectedPlaylistModels by remember { mutableStateOf<Map<String, MediaItemModel>>(emptyMap()) }

    PrismBottomSheet(
        title = "Add Videos to Queue",
        subtitle = if (selectedUris.isEmpty()) "Select videos from Library, Playlists, or Bookmarks" else "${selectedUris.size} selected",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("add_videos_to_queue_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QueueAddSourceTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Surface(
                        onClick = {
                            activeTab = tab
                            selectedPlaylist = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) PlayerPalette.accentSoft else PlayerPalette.surfaceSubtle,
                        border = BorderStroke(1.dp, if (selected) PlayerPalette.accent else PlayerPalette.border),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = tab.label,
                                color = if (selected) PlayerPalette.accent else PlayerPalette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                    }
                }
            }

            val listModifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)

            when (activeTab) {
                QueueAddSourceTab.LOCAL -> {
                    if (localMediaItems.isEmpty()) {
                        Text(
                            text = "No local videos or audio files found on this device.",
                            color = PlayerPalette.textSecondary,
                            fontSize = 13.sp,
                            fontFamily = PlusJakartaFontFamily,
                            modifier = Modifier.padding(vertical = 18.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = listModifier,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(localMediaItems, key = { _, m -> m.uri }) { _, media ->
                                val alreadyQueued = media.uri in existingQueueUris
                                val isSelected = media.uri in selectedUris
                                PickerMediaRow(
                                    title = media.title,
                                    subtitle = buildString {
                                        media.folderName?.takeIf { it.isNotBlank() }?.let { append("$it • ") }
                                        append(if (media.durationMs > 0L) formatDuration(media.durationMs) else media.format)
                                    },
                                    uri = media.uri,
                                    isStream = false,
                                    isAudio = media.isAudio,
                                    alreadyQueued = alreadyQueued,
                                    isSelected = isSelected,
                                    onToggle = {
                                        if (!alreadyQueued) {
                                            selectedUris = if (isSelected) selectedUris - media.uri else selectedUris + media.uri
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                QueueAddSourceTab.PLAYLISTS -> {
                    val activePl = selectedPlaylist
                    if (activePl == null) {
                        if (playlists.isEmpty()) {
                            Text(
                                text = "No saved playlists yet.",
                                color = PlayerPalette.textSecondary,
                                fontSize = 13.sp,
                                fontFamily = PlusJakartaFontFamily,
                                modifier = Modifier.padding(vertical = 18.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = listModifier,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(playlists, key = { _, pl -> pl.id }) { _, pl ->
                                    Surface(
                                        onClick = { selectedPlaylist = pl },
                                        shape = RoundedCornerShape(12.dp),
                                        color = PlayerPalette.surfaceSubtle,
                                        border = BorderStroke(1.dp, PlayerPalette.border),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlaylistPlay,
                                                contentDescription = null,
                                                tint = PlayerPalette.accent
                                            )
                                            Text(
                                                text = pl.name,
                                                color = PlayerPalette.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = OutfitFontFamily,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "Open",
                                                color = PlayerPalette.accent,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val plItems by remember(activePl.id) { getPlaylistItems(activePl.id) }
                            .collectAsState(initial = emptyList())
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                onClick = { selectedPlaylist = null },
                                shape = RoundedCornerShape(8.dp),
                                color = PlayerPalette.surfaceSubtle
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back to playlists",
                                        tint = PlayerPalette.textPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = activePl.name,
                                        color = PlayerPalette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            if (plItems.isNotEmpty()) {
                                PrismButton(
                                    text = "Queue All",
                                    style = PrismButtonStyle.TONAL,
                                    onClick = {
                                        val models = plItems.map {
                                            MediaItemModel(
                                                uri = it.uri,
                                                title = it.title,
                                                durationMs = it.durationMs,
                                                isStream = it.uri.startsWith("http")
                                            )
                                        }
                                        onAddItems(models)
                                    }
                                )
                            }
                        }
                        LazyColumn(
                            modifier = listModifier,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(plItems, key = { _, it -> it.id }) { _, item ->
                                val alreadyQueued = item.uri in existingQueueUris
                                val isSelected = item.uri in selectedUris
                                val model = MediaItemModel(
                                    uri = item.uri,
                                    title = item.title,
                                    durationMs = item.durationMs,
                                    isStream = item.uri.startsWith("http")
                                )
                                PickerMediaRow(
                                    title = item.title,
                                    subtitle = if (item.durationMs > 0L) formatDuration(item.durationMs) else "Saved item",
                                    uri = item.uri,
                                    isStream = model.isStream,
                                    isAudio = false,
                                    alreadyQueued = alreadyQueued,
                                    isSelected = isSelected,
                                    onToggle = {
                                        if (!alreadyQueued) {
                                            selectedPlaylistModels = selectedPlaylistModels + (item.uri to model)
                                            selectedUris = if (isSelected) selectedUris - item.uri else selectedUris + item.uri
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                QueueAddSourceTab.BOOKMARKS -> {
                    if (bookmarks.isEmpty()) {
                        Text(
                            text = "No saved stream bookmarks yet.",
                            color = PlayerPalette.textSecondary,
                            fontSize = 13.sp,
                            fontFamily = PlusJakartaFontFamily,
                            modifier = Modifier.padding(vertical = 18.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = listModifier,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(bookmarks, key = { _, bm -> bm.id }) { _, bm ->
                                val alreadyQueued = bm.url in existingQueueUris
                                val isSelected = bm.url in selectedUris
                                PickerMediaRow(
                                    title = bm.title,
                                    subtitle = bm.url,
                                    uri = bm.url,
                                    isStream = true,
                                    isAudio = false,
                                    alreadyQueued = alreadyQueued,
                                    isSelected = isSelected,
                                    onToggle = {
                                        if (!alreadyQueued) {
                                            selectedUris = if (isSelected) selectedUris - bm.url else selectedUris + bm.url
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Back",
                    style = PrismButtonStyle.TONAL,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = if (selectedUris.isEmpty()) "Add Selected" else "Add (${selectedUris.size})",
                    enabled = selectedUris.isNotEmpty(),
                    onClick = {
                        val combined = availablePool + selectedPlaylistModels
                        val items = selectedUris.mapNotNull { combined[it] }
                        if (items.isNotEmpty()) {
                            onAddItems(items)
                        } else {
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_add_videos_to_queue_button")
                )
            }
        }
    }
}

@Composable
private fun PickerMediaRow(
    title: String,
    subtitle: String,
    uri: String,
    isStream: Boolean,
    isAudio: Boolean,
    alreadyQueued: Boolean,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        onClick = onToggle,
        enabled = !alreadyQueued,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) PlayerPalette.accentSoft else PlayerPalette.surfaceSubtle,
        border = BorderStroke(
            1.dp,
            if (isSelected) PlayerPalette.accent else PlayerPalette.border
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 58.dp, height = 36.dp)
                    .clip(RoundedCornerShape(6.dp))
            ) {
                VideoThumbnailPreview(
                    uriString = uri,
                    isStream = isStream,
                    isAudio = isAudio,
                    title = title,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = PlayerPalette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = OutfitFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = PlayerPalette.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            when {
                alreadyQueued -> {
                    Text(
                        text = "In Queue",
                        color = PlayerPalette.textMuted,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
                isSelected -> {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = PlayerPalette.accent
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Select $title",
                        tint = PlayerPalette.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun AutoPlayCountdownOverlay(
    countdown: AutoPlayCountdownState?,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = countdown != null,
        enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
            slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 3 },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 3 },
        modifier = modifier
    ) {
        if (countdown == null) return@AnimatedVisibility
        val progress = (countdown.remainingSeconds.toFloat() / countdown.totalSeconds.coerceAtLeast(1).toFloat())
            .coerceIn(0f, 1f)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = PlayerPalette.surface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.65f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .testTag("autoplay_countdown_overlay")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 78.dp, height = 46.dp)
                            .clip(RoundedCornerShape(10.dp))
                    ) {
                        VideoThumbnailPreview(
                            uriString = countdown.nextItem.uri,
                            isStream = countdown.nextItem.isStream,
                            isAudio = countdown.nextItem.isAudio,
                            title = countdown.nextItem.title,
                            contentDescription = countdown.nextItem.title,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "UP NEXT",
                            color = PlayerPalette.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                        Text(
                            text = "Next: ${countdown.nextItem.title}",
                            color = PlayerPalette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("autoplay_next_title")
                        )
                        Text(
                            text = "Playing in ${countdown.remainingSeconds} ${if (countdown.remainingSeconds == 1) "second" else "seconds"}...",
                            color = PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily,
                            modifier = Modifier.testTag("autoplay_countdown_seconds")
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { progress },
                    color = PlayerPalette.accent,
                    trackColor = PlayerPalette.surfaceElevated,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PrismButton(
                        text = "Cancel",
                        style = PrismButtonStyle.TONAL,
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("autoplay_cancel_button")
                    )
                    PrismButton(
                        text = "Play Now",
                        onClick = onPlayNow,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("autoplay_play_now_button")
                    )
                }
            }
        }
    }
}
