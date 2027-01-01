package com.prismplay.player

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PrismTheme
import java.util.Locale

data class StatDisplayEntry(
    val field: StatsOverlayField,
    val label: String,
    val value: String
)

/**
 * Pure, deterministic stats resolver that strictly formats unavailable values as "N/A"
 * and never invents synthetic numbers.
 */
object PlaybackStatsFormatter {

    fun formatBitrateKbps(kbps: Int): String = when {
        kbps <= 0 -> "N/A"
        kbps >= 1000 -> String.format(Locale.US, "%.2f Mbps", kbps / 1000f)
        else -> "$kbps kbps"
    }

    fun formatDurationHms(ms: Long): String {
        if (ms < 0L) return "N/A"
        val totalSec = ms / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun resolveFieldValue(state: PlayerUiState, field: StatsOverlayField): String {
        val stats = state.stats
        return when (field) {
            StatsOverlayField.VIDEO_RESOLUTION -> {
                when {
                    state.videoWidthPx > 0 && state.videoHeightPx > 0 ->
                        "${state.videoWidthPx}×${state.videoHeightPx}"
                    stats.resolution.isNotBlank() && stats.resolution != "--" && stats.resolution != "N/A" ->
                        stats.resolution.replace("x", "×")
                    else -> "N/A"
                }
            }
            StatsOverlayField.VIDEO_CODEC -> {
                if (state.isAudioOnlyMode || !state.hasVideoTrack) "N/A"
                else stats.codec.takeIf { it.isNotBlank() && it != "--" } ?: "N/A"
            }
            StatsOverlayField.AUDIO_CODEC -> {
                stats.audioCodec.takeIf { it.isNotBlank() && it != "--" } ?: "N/A"
            }
            StatsOverlayField.CURRENT_FPS -> {
                if (state.isAudioOnlyMode || !state.hasVideoTrack) "N/A"
                else stats.fps.takeIf { it.isNotBlank() && it != "--" } ?: "N/A"
            }
            StatsOverlayField.VIDEO_BITRATE -> {
                if (state.isAudioOnlyMode || !state.hasVideoTrack) "N/A"
                else formatBitrateKbps(stats.videoBitrateKbps)
            }
            StatsOverlayField.AUDIO_BITRATE -> {
                formatBitrateKbps(stats.audioBitrateKbps)
            }
            StatsOverlayField.AUDIO_DETAILS -> {
                stats.formattedAudioSampleAndChannels()
            }
            StatsOverlayField.VIDEO_DECODER -> {
                if (state.isAudioOnlyMode || !state.hasVideoTrack) "N/A"
                else stats.formattedVideoDecoder()
            }
            StatsOverlayField.DROPPED_FRAMES -> {
                if (state.isAudioOnlyMode || !state.hasVideoTrack) "N/A"
                else stats.droppedFrames.coerceAtLeast(0).toString()
            }
            StatsOverlayField.PLAYBACK_POSITION -> {
                val pos = formatDurationHms(state.currentPositionMs.coerceAtLeast(0L))
                val dur = if (state.isLiveStream) {
                    "LIVE"
                } else if (state.durationMs > 0L) {
                    formatDurationHms(state.durationMs)
                } else {
                    "N/A"
                }
                "$pos / $dur"
            }
            StatsOverlayField.BUFFERING -> {
                val leadSec = stats.bufferedDurationMs.coerceAtLeast(0L) / 1000f
                val leadStr = String.format(Locale.US, "%.1fs", leadSec)
                val pctStr = if (stats.bufferedPercent in 0..100) "${stats.bufferedPercent}%" else "N/A"
                "$leadStr ($pctStr)"
            }
            StatsOverlayField.STREAMING_INFO -> {
                if (!state.isStream && stats.streamProtocol.isBlank() && stats.mediaSource.equals("Local File", ignoreCase = true)) {
                    "Local Media"
                } else {
                    val parts = buildList {
                        val proto = stats.streamProtocol.takeIf { it.isNotBlank() && it != "--" && it != "N/A" }
                        val fmt = stats.detectedFormat.takeIf { it.isNotBlank() && it != "--" && it != "N/A" }
                        if (proto != null) add(proto.uppercase(Locale.US))
                        if (fmt != null && !fmt.equals(proto, ignoreCase = true)) add(fmt)
                        if (state.isLiveStream) add("LIVE")
                        if (stats.drmStatus.isNotBlank() && !stats.drmStatus.equals("None", ignoreCase = true)) {
                            add("DRM:${stats.drmStatus}")
                        }
                        if (stats.redirectCount > 0) add("${stats.redirectCount} redir")
                    }
                    if (parts.isEmpty()) "N/A" else parts.joinToString(" · ")
                }
            }
        }
    }

    fun buildVisibleEntries(
        state: PlayerUiState,
        visibleFieldIds: Set<String>
    ): List<StatDisplayEntry> {
        return StatsOverlayField.entries
            .filter { it.id in visibleFieldIds }
            .map { field ->
                StatDisplayEntry(
                    field = field,
                    label = field.shortLabel,
                    value = resolveFieldValue(state, field)
                )
            }
    }

    fun formatTroubleshootingReport(
        state: PlayerUiState,
        visibleFieldIds: Set<String> = StatsOverlayField.ALL_IDS
    ): String {
        val sb = StringBuilder()
        sb.appendLine("PrismPlay Playback Statistics")
        sb.appendLine("Title: ${state.title.ifBlank { "N/A" }}")
        val fieldsToExport = if (visibleFieldIds.isEmpty()) StatsOverlayField.entries else {
            StatsOverlayField.entries.filter { it.id in visibleFieldIds }
        }
        fieldsToExport.forEach { field ->
            sb.appendLine("${field.label}: ${resolveFieldValue(state, field)}")
        }
        return sb.toString().trimEnd()
    }
}

/**
 * Ultra-compact, minimal floating Playback Statistics HUD overlay.
 * Shows essential live engine telemetry in a small translucent corner badge without obstructing
 * video playback, with 1-tap metric filtering, clipboard troubleshooting export, and quick dismiss.
 */
@Composable
fun PlaybackStatsOverlay(
    visible: Boolean,
    state: PlayerUiState,
    visibleFieldIds: Set<String>,
    onToggleField: (StatsOverlayField) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = PrismTheme.colors.accent
    var showCustomizeFields by remember { mutableStateOf(false) }
    val entries = remember(state, visibleFieldIds) {
        PlaybackStatsFormatter.buildVisibleEntries(state, visibleFieldIds)
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
            scaleIn(initialScale = 0.96f, animationSpec = tween(220, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(190, easing = FastOutSlowInEasing)) +
            scaleOut(targetScale = 0.96f, animationSpec = tween(190, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 176.dp, max = 224.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xB80A0D14))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("playback_stats_overlay")
        ) {
            // Minimal single-row header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (state.isPlaying) Color(0xFF4ADE80) else Color(0xFFFBBF24))
                    )
                    Text(
                        text = if (showCustomizeFields) "METRICS" else "STATS",
                        color = Color.White.copy(alpha = 0.92f),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 0.6.sp
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatsHeaderIconButton(
                        icon = ImageVector.vectorResource(R.drawable.ic_m_content_copy),
                        contentDescription = "Copy playback statistics",
                        tint = accent,
                        testTag = "stats_copy_button",
                        onClick = {
                            val report = PlaybackStatsFormatter.formatTroubleshootingReport(state, visibleFieldIds)
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("PrismPlay Playback Statistics", report))
                            Toast.makeText(context, "Playback stats copied", Toast.LENGTH_SHORT).show()
                        }
                    )
                    StatsHeaderIconButton(
                        icon = ImageVector.vectorResource(R.drawable.ic_m_tune),
                        contentDescription = "Toggle statistics metrics",
                        tint = if (showCustomizeFields) accent else Color.White.copy(alpha = 0.85f),
                        testTag = "stats_customize_button",
                        onClick = { showCustomizeFields = !showCustomizeFields }
                    )
                    StatsHeaderIconButton(
                        icon = Icons.Filled.Close,
                        contentDescription = "Close playback statistics",
                        tint = Color.White.copy(alpha = 0.85f),
                        testTag = "stats_close_button",
                        onClick = onClose
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = Color.White.copy(alpha = 0.10f)
            )

            Crossfade(
                targetState = showCustomizeFields,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "stats_content_crossfade"
            ) { customizing ->
            if (customizing) {
                // Compact 2-column chip grid for fast metric toggling without tall switches
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 152.dp)
                        .verticalScroll(rememberScrollState())
                        .testTag("stats_field_toggle_list"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatsOverlayField.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            pair.forEach { field ->
                                val enabled = field.id in visibleFieldIds
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(
                                            if (enabled) accent.copy(alpha = 0.22f)
                                            else Color.White.copy(alpha = 0.06f)
                                        )
                                        .border(
                                            1.dp,
                                            if (enabled) accent.copy(alpha = 0.65f)
                                            else Color.White.copy(alpha = 0.10f),
                                            RoundedCornerShape(7.dp)
                                        )
                                        .clickable { onToggleField(field) }
                                        .padding(horizontal = 6.dp, vertical = 5.dp)
                                        .testTag("stats_toggle_${field.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = field.shortLabel,
                                        color = if (enabled) Color.White else Color.White.copy(alpha = 0.5f),
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                if (entries.isEmpty()) {
                    Text(
                        text = "Tap tune icon to choose metrics",
                        color = Color.White.copy(alpha = 0.65f),
                        fontFamily = OutfitFontFamily,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 152.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        entries.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("stats_row_${entry.field.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = entry.label,
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontFamily = OutfitFontFamily,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                Text(
                                    text = entry.value,
                                    color = if (entry.value == "N/A") Color.White.copy(alpha = 0.45f) else Color.White,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
private fun StatsHeaderIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
    }
}
