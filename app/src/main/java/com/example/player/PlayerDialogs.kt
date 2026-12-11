package com.example.player

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOutMap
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.preferences.StreamBufferMode
import com.example.ui.components.LocalSheetWideLayout
import com.example.ui.components.PrismBottomSheet
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismSlider
import com.example.ui.components.PrismTextField
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SubtitleFontOption
import kotlin.math.roundToInt

// ==========================================
// 1. Audio Tracks, Sync & 200% Booster Sheet
// ==========================================

@Composable
fun AudioTrackSheet(
    tracks: List<AudioTrackItem>,
    isMuted: Boolean,
    audioDelayMs: Long,
    audioBoostPercent: Int,
    onSelectTrack: (AudioTrackItem) -> Unit,
    onToggleMute: () -> Unit,
    onAdjustAudioDelay: (Long) -> Unit,
    onChangeAudioBoost: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    PrismBottomSheet(
        title = "Audio & Booster",
        subtitle = "Switch tracks, adjust sync offset, or boost up to 200%",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        val isWide = LocalSheetWideLayout.current
        val boostActive = audioBoostPercent > 100

        PlayerAdaptiveTwoPane(
            isWide = isWide,
            primaryWeight = 1.12f,
            secondaryWeight = 0.88f,
            primary = {
                // Mute & Sync Offset Card
                PlayerSheetCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = onToggleMute,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = if (isMuted) PlayerPalette.danger.copy(alpha = 0.2f) else PlayerPalette.surfaceElevated,
                            border = BorderStroke(1.dp, if (isMuted) PlayerPalette.danger else PlayerPalette.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Toggle mute",
                                    tint = if (isMuted) PlayerPalette.danger else PlayerPalette.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isMuted) "Muted" else "Audio On",
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Sync ${audioDelayMs}ms",
                                color = PlayerPalette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1
                            )
                            PlayerStepButton("-50") { onAdjustAudioDelay(-50L) }
                            PlayerStepButton("+50") { onAdjustAudioDelay(50L) }
                        }
                    }
                }

                // 100% - 200% Audio Booster Card
                PlayerSheetCard(accentBorder = boostActive) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = if (boostActive) PlayerPalette.warning else PlayerPalette.accent,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "Audio Booster",
                                color = PlayerPalette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (boostActive) "$audioBoostPercent% Boost" else "100% Std",
                            color = if (boostActive) PlayerPalette.warning else PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1,
                            modifier = Modifier.testTag("audio_booster_value")
                        )
                    }

                    val sliderRatio = ((audioBoostPercent - 100).coerceIn(0, 100) / 100f)
                    PrismSlider(
                        value = sliderRatio,
                        onValueChange = { ratio ->
                            val nextPct = (100 + (ratio.coerceIn(0f, 1f) * 100f).roundToInt()).coerceIn(100, 200)
                            onChangeAudioBoost(nextPct)
                        },
                        accentColor = if (boostActive) PlayerPalette.warning else PlayerPalette.accent,
                        trackColor = PlayerPalette.trackInactive,
                        modifier = Modifier.testTag("audio_booster_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(100, 125, 150, 175, 200).forEach { preset ->
                            PlayerOptionChip(
                                label = "$preset%",
                                selected = audioBoostPercent == preset,
                                selectedColor = if (preset > 100) PlayerPalette.warning else PlayerPalette.accent,
                                onClick = { onChangeAudioBoost(preset) },
                                useMonospace = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("audio_boost_$preset")
                            )
                        }
                    }
                }
            },
            secondary = {
                PlayerSheetSectionLabel("Audio Tracks")
                if (tracks.isEmpty()) {
                    PlayerSheetCard {
                        Text(
                            text = "Single default audio track detected.",
                            color = PlayerPalette.textSecondary,
                            fontSize = 13.sp,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tracks.forEach { item ->
                            PlayerTrackRow(
                                title = item.name,
                                subtitle = "${item.language ?: "Auto"} • ${formatAudioCodecLabel(item.format.sampleMimeType)} • ${formatChannelLayout(item.format.channelCount)}",
                                selected = item.isSelected,
                                onClick = {
                                    onSelectTrack(item)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        )
    }
}

// ==========================================
// 2. Subtitle Tracks & Appearance Sheet
// ==========================================

@Composable
fun SubtitleSheet(
    tracks: List<SubtitleTrackItem>,
    subtitleDelayMs: Long,
    fontSize: Int,
    textColor: String,
    backgroundColor: String,
    subtitlePosition: String,
    subtitleEdgeType: String,
    subtitleFont: String,
    onSelectTrack: (SubtitleTrackItem?) -> Unit,
    onLoadExternalSubtitle: (Uri) -> Unit,
    onLoadUrlSubtitle: (String) -> Unit,
    onAdjustSubtitleDelay: (Long) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onChangeTextColor: (String) -> Unit,
    onChangeBackgroundColor: (String) -> Unit,
    onChangePosition: (String) -> Unit,
    onChangeEdgeType: (String) -> Unit,
    onChangeSubtitleFont: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showUrlInput by remember { mutableStateOf(false) }
    var subtitleUrl by remember { mutableStateOf("") }

    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onLoadExternalSubtitle(uri)
            onDismiss()
        }
    }

    PrismBottomSheet(
        title = "Subtitles",
        subtitle = "Tracks, sync delay, external captions & styling",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        val isWide = LocalSheetWideLayout.current

        PlayerAdaptiveTwoPane(
            isWide = isWide,
            primaryWeight = 0.95f,
            secondaryWeight = 1.05f,
            primary = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrismButton(
                        text = "Load File",
                        icon = Icons.Default.FolderOpen,
                        style = PrismButtonStyle.TONAL,
                        onClick = { subtitlePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f)
                    )
                    PrismButton(
                        text = "Load URL",
                        icon = Icons.Default.Link,
                        style = PrismButtonStyle.TONAL,
                        onClick = { showUrlInput = !showUrlInput },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (showUrlInput) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrismTextField(
                            value = subtitleUrl,
                            onValueChange = { subtitleUrl = it },
                            placeholder = "https://example.com/subs.vtt",
                            useMonospace = true,
                            darkSurface = true,
                            modifier = Modifier.weight(1f)
                        )
                        PrismButton(
                            text = "Load",
                            onClick = {
                                if (subtitleUrl.isNotBlank()) {
                                    onLoadUrlSubtitle(subtitleUrl.trim())
                                    onDismiss()
                                }
                            }
                        )
                    }
                }

                PlayerSheetSectionLabel("Caption Tracks")
                val noneSelected = tracks.none { it.isSelected }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerTrackRow(
                        title = "Subtitles Off",
                        subtitle = "Disable on-screen captions",
                        selected = noneSelected,
                        onClick = {
                            onSelectTrack(null)
                            onDismiss()
                        }
                    )
                    tracks.forEach { item ->
                        PlayerTrackRow(
                            title = item.name,
                            subtitle = "Language: ${item.language ?: "Auto"}",
                            selected = item.isSelected,
                            onClick = {
                                onSelectTrack(item)
                                onDismiss()
                            }
                        )
                    }
                }
            },
            secondary = {
                PlayerSheetSectionLabel("Sync & Appearance")
                PlayerSheetCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Sync Delay",
                            color = PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${subtitleDelayMs}ms",
                                color = PlayerPalette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1
                            )
                            PlayerStepButton("-50") { onAdjustSubtitleDelay(-50L) }
                            PlayerStepButton("+50") { onAdjustSubtitleDelay(50L) }
                        }
                    }

                    PlayerLabeledChipRow(
                        label = "Size",
                        options = listOf(14 to "14sp", 18 to "18sp", 24 to "24sp", 30 to "30sp"),
                        isSelected = { fontSize == it.first },
                        onSelect = { onChangeFontSize(it.first) },
                        useMonospace = true
                    )

                    PlayerLabeledChipRow(
                        label = "Color",
                        options = listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green"),
                        isSelected = { textColor.equals(it.first, ignoreCase = true) },
                        onSelect = { onChangeTextColor(it.first) }
                    )

                    PlayerLabeledChipRow(
                        label = "Position",
                        options = listOf("TOP" to "Top", "CENTER" to "Center", "BOTTOM" to "Bottom"),
                        isSelected = { subtitlePosition.equals(it.first, ignoreCase = true) },
                        onSelect = { onChangePosition(it.first) }
                    )

                    PlayerLabeledChipRow(
                        label = "Backdrop",
                        options = listOf("#80000000" to "Soft", "#CC040A12" to "Dark", "#00000000" to "Clear"),
                        isSelected = { backgroundColor.equals(it.first, ignoreCase = true) },
                        onSelect = { onChangeBackgroundColor(it.first) }
                    )

                    PlayerLabeledChipRow(
                        label = "Edge",
                        options = listOf("OUTLINE" to "Outline", "DROP_SHADOW" to "Shadow", "NONE" to "None"),
                        isSelected = { subtitleEdgeType.equals(it.first, ignoreCase = true) },
                        onSelect = { onChangeEdgeType(it.first) }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Typeface", color = PlayerPalette.textSecondary, fontSize = 12.sp)
                        PlayerWeightedGrid(
                            items = SubtitleFontOption.entries,
                            columns = if (isWide) 3 else 2,
                            horizontalSpacing = 6.dp,
                            verticalSpacing = 6.dp
                        ) { fontOpt, cellModifier ->
                            val active = subtitleFont.equals(fontOpt.id, ignoreCase = true)
                            Surface(
                                onClick = { onChangeSubtitleFont(fontOpt.id) },
                                modifier = cellModifier
                                    .heightIn(min = 38.dp)
                                    .testTag("sheet_subtitle_font_${fontOpt.id.lowercase()}"),
                                shape = RoundedCornerShape(9.dp),
                                color = if (active) PlayerPalette.accentSoft else PlayerPalette.surfaceElevated,
                                border = BorderStroke(1.dp, if (active) PlayerPalette.accent else PlayerPalette.border)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = fontOpt.label,
                                        color = if (active) PlayerPalette.accent else PlayerPalette.textPrimary,
                                        fontSize = 11.sp,
                                        fontFamily = fontOpt.fontFamily,
                                        fontWeight = fontOpt.fontWeight,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        // Live Subtitle Preview
                        val previewOpt = SubtitleFontOption.fromId(subtitleFont)
                        val previewFg = try { Color(android.graphics.Color.parseColor(textColor)) } catch (_: Exception) { Color.White }
                        val previewBg = try { Color(android.graphics.Color.parseColor(backgroundColor)) } catch (_: Exception) { Color(0x80000000) }
                        val previewShadow = when (subtitleEdgeType) {
                            "DROP_SHADOW" -> Shadow(Color.Black.copy(alpha = 0.9f), Offset(3f, 3f), 4f)
                            "NONE" -> null
                            else -> Shadow(Color.Black.copy(alpha = 0.95f), Offset(0f, 0f), 6f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(PlayerPalette.background)
                                .padding(vertical = 10.dp, horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(previewBg)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Bold Subtitle Sample",
                                    color = previewFg,
                                    fontSize = fontSize.coerceIn(14, 20).sp,
                                    fontFamily = previewOpt.fontFamily,
                                    fontWeight = previewOpt.fontWeight,
                                    textAlign = TextAlign.Center,
                                    style = previewShadow?.let { TextStyle(shadow = it) } ?: TextStyle.Default
                                )
                            }
                        }
                    }
                }
            }
        )
    }
}

// ==========================================
// 3. Quality & Buffer Profile Sheet
// ==========================================

@Composable
fun QualitySheet(
    tracks: List<VideoTrackItem>,
    isAutoQuality: Boolean,
    streamBufferMode: StreamBufferMode = StreamBufferMode.BALANCED,
    onSelectBufferMode: (StreamBufferMode) -> Unit = {},
    onSelectQuality: (VideoTrackItem?) -> Unit,
    onDismiss: () -> Unit
) {
    PrismBottomSheet(
        title = "Quality & Buffer",
        subtitle = "Adaptive resolution and network anti-buffer profile",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        val isWide = LocalSheetWideLayout.current

        PlayerAdaptiveTwoPane(
            isWide = isWide,
            primaryWeight = 0.92f,
            secondaryWeight = 1.08f,
            primary = {
                PlayerSheetSectionLabel("Anti-Buffer Mode")
                PlayerSheetCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StreamBufferMode.entries.forEach { mode ->
                            PlayerOptionChip(
                                label = mode.shortLabel,
                                selected = streamBufferMode == mode,
                                onClick = { onSelectBufferMode(mode) },
                                useMonospace = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sheet_buffer_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = streamBufferMode.description,
                        color = PlayerPalette.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            },
            secondary = {
                PlayerSheetSectionLabel("Video Resolution")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerTrackRow(
                        title = "Auto (Adaptive Bitrate)",
                        subtitle = "Matches available bandwidth automatically",
                        selected = isAutoQuality,
                        onClick = {
                            onSelectQuality(null)
                            onDismiss()
                        }
                    )
                    if (isWide && tracks.size > 2) {
                        PlayerWeightedGrid(
                            items = tracks,
                            columns = 2,
                            horizontalSpacing = 8.dp,
                            verticalSpacing = 8.dp
                        ) { item, cellModifier ->
                            val selected = !isAutoQuality && item.isSelected
                            PlayerTrackRow(
                                title = "${item.height}p (${item.width}x${item.height})",
                                subtitle = if (item.bitrate > 0) "${item.bitrate / 1000} kbps" else "Adaptive video track",
                                selected = selected,
                                onClick = {
                                    onSelectQuality(item)
                                    onDismiss()
                                },
                                modifier = cellModifier
                            )
                        }
                    } else {
                        tracks.forEach { item ->
                            val selected = !isAutoQuality && item.isSelected
                            PlayerTrackRow(
                                title = "${item.height}p (${item.width}x${item.height})",
                                subtitle = if (item.bitrate > 0) "${item.bitrate / 1000} kbps" else "Adaptive video track",
                                selected = selected,
                                onClick = {
                                    onSelectQuality(item)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        )
    }
}

// ==========================================
// 4. Playback Speed Sheet
// ==========================================

@Composable
fun SpeedSheet(
    currentSpeed: Float,
    tempSpeedSetting: Float,
    onSelectSpeed: (Float) -> Unit,
    onSelectTempSpeedSetting: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)

    PrismBottomSheet(
        title = "Playback Speed",
        subtitle = "Adjust playback rate and long-press hold speed",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        val isWide = LocalSheetWideLayout.current

        PlayerAdaptiveTwoPane(
            isWide = isWide,
            primaryWeight = 0.85f,
            secondaryWeight = 1.15f,
            primary = {
                PlayerSheetSectionLabel("Hold-to-Speed Gesture")
                PlayerSheetCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1.5f, 2.0f, 3.0f).forEach { speed ->
                            PlayerOptionChip(
                                label = "${speed}x Hold",
                                selected = tempSpeedSetting == speed,
                                onClick = { onSelectTempSpeedSetting(speed) },
                                useMonospace = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        text = "Press & hold anywhere on screen for instant fast playback (works in Lock mode too).",
                        color = PlayerPalette.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            },
            secondary = {
                PlayerSheetSectionLabel("Playback Rate")
                PlayerWeightedGrid(
                    items = speeds,
                    columns = 5,
                    horizontalSpacing = 8.dp,
                    verticalSpacing = 8.dp
                ) { speed, cellModifier ->
                    PlayerOptionChip(
                        label = "${speed}x",
                        selected = currentSpeed == speed,
                        onClick = {
                            onSelectSpeed(speed)
                            onDismiss()
                        },
                        useMonospace = true,
                        modifier = cellModifier
                    )
                }
            }
        )
    }
}

// ==========================================
// 5. Display, Notch & Aspect Ratio Sheet
// ==========================================

@Composable
fun DisplayAspectSheet(
    currentAspectRatio: AspectRatioMode,
    videoUnderNotch: Boolean,
    isRotationLocked: Boolean,
    currentZoomScale: Float = VideoZoomState.MIN_ZOOM_SCALE,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    onToggleVideoUnderNotch: (Boolean) -> Unit,
    onRotateScreen: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onResetZoom: () -> Unit = {},
    onDismiss: () -> Unit
) {
    PrismBottomSheet(
        title = "Display & Aspect Ratio",
        subtitle = "Video framing, zoom, display cutout, and orientation",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        val isWide = LocalSheetWideLayout.current
        val isZoomed = currentZoomScale > VideoZoomState.ZOOM_ACTIVE_THRESHOLD

        PlayerAdaptiveTwoPane(
            isWide = isWide,
            primaryWeight = 1f,
            secondaryWeight = 1f,
            primary = {
                if (isZoomed) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlayerSheetSectionLabel("Video Zoom (${VideoZoomMath.formatZoomLabel(currentZoomScale)})")
                        PrismButton(
                            text = "Reset Zoom to Fit (${VideoZoomMath.formatZoomLabel(currentZoomScale)} -> 1.0x)",
                            icon = Icons.Default.ZoomOutMap,
                            style = PrismButtonStyle.PRIMARY,
                            onClick = {
                                onResetZoom()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("display_sheet_reset_zoom_button")
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerSheetSectionLabel("Display Cutout")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PlayerToolTile(
                            label = "Under Notch",
                            icon = Icons.Default.Smartphone,
                            active = videoUnderNotch,
                            onClick = { onToggleVideoUnderNotch(true) },
                            modifier = Modifier.weight(1f)
                        )
                        PlayerToolTile(
                            label = "Safe Area",
                            icon = Icons.Default.AspectRatio,
                            active = !videoUnderNotch,
                            onClick = { onToggleVideoUnderNotch(false) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerSheetSectionLabel("Orientation")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrismButton(
                            text = "Rotate",
                            icon = Icons.Default.ScreenRotation,
                            style = PrismButtonStyle.TONAL,
                            onClick = onRotateScreen,
                            modifier = Modifier.weight(1f)
                        )
                        PrismButton(
                            text = if (isRotationLocked) "Locked" else "Lock",
                            icon = Icons.Default.ScreenLockRotation,
                            style = if (isRotationLocked) PrismButtonStyle.PRIMARY else PrismButtonStyle.TONAL,
                            onClick = onToggleRotationLock,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            secondary = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerSheetSectionLabel("Aspect Ratio")
                    PlayerWeightedGrid(
                        items = AspectRatioMode.entries,
                        columns = 3,
                        horizontalSpacing = 8.dp,
                        verticalSpacing = 8.dp
                    ) { mode, cellModifier ->
                        PlayerOptionChip(
                            label = mode.label,
                            selected = currentAspectRatio == mode,
                            onClick = {
                                onSelectAspectRatio(mode)
                                onDismiss()
                            },
                            modifier = cellModifier
                        )
                    }
                }
            }
        )
    }
}

// ==========================================
// 6. Playback Tools & Stream Telemetry Sheet
// ==========================================

private data class SheetToolAction(
    val label: String,
    val icon: ImageVector,
    val active: Boolean,
    val activeTint: Color? = null,
    val testTag: String? = null,
    val onClick: () -> Unit
)

@Composable
fun PlaybackToolsSheet(
    state: PlayerUiState,
    videoUnderNotch: Boolean,
    onRotateScreen: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onToggleVideoUnderNotch: (Boolean) -> Unit,
    onOpenAudioSheet: () -> Unit,
    onOpenDisplaySheet: () -> Unit,
    onSetPointA: () -> Unit,
    onSetPointB: () -> Unit,
    onClearABRepeat: () -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onStartCustomSleepTimer: (Int, Int) -> Unit = { h, m -> onSetSleepTimer(h * 60 + m) },
    onTogglePauseSleepTimer: () -> Unit = {},
    onResetSleepTimer: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = { onSetSleepTimer(0) },
    onJumpToTimestamp: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var jumpInput by remember { mutableStateOf("") }
    val initialHours = remember(state.sleepTimerTotalSec) {
        if (state.sleepTimerTotalSec > 0L) ((state.sleepTimerTotalSec / 3600L).toInt()).toString() else "0"
    }
    val initialMinutes = remember(state.sleepTimerTotalSec) {
        if (state.sleepTimerTotalSec > 0L) (((state.sleepTimerTotalSec % 3600L) / 60L).toInt()).toString() else "25"
    }
    var customHoursInput by remember { mutableStateOf(initialHours) }
    var customMinutesInput by remember { mutableStateOf(initialMinutes) }

    PrismBottomSheet(
        title = "Playback Tools",
        subtitle = "Modes, A-B loop, sleep timer, timestamp & telemetry",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        val isWide = LocalSheetWideLayout.current
        val quickTools = listOf(
            SheetToolAction(
                label = if (state.isNightMode) "Night: On" else "Night Mode",
                icon = Icons.Default.Bedtime,
                active = state.isNightMode,
                activeTint = PlayerPalette.warning,
                onClick = {
                    onToggleNightMode()
                    onDismiss()
                }
            ),
            SheetToolAction(
                label = if (state.isAudioOnlyMode) "Video Mode" else "Audio Only",
                icon = Icons.Default.Headphones,
                active = state.isAudioOnlyMode,
                onClick = {
                    onToggleAudioOnly()
                    onDismiss()
                }
            ),
            SheetToolAction(
                label = "Screenshot",
                icon = Icons.Default.CameraAlt,
                active = false,
                onClick = {
                    onDismiss()
                    onTakeScreenshot()
                }
            ),
            SheetToolAction(
                label = if (videoUnderNotch) "Notch: Full" else "Notch: Safe",
                icon = Icons.Default.Smartphone,
                active = videoUnderNotch,
                onClick = { onToggleVideoUnderNotch(!videoUnderNotch) }
            ),
            SheetToolAction(
                label = "Rotate",
                icon = Icons.Default.ScreenRotation,
                active = false,
                onClick = onRotateScreen
            ),
            SheetToolAction(
                label = if (state.isRotationLocked) "Rotate Locked" else "Rotate Lock",
                icon = Icons.Default.ScreenLockRotation,
                active = state.isRotationLocked,
                onClick = onToggleRotationLock
            ),
            SheetToolAction(
                label = "Boost ${state.audioBoostPercent}%",
                icon = Icons.Default.GraphicEq,
                active = state.audioBoostPercent > 100,
                activeTint = PlayerPalette.warning,
                onClick = {
                    onDismiss()
                    onOpenAudioSheet()
                }
            ),
            SheetToolAction(
                label = "Ratio • ${state.aspectRatio.shortLabel}",
                icon = Icons.Default.AspectRatio,
                active = state.aspectRatio != AspectRatioMode.BEST_FIT,
                onClick = {
                    onDismiss()
                    onOpenDisplaySheet()
                }
            )
        )

        PlayerAdaptiveTwoPane(
            isWide = isWide,
            primaryWeight = 1f,
            secondaryWeight = 1f,
            primary = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerSheetSectionLabel("Quick Utilities")
                    PlayerWeightedGrid(
                        items = quickTools,
                        columns = 2,
                        horizontalSpacing = 8.dp,
                        verticalSpacing = 8.dp
                    ) { tool, cellModifier ->
                        PlayerToolTile(
                            label = tool.label,
                            icon = tool.icon,
                            active = tool.active,
                            activeTint = tool.activeTint ?: PlayerPalette.accent,
                            onClick = tool.onClick,
                            modifier = cellModifier
                        )
                    }
                }

                // A-B Repeat Loop
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerSheetSectionLabel("A-B Repeat Loop")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrismButton(
                            text = state.abRepeat.pointA?.let { "A: ${formatDuration(it)}" } ?: "Set A",
                            style = PrismButtonStyle.TONAL,
                            onClick = onSetPointA,
                            modifier = Modifier.weight(1f)
                        )
                        PrismButton(
                            text = state.abRepeat.pointB?.let { "B: ${formatDuration(it)}" } ?: "Set B",
                            style = PrismButtonStyle.TONAL,
                            onClick = onSetPointB,
                            modifier = Modifier.weight(1f)
                        )
                        PrismButton(
                            text = "Clear",
                            style = PrismButtonStyle.TONAL,
                            onClick = onClearABRepeat,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            secondary = {
                // Sleep Timer (Presets + Custom Hours/Minutes Input + Start / Pause / Resume / Reset / Cancel)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val activeRemSec = state.sleepTimerRemainingSec
                    val isTimerActive = activeRemSec != null && activeRemSec > 0L
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        PlayerSheetSectionLabel("Sleep Timer")
                        if (isTimerActive) {
                            Text(
                                text = if (state.sleepTimerIsPaused) {
                                    "PAUSED • ${formatSleepTimerCountdown(activeRemSec ?: 0L)}"
                                } else {
                                    "ACTIVE • ${formatSleepTimerCountdown(activeRemSec ?: 0L)}"
                                },
                                color = if (state.sleepTimerIsPaused) PlayerPalette.warning else PlayerPalette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier.testTag("sleep_timer_countdown_label")
                            )
                        }
                    }

                    PlayerSheetCard {
                        // Quick preset chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h", 90 to "1.5h").forEach { (min, label) ->
                                val presetSec = min * 60L
                                PlayerOptionChip(
                                    label = label,
                                    selected = isTimerActive && state.sleepTimerTotalSec == presetSec,
                                    onClick = {
                                        customHoursInput = (min / 60).toString()
                                        customMinutesInput = (min % 60).toString()
                                        onStartCustomSleepTimer(min / 60, min % 60)
                                    },
                                    useMonospace = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sleep_timer_preset_${min}m")
                                )
                            }
                        }

                        // Custom Hours & Minutes Input Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "HOURS (0–24)",
                                    color = PlayerPalette.textMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                                PrismTextField(
                                    value = customHoursInput,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(2)
                                        customHoursInput = digits
                                    },
                                    placeholder = "0",
                                    useMonospace = true,
                                    darkSurface = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sleep_timer_hours_input")
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "MINUTES (0–59)",
                                    color = PlayerPalette.textMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                                PrismTextField(
                                    value = customMinutesInput,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(2)
                                        customMinutesInput = digits
                                    },
                                    placeholder = "25",
                                    useMonospace = true,
                                    darkSurface = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sleep_timer_minutes_input")
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = " ",
                                    fontSize = 10.sp
                                )
                                PrismButton(
                                    text = if (isTimerActive) "Update" else "Start",
                                    onClick = {
                                        val h = (customHoursInput.toIntOrNull() ?: 0).coerceIn(0, 24)
                                        val m = (customMinutesInput.toIntOrNull() ?: 0).coerceIn(0, 59)
                                        if (h > 0 || m > 0) {
                                            onStartCustomSleepTimer(h, m)
                                        }
                                    },
                                    modifier = Modifier.testTag("sleep_timer_start_button")
                                )
                            }
                        }

                        if (isTimerActive) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PrismButton(
                                    text = if (state.sleepTimerIsPaused) "Resume" else "Pause",
                                    style = PrismButtonStyle.TONAL,
                                    onClick = onTogglePauseSleepTimer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sleep_timer_pause_resume_button")
                                )
                                PrismButton(
                                    text = "Reset",
                                    style = PrismButtonStyle.TONAL,
                                    onClick = onResetSleepTimer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sleep_timer_reset_button")
                                )
                                PrismButton(
                                    text = "Cancel",
                                    style = PrismButtonStyle.DESTRUCTIVE,
                                    onClick = onCancelSleepTimer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sleep_timer_cancel_button")
                                )
                            }
                        }
                    }
                }

                // Jump to Timestamp
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerSheetSectionLabel("Jump to Timestamp (MM:SS)")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrismTextField(
                            value = jumpInput,
                            onValueChange = { jumpInput = it },
                            placeholder = "05:30",
                            useMonospace = true,
                            darkSurface = true,
                            modifier = Modifier.weight(1f)
                        )
                        PrismButton(
                            text = "Jump",
                            onClick = {
                                val parts = jumpInput.split(":")
                                if (parts.size == 2) {
                                    val min = parts[0].trim().toLongOrNull() ?: 0L
                                    val sec = parts[1].trim().toLongOrNull() ?: 0L
                                    onJumpToTimestamp((min * 60 + sec) * 1000L)
                                    onDismiss()
                                }
                            }
                        )
                    }
                }

                // Telemetry Info
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerSheetSectionLabel("Stream Information")
                    PlayerSheetCard {
                        TelemetryRow("Format", state.stats.detectedFormat)
                        TelemetryRow("MediaSource", state.stats.mediaSource)
                        if (state.isLiveStream) {
                            TelemetryRow("Stream Type", if (state.isAtLiveEdge) "Live (At Edge)" else "Live (Behind Edge)")
                        }
                        TelemetryRow("Resolution", state.stats.resolution)
                        TelemetryRow("Frame Rate", state.stats.fps)
                        TelemetryRow("Video Codec", state.stats.codec)
                        TelemetryRow("Audio Format", state.stats.audioFormat)
                        TelemetryRow("Bitrate", "${state.stats.bitrateKbps} kbps")
                        TelemetryRow("Buffered", formatDuration(state.stats.bufferedDurationMs))
                        TelemetryRow("DRM", state.stats.drmStatus)
                        TelemetryRow("Tracks", "${state.stats.audioTrackCount} Audio • ${state.stats.subtitleTrackCount} Subtitles")
                        if (state.stats.redirectCount > 0) {
                            TelemetryRow("Redirects Followed", "${state.stats.redirectCount}")
                        }
                        if (state.stats.droppedFrames > 0) {
                            TelemetryRow("Dropped Frames", "${state.stats.droppedFrames}")
                        }
                    }
                }
            }
        )
    }
}

// ==========================================
// 7. Responsive Player Options Sheet (Portrait & Landscape)
// ==========================================

@Composable
fun PlayerOptionsSheet(
    state: PlayerUiState,
    videoUnderNotch: Boolean,
    onCopyUrl: () -> Unit,
    onOpenGuide: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onToggleNightMode: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onToggleVideoUnderNotch: () -> Unit,
    onStepFrame: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    PrismBottomSheet(
        title = "Player Options",
        subtitle = state.title.ifBlank { "Playback controls & utilities" },
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        val isWide = LocalSheetWideLayout.current
        val playbackActions = listOf(
            SheetToolAction(
                label = if (state.isAudioOnlyMode) "Switch to Video" else "Play as Audio",
                icon = Icons.Default.Headphones,
                active = state.isAudioOnlyMode,
                testTag = "player_option_audio_only",
                onClick = {
                    onToggleAudioOnly()
                    onDismiss()
                }
            ),
            SheetToolAction(
                label = if (state.isNightMode) "Night: On" else "Night Mode",
                icon = Icons.Default.Bedtime,
                active = state.isNightMode,
                activeTint = PlayerPalette.warning,
                testTag = "player_option_night_mode",
                onClick = {
                    onToggleNightMode()
                    onDismiss()
                }
            ),
            SheetToolAction(
                label = "Screenshot",
                icon = Icons.Default.CameraAlt,
                active = false,
                testTag = "player_option_screenshot",
                onClick = {
                    onDismiss()
                    onTakeScreenshot()
                }
            ),
            SheetToolAction(
                label = "Repeat: ${state.repeatOption.label}",
                icon = if (state.repeatOption == RepeatOption.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                active = state.repeatOption != RepeatOption.OFF,
                testTag = "player_option_repeat",
                onClick = { onToggleRepeat() }
            ),
            SheetToolAction(
                label = if (state.isRotationLocked) "Unlock Rotation" else "Lock Rotation",
                icon = Icons.Default.ScreenLockRotation,
                active = state.isRotationLocked,
                testTag = "player_option_rotation_lock",
                onClick = { onToggleRotationLock() }
            ),
            SheetToolAction(
                label = if (videoUnderNotch) "Notch: Full" else "Notch: Safe",
                icon = Icons.Default.Smartphone,
                active = videoUnderNotch,
                testTag = "player_option_notch",
                onClick = { onToggleVideoUnderNotch() }
            )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("player_options_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Utility Cards: Side-by-side weighted Row in landscape, stacked in portrait
            PlayerAdaptiveTwoPane(
                isWide = isWide && state.uri.isNotBlank(),
                primaryWeight = 1f,
                secondaryWeight = 1f,
                primary = {
                    if (state.uri.isNotBlank()) {
                        Surface(
                            onClick = {
                                onCopyUrl()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_option_copy_url"),
                            shape = RoundedCornerShape(14.dp),
                            color = PlayerPalette.accentSoft,
                            border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.65f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(PlayerPalette.accent.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy URL",
                                        tint = PlayerPalette.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Copy Playing Link / URL",
                                        color = PlayerPalette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = state.uri,
                                        color = PlayerPalette.textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                },
                secondary = {
                    Surface(
                        onClick = {
                            onDismiss()
                            onOpenGuide()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_option_guide"),
                        shape = RoundedCornerShape(14.dp),
                        color = PlayerPalette.surfaceSubtle,
                        border = BorderStroke(1.dp, PlayerPalette.border)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(PlayerPalette.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                    contentDescription = "Player Guide",
                                    tint = PlayerPalette.accent,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Player Guide & Gestures",
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = OutfitFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Learn what every button, gesture & tool does",
                                    color = PlayerPalette.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            )

            PlayerSheetSectionLabel("Playback Actions")
            PlayerWeightedGrid(
                items = playbackActions,
                columns = if (isWide) 3 else 2,
                horizontalSpacing = 8.dp,
                verticalSpacing = 8.dp
            ) { action, cellModifier ->
                PlayerToolTile(
                    label = action.label,
                    icon = action.icon,
                    active = action.active,
                    activeTint = action.activeTint ?: PlayerPalette.accent,
                    onClick = action.onClick,
                    modifier = if (action.testTag != null) cellModifier.testTag(action.testTag) else cellModifier
                )
            }

            PlayerSheetSectionLabel("Frame Stepping")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlayerToolTile(
                    label = "Previous Frame",
                    icon = Icons.Default.SkipPrevious,
                    active = false,
                    onClick = { onStepFrame(false) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("player_option_prev_frame")
                )
                PlayerToolTile(
                    label = "Next Frame",
                    icon = Icons.Default.SkipNext,
                    active = false,
                    onClick = { onStepFrame(true) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("player_option_next_frame")
                )
            }
        }
    }
}

// ==========================================
// 8. Interactive Player Guide Sheet
// ==========================================

enum class GuideSectionCategory(val id: String, val label: String) {
    ALL("ALL", "All Features"),
    WHATS_NEW("WHATS_NEW", "What's New"),
    GESTURES("GESTURES", "Gestures & 2x Hold"),
    SLEEP_TIMER("SLEEP_TIMER", "Sleep Timer"),
    IPTV_DRM("IPTV_DRM", "IPTV & ClearKey DRM"),
    NAV_BAR("NAV_BAR", "Swipe Navigation"),
    LOCK_PIP("LOCK_PIP", "Screen Lock & PiP"),
    AUDIO_SUBS("AUDIO_SUBS", "Audio & Subtitles"),
    UPDATES("UPDATES", "Auto Updates"),
    DEEP_LINKS("DEEP_LINKS", "Deep Links")
}

@Composable
fun PlayerGuideSheet(
    seekStepSec: Int,
    tempSpeedValue: Float,
    onDismiss: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf(GuideSectionCategory.ALL) }

    PrismBottomSheet(
        title = "PrismPlay Feature Guide",
        subtitle = "v${BuildConfig.VERSION_NAME} guide for gesture sliders, shimmer UI, IPTV & tools",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        val isWide = LocalSheetWideLayout.current
        val formattedSpeed = if (tempSpeedValue % 1f == 0f) {
            "${tempSpeedValue.toInt()}x"
        } else {
            "${tempSpeedValue}x"
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("player_guide_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Horizontal Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("guide_category_filter_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GuideSectionCategory.entries.forEach { category ->
                    PlayerOptionChip(
                        label = category.label,
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        modifier = Modifier.testTag("guide_chip_${category.id.lowercase()}")
                    )
                }
            }

            // Quick Highlights Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = PlayerPalette.accentSoft,
                border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(PlayerPalette.accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = PlayerPalette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Pro Tip: Swipe Down on Any Sheet to Dismiss",
                            color = PlayerPalette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily
                        )
                        Text(
                            text = "Every bottom sheet inside the player supports smooth downward drag-to-dismiss or tapping the top-right close (✕) button.",
                            color = PlayerPalette.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }
                }
            }

            val showWhatsNew = selectedCategory == GuideSectionCategory.ALL ||
                selectedCategory == GuideSectionCategory.WHATS_NEW
            val showGestures = selectedCategory == GuideSectionCategory.ALL ||
                selectedCategory == GuideSectionCategory.GESTURES
            val showSleepTimer = selectedCategory == GuideSectionCategory.ALL ||
                selectedCategory == GuideSectionCategory.SLEEP_TIMER
            val showIptv = selectedCategory == GuideSectionCategory.ALL ||
                selectedCategory == GuideSectionCategory.IPTV_DRM
            val showNavBar = selectedCategory == GuideSectionCategory.ALL ||
                selectedCategory == GuideSectionCategory.NAV_BAR
            val showLockPip = selectedCategory == GuideSectionCategory.ALL ||
                selectedCategory == GuideSectionCategory.LOCK_PIP
            val showAudioSubs = selectedCategory == GuideSectionCategory.ALL ||
                selectedCategory == GuideSectionCategory.AUDIO_SUBS
            val showUpdates = selectedCategory == GuideSectionCategory.ALL ||
                selectedCategory == GuideSectionCategory.UPDATES
            val showDeepLinks = selectedCategory == GuideSectionCategory.ALL ||
                selectedCategory == GuideSectionCategory.DEEP_LINKS

            if (showWhatsNew) {
                PlayerSheetSectionLabel("Latest Updates (v${BuildConfig.VERSION_NAME})")
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guide_whats_new_section"),
                    shape = RoundedCornerShape(14.dp),
                    color = PlayerPalette.surfaceSubtle,
                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GuideItemRow(
                            icon = Icons.Default.BrightnessMedium,
                            title = "Interactive Overlay Brightness & Volume Sliders",
                            description = "When player controls are visible, tap or drag directly along the left Brightness rail (1%–100% or 5%–95% Night Dim) and right Volume rail (0%–100% plus 100%–200% Loudness Booster). A thumb-free readout badge pops beside the slider as you scrub."
                        )
                        GuideItemRow(
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            title = "Zero-Lag Gesture Sliding, Haptics & Hardware Sync",
                            description = "Vertical slides on the left/right 40% respond instantaneously when reversing at 0%, 100%, or 200%, pulse lightly at threshold boundaries, sync with your device brightness on open and physical volume keys, and linger briefly after lift."
                        )
                        GuideItemRow(
                            icon = Icons.Default.Layers,
                            title = "Instant Cold-Start Shimmer & Stable Layouts",
                            description = "Home, Library, Playlists, Online, and IPTV screens now render synchronized shimmer skeleton placeholders during cold starts so cards and rows never shift or flash while loading."
                        )
                        GuideItemRow(
                            icon = Icons.Default.ZoomIn,
                            title = "Pinch-to-Zoom (4.0x), Pan & Double-Tap Zoom",
                            description = "Pinch outward anywhere on video to zoom up to 4.0x, pan smoothly with one finger while zoomed, double-tap center to toggle 2.0x Fit, or tap Reset Zoom anytime."
                        )
                    }
                }
            }

            PlayerAdaptiveTwoPane(
                isWide = isWide,
                primaryWeight = 1f,
                secondaryWeight = 1f,
                primary = {
                    if (showGestures) {
                        PlayerSheetSectionLabel("1. Touch Gestures & 2x Hold Playback")
                        PlayerSheetCard {
                            GuideItemRow(
                                icon = Icons.Default.BrightnessMedium,
                                title = "Left Side Slide & Edge Slider: Brightness & Night Dim",
                                description = "Slide vertically anywhere on the left 40% of the video canvas—or drag/tap the interactive left edge slider when controls are visible—to adjust screen brightness from 1% to 100% (initialized to your current screen brightness). In Night Mode, it smoothly adjusts extra-dimming (5%–95%) with a NIGHT badge."
                            )
                            GuideItemRow(
                                icon = Icons.AutoMirrored.Filled.VolumeUp,
                                title = "Right Side Slide & Edge Slider: Volume & 200% Booster",
                                description = "Slide vertically anywhere on the right 40% of the video canvas—or drag/tap the interactive right edge slider when controls are visible—to adjust volume from 0% to 100% (synced with hardware volume buttons), and slide past the 100% notch to engage Loudness Booster up to 200%."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Speed,
                                title = "Center Area: Hold + Downward Swipe to Lock $formattedSpeed",
                                description = "Touch and hold the center video area to engage $formattedSpeed speed. Swipe downward while holding to lock $formattedSpeed hands-free (a lock icon appears). Swipe upward or tap the circular indicator to unlock."
                            )
                            GuideItemRow(
                                icon = Icons.Default.TouchApp,
                                title = "Single Tap Auto-Hide Controls",
                                description = "Tap once anywhere on the video canvas to reveal or hide all player overlays. Active overlays and indicators automatically fade out after inactivity."
                            )
                            GuideItemRow(
                                icon = Icons.Default.FastForward,
                                title = "Double-Tap Left / Center / Right",
                                description = "Double-tap the left third to rewind -${seekStepSec}s, the right third to fast-forward +${seekStepSec}s, or the center zone to toggle 2.0x Zoom <-> Fit (or Play / Pause in Audio-Only mode)."
                            )
                            GuideItemRow(
                                icon = Icons.Default.ZoomIn,
                                title = "Pinch-to-Zoom, Drag-to-Pan & Reset Zoom",
                                description = "Pinch outward with two fingers to zoom smoothly up to 4.0x while keeping the exact video aspect ratio, or pinch inward to zoom back out. Drag with one or two fingers while zoomed to pan around the frame, tap the Reset Zoom pill (or Display -> Reset Zoom) to snap back to fit-to-screen, and zoom resets automatically whenever you switch channels or videos."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Swipe,
                                title = "Horizontal Timeline Scrub",
                                description = "Drag horizontally left or right across the video (at 1.0x view) to preview and scrub accurately to any timestamp."
                            )
                        }
                    }

                    if (showSleepTimer) {
                        PlayerSheetSectionLabel("2. Custom Input Sleep Timer")
                        PlayerSheetCard {
                            GuideItemRow(
                                icon = Icons.Default.Bedtime,
                                title = "Custom Hours & Minutes + Quick Presets",
                                description = "Open Tools -> Sleep Timer to pick a quick preset (15m, 30m, 45m, 1h, 1.5h) or type any custom duration in Hours (0–24) and Minutes (0–59), then tap Start Timer."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Tune,
                                title = "Pause, Resume, Reset & Live Countdown",
                                description = "While the timer runs, a live countdown badge appears in the top bar. You can Pause/Resume the countdown, Reset it back to its full duration, Update it with new hours/minutes, or Cancel it anytime. When time expires, playback pauses smoothly even in the background."
                            )
                        }
                    }

                    if (showIptv) {
                        PlayerSheetSectionLabel("3. IPTV M3U/M3U8, EPG & ClearKey DRM")
                        PlayerSheetCard {
                            GuideItemRow(
                                icon = Icons.Default.Refresh,
                                title = "Automatic Startup Playlist Refresh & Offline Cache",
                                description = "Remote M3U/M3U8 playlists automatically check for updates in the background when PrismPlay starts. Duplicate channels are merged cleanly, and your cached channels remain available if offline or if a server fails."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Security,
                                title = "ClearKey DRM (#KODIPROP) MPEG-DASH Support",
                                description = "Parses #KODIPROP inputstream.adaptive.license_type=clearkey and hex/JWK license keys automatically, configuring Media3 ExoPlayer to play authorized DRM-protected DASH streams."
                            )
                            GuideItemRow(
                                icon = Icons.Default.LiveTv,
                                title = "XMLTV EPG Guide & Custom HTTP Headers",
                                description = "Attach an optional XMLTV URL to view Live Now / Up Next schedules matched by tvg-id, and configure custom User-Agent, Referer, Origin, or Authorization headers per playlist or channel."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Tune,
                                title = "Update M3U Link & Backup / Transfer",
                                description = "Tap the link bar, 'Link' button, or overflow menu on any IPTV source card to update its M3U/M3U8 URL without losing favorites or EPG settings. Export or import all app settings and saved M3U playlist links anytime from Settings -> Backup & Transfer or IPTV -> Sources."
                            )
                        }
                    }
                },
                secondary = {
                    if (showNavBar) {
                        PlayerSheetSectionLabel("4. Swipe Navigation, 18 Bar Styles & 53 Themes")
                        PlayerSheetCard {
                            GuideItemRow(
                                icon = Icons.Default.Swipe,
                                title = "Interactive Horizontal Swipe Navigation",
                                description = "Slide your finger horizontally across the navigation bar to move the translucent glassmorphism indicator continuously with your finger. Release to settle smoothly into the highlighted destination."
                            )
                            GuideItemRow(
                                icon = Icons.Default.ViewCarousel,
                                title = "18 Bar Styles, 53 Themes & Shimmer Cold Starts",
                                description = "Customize PrismPlay in Settings with 53 color themes, 3 visual styles (Default, Glassy, Neo Brutalism), and 18 navigation bar styles with compact layout & tab reordering—paired with shimmer placeholders for instant, jitter-free startups."
                            )
                        }
                    }

                    if (showLockPip) {
                        PlayerSheetSectionLabel("5. Screen Lock, PiP & Media Notification")
                        PlayerSheetCard {
                            GuideItemRow(
                                icon = Icons.Default.PictureInPictureAlt,
                                title = "In-App Floating PiP Window (Keep Browsing)",
                                description = "Tap the PiP button while watching a video to minimize playback into a floating, draggable window. You stay inside the app to browse Home, Library, Playlists, Online, IPTV, and Settings without stopping playback! Tap to toggle controls, expand to fullscreen, or close."
                            )
                            GuideItemRow(
                                icon = Icons.Default.PictureInPicture,
                                title = "Seamless System Picture-in-Picture (OS PiP)",
                                description = "Pressing Home, navigating away, or pressing Back on Home while in-app floating PiP is active transitions smoothly into Android's native system PiP window. The video displays full-bleed with the correct aspect ratio, no residual app bars or layout artifacts, and continuous playback with Play/Pause and background audio controls."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Close,
                                title = "Media Notification Close (✕) Button",
                                description = "Every media playback notification includes a direct Close (✕) cross action button alongside Play/Pause and track controls. Tap ✕ at any time from the notification shade or lock screen to immediately stop active streaming and dismiss the notification."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Lock,
                                title = "Screen Lock with Auto-Hiding Unlock & 2x",
                                description = "Tap the Lock icon in the top bar to immediately lock all controls. The Unlock pill and circular $formattedSpeed badge auto-hide after a short delay; tap the screen anytime to reveal Unlock temporarily, or hold + swipe down for $formattedSpeed speed while locked."
                            )
                        }
                    }

                    if (showAudioSubs) {
                        PlayerSheetSectionLabel("6. Audio, Subtitles, Quality & Frame Tools")
                        PlayerSheetCard {
                            GuideItemRow(
                                icon = Icons.Default.Audiotrack,
                                title = "Multi-Track Audio, Sync & 200% Booster",
                                description = "Switch embedded audio tracks, fine-tune audio sync delay in ±50ms steps, or boost quiet dialogue up to 200%."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Subtitles,
                                title = "Subtitles, External SRT/VTT & 7 Bold Fonts",
                                description = "Import local or remote SRT/VTT/ASS captions, shift subtitle timing (±50ms), and customize size, position, colors, edge strokes, and 7 bundled bold fonts."
                            )
                            GuideItemRow(
                                icon = Icons.Default.HighQuality,
                                title = "Adaptive Quality, Buffer Profiles & A-B Loop",
                                description = "Lock specific video resolutions, select Fast Start / Smooth Live / Unstable Wi-Fi buffer profiles, set A-B repeat markers, or step frame-by-frame."
                            )
                        }
                    }

                    if (showUpdates) {
                        PlayerSheetSectionLabel("7. Automatic In-App Updates (GitHub Releases)")
                        PlayerSheetCard {
                            GuideItemRow(
                                icon = Icons.Default.Refresh,
                                title = "Automatic Fresh-Launch Check & Semantic Comparison",
                                description = "Every time you open PrismPlay after closing it, the app silently checks Arctixgh/Player-2 GitHub Releases for a newer semantic version (ignoring draft and prerelease tags) using ETag-conditional requests to respect GitHub API rate limits. You are only prompted when an update is available, and tapping Later hides the prompt for the rest of that session."
                            )
                            GuideItemRow(
                                icon = Icons.Default.HighQuality,
                                title = "In-App APK Download & Signature Verification",
                                description = "Tap Update Now to automatically select the compatible APK asset for your device architecture, stream the download with live percentage progress, and verify the APK archive header, package ID, version progression, and signing certificate before installation."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Security,
                                title = "Install Unknown Apps Permission & Official Installer",
                                description = "If Android requires 'Install unknown apps' permission for PrismPlay, tap 'Allow in Android Settings' to grant permission and return—the verified APK installs immediately via Android's official package installer while preserving all playlists, watch history, and settings."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Tune,
                                title = "Manual Check for Updates in Settings",
                                description = "Open Settings -> Software Updates anytime to view your installed version, latest available release, last checked timestamp, and tap 'Check for Updates' or 'Update Now'."
                            )
                        }
                    }

                    if (showDeepLinks) {
                        PlayerSheetSectionLabel("8. Universal Deep Links, Open With & External Media")
                        PlayerSheetCard {
                            GuideItemRow(
                                icon = Icons.Default.Link,
                                title = "Custom Deep Link Scheme (prismplay://)",
                                description = "Launch PrismPlay directly from other apps, browsers, or shortcuts:\n• prismplay://play?url=VIDEO_URL&t=120\n• prismplay://playlist?url=PLAYLIST_URL\n• prismplay://queue?url=VIDEO_URL\n• prismplay://subtitle?url=SUBTITLE_URL\n• prismplay://history  •  prismplay://settings"
                            )
                            GuideItemRow(
                                icon = Icons.Default.LiveTv,
                                title = "Open With, Android Sharesheet & Smart Queueing",
                                description = "Open MP4, MKV, WebM, AVI, MOV, audio files, HLS (M3U8), DASH (MPD), M3U playlists, and SRT/VTT/ASS subtitles from file managers, galleries, or browsers. If another video is already playing, PrismPlay lets you choose Play Now or Add to Queue without losing progress."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Subtitles,
                                title = "External Subtitles & M3U Playlist Recognition",
                                description = "Opening an SRT, VTT, or ASS/SSA subtitle attaches it directly to the active video (preserving sync offset) or stages it for your next video. Opening an M3U/M3U8 playlist offers one-tap IPTV import while deduplicating existing playlists."
                            )
                            GuideItemRow(
                                icon = Icons.Default.Security,
                                title = "Verified HTTPS Android App Links & Security",
                                description = "Verified HTTPS App Links are live at https://prismplay.arctixapis.workers.dev/open/<route> (backed by https://prismplay.arctixapis.workers.dev/.well-known/assetlinks.json). Supports play, stream, playlist, queue, subtitle, history, and settings routes. Unsafe schemes (javascript:, data:, intent:) and non-media links are rejected safely, and URLs are sanitized in logs."
                            )
                        }
                    }
                }
            )
        }
    }
}

// ==========================================
// Shared Adaptive & Dark-Cinema Sheet Building Blocks
// ==========================================

/**
 * Renders [primary] and [secondary] as a flexible two-column weighted [Row] on wide/landscape
 * sheets and as a clean single-column [Column] on compact/portrait sheets.
 */
@Composable
private fun PlayerAdaptiveTwoPane(
    isWide: Boolean,
    primaryWeight: Float = 1f,
    secondaryWeight: Float = 1f,
    spacing: Dp = 12.dp,
    primary: @Composable ColumnScope.() -> Unit,
    secondary: @Composable ColumnScope.() -> Unit
) {
    if (isWide) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(primaryWeight),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = primary
            )
            Column(
                modifier = Modifier.weight(secondaryWeight),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = secondary
            )
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            primary()
            secondary()
        }
    }
}

/**
 * Distributes [items] evenly across rows of [columns] equal-weight cells, adding trailing
 * weighted spacers so incomplete rows remain aligned cleanly in both orientations.
 */
@Composable
private fun <T> PlayerWeightedGrid(
    items: List<T>,
    columns: Int,
    horizontalSpacing: Dp = 8.dp,
    verticalSpacing: Dp = 8.dp,
    itemContent: @Composable (item: T, modifier: Modifier) -> Unit
) {
    val safeCols = columns.coerceAtLeast(1)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing)
    ) {
        items.chunked(safeCols).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowItems.forEach { item ->
                    itemContent(item, Modifier.weight(1f))
                }
                val emptySlots = safeCols - rowItems.size
                repeat(emptySlots) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun GuideItemRow(
    icon: ImageVector,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(PlayerPalette.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PlayerPalette.accent,
                modifier = Modifier.size(17.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = PlayerPalette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = OutfitFontFamily
            )
            Text(
                text = description,
                color = PlayerPalette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontFamily = PlusJakartaFontFamily
            )
        }
    }
}

@Composable
private fun PlayerSheetSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        color = PlayerPalette.textMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = JetBrainsMonoFontFamily,
        letterSpacing = 0.7.sp
    )
}

@Composable
private fun PlayerSheetCard(
    accentBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = PlayerPalette.surfaceSubtle,
        border = BorderStroke(1.dp, if (accentBorder) PlayerPalette.warning.copy(alpha = 0.6f) else PlayerPalette.border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
private fun PlayerTrackRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) PlayerPalette.accentSoft else PlayerPalette.surfaceSubtle,
        border = BorderStroke(1.dp, if (selected) PlayerPalette.accent else PlayerPalette.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = PlayerPalette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OutfitFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = PlayerPalette.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = PlayerPalette.accent,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun PlayerOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = PlayerPalette.accent,
    useMonospace: Boolean = false
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) selectedColor.copy(alpha = 0.18f) else PlayerPalette.surfaceElevated,
        border = BorderStroke(1.dp, if (selected) selectedColor else PlayerPalette.border)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) selectedColor else PlayerPalette.textPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontFamily = if (useMonospace) JetBrainsMonoFontFamily else PlusJakartaFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun <T> PlayerLabeledChipRow(
    label: String,
    options: List<Pair<T, String>>,
    isSelected: (Pair<T, String>) -> Boolean,
    onSelect: (Pair<T, String>) -> Unit,
    useMonospace: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = PlayerPalette.textSecondary, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                PlayerOptionChip(
                    label = option.second,
                    selected = isSelected(option),
                    onClick = { onSelect(option) },
                    useMonospace = useMonospace,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PlayerStepButton(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 36.dp),
        shape = RoundedCornerShape(8.dp),
        color = PlayerPalette.surfaceElevated,
        border = BorderStroke(1.dp, PlayerPalette.border)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = PlayerPalette.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = JetBrainsMonoFontFamily,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PlayerToolTile(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeTint: Color = PlayerPalette.accent
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 46.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (active) activeTint.copy(alpha = 0.16f) else PlayerPalette.surfaceElevated,
        border = BorderStroke(1.dp, if (active) activeTint else PlayerPalette.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) activeTint else PlayerPalette.textSecondary,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = label,
                color = if (active) PlayerPalette.textPrimary else PlayerPalette.textSecondary,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = PlayerPalette.textSecondary,
            fontSize = 12.sp,
            fontFamily = PlusJakartaFontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = PlayerPalette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
