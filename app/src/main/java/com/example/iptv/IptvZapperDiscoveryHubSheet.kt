package com.example.iptv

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.R
import com.example.data.model.IptvChannelEntity
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismBottomSheet
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismTextField
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismTheme

@Composable
fun IptvZapperDiscoveryHubSheet(
    channels: List<IptvChannelEntity>,
    favorites: List<String>,
    recentChannels: List<IptvChannelEntity>,
    onSelectChannel: (IptvChannelEntity) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    val scrollState = rememberScrollState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val categories = remember(channels) {
        listOf("All", "Favorites", "Recent") + channels.map { it.groupTitle }.distinct().filter { it.isNotBlank() }
    }

    val filteredChannels = remember(channels, favorites, recentChannels, searchQuery, selectedCategory) {
        channels.filter { ch ->
            val matchQuery = searchQuery.isBlank() || ch.name.contains(searchQuery, ignoreCase = true) || ch.groupTitle.contains(searchQuery, ignoreCase = true)
            val matchCategory = when (selectedCategory) {
                "All" -> true
                "Favorites" -> favorites.contains(ch.channelKey)
                "Recent" -> recentChannels.any { it.channelKey == ch.channelKey }
                else -> ch.groupTitle.equals(selectedCategory, ignoreCase = true)
            }
            matchQuery && matchCategory
        }
    }

    PrismBottomSheet(
        title = "EPG & Zapper Hub",
        subtitle = "1-tap quick channel zapping, favorites & live EPG discovery",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true,
        scrollState = scrollState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("iptv_zapper_discovery_hub_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Search Bar
            PrismTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search live channels or groups...",
                darkSurface = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Category Chips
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
                            .heightIn(min = 40.dp)
                            .testTag("zapper_category_$cat"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.accentSoft else colors.surfaceSubtle,
                        border = BorderStroke(1.dp, if (selected) colors.accent else colors.borderSubtle)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = cat,
                                color = if (selected) colors.accent else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = OutfitFontFamily
                            )
                        }
                    }
                }
            }

            // Channel List
            com.example.player.PlayerSheetSectionLabel("Channels (${filteredChannels.size})")
            if (filteredChannels.isEmpty()) {
                PrismCard {
                    Text(
                        text = "No channels match your current filter.",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredChannels.take(30).forEach { channel ->
                        val isFav = favorites.contains(channel.channelKey)
                        Surface(
                            onClick = {
                                onSelectChannel(channel)
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("zapper_channel_${channel.id}"),
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceSubtle,
                            border = BorderStroke(1.dp, colors.borderSubtle)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.accentSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = channel.name,
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = channel.groupTitle.ifBlank { "Live TV" },
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = PlusJakartaFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    onClick = { onToggleFavorite(channel.channelKey) },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("zapper_fav_${channel.id}"),
                                    shape = CircleShape,
                                    color = if (isFav) colors.accentSoft else colors.surfaceElevated
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = "Favorite",
                                            tint = if (isFav) colors.accent else colors.textSecondary,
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
