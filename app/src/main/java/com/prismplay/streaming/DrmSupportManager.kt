package com.prismplay.streaming

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import com.prismplay.iptv.IptvM3uParser
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID

/**
 * Abstracts Android [FrameworkMediaDrm.isCryptoSchemeSupported] so device DRM capability checks
 * are safe on all Android builds and deterministically testable in JVM/Robolectric tests.
 */
fun interface DrmCapabilityChecker {
    fun isSchemeSupported(uuid: UUID): Boolean
}

object DefaultDrmCapabilityChecker : DrmCapabilityChecker {
    @OptIn(UnstableApi::class)
    override fun isSchemeSupported(uuid: UUID): Boolean {
        return try {
            FrameworkMediaDrm.isCryptoSchemeSupported(uuid)
        } catch (_: Throwable) {
            false
        }
    }
}

/**
 * Validated DRM configuration ready to attach to Media3 [MediaItem] and [DrmSessionManagerProvider].
 */
data class PreparedDrmSpec(
    val scheme: DrmSchemeType,
    val schemeUuid: UUID,
    val licenseUrl: String? = null,
    val localClearKeyJwkJson: String? = null,
    val licenseHeaders: Map<String, String> = emptyMap(),
    val multiSession: Boolean = true
)

sealed class DrmPreparationResult {
    data object None : DrmPreparationResult()
    data class Ready(val spec: PreparedDrmSpec) : DrmPreparationResult()
    data class Unsupported(val error: ClassifiedPlaybackError) : DrmPreparationResult()
}

/**
 * Centralized DRM capability validation and Media3 DRM session configuration helper.
 *
 * Supported schemes on Android:
 * - Widevine (hardware/software CDM when supported by the device, with multi-session key rotation)
 * - W3C ClearKey (local JWK / hex kid:key pairs and remote ClearKey license servers)
 * - PlayReady (only if natively supported by the Android device, e.g. select Android TV devices)
 *
 * Unsupported schemes (e.g. Apple FairPlay, or Widevine/PlayReady on devices without CDM support)
 * are diagnosed honestly with actionable [PlaybackErrorCategory.DRM_FAILURE] errors and are never bypassed.
 */
object DrmSupportManager {

    /**
     * Classifies a raw DRM license type string into a canonical [DrmSchemeType].
     */
    fun parseSchemeType(rawLicenseType: String?): DrmSchemeType {
        val cleaned = rawLicenseType?.trim()?.trim('"', '\'')?.lowercase(Locale.US)
            ?.takeIf { it.isNotEmpty() } ?: return DrmSchemeType.NONE
        return when {
            cleaned.contains("clearkey") -> DrmSchemeType.CLEARKEY
            cleaned.contains("widevine") || cleaned == "com.widevine.alpha" -> DrmSchemeType.WIDEVINE
            cleaned.contains("playready") || cleaned == "com.microsoft.playready" -> DrmSchemeType.PLAYREADY
            cleaned.contains("fairplay") || cleaned.contains("com.apple.fps") -> DrmSchemeType.FAIRPLAY
            else -> DrmSchemeType.UNSUPPORTED
        }
    }

    /**
     * Resolves and validates user/playlist DRM inputs along with any manifest-detected DRM hint.
     */
    fun prepare(
        rawLicenseType: String?,
        rawLicenseKeyOrUrl: String?,
        explicitLicenseHeaders: Map<String, String> = emptyMap(),
        manifestDrmHint: DrmSchemeType = DrmSchemeType.NONE,
        capabilityChecker: DrmCapabilityChecker = DefaultDrmCapabilityChecker
    ): DrmPreparationResult {
        val explicitScheme = parseSchemeType(rawLicenseType)
        val trimmedPayload = rawLicenseKeyOrUrl?.trim()?.takeIf { it.isNotEmpty() }

        // If user provided no DRM config at all, check if manifest indicated an unsupported scheme
        if (explicitScheme == DrmSchemeType.NONE && trimmedPayload == null) {
            return when (manifestDrmHint) {
                DrmSchemeType.FAIRPLAY -> DrmPreparationResult.Unsupported(
                    ClassifiedPlaybackError(
                        category = PlaybackErrorCategory.DRM_FAILURE,
                        title = "Unsupported DRM (FairPlay)",
                        userMessage = "This stream uses Apple FairPlay DRM, which is not supported on Android devices.",
                        isRetryable = false
                    )
                )
                DrmSchemeType.PLAYREADY -> {
                    if (!capabilityChecker.isSchemeSupported(C.PLAYREADY_UUID)) {
                        DrmPreparationResult.Unsupported(
                            ClassifiedPlaybackError(
                                category = PlaybackErrorCategory.DRM_FAILURE,
                                title = "Unsupported DRM (PlayReady)",
                                userMessage = "This stream requires Microsoft PlayReady DRM, which is not supported on this device.",
                                isRetryable = false
                            )
                        )
                    } else {
                        DrmPreparationResult.None
                    }
                }
                else -> DrmPreparationResult.None
            }
        }

        // Split optional Kodi-style pipe headers from license URL (e.g. https://lic.example|Authorization=Bearer+...)
        val (cleanPayload, pipeHeaders) = if (trimmedPayload != null &&
            (trimmedPayload.startsWith("http://", ignoreCase = true) ||
                trimmedPayload.startsWith("https://", ignoreCase = true))
        ) {
            IptvM3uParser.splitInlinePipeHeaders(trimmedPayload, preserveCase = true)
        } else {
            (trimmedPayload ?: "") to emptyMap()
        }

        val mergedLicenseHeaders = LinkedHashMap<String, String>().apply {
            putAll(pipeHeaders)
            putAll(explicitLicenseHeaders)
        }

        val effectiveScheme = when {
            explicitScheme != DrmSchemeType.NONE -> explicitScheme
            trimmedPayload != null && IptvM3uParser.normalizeClearKeyLicenseKey(trimmedPayload)?.startsWith("{") == true ->
                DrmSchemeType.CLEARKEY
            manifestDrmHint != DrmSchemeType.NONE -> manifestDrmHint
            else -> DrmSchemeType.WIDEVINE // Default remote license URL scheme on Android when license URL is supplied
        }

        return when (effectiveScheme) {
            DrmSchemeType.CLEARKEY -> {
                val (_, normalizedKey) = IptvM3uParser.resolveChannelDrmConfig("clearkey", trimmedPayload)
                if (normalizedKey.isNullOrBlank()) {
                    DrmPreparationResult.Unsupported(
                        ClassifiedPlaybackError(
                            category = PlaybackErrorCategory.DRM_FAILURE,
                            title = "Invalid ClearKey Configuration",
                            userMessage = "The ClearKey license key or URL is malformed. Provide a valid hex kid:key pair, W3C JWK JSON, or ClearKey license URL.",
                            isRetryable = false
                        )
                    )
                } else if (normalizedKey.startsWith("{")) {
                    DrmPreparationResult.Ready(
                        PreparedDrmSpec(
                            scheme = DrmSchemeType.CLEARKEY,
                            schemeUuid = C.CLEARKEY_UUID,
                            localClearKeyJwkJson = normalizedKey,
                            licenseHeaders = mergedLicenseHeaders,
                            multiSession = true
                        )
                    )
                } else {
                    val (urlOnly, clearKeyPipeHeaders) = IptvM3uParser.splitInlinePipeHeaders(normalizedKey, preserveCase = true)
                    val combinedHeaders = LinkedHashMap(clearKeyPipeHeaders).apply { putAll(mergedLicenseHeaders) }
                    DrmPreparationResult.Ready(
                        PreparedDrmSpec(
                            scheme = DrmSchemeType.CLEARKEY,
                            schemeUuid = C.CLEARKEY_UUID,
                            licenseUrl = urlOnly,
                            licenseHeaders = combinedHeaders,
                            multiSession = true
                        )
                    )
                }
            }

            DrmSchemeType.WIDEVINE -> {
                if (!capabilityChecker.isSchemeSupported(C.WIDEVINE_UUID)) {
                    return DrmPreparationResult.Unsupported(
                        ClassifiedPlaybackError(
                            category = PlaybackErrorCategory.DRM_FAILURE,
                            title = "Widevine DRM Unavailable",
                            userMessage = "This device does not support Widevine DRM playback required by this stream.",
                            isRetryable = false
                        )
                    )
                }
                if (!IptvM3uParser.isSafeHttpUrl(cleanPayload)) {
                    return DrmPreparationResult.Unsupported(
                        ClassifiedPlaybackError(
                            category = PlaybackErrorCategory.DRM_FAILURE,
                            title = "Widevine License URL Required",
                            userMessage = "Widevine DRM playback requires a valid HTTP or HTTPS license server URL.",
                            isRetryable = false
                        )
                    )
                }
                DrmPreparationResult.Ready(
                    PreparedDrmSpec(
                        scheme = DrmSchemeType.WIDEVINE,
                        schemeUuid = C.WIDEVINE_UUID,
                        licenseUrl = cleanPayload,
                        licenseHeaders = mergedLicenseHeaders,
                        multiSession = true
                    )
                )
            }

            DrmSchemeType.PLAYREADY -> {
                if (!capabilityChecker.isSchemeSupported(C.PLAYREADY_UUID)) {
                    return DrmPreparationResult.Unsupported(
                        ClassifiedPlaybackError(
                            category = PlaybackErrorCategory.DRM_FAILURE,
                            title = "PlayReady DRM Not Supported",
                            userMessage = "Microsoft PlayReady DRM is not supported on this Android device.",
                            isRetryable = false
                        )
                    )
                }
                if (!IptvM3uParser.isSafeHttpUrl(cleanPayload)) {
                    return DrmPreparationResult.Unsupported(
                        ClassifiedPlaybackError(
                            category = PlaybackErrorCategory.DRM_FAILURE,
                            title = "PlayReady License URL Required",
                            userMessage = "PlayReady DRM playback requires a valid HTTP or HTTPS license server URL.",
                            isRetryable = false
                        )
                    )
                }
                DrmPreparationResult.Ready(
                    PreparedDrmSpec(
                        scheme = DrmSchemeType.PLAYREADY,
                        schemeUuid = C.PLAYREADY_UUID,
                        licenseUrl = cleanPayload,
                        licenseHeaders = mergedLicenseHeaders,
                        multiSession = true
                    )
                )
            }

            DrmSchemeType.FAIRPLAY -> DrmPreparationResult.Unsupported(
                ClassifiedPlaybackError(
                    category = PlaybackErrorCategory.DRM_FAILURE,
                    title = "FairPlay DRM Not Supported",
                    userMessage = "Apple FairPlay DRM is only supported on Apple platforms and cannot play on Android.",
                    isRetryable = false
                )
            )

            DrmSchemeType.UNSUPPORTED -> DrmPreparationResult.Unsupported(
                ClassifiedPlaybackError(
                    category = PlaybackErrorCategory.DRM_FAILURE,
                    title = "Unsupported DRM Scheme",
                    userMessage = "The DRM protection scheme '${rawLicenseType.orEmpty()}' is not supported by Android Media3.",
                    isRetryable = false
                )
            )

            DrmSchemeType.NONE -> DrmPreparationResult.None
        }
    }

    /**
     * Attaches the [PreparedDrmSpec] to a Media3 [MediaItem.Builder].
     */
    fun applyToMediaItem(builder: MediaItem.Builder, spec: PreparedDrmSpec) {
        val drmBuilder = MediaItem.DrmConfiguration.Builder(spec.schemeUuid)
            .setMultiSession(spec.multiSession)
        if (!spec.licenseUrl.isNullOrBlank()) {
            drmBuilder.setLicenseUri(spec.licenseUrl)
        }
        if (spec.licenseHeaders.isNotEmpty()) {
            drmBuilder.setLicenseRequestHeaders(spec.licenseHeaders)
        }
        builder.setDrmConfiguration(drmBuilder.build())
    }

    /**
     * Builds a Media3 [DrmSessionManagerProvider] for local ClearKey JWK or remote Widevine/ClearKey/PlayReady servers.
     */
    @OptIn(UnstableApi::class)
    fun buildSessionManagerProvider(
        spec: PreparedDrmSpec,
        httpDataSourceFactory: HttpDataSource.Factory
    ): DrmSessionManagerProvider? {
        return try {
            val callback = when {
                spec.scheme == DrmSchemeType.CLEARKEY && !spec.localClearKeyJwkJson.isNullOrBlank() -> {
                    LocalMediaDrmCallback(spec.localClearKeyJwkJson.toByteArray(StandardCharsets.UTF_8))
                }
                !spec.licenseUrl.isNullOrBlank() -> {
                    HttpMediaDrmCallback(spec.licenseUrl, httpDataSourceFactory).apply {
                        spec.licenseHeaders.forEach { (k, v) ->
                            if (k.isNotBlank() && v.isNotBlank()) {
                                setKeyRequestProperty(k, v)
                            }
                        }
                    }
                }
                else -> return null
            }

            val manager = DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(spec.schemeUuid, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .setMultiSession(spec.multiSession)
                .build(callback)

            DrmSessionManagerProvider { manager }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Human-readable summary of device DRM capabilities for diagnostics and UI info sheets.
     */
    fun describeDeviceDrmCapabilities(
        capabilityChecker: DrmCapabilityChecker = DefaultDrmCapabilityChecker
    ): String {
        val widevine = if (capabilityChecker.isSchemeSupported(C.WIDEVINE_UUID)) "Widevine" else null
        val clearKey = if (capabilityChecker.isSchemeSupported(C.CLEARKEY_UUID)) "ClearKey" else "ClearKey (SW)"
        val playReady = if (capabilityChecker.isSchemeSupported(C.PLAYREADY_UUID)) "PlayReady" else null
        return listOfNotNull(widevine, clearKey, playReady).joinToString(", ")
    }
}
