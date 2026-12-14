package com.example.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.preferences.PlayerSettings
import com.example.ui.components.LocalSheetWideLayout
import com.example.ui.components.PrismBottomSheet
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PlusJakartaFontFamily

private enum class GuideAvailabilityFilter(val label: String) {
    ALL("All Detected"),
    AVAILABLE("Available"),
    UNAVAILABLE("Unavailable")
}

@Composable
fun PlayerGuideSheet(
    playerState: PlayerUiState,
    settings: PlayerSettings,
    isInteractivePreviewFallback: Boolean = false,
    hasCompletedWalkthrough: Boolean = false,
    castState: com.example.cast.CastPlaybackUiState = com.example.cast.CastPlaybackUiState(),
    onPlayWalkthrough: (startFeatureId: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val auditContext = remember(context, playerState, settings, isInteractivePreviewFallback, castState) {
        FeatureAuditContext.from(
            context = context,
            playerState = playerState,
            settings = settings,
            isInteractivePreview = isInteractivePreviewFallback,
            castState = castState
        )
    }
    val allFeatures = remember(auditContext) {
        PlayerFeatureRegistry.auditFeatures(auditContext)
    }
    val walkthroughEligible = remember(allFeatures) {
        allFeatures.filter { it.isWalkthroughEligible }
    }
    val availableCount = remember(allFeatures) {
        allFeatures.count { it.availability == PlayerFeatureAvailability.AVAILABLE }
    }
    val partialCount = remember(allFeatures) {
        allFeatures.count { it.availability == PlayerFeatureAvailability.PARTIAL }
    }
    val unavailableCount = remember(allFeatures) {
        allFeatures.count { it.availability == PlayerFeatureAvailability.UNAVAILABLE }
    }

    var selectedCategory by remember { mutableStateOf<PlayerFeatureCategory?>(null) }
    var availabilityFilter by remember { mutableStateOf(GuideAvailabilityFilter.ALL) }

    val filteredFeatures = remember(allFeatures, selectedCategory, availabilityFilter) {
        allFeatures.filter { feature ->
            val categoryMatch = selectedCategory == null || feature.category == selectedCategory
            val availMatch = when (availabilityFilter) {
                GuideAvailabilityFilter.ALL -> true
                GuideAvailabilityFilter.AVAILABLE -> feature.isWalkthroughEligible
                GuideAvailabilityFilter.UNAVAILABLE -> !feature.isWalkthroughEligible
            }
            categoryMatch && availMatch
        }
    }

    PrismBottomSheet(
        title = "Interactive Player Guide",
        subtitle = "Verified features on your device • v${BuildConfig.VERSION_NAME}",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        val isWide = LocalSheetWideLayout.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("player_guide_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Hero Interactive Walkthrough Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = PlayerPalette.accentSoft,
                border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(PlayerPalette.accent.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = null,
                                tint = PlayerPalette.accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Live HUD Walkthrough",
                                color = PlayerPalette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily
                            )
                            Text(
                                text = "Step-by-step spotlight tour covering real controls, TV Casting (Chromecast & DLNA), IPTV Zapper & Live EPG, Up Next Queue, Video Enhancement, Playback Stats, Equalizer & Player Customization.",
                                color = PlayerPalette.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                    }

                    // Live Feature Audit Badges
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GuideStatPill(
                            label = "${walkthroughEligible.size} Walkthrough Steps",
                            color = PlayerPalette.accent,
                            tag = "guide_stat_steps"
                        )
                        GuideStatPill(
                            label = "$availableCount Available",
                            color = PlayerPalette.success,
                            tag = "guide_stat_available"
                        )
                        if (partialCount > 0) {
                            GuideStatPill(
                                label = "$partialCount Limited",
                                color = PlayerPalette.warning,
                                tag = "guide_stat_partial"
                            )
                        }
                        GuideStatPill(
                            label = "$unavailableCount Unavailable",
                            color = PlayerPalette.danger,
                            tag = "guide_stat_unavailable"
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrismButton(
                            text = if (hasCompletedWalkthrough) "Replay Walkthrough" else "Play Guide",
                            icon = if (hasCompletedWalkthrough) Icons.Default.Refresh else Icons.Default.PlayArrow,
                            style = PrismButtonStyle.PRIMARY,
                            onClick = {
                                onDismiss()
                                onPlayWalkthrough(null)
                            },
                            enabled = walkthroughEligible.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("guide_play_walkthrough_button")
                        )
                        if (hasCompletedWalkthrough) {
                            PrismButton(
                                text = "Play Guide",
                                icon = Icons.Default.PlayArrow,
                                style = PrismButtonStyle.TONAL,
                                onClick = {
                                    onDismiss()
                                    onPlayWalkthrough(null)
                                },
                                enabled = walkthroughEligible.isNotEmpty(),
                                modifier = Modifier.testTag("guide_replay_walkthrough_button")
                            )
                        }
                    }
                }
            }

            // 2. Category & Availability Filters
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("guide_category_filter_row"),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    GuideFilterChip(
                        label = "All (${allFeatures.size})",
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        modifier = Modifier.testTag("guide_chip_all")
                    )
                    PlayerFeatureCategory.entries.forEach { cat ->
                        val count = allFeatures.count { it.category == cat }
                        GuideFilterChip(
                            label = "${cat.label} ($count)",
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            modifier = Modifier.testTag("guide_chip_${cat.name.lowercase()}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    GuideAvailabilityFilter.entries.forEach { filter ->
                        val active = availabilityFilter == filter
                        GuideFilterChip(
                            label = filter.label,
                            selected = active,
                            accent = when (filter) {
                                GuideAvailabilityFilter.AVAILABLE -> PlayerPalette.success
                                GuideAvailabilityFilter.UNAVAILABLE -> PlayerPalette.danger
                                GuideAvailabilityFilter.ALL -> PlayerPalette.accent
                            },
                            onClick = { availabilityFilter = filter },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("guide_avail_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            // 3. Verified Feature Overview Cards
            Text(
                text = "DETECTED PLAYER FEATURES",
                color = PlayerPalette.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
                letterSpacing = 0.7.sp
            )

            if (filteredFeatures.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = PlayerPalette.surfaceSubtle,
                    border = BorderStroke(1.dp, PlayerPalette.border)
                ) {
                    Text(
                        text = "No features match the selected filter.",
                        color = PlayerPalette.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = PlusJakartaFontFamily,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else if (isWide) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    filteredFeatures.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            rowItems.forEach { feature ->
                                DetectedFeatureCard(
                                    feature = feature,
                                    onStartFromFeature = {
                                        onDismiss()
                                        onPlayWalkthrough(feature.id)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    filteredFeatures.forEach { feature ->
                        DetectedFeatureCard(
                            feature = feature,
                            onStartFromFeature = {
                                onDismiss()
                                onPlayWalkthrough(feature.id)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetectedFeatureCard(
    feature: RegisteredPlayerFeature,
    onStartFromFeature: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAvailable = feature.isWalkthroughEligible
    val statusColor = when (feature.availability) {
        PlayerFeatureAvailability.AVAILABLE -> PlayerPalette.success
        PlayerFeatureAvailability.PARTIAL -> PlayerPalette.warning
        PlayerFeatureAvailability.UNAVAILABLE -> PlayerPalette.danger
    }
    val statusIcon = when (feature.availability) {
        PlayerFeatureAvailability.AVAILABLE -> Icons.Default.CheckCircle
        PlayerFeatureAvailability.PARTIAL -> Icons.Default.Warning
        PlayerFeatureAvailability.UNAVAILABLE -> Icons.Default.Info
    }

    Surface(
        onClick = { if (isAvailable) onStartFromFeature() },
        enabled = isAvailable,
        modifier = modifier
            .alpha(if (isAvailable) 1f else 0.72f)
            .testTag("guide_feature_card_${feature.id}"),
        shape = RoundedCornerShape(15.dp),
        color = PlayerPalette.surfaceSubtle,
        border = BorderStroke(
            1.dp,
            if (isAvailable) PlayerPalette.border else PlayerPalette.danger.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isAvailable) PlayerPalette.accentSoft else PlayerPalette.surfaceElevated
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconForFeature(feature.id),
                        contentDescription = null,
                        tint = if (isAvailable) PlayerPalette.accent else PlayerPalette.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = feature.displayName,
                        color = PlayerPalette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OutfitFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = feature.associatedControlName,
                        color = PlayerPalette.textMuted,
                        fontSize = 11.sp,
                        fontFamily = PlusJakartaFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = statusColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = feature.availability.label,
                            color = statusColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1
                        )
                    }
                }
            }

            GuideDetailRow(badge = "WHAT", body = feature.whatItDoes)
            GuideDetailRow(badge = "WHERE", body = feature.whereToFind)
            GuideDetailRow(badge = "HOW", body = feature.howToUse)

            if (feature.interactiveActionLabel != null && isAvailable) {
                androidx.compose.material3.OutlinedButton(
                    onClick = onStartFromFeature,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.6f)),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                        containerColor = PlayerPalette.accentSoft.copy(alpha = 0.45f),
                        contentColor = PlayerPalette.accent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 36.dp)
                        .testTag("guide_card_action_${feature.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = feature.interactiveActionLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            }

            Text(
                text = feature.availabilityReason,
                color = if (isAvailable) PlayerPalette.textMuted else PlayerPalette.danger,
                fontSize = 11.sp,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GuideDetailRow(
    badge: String,
    body: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = PlayerPalette.surfaceSubtle
        ) {
            Text(
                text = badge,
                color = PlayerPalette.accent,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Text(
            text = body,
            color = PlayerPalette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = PlusJakartaFontFamily,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GuideStatPill(
    label: String,
    color: Color,
    tag: String
) {
    Surface(
        modifier = Modifier.testTag(tag),
        shape = CircleShape,
        color = PlayerPalette.overlayPill,
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun GuideFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = PlayerPalette.accent
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 38.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.18f) else PlayerPalette.surfaceElevated,
        border = BorderStroke(1.dp, if (selected) accent else PlayerPalette.border)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) accent else PlayerPalette.textPrimary,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun iconForFeature(featureId: String): ImageVector {
    return when (featureId) {
        "brightness_control" -> Icons.Default.BrightnessMedium
        "volume_control" -> Icons.AutoMirrored.Filled.VolumeUp
        "audio_equalizer" -> Icons.Default.Equalizer
        "bass_booster" -> Icons.Default.Speaker
        "subtitle_settings" -> Icons.Default.Subtitles
        "audio_track_selection" -> Icons.Default.Audiotrack
        "playback_speed" -> Icons.Default.Speed
        "screen_orientation" -> Icons.Default.ScreenRotation
        "aspect_ratio" -> Icons.Default.AspectRatio
        "gesture_controls" -> Icons.Default.TouchApp
        "zoom_control" -> Icons.Default.ZoomIn
        "fullscreen_pip_mode" -> Icons.Default.PictureInPictureAlt
        "timeline_transport" -> Icons.Default.PlayArrow
        "up_next_queue" -> Icons.AutoMirrored.Filled.QueueMusic
        "previous_next_transport" -> Icons.Default.SkipNext
        "quality_buffer" -> Icons.Default.HighQuality
        "playback_tools" -> Icons.Default.Tune
        "screen_lock" -> Icons.Default.Lock
        "more_options_tools" -> Icons.Default.MoreVert
        "live_edge_catchup" -> Icons.Default.LiveTv
        "video_enhancement" -> Icons.Default.AutoFixHigh
        "playback_stats" -> Icons.Default.QueryStats
        "tv_casting" -> Icons.Default.Cast
        "iptv_zapper_epg" -> Icons.Default.Schedule
        "player_customization" -> Icons.Default.DashboardCustomize
        else -> Icons.AutoMirrored.Filled.HelpOutline
    }
}
