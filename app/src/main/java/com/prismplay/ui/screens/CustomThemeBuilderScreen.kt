package com.prismplay.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.SwipeScreenStyle
import com.prismplay.ui.components.LocalThemeRevealController
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismChip
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.components.captureThemeRevealOrigin
import com.prismplay.ui.components.prismElasticOverscroll
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.theme.PrismVisualStyle

@Composable
fun CustomThemeBuilderScreen(
    selectedTheme: PrismColorTheme,
    selectedVisualStyle: PrismVisualStyle,
    settings: PlayerSettings,
    onSelectTheme: (PrismColorTheme) -> Unit,
    onUpdateSettings: (PlayerSettings) -> Unit,
    onBack: () -> Unit,
    onSelectSwipeScreenStyle: (SwipeScreenStyle) -> Unit = {}
) {
    BackHandler { onBack() }

    val colors = PrismTheme.colors
    val revealController = LocalThemeRevealController.current
    var selectedPresetId by rememberSaveable { mutableStateOf(selectedTheme.id) }

    val presets = listOf(
        PrismColorTheme.PrismPlayBrand,
        PrismColorTheme.AmoledMidnight,
        PrismColorTheme.Dracula,
        PrismColorTheme.Nord,
        PrismColorTheme.TokyoNight,
        PrismColorTheme.CatppuccinMocha,
        PrismColorTheme.MinimalWhite,
        PrismColorTheme.ClassicDark,
        PrismColorTheme.HighContrast
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val isWide = maxWidth >= 700.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .prismElasticOverscroll()
                .testTag("custom_theme_builder_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                PrismTopBar(
                    title = "Theme Studio & Builder",
                    subtitle = "Dynamic live color preview & swipe navigation tuning",
                    applyStatusBarPadding = false,
                    horizontalPadding = 0.dp,
                    titleStyle = MaterialTheme.typography.titleLarge,
                    titleMaxLines = 2,
                    subtitleMaxLines = 2,
                    leading = {
                        PrismIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            onClick = onBack,
                            modifier = Modifier.testTag("theme_builder_back_button")
                        )
                    }
                )
            }

            // Live Preview Component Stage
            item {
                PrismCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("theme_live_preview_stage"),
                    shape = RoundedCornerShape(20.dp),
                    containerColor = colors.surfaceContainer,
                    borderColor = colors.accent.copy(alpha = 0.4f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Live Component Preview",
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            PrismBadge(text = "LIVE")
                        }

                        // Mock UI Stage elements showing active theme colors
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.background)
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "PrismPlay Player Card",
                                        color = colors.textPrimary,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Adaptive 4K Streaming Active",
                                        color = colors.textSecondary,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                PrismBadge(text = "4K HDR")
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PrismButton(
                                    text = "Primary Action",
                                    onClick = {},
                                    style = PrismButtonStyle.PRIMARY,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("preview_btn_primary")
                                )
                                PrismButton(
                                    text = "Secondary",
                                    onClick = {},
                                    style = PrismButtonStyle.OUTLINED,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("preview_btn_secondary")
                                )
                            }
                        }
                    }
                }
            }

            // Quick Preset Themes
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Preset Color Palettes",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Tap any preset to apply instantly across the app",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            item {
                val chunkedPresets = presets.chunked(if (isWide) 4 else 2)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    chunkedPresets.forEach { rowThemes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowThemes.forEach { theme ->
                                val isSelected = selectedTheme.id == theme.id
                                PrismCard(
                                    modifier = Modifier
                                        .weight(1f)
                                        .captureThemeRevealOrigin(revealController)
                                        .testTag("theme_preset_${theme.id.lowercase()}"),
                                    shape = RoundedCornerShape(14.dp),
                                    containerColor = if (isSelected) colors.accentSoft else colors.surface,
                                    borderColor = if (isSelected) colors.accent else colors.borderSubtle,
                                    onClick = {
                                        selectedPresetId = theme.id
                                        onSelectTheme(theme)
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(theme.palette.accent)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = theme.label,
                                                color = if (isSelected) colors.accent else colors.textPrimary,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = theme.subtitle,
                                                color = colors.textSecondary,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = colors.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            repeat((if (isWide) 4 else 2) - rowThemes.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Swipeable Navigation & Spring Physics Fine-Tuning
            item {
                PrismCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("swipe_nav_tuning_card"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Swipeable Navigation & Spring Tuning",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Text(
                            text = "Active mode: ${settings.swipeScreenStyle.label} — ${settings.swipeScreenStyle.description}",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SwipeScreenStyle.entries.forEach { style ->
                                PrismChip(
                                    label = style.label,
                                    selected = settings.swipeScreenStyle == style,
                                    onClick = { onSelectSwipeScreenStyle(style) },
                                    modifier = Modifier.testTag("studio_swipe_style_${style.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
