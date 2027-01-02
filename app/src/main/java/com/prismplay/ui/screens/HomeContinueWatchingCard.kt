package com.prismplay.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.player.PlaybackResumePolicy
import com.prismplay.player.QueueSourceType
import com.prismplay.player.formatDuration
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismGlassTier
import com.prismplay.ui.components.VideoThumbnailPreview
import com.prismplay.ui.components.prismGlassAmbientGlow
import com.prismplay.ui.components.prismGlassSheen
import com.prismplay.ui.components.prismVisualShadow
import com.prismplay.ui.components.styledBorderStroke
import com.prismplay.ui.components.styledBrutalShadowColor
import com.prismplay.ui.components.styledSurfaceColor
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.theme.PrismVisualStyle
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

private fun formatRelativeWatchTime(updatedAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (updatedAtMs <= 0L) return ""
    val diffSec = ((nowMs - updatedAtMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86_400L -> "${diffSec / 3600L}h ago"
        diffSec < 604_800L -> "${diffSec / 86_400L}d ago"
        else -> "${diffSec / 604_800L}w ago"
    }
}

private fun detectFormatHint(entry: WatchHistoryEntity): String {
    val lower = entry.uri.lowercase(java.util.Locale.US)
    return when {
        lower.contains(".m3u8") -> "HLS"
        lower.contains(".mpd") -> "DASH"
        lower.contains(".mkv") -> "MKV"
        lower.contains(".mp4") -> "MP4"
        lower.contains(".webm") -> "WebM"
        lower.contains(".avi") -> "AVI"
        entry.isStream -> "Stream"
        else -> "Local"
    }
}

private data class ContinueWatchingMetrics(
    val displayTitle: String,
    val episodeBadge: String?,
    val formatHint: String,
    val progress: Float,
    val visualProgress: Float,
    val progressPercent: Int,
    val inlineSummary: String,
    val pausedAtLabel: String,
    val totalLabel: String,
    val remainingLabel: String,
    val resumeLabel: String,
    val durationBadge: String,
    val relativeTime: String
)

private fun buildContinueWatchingMetrics(
    entry: WatchHistoryEntity,
    isMissing: Boolean
): ContinueWatchingMetrics {
    val (cleanTitle, episodeBadge) = PlaybackResumePolicy.parseEpisodeLabel(entry.title)
    val formatHint = detectFormatHint(entry)
    val progress = if (entry.durationMs > 0L) {
        (entry.lastPositionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    // Ensure tiny progress (e.g. 00:04 / 10:34) still shows a crisp visible bar sliver
    val visualProgress = if (entry.lastPositionMs > 0L && entry.durationMs > 0L) {
        progress.coerceAtLeast(0.04f)
    } else progress
    val progressPercent = (progress * 100f).roundToInt().coerceIn(0, 100)
    val remainingMs = (entry.durationMs - entry.lastPositionMs).coerceAtLeast(0L)
    val pausedAt = formatDuration(entry.lastPositionMs)
    val total = if (entry.durationMs > 0L) formatDuration(entry.durationMs) else "Unknown"
    val remaining = if (entry.durationMs > 0L) formatDuration(remainingMs) else "—"
    val inlineSummary = when {
        isMissing -> "File unavailable · remove or locate"
        entry.durationMs > 0L -> "$pausedAt / $total · $progressPercent% · ${formatDuration(remainingMs)} left"
        entry.lastPositionMs > 0L -> "Paused at $pausedAt · $formatHint"
        else -> "Ready to play · $formatHint"
    }
    val resumeLabel = "Resume"
    return ContinueWatchingMetrics(
        displayTitle = cleanTitle,
        episodeBadge = episodeBadge,
        formatHint = formatHint,
        progress = progress,
        visualProgress = visualProgress,
        progressPercent = progressPercent,
        inlineSummary = inlineSummary,
        pausedAtLabel = pausedAt,
        totalLabel = total,
        remainingLabel = remaining,
        resumeLabel = resumeLabel,
        durationBadge = if (entry.durationMs > 0L) total else "",
        relativeTime = formatRelativeWatchTime(entry.updatedAt)
    )
}

/**
 * Compact, data-rich adaptive hero card for the most recent item in Continue Watching.
 * Eliminates dead vertical gaps, keeps key playback metadata visible at a glance, and switches
 * cleanly between a tight single-band landscape layout and a streamlined portrait layout.
 */
@Composable
internal fun ResumeLastHeroCard(
    entry: WatchHistoryEntity,
    isFavorite: Boolean,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    isMissing: Boolean = false
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    var showDetails by remember(entry.uri) { mutableStateOf(false) }
    val metrics = remember(entry.title, entry.lastPositionMs, entry.durationMs, entry.isStream, entry.updatedAt, isMissing) {
        buildContinueWatchingMetrics(entry, isMissing)
    }
    val restartIcon = ImageVector.vectorResource(R.drawable.ic_m_restart_alt)
    val heroShape = RoundedCornerShape(22.dp)
    val accentColor = if (isMissing) colors.danger else colors.accent
    val heroBorderColor = accentColor.copy(alpha = if (colors.isDark) 0.52f else 0.44f)
    val heroBaseColor = styledSurfaceColor(
        baseColor = colors.surfaceElevated,
        visualStyle = visualStyle,
        isDark = colors.isDark,
        glassTier = PrismGlassTier.ELEVATED
    )
    val scrimStartAlpha = if (colors.isDark) {
        if (visualStyle == PrismVisualStyle.GLASSY) 0.84f else 0.90f
    } else {
        if (visualStyle == PrismVisualStyle.GLASSY) 0.90f else 0.94f
    }
    val scrimMidAlpha = if (colors.isDark) {
        if (visualStyle == PrismVisualStyle.GLASSY) 0.62f else 0.72f
    } else {
        if (visualStyle == PrismVisualStyle.GLASSY) 0.78f else 0.85f
    }
    val scrimEndAlpha = if (colors.isDark) {
        if (visualStyle == PrismVisualStyle.GLASSY) 0.24f else 0.36f
    } else {
        if (visualStyle == PrismVisualStyle.GLASSY) 0.46f else 0.58f
    }
    val actionSurfaceColor = styledSurfaceColor(
        baseColor = colors.surfaceContainer.copy(alpha = if (colors.isDark) 0.90f else 0.94f),
        visualStyle = visualStyle,
        isDark = colors.isDark,
        glassTier = PrismGlassTier.FLOATING
    )

    Surface(
        onClick = onResume,
        modifier = modifier
            .fillMaxWidth()
            .prismVisualShadow(
                visualStyle = visualStyle,
                shape = heroShape,
                shadowColor = styledBrutalShadowColor(colors.isDark, colors.textPrimary),
                offsetDp = 4.dp
            )
            .testTag("home_resume_last_card"),
        shape = heroShape,
        color = heroBaseColor,
        border = styledBorderStroke(
            baseBorderColor = heroBorderColor,
            visualStyle = visualStyle,
            isDark = colors.isDark,
            brutalInkColor = colors.textPrimary,
            emphasizeBorder = true,
            glassTier = PrismGlassTier.ELEVATED
        ),
        shadowElevation = if (visualStyle == PrismVisualStyle.NEO_BRUTALISM) 0.dp else if (colors.isDark) 10.dp else 6.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(heroShape)
        ) {
            // Layer 1: Full-bleed edge-to-edge hero media artwork (no corner monogram text)
            VideoThumbnailPreview(
                uriString = entry.uri,
                isStream = entry.isStream,
                isAudio = false,
                title = metrics.displayTitle,
                contentDescription = null,
                showMonogramBadge = false,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha = when {
                            visualStyle == PrismVisualStyle.NEO_BRUTALISM -> if (colors.isDark) 0.42f else 0.24f
                            colors.isDark -> 0.88f
                            else -> 0.56f
                        }
                    }
            )

            // Layer 2: Directional theme-adaptive frosted veil (RTL-aware) + ambient glow + specular glass sheen
            val startColor = colors.surfaceElevated.copy(alpha = scrimStartAlpha)
            val midColor = colors.surfaceElevated.copy(alpha = scrimMidAlpha)
            val endColor = colors.surfaceElevated.copy(alpha = scrimEndAlpha)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = if (isRtl) {
                                arrayOf(0f to endColor, 0.48f to midColor, 1f to startColor)
                            } else {
                                arrayOf(0f to startColor, 0.52f to midColor, 1f to endColor)
                            }
                        )
                    )
                    .background(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (colors.isDark) 0.08f else 0.34f),
                            0.36f to Color.Transparent,
                            1f to colors.surfaceElevated.copy(alpha = if (colors.isDark) 0.62f else 0.72f)
                        )
                    )
                    .prismGlassAmbientGlow(
                        glowColor = accentColor,
                        isDark = colors.isDark,
                        intensity = if (visualStyle == PrismVisualStyle.GLASSY) 1.15f else 0.65f,
                        centerFraction = if (isRtl) Offset(0.18f, 0.14f) else Offset(0.82f, 0.14f)
                    )
                    .prismGlassSheen(visualStyle, colors.isDark, PrismGlassTier.ELEVATED)
            )

            // Layer 3: Foreground content & floating glass controls
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                val isLandscapeOrWide = maxWidth >= 500.dp

                if (isLandscapeOrWide) {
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
                        ResumeThumbnailPoster(
                            entry = entry,
                            visualProgress = metrics.visualProgress,
                            durationBadge = metrics.durationBadge,
                            width = 128.dp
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
                                ResumeBadgesRow(entry = entry, metrics = metrics, isMissing = isMissing)
                                Spacer(modifier = Modifier.weight(1f))
                                CompactDetailsChevronButton(
                                    expanded = showDetails,
                                    onToggle = { showDetails = !showDetails },
                                    testTag = "home_resume_details_toggle"
                                )
                            }

                            Text(
                                text = metrics.displayTitle,
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = metrics.inlineSummary,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (metrics.relativeTime.isNotEmpty()) {
                                    Text(
                                        text = metrics.relativeTime,
                                        color = colors.textMuted,
                                        fontSize = 12.sp,
                                        fontFamily = PlusJakartaFontFamily,
                                        maxLines = 1,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            }

                            ResumeProgressTrack(
                                progress = metrics.visualProgress,
                                accentColor = if (isMissing) colors.danger else colors.accent,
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
                                    .widthIn(min = 88.dp)
                                    .testTag("home_restart_last_button")
                            )
                            CompactActionCircleButton(
                                icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                                tint = if (isFavorite) colors.danger else colors.textSecondary,
                                containerColor = actionSurfaceColor,
                                onClick = onToggleFavorite,
                                testTag = "home_favorite_last_button",
                                borderColor = if (isFavorite) colors.danger.copy(alpha = 0.45f) else Color.White.copy(alpha = if (colors.isDark) 0.22f else 0.72f)
                            )
                            CompactActionCircleButton(
                                icon = Icons.Default.Close,
                                contentDescription = "Dismiss from Continue Watching",
                                tint = colors.textSecondary,
                                containerColor = actionSurfaceColor,
                                onClick = onDismiss,
                                testTag = "home_dismiss_last_button",
                                borderColor = Color.White.copy(alpha = if (colors.isDark) 0.22f else 0.72f)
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
                // Tight, zero-dead-space portrait card: generous 16:9 poster + full-width metadata + single action bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_resume_last_portrait_layout"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ResumeThumbnailPoster(
                            entry = entry,
                            visualProgress = metrics.visualProgress,
                            durationBadge = metrics.durationBadge,
                            width = 128.dp
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                ResumeBadgesRow(
                                    entry = entry,
                                    metrics = metrics,
                                    isMissing = isMissing,
                                    showFormatBadge = false
                                )
                            }

                            Text(
                                text = metrics.displayTitle,
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 20.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = metrics.formatHint,
                                    color = if (entry.isStream) colors.secondaryAccent else colors.success,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1
                                )
                                if (metrics.relativeTime.isNotEmpty()) {
                                    Text(
                                        text = "· ${metrics.relativeTime}",
                                        color = colors.textMuted,
                                        fontSize = 12.sp,
                                        fontFamily = PlusJakartaFontFamily,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Always-visible progress data strip + compact chevron trigger (zero dead vertical gap)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showDetails = !showDetails }
                                .padding(horizontal = 2.dp, vertical = 4.dp)
                                .testTag("home_resume_details_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = metrics.inlineSummary,
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = if (showDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (showDetails) "Hide details" else "Show details",
                                tint = colors.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        ResumeProgressTrack(
                            progress = metrics.visualProgress,
                            accentColor = if (isMissing) colors.danger else colors.accent,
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

                    // Single compact action bar: Resume + Restart + Favorite + Dismiss inline
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PrismButton(
                            text = metrics.resumeLabel,
                            icon = Icons.Default.PlayArrow,
                            style = PrismButtonStyle.PRIMARY,
                            onClick = onResume,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("home_resume_last_button")
                        )
                        PrismButton(
                            text = "Restart",
                            icon = restartIcon,
                            style = PrismButtonStyle.TONAL,
                            onClick = onRestart,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.0f)
                                .testTag("home_restart_last_button")
                        )
                        CompactActionCircleButton(
                            icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                            tint = if (isFavorite) colors.danger else colors.textSecondary,
                            containerColor = actionSurfaceColor,
                            onClick = onToggleFavorite,
                            testTag = "home_favorite_last_button",
                            borderColor = if (isFavorite) colors.danger.copy(alpha = 0.45f) else Color.White.copy(alpha = if (colors.isDark) 0.22f else 0.72f)
                        )
                        CompactActionCircleButton(
                            icon = Icons.Default.Close,
                            contentDescription = "Dismiss from Continue Watching",
                            tint = colors.textSecondary,
                            containerColor = actionSurfaceColor,
                            onClick = onDismiss,
                            testTag = "home_dismiss_last_button",
                            borderColor = Color.White.copy(alpha = if (colors.isDark) 0.22f else 0.72f)
                        )
                    }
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
    modifier: Modifier = Modifier,
    isMissing: Boolean = false
) {
    val colors = PrismTheme.colors
    var showDetails by remember(entry.uri) { mutableStateOf(false) }
    val metrics = remember(entry.title, entry.lastPositionMs, entry.durationMs, entry.isStream, entry.updatedAt, isMissing) {
        buildContinueWatchingMetrics(entry, isMissing)
    }
    val restartIcon = ImageVector.vectorResource(R.drawable.ic_m_restart_alt)

    PrismCard(
        modifier = modifier
            .width(248.dp)
            .testTag("home_cw_card_$index"),
        shape = RoundedCornerShape(16.dp),
        borderColor = if (isMissing) colors.danger.copy(alpha = 0.40f) else colors.borderSubtle,
        ambientGlowColor = if (isMissing) colors.danger else colors.accent.copy(alpha = 0.55f),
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
                title = metrics.displayTitle,
                contentDescription = entry.title,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, PlayerPalette.scrimBottom.copy(alpha = 0.52f)),
                            startY = 60f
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
            val topBadge = when {
                isMissing -> "MISSING" to colors.danger
                metrics.episodeBadge != null -> metrics.episodeBadge to colors.accent
                entry.isStream -> metrics.formatHint to colors.secondaryAccent
                else -> "LOCAL" to colors.success
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(PlayerPalette.overlayPill)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = topBadge.first,
                    color = topBadge.second,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1
                )
            }
            if (metrics.relativeTime.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(PlayerPalette.overlayPill)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = metrics.relativeTime,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            }
            if (metrics.durationBadge.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(PlayerPalette.overlayPill)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = metrics.durationBadge,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }
            if (metrics.visualProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(PlayerPalette.trackInactive)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(metrics.visualProgress)
                            .height(4.dp)
                            .background(if (isMissing) colors.danger else colors.accent)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = metrics.displayTitle,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { showDetails = !showDetails }
                        .padding(vertical = 3.dp)
                        .testTag("home_cw_details_toggle_$index"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = metrics.inlineSummary,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (showDetails) "Hide details" else "Show details",
                        tint = colors.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
                AnimatedVisibility(
                    visible = showDetails,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Text(
                        text = "${metrics.pausedAtLabel} / ${metrics.totalLabel} · ${metrics.progressPercent}% · ${metrics.formatHint}",
                        color = colors.textMuted,
                        fontSize = 12.sp,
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
private fun ResumeBadgesRow(
    entry: WatchHistoryEntity,
    metrics: ContinueWatchingMetrics,
    isMissing: Boolean,
    showFormatBadge: Boolean = true
) {
    val colors = PrismTheme.colors
    PrismBadge(
        text = "RESUME LAST",
        color = colors.accent,
        containerColor = colors.accentSoft
    )
    if (isMissing) {
        PrismBadge(
            text = "MISSING",
            color = colors.danger,
            containerColor = colors.danger.copy(alpha = 0.14f)
        )
    } else if (metrics.episodeBadge != null) {
        PrismBadge(
            text = metrics.episodeBadge,
            color = colors.secondaryAccent,
            containerColor = colors.secondaryAccent.copy(alpha = 0.14f)
        )
    } else if (showFormatBadge) {
        PrismBadge(
            text = if (entry.isStream) metrics.formatHint else "LOCAL",
            color = if (entry.isStream) colors.secondaryAccent else colors.success,
            containerColor = if (entry.isStream) {
                colors.secondaryAccent.copy(alpha = 0.14f)
            } else {
                colors.successSoft
            }
        )
    } else {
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
}

@Composable
private fun ResumeThumbnailPoster(
    entry: WatchHistoryEntity,
    visualProgress: Float,
    durationBadge: String,
    width: Dp
) {
    val colors = PrismTheme.colors
    Box(
        modifier = Modifier
            .width(width)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (colors.isDark) 0.36f else 0.85f),
                        colors.borderSubtle.copy(alpha = 0.6f),
                        Color.White.copy(alpha = if (colors.isDark) 0.14f else 0.45f)
                    )
                ),
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        VideoThumbnailPreview(
            uriString = entry.uri,
            isStream = entry.isStream,
            isAudio = false,
            title = entry.title,
            contentDescription = entry.title,
            modifier = Modifier.fillMaxSize()
        )
        // Subtle gradient only at the bottom edge so poster art/frames stay bright and vibrant
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            PlayerPalette.scrimBottom.copy(alpha = 0.55f)
                        )
                    )
                )
        )
        // Center-slightly-up play badge so it never overlaps the bottom-right duration pill
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 8.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(PlayerPalette.overlayPill)
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
        if (durationBadge.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 5.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(PlayerPalette.overlayPill)
                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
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
        if (visualProgress > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .background(PlayerPalette.trackInactive)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(visualProgress.coerceIn(0f, 1f))
                        .height(3.5.dp)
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
    testTag: String,
    borderColor: Color = Color.Transparent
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
                .background(containerColor)
                .then(
                    if (borderColor != Color.Transparent) {
                        Modifier.border(1.dp, borderColor, CircleShape)
                    } else Modifier
                ),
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
private fun CompactDetailsChevronButton(
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String
) {
    val colors = PrismTheme.colors
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(28.dp)
            .clip(CircleShape)
            .semantics { this.contentDescription = if (expanded) "Hide details" else "Show details" }
            .clickable(onClick = onToggle)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(18.dp)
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
    val visualStyle = PrismTheme.visualStyle
    val detailsShape = RoundedCornerShape(12.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = detailsShape,
        color = styledSurfaceColor(
            baseColor = colors.surfaceContainer.copy(alpha = 0.90f),
            visualStyle = visualStyle,
            isDark = colors.isDark,
            glassTier = PrismGlassTier.FLOATING
        ),
        border = styledBorderStroke(
            baseBorderColor = colors.borderSubtle,
            visualStyle = visualStyle,
            isDark = colors.isDark,
            brutalInkColor = colors.textPrimary,
            glassTier = PrismGlassTier.FLOATING
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .prismGlassSheen(visualStyle, colors.isDark, PrismGlassTier.FLOATING)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ResumeDetailStat(label = "Paused", value = metrics.pausedAtLabel)
            ResumeDetailStat(label = "Total", value = metrics.totalLabel)
            ResumeDetailStat(label = "Left", value = metrics.remainingLabel)
            ResumeDetailStat(label = "Format", value = if (isStream) metrics.formatHint else "Local")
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
            fontSize = 12.sp,
            fontFamily = PlusJakartaFontFamily
        )
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1
        )
    }
}
