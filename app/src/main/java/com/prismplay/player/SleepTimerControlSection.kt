package com.prismplay.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismTextField
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily

/**
 * Shared Sleep Timer controls used by both the Tools sheet and the Unified Player Menu.
 * Keeps presets (15m, 30m, 45m, 1h, 90m, End of Track), custom duration input, live status badge,
 * dimming notice, and lifecycle actions (Pause/Resume, Reset, Cancel/Dismiss) in one authoritative UI.
 */
@Composable
internal fun SleepTimerControlSection(
    state: PlayerUiState,
    customHoursInput: String,
    customMinutesInput: String,
    onCustomHoursChange: (String) -> Unit,
    onCustomMinutesChange: (String) -> Unit,
    onStartCustomSleepTimer: (Int, Int) -> Unit,
    onSetSleepTimerEndOfTrack: () -> Unit,
    onTogglePauseSleepTimer: () -> Unit,
    onResetSleepTimer: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeRemSec = state.sleepTimerRemainingSec
    val isCountdownActive = state.sleepTimerMode == SleepTimerMode.COUNTDOWN &&
        activeRemSec != null &&
        activeRemSec > 0L
    val isEndOfTrackActive = state.sleepTimerMode == SleepTimerMode.END_OF_TRACK
    val isTimerActive = isCountdownActive || isEndOfTrackActive
    val isExpired = state.sleepTimerExpired

    val statusText = when {
        isEndOfTrackActive -> "END OF TRACK • Waiting"
        isCountdownActive && state.sleepTimerIsPaused ->
            "PAUSED • ${formatSleepTimerCountdown(activeRemSec ?: 0L)}"
        isCountdownActive && state.isSleepTimerDimming ->
            "DIMMING • ${formatSleepTimerCountdown(activeRemSec ?: 0L)}"
        isCountdownActive ->
            "ACTIVE • ${formatSleepTimerCountdown(activeRemSec ?: 0L)}"
        isExpired -> "ENDED • Playback paused"
        else -> null
    }
    val statusColor = when {
        isCountdownActive && state.sleepTimerIsPaused -> PlayerPalette.warning
        isCountdownActive && state.isSleepTimerDimming -> PlayerPalette.warning
        isEndOfTrackActive -> PlayerPalette.accent
        isCountdownActive -> PlayerPalette.accent
        isExpired -> PlayerPalette.warning
        else -> PlayerPalette.textMuted
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PlayerSheetSectionLabel("Sleep Timer")
            if (statusText != null) {
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    modifier = Modifier.testTag("sleep_timer_countdown_label")
                )
            }
        }

        PlayerSheetCard {
            // Quick countdown preset chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h", 90 to "1.5h").forEach { (min, label) ->
                    val presetSec = min * 60L
                    PlayerOptionChip(
                        label = label,
                        selected = isCountdownActive && state.sleepTimerTotalSec == presetSec,
                        onClick = {
                            onCustomHoursChange((min / 60).toString())
                            onCustomMinutesChange((min % 60).toString())
                            onStartCustomSleepTimer(min / 60, min % 60)
                        },
                        useMonospace = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sleep_timer_preset_${min}m")
                    )
                }
            }

            // End of Track mode chip
            PlayerOptionChip(
                label = if (state.isLiveStream) "End of Track (Live N/A)" else "End of Track",
                selected = isEndOfTrackActive,
                onClick = {
                    if (!state.isLiveStream) {
                        onSetSleepTimerEndOfTrack()
                    }
                },
                useMonospace = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sleep_timer_preset_end_of_track")
            )

            // Custom Hours & Minutes Input Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "HOURS (0–24)",
                        color = PlayerPalette.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    PrismTextField(
                        value = customHoursInput,
                        onValueChange = { raw ->
                            onCustomHoursChange(raw.filter { it.isDigit() }.take(2))
                        },
                        placeholder = "0",
                        useMonospace = true,
                        darkSurface = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sleep_timer_hours_input")
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "MINUTES (0–59)",
                        color = PlayerPalette.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    PrismTextField(
                        value = customMinutesInput,
                        onValueChange = { raw ->
                            onCustomMinutesChange(raw.filter { it.isDigit() }.take(2))
                        },
                        placeholder = "25",
                        useMonospace = true,
                        darkSurface = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sleep_timer_minutes_input")
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(text = " ", fontSize = 12.sp)
                    PrismButton(
                        text = if (isTimerActive) "Update" else "Start",
                        onClick = {
                            val h = (customHoursInput.toIntOrNull() ?: 0).coerceIn(0, 24)
                            val m = (customMinutesInput.toIntOrNull() ?: 0).coerceIn(0, 59)
                            if (h > 0 || m > 0) {
                                onStartCustomSleepTimer(h, m)
                            }
                        },
                        modifier = Modifier.testTag("sleep_timer_start_button")
                    )
                }
            }

            // Lifecycle helper note
            Text(
                text = when {
                    isEndOfTrackActive ->
                        "Playback pauses automatically when this track ends (overrides Repeat One/All)."
                    isExpired ->
                        "Playback paused and player screen dimmed. Resume or dismiss to restore brightness."
                    else ->
                        "Dims only this player window in the last 30s and prevents next-track auto-play."
                },
                color = PlayerPalette.textMuted,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily,
                modifier = Modifier.padding(top = 2.dp)
            )

            if (isTimerActive || isExpired) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isCountdownActive) {
                        PrismButton(
                            text = if (state.sleepTimerIsPaused) "Resume" else "Pause",
                            style = PrismButtonStyle.TONAL,
                            onClick = onTogglePauseSleepTimer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sleep_timer_pause_resume_button")
                        )
                        PrismButton(
                            text = "Reset",
                            style = PrismButtonStyle.TONAL,
                            onClick = onResetSleepTimer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sleep_timer_reset_button")
                        )
                    }
                    PrismButton(
                        text = if (isExpired) "Dismiss" else "Cancel",
                        style = if (isExpired) PrismButtonStyle.TONAL else PrismButtonStyle.DESTRUCTIVE,
                        onClick = onCancelSleepTimer,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sleep_timer_cancel_button")
                    )
                }
            }
        }
    }
}
