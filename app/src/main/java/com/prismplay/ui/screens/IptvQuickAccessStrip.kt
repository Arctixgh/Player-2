package com.prismplay.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.iptv.IptvXmltvParser
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.styledBorderStroke
import com.prismplay.ui.components.styledSurfaceColor
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.PrismTheme
import java.util.Locale

private enum class QuickAccessTab {
    RECENT,
    FAVORITES
}

internal data class QuickAccessChannelItem(
    val key: String,
    val streamUrl: String,
    val channelKey: String,
    val playlistId: Long,
    val name: String,
    val logoUrl: String?,
    val groupTitle: String,
    val tvgId: String?,
    val country: String?,
    val language: String?,
    val drmLicenseType: String?,
    val drmLicenseKey: String?,
    val isFavorite: Boolean
)

/**
 * Adaptive quick-access strip for Live TV that surfaces one-tap Resume Last,
 * Recently Tuned channels, and pinned Favorites in a compact footprint on both
 * portrait and landscape phones.
 */
@Composable
internal fun IptvQuickAccessStrip(
    recentChannels: List<IptvRecentChannelEntity>,
    favorites: List<IptvFavoriteEntity>,
    favoriteUrls: Set<String>,
    epgByTvgId: Map<String, List<IptvEpgProgramEntity>>,
    nowMs: Long,
    onPlayItem: (QuickAccessChannelItem) -> Unit,
    onClearRecent: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (recentChannels.isEmpty() && favorites.isEmpty()) return

    var activeTab by rememberSaveable {
        mutableStateOf(if (recentChannels.isNotEmpty()) QuickAccessTab.RECENT else QuickAccessTab.FAVORITES)
    }

    // Automatically fall back if the selected tab becomes empty (e.g., after clearing recents)
    LaunchedEffect(recentChannels.isEmpty(), favorites.isEmpty()) {
        if (activeTab == QuickAccessTab.RECENT && recentChannels.isEmpty() && favorites.isNotEmpty()) {
            activeTab = QuickAccessTab.FAVORITES
        } else if (activeTab == QuickAccessTab.FAVORITES && favorites.isEmpty() && recentChannels.isNotEmpty()) {
            activeTab = QuickAccessTab.RECENT
        }
    }

    val lastWatched = recentChannels.firstOrNull()
    val lastWatchedItem = remember(lastWatched, favoriteUrls) {
        lastWatched?.toQuickItem(isFavorite = lastWatched.streamUrl in favoriteUrls)
    }
    val lastWatchedNowTitle = remember(lastWatched, epgByTvgId, nowMs) {
        val tvgKey = lastWatched?.tvgId?.trim()?.lowercase(Locale.US) ?: return@remember null
        val programs = epgByTvgId[tvgKey] ?: return@remember null
        IptvXmltvParser.resolveNowAndNext(programs, nowMs).current?.title
    }

    val recentItems = remember(recentChannels, favoriteUrls) {
        recentChannels.take(12).map { rec ->
            rec.toQuickItem(isFavorite = rec.streamUrl in favoriteUrls)
        }
    }
    val favoriteItems = remember(favorites) {
        favorites.take(12).map { fav ->
            fav.toQuickItem()
        }
    }

    val shownChipItems = when (activeTab) {
        QuickAccessTab.RECENT -> if (recentItems.size > 1) recentItems.drop(1) else emptyList()
        QuickAccessTab.FAVORITES -> favoriteItems
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .testTag("iptv_quick_access_strip")
    ) {
        val isWideCompact = maxWidth >= 560.dp

        if (isWideCompact) {
            LandscapeQuickAccessBar(
                activeTab = activeTab,
                recentCount = recentItems.size,
                favoriteCount = favoriteItems.size,
                lastWatchedItem = lastWatchedItem,
                shownItems = shownChipItems,
                onSelectTab = { activeTab = it },
                onPlayItem = onPlayItem,
                onClearRecent = onClearRecent
            )
        } else {
            PortraitQuickAccessPanel(
                activeTab = activeTab,
                recentCount = recentItems.size,
                favoriteCount = favoriteItems.size,
                lastWatchedItem = lastWatchedItem,
                lastWatchedNowTitle = lastWatchedNowTitle,
                shownItems = shownChipItems,
                onSelectTab = { activeTab = it },
                onPlayItem = onPlayItem,
                onClearRecent = onClearRecent
            )
        }
    }
}

@Composable
private fun PortraitQuickAccessPanel(
    activeTab: QuickAccessTab,
    recentCount: Int,
    favoriteCount: Int,
    lastWatchedItem: QuickAccessChannelItem?,
    lastWatchedNowTitle: String?,
    shownItems: List<QuickAccessChannelItem>,
    onSelectTab: (QuickAccessTab) -> Unit,
    onPlayItem: (QuickAccessChannelItem) -> Unit,
    onClearRecent: () -> Unit
) {
    val colors = PrismTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Header row: quick tab pills + optional Clear action
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickTabPill(
                    label = "Recent ($recentCount)",
                    selected = activeTab == QuickAccessTab.RECENT,
                    onClick = { onSelectTab(QuickAccessTab.RECENT) },
                    testTag = "iptv_quick_tab_recent"
                )
                QuickTabPill(
                    label = "Fav ($favoriteCount)",
                    selected = activeTab == QuickAccessTab.FAVORITES,
                    onClick = { onSelectTab(QuickAccessTab.FAVORITES) },
                    showHeart = true,
                    testTag = "iptv_quick_tab_favorites"
                )
            }

            if (activeTab == QuickAccessTab.RECENT && recentCount > 0) {
                TextButton(
                    onClick = onClearRecent,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("iptv_quick_clear_recent")
                ) {
                    Text(
                        text = "Clear",
                        color = colors.textMuted,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        // Prominent one-tap Resume Last card when available
        if (lastWatchedItem != null) {
            ResumeLastChannelCard(
                item = lastWatchedItem,
                nowPlayingTitle = lastWatchedNowTitle,
                compact = false,
                onClick = { onPlayItem(lastWatchedItem) }
            )
        }

        // Scrollable compact row of quick-tap channels for the active tab
        if (shownItems.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(if (activeTab == QuickAccessTab.RECENT) "iptv_recent_row" else "iptv_favorites_quick_row")
            ) {
                items(shownItems, key = { it.key }) { item ->
                    QuickAccessChannelChip(
                        item = item,
                        onClick = { onPlayItem(item) }
                    )
                }
            }
        } else if (activeTab == QuickAccessTab.FAVORITES && favoriteCount == 0) {
            Text(
                text = "Tap the heart on any channel to pin it here for one-tap tuning.",
                color = colors.textMuted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .testTag("iptv_favorites_quick_empty_hint")
            )
        }
    }
}

@Composable
private fun LandscapeQuickAccessBar(
    activeTab: QuickAccessTab,
    recentCount: Int,
    favoriteCount: Int,
    lastWatchedItem: QuickAccessChannelItem?,
    shownItems: List<QuickAccessChannelItem>,
    onSelectTab: (QuickAccessTab) -> Unit,
    onPlayItem: (QuickAccessChannelItem) -> Unit,
    onClearRecent: () -> Unit
) {
    val colors = PrismTheme.colors

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (lastWatchedItem != null) {
            ResumeLastChannelCard(
                item = lastWatchedItem,
                nowPlayingTitle = null,
                compact = true,
                onClick = { onPlayItem(lastWatchedItem) },
                modifier = Modifier.widthIn(min = 168.dp, max = 236.dp)
            )
        }

        QuickTabPill(
            label = "Rec ($recentCount)",
            selected = activeTab == QuickAccessTab.RECENT,
            onClick = { onSelectTab(QuickAccessTab.RECENT) },
            testTag = "iptv_quick_tab_recent"
        )
        QuickTabPill(
            label = "Fav ($favoriteCount)",
            selected = activeTab == QuickAccessTab.FAVORITES,
            onClick = { onSelectTab(QuickAccessTab.FAVORITES) },
            showHeart = true,
            testTag = "iptv_quick_tab_favorites"
        )

        if (shownItems.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .weight(1f)
                    .testTag(if (activeTab == QuickAccessTab.RECENT) "iptv_recent_row" else "iptv_favorites_quick_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(shownItems, key = { it.key }) { item ->
                    QuickAccessChannelChip(
                        item = item,
                        onClick = { onPlayItem(item) }
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        if (activeTab == QuickAccessTab.RECENT && recentCount > 0) {
            TextButton(
                onClick = onClearRecent,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("iptv_quick_clear_recent")
            ) {
                Text(
                    text = "Clear",
                    color = colors.textMuted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun QuickTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    showHeart: Boolean = false
) {
    val colors = PrismTheme.colors
    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.accentSoft else colors.surfaceSubtle,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "quick_tab_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.accent else colors.textSecondary,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "quick_tab_fg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.accent.copy(alpha = 0.55f) else colors.borderSubtle,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "quick_tab_border"
    )

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (showHeart) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = if (selected) colors.accent else colors.textMuted,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                color = contentColor,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ResumeLastChannelCard(
    item: QuickAccessChannelItem,
    nowPlayingTitle: String?,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val shape = RoundedCornerShape(if (compact) 14.dp else 16.dp)

    Surface(
        onClick = onClick,
        shape = shape,
        color = colors.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
        modifier = modifier
            .then(if (compact) Modifier else Modifier.fillMaxWidth())
            .heightIn(min = 48.dp)
            .testTag("iptv_resume_last_button")
    ) {
        Row(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(colors.accentSoft.copy(alpha = 0.65f), colors.surface)
                    )
                )
                .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 6.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IptvChannelArtwork(
                logoUrl = item.logoUrl,
                channelName = item.name,
                width = if (compact) 36.dp else 44.dp,
                height = if (compact) 36.dp else 44.dp,
                cornerRadius = 10.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PrismBadge(
                        text = if (compact) "LAST" else "LAST WATCHED",
                        color = colors.accent,
                        containerColor = colors.accentSoft
                    )
                    if (item.isFavorite && !compact) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorite channel",
                            tint = colors.accent,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Text(
                    text = item.name,
                    color = colors.textPrimary,
                    style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!compact) {
                    val subtitle = nowPlayingTitle?.takeIf { it.isNotBlank() }?.let { "Now: $it" }
                        ?: item.groupTitle
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent)
                    .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Resume ${item.name}",
                        tint = colors.onAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    if (!compact) {
                        Text(
                            text = "Resume",
                            color = colors.onAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAccessChannelChip(
    item: QuickAccessChannelItem,
    onClick: () -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val shape = RoundedCornerShape(14.dp)

    Surface(
        onClick = onClick,
        shape = shape,
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.borderSubtle, visualStyle, colors.isDark, colors.textPrimary),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(max = 188.dp)
            .testTag("iptv_quick_chip_${item.key}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IptvChannelArtwork(
                logoUrl = item.logoUrl,
                channelName = item.name,
                width = 32.dp,
                height = 32.dp,
                cornerRadius = 8.dp
            )
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = item.name,
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.isFavorite) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorite",
                            tint = colors.accent,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
                Text(
                    text = item.groupTitle,
                    color = colors.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft)
                    .border(1.dp, colors.accent.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play ${item.name}",
                    tint = colors.accent,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

private fun IptvRecentChannelEntity.toQuickItem(isFavorite: Boolean): QuickAccessChannelItem =
    QuickAccessChannelItem(
        key = "rec_$id",
        streamUrl = streamUrl,
        channelKey = channelKey,
        playlistId = playlistId,
        name = name,
        logoUrl = logoUrl,
        groupTitle = groupTitle,
        tvgId = tvgId,
        country = country,
        language = language,
        drmLicenseType = drmLicenseType,
        drmLicenseKey = drmLicenseKey,
        isFavorite = isFavorite
    )

private fun IptvFavoriteEntity.toQuickItem(): QuickAccessChannelItem =
    QuickAccessChannelItem(
        key = "fav_$id",
        streamUrl = streamUrl,
        channelKey = channelKey,
        playlistId = playlistId,
        name = name,
        logoUrl = logoUrl,
        groupTitle = groupTitle,
        tvgId = tvgId,
        country = country,
        language = language,
        drmLicenseType = drmLicenseType,
        drmLicenseKey = drmLicenseKey,
        isFavorite = true
    )
