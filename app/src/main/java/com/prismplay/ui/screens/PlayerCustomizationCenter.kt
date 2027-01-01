package com.prismplay.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.minimumInteractiveComponentSize
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.player.CustomizationCategory
import com.prismplay.player.GestureSlot
import com.prismplay.player.HudControlId
import com.prismplay.player.HudPreset
import com.prismplay.player.LockUnlockMode
import com.prismplay.player.LockedAllowedControl
import com.prismplay.player.QuickMenuControlId
import com.prismplay.player.StatsOverlayField
import com.prismplay.ui.components.LocalHighlightedSettingId
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismDialog
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.components.settingJumpHighlight
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismTheme
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Dedicated full-screen Player Customization Center accessible from Settings.
 * Houses HUD, Gestures, Screen Lock, Video, Audio, Subtitles, Playback, and Reset/Backup in one hub.
 */
@Composable
fun PlayerCustomizationScreen(
    settings: PlayerSettings,
    callbacks: PlayerCustomizationCallbacks,
    bottomNavClearance: Dp,
    initialCategory: CustomizationCategory = CustomizationCategory.HUD,
    highlightSettingId: String? = null,
    onClearHighlight: () -> Unit = {},
    onBack: () -> Unit
) {
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var activeHighlightId by remember(initialCategory, highlightSettingId) {
        mutableStateOf(highlightSettingId)
    }

    LaunchedEffect(highlightSettingId) {
        if (highlightSettingId != null) {
            delay(4000L)
            activeHighlightId = null
            onClearHighlight()
        }
    }

    val handleBack: () -> Unit = {
        activeHighlightId = null
        onClearHighlight()
        onBack()
    }
    BackHandler(onBack = handleBack)

    val palette = rememberCustomizationColors(darkSurface = false)

    CompositionLocalProvider(LocalHighlightedSettingId provides activeHighlightId) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .testTag("player_customization_screen"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = bottomNavClearance + 40.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                PrismTopBar(
                    title = "Player Customization",
                    subtitle = "HUD controls, gestures, screen lock, video, audio & playback",
                    applyStatusBarPadding = false,
                    horizontalPadding = 0.dp,
                    titleStyle = MaterialTheme.typography.titleLarge,
                    titleMaxLines = 2,
                    subtitleMaxLines = 2,
                    leading = {
                        PrismIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            onClick = handleBack,
                            modifier = Modifier.testTag("player_customization_back")
                        )
                    }
                )
            }

            item {
                CustomizationCategoryTabs(
                    selected = selectedCategory,
                    onSelect = {
                        selectedCategory = it
                        activeHighlightId = null
                        onClearHighlight()
                    },
                    palette = palette
                )
            }

            item {
                PlayerCustomizationCategoryBody(
                    category = selectedCategory,
                    settings = settings,
                    callbacks = callbacks,
                    palette = palette
                )
            }
        }
    }
}

/**
 * In-player bottom sheet wrapper around the same Player Customization Center so users can
 * personalize HUD, gestures, lock behavior, and playback live during video playback.
 */
@Composable
fun PlayerCustomizationSheet(
    settings: PlayerSettings,
    callbacks: PlayerCustomizationCallbacks,
    initialCategory: CustomizationCategory = CustomizationCategory.HUD,
    onDismiss: () -> Unit
) {
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    val palette = rememberCustomizationColors(darkSurface = true)

    PrismBottomSheet(
        title = "Player Customization Center",
        subtitle = "Customize HUD, gestures, screen lock, video, audio & playback live",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("player_customization_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CustomizationCategoryTabs(
                selected = selectedCategory,
                onSelect = { selectedCategory = it },
                palette = palette
            )
            PlayerCustomizationCategoryBody(
                category = selectedCategory,
                settings = settings,
                callbacks = callbacks,
                palette = palette
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CustomizationCategoryTabs(
    selected: CustomizationCategory,
    onSelect: (CustomizationCategory) -> Unit,
    palette: CustomizationColors
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("customization_category_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CustomizationCategory.entries.forEach { category ->
            val isSelected = category == selected
            val tabBringIntoView = remember { BringIntoViewRequester() }
            LaunchedEffect(isSelected) {
                if (isSelected) {
                    tabBringIntoView.bringIntoView()
                }
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 40.dp)
                    .bringIntoViewRequester(tabBringIntoView)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) palette.accent else palette.surfaceElevated)
                    .border(1.dp, if (isSelected) palette.accent else palette.border, RoundedCornerShape(12.dp))
                    .clickable { onSelect(category) }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .testTag("customization_tab_${category.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = category.label,
                    color = if (isSelected) palette.onAccent else palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = OutfitFontFamily,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PlayerCustomizationCategoryBody(
    category: CustomizationCategory,
    settings: PlayerSettings,
    callbacks: PlayerCustomizationCallbacks,
    palette: CustomizationColors
) {
    when (category) {
        CustomizationCategory.HUD -> HudCustomizationTab(settings, callbacks, palette)
        CustomizationCategory.GESTURES -> GestureCustomizationTab(settings, callbacks, palette)
        CustomizationCategory.LOCK -> LockCustomizationTab(settings, callbacks, palette)
        CustomizationCategory.VIDEO -> VideoCustomizationTab(settings, callbacks, palette)
        CustomizationCategory.AUDIO -> AudioCustomizationTab(settings, callbacks, palette)
        CustomizationCategory.SUBTITLES -> SubtitleCustomizationTab(settings, callbacks, palette)
        CustomizationCategory.PLAYBACK -> PlaybackCustomizationTab(settings, callbacks, palette)
        CustomizationCategory.BACKUP -> ResetAndBackupTab(callbacks, palette)
    }
}

@Composable
private fun HudCustomizationTab(
    settings: PlayerSettings,
    callbacks: PlayerCustomizationCallbacks,
    palette: CustomizationColors
) {
    val dockOrder = HudControlId.sanitizeDockOrder(settings.hudDockOrder)
    val visibleDockControls = dockOrder.mapNotNull { id ->
        HudControlId.fromId(id)?.takeIf { it.isDockControl && settings.isHudControlVisible(it) }
    }
    val invisibleDockControls = dockOrder.mapNotNull { id ->
        HudControlId.fromId(id)?.takeIf { it.isDockControl && !settings.isHudControlVisible(it) }
    }
    val nonDockControls = HudControlId.entries.filter { !it.isDockControl && it.isConfigurableHudItem }

    val activePreset = HudPreset.detect(
        hiddenControls = settings.hudHiddenControls,
        visibleOptionalDockControls = settings.hudVisibleOptionalDockControls
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CustomizationCard(
            title = "HUD Density Preset",
            palette = palette,
            highlightTargetId = "hud_preset_row"
        ) {
            Text(
                text = if (activePreset == HudPreset.CUSTOM) {
                    "Custom control layout active. Pick a preset anytime to simplify or expand your dock."
                } else {
                    "${activePreset.label}: ${activePreset.shortDescription}"
                },
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hud_preset_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HudPreset.SELECTABLE_PRESETS.forEach { preset ->
                    val selected = activePreset == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) palette.accent else palette.surfaceElevated)
                            .border(
                                1.dp,
                                if (selected) palette.accent else palette.border,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { callbacks.onSelectHudPreset(preset) }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("hud_preset_${preset.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset.label,
                            color = if (selected) palette.onAccent else palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        CustomizationCard(
            title = "Bottom Dock Order & Visibility",
            palette = palette,
            highlightTargetId = "hud_dock_section",
            summaryBadge = "${visibleDockControls.size} shown",
            collapsible = true,
            initiallyExpanded = true,
            headerTestTag = "custom_card_hud_dock_header"
        ) {
            Text(
                text = "Reorder or hide controls shown on the player dock. Changes apply immediately.",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily
            )
            visibleDockControls.forEachIndexed { idx, control ->
                val id = control.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("custom_hud_dock_row_$id"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = control.label,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = OutfitFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HudOrderActionButton(
                            icon = ImageVector.vectorResource(R.drawable.ic_m_arrow_upward),
                            contentDescription = "Move ${control.label} up",
                            enabled = idx > 0,
                            tint = palette.textPrimary,
                            palette = palette,
                            testTag = "hud_move_up_$id",
                            onClick = { callbacks.onMoveHudDockControl(id, -1) }
                        )
                        HudOrderActionButton(
                            icon = ImageVector.vectorResource(R.drawable.ic_m_arrow_downward),
                            contentDescription = "Move ${control.label} down",
                            enabled = idx < visibleDockControls.lastIndex,
                            tint = palette.textPrimary,
                            palette = palette,
                            testTag = "hud_move_down_$id",
                            onClick = { callbacks.onMoveHudDockControl(id, 1) }
                        )
                        HudOrderActionButton(
                            icon = ImageVector.vectorResource(R.drawable.ic_m_visibility),
                            contentDescription = "Hide ${control.label}",
                            enabled = true,
                            tint = palette.accent,
                            palette = palette,
                            testTag = "hud_toggle_vis_$id",
                            onClick = { callbacks.onToggleHudControlVisibility(id) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.border)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .testTag("hud_invisible_options_section"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Invisible Options",
                    color = palette.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OutfitFontFamily
                )
                Text(
                    text = "Hidden controls — tap to add them to the bottom bar.",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = PlusJakartaFontFamily
                )
                if (invisibleDockControls.isEmpty()) {
                    Text(
                        text = "All bottom bar options are currently visible.",
                        color = palette.textMuted,
                        fontSize = 12.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                } else {
                    invisibleDockControls.forEach { control ->
                        val id = control.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surfaceElevated)
                                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("custom_hud_dock_row_$id"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = control.label,
                                color = palette.textMuted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            HudOrderActionButton(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_visibility_off),
                                contentDescription = "Show ${control.label}",
                                enabled = true,
                                tint = palette.textMuted,
                                palette = palette,
                                testTag = "hud_toggle_vis_$id",
                                onClick = { callbacks.onToggleHudControlVisibility(id) }
                            )
                        }
                    }
                }
            }
        }

        val visibleNonDockCount = nonDockControls.count { settings.isHudControlVisible(it) }
        CustomizationCard(
            title = "Top Bar & Side HUD Controls",
            palette = palette,
            summaryBadge = "$visibleNonDockCount/${nonDockControls.size} on",
            collapsible = true,
            initiallyExpanded = false,
            autoExpandIfHighlightedIds = setOf("custom_hud_timeout", "custom_hud_iptv_info_duration"),
            headerTestTag = "custom_card_top_side_hud_header"
        ) {
            nonDockControls.forEach { control ->
                val isVisible = settings.isHudControlVisible(control)
                CustomizationSwitchRow(
                    title = control.label,
                    subtitle = if (isVisible) "Visible on player HUD" else "Hidden from player HUD",
                    checked = isVisible,
                    onCheckedChange = { callbacks.onToggleHudControlVisibility(control.id) },
                    palette = palette,
                    testTag = "custom_hud_toggle_${control.id}"
                )
            }
            CustomizationChipGroup(
                label = "Controls Auto-Hide Timeout",
                options = listOf(3, 4, 6, 8),
                selected = settings.controlsTimeoutSec,
                labelOf = { "${it}s" },
                onSelect = callbacks.onUpdateControlsTimeout,
                palette = palette,
                tagPrefix = "custom_hud_timeout"
            )
            CustomizationChipGroup(
                label = "IPTV Channel Info Overlay Duration",
                options = listOf(3, 4, 6, 8),
                selected = settings.iptvChannelInfoDurationSec,
                labelOf = { "${it}s" },
                onSelect = callbacks.onUpdateIptvChannelInfoDurationSec,
                palette = palette,
                tagPrefix = "custom_hud_iptv_info_duration"
            )
        }

        val visibleQuickCount = QuickMenuControlId.entries.count { settings.isQuickMenuControlVisible(it) }
        CustomizationCard(
            title = "Quick-Access Tools & Options Menu",
            palette = palette,
            highlightTargetId = "custom_quick_menu_section",
            summaryBadge = "$visibleQuickCount/${QuickMenuControlId.entries.size} on",
            collapsible = true,
            initiallyExpanded = false,
            headerTestTag = "custom_card_quick_menu_header"
        ) {
            QuickMenuControlId.entries.forEach { item ->
                val isVisible = settings.isQuickMenuControlVisible(item)
                CustomizationSwitchRow(
                    title = item.label,
                    subtitle = if (isVisible) "Shown in Tools / Options" else "Hidden from quick menu",
                    checked = isVisible,
                    onCheckedChange = { callbacks.onToggleQuickMenuControlVisibility(item.id) },
                    palette = palette,
                    testTag = "custom_quick_menu_${item.id}"
                )
            }
        }

        val visibleStatsCount = StatsOverlayField.entries.count { it.id in settings.statsVisibleFields }
        CustomizationCard(
            title = "Playback Statistics Overlay Metrics",
            palette = palette,
            highlightTargetId = "custom_stats_section",
            summaryBadge = "$visibleStatsCount/${StatsOverlayField.entries.size} on",
            collapsible = true,
            initiallyExpanded = false,
            headerTestTag = "custom_card_stats_header"
        ) {
            StatsOverlayField.entries.forEach { field ->
                val isVisible = field.id in settings.statsVisibleFields
                CustomizationSwitchRow(
                    title = field.label,
                    subtitle = if (isVisible) "Displayed in live stats overlay" else "Hidden",
                    checked = isVisible,
                    onCheckedChange = { callbacks.onToggleStatsField(field.id) },
                    palette = palette,
                    testTag = "custom_stats_field_${field.id}"
                )
            }
        }

        CustomizationResetRow(
            label = "Restore Default HUD Layout",
            onClick = { callbacks.onResetCategory(CustomizationCategory.HUD) },
            palette = palette,
            testTag = "custom_reset_hud"
        )
    }
}

@Composable
private fun HudOrderActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    tint: androidx.compose.ui.graphics.Color,
    palette: CustomizationColors,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else palette.textMuted.copy(alpha = 0.4f),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun GestureCustomizationTab(
    settings: PlayerSettings,
    callbacks: PlayerCustomizationCallbacks,
    palette: CustomizationColors
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CustomizationCard(title = "Enable / Disable Gestures", palette = palette) {
            CustomizationSwitchRow(
                title = "Double-Tap Gestures",
                subtitle = "Double-tap left, center, or right video zones",
                checked = settings.gestureDoubleTap,
                onCheckedChange = callbacks.onUpdateDoubleTapGesture,
                palette = palette,
                testTag = "custom_gesture_double_tap"
            )
            CustomizationSwitchRow(
                title = "Left Vertical Swipe",
                subtitle = "Slide vertically on left half of video",
                checked = settings.gestureBrightness,
                onCheckedChange = callbacks.onUpdateBrightnessGesture,
                palette = palette,
                testTag = "custom_gesture_brightness"
            )
            CustomizationSwitchRow(
                title = "Right Vertical Swipe",
                subtitle = "Slide vertically on right half of video",
                checked = settings.gestureVolume,
                onCheckedChange = callbacks.onUpdateVolumeGesture,
                palette = palette,
                testTag = "custom_gesture_volume"
            )
            CustomizationSwitchRow(
                title = "Horizontal Timeline Scrub",
                subtitle = "Swipe horizontally across video to seek",
                checked = settings.gestureSeek,
                onCheckedChange = callbacks.onUpdateSeekGesture,
                palette = palette,
                testTag = "custom_gesture_seek"
            )
            CustomizationSwitchRow(
                title = "Pinch-to-Zoom & Pan",
                subtitle = "Two-finger zoom and pan on video canvas",
                checked = settings.gesturePinchZoom,
                onCheckedChange = callbacks.onUpdatePinchZoomGesture,
                palette = palette,
                testTag = "custom_gesture_pinch_zoom"
            )
            CustomizationSwitchRow(
                title = "Long-Press Gesture",
                subtitle = "Hold screen for fast speed or mapped action",
                checked = settings.gestureLongPress,
                onCheckedChange = callbacks.onUpdateLongPressGesture,
                palette = palette,
                testTag = "custom_gesture_long_press"
            )
            CustomizationSwitchRow(
                title = "IPTV Channel Swipe (Center)",
                subtitle = "Swipe up or down in center zone to zap live IPTV channels",
                checked = settings.iptvSwipeChannelSwitch,
                onCheckedChange = callbacks.onUpdateIptvSwipeChannelSwitch,
                palette = palette,
                testTag = "custom_gesture_iptv_channel_swipe"
            )
        }

        CustomizationCard(title = "Sensitivity & Seek Step", palette = palette) {
            CustomizationSliderRow(
                label = "Swipe Gesture Sensitivity",
                valueLabel = String.format(Locale.US, "%.2fx", settings.gestureSensitivity),
                value = settings.gestureSensitivity.coerceIn(0.5f, 2.0f),
                valueRange = 0.5f..2.0f,
                onValueChange = callbacks.onUpdateGestureSensitivity,
                palette = palette,
                testTag = "custom_gesture_sensitivity_slider"
            )
            CustomizationChipGroup(
                label = "Seek Jump Interval",
                options = listOf(5, 10, 15, 30),
                selected = settings.seekDurationSec,
                labelOf = { "${it}s" },
                onSelect = callbacks.onUpdateSeekDuration,
                palette = palette,
                tagPrefix = "custom_gesture_seek_step"
            )
        }

        CustomizationCard(
            title = "Remap Gesture Actions",
            palette = palette,
            highlightTargetId = "custom_gesture_remap_section",
            summaryBadge = "${GestureSlot.entries.size} slots",
            collapsible = true,
            initiallyExpanded = false,
            headerTestTag = "custom_card_gesture_remap_header"
        ) {
            GestureSlot.entries.forEach { slot ->
                val currentAction = settings.resolvedGestureAction(slot)
                CustomizationChipGroup(
                    label = "${slot.label} — ${slot.description}",
                    options = slot.supportedActions,
                    selected = currentAction,
                    labelOf = { it.label },
                    onSelect = { action -> callbacks.onUpdateGestureSlotAction(slot, action) },
                    palette = palette,
                    tagPrefix = "custom_gesture_slot_${slot.id}"
                )
            }
        }

        CustomizationResetRow(
            label = "Reset Gesture Defaults",
            onClick = { callbacks.onResetCategory(CustomizationCategory.GESTURES) },
            palette = palette,
            testTag = "custom_reset_gestures"
        )
    }
}

@Composable
private fun LockCustomizationTab(
    settings: PlayerSettings,
    callbacks: PlayerCustomizationCallbacks,
    palette: CustomizationColors
) {
    val activeUnlockMode = settings.resolvedLockUnlockMode()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CustomizationCard(title = "Unlock Method", palette = palette) {
            CustomizationChipGroup(
                label = "Unlock Gesture",
                options = LockUnlockMode.entries,
                selected = activeUnlockMode,
                labelOf = { it.label },
                onSelect = callbacks.onUpdateLockUnlockMode,
                palette = palette,
                tagPrefix = "custom_lock_mode"
            )
            Text(
                text = activeUnlockMode.instruction,
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily
            )
            CustomizationSwitchRow(
                title = "Require Unlock Confirmation",
                subtitle = "Ask for a second tap before releasing screen lock",
                checked = settings.lockRequireConfirmation,
                onCheckedChange = callbacks.onUpdateLockRequireConfirmation,
                palette = palette,
                testTag = "custom_lock_require_confirm"
            )
        }

        val allowedLockCount = LockedAllowedControl.entries.count { settings.isLockedControlAllowed(it) }
        CustomizationCard(
            title = "Allowed Controls While Locked",
            palette = palette,
            highlightTargetId = "custom_lock_allowed_section",
            summaryBadge = "$allowedLockCount/${LockedAllowedControl.entries.size} on",
            collapsible = true,
            initiallyExpanded = true,
            headerTestTag = "custom_card_lock_allowed_header"
        ) {
            Text(
                text = "System Android navigation bars remain accessible even while locked.",
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily
            )
            LockedAllowedControl.entries.forEach { control ->
                val allowed = settings.isLockedControlAllowed(control)
                CustomizationSwitchRow(
                    title = control.label,
                    subtitle = control.description,
                    checked = allowed,
                    onCheckedChange = { callbacks.onToggleLockAllowedControl(control.id) },
                    palette = palette,
                    testTag = "custom_lock_allow_${control.id}"
                )
            }
        }

        CustomizationResetRow(
            label = "Reset Screen Lock Defaults",
            onClick = { callbacks.onResetCategory(CustomizationCategory.LOCK) },
            palette = palette,
            testTag = "custom_reset_lock"
        )
    }
}

@Composable
private fun ResetAndBackupTab(
    callbacks: PlayerCustomizationCallbacks,
    palette: CustomizationColors
) {
    val context = LocalContext.current
    var showResetAllConfirm by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            callbacks.onExportSettings?.invoke(uri) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            callbacks.onImportSettings?.invoke(uri) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (callbacks.onExportSettings != null || callbacks.onImportSettings != null) {
            CustomizationCard(title = "Export & Import Profile (JSON)", palette = palette) {
                callbacks.onExportSettings?.let {
                    CustomizationNavigationRow(
                        title = "Export Player Customizations",
                        subtitle = "Save HUD, gestures, lock rules, video enhancements, EQ & subtitles to JSON",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_upload),
                        onClick = { exportLauncher.launch("prismplay_player_profile.json") },
                        palette = palette,
                        testTag = "custom_export_json"
                    )
                }
                callbacks.onImportSettings?.let {
                    CustomizationNavigationRow(
                        title = "Import Player Customizations",
                        subtitle = "Restore saved player customizations from a PrismPlay JSON backup",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_download),
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        palette = palette,
                        testTag = "custom_import_json"
                    )
                }
            }
        }

        CustomizationCard(title = "Reset Specific Categories", palette = palette) {
            val resettableCategories = listOf(
                CustomizationCategory.HUD,
                CustomizationCategory.GESTURES,
                CustomizationCategory.LOCK,
                CustomizationCategory.VIDEO,
                CustomizationCategory.AUDIO,
                CustomizationCategory.SUBTITLES,
                CustomizationCategory.PLAYBACK
            )
            resettableCategories.forEach { cat ->
                CustomizationResetRow(
                    label = "Reset ${cat.label} Settings",
                    onClick = {
                        callbacks.onResetCategory(cat)
                        Toast.makeText(context, "${cat.label} settings restored to defaults", Toast.LENGTH_SHORT).show()
                    },
                    palette = palette,
                    testTag = "custom_backup_reset_${cat.id}"
                )
            }
        }

        CustomizationCard(title = "Restore All Player Defaults", palette = palette) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.danger.copy(alpha = 0.16f))
                    .border(1.dp, palette.danger.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .settingJumpHighlight(
                        targetId = "custom_reset_all_button",
                        accentColor = palette.danger,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { showResetAllConfirm = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("custom_reset_all_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_restart_alt),
                    contentDescription = "Reset All Customizations",
                    tint = palette.danger,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Reset All Player Customizations",
                    color = palette.danger,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = OutfitFontFamily
                )
            }
        }
    }

    if (showResetAllConfirm) {
        val colors = PrismTheme.colors
        PrismDialog(onDismissRequest = { showResetAllConfirm = false }) {
            Text(
                text = "Reset All Player Customizations?",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "This restores HUD layout, gestures, screen lock rules, video enhancements, audio EQ, subtitles, and playback defaults. Your media library, playlists, and IPTV links are kept safe.",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    style = PrismButtonStyle.TONAL,
                    onClick = { showResetAllConfirm = false },
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Reset All",
                    style = PrismButtonStyle.DESTRUCTIVE,
                    onClick = {
                        showResetAllConfirm = false
                        callbacks.onResetAllDefaults()
                        Toast.makeText(context, "All player customizations restored", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_confirm_reset_all")
                )
            }
        }
    }
}
