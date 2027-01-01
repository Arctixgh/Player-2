package com.prismplay

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.backup.PrismBackupSerializer
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.data.preferences.PlayerPreferences
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.player.AspectRatioMode
import com.prismplay.player.CustomizationCategory
import com.prismplay.player.EqualizerState
import com.prismplay.player.HudControlId
import com.prismplay.player.HudPreset
import com.prismplay.player.PlayerMenuTab
import com.prismplay.player.PlayerUiState
import com.prismplay.player.UnifiedPlayerMenuSheet
import com.prismplay.player.VideoMenuSection
import com.prismplay.player.VideoZoomState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import com.prismplay.ui.components.LocalUseInWindowSheetOverlay
import com.prismplay.ui.components.SearchHighlightActiveKey
import com.prismplay.ui.screens.PlayerCustomizationCallbacks
import com.prismplay.ui.screens.PlayerCustomizationScreen
import com.prismplay.ui.screens.SettingsScreen
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismVisualStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class PlayerHudAndSettingsRedesignRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `hud preset switching updates hidden controls, optional dock controls, persistence and backup`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PlayerPreferences(context)
        prefs.resetAllCustomizationDefaults(PlayerSettings())

        val initial = prefs.settings.first()
        assertEquals(HudPreset.EASY, initial.resolvedHudPreset())
        assertEquals(
            listOf(HudControlId.AUDIO, HudControlId.SUBTITLES, HudControlId.TOOLS),
            initial.resolvedHudDockControls()
        )

        prefs.updateHudPreset(HudPreset.PRO)
        val pro = prefs.settings.first()
        assertEquals(HudPreset.PRO, pro.resolvedHudPreset())
        assertTrue(pro.hudHiddenControls.isEmpty())
        assertTrue(pro.isHudControlVisible(HudControlId.EQUALIZER))
        assertTrue(pro.isHudControlVisible(HudControlId.DOCK_PIP))

        val json = PrismBackupSerializer.encodeSettingsToJson(pro)
        val decoded = PrismBackupSerializer.decodeSettingsFromJson(json, fallback = PlayerSettings()).getOrThrow()
        assertEquals(HudPreset.PRO, decoded.resolvedHudPreset())

        // Manually toggling a control transitions preset to CUSTOM
        prefs.updateHudHiddenControls(setOf(HudControlId.QUALITY.id))
        val custom = prefs.settings.first()
        assertEquals(HudPreset.CUSTOM, custom.resolvedHudPreset())
    }

    @Test
    fun `player customization screen exposes one-tap Easy Standard Pro presets`() {
        var selectedPreset: HudPreset? = null

        composeRule.setContent {
            ApexPlayerTheme {
                PlayerCustomizationScreen(
                    settings = PlayerSettings(),
                    callbacks = PlayerCustomizationCallbacks(
                        onSelectHudPreset = { selectedPreset = it }
                    ),
                    bottomNavClearance = 0.dp,
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("hud_preset_easy").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_preset_standard").assertIsDisplayed().performClick()
        assertEquals(HudPreset.STANDARD, selectedPreset)

        composeRule.onNodeWithTag("hud_preset_pro").assertIsDisplayed().performClick()
        assertEquals(HudPreset.PRO, selectedPreset)
    }

    @Test
    fun `unified player menu sheet switches cleanly across Audio Subs Video and Tools tabs`() {
        var activeTab by mutableStateOf(PlayerMenuTab.AUDIO)
        var pickedPreset by mutableStateOf(HudPreset.EASY)
        var pickedSpeed by mutableStateOf(1.0f)

        composeRule.setContent {
            ApexPlayerTheme {
                CompositionLocalProvider(LocalUseInWindowSheetOverlay provides true) {
                    UnifiedPlayerMenuSheet(
                        activeTab = activeTab,
                        onSelectTab = { activeTab = it },
                        state = PlayerUiState(
                            title = "Phone Stream",
                            playbackSpeed = pickedSpeed,
                            equalizer = EqualizerState()
                        ),
                        hudPreset = pickedPreset,
                        quickMenuHiddenControls = emptySet(),
                        videoUnderNotch = false,
                        streamBufferMode = com.prismplay.data.preferences.StreamBufferMode.BALANCED,
                        subtitleFontSize = 18,
                        subtitleTextColor = "#FFFFFF",
                        subtitleBackgroundColor = "#80000000",
                        subtitlePosition = "BOTTOM",
                        subtitleEdgeType = "OUTLINE",
                        subtitleFont = "sans",
                        currentZoomScale = VideoZoomState.MIN_ZOOM_SCALE,
                        onSelectHudPreset = { pickedPreset = it },
                        onSelectAudioTrack = {},
                        onToggleMute = {},
                        onAdjustAudioDelay = {},
                        onChangeAudioBoost = {},
                        onOpenEqualizerSheet = {},
                        onSelectSubtitleTrack = {},
                        onLoadExternalSubtitle = {},
                        onLoadUrlSubtitle = {},
                        onAdjustSubtitleDelay = {},
                        onChangeSubtitleFontSize = {},
                        onChangeSubtitleTextColor = {},
                        onChangeSubtitleBackgroundColor = {},
                        onChangeSubtitlePosition = {},
                        onChangeSubtitleEdgeType = {},
                        onChangeSubtitleFont = {},
                        onSelectSpeed = { pickedSpeed = it },
                        onSelectTempSpeed = {},
                        onSelectQuality = {},
                        onSelectBufferMode = {},
                        onSelectAspectRatio = {},
                        onToggleVideoUnderNotch = {},
                        onRotateScreen = {},
                        onToggleRotationLock = {},
                        onResetZoom = {},
                        onToggleStatsOverlay = {},
                        onOpenVideoEnhancementSheet = {},
                        onOpenCustomizationCenter = {},
                        onOpenQueueDrawer = {},
                        onToggleNightMode = {},
                        onToggleAudioOnly = {},
                        onTakeScreenshot = {},
                        onToggleRepeat = {},
                        onToggleLockScreen = {},
                        onCopyUrl = {},
                        onOpenGuide = {},
                        onStepFrame = {},
                        onSetPointA = {},
                        onSetPointB = {},
                        onClearABRepeat = {},
                        onSetSleepTimer = {},
                        onStartCustomSleepTimer = { _, _ -> },
                        onTogglePauseSleepTimer = {},
                        onResetSleepTimer = {},
                        onCancelSleepTimer = {},
                        onJumpToTimestamp = {},
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("prism_bottom_sheet_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("unified_player_menu_sheet", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("audio_booster_slider", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("player_menu_tab_subtitles").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Subtitles Off", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("player_menu_tab_video").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_tab_speed_1.5", useUnmergedTree = true).performScrollTo().performClick()
        assertEquals(1.5f, pickedSpeed, 0.001f)

        composeRule.onNodeWithTag("player_menu_tab_tools").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_hud_preset_standard", useUnmergedTree = true).performScrollTo().performClick()
        assertEquals(HudPreset.STANDARD, pickedPreset)
    }

    @Test
    fun `settings hub eliminates duplicate player sliders and navigates category subpages cleanly`() {
        var openedCategory: CustomizationCategory? = null

        composeRule.setContent {
            ApexPlayerTheme {
                SettingsScreen(
                    settings = PlayerSettings(
                        defaultAspectRatio = AspectRatioMode.BEST_FIT.name
                    ),
                    selectedColorTheme = PrismColorTheme.default,
                    selectedVisualStyle = PrismVisualStyle.default,
                    topNavClearance = 0.dp,
                    bottomNavClearance = 0.dp,
                    onOpenColorThemes = {},
                    onOpenNavBarStyles = {},
                    onOpenPlayerCustomization = {},
                    onUpdateNavStyle = { _: NavigationStyle -> },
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
                    logCount = 4,
                    crashReportCount = 0,
                    onOpenDiagnostics = {},
                    onOpenCrashReports = {},
                    onClearDiagnosticLogs = {},
                    onNavigateToAbout = {},
                    onOpenPlayerCustomizationCategory = { category, _ -> openedCategory = category }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_hub_overview_card").assertIsDisplayed()
        // Duplicated playback/gesture inline sections are gone from the Hub
        composeRule.onNodeWithText("Double-Tap Seek Step").assertDoesNotExist()
        composeRule.onNodeWithText("Brightness Swipe (Left)").assertDoesNotExist()

        // Routing directly to the matching PlayerCustomizationScreen tab works
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_playback_category_row"))
        composeRule.onNodeWithTag("settings_playback_category_row").performClick()
        assertEquals(CustomizationCategory.PLAYBACK, openedCategory)

        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_gestures_category_row"))
        composeRule.onNodeWithTag("settings_gestures_category_row").performClick()
        assertEquals(CustomizationCategory.GESTURES, openedCategory)

        // Sub-page navigation & back to Hub works
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_casting_category_row"))
        composeRule.onNodeWithTag("settings_casting_category_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_cast_discovery_switch").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_hub_overview_card").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_backup_diag_category_row"))
        composeRule.onNodeWithTag("settings_backup_diag_category_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_export_settings_row").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("view_logs_button"))
        composeRule.onNodeWithTag("view_logs_button").assertIsDisplayed()
    }

    @Test
    fun `standard dock video sub-sections jump directly to speed quality and display`() {
        var activeVideoSection by mutableStateOf(VideoMenuSection.QUALITY)
        var navToken by mutableStateOf(1L)

        composeRule.setContent {
            ApexPlayerTheme {
                CompositionLocalProvider(LocalUseInWindowSheetOverlay provides true) {
                    UnifiedPlayerMenuSheet(
                        activeTab = PlayerMenuTab.VIDEO,
                        onSelectTab = {},
                        activeVideoSection = activeVideoSection,
                        navigationToken = navToken,
                        onSelectVideoSection = {
                            activeVideoSection = it
                            navToken++
                        },
                        state = PlayerUiState(
                            title = "Live HD Test",
                            playbackSpeed = 1.0f,
                            equalizer = EqualizerState()
                        ),
                        hudPreset = HudPreset.STANDARD,
                        quickMenuHiddenControls = emptySet(),
                        videoUnderNotch = false,
                        streamBufferMode = com.prismplay.data.preferences.StreamBufferMode.BALANCED,
                        subtitleFontSize = 18,
                        subtitleTextColor = "#FFFFFF",
                        subtitleBackgroundColor = "#80000000",
                        subtitlePosition = "BOTTOM",
                        subtitleEdgeType = "OUTLINE",
                        subtitleFont = "sans",
                        currentZoomScale = VideoZoomState.MIN_ZOOM_SCALE,
                        onSelectHudPreset = {},
                        onSelectAudioTrack = {},
                        onToggleMute = {},
                        onAdjustAudioDelay = {},
                        onChangeAudioBoost = {},
                        onOpenEqualizerSheet = {},
                        onSelectSubtitleTrack = {},
                        onLoadExternalSubtitle = {},
                        onLoadUrlSubtitle = {},
                        onAdjustSubtitleDelay = {},
                        onChangeSubtitleFontSize = {},
                        onChangeSubtitleTextColor = {},
                        onChangeSubtitleBackgroundColor = {},
                        onChangeSubtitlePosition = {},
                        onChangeSubtitleEdgeType = {},
                        onChangeSubtitleFont = {},
                        onSelectSpeed = {},
                        onSelectTempSpeed = {},
                        onSelectQuality = {},
                        onSelectBufferMode = {},
                        onSelectAspectRatio = {},
                        onToggleVideoUnderNotch = {},
                        onRotateScreen = {},
                        onToggleRotationLock = {},
                        onResetZoom = {},
                        onToggleStatsOverlay = {},
                        onOpenVideoEnhancementSheet = {},
                        onOpenCustomizationCenter = {},
                        onOpenQueueDrawer = {},
                        onToggleNightMode = {},
                        onToggleAudioOnly = {},
                        onTakeScreenshot = {},
                        onToggleRepeat = {},
                        onToggleLockScreen = {},
                        onCopyUrl = {},
                        onOpenGuide = {},
                        onStepFrame = {},
                        onSetPointA = {},
                        onSetPointB = {},
                        onClearABRepeat = {},
                        onSetSleepTimer = {},
                        onStartCustomSleepTimer = { _, _ -> },
                        onTogglePauseSleepTimer = {},
                        onResetSleepTimer = {},
                        onCancelSleepTimer = {},
                        onJumpToTimestamp = {},
                        onDismiss = {}
                    )
                }
            }
        }

        // Opening Video with QUALITY puts Video Resolution directly at the top with matching title
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Video Quality", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("video_section_switcher", useUnmergedTree = true).assertIsDisplayed()
        val qualityTop = composeRule.onNodeWithTag("video_section_quality", useUnmergedTree = true).getUnclippedBoundsInRoot().top
        val speedTopWhenQuality = composeRule.onNodeWithTag("video_section_speed", useUnmergedTree = true).getUnclippedBoundsInRoot().top
        assertTrue(
            "Quality section ($qualityTop) must appear above Speed section ($speedTopWhenQuality) when Quality is targeted",
            qualityTop < speedTopWhenQuality
        )

        // Switching to Display puts Aspect Ratio & Display directly at the top
        composeRule.onNodeWithTag("video_section_tab_display", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Aspect Ratio & Display", useUnmergedTree = true).assertIsDisplayed()
        val displayTop = composeRule.onNodeWithTag("video_section_display", useUnmergedTree = true).getUnclippedBoundsInRoot().top
        val speedTopWhenDisplay = composeRule.onNodeWithTag("video_section_speed", useUnmergedTree = true).getUnclippedBoundsInRoot().top
        assertTrue(
            "Display section ($displayTop) must appear above Speed section ($speedTopWhenDisplay) when Display is targeted",
            displayTop < speedTopWhenDisplay
        )

        // Switching to Speed puts Playback Speed directly at the top
        composeRule.onNodeWithTag("video_section_tab_speed", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Playback Speed", useUnmergedTree = true).assertIsDisplayed()
        val speedTop = composeRule.onNodeWithTag("video_section_speed", useUnmergedTree = true).getUnclippedBoundsInRoot().top
        val displayTopWhenSpeed = composeRule.onNodeWithTag("video_section_display", useUnmergedTree = true).getUnclippedBoundsInRoot().top
        assertTrue(
            "Speed section ($speedTop) must appear above Display section ($displayTopWhenSpeed) when Speed is targeted",
            speedTop < displayTopWhenSpeed
        )
    }

    @Test
    fun `settings search jumps directly to exact setting target instead of just category page`() {
        var openedCategory: CustomizationCategory? = null
        var openedHighlightId: String? = null

        composeRule.setContent {
            ApexPlayerTheme {
                SettingsScreen(
                    settings = PlayerSettings(),
                    selectedColorTheme = PrismColorTheme.default,
                    selectedVisualStyle = PrismVisualStyle.default,
                    topNavClearance = 0.dp,
                    bottomNavClearance = 0.dp,
                    onOpenColorThemes = {},
                    onOpenNavBarStyles = {},
                    onOpenPlayerCustomization = {},
                    onUpdateNavStyle = { _: NavigationStyle -> },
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
                    onOpenPlayerCustomizationCategory = { category, highlightId ->
                        openedCategory = category
                        openedHighlightId = highlightId
                    }
                )
            }
        }

        composeRule.waitForIdle()
        // Search for Timeline Scrub Thumbnails and verify click routes with exact target id
        composeRule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("settings_search_input")))
            .performTextInput("thumbnail")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Timeline Scrub Thumbnails").assertIsDisplayed()
        composeRule.onNodeWithTag("search_result_0").performClick()
        composeRule.waitForIdle()

        assertEquals(CustomizationCategory.PLAYBACK, openedCategory)
        assertEquals("custom_enable_scrub_thumbnails_switch", openedHighlightId)

        // Search for a subpage-hosted item (Preferred Casting Protocol) and verify direct jump into Casting subpage
        composeRule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("settings_search_input")))
            .performTextInput("protocol")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Preferred Casting Protocol").assertIsDisplayed()
        composeRule.onNodeWithTag("search_result_0").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Preferred Casting Protocol").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_cast_protocol_row").assert(
            SemanticsMatcher.expectValue(SearchHighlightActiveKey, true)
        )
    }

    @Test
    fun `player customization screen auto-scrolls bottom playback scrub setting into view when highlighted`() {
        composeRule.setContent {
            ApexPlayerTheme {
                PlayerCustomizationScreen(
                    settings = PlayerSettings(),
                    callbacks = PlayerCustomizationCallbacks(),
                    bottomNavClearance = 0.dp,
                    initialCategory = CustomizationCategory.PLAYBACK,
                    highlightSettingId = "custom_enable_scrub_thumbnails_switch",
                    onBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("custom_enable_scrub_thumbnails_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("custom_enable_scrub_thumbnails_switch").assert(
            SemanticsMatcher.expectValue(SearchHighlightActiveKey, true)
        )
        composeRule.onNodeWithTag("custom_keep_awake_switch").assert(
            SemanticsMatcher.keyNotDefined(SearchHighlightActiveKey)
        )
    }

    @Test
    fun `settings hub overview card expands summary badges on tap`() {
        composeRule.setContent {
            ApexPlayerTheme {
                SettingsScreen(
                    settings = PlayerSettings(),
                    selectedColorTheme = PrismColorTheme.default,
                    selectedVisualStyle = PrismVisualStyle.GLASSY,
                    topNavClearance = 0.dp,
                    bottomNavClearance = 0.dp,
                    onOpenColorThemes = {},
                    onOpenNavBarStyles = {},
                    onOpenPlayerCustomization = {},
                    onUpdateNavStyle = { _: NavigationStyle -> },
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
                    logCount = 7,
                    crashReportCount = 0,
                    onOpenDiagnostics = {},
                    onOpenCrashReports = {},
                    onClearDiagnosticLogs = {},
                    onNavigateToAbout = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_hub_overview_details", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("settings_hub_overview_card").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithTag("settings_hub_overview_details", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Style: Glassy", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Logs: 7", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `customization HUD cards start minimal and expand on tap or search highlight`() {
        var highlightId by mutableStateOf<String?>(null)
        composeRule.setContent {
            ApexPlayerTheme {
                PlayerCustomizationScreen(
                    settings = PlayerSettings(),
                    callbacks = PlayerCustomizationCallbacks(),
                    bottomNavClearance = 0.dp,
                    initialCategory = CustomizationCategory.HUD,
                    highlightSettingId = highlightId,
                    onBack = {}
                )
            }
        }

        // Secondary dense HUD cards start collapsed for a clean minimal resting view
        composeRule.onNodeWithTag("custom_hud_timeout_0").assertDoesNotExist()
        composeRule.onNodeWithTag("custom_stats_field_video_resolution").assertDoesNotExist()

        // Tapping header expands card smoothly
        composeRule.onNodeWithTag("custom_card_top_side_hud_header").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_customization_screen").performTouchInput {
            swipeUp()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("custom_hud_timeout_0").assertExists()

        // Setting a search highlight targeting a collapsed card auto-expands it automatically
        composeRule.runOnIdle { highlightId = "custom_stats_section" }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("custom_stats_field_video_resolution").assertExists()
    }
}
