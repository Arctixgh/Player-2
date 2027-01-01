package com.prismplay.player

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Standard ISO 10-band center frequencies (Hz) from sub-bass (31 Hz) to air/brilliance (16 kHz).
 */
val EQUALIZER_BAND_FREQUENCIES_HZ: List<Int> = listOf(
    31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000
)

val EQUALIZER_BAND_LABELS: List<String> = listOf(
    "31Hz", "62Hz", "125Hz", "250Hz", "500Hz", "1kHz", "2kHz", "4kHz", "8kHz", "16kHz"
)

private val DYNAMICS_PRE_EQ_CUTOFF_HZ: FloatArray = floatArrayOf(
    44f, 88f, 177f, 355f, 710f, 1420f, 2840f, 5680f, 11360f, 22000f
)

const val EQ_BAND_COUNT = 10
const val EQ_MIN_GAIN_DB = -12.0f
const val EQ_MAX_GAIN_DB = 12.0f

enum class EqualizerPreset(
    val id: String,
    val label: String,
    val defaultBandsDb: List<Float>,
    val suggestedBassBoostPercent: Int = 0
) {
    NORMAL(
        id = "NORMAL",
        label = "Normal",
        defaultBandsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        suggestedBassBoostPercent = 0
    ),
    BASS_BOOST(
        id = "BASS_BOOST",
        label = "Bass Boost",
        defaultBandsDb = listOf(6.5f, 6.0f, 5.0f, 3.0f, 1.0f, 0.0f, 0.0f, 0.5f, 1.0f, 1.0f),
        suggestedBassBoostPercent = 65
    ),
    POP(
        id = "POP",
        label = "Pop",
        defaultBandsDb = listOf(-1.5f, 0.5f, 2.5f, 4.0f, 3.5f, 1.5f, -0.5f, 1.5f, 3.0f, 3.5f),
        suggestedBassBoostPercent = 20
    ),
    ROCK(
        id = "ROCK",
        label = "Rock",
        defaultBandsDb = listOf(5.0f, 4.0f, 2.5f, 0.5f, -1.5f, -1.0f, 1.5f, 3.5f, 4.5f, 5.0f),
        suggestedBassBoostPercent = 35
    ),
    CLASSICAL(
        id = "CLASSICAL",
        label = "Classical",
        defaultBandsDb = listOf(4.5f, 3.5f, 2.0f, 1.0f, -1.0f, 0.0f, 1.5f, 3.0f, 4.0f, 4.5f),
        suggestedBassBoostPercent = 10
    ),
    JAZZ(
        id = "JAZZ",
        label = "Jazz",
        defaultBandsDb = listOf(3.5f, 2.5f, 1.5f, 2.5f, -1.5f, -1.5f, 0.5f, 2.0f, 3.5f, 4.0f),
        suggestedBassBoostPercent = 20
    ),
    VOCAL(
        id = "VOCAL",
        label = "Vocal",
        defaultBandsDb = listOf(-3.0f, -2.0f, -0.5f, 2.0f, 4.5f, 5.5f, 4.5f, 2.5f, 0.5f, -1.0f),
        suggestedBassBoostPercent = 0
    ),
    DANCE(
        id = "DANCE",
        label = "Dance",
        defaultBandsDb = listOf(6.0f, 5.5f, 3.5f, 0.5f, 1.5f, 3.0f, 3.5f, 2.0f, 3.5f, 4.5f),
        suggestedBassBoostPercent = 55
    ),
    TREBLE_BOOST(
        id = "TREBLE_BOOST",
        label = "Treble Boost",
        defaultBandsDb = listOf(-1.0f, -0.5f, 0.0f, 0.0f, 0.5f, 1.5f, 3.5f, 5.5f, 7.0f, 8.0f),
        suggestedBassBoostPercent = 0
    ),
    CUSTOM(
        id = "CUSTOM",
        label = "Custom",
        defaultBandsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        suggestedBassBoostPercent = 0
    );

    companion object {
        fun fromId(rawId: String?): EqualizerPreset {
            if (rawId.isNullOrBlank()) return NORMAL
            val normalized = rawId.trim().uppercase()
            return entries.firstOrNull {
                it.id.equals(normalized, ignoreCase = true) ||
                    it.name.equals(normalized, ignoreCase = true) ||
                    it.label.equals(rawId.trim(), ignoreCase = true)
            } ?: NORMAL
        }
    }
}

data class EqualizerState(
    val enabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.NORMAL,
    val bandLevelsDb: List<Float> = EqualizerPreset.NORMAL.defaultBandsDb,
    val customBandLevelsDb: List<Float> = EqualizerPreset.NORMAL.defaultBandsDb,
    val bassBoostPercent: Int = 0,
    val dspBackendLabel: String = "Standby",
    val dspAvailable: Boolean = true
) {
    val activeBandLevelsDb: List<Float>
        get() = AudioEqualizerMath.sanitizeBandLevels(bandLevelsDb)
}

object AudioEqualizerMath {

    fun sanitizeBandLevels(raw: List<Float>): List<Float> {
        return List(EQ_BAND_COUNT) { idx ->
            val v = raw.getOrNull(idx) ?: 0f
            val safe = if (v.isFinite()) v else 0f
            snapGainDb(safe)
        }
    }

    fun parseBandLevelsString(raw: String?): List<Float> {
        if (raw.isNullOrBlank()) return EqualizerPreset.NORMAL.defaultBandsDb
        val parsed = raw.split(",").mapNotNull { token ->
            token.trim().toFloatOrNull()
        }
        return sanitizeBandLevels(parsed)
    }

    fun serializeBandLevels(bands: List<Float>): String {
        return sanitizeBandLevels(bands).joinToString(",") {
            String.format(java.util.Locale.US, "%.1f", it)
        }
    }

    fun snapGainDb(gainDb: Float): Float {
        val clamped = gainDb.coerceIn(EQ_MIN_GAIN_DB, EQ_MAX_GAIN_DB)
        return ((clamped * 2f).roundToInt() / 2f).coerceIn(EQ_MIN_GAIN_DB, EQ_MAX_GAIN_DB)
    }

    fun formatGainDb(gainDb: Float): String {
        val snapped = snapGainDb(gainDb)
        return when {
            snapped > 0.05f -> "+${String.format(java.util.Locale.US, "%.1f", snapped)}"
            snapped < -0.05f -> String.format(java.util.Locale.US, "%.1f", snapped)
            else -> "0.0"
        }
    }

    fun applyPreset(
        current: EqualizerState,
        preset: EqualizerPreset
    ): EqualizerState {
        return if (preset == EqualizerPreset.CUSTOM) {
            val custom = sanitizeBandLevels(current.customBandLevelsDb)
            current.copy(
                preset = EqualizerPreset.CUSTOM,
                bandLevelsDb = custom
            )
        } else {
            val curve = sanitizeBandLevels(preset.defaultBandsDb)
            current.copy(
                preset = preset,
                bandLevelsDb = curve,
                bassBoostPercent = preset.suggestedBassBoostPercent.coerceIn(0, 100)
            )
        }
    }

    /**
     * Adjusts an individual EQ band and automatically switches the preset to [EqualizerPreset.CUSTOM].
     */
    fun updateSingleBand(
        current: EqualizerState,
        bandIndex: Int,
        newGainDb: Float
    ): EqualizerState {
        if (bandIndex !in 0 until EQ_BAND_COUNT) return current
        val next = sanitizeBandLevels(current.bandLevelsDb).toMutableList()
        next[bandIndex] = snapGainDb(newGainDb)
        return current.copy(
            preset = EqualizerPreset.CUSTOM,
            bandLevelsDb = next,
            customBandLevelsDb = next
        )
    }

    fun updateBassBoost(
        current: EqualizerState,
        percent: Int
    ): EqualizerState {
        return current.copy(
            bassBoostPercent = percent.coerceIn(0, 100)
        )
    }

    fun reset(): EqualizerState {
        val zeroed = sanitizeBandLevels(EqualizerPreset.NORMAL.defaultBandsDb)
        return EqualizerState(
            enabled = true,
            preset = EqualizerPreset.NORMAL,
            bandLevelsDb = zeroed,
            customBandLevelsDb = zeroed,
            bassBoostPercent = 0
        )
    }

    /**
     * Logarithmically interpolates a gain in dB at any center frequency [targetFreqHz] from our
     * 10 ISO bands (`31 Hz .. 16 kHz`), used when hardware only exposes a legacy N-band [Equalizer].
     */
    fun interpolateGainForFrequencyHz(
        targetFreqHz: Float,
        tenBandLevelsDb: List<Float>
    ): Float {
        val bands = sanitizeBandLevels(tenBandLevelsDb)
        val safeFreq = targetFreqHz.coerceAtLeast(1f)
        val firstFreq = EQUALIZER_BAND_FREQUENCIES_HZ.first().toFloat()
        val lastFreq = EQUALIZER_BAND_FREQUENCIES_HZ.last().toFloat()
        if (safeFreq <= firstFreq) return bands.first()
        if (safeFreq >= lastFreq) return bands.last()

        val logTarget = ln(safeFreq.toDouble())
        for (i in 0 until EQUALIZER_BAND_FREQUENCIES_HZ.lastIndex) {
            val f0 = EQUALIZER_BAND_FREQUENCIES_HZ[i].toFloat()
            val f1 = EQUALIZER_BAND_FREQUENCIES_HZ[i + 1].toFloat()
            if (safeFreq in f0..f1) {
                val log0 = ln(f0.toDouble())
                val log1 = ln(f1.toDouble())
                val t = if (abs(log1 - log0) > 1e-6) {
                    ((logTarget - log0) / (log1 - log0)).toFloat().coerceIn(0f, 1f)
                } else {
                    0f
                }
                return bands[i] + (bands[i + 1] - bands[i]) * t
            }
        }
        return 0f
    }

    /**
     * Converts a desired gain in dB into hardware millibels (`1 dB = 100 mB`) clamped to device range.
     */
    fun dbToClampedMillibels(gainDb: Float, minMb: Short, maxMb: Short): Short {
        val targetMb = (gainDb * 100f).roundToInt()
        val minVal = minOf(minMb.toInt(), maxMb.toInt())
        val maxVal = maxOf(minMb.toInt(), maxMb.toInt())
        return targetMb.coerceIn(minVal, maxVal).toShort()
    }
}

/**
 * Real-time Android AudioFX controller binding a true 10-band Equalizer and dedicated Bass Booster
 * to the active ExoPlayer [audioSessionId].
 *
 * - On Android 9+ (API 28+), uses [DynamicsProcessing] configured with a 10-band Pre-EQ (`31 Hz .. 16 kHz`)
 *   and built-in output limiter for distortion-free multi-band gain, paired with hardware [BassBoost]
 *   (and software sub-bass shelf fallback if hardware BassBoost cannot attach).
 * - On Android 7–8.1 (API 24–27), uses [Equalizer] with logarithmic frequency interpolation across
 *   our 10 bands paired with [BassBoost].
 */
class AudioEqualizerDspController {

    private var attachedSessionId: Int = -1
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var legacyEqualizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    var activeBackendLabel: String = "Standby"
        private set

    var isDspAvailable: Boolean = true
        private set

    fun attachAndApply(
        audioSessionId: Int,
        state: EqualizerState,
        isMuted: Boolean
    ): Pair<String, Boolean> {
        if (audioSessionId <= 0) {
            release()
            activeBackendLabel = "Awaiting audio session"
            isDspAvailable = true
            return activeBackendLabel to isDspAvailable
        }

        if (attachedSessionId != audioSessionId) {
            release()
            attachedSessionId = audioSessionId
            initializeEffectsForSession(audioSessionId)
        }

        applyCurrentParameters(state, isMuted)
        return activeBackendLabel to isDspAvailable
    }

    private fun initializeEffectsForSession(sessionId: Int) {
        var dpOk = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dpOk = try {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    true,
                    EQ_BAND_COUNT,
                    false,
                    0,
                    false,
                    0,
                    true
                ).build()
                val dp = DynamicsProcessing(0, sessionId, config)
                for (bandIdx in 0 until EQ_BAND_COUNT) {
                    dp.setPreEqBandByChannelIndex(
                        0,
                        bandIdx,
                        DynamicsProcessing.EqBand(true, DYNAMICS_PRE_EQ_CUTOFF_HZ[bandIdx], 0f)
                    )
                    dp.setPreEqBandByChannelIndex(
                        1,
                        bandIdx,
                        DynamicsProcessing.EqBand(true, DYNAMICS_PRE_EQ_CUTOFF_HZ[bandIdx], 0f)
                    )
                }
                dynamicsProcessing = dp
                true
            } catch (t: Throwable) {
                AppLogger.warn(
                    category = LogCategory.PLAYER,
                    component = "AudioEqualizer",
                    message = "DynamicsProcessing unavailable on session=$sessionId, using Equalizer fallback",
                    details = t.message.orEmpty()
                )
                releaseDynamicsProcessing()
                false
            }
        }

        if (!dpOk) {
            try {
                legacyEqualizer = Equalizer(0, sessionId)
            } catch (t: Throwable) {
                AppLogger.warn(
                    category = LogCategory.PLAYER,
                    component = "AudioEqualizer",
                    message = "Legacy Equalizer unavailable on session=$sessionId",
                    details = t.message.orEmpty()
                )
                releaseLegacyEqualizer()
            }
        }

        try {
            bassBoost = BassBoost(0, sessionId)
        } catch (t: Throwable) {
            AppLogger.warn(
                category = LogCategory.PLAYER,
                component = "AudioEqualizer",
                message = "Hardware BassBoost unavailable on session=$sessionId (using low-band shelf)",
                details = t.message.orEmpty()
            )
            releaseBassBoost()
        }

        val hasAnyEq = dynamicsProcessing != null || legacyEqualizer != null
        val hasAnyBass = bassBoost != null || dynamicsProcessing != null || legacyEqualizer != null
        isDspAvailable = hasAnyEq || hasAnyBass
        activeBackendLabel = when {
            dynamicsProcessing != null && bassBoost != null -> "10-Band DSP + BassBoost"
            dynamicsProcessing != null -> "10-Band DSP"
            legacyEqualizer != null && bassBoost != null -> "${legacyEqualizer?.numberOfBands ?: 5}-Band EQ + BassBoost"
            legacyEqualizer != null -> "${legacyEqualizer?.numberOfBands ?: 5}-Band EQ"
            bassBoost != null -> "BassBoost DSP"
            else -> "Unavailable on current output"
        }
    }

    private fun applyCurrentParameters(state: EqualizerState, isMuted: Boolean) {
        val active = state.enabled && !isMuted
        val bands = state.activeBandLevelsDb
        val bassPct = state.bassBoostPercent.coerceIn(0, 100)

        // When hardware BassBoost isn't available, synthesize crisp low-frequency weight on 31Hz/62Hz/125Hz
        val hasHardwareBass = bassBoost != null
        val softwareBassBoostDb = if (!hasHardwareBass && active && bassPct > 0) {
            (bassPct / 100f) * 6.0f
        } else {
            0f
        }

        dynamicsProcessing?.let { dp ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    dp.enabled = active
                    for (bandIdx in 0 until EQ_BAND_COUNT) {
                        val extraBass = when (bandIdx) {
                            0 -> softwareBassBoostDb
                            1 -> softwareBassBoostDb * 0.8f
                            2 -> softwareBassBoostDb * 0.45f
                            else -> 0f
                        }
                        val effectiveGain = if (active) {
                            (bands[bandIdx] + extraBass).coerceIn(-15f, 15f)
                        } else {
                            0f
                        }
                        val eqBand = DynamicsProcessing.EqBand(
                            active,
                            DYNAMICS_PRE_EQ_CUTOFF_HZ[bandIdx],
                            effectiveGain
                        )
                        dp.setPreEqBandByChannelIndex(0, bandIdx, eqBand)
                        dp.setPreEqBandByChannelIndex(1, bandIdx, eqBand)
                    }
                }
            } catch (_: Throwable) {
            }
        }

        legacyEqualizer?.let { eq ->
            try {
                eq.enabled = active
                val numBands = eq.numberOfBands.toInt().coerceAtLeast(0)
                val range = eq.bandLevelRange
                val minMb = range.getOrElse(0) { (-1500).toShort() }
                val maxMb = range.getOrElse(1) { 1500.toShort() }
                for (b in 0 until numBands) {
                    val centerHz = (eq.getCenterFreq(b.toShort()) / 1000f).coerceAtLeast(20f)
                    val baseGain = if (active) {
                        AudioEqualizerMath.interpolateGainForFrequencyHz(centerHz, bands)
                    } else {
                        0f
                    }
                    val extraBass = if (active && centerHz <= 140f) {
                        softwareBassBoostDb * (1f - (centerHz / 160f)).coerceIn(0.3f, 1f)
                    } else {
                        0f
                    }
                    val mb = AudioEqualizerMath.dbToClampedMillibels(baseGain + extraBass, minMb, maxMb)
                    eq.setBandLevel(b.toShort(), mb)
                }
            } catch (_: Throwable) {
            }
        }

        bassBoost?.let { bb ->
            try {
                val strength = if (active && bassPct > 0) {
                    (bassPct * 10).coerceIn(0, 1000).toShort()
                } else {
                    0.toShort()
                }
                if (bb.strengthSupported) {
                    bb.setStrength(strength)
                }
                bb.enabled = active && bassPct > 0
            } catch (_: Throwable) {
            }
        }
    }

    fun release() {
        releaseDynamicsProcessing()
        releaseLegacyEqualizer()
        releaseBassBoost()
        attachedSessionId = -1
        activeBackendLabel = "Standby"
    }

    private fun releaseDynamicsProcessing() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dynamicsProcessing?.enabled = false
                dynamicsProcessing?.release()
            }
        } catch (_: Throwable) {
        }
        dynamicsProcessing = null
    }

    private fun releaseLegacyEqualizer() {
        try {
            legacyEqualizer?.enabled = false
            legacyEqualizer?.release()
        } catch (_: Throwable) {
        }
        legacyEqualizer = null
    }

    private fun releaseBassBoost() {
        try {
            bassBoost?.enabled = false
            bassBoost?.release()
        } catch (_: Throwable) {
        }
        bassBoost = null
    }
}
