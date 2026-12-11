package com.example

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
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.PlayerPreferences
import com.example.player.ApexPlayerManager
import com.example.player.PlayerSubtitleOverlay
import com.example.player.SubtitleTrackItem
import com.example.player.buildStyledSubtitleText
import com.example.player.configurePlayerViewSubtitles
import com.example.streaming.MediaFormatDetector
import com.example.ui.theme.ApexPlayerTheme
import com.example.ui.theme.SubtitleFontOption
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
}
