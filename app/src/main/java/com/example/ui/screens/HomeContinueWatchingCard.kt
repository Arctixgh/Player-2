package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.MediaItemModel
import com.example.data.model.WatchHistoryEntity
import com.example.player.QueueSourceType
import com.example.player.formatDuration
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismCard
import com.example.ui.components.VideoThumbnailPreview
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PrismTheme
import com.example.ui.theme.PlusJakartaFontFamily
import kotlin.math.roundToInt

internal fun launchContinueWatchingEntry(
    entry: WatchHistoryEntity,
    startPositionMs: Long,
    onPlayMedia: (String, String, Long, Boolean, Long) -> Unit,
    onPlayFromQueue: ((List<MediaItemModel>, Int, QueueSourceType, String, Long) -> Unit)?
) {
    val sanitizedPosition = startPositionMs.coerceAtLeast(0L)
    if (entry.isStream || onPlayFromQueue == null) {
        onPlayMedia(
            entry.uri,
            entry.title,
            sanitizedPosition,
            entry.isStream,
            entry.durationMs
        )
    } else {
        val singleModel = MediaItemModel(
            uri = entry.uri,
            title = entry.title,
            durationMs = entry.durationMs,
            isStream = false
        )
        onPlayFromQueue(
            listOf(singleModel),
            0,
            QueueSourceType.SINGLE,
            "Continue Watching",
            sanitizedPosition
        )
    }
}

private data class ContinueWatchingMetrics(
    val progress: Float,
    val progressPercent: Int,
    val compactStatus: String,
    val pausedAtLabel: String,
    val totalLabel: String,
    val remainingLabel: String,
    val resumeLabel: String,
    val durationBadge: String
)

/**
 * Adaptive hero card for the most recent item in Continue Watching.
 * Renders a compact single-row horizontal layout in phone landscape / tablets (`maxWidth >= 500.dp`)
 * and a balanced stacked card in phone portrait (`maxWidth < 500.dp`).
 */
@Composable
internal fun ResumeLastHeroCard(
    entry: WatchHistoryEntity,
    isFavorite: Boolean,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    var showDetails by remember(entry.uri) { mutableStateOf(false) }
    val metrics = remember(entry.lastPositionMs, entry.durationMs, entry.isStream) {
        val progress = if (entry.durationMs > 0L) {
            (entry.lastPositionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val progressPercent = (progress * 100f).roundToInt().coerceIn(0, 100)
        val remainingMs = (entry.durationMs - entry.lastPositionMs).coerceAtLeast(0L)
        val compactStatus = when {
            entry.durationMs > 0L -> "$progressPercent% · ${formatDuration(remainingMs)} left"
            entry.lastPositionMs > 0L -> "Paused · ${formatDuration(entry.lastPositionMs)}"
            else -> "Ready to play"
        }
        val resumedAt = formatDuration(entry.lastPositionMs)
        val total = if (entry.durationMs > 0L) formatDuration(entry.durationMs) else "Unknown"
        val remaining = if (entry.durationMs > 0L) formatDuration(remainingMs) else "—"
        val resumeLabel = if (entry.lastPositionMs > 1000L) "Resume · $resumedAt" else "Resume"
        ContinueWatchingMetrics(
            progress = progress,
            progressPercent = progressPercent,
            compactStatus = compactStatus,
            pausedAtLabel = resumedAt,
            totalLabel = total,
            remainingLabel = remaining,
            resumeLabel = resumeLabel,
            durationBadge = if (entry.durationMs > 0L) total else ""
        )
    }
    val progress = metrics.progress
    val restartIcon = ImageVector.vectorResource(R.drawable.ic_m_restart_alt)

    PrismCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_resume_last_card"),
        shape = RoundedCornerShape(18.dp),
        containerColor = colors.surfaceElevated,
        borderColor = colors.accent.copy(alpha = 0.42f),
        onClick = onResume
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            val isLandscapeOrWide = maxWidth >= 500.dp

            if (isLandscapeOrWide) {
                // Compact tidy landscape band: thumbnail + metadata/progress + quick action buttons
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_resume_last_landscape_layout"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ResumeThumbnailBadge(
                            entry = entry,
                            progress = progress,
                            durationBadge = metrics.durationBadge,
                            width = 112.dp
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PrismBadge(
                                    text = "RESUME LAST",
                                    color = colors.accent,
                                    containerColor = colors.accentSoft
                                )
                                PrismBadge(
                                    text = if (entry.isStream) "STREAM" else "LOCAL",
                                    color = if (entry.isStream) colors.secondaryAccent else colors.success,
                                    containerColor = if (entry.isStream) {
                                        colors.secondaryAccent.copy(alpha = 0.14f)
                                    } else {
                                        colors.successSoft
                                    }
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                ResumeDetailsToggleRow(
                                    label = metrics.compactStatus,
                                    expanded = showDetails,
                                    onToggle = { showDetails = !showDetails },
                                    testTag = "home_resume_details_toggle"
                                )
                            }

                            Text(
                                text = entry.title,
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            ResumeProgressTrack(
                                progress = progress,
                                accentColor = colors.accent,
                                trackColor = colors.borderSubtle
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PrismButton(
                                text = "Resume",
                                icon = Icons.Default.PlayArrow,
                                style = PrismButtonStyle.PRIMARY,
                                onClick = onResume,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .widthIn(min = 96.dp)
                                    .testTag("home_resume_last_button")
                            )
                            PrismButton(
                                text = "Restart",
                                icon = restartIcon,
                                style = PrismButtonStyle.TONAL,
                                onClick = onRestart,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .widthIn(min = 90.dp)
                                    .testTag("home_restart_last_button")
                            )
                            CompactActionCircleButton(
                                icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                                tint = if (isFavorite) colors.danger else colors.textSecondary,
                                containerColor = colors.surfaceContainer,
                                onClick = onToggleFavorite,
                                testTag = "home_favorite_last_button"
                            )
                            CompactActionCircleButton(
                                icon = Icons.Default.Close,
                                contentDescription = "Dismiss from Continue Watching",
                                tint = colors.textSecondary,
                                containerColor = colors.surfaceContainer,
                                onClick = onDismiss,
                                testTag = "home_dismiss_last_button"
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showDetails,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        ResumeDetailsStrip(
                            metrics = metrics,
                            isStream = entry.isStream,
                            testTag = "home_resume_details_panel"
                        )
                    }
                }
            } else {
                // Portrait phone layout: crisp header row + progress bar + full-width Resume/Restart controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_resume_last_portrait_layout"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ResumeThumbnailBadge(
                            entry = entry,
                            progress = progress,
                            durationBadge = metrics.durationBadge,
                            width = 104.dp
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PrismBadge(
                                    text = "RESUME LAST",
                                    color = colors.accent,
                                    containerColor = colors.accentSoft
                                )
                                PrismBadge(
                                    text = if (entry.isStream) "STREAM" else "LOCAL",
                                    color = if (entry.isStream) colors.secondaryAccent else colors.success,
                                    containerColor = if (entry.isStream) {
                                        colors.secondaryAccent.copy(alpha = 0.14f)
                                    } else {
                                        colors.successSoft
                                    }
                                )
                            }

                            Text(
                                text = entry.title,
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            CompactActionCircleButton(
                                icon = Icons.Default.Close,
                                contentDescription = "Dismiss from Continue Watching",
                                tint = colors.textSecondary,
                                containerColor = colors.surfaceContainer,
                                onClick = onDismiss,
                                testTag = "home_dismiss_last_button"
                            )
                            CompactActionCircleButton(
                                icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                                tint = if (isFavorite) colors.danger else colors.textSecondary,
                                containerColor = colors.surfaceContainer,
                                onClick = onToggleFavorite,
                                testTag = "home_favorite_last_button"
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        ResumeDetailsToggleRow(
                            label = metrics.compactStatus,
                            expanded = showDetails,
                            onToggle = { showDetails = !showDetails },
                            testTag = "home_resume_details_toggle",
                            fillWidth = true
                        )
                        ResumeProgressTrack(
                            progress = progress,
                            accentColor = colors.accent,
                            trackColor = colors.borderSubtle
                        )
                        AnimatedVisibility(
                            visible = showDetails,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            ResumeDetailsStrip(
                                metrics = metrics,
                                isStream = entry.isStream,
                                testTag = "home_resume_details_panel"
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PrismButton(
                            text = metrics.resumeLabel,
                            icon = Icons.Default.PlayArrow,
                            style = PrismButtonStyle.PRIMARY,
                            onClick = onResume,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.35f)
                                .testTag("home_resume_last_button")
                        )
                        PrismButton(
                            text = "Restart",
                            icon = restartIcon,
                            style = PrismButtonStyle.TONAL,
                            onClick = onRestart,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_restart_last_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ContinueWatchingQueueCard(
    entry: WatchHistoryEntity,
    index: Int,
    isFavorite: Boolean,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    var showDetails by remember(entry.uri) { mutableStateOf(false) }
    val metrics = remember(entry.lastPositionMs, entry.durationMs, entry.isStream) {
        val progress = if (entry.durationMs > 0L) {
            (entry.lastPositionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val progressPercent = (progress * 100f).roundToInt().coerceIn(0, 100)
        val remaining = (entry.durationMs - entry.lastPositionMs).coerceAtLeast(0L)
        val pausedAt = formatDuration(entry.lastPositionMs)
        val total = if (entry.durationMs > 0L) formatDuration(entry.durationMs) else ""
        val subtitle = when {
            remaining > 0L -> "${formatDuration(remaining)} left"
            entry.lastPositionMs > 0L -> "Paused at $pausedAt"
            else -> "Resume"
        }
        ContinueWatchingMetrics(
            progress = progress,
            progressPercent = progressPercent,
            compactStatus = subtitle,
            pausedAtLabel = pausedAt,
            totalLabel = total.ifBlank { "Unknown" },
            remainingLabel = if (remaining > 0L) formatDuration(remaining) else "—",
            resumeLabel = "Resume",
            durationBadge = total
        )
    }
    val progress = metrics.progress
    val restartIcon = ImageVector.vectorResource(R.drawable.ic_m_restart_alt)

    PrismCard(
        modifier = modifier
            .width(236.dp)
            .testTag("home_cw_card_$index"),
        shape = RoundedCornerShape(16.dp),
        onClick = onResume
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
        ) {
            VideoThumbnailPreview(
                uriString = entry.uri,
                isStream = entry.isStream,
                isAudio = false,
                title = entry.title,
                contentDescription = entry.title,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, PlayerPalette.scrimBottom.copy(alpha = 0.72f)),
                            startY = 80f
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                CompactActionCircleButton(
                    icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                    tint = if (isFavorite) PlayerPalette.danger else Color.White,
                    containerColor = PlayerPalette.overlayPill,
                    onClick = onToggleFavorite,
                    testTag = "home_cw_favorite_$index"
                )
            }
            if (metrics.durationBadge.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(PlayerPalette.overlayPill)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = metrics.durationBadge,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }
            if (progress > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(PlayerPalette.trackInactive)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .background(colors.accent)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = entry.title,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ResumeDetailsToggleRow(
                    label = metrics.compactStatus,
                    expanded = showDetails,
                    onToggle = { showDetails = !showDetails },
                    testTag = "home_cw_details_toggle_$index",
                    fillWidth = true
                )
                AnimatedVisibility(
                    visible = showDetails,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Text(
                        text = "${metrics.pausedAtLabel} / ${metrics.totalLabel} · ${metrics.progressPercent}% · ${if (entry.isStream) "Stream" else "Local"}",
                        color = colors.textMuted,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .testTag("home_cw_details_panel_$index")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    onClick = onResume,
                    shape = RoundedCornerShape(10.dp),
                    color = colors.accentSoft,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_cw_resume_$index")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Resume",
                            color = colors.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1
                        )
                    }
                }

                CompactActionCircleButton(
                    icon = restartIcon,
                    contentDescription = "Restart ${entry.title}",
                    tint = colors.textSecondary,
                    containerColor = colors.surfaceContainer,
                    onClick = onRestart,
                    testTag = "home_cw_restart_$index"
                )
                CompactActionCircleButton(
                    icon = Icons.Default.Close,
                    contentDescription = "Dismiss ${entry.title} from Continue Watching",
                    tint = colors.textSecondary,
                    containerColor = colors.surfaceContainer,
                    onClick = onDismiss,
                    testTag = "home_cw_dismiss_$index"
                )
            }
        }
    }
}

@Composable
private fun ResumeThumbnailBadge(
    entry: WatchHistoryEntity,
    progress: Float,
    durationBadge: String,
    width: androidx.compose.ui.unit.Dp
) {
    val colors = PrismTheme.colors
    Box(
        modifier = Modifier
            .width(width)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
    ) {
        VideoThumbnailPreview(
            uriString = entry.uri,
            isStream = entry.isStream,
            isAudio = false,
            title = entry.title,
            contentDescription = entry.title,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, PlayerPalette.scrimBottom.copy(alpha = 0.65f))
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(30.dp)
                .clip(CircleShape)
                .background(PlayerPalette.overlayPill),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        if (durationBadge.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(PlayerPalette.overlayPill)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = durationBadge,
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }
        }
        if (progress > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(PlayerPalette.trackInactive)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(3.dp)
                        .background(colors.accent)
                )
            }
        }
    }
}

@Composable
private fun ResumeProgressTrack(
    progress: Float,
    accentColor: Color,
    trackColor: Color
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(trackColor.copy(alpha = 0.55f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(accentColor)
        )
    }
}

@Composable
private fun CompactActionCircleButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    containerColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ResumeDetailsToggleRow(
    label: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    fillWidth: Boolean = false
) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (fillWidth) Arrangement.SpaceBetween else Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 11.5.sp,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (fillWidth) Modifier.weight(1f) else Modifier
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (expanded) "Hide details" else "Show details",
            tint = colors.textMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun ResumeDetailsStrip(
    metrics: ContinueWatchingMetrics,
    isStream: Boolean,
    testTag: String
) {
    val colors = PrismTheme.colors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = colors.surfaceContainer.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, colors.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResumeDetailStat(label = "Paused", value = metrics.pausedAtLabel)
            ResumeDetailStat(label = "Total", value = metrics.totalLabel)
            ResumeDetailStat(label = "Left", value = metrics.remainingLabel)
            ResumeDetailStat(label = "Source", value = if (isStream) "Stream" else "Local")
        }
    }
}

@Composable
private fun ResumeDetailStat(
    label: String,
    value: String
) {
    val colors = PrismTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = colors.textMuted,
            fontSize = 9.5.sp,
            fontFamily = PlusJakartaFontFamily
        )
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1
        )
    }
}
