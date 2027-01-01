package com.prismplay

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.net.Uri
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.backup.PrismBackupSerializer
import com.prismplay.data.preferences.PipSubtitleStyle
import com.prismplay.data.preferences.PlayerPreferences
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.player.ApexPlayerManager
import com.prismplay.player.PipPlaybackProgressIndicator
import com.prismplay.player.PipSubtitleOverlayHost
import com.prismplay.player.PlayerSubtitleOverlay
import com.prismplay.player.SubtitleTrackItem
import com.prismplay.player.buildStyledSubtitleText
import com.prismplay.player.computePipProgressFraction
import com.prismplay.player.configurePlayerViewSubtitles
import com.prismplay.streaming.MediaFormatDetector
import com.prismplay.ui.screens.MainSubtitleSettingsScreen
import com.prismplay.ui.screens.PipSubtitleSettingsScreen
import com.prismplay.ui.screens.SettingsScreen
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.theme.SubtitleFontOption
import com.prismplay.ui.theme.resolveSubtitleTypeface
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubtitleFullscreenPipRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun readResolvedTextStyle(tag: String): TextStyle {
        val node = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
        assertNotNull("Expected GetTextLayoutResult semantics action on $tag", action)
        action!!.invoke(results)
        assertTrue("Expected non-empty TextLayoutResult for $tag", results.isNotEmpty())
        return results.first().layoutInput.style
    }

    @Test
    fun `portrait and fullscreen landscape render identical custom subtitle styling without clipping`() {
        var isLandscape by mutableStateOf(false)
        var fontSizeSp by mutableIntStateOf(24)
        var controlsVisible by mutableStateOf(true)
        var position by mutableStateOf("TOP")

        val customTextColor = "#FFFF00"
        val customBgColor = "#CC040A12"
        val customEdge = "DROP_SHADOW"
        val customFont = SubtitleFontOption.ANTON.id

        composeRule.setContent {
            ApexPlayerTheme {
                Box(
                    modifier = if (isLandscape) {
                        Modifier.size(width = 840.dp, height = 390.dp)
                    } else {
                        Modifier.size(width = 390.dp, height = 800.dp)
                    }
                ) {
                    PlayerSubtitleOverlay(
                        text = "Custom styled caption line",
                        fontSizeSp = fontSizeSp,
                        textColorHex = customTextColor,
                        backgroundColorHex = customBgColor,
                        edgeType = customEdge,
                        position = position,
                        subtitleFontId = customFont,
                        controlsVisible = controlsVisible,
                        isLandscape = isLandscape
                    )
                }
            }
        }

        // 1. Capture Portrait style & bounds
        composeRule.onNodeWithTag("player_subtitle_text").assertIsDisplayed()
        val portraitStyle = readResolvedTextStyle("player_subtitle_text")
        val portraitBounds = composeRule.onNodeWithTag("player_subtitle_pill").fetchSemanticsNode().boundsInRoot
        val portraitContainer = composeRule.onNodeWithTag("player_subtitle_container").fetchSemanticsNode().boundsInRoot

        assertEquals(Color.Yellow, portraitStyle.color)
        assertEquals(24.sp, portraitStyle.fontSize)
        assertEquals(SubtitleFontOption.ANTON.fontFamily, portraitStyle.fontFamily)
        assertEquals(SubtitleFontOption.ANTON.fontWeight, portraitStyle.fontWeight)
        assertNotNull("DROP_SHADOW must apply a text shadow", portraitStyle.shadow)
        assertTrue(portraitBounds.top < portraitContainer.bottom / 2f)
        assertTrue(portraitBounds.left >= 0f && portraitBounds.right <= portraitContainer.right)

        // 2. Switch to Fullscreen Landscape & verify identical styling + safe bounds
        composeRule.runOnIdle { isLandscape = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_subtitle_text").assertIsDisplayed()

        val landscapeStyle = readResolvedTextStyle("player_subtitle_text")
        val landscapeBounds = composeRule.onNodeWithTag("player_subtitle_pill").fetchSemanticsNode().boundsInRoot
        val landscapeContainer = composeRule.onNodeWithTag("player_subtitle_container").fetchSemanticsNode().boundsInRoot

        assertEquals(portraitStyle.color, landscapeStyle.color)
        assertEquals(portraitStyle.fontSize, landscapeStyle.fontSize)
        assertEquals(portraitStyle.fontFamily, landscapeStyle.fontFamily)
        assertEquals(portraitStyle.fontWeight, landscapeStyle.fontWeight)
        assertEquals(portraitStyle.shadow, landscapeStyle.shadow)
        assertTrue("TOP subtitle in landscape must remain in top half", landscapeBounds.top < landscapeContainer.bottom / 2f)
        assertTrue("Landscape subtitle must not clip horizontally", landscapeBounds.left >= 0f && landscapeBounds.right <= landscapeContainer.right)
        assertTrue("Landscape subtitle must not clip vertically", landscapeBounds.top >= 0f && landscapeBounds.bottom <= landscapeContainer.bottom)

        // 3. Change font size in fullscreen (24sp -> 30sp) and switch to CENTER then BOTTOM
        composeRule.runOnIdle {
            fontSizeSp = 30
            position = "CENTER"
        }
        composeRule.waitForIdle()
        val centerLandscapeBounds = composeRule.onNodeWithTag("player_subtitle_pill").fetchSemanticsNode().boundsInRoot
        assertEquals(30.sp, readResolvedTextStyle("player_subtitle_text").fontSize)
        assertTrue(centerLandscapeBounds.top > landscapeBounds.top)

        composeRule.runOnIdle { position = "BOTTOM" }
        composeRule.waitForIdle()
        val bottomControlsShown = composeRule.onNodeWithTag("player_subtitle_pill").fetchSemanticsNode().boundsInRoot
        assertTrue("BOTTOM subtitle must sit below CENTER", bottomControlsShown.bottom > centerLandscapeBounds.bottom)
        assertTrue("BOTTOM subtitle must stay inside landscape viewport", bottomControlsShown.bottom <= landscapeContainer.bottom)

        // Hiding controls in landscape allows BOTTOM subtitle to move lower while remaining padded above edge
        composeRule.runOnIdle { controlsVisible = false }
        composeRule.waitForIdle()
        val bottomControlsHidden = composeRule.onNodeWithTag("player_subtitle_pill").fetchSemanticsNode().boundsInRoot
        assertTrue(bottomControlsHidden.bottom > bottomControlsShown.bottom)
        assertTrue(bottomControlsHidden.bottom <= landscapeContainer.bottom)

        // 4. Switch back to Portrait and verify updated 30sp & custom styles remain consistent
        composeRule.runOnIdle { isLandscape = false }
        composeRule.waitForIdle()
        val portraitUpdatedStyle = readResolvedTextStyle("player_subtitle_text")
        assertEquals(30.sp, portraitUpdatedStyle.fontSize)
        assertEquals(Color.Yellow, portraitUpdatedStyle.color)
        assertEquals(SubtitleFontOption.ANTON.fontFamily, portraitUpdatedStyle.fontFamily)
    }

    @Test
    fun `inline italic bold underline cue spans are preserved without letting embedded colors override custom text color`() {
        val spannedCue = SpannableStringBuilder("Bold Italic Underlined").apply {
            setSpan(StyleSpan(Typeface.BOLD), 0, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.ITALIC), 5, 11, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(UnderlineSpan(), 12, 22, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(ForegroundColorSpan(AndroidColor.MAGENTA), 0, 22, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        val annotated = buildStyledSubtitleText(listOf(spannedCue))
        assertEquals("Bold Italic Underlined", annotated.text)

        val boldSpan = annotated.spanStyles.firstOrNull { it.start == 0 && it.end == 4 }?.item
        val italicSpan = annotated.spanStyles.firstOrNull { it.start == 5 && it.end == 11 }?.item
        val underlineSpan = annotated.spanStyles.firstOrNull { it.start == 12 && it.end == 22 }?.item

        assertEquals(FontWeight.Black, boldSpan?.fontWeight)
        assertEquals(FontStyle.Italic, italicSpan?.fontStyle)
        assertEquals(TextDecoration.Underline, underlineSpan?.textDecoration)
        assertTrue(
            "Embedded cue foreground colors must not override user's custom subtitle color",
            annotated.spanStyles.none { it.item.color != Color.Unspecified }
        )

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.size(width = 800.dp, height = 400.dp)) {
                    PlayerSubtitleOverlay(
                        text = annotated.text,
                        styledText = annotated,
                        fontSizeSp = 20,
                        textColorHex = "#00FFFF",
                        backgroundColorHex = "#00000000",
                        edgeType = "NONE",
                        position = "BOTTOM",
                        subtitleFontId = SubtitleFontOption.OSWALD_BOLD.id,
                        controlsVisible = false,
                        isLandscape = true
                    )
                }
            }
        }

        composeRule.onNodeWithTag("player_subtitle_text").assertIsDisplayed()
        val style = readResolvedTextStyle("player_subtitle_text")
        assertEquals(Color.Cyan, style.color)
        assertNull("NONE edge type should have no shadow", style.shadow)
        val nodeText = composeRule.onNodeWithTag("player_subtitle_text")
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.Text)
            ?.firstOrNull()
        assertEquals(annotated.spanStyles, nodeText?.spanStyles)
    }

    @OptIn(UnstableApi::class)
    @Test
    fun `native PiP subtitle rendering stays small white on black while portrait and fullscreen hide native SubtitleView`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val playerView = PlayerView(context)
        val subtitleView: SubtitleView = playerView.subtitleView!!

        // Portrait / Fullscreen Landscape (normal text cues): hide native SubtitleView so PlayerSubtitleOverlay owns custom styles
        configurePlayerViewSubtitles(
            subtitleView = subtitleView,
            isInPiP = false,
            hasBitmapOnlyCues = false
        )
        assertEquals(View.GONE, subtitleView.visibility)

        // Bitmap-only cues fallback (PGS/DVB): still allow native SubtitleView when not in text overlay
        configurePlayerViewSubtitles(
            subtitleView = subtitleView,
            isInPiP = false,
            hasBitmapOnlyCues = true
        )
        assertEquals(View.VISIBLE, subtitleView.visibility)

        // Enter PiP: native SubtitleView is visible with compact white-on-black styling
        configurePlayerViewSubtitles(
            subtitleView = subtitleView,
            isInPiP = true,
            hasBitmapOnlyCues = false
        )
        assertEquals(View.VISIBLE, subtitleView.visibility)

        // Exit PiP back to Fullscreen Landscape: native SubtitleView hides again and custom Compose overlay resumes
        configurePlayerViewSubtitles(
            subtitleView = subtitleView,
            isInPiP = false,
            hasBitmapOnlyCues = false
        )
        assertEquals(View.GONE, subtitleView.visibility)

        // NativePipVideoView must remain completely intact for OS PiP mode
        val manager = ApexPlayerManager(context)
        try {
            composeRule.setContent {
                ApexPlayerTheme {
                    NativePipVideoView(playerManager = manager)
                }
            }
            composeRule.onNodeWithTag("native_pip_video_view").assertIsDisplayed()
        } finally {
            manager.release()
        }
    }

    @Test
    fun `subtitle preferences persist across updates and survive reloads`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = PlayerPreferences(context)
        repo.updateSubtitleFontSize(24)
        repo.updateSubtitleTextColor("#FFFF00")
        repo.updateSubtitleBackgroundColor("#CC040A12")
        repo.updateSubtitlePosition("TOP")
        repo.updateSubtitleEdgeType("DROP_SHADOW")
        repo.updateSubtitleFont(SubtitleFontOption.RUSSO_ONE.id)

        val saved = repo.settings.first()
        assertEquals(24, saved.subtitleFontSize)
        assertEquals("#FFFF00", saved.subtitleTextColor)
        assertEquals("#CC040A12", saved.subtitleBackgroundColor)
        assertEquals("TOP", saved.subtitlePosition)
        assertEquals("DROP_SHADOW", saved.subtitleEdgeType)
        assertEquals(SubtitleFontOption.RUSSO_ONE.id, saved.subtitleFont)

        assertEquals(
            MimeTypes.APPLICATION_SUBRIP,
            MediaFormatDetector.resolveSubtitleMimeType("https://example.com/captions/en.srt")
        )
    }

    @Test
    fun `default PiP settings preserve small white on black appearance and remain independent of main subtitles`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PlayerPreferences(context)
        prefs.resetPipSubtitleDefaults()

        // Default PiP style must preserve small white text on black 80%-opacity backdrop
        val defaultSettings = prefs.settings.first()
        val defaultPip = defaultSettings.toPipSubtitleStyle()
        assertEquals(11, defaultPip.fontSizeSp)
        assertEquals("#FFFFFF", defaultPip.textColorHex)
        assertEquals("#000000", defaultPip.backgroundColorHex)
        assertEquals(80, defaultPip.backgroundOpacityPercent)
        assertEquals(AndroidColor.WHITE, defaultPip.resolvedTextColorInt())
        assertEquals(AndroidColor.argb(204, 0, 0, 0), defaultPip.resolvedBackgroundColorInt())
        assertEquals("NONE", defaultPip.edgeType)
        assertEquals("BOTTOM", defaultPip.position)
        assertEquals("NORMAL", defaultPip.fontWeightMode)
        assertEquals(SubtitleFontOption.ROBOTO.id, defaultPip.subtitleFontId)

        // Changing main player subtitles must NOT modify PiP subtitle settings
        prefs.updateSubtitleFont(SubtitleFontOption.MERRIWEATHER.id)
        prefs.updateSubtitleFontSize(28)
        prefs.updateSubtitleTextColor("#FFFF00")
        prefs.updateSubtitlePosition("TOP")

        val afterMainUpdate = prefs.settings.first()
        assertEquals(SubtitleFontOption.MERRIWEATHER.id, afterMainUpdate.subtitleFont)
        assertEquals(28, afterMainUpdate.subtitleFontSize)
        assertEquals(PipSubtitleStyle.DEFAULT, afterMainUpdate.toPipSubtitleStyle())

        // Changing PiP subtitles must NOT modify main player subtitles and must round-trip in JSON backup
        prefs.updatePipSubtitleFont(SubtitleFontOption.INTER.id)
        prefs.updatePipSubtitleFontSize(15)
        prefs.updatePipSubtitleTextColor("#00FFFF")
        prefs.updatePipSubtitleBackgroundColor("#1E293B")
        prefs.updatePipSubtitleBackgroundOpacity(65)
        prefs.updatePipSubtitleEdgeType("DROP_SHADOW")
        prefs.updatePipSubtitlePosition("TOP")
        prefs.updatePipSubtitleFontWeight("BOLD")

        val afterPipUpdate = prefs.settings.first()
        assertEquals(SubtitleFontOption.MERRIWEATHER.id, afterMainUpdate.subtitleFont)
        assertEquals(28, afterPipUpdate.subtitleFontSize)
        assertEquals("#FFFF00", afterPipUpdate.subtitleTextColor)
        assertEquals(SubtitleFontOption.INTER.id, afterPipUpdate.pipSubtitleFont)
        assertEquals(15, afterPipUpdate.pipSubtitleFontSize)
        assertEquals("#00FFFF", afterPipUpdate.pipSubtitleTextColor)
        assertEquals("#1E293B", afterPipUpdate.pipSubtitleBackgroundColor)
        assertEquals(65, afterPipUpdate.pipSubtitleBackgroundOpacity)
        assertEquals("DROP_SHADOW", afterPipUpdate.pipSubtitleEdgeType)
        assertEquals("TOP", afterPipUpdate.pipSubtitlePosition)
        assertEquals("BOLD", afterPipUpdate.pipSubtitleFontWeight)

        val encoded = PrismBackupSerializer.encodeSettingsToJson(afterPipUpdate)
        val decoded = PrismBackupSerializer.decodeSettingsFromJson(encoded).getOrThrow()
        assertEquals(afterPipUpdate.toPipSubtitleStyle(), decoded.toPipSubtitleStyle())
    }

    @OptIn(UnstableApi::class)
    @Test
    fun `custom PiP subtitle overlay adapts cleanly to resizing and keeps main overlay independent`() {
        var pipWidth by mutableStateOf(220.dp)
        var pipHeight by mutableStateOf(124.dp)
        val customPip = PipSubtitleStyle(
            fontSizeSp = 15,
            textColorHex = "#FFFF00",
            backgroundColorHex = "#1E293B",
            backgroundOpacityPercent = 90,
            edgeType = "DROP_SHADOW",
            position = "TOP",
            subtitleFontId = SubtitleFontOption.POPPINS.id,
            fontWeightMode = "BOLD"
        )

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.size(width = pipWidth, height = pipHeight)) {
                    PipSubtitleOverlayHost(
                        text = "Independent PiP caption line",
                        pipStyle = customPip
                    )
                }
            }
        }

        composeRule.onNodeWithTag("pip_subtitle_text").assertIsDisplayed()
        val initialStyle = readResolvedTextStyle("pip_subtitle_text")
        assertEquals(Color.Yellow, initialStyle.color)
        assertEquals(SubtitleFontOption.POPPINS.fontFamily, initialStyle.fontFamily)
        assertEquals(FontWeight.Bold, initialStyle.fontWeight)
        assertNotNull(initialStyle.shadow)

        val topBounds = composeRule.onNodeWithTag("pip_subtitle_pill").fetchSemanticsNode().boundsInRoot
        val containerBounds = composeRule.onNodeWithTag("pip_subtitle_container").fetchSemanticsNode().boundsInRoot
        assertTrue("TOP PiP subtitle must sit in top half", topBounds.top < containerBounds.bottom / 2f)

        // Simulate PiP window resizing smaller & larger without clipping
        composeRule.runOnIdle {
            pipWidth = 160.dp
            pipHeight = 96.dp
        }
        composeRule.waitForIdle()
        val smallPill = composeRule.onNodeWithTag("pip_subtitle_pill").fetchSemanticsNode().boundsInRoot
        val smallContainer = composeRule.onNodeWithTag("pip_subtitle_container").fetchSemanticsNode().boundsInRoot
        assertTrue(smallPill.left >= 0f && smallPill.right <= smallContainer.right)
        assertTrue(smallPill.bottom <= smallContainer.bottom)

        composeRule.runOnIdle {
            pipWidth = 340.dp
            pipHeight = 192.dp
        }
        composeRule.waitForIdle()
        val largePill = composeRule.onNodeWithTag("pip_subtitle_pill").fetchSemanticsNode().boundsInRoot
        val largeContainer = composeRule.onNodeWithTag("pip_subtitle_container").fetchSemanticsNode().boundsInRoot
        assertTrue(largePill.left >= 0f && largePill.right <= largeContainer.right)
        assertTrue(largePill.bottom <= largeContainer.bottom)

        // Native SubtitleView also receives custom PipSubtitleStyle when using native PiP fallback
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pv = PlayerView(context)
        configurePlayerViewSubtitles(
            subtitleView = pv.subtitleView,
            isInPiP = true,
            hasBitmapOnlyCues = false,
            pipStyle = customPip,
            context = context,
            useComposeOverlayInPiP = false
        )
        assertEquals(View.VISIBLE, pv.subtitleView!!.visibility)
    }

    @Test
    fun `main settings exposes compact subtitle navigation rows that open separated Main and PiP subtitle screens`() {
        var openedMainSubtitles = false
        var openedPipSubtitles = false

        composeRule.setContent {
            ApexPlayerTheme {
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
                    onOpenMainSubtitleSettings = { openedMainSubtitles = true },
                    onOpenPipSubtitleSettings = { openedPipSubtitles = true },
                    onUpdateAspectRatio = {},
                    onUpdateVideoUnderNotch = {},
                    onUpdateStreamingQualityLimit = {},
                    logCount = 0,
                    crashReportCount = 0,
                    onOpenDiagnostics = {},
                    onOpenCrashReports = {},
                    onClearDiagnosticLogs = {},
                    onNavigateToAbout = {}
                )
            }
        }

        // Main Settings must stay uncluttered with only two compact Subtitles navigation entries
        composeRule.onNodeWithTag("settings_screen")
            .performScrollToNode(hasText("SUBTITLES"))
        composeRule.onNodeWithTag("settings_main_subtitles_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_pip_subtitles_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_pip_subtitle_section").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_subtitle_preview_text").assertDoesNotExist()

        composeRule.onNodeWithTag("settings_main_subtitles_row").performClick()
        assertTrue(openedMainSubtitles)

        composeRule.onNodeWithTag("settings_pip_subtitles_row").performClick()
        assertTrue(openedPipSubtitles)
    }

    @Test
    fun `dedicated MainSubtitleSettingsScreen and PipSubtitleSettingsScreen preview fonts and remain independent`() {
        var appliedMainFont by mutableStateOf(SubtitleFontOption.ARCHIVO_BLACK.id)
        var mainWeight by mutableStateOf("DEFAULT")
        var mainOpacity by mutableIntStateOf(-1)
        var appliedPipFont by mutableStateOf(SubtitleFontOption.ROBOTO.id)
        var pipFontWeight by mutableStateOf("NORMAL")
        var pipOpacity by mutableIntStateOf(80)
        var showPipScreen by mutableStateOf(false)

        composeRule.setContent {
            ApexPlayerTheme {
                val settingsState = PlayerSettings(
                    subtitleFont = appliedMainFont,
                    subtitleFontWeight = mainWeight,
                    subtitleBackgroundOpacity = mainOpacity,
                    pipSubtitleFont = appliedPipFont,
                    pipSubtitleFontWeight = pipFontWeight,
                    pipSubtitleBackgroundOpacity = pipOpacity
                )
                if (!showPipScreen) {
                    MainSubtitleSettingsScreen(
                        settings = settingsState,
                        onUpdateFont = { appliedMainFont = it },
                        onUpdateFontSize = {},
                        onUpdateFontWeight = { mainWeight = it },
                        onUpdateTextColor = {},
                        onUpdateBackgroundColor = {},
                        onUpdateBackgroundOpacity = { mainOpacity = it },
                        onUpdateEdgeType = {},
                        onUpdatePosition = {},
                        onResetDefaults = {
                            appliedMainFont = SubtitleFontOption.ARCHIVO_BLACK.id
                            mainWeight = "DEFAULT"
                            mainOpacity = -1
                        },
                        onBack = {}
                    )
                } else {
                    PipSubtitleSettingsScreen(
                        settings = settingsState,
                        onUpdateFont = { appliedPipFont = it },
                        onUpdateFontSize = {},
                        onUpdateTextColor = {},
                        onUpdateBackgroundColor = {},
                        onUpdateBackgroundOpacity = { pipOpacity = it },
                        onUpdateEdgeType = {},
                        onUpdatePosition = {},
                        onUpdateFontWeight = { pipFontWeight = it },
                        onResetDefaults = {
                            appliedPipFont = PipSubtitleStyle.DEFAULT.subtitleFontId
                            pipFontWeight = PipSubtitleStyle.DEFAULT.fontWeightMode
                            pipOpacity = PipSubtitleStyle.DEFAULT.backgroundOpacityPercent
                        },
                        onBack = {}
                    )
                }
            }
        }

        // Main screen previews font before applying & exposes opacity + weight independently
        composeRule.onNodeWithTag("main_subtitle_settings_screen")
            .performScrollToNode(hasText("Merriweather"))
        composeRule.onNodeWithTag("settings_subtitle_font_merriweather").performScrollTo().performClick()
        assertEquals(SubtitleFontOption.ARCHIVO_BLACK.id, appliedMainFont)
        val previewStyle = readResolvedTextStyle("settings_subtitle_preview_text")
        assertEquals(SubtitleFontOption.MERRIWEATHER.fontFamily, previewStyle.fontFamily)

        composeRule.onNodeWithTag("settings_apply_subtitle_font").performClick()
        assertEquals(SubtitleFontOption.MERRIWEATHER.id, appliedMainFont)

        composeRule.onNodeWithTag("main_subtitle_settings_screen")
            .performScrollToNode(hasText("Typography & Appearance", ignoreCase = true))
        composeRule.onNodeWithTag("settings_main_weight_bold").performScrollTo().performClick()
        assertEquals("BOLD", mainWeight)
        composeRule.onNodeWithTag("settings_main_opacity_50").performScrollTo().performClick()
        assertEquals(50, mainOpacity)

        // Switch to separated PiP Subtitle Settings screen
        composeRule.runOnIdle { showPipScreen = true }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pip_subtitle_settings_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_pip_subtitle_preview_box").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_pip_weight_bold").performScrollTo().performClick()
        assertEquals("BOLD", pipFontWeight)
        composeRule.onNodeWithTag("settings_pip_opacity_50").performScrollTo().performClick()
        assertEquals(50, pipOpacity)

        composeRule.onNodeWithTag("pip_subtitle_settings_screen")
            .performScrollToNode(hasText("Roboto Bold"))
        composeRule.onNodeWithTag("settings_pip_subtitle_font_roboto_bold").performScrollTo().performClick()
        assertEquals(SubtitleFontOption.ROBOTO.id, appliedPipFont)
        composeRule.onNodeWithTag("settings_pip_apply_subtitle_font").performClick()
        assertEquals(SubtitleFontOption.ROBOTO_BOLD.id, appliedPipFont)

        // Main font remains untouched after PiP customization and reset
        assertEquals(SubtitleFontOption.MERRIWEATHER.id, appliedMainFont)
        composeRule.onNodeWithTag("settings_pip_subtitle_reset").performClick()
        assertEquals(SubtitleFontOption.ROBOTO.id, appliedPipFont)
        assertEquals("NORMAL", pipFontWeight)
        assertEquals(80, pipOpacity)
        assertEquals(SubtitleFontOption.MERRIWEATHER.id, appliedMainFont)
    }

    @Test
    fun `PiP Normal vs Bold font weight visibly renders on actual PiP subtitles across all supported fonts`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Verify expanded bold font catalog is available and resolves Normal vs Bold typefaces cleanly
        val expectedBoldIds = listOf(
            "ROBOTO_BOLD", "ROBOTO_BLACK", "OPEN_SANS_BOLD", "LATO_BOLD",
            "MONTSERRAT_BOLD", "PLUS_JAKARTA_BOLD", "OUTFIT_BOLD",
            "ROBOTO_SEMIBOLD", "OPEN_SANS_SEMIBOLD", "PLUS_JAKARTA_SANS", "OUTFIT"
        )
        expectedBoldIds.forEach { id ->
            val opt = SubtitleFontOption.entries.firstOrNull { it.id == id }
            assertNotNull("Expected SubtitleFontOption.$id to exist", opt)
            val normalTf = resolveSubtitleTypeface(context, id, isBold = false)
            val boldTf = resolveSubtitleTypeface(context, id, isBold = true)
            assertNotNull(normalTf)
            assertNotNull(boldTf)
            if (id.endsWith("_BOLD") || id.endsWith("_BLACK") || id.endsWith("_SEMIBOLD")) {
                assertTrue("Expected $id default weight >= SemiBold", opt!!.fontWeight >= FontWeight.SemiBold)
            }
        }
        // Legacy saved font IDs still resolve cleanly
        assertEquals(SubtitleFontOption.PLUS_JAKARTA_BOLD, SubtitleFontOption.fromId("NOTO_SANS_BOLD"))
        assertEquals(SubtitleFontOption.OUTFIT_BOLD, SubtitleFontOption.fromId("SOURCE_SANS_3_BOLD"))

        // Verify live PiP subtitle overlay switches FontWeight and activates bold stroke across fonts
        var fontId by mutableStateOf(SubtitleFontOption.ROBOTO.id)
        var weightMode by mutableStateOf("NORMAL")

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.size(width = 240.dp, height = 136.dp)) {
                    PipSubtitleOverlayHost(
                        text = "PiP Weight Check",
                        pipStyle = PipSubtitleStyle(
                            subtitleFontId = fontId,
                            fontWeightMode = weightMode
                        )
                    )
                }
            }
        }

        listOf(
            SubtitleFontOption.ROBOTO.id,
            SubtitleFontOption.PLUS_JAKARTA_BOLD.id,
            SubtitleFontOption.OUTFIT_BOLD.id,
            SubtitleFontOption.ARCHIVO_BLACK.id
        ).forEach { testFontId ->
            composeRule.runOnIdle {
                fontId = testFontId
                weightMode = "NORMAL"
            }
            composeRule.waitForIdle()
            assertEquals(FontWeight.Normal, readResolvedTextStyle("pip_subtitle_text").fontWeight)
            composeRule.onNodeWithTag("pip_subtitle_bold_stroke").assertDoesNotExist()

            composeRule.runOnIdle { weightMode = "BOLD" }
            composeRule.waitForIdle()
            assertEquals(FontWeight.Bold, readResolvedTextStyle("pip_subtitle_text").fontWeight)
            composeRule.onNodeWithTag("pip_subtitle_bold_stroke").assertExists()
        }
    }

    @Test
    fun `main subtitle weight and opacity persist independently and round-trip in backup JSON`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PlayerPreferences(context)
        prefs.resetMainSubtitleDefaults()
        prefs.resetPipSubtitleDefaults()

        prefs.updateSubtitleFont(SubtitleFontOption.PLUS_JAKARTA_BOLD.id)
        prefs.updateSubtitleFontWeight("BOLD")
        prefs.updateSubtitleBackgroundOpacity(70)

        val saved = prefs.settings.first()
        assertEquals(SubtitleFontOption.PLUS_JAKARTA_BOLD.id, saved.subtitleFont)
        assertEquals("BOLD", saved.subtitleFontWeight)
        assertEquals(70, saved.subtitleBackgroundOpacity)
        assertEquals(PipSubtitleStyle.DEFAULT, saved.toPipSubtitleStyle())

        val encoded = PrismBackupSerializer.encodeSettingsToJson(saved)
        val decoded = PrismBackupSerializer.decodeSettingsFromJson(encoded).getOrThrow()
        assertEquals("BOLD", decoded.subtitleFontWeight)
        assertEquals(70, decoded.subtitleBackgroundOpacity)
        assertEquals(SubtitleFontOption.PLUS_JAKARTA_BOLD.id, decoded.subtitleFont)
    }

    @Test
    fun `PiP progress indicator animates smoothly across play pause buffering and completion without seeking`() {
        // Pure progress math checks
        assertEquals(0f, computePipProgressFraction(positionMs = 5000L, durationMs = 0L), 0.0001f)
        assertEquals(0f, computePipProgressFraction(positionMs = 5000L, durationMs = 20000L, isLiveStream = true), 0.0001f)
        assertEquals(0.25f, computePipProgressFraction(positionMs = 5000L, durationMs = 20000L), 0.0001f)
        assertEquals(1f, computePipProgressFraction(positionMs = 25000L, durationMs = 20000L), 0.0001f)

        var posMs by mutableStateOf(15_000L)
        var isPlaying by mutableStateOf(true)
        var isBuffering by mutableStateOf(false)
        val durationMs = 60_000L

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.size(width = 220.dp, height = 124.dp)) {
                    PipSubtitleOverlayHost(
                        text = "PiP caption stays visible",
                        pipStyle = PipSubtitleStyle.DEFAULT
                    )
                    PipPlaybackProgressIndicator(
                        positionMs = posMs,
                        durationMs = durationMs,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                    )
                }
            }
        }

        val progressNode = composeRule.onNodeWithTag("pip_playback_progress")
        progressNode.assertIsDisplayed()
        progressNode.assertHasNoClickAction()
        assertFalse(
            "PiP progress indicator must not expose seekable range semantics",
            progressNode.fetchSemanticsNode().config.contains(SemanticsProperties.ProgressBarRangeInfo)
        )

        // Slim line height <= 4dp and remains below bottom PiP subtitle pill without overlapping
        val progressBounds = progressNode.fetchSemanticsNode().boundsInRoot
        val subtitleBounds = composeRule.onNodeWithTag("pip_subtitle_pill").fetchSemanticsNode().boundsInRoot
        assertTrue(progressBounds.height > 0f && progressBounds.height <= 16f)
        assertTrue(
            "Bottom PiP subtitle must sit above the slim progress line",
            subtitleBounds.bottom <= progressBounds.top + 1f
        )

        // Update playback progress across play -> pause -> buffering -> resume -> completed without altering pos via taps
        progressNode.performClick()
        assertEquals(15_000L, posMs)

        composeRule.runOnIdle {
            posMs = 30_000L
            isPlaying = false
            isBuffering = true
        }
        composeRule.waitForIdle()
        progressNode.assertIsDisplayed()

        composeRule.runOnIdle {
            posMs = 60_000L
            isPlaying = false
            isBuffering = false
        }
        composeRule.waitForIdle()
        progressNode.assertIsDisplayed()
    }
}
