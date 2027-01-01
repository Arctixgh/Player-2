package com.prismplay.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import com.prismplay.ui.theme.PrismMotion
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.PlaylistEntity
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.player.QueueSourceType
import com.prismplay.player.formatDuration
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismDialog
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismShimmerBar
import com.prismplay.ui.components.PrismTextField
import com.prismplay.ui.components.VideoThumbnailPreview
import com.prismplay.ui.components.rememberPrismShimmerBrush
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismTheme

internal enum class LibraryViewMode(val label: String) {
    GRID("Grid"),
    CAROUSEL("Deck"),
    FOLDERS("Folders"),
    LIST("List"),
    TIMELINE("Timeline")
}

internal data class LibraryTimelineGroup(
    val title: String,
    val items: List<MediaItemModel>
)

internal fun buildLibraryTimelineGroups(
    items: List<MediaItemModel>,
    nowEpochSec: Long = System.currentTimeMillis() / 1000L
): List<LibraryTimelineGroup> {
    if (items.isEmpty()) return emptyList()
    val daySec = 86_400L
    val weekSec = 7L * daySec
    val monthSec = 30L * daySec

    val today = mutableListOf<MediaItemModel>()
    val thisWeek = mutableListOf<MediaItemModel>()
    val thisMonth = mutableListOf<MediaItemModel>()
    val earlier = mutableListOf<MediaItemModel>()

    items.forEach { item ->
        val age = (nowEpochSec - item.dateAddedSec).coerceAtLeast(0L)
        when {
            item.dateAddedSec > 0L && age <= daySec -> today += item
            item.dateAddedSec > 0L && age <= weekSec -> thisWeek += item
            item.dateAddedSec > 0L && age <= monthSec -> thisMonth += item
            else -> earlier += item
        }
    }

    return buildList {
        if (today.isNotEmpty()) add(LibraryTimelineGroup("Today", today))
        if (thisWeek.isNotEmpty()) add(LibraryTimelineGroup("This Week", thisWeek))
        if (thisMonth.isNotEmpty()) add(LibraryTimelineGroup("This Month", thisMonth))
        if (earlier.isNotEmpty()) add(LibraryTimelineGroup("Earlier", earlier))
    }
}

internal enum class LibrarySortOption(val label: String) {
    RECENT("Recently Added"),
    NAME("Title (A-Z)"),
    DURATION("Duration"),
    SIZE("File Size");

    fun next(): LibrarySortOption {
        val entries = entries
        val nextIdx = (entries.indexOf(this) + 1) % entries.size
        return entries[nextIdx]
    }
}

internal enum class LibraryMediaFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    AUDIO("Audio")
}

internal data class LibraryFolderSummary(
    val folderName: String,
    val items: List<MediaItemModel>,
    val videoCount: Int,
    val audioCount: Int,
    val totalDurationMs: Long,
    val totalSizeBytes: Long,
    val previewItems: List<MediaItemModel>,
    val inProgressCount: Int,
    val completedCount: Int,
    val folderProgressFraction: Float,
    val nextPlayIndex: Int
)

internal data class LibraryContinueSuggestion(
    val currentItem: MediaItemModel,
    val historyEntry: WatchHistoryEntity,
    val progressFraction: Float,
    val remainingMs: Long,
    val currentQueue: List<MediaItemModel>,
    val currentIndex: Int,
    val nextItem: MediaItemModel?,
    val nextIndex: Int,
    val sourceType: QueueSourceType,
    val sourceLabel: String
)

internal fun computeLibraryGridColumns(widthDp: Dp, viewMode: LibraryViewMode): Int = when (viewMode) {
    LibraryViewMode.CAROUSEL, LibraryViewMode.TIMELINE -> 1
    LibraryViewMode.LIST -> if (widthDp >= 600.dp) 2 else 1
    LibraryViewMode.FOLDERS -> when {
        widthDp >= 960.dp -> 4
        widthDp >= 560.dp -> 3
        else -> 2
    }
    LibraryViewMode.GRID -> when {
        widthDp >= 960.dp -> 4
        widthDp >= 560.dp -> 3
        else -> 2
    }
}

internal fun buildLibraryFolderSummaries(
    items: List<MediaItemModel>,
    historyByUri: Map<String, WatchHistoryEntity>
): List<LibraryFolderSummary> {
    if (items.isEmpty()) return emptyList()
    return items
        .groupBy { it.folderName?.takeIf { name -> name.isNotBlank() } ?: "Device Storage" }
        .entries
        .map { (folderName, folderItems) ->
            var videoCount = 0
            var audioCount = 0
            var totalDurationMs = 0L
            var totalSizeBytes = 0L
            var inProgressCount = 0
            var completedCount = 0
            var progressAccum = 0f
            var firstInProgressIdx = -1
            var firstUnwatchedIdx = -1

            folderItems.forEachIndexed { idx, item ->
                if (item.isAudio) audioCount++ else videoCount++
                totalDurationMs += item.durationMs.coerceAtLeast(0L)
                totalSizeBytes += item.sizeBytes.coerceAtLeast(0L)
                val entry = historyByUri[item.uri]
                if (entry != null) {
                    if (entry.isCompleted) {
                        completedCount++
                        progressAccum += 1f
                    } else if (entry.progressPercent > 0.01f) {
                        inProgressCount++
                        progressAccum += entry.progressPercent
                        if (firstInProgressIdx == -1) firstInProgressIdx = idx
                    } else if (firstUnwatchedIdx == -1) {
                        firstUnwatchedIdx = idx
                    }
                } else if (firstUnwatchedIdx == -1) {
                    firstUnwatchedIdx = idx
                }
            }

            val folderProgress = if (folderItems.isNotEmpty()) {
                (progressAccum / folderItems.size.toFloat()).coerceIn(0f, 1f)
            } else 0f

            val nextIdx = when {
                firstInProgressIdx >= 0 -> firstInProgressIdx
                firstUnwatchedIdx >= 0 -> firstUnwatchedIdx
                else -> 0
            }

            LibraryFolderSummary(
                folderName = folderName,
                items = folderItems,
                videoCount = videoCount,
                audioCount = audioCount,
                totalDurationMs = totalDurationMs,
                totalSizeBytes = totalSizeBytes,
                previewItems = folderItems.take(3),
                inProgressCount = inProgressCount,
                completedCount = completedCount,
                folderProgressFraction = folderProgress,
                nextPlayIndex = nextIdx
            )
        }
        .sortedBy { it.folderName.lowercase() }
}

internal fun resolveLibraryContinueSuggestion(
    scopedItems: List<MediaItemModel>,
    allItems: List<MediaItemModel>,
    watchHistory: List<WatchHistoryEntity>,
    selectedFolder: String,
    selectedMediaFilter: LibraryMediaFilter
): LibraryContinueSuggestion? {
    if (watchHistory.isEmpty() || (scopedItems.isEmpty() && allItems.isEmpty())) return null
    val activeList = scopedItems.ifEmpty { if (selectedFolder == "All Folders") allItems else emptyList() }
    if (activeList.isEmpty()) return null

    val indexByUri = HashMap<String, Int>(activeList.size)
    activeList.forEachIndexed { idx, item -> indexByUri.putIfAbsent(item.uri, idx) }

    val sortedHistory = watchHistory.sortedByDescending { it.updatedAt }
    for (entry in sortedHistory) {
        val idx = indexByUri[entry.uri] ?: continue
        val currentItem = activeList[idx]
        val effectiveDuration = maxOf(currentItem.durationMs, entry.durationMs)
        val fraction = if (effectiveDuration > 0L) {
            (entry.lastPositionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
        } else entry.progressPercent
        val hasResume = !entry.isCompleted && fraction > 0.01f
        val nextIdx = idx + 1
        val nextItem = activeList.getOrNull(nextIdx)

        // Surface if actively in progress OR just completed with a Next Up episode queued
        if (!hasResume && (!entry.isCompleted || nextItem == null)) continue

        val isFolderFiltered = selectedFolder != "All Folders"
        val sourceType = if (isFolderFiltered) QueueSourceType.FOLDER else QueueSourceType.LOCAL_LIBRARY
        val sourceLabel = if (isFolderFiltered) selectedFolder else when (selectedMediaFilter) {
            LibraryMediaFilter.ALL -> "Local Library"
            LibraryMediaFilter.VIDEOS -> "Local Videos"
            LibraryMediaFilter.AUDIO -> "Audio Library"
        }

        return LibraryContinueSuggestion(
            currentItem = currentItem,
            historyEntry = entry,
            progressFraction = if (entry.isCompleted) 1f else fraction,
            remainingMs = if (entry.isCompleted) 0L else (effectiveDuration - entry.lastPositionMs).coerceAtLeast(0L),
            currentQueue = activeList,
            currentIndex = idx,
            nextItem = nextItem,
            nextIndex = nextIdx,
            sourceType = sourceType,
            sourceLabel = sourceLabel
        )
    }
    return null
}

internal fun formatLibraryRemainingTime(durationMs: Long, positionMs: Long): String {
    val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
    if (remainingMs <= 0L) return ""
    val totalMinutes = remainingMs / 60_000L
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours > 0L -> "${hours}h ${mins}m left"
        totalMinutes >= 1L -> "${totalMinutes}m left"
        else -> "${(remainingMs / 1_000L).coerceAtLeast(1L)}s left"
    }
}

internal fun formatLibraryFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format("%.1f GB", mb / 1024.0)
    } else {
        String.format("%.1f MB", mb)
    }
}

@Composable
internal fun LibraryViewModeToggle(
    selectedMode: LibraryViewMode,
    onSelectMode: (LibraryViewMode) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    Surface(
        modifier = modifier.height(if (compact) 40.dp else 44.dp),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LibraryViewMode.entries.forEach { mode ->
                val selected = mode == selectedMode
                val iconRes = when (mode) {
                    LibraryViewMode.GRID -> R.drawable.ic_m_grid_view
                    LibraryViewMode.CAROUSEL -> R.drawable.ic_m_view_carousel
                    LibraryViewMode.FOLDERS -> R.drawable.ic_m_folder
                    LibraryViewMode.LIST -> R.drawable.ic_m_view_list
                    LibraryViewMode.TIMELINE -> R.drawable.ic_m_view_timeline
                }
                val tag = when (mode) {
                    LibraryViewMode.GRID -> "library_view_grid"
                    LibraryViewMode.CAROUSEL -> "library_view_carousel"
                    LibraryViewMode.FOLDERS -> "library_view_folders"
                    LibraryViewMode.LIST -> "library_view_list"
                    LibraryViewMode.TIMELINE -> "library_view_timeline"
                }
                Surface(
                    onClick = { onSelectMode(mode) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(if (compact) 34.dp else 38.dp)
                        .testTag(tag),
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) colors.surface else Color.Transparent,
                    border = if (selected) {
                        androidx.compose.foundation.BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f))
                    } else null
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (compact) 8.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(iconRes),
                            contentDescription = mode.label,
                            tint = if (selected) colors.accent else colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        if (!compact) {
                            Text(
                                text = mode.label,
                                color = if (selected) colors.textPrimary else colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LibraryBingeContinueCard(
    suggestion: LibraryContinueSuggestion,
    isLandscapeCompact: Boolean,
    onResumeCurrent: () -> Unit,
    onPlayNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    var showDetails by remember(suggestion.currentItem.uri, suggestion.historyEntry.isCompleted) {
        mutableStateOf(false)
    }
    val nextCandidate = suggestion.nextItem
    val isUpNextOnly = suggestion.historyEntry.isCompleted && nextCandidate != null
    val focusItem = if (isUpNextOnly) nextCandidate else suggestion.currentItem
    val eyebrow = if (isUpNextOnly) "UP NEXT IN QUEUE" else "CONTINUE WATCHING"
    val bannerMeta = remember(
        focusItem.uri,
        focusItem.folderName,
        focusItem.format,
        focusItem.durationMs,
        suggestion.currentItem.durationMs,
        suggestion.historyEntry.durationMs,
        suggestion.historyEntry.lastPositionMs,
        suggestion.progressFraction,
        isUpNextOnly
    ) {
        val effectiveDur = maxOf(suggestion.currentItem.durationMs, suggestion.historyEntry.durationMs)
        val remainingLabel = if (!isUpNextOnly) {
            formatLibraryRemainingTime(effectiveDur, suggestion.historyEntry.lastPositionMs)
        } else ""
        val pct = (suggestion.progressFraction * 100f).toInt().coerceIn(0, 100)
        val compactMeta = if (isUpNextOnly) {
            focusItem.folderName?.takeIf { it.isNotBlank() }
                ?: focusItem.format.takeIf { it.isNotBlank() && it != "AUTO" }.orEmpty()
        } else {
            listOfNotNull(
                remainingLabel.takeIf { it.isNotBlank() },
                "$pct%".takeIf { pct > 0 }
            ).joinToString(" · ")
        }
        val detailParts = listOfNotNull(
            if (!isUpNextOnly && suggestion.historyEntry.lastPositionMs > 0L) {
                "Paused ${formatDuration(suggestion.historyEntry.lastPositionMs)}"
            } else null,
            if (focusItem.durationMs > 0L) "Length ${formatDuration(focusItem.durationMs)}" else null,
            focusItem.folderName?.takeIf { it.isNotBlank() },
            focusItem.format.takeIf { it.isNotBlank() && it != "AUTO" }
        ).joinToString(" • ")
        compactMeta to detailParts
    }
    val compactMetaLine = bannerMeta.first
    val detailLine = bannerMeta.second

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "continue_card_scale"
    )

    PrismCard(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag("library_continue_banner"),
        shape = RoundedCornerShape(18.dp),
        containerColor = colors.surfaceElevated,
        borderColor = colors.accent.copy(alpha = 0.38f)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = if (isUpNextOnly) onPlayNext else onResumeCurrent
                )
                .padding(if (isLandscapeCompact) 10.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Widescreen 16:9 thumbnail preview
            Box(
                modifier = Modifier
                    .width(if (isLandscapeCompact) 118.dp else 132.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                VideoThumbnailPreview(
                    uriString = focusItem.uri,
                    isStream = focusItem.isStream,
                    isAudio = focusItem.isAudio,
                    title = focusItem.title,
                    contentDescription = focusItem.title,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, PlayerPalette.scrimBottom.copy(alpha = 0.72f))
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = colors.onAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (!isUpNextOnly && suggestion.progressFraction > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .background(PlayerPalette.trackInactive)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(suggestion.progressFraction)
                                .height(3.5.dp)
                                .background(colors.accent)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = eyebrow,
                    color = if (isUpNextOnly) colors.success else colors.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 0.7.sp,
                    maxLines = 1
                )
                Text(
                    text = focusItem.title,
                    color = colors.textPrimary,
                    fontSize = if (isLandscapeCompact) 14.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OutfitFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { showDetails = !showDetails }
                        .padding(vertical = 2.dp)
                        .testTag("library_continue_details_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = compactMetaLine.ifBlank { "Details" },
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = if (showDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (showDetails) "Hide session details" else "Show session details",
                        tint = colors.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Action button cluster
            if (isLandscapeCompact) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isUpNextOnly) {
                        PrismButton(
                            text = "Resume",
                            icon = Icons.Default.PlayArrow,
                            onClick = onResumeCurrent,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("library_resume_button")
                        )
                    }
                    if (suggestion.nextItem != null) {
                        PrismButton(
                            text = if (isUpNextOnly) "Play Next" else "Next Up",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_skip_next),
                            style = if (isUpNextOnly) PrismButtonStyle.PRIMARY else PrismButtonStyle.TONAL,
                            onClick = onPlayNext,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("library_play_next_button")
                        )
                    }
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    if (!isUpNextOnly) {
                        PrismButton(
                            text = "Resume",
                            icon = Icons.Default.PlayArrow,
                            onClick = onResumeCurrent,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("library_resume_button")
                        )
                    }
                    if (suggestion.nextItem != null) {
                        PrismButton(
                            text = if (isUpNextOnly) "Play Next" else "Next Up",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_skip_next),
                            style = if (isUpNextOnly) PrismButtonStyle.PRIMARY else PrismButtonStyle.TONAL,
                            onClick = onPlayNext,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("library_play_next_button")
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = showDetails,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                    .testTag("library_continue_details_panel"),
                shape = RoundedCornerShape(10.dp),
                color = colors.surfaceContainer.copy(alpha = 0.85f),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (detailLine.isNotBlank()) {
                        Text(
                            text = detailLine,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!isUpNextOnly && suggestion.nextItem != null) {
                        Text(
                            text = "Up next: ${suggestion.nextItem.title}",
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CinematicMediaGridCard(
    item: MediaItemModel,
    progressFraction: Float?,
    remainingMs: Long,
    isCompleted: Boolean,
    isFavorite: Boolean,
    onFavoriteClick: () -> Unit,
    onMoreClick: () -> Unit,
    menuContent: @Composable BoxScope.() -> Unit,
    onClick: () -> Unit,
    compactMeta: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else if (isSelected) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "grid_card_press"
    )

    val topBadge = remember(isCompleted, item.resolution, item.format) {
        when {
            isCompleted -> "WATCHED"
            !item.resolution.isNullOrBlank() && item.resolution != "HD" -> item.resolution
            item.format.isNotBlank() && item.format != "AUTO" -> item.format
            else -> null
        }
    }

    val durationBadge = remember(progressFraction, remainingMs, item.durationMs) {
        when {
            progressFraction != null && progressFraction > 0.01f && remainingMs > 0L ->
                formatLibraryRemainingTime(item.durationMs, item.durationMs - remainingMs)
            item.durationMs > 0L -> formatDuration(item.durationMs)
            else -> ""
        }
    }

    val subtitleText = remember(item.folderName, item.sizeBytes, item.format) {
        listOfNotNull(
            item.folderName?.takeIf { it.isNotBlank() },
            formatLibraryFileSize(item.sizeBytes).takeIf { it.isNotBlank() }
        ).joinToString(" • ").ifBlank { item.format }
    }

    PrismCard(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = RoundedCornerShape(16.dp),
        containerColor = if (isSelected) colors.accentSoft.copy(alpha = 0.24f) else colors.surface,
        borderColor = when {
            isSelected -> colors.accent
            progressFraction != null && progressFraction > 0.01f && !isCompleted -> colors.accent.copy(alpha = 0.42f)
            else -> colors.borderSubtle
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onLongClick != null) {
                        Modifier.combinedClickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick,
                            onLongClick = onLongClick
                        )
                    } else {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick
                        )
                    }
                )
        ) {
            // 16:9 widescreen thumbnail frame
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            ) {
                VideoThumbnailPreview(
                    uriString = item.uri,
                    isStream = item.isStream,
                    isAudio = item.isAudio,
                    title = item.title,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize()
                )

                // Cinematic gradient scrim
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.16f),
                                    Color.Transparent,
                                    PlayerPalette.scrimBottom.copy(alpha = 0.82f)
                                )
                            )
                        )
                )

                // Selected subtle tint scrim
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.accent.copy(alpha = 0.22f))
                    )
                }

                // Selection checkbox OR Format/Watched pill
                if (isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) colors.accent
                                else PlayerPalette.overlayPill
                            )
                            .border(
                                width = if (isSelected) 0.dp else 1.5.dp,
                                color = if (isSelected) colors.accent else Color.White.copy(alpha = 0.85f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = colors.onAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else if (!topBadge.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(PlayerPalette.overlayPill)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (isCompleted) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = PlayerPalette.success,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                        Text(
                            text = topBadge,
                            color = if (isCompleted) PlayerPalette.success else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }

                // Favorite heart with 48.dp touch area (hidden during selection mode)
                if (!isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clickable(onClick = onFavoriteClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(PlayerPalette.overlayPill),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                                tint = if (isFavorite) PlayerPalette.danger else Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                // Resume indicator chip when mid-watch
                if (progressFraction != null && progressFraction > 0.01f && !isCompleted) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 8.dp, bottom = 10.dp)
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = 0.92f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "RESUME",
                                color = colors.onAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }
                }

                if (durationBadge.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 8.dp, bottom = if (progressFraction != null && progressFraction > 0.01f) 10.dp else 8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(PlayerPalette.overlayPill)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = durationBadge,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }

                if (progressFraction != null && progressFraction > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .background(PlayerPalette.trackInactive)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                                .height(3.5.dp)
                                .background(if (isCompleted) PlayerPalette.success else colors.accent)
                        )
                    }
                }
            }

            // Card footer with crisp title & accessible overflow button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 2.dp, top = if (compactMeta) 8.dp else 10.dp, bottom = if (compactMeta) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = item.title,
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = if (compactMeta) 13.5.sp else 14.5.sp,
                        lineHeight = 20.sp,
                        maxLines = if (compactMeta) 1 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitleText.isNotBlank()) {
                        Text(
                            text = subtitleText,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onMoreClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More options for ${item.title}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        menuContent()
                    }
                } else {
                    Spacer(modifier = Modifier.width(10.dp))
                }
            }
        }
    }
}

@Composable
internal fun LibraryFolderCard(
    summary: LibraryFolderSummary,
    onOpenFolder: () -> Unit,
    onPlayFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "folder_card_press"
    )

    val countLabel = remember(summary.videoCount, summary.audioCount, summary.items.size) {
        buildString {
            if (summary.videoCount > 0) append("${summary.videoCount} video${if (summary.videoCount == 1) "" else "s"}")
            if (summary.audioCount > 0) {
                if (isNotEmpty()) append(" • ")
                append("${summary.audioCount} audio")
            }
        }.ifBlank { "${summary.items.size} items" }
    }

    val metaLabel = remember(summary.totalDurationMs, summary.totalSizeBytes) {
        listOfNotNull(
            summary.totalDurationMs.takeIf { it > 0L }?.let { formatDuration(it) },
            formatLibraryFileSize(summary.totalSizeBytes).takeIf { it.isNotBlank() }
        ).joinToString(" • ")
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag("library_folder_card_${summary.folderName}")
    ) {
        // Subtle folder-tab silhouette accent
        Box(
            modifier = Modifier
                .padding(start = 12.dp)
                .width(56.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                .background(
                    if (summary.inProgressCount > 0) colors.accent.copy(alpha = 0.72f)
                    else colors.border
                )
        )

        PrismCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            borderColor = if (summary.inProgressCount > 0) colors.accent.copy(alpha = 0.4f) else colors.borderSubtle
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onOpenFolder
                    )
            ) {
                // 16:9 Multi-thumbnail visual collage
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                        .background(colors.surfaceContainer)
                ) {
                    val previews = summary.previewItems
                    if (previews.size >= 2) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            VideoThumbnailPreview(
                                uriString = previews[0].uri,
                                isStream = previews[0].isStream,
                                isAudio = previews[0].isAudio,
                                title = previews[0].title,
                                contentDescription = summary.folderName,
                                modifier = Modifier
                                    .weight(if (previews.size >= 3) 0.65f else 0.58f)
                                    .fillMaxHeight()
                            )
                            Column(
                                modifier = Modifier
                                    .weight(if (previews.size >= 3) 0.35f else 0.42f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                VideoThumbnailPreview(
                                    uriString = previews[1].uri,
                                    isStream = previews[1].isStream,
                                    isAudio = previews[1].isAudio,
                                    title = previews[1].title,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                )
                                if (previews.size >= 3) {
                                    VideoThumbnailPreview(
                                        uriString = previews[2].uri,
                                        isStream = previews[2].isStream,
                                        isAudio = previews[2].isAudio,
                                        title = previews[2].title,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                    )
                                }
                            }
                        }
                    } else if (previews.size == 1) {
                        VideoThumbnailPreview(
                            uriString = previews[0].uri,
                            isStream = previews[0].isStream,
                            isAudio = previews[0].isAudio,
                            title = previews[0].title,
                            contentDescription = summary.folderName,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.14f),
                                        Color.Transparent,
                                        PlayerPalette.scrimBottom.copy(alpha = 0.80f)
                                    )
                                )
                            )
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(PlayerPalette.overlayPill)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_folder_open),
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${summary.items.size}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }

                    // One-tap Play/Resume folder button in bottom-right
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clickable(onClick = onPlayFolder),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(colors.accent.copy(alpha = 0.94f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Play ${summary.folderName}",
                                tint = colors.onAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (summary.folderProgressFraction > 0.01f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(3.5.dp)
                                .background(PlayerPalette.trackInactive)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(summary.folderProgressFraction)
                                    .height(3.5.dp)
                                    .background(colors.accent)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = summary.folderName,
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (metaLabel.isNotBlank()) "$countLabel • $metaLabel" else countLabel,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun LibraryGridSkeletonCard(
    modifier: Modifier = Modifier,
    shimmerBrush: Brush = rememberPrismShimmerBrush()
) {
    PrismCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(shimmerBrush)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .height(14.dp)
            )
            PrismShimmerBar(
                brush = shimmerBrush,
                shape = RoundedCornerShape(5.dp),
                modifier = Modifier
                    .fillMaxWidth(0.52f)
                    .height(11.dp)
            )
        }
    }
}

@Composable
internal fun AddToPlaylistSheet(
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

@Composable
internal fun LibrarySelectionActionBar(
    selectedCount: Int,
    totalCount: Int,
    sizeSummary: String,
    isLandscapeCompact: Boolean,
    onClose: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val allSelected = totalCount > 0 && selectedCount >= totalCount

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = if (isLandscapeCompact) 6.dp else 8.dp)
            .testTag("library_selection_bar"),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceElevated,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = if (isLandscapeCompact) 4.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PrismIconButton(
                icon = Icons.Default.Close,
                contentDescription = "Cancel selection",
                onClick = onClose,
                containerColor = colors.surfaceContainer,
                borderColor = Color.Transparent,
                size = 48.dp,
                modifier = Modifier.testTag("library_selection_close")
            )

            Column(modifier = Modifier.weight(1f)) {
                val reducedMotion = PrismTheme.prefersReducedMotion
                AnimatedContent(
                    targetState = selectedCount,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                        } else {
                            val dir = if (targetState >= initialState) 1 else -1
                            (slideInVertically(tween(PrismMotion.FastMs)) { it * dir } + fadeIn(tween(PrismMotion.FastMs)))
                                .togetherWith(slideOutVertically(tween(PrismMotion.FastMs)) { -it * dir } + fadeOut(tween(PrismMotion.FastMs)))
                        }
                    },
                    label = "selection_count_animation"
                ) { count ->
                    Text(
                        text = "$count selected",
                        color = colors.textPrimary,
                        fontSize = if (isLandscapeCompact) 14.sp else 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (sizeSummary.isNotBlank()) {
                    Text(
                        text = sizeSummary,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1
                    )
                }
            }

            Surface(
                onClick = onToggleSelectAll,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("library_selection_select_all"),
                shape = RoundedCornerShape(10.dp),
                color = colors.surfaceContainer
            ) {
                Text(
                    text = if (allSelected) "Clear" else "All",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = PlusJakartaFontFamily,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            PrismIconButton(
                icon = Icons.Default.Share,
                contentDescription = "Share selected media",
                onClick = onShareSelected,
                containerColor = colors.accentSoft,
                contentColor = colors.accent,
                borderColor = colors.accent.copy(alpha = 0.35f),
                size = 48.dp,
                modifier = Modifier.testTag("library_selection_share")
            )

            PrismIconButton(
                icon = Icons.Default.Delete,
                contentDescription = "Delete selected media",
                onClick = onDeleteSelected,
                containerColor = colors.dangerSoft,
                contentColor = colors.danger,
                borderColor = colors.danger.copy(alpha = 0.35f),
                size = 48.dp,
                modifier = Modifier.testTag("library_selection_delete")
            )
        }
    }
}

@Composable
internal fun DeleteMediaConfirmationDialog(
    items: List<MediaItemModel>,
    supportsTrash: Boolean = false,
    onMoveToTrash: (() -> Unit)? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    val sizeSummary = remember(items) { formatSelectionSizeSummary(items) }
    val titleText = remember(items) { buildDeleteDialogTitle(items) }
    val showTrashOption = supportsTrash && onMoveToTrash != null
    val detailText = when {
        showTrashOption && items.size == 1 ->
            "Move this file to Trash for 30 days or delete it permanently. Android asks once to confirm changes to files saved by other apps."
        showTrashOption ->
            "Move these ${items.size} files to Trash for 30 days or delete them permanently. Android asks once to confirm changes to files saved by other apps."
        items.size == 1 ->
            "This file will be permanently removed from your device storage and cleared from your library, history, and playlists."
        else ->
            "These ${items.size} files will be permanently removed from your device storage and cleared from your library, history, and playlists."
    }

    PrismDialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("library_delete_confirm_dialog"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.dangerSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    if (sizeSummary.isNotBlank()) {
                        Text(
                            text = if (items.size == 1) sizeSummary else "$sizeSummary total",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }
            }

            // Item preview card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceContainer
            ) {
                if (items.size == 1) {
                    val single = items.first()
                    val metaLine = remember(single) { buildDeleteItemMeta(single) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(68.dp)
                                .height(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                        ) {
                            VideoThumbnailPreview(
                                uriString = single.uri,
                                isStream = single.isStream,
                                isAudio = single.isAudio,
                                title = single.title,
                                contentDescription = single.title,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = single.title,
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (metaLine.isNotBlank()) {
                                Text(
                                    text = metaLine,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    val previewItems = remember(items) { items.take(3) }
                    val remainingCount = (items.size - previewItems.size).coerceAtLeast(0)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        previewItems.forEach { preview ->
                            Text(
                                text = "• ${preview.title}",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (remainingCount > 0) {
                            Text(
                                text = "+ $remainingCount more selected",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }
                }
            }

            Text(
                text = detailText,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 20.sp
            )

            if (showTrashOption) {
                PrismButton(
                    text = "Move to Trash (30 days)",
                    icon = Icons.Default.Delete,
                    style = PrismButtonStyle.PRIMARY,
                    onClick = onMoveToTrash,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_delete_trash_button")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    style = PrismButtonStyle.TONAL,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = if (showTrashOption) "Delete Forever" else "Delete",
                    icon = Icons.Default.Delete,
                    style = PrismButtonStyle.DESTRUCTIVE,
                    onClick = onConfirm,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("library_delete_confirm_button")
                )
            }
        }
    }
}
