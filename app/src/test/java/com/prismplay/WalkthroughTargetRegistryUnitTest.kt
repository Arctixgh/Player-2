package com.prismplay

import androidx.compose.ui.geometry.Rect
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.player.FeatureAuditContext
import com.prismplay.player.FeatureDemoType
import com.prismplay.player.HudControlId
import com.prismplay.player.PlayerFeatureAvailability
import com.prismplay.player.PlayerFeatureRegistry
import com.prismplay.player.PlayerUiState
import com.prismplay.player.QueueSourceType
import com.prismplay.player.WalkthroughSafeBounds
import com.prismplay.player.WalkthroughTargetId
import com.prismplay.player.computePaddedCutoutRect
import com.prismplay.player.resolveFallbackTargetRect
import com.prismplay.player.solveWalkthroughCardPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkthroughTargetRegistryUnitTest {

    @Test
    fun `iptv live session routes queue step to channel browser button instead of hidden queue button`() {
        val ctx = FeatureAuditContext(
            playerState = PlayerUiState(
                title = "Sony Yay",
                hasVideoTrack = true,
                isStream = true,
                isLiveStream = true,
                queueSourceType = QueueSourceType.IPTV
            ),
            settings = PlayerSettings(),
            supportsSystemPip = true,
            isDspSupported = true
        )
        val steps = PlayerFeatureRegistry.buildWalkthroughSteps(ctx)
        val queueOrChannelStep = steps.first { it.id == "up_next_queue" }

        assertEquals(PlayerFeatureAvailability.AVAILABLE, queueOrChannelStep.availability)
        assertEquals(WalkthroughTargetId.IPTV_CHANNEL_BROWSER_BUTTON, queueOrChannelStep.targetId)
        assertEquals(FeatureDemoType.OPEN_QUEUE_DRAWER, queueOrChannelStep.demoType)
        assertEquals("Open Channel Browser", queueOrChannelStep.interactiveActionLabel)

        val hiddenBrowserCtx = ctx.copy(
            settings = PlayerSettings(
                hudHiddenControls = setOf(HudControlId.IPTV_CHANNEL_BROWSER.id)
            )
        )
        val fallbackStep = PlayerFeatureRegistry.buildWalkthroughSteps(hiddenBrowserCtx)
            .first { it.id == "up_next_queue" }
        assertEquals(WalkthroughTargetId.IPTV_LIVE_EPG_BUTTON, fallbackStep.targetId)
    }

    @Test
    fun `hidden hud controls reroute walkthrough steps to active visible targets`() {
        val customized = PlayerSettings(
            hudHiddenControls = setOf(
                HudControlId.SIDE_BRIGHTNESS.id,
                HudControlId.SIDE_VOLUME.id,
                HudControlId.SPEED.id,
                HudControlId.ROTATE.id,
                HudControlId.LOCK.id,
                HudControlId.TOP_OPTIONS.id,
                HudControlId.PIP.id
            ),
            hudVisibleOptionalDockControls = setOf(
                HudControlId.EQUALIZER.id,
                HudControlId.VIDEO_ENHANCEMENT.id,
                HudControlId.PLAYBACK_STATS.id,
                HudControlId.DOCK_PIP.id
            )
        )
        val steps = PlayerFeatureRegistry.buildWalkthroughSteps(
            FeatureAuditContext(
                playerState = PlayerUiState(hasVideoTrack = true),
                settings = customized,
                supportsSystemPip = true,
                isDspSupported = true
            )
        ).associateBy { it.id }

        assertEquals(WalkthroughTargetId.LEFT_GESTURE_ZONE, steps["brightness_control"]?.targetId)
        assertEquals(WalkthroughTargetId.RIGHT_GESTURE_ZONE, steps["volume_control"]?.targetId)
        assertEquals(WalkthroughTargetId.CENTER_GESTURE_ZONE, steps["playback_speed"]?.targetId)
        assertEquals(WalkthroughTargetId.DISPLAY_DOCK_BUTTON, steps["screen_orientation"]?.targetId)
        assertEquals(WalkthroughTargetId.EQUALIZER_BUTTON, steps["audio_equalizer"]?.targetId)
        assertEquals(WalkthroughTargetId.VIDEO_ENHANCEMENT_DOCK_BUTTON, steps["video_enhancement"]?.targetId)
        assertEquals(WalkthroughTargetId.STATS_DOCK_BUTTON, steps["playback_stats"]?.targetId)
        assertEquals(WalkthroughTargetId.PIP_BUTTON, steps["fullscreen_pip_mode"]?.targetId)
        assertEquals(WalkthroughTargetId.TOOLS_DOCK_BUTTON, steps["screen_lock"]?.targetId)
        assertEquals(WalkthroughTargetId.TOOLS_DOCK_BUTTON, steps["more_options_tools"]?.targetId)
    }

    @Test
    fun `fallback target rects honor safe insets and produce non-overlapping placements in portrait and landscape`() {
        val portraitSafe = WalkthroughSafeBounds(left = 32f, top = 110f, right = 1048f, bottom = 2230f)
        val landscapeSafe = WalkthroughSafeBounds(left = 128f, top = 44f, right = 2212f, bottom = 1020f)

        WalkthroughTargetId.entries.forEach { targetId ->
            val pRect = resolveFallbackTargetRect(targetId, 1080f, 2340f, portraitSafe)
            assertTrue("Portrait fallback left out of safeBounds for $targetId", pRect.left >= portraitSafe.left - 1f)
            assertTrue("Portrait fallback top out of safeBounds for $targetId", pRect.top >= portraitSafe.top - 1f)
            assertTrue("Portrait fallback right out of safeBounds for $targetId", pRect.right <= portraitSafe.right + 1f)
            assertTrue("Portrait fallback bottom out of safeBounds for $targetId", pRect.bottom <= portraitSafe.bottom + 1f)

            val pCutout = computePaddedCutoutRect(pRect, 1080f, 2340f, padPx = 20f)
            val pPlaced = solveWalkthroughCardPlacement(
                cutout = pCutout,
                safeBounds = portraitSafe,
                isWideLayout = false,
                preferredCardWidthPx = 980f,
                measuredCardWidthPx = 940f,
                measuredCardHeightPx = 660f,
                minCardWidthPx = 560f,
                minCardHeightPx = 400f,
                gapPx = 30f
            )
            assertFalse("Portrait card overlapped $targetId", pPlaced.overlapsCutout)

            val lRect = resolveFallbackTargetRect(targetId, 2340f, 1080f, landscapeSafe)
            assertTrue("Landscape fallback left out of safeBounds for $targetId", lRect.left >= landscapeSafe.left - 1f)
            assertTrue("Landscape fallback top out of safeBounds for $targetId", lRect.top >= landscapeSafe.top - 1f)
            assertTrue("Landscape fallback right out of safeBounds for $targetId", lRect.right <= landscapeSafe.right + 1f)
            assertTrue("Landscape fallback bottom out of safeBounds for $targetId", lRect.bottom <= landscapeSafe.bottom + 1f)

            val lCutout = computePaddedCutoutRect(lRect, 2340f, 1080f, padPx = 20f)
            val lPlaced = solveWalkthroughCardPlacement(
                cutout = lCutout,
                safeBounds = landscapeSafe,
                isWideLayout = true,
                preferredCardWidthPx = 960f,
                measuredCardWidthPx = 920f,
                measuredCardHeightPx = 600f,
                minCardWidthPx = 560f,
                minCardHeightPx = 400f,
                gapPx = 30f
            )
            assertFalse("Landscape card overlapped $targetId", lPlaced.overlapsCutout)
        }
    }

    @Test
    fun `tv casting feature audits availability, active cast device, drm block, and hidden button fallback`() {
        val normalSteps = PlayerFeatureRegistry.buildWalkthroughSteps(
            FeatureAuditContext(
                playerState = PlayerUiState(hasVideoTrack = true),
                settings = PlayerSettings(),
                supportsSystemPip = true,
                isDspSupported = true
            )
        ).associateBy { it.id }

        val castFeature = normalSteps["tv_casting"]
        assertTrue(castFeature != null)
        assertEquals(WalkthroughTargetId.CAST_BUTTON, castFeature?.targetId)
        assertEquals(FeatureDemoType.OPEN_CAST_PICKER, castFeature?.demoType)
        assertEquals("Open TV Cast Picker", castFeature?.interactiveActionLabel)

        val activeCastingAudit = PlayerFeatureRegistry.auditFeatures(
            FeatureAuditContext(
                playerState = PlayerUiState(hasVideoTrack = true),
                settings = PlayerSettings(),
                supportsSystemPip = true,
                isDspSupported = true,
                castState = com.prismplay.cast.CastPlaybackUiState(
                    connectionState = com.prismplay.cast.CastConnectionState.CONNECTED,
                    activeDevice = com.prismplay.cast.CastDevice(
                        id = "dlna_living_room",
                        name = "BRAVIA 4K",
                        protocol = com.prismplay.cast.CastProtocol.DLNA
                    )
                )
            )
        ).associateBy { it.id }

        assertEquals(PlayerFeatureAvailability.AVAILABLE, activeCastingAudit["tv_casting"]?.availability)
        assertTrue(activeCastingAudit["tv_casting"]?.availabilityReason?.contains("BRAVIA 4K") == true)
        assertEquals(PlayerFeatureAvailability.UNAVAILABLE, activeCastingAudit["fullscreen_pip_mode"]?.availability)

        val drmAudit = PlayerFeatureRegistry.auditFeatures(
            FeatureAuditContext(
                playerState = PlayerUiState(
                    hasVideoTrack = true,
                    stats = com.prismplay.player.PlaybackStats(drmStatus = "Widevine L1")
                ),
                settings = PlayerSettings(),
                supportsSystemPip = true,
                isDspSupported = true
            )
        ).associateBy { it.id }
        assertEquals(PlayerFeatureAvailability.UNAVAILABLE, drmAudit["tv_casting"]?.availability)

        val hiddenCastAudit = PlayerFeatureRegistry.auditFeatures(
            FeatureAuditContext(
                playerState = PlayerUiState(hasVideoTrack = true),
                settings = PlayerSettings(hudHiddenControls = setOf(HudControlId.CAST.id)),
                supportsSystemPip = true,
                isDspSupported = true
            )
        ).associateBy { it.id }
        assertEquals(PlayerFeatureAvailability.PARTIAL, hiddenCastAudit["tv_casting"]?.availability)
        assertEquals(WalkthroughTargetId.MORE_OPTIONS_BUTTON, hiddenCastAudit["tv_casting"]?.targetId)
    }

    @Test
    fun `iptv zapper and live epg feature activates for iptv sessions and interactive preview only`() {
        val localAudit = PlayerFeatureRegistry.auditFeatures(
            FeatureAuditContext(
                playerState = PlayerUiState(hasVideoTrack = true),
                settings = PlayerSettings(),
                isInteractiveWalkthroughPreview = false
            )
        ).associateBy { it.id }
        assertEquals(PlayerFeatureAvailability.UNAVAILABLE, localAudit["iptv_zapper_epg"]?.availability)

        val previewAudit = PlayerFeatureRegistry.auditFeatures(
            FeatureAuditContext(
                playerState = PlayerUiState(),
                settings = PlayerSettings(),
                isInteractiveWalkthroughPreview = true
            )
        ).associateBy { it.id }
        assertEquals(PlayerFeatureAvailability.AVAILABLE, previewAudit["iptv_zapper_epg"]?.availability)
        assertEquals(null, previewAudit["iptv_zapper_epg"]?.interactiveActionLabel)

        val iptvSteps = PlayerFeatureRegistry.buildWalkthroughSteps(
            FeatureAuditContext(
                playerState = PlayerUiState(
                    title = "Sports HD",
                    hasVideoTrack = true,
                    isStream = true,
                    isLiveStream = true,
                    queueSourceType = QueueSourceType.IPTV
                ),
                settings = PlayerSettings(iptvSwipeChannelSwitch = true, iptvChannelInfoDurationSec = 5),
                isInteractiveWalkthroughPreview = false
            )
        ).associateBy { it.id }
        val zapperStep = iptvSteps["iptv_zapper_epg"]
        assertEquals(PlayerFeatureAvailability.AVAILABLE, zapperStep?.availability)
        assertEquals(WalkthroughTargetId.IPTV_LIVE_EPG_BUTTON, zapperStep?.targetId)
        assertEquals(FeatureDemoType.OPEN_LIVE_EPG, zapperStep?.demoType)
        assertEquals("Open Live TV Guide", zapperStep?.interactiveActionLabel)
    }
}
