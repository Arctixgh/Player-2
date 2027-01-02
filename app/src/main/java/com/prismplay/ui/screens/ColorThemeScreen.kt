package com.prismplay.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prismplay.R
import com.prismplay.ui.components.LocalThemeRevealController
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismChip
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismSegmentedControl
import com.prismplay.ui.components.PrismTextField
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.components.captureThemeRevealOrigin
import com.prismplay.ui.components.prismElasticOverscroll
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.theme.QuickThemeSlot
import com.prismplay.ui.theme.ThemeCategory
import com.prismplay.ui.theme.ThemeProvider

@Composable
fun ColorThemeScreen(
    selectedTheme: PrismColorTheme,
    selectedVisualStyle: PrismVisualStyle,
    onSelectTheme: (PrismColorTheme) -> Unit,
    onSelectVisualStyle: (PrismVisualStyle) -> Unit,
    onBack: () -> Unit,
    userStoreTheme: PrismColorTheme = ThemeProvider.resolveStoreTheme(selectedTheme),
    themeError: String? = null,
    onDismissError: () -> Unit = {},
    onResetDefaults: (() -> Unit)? = null,
    onOpenThemeBuilder: () -> Unit = {}
) {
    BackHandler { onBack() }

    val colors = PrismTheme.colors
    val focusManager = LocalFocusManager.current
    val revealController = LocalThemeRevealController.current
    var activeCategoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var collapsedCategoryNames by rememberSaveable { mutableStateOf(setOf<String>()) }
    var visualStyleInfoExpanded by rememberSaveable { mutableStateOf(false) }
    val normalizedQuery = remember(searchQuery) { searchQuery.trim() }

    val effectiveStoreTheme = remember(userStoreTheme) {
        ThemeProvider.resolveStoreTheme(userStoreTheme)
    }
    val activeQuickSlot = remember(selectedTheme) {
        ThemeProvider.quickSlotForTheme(selectedTheme)
    }
    val isNonDefault = selectedTheme != PrismColorTheme.default ||
        effectiveStoreTheme != PrismColorTheme.default ||
        selectedVisualStyle != PrismVisualStyle.default

    val visibleCategories = remember(activeCategoryFilter) {
        if (activeCategoryFilter == null) {
            ThemeCategory.entries
        } else {
            ThemeCategory.entries.filter { it.name == activeCategoryFilter }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val columnCount = when {
            maxWidth >= 820.dp -> 4
            maxWidth >= 560.dp -> 3
            else -> 2
        }
        val categorizedThemes = remember(visibleCategories, normalizedQuery) {
            visibleCategories.mapNotNull { category ->
                val matching = PrismColorTheme.byCategory(category).filter { theme ->
                    normalizedQuery.isEmpty() ||
                        theme.label.contains(normalizedQuery, ignoreCase = true) ||
                        theme.subtitle.contains(normalizedQuery, ignoreCase = true) ||
                        theme.id.contains(normalizedQuery, ignoreCase = true) ||
                        category.label.contains(normalizedQuery, ignoreCase = true)
                }
                if (matching.isEmpty()) null else category to matching
            }
        }
        val categorizedRows = remember(categorizedThemes, columnCount) {
            categorizedThemes.map { (category, themes) ->
                Triple(category, themes.size, themes.chunked(columnCount))
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .prismElasticOverscroll()
                .testTag("color_theme_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                PrismTopBar(
                    title = "Color Theme",
                    subtitle = "${selectedTheme.label} · ${selectedVisualStyle.label}",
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
                            modifier = Modifier.testTag("color_theme_back_button")
                        )
                    },
                    actions = {
                        if (onResetDefaults != null && isNonDefault) {
                            PrismIconButton(
                                icon = Icons.Default.Refresh,
                                contentDescription = "Reset theme and visual style to default",
                                onClick = onResetDefaults,
                                modifier = Modifier
                                    .captureThemeRevealOrigin(revealController)
                                    .testTag("theme_reset_default_button")
                            )
                        }
                    }
                )
            }

            if (!themeError.isNullOrBlank()) {
                item(key = "theme_error_banner") {
                    PrismCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("theme_error_banner"),
                        shape = RoundedCornerShape(14.dp),
                        containerColor = colors.dangerSoft,
                        borderColor = colors.danger.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = themeError,
                                color = colors.danger,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            PrismIconButton(
                                icon = Icons.Default.Close,
                                contentDescription = "Dismiss theme error",
                                contentColor = colors.danger,
                                onClick = onDismissError,
                                modifier = Modifier.testTag("theme_error_dismiss_button")
                            )
                        }
                    }
                }
            }

            // Theme Search Bar
            item(key = "color_theme_search_bar") {
                PrismTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "Search themes (e.g. PrismPlay, cyan, AMOLED, Dracula)...",
                    leadingIcon = Icons.Default.Search,
                    trailing = if (searchQuery.isNotEmpty()) {
                        {
                            PrismIconButton(
                                icon = Icons.Default.Close,
                                contentDescription = "Clear theme search",
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("color_theme_search_clear")
                            )
                        }
                    } else {
                        null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("color_theme_search_input")
                )
            }

            // Dynamic Theme Builder & Live Preview Studio Entry Card
            item {
                PrismCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_theme_studio_card"),
                    shape = RoundedCornerShape(16.dp),
                    containerColor = colors.accentSoft,
                    borderColor = colors.accent.copy(alpha = 0.5f),
                    onClick = onOpenThemeBuilder
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dynamic Theme Studio",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Live color preview & swipe navigation physics tuning",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        PrismBadge(text = "STUDIO")
                    }
                }
            }

            // Independent Visual Style Selector (Default, Glassy, Neo Brutalism)
            item(key = "visual_style_section", contentType = "visual_style") {
                val reducedMotion = PrismTheme.prefersReducedMotion
                val styleChevronRotation by animateFloatAsState(
                    targetValue = if (visualStyleInfoExpanded) 180f else 0f,
                    animationSpec = tween(
                        durationMillis = PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion)
                    ),
                    label = "visualStyleChevron"
                )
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { visualStyleInfoExpanded = !visualStyleInfoExpanded },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Visual Style",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PrismBadge(text = selectedVisualStyle.label)
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_expand_more),
                                    contentDescription = if (visualStyleInfoExpanded) "Hide style details" else "Show style details",
                                    tint = colors.textSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .rotate(styleChevronRotation)
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = visualStyleInfoExpanded,
                            enter = expandVertically(
                                tween(PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion))
                            ) + fadeIn(
                                tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                            ),
                            exit = shrinkVertically(
                                tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                            ) + fadeOut(
                                tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                            )
                        ) {
                            Text(
                                text = selectedVisualStyle.description,
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        PrismSegmentedControl(
                            items = PrismVisualStyle.entries,
                            selectedItem = selectedVisualStyle,
                            labelProvider = { it.label },
                            onSelect = onSelectVisualStyle,
                            modifier = Modifier.captureThemeRevealOrigin(revealController),
                            testTagPrefix = "visual_style"
                        )
                    }
                }
            }

            // Quick Theme Toggle Cycle Indicator (shows which theme is saved in the Store slot)
            item(key = "quick_cycle_summary") {
                PrismCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("theme_quick_cycle_card"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Quick toggle",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelMedium
                        )
                        QuickSlotPill(
                            label = "Light",
                            active = activeQuickSlot == QuickThemeSlot.LIGHT,
                            testTag = "quick_slot_light"
                        )
                        QuickSlotPill(
                            label = "Classic Dark",
                            active = activeQuickSlot == QuickThemeSlot.DARK,
                            testTag = "quick_slot_dark"
                        )
                        QuickSlotPill(
                            label = "Store: ${effectiveStoreTheme.label}",
                            active = activeQuickSlot == QuickThemeSlot.CUSTOM,
                            testTag = "quick_slot_store"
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

            // Categorized Adaptive Theme Grids (2 cols portrait, 3-4 cols landscape)
            if (categorizedRows.isEmpty()) {
                item(key = "theme_search_empty") {
                    PrismCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("color_theme_search_empty"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "No themes match \"$normalizedQuery\"",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Try searching by theme name or tone like 'PrismPlay', 'AMOLED', 'Nord', 'cyan', or 'light'.",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                            PrismButton(
                                text = if (activeCategoryFilter != null) "Reset Search & Filter" else "Clear Search",
                                onClick = {
                                    searchQuery = ""
                                    activeCategoryFilter = null
                                },
                                style = PrismButtonStyle.TONAL,
                                modifier = Modifier.testTag("color_theme_search_reset_button")
                            )
                        }
                    }
                }
            } else {
                categorizedRows.forEach { (category, matchedCount, rows) ->
                    val isCollapsed = normalizedQuery.isEmpty() && category.name in collapsedCategoryNames
                    item(key = "header_${category.name}", contentType = "theme_category_header") {
                        val reducedMotion = PrismTheme.prefersReducedMotion
                        val chevronRotation by animateFloatAsState(
                            targetValue = if (isCollapsed) 0f else 180f,
                            animationSpec = tween(
                                durationMillis = PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion)
                            ),
                            label = "themeCatChevron_${category.name}"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    collapsedCategoryNames = if (category.name in collapsedCategoryNames) {
                                        collapsedCategoryNames - category.name
                                    } else {
                                        collapsedCategoryNames + category.name
                                    }
                                }
                                .padding(horizontal = 2.dp, vertical = 6.dp)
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
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PrismBadge(text = "$matchedCount")
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_expand_more),
                                    contentDescription = if (isCollapsed) "Expand ${category.label}" else "Collapse ${category.label}",
                                    tint = colors.textSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .rotate(chevronRotation)
                                )
                            }
                        }
                    }

                    if (!isCollapsed) {
                        itemsIndexed(
                            items = rows,
                            key = { idx, rowThemes -> "grid_${category.name}_${rowThemes.firstOrNull()?.id ?: idx}" },
                            contentType = { _, _ -> "theme_grid_row" }
                        ) { _, rowThemes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowThemes.forEach { theme ->
                                    ColorThemeOptionCard(
                                        theme = theme,
                                        selected = selectedTheme == theme,
                                        isSavedStoreSlot = activeQuickSlot != QuickThemeSlot.CUSTOM &&
                                            theme == effectiveStoreTheme,
                                        onClick = {
                                            focusManager.clearFocus()
                                            onSelectTheme(theme)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(columnCount - rowThemes.size) {
                                    Spacer(modifier = Modifier.weight(1f))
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
private fun QuickSlotPill(
    label: String,
    active: Boolean,
    testTag: String
) {
    val colors = PrismTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) colors.accentSoft else colors.surfaceContainer)
            .border(
                width = 1.dp,
                color = if (active) colors.accent.copy(alpha = 0.55f) else colors.borderSubtle,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            color = if (active) colors.accent else colors.textSecondary,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ColorThemeOptionCard(
    theme: PrismColorTheme,
    selected: Boolean,
    isSavedStoreSlot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val preview = theme.palette
    val revealController = LocalThemeRevealController.current

    PrismCard(
        modifier = modifier
            .heightIn(min = 90.dp)
            .captureThemeRevealOrigin(revealController)
            .testTag("color_theme_${theme.id.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        containerColor = if (selected) colors.accentSoft else colors.surface,
        borderColor = when {
            selected -> colors.accent
            isSavedStoreSlot -> colors.accent.copy(alpha = 0.45f)
            else -> colors.borderSubtle
        },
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = theme.label,
                            color = if (selected) colors.accent else colors.textPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (theme == PrismColorTheme.PrismPlayBrand) {
                            PrismBadge(
                                text = "BRAND",
                                color = colors.accent,
                                containerColor = colors.accentSoft
                            )
                        }
                        if (isSavedStoreSlot) {
                            PrismBadge(text = "STORE")
                        }
                    }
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
