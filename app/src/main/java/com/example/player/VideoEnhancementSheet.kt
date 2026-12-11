package com.example.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.PrismBottomSheet
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Interactive real-time Video Enhancement bottom sheet accessible directly from the player HUD.
 * Modifies live GPU shader / ColorMatrix rendering parameters with instant visual feedback.
 */
@Composable
fun VideoEnhancementSheet(
    config: VideoEnhancementConfig,
    capability: VideoEnhancementCapability,
    rememberAdjustments: Boolean,
    onSelectPreset: (VideoEnhancementPreset) -> Unit,
    onUpdateConfig: (VideoEnhancementConfig) -> Unit,
    onReset: () -> Unit,
    onToggleRememberAdjustments: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val safeConfig = config.clamped()

    PrismBottomSheet(
        title = "Video Enhancement",
        subtitle = "Real-time GPU picture adjustments & color presets",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("video_enhancement_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Pipeline status & quick reset row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PlayerPalette.surfaceElevated)
                        .border(1.dp, PlayerPalette.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoFixHigh,
                        contentDescription = null,
                        tint = if (capability.isPipelineSupported) PlayerPalette.accent else PlayerPalette.textMuted,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = capability.pipelineLabel,
                        color = PlayerPalette.textSecondary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PlayerPalette.surfaceElevated)
                        .border(1.dp, PlayerPalette.border, RoundedCornerShape(10.dp))
                        .clickable(onClick = onReset)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("video_enhancement_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = "Reset video enhancements",
                        tint = PlayerPalette.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Reset",
                        color = PlayerPalette.textPrimary,
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
            }

            if (!capability.isPipelineSupported && !capability.unavailableReason.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PlayerPalette.warning.copy(alpha = 0.14f))
                        .border(1.dp, PlayerPalette.warning.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                        .testTag("video_enhancement_unsupported_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = PlayerPalette.warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = capability.unavailableReason,
                        color = PlayerPalette.textPrimary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 12.sp
                    )
                }
            }

            // Preset selector chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Preset",
                    color = PlayerPalette.textSecondary,
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoEnhancementPreset.entries.forEach { preset ->
                        val selected = safeConfig.preset == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) PlayerPalette.accent else PlayerPalette.surfaceElevated
                                )
                                .border(
                                    1.dp,
                                    if (selected) PlayerPalette.accent else PlayerPalette.border,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(enabled = capability.isPipelineSupported) {
                                    if (preset == VideoEnhancementPreset.CUSTOM) {
                                        onUpdateConfig(safeConfig.copy(preset = VideoEnhancementPreset.CUSTOM))
                                    } else {
                                        onSelectPreset(preset)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("video_preset_${preset.id}")
                        ) {
                            Text(
                                text = preset.label,
                                color = if (selected) PlayerPalette.onAccent else PlayerPalette.textPrimary,
                                fontFamily = OutfitFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Independent video adjustment sliders
            EnhancementSliderRow(
                label = "Brightness",
                valueLabel = formatSignedPercent(safeConfig.brightness * 100f),
                value = safeConfig.brightness,
                valueRange = -0.50f..0.50f,
                enabled = capability.isPipelineSupported,
                testTag = "video_slider_brightness",
                onValueChange = { v -> onUpdateConfig(safeConfig.withManualAdjustment(brightness = v)) }
            )

            EnhancementSliderRow(
                label = "Contrast",
                valueLabel = "${(safeConfig.contrast * 100f).roundToInt()}%",
                value = safeConfig.contrast,
                valueRange = 0.50f..1.75f,
                enabled = capability.isPipelineSupported,
                testTag = "video_slider_contrast",
                onValueChange = { v -> onUpdateConfig(safeConfig.withManualAdjustment(contrast = v)) }
            )

            EnhancementSliderRow(
                label = "Saturation",
                valueLabel = "${(safeConfig.saturation * 100f).roundToInt()}%",
                value = safeConfig.saturation,
                valueRange = 0f..2.0f,
                enabled = capability.isPipelineSupported,
                testTag = "video_slider_saturation",
                onValueChange = { v -> onUpdateConfig(safeConfig.withManualAdjustment(saturation = v)) }
            )

            EnhancementSliderRow(
                label = "Gamma",
                valueLabel = String.format(Locale.US, "%.2f", safeConfig.gamma),
                value = safeConfig.gamma,
                valueRange = 0.50f..2.00f,
                enabled = capability.isPipelineSupported,
                testTag = "video_slider_gamma",
                onValueChange = { v -> onUpdateConfig(safeConfig.withManualAdjustment(gamma = v)) }
            )

            EnhancementSliderRow(
                label = "Color Temperature",
                valueLabel = when {
                    safeConfig.temperature > 0.02f -> "Warm +${(safeConfig.temperature * 100f).roundToInt()}"
                    safeConfig.temperature < -0.02f -> "Cool ${(safeConfig.temperature * 100f).roundToInt()}"
                    else -> "Neutral"
                },
                value = safeConfig.temperature,
                valueRange = -1.0f..1.0f,
                enabled = capability.isPipelineSupported,
                testTag = "video_slider_temperature",
                onValueChange = { v -> onUpdateConfig(safeConfig.withManualAdjustment(temperature = v)) }
            )

            EnhancementSliderRow(
                label = "Sharpening",
                valueLabel = if (capability.isSharpeningSupported) {
                    "${(safeConfig.sharpening * 100f).roundToInt()}%"
                } else {
                    "Unsupported"
                },
                value = if (capability.isSharpeningSupported) safeConfig.sharpening else 0f,
                valueRange = 0f..1.0f,
                enabled = capability.isPipelineSupported && capability.isSharpeningSupported,
                helperText = capability.sharpeningUnavailableReason,
                testTag = "video_slider_sharpening",
                onValueChange = { v -> onUpdateConfig(safeConfig.withManualAdjustment(sharpening = v)) }
            )

            // Remember adjustments toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PlayerPalette.surfaceElevated)
                    .border(1.dp, PlayerPalette.border, RoundedCornerShape(12.dp))
                    .clickable { onToggleRememberAdjustments(!rememberAdjustments) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("video_enhancement_remember_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Remember Video Adjustments",
                        color = PlayerPalette.textPrimary,
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Keep color profile for future videos",
                        color = PlayerPalette.textSecondary,
                        fontFamily = OutfitFontFamily,
                        fontSize = 11.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = rememberAdjustments,
                    onCheckedChange = onToggleRememberAdjustments,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = PlayerPalette.onAccent,
                        checkedTrackColor = PlayerPalette.accent
                    )
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun EnhancementSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    testTag: String,
    helperText: String? = null,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = if (enabled) PlayerPalette.textPrimary else PlayerPalette.textMuted,
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp
            )
            Text(
                text = valueLabel,
                color = if (enabled) PlayerPalette.accent else PlayerPalette.textMuted,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = PlayerPalette.accent,
                activeTrackColor = PlayerPalette.accent,
                inactiveTrackColor = PlayerPalette.border,
                disabledThumbColor = PlayerPalette.textMuted,
                disabledActiveTrackColor = PlayerPalette.border
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
        if (!helperText.isNullOrBlank()) {
            Text(
                text = helperText,
                color = PlayerPalette.textMuted,
                fontFamily = OutfitFontFamily,
                fontSize = 10.sp
            )
        }
    }
}

private fun formatSignedPercent(value: Float): String {
    val rounded = value.roundToInt()
    return when {
        rounded > 0 -> "+$rounded%"
        else -> "$rounded%"
    }
}
