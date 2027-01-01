package com.prismplay.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.data.preferences.PipSubtitleStyle
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.player.PipPlaybackProgressIndicator
import com.prismplay.player.PipSubtitleOverlayHost
import com.prismplay.player.SubtitleStyledText
import com.prismplay.player.parseSubtitleColor
import com.prismplay.player.parseSubtitleColorWithOpacity
import com.prismplay.player.resolveSubtitleEdgeShadow
import com.prismplay.player.shouldReinforceSubtitleBoldStroke
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismChip
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.theme.SubtitleFontOption

@Composable
fun MainSubtitleSettingsScreen(
    settings: PlayerSettings,
    onUpdateFont: (String) -> Unit,
    onUpdateFontSize: (Int) -> Unit,
    onUpdateFontWeight: (String) -> Unit,
    onUpdateTextColor: (String) -> Unit,
    onUpdateBackgroundColor: (String) -> Unit,
    onUpdateBackgroundOpacity: (Int) -> Unit,
    onUpdateEdgeType: (String) -> Unit,
    onUpdatePosition: (String) -> Unit,
    onResetDefaults: () -> Unit,
    onBack: () -> Unit
) {
    val colors = PrismTheme.colors
    var stagedSubtitleFontId by remember(settings.subtitleFont) {
        mutableStateOf(settings.subtitleFont)
    }
    var selectedMainFontCategory by remember { mutableStateOf("All") }
    val fontCategories = remember {
        listOf("All", "Bold", "Sans", "Rounded", "Serif", "Cinema", "Mono")
    }
    val displayedMainFonts = remember(selectedMainFontCategory) {
        if (selectedMainFontCategory == "All") SubtitleFontOption.entries
        else SubtitleFontOption.entries.filter { it.category == selectedMainFontCategory }
    }
    val appliedFont = SubtitleFontOption.fromId(settings.subtitleFont)
    val previewFont = SubtitleFontOption.fromId(stagedSubtitleFontId)
    val isPendingMainFontApply = !stagedSubtitleFontId.equals(settings.subtitleFont, ignoreCase = true)

    val weightOverride = settings.effectiveMainSubtitleFontWeight()
    val effectivePreviewWeight = weightOverride ?: previewFont.fontWeight
    val previewFg = parseSubtitleColor(settings.subtitleTextColor, Color.White)
    val previewBg = parseSubtitleColorWithOpacity(
        hex = settings.subtitleBackgroundColor,
        opacityPercent = settings.effectiveMainBackgroundOpacityPercent(),
        fallback = Color(0x80000000)
    )
    val previewShadow = resolveSubtitleEdgeShadow(settings.subtitleEdgeType)
    val sliderOpacity = settings.resolvedMainBackgroundOpacitySliderValue()
    val weightSummary = when {
        settings.subtitleFontWeight.equals("BOLD", ignoreCase = true) -> "Bold"
        settings.subtitleFontWeight.equals("NORMAL", ignoreCase = true) -> "Normal"
        else -> "Font Default"
    }

    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PrismTopBar(
            title = "Main Player Subtitles",
            subtitle = "${appliedFont.label} · ${settings.subtitleFontSize}sp · $weightSummary",
            applyStatusBarPadding = false,
            horizontalPadding = 0.dp,
            titleStyle = MaterialTheme.typography.titleLarge,
            titleMaxLines = 2,
            subtitleMaxLines = 2,
            leading = {
                PrismIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Settings",
                    onClick = onBack,
                    modifier = Modifier.testTag("main_subtitle_back_button")
                )
            },
            actions = {
                PrismChip(
                    label = "Reset",
                    selected = false,
                    onClick = {
                        stagedSubtitleFontId = PlayerSettings().subtitleFont
                        onResetDefaults()
                    },
                    modifier = Modifier.testTag("settings_main_subtitle_reset")
                )
            }
        )

        // Live Main Player Subtitle Preview Card (pinned so font/style changes are seen immediately)
        SubtitleSectionCard(title = "Live Player Preview") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_subtitles),
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Portrait & Fullscreen Preview",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    PrismBadge(
                        text = if (isPendingMainFontApply) {
                            "Previewing: ${previewFont.label}"
                        } else {
                            "Applied: ${previewFont.label}"
                        },
                        color = if (isPendingMainFontApply) colors.warning else colors.accent,
                        containerColor = if (isPendingMainFontApply) colors.warningSoft else colors.accentSoft
                    )
                }

                val previewAlign = when {
                    settings.subtitlePosition.equals("TOP", ignoreCase = true) -> Alignment.TopCenter
                    settings.subtitlePosition.equals("CENTER", ignoreCase = true) -> Alignment.Center
                    else -> Alignment.BottomCenter
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PlayerPalette.background)
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = previewAlign
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(previewBg)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        SubtitleStyledText(
                            text = AnnotatedString("Subtitles look crisp and legible 123"),
                            color = previewFg,
                            fontSizeSp = settings.subtitleFontSize.coerceIn(13, 24).toFloat(),
                            lineHeightSp = settings.subtitleFontSize.coerceIn(13, 24) * 1.32f,
                            fontOption = previewFont,
                            fontWeight = effectivePreviewWeight,
                            textAlign = TextAlign.Center,
                            textShadow = previewShadow,
                            reinforceBoldStroke = shouldReinforceSubtitleBoldStroke(
                                fontOption = previewFont,
                                effectiveFontWeight = effectivePreviewWeight,
                                fontWeightOverride = weightOverride
                            ),
                            boldStrokeTag = "settings_main_subtitle_bold_stroke",
                            modifier = Modifier.testTag("settings_subtitle_preview_text")
                        )
                    }
                }

                if (isPendingMainFontApply) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrismButton(
                            text = "Apply ${previewFont.label}",
                            onClick = { onUpdateFont(stagedSubtitleFontId) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_apply_subtitle_font")
                        )
                        PrismButton(
                            text = "Cancel",
                            style = PrismButtonStyle.TONAL,
                            onClick = { stagedSubtitleFontId = settings.subtitleFont },
                            modifier = Modifier.testTag("settings_cancel_subtitle_font")
                        )
                    }
                }
            }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("main_subtitle_settings_screen"),
            contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        // Styling Options
        item {
            SubtitleSectionCard(title = "Typography & Appearance") {
                SubtitleOptionChipRow(
                    label = "Font Weight",
                    options = listOf("DEFAULT" to "Font Default", "NORMAL" to "Normal", "BOLD" to "Bold"),
                    selected = listOf("DEFAULT" to "Font Default", "NORMAL" to "Normal", "BOLD" to "Bold")
                        .firstOrNull { it.first.equals(settings.subtitleFontWeight, ignoreCase = true) }
                        ?: ("DEFAULT" to "Font Default"),
                    labelOf = { it.second },
                    onSelect = { onUpdateFontWeight(it.first) },
                    tagPrefix = "settings_main_weight",
                    tagValueOf = { it.first.lowercase() },
                    useMonospace = false
                )

                SubtitleOptionChipRow(
                    label = "Text Size",
                    options = listOf(14, 18, 22, 28),
                    selected = settings.subtitleFontSize,
                    labelOf = { "${it}sp" },
                    onSelect = onUpdateFontSize,
                    tagPrefix = "settings_main_size",
                    tagValueOf = { it.toString() }
                )

                SubtitleOptionChipRow(
                    label = "Text Color",
                    options = listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green"),
                    selected = listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green")
                        .firstOrNull { it.first.equals(settings.subtitleTextColor, ignoreCase = true) }
                        ?: ("#FFFFFF" to "White"),
                    labelOf = { it.second },
                    onSelect = { onUpdateTextColor(it.first) },
                    useMonospace = false
                )

                SubtitleOptionChipRow(
                    label = "Backdrop Color",
                    options = listOf("#80000000" to "Soft", "#CC040A12" to "Solid", "#1E293B" to "Slate", "#00000000" to "Clear"),
                    selected = listOf("#80000000" to "Soft", "#CC040A12" to "Solid", "#1E293B" to "Slate", "#00000000" to "Clear")
                        .firstOrNull { it.first.equals(settings.subtitleBackgroundColor, ignoreCase = true) }
                        ?: ("#80000000" to "Soft"),
                    labelOf = { it.second },
                    onSelect = { onUpdateBackgroundColor(it.first) },
                    useMonospace = false
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Background Opacity",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "${sliderOpacity}%",
                            color = colors.accent,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMonoFontFamily,
                            modifier = Modifier.testTag("settings_main_opacity_value")
                        )
                    }
                    Slider(
                        value = sliderOpacity.toFloat(),
                        onValueChange = { onUpdateBackgroundOpacity(it.toInt().coerceIn(0, 100)) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = colors.accent,
                            activeTrackColor = colors.accent,
                            inactiveTrackColor = colors.surfaceElevated
                        ),
                        modifier = Modifier.testTag("settings_main_opacity_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0, 50, 80, 100).forEach { pct ->
                            PrismChip(
                                label = "$pct%",
                                selected = sliderOpacity == pct,
                                onClick = { onUpdateBackgroundOpacity(pct) },
                                useMonospace = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_main_opacity_$pct")
                            )
                        }
                    }
                }

                SubtitleOptionChipRow(
                    label = "Edge Style",
                    options = listOf("OUTLINE" to "Outline", "DROP_SHADOW" to "Shadow", "NONE" to "None"),
                    selected = listOf("OUTLINE" to "Outline", "DROP_SHADOW" to "Shadow", "NONE" to "None")
                        .firstOrNull { it.first.equals(settings.subtitleEdgeType, ignoreCase = true) }
                        ?: ("OUTLINE" to "Outline"),
                    labelOf = { it.second },
                    onSelect = { onUpdateEdgeType(it.first) },
                    useMonospace = false
                )

                SubtitleOptionChipRow(
                    label = "Position",
                    options = listOf("TOP" to "Top", "CENTER" to "Center", "BOTTOM" to "Bottom"),
                    selected = listOf("TOP" to "Top", "CENTER" to "Center", "BOTTOM" to "Bottom")
                        .firstOrNull { it.first.equals(settings.subtitlePosition, ignoreCase = true) }
                        ?: ("BOTTOM" to "Bottom"),
                    labelOf = { it.second },
                    onSelect = { onUpdatePosition(it.first) },
                    useMonospace = false
                )
            }
        }

        // Expanded Font Library with Previews
        item {
            SubtitleSectionCard(title = "Subtitle Font Family (${SubtitleFontOption.entries.size} Fonts)") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    fontCategories.forEach { cat ->
                        PrismChip(
                            label = cat,
                            selected = selectedMainFontCategory == cat,
                            onClick = { selectedMainFontCategory = cat },
                            modifier = Modifier.testTag("settings_main_font_category_${cat.lowercase()}")
                        )
                    }
                }

                displayedMainFonts.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { fontOpt ->
                            val isApplied = settings.subtitleFont.equals(fontOpt.id, ignoreCase = true)
                            val isPreviewed = stagedSubtitleFontId.equals(fontOpt.id, ignoreCase = true)
                            val tileWeight = weightOverride ?: fontOpt.fontWeight
                            SubtitleFontPickerTile(
                                fontOption = fontOpt,
                                renderWeight = tileWeight,
                                reinforceBoldStroke = shouldReinforceSubtitleBoldStroke(
                                    fontOption = fontOpt,
                                    effectiveFontWeight = tileWeight,
                                    fontWeightOverride = weightOverride
                                ),
                                isApplied = isApplied,
                                isPreviewed = isPreviewed,
                                onClick = { stagedSubtitleFontId = fontOpt.id },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_subtitle_font_${fontOpt.id.lowercase()}")
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
fun PipSubtitleSettingsScreen(
    settings: PlayerSettings,
    onUpdateFont: (String) -> Unit,
    onUpdateFontSize: (Int) -> Unit,
    onUpdateTextColor: (String) -> Unit,
    onUpdateBackgroundColor: (String) -> Unit,
    onUpdateBackgroundOpacity: (Int) -> Unit,
    onUpdateEdgeType: (String) -> Unit,
    onUpdatePosition: (String) -> Unit,
    onUpdateFontWeight: (String) -> Unit,
    onResetDefaults: () -> Unit,
    onBack: () -> Unit
) {
    val colors = PrismTheme.colors
    var stagedPipFontId by remember(settings.pipSubtitleFont) {
        mutableStateOf(settings.pipSubtitleFont)
    }
    var selectedPipCategory by remember { mutableStateOf("All") }
    val fontCategories = remember {
        listOf("All", "Bold", "Sans", "Rounded", "Serif", "Cinema", "Mono")
    }
    val displayedFonts = remember(selectedPipCategory) {
        if (selectedPipCategory == "All") SubtitleFontOption.entries
        else SubtitleFontOption.entries.filter { it.category == selectedPipCategory }
    }
    val previewPipStyle = settings.toPipSubtitleStyle().copy(subtitleFontId = stagedPipFontId)
    val appliedFontOpt = SubtitleFontOption.fromId(settings.pipSubtitleFont)
    val previewFontOpt = SubtitleFontOption.fromId(stagedPipFontId)
    val isPendingPipFontApply = !stagedPipFontId.equals(settings.pipSubtitleFont, ignoreCase = true)
    val activeWeightLabel = if (previewPipStyle.isBoldWeight) "Bold" else "Normal"

    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PrismTopBar(
            title = "PiP Subtitles",
            subtitle = "${appliedFontOpt.label} · ${settings.pipSubtitleFontSize}sp · $activeWeightLabel",
            applyStatusBarPadding = false,
            horizontalPadding = 0.dp,
            titleStyle = MaterialTheme.typography.titleLarge,
            titleMaxLines = 2,
            subtitleMaxLines = 2,
            leading = {
                PrismIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Settings",
                    onClick = onBack,
                    modifier = Modifier.testTag("pip_subtitle_back_button")
                )
            },
            actions = {
                PrismChip(
                    label = "Reset",
                    selected = false,
                    onClick = {
                        stagedPipFontId = PipSubtitleStyle.DEFAULT.subtitleFontId
                        onResetDefaults()
                    },
                    modifier = Modifier.testTag("settings_pip_subtitle_reset")
                )
            }
        )

        // Independent Live Mini PiP Window Preview (pinned so font & weight updates are seen immediately)
        SubtitleSectionCard(
            title = "Live PiP Preview",
            modifier = Modifier.testTag("settings_pip_subtitle_section")
        ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_picture_in_picture_alt),
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Independent from main subtitles",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    PrismBadge(
                        text = if (isPendingPipFontApply) {
                            "Previewing: ${previewFontOpt.label}"
                        } else {
                            "Weight: $activeWeightLabel"
                        },
                        color = if (isPendingPipFontApply) colors.warning else colors.accent,
                        containerColor = if (isPendingPipFontApply) colors.warningSoft else colors.accentSoft
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(248.dp)
                            .height(138.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.background)
                            .border(1.5.dp, colors.accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .testTag("settings_pip_subtitle_preview_box")
                    ) {
                        Text(
                            text = if (isPendingPipFontApply) "PiP PREVIEW (${previewFontOpt.label})" else "PiP WINDOW",
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                        PipSubtitleOverlayHost(
                            text = "Compact Picture-in-Picture caption",
                            pipStyle = previewPipStyle
                        )
                        PipPlaybackProgressIndicator(
                            positionMs = 42_000L,
                            durationMs = 100_000L,
                            isPlaying = true,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                        )
                    }
                }

                if (isPendingPipFontApply) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrismButton(
                            text = "Apply ${previewFontOpt.label}",
                            onClick = { onUpdateFont(stagedPipFontId) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_pip_apply_subtitle_font")
                        )
                        PrismButton(
                            text = "Cancel",
                            style = PrismButtonStyle.TONAL,
                            onClick = { stagedPipFontId = settings.pipSubtitleFont },
                            modifier = Modifier.testTag("settings_pip_cancel_subtitle_font")
                        )
                    }
                }
            }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("pip_subtitle_settings_screen"),
            contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        // PiP Styling Options
        item {
            SubtitleSectionCard(title = "PiP Style & Weight") {
                SubtitleOptionChipRow(
                    label = "PiP Font Weight",
                    options = listOf("NORMAL" to "Normal", "BOLD" to "Bold"),
                    selected = listOf("NORMAL" to "Normal", "BOLD" to "Bold")
                        .firstOrNull { it.first.equals(settings.pipSubtitleFontWeight, ignoreCase = true) }
                        ?: ("NORMAL" to "Normal"),
                    labelOf = { it.second },
                    onSelect = { onUpdateFontWeight(it.first) },
                    tagPrefix = "settings_pip_weight",
                    tagValueOf = { it.first.lowercase() },
                    useMonospace = false
                )

                SubtitleOptionChipRow(
                    label = "PiP Text Size",
                    options = listOf(9, 11, 13, 15, 17),
                    selected = settings.pipSubtitleFontSize,
                    labelOf = { "${it}sp" },
                    onSelect = onUpdateFontSize,
                    tagPrefix = "settings_pip_size",
                    tagValueOf = { it.toString() }
                )

                SubtitleOptionChipRow(
                    label = "PiP Text Color",
                    options = listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green"),
                    selected = listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green")
                        .firstOrNull { it.first.equals(settings.pipSubtitleTextColor, ignoreCase = true) }
                        ?: ("#FFFFFF" to "White"),
                    labelOf = { it.second },
                    onSelect = { onUpdateTextColor(it.first) },
                    useMonospace = false
                )

                SubtitleOptionChipRow(
                    label = "PiP Background",
                    options = listOf("#000000" to "Black", "#040A12" to "Obsidian", "#1E293B" to "Slate", "#14532D" to "Forest"),
                    selected = listOf("#000000" to "Black", "#040A12" to "Obsidian", "#1E293B" to "Slate", "#14532D" to "Forest")
                        .firstOrNull { it.first.equals(settings.pipSubtitleBackgroundColor, ignoreCase = true) }
                        ?: ("#000000" to "Black"),
                    labelOf = { it.second },
                    onSelect = { onUpdateBackgroundColor(it.first) },
                    useMonospace = false
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "PiP Background Opacity",
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "${settings.pipSubtitleBackgroundOpacity}%",
                            color = colors.accent,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMonoFontFamily,
                            modifier = Modifier.testTag("settings_pip_opacity_value")
                        )
                    }
                    Slider(
                        value = settings.pipSubtitleBackgroundOpacity.toFloat(),
                        onValueChange = { onUpdateBackgroundOpacity(it.toInt().coerceIn(0, 100)) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = colors.accent,
                            activeTrackColor = colors.accent,
                            inactiveTrackColor = colors.surfaceElevated
                        ),
                        modifier = Modifier.testTag("settings_pip_opacity_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0, 50, 80, 100).forEach { pct ->
                            PrismChip(
                                label = "$pct%",
                                selected = settings.pipSubtitleBackgroundOpacity == pct,
                                onClick = { onUpdateBackgroundOpacity(pct) },
                                useMonospace = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_pip_opacity_$pct")
                            )
                        }
                    }
                }

                SubtitleOptionChipRow(
                    label = "PiP Outline / Shadow",
                    options = listOf("NONE" to "None", "OUTLINE" to "Outline", "DROP_SHADOW" to "Shadow"),
                    selected = listOf("NONE" to "None", "OUTLINE" to "Outline", "DROP_SHADOW" to "Shadow")
                        .firstOrNull { it.first.equals(settings.pipSubtitleEdgeType, ignoreCase = true) }
                        ?: ("NONE" to "None"),
                    labelOf = { it.second },
                    onSelect = { onUpdateEdgeType(it.first) },
                    useMonospace = false
                )

                SubtitleOptionChipRow(
                    label = "PiP Position",
                    options = listOf("BOTTOM" to "Bottom", "CENTER" to "Center", "TOP" to "Top"),
                    selected = listOf("BOTTOM" to "Bottom", "CENTER" to "Center", "TOP" to "Top")
                        .firstOrNull { it.first.equals(settings.pipSubtitlePosition, ignoreCase = true) }
                        ?: ("BOTTOM" to "Bottom"),
                    labelOf = { it.second },
                    onSelect = { onUpdatePosition(it.first) },
                    useMonospace = false
                )
            }
        }

        // PiP Font Family Picker with Live Weight Previews
        item {
            SubtitleSectionCard(title = "PiP Font Family (${SubtitleFontOption.entries.size} Fonts)") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    fontCategories.forEach { cat ->
                        PrismChip(
                            label = cat,
                            selected = selectedPipCategory == cat,
                            onClick = { selectedPipCategory = cat },
                            modifier = Modifier.testTag("settings_pip_font_category_${cat.lowercase()}")
                        )
                    }
                }

                val pipRenderWeight = previewPipStyle.effectiveComposeFontWeight()
                val pipOverrideWeight = previewPipStyle.effectiveComposeFontWeight()
                displayedFonts.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { fontOpt ->
                            val isApplied = settings.pipSubtitleFont.equals(fontOpt.id, ignoreCase = true)
                            val isPreviewed = stagedPipFontId.equals(fontOpt.id, ignoreCase = true)
                            SubtitleFontPickerTile(
                                fontOption = fontOpt,
                                renderWeight = pipRenderWeight,
                                reinforceBoldStroke = shouldReinforceSubtitleBoldStroke(
                                    fontOption = fontOpt,
                                    effectiveFontWeight = pipRenderWeight,
                                    fontWeightOverride = pipOverrideWeight
                                ),
                                isApplied = isApplied,
                                isPreviewed = isPreviewed,
                                onClick = { stagedPipFontId = fontOpt.id },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_pip_subtitle_font_${fontOpt.id.lowercase()}")
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SubtitleSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = PrismTheme.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title.uppercase(),
            color = colors.textMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        PrismCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content
            )
        }
    }
}

@Composable
private fun <T> SubtitleOptionChipRow(
    label: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    tagPrefix: String? = null,
    tagValueOf: ((T) -> String)? = null,
    useMonospace: Boolean = true
) {
    val colors = PrismTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleSmall
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                val chipMod = if (tagPrefix != null && tagValueOf != null) {
                    Modifier
                        .weight(1f)
                        .testTag("${tagPrefix}_${tagValueOf(option)}")
                } else {
                    Modifier.weight(1f)
                }
                PrismChip(
                    label = labelOf(option),
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    useMonospace = useMonospace,
                    modifier = chipMod
                )
            }
        }
    }
}

@Composable
private fun SubtitleFontPickerTile(
    fontOption: SubtitleFontOption,
    renderWeight: FontWeight,
    reinforceBoldStroke: Boolean,
    isApplied: Boolean,
    isPreviewed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    PrismCard(
        modifier = modifier,
        shape = RoundedCornerShape(11.dp),
        containerColor = when {
            isApplied -> colors.accentSoft
            isPreviewed -> colors.warningSoft
            else -> colors.surfaceSubtle
        },
        borderColor = when {
            isApplied -> colors.accent
            isPreviewed -> colors.warning
            else -> colors.borderSubtle
        },
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SubtitleStyledText(
                    text = AnnotatedString(fontOption.label),
                    color = when {
                        isApplied -> colors.accent
                        isPreviewed -> colors.warning
                        else -> colors.textPrimary
                    },
                    fontSizeSp = 12f,
                    lineHeightSp = 15f,
                    fontOption = fontOption,
                    fontWeight = renderWeight,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    reinforceBoldStroke = reinforceBoldStroke,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = fontOption.category,
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1
                )
            }
            SubtitleStyledText(
                text = AnnotatedString("Aa Bb 123"),
                color = colors.textSecondary,
                fontSizeSp = 11f,
                lineHeightSp = 14f,
                fontOption = fontOption,
                fontWeight = renderWeight,
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                reinforceBoldStroke = reinforceBoldStroke
            )
        }
    }
}
