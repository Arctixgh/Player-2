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
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Equalizer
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
import androidx.compose.material.icons.filled.QueryStats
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
import androidx.compose.ui.text.AnnotatedString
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
    equalizer: EqualizerState = EqualizerState(),
    onSelectTrack: (AudioTrackItem) -> Unit,
    onToggleMute: () -> Unit,
    onAdjustAudioDelay: (Long) -> Unit,
    onChangeAudioBoost: (Int) -> Unit,
    onOpenEqualizerSheet: () -> Unit = {},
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

                // 10-Band Audio Equalizer & Bass Booster Launcher
                Surface(
                    onClick = {
                        onDismiss()
                        onOpenEqualizerSheet()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audio_sheet_open_eq_button"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (equalizer.enabled) PlayerPalette.accentSoft else PlayerPalette.surfaceSubtle,
                    border = BorderStroke(
                        1.dp,
                        if (equalizer.enabled) PlayerPalette.accent else PlayerPalette.border
                    )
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
                                .background(
                                    if (equalizer.enabled) PlayerPalette.accent.copy(alpha = 0.22f)
                                    else PlayerPalette.surfaceElevated
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Equalizer,
                                contentDescription = "Open 10-Band Audio Equalizer",
                                tint = PlayerPalette.accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "10-Band Audio Equalizer",
                                color = PlayerPalette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (equalizer.enabled) {
                                    "ON • ${equalizer.preset.label} • Bass ${equalizer.bassBoostPercent}%"
                                } else {
                                    "Off • Tap to tune 10 bands, presets & Bass Boost"
                                },
                                color = if (equalizer.enabled) PlayerPalette.accent else PlayerPalette.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Open",
                            color = PlayerPalette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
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

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        var stagedFontId by remember(subtitleFont) { mutableStateOf(subtitleFont) }
                        var selectedFontCategory by remember { mutableStateOf("All") }
                        val fontCategories = remember {
                            listOf("All", "Bold", "Sans", "Rounded", "Serif", "Cinema", "Mono")
                        }
                        val displayedFonts = remember(selectedFontCategory) {
                            if (selectedFontCategory == "All") SubtitleFontOption.entries
                            else SubtitleFontOption.entries.filter { it.category == selectedFontCategory }
                        }
                        val previewOpt = SubtitleFontOption.fromId(stagedFontId)
                        val isPendingFontApply = !stagedFontId.equals(subtitleFont, ignoreCase = true)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Typeface (${SubtitleFontOption.entries.size})", color = PlayerPalette.textSecondary, fontSize = 12.sp)
                            Text(
                                text = if (isPendingFontApply) "Preview: ${previewOpt.label}" else "Active: ${previewOpt.label}",
                                color = if (isPendingFontApply) PlayerPalette.warning else PlayerPalette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Live Subtitle Preview (updates immediately on font tap before applying)
                        val previewFg = parseSubtitleColor(textColor, Color.White)
                        val previewBg = parseSubtitleColor(backgroundColor, Color(0x80000000))
                        val previewShadow = resolveSubtitleEdgeShadow(subtitleEdgeType)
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
                                SubtitleStyledText(
                                    text = AnnotatedString("Subtitles look crisp & readable 123"),
                                    color = previewFg,
                                    fontSizeSp = fontSize.coerceIn(13, 20).toFloat(),
                                    lineHeightSp = fontSize.coerceIn(13, 20) * 1.3f,
                                    fontOption = previewOpt,
                                    fontWeight = previewOpt.fontWeight,
                                    textAlign = TextAlign.Center,
                                    textShadow = previewShadow,
                                    reinforceBoldStroke = shouldReinforceSubtitleBoldStroke(
                                        fontOption = previewOpt,
                                        effectiveFontWeight = previewOpt.fontWeight,
                                        fontWeightOverride = null
                                    ),
                                    modifier = Modifier.testTag("sheet_subtitle_preview_text")
                                )
                            }
                        }

                        if (isPendingFontApply) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PrismButton(
                                    text = "Apply ${previewOpt.label}",
                                    onClick = { onChangeSubtitleFont(stagedFontId) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sheet_apply_subtitle_font")
                                )
                                PrismButton(
                                    text = "Cancel",
                                    style = PrismButtonStyle.TONAL,
                                    onClick = { stagedFontId = subtitleFont },
                                    modifier = Modifier.testTag("sheet_cancel_subtitle_font")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            fontCategories.forEach { cat ->
                                PlayerOptionChip(
                                    label = cat,
                                    selected = selectedFontCategory == cat,
                                    onClick = { selectedFontCategory = cat }
                                )
                            }
                        }

                        PlayerWeightedGrid(
                            items = displayedFonts,
                            columns = if (isWide) 3 else 2,
                            horizontalSpacing = 6.dp,
                            verticalSpacing = 6.dp
                        ) { fontOpt, cellModifier ->
                            val isApplied = subtitleFont.equals(fontOpt.id, ignoreCase = true)
                            val isPreviewed = stagedFontId.equals(fontOpt.id, ignoreCase = true)
                            Surface(
                                onClick = { stagedFontId = fontOpt.id },
                                modifier = cellModifier
                                    .heightIn(min = 42.dp)
                                    .testTag("sheet_subtitle_font_${fontOpt.id.lowercase()}"),
                                shape = RoundedCornerShape(9.dp),
                                color = when {
                                    isApplied -> PlayerPalette.accentSoft
                                    isPreviewed -> PlayerPalette.warning.copy(alpha = 0.16f)
                                    else -> PlayerPalette.surfaceElevated
                                },
                                border = BorderStroke(
                                    width = if (isPreviewed) 1.5.dp else 1.dp,
                                    color = when {
                                        isApplied -> PlayerPalette.accent
                                        isPreviewed -> PlayerPalette.warning
                                        else -> PlayerPalette.border
                                    }
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    SubtitleStyledText(
                                        text = AnnotatedString(fontOpt.label),
                                        color = when {
                                            isApplied -> PlayerPalette.accent
                                            isPreviewed -> PlayerPalette.warning
                                            else -> PlayerPalette.textPrimary
                                        },
                                        fontSizeSp = 11f,
                                        lineHeightSp = 14f,
                                        fontOption = fontOpt,
                                        fontWeight = fontOpt.fontWeight,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        reinforceBoldStroke = shouldReinforceSubtitleBoldStroke(
                                            fontOption = fontOpt,
                                            effectiveFontWeight = fontOpt.fontWeight,
                                            fontWeightOverride = null
                                        ),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                    )
                                }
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
    quickMenuHiddenControls: Set<String> = emptySet(),
    isStatsOverlayVisible: Boolean = false,
    isVideoEnhancementActive: Boolean = false,
    onToggleStatsOverlay: () -> Unit = {},
    onOpenVideoEnhancementSheet: () -> Unit = {},
    onOpenCustomizationCenter: () -> Unit = {},
    queueCount: Int = 0,
    onOpenQueueDrawer: () -> Unit = {},
    onRotateScreen: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onToggleVideoUnderNotch: (Boolean) -> Unit,
    onOpenAudioSheet: () -> Unit,
    onOpenEqualizerSheet: () -> Unit = {},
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
        fun isQuickVisible(item: QuickMenuControlId): Boolean = item.id !in quickMenuHiddenControls
        val quickTools = buildList {
            if (!state.isStandaloneStreamOnly && isQuickVisible(QuickMenuControlId.UP_NEXT_QUEUE)) {
                add(
                    SheetToolAction(
                        label = if (queueCount > 1) "Up Next ($queueCount)" else "Up Next",
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        active = queueCount > 1,
                        activeTint = PlayerPalette.accent,
                        testTag = "tools_open_queue_tile",
                        onClick = {
                            onDismiss()
                            onOpenQueueDrawer()
                        }
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.PLAYBACK_STATS)) {
                add(
                    SheetToolAction(
                        label = if (isStatsOverlayVisible) "Stats: On" else "Playback Stats",
                        icon = Icons.Default.QueryStats,
                        active = isStatsOverlayVisible,
                        activeTint = PlayerPalette.accent,
                        testTag = "tools_toggle_stats_tile",
                        onClick = {
                            onToggleStatsOverlay()
                            onDismiss()
                        }
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.VIDEO_ENHANCEMENT)) {
                add(
                    SheetToolAction(
                        label = if (isVideoEnhancementActive) "Enhance: On" else "Video Enhance",
                        icon = Icons.Default.AutoFixHigh,
                        active = isVideoEnhancementActive,
                        activeTint = PlayerPalette.accent,
                        testTag = "tools_open_enhance_tile",
                        onClick = {
                            onDismiss()
                            onOpenVideoEnhancementSheet()
                        }
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.NIGHT_MODE)) {
                add(
                    SheetToolAction(
                        label = if (state.isNightMode) "Night: On" else "Night Mode",
                        icon = Icons.Default.Bedtime,
                        active = state.isNightMode,
                        activeTint = PlayerPalette.warning,
                        onClick = {
                            onToggleNightMode()
                            onDismiss()
                        }
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.AUDIO_ONLY)) {
                add(
                    SheetToolAction(
                        label = if (state.isAudioOnlyMode) "Video Mode" else "Audio Only",
                        icon = Icons.Default.Headphones,
                        active = state.isAudioOnlyMode,
                        onClick = {
                            onToggleAudioOnly()
                            onDismiss()
                        }
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.SCREENSHOT)) {
                add(
                    SheetToolAction(
                        label = "Screenshot",
                        icon = Icons.Default.CameraAlt,
                        active = false,
                        onClick = {
                            onDismiss()
                            onTakeScreenshot()
                        }
                    )
                )
            }
            add(
                SheetToolAction(
                    label = if (videoUnderNotch) "Notch: Full" else "Notch: Safe",
                    icon = Icons.Default.Smartphone,
                    active = videoUnderNotch,
                    onClick = { onToggleVideoUnderNotch(!videoUnderNotch) }
                )
            )
            add(
                SheetToolAction(
                    label = "Rotate",
                    icon = Icons.Default.ScreenRotation,
                    active = false,
                    onClick = onRotateScreen
                )
            )
            add(
                SheetToolAction(
                    label = if (state.isRotationLocked) "Rotate Locked" else "Rotate Lock",
                    icon = Icons.Default.ScreenLockRotation,
                    active = state.isRotationLocked,
                    onClick = onToggleRotationLock
                )
            )
            if (isQuickVisible(QuickMenuControlId.AUDIO_EQUALIZER)) {
                add(
                    SheetToolAction(
                        label = if (state.equalizer.enabled) "EQ: ${state.equalizer.preset.label}" else "Equalizer",
                        icon = Icons.Default.Equalizer,
                        active = state.equalizer.enabled,
                        activeTint = PlayerPalette.accent,
                        testTag = "tools_open_eq_tile",
                        onClick = {
                            onDismiss()
                            onOpenEqualizerSheet()
                        }
                    )
                )
            }
            add(
                SheetToolAction(
                    label = "Boost ${state.audioBoostPercent}%",
                    icon = Icons.Default.GraphicEq,
                    active = state.audioBoostPercent > 100,
                    activeTint = PlayerPalette.warning,
                    onClick = {
                        onDismiss()
                        onOpenAudioSheet()
                    }
                )
            )
            add(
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
            if (isQuickVisible(QuickMenuControlId.CUSTOMIZATION_CENTER)) {
                add(
                    SheetToolAction(
                        label = "Customize HUD",
                        icon = Icons.Default.Tune,
                        active = false,
                        testTag = "tools_open_customization_tile",
                        onClick = {
                            onDismiss()
                            onOpenCustomizationCenter()
                        }
                    )
                )
            }
        }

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
                            modifier = if (tool.testTag != null) cellModifier.testTag(tool.testTag) else cellModifier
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
    quickMenuHiddenControls: Set<String> = emptySet(),
    isStatsOverlayVisible: Boolean = false,
    isVideoEnhancementActive: Boolean = false,
    onToggleStatsOverlay: () -> Unit = {},
    onOpenVideoEnhancementSheet: () -> Unit = {},
    onOpenCustomizationCenter: () -> Unit = {},
    queueCount: Int = 0,
    onOpenQueueDrawer: () -> Unit = {},
    onCopyUrl: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenEqualizerSheet: () -> Unit = {},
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
        fun isQuickVisible(item: QuickMenuControlId): Boolean = item.id !in quickMenuHiddenControls
        val playbackActions = buildList {
            if (!state.isStandaloneStreamOnly && isQuickVisible(QuickMenuControlId.UP_NEXT_QUEUE)) {
                add(
                    SheetToolAction(
                        label = if (queueCount > 1) "Up Next ($queueCount)" else "Up Next",
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        active = queueCount > 1,
                        activeTint = PlayerPalette.accent,
                        testTag = "player_option_queue",
                        onClick = {
                            onDismiss()
                            onOpenQueueDrawer()
                        }
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.PLAYBACK_STATS)) {
                add(
                    SheetToolAction(
                        label = if (isStatsOverlayVisible) "Stats: On" else "Playback Stats",
                        icon = Icons.Default.QueryStats,
                        active = isStatsOverlayVisible,
                        activeTint = PlayerPalette.accent,
                        testTag = "player_option_stats",
                        onClick = {
                            onToggleStatsOverlay()
                            onDismiss()
                        }
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.VIDEO_ENHANCEMENT)) {
                add(
                    SheetToolAction(
                        label = if (isVideoEnhancementActive) "Enhance: On" else "Video Enhance",
                        icon = Icons.Default.AutoFixHigh,
                        active = isVideoEnhancementActive,
                        activeTint = PlayerPalette.accent,
                        testTag = "player_option_video_enhance",
                        onClick = {
                            onDismiss()
                            onOpenVideoEnhancementSheet()
                        }
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.CUSTOMIZATION_CENTER)) {
                add(
                    SheetToolAction(
                        label = "Customize Player",
                        icon = Icons.Default.Tune,
                        active = false,
                        testTag = "player_option_customize",
                        onClick = {
                            onDismiss()
                            onOpenCustomizationCenter()
                        }
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.AUDIO_EQUALIZER)) {
                add(
                    SheetToolAction(
                        label = if (state.equalizer.enabled) "EQ: ${state.equalizer.preset.label}" else "Equalizer",
                        icon = Icons.Default.Equalizer,
                        active = state.equalizer.enabled,
                        activeTint = PlayerPalette.accent,
                        testTag = "player_option_equalizer",
                        onClick = {
                            onDismiss()
                            onOpenEqualizerSheet()
                        }
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.AUDIO_ONLY)) {
                add(
                    SheetToolAction(
                        label = if (state.isAudioOnlyMode) "Switch to Video" else "Play as Audio",
                        icon = Icons.Default.Headphones,
                        active = state.isAudioOnlyMode,
                        testTag = "player_option_audio_only",
                        onClick = {
                            onToggleAudioOnly()
                            onDismiss()
                        }
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.NIGHT_MODE)) {
                add(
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
                    )
                )
            }
            if (isQuickVisible(QuickMenuControlId.SCREENSHOT)) {
                add(
                    SheetToolAction(
                        label = "Screenshot",
                        icon = Icons.Default.CameraAlt,
                        active = false,
                        testTag = "player_option_screenshot",
                        onClick = {
                            onDismiss()
                            onTakeScreenshot()
                        }
                    )
                )
            }
            add(
                SheetToolAction(
                    label = "Repeat: ${state.repeatOption.label}",
                    icon = if (state.repeatOption == RepeatOption.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    active = state.repeatOption != RepeatOption.OFF,
                    testTag = "player_option_repeat",
                    onClick = { onToggleRepeat() }
                )
            )
            add(
                SheetToolAction(
                    label = if (state.isRotationLocked) "Unlock Rotation" else "Lock Rotation",
                    icon = Icons.Default.ScreenLockRotation,
                    active = state.isRotationLocked,
                    testTag = "player_option_rotation_lock",
                    onClick = { onToggleRotationLock() }
                )
            )
            add(
                SheetToolAction(
                    label = if (videoUnderNotch) "Notch: Full" else "Notch: Safe",
                    icon = Icons.Default.Smartphone,
                    active = videoUnderNotch,
                    testTag = "player_option_notch",
                    onClick = { onToggleVideoUnderNotch() }
                )
            )
        }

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
