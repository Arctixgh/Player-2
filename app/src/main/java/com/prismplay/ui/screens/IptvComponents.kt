package com.prismplay.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.data.model.IptvSourceType
import com.prismplay.diagnostics.UriSanitizer
import com.prismplay.iptv.IptvEpgNowNext
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.styledBorderStroke
import com.prismplay.ui.components.styledSurfaceColor
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.PrismTheme

/**
 * Extracts a broadcast quality badge (e.g., 4K, UHD, FHD, HD, HEVC) from a channel title if present.
 */
internal fun extractChannelQualityBadge(channelName: String): String? {
    val upper = channelName.uppercase()
    return when {
        Regex("\\b(4K|UHD|2160P)\\b").containsMatchIn(upper) -> "4K UHD"
        Regex("\\b(FHD|1080P|1080I)\\b").containsMatchIn(upper) -> "FHD"
        Regex("\\b(HD|720P)\\b").containsMatchIn(upper) -> "HD"
        Regex("\\b(HEVC|H265)\\b").containsMatchIn(upper) -> "HEVC"
        else -> null
    }
}

/**
 * Studio-grade channel logo stage with radial accent backlight, aspect-ratio-safe image rendering,
 * and a bold broadcast monogram fallback when logos are missing or unreachable.
 */
@Composable
internal fun IptvChannelArtwork(
    logoUrl: String?,
    channelName: String,
    width: Dp = 88.dp,
    height: Dp = 64.dp,
    fillWidth: Boolean = false,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val innerPadding = if (height >= 90.dp) 10.dp else 6.dp
    val monogramSizeSp = if (height >= 90.dp) 22.sp else 16.sp

    val initials = remember(channelName) {
        channelName.trim()
            .split(" ", "-", "_", "/", "|", ".")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { token ->
                token.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString().orEmpty()
            }
            .ifBlank { "TV" }
    }

    val stageBaseColor = if (colors.isDark) {
        colors.surfaceContainer
    } else {
        colors.surfaceSubtle
    }
    val glowColor = colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.10f)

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
            .background(stageBaseColor)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor, Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        radius = size.maxDimension * 0.75f
                    )
                )
            }
            .border(1.dp, colors.borderSubtle, shape),
        contentAlignment = Alignment.Center
    ) {
        if (!logoUrl.isNullOrBlank()) {
            var imageLoaded by remember(logoUrl) { mutableStateOf(false) }
            if (!imageLoaded) {
                ChannelArtworkFallback(
                    initials = initials,
                    fontSizeSp = monogramSizeSp
                )
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(logoUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "$channelName logo",
                contentScale = ContentScale.Fit,
                onSuccess = { imageLoaded = true },
                onError = { imageLoaded = false },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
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
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        colors.accentSoft.copy(alpha = 0.65f),
                        colors.surfaceContainer.copy(alpha = 0.35f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = colors.accent,
            fontSize = fontSizeSp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = JetBrainsMonoFontFamily,
            letterSpacing = 1.sp,
            maxLines = 1
        )
    }
}

/**
 * Redesigned Broadcast Deck List Card for IPTV channel browsing.
 * Features a tactile card container, channel number badge, artwork stage, quality/DRM tags,
 * live EPG program title + progress bar, and accessible Favorite & Overflow controls.
 */
@Composable
internal fun IptvChannelListItem(
    channel: IptvChannelEntity,
    channelNumber: Int = 0,
    isFavorite: Boolean,
    sourcePlaylistName: String? = null,
    nowNext: IptvEpgNowNext?,
    nowMs: Long = System.currentTimeMillis(),
    showDivider: Boolean = false,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShowDetails: () -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    var menuExpanded by remember { mutableStateOf(false) }
    val qualityBadge = remember(channel.name) { extractChannelQualityBadge(channel.name) }
    val hasDrm = !channel.drmLicenseType.isNullOrBlank()
    val liveProgram = nowNext?.current
    val liveProgress = remember(nowNext, nowMs) {
        nowNext?.progressFraction(nowMs) ?: 0f
    }

    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onPlay,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_channel_row_${channel.id}"),
        shape = shape,
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        border = styledBorderStroke(
            if (isFavorite) colors.accent.copy(alpha = 0.38f) else colors.borderSubtle,
            visualStyle,
            colors.isDark,
            colors.textPrimary
        ),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Artwork stage with optional top-left channel number pill
                Box(contentAlignment = Alignment.TopStart) {
                    IptvChannelArtwork(
                        logoUrl = channel.logoUrl,
                        channelName = channel.name,
                        width = 88.dp,
                        height = 62.dp,
                        cornerRadius = 12.dp
                    )
                    if (channelNumber > 0) {
                        Box(
                            modifier = Modifier
                                .padding(4.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.background.copy(alpha = 0.84f))
                                .border(0.5.dp, colors.borderSubtle, RoundedCornerShape(6.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = String.format("%02d", channelNumber),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Channel identity, metadata chips & live EPG snippet
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = channel.name,
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (qualityBadge != null) {
                            PrismBadge(
                                text = qualityBadge,
                                color = colors.accent,
                                containerColor = colors.accentSoft
                            )
                        }
                        if (hasDrm) {
                            PrismBadge(
                                text = "DRM",
                                color = colors.warning,
                                containerColor = colors.warningSoft
                            )
                        }
                    }

                    // Category, Country, Language pill row
                    val metaSummary = remember(channel.groupTitle, channel.country, channel.language) {
                        buildList {
                            add(channel.groupTitle)
                            channel.country?.takeIf { it.isNotBlank() }?.let { add(it) }
                            channel.language?.takeIf { it.isNotBlank() }?.let { add(it) }
                        }.joinToString(" • ")
                    }
                    Text(
                        text = metaSummary,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (isFavorite && !sourcePlaylistName.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.danger.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_folder),
                                contentDescription = null,
                                tint = colors.danger,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "From: $sourcePlaylistName",
                                color = colors.danger,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (liveProgram != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.success)
                            )
                            Text(
                                text = liveProgram.title,
                                color = colors.accent,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(
                                text = "${formatEpgTime(liveProgram.startTimeMs)}–${formatEpgTime(liveProgram.endTimeMs)}",
                                color = colors.textMuted,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }
                }

                // Actions: Favorite toggle + Overflow menu
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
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
            }

            // Bottom EPG progress bar when a live program is active
            if (liveProgram != null && liveProgress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(colors.surfaceContainer)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(liveProgress.coerceIn(0.04f, 1f))
                            .height(3.dp)
                            .background(colors.accent)
                    )
                }
            }
        }
    }
}

/**
 * Broadcast Studio Grid Card with top showcase stage, floating category & favorite badges,
 * live play indicator, channel identity, and EPG progress bar.
 */
@Composable
internal fun IptvChannelGridCard(
    channel: IptvChannelEntity,
    channelNumber: Int = 0,
    isFavorite: Boolean,
    sourcePlaylistName: String? = null,
    nowNext: IptvEpgNowNext?,
    nowMs: Long = System.currentTimeMillis(),
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShowDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    var menuExpanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    val qualityBadge = remember(channel.name) { extractChannelQualityBadge(channel.name) }
    val hasDrm = !channel.drmLicenseType.isNullOrBlank()
    val liveProgram = nowNext?.current
    val liveProgress = remember(nowNext, nowMs) {
        nowNext?.progressFraction(nowMs) ?: 0f
    }

    Surface(
        onClick = onPlay,
        modifier = modifier
            .height(236.dp)
            .testTag("iptv_channel_grid_${channel.id}"),
        shape = shape,
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        border = styledBorderStroke(
            if (isFavorite) colors.accent.copy(alpha = 0.45f) else colors.borderSubtle,
            visualStyle,
            colors.isDark,
            colors.textPrimary
        ),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top artwork stage with overlaid badges
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
            ) {
                IptvChannelArtwork(
                    logoUrl = channel.logoUrl,
                    channelName = channel.name,
                    height = 112.dp,
                    fillWidth = true,
                    cornerRadius = 14.dp
                )

                // Top-left channel number / quality pill
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (channelNumber > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.background.copy(alpha = 0.84f))
                                .border(0.5.dp, colors.borderSubtle, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = String.format("#%02d", channelNumber),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (qualityBadge != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.accent.copy(alpha = 0.90f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = qualityBadge,
                                color = colors.onAccent,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Top-right favorite quick toggle
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.background.copy(alpha = 0.82f))
                        .border(0.5.dp, colors.borderSubtle, CircleShape)
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                        tint = if (isFavorite) colors.danger else colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Bottom-right play badge
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = colors.onAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Channel title + EPG / category subtitle
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = channel.name,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (isFavorite && !sourcePlaylistName.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.danger.copy(alpha = 0.12f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_folder),
                            contentDescription = null,
                            tint = colors.danger,
                            modifier = Modifier.size(9.dp)
                        )
                        Text(
                            text = "From: $sourcePlaylistName",
                            color = colors.danger,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (liveProgram != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(colors.success)
                        )
                        Text(
                            text = liveProgram.title,
                            color = colors.accent,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (liveProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.surfaceContainer)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(liveProgress.coerceIn(0.05f, 1f))
                                    .height(3.dp)
                                    .background(colors.accent)
                            )
                        }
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

            // Bottom metadata tag + overflow trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (hasDrm) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "ClearKey DRM",
                            tint = colors.warning,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Text(
                        text = if (liveProgram != null) channel.groupTitle else (channel.country ?: channel.language ?: "LIVE"),
                        color = colors.textMuted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable { menuExpanded = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More options for ${channel.name}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(17.dp)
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
            text = { Text("Watch Live Stream", color = colors.textPrimary) },
            leadingIcon = {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = colors.accent)
            },
            onClick = onPlay
        )
        DropdownMenuItem(
            text = {
                Text(
                    if (isFavorite) "Remove from Favorites" else "Save to Favorites",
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
            text = { Text("Channel Specs & EPG Guide", color = colors.textPrimary) },
            leadingIcon = {
                Icon(Icons.Default.Info, contentDescription = null, tint = colors.textSecondary)
            },
            onClick = onShowDetails
        )
    }
}

/**
 * Redesigned Quick Zapper Tile for Recently Watched IPTV channels.
 * Styled as a horizontal broadcast monitor card with live play indicator and group label.
 */
@Composable
internal fun IptvRecentChannelTile(
    recent: IptvRecentChannelEntity,
    onPlay: () -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val shape = RoundedCornerShape(16.dp)

    Surface(
        onClick = onPlay,
        shape = shape,
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.borderSubtle, visualStyle, colors.isDark, colors.textPrimary),
        modifier = Modifier
            .width(156.dp)
            .testTag("iptv_recent_tile_${recent.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                IptvChannelArtwork(
                    logoUrl = recent.logoUrl,
                    channelName = recent.name,
                    height = 72.dp,
                    fillWidth = true,
                    cornerRadius = 12.dp
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = colors.onAccent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = recent.name,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = recent.groupTitle,
                    color = colors.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Redesigned IPTV Source Card with active tuner indicator, protocol & EPG badges,
 * sanitized monospace endpoint pill, error banner, and direct quick-action bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IptvPlaylistCompactCard(
    playlist: IptvPlaylistEntity,
    isActive: Boolean,
    isBusy: Boolean,
    onSelectAndBrowse: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onRefresh: () -> Unit,
    onRetryEpg: (() -> Unit)? = null,
    onUpdateLink: () -> Unit = {},
    onRename: () -> Unit,
    onConfigureEpg: () -> Unit,
    onOpenDetails: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val colors = PrismTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val hasCustomHeaders = !playlist.userAgent.isNullOrBlank() ||
        !playlist.referer.isNullOrBlank() ||
        !playlist.authHeader.isNullOrBlank() ||
        !playlist.customHeadersRaw.isNullOrBlank()
    val hasEpg = !playlist.epgUrl.isNullOrBlank()
    val hasPlaylistError = !playlist.lastError.isNullOrBlank()
    val hasEpgError = hasEpg && !playlist.epgLastError.isNullOrBlank()
    val healthLabel = when {
        hasPlaylistError -> "UNREACHABLE"
        hasEpgError -> "EPG ERR"
        playlist.lastRefreshedAt > 0L -> "HEALTHY"
        else -> "PENDING"
    }
    val healthFg = when {
        hasPlaylistError -> colors.danger
        hasEpgError -> colors.warning
        playlist.lastRefreshedAt > 0L -> colors.success
        else -> colors.textMuted
    }
    val healthBg = when {
        hasPlaylistError -> colors.dangerSoft
        hasEpgError -> colors.warningSoft
        playlist.lastRefreshedAt > 0L -> colors.successSoft
        else -> colors.surfaceContainer
    }

    PrismCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_playlist_card_${playlist.id}"),
        shape = RoundedCornerShape(18.dp),
        containerColor = if (isActive) colors.accentSoft.copy(alpha = 0.42f) else colors.surface,
        borderColor = if (isActive) colors.accent else colors.borderSubtle,
        onClick = onSelectAndBrowse
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isActive) colors.accent.copy(alpha = 0.20f) else colors.surfaceContainer
                        )
                        .border(
                            1.dp,
                            if (isActive) colors.accent.copy(alpha = 0.45f) else colors.borderSubtle,
                            RoundedCornerShape(14.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playlist.sourceType == IptvSourceType.LOCAL_FILE) {
                            ImageVector.vectorResource(R.drawable.ic_m_folder)
                        } else {
                            ImageVector.vectorResource(R.drawable.ic_m_cloud_queue)
                        },
                        contentDescription = null,
                        tint = if (isActive) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = playlist.name,
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isActive) {
                            PrismBadge(
                                text = "ACTIVE SOURCE",
                                color = colors.accent,
                                containerColor = colors.accentSoft
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PrismBadge(
                            text = healthLabel,
                            color = healthFg,
                            containerColor = healthBg
                        )
                        PrismBadge(
                            text = if (playlist.sourceType == IptvSourceType.LOCAL_FILE) "LOCAL M3U" else "REMOTE M3U8",
                            color = colors.textSecondary,
                            containerColor = colors.surfaceContainer
                        )
                        PrismBadge(
                            text = "${playlist.channelCount} CH",
                            color = colors.accent,
                            containerColor = colors.accentSoft.copy(alpha = 0.7f)
                        )
                        if (playlist.isFavorite) {
                            PrismBadge(
                                text = "FAVOURITE",
                                color = colors.danger,
                                containerColor = colors.danger.copy(alpha = 0.16f)
                            )
                        }
                        if (hasEpg) {
                            PrismBadge(
                                text = "XMLTV EPG",
                                color = colors.success,
                                containerColor = colors.successSoft
                            )
                        }
                        if (hasCustomHeaders) {
                            PrismBadge(
                                text = "HEADERS",
                                color = colors.warning,
                                containerColor = colors.warningSoft
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("iptv_playlist_fav_${playlist.id}")
                ) {
                    Icon(
                        imageVector = if (playlist.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (playlist.isFavorite) "Remove ${playlist.name} from favourites" else "Mark ${playlist.name} as favourite",
                        tint = if (playlist.isFavorite) colors.danger else colors.textSecondary,
                        modifier = Modifier.size(20.dp)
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
                        tint = colors.accent,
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
                            text = {
                                Text(
                                    if (playlist.isFavorite) "Remove from Favourites" else "Mark as Favourite",
                                    color = colors.textPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (playlist.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    null,
                                    tint = if (playlist.isFavorite) colors.danger else colors.textSecondary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleFavorite()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Tune Source Channels", color = colors.textPrimary) },
                            leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_m_live_tv), null, tint = colors.accent) },
                            onClick = {
                                menuExpanded = false
                                onSelectAndBrowse()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Sync Playlist Now", color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Default.Refresh, null, tint = colors.textSecondary) },
                            onClick = {
                                menuExpanded = false
                                onRefresh()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Update M3U Link", color = colors.textPrimary) },
                            leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_m_link), null, tint = colors.accent) },
                            onClick = {
                                menuExpanded = false
                                onUpdateLink()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Rename Source", color = colors.textPrimary) },
                            leadingIcon = { Icon(Icons.Default.Edit, null, tint = colors.textSecondary) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("XMLTV Guide (EPG)", color = colors.textPrimary) },
                            leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_m_schedule), null, tint = colors.textSecondary) },
                            onClick = {
                                menuExpanded = false
                                onConfigureEpg()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("HTTP Headers & Details", color = colors.textPrimary) },
                            leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_m_tune), null, tint = colors.textSecondary) },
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

            // Sanitized endpoint & last sync pill (tap to update M3U link)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceContainer.copy(alpha = 0.65f))
                    .clickable(enabled = !isBusy, onClick = onUpdateLink)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("iptv_playlist_edit_link_${playlist.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_link),
                    contentDescription = "Edit M3U link",
                    tint = colors.accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = UriSanitizer.sanitizeUrl(playlist.sourceUri),
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (playlist.lastRefreshedAt > 0L) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatIptvTimestamp(playlist.lastRefreshedAt),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Update M3U link for ${playlist.name}",
                    tint = colors.accent,
                    modifier = Modifier.size(13.dp)
                )
            }

            // Quick studio action pills (Browse, Update Link, EPG, Headers)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaylistActionChip(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                    label = "Browse",
                    emphasized = true,
                    onClick = onSelectAndBrowse,
                    modifier = Modifier.weight(1f)
                )
                PlaylistActionChip(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_link),
                    label = "Link",
                    emphasized = false,
                    onClick = onUpdateLink,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("iptv_playlist_link_chip_${playlist.id}")
                )
                PlaylistActionChip(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                    label = if (hasEpg) "EPG" else "Add EPG",
                    emphasized = false,
                    onClick = onConfigureEpg,
                    modifier = Modifier.weight(1f)
                )
                PlaylistActionChip(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_settings_ethernet),
                    label = "Headers",
                    emphasized = false,
                    onClick = onOpenDetails,
                    modifier = Modifier.weight(1f)
                )
            }

            if (hasPlaylistError) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.dangerSoft)
                        .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_error_outline),
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = playlist.lastError.orEmpty(),
                        color = colors.danger,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = onRefresh,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(8.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("iptv_playlist_retry_${playlist.id}")
                    ) {
                        Text(
                            text = "Retry",
                            color = colors.danger,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (hasEpgError) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.warningSoft)
                        .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                        contentDescription = null,
                        tint = colors.warning,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "EPG: ${playlist.epgLastError.orEmpty()}",
                        color = colors.warning,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = { onRetryEpg?.invoke() ?: onConfigureEpg() },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(8.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("iptv_playlist_retry_epg_${playlist.id}")
                    ) {
                        Text(
                            text = "Retry EPG",
                            color = colors.warning,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    emphasized: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (emphasized) colors.accent else colors.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (emphasized) colors.accent else colors.borderSubtle
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (emphasized) colors.onAccent else colors.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                color = if (emphasized) colors.onAccent else colors.textPrimary,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Redesigned Broadcast EPG Timeline Card with "ON AIR" progress gauge, elapsed percentage,
 * and structured "UP NEXT" schedule row.
 */
@Composable
internal fun IptvGuideChannelRow(
    channel: IptvChannelEntity,
    nowNext: IptvEpgNowNext,
    nowMs: Long,
    showDivider: Boolean = false,
    onPlay: () -> Unit,
    onShowDetails: () -> Unit
) {
    val colors = PrismTheme.colors
    val visualStyle = PrismTheme.visualStyle
    val progress = nowNext.progressFraction(nowMs)
    val percentInt = (progress * 100f).toInt().coerceIn(0, 100)

    Surface(
        onClick = onPlay,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_guide_card_${channel.id}"),
        shape = RoundedCornerShape(16.dp),
        color = styledSurfaceColor(colors.surface, visualStyle, colors.isDark),
        border = styledBorderStroke(colors.borderSubtle, visualStyle, colors.isDark, colors.textPrimary),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top channel header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IptvChannelArtwork(
                    logoUrl = channel.logoUrl,
                    channelName = channel.name,
                    width = 78.dp,
                    height = 54.dp,
                    cornerRadius = 12.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = channel.name,
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PrismBadge(
                            text = channel.groupTitle,
                            color = colors.textSecondary,
                            containerColor = colors.surfaceContainer
                        )
                        if (nowNext.current != null) {
                            PrismBadge(
                                text = "ON AIR • $percentInt%",
                                color = colors.success,
                                containerColor = colors.successSoft
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onShowDetails,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                        contentDescription = "Full schedule for ${channel.name}",
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // ON AIR program block
            nowNext.current?.let { live ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft.copy(alpha = 0.45f))
                        .border(1.dp, colors.accent.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.success)
                            )
                            Text(
                                text = live.title,
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${formatEpgTime(live.startTimeMs)} – ${formatEpgTime(live.endTimeMs)}",
                            color = colors.accent,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.surfaceContainer)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.coerceIn(0.04f, 1f))
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.accent)
                        )
                    }
                }
            }

            // UP NEXT program block
            nowNext.next?.let { upcoming ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceContainer.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "UP NEXT",
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = upcoming.title,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatEpgTime(upcoming.startTimeMs),
                        color = colors.textMuted,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }
        }
    }
}

/**
 * Editorial Broadcast Section Heading with accent bar and monospace channel counter pill.
 */
@Composable
internal fun IptvCategoryHeading(
    title: String,
    count: Int,
    subtitle: String? = null,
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
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.accent)
            )
            Column {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceContainer)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = "$count CH",
                color = colors.accent,
                fontSize = 12.sp,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Studio telemetry banner for playlist imports, EPG syncs, and network diagnostics.
 */
@Composable
internal fun IptvFeedbackStrip(
    isBusy: Boolean,
    busyLabel: String?,
    statusMessage: String?,
    errorMessage: String?,
    onDismiss: () -> Unit,
    progressFraction: Float? = null,
    onCancel: (() -> Unit)? = null
) {
    val colors = PrismTheme.colors
    val isError = !errorMessage.isNullOrBlank() && !isBusy
    val isPartialWarning = isError && !statusMessage.isNullOrBlank()
    val bgColor = when {
        isBusy -> colors.accentSoft
        isPartialWarning -> colors.warningSoft
        isError -> colors.dangerSoft
        else -> colors.successSoft
    }
    val fgColor = when {
        isBusy -> colors.accent
        isPartialWarning -> colors.warning
        isError -> colors.danger
        else -> colors.success
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_feedback_banner"),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.40f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = when {
                        isBusy -> Icons.Default.Refresh
                        isError -> ImageVector.vectorResource(R.drawable.ic_m_error_outline)
                        else -> Icons.Default.CheckCircle
                    },
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = when {
                        isBusy -> busyLabel ?: "Synchronizing live IPTV streams..."
                        isError -> errorMessage.orEmpty()
                        else -> statusMessage.orEmpty()
                    },
                    color = fgColor,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (isBusy && onCancel != null) {
                    Surface(
                        onClick = onCancel,
                        shape = RoundedCornerShape(8.dp),
                        color = colors.dangerSoft,
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("iptv_scan_cancel_btn")
                    ) {
                        Text(
                            text = "Stop",
                            color = colors.danger,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                } else if (!isBusy) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss message",
                            tint = fgColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            if (isBusy) {
                if (progressFraction != null) {
                    LinearProgressIndicator(
                        progress = { progressFraction.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = colors.accent,
                        trackColor = colors.accent.copy(alpha = 0.18f)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = colors.accent,
                        trackColor = colors.accent.copy(alpha = 0.18f)
                    )
                }
            }
        }
    }
}

/**
 * Dismissible report card summarizing the latest fault-tolerant IPTV & playlist scan
 * including alive counts, unreachable playlist sources, and auto-ejected unresponsive streams.
 */
@Composable
internal fun IptvScanReportCard(
    report: com.prismplay.iptv.IptvScanReport,
    onDismiss: () -> Unit,
    onRestoreQuarantined: (() -> Unit)? = null
) {
    val colors = PrismTheme.colors
    val hasIssues = report.hasIssues

    PrismCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_scan_report_card"),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (hasIssues) {
                        ImageVector.vectorResource(R.drawable.ic_m_error_outline)
                    } else {
                        Icons.Default.CheckCircle
                    },
                    contentDescription = null,
                    tint = if (hasIssues) colors.warning else colors.success,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (report.wasCancelled) "Scan Stopped • ${report.scopeLabel}" else "Verification Report • ${report.scopeLabel}",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = report.summaryMessage(),
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("iptv_scan_report_dismiss_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss scan report",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PrismBadge(
                    text = "${report.aliveCount} ALIVE",
                    color = colors.success,
                    containerColor = colors.successSoft
                )
                if (report.ejectedCount > 0) {
                    PrismBadge(
                        text = if (report.autoEjected) "${report.ejectedCount} QUARANTINED" else "${report.ejectedCount} DEAD",
                        color = colors.warning,
                        containerColor = colors.warningSoft
                    )
                }
                if (report.failedPlaylistNames.isNotEmpty()) {
                    PrismBadge(
                        text = "${report.failedPlaylistNames.size} SKIPPED",
                        color = colors.danger,
                        containerColor = colors.dangerSoft
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (report.autoEjected && report.ejectedCount > 0 && onRestoreQuarantined != null) {
                    Surface(
                        onClick = onRestoreQuarantined,
                        shape = RoundedCornerShape(10.dp),
                        color = colors.accentSoft,
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("iptv_scan_report_restore_btn")
                    ) {
                        Text(
                            text = "Restore All",
                            color = colors.accent,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (report.ejectedStreams.isNotEmpty()) {
                HorizontalDivider(color = colors.borderSubtle)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (report.autoEjected) {
                            "Quarantined unresponsive streams (recoverable)"
                        } else {
                            "Unresponsive streams detected"
                        },
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    report.ejectedStreams.take(5).forEach { record ->
                        Text(
                            text = "• ${record.channelName} (${record.playlistName}) — ${record.reason}",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (report.ejectedStreams.size > 5) {
                        Text(
                            text = "+${report.ejectedStreams.size - 5} more stream(s) saved in Quarantine",
                            color = colors.textMuted,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            if (report.skippedCount > 0) {
                Text(
                    text = "Scanned batch limit reached; ${report.skippedCount} remaining channel(s) queued for next scan.",
                    color = colors.textMuted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

/**
 * Collapsible archive card for dead/unresponsive IPTV streams held in quarantine.
 * Provides one-tap Restore All, per-channel Restore, and Clear Permanently actions.
 */
@Composable
internal fun IptvQuarantineCard(
    quarantinedChannels: List<com.prismplay.iptv.QuarantinedIptvChannel>,
    isBusy: Boolean,
    onRestoreAll: () -> Unit,
    onRestoreOne: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val colors = PrismTheme.colors
    var expanded by remember { mutableStateOf(false) }

    PrismCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("iptv_quarantine_card"),
        shape = RoundedCornerShape(18.dp),
        borderColor = colors.warning.copy(alpha = 0.40f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .testTag("iptv_quarantine_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.warningSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_error_outline),
                        contentDescription = null,
                        tint = colors.warning,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quarantined Streams (${quarantinedChannels.size})",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Dead channels hidden from Live TV — restore anytime",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse quarantined list" else "Expand quarantined list",
                    tint = colors.textSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onRestoreAll,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    color = colors.accent,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("iptv_quarantine_restore_all_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = colors.onAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Restore All",
                            color = colors.onAccent,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Surface(
                    onClick = onClearAll,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    color = colors.dangerSoft,
                    border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("iptv_quarantine_clear_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = colors.danger,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Clear",
                            color = colors.danger,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (expanded) {
                HorizontalDivider(color = colors.borderSubtle)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    quarantinedChannels.take(15).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainer.copy(alpha = 0.6f))
                                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${entry.playlistName} • ${entry.reason}",
                                    color = colors.textMuted,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                onClick = { onRestoreOne(entry.quarantineKey) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(8.dp),
                                color = colors.accentSoft,
                                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("iptv_quarantine_restore_item_${entry.originalChannelId}")
                            ) {
                                Text(
                                    text = "Restore",
                                    color = colors.accent,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    if (quarantinedChannels.size > 15) {
                        Text(
                            text = "+${quarantinedChannels.size - 15} more quarantined stream(s) — tap Restore All to recover everything",
                            color = colors.textMuted,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}
