package com.prismplay.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.ui.components.LocalSheetWideLayout
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismSlider
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily

@Composable
fun PlayerGestureSpeedHubSheet(
    settings: PlayerSettings,
    currentSpeed: Float = settings.defaultSpeed,
    onSelectSpeed: (Float) -> Unit,
    onUpdateSeekDuration: (Int) -> Unit,
    onUpdateGestureSensitivity: (Float) -> Unit,
    onToggleGestureSetting: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val scrollState = rememberScrollState()
    val isWide = LocalSheetWideLayout.current

    PrismBottomSheet(
        title = "Gestures & Speed Hub",
        subtitle = "1-tap speed presets, gesture shortcuts & sensitivity tuning",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true,
        scrollState = scrollState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("player_gesture_speed_hub_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PlayerAdaptiveTwoPane(
                isWide = isWide,
                primaryWeight = 1f,
                secondaryWeight = 1f,
                primary = {
                    PlayerSheetSectionLabel("Quick Speed Presets")
                    PlayerSheetCard {
                        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            speeds.take(4).forEach { spd ->
                                val selected = kotlin.math.abs(currentSpeed - spd) < 0.01f
                                Surface(
                                    onClick = { onSelectSpeed(spd) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("speed_preset_$spd"),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) PlayerPalette.accentSoft else PlayerPalette.surfaceElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) PlayerPalette.accent else PlayerPalette.border
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${spd}x",
                                            color = if (selected) PlayerPalette.accent else PlayerPalette.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            speeds.drop(4).forEach { spd ->
                                val selected = kotlin.math.abs(currentSpeed - spd) < 0.01f
                                Surface(
                                    onClick = { onSelectSpeed(spd) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("speed_preset_$spd"),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) PlayerPalette.accentSoft else PlayerPalette.surfaceElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) PlayerPalette.accent else PlayerPalette.border
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${spd}x",
                                            color = if (selected) PlayerPalette.accent else PlayerPalette.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PlayerSheetSectionLabel("Double-Tap Seek Step")
                    PlayerSheetCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(5, 10, 15, 30).forEach { sec ->
                                val selected = settings.seekDurationSec == sec
                                Surface(
                                    onClick = { onUpdateSeekDuration(sec) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("seek_step_${sec}s"),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) PlayerPalette.accentSoft else PlayerPalette.surfaceElevated,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) PlayerPalette.accent else PlayerPalette.border
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${sec}s",
                                            color = if (selected) PlayerPalette.accent else PlayerPalette.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                secondary = {
                    PlayerSheetSectionLabel("Gesture Sensitivity")
                    PlayerSheetCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Swipe Sensitivity",
                                color = PlayerPalette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = OutfitFontFamily
                            )
                            Text(
                                text = String.format(java.util.Locale.US, "%.2fx", settings.gestureSensitivity),
                                color = PlayerPalette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                        val currentFraction = ((settings.gestureSensitivity.coerceIn(0.5f, 2.0f) - 0.5f) / 1.5f).coerceIn(0f, 1f)
                        PrismSlider(
                            value = currentFraction,
                            onValueChange = { fraction ->
                                val newSensitivity = (fraction * 1.5f + 0.5f).coerceIn(0.5f, 2.0f)
                                onUpdateGestureSensitivity(newSensitivity)
                            },
                            modifier = Modifier.testTag("gesture_sensitivity_hub_slider")
                        )
                    }

                    PlayerSheetSectionLabel("Gesture Shortcuts")
                    PlayerSheetCard {
                        PlayerGestureToggleRow(
                            title = "Double-Tap Seek",
                            subtitle = "Double tap left or right to skip",
                            checked = settings.gestureDoubleTap,
                            onCheckedChange = { onToggleGestureSetting("double_tap", it) },
                            testTag = "hub_toggle_double_tap"
                        )
                        PlayerGestureToggleRow(
                            title = "Brightness Swipe",
                            subtitle = "Swipe vertically on left side",
                            checked = settings.gestureBrightness,
                            onCheckedChange = { onToggleGestureSetting("brightness", it) },
                            testTag = "hub_toggle_brightness"
                        )
                        PlayerGestureToggleRow(
                            title = "Volume Swipe",
                            subtitle = "Swipe vertically on right side",
                            checked = settings.gestureVolume,
                            onCheckedChange = { onToggleGestureSetting("volume", it) },
                            testTag = "hub_toggle_volume"
                        )
                        PlayerGestureToggleRow(
                            title = "Pinch to Zoom",
                            subtitle = "Pinch video surface to zoom & pan",
                            checked = settings.gesturePinchZoom,
                            onCheckedChange = { onToggleGestureSetting("zoom", it) },
                            testTag = "hub_toggle_zoom"
                        )
                    }
                }
            )

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun PlayerGestureToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = if (checked) PlayerPalette.accentSoft.copy(alpha = 0.5f) else PlayerPalette.surfaceElevated,
        border = BorderStroke(
            1.dp,
            if (checked) PlayerPalette.accent.copy(alpha = 0.55f) else PlayerPalette.border
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = PlayerPalette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OutfitFontFamily
                )
                Text(
                    text = subtitle,
                    color = PlayerPalette.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = PlusJakartaFontFamily
                )
            }
            PrismBadge(
                text = if (checked) "ON" else "OFF",
                color = if (checked) PlayerPalette.accent else PlayerPalette.textSecondary,
                containerColor = if (checked) PlayerPalette.accentSoft else PlayerPalette.surface
            )
        }
    }
}
