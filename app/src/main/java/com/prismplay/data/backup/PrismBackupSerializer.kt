package com.prismplay.data.backup

import android.content.Context
import android.net.Uri
import com.prismplay.BuildConfig
import com.prismplay.cast.CastDisconnectBehavior
import com.prismplay.cast.CastProtocolPreference
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvSourceType
import com.prismplay.data.preferences.DEFAULT_NAV_ORDER
import com.prismplay.data.preferences.NavigationPosition
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.StreamBufferMode
import com.prismplay.data.preferences.StreamingQualityLimit
import com.prismplay.iptv.IptvM3uParser
import com.prismplay.player.AudioEqualizerMath
import com.prismplay.player.DecoderPreference
import com.prismplay.player.DefaultAudioTrackMode
import com.prismplay.player.DefaultOrientationMode
import com.prismplay.player.EqualizerPreset
import com.prismplay.player.HudControlId
import com.prismplay.player.HudPreset
import com.prismplay.player.LockUnlockMode
import com.prismplay.player.LockedAllowedControl
import com.prismplay.player.PlayerCustomizationCodecs
import com.prismplay.player.PreferredZoomMode
import com.prismplay.player.QuickMenuControlId
import com.prismplay.player.StatsOverlayField
import com.prismplay.player.VideoEnhancementPreset
import com.prismplay.ui.theme.AppThemeMode
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.theme.SubtitleFontOption
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

data class M3uPlaylistLinkBackup(
    val name: String,
    val url: String,
    val epgUrl: String? = null,
    val userAgent: String? = null,
    val referer: String? = null,
    val authHeader: String? = null,
    val customHeadersRaw: String? = null,
    val isFavorite: Boolean = false
)

data class M3uLinksImportSummary(
    val totalFound: Int,
    val syncedCount: Int,
    val savedOfflineCount: Int,
    val skippedInvalidCount: Int
) {
    val importedCount: Int get() = syncedCount + savedOfflineCount

    fun toUserMessage(): String = when {
        importedCount == 0 -> "No valid http:// or https:// M3U playlist links found to import."
        savedOfflineCount == 0 -> "Imported and synced $syncedCount M3U playlist link(s)."
        syncedCount == 0 -> "Imported $savedOfflineCount M3U playlist link(s). Tap Refresh when online to load channels."
        else -> "Imported $importedCount M3U links ($syncedCount synced, $savedOfflineCount saved for later sync)."
    }
}

object PrismBackupSerializer {

    const val SCHEMA_VERSION = 1
    const val TYPE_SETTINGS = "prismplay_settings"
    const val TYPE_M3U_LINKS = "prismplay_m3u_links"
    private const val MAX_IMPORT_BYTES = 20 * 1024 * 1024 // 20 MB safety limit

    fun encodeSettingsToJson(
        settings: PlayerSettings,
        exportedAtMs: Long = System.currentTimeMillis(),
        updateNotificationsEnabled: Boolean? = null
    ): String {
        val settingsObj = JSONObject().apply {
            put("themeMode", settings.themeMode.name)
            put("colorTheme", settings.colorTheme.id)
            put("visualStyle", settings.visualStyle.id)
            settings.userStoreTheme
                ?.takeIf { it != PrismColorTheme.MinimalWhite && it != PrismColorTheme.ClassicDark }
                ?.let { put("userStoreTheme", it.id) }
            put("streamBufferMode", settings.streamBufferMode.name)
            put("streamingQualityLimit", settings.streamingQualityLimit.name)
            put("defaultSpeed", settings.defaultSpeed.toDouble())
            put("temporarySpeed", settings.temporarySpeed.toDouble())
            put("seekDurationSec", settings.seekDurationSec)
            put("gestureBrightness", settings.gestureBrightness)
            put("gestureVolume", settings.gestureVolume)
            put("gestureSeek", settings.gestureSeek)
            put("keepScreenAwake", settings.keepScreenAwake)
            put("resumePlayback", settings.resumePlayback)
            put("controlsTimeoutSec", settings.controlsTimeoutSec)
            put("defaultAspectRatio", settings.defaultAspectRatio)
            put("videoUnderNotch", settings.videoUnderNotch)
            put("subtitleFontSize", settings.subtitleFontSize)
            put("subtitleTextColor", settings.subtitleTextColor)
            put("subtitleBackgroundColor", settings.subtitleBackgroundColor)
            put("subtitlePosition", settings.subtitlePosition)
            put("subtitleEdgeType", settings.subtitleEdgeType)
            put("subtitleFont", settings.subtitleFont)
            put("subtitleFontWeight", settings.subtitleFontWeight)
            put("subtitleBackgroundOpacity", settings.subtitleBackgroundOpacity)
            put("navStyle", settings.navStyle.name)
            put("swipeScreenStyle", settings.swipeScreenStyle.name)
            put("navPosition", settings.navPosition.name)
            put("navCompactMode", settings.navCompactMode)
            put("navShowLabels", settings.navShowLabels)
            put("navOrder", JSONArray(settings.navOrder))
            put("navHiddenItems", JSONArray(settings.navHiddenItems.toList()))
            put("eqEnabled", settings.eqEnabled)
            put("eqPreset", EqualizerPreset.fromId(settings.eqPreset).id)
            put("eqBandLevelsDb", AudioEqualizerMath.serializeBandLevels(settings.eqBandLevelsDb))
            put("eqCustomBandLevelsDb", AudioEqualizerMath.serializeBandLevels(settings.eqCustomBandLevelsDb))
            put("eqBassBoostPercent", settings.eqBassBoostPercent.coerceIn(0, 100))
            put("pipSubtitleFont", SubtitleFontOption.fromId(settings.pipSubtitleFont).id)
            put("pipSubtitleFontSize", settings.pipSubtitleFontSize.coerceIn(9, 20))
            put("pipSubtitleTextColor", settings.pipSubtitleTextColor)
            put("pipSubtitleBackgroundColor", settings.pipSubtitleBackgroundColor)
            put("pipSubtitleBackgroundOpacity", settings.pipSubtitleBackgroundOpacity.coerceIn(0, 100))
            put("pipSubtitleEdgeType", settings.pipSubtitleEdgeType)
            put("pipSubtitlePosition", settings.pipSubtitlePosition)
            put("pipSubtitleFontWeight", settings.pipSubtitleFontWeight)
            put("statsVisibleFields", JSONArray(settings.statsVisibleFields.sorted()))
            put("statsOverlayCompact", settings.statsOverlayCompact)
            put("videoEnhancementPreset", VideoEnhancementPreset.fromId(settings.videoEnhancementPreset).id)
            put("videoBrightness", settings.videoBrightness.toDouble())
            put("videoContrast", settings.videoContrast.toDouble())
            put("videoSaturation", settings.videoSaturation.toDouble())
            put("videoGamma", settings.videoGamma.toDouble())
            put("videoTemperature", settings.videoTemperature.toDouble())
            put("videoSharpening", settings.videoSharpening.toDouble())
            put("videoNightModeEnabled", settings.videoNightModeEnabled)
            put("videoNightModeIntensity", settings.videoNightModeIntensity.toDouble())
            put("rememberVideoAdjustments", settings.rememberVideoAdjustments)
            put("lockUnlockMode", LockUnlockMode.fromId(settings.lockUnlockMode).id)
            put("lockRequireConfirmation", settings.lockRequireConfirmation)
            put("lockAllowedControls", JSONArray(settings.lockAllowedControls.sorted()))
            put("hudPreset", settings.resolvedHudPreset().id)
            put("hudDockOrder", JSONArray(HudControlId.sanitizeDockOrder(settings.hudDockOrder)))
            put("hudHiddenControls", JSONArray(settings.hudHiddenControls.sorted()))
            put("hudVisibleOptionalDockControls", JSONArray(settings.hudVisibleOptionalDockControls.sorted()))
            put("quickMenuHiddenControls", JSONArray(settings.quickMenuHiddenControls.sorted()))
            put("gestureActionMap", PlayerCustomizationCodecs.encodeGestureMap(settings.gestureActionMap))
            put("gestureSensitivity", settings.gestureSensitivity.toDouble())
            put("gesturePinchZoom", settings.gesturePinchZoom)
            put("gestureLongPress", settings.gestureLongPress)
            put("gestureDoubleTap", settings.gestureDoubleTap)
            put("defaultAudioTrackMode", DefaultAudioTrackMode.fromId(settings.defaultAudioTrackMode).id)
            put("preferredAudioLanguage", settings.preferredAudioLanguage)
            put("lastSelectedAudioLanguage", settings.lastSelectedAudioLanguage)
            put("defaultSubtitlesEnabled", settings.defaultSubtitlesEnabled)
            put("preferredSubtitleLanguage", settings.preferredSubtitleLanguage)
            put("defaultSubtitleDelayMs", settings.defaultSubtitleDelayMs)
            put("defaultPlayerBrightness", settings.defaultPlayerBrightness.toDouble())
            put("preferredZoomMode", PreferredZoomMode.fromId(settings.preferredZoomMode).id)
            put("lastVideoZoomScale", settings.lastVideoZoomScale.toDouble())
            put("defaultOrientationMode", DefaultOrientationMode.fromId(settings.defaultOrientationMode).id)
            put("autoResumeOnReopen", settings.autoResumeOnReopen)
            put("autoPlayNextEnabled", settings.autoPlayNextEnabled)
            put("decoderPreference", DecoderPreference.fromId(settings.decoderPreference).id)
            put("enableScrubThumbnails", settings.enableScrubThumbnails)
            put("iptvSwipeChannelSwitch", settings.iptvSwipeChannelSwitch)
            put("iptvChannelInfoDurationSec", settings.iptvChannelInfoDurationSec.coerceIn(2, 10))
            put("castDiscoveryEnabled", settings.castDiscoveryEnabled)
            put("castAutoDiscoverOnOpen", settings.castAutoDiscoverOnOpen)
            put("castStopDiscoveryOnClose", settings.castStopDiscoveryOnClose)
            put("castPreferredProtocol", CastProtocolPreference.fromId(settings.castPreferredProtocol).id)
            put("castDisconnectBehavior", CastDisconnectBehavior.fromId(settings.castDisconnectBehavior).id)
            updateNotificationsEnabled?.let { put("updateNotificationsEnabled", it) }
        }

        val root = JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("type", TYPE_SETTINGS)
            put("appVersion", BuildConfig.VERSION_NAME)
            put("exportedAt", exportedAtMs)
            put("settings", settingsObj)
        }
        return root.toString(2).replace("\\/", "/")
    }

    fun decodeSettingsFromJson(
        rawJson: String,
        fallback: PlayerSettings = PlayerSettings()
    ): Result<PlayerSettings> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selected settings file is empty."))
        }
        return try {
            val root = JSONObject(trimmed)
            val s = when {
                root.has("settings") && root.optJSONObject("settings") != null ->
                    root.getJSONObject("settings")
                root.has("colorTheme") || root.has("navStyle") || root.has("defaultSpeed") || root.has("subtitleFontSize") ->
                    root
                else ->
                    return Result.failure(
                        IllegalArgumentException("File does not contain valid PrismPlay settings data.")
                    )
            }

            val parsedNavOrder = parseStringArray(s.optJSONArray("navOrder"))
                .filter { it in DEFAULT_NAV_ORDER }
                .distinct()
                .let { items ->
                    if (items.isEmpty()) fallback.navOrder
                    else items + DEFAULT_NAV_ORDER.filter { it !in items }
                }

            val parsedNavHidden = if (s.has("navHiddenItems")) {
                parseStringArray(s.optJSONArray("navHiddenItems"))
                    .filter { it.isNotBlank() && it != "HOME" && it != "SETTINGS" }
                    .toSet()
            } else {
                fallback.navHiddenItems
            }

            val themeMode = s.optString("themeMode", "").takeIf { it.isNotBlank() }?.let { name ->
                AppThemeMode.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            } ?: fallback.themeMode

            val colorTheme = s.optString("colorTheme", "").takeIf { it.isNotBlank() }?.let { id ->
                PrismColorTheme.fromIdOrNull(id)
            } ?: fallback.colorTheme

            val visualStyle = s.optString("visualStyle", "").takeIf { it.isNotBlank() }?.let { id ->
                PrismVisualStyle.fromIdOrNull(id)
            } ?: fallback.visualStyle

            val userStoreTheme = s.optString("userStoreTheme", "").takeIf { it.isNotBlank() }?.let { id ->
                PrismColorTheme.fromIdOrNull(id)
                    ?.takeIf { it != PrismColorTheme.MinimalWhite && it != PrismColorTheme.ClassicDark }
            } ?: fallback.userStoreTheme

            val streamBufferMode = s.optString("streamBufferMode", "").takeIf { it.isNotBlank() }?.let { name ->
                StreamBufferMode.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            } ?: fallback.streamBufferMode

            val streamingQualityLimit = s.optString("streamingQualityLimit", "").takeIf { it.isNotBlank() }?.let { name ->
                StreamingQualityLimit.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            } ?: fallback.streamingQualityLimit

            val navStyle = s.optString("navStyle", "").takeIf { it.isNotBlank() }?.let { name ->
                NavigationStyle.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            } ?: fallback.navStyle

            val swipeScreenStyle = s.optString("swipeScreenStyle", "").takeIf { it.isNotBlank() }?.let { name ->
                com.prismplay.data.preferences.SwipeScreenStyle.fromNameOrNull(name)
            } ?: fallback.swipeScreenStyle

            val navPosition = s.optString("navPosition", "").takeIf { it.isNotBlank() }?.let { name ->
                NavigationPosition.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            } ?: fallback.navPosition

            val defaultSpeed = s.optDouble("defaultSpeed", fallback.defaultSpeed.toDouble())
                .toFloat()
                .coerceIn(0.25f, 4.0f)
            val tempSpeed = s.optDouble("temporarySpeed", fallback.temporarySpeed.toDouble())
                .toFloat()
                .coerceIn(1.25f, 4.0f)
            val seekDurationSec = s.optInt("seekDurationSec", fallback.seekDurationSec).coerceIn(3, 60)
            val controlsTimeoutSec = s.optInt("controlsTimeoutSec", fallback.controlsTimeoutSec).coerceIn(2, 15)
            val subtitleFontSize = s.optInt("subtitleFontSize", fallback.subtitleFontSize).coerceIn(12, 36)
            val subtitleFont = s.optString("subtitleFont", "").takeIf { it.isNotBlank() }?.let { id ->
                SubtitleFontOption.fromId(id).id
            } ?: fallback.subtitleFont
            val subtitleFontWeight = s.optString("subtitleFontWeight", fallback.subtitleFontWeight)
                .let {
                    when {
                        it.equals("BOLD", ignoreCase = true) -> "BOLD"
                        it.equals("NORMAL", ignoreCase = true) -> "NORMAL"
                        else -> "DEFAULT"
                    }
                }
            val rawSubOpacity = s.optInt("subtitleBackgroundOpacity", fallback.subtitleBackgroundOpacity)
            val subtitleBackgroundOpacity = if (rawSubOpacity in 0..100) rawSubOpacity else -1

            val eqPresetId = s.optString("eqPreset", "").takeIf { it.isNotBlank() }?.let { id ->
                EqualizerPreset.fromId(id).id
            } ?: fallback.eqPreset
            val eqBands = s.optString("eqBandLevelsDb", "").takeIf { it.isNotBlank() }?.let { raw ->
                AudioEqualizerMath.parseBandLevelsString(raw)
            } ?: fallback.eqBandLevelsDb
            val eqCustomBands = s.optString("eqCustomBandLevelsDb", "").takeIf { it.isNotBlank() }?.let { raw ->
                AudioEqualizerMath.parseBandLevelsString(raw)
            } ?: fallback.eqCustomBandLevelsDb

            val pipSubtitleFont = s.optString("pipSubtitleFont", "").takeIf { it.isNotBlank() }?.let { id ->
                SubtitleFontOption.fromId(id).id
            } ?: fallback.pipSubtitleFont
            val pipSubtitleFontSize = s.optInt("pipSubtitleFontSize", fallback.pipSubtitleFontSize).coerceIn(9, 20)
            val pipSubtitleBackgroundOpacity = s.optInt("pipSubtitleBackgroundOpacity", fallback.pipSubtitleBackgroundOpacity).coerceIn(0, 100)
            val pipSubtitleFontWeight = s.optString("pipSubtitleFontWeight", fallback.pipSubtitleFontWeight)
                .let { if (it.equals("BOLD", ignoreCase = true)) "BOLD" else "NORMAL" }

            val imported = PlayerSettings(
                themeMode = themeMode,
                colorTheme = colorTheme,
                visualStyle = visualStyle,
                userStoreTheme = userStoreTheme,
                streamBufferMode = streamBufferMode,
                streamingQualityLimit = streamingQualityLimit,
                defaultSpeed = defaultSpeed,
                temporarySpeed = tempSpeed,
                seekDurationSec = seekDurationSec,
                gestureBrightness = s.optBoolean("gestureBrightness", fallback.gestureBrightness),
                gestureVolume = s.optBoolean("gestureVolume", fallback.gestureVolume),
                gestureSeek = s.optBoolean("gestureSeek", fallback.gestureSeek),
                keepScreenAwake = s.optBoolean("keepScreenAwake", fallback.keepScreenAwake),
                resumePlayback = s.optBoolean("resumePlayback", fallback.resumePlayback),
                controlsTimeoutSec = controlsTimeoutSec,
                defaultAspectRatio = s.optString("defaultAspectRatio", fallback.defaultAspectRatio)
                    .ifBlank { fallback.defaultAspectRatio },
                videoUnderNotch = s.optBoolean("videoUnderNotch", fallback.videoUnderNotch),
                subtitleFontSize = subtitleFontSize,
                subtitleTextColor = s.optString("subtitleTextColor", fallback.subtitleTextColor)
                    .ifBlank { fallback.subtitleTextColor },
                subtitleBackgroundColor = s.optString("subtitleBackgroundColor", fallback.subtitleBackgroundColor)
                    .ifBlank { fallback.subtitleBackgroundColor },
                subtitlePosition = s.optString("subtitlePosition", fallback.subtitlePosition)
                    .ifBlank { fallback.subtitlePosition },
                subtitleEdgeType = s.optString("subtitleEdgeType", fallback.subtitleEdgeType)
                    .ifBlank { fallback.subtitleEdgeType },
                subtitleFont = subtitleFont,
                subtitleFontWeight = subtitleFontWeight,
                subtitleBackgroundOpacity = subtitleBackgroundOpacity,
                navStyle = navStyle,
                swipeScreenStyle = swipeScreenStyle,
                navPosition = navPosition,
                navCompactMode = s.optBoolean("navCompactMode", fallback.navCompactMode),
                navShowLabels = s.optBoolean("navShowLabels", fallback.navShowLabels),
                navOrder = parsedNavOrder,
                navHiddenItems = parsedNavHidden,
                eqEnabled = s.optBoolean("eqEnabled", fallback.eqEnabled),
                eqPreset = eqPresetId,
                eqBandLevelsDb = eqBands,
                eqCustomBandLevelsDb = eqCustomBands,
                eqBassBoostPercent = s.optInt("eqBassBoostPercent", fallback.eqBassBoostPercent).coerceIn(0, 100),
                pipSubtitleFont = pipSubtitleFont,
                pipSubtitleFontSize = pipSubtitleFontSize,
                pipSubtitleTextColor = s.optString("pipSubtitleTextColor", fallback.pipSubtitleTextColor)
                    .ifBlank { fallback.pipSubtitleTextColor },
                pipSubtitleBackgroundColor = s.optString("pipSubtitleBackgroundColor", fallback.pipSubtitleBackgroundColor)
                    .ifBlank { fallback.pipSubtitleBackgroundColor },
                pipSubtitleBackgroundOpacity = pipSubtitleBackgroundOpacity,
                pipSubtitleEdgeType = s.optString("pipSubtitleEdgeType", fallback.pipSubtitleEdgeType)
                    .ifBlank { fallback.pipSubtitleEdgeType },
                pipSubtitlePosition = s.optString("pipSubtitlePosition", fallback.pipSubtitlePosition)
                    .ifBlank { fallback.pipSubtitlePosition },
                pipSubtitleFontWeight = pipSubtitleFontWeight,
                statsVisibleFields = if (s.has("statsVisibleFields")) {
                    parseStringArray(s.optJSONArray("statsVisibleFields"))
                        .filter { it in StatsOverlayField.ALL_IDS }
                        .toSet()
                } else fallback.statsVisibleFields,
                statsOverlayCompact = s.optBoolean("statsOverlayCompact", fallback.statsOverlayCompact),
                videoEnhancementPreset = s.optString("videoEnhancementPreset", "").takeIf { it.isNotBlank() }
                    ?.let { VideoEnhancementPreset.fromId(it).id } ?: fallback.videoEnhancementPreset,
                videoBrightness = s.optDouble("videoBrightness", fallback.videoBrightness.toDouble()).toFloat().coerceIn(-0.5f, 0.5f),
                videoContrast = s.optDouble("videoContrast", fallback.videoContrast.toDouble()).toFloat().coerceIn(0.5f, 1.75f),
                videoSaturation = s.optDouble("videoSaturation", fallback.videoSaturation.toDouble()).toFloat().coerceIn(0f, 2f),
                videoGamma = s.optDouble("videoGamma", fallback.videoGamma.toDouble()).toFloat().coerceIn(0.5f, 2f),
                videoTemperature = s.optDouble("videoTemperature", fallback.videoTemperature.toDouble()).toFloat().coerceIn(-1f, 1f),
                videoSharpening = s.optDouble("videoSharpening", fallback.videoSharpening.toDouble()).toFloat().coerceIn(0f, 1f),
                videoNightModeEnabled = s.optBoolean("videoNightModeEnabled", fallback.videoNightModeEnabled),
                videoNightModeIntensity = s.optDouble("videoNightModeIntensity", fallback.videoNightModeIntensity.toDouble()).toFloat().coerceIn(0f, 1f),
                rememberVideoAdjustments = s.optBoolean("rememberVideoAdjustments", fallback.rememberVideoAdjustments),
                lockUnlockMode = s.optString("lockUnlockMode", "").takeIf { it.isNotBlank() }
                    ?.let { LockUnlockMode.fromId(it).id } ?: fallback.lockUnlockMode,
                lockRequireConfirmation = s.optBoolean("lockRequireConfirmation", fallback.lockRequireConfirmation),
                lockAllowedControls = if (s.has("lockAllowedControls")) {
                    parseStringArray(s.optJSONArray("lockAllowedControls"))
                        .filter { it in LockedAllowedControl.ALL_IDS }
                        .toSet()
                } else fallback.lockAllowedControls,
                hudDockOrder = if (s.has("hudDockOrder")) {
                    HudControlId.sanitizeDockOrder(parseStringArray(s.optJSONArray("hudDockOrder")))
                } else fallback.hudDockOrder,
                hudHiddenControls = if (s.has("hudHiddenControls")) {
                    parseStringArray(s.optJSONArray("hudHiddenControls"))
                        .filter { it in HudControlId.ALL_IDS }
                        .toSet()
                } else fallback.hudHiddenControls,
                hudVisibleOptionalDockControls = if (s.has("hudVisibleOptionalDockControls")) {
                    parseStringArray(s.optJSONArray("hudVisibleOptionalDockControls"))
                        .filter { it in HudControlId.OPTIONAL_DOCK_IDS }
                        .toSet()
                } else fallback.hudVisibleOptionalDockControls,
                hudPreset = run {
                    val decodedHidden = if (s.has("hudHiddenControls")) {
                        parseStringArray(s.optJSONArray("hudHiddenControls"))
                            .filter { it in HudControlId.ALL_IDS }
                            .toSet()
                    } else fallback.hudHiddenControls
                    val decodedOptional = if (s.has("hudVisibleOptionalDockControls")) {
                        parseStringArray(s.optJSONArray("hudVisibleOptionalDockControls"))
                            .filter { it in HudControlId.OPTIONAL_DOCK_IDS }
                            .toSet()
                    } else fallback.hudVisibleOptionalDockControls
                    val explicitPreset = s.optString("hudPreset", "").takeIf { it.isNotBlank() }
                    when {
                        explicitPreset != null -> HudPreset.fromId(explicitPreset).id
                        s.has("hudHiddenControls") || s.has("hudVisibleOptionalDockControls") ->
                            HudPreset.detect(decodedHidden, decodedOptional).id
                        else -> fallback.hudPreset
                    }
                },
                quickMenuHiddenControls = if (s.has("quickMenuHiddenControls")) {
                    parseStringArray(s.optJSONArray("quickMenuHiddenControls"))
                        .filter { it in QuickMenuControlId.ALL_IDS }
                        .toSet()
                } else fallback.quickMenuHiddenControls,
                gestureActionMap = s.optString("gestureActionMap", "").takeIf { it.isNotBlank() }
                    ?.let { PlayerCustomizationCodecs.decodeGestureMap(it) } ?: fallback.gestureActionMap,
                gestureSensitivity = s.optDouble("gestureSensitivity", fallback.gestureSensitivity.toDouble()).toFloat().coerceIn(0.5f, 2f),
                gesturePinchZoom = s.optBoolean("gesturePinchZoom", fallback.gesturePinchZoom),
                gestureLongPress = s.optBoolean("gestureLongPress", fallback.gestureLongPress),
                gestureDoubleTap = s.optBoolean("gestureDoubleTap", fallback.gestureDoubleTap),
                defaultAudioTrackMode = s.optString("defaultAudioTrackMode", "").takeIf { it.isNotBlank() }
                    ?.let { DefaultAudioTrackMode.fromId(it).id } ?: fallback.defaultAudioTrackMode,
                preferredAudioLanguage = s.optString("preferredAudioLanguage", fallback.preferredAudioLanguage).trim().lowercase(),
                lastSelectedAudioLanguage = s.optString("lastSelectedAudioLanguage", fallback.lastSelectedAudioLanguage).trim().lowercase(),
                defaultSubtitlesEnabled = s.optBoolean("defaultSubtitlesEnabled", fallback.defaultSubtitlesEnabled),
                preferredSubtitleLanguage = s.optString("preferredSubtitleLanguage", fallback.preferredSubtitleLanguage).trim().lowercase(),
                defaultSubtitleDelayMs = s.optLong("defaultSubtitleDelayMs", fallback.defaultSubtitleDelayMs).coerceIn(-10_000L, 10_000L),
                defaultPlayerBrightness = s.optDouble("defaultPlayerBrightness", fallback.defaultPlayerBrightness.toDouble()).toFloat()
                    .let { if (it < 0f) -1f else it.coerceIn(0.05f, 1f) },
                preferredZoomMode = s.optString("preferredZoomMode", "").takeIf { it.isNotBlank() }
                    ?.let { PreferredZoomMode.fromId(it).id } ?: fallback.preferredZoomMode,
                lastVideoZoomScale = s.optDouble("lastVideoZoomScale", fallback.lastVideoZoomScale.toDouble()).toFloat().coerceIn(1f, 3f),
                defaultOrientationMode = s.optString("defaultOrientationMode", "").takeIf { it.isNotBlank() }
                    ?.let { DefaultOrientationMode.fromId(it).id } ?: fallback.defaultOrientationMode,
                autoResumeOnReopen = s.optBoolean("autoResumeOnReopen", fallback.autoResumeOnReopen),
                autoPlayNextEnabled = s.optBoolean("autoPlayNextEnabled", fallback.autoPlayNextEnabled),
                decoderPreference = s.optString("decoderPreference", "").takeIf { it.isNotBlank() }
                    ?.let { DecoderPreference.fromId(it).id } ?: fallback.decoderPreference,
                enableScrubThumbnails = s.optBoolean("enableScrubThumbnails", fallback.enableScrubThumbnails),
                iptvSwipeChannelSwitch = s.optBoolean("iptvSwipeChannelSwitch", fallback.iptvSwipeChannelSwitch),
                iptvChannelInfoDurationSec = s.optInt("iptvChannelInfoDurationSec", fallback.iptvChannelInfoDurationSec).coerceIn(2, 10),
                castDiscoveryEnabled = s.optBoolean("castDiscoveryEnabled", fallback.castDiscoveryEnabled),
                castAutoDiscoverOnOpen = s.optBoolean("castAutoDiscoverOnOpen", fallback.castAutoDiscoverOnOpen),
                castStopDiscoveryOnClose = s.optBoolean("castStopDiscoveryOnClose", fallback.castStopDiscoveryOnClose),
                castPreferredProtocol = s.optString("castPreferredProtocol", "").takeIf { it.isNotBlank() }
                    ?.let { CastProtocolPreference.fromId(it).id } ?: fallback.castPreferredProtocol,
                castDisconnectBehavior = s.optString("castDisconnectBehavior", "").takeIf { it.isNotBlank() }
                    ?.let { CastDisconnectBehavior.fromId(it).id } ?: fallback.castDisconnectBehavior
            )
            Result.success(imported)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Could not parse settings backup file: ${e.message ?: "invalid JSON"}"))
        }
    }

    /**
     * Reads optional GitHub update notification preference stored outside [PlayerSettings]
     * so full settings backups preserve it without altering [PlayerSettings] equality.
     */
    fun decodeUpdateNotificationsEnabled(rawJson: String): Boolean? {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null
        return try {
            val root = JSONObject(trimmed)
            val s = root.optJSONObject("settings") ?: root
            if (s.has("updateNotificationsEnabled") && !s.isNull("updateNotificationsEnabled")) {
                s.optBoolean("updateNotificationsEnabled")
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun encodeM3uLinksToJson(
        playlists: List<IptvPlaylistEntity>,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val remoteOnly = playlists.filter {
            it.sourceType == IptvSourceType.REMOTE_URL && IptvM3uParser.isSafeHttpUrl(it.sourceUri.trim())
        }
        val array = JSONArray()
        remoteOnly.forEach { pl ->
            array.put(
                JSONObject().apply {
                    put("name", pl.name)
                    put("url", pl.sourceUri.trim())
                    pl.epgUrl?.takeIf { it.isNotBlank() }?.let { put("epgUrl", it.trim()) }
                    pl.userAgent?.takeIf { it.isNotBlank() }?.let { put("userAgent", it.trim()) }
                    pl.referer?.takeIf { it.isNotBlank() }?.let { put("referer", it.trim()) }
                    pl.authHeader?.takeIf { it.isNotBlank() }?.let { put("authHeader", it.trim()) }
                    pl.customHeadersRaw?.takeIf { it.isNotBlank() }?.let { put("customHeadersRaw", it.trim()) }
                    put("isFavorite", pl.isFavorite)
                }
            )
        }

        val root = JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("type", TYPE_M3U_LINKS)
            put("appVersion", BuildConfig.VERSION_NAME)
            put("exportedAt", exportedAtMs)
            put("playlists", array)
        }
        return root.toString(2).replace("\\/", "/")
    }

    /**
     * Parses exported M3U playlist links from either:
     * 1. PrismPlay JSON backup (`{"playlists": [...]}` or raw JSON array `[...]`), or
     * 2. Plain text list of M3U URLs (one URL per line, or `Playlist Name | https://...`).
     */
    fun decodeM3uLinks(rawContent: String): Result<List<M3uPlaylistLinkBackup>> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selected M3U links file is empty."))
        }

        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return try {
                val arr: JSONArray = if (trimmed.startsWith("[")) {
                    JSONArray(trimmed)
                } else {
                    val root = JSONObject(trimmed)
                    root.optJSONArray("playlists")
                        ?: root.optJSONArray("m3uPlaylists")
                        ?: root.optJSONArray("links")
                        ?: return Result.failure(
                            IllegalArgumentException("JSON file does not contain a 'playlists' array.")
                        )
                }

                val links = mutableListOf<M3uPlaylistLinkBackup>()
                for (i in 0 until arr.length()) {
                    val item = arr.opt(i)
                    when (item) {
                        is JSONObject -> {
                            val url = item.optString("url", "")
                                .ifBlank { item.optString("sourceUri", "") }
                                .ifBlank { item.optString("link", "") }
                                .trim()
                            if (IptvM3uParser.isSafeHttpUrl(url)) {
                                links.add(
                                    M3uPlaylistLinkBackup(
                                        name = item.optString("name", "").trim(),
                                        url = url,
                                        epgUrl = item.optString("epgUrl", "").trim().takeIf { it.isNotEmpty() },
                                        userAgent = item.optString("userAgent", "").trim().takeIf { it.isNotEmpty() },
                                        referer = item.optString("referer", "").trim().takeIf { it.isNotEmpty() },
                                        authHeader = item.optString("authHeader", "").trim().takeIf { it.isNotEmpty() },
                                        customHeadersRaw = item.optString("customHeadersRaw", "").trim().takeIf { it.isNotEmpty() },
                                        isFavorite = item.optBoolean("isFavorite", false)
                                    )
                                )
                            }
                        }
                        is String -> {
                            val url = item.trim()
                            if (IptvM3uParser.isSafeHttpUrl(url)) {
                                links.add(M3uPlaylistLinkBackup(name = "", url = url))
                            }
                        }
                    }
                }
                if (links.isEmpty()) {
                    Result.failure(IllegalArgumentException("No valid http:// or https:// M3U playlist links found in file."))
                } else {
                    Result.success(deduplicateLinks(links))
                }
            } catch (e: Exception) {
                Result.failure(IllegalArgumentException("Invalid M3U links JSON format: ${e.message ?: "parse error"}"))
            }
        }

        // Plain-text fallback: supports `https://...` or `Label | https://...` per line
        val plainLinks = mutableListOf<M3uPlaylistLinkBackup>()
        trimmed.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val pipeIdx = line.indexOf('|')
            if (pipeIdx > 0) {
                val label = line.substring(0, pipeIdx).trim()
                val candidateUrl = line.substring(pipeIdx + 1).trim()
                if (IptvM3uParser.isSafeHttpUrl(candidateUrl)) {
                    plainLinks.add(M3uPlaylistLinkBackup(name = label, url = candidateUrl))
                    return@forEach
                }
            }
            if (IptvM3uParser.isSafeHttpUrl(line)) {
                plainLinks.add(M3uPlaylistLinkBackup(name = "", url = line))
            }
        }

        return if (plainLinks.isEmpty()) {
            Result.failure(
                IllegalArgumentException("No valid M3U playlist links found. Select a PrismPlay JSON export or a text file with http(s):// links.")
            )
        } else {
            Result.success(deduplicateLinks(plainLinks))
        }
    }

    internal fun deduplicateLinks(links: List<M3uPlaylistLinkBackup>): List<M3uPlaylistLinkBackup> {
        val seen = LinkedHashMap<String, M3uPlaylistLinkBackup>()
        for (link in links) {
            val key = link.url.trim().lowercase()
            seen[key] = link
        }
        return seen.values.toList()
    }

    private fun parseStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until array.length()) {
            val value = array.optString(i, "").trim()
            if (value.isNotEmpty()) list.add(value)
        }
        return list
    }

    fun writeTextToUri(context: Context, uri: Uri, content: String): Result<Unit> {
        return try {
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: context.contentResolver.openOutputStream(uri)
                ?: return Result.failure(IllegalStateException("Unable to open destination file for writing."))
            out.use { stream ->
                stream.write(content.toByteArray(StandardCharsets.UTF_8))
                stream.flush()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun readTextFromUri(context: Context, uri: Uri): Result<String> {
        return try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return Result.failure(IllegalStateException("Unable to open selected file for reading."))
            input.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > MAX_IMPORT_BYTES) {
                        return Result.failure(IllegalArgumentException("Backup file is too large (max 20 MB)."))
                    }
                    out.write(buf, 0, read)
                }
                Result.success(out.toString(StandardCharsets.UTF_8.name()))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
