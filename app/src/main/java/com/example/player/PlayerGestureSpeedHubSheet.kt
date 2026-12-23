package com.example.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.preferences.PlayerSettings
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismBottomSheet
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismDivider
import com.example.ui.components.PrismSlider
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismTheme

@Composable
fun PlayerGestureSpeedHubSheet(
    settings: PlayerSettings,
    onSelectSpeed: (Float) -> Unit,
    onUpdateSeekDuration: (Int) -> Unit,
    onUpdateGestureSensitivity: (Float) -> Unit,
    onToggleGestureSetting: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    val scrollState = rememberScrollState()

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
            // Speed Preset Section
            PlayerSheetSectionLabel("Quick Speed Presets")
            PrismCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        speeds.take(4).forEach { spd ->
                            val selected = kotlin.math.abs(settings.defaultSpeed - spd) < 0.01f
                            Surface(
                                onClick = { onSelectSpeed(spd) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("speed_preset_$spd"),
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) colors.accentSoft else colors.surfaceSubtle,
                                border = BorderStroke(1.dp, if (selected) colors.accent else colors.borderSubtle)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${spd}x",
                                        color = if (selected) colors.accent else colors.textPrimary,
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
                            val selected = kotlin.math.abs(settings.defaultSpeed - spd) < 0.01f
                            Surface(
                                onClick = { onSelectSpeed(spd) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("speed_preset_$spd"),
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) colors.accentSoft else colors.surfaceSubtle,
                                border = BorderStroke(1.dp, if (selected) colors.accent else colors.borderSubtle)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${spd}x",
                                        color = if (selected) colors.accent else colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Seek Duration Section
            PlayerSheetSectionLabel("Double-Tap Seek Step")
            PrismCard {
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
                                .testTag("seek_step_${sec}s"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) colors.accentSoft else colors.surfaceSubtle,
                            border = BorderStroke(1.dp, if (selected) colors.accent else colors.borderSubtle)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${sec}s",
                                    color = if (selected) colors.accent else colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                        }
                    }
                }
            }

            // Gesture Sensitivity Section
            PlayerSheetSectionLabel("Gesture Sensitivity")
            PrismCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Swipe Sensitivity",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = OutfitFontFamily
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%.2fx", settings.gestureSensitivity),
                            color = colors.accent,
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
            }

            // Gesture Toggles Section
            PlayerSheetSectionLabel("Gesture Shortcuts")
            PrismCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    val colors = PrismTheme.colors
    Surface(
        onClick = { onCheckedChange(!checked) },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = if (checked) colors.accentSoft.copy(alpha = 0.5f) else colors.surfaceSubtle,
        border = BorderStroke(1.dp, if (checked) colors.accent.copy(alpha = 0.5f) else colors.borderSubtle)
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
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OutfitFontFamily
                )
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = PlusJakartaFontFamily
                )
            }
            PrismBadge(
                text = if (checked) "ON" else "OFF",
                color = if (checked) colors.accent else colors.textSecondary,
                containerColor = if (checked) colors.accentSoft else colors.surfaceElevated
            )
        }
    }
}
