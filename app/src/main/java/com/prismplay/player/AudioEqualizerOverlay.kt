package com.prismplay.player

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.ui.components.LocalSheetWideLayout
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismSlider
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily
import kotlin.math.roundToInt

@Composable
fun AudioEqualizerSheet(
    equalizerState: EqualizerState,
    isMuted: Boolean = false,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onChangeBandGain: (Int, Float) -> Unit,
    onChangeBassBoost: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val bands = equalizerState.activeBandLevelsDb
    val isEnabled = equalizerState.enabled

    PrismBottomSheet(
        title = "10-Band Audio Equalizer",
        subtitle = "Real-time acoustic curve, 10 presets & dedicated bass booster",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        val isWide = LocalSheetWideLayout.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("audio_equalizer_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Power Toggle + Preset Badge + Reset Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = PlayerPalette.surfaceSubtle,
                border = BorderStroke(
                    1.dp,
                    if (isEnabled) PlayerPalette.accent.copy(alpha = 0.5f) else PlayerPalette.border
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val powerTint by animateColorAsState(
                        targetValue = if (isEnabled) PlayerPalette.accent else PlayerPalette.textMuted,
                        animationSpec = tween(160),
                        label = "eqPowerColor"
                    )
                    Surface(
                        onClick = { onToggleEnabled(!isEnabled) },
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .testTag("eq_power_toggle"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isEnabled) PlayerPalette.accentSoft else PlayerPalette.surfaceElevated,
                        border = BorderStroke(1.dp, if (isEnabled) PlayerPalette.accent else PlayerPalette.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_power_settings_new),
                                contentDescription = if (isEnabled) "Turn Equalizer Off" else "Turn Equalizer On",
                                tint = powerTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isEnabled) "EQ ON" else "EQ OFF",
                                color = if (isEnabled) PlayerPalette.accent else PlayerPalette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Preset: ${equalizerState.preset.label}",
                            color = PlayerPalette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("eq_active_preset_label")
                        )
                        Text(
                            text = when {
                                isMuted -> "Audio muted • adjustments saved"
                                !isEnabled -> "Bypassed • tap EQ ON to process audio"
                                else -> equalizerState.dspBackendLabel
                            },
                            color = if (isMuted) PlayerPalette.warning else PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        onClick = onReset,
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .testTag("eq_reset_button"),
                        shape = RoundedCornerShape(10.dp),
                        color = PlayerPalette.surfaceElevated,
                        border = BorderStroke(1.dp, PlayerPalette.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Reset Equalizer",
                                tint = PlayerPalette.textPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Reset",
                                color = PlayerPalette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 2. 10 Equalizer Presets Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "EQUALIZER PRESETS",
                    color = PlayerPalette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 0.7.sp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("eq_presets_row"),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    EqualizerPreset.entries.forEach { preset ->
                        val selected = equalizerState.preset == preset
                        Surface(
                            onClick = { onSelectPreset(preset) },
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("eq_preset_${preset.id.lowercase()}"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) PlayerPalette.accentSoft else PlayerPalette.surfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) PlayerPalette.accent else PlayerPalette.border
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.label,
                                    color = if (selected) PlayerPalette.accent else PlayerPalette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // 3. Responsive 10-Band Slider Console + Bass Booster
            val slidersBlock: @Composable () -> Unit = {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = PlayerPalette.surfaceSubtle,
                    border = BorderStroke(1.dp, PlayerPalette.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .alpha(if (isEnabled) 1f else 0.72f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_equalizer),
                                    contentDescription = null,
                                    tint = PlayerPalette.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "10-Band Frequency Curve",
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = OutfitFontFamily
                                )
                            }
                            Text(
                                text = "+12 dB / -12 dB",
                                color = PlayerPalette.textMuted,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val useEvenSpread = maxWidth >= 480.dp
                            val sliderHeight = if (isWide) 152.dp else 164.dp
                            val bandRowModifier = if (useEvenSpread) {
                                Modifier.fillMaxWidth()
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            }

                            Row(
                                modifier = bandRowModifier,
                                horizontalArrangement = if (useEvenSpread) {
                                    Arrangement.spacedBy(4.dp)
                                } else {
                                    Arrangement.spacedBy(6.dp)
                                }
                            ) {
                                for (idx in 0 until EQ_BAND_COUNT) {
                                    val colMod = if (useEvenSpread) {
                                        Modifier.weight(1f)
                                    } else {
                                        Modifier.width(48.dp)
                                    }
                                    EqualizerBandSliderColumn(
                                        bandIndex = idx,
                                        frequencyLabel = EQUALIZER_BAND_LABELS[idx],
                                        gainDb = bands.getOrElse(idx) { 0f },
                                        enabled = isEnabled,
                                        sliderHeight = sliderHeight,
                                        onGainChange = { newGain ->
                                            onChangeBandGain(idx, newGain)
                                        },
                                        modifier = colMod
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val bassBoosterCard: @Composable () -> Unit = {
                val bassPct = equalizerState.bassBoostPercent.coerceIn(0, 100)
                val bassActive = isEnabled && bassPct > 0
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = PlayerPalette.surfaceSubtle,
                    border = BorderStroke(
                        1.dp,
                        if (bassActive) PlayerPalette.warning.copy(alpha = 0.55f) else PlayerPalette.border
                    )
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_speaker),
                                    contentDescription = null,
                                    tint = if (bassActive) PlayerPalette.warning else PlayerPalette.accent,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = "Bass Booster",
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = OutfitFontFamily
                                )
                            }
                            Text(
                                text = "$bassPct%",
                                color = if (bassActive) PlayerPalette.warning else PlayerPalette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier.testTag("eq_bass_boost_value")
                            )
                        }

                        PrismSlider(
                            value = bassPct / 100f,
                            onValueChange = { fraction ->
                                val nextPct = (fraction.coerceIn(0f, 1f) * 100f).roundToInt().coerceIn(0, 100)
                                onChangeBassBoost(nextPct)
                            },
                            accentColor = if (bassActive) PlayerPalette.warning else PlayerPalette.accent,
                            trackColor = PlayerPalette.trackInactive,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("eq_bass_boost_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0, 25, 50, 75, 100).forEach { presetPct ->
                                val selected = bassPct == presetPct
                                val chipColor = if (presetPct > 0) PlayerPalette.warning else PlayerPalette.accent
                                Surface(
                                    onClick = { onChangeBassBoost(presetPct) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 38.dp)
                                        .testTag("eq_bass_chip_$presetPct"),
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (selected) chipColor.copy(alpha = 0.18f) else PlayerPalette.surfaceElevated,
                                    border = BorderStroke(1.dp, if (selected) chipColor else PlayerPalette.border)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "$presetPct%",
                                            color = if (selected) chipColor else PlayerPalette.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(modifier = Modifier.weight(1.35f)) {
                        slidersBlock()
                    }
                    Box(modifier = Modifier.weight(0.85f)) {
                        bassBoosterCard()
                    }
                }
            } else {
                slidersBlock()
                bassBoosterCard()
            }
        }
    }
}

@Composable
private fun EqualizerBandSliderColumn(
    bandIndex: Int,
    frequencyLabel: String,
    gainDb: Float,
    enabled: Boolean,
    sliderHeight: androidx.compose.ui.unit.Dp,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val normalized = ((gainDb - EQ_MIN_GAIN_DB) / (EQ_MAX_GAIN_DB - EQ_MIN_GAIN_DB)).coerceIn(0f, 1f)
    val animatedNormalized by animateFloatAsState(
        targetValue = normalized,
        animationSpec = tween(durationMillis = 85),
        label = "eqBandAnim$bandIndex"
    )
    var dragRatio by remember { mutableFloatStateOf(normalized) }
    val activeAccent = when {
        !enabled -> PlayerPalette.textMuted
        gainDb > 0.05f -> PlayerPalette.accent
        gainDb < -0.05f -> PlayerPalette.warning
        else -> Color.White.copy(alpha = 0.85f)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = AudioEqualizerMath.formatGainDb(gainDb),
            color = if (enabled && kotlin.math.abs(gainDb) > 0.05f) activeAccent else PlayerPalette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.testTag("eq_band_value_$bandIndex")
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(min = 48.dp)
                .height(sliderHeight)
                .clip(RoundedCornerShape(12.dp))
                .semantics {
                    contentDescription = "$frequencyLabel equalizer band"
                    stateDescription = "${AudioEqualizerMath.formatGainDb(gainDb)} dB"
                }
                .testTag("eq_band_slider_$bandIndex")
                .pointerInput(bandIndex, normalized) {
                    detectTapGestures { offset ->
                        val fraction = (1f - (offset.y / size.height.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)
                        val db = EQ_MIN_GAIN_DB + fraction * (EQ_MAX_GAIN_DB - EQ_MIN_GAIN_DB)
                        onGainChange(AudioEqualizerMath.snapGainDb(db))
                    }
                }
                .pointerInput(bandIndex) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val fraction = (1f - (offset.y / size.height.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)
                            dragRatio = fraction
                            val db = EQ_MIN_GAIN_DB + fraction * (EQ_MAX_GAIN_DB - EQ_MIN_GAIN_DB)
                            onGainChange(AudioEqualizerMath.snapGainDb(db))
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            dragRatio = (dragRatio - (dragAmount.y / h)).coerceIn(0f, 1f)
                            val db = EQ_MIN_GAIN_DB + dragRatio * (EQ_MAX_GAIN_DB - EQ_MIN_GAIN_DB)
                            onGainChange(AudioEqualizerMath.snapGainDb(db))
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val trackInactiveColor = PlayerPalette.trackInactive
            val borderStrongColor = PlayerPalette.borderStrong
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackW = 5.dp.toPx()
                val centerX = size.width / 2f
                val padV = 10.dp.toPx()
                val usableH = (size.height - padV * 2f).coerceAtLeast(1f)
                val topY = padV
                val bottomY = padV + usableH
                val midY = topY + usableH * 0.5f
                val knobY = bottomY - usableH * animatedNormalized

                // Background rail
                drawRoundRect(
                    color = trackInactiveColor,
                    topLeft = Offset(centerX - trackW / 2f, topY),
                    size = Size(trackW, usableH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )

                // Zero dB center tick mark
                drawLine(
                    color = borderStrongColor,
                    start = Offset(centerX - 10.dp.toPx(), midY),
                    end = Offset(centerX + 10.dp.toPx(), midY),
                    strokeWidth = 1.2.dp.toPx()
                )

                // Active gain fill extending from 0 dB center line to current knob
                val fillTop = minOf(midY, knobY)
                val fillH = kotlin.math.abs(knobY - midY)
                if (fillH > 1f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(activeAccent, activeAccent.copy(alpha = 0.65f))
                        ),
                        topLeft = Offset(centerX - trackW / 2f, fillTop),
                        size = Size(trackW, fillH),
                        cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                    )
                }

                // Thumb glow + thumb disc
                drawCircle(
                    color = activeAccent.copy(alpha = if (enabled) 0.25f else 0.1f),
                    radius = 12.dp.toPx(),
                    center = Offset(centerX, knobY)
                )
                drawCircle(
                    color = Color.White,
                    radius = 7.dp.toPx(),
                    center = Offset(centerX, knobY)
                )
                drawCircle(
                    color = activeAccent,
                    radius = 4.dp.toPx(),
                    center = Offset(centerX, knobY)
                )
            }
        }

        Text(
            text = frequencyLabel,
            color = PlayerPalette.textMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = JetBrainsMonoFontFamily,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
