package com.prismplay.cast

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.ui.components.LocalSheetWideLayout
import com.prismplay.ui.components.LocalUseInWindowSheetOverlay
import com.prismplay.ui.screens.SettingsScreen
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismVisualStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class CastVisualRefreshAndQuickActionsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleCastDevice = CastDevice(
        id = "cast_living_room",
        name = "Living Room TV",
        protocol = CastProtocol.CHROMECAST,
        modelName = "Google TV",
        hostAddress = "192.168.1.42",
        isConnected = true,
        supportsVolume = true
    )

    private val sampleDlnaDevice = CastDevice(
        id = "dlna_bedroom",
        name = "Bedroom OLED",
        protocol = CastProtocol.DLNA,
        modelName = "LG WebOS",
        hostAddress = "192.168.1.68",
        isConnected = false,
        supportsVolume = true
    )

    @Test
    fun `cast quick actions sheet handles remote transport, mute toggle, and sync preferences`() {
        var playPauseCalls by mutableIntStateOf(0)
        var lastSeekDelta = 0L
        var currentVolume by mutableFloatStateOf(0.6f)
        var preferredProtocol by mutableStateOf(CastProtocolPreference.AUTO)
        var disconnectBehavior by mutableStateOf(CastDisconnectBehavior.STOP_AND_RESUME_LOCAL)
        var refreshCalls by mutableIntStateOf(0)
        var pickerCalls by mutableIntStateOf(0)
        var disconnectCalls by mutableIntStateOf(0)

        composeRule.setContent {
            ApexPlayerTheme {
                CompositionLocalProvider(LocalUseInWindowSheetOverlay provides true) {
                    CastQuickActionsSheet(
                        castState = CastPlaybackUiState(
                            connectionState = CastConnectionState.CONNECTED,
                            discoveredDevices = listOf(sampleCastDevice, sampleDlnaDevice),
                            activeDevice = sampleCastDevice,
                            castMediaTitle = "Planet Earth III 4K",
                            isPlaying = true,
                            positionMs = 45_000L,
                            durationMs = 600_000L,
                            volumePercent = currentVolume,
                            supportsRemoteVolume = true,
                            supportsSeek = true,
                            localHostIp = "192.168.1.12",
                            serverStatus = LocalCastServerStatus(isRunning = true, bindHost = "192.168.1.12", port = 8765)
                        ),
                        preferredProtocol = preferredProtocol,
                        disconnectBehavior = disconnectBehavior,
                        hasActiveMedia = true,
                        onTogglePlayPause = { playPauseCalls++ },
                        onSeekBy = { lastSeekDelta = it },
                        onVolumeChange = { currentVolume = it },
                        onSelectPreferredProtocol = { preferredProtocol = it },
                        onSelectDisconnectBehavior = { disconnectBehavior = it },
                        onRefreshDiscovery = { refreshCalls++ },
                        onOpenDevicePicker = { pickerCalls++ },
                        onDisconnect = { disconnectCalls++ },
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("prism_bottom_sheet_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("cast_quick_actions_sheet", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("cast_quick_session_card", useUnmergedTree = true).assertIsDisplayed()

        // Enforce accessible >= 48dp targets on primary transport & mute buttons
        composeRule.onNodeWithTag("cast_quick_play_pause_button").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("cast_quick_mute_button").performScrollTo().assertHeightIsAtLeast(48.dp)

        // Transport controls
        composeRule.onNodeWithTag("cast_quick_rewind_button").performScrollTo().performClick()
        assertEquals(-15_000L, lastSeekDelta)
        composeRule.onNodeWithTag("cast_quick_play_pause_button").performScrollTo().performClick()
        assertEquals(1, playPauseCalls)
        composeRule.onNodeWithTag("cast_quick_forward_button").performScrollTo().performClick()
        assertEquals(15_000L, lastSeekDelta)

        // Mute and unmute restore
        composeRule.onNodeWithTag("cast_quick_mute_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0f, currentVolume, 0.01f)
        composeRule.onNodeWithTag("cast_quick_mute_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0.6f, currentVolume, 0.01f)

        // Quick-switch protocol & disconnect behavior
        composeRule.onNodeWithTag("cast_quick_protocol_dlna").performScrollTo().performClick()
        assertEquals(CastProtocolPreference.DLNA_FIRST, preferredProtocol)
        composeRule.onNodeWithTag("cast_quick_disconnect_behavior_keep_playing").performScrollTo().performClick()
        assertEquals(CastDisconnectBehavior.KEEP_PLAYING_REMOTE, disconnectBehavior)

        // Scan, switch TV & disconnect actions
        composeRule.onNodeWithTag("cast_quick_scan_button").performScrollTo().performClick()
        assertEquals(1, refreshCalls)
        composeRule.onNodeWithTag("cast_quick_switch_tv_button").performScrollTo().performClick()
        assertEquals(1, pickerCalls)
        composeRule.onNodeWithTag("cast_quick_disconnect_button").performScrollTo().performClick()
        assertEquals(1, disconnectCalls)
    }

    @Test
    fun `cast device picker filters by protocol and opens quick controls`() {
        var quickControlsOpened by mutableIntStateOf(0)
        var refreshClicks by mutableIntStateOf(0)

        composeRule.setContent {
            ApexPlayerTheme {
                CompositionLocalProvider(LocalUseInWindowSheetOverlay provides true) {
                    CastDevicePickerDialog(
                        castState = CastPlaybackUiState(
                            connectionState = CastConnectionState.CONNECTED,
                            discoveredDevices = listOf(sampleCastDevice, sampleDlnaDevice),
                            activeDevice = sampleCastDevice,
                            castMediaTitle = "Demo Stream",
                            localHostIp = "192.168.1.12"
                        ),
                        preferredProtocol = CastProtocolPreference.AUTO,
                        compatibilityResult = CastCompatibilityResult.Compatible(
                            resolvedMimeType = "video/mp4",
                            dlnaProtocolInfo = "http-get:*:video/mp4:*",
                            requiresLocalProxy = false,
                            subtitleCompatibleForCast = true,
                            subtitleCompatibleForDlna = false
                        ),
                        mediaTitle = "Demo Stream",
                        onSelectDevice = {},
                        onDisconnect = {},
                        onRefreshDiscovery = { refreshClicks++ },
                        onClearError = {},
                        onOpenQuickActions = { quickControlsOpened++ },
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("prism_bottom_sheet_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("cast_picker_header_card", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("cast_picker_refresh_button").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, refreshClicks)

        composeRule.onNodeWithTag("cast_section_chromecast", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cast_section_dlna", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        // Filter to DLNA only
        composeRule.onNodeWithTag("cast_picker_filter_dlna").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cast_section_chromecast", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("cast_section_dlna", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        // Filter back to All and open Quick Controls from active hero card
        composeRule.onNodeWithTag("cast_picker_filter_all").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cast_section_chromecast", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cast_picker_active_controls_button").performScrollTo().performClick()
        assertEquals(1, quickControlsOpened)
    }

    @Test
    fun `active cast overlay adapts to compact landscape and exposes quick controls in banner and hero`() {
        var controlsVisible by mutableStateOf(false)
        var quickControlsCalls by mutableIntStateOf(0)

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.width(844.dp).height(390.dp)) {
                    ActiveCastSurfaceOverlay(
                        castState = CastPlaybackUiState(
                            connectionState = CastConnectionState.CONNECTED,
                            activeDevice = sampleCastDevice,
                            castMediaTitle = "Landscape Cinema",
                            isPlaying = true,
                            positionMs = 30_000L,
                            durationMs = 120_000L
                        ),
                        controlsVisible = controlsVisible,
                        isLocked = false,
                        onOpenDevicePicker = {},
                        onDisconnect = {},
                        onDismissError = {},
                        onOpenQuickActions = { quickControlsCalls++ }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Controls hidden -> landscape split hero card
        composeRule.onNodeWithTag("active_cast_hero_card").assertIsDisplayed()
        composeRule.onNodeWithTag("cast_overlay_quick_controls_button").assertIsDisplayed().performClick()
        assertEquals(1, quickControlsCalls)

        // Controls visible -> compact top banner with Controls & Disconnect >= 48dp touch height
        controlsVisible = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("active_cast_compact_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("cast_overlay_quick_controls_button").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(2, quickControlsCalls)
        composeRule.onNodeWithTag("cast_overlay_disconnect_button").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `settings tv casting subpage displays wireless sync overview card and opens quick controls and picker`() {
        var openedQuickControls by mutableIntStateOf(0)
        var openedPicker by mutableIntStateOf(0)

        composeRule.setContent {
            ApexPlayerTheme {
                CompositionLocalProvider(LocalSheetWideLayout provides false) {
                    SettingsScreen(
                        settings = PlayerSettings(),
                        selectedColorTheme = PrismColorTheme.default,
                        selectedVisualStyle = PrismVisualStyle.default,
                        topNavClearance = 0.dp,
                        bottomNavClearance = 0.dp,
                        onOpenColorThemes = {},
                        onUpdateNavStyle = {},
                        onUpdateNavCompactMode = {},
                        onUpdateNavShowLabels = {},
                        onMoveNavItem = { _, _ -> },
                        onToggleNavItemVisibility = {},
                        onUpdateStreamBufferMode = {},
                        onUpdateSpeed = {},
                        onUpdateTempSpeed = {},
                        onUpdateSeekDuration = {},
                        onUpdateBrightnessGesture = {},
                        onUpdateVolumeGesture = {},
                        onUpdateSeekGesture = {},
                        onUpdateKeepAwake = {},
                        onUpdateResumePlayback = {},
                        onUpdateControlsTimeout = {},
                        onUpdateAspectRatio = {},
                        onUpdateVideoUnderNotch = {},
                        onUpdateStreamingQualityLimit = {},
                        logCount = 0,
                        crashReportCount = 0,
                        onOpenDiagnostics = {},
                        onOpenCrashReports = {},
                        onClearDiagnosticLogs = {},
                        onNavigateToAbout = {},
                        castState = CastPlaybackUiState(
                            connectionState = CastConnectionState.IDLE,
                            wifiConnected = true,
                            localHostIp = "192.168.1.12",
                            discoveredDevices = listOf(sampleCastDevice)
                        ),
                        onOpenCastQuickActions = { openedQuickControls++ },
                        onOpenCastDevicePicker = { openedPicker++ }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_casting_category_row"))
        composeRule.onNodeWithTag("settings_casting_category_row").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_cast_overview_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_cast_discovery_switch").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_cast_quick_actions_button").performClick()
        assertEquals(1, openedQuickControls)
        composeRule.onNodeWithTag("settings_cast_pick_device_button").performClick()
        assertEquals(1, openedPicker)
    }
}
