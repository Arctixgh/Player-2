package com.prismplay.player

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.iptv.IptvPlayerSessionState
import com.prismplay.iptv.IptvZapperLogic
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily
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
    highlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val monogram = remember(name) { IptvZapperLogic.resolveChannelMonogram(name) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = if (highlighted) {
                        listOf(
                            PlayerPalette.accent.copy(alpha = 0.22f),
                            PlayerPalette.surfaceElevated
                        )
                    } else {
                        listOf(
                            PlayerPalette.surfaceElevated,
                            PlayerPalette.surfaceSubtle
                        )
                    }
                )
            )
            .border(
                width = 1.dp,
                color = if (highlighted) PlayerPalette.accent.copy(alpha = 0.55f) else PlayerPalette.borderStrong,
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!logoUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = logoUrl,
                contentDescription = "$name logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp),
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
        fontSize = when {
            size >= 52.dp -> 16.sp
            size >= 44.dp -> 14.sp
            else -> 11.sp
        },
        fontWeight = FontWeight.Bold,
        fontFamily = OutfitFontFamily,
        maxLines = 1
    )
}

/**
 * Redesigned Broadcast-Grade Channel Information OSD Banner.
 * Shown temporarily when tuning channels without blocking essential playback controls.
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
        enter = fadeIn(tween(170)) + slideInVertically(
            spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
        ) { -it / 3 },
        exit = fadeOut(tween(190)) + slideOutVertically(tween(180)) { -it / 4 },
        modifier = modifier
    ) {
        if (channel != null) {
            val channelNum = sessionState.currentChannelNumber
            val progressTarget = epgLookup.nowNext.progressFraction(nowMs)
            val animatedProgress by animateFloatAsState(
                targetValue = progressTarget,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                label = "iptvChannelInfoProgress"
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PlayerPalette.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, PlayerPalette.borderStrong),
                shadowElevation = 14.dp,
                modifier = Modifier
                    .widthIn(min = 256.dp, max = 390.dp)
                    .clickable(onClick = onOpenFullEpg)
                    .testTag("iptv_channel_info_overlay")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Top atmospheric accent hairline
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        PlayerPalette.accent,
                                        PlayerPalette.secondaryAccent.copy(alpha = 0.7f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        PlayerPalette.accent.copy(alpha = 0.08f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Channel Identity Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IptvChannelBadgeArtwork(
                                name = channel.name,
                                logoUrl = channel.logoUrl,
                                size = 42.dp,
                                highlighted = true
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = channelNum.toString().padStart(2, '0'),
                                        color = PlayerPalette.accent,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        maxLines = 1
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(1.5.dp)
                                            .height(14.dp)
                                            .background(PlayerPalette.borderStrong)
                                    )
                                    Text(
                                        text = channel.name,
                                        color = PlayerPalette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    LiveIndicatorBadge()
                                    if (channel.groupTitle.isNotBlank()) {
                                        Text(
                                            text = channel.groupTitle,
                                            color = PlayerPalette.textSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFamily = PlusJakartaFontFamily,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (sessionState.totalChannels > 1) {
                                        Text(
                                            text = "• ${sessionState.currentIndex + 1}/${sessionState.totalChannels}",
                                            color = PlayerPalette.textMuted,
                                            fontSize = 12.sp,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(PlayerPalette.surfaceSubtle.copy(alpha = 0.7f))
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

                        // Now Playing Section
                        if (nowProg != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(PlayerPalette.surfaceElevated.copy(alpha = 0.72f))
                                    .border(1.dp, PlayerPalette.border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = nowProg.title,
                                        color = PlayerPalette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = PlusJakartaFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("iptv_info_now_title")
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = PlayerPalette.accent.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = IptvZapperLogic.formatRemainingTime(nowProg.endTimeMs, nowMs),
                                            color = PlayerPalette.accent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                val timeRange = IptvZapperLogic.formatEpgTimeRange(
                                    startMs = nowProg.startTimeMs,
                                    endMs = nowProg.endTimeMs
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = timeRange,
                                        color = PlayerPalette.textSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        maxLines = 1
                                    )
                                    EpgLinearProgressBar(
                                        progress = animatedProgress,
                                        height = 4.dp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PlayerPalette.surfaceSubtle.copy(alpha = 0.72f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Live Broadcast • Tap for TV Guide",
                                    color = PlayerPalette.textSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = PlayerPalette.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Up Next Strip
                        if (nextProg != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PlayerPalette.surfaceSubtle.copy(alpha = 0.78f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "NEXT",
                                    color = PlayerPalette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = nextProg.title,
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = IptvZapperLogic.formatEpgTime(nextProg.startTimeMs),
                                    color = PlayerPalette.textSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = PlayerPalette.textMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Lightweight non-blocking broadcast tuning pill displayed while tuning into the next IPTV channel.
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
        enter = fadeIn(tween(110)) + scaleIn(
            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium),
            initialScale = 0.92f
        ),
        exit = fadeOut(tween(170)) + scaleOut(tween(160), targetScale = 0.94f),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = PlayerPalette.surface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.55f)),
            shadowElevation = 12.dp,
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
                if (channelNumber != null && channelNumber > 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = PlayerPalette.accent.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "CH $channelNumber",
                            color = PlayerPalette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = channelName.orEmpty(),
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
 * Redesigned Live EPG Overlay displaying a broadcast hero card for Now Playing,
 * a connected schedule timeline for Up Next & Later Today, and graceful empty states.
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
        enter = fadeIn(tween(180)) + scaleIn(
            spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow),
            initialScale = 0.95f
        ),
        exit = fadeOut(tween(160)) + scaleOut(tween(150), targetScale = 0.96f),
        modifier = modifier.fillMaxSize()
    ) {
        if (channel != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.60f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .safeDrawingPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = PlayerPalette.surface.copy(alpha = 0.98f),
                    border = BorderStroke(1.dp, PlayerPalette.borderStrong),
                    shadowElevation = 22.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 540.dp)
                        .heightIn(max = 580.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("iptv_live_epg_overlay")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Top atmospheric accent bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            PlayerPalette.accent,
                                            PlayerPalette.secondaryAccent,
                                            PlayerPalette.accent.copy(alpha = 0.2f)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Broadcast Channel Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                PlayerPalette.accent.copy(alpha = 0.14f),
                                                PlayerPalette.surfaceElevated.copy(alpha = 0.65f)
                                            )
                                        )
                                    )
                                    .border(1.dp, PlayerPalette.border, RoundedCornerShape(16.dp))
                                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IptvChannelBadgeArtwork(
                                    name = channel.name,
                                    logoUrl = channel.logoUrl,
                                    size = 48.dp,
                                    highlighted = true
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = PlayerPalette.accent.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = "#${sessionState.currentChannelNumber}",
                                                color = PlayerPalette.accent,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = channel.name,
                                            color = PlayerPalette.textPrimary,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = OutfitFontFamily,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        LiveIndicatorBadge()
                                        Text(
                                            text = listOfNotNull(
                                                channel.groupTitle.takeIf { it.isNotBlank() },
                                                sessionState.playlistName.takeIf { it.isNotBlank() }
                                            ).joinToString(" • "),
                                            color = PlayerPalette.textSecondary,
                                            fontSize = 12.sp,
                                            fontFamily = PlusJakartaFontFamily,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // Action buttons (48dp touch targets)
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { onToggleFavorite(channel) }
                                        .testTag("iptv_epg_favorite_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Filled.Star else ImageVector.vectorResource(R.drawable.ic_m_star_border_outlined),
                                        contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                                        tint = if (isFavorite) PlayerPalette.warning else PlayerPalette.textSecondary,
                                        modifier = Modifier.size(21.dp)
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

                            // Scrollable EPG Content
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (nowProg == null && nextProg == null) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = PlayerPalette.surfaceSubtle,
                                        border = BorderStroke(1.dp, PlayerPalette.border),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("iptv_epg_empty_state")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .background(PlayerPalette.accent.copy(alpha = 0.14f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_tv),
                                                    contentDescription = null,
                                                    tint = PlayerPalette.accent,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            Text(
                                                text = "No EPG Guide Available",
                                                color = PlayerPalette.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = OutfitFontFamily
                                            )
                                            Text(
                                                text = if (hasConfiguredEpgUrl) {
                                                    "No matching programme schedule was found for this channel right now."
                                                } else {
                                                    "Add an XMLTV EPG URL in this IPTV playlist's settings to view live programme schedules."
                                                },
                                                color = PlayerPalette.textSecondary,
                                                fontSize = 12.sp,
                                                lineHeight = 20.sp,
                                                fontFamily = PlusJakartaFontFamily
                                            )
                                        }
                                    }
                                } else {
                                    // Featured ON AIR NOW Card
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color.Transparent,
                                        border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.42f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("iptv_epg_now_playing_card")
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    Brush.verticalGradient(
                                                        colors = listOf(
                                                            PlayerPalette.accent.copy(alpha = 0.16f),
                                                            PlayerPalette.surfaceElevated
                                                        )
                                                    )
                                                )
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = "ON AIR NOW",
                                                        color = PlayerPalette.accent,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        letterSpacing = 0.8.sp
                                                    )
                                                    if (nowProg != null && !nowProg.category.isNullOrBlank()) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = PlayerPalette.surfaceSubtle
                                                        ) {
                                                            Text(
                                                                text = nowProg.category,
                                                                color = PlayerPalette.textSecondary,
                                                                fontSize = 12.sp,
                                                                fontFamily = PlusJakartaFontFamily,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                                if (nowProg != null) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = PlayerPalette.accent.copy(alpha = 0.18f),
                                                        border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.4f))
                                                    ) {
                                                        Text(
                                                            text = IptvZapperLogic.formatRemainingTime(nowProg.endTimeMs, nowMs),
                                                            color = PlayerPalette.accent,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            if (nowProg != null) {
                                                Text(
                                                    text = nowProg.title,
                                                    color = PlayerPalette.textPrimary,
                                                    fontSize = 18.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = OutfitFontFamily
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_schedule),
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
                                                        lineHeight = 20.sp,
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

                                    // UP NEXT Timeline Card
                                    if (nextProg != null) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = PlayerPalette.surfaceSubtle,
                                            border = BorderStroke(1.dp, PlayerPalette.border),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("iptv_epg_up_next_card")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(IntrinsicSize.Min)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(4.dp)
                                                        .fillMaxHeight()
                                                        .background(PlayerPalette.secondaryAccent)
                                                )
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(13.dp),
                                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = "UP NEXT",
                                                            color = PlayerPalette.secondaryAccent,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            letterSpacing = 0.7.sp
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
                                                    }
                                                    Text(
                                                        text = nextProg.title,
                                                        color = PlayerPalette.textPrimary,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontFamily = OutfitFontFamily,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (!nextProg.description.isNullOrBlank()) {
                                                        Text(
                                                            text = nextProg.description,
                                                            color = PlayerPalette.textSecondary,
                                                            fontSize = 12.sp,
                                                            lineHeight = 20.sp,
                                                            fontFamily = PlusJakartaFontFamily,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // LATER TODAY Schedule Timeline
                                    if (laterPrograms.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = "LATER TODAY",
                                                color = PlayerPalette.textMuted,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                letterSpacing = 0.8.sp,
                                                modifier = Modifier.padding(horizontal = 2.dp)
                                            )
                                            laterPrograms.forEach { prog ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(PlayerPalette.surfaceSubtle.copy(alpha = 0.7f))
                                                        .border(1.dp, PlayerPalette.border.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = PlayerPalette.accent.copy(alpha = 0.14f)
                                                    ) {
                                                        Text(
                                                            text = IptvZapperLogic.formatEpgTime(prog.startTimeMs),
                                                            color = PlayerPalette.accent,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                        )
                                                    }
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
                                                    Text(
                                                        text = IptvZapperLogic.formatEpgTime(prog.endTimeMs),
                                                        color = PlayerPalette.textMuted,
                                                        fontSize = 12.sp,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Primary Footer CTA: Browse Channels
                            Surface(
                                onClick = {
                                    onDismiss()
                                    onOpenChannelBrowser()
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = PlayerPalette.accent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("iptv_epg_open_browser_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                        contentDescription = null,
                                        tint = PlayerPalette.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Browse All Channels (${sessionState.totalChannels})",
                                        color = PlayerPalette.accent,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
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
}

@Composable
internal fun LiveIndicatorBadge(
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "iptvLiveBadgePulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "iptvLiveDotAlpha"
    )
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = PlayerPalette.danger.copy(alpha = 0.20f),
        border = BorderStroke(1.dp, PlayerPalette.danger.copy(alpha = 0.60f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(PlayerPalette.danger)
            )
            Text(
                text = "LIVE",
                color = PlayerPalette.danger,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = JetBrainsMonoFontFamily,
                letterSpacing = 0.5.sp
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
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                PlayerPalette.accent.copy(alpha = 0.78f),
                                PlayerPalette.accent
                            )
                        )
                    )
            )
        }
    }
}
