package com.prismplay.player

import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.BuildConfig
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.ui.components.LocalSheetWideLayout
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismTheme

private enum class GuideAvailabilityFilter(val label: String) {
    ALL("All Detected"),
    AVAILABLE("Available"),
    UNAVAILABLE("Unavailable")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerGuideSheet(
    playerState: PlayerUiState,
    settings: PlayerSettings,
    isInteractivePreviewFallback: Boolean = false,
    hasCompletedWalkthrough: Boolean = false,
    castState: com.prismplay.cast.CastPlaybackUiState = com.prismplay.cast.CastPlaybackUiState(),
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

    val colors = PrismTheme.colors

    PrismBottomSheet(
        title = "Interactive Player Guide",
        subtitle = "Verified features on your device • v${BuildConfig.VERSION_NAME}",
        onDismiss = onDismiss,
        darkSurface = false,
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
                color = colors.accentSoft,
                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f))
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
                                .background(colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_help_outline),
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Live HUD Walkthrough",
                                color = colors.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily
                            )
                            Text(
                                text = "Step-by-step spotlight tour covering real controls, TV Casting (Chromecast & DLNA), IPTV Zapper & Live EPG, Up Next Queue, Video Enhancement, Playback Stats, Equalizer & Player Customization.",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 20.sp,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                    }

                    // Live Feature Audit Badges
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GuideStatPill(
                            label = "${walkthroughEligible.size} Walkthrough Steps",
                            color = colors.accent,
                            tag = "guide_stat_steps"
                        )
                        GuideStatPill(
                            label = "$availableCount Available",
                            color = colors.success,
                            tag = "guide_stat_available"
                        )
                        if (partialCount > 0) {
                            GuideStatPill(
                                label = "$partialCount Limited",
                                color = colors.warning,
                                tag = "guide_stat_partial"
                            )
                        }
                        GuideStatPill(
                            label = "$unavailableCount Unavailable",
                            color = colors.danger,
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
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guide_category_filter_row"),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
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

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    if (maxWidth >= 340.dp) {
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
                                        GuideAvailabilityFilter.AVAILABLE -> colors.success
                                        GuideAvailabilityFilter.UNAVAILABLE -> colors.danger
                                        GuideAvailabilityFilter.ALL -> colors.accent
                                    },
                                    onClick = { availabilityFilter = filter },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("guide_avail_${filter.name.lowercase()}")
                                )
                            }
                        }
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            GuideAvailabilityFilter.entries.forEach { filter ->
                                val active = availabilityFilter == filter
                                GuideFilterChip(
                                    label = filter.label,
                                    selected = active,
                                    accent = when (filter) {
                                        GuideAvailabilityFilter.AVAILABLE -> colors.success
                                        GuideAvailabilityFilter.UNAVAILABLE -> colors.danger
                                        GuideAvailabilityFilter.ALL -> colors.accent
                                    },
                                    onClick = { availabilityFilter = filter },
                                    modifier = Modifier.testTag("guide_avail_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // 3. Verified Feature Overview Cards
            Text(
                text = "DETECTED PLAYER FEATURES",
                color = colors.textMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
                letterSpacing = 0.7.sp
            )

            if (filteredFeatures.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceSubtle,
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Text(
                        text = "No features match the selected filter.",
                        color = colors.textSecondary,
                        fontSize = 14.sp,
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
    val colors = PrismTheme.colors
    val isAvailable = feature.isWalkthroughEligible
    val statusColor = when (feature.availability) {
        PlayerFeatureAvailability.AVAILABLE -> colors.success
        PlayerFeatureAvailability.PARTIAL -> colors.warning
        PlayerFeatureAvailability.UNAVAILABLE -> colors.danger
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
        color = colors.surfaceSubtle,
        border = BorderStroke(
            1.dp,
            if (isAvailable) colors.borderSubtle else colors.danger.copy(alpha = 0.35f)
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
                            if (isAvailable) colors.accentSoft else colors.surface
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconForFeature(feature.id),
                        contentDescription = null,
                        tint = if (isAvailable) colors.accent else colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = feature.displayName,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OutfitFontFamily,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = feature.associatedControlName,
                        color = colors.textMuted,
                        fontSize = 12.sp,
                        fontFamily = PlusJakartaFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = statusColor.copy(alpha = if (colors.isDark) 0.16f else 0.12f),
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
                            fontSize = 12.sp,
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
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.55f)),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.accentSoft.copy(alpha = if (colors.isDark) 0.45f else 0.65f),
                        contentColor = colors.accent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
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
                color = if (isAvailable) colors.textMuted else colors.danger,
                fontSize = 12.sp,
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
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = colors.accentSoft
        ) {
            Text(
                text = badge,
                color = colors.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Text(
            text = body,
            color = colors.textSecondary,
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
    val colors = PrismTheme.colors
    Surface(
        modifier = Modifier.testTag(tag),
        shape = CircleShape,
        color = colors.surface,
        border = BorderStroke(1.dp, color.copy(alpha = if (colors.isDark) 0.55f else 0.45f))
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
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
    accent: Color = PrismTheme.colors.accent
) {
    val colors = PrismTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 38.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = if (colors.isDark) 0.18f else 0.12f) else colors.surfaceSubtle,
        border = BorderStroke(1.dp, if (selected) accent else colors.borderSubtle)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) accent else colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontFamily = PlusJakartaFontFamily,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun iconForFeature(featureId: String): ImageVector {
    return when (featureId) {
        "brightness_control" -> ImageVector.vectorResource(R.drawable.ic_m_brightness_medium)
        "volume_control" -> ImageVector.vectorResource(R.drawable.ic_m_volume_up)
        "audio_equalizer" -> ImageVector.vectorResource(R.drawable.ic_m_equalizer)
        "bass_booster" -> ImageVector.vectorResource(R.drawable.ic_m_speaker)
        "subtitle_settings" -> ImageVector.vectorResource(R.drawable.ic_m_subtitles)
        "audio_track_selection" -> ImageVector.vectorResource(R.drawable.ic_m_audiotrack)
        "playback_speed" -> ImageVector.vectorResource(R.drawable.ic_m_speed)
        "screen_orientation" -> ImageVector.vectorResource(R.drawable.ic_m_screen_rotation)
        "aspect_ratio" -> ImageVector.vectorResource(R.drawable.ic_m_aspect_ratio)
        "gesture_controls" -> ImageVector.vectorResource(R.drawable.ic_m_touch_app)
        "zoom_control" -> ImageVector.vectorResource(R.drawable.ic_m_zoom_in)
        "fullscreen_pip_mode" -> ImageVector.vectorResource(R.drawable.ic_m_picture_in_picture_alt)
        "timeline_transport" -> Icons.Default.PlayArrow
        "up_next_queue" -> ImageVector.vectorResource(R.drawable.ic_m_queue_music)
        "previous_next_transport" -> ImageVector.vectorResource(R.drawable.ic_m_skip_next)
        "quality_buffer" -> ImageVector.vectorResource(R.drawable.ic_m_high_quality)
        "playback_tools" -> ImageVector.vectorResource(R.drawable.ic_m_tune)
        "screen_lock" -> Icons.Default.Lock
        "more_options_tools" -> Icons.Default.MoreVert
        "live_edge_catchup" -> ImageVector.vectorResource(R.drawable.ic_m_live_tv)
        "video_enhancement" -> ImageVector.vectorResource(R.drawable.ic_m_auto_fix_high)
        "playback_stats" -> ImageVector.vectorResource(R.drawable.ic_m_query_stats)
        "tv_casting" -> ImageVector.vectorResource(R.drawable.ic_m_cast)
        "iptv_zapper_epg" -> ImageVector.vectorResource(R.drawable.ic_m_schedule)
        "player_customization" -> ImageVector.vectorResource(R.drawable.ic_m_dashboard_customize)
        else -> ImageVector.vectorResource(R.drawable.ic_m_help_outline)
    }
}
