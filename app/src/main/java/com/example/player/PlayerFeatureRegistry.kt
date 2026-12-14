package com.example.player

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.preferences.PlayerSettings

/**
 * Availability state resolved from real source-verified capabilities + runtime device/player context.
 */
enum class PlayerFeatureAvailability(val label: String) {
    AVAILABLE("Available"),
    PARTIAL("Limited"),
    UNAVAILABLE("Unavailable")
}

enum class PlayerFeatureCategory(val label: String) {
    AUDIO("Audio & Equalizer"),
    DISPLAY("Display & Zoom"),
    PLAYBACK("Playback & Controls"),
    GESTURES("Touch Gestures"),
    UTILITIES("Tools & Utilities")
}

enum class WalkthroughTargetId(val controlTag: String) {
    BRIGHTNESS_EDGE_SLIDER("brightness_edge_slider"),
    VOLUME_EDGE_SLIDER("volume_edge_slider"),
    EQUALIZER_BUTTON("player_equalizer_button"),
    AUDIO_DOCK_BUTTON("player_dock_audio"),
    SUBTITLES_DOCK_BUTTON("player_dock_subtitles"),
    SPEED_DOCK_BUTTON("player_dock_speed"),
    QUALITY_DOCK_BUTTON("player_dock_quality"),
    DISPLAY_DOCK_BUTTON("player_dock_display"),
    TOOLS_DOCK_BUTTON("player_dock_tools"),
    ROTATE_BUTTON("btn_rotate_screen"),
    PIP_BUTTON("player_pip_button"),
    LOCK_BUTTON("player_lock_button"),
    MORE_OPTIONS_BUTTON("player_more_button"),
    UP_NEXT_QUEUE_BUTTON("player_queue_button"),
    SEEK_SLIDER("player_seek_slider"),
    TRANSPORT_CENTER("player_play_pause_button"),
    LEFT_GESTURE_ZONE("gesture_zone_left"),
    RIGHT_GESTURE_ZONE("gesture_zone_right"),
    CENTER_GESTURE_ZONE("gesture_zone_center"),
    LIVE_EDGE_PILL("player_live_edge_pill"),
    VIDEO_ENHANCEMENT_DOCK_BUTTON("player_dock_enhance"),
    STATS_DOCK_BUTTON("player_dock_stats"),
    CAST_BUTTON("player_cast_button"),
    IPTV_CHANNEL_BROWSER_BUTTON("player_iptv_channel_browser_button"),
    IPTV_LIVE_EPG_BUTTON("player_iptv_live_epg_button")
}

enum class FeatureDemoType {
    BRIGHTNESS_INTERACTIVE,
    VOLUME_INTERACTIVE,
    OPEN_EQUALIZER,
    OPEN_AUDIO_SHEET,
    OPEN_SUBTITLE_SHEET,
    OPEN_SPEED_SHEET,
    TOGGLE_ROTATION,
    OPEN_DISPLAY_SHEET,
    GESTURE_OVERVIEW,
    ZOOM_PINCH_DEMO,
    PIP_OR_IMMERSIVE_INFO,
    TRANSPORT_SEEK_DEMO,
    OPEN_QUALITY_SHEET,
    OPEN_TOOLS_SHEET,
    LOCK_CONTROLS_DEMO,
    OPEN_OPTIONS_SHEET,
    LIVE_CATCHUP_DEMO,
    OPEN_VIDEO_ENHANCEMENT,
    TOGGLE_PLAYBACK_STATS,
    OPEN_CUSTOMIZATION_CENTER,
    OPEN_QUEUE_DRAWER,
    OPEN_CAST_PICKER,
    OPEN_LIVE_EPG
}

data class RegisteredPlayerFeature(
    val id: String,
    val displayName: String,
    val summary: String,
    val availability: PlayerFeatureAvailability,
    val availabilityReason: String,
    val category: PlayerFeatureCategory,
    val targetId: WalkthroughTargetId,
    val associatedControlName: String,
    val whatItDoes: String,
    val whereToFind: String,
    val howToUse: String,
    val demoType: FeatureDemoType,
    val interactiveActionLabel: String? = null
) {
    val isWalkthroughEligible: Boolean
        get() = availability != PlayerFeatureAvailability.UNAVAILABLE
}

data class FeatureAuditContext(
    val playerState: PlayerUiState,
    val settings: PlayerSettings,
    val isInteractiveWalkthroughPreview: Boolean = false,
    val supportsSystemPip: Boolean = true,
    val isDspSupported: Boolean = true,
    val castState: com.example.cast.CastPlaybackUiState = com.example.cast.CastPlaybackUiState()
) {
    companion object {
        fun from(
            context: Context,
            playerState: PlayerUiState,
            settings: PlayerSettings,
            isInteractivePreview: Boolean = false,
            castState: com.example.cast.CastPlaybackUiState = com.example.cast.CastPlaybackUiState()
        ): FeatureAuditContext {
            val pipSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
                } catch (_: Throwable) {
                    true
                }
            } else {
                false
            }
            return FeatureAuditContext(
                playerState = playerState,
                settings = settings,
                isInteractiveWalkthroughPreview = isInteractivePreview,
                supportsSystemPip = pipSupported,
                isDspSupported = playerState.equalizer.dspAvailable,
                castState = castState
            )
        }
    }
}

fun interface PlayerFeatureDetector {
    fun evaluate(context: FeatureAuditContext): RegisteredPlayerFeature
}

/**
 * Centralized Feature Registry audited strictly against real, verified implementations in:
 * - [ApexPlayerManager] / [AudioEqualizerDspController]
 * - [PlayerControlsOverlay]
 * - [PlayerGestureOverlay] & [VideoZoomMath]
 * - [PlayerDialogs] & [AudioEqualizerSheet]
 */
object PlayerFeatureRegistry {

    private fun isDockControlRendered(settings: PlayerSettings, control: HudControlId): Boolean {
        if (!control.isDockControl) return false
        return if (control.defaultVisible) {
            control.id !in settings.hudHiddenControls
        } else {
            control.id in settings.hudVisibleOptionalDockControls
        }
    }

    private fun dockControlTargetId(control: HudControlId): WalkthroughTargetId? = when (control) {
        HudControlId.AUDIO -> WalkthroughTargetId.AUDIO_DOCK_BUTTON
        HudControlId.SUBTITLES -> WalkthroughTargetId.SUBTITLES_DOCK_BUTTON
        HudControlId.SPEED -> WalkthroughTargetId.SPEED_DOCK_BUTTON
        HudControlId.QUALITY -> WalkthroughTargetId.QUALITY_DOCK_BUTTON
        HudControlId.ASPECT_RATIO -> WalkthroughTargetId.DISPLAY_DOCK_BUTTON
        HudControlId.TOOLS -> WalkthroughTargetId.TOOLS_DOCK_BUTTON
        HudControlId.EQUALIZER -> WalkthroughTargetId.EQUALIZER_BUTTON
        HudControlId.VIDEO_ENHANCEMENT -> WalkthroughTargetId.VIDEO_ENHANCEMENT_DOCK_BUTTON
        HudControlId.PLAYBACK_STATS -> WalkthroughTargetId.STATS_DOCK_BUTTON
        HudControlId.DOCK_PIP -> WalkthroughTargetId.PIP_BUTTON
        else -> null
    }

    private fun resolveFirstVisibleDockTarget(
        settings: PlayerSettings,
        vararg preferred: HudControlId
    ): WalkthroughTargetId {
        preferred.forEach { control ->
            if (isDockControlRendered(settings, control)) {
                dockControlTargetId(control)?.let { return it }
            }
        }
        val orderedVisible = HudControlId.sanitizeDockOrder(settings.hudDockOrder)
            .mapNotNull { HudControlId.fromId(it) }
            .firstOrNull { isDockControlRendered(settings, it) }
        if (orderedVisible != null) {
            dockControlTargetId(orderedVisible)?.let { return it }
        }
        if (HudControlId.TOOLS.id !in settings.hudHiddenControls) {
            return WalkthroughTargetId.TOOLS_DOCK_BUTTON
        }
        return if (HudControlId.TOP_OPTIONS.id !in settings.hudHiddenControls) {
            WalkthroughTargetId.MORE_OPTIONS_BUTTON
        } else {
            WalkthroughTargetId.TOOLS_DOCK_BUTTON
        }
    }

    private fun resolveTopOrDockFallback(settings: PlayerSettings): WalkthroughTargetId {
        if (HudControlId.TOP_OPTIONS.id !in settings.hudHiddenControls) {
            return WalkthroughTargetId.MORE_OPTIONS_BUTTON
        }
        if (HudControlId.LOCK.id !in settings.hudHiddenControls) {
            return WalkthroughTargetId.LOCK_BUTTON
        }
        return resolveFirstVisibleDockTarget(settings, HudControlId.TOOLS)
    }

    private val registeredDetectors: List<PlayerFeatureDetector> = listOf(
        // 1. Brightness Control & Night Dim
        PlayerFeatureDetector { ctx ->
            val state = ctx.playerState
            val settings = ctx.settings
            val availability = when {
                state.isAudioOnlyMode -> PlayerFeatureAvailability.UNAVAILABLE
                !settings.gestureBrightness -> PlayerFeatureAvailability.UNAVAILABLE
                else -> PlayerFeatureAvailability.AVAILABLE
            }
            val reason = when {
                state.isAudioOnlyMode -> "Hidden while Audio-Only mode is active"
                !settings.gestureBrightness -> "Disabled in Settings -> Brightness Gesture"
                state.isNightMode -> "Active in Night Dim mode (5%–95%)"
                else -> "Edge slider & left-side swipe ready (1%–100%)"
            }
            val sidePillVisible = settings.isHudControlVisible(HudControlId.SIDE_BRIGHTNESS)
            RegisteredPlayerFeature(
                id = "brightness_control",
                displayName = "Brightness & Night Dim",
                summary = "Adjust screen brightness or Night Mode dimming on the left edge.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.DISPLAY,
                targetId = if (sidePillVisible) {
                    WalkthroughTargetId.BRIGHTNESS_EDGE_SLIDER
                } else {
                    WalkthroughTargetId.LEFT_GESTURE_ZONE
                },
                associatedControlName = if (sidePillVisible) {
                    "Left Brightness Slider & Left Canvas Zone"
                } else {
                    "Left Brightness Swipe Zone"
                },
                whatItDoes = "Controls window brightness cleanly from 1% to 100%, or extra software Night Dim (5%–95%) when Night Mode is active.",
                whereToFind = if (sidePillVisible) {
                    "Look at the vertical rail on the left edge when controls are visible, or swipe vertically on the left 40% of the screen."
                } else {
                    "Swipe vertically up or down on the left 40% of the video canvas."
                },
                howToUse = "Drag or tap along the left edge rail, or slide up/down on the left side. Try nudging the brightness safely below.",
                demoType = FeatureDemoType.BRIGHTNESS_INTERACTIVE,
                interactiveActionLabel = "Demo Brightness Nudge"
            )
        },

        // 2. Volume Control & 200% Booster
        PlayerFeatureDetector { ctx ->
            val settings = ctx.settings
            val state = ctx.playerState
            val availability = if (settings.gestureVolume) {
                PlayerFeatureAvailability.AVAILABLE
            } else {
                PlayerFeatureAvailability.PARTIAL
            }
            val reason = if (settings.gestureVolume) {
                "Right edge slider, swipe & 200% Loudness Booster active"
            } else {
                "Right-edge swipe disabled in Settings; Audio Booster slider still available"
            }
            val sideVolVisible = settings.isHudControlVisible(HudControlId.SIDE_VOLUME)
            val target = when {
                settings.gestureVolume && sideVolVisible -> WalkthroughTargetId.VOLUME_EDGE_SLIDER
                settings.gestureVolume -> WalkthroughTargetId.RIGHT_GESTURE_ZONE
                else -> resolveFirstVisibleDockTarget(settings, HudControlId.AUDIO, HudControlId.TOOLS)
            }
            RegisteredPlayerFeature(
                id = "volume_control",
                displayName = "Volume & 200% Booster",
                summary = "Slide right-edge volume (0–100%) and push into 200% loudness boost.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.AUDIO,
                targetId = target,
                associatedControlName = when {
                    settings.gestureVolume && sideVolVisible -> "Right Volume Rail & Audio Booster"
                    settings.gestureVolume -> "Right Volume Swipe Zone & Audio Booster"
                    else -> "Audio Dock -> Booster Slider"
                },
                whatItDoes = "Syncs hardware media volume (0%–100%) and engages ExoPlayer LoudnessEnhancer from 101% up to 200% for quiet audio.",
                whereToFind = if (settings.gestureVolume && sideVolVisible) {
                    "Vertical slider along the right edge when controls are visible, or swipe up/down on the right 40% of the canvas."
                } else if (settings.gestureVolume) {
                    "Swipe vertically up or down on the right 40% of the video canvas, or open Audio in the bottom dock."
                } else {
                    "Tap the Audio icon in the bottom dock to open the 100%–200% Audio Booster slider."
                },
                howToUse = "Drag past the 100% boundary notch on the right slider to unlock yellow Boost gain (${state.audioBoostPercent}% right now).",
                demoType = FeatureDemoType.VOLUME_INTERACTIVE,
                interactiveActionLabel = "Open Audio & Booster"
            )
        },

        // 3. Custom 10-Band Audio Equalizer
        PlayerFeatureDetector { ctx ->
            val eq = ctx.playerState.equalizer
            val availability = if (ctx.isDspSupported) {
                PlayerFeatureAvailability.AVAILABLE
            } else {
                PlayerFeatureAvailability.UNAVAILABLE
            }
            val reason = if (ctx.isDspSupported) {
                if (eq.enabled) {
                    "Active (${eq.preset.label}) • ${eq.dspBackendLabel}"
                } else {
                    "Ready (${eq.preset.label} saved) • ${eq.dspBackendLabel}"
                }
            } else {
                "AudioFX DSP unsupported on current audio session"
            }
            RegisteredPlayerFeature(
                id = "audio_equalizer",
                displayName = "10-Band Audio Equalizer",
                summary = "Shape sound across 31Hz–16kHz with 10 presets & real-time DSP.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.AUDIO,
                targetId = resolveFirstVisibleDockTarget(ctx.settings, HudControlId.EQUALIZER, HudControlId.AUDIO, HudControlId.TOOLS),
                associatedControlName = if (isDockControlRendered(ctx.settings, HudControlId.EQUALIZER)) {
                    "EQ Dock Button"
                } else {
                    "Audio Dock -> 10-Band Audio Equalizer"
                },
                whatItDoes = "Processes live playback audio across 10 independent frequency bands (31Hz to 16kHz) with 10 presets and automatic Custom curve switching.",
                whereToFind = "Tap 'Audio' in the bottom dock -> '10-Band Audio Equalizer', or open 'Tools' / 'More Options'.",
                howToUse = "Toggle EQ ON, choose a preset like Rock, Pop, or Vocal, or drag any vertical band slider (-12 dB to +12 dB) to customize.",
                demoType = FeatureDemoType.OPEN_EQUALIZER,
                interactiveActionLabel = "Open Equalizer Overlay"
            )
        },

        // 4. Dedicated Bass Booster
        PlayerFeatureDetector { ctx ->
            val eq = ctx.playerState.equalizer
            val availability = if (ctx.isDspSupported) {
                PlayerFeatureAvailability.AVAILABLE
            } else {
                PlayerFeatureAvailability.UNAVAILABLE
            }
            val reason = if (ctx.isDspSupported) {
                "Bass Boost strength ${eq.bassBoostPercent}% (${if (eq.enabled) "Active" else "Standby"})"
            } else {
                "AudioFX BassBoost unsupported on this audio output"
            }
            RegisteredPlayerFeature(
                id = "bass_booster",
                displayName = "Bass Booster",
                summary = "Amplify low-frequency punch (0%–100%) in real time.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.AUDIO,
                targetId = resolveFirstVisibleDockTarget(ctx.settings, HudControlId.EQUALIZER, HudControlId.AUDIO, HudControlId.TOOLS),
                associatedControlName = if (isDockControlRendered(ctx.settings, HudControlId.EQUALIZER)) {
                    "EQ Dock -> Bass Booster"
                } else {
                    "Audio -> Equalizer -> Bass Booster"
                },
                whatItDoes = "Applies real-time low-frequency BassBoost DSP (or sub-bass shelf on devices without dedicated BassBoost hardware) from 0% to 100%.",
                whereToFind = "Open 'Audio' -> '10-Band Audio Equalizer' (or 'Tools' -> 'Equalizer') and scroll to the Bass Booster panel below the 10 band sliders.",
                howToUse = "Slide Bass Booster smoothly or tap a quick percentage chip (25%, 50%, 75%, 100%). Changes apply immediately and save automatically.",
                demoType = FeatureDemoType.OPEN_EQUALIZER,
                interactiveActionLabel = "Try Bass Booster"
            )
        },

        // 5. Subtitle Settings & External Tracks
        PlayerFeatureDetector { ctx ->
            val tracksCount = ctx.playerState.subtitleTracks.size
            val fontCount = com.example.ui.theme.SubtitleFontOption.entries.size
            val reason = if (tracksCount > 0) {
                "$tracksCount embedded track(s) + SRT/VTT/ASS loader, $fontCount fonts & separate PiP styles"
            } else {
                "External file/URL loader, sync delay, $fontCount fonts & independent PiP styling ready"
            }
            RegisteredPlayerFeature(
                id = "subtitle_settings",
                displayName = "Subtitles & PiP Appearance",
                summary = "Switch captions, load SRT/VTT/ASS files, sync delay & customize Main/PiP fonts.",
                availability = PlayerFeatureAvailability.AVAILABLE,
                availabilityReason = reason,
                category = PlayerFeatureCategory.AUDIO,
                targetId = resolveFirstVisibleDockTarget(ctx.settings, HudControlId.SUBTITLES, HudControlId.TOOLS),
                associatedControlName = "Subtitles Dock Button",
                whatItDoes = "Selects embedded subtitles, imports local or HTTP caption files, shifts sync in ±50ms steps, and customizes $fontCount fonts, size, colors, edges & independent Picture-in-Picture subtitle styles.",
                whereToFind = "Tap 'Subs' in the bottom dock, or open Settings -> Subtitles for full Main & PiP customization.",
                howToUse = "Pick a track or Disable captions, use -50/+50ms to align dialogue timing, preview any of the $fontCount fonts, or tap Load File / Load URL for external captions.",
                demoType = FeatureDemoType.OPEN_SUBTITLE_SHEET,
                interactiveActionLabel = "Open Subtitles"
            )
        },

        // 6. Audio Track Selection & Delay Sync
        PlayerFeatureDetector { ctx ->
            val audioTracks = ctx.playerState.audioTracks
            val reason = when {
                audioTracks.size > 1 -> "${audioTracks.size} audio languages detected + Mute & ±50ms sync"
                audioTracks.size == 1 -> "1 audio track + Mute, ±50ms sync & 200% Booster"
                else -> "Mute toggle, ±50ms audio sync & 200% Booster ready"
            }
            RegisteredPlayerFeature(
                id = "audio_track_selection",
                displayName = "Audio Tracks & Delay Sync",
                summary = "Switch audio languages, mute audio, and correct lip-sync offset.",
                availability = PlayerFeatureAvailability.AVAILABLE,
                availabilityReason = reason,
                category = PlayerFeatureCategory.AUDIO,
                targetId = resolveFirstVisibleDockTarget(ctx.settings, HudControlId.AUDIO, HudControlId.TOOLS),
                associatedControlName = "Audio Dock Button",
                whatItDoes = "Displays all detected audio streams with codec and channel layout labels (Stereo, 5.1, E-AC-3), mute toggle, and ±50ms delay controls.",
                whereToFind = "Tap 'Audio' on the far left of the bottom player dock.",
                howToUse = "Choose any audio language row to switch instantly, tap Audio On/Muted, or adjust Sync -50/+50ms if audio drifts from video.",
                demoType = FeatureDemoType.OPEN_AUDIO_SHEET,
                interactiveActionLabel = "Open Audio Sheet"
            )
        },

        // 7. Playback Speed & Hold-to-Speed Lock
        PlayerFeatureDetector { ctx ->
            val tempSpeed = formatCompactSpeedLabel(ctx.playerState.temporarySpeedValue)
            RegisteredPlayerFeature(
                id = "playback_speed",
                displayName = "Playback Speed & $tempSpeed Hold",
                summary = "Change rate from 0.25x to 3.0x or hold center to speed up.",
                availability = PlayerFeatureAvailability.AVAILABLE,
                availabilityReason = "0.25x–3.0x rate selector + $tempSpeed hold & swipe lock active",
                category = PlayerFeatureCategory.PLAYBACK,
                targetId = if (isDockControlRendered(ctx.settings, HudControlId.SPEED)) {
                    WalkthroughTargetId.SPEED_DOCK_BUTTON
                } else {
                    WalkthroughTargetId.CENTER_GESTURE_ZONE
                },
                associatedControlName = "Speed Dock Button & Center Hold Zone",
                whatItDoes = "Sets persistent playback speed from 0.25x to 3.0x and lets you hold the center video area for instant $tempSpeed speed.",
                whereToFind = "Tap 'Speed' in the bottom dock, or touch & hold the center third of the screen.",
                howToUse = "Tap any rate chip in the Speed sheet, or press & hold the center and swipe downward to lock $tempSpeed hands-free (swipe up to unlock).",
                demoType = FeatureDemoType.OPEN_SPEED_SHEET,
                interactiveActionLabel = "Open Speed Controls"
            )
        },

        // 8. Screen Orientation & Rotation Lock
        PlayerFeatureDetector { ctx ->
            val rotLocked = ctx.playerState.isRotationLocked
            val rotateVisible = HudControlId.ROTATE.id !in ctx.settings.hudHiddenControls
            RegisteredPlayerFeature(
                id = "screen_orientation",
                displayName = "Screen Rotation & Lock",
                summary = "Flip between portrait and landscape or lock current orientation.",
                availability = PlayerFeatureAvailability.AVAILABLE,
                availabilityReason = if (rotLocked) "Rotation currently locked (tap Rotate or Display)" else "One-tap portrait/landscape switch ready",
                category = PlayerFeatureCategory.DISPLAY,
                targetId = if (rotateVisible) {
                    WalkthroughTargetId.ROTATE_BUTTON
                } else {
                    resolveFirstVisibleDockTarget(ctx.settings, HudControlId.ASPECT_RATIO, HudControlId.TOOLS)
                },
                associatedControlName = if (rotateVisible) "Timeline Rotate Button" else "Display / Tools Dock",
                whatItDoes = "Rotates the player activity between portrait and sensor-landscape layouts and lets you lock rotation against accidental tilting.",
                whereToFind = "Tap the circular Rotate icon to the right of the timeline scrubber, or open Display -> Orientation.",
                howToUse = "Tap the Rotate button to flip orientation immediately, or toggle Rotation Lock inside Display or Playback Tools.",
                demoType = FeatureDemoType.TOGGLE_ROTATION,
                interactiveActionLabel = "Test Rotate Screen"
            )
        },

        // 9. Aspect Ratio & Display Cutout
        PlayerFeatureDetector { ctx ->
            val state = ctx.playerState
            val hasVideoSurface = ctx.isInteractiveWalkthroughPreview || (state.hasVideoTrack && !state.isAudioOnlyMode)
            val availability = if (hasVideoSurface) {
                PlayerFeatureAvailability.AVAILABLE
            } else {
                PlayerFeatureAvailability.UNAVAILABLE
            }
            val reason = if (hasVideoSurface) {
                "Active framing: ${state.aspectRatio.label} • Notch ${if (ctx.settings.videoUnderNotch) "Full" else "Safe"}"
            } else {
                "Unavailable in Audio-Only mode or audio-only media"
            }
            RegisteredPlayerFeature(
                id = "aspect_ratio",
                displayName = "Aspect Ratio & Notch Framing",
                summary = "Switch Best Fit, Fill, 16:9, 4:3, Center & display cutout mode.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.DISPLAY,
                targetId = resolveFirstVisibleDockTarget(ctx.settings, HudControlId.ASPECT_RATIO, HudControlId.TOOLS),
                associatedControlName = "Display Dock Button",
                whatItDoes = "Controls how video scales inside the screen (Best Fit, Fit Screen, Fill, 16:9, 4:3, Center) and whether video extends under camera cutouts.",
                whereToFind = "Tap 'Display' in the bottom dock.",
                howToUse = "Pick any Aspect Ratio tile or toggle Under Notch vs Safe Area. Changing aspect ratio also resets active video zoom cleanly.",
                demoType = FeatureDemoType.OPEN_DISPLAY_SHEET,
                interactiveActionLabel = "Open Display Options"
            )
        },

        // 10. Touch Gestures (Seek, Double-Tap, Hold 2x)
        PlayerFeatureDetector { ctx ->
            val seekEnabled = ctx.settings.gestureSeek
            val availability = if (seekEnabled) {
                PlayerFeatureAvailability.AVAILABLE
            } else {
                PlayerFeatureAvailability.PARTIAL
            }
            val step = ctx.settings.seekDurationSec
            val reason = if (seekEnabled) {
                "Tap HUD, horizontal scrub, double-tap ±${step}s & center hold active"
            } else {
                "Horizontal scrub & double-tap seek disabled in Settings; tap & hold gestures active"
            }
            RegisteredPlayerFeature(
                id = "gesture_controls",
                displayName = "Touch & Seek Gestures",
                summary = "Single-tap HUD, double-tap ±${step}s skip & horizontal timeline scrub.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.GESTURES,
                targetId = WalkthroughTargetId.CENTER_GESTURE_ZONE,
                associatedControlName = "Video Canvas Gesture Surface",
                whatItDoes = "Lets you control playback without opening menus: tap once to show/hide HUD, double-tap left/right to skip ±${step}s, or drag horizontally to scrub.",
                whereToFind = "Use directly across the main player canvas whenever controls are unlocked.",
                howToUse = "Swipe left or right anywhere at 1.0x zoom to preview exact seek timestamps, or double-tap left/right thirds to jump by ${step}s.",
                demoType = FeatureDemoType.GESTURE_OVERVIEW
            )
        },

        // 11. Pinch-to-Zoom & Pan
        PlayerFeatureDetector { ctx ->
            val state = ctx.playerState
            val zoomAvailable = ctx.isInteractiveWalkthroughPreview || (state.hasVideoTrack && !state.isAudioOnlyMode)
            val availability = if (zoomAvailable) {
                PlayerFeatureAvailability.AVAILABLE
            } else {
                PlayerFeatureAvailability.UNAVAILABLE
            }
            val reason = if (zoomAvailable) {
                "2-finger pinch (1.0x–4.0x), drag-to-pan & double-tap 2.0x active"
            } else {
                "Unavailable in Audio-Only mode or without a video track"
            }
            RegisteredPlayerFeature(
                id = "zoom_control",
                displayName = "Pinch-to-Zoom & Pan",
                summary = "Pinch up to 4.0x, drag to pan frame, or double-tap center for 2.0x.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.DISPLAY,
                targetId = WalkthroughTargetId.CENTER_GESTURE_ZONE,
                associatedControlName = "Multi-Touch Video Surface & Reset Pill",
                whatItDoes = "Scales the video smoothly from 1.0x up to 4.0x while keeping captions legible, lets you drag to inspect details, and auto-resets on track change.",
                whereToFind = "Pinch anywhere on the video frame, or double-tap the center third of the screen.",
                howToUse = "Pinch outward with two fingers to zoom, drag with one finger to pan, and tap the floating 'Reset Zoom' pill above the dock to snap back to 1.0x.",
                demoType = FeatureDemoType.ZOOM_PINCH_DEMO
            )
        },

        // 12. Picture-in-Picture & Immersive Fullscreen
        PlayerFeatureDetector { ctx ->
            val state = ctx.playerState
            val blockedByCast = ctx.castState.isCastingActive && !ctx.isInteractiveWalkthroughPreview
            val pipAvailable = ctx.isInteractiveWalkthroughPreview ||
                (!blockedByCast && state.hasVideoTrack && !state.isAudioOnlyMode)
            val availability = if (pipAvailable) {
                PlayerFeatureAvailability.AVAILABLE
            } else {
                PlayerFeatureAvailability.UNAVAILABLE
            }
            val reason = when {
                blockedByCast -> "Paused while actively casting playback to TV"
                !pipAvailable -> "Unavailable in Audio-Only mode or without a video track"
                ctx.supportsSystemPip -> "In-App Floating PiP + Android OS PiP & immersive fullscreen ready"
                else -> "In-App Floating PiP & immersive fullscreen ready"
            }
            val topPipVisible = HudControlId.PIP.id !in ctx.settings.hudHiddenControls
            val dockPipVisible = isDockControlRendered(ctx.settings, HudControlId.DOCK_PIP)
            val target = when {
                topPipVisible || dockPipVisible -> WalkthroughTargetId.PIP_BUTTON
                else -> resolveTopOrDockFallback(ctx.settings)
            }
            RegisteredPlayerFeature(
                id = "fullscreen_pip_mode",
                displayName = "Fullscreen & Picture-in-Picture",
                summary = "Auto-hiding immersive HUD plus floating PiP with slim live progress bar & custom captions.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.DISPLAY,
                targetId = target,
                associatedControlName = if (topPipVisible) {
                    "Top Bar PiP Button & Immersive Canvas"
                } else if (dockPipVisible) {
                    "Bottom Dock PiP Button"
                } else {
                    "More Options / HUD Controls"
                },
                whatItDoes = "Hides system bars during playback for distraction-free viewing, and minimizes video into a draggable floating window with a smooth live progress line and independent PiP subtitle styling.",
                whereToFind = if (topPipVisible) {
                    "Tap the Picture-in-Picture icon in the top-right bar next to Lock & Guide."
                } else {
                    "Tap the PiP button in the bottom dock (or restore top-bar PiP in HUD Customization)."
                },
                howToUse = "Tap PiP to keep watching while browsing Library/IPTV; press Home while in floating PiP to transition seamlessly into system PiP.",
                demoType = FeatureDemoType.PIP_OR_IMMERSIVE_INFO
            )
        },

        // 13. Timeline Scrubber & Transport Controls
        PlayerFeatureDetector { _ ->
            RegisteredPlayerFeature(
                id = "timeline_transport",
                displayName = "Play, Skip & Timeline Scrubber",
                summary = "Center play/pause, ±skip buttons, buffered bar & remaining time toggle.",
                availability = PlayerFeatureAvailability.AVAILABLE,
                availabilityReason = "Play/Pause, skip & buffered scrubber active",
                category = PlayerFeatureCategory.PLAYBACK,
                targetId = WalkthroughTargetId.SEEK_SLIDER,
                associatedControlName = "Timeline Scrubber & Center Transport",
                whatItDoes = "Provides Play/Pause, quick rewind/forward jumps, buffered progress indicator, and tap-to-toggle remaining duration.",
                whereToFind = "Play/Pause and skip buttons sit in the center; the timeline slider sits directly above the bottom dock.",
                howToUse = "Drag the timeline slider to seek accurately, or tap the right timestamp to switch between total duration and remaining time.",
                demoType = FeatureDemoType.TRANSPORT_SEEK_DEMO
            )
        },

        // 13b. Up Next Queue / IPTV Channel Browser & Auto-Play Next (Hidden for Standalone Online Streams)
        PlayerFeatureDetector { ctx ->
            val isStreamBlocked = ctx.playerState.isStandaloneStreamOnly && !ctx.isInteractiveWalkthroughPreview
            val isIptvSession = ctx.playerState.isIptvLiveSession || ctx.playerState.queueSourceType == QueueSourceType.IPTV
            val availability = if (isStreamBlocked) {
                PlayerFeatureAvailability.UNAVAILABLE
            } else {
                PlayerFeatureAvailability.AVAILABLE
            }
            val reason = when {
                isStreamBlocked ->
                    "Unavailable for standalone stream videos — Queue & Auto-Play Next apply to local media and IPTV playlists"
                isIptvSession ->
                    "IPTV Channel Browser & Live EPG active (tap Channels to browse categories, favorites & switch channels)"
                else -> {
                    val autoPlayStatus = if (ctx.settings.autoPlayNextEnabled) "Auto-Play Next ON" else "Auto-Play Next OFF"
                    "Queue drawer, drag reorder & 10s countdown ($autoPlayStatus)"
                }
            }
            val target = if (isIptvSession) {
                when {
                    HudControlId.IPTV_CHANNEL_BROWSER.id !in ctx.settings.hudHiddenControls ->
                        WalkthroughTargetId.IPTV_CHANNEL_BROWSER_BUTTON
                    HudControlId.IPTV_LIVE_EPG.id !in ctx.settings.hudHiddenControls ->
                        WalkthroughTargetId.IPTV_LIVE_EPG_BUTTON
                    else ->
                        resolveFirstVisibleDockTarget(ctx.settings, HudControlId.TOOLS)
                }
            } else {
                if (HudControlId.UP_NEXT_QUEUE.id !in ctx.settings.hudHiddenControls) {
                    WalkthroughTargetId.UP_NEXT_QUEUE_BUTTON
                } else {
                    resolveFirstVisibleDockTarget(ctx.settings, HudControlId.TOOLS)
                }
            }
            RegisteredPlayerFeature(
                id = "up_next_queue",
                displayName = if (isIptvSession) {
                    "Channel Browser & Live EPG"
                } else {
                    "Up Next Queue & Auto-Play Next"
                },
                summary = if (isIptvSession) {
                    "Browse IPTV categories, favorites, recent channels & live TV schedules without leaving playback."
                } else {
                    "Manage upcoming local videos or IPTV playlist channels, reorder items & auto-advance local queues."
                },
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.PLAYBACK,
                targetId = target,
                associatedControlName = if (isIptvSession) {
                    "IPTV Bar -> Channels & TV Guide"
                } else {
                    "Top Bar Queue Button & Up Next Drawer"
                },
                whatItDoes = if (isIptvSession) {
                    "Opens the in-player Channel Browser drawer over live video with All, Favorites, Recent, and Category filters plus live Now & Next EPG info."
                } else {
                    "Lists the current item and upcoming local videos or IPTV playlist channels with tap-to-play, drag-to-reorder, swipe-to-remove, and a 10s Auto-Play Next countdown for local playback. Hidden automatically during standalone online stream playback."
                },
                whereToFind = if (isIptvSession) {
                    "Tap 'Channels' or 'TV Guide' in the IPTV bar directly above the timeline scrubber."
                } else {
                    "Tap the Queue icon in the top-right bar (or open Tools / More Options -> Up Next) while watching local media or IPTV channels."
                },
                howToUse = if (isIptvSession) {
                    "Tap Channels to search or switch channels instantly, tap ★ to favorite any channel, or tap CH-/CH+ (or swipe vertically) to zap channels."
                } else {
                    "Tap any queued video or channel to play immediately, drag handles to reorder upcoming items, or tap Cancel on the Auto-Play countdown card to stop advancing."
                },
                demoType = FeatureDemoType.OPEN_QUEUE_DRAWER,
                interactiveActionLabel = if (isIptvSession) "Open Channel Browser" else "Open Up Next Queue"
            )
        },

        // 13c. Previous, Next & 3-Second Restart Controls (Local Media & IPTV Channels — Hidden for Online Streams)
        PlayerFeatureDetector { ctx ->
            val isStreamBlocked = ctx.playerState.isStandaloneStreamOnly && !ctx.isInteractiveWalkthroughPreview
            val prevHidden = HudControlId.PREVIOUS_TRACK.id in ctx.settings.hudHiddenControls
            val nextHidden = HudControlId.NEXT_TRACK.id in ctx.settings.hudHiddenControls
            val isIptvSession = ctx.playerState.isIptvLiveSession || ctx.playerState.queueSourceType == QueueSourceType.IPTV
            val availability = when {
                isStreamBlocked -> PlayerFeatureAvailability.UNAVAILABLE
                prevHidden && nextHidden -> PlayerFeatureAvailability.PARTIAL
                else -> PlayerFeatureAvailability.AVAILABLE
            }
            val reason = when {
                isStreamBlocked -> "Unavailable for standalone stream videos — Previous/Next transport buttons are hidden for streams"
                prevHidden && nextHidden -> "Hidden in HUD Customization; Previous/Next buttons available for local media and IPTV channels"
                isIptvSession -> "Center Previous & Next buttons plus CH-/CH+ bar active for switching IPTV playlist channels"
                else -> "Center Previous (restarts after 3s) & Next queue buttons active for local media"
            }
            val target = if (prevHidden && nextHidden && isIptvSession && HudControlId.IPTV_CHANNEL_BROWSER.id !in ctx.settings.hudHiddenControls) {
                WalkthroughTargetId.IPTV_CHANNEL_BROWSER_BUTTON
            } else {
                WalkthroughTargetId.TRANSPORT_CENTER
            }
            RegisteredPlayerFeature(
                id = "previous_next_transport",
                displayName = "Previous, Next & 3s Restart",
                summary = "Switch between queued local videos or IPTV playlist channels, or tap Previous after 3s on local video to restart.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.PLAYBACK,
                targetId = target,
                associatedControlName = "Center Previous & Next Buttons",
                whatItDoes = "Adds Next and Previous queue buttons alongside Play/Pause for local media and IPTV playlist channels. Tapping Previous after 3 seconds restarts local videos; on IPTV playlists it switches directly to the previous channel. Hidden automatically for standalone stream videos.",
                whereToFind = "Located on the outer sides of the center transport controls during local and IPTV playlist playback.",
                howToUse = "Tap Next to advance to the next video or IPTV channel, or tap Previous to go back (or restart a local video after 3s).",
                demoType = FeatureDemoType.TRANSPORT_SEEK_DEMO
            )
        },

        // 14. Video Quality & Anti-Buffer Profiles
        PlayerFeatureDetector { ctx ->
            val isAudioOnly = ctx.playerState.isAudioOnlyMode
            val availability = if (isAudioOnly) {
                PlayerFeatureAvailability.PARTIAL
            } else {
                PlayerFeatureAvailability.AVAILABLE
            }
            val reason = if (isAudioOnly) {
                "Anti-Buffer profiles active; video resolution tracks hidden in Audio-Only mode"
            } else {
                "Buffer profile: ${ctx.settings.streamBufferMode.shortLabel} + Adaptive/Manual quality"
            }
            RegisteredPlayerFeature(
                id = "quality_buffer",
                displayName = "Quality & Anti-Buffer Profiles",
                summary = "Switch Balanced, Low Net & Instant Start buffers plus video resolutions.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.PLAYBACK,
                targetId = resolveFirstVisibleDockTarget(ctx.settings, HudControlId.QUALITY, HudControlId.TOOLS),
                associatedControlName = "Quality Dock Button",
                whatItDoes = "Adjusts adaptive bitrate track selection and switches Media3 pre-buffering profiles for unstable or fast connections.",
                whereToFind = "Tap 'Quality' in the bottom dock.",
                howToUse = "Choose Auto or a specific resolution (e.g., 1080p/720p), or switch Anti-Buffer Mode between Balanced, Low Net, and Fast Start.",
                demoType = FeatureDemoType.OPEN_QUALITY_SHEET,
                interactiveActionLabel = "Open Quality & Buffer"
            )
        },

        // 15. Playback Tools (Sleep Timer, A-B Repeat, Night Mode, Video Enhancement & Stats)
        PlayerFeatureDetector { ctx ->
            val remSec = ctx.playerState.sleepTimerRemainingSec
            val reason = buildString {
                append("Video Enhancement, Compact Stats, Sleep Timer, A-B Loop & Night Mode ready")
                if (remSec != null && remSec > 0L) {
                    append(" • Timer ${formatSleepTimerCountdown(remSec)}")
                }
            }
            RegisteredPlayerFeature(
                id = "playback_tools",
                displayName = "Playback Tools & Utilities",
                summary = "Access Video Enhancement, Compact Stats, Sleep Timer, A-B Loop & Night Mode.",
                availability = PlayerFeatureAvailability.AVAILABLE,
                availabilityReason = reason,
                category = PlayerFeatureCategory.UTILITIES,
                targetId = resolveFirstVisibleDockTarget(ctx.settings, HudControlId.TOOLS),
                associatedControlName = "Tools Dock Button",
                whatItDoes = "Centralizes Video Enhancement, Compact Playback Statistics, custom Hours/Minutes Sleep Timer, A-B section looping, Night Mode warm dim, and jump-to-timestamp.",
                whereToFind = "Tap 'Tools' at the far right of the bottom dock.",
                howToUse = "Open Tools to launch Video Enhancement or Playback Stats, toggle Night Mode, set A and B loop markers, schedule a Sleep Timer, or jump to any timestamp.",
                demoType = FeatureDemoType.OPEN_TOOLS_SHEET,
                interactiveActionLabel = "Open Playback Tools"
            )
        },

        // 16. Screen & Control Lock Mode
        PlayerFeatureDetector { ctx ->
            val unlockMode = ctx.settings.resolvedLockUnlockMode()
            val confirmLabel = if (ctx.settings.lockRequireConfirmation) " + confirm step" else ""
            val allowedCount = ctx.settings.lockAllowedControls.size
            val lockVisible = HudControlId.LOCK.id !in ctx.settings.hudHiddenControls
            RegisteredPlayerFeature(
                id = "screen_lock",
                displayName = "Screen & Control Lock",
                summary = "Lock touch input with customizable unlock gestures and allowed quick controls.",
                availability = PlayerFeatureAvailability.AVAILABLE,
                availabilityReason = "Unlock: ${unlockMode.label}$confirmLabel • $allowedCount allowed control(s)",
                category = PlayerFeatureCategory.UTILITIES,
                targetId = if (lockVisible) WalkthroughTargetId.LOCK_BUTTON else resolveTopOrDockFallback(ctx.settings),
                associatedControlName = if (lockVisible) "Top Bar Lock Button" else "Screen Lock Settings",
                whatItDoes = "Shields playback buttons, timeline, and gestures against accidental touches while letting you choose your unlock method (Tap, Long-Press, or Double-Tap), optional confirmation, and allowed controls while locked.",
                whereToFind = "Tap the Lock icon in the top-right bar, or configure unlock behavior in Player Customization -> Screen Lock.",
                howToUse = "Tap Lock to shield controls. Tap the screen anytime to reveal your Lock badge, allowed quick controls, and Unlock pill.",
                demoType = FeatureDemoType.LOCK_CONTROLS_DEMO
            )
        },

        // 17. More Options (Screenshot, Frame Step, Repeat, Audio-Only)
        PlayerFeatureDetector { ctx ->
            val topOptionsVisible = HudControlId.TOP_OPTIONS.id !in ctx.settings.hudHiddenControls
            RegisteredPlayerFeature(
                id = "more_options_tools",
                displayName = "Frame Step, Screenshot & Repeat",
                summary = "Save frame screenshots, step ±1 frame, Repeat modes & Play as Audio.",
                availability = PlayerFeatureAvailability.AVAILABLE,
                availabilityReason = "Screenshot save/copy, frame step, Repeat & Audio-Only ready",
                category = PlayerFeatureCategory.UTILITIES,
                targetId = if (topOptionsVisible) {
                    WalkthroughTargetId.MORE_OPTIONS_BUTTON
                } else {
                    resolveFirstVisibleDockTarget(ctx.settings, HudControlId.TOOLS)
                },
                associatedControlName = if (topOptionsVisible) "Top Bar More Options (⋮)" else "Tools Dock Button",
                whatItDoes = "Provides Copy Playing URL, Play as Audio background mode, Screenshot capture, Repeat Off/One/All, and paused Previous/Next Frame stepping.",
                whereToFind = "Tap the three-dot (⋮) button on the far top-right of the player bar.",
                howToUse = "Open More Options to snap a high-res screenshot to Gallery, toggle Repeat One/All, or step frame-by-frame while paused.",
                demoType = FeatureDemoType.OPEN_OPTIONS_SHEET,
                interactiveActionLabel = "Open More Options"
            )
        },

        // 18. Live Stream Edge Catch-Up (Context-aware — only shown in walkthrough during live streams)
        PlayerFeatureDetector { ctx ->
            val isLive = ctx.playerState.isLiveStream
            RegisteredPlayerFeature(
                id = "live_edge_catchup",
                displayName = "Live Edge Catch-Up",
                summary = "Jump immediately back to the live broadcast edge.",
                availability = if (isLive) PlayerFeatureAvailability.AVAILABLE else PlayerFeatureAvailability.UNAVAILABLE,
                availabilityReason = if (isLive) {
                    if (ctx.playerState.isAtLiveEdge) "Live stream at real-time edge" else "Behind live edge — tap LIVE pill to catch up"
                } else {
                    "Only active during Live IPTV / HLS / RTSP broadcasts"
                },
                category = PlayerFeatureCategory.PLAYBACK,
                targetId = WalkthroughTargetId.LIVE_EDGE_PILL,
                associatedControlName = "Top Bar ● LIVE Status Pill",
                whatItDoes = "Tracks live broadcast latency and lets you jump straight back to the live edge in one tap if you paused or scrubbed behind.",
                whereToFind = "Appears automatically as a glowing ● LIVE pill below the top bar during live streams.",
                howToUse = "Tap the ● LIVE pill anytime to resync to the latest broadcast frame.",
                demoType = FeatureDemoType.LIVE_CATCHUP_DEMO
            )
        },

        // 19. Video Enhancement & Immersive Live Vertical Slider Mode
        PlayerFeatureDetector { ctx ->
            val state = ctx.playerState
            val isDrm = state.stats.drmStatus != "None" &&
                state.stats.drmStatus.isNotBlank() &&
                state.stats.drmStatus != "N/A"
            val capability = VideoEnhancementEngine.detectCapability(
                isDrmProtected = isDrm && !ctx.isInteractiveWalkthroughPreview,
                isAudioOnly = state.isAudioOnlyMode && !ctx.isInteractiveWalkthroughPreview
            )
            val enhConfig = ctx.settings.toVideoEnhancementConfig()
            val activePreset = enhConfig.preset
            val nightSummary = if (enhConfig.nightModeEnabled) {
                " • Night Mode ${enhConfig.nightModeIntensityPercent}%"
            } else {
                " • Night Mode ready"
            }
            val availability = when {
                !capability.isPipelineSupported && !capability.isNightModeSupported -> PlayerFeatureAvailability.UNAVAILABLE
                !capability.isPipelineSupported && capability.isNightModeSupported -> PlayerFeatureAvailability.PARTIAL
                !capability.isSharpeningSupported -> PlayerFeatureAvailability.PARTIAL
                else -> PlayerFeatureAvailability.AVAILABLE
            }
            val reason = when {
                !capability.isPipelineSupported && capability.isNightModeSupported ->
                    "DRM secure surface: Night Mode Low Brightness Filter active; color shaders blocked"
                !capability.isPipelineSupported -> capability.unavailableReason ?: "Unavailable for current media"
                !capability.isSharpeningSupported -> "Live GPU color presets (${activePreset.label})$nightSummary; Sharpening requires Android 13+"
                else -> "Live GPU presets (${activePreset.label}), 6 sliders & Night Mode Low Brightness$nightSummary"
            }
            RegisteredPlayerFeature(
                id = "video_enhancement",
                displayName = "Video Enhancement & Night Mode",
                summary = "GPU picture presets, Immersive Horizontal Slider & independent Night Mode low-brightness filter.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.DISPLAY,
                targetId = resolveFirstVisibleDockTarget(ctx.settings, HudControlId.VIDEO_ENHANCEMENT, HudControlId.TOOLS),
                associatedControlName = if (isDockControlRendered(ctx.settings, HudControlId.VIDEO_ENHANCEMENT)) {
                    "Enhance Dock Button"
                } else {
                    "Tools / More Options -> Video Enhancement"
                },
                whatItDoes = "Applies real-time GPU Brightness, Contrast, Saturation, Gamma, Color Temperature, Sharpening, presets (Cinema, Vivid, Warm, Cool), and an independent Night Mode Low Brightness Filter (0%–100% with Dim, Night & Deep Night presets) across fullscreen and PiP. Dragging any horizontal slider hides the panel into a floating horizontal slider over unobstructed live video.",
                whereToFind = "Open 'Tools' in the bottom dock or 'More Options' (⋮) and select Video Enhancement.",
                howToUse = "Choose a preset, toggle Night Mode or tap Dim / Night / Deep Night, or slide any horizontal bar left or right—the controller hides automatically for unobstructed live preview, then reappears on release.",
                demoType = FeatureDemoType.OPEN_VIDEO_ENHANCEMENT,
                interactiveActionLabel = "Open Video Enhancement"
            )
        },

        // 20. Compact Playback Statistics Overlay
        PlayerFeatureDetector { ctx ->
            val enabledCount = ctx.settings.statsVisibleFields.size
            RegisteredPlayerFeature(
                id = "playback_stats",
                displayName = "Compact Playback Statistics",
                summary = "Minimal floating corner telemetry for resolution, codecs, FPS, bitrate & buffering.",
                availability = PlayerFeatureAvailability.AVAILABLE,
                availabilityReason = "Compact floating HUD ready ($enabledCount metrics visible • N/A for unavailable fields)",
                category = PlayerFeatureCategory.UTILITIES,
                targetId = resolveFirstVisibleDockTarget(ctx.settings, HudControlId.PLAYBACK_STATS, HudControlId.TOOLS),
                associatedControlName = if (isDockControlRendered(ctx.settings, HudControlId.PLAYBACK_STATS)) {
                    "Stats Dock Button"
                } else {
                    "Tools / More Options -> Playback Stats"
                },
                whatItDoes = "Displays a compact, unobtrusive floating corner readout of real ExoPlayer telemetry (resolution, video/audio codecs, FPS, bitrates, decoder, dropped frames & buffer) with per-metric chips and one-tap copy.",
                whereToFind = "Open 'Tools' in the bottom dock or 'More Options' (⋮) and toggle Playback Statistics.",
                howToUse = "Toggle Stats ON to pin the compact readout in the top-right corner, tap the tune icon to filter metrics, copy a troubleshooting report, or tap × to dismiss.",
                demoType = FeatureDemoType.TOGGLE_PLAYBACK_STATS,
                interactiveActionLabel = "Toggle Stats Overlay"
            )
        },

        // 21. TV Casting (Chromecast & DLNA / UPnP)
        PlayerFeatureDetector { ctx ->
            val state = ctx.playerState
            val isDrm = state.stats.drmStatus != "None" &&
                state.stats.drmStatus.isNotBlank() &&
                state.stats.drmStatus != "N/A"
            val castVisible = HudControlId.CAST.id !in ctx.settings.hudHiddenControls
            val availability = when {
                isDrm && !ctx.isInteractiveWalkthroughPreview -> PlayerFeatureAvailability.UNAVAILABLE
                (!ctx.settings.castDiscoveryEnabled && !ctx.isInteractiveWalkthroughPreview) || !castVisible ->
                    PlayerFeatureAvailability.PARTIAL
                else -> PlayerFeatureAvailability.AVAILABLE
            }
            val activeDev = ctx.castState.activeDevice
            val reason = when {
                isDrm && !ctx.isInteractiveWalkthroughPreview ->
                    "Unavailable for DRM-protected playback"
                ctx.castState.isCastingActive && activeDev != null ->
                    "Casting to ${activeDev.name} (${activeDev.protocol.badge}) • ${ctx.settings.resolvedCastDisconnectBehavior().shortLabel} on exit"
                !castVisible ->
                    "Top-bar Cast button hidden in HUD Customization; restore it in Customize Player -> HUD"
                !ctx.settings.castDiscoveryEnabled && !ctx.isInteractiveWalkthroughPreview ->
                    "Wi-Fi TV discovery disabled in Settings -> TV Casting"
                else ->
                    "Chromecast & DLNA/UPnP Smart TVs (${ctx.settings.resolvedCastProtocolPreference().shortLabel} • ${ctx.settings.resolvedCastDisconnectBehavior().shortLabel})"
            }
            val target = if (castVisible) {
                WalkthroughTargetId.CAST_BUTTON
            } else {
                resolveTopOrDockFallback(ctx.settings)
            }
            RegisteredPlayerFeature(
                id = "tv_casting",
                displayName = "TV Casting (Chromecast & DLNA)",
                summary = "Stream local videos, streams & IPTV to nearby Chromecast or DLNA/UPnP Smart TVs.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.PLAYBACK,
                targetId = target,
                associatedControlName = if (castVisible) "Top Bar Cast Button & Device Picker" else "HUD Customization -> TV Cast",
                whatItDoes = "Discovers Chromecast and DLNA/UPnP Smart TVs on Wi-Fi, relays local files and compatible streams via an adaptive LAN HTTP server, and syncs play, pause, seek, volume & disconnect handoff.",
                whereToFind = "Tap the Cast icon in the top-right bar (left of Lock), or configure protocol priority & disconnect behavior in Settings -> TV Casting.",
                howToUse = "Pick a discovered TV in the Cast dialog to transfer playback. Use the player transport and timeline to control the TV, or tap Disconnect to stop TV playback or resume locally.",
                demoType = FeatureDemoType.OPEN_CAST_PICKER,
                interactiveActionLabel = "Open TV Cast Picker"
            )
        },

        // 22. IPTV Channel Zapper, Swipe & Live EPG
        PlayerFeatureDetector { ctx ->
            val isIptvSession = ctx.playerState.isIptvLiveSession || ctx.playerState.queueSourceType == QueueSourceType.IPTV
            val availability = if (isIptvSession || ctx.isInteractiveWalkthroughPreview) {
                PlayerFeatureAvailability.AVAILABLE
            } else {
                PlayerFeatureAvailability.UNAVAILABLE
            }
            val reason = if (!isIptvSession && !ctx.isInteractiveWalkthroughPreview) {
                "Only active during IPTV playlist playback — open an IPTV channel for CH-/CH+, swipe zap & TV Guide"
            } else {
                val swipeStatus = if (ctx.settings.iptvSwipeChannelSwitch) "Vertical swipe ON" else "Vertical swipe OFF"
                "CH-/CH+ bar, TV Guide EPG, $swipeStatus & ${ctx.settings.iptvChannelInfoDurationSec}s Channel Banner ready"
            }
            val target = when {
                HudControlId.IPTV_LIVE_EPG.id !in ctx.settings.hudHiddenControls ->
                    WalkthroughTargetId.IPTV_LIVE_EPG_BUTTON
                HudControlId.IPTV_CHANNEL_BROWSER.id !in ctx.settings.hudHiddenControls ->
                    WalkthroughTargetId.IPTV_CHANNEL_BROWSER_BUTTON
                else ->
                    WalkthroughTargetId.TRANSPORT_CENTER
            }
            RegisteredPlayerFeature(
                id = "iptv_zapper_epg",
                displayName = "IPTV Zapper, Swipe & Live EPG",
                summary = "Zap channels with CH-/CH+ or vertical swipe, view Now & Next banners & open Live TV Guide.",
                availability = availability,
                availabilityReason = reason,
                category = PlayerFeatureCategory.PLAYBACK,
                targetId = target,
                associatedControlName = "IPTV Zapper Bar (CH- / TV Guide / CH+) & Swipe",
                whatItDoes = "Adds CH-/CH+ stepping, vertical swipe-to-zap channel switching, a timed TV-style Channel Info banner with Now/Next program details, and a live EPG schedule overlay.",
                whereToFind = "Appears directly above the timeline scrubber during IPTV playback (CH-, Channels, TV Guide, CH+) plus the 'Now:' pill below the channel title.",
                howToUse = "Tap CH-/CH+ or swipe up/down on unzoomed live TV to zap channels, and tap TV Guide or the 'Now:' pill to check upcoming schedules & favorite channels.",
                demoType = FeatureDemoType.OPEN_LIVE_EPG,
                interactiveActionLabel = if (isIptvSession) "Open Live TV Guide" else null
            )
        },

        // 23. Player Customization Center
        PlayerFeatureDetector { ctx ->
            val hiddenHudCount = ctx.settings.hudHiddenControls.size
            val reason = if (hiddenHudCount > 0) {
                "HUD ($hiddenHudCount hidden), Gestures, Screen Lock, Video, Audio & Backup ready"
            } else {
                "Customize HUD controls, Gestures, Screen Lock, Video/Audio defaults & JSON backup"
            }
            RegisteredPlayerFeature(
                id = "player_customization",
                displayName = "Player Customization Center",
                summary = "Personalize HUD dock order, gesture mapping, lock behavior, defaults & backups.",
                availability = PlayerFeatureAvailability.AVAILABLE,
                availabilityReason = reason,
                category = PlayerFeatureCategory.UTILITIES,
                targetId = resolveTopOrDockFallback(ctx.settings),
                associatedControlName = "More Options (⋮) / Tools / Settings -> Customize",
                whatItDoes = "Gives you unified control over HUD dock ordering & visibility, gesture actions & sensitivity, screen lock unlock rules, default orientation/zoom/audio/subtitles, and category or full reset.",
                whereToFind = "Open 'More Options' (⋮) or 'Tools' -> Customize Player, or visit Settings -> Player Customization Center.",
                howToUse = "Switch between HUD, Gestures, Lock, Video, Audio, Subtitles, Playback, and Reset tabs—every change persists automatically across sessions.",
                demoType = FeatureDemoType.OPEN_CUSTOMIZATION_CENTER,
                interactiveActionLabel = "Open Customization"
            )
        }
    )

    fun auditFeatures(context: FeatureAuditContext): List<RegisteredPlayerFeature> {
        return registeredDetectors.map { it.evaluate(context) }
    }

    fun buildWalkthroughSteps(context: FeatureAuditContext): List<RegisteredPlayerFeature> {
        return auditFeatures(context).filter { it.isWalkthroughEligible }
    }
}
