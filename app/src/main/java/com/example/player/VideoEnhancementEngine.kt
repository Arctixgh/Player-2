package com.example.player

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
 * Full real-time video enhancement parameter snapshot.
 * Ranges:
 * - brightness: -0.50f .. +0.50f (0f = neutral)
 * - contrast: 0.50f .. 1.75f (1f = neutral)
 * - saturation: 0.0f .. 2.0f (1f = neutral)
 * - gamma: 0.50f .. 2.00f (1f = neutral)
 * - temperature: -1.0f (cool) .. +1.0f (warm) (0f = neutral)
 * - sharpening: 0.0f .. 1.0f (0f = off; GPU AGSL shader on Android 13+)
 */
data class VideoEnhancementConfig(
    val preset: VideoEnhancementPreset = VideoEnhancementPreset.NORMAL,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val gamma: Float = 1f,
    val temperature: Float = 0f,
    val sharpening: Float = 0f
) {
    fun clamped(): VideoEnhancementConfig = copy(
        brightness = brightness.coerceIn(-0.50f, 0.50f),
        contrast = contrast.coerceIn(0.50f, 1.75f),
        saturation = saturation.coerceIn(0f, 2.0f),
        gamma = gamma.coerceIn(0.50f, 2.00f),
        temperature = temperature.coerceIn(-1.0f, 1.0f),
        sharpening = sharpening.coerceIn(0f, 1.0f)
    )

    fun isNeutral(includeSharpening: Boolean = true): Boolean {
        val colorNeutral = abs(brightness) < 0.005f &&
            abs(contrast - 1f) < 0.005f &&
            abs(saturation - 1f) < 0.005f &&
            abs(gamma - 1f) < 0.005f &&
            abs(temperature) < 0.005f
        return if (includeSharpening) colorNeutral && sharpening < 0.005f else colorNeutral
    }

    /**
     * Updates any manual parameter and automatically switches preset to [VideoEnhancementPreset.CUSTOM]
     * unless all resulting values match [VideoEnhancementPreset.NORMAL].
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
            sharpening = sharpening
        ).clamped()
        return if (next.isNeutral()) fromPreset(VideoEnhancementPreset.NORMAL) else next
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
    val sharpeningUnavailableReason: String? = null
)

/**
 * Real-time GPU video pixel enhancement engine for Media3 [PlayerView] backed by [TextureView].
 *
 * - Android 13+ (API 33+): Single-pass AGSL [RuntimeShader] via [RenderEffect.createRuntimeShaderEffect]
 *   performing exact brightness, contrast, saturation, power-law gamma, RGB white-balance temperature,
 *   and 3×3 unsharp-mask sharpening directly on GPU video frames.
 * - Android 12 (API 31-32): GPU [RenderEffect.createColorFilterEffect] with [ColorMatrixColorFilter].
 * - Android 7–11 (API 24-30): Hardware-accelerated [View.LAYER_TYPE_HARDWARE] [Paint] color filter.
 * - When config is neutral, clears all effects for zero rendering overhead.
 */
object VideoEnhancementEngine {

    private const val AGSL_ENHANCEMENT_SHADER = """
        uniform shader content;
        uniform float uBrightness;
        uniform float uContrast;
        uniform float uSaturation;
        uniform float uGamma;
        uniform float uTemperature;
        uniform float uSharpening;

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

            return half4(rgb, baseSample.a);
        }
    """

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
                unavailableReason = "Video enhancement is inactive during Audio-Only playback."
            )
        }
        if (isDrmProtected) {
            return VideoEnhancementCapability(
                isPipelineSupported = false,
                isSharpeningSupported = false,
                isTrueGammaShaderSupported = false,
                pipelineLabel = "DRM Secure Surface",
                unavailableReason = "DRM-protected streams require a secure hardware surface that blocks post-processing filters."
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
            }
        )
    }

    /**
     * Builds a real 4×5 RGBA [ColorMatrix] combining saturation, contrast, gamma tone-curve lift,
     * RGB color temperature shift, and brightness offset.
     */
    fun buildColorMatrix(config: VideoEnhancementConfig): ColorMatrix {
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
        return combined
    }

    @OptIn(UnstableApi::class)
    fun applyToPlayerView(
        playerView: PlayerView,
        config: VideoEnhancementConfig,
        isDrmProtected: Boolean,
        isAudioOnly: Boolean
    ): Boolean {
        val surfaceView = playerView.videoSurfaceView ?: return false
        val safe = config.clamped()
        val capability = detectCapability(isDrmProtected = isDrmProtected, isAudioOnly = isAudioOnly)

        // Only TextureView participates in View RenderEffect / hardware-layer ColorMatrix filters.
        if (surfaceView !is TextureView || !capability.isPipelineSupported || safe.isNeutral(includeSharpening = capability.isSharpeningSupported)) {
            clearSurfaceEffects(surfaceView)
            return false
        }

        return try {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    applyAgslRenderEffect(surfaceView, safe)
                    true
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    applyColorMatrixRenderEffect(surfaceView, safe)
                    true
                }
                else -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        colorFilter = ColorMatrixColorFilter(buildColorMatrix(safe))
                    }
                    surfaceView.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
                    true
                }
            }
        } catch (_: Throwable) {
            // Safe fallback to ColorMatrix if a device GPU rejects AGSL shader compilation
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    applyColorMatrixRenderEffect(surfaceView, safe)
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
    private fun applyAgslRenderEffect(target: View, config: VideoEnhancementConfig) {
        val shader = RuntimeShader(AGSL_ENHANCEMENT_SHADER).apply {
            setFloatUniform("uBrightness", config.brightness)
            setFloatUniform("uContrast", config.contrast)
            setFloatUniform("uSaturation", config.saturation)
            setFloatUniform("uGamma", config.gamma)
            setFloatUniform("uTemperature", config.temperature)
            setFloatUniform("uSharpening", config.sharpening)
        }
        target.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyColorMatrixRenderEffect(target: View, config: VideoEnhancementConfig) {
        val filter = ColorMatrixColorFilter(buildColorMatrix(config))
        target.setRenderEffect(RenderEffect.createColorFilterEffect(filter))
    }
}
