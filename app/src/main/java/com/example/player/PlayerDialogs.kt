package com.example.player

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Smartphone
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.StreamBufferMode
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
        darkSurface = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mute & Sync Offset Card
            PlayerSheetCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        onClick = onToggleMute,
                        shape = RoundedCornerShape(10.dp),
                        color = if (isMuted) PlayerPalette.danger.copy(alpha = 0.2f) else PlayerPalette.surfaceElevated,
                        border = BorderStroke(1.dp, if (isMuted) PlayerPalette.danger else PlayerPalette.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                                fontFamily = PlusJakartaFontFamily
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
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                        PlayerStepButton("-50") { onAdjustAudioDelay(-50L) }
                        PlayerStepButton("+50") { onAdjustAudioDelay(50L) }
                    }
                }
            }

            // 100% - 200% Audio Booster Card
            val boostActive = audioBoostPercent > 100
            PlayerSheetCard(accentBorder = boostActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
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
                            fontFamily = OutfitFontFamily
                        )
                    }
                    Text(
                        text = if (boostActive) "$audioBoostPercent% Boost" else "100% Standard",
                        color = if (boostActive) PlayerPalette.warning else PlayerPalette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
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

            // Track List
            PlayerSheetSectionLabel("Audio Tracks")
            if (tracks.isEmpty()) {
                Text(
                    text = "Single default audio track detected.",
                    color = PlayerPalette.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = PlusJakartaFontFamily
                )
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
        darkSurface = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Track Selector + External Load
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

            // Styling & Sync Controls
            PlayerSheetSectionLabel("Sync & Appearance")
            PlayerSheetCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Sync Delay", color = PlayerPalette.textSecondary, fontSize = 12.sp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${subtitleDelayMs}ms",
                            color = PlayerPalette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily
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
                    SubtitleFontOption.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pair.forEach { fontOpt ->
                                val active = subtitleFont.equals(fontOpt.id, ignoreCase = true)
                                Surface(
                                    onClick = { onChangeSubtitleFont(fontOpt.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sheet_subtitle_font_${fontOpt.id.lowercase()}"),
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (active) PlayerPalette.accentSoft else PlayerPalette.surfaceElevated,
                                    border = BorderStroke(1.dp, if (active) PlayerPalette.accent else PlayerPalette.border)
                                ) {
                                    Text(
                                        text = fontOpt.label,
                                        color = if (active) PlayerPalette.accent else PlayerPalette.textPrimary,
                                        fontSize = 11.sp,
                                        fontFamily = fontOpt.fontFamily,
                                        fontWeight = fontOpt.fontWeight,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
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
        darkSurface = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PlayerSheetSectionLabel("Anti-Buffer Mode")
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
                fontFamily = PlusJakartaFontFamily
            )

            PlayerSheetSectionLabel("Video Resolution")
            PlayerTrackRow(
                title = "Auto (Adaptive Bitrate)",
                subtitle = "Matches available bandwidth automatically",
                selected = isAutoQuality,
                onClick = {
                    onSelectQuality(null)
                    onDismiss()
                }
            )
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
        darkSurface = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerSheetSectionLabel("Hold-to-Speed Gesture")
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
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerSheetSectionLabel("Playback Rate")
                speeds.chunked(5).forEach { rowSpeeds ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowSpeeds.forEach { speed ->
                            PlayerOptionChip(
                                label = "${speed}x",
                                selected = currentSpeed == speed,
                                onClick = {
                                    onSelectSpeed(speed)
                                    onDismiss()
                                },
                                useMonospace = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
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
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    onToggleVideoUnderNotch: (Boolean) -> Unit,
    onRotateScreen: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onDismiss: () -> Unit
) {
    PrismBottomSheet(
        title = "Display & Aspect Ratio",
        subtitle = "Video framing, display cutout, and orientation",
        onDismiss = onDismiss,
        darkSurface = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                PlayerSheetSectionLabel("Aspect Ratio")
                AspectRatioMode.entries.chunked(3).forEach { rowModes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowModes.forEach { mode ->
                            PlayerOptionChip(
                                label = mode.label,
                                selected = currentAspectRatio == mode,
                                onClick = {
                                    onSelectAspectRatio(mode)
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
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
        }
    }
}

// ==========================================
// 6. Playback Tools & Stream Telemetry Sheet
// ==========================================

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
    onJumpToTimestamp: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var jumpInput by remember { mutableStateOf("") }

    PrismBottomSheet(
        title = "Playback Tools",
        subtitle = "Modes, A-B loop, sleep timer, timestamp & telemetry",
        onDismiss = onDismiss,
        darkSurface = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Quick Toggles
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerSheetSectionLabel("Quick Utilities")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerToolTile(
                        label = if (state.isNightMode) "Night: On" else "Night Mode",
                        icon = Icons.Default.Bedtime,
                        active = state.isNightMode,
                        activeTint = PlayerPalette.warning,
                        onClick = {
                            onToggleNightMode()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PlayerToolTile(
                        label = if (state.isAudioOnlyMode) "Video Mode" else "Audio Only",
                        icon = Icons.Default.Headphones,
                        active = state.isAudioOnlyMode,
                        onClick = {
                            onToggleAudioOnly()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerToolTile(
                        label = "Screenshot",
                        icon = Icons.Default.CameraAlt,
                        active = false,
                        onClick = {
                            onDismiss()
                            onTakeScreenshot()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PlayerToolTile(
                        label = if (videoUnderNotch) "Notch: Full" else "Notch: Safe",
                        icon = Icons.Default.Smartphone,
                        active = videoUnderNotch,
                        onClick = { onToggleVideoUnderNotch(!videoUnderNotch) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerToolTile(
                        label = "Rotate",
                        icon = Icons.Default.ScreenRotation,
                        active = false,
                        onClick = onRotateScreen,
                        modifier = Modifier.weight(1f)
                    )
                    PlayerToolTile(
                        label = if (state.isRotationLocked) "Rotate Locked" else "Rotate Lock",
                        icon = Icons.Default.ScreenLockRotation,
                        active = state.isRotationLocked,
                        onClick = onToggleRotationLock,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerToolTile(
                        label = "Boost ${state.audioBoostPercent}%",
                        icon = Icons.Default.GraphicEq,
                        active = state.audioBoostPercent > 100,
                        activeTint = PlayerPalette.warning,
                        onClick = {
                            onDismiss()
                            onOpenAudioSheet()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PlayerToolTile(
                        label = "Ratio • ${state.aspectRatio.shortLabel}",
                        icon = Icons.Default.AspectRatio,
                        active = state.aspectRatio != AspectRatioMode.BEST_FIT,
                        onClick = {
                            onDismiss()
                            onOpenDisplaySheet()
                        },
                        modifier = Modifier.weight(1f)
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

            // Sleep Timer
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerSheetSectionLabel("Sleep Timer")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0 to "Off", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "60m").forEach { (min, label) ->
                        PlayerOptionChip(
                            label = label,
                            selected = (min == 0 && (state.sleepTimerRemainingSec ?: 0L) <= 0L),
                            onClick = {
                                onSetSleepTimer(min)
                                onDismiss()
                            },
                            useMonospace = true,
                            modifier = Modifier.weight(1f)
                        )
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
                    TelemetryRow("Resolution", state.stats.resolution)
                    TelemetryRow("Video Codec", state.stats.codec)
                    TelemetryRow("Audio Format", state.stats.audioFormat)
                    TelemetryRow("Bitrate", "${state.stats.bitrateKbps} kbps")
                    TelemetryRow("Buffered", formatDuration(state.stats.bufferedDurationMs))
                }
            }
        }
    }
}

// ==========================================
// Shared Dark-Cinema Sheet Building Blocks
// ==========================================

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
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) PlayerPalette.accentSoft else PlayerPalette.surfaceSubtle,
        border = BorderStroke(1.dp, if (selected) PlayerPalette.accent else PlayerPalette.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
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
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) selectedColor.copy(alpha = 0.18f) else PlayerPalette.surfaceElevated,
        border = BorderStroke(1.dp, if (selected) selectedColor else PlayerPalette.border)
    ) {
        Box(contentAlignment = Alignment.Center) {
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
        shape = RoundedCornerShape(8.dp),
        color = PlayerPalette.surfaceElevated,
        border = BorderStroke(1.dp, PlayerPalette.border)
    ) {
        Text(
            text = label,
            color = PlayerPalette.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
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
        modifier = modifier,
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
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = PlayerPalette.textSecondary,
            fontSize = 12.sp,
            fontFamily = PlusJakartaFontFamily
        )
        Text(
            text = value,
            color = PlayerPalette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily
        )
    }
}
