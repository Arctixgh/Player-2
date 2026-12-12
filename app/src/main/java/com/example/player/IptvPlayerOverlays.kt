package com.example.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.data.model.IptvChannelEntity
import com.example.data.model.IptvEpgProgramEntity
import com.example.iptv.IptvPlayerSessionState
import com.example.iptv.IptvZapperLogic
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PlusJakartaFontFamily
import kotlinx.coroutines.delay

/**
 * Shared channel logo artwork with an automatic broadcast-style monogram fallback
 * whenever a channel logo URL is blank or fails to load.
 */
@Composable
fun IptvChannelBadgeArtwork(
    name: String,
    logoUrl: String?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val monogram = remember(name) { IptvZapperLogic.resolveChannelMonogram(name) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        PlayerPalette.surfaceElevated,
                        PlayerPalette.surfaceSubtle
                    )
                )
            )
            .border(1.dp, PlayerPalette.borderStrong, shape),
        contentAlignment = Alignment.Center
    ) {
        if (!logoUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = logoUrl,
                contentDescription = "$name logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                loading = {
                    ChannelMonogramFallback(monogram = monogram, size = size)
                },
                error = {
                    ChannelMonogramFallback(monogram = monogram, size = size)
                }
            )
        } else {
            ChannelMonogramFallback(monogram = monogram, size = size)
        }
    }
}

@Composable
private fun ChannelMonogramFallback(
    monogram: String,
    size: Dp
) {
    Text(
        text = monogram,
        color = PlayerPalette.accent,
        fontSize = if (size >= 44.dp) 14.sp else 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = OutfitFontFamily,
        maxLines = 1
    )
}

/**
 * Temporary TV-style Channel Information Overlay shown automatically when switching channels.
 * Displays channel number, name, logo, current programme, schedule times, live progress,
 * and NEXT programme without covering essential playback controls.
 */
@Composable
fun IptvChannelInfoOverlay(
    visible: Boolean,
    sessionState: IptvPlayerSessionState,
    epgByTvgId: Map<String, List<IptvEpgProgramEntity>>,
    onOpenFullEpg: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(visible, sessionState.currentChannel?.streamUrl) {
        if (!visible) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val channel = sessionState.currentChannel
    val epgLookup = remember(channel, epgByTvgId, nowMs) {
        IptvZapperLogic.resolveEpgForChannel(channel, epgByTvgId, nowMs)
    }
    val nowProg = epgLookup.nowNext.current
    val nextProg = epgLookup.nowNext.next

    AnimatedVisibility(
        visible = visible && channel != null,
        enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it / 3 },
        exit = fadeOut(tween(220)) + slideOutVertically(tween(200)) { -it / 4 },
        modifier = modifier
    ) {
        if (channel != null) {
            val channelNum = sessionState.currentChannelNumber
            val progressTarget = epgLookup.nowNext.progressFraction(nowMs)
            val animatedProgress by animateFloatAsState(
                targetValue = progressTarget,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                label = "iptvChannelInfoProgress"
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PlayerPalette.overlayPill.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.35f)),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .widthIn(min = 260.dp, max = 420.dp)
                    .clickable { onOpenFullEpg() }
                    .testTag("iptv_channel_info_overlay")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IptvChannelBadgeArtwork(
                            name = channel.name,
                            logoUrl = channel.logoUrl,
                            size = 44.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = PlayerPalette.accent.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = "$channelNum",
                                        color = PlayerPalette.accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = "|",
                                    color = PlayerPalette.textMuted,
                                    fontSize = 13.sp,
                                    fontFamily = OutfitFontFamily
                                )
                                Text(
                                    text = channel.name,
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = OutfitFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                LiveIndicatorBadge()
                                if (channel.groupTitle.isNotBlank()) {
                                    Text(
                                        text = channel.groupTitle,
                                        color = PlayerPalette.textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = PlusJakartaFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDismiss)
                                .testTag("iptv_channel_info_dismiss"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss channel info",
                                tint = PlayerPalette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Current Programme Section
                    if (nowProg != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = nowProg.title,
                                color = PlayerPalette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("iptv_info_now_title")
                            )
                            val timeRange = IptvZapperLogic.formatEpgTimeRange(
                                startMs = nowProg.startTimeMs,
                                endMs = nowProg.endTimeMs
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = timeRange,
                                    color = PlayerPalette.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1
                                )
                                Text(
                                    text = IptvZapperLogic.formatRemainingTime(nowProg.endTimeMs, nowMs),
                                    color = PlayerPalette.accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1
                                )
                            }
                            EpgLinearProgressBar(progress = animatedProgress)
                        }
                    } else {
                        Text(
                            text = "Live Broadcast • No EPG schedule available",
                            color = PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // NEXT Programme Row
                    if (nextProg != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(PlayerPalette.surfaceSubtle.copy(alpha = 0.72f))
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "NEXT:",
                                color = PlayerPalette.accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                            Text(
                                text = nextProg.title,
                                color = PlayerPalette.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = IptvZapperLogic.formatEpgTime(nextProg.startTimeMs),
                                color = PlayerPalette.textSecondary,
                                fontSize = 10.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Lightweight non-blocking switching badge displayed while tuning into the next IPTV channel.
 */
@Composable
fun IptvChannelSwitchLoadingPill(
    visible: Boolean,
    channelNumber: Int?,
    channelName: String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && !channelName.isNullOrBlank(),
        enter = fadeIn(tween(120)) + scaleIn(tween(140), initialScale = 0.94f),
        exit = fadeOut(tween(180)) + scaleOut(tween(160), targetScale = 0.94f),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = PlayerPalette.overlayPill.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.45f)),
            shadowElevation = 8.dp,
            modifier = Modifier.testTag("iptv_channel_switching_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = PlayerPalette.accent,
                    strokeWidth = 2.dp
                )
                Text(
                    text = buildString {
                        append("Tuning ")
                        if (channelNumber != null && channelNumber > 0) {
                            append("#$channelNumber ")
                        }
                        append(channelName.orEmpty())
                    },
                    color = PlayerPalette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OutfitFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Live EPG Overlay displaying detailed Now Playing, Up Next, and upcoming schedule programmes
 * directly inside the player HUD without navigating away or re-parsing XMLTV data.
 */
@Composable
fun IptvLiveEpgOverlay(
    visible: Boolean,
    sessionState: IptvPlayerSessionState,
    epgByTvgId: Map<String, List<IptvEpgProgramEntity>>,
    isFavorite: Boolean,
    isRefreshingEpg: Boolean,
    hasConfiguredEpgUrl: Boolean,
    onToggleFavorite: (IptvChannelEntity) -> Unit,
    onRefreshEpg: () -> Unit,
    onOpenChannelBrowser: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(visible, sessionState.currentChannel?.streamUrl) {
        if (!visible) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val channel = sessionState.currentChannel
    val epgLookup = remember(channel, epgByTvgId, nowMs) {
        IptvZapperLogic.resolveEpgForChannel(channel, epgByTvgId, nowMs)
    }
    val schedule = remember(channel, epgByTvgId, nowMs) {
        IptvZapperLogic.resolveUpcomingSchedule(channel, epgByTvgId, nowMs, limit = 6)
    }
    val nowProg = epgLookup.nowNext.current
    val nextProg = epgLookup.nowNext.next
    val laterPrograms = remember(schedule, nowProg, nextProg) {
        schedule.filter { prog ->
            prog != nowProg && prog != nextProg
        }.take(4)
    }

    AnimatedVisibility(
        visible = visible && channel != null,
        enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.96f),
        exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.96f),
        modifier = modifier.fillMaxSize()
    ) {
        if (channel != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .safeDrawingPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = PlayerPalette.surface,
                    border = BorderStroke(1.dp, PlayerPalette.borderStrong),
                    shadowElevation = 18.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .heightIn(max = 540.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("iptv_live_epg_overlay")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Header Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IptvChannelBadgeArtwork(
                                name = channel.name,
                                logoUrl = channel.logoUrl,
                                size = 48.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "#${sessionState.currentChannelNumber}",
                                        color = PlayerPalette.accent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                    Text(
                                        text = channel.name,
                                        color = PlayerPalette.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    LiveIndicatorBadge()
                                    Text(
                                        text = listOfNotNull(
                                            channel.groupTitle.takeIf { it.isNotBlank() },
                                            sessionState.playlistName.takeIf { it.isNotBlank() }
                                        ).joinToString(" • "),
                                        color = PlayerPalette.textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = PlusJakartaFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Favorite toggle (48dp touch target)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { onToggleFavorite(channel) }
                                    .testTag("iptv_epg_favorite_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                                    tint = if (isFavorite) PlayerPalette.warning else PlayerPalette.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            if (hasConfiguredEpgUrl) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !isRefreshingEpg, onClick = onRefreshEpg)
                                        .testTag("iptv_epg_refresh_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isRefreshingEpg) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = PlayerPalette.accent,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Refresh TV Guide",
                                            tint = PlayerPalette.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onDismiss)
                                    .testTag("iptv_epg_close_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close TV Guide",
                                    tint = PlayerPalette.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Scrollable EPG Body
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (nowProg == null && nextProg == null) {
                                // Graceful empty state for unmapped/missing EPG
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = PlayerPalette.surfaceSubtle,
                                    border = BorderStroke(1.dp, PlayerPalette.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("iptv_epg_empty_state")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Tv,
                                            contentDescription = null,
                                            tint = PlayerPalette.textMuted,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = "No EPG Guide Available",
                                            color = PlayerPalette.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = OutfitFontFamily
                                        )
                                        Text(
                                            text = if (hasConfiguredEpgUrl) {
                                                "No matching programme schedule was found for this channel right now."
                                            } else {
                                                "Add an XMLTV EPG URL in this IPTV playlist's settings to see live schedules."
                                            },
                                            color = PlayerPalette.textSecondary,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp,
                                            fontFamily = PlusJakartaFontFamily
                                        )
                                    }
                                }
                            } else {
                                // NOW PLAYING CARD
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = PlayerPalette.surfaceElevated,
                                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("iptv_epg_now_playing_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "NOW PLAYING",
                                                color = PlayerPalette.accent,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = JetBrainsMonoFontFamily
                                            )
                                            if (nowProg != null) {
                                                Text(
                                                    text = IptvZapperLogic.formatRemainingTime(nowProg.endTimeMs, nowMs),
                                                    color = PlayerPalette.accent,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontFamily = JetBrainsMonoFontFamily
                                                )
                                            }
                                        }

                                        if (nowProg != null) {
                                            Text(
                                                text = nowProg.title,
                                                color = PlayerPalette.textPrimary,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = OutfitFontFamily
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Schedule,
                                                    contentDescription = null,
                                                    tint = PlayerPalette.textSecondary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = IptvZapperLogic.formatEpgTimeRange(
                                                        startMs = nowProg.startTimeMs,
                                                        endMs = nowProg.endTimeMs
                                                    ),
                                                    color = PlayerPalette.textSecondary,
                                                    fontSize = 12.sp,
                                                    fontFamily = JetBrainsMonoFontFamily
                                                )
                                                if (!nowProg.category.isNullOrBlank()) {
                                                    Text(
                                                        text = "• ${nowProg.category}",
                                                        color = PlayerPalette.textMuted,
                                                        fontSize = 11.sp,
                                                        fontFamily = PlusJakartaFontFamily,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            EpgLinearProgressBar(
                                                progress = IptvZapperLogic.computeProgramProgress(nowProg, nowMs),
                                                height = 5.dp
                                            )
                                            if (!nowProg.description.isNullOrBlank()) {
                                                Text(
                                                    text = nowProg.description,
                                                    color = PlayerPalette.textSecondary,
                                                    fontSize = 12.sp,
                                                    lineHeight = 18.sp,
                                                    fontFamily = PlusJakartaFontFamily,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = "No active programme information at this time",
                                                color = PlayerPalette.textSecondary,
                                                fontSize = 12.sp,
                                                fontFamily = PlusJakartaFontFamily
                                            )
                                        }
                                    }
                                }

                                // UP NEXT CARD
                                if (nextProg != null) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = PlayerPalette.surfaceSubtle,
                                        border = BorderStroke(1.dp, PlayerPalette.border),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("iptv_epg_up_next_card")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Text(
                                                text = "UP NEXT",
                                                color = PlayerPalette.textMuted,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = JetBrainsMonoFontFamily
                                            )
                                            Text(
                                                text = nextProg.title,
                                                color = PlayerPalette.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = OutfitFontFamily,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = IptvZapperLogic.formatEpgTimeRange(
                                                    startMs = nextProg.startTimeMs,
                                                    endMs = nextProg.endTimeMs
                                                ),
                                                color = PlayerPalette.textSecondary,
                                                fontSize = 12.sp,
                                                fontFamily = JetBrainsMonoFontFamily
                                            )
                                            if (!nextProg.description.isNullOrBlank()) {
                                                Text(
                                                    text = nextProg.description,
                                                    color = PlayerPalette.textSecondary,
                                                    fontSize = 12.sp,
                                                    lineHeight = 17.sp,
                                                    fontFamily = PlusJakartaFontFamily,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                // LATER SCHEDULE
                                if (laterPrograms.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "LATER TODAY",
                                            color = PlayerPalette.textMuted,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                        laterPrograms.forEach { prog ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(PlayerPalette.surfaceSubtle.copy(alpha = 0.65f))
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(
                                                    text = IptvZapperLogic.formatEpgTime(prog.startTimeMs),
                                                    color = PlayerPalette.accent,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontFamily = JetBrainsMonoFontFamily
                                                )
                                                Text(
                                                    text = prog.title,
                                                    color = PlayerPalette.textPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    fontFamily = PlusJakartaFontFamily,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Footer Action: Browse Channels
                        Surface(
                            onClick = {
                                onDismiss()
                                onOpenChannelBrowser()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = PlayerPalette.accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.48f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("iptv_epg_open_browser_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LiveTv,
                                    contentDescription = null,
                                    tint = PlayerPalette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Browse Channels (${sessionState.totalChannels})",
                                    color = PlayerPalette.accent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = OutfitFontFamily
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LiveIndicatorBadge(
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = PlayerPalette.danger.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, PlayerPalette.danger.copy(alpha = 0.65f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(PlayerPalette.danger)
            )
            Text(
                text = "LIVE",
                color = PlayerPalette.danger,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily
            )
        }
    }
}

@Composable
internal fun EpgLinearProgressBar(
    progress: Float,
    height: Dp = 4.dp,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(PlayerPalette.trackInactive)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(height)
                .clip(RoundedCornerShape(999.dp))
                .background(PlayerPalette.accent)
        )
    }
}
