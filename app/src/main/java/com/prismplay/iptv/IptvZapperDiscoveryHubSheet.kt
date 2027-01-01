package com.prismplay.iptv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismTextField
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismTheme

@Composable
fun IptvZapperDiscoveryHubSheet(
    channels: List<IptvChannelEntity>,
    favoriteStreamUrls: Set<String>,
    recentStreamUrls: Set<String>,
    epgByTvgId: Map<String, List<IptvEpgProgramEntity>> = emptyMap(),
    darkSurface: Boolean = false,
    onSelectChannel: (IptvChannelEntity) -> Unit,
    onToggleFavorite: (IptvChannelEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    val titleColor = if (darkSurface) com.prismplay.ui.theme.PlayerPalette.textPrimary else colors.textPrimary
    val secondaryColor = if (darkSurface) com.prismplay.ui.theme.PlayerPalette.textSecondary else colors.textSecondary
    val mutedColor = if (darkSurface) com.prismplay.ui.theme.PlayerPalette.textMuted else colors.textMuted
    val cardColor = if (darkSurface) com.prismplay.ui.theme.PlayerPalette.surfaceElevated else colors.surfaceSubtle
    val borderColor = if (darkSurface) com.prismplay.ui.theme.PlayerPalette.border else colors.borderSubtle
    val accentColor = if (darkSurface) com.prismplay.ui.theme.PlayerPalette.accent else colors.accent
    val accentSoftColor = if (darkSurface) com.prismplay.ui.theme.PlayerPalette.accentSoft else colors.accentSoft

    val scrollState = rememberScrollState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val nowMs = remember(channels.size) { System.currentTimeMillis() }

    val categories = remember(channels) {
        listOf("All", "Favorites", "Recent") + channels.map { it.groupTitle }.distinct().filter { it.isNotBlank() }.take(18)
    }

    val filteredChannels = remember(channels, favoriteStreamUrls, recentStreamUrls, searchQuery, selectedCategory) {
        channels.filter { ch ->
            val matchQuery = searchQuery.isBlank() ||
                ch.name.contains(searchQuery, ignoreCase = true) ||
                ch.groupTitle.contains(searchQuery, ignoreCase = true)
            val matchCategory = when (selectedCategory) {
                "All" -> true
                "Favorites" -> ch.streamUrl in favoriteStreamUrls
                "Recent" -> ch.streamUrl in recentStreamUrls
                else -> ch.groupTitle.equals(selectedCategory, ignoreCase = true)
            }
            matchQuery && matchCategory
        }
    }

    PrismBottomSheet(
        title = "EPG & Zapper Hub",
        subtitle = "1-tap quick channel zapping, favorites & live EPG discovery",
        onDismiss = onDismiss,
        darkSurface = darkSurface,
        scrollable = true,
        scrollState = scrollState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("iptv_zapper_discovery_hub_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PrismTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search live channels or groups...",
                darkSurface = darkSurface,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                categories.forEach { cat ->
                    val selected = selectedCategory == cat
                    Surface(
                        onClick = { selectedCategory = cat },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("zapper_category_$cat"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) accentSoftColor else cardColor,
                        border = BorderStroke(1.dp, if (selected) accentColor else borderColor)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = cat,
                                color = if (selected) accentColor else titleColor,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = OutfitFontFamily
                            )
                        }
                    }
                }
            }

            Text(
                text = "CHANNELS (${filteredChannels.size})",
                color = mutedColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily
            )

            if (filteredChannels.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cardColor,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No channels match your current filter.",
                        color = secondaryColor,
                        fontSize = 14.sp,
                        fontFamily = PlusJakartaFontFamily,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredChannels.take(40).forEach { channel ->
                        val isFav = channel.streamUrl in favoriteStreamUrls
                        val epgInfo = remember(channel.tvgId, epgByTvgId, nowMs) {
                            IptvZapperLogic.resolveEpgForChannel(channel, epgByTvgId, nowMs)
                        }
                        Surface(
                            onClick = {
                                onSelectChannel(channel)
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("zapper_channel_${channel.id}"),
                            shape = RoundedCornerShape(12.dp),
                            color = cardColor,
                            border = BorderStroke(1.dp, borderColor)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(accentSoftColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = channel.name,
                                        color = titleColor,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subText = epgInfo.nowNext.current?.title?.let { "Now: $it" }
                                        ?: channel.groupTitle.ifBlank { "Live TV" }
                                    Text(
                                        text = subText,
                                        color = secondaryColor,
                                        fontSize = 12.sp,
                                        fontFamily = PlusJakartaFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleFavorite(channel) },
                                    modifier = Modifier.testTag("zapper_fav_${channel.id}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(if (isFav) accentSoftColor else cardColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = if (isFav) "Remove favorite" else "Favorite channel",
                                            tint = if (isFav) accentColor else secondaryColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
