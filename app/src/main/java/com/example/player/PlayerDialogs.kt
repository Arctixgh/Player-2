package com.example.player

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.StreamBufferMode
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassSettingsPanel
import com.example.ui.components.GlassSlider
import com.example.ui.components.GlassSurface
import com.example.ui.theme.GlassFillMedium
import com.example.ui.theme.GlassFillSubtle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiquidAccent
import com.example.ui.theme.LiquidAccentBright
import com.example.ui.theme.LiquidAccentSoft
import com.example.ui.theme.LiquidAmber
import com.example.ui.theme.LiquidCoral
import com.example.ui.theme.LiquidTextMuted
import com.example.ui.theme.LiquidTextPrimary
import com.example.ui.theme.LiquidTextSecondary
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SubtitleFontOption
import kotlin.math.roundToInt

// ==========================================
// 1. Audio Track Panel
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
    GlassSettingsPanel(
        title = "Audio & Booster",
        subtitle = "Switch audio streams, boost volume up to 200%, or fine-tune sync",
        onDismiss = onDismiss
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            fillColor = GlassFillSubtle
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onToggleMute() }
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Default.VolumeMute else Icons.Default.VolumeUp,
                        contentDescription = "Mute",
                        tint = if (isMuted) LiquidCoral else LiquidAccentBright,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isMuted) "Muted" else "Sound On",
                        color = LiquidTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = SpaceGroteskFontFamily
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${audioDelayMs}ms",
                        color = LiquidAccentBright,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    SmallGlassAction("-50ms") { onAdjustAudioDelay(-50L) }
                    SmallGlassAction("+50ms") { onAdjustAudioDelay(50L) }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Audio Booster (100% - 200%)
        val boostActive = audioBoostPercent > 100
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("audio_booster_card"),
            shape = RoundedCornerShape(16.dp),
            fillColor = if (boostActive) LiquidAccentSoft.copy(alpha = 0.45f) else GlassFillSubtle,
            accentHighlight = boostActive
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = "Audio Booster",
                            tint = if (boostActive) LiquidAmber else LiquidAccentBright,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Audio Booster",
                            color = LiquidTextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = SpaceGroteskFontFamily
                        )
                    }

                    Text(
                        text = if (boostActive) "$audioBoostPercent% Boost" else "100% Standard",
                        color = if (boostActive) LiquidAmber else LiquidTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        modifier = Modifier.testTag("audio_booster_value")
                    )
                }

                val sliderRatio = ((audioBoostPercent - 100).coerceIn(0, 100) / 100f)
                GlassSlider(
                    value = sliderRatio,
                    onValueChange = { ratio ->
                        val nextPct = (100 + (ratio.coerceIn(0f, 1f) * 100f).roundToInt()).coerceIn(100, 200)
                        onChangeAudioBoost(nextPct)
                    },
                    accentColor = if (boostActive) LiquidAmber else LiquidAccent,
                    modifier = Modifier.testTag("audio_booster_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(100, 125, 150, 175, 200).forEach { preset ->
                        val selected = audioBoostPercent == preset
                        GlassSurface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onChangeAudioBoost(preset) }
                                .testTag("audio_boost_$preset"),
                            shape = RoundedCornerShape(10.dp),
                            fillColor = if (selected) LiquidAccentSoft else GlassFillMedium,
                            accentHighlight = selected
                        ) {
                            Text(
                                text = "${preset}%",
                                color = if (selected) {
                                    if (preset > 100) LiquidAmber else LiquidTextPrimary
                                } else {
                                    LiquidTextSecondary
                                },
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (tracks.isEmpty()) {
            Text(
                text = "Single default audio track detected.",
                color = LiquidTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tracks) { item ->
                    val isSelected = item.isSelected
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectTrack(item)
                                onDismiss()
                            },
                        shape = RoundedCornerShape(14.dp),
                        fillColor = if (isSelected) LiquidAccentSoft else GlassFillSubtle,
                        accentHighlight = isSelected
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = item.name,
                                    color = LiquidTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = SpaceGroteskFontFamily
                                )
                                Text(
                                    text = "${item.language ?: "Auto"} • ${formatAudioCodecLabel(item.format.sampleMimeType)} • ${formatChannelLayout(item.format.channelCount)}",
                                    color = LiquidTextSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = LiquidAccentBright,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 2. Subtitle Panel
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

    GlassSettingsPanel(
        title = "Subtitles & Customization",
        subtitle = "Style, positioning, sync delay & caption tracks",
        onDismiss = onDismiss
    ) {
        // Sync & Customization Panel
        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            fillColor = GlassFillSubtle
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Sync Delay", color = LiquidTextSecondary, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${subtitleDelayMs}ms",
                            color = LiquidAccentBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                        SmallGlassAction("-50") { onAdjustSubtitleDelay(-50L) }
                        SmallGlassAction("+50") { onAdjustSubtitleDelay(50L) }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Font Size", color = LiquidTextSecondary, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(14, 18, 24, 30).forEach { size ->
                            val active = fontSize == size
                            GlassSurface(
                                modifier = Modifier.clickable { onChangeFontSize(size) },
                                shape = RoundedCornerShape(8.dp),
                                fillColor = if (active) LiquidAccentSoft else GlassFillMedium,
                                accentHighlight = active
                            ) {
                                Text(
                                    text = "${size}sp",
                                    color = LiquidTextPrimary,
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Text Color Customizer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Text Color", color = LiquidTextSecondary, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green").forEach { (hex, label) ->
                            val active = textColor.equals(hex, ignoreCase = true)
                            GlassSurface(
                                modifier = Modifier.clickable { onChangeTextColor(hex) },
                                shape = RoundedCornerShape(8.dp),
                                fillColor = if (active) LiquidAccentSoft else GlassFillMedium,
                                accentHighlight = active
                            ) {
                                Text(
                                    text = label,
                                    color = LiquidTextPrimary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Position Customizer (Where to show)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Position", color = LiquidTextSecondary, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("TOP" to "Top", "CENTER" to "Center", "BOTTOM" to "Bottom").forEach { (pos, label) ->
                            val active = subtitlePosition.equals(pos, ignoreCase = true)
                            GlassSurface(
                                modifier = Modifier.clickable { onChangePosition(pos) },
                                shape = RoundedCornerShape(8.dp),
                                fillColor = if (active) LiquidAccentSoft else GlassFillMedium,
                                accentHighlight = active
                            ) {
                                Text(
                                    text = label,
                                    color = LiquidTextPrimary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Backdrop Style Customizer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Backdrop", color = LiquidTextSecondary, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("#99090B10" to "Glass", "#CC040A12" to "Dark", "#00000000" to "Clear").forEach { (hex, label) ->
                            val active = backgroundColor.equals(hex, ignoreCase = true)
                            GlassSurface(
                                modifier = Modifier.clickable { onChangeBackgroundColor(hex) },
                                shape = RoundedCornerShape(8.dp),
                                fillColor = if (active) LiquidAccentSoft else GlassFillMedium,
                                accentHighlight = active
                            ) {
                                Text(
                                    text = label,
                                    color = LiquidTextPrimary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Edge Style Customizer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Edge Style", color = LiquidTextSecondary, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("OUTLINE" to "Outline", "DROP_SHADOW" to "Shadow", "NONE" to "None").forEach { (edge, label) ->
                            val active = subtitleEdgeType.equals(edge, ignoreCase = true)
                            GlassSurface(
                                modifier = Modifier.clickable { onChangeEdgeType(edge) },
                                shape = RoundedCornerShape(8.dp),
                                fillColor = if (active) LiquidAccentSoft else GlassFillMedium,
                                accentHighlight = active
                            ) {
                                Text(
                                    text = label,
                                    color = LiquidTextPrimary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Bold Subtitle Font Customizer
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = "Bold Font Style", color = LiquidTextSecondary, fontSize = 12.sp)
                    SubtitleFontOption.entries.chunked(2).forEach { rowFonts ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowFonts.forEach { fontOpt ->
                                val active = subtitleFont.equals(fontOpt.id, ignoreCase = true)
                                GlassSurface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onChangeSubtitleFont(fontOpt.id) }
                                        .testTag("sheet_subtitle_font_${fontOpt.id.lowercase()}"),
                                    shape = RoundedCornerShape(9.dp),
                                    fillColor = if (active) LiquidAccentSoft else GlassFillMedium,
                                    accentHighlight = active
                                ) {
                                    Text(
                                        text = fontOpt.label,
                                        color = if (active) LiquidAccentBright else LiquidTextPrimary,
                                        fontSize = 11.sp,
                                        fontFamily = fontOpt.fontFamily,
                                        fontWeight = fontOpt.fontWeight,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .padding(horizontal = 6.dp, vertical = 7.dp)
                                    )
                                }
                            }
                            if (rowFonts.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    // Compact live preview pill inside player sheet
                    val previewOpt = SubtitleFontOption.fromId(subtitleFont)
                    val previewFg = try { Color(android.graphics.Color.parseColor(textColor)) } catch (_: Exception) { Color.White }
                    val previewBg = try { Color(android.graphics.Color.parseColor(backgroundColor)) } catch (_: Exception) { Color(0x99090B10) }
                    val previewShadow = when (subtitleEdgeType) {
                        "DROP_SHADOW" -> Shadow(color = Color.Black.copy(alpha = 0.9f), offset = Offset(3f, 3f), blurRadius = 4f)
                        "NONE" -> null
                        else -> Shadow(color = Color.Black.copy(alpha = 0.95f), offset = Offset(0f, 0f), blurRadius = 6f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF040911))
                            .padding(vertical = 8.dp, horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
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

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassButton(
                text = "Load File",
                icon = Icons.Default.FolderOpen,
                isPrimary = false,
                onClick = { subtitlePicker.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1f)
            )
            GlassButton(
                text = "Load URL",
                icon = Icons.Default.Link,
                isPrimary = false,
                onClick = { showUrlInput = !showUrlInput },
                modifier = Modifier.weight(1f)
            )
        }

        if (showUrlInput) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassSurface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    fillColor = GlassFillSubtle
                ) {
                    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                        if (subtitleUrl.isEmpty()) {
                            Text("https://example.com/subs.vtt", color = LiquidTextMuted, fontSize = 12.sp)
                        }
                        BasicTextField(
                            value = subtitleUrl,
                            onValueChange = { subtitleUrl = it },
                            textStyle = TextStyle(color = LiquidTextPrimary, fontSize = 12.sp),
                            cursorBrush = SolidColor(LiquidAccent),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                GlassButton(
                    text = "Apply",
                    onClick = {
                        if (subtitleUrl.isNotBlank()) {
                            onLoadUrlSubtitle(subtitleUrl.trim())
                            onDismiss()
                        }
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val noneSelected = tracks.none { it.isSelected }
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    onSelectTrack(null)
                    onDismiss()
                },
            shape = RoundedCornerShape(14.dp),
            fillColor = if (noneSelected) LiquidAccentSoft else GlassFillSubtle,
            accentHighlight = noneSelected
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Subtitles Off",
                    color = LiquidTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = SpaceGroteskFontFamily
                )
                if (noneSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = LiquidAccentBright,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (tracks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tracks) { item ->
                    val isSelected = item.isSelected
                    GlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectTrack(item)
                                onDismiss()
                            },
                        shape = RoundedCornerShape(14.dp),
                        fillColor = if (isSelected) LiquidAccentSoft else GlassFillSubtle,
                        accentHighlight = isSelected
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = item.name,
                                    color = LiquidTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Language: ${item.language ?: "Auto"}",
                                    color = LiquidTextSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = LiquidAccentBright,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 3. Quality & Resolution Panel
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
    GlassSettingsPanel(
        title = "Stream Quality & Buffer",
        subtitle = "Adaptive resolution and anti-buffering profile",
        onDismiss = onDismiss
    ) {
        Text(
            text = "Network Anti-Buffer Mode",
            color = LiquidAccentBright,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StreamBufferMode.entries.forEach { mode ->
                val active = streamBufferMode == mode
                GlassSurface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectBufferMode(mode) }
                        .testTag("sheet_buffer_${mode.name.lowercase()}"),
                    shape = RoundedCornerShape(12.dp),
                    fillColor = if (active) LiquidAccentSoft else GlassFillSubtle,
                    accentHighlight = active
                ) {
                    Text(
                        text = mode.shortLabel,
                        color = if (active) LiquidAccentBright else LiquidTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = JetBrainsMonoFontFamily,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 6.dp, vertical = 9.dp)
                    )
                }
            }
        }
        Text(
            text = streamBufferMode.description,
            color = LiquidTextSecondary,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 5.dp, bottom = 12.dp)
        )

        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    onSelectQuality(null)
                    onDismiss()
                },
            shape = RoundedCornerShape(14.dp),
            fillColor = if (isAutoQuality) LiquidAccentSoft else GlassFillSubtle,
            accentHighlight = isAutoQuality
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Auto (Adaptive Bitrate)",
                        color = LiquidTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = SpaceGroteskFontFamily
                    )
                    Text(
                        text = "Matches bandwidth automatically",
                        color = LiquidTextSecondary,
                        fontSize = 11.sp
                    )
                }
                if (isAutoQuality) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = LiquidAccentBright,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 240.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tracks) { item ->
                val isSelected = !isAutoQuality && item.isSelected
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSelectQuality(item)
                            onDismiss()
                        },
                    shape = RoundedCornerShape(14.dp),
                    fillColor = if (isSelected) LiquidAccentSoft else GlassFillSubtle,
                    accentHighlight = isSelected
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "${item.height}p (${item.width}x${item.height})",
                                color = LiquidTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (item.bitrate > 0) {
                                Text(
                                    text = "${item.bitrate / 1000} kbps",
                                    color = LiquidTextSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = LiquidAccentBright,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 4. Speed Panel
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

    GlassSettingsPanel(
        title = "Playback Speed",
        subtitle = "Adjust playback rate and long-press hold speed",
        onDismiss = onDismiss
    ) {
        Text(
            text = "Hold-to-Speed Gesture",
            color = LiquidTextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(1.5f, 2.0f, 3.0f).forEach { speed ->
                val active = tempSpeedSetting == speed
                GlassSurface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectTempSpeedSetting(speed) },
                    shape = RoundedCornerShape(12.dp),
                    fillColor = if (active) LiquidAccentSoft else GlassFillSubtle,
                    accentHighlight = active
                ) {
                    Text(
                        text = "${speed}x Hold",
                        color = LiquidTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(vertical = 10.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Playback Rate",
            color = LiquidTextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            speeds.chunked(5).forEach { rowSpeeds ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowSpeeds.forEach { speed ->
                        val active = currentSpeed == speed
                        GlassSurface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    onSelectSpeed(speed)
                                    onDismiss()
                                },
                            shape = RoundedCornerShape(12.dp),
                            fillColor = if (active) LiquidAccentSoft else GlassFillSubtle,
                            accentHighlight = active
                        ) {
                            Text(
                                text = "${speed}x",
                                color = LiquidTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(vertical = 11.dp)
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
    GlassSettingsPanel(
        title = "Display & Aspect Ratio",
        subtitle = "Adjust video fit, notch display, and screen rotation",
        onDismiss = onDismiss
    ) {
        // Notch Display Option
        Text(
            text = "Notch Display",
            color = LiquidAccentBright,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onToggleVideoUnderNotch(true) },
                shape = RoundedCornerShape(14.dp),
                fillColor = if (videoUnderNotch) LiquidAccentSoft else GlassFillSubtle,
                accentHighlight = videoUnderNotch
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Smartphone,
                        contentDescription = null,
                        tint = if (videoUnderNotch) LiquidAccentBright else LiquidTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Video Under Notch",
                        color = LiquidTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (videoUnderNotch) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = SpaceGroteskFontFamily
                    )
                }
            }

            GlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onToggleVideoUnderNotch(false) },
                shape = RoundedCornerShape(14.dp),
                fillColor = if (!videoUnderNotch) LiquidAccentSoft else GlassFillSubtle,
                accentHighlight = !videoUnderNotch
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AspectRatio,
                        contentDescription = null,
                        tint = if (!videoUnderNotch) LiquidAccentBright else LiquidTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Safe Below Notch",
                        color = LiquidTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (!videoUnderNotch) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = SpaceGroteskFontFamily
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Aspect Ratio Grid: Best Fit, Fit Screen, Fill, 16:9, 4:3, Center
        Text(
            text = "Aspect Ratio",
            color = LiquidAccentBright,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AspectRatioMode.entries.chunked(3).forEach { rowModes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowModes.forEach { mode ->
                        val active = currentAspectRatio == mode
                        GlassSurface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    onSelectAspectRatio(mode)
                                    onDismiss()
                                },
                            shape = RoundedCornerShape(12.dp),
                            fillColor = if (active) LiquidAccentSoft else GlassFillSubtle,
                            accentHighlight = active
                        ) {
                            Text(
                                text = mode.label,
                                color = if (active) LiquidTextPrimary else LiquidTextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = SpaceGroteskFontFamily,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Screen Rotation & Rotate Lock
        Text(
            text = "Screen Orientation",
            color = LiquidAccentBright,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassButton(
                text = "Screen Rotate",
                icon = Icons.Default.ScreenRotation,
                isPrimary = false,
                onClick = { onRotateScreen() },
                modifier = Modifier.weight(1f)
            )
            GlassButton(
                text = if (isRotationLocked) "Rotate Locked" else "Rotate Lock",
                icon = Icons.Default.ScreenLockRotation,
                isPrimary = isRotationLocked,
                onClick = { onToggleRotationLock() },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// ==========================================
// 6. Floating Glass Settings & Tools Panel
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

    GlassSettingsPanel(
        title = "Playback Tools & Info",
        subtitle = "Display, night mode, audio mode, screenshot & stream telemetry",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Quick Feature Toggles
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick Modes & Capture",
                    color = LiquidAccentBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ToolToggleTile(
                        label = if (state.isNightMode) "Night: On" else "Night Mode",
                        icon = Icons.Default.Bedtime,
                        active = state.isNightMode,
                        onClick = {
                            onToggleNightMode()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ToolToggleTile(
                        label = if (state.isAudioOnlyMode) "Video Mode" else "Play as Audio",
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
                    ToolToggleTile(
                        label = "Screenshot",
                        icon = Icons.Default.CameraAlt,
                        active = false,
                        onClick = {
                            onDismiss()
                            onTakeScreenshot()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ToolToggleTile(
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
                    ToolToggleTile(
                        label = "Screen Rotate",
                        icon = Icons.Default.ScreenRotation,
                        active = false,
                        onClick = onRotateScreen,
                        modifier = Modifier.weight(1f)
                    )
                    ToolToggleTile(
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
                    ToolToggleTile(
                        label = "Audio Booster • ${state.audioBoostPercent}%",
                        icon = Icons.Default.GraphicEq,
                        active = state.audioBoostPercent > 100,
                        onClick = {
                            onDismiss()
                            onOpenAudioSheet()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ToolToggleTile(
                        label = "Fit & Ratio • ${state.aspectRatio.shortLabel}",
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

            // A-B Repeat
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "A-B Repeat Loop",
                    color = LiquidAccentBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassButton(
                        text = state.abRepeat.pointA?.let { "A: ${formatDuration(it)}" } ?: "Set A",
                        isPrimary = false,
                        onClick = onSetPointA,
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = state.abRepeat.pointB?.let { "B: ${formatDuration(it)}" } ?: "Set B",
                        isPrimary = false,
                        onClick = onSetPointB,
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = "Clear",
                        isPrimary = false,
                        onClick = onClearABRepeat,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Sleep Timer
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Sleep Timer",
                    color = LiquidAccentBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "Off", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "60m").forEach { (min, label) ->
                        GlassSurface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    onSetSleepTimer(min)
                                    onDismiss()
                                },
                            shape = RoundedCornerShape(12.dp),
                            fillColor = GlassFillSubtle
                        ) {
                            Text(
                                text = label,
                                color = LiquidTextPrimary,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Jump to Timestamp
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Jump to Timestamp (MM:SS)",
                    color = LiquidAccentBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassSurface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        fillColor = GlassFillSubtle
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            if (jumpInput.isEmpty()) {
                                Text("05:30", color = LiquidTextMuted, fontSize = 13.sp)
                            }
                            BasicTextField(
                                value = jumpInput,
                                onValueChange = { jumpInput = it },
                                textStyle = TextStyle(
                                    color = LiquidTextPrimary,
                                    fontSize = 13.sp,
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                cursorBrush = SolidColor(LiquidAccent),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    GlassButton(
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

            // Playback & Stream Statistics
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Playback Information",
                    color = LiquidAccentBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    fillColor = GlassFillSubtle
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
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
}

@Composable
private fun SmallGlassAction(label: String, onClick: () -> Unit) {
    GlassSurface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        fillColor = GlassFillMedium
    ) {
        Text(
            text = label,
            color = LiquidTextPrimary,
            fontSize = 11.sp,
            fontFamily = JetBrainsMonoFontFamily,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun ToolToggleTile(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        fillColor = if (active) LiquidAccentSoft else GlassFillSubtle,
        accentHighlight = active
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
                tint = if (active) LiquidAccentBright else LiquidTextSecondary,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = label,
                color = if (active) LiquidTextPrimary else LiquidTextSecondary,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                fontFamily = SpaceGroteskFontFamily,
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
        Text(text = label, color = LiquidTextSecondary, fontSize = 12.sp)
        Text(
            text = value,
            color = LiquidTextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily
        )
    }
}
