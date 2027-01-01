package com.prismplay.player

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.TextureView
import android.view.View
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlin.math.abs
import kotlin.math.pow

/**
 * Preset color & visual enhancement profiles for real-time video rendering.
 */
enum class VideoEnhancementPreset(
    val id: String,
    val label: String,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val gamma: Float,
    val temperature: Float,
    val sharpening: Float
) {
    NORMAL(
        id = "normal",
        label = "Normal",
        brightness = 0f,
        contrast = 1.0f,
        saturation = 1.0f,
        gamma = 1.0f,
        temperature = 0f,
        sharpening = 0f
    ),
    VIVID(
        id = "vivid",
        label = "Vivid",
        brightness = 0.04f,
        contrast = 1.16f,
        saturation = 1.32f,
        gamma = 1.04f,
        temperature = 0.06f,
        sharpening = 0.25f
    ),
    CINEMA(
        id = "cinema",
        label = "Cinema",
        brightness = -0.02f,
        contrast = 1.12f,
        saturation = 0.94f,
        gamma = 0.92f,
        temperature = 0.14f,
        sharpening = 0.10f
    ),
    WARM(
        id = "warm",
        label = "Warm",
        brightness = 0.02f,
        contrast = 1.04f,
        saturation = 1.08f,
        gamma = 1.02f,
        temperature = 0.42f,
        sharpening = 0f
    ),
    COOL(
        id = "cool",
        label = "Cool",
        brightness = 0.02f,
        contrast = 1.06f,
        saturation = 1.05f,
        gamma = 1.0f,
        temperature = -0.42f,
        sharpening = 0.10f
    ),
    CUSTOM(
        id = "custom",
        label = "Custom",
        brightness = 0f,
        contrast = 1.0f,
        saturation = 1.0f,
        gamma = 1.0f,
        temperature = 0f,
        sharpening = 0f
    );

    companion object {
        fun fromId(id: String?): VideoEnhancementPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
                ?: NORMAL
    }
}

/**
 * Quick presets for the independent Night Mode (Low Brightness) video filter.
 * Values represent luminance reduction intensity from 0% (none) to 100% (maximum dimming).
 */
enum class NightModePreset(
    val id: String,
    val label: String,
    val intensityPercent: Int,
    val description: String
) {
    DIM(
        id = "dim",
        label = "Dim",
        intensityPercent = 30,
        description = "Slightly reduce video brightness"
    ),
    NIGHT(
        id = "night",
        label = "Night",
        intensityPercent = 60,
        description = "Comfortable brightness for nighttime viewing"
    ),
    DEEP_NIGHT(
        id = "deep_night",
        label = "Deep Night",
        intensityPercent = 88,
        description = "Ultra-low brightness for a completely dark room"
    );

    val intensity: Float get() = intensityPercent / 100f

    companion object {
        fun matchingPreset(intensity: Float): NightModePreset? {
            val pct = (intensity.coerceIn(0f, 1f) * 100f).toInt()
            return entries.firstOrNull { abs(it.intensityPercent - pct) <= 1 }
        }
    }
}

/**
 * Full real-time video enhancement parameter snapshot.
 * Ranges:
 * - brightness: -0.50f .. +0.50f (0f = neutral)
 * - contrast: 0.50f .. 1.75f (1f = neutral)
 * - saturation: 0.0f .. 2.0f (1f = neutral)
 * - gamma: 0.50f .. 2.00f (1f = neutral)
 * - temperature: -1.0f (cool) .. +1.0f (warm) (0f = neutral)
 * - sharpening: 0.0f .. 1.0f (0f = off; GPU AGSL shader on Android 13+)
 * - nightModeEnabled: Independent Low Brightness (Night Mode) video filter toggle
 * - nightModeIntensity: 0.0f .. 1.0f (0% .. 100% brightness reduction independent of Warm Filter & system brightness)
 */
data class VideoEnhancementConfig(
    val preset: VideoEnhancementPreset = VideoEnhancementPreset.NORMAL,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val gamma: Float = 1f,
    val temperature: Float = 0f,
    val sharpening: Float = 0f,
    val nightModeEnabled: Boolean = false,
    val nightModeIntensity: Float = NightModePreset.NIGHT.intensity
) {
    val isNightModeActive: Boolean
        get() = nightModeEnabled && nightModeIntensity.coerceIn(0f, 1f) > 0.005f

    val nightModeIntensityPercent: Int
        get() = (nightModeIntensity.coerceIn(0f, 1f) * 100f).toInt()

    fun clamped(): VideoEnhancementConfig = copy(
        brightness = brightness.coerceIn(-0.50f, 0.50f),
        contrast = contrast.coerceIn(0.50f, 1.75f),
        saturation = saturation.coerceIn(0f, 2.0f),
        gamma = gamma.coerceIn(0.50f, 2.00f),
        temperature = temperature.coerceIn(-1.0f, 1.0f),
        sharpening = sharpening.coerceIn(0f, 1.0f),
        nightModeIntensity = nightModeIntensity.coerceIn(0f, 1.0f)
    )

    fun isColorNeutral(includeSharpening: Boolean = true): Boolean {
        val colorNeutral = abs(brightness) < 0.005f &&
            abs(contrast - 1f) < 0.005f &&
            abs(saturation - 1f) < 0.005f &&
            abs(gamma - 1f) < 0.005f &&
            abs(temperature) < 0.005f
        return if (includeSharpening) colorNeutral && sharpening < 0.005f else colorNeutral
    }

    fun isNeutral(includeSharpening: Boolean = true): Boolean {
        return isColorNeutral(includeSharpening = includeSharpening) && !isNightModeActive
    }

    /**
     * Applies a color preset while preserving independent Night Mode (Low Brightness) settings.
     */
    fun withColorPreset(preset: VideoEnhancementPreset): VideoEnhancementConfig {
        if (preset == VideoEnhancementPreset.CUSTOM) {
            return copy(preset = VideoEnhancementPreset.CUSTOM).clamped()
        }
        return fromPreset(preset).copy(
            nightModeEnabled = nightModeEnabled,
            nightModeIntensity = nightModeIntensity
        ).clamped()
    }

    /**
     * Updates independent Night Mode (Low Brightness) settings without disturbing color presets or Warm Filter.
     */
    fun withNightMode(
        enabled: Boolean = this.nightModeEnabled,
        intensity: Float = this.nightModeIntensity
    ): VideoEnhancementConfig = copy(
        nightModeEnabled = enabled,
        nightModeIntensity = intensity.coerceIn(0f, 1f)
    ).clamped()

    /**
     * Applies a Night Mode quick preset (automatically enabling Night Mode and updating the slider).
     */
    fun withNightModePreset(preset: NightModePreset): VideoEnhancementConfig = copy(
        nightModeEnabled = true,
        nightModeIntensity = preset.intensity
    ).clamped()

    /**
     * Updates any manual parameter and automatically switches preset to [VideoEnhancementPreset.CUSTOM]
     * unless all resulting color values match [VideoEnhancementPreset.NORMAL]. Preserves independent Night Mode.
     */
    fun withManualAdjustment(
        brightness: Float = this.brightness,
        contrast: Float = this.contrast,
        saturation: Float = this.saturation,
        gamma: Float = this.gamma,
        temperature: Float = this.temperature,
        sharpening: Float = this.sharpening
    ): VideoEnhancementConfig {
        val next = VideoEnhancementConfig(
            preset = VideoEnhancementPreset.CUSTOM,
            brightness = brightness,
            contrast = contrast,
            saturation = saturation,
            gamma = gamma,
            temperature = temperature,
            sharpening = sharpening,
            nightModeEnabled = nightModeEnabled,
            nightModeIntensity = nightModeIntensity
        ).clamped()
        return if (next.isColorNeutral()) {
            next.copy(preset = VideoEnhancementPreset.NORMAL)
        } else {
            next
        }
    }

    companion object {
        val DEFAULT = fromPreset(VideoEnhancementPreset.NORMAL)
        val NORMAL = DEFAULT

        fun fromPreset(preset: VideoEnhancementPreset): VideoEnhancementConfig {
            if (preset == VideoEnhancementPreset.CUSTOM) {
                return VideoEnhancementConfig(preset = VideoEnhancementPreset.CUSTOM)
            }
            return VideoEnhancementConfig(
                preset = preset,
                brightness = preset.brightness,
                contrast = preset.contrast,
                saturation = preset.saturation,
                gamma = preset.gamma,
                temperature = preset.temperature,
                sharpening = preset.sharpening
            ).clamped()
        }
    }
}

/**
 * Runtime capability descriptor so UI accurately reports what the active video surface supports.
 */
data class VideoEnhancementCapability(
    val isPipelineSupported: Boolean,
    val isSharpeningSupported: Boolean,
    val isTrueGammaShaderSupported: Boolean,
    val pipelineLabel: String,
    val unavailableReason: String? = null,
    val sharpeningUnavailableReason: String? = null,
    val isNightModeSupported: Boolean = isPipelineSupported
)

/**
 * Real-time GPU video pixel enhancement engine for Media3 [PlayerView] backed by [TextureView].
 *
 * - Android 13+ (API 33+): Single-pass AGSL [RuntimeShader] via [RenderEffect.createRuntimeShaderEffect]
 *   performing exact brightness, contrast, saturation, power-law gamma, RGB white-balance temperature,
 *   3×3 unsharp-mask sharpening, and independent Night Mode low-brightness multiplicative dimming
 *   directly on GPU video frames.
 * - Android 12 (API 31-32): GPU [RenderEffect.createColorFilterEffect] with [ColorMatrixColorFilter].
 * - Android 7–11 (API 24-30): Hardware-accelerated [View.LAYER_TYPE_HARDWARE] [Paint] color filter.
 * - When config is neutral, clears all effects for zero rendering overhead.
 */
object VideoEnhancementEngine {

    /**
     * Maximum luminance reduction at 100% Night Mode intensity (94% attenuation -> 6% luminance gain),
     * allowing video brightness to go significantly darker than normal video brightness for pitch-black rooms
     * while preserving subtle shadow detail without color shift.
     */
    const val MAX_NIGHT_MODE_REDUCTION = 0.94f

    private val cachedShaders = java.util.WeakHashMap<View, Any>()

    private const val AGSL_ENHANCEMENT_SHADER = """
        uniform shader content;
        uniform float uBrightness;
        uniform float uContrast;
        uniform float uSaturation;
        uniform float uGamma;
        uniform float uTemperature;
        uniform float uSharpening;
        uniform float uNightDimFactor;

        half4 main(float2 coord) {
            half4 baseSample = content.eval(coord);
            half3 rgb = baseSample.rgb;

            if (uSharpening > 0.005) {
                half3 n = content.eval(coord + float2(0.0, -1.0)).rgb;
                half3 s = content.eval(coord + float2(0.0,  1.0)).rgb;
                half3 e = content.eval(coord + float2( 1.0, 0.0)).rgb;
                half3 w = content.eval(coord + float2(-1.0, 0.0)).rgb;
                half3 blur = (n + s + e + w) * half(0.25);
                half3 highPass = rgb - blur;
                rgb = clamp(rgb + highPass * half(uSharpening * 1.65), half3(0.0), half3(1.0));
            }

            // Color temperature white balance shift (warm boosts red/slight green, cool boosts blue)
            half temp = half(uTemperature);
            half rGain = half(1.0) + max(temp, half(0.0)) * half(0.22) - max(-temp, half(0.0)) * half(0.14);
            half gGain = half(1.0) + temp * half(0.03);
            half bGain = half(1.0) + max(-temp, half(0.0)) * half(0.24) - max(temp, half(0.0)) * half(0.18);
            rgb *= half3(rGain, gGain, bGain);

            // Contrast around mid-gray + brightness offset
            rgb = (rgb - half3(0.5)) * half(uContrast) + half3(0.5) + half3(uBrightness);
            rgb = clamp(rgb, half3(0.0), half3(1.0));

            // True power-law gamma curve
            float invGamma = 1.0 / max(uGamma, 0.2);
            rgb = half3(
                pow(max(float(rgb.r), 0.0001), invGamma),
                pow(max(float(rgb.g), 0.0001), invGamma),
                pow(max(float(rgb.b), 0.0001), invGamma)
            );

            // Rec.709 perceptual saturation
            half luma = dot(rgb, half3(0.2126, 0.7152, 0.0722));
            rgb = mix(half3(luma), rgb, half(uSaturation));
            rgb = clamp(rgb, half3(0.0), half3(1.0));

            // Independent Night Mode (Low Brightness Filter): pure luminance scaling with zero color cast
            rgb *= half(uNightDimFactor);

            return half4(rgb, baseSample.a);
        }
    """

    /**
     * Computes multiplicative luminance gain in [0.06f, 1.0f] for the independent Night Mode filter.
     * 1.0f = no dimming; 0.06f = maximum 94% reduction at 100% intensity.
     */
    fun computeNightModeGain(enabled: Boolean, intensity: Float): Float {
        if (!enabled) return 1.0f
        val clamped = intensity.coerceIn(0f, 1f)
        if (clamped <= 0.001f) return 1.0f
        return (1.0f - clamped * MAX_NIGHT_MODE_REDUCTION).coerceIn(1.0f - MAX_NIGHT_MODE_REDUCTION, 1.0f)
    }

    /**
     * Equivalent alpha in [0.0f, 0.94f] for hardware-composited black dimming (DRM SurfaceView & PiP windows),
     * mathematically identical to multiplicative luminance scaling: out = video * (1 - alpha) = video * gain.
     */
    fun computeNightModeDimAlpha(enabled: Boolean, intensity: Float): Float {
        return (1.0f - computeNightModeGain(enabled, intensity)).coerceIn(0f, MAX_NIGHT_MODE_REDUCTION)
    }

    fun detectCapability(
        isDrmProtected: Boolean,
        isAudioOnly: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): VideoEnhancementCapability {
        if (isAudioOnly) {
            return VideoEnhancementCapability(
                isPipelineSupported = false,
                isSharpeningSupported = false,
                isTrueGammaShaderSupported = false,
                pipelineLabel = "Audio-Only",
                unavailableReason = "Video enhancement is inactive during Audio-Only playback.",
                isNightModeSupported = false
            )
        }
        if (isDrmProtected) {
            return VideoEnhancementCapability(
                isPipelineSupported = false,
                isSharpeningSupported = false,
                isTrueGammaShaderSupported = false,
                pipelineLabel = "DRM Secure Surface",
                unavailableReason = "DRM-protected streams require a secure hardware surface that blocks pixel shaders. Night Mode low-brightness dimming remains active.",
                isNightModeSupported = true
            )
        }
        val agslSupported = sdkInt >= Build.VERSION_CODES.TIRAMISU
        val renderEffectSupported = sdkInt >= Build.VERSION_CODES.S
        return VideoEnhancementCapability(
            isPipelineSupported = true,
            isSharpeningSupported = agslSupported,
            isTrueGammaShaderSupported = agslSupported,
            pipelineLabel = when {
                agslSupported -> "GPU AGSL Shader (Full)"
                renderEffectSupported -> "GPU RenderEffect ColorMatrix"
                else -> "Hardware Layer ColorMatrix"
            },
            sharpeningUnavailableReason = if (agslSupported) {
                null
            } else {
                "Sharpening requires Android 13+ GPU RuntimeShader support"
            },
            isNightModeSupported = true
        )
    }

    /**
     * Builds a real 4×5 RGBA [ColorMatrix] combining saturation, contrast, gamma tone-curve lift,
     * RGB color temperature shift, brightness offset, and independent Night Mode luminance scaling.
     */
    fun buildColorMatrix(
        config: VideoEnhancementConfig,
        nightDimGainOverride: Float? = null
    ): ColorMatrix {
        val safe = config.clamped()
        val combined = ColorMatrix()

        // 1. Saturation
        val satMatrix = ColorMatrix().apply { setSaturation(safe.saturation) }
        combined.postConcat(satMatrix)

        // 2. Gamma approximation for ColorMatrix fallback (midtone lift + contrast shaping)
        val gammaMid = 0.5f.pow(1f / safe.gamma)
        val gammaOffset = (gammaMid - 0.5f) * 255f * 0.85f
        val gammaScale = (1f + (safe.gamma - 1f) * 0.18f).coerceIn(0.75f, 1.35f)

        // 3. Contrast & Brightness
        val effContrast = safe.contrast * gammaScale
        val contrastTranslate = (-0.5f * effContrast + 0.5f) * 255f
        val brightnessTranslate = safe.brightness * 255f

        // 4. Color temperature RGB channel gains
        val t = safe.temperature
        val rGain = 1f + t.coerceAtLeast(0f) * 0.22f - (-t).coerceAtLeast(0f) * 0.14f
        val gGain = 1f + t * 0.03f
        val bGain = 1f + (-t).coerceAtLeast(0f) * 0.24f - t.coerceAtLeast(0f) * 0.18f

        val totalTranslate = contrastTranslate + brightnessTranslate + gammaOffset
        val toneMatrix = ColorMatrix(
            floatArrayOf(
                effContrast * rGain, 0f, 0f, 0f, totalTranslate,
                0f, effContrast * gGain, 0f, 0f, totalTranslate,
                0f, 0f, effContrast * bGain, 0f, totalTranslate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        combined.postConcat(toneMatrix)

        // 5. Independent Night Mode low-brightness multiplicative scaling (pure neutral luminance reduction)
        val nightGain = (nightDimGainOverride
            ?: computeNightModeGain(safe.nightModeEnabled, safe.nightModeIntensity))
            .coerceIn(1.0f - MAX_NIGHT_MODE_REDUCTION, 1.0f)
        if (nightGain < 0.999f) {
            val nightMatrix = ColorMatrix(
                floatArrayOf(
                    nightGain, 0f, 0f, 0f, 0f,
                    0f, nightGain, 0f, 0f, 0f,
                    0f, 0f, nightGain, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            combined.postConcat(nightMatrix)
        }
        return combined
    }

    @OptIn(UnstableApi::class)
    fun applyToPlayerView(
        playerView: PlayerView,
        config: VideoEnhancementConfig,
        isDrmProtected: Boolean,
        isAudioOnly: Boolean,
        nightDimGainOverride: Float? = null
    ): Boolean {
        val surfaceView = playerView.videoSurfaceView ?: return false
        val safe = config.clamped()
        val capability = detectCapability(isDrmProtected = isDrmProtected, isAudioOnly = isAudioOnly)
        val effectiveNightGain = (nightDimGainOverride
            ?: computeNightModeGain(safe.nightModeEnabled, safe.nightModeIntensity))
            .coerceIn(1.0f - MAX_NIGHT_MODE_REDUCTION, 1.0f)
        val isEffectivelyNeutral = safe.isColorNeutral(includeSharpening = capability.isSharpeningSupported) &&
            effectiveNightGain >= 0.999f

        // Only TextureView participates in View RenderEffect / hardware-layer ColorMatrix filters.
        if (surfaceView !is TextureView || !capability.isPipelineSupported || isEffectivelyNeutral) {
            clearSurfaceEffects(surfaceView)
            return false
        }

        return try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    applyAgslRenderEffect(surfaceView, safe, effectiveNightGain)
                    true
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    applyColorMatrixRenderEffect(surfaceView, safe, effectiveNightGain)
                    true
                }
                else -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        colorFilter = ColorMatrixColorFilter(buildColorMatrix(safe, effectiveNightGain))
                    }
                    surfaceView.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
                    true
                }
            }
        } catch (_: Throwable) {
            // Safe fallback to ColorMatrix if a device GPU rejects AGSL shader compilation
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    applyColorMatrixRenderEffect(surfaceView, safe, effectiveNightGain)
                    true
                } else {
                    clearSurfaceEffects(surfaceView)
                    false
                }
            } catch (_: Throwable) {
                clearSurfaceEffects(surfaceView)
                false
            }
        }
    }

    fun clearSurfaceEffects(surfaceView: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            surfaceView.setRenderEffect(null)
        }
        if (surfaceView.layerType != View.LAYER_TYPE_NONE) {
            surfaceView.setLayerType(View.LAYER_TYPE_NONE, null)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun applyAgslRenderEffect(
        target: View,
        config: VideoEnhancementConfig,
        nightDimGain: Float
    ) {
        val shader = (cachedShaders[target] as? RuntimeShader)
            ?: RuntimeShader(AGSL_ENHANCEMENT_SHADER).also { cachedShaders[target] = it }
        shader.setFloatUniform("uBrightness", config.brightness)
        shader.setFloatUniform("uContrast", config.contrast)
        shader.setFloatUniform("uSaturation", config.saturation)
        shader.setFloatUniform("uGamma", config.gamma)
        shader.setFloatUniform("uTemperature", config.temperature)
        shader.setFloatUniform("uSharpening", config.sharpening)
        shader.setFloatUniform("uNightDimFactor", nightDimGain)
        target.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyColorMatrixRenderEffect(
        target: View,
        config: VideoEnhancementConfig,
        nightDimGain: Float
    ) {
        val filter = ColorMatrixColorFilter(buildColorMatrix(config, nightDimGain))
        target.setRenderEffect(RenderEffect.createColorFilterEffect(filter))
    }
}
