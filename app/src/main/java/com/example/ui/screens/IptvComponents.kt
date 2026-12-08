package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.model.IptvChannelEntity
import com.example.data.model.IptvPlaylistEntity
import com.example.data.model.IptvRecentChannelEntity
import com.example.data.model.IptvSourceType
import com.example.diagnostics.UriSanitizer
import com.example.iptv.IptvEpgNowNext
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismCard
import com.example.ui.components.styledBorderStroke
import com.example.ui.components.styledSurfaceColor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrismTheme

/**
 * Medium-sized channel artwork container that preserves image aspect ratio without stretching
 * or distorting logos, and renders a crisp monogram fallback when logos are missing or fail.
 *
 * Sizing standards:
 * - List rows / TV Guide / Recents: 56.dp (within 52–64dp)
 * - Channel grid cards: 88.dp (within 80–100dp)
 */
@Composable
internal fun IptvChannelArtwork(
    logoUrl: String?,
    channelName: String,
    width: Dp = 84.dp,
    height: Dp = 62.dp,
    fillWidth: Boolean = false,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val innerPadding = if (height >= 90.dp) 6.dp else 3.dp
    val monogramSizeSp = if (height >= 90.dp) 22.sp else 17.sp

    val initials = remember(channelName) {
        channelName.trim()
            .split(" ", "-", "_", "/", "|")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { token ->
                token.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString().orEmpty()
            }
            .ifBlank { "TV" }
    }

    // Subtle neutral backdrop so both light and dark transparent channel logos remain legible
    val containerBg = if (colors.isDark) {
        colors.surfaceContainer
    } else {
        colors.surfaceSubtle
    }

    val sizeModifier = if (fillWidth) {
        modifier
            .fillMaxWidth()
            .height(height)
    } else {
        modifier
            .width(width)
            .height(height)
    }

    Box(
        modifier = sizeModifier
            .clip(shape)
            .background(containerBg)
            .border(1.dp, colors.borderSubtle, shape),
        contentAlignment = Alignment.Center
    ) {
        if (!logoUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(logoUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "$channelName logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                error = {
                    ChannelArtworkFallback(
                        initials = initials,
                        fontSizeSp = monogramSizeSp
                    )
                },
                loading = {
                    ChannelArtworkFallback(
                        initials = initials,
                        fontSizeSp = monogramSizeSp
                    )
                }
            )
        } else {
            ChannelArtworkFallback(
                initials = initials,
                fontSizeSp = monogramSizeSp
            )
        }
    }
}

@Composable
private fun ChannelArtworkFallback(
    initials: String,
    fontSizeSp: androidx.compose.ui.unit.TextUnit
) {
    val colors = PrismTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.accentSoft.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = colors.accent,
            fontSize = fontSizeSp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1
        )
    }
}

/**
 * Clean, modern list row for IPTV channel browsing.
 * Uses 56.dp medium channel artwork, clear typography hierarchy, full-row tap-to-play,
 * accessible 48.dp Favorite button, and a More Options overflow menu.
 */
@Composable
internal fun IptvChannelListItem(
    channel: IptvChannelEntity,
    isFavorite: Boolean,
    nowNext: IptvEpgNowNext?,
    showDivider: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShowDetails: () -> Unit
) {
    val colors = PrismTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onPlay)
                .padding(horizontal = 4.dp, vertical = 10.dp)
                .testTag("iptv_channel_row_${channel.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IptvChannelArtwork(
                logoUrl = channel.logoUrl,
                channelName = channel.name,
                width = 84.dp,
                height = 62.dp,
                cornerRadius = 12.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = channel.name,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val subtitleLine = remember(channel.groupTitle, channel.country, channel.language) {
                    buildList {
                        add(channel.groupTitle)
                        channel.country?.takeIf { it.isNotBlank() }?.let { add(it) }
                        channel.language?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }.joinToString(" · ")
                }
                Text(
                    text = subtitleLine,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                nowNext?.current?.let { liveProg ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                        )
                        Text(
                            text = "${liveProg.title} · ${formatEpgTime(liveProg.startTimeMs)}–${formatEpgTime(liveProg.endTimeMs)}",
                            color = colors.accent,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("iptv_fav_btn_${channel.id}")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remove ${channel.name} from favorites" else "Add ${channel.name} to favorites",
                    tint = if (isFavorite) colors.danger else colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("iptv_more_btn_${channel.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More options for ${channel.name}",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                ChannelOverflowMenu(
                    expanded = menuExpanded,
                    isFavorite = isFavorite,
                    onDismiss = { menuExpanded = false },
                    onPlay = {
                        menuExpanded = false
                        onPlay()
                    },
                    onToggleFavorite = {
                        menuExpanded = false
                        onToggleFavorite()
                    },
                    onShowDetails = {
                        menuExpanded = false
                        onShowDetails()
                    }
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 100.dp),
                thickness = 1.dp,
                color = colors.borderSubtle.copy(alpha = 0.65f)
            )
        }
    }
}

/**
 * Balanced, uniform-height channel grid card with centered 88.dp medium artwork,
 * crisp channel name and category, optional live EPG snippet, favorite toggle, and more menu.
 */
@Composable
internal fun IptvChannelGridCard(
    channel: IptvChannelEntity,
    isFavorite: Boolean,
    nowNext: IptvEpgNowNext?,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShowDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    var menuExpanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)

    Surface(
        onClick = onPlay,
        modifier = modifier
            .height(214.dp)
            .testTag("iptv_channel_grid_${channel.id}"),
        shape = shape,
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.borderSubtle, visualStyle, colors.isDark, colors.textPrimary),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Wide, prominent channel artwork stage preserving logo aspect ratio
            IptvChannelArtwork(
                logoUrl = channel.logoUrl,
                channelName = channel.name,
                height = 108.dp,
                fillWidth = true,
                cornerRadius = 12.dp
            )

            // Readable channel name & optional live program line
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = channel.name,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val liveTitle = nowNext?.current?.title
                if (!liveTitle.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                        )
                        Text(
                            text = liveTitle,
                            color = colors.accent,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = channel.groupTitle,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Clean bottom row: category tag (when EPG occupies above) + favorite & overflow menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (!nowNext?.current?.title.isNullOrBlank()) channel.groupTitle else (channel.country ?: ""),
                    color = colors.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                            tint = if (isFavorite) colors.danger else colors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { menuExpanded = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More options for ${channel.name}",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        ChannelOverflowMenu(
                            expanded = menuExpanded,
                            isFavorite = isFavorite,
                            onDismiss = { menuExpanded = false },
                            onPlay = {
                                menuExpanded = false
                                onPlay()
                            },
                            onToggleFavorite = {
                                menuExpanded = false
                                onToggleFavorite()
                            },
                            onShowDetails = {
                                menuExpanded = false
                                onShowDetails()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelOverflowMenu(
    expanded: Boolean,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShowDetails: () -> Unit
) {
    val colors = PrismTheme.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated
    ) {
        DropdownMenuItem(
            text = { Text("Watch Live", color = colors.textPrimary) },
            leadingIcon = {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = colors.accent)
            },
            onClick = onPlay
        )
        DropdownMenuItem(
            text = {
                Text(
                    if (isFavorite) "Remove Favorite" else "Add to Favorites",
                    color = colors.textPrimary
                )
            },
            leadingIcon = {
                Icon(
                    if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = null,
                    tint = if (isFavorite) colors.danger else colors.textSecondary
                )
            },
            onClick = onToggleFavorite
        )
        DropdownMenuItem(
            text = { Text("Channel Info & Guide", color = colors.textPrimary) },
            leadingIcon = {
                Icon(Icons.Default.Info, contentDescription = null, tint = colors.textSecondary)
            },
            onClick = onShowDetails
        )
    }
}

/**
 * Compact recently watched channel tile for the IPTV landing header strip.
 * Uses 56.dp medium channel artwork with clean label underneath.
 */
@Composable
internal fun IptvRecentChannelTile(
    recent: IptvRecentChannelEntity,
    onPlay: () -> Unit
) {
    val colors = PrismTheme.colors
    Column(
        modifier = Modifier
            .width(104.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onPlay)
            .padding(vertical = 4.dp, horizontal = 4.dp)
            .testTag("iptv_recent_tile_${recent.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        IptvChannelArtwork(
            logoUrl = recent.logoUrl,
            channelName = recent.name,
            width = 96.dp,
            height = 68.dp,
            cornerRadius = 12.dp
        )
        Text(
            text = recent.name,
            color = colors.textPrimary,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Clear, compact playlist management card containing playlist name, source tag,
 * channel count, last refreshed time, error state (if any), and management actions.
 */
@Composable
internal fun IptvPlaylistCompactCard(
    playlist: IptvPlaylistEntity,
    isActive: Boolean,
    isBusy: Boolean,
    onSelectAndBrowse: () -> Unit,
    onRefresh: () -> Unit,
    onRename: () -> Unit,
    onConfigureEpg: () -> Unit,
    onOpenDetails: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val colors = PrismTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }

    PrismCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_playlist_card_${playlist.id}"),
        shape = RoundedCornerShape(14.dp),
        containerColor = if (isActive) colors.accentSoft.copy(alpha = 0.55f) else colors.surface,
        borderColor = if (isActive) colors.accent else colors.borderSubtle,
        onClick = onSelectAndBrowse
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isActive) colors.accent.copy(alpha = 0.16f) else colors.surfaceContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = if (isActive) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(20.dp)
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
                            text = playlist.name,
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        PrismBadge(
                            text = if (playlist.sourceType == IptvSourceType.LOCAL_FILE) "FILE" else "URL",
                            color = if (isActive) colors.accent else colors.textSecondary,
                            containerColor = if (isActive) colors.accentSoft else colors.surfaceContainer
                        )
                    }
                    Text(
                        text = buildString {
                            append("${playlist.channelCount} channels")
                            if (playlist.lastRefreshedAt > 0L) {
                                append(" · Updated ${formatIptvTimestamp(playlist.lastRefreshedAt)}")
                            }
                        },
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("iptv_playlist_refresh_${playlist.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh ${playlist.name}",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("iptv_playlist_more_${playlist.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Manage ${playlist.name}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = colors.surfaceElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("Browse Channels", color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Default.LiveTv, null, tint = colors.accent) },
                            onClick = {
                                menuExpanded = false
                                onSelectAndBrowse()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Refresh Playlist", color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Default.Refresh, null, tint = colors.textSecondary) },
                            onClick = {
                                menuExpanded = false
                                onRefresh()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Rename", color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Default.Edit, null, tint = colors.textSecondary) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("TV Guide (EPG)", color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Default.Schedule, null, tint = colors.textSecondary) },
                            onClick = {
                                menuExpanded = false
                                onConfigureEpg()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Details & Headers", color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Default.Tune, null, tint = colors.textSecondary) },
                            onClick = {
                                menuExpanded = false
                                onOpenDetails()
                            }
                        )
                        HorizontalDivider(color = colors.borderSubtle)
                        DropdownMenuItem(
                            text = { Text("Remove Playlist", color = colors.danger) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = colors.danger) },
                            onClick = {
                                menuExpanded = false
                                onDeleteRequest()
                            }
                        )
                    }
                }
            }

            // Compact sanitized source line
            Text(
                text = UriSanitizer.sanitizeUrl(playlist.sourceUri),
                color = colors.textMuted,
                fontSize = 11.sp,
                fontFamily = JetBrainsMonoFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!playlist.lastError.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.dangerSoft)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = playlist.lastError,
                        color = colors.danger,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Clean TV Guide row with 56.dp medium channel artwork, Now Playing progress bar,
 * Next Up schedule, full-item tap to watch live, and schedule details action.
 */
@Composable
internal fun IptvGuideChannelRow(
    channel: IptvChannelEntity,
    nowNext: IptvEpgNowNext,
    nowMs: Long,
    showDivider: Boolean,
    onPlay: () -> Unit,
    onShowDetails: () -> Unit
) {
    val colors = PrismTheme.colors
    val progress = nowNext.progressFraction(nowMs)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onPlay)
                .padding(horizontal = 4.dp, vertical = 12.dp)
                .testTag("iptv_guide_card_${channel.id}"),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IptvChannelArtwork(
                logoUrl = channel.logoUrl,
                channelName = channel.name,
                width = 80.dp,
                height = 60.dp,
                cornerRadius = 12.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = channel.name,
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = channel.groupTitle,
                        color = colors.textMuted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }

                nowNext.current?.let { live ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = live.title,
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${formatEpgTime(live.startTimeMs)}–${formatEpgTime(live.endTimeMs)}",
                            color = colors.accent,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.surfaceContainer)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.accent)
                        )
                    }
                }

                nowNext.next?.let { upcoming ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Next · ${upcoming.title}",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = formatEpgTime(upcoming.startTimeMs),
                            color = colors.textMuted,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }
            }

            IconButton(
                onClick = onShowDetails,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Full schedule for ${channel.name}",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 96.dp),
                thickness = 1.dp,
                color = colors.borderSubtle.copy(alpha = 0.65f)
            )
        }
    }
}

/**
 * Clean category section heading displayed above grouped or filtered channels.
 */
@Composable
internal fun IptvCategoryHeading(
    title: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "$count",
            color = colors.textMuted,
            fontSize = 12.sp,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Compact progress / feedback strip for playlist imports, refreshes, and error states.
 */
@Composable
internal fun IptvFeedbackStrip(
    isBusy: Boolean,
    busyLabel: String?,
    statusMessage: String?,
    errorMessage: String?,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    val isError = !errorMessage.isNullOrBlank() && !isBusy
    val bgColor = when {
        isBusy -> colors.accentSoft
        isError -> colors.dangerSoft
        else -> colors.successSoft
    }
    val fgColor = when {
        isBusy -> colors.accent
        isError -> colors.danger
        else -> colors.success
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_feedback_banner"),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isError) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = when {
                        isBusy -> busyLabel ?: "Updating IPTV..."
                        isError -> errorMessage!!
                        else -> statusMessage.orEmpty()
                    },
                    color = fgColor,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                if (!isBusy) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss message",
                            tint = fgColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
            if (isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = colors.accent,
                    trackColor = colors.accent.copy(alpha = 0.18f)
                )
            }
        }
    }
}
