package com.example.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.example.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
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
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismChip
import com.example.ui.components.PrismIconButton
import com.example.ui.components.PrismSegmentedControl
import com.example.ui.components.PrismTopBar
import com.example.ui.theme.PrismColorTheme
import com.example.ui.theme.PrismTheme
import com.example.ui.theme.PrismVisualStyle
import com.example.ui.theme.ThemeCategory

@Composable
fun ColorThemeScreen(
    selectedTheme: PrismColorTheme,
    selectedVisualStyle: PrismVisualStyle,
    onSelectTheme: (PrismColorTheme) -> Unit,
    onSelectVisualStyle: (PrismVisualStyle) -> Unit,
    onBack: () -> Unit
) {
    val colors = PrismTheme.colors
    var activeCategoryFilter by rememberSaveable { mutableStateOf<String?>(null) }

    val visibleCategories = remember(activeCategoryFilter) {
        if (activeCategoryFilter == null) {
            ThemeCategory.entries
        } else {
            ThemeCategory.entries.filter { it.name == activeCategoryFilter }
        }
    }

    val categorizedRows = remember(visibleCategories) {
        visibleCategories.map { category ->
            category to PrismColorTheme.byCategory(category).chunked(2)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("color_theme_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            PrismTopBar(
                title = "Color Theme",
                subtitle = "${selectedTheme.label} · ${selectedVisualStyle.label}",
                applyStatusBarPadding = false,
                horizontalPadding = 0.dp,
                leading = {
                    PrismIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Settings",
                        onClick = onBack,
                        modifier = Modifier.testTag("color_theme_back_button")
                    )
                }
            )
        }

        // Independent Visual Style Selector (Default, Glassy, Neo Brutalism)
        item {
            PrismCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("visual_style_section"),
                shape = RoundedCornerShape(16.dp)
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Visual Style",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = selectedVisualStyle.description,
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    PrismSegmentedControl(
                        items = PrismVisualStyle.entries,
                        selectedItem = selectedVisualStyle,
                        labelProvider = { it.label },
                        onSelect = onSelectVisualStyle,
                        testTagPrefix = "visual_style"
                    )
                }
            }
        }

        // Category Quick Filter Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("theme_category_filters"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrismChip(
                    label = "All (${PrismColorTheme.all.size})",
                    selected = activeCategoryFilter == null,
                    onClick = { activeCategoryFilter = null },
                    modifier = Modifier.testTag("theme_filter_all")
                )
                ThemeCategory.entries.forEach { category ->
                    PrismChip(
                        label = category.label,
                        selected = activeCategoryFilter == category.name,
                        onClick = {
                            activeCategoryFilter = if (activeCategoryFilter == category.name) {
                                null
                            } else {
                                category.name
                            }
                        },
                        modifier = Modifier.testTag("theme_filter_${category.name.lowercase()}")
                    )
                }
            }
        }

        // Categorized Theme Grids
        categorizedRows.forEach { (category, rows) ->
            item(key = "header_${category.name}") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                        .testTag("theme_category_${category.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = category.label,
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = category.subtitle,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    PrismBadge(text = "${PrismColorTheme.byCategory(category).size}")
                }
            }

            item(key = "grid_${category.name}") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rows.forEach { rowThemes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowThemes.forEach { theme ->
                                ColorThemeOptionCard(
                                    theme = theme,
                                    selected = selectedTheme == theme,
                                    onClick = { onSelectTheme(theme) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowThemes.size == 1) {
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
private fun ColorThemeOptionCard(
    theme: PrismColorTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val preview = theme.palette

    PrismCard(
        modifier = modifier
            .heightIn(min = 90.dp)
            .testTag("color_theme_${theme.id.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        containerColor = if (selected) colors.accentSoft else colors.surface,
        borderColor = if (selected) colors.accent else colors.borderSubtle,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Compact color palette preview strip: background, card, primary accent, secondary accent
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(preview.background)
                    .border(1.dp, preview.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(15.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(preview.surfaceElevated)
                        .border(0.5.dp, preview.borderSubtle, RoundedCornerShape(4.dp))
                )
                Box(
                    modifier = Modifier
                        .size(15.dp)
                        .clip(CircleShape)
                        .background(preview.accent)
                )
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(preview.secondaryAccent)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = theme.label,
                        color = if (selected) colors.accent else colors.textPrimary,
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
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = if (selected) {
                        Icons.Default.CheckCircle
                    } else {
                        ImageVector.vectorResource(R.drawable.ic_m_radio_button_unchecked_outlined)
                    },
                    contentDescription = if (selected) "Selected" else "Not selected",
                    tint = if (selected) colors.accent else colors.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
