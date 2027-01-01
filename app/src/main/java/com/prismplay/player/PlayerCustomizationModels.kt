package com.prismplay.player

/**
 * Individual real-time metrics displayed in the Playback Statistics Overlay.
 * Users can toggle each field on or off independently.
 */
enum class StatsOverlayField(
    val id: String,
    val label: String,
    val shortLabel: String,
    val defaultVisible: Boolean = true
) {
    VIDEO_RESOLUTION("video_resolution", "Video Resolution", "Res", defaultVisible = true),
    VIDEO_CODEC("video_codec", "Video Codec", "Video", defaultVisible = true),
    AUDIO_CODEC("audio_codec", "Audio Codec", "Audio", defaultVisible = true),
    CURRENT_FPS("current_fps", "Current FPS", "FPS", defaultVisible = true),
    VIDEO_BITRATE("video_bitrate", "Video Bitrate", "Bitrate", defaultVisible = true),
    AUDIO_BITRATE("audio_bitrate", "Audio Bitrate", "A.Rate", defaultVisible = false),
    AUDIO_DETAILS("audio_details", "Audio Sample Rate & Channels", "Channels", defaultVisible = false),
    VIDEO_DECODER("video_decoder", "Video Decoder (HW/SW)", "Decoder", defaultVisible = false),
    DROPPED_FRAMES("dropped_frames", "Dropped Frames", "Dropped", defaultVisible = false),
    PLAYBACK_POSITION("playback_position", "Playback Position", "Pos", defaultVisible = false),
    BUFFERING("buffering", "Buffering Duration & %", "Buffer", defaultVisible = true),
    STREAMING_INFO("streaming_info", "Streaming Info", "Stream", defaultVisible = false);

    companion object {
        val ALL_IDS: Set<String> = entries.map { it.id }.toSet()
        val DEFAULT_VISIBLE_IDS: Set<String> = entries.filter { it.defaultVisible }.map { it.id }.toSet()

        fun fromId(id: String?): StatsOverlayField? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
    }
}

/**
 * Supported unlock gestures when Screen & Control Lock is active.
 */
enum class LockUnlockMode(
    val id: String,
    val label: String,
    val instruction: String
) {
    TAP_BUTTON(
        id = "tap_button",
        label = "Tap Unlock",
        instruction = "Tap Unlock to restore controls"
    ),
    LONG_PRESS(
        id = "long_press",
        label = "Long-Press",
        instruction = "Hold Unlock for 0.8s to unlock"
    ),
    DOUBLE_TAP(
        id = "double_tap",
        label = "Double-Tap",
        instruction = "Double-tap Unlock to restore controls"
    );

    companion object {
        fun fromId(id: String?): LockUnlockMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
                ?: TAP_BUTTON
    }
}

/**
 * Controls that can optionally remain accessible while Screen & Control Lock is active.
 */
enum class LockedAllowedControl(
    val id: String,
    val label: String,
    val description: String,
    val defaultAllowed: Boolean
) {
    FAST_SPEED(
        id = "fast_speed",
        label = "2x Speed Hold & Lock",
        description = "Allow long-press or pill toggle for temporary fast speed",
        defaultAllowed = true
    ),
    PLAY_PAUSE(
        id = "play_pause",
        label = "Play / Pause Button",
        description = "Show a minimal play/pause button on the locked bar",
        defaultAllowed = false
    ),
    VOLUME_CONTROLS(
        id = "volume_controls",
        label = "Quick Volume Controls",
        description = "Allow compact -/+ volume adjustment while locked",
        defaultAllowed = false
    ),
    ROTATION(
        id = "rotation",
        label = "Screen Orientation",
        description = "Allow switching portrait/landscape while locked",
        defaultAllowed = false
    ),
    STATS_BADGE(
        id = "stats_badge",
        label = "Stats Overlay Toggle",
        description = "Allow toggling playback statistics while locked",
        defaultAllowed = false
    );

    companion object {
        val DEFAULT_ALLOWED_IDS: Set<String> = entries.filter { it.defaultAllowed }.map { it.id }.toSet()
        val ALL_IDS: Set<String> = entries.map { it.id }.toSet()

        fun fromId(id: String?): LockedAllowedControl? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
    }
}

/**
 * Customizable HUD buttons in the player bottom dock and top bar.
 */
enum class HudControlId(
    val id: String,
    val label: String,
    val isDockControl: Boolean,
    val defaultVisible: Boolean = true,
    val isConfigurableHudItem: Boolean = true
) {
    AUDIO("audio", "Audio Track & Boost", isDockControl = true),
    SUBTITLES("subtitles", "Subtitles", isDockControl = true),
    SPEED("speed", "Playback Speed", isDockControl = true),
    QUALITY("quality", "Video Quality", isDockControl = true),
    ASPECT_RATIO("aspect_ratio", "Aspect Ratio", isDockControl = true),
    TOOLS("tools", "Tools Menu", isDockControl = true),
    EQUALIZER("equalizer", "Equalizer", isDockControl = true, defaultVisible = false),
    VIDEO_ENHANCEMENT("video_enhancement", "Video Enhancement", isDockControl = true, defaultVisible = false),
    PLAYBACK_STATS("playback_stats", "Playback Statistics", isDockControl = true, defaultVisible = false),
    DOCK_PIP("dock_pip", "Picture-in-Picture (PiP)", isDockControl = true, defaultVisible = false),
    LOCK("lock", "Screen Lock", isDockControl = false),
    PIP("pip", "Picture-in-Picture", isDockControl = false),
    ROTATE("rotate", "Rotate Screen", isDockControl = false),
    PREVIOUS_TRACK("previous_track", "Previous Video Button", isDockControl = false),
    NEXT_TRACK("next_track", "Next Video Button", isDockControl = false),
    UP_NEXT_QUEUE("up_next_queue", "Up Next Queue Button", isDockControl = false),
    TOP_OPTIONS("top_options", "More Options", isDockControl = false),
    CAST("cast", "TV Cast Button", isDockControl = false),
    SIDE_BRIGHTNESS("side_brightness", "Brightness Edge Slider", isDockControl = false),
    SIDE_VOLUME("side_volume", "Volume Edge Slider", isDockControl = false),
    IPTV_CHANNEL_UP("iptv_channel_up", "IPTV Channel Up", isDockControl = false),
    IPTV_CHANNEL_DOWN("iptv_channel_down", "IPTV Channel Down", isDockControl = false),
    IPTV_CHANNEL_BROWSER("iptv_channel_browser", "IPTV Channel Browser", isDockControl = false),
    IPTV_LIVE_EPG("iptv_live_epg", "IPTV Live EPG Info", isDockControl = false),
    IPTV_CHANNEL_INFO_OVERLAY("iptv_channel_info_overlay", "IPTV Channel Info Banner", isDockControl = false);

    companion object {
        val DEFAULT_DOCK_ORDER: List<String> = entries
            .filter { it.isDockControl }
            .map { it.id }

        val OPTIONAL_DOCK_IDS: Set<String> = entries
            .filter { it.isDockControl && !it.defaultVisible }
            .map { it.id }
            .toSet()

        val ALL_IDS: Set<String> = entries.map { it.id }.toSet()

        fun fromId(id: String?): HudControlId? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }

        fun sanitizeDockOrder(raw: List<String>): List<String> {
            val valid = raw.filter { id -> entries.any { it.isDockControl && it.id == id } }.distinct()
            return valid + DEFAULT_DOCK_ORDER.filter { it !in valid }
        }
    }
}

/**
 * Curated HUD density presets for one-tap switching between a clean minimal phone HUD (Easy),
 * balanced controls (Standard), and full studio dock (Pro).
 */
enum class HudPreset(
    val id: String,
    val label: String,
    val shortDescription: String,
    val hiddenControls: Set<String>,
    val visibleOptionalDockControls: Set<String>
) {
    EASY(
        id = "easy",
        label = "Easy",
        shortDescription = "Clean phone HUD: Audio, Subs & Tools",
        hiddenControls = setOf(
            HudControlId.SPEED.id,
            HudControlId.QUALITY.id,
            HudControlId.ASPECT_RATIO.id,
            HudControlId.UP_NEXT_QUEUE.id,
            HudControlId.PREVIOUS_TRACK.id,
            HudControlId.NEXT_TRACK.id,
            HudControlId.SIDE_BRIGHTNESS.id,
            HudControlId.SIDE_VOLUME.id
        ),
        visibleOptionalDockControls = emptySet()
    ),
    STANDARD(
        id = "standard",
        label = "Standard",
        shortDescription = "Balanced dock with Speed, Quality & Aspect Ratio",
        hiddenControls = emptySet(),
        visibleOptionalDockControls = emptySet()
    ),
    PRO(
        id = "pro",
        label = "Pro",
        shortDescription = "Full studio dock with Equalizer, Enhance, Stats & PiP",
        hiddenControls = emptySet(),
        visibleOptionalDockControls = HudControlId.OPTIONAL_DOCK_IDS
    ),
    CUSTOM(
        id = "custom",
        label = "Custom",
        shortDescription = "Tailored control visibility",
        hiddenControls = emptySet(),
        visibleOptionalDockControls = emptySet()
    );

    companion object {
        val SELECTABLE_PRESETS: List<HudPreset> = listOf(EASY, STANDARD, PRO)

        fun fromId(id: String?): HudPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
                ?: EASY

        fun detect(hiddenControls: Set<String>, visibleOptionalDockControls: Set<String>): HudPreset =
            SELECTABLE_PRESETS.firstOrNull {
                it.hiddenControls == hiddenControls && it.visibleOptionalDockControls == visibleOptionalDockControls
            } ?: CUSTOM
    }
}

/**
 * Quick-access menu items inside the player Tools / Options sheets.
 */
enum class QuickMenuControlId(
    val id: String,
    val label: String,
    val defaultVisible: Boolean = true
) {
    PLAYBACK_STATS("stats", "Playback Statistics", true),
    VIDEO_ENHANCEMENT("enhancement", "Video Enhancement", true),
    AUDIO_EQUALIZER("equalizer", "Audio Equalizer", true),
    SCREENSHOT("screenshot", "Screenshot Frame", true),
    SLEEP_TIMER("sleep_timer", "Sleep Timer", true),
    AB_REPEAT("ab_repeat", "A-B Loop", true),
    NIGHT_MODE("night_mode", "Night Mode", true),
    AUDIO_ONLY("audio_only", "Audio-Only Mode", true),
    FRAME_STEP("frame_step", "Frame-by-Frame Step", true),
    VIDEO_QUALITY("video_quality", "Video Quality", true),
    UP_NEXT_QUEUE("up_next_queue", "Up Next Queue", true),
    CUSTOMIZATION_CENTER("customization", "Player Customization", true);

    companion object {
        val ALL_IDS: Set<String> = entries.map { it.id }.toSet()
        val DEFAULT_VISIBLE_IDS: Set<String> = entries.filter { it.defaultVisible }.map { it.id }.toSet()
    }
}

/**
 * Supported interactive touch gestures inside the video player.
 */
enum class GestureSlot(
    val id: String,
    val label: String,
    val description: String,
    val defaultAction: GestureAction,
    val supportedActions: List<GestureAction>
) {
    DOUBLE_TAP_LEFT(
        id = "double_tap_left",
        label = "Double-Tap Left",
        description = "Double-tap left third of video",
        defaultAction = GestureAction.SEEK_BACKWARD,
        supportedActions = listOf(
            GestureAction.SEEK_BACKWARD,
            GestureAction.SEEK_FORWARD,
            GestureAction.PLAY_PAUSE,
            GestureAction.TOGGLE_MUTE,
            GestureAction.TOGGLE_LOCK,
            GestureAction.NONE
        )
    ),
    DOUBLE_TAP_CENTER(
        id = "double_tap_center",
        label = "Double-Tap Center",
        description = "Double-tap center of video",
        defaultAction = GestureAction.PLAY_PAUSE,
        supportedActions = listOf(
            GestureAction.PLAY_PAUSE,
            GestureAction.SEEK_BACKWARD,
            GestureAction.SEEK_FORWARD,
            GestureAction.TOGGLE_MUTE,
            GestureAction.TOGGLE_LOCK,
            GestureAction.NONE
        )
    ),
    DOUBLE_TAP_RIGHT(
        id = "double_tap_right",
        label = "Double-Tap Right",
        description = "Double-tap right third of video",
        defaultAction = GestureAction.SEEK_FORWARD,
        supportedActions = listOf(
            GestureAction.SEEK_FORWARD,
            GestureAction.SEEK_BACKWARD,
            GestureAction.PLAY_PAUSE,
            GestureAction.TOGGLE_MUTE,
            GestureAction.TOGGLE_LOCK,
            GestureAction.NONE
        )
    ),
    VERTICAL_SWIPE_LEFT(
        id = "vertical_swipe_left",
        label = "Vertical Swipe Left",
        description = "Slide up or down on left half",
        defaultAction = GestureAction.BRIGHTNESS,
        supportedActions = listOf(
            GestureAction.BRIGHTNESS,
            GestureAction.VOLUME,
            GestureAction.NONE
        )
    ),
    VERTICAL_SWIPE_RIGHT(
        id = "vertical_swipe_right",
        label = "Vertical Swipe Right",
        description = "Slide up or down on right half",
        defaultAction = GestureAction.VOLUME,
        supportedActions = listOf(
            GestureAction.VOLUME,
            GestureAction.BRIGHTNESS,
            GestureAction.NONE
        )
    ),
    HORIZONTAL_SWIPE(
        id = "horizontal_swipe",
        label = "Horizontal Scrub",
        description = "Drag left or right to seek timeline",
        defaultAction = GestureAction.SEEK_SCRUB,
        supportedActions = listOf(
            GestureAction.SEEK_SCRUB,
            GestureAction.NONE
        )
    ),
    PINCH_ZOOM(
        id = "pinch_zoom",
        label = "Pinch to Zoom",
        description = "Two-finger pinch to zoom and pan video",
        defaultAction = GestureAction.ZOOM,
        supportedActions = listOf(
            GestureAction.ZOOM,
            GestureAction.NONE
        )
    ),
    LONG_PRESS(
        id = "long_press",
        label = "Long-Press Hold",
        description = "Hold video for temporary fast speed",
        defaultAction = GestureAction.TEMP_SPEED,
        supportedActions = listOf(
            GestureAction.TEMP_SPEED,
            GestureAction.PLAY_PAUSE,
            GestureAction.TOGGLE_LOCK,
            GestureAction.NONE
        )
    );

    companion object {
        val DEFAULT_ACTION_MAP: Map<String, String> = entries.associate { it.id to it.defaultAction.id }

        fun fromId(id: String?): GestureSlot? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
    }
}

enum class GestureAction(
    val id: String,
    val label: String
) {
    SEEK_BACKWARD("seek_backward", "Seek Backward"),
    SEEK_FORWARD("seek_forward", "Seek Forward"),
    PLAY_PAUSE("play_pause", "Play / Pause"),
    BRIGHTNESS("brightness", "Brightness"),
    VOLUME("volume", "Volume"),
    SEEK_SCRUB("seek_scrub", "Timeline Scrub"),
    ZOOM("zoom", "Pinch Zoom"),
    TEMP_SPEED("temp_speed", "Temporary Fast Speed"),
    TOGGLE_MUTE("toggle_mute", "Mute / Unmute"),
    TOGGLE_LOCK("toggle_lock", "Lock / Unlock Screen"),
    NONE("none", "Disabled");

    companion object {
        fun fromId(id: String?): GestureAction =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
                ?: NONE
    }
}

enum class DefaultAudioTrackMode(val id: String, val label: String, val description: String) {
    AUTO("auto", "Auto (Stream Default)", "Follow container or stream default track"),
    PREFERRED_LANGUAGE("preferred_language", "Preferred Language", "Prefer the configured audio language when present"),
    REMEMBER_LAST("remember_last", "Remember Last Language", "Reuse the last audio language you selected");

    companion object {
        fun fromId(id: String?): DefaultAudioTrackMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
                ?: AUTO
    }
}

enum class PreferredZoomMode(val id: String, val label: String, val initialScale: Float) {
    DEFAULT_1X("default_1x", "1.0x Original", 1f),
    ZOOM_115("zoom_115", "1.15x Mild Zoom", 1.15f),
    ZOOM_135("zoom_135", "1.35x Cinema Crop", 1.35f),
    REMEMBER_LAST("remember_last", "Remember Last Zoom", 1f);

    companion object {
        fun fromId(id: String?): PreferredZoomMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
                ?: DEFAULT_1X
    }
}

enum class DefaultOrientationMode(val id: String, val label: String, val description: String) {
    AUTO("auto", "Auto (Sensor)", "Rotate naturally with device orientation"),
    PORTRAIT("portrait", "Portrait", "Start player in vertical portrait orientation"),
    LANDSCAPE("landscape", "Landscape", "Start player in fullscreen landscape"),
    SENSOR_LANDSCAPE("sensor_landscape", "Sensor Landscape", "Auto-flip between both landscape sides");

    companion object {
        fun fromId(id: String?): DefaultOrientationMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
                ?: AUTO
    }
}

enum class DecoderPreference(val id: String, val label: String, val description: String) {
    AUTO("auto", "Auto (Balanced)", "Use hardware codecs first with FFmpeg software fallback"),
    HARDWARE_PREFERRED("hardware", "Hardware Preferred", "Prioritize device GPU/MediaCodec decoders for lower battery use"),
    SOFTWARE_PREFERRED("software", "Software / FFmpeg", "Prefer software/FFmpeg decoders for maximum format compatibility");

    companion object {
        fun fromId(id: String?): DecoderPreference =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
                ?: AUTO
    }
}

enum class CustomizationCategory(val id: String, val label: String) {
    HUD("hud", "HUD"),
    GESTURES("gestures", "Gestures"),
    LOCK("lock", "Screen Lock"),
    VIDEO("video", "Video"),
    AUDIO("audio", "Audio"),
    SUBTITLES("subtitles", "Subtitles"),
    PLAYBACK("playback", "Playback"),
    BACKUP("backup", "Reset & Backup")
}

object PlayerCustomizationCodecs {
    fun encodeCsvSet(values: Set<String>): String = values.filter { it.isNotBlank() }.sorted().joinToString(",")

    fun decodeCsvSet(raw: String?, fallback: Set<String>, validIds: Set<String>? = null): Set<String> {
        if (raw == null) return fallback
        if (raw.isBlank()) return emptySet()
        val parsed = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val filtered = if (validIds != null) parsed.filter { it in validIds } else parsed
        return filtered.toSet()
    }

    fun encodeCsvList(values: List<String>): String = values.filter { it.isNotBlank() }.joinToString(",")

    fun decodeCsvList(raw: String?, fallback: List<String>): List<String> {
        if (raw.isNullOrBlank()) return fallback
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { fallback }
    }

    fun encodeGestureMap(map: Map<String, String>): String {
        return GestureSlot.entries.joinToString(";") { slot ->
            val action = GestureAction.fromId(map[slot.id] ?: slot.defaultAction.id)
            val safeAction = if (action in slot.supportedActions) action else slot.defaultAction
            "${slot.id}=${safeAction.id}"
        }
    }

    fun decodeGestureMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return GestureSlot.DEFAULT_ACTION_MAP
        val result = GestureSlot.DEFAULT_ACTION_MAP.toMutableMap()
        raw.split(";").forEach { entry ->
            val parts = entry.split("=")
            if (parts.size == 2) {
                val slot = GestureSlot.fromId(parts[0].trim())
                if (slot != null) {
                    val action = GestureAction.fromId(parts[1].trim())
                    if (action in slot.supportedActions) {
                        result[slot.id] = action.id
                    }
                }
            }
        }
        return result
    }
}
