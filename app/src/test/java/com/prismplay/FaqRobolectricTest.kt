package com.prismplay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.prismplay.ui.screens.FaqCategoryId
import com.prismplay.ui.screens.FaqContentRepository
import com.prismplay.ui.screens.FaqScreen
import com.prismplay.ui.screens.FaqSearchEngine
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.theme.LocalPrefersReducedMotion
import com.prismplay.ui.theme.PrismColorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FaqRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `faq repository contains all 10 categories and 61 verified unique entries`() {
        val categories = FaqContentRepository.categories
        assertEquals(FaqCategoryId.entries.size, categories.size)
        assertEquals(10, categories.size)

        val allItems = categories.flatMap { it.items }
        assertEquals(61, allItems.size)
        assertEquals(allItems.size, allItems.map { it.id }.toSet().size)
        allItems.forEach { item ->
            assertTrue("Question blank for ${item.id}", item.question.isNotBlank())
            assertTrue("Answer blank for ${item.id}", item.answerParagraphs.isNotEmpty())
        }
    }

    @Test
    fun `faq search matches questions answers bullets and keywords case-insensitively`() {
        val categories = FaqContentRepository.categories

        val byQuestion = FaqSearchEngine.filterCategories(categories, "WHAT IS IPTV")
        assertTrue(byQuestion.any { it.id == FaqCategoryId.IPTV })

        val byBullet = FaqSearchEngine.filterCategories(categories, "widevine")
        assertTrue(byBullet.flatMap { it.items }.any { it.id == "os_drm" })

        val byAnswer = FaqSearchEngine.filterCategories(categories, "animator duration scale")
        assertTrue(byAnswer.flatMap { it.items }.any { it.id == "app_reduced_motion" })

        val byCategory = FaqSearchEngine.filterCategories(categories, "Privacy and Security")
        assertEquals(1, byCategory.size)
        assertEquals(FaqCategoryId.PRIVACY_SECURITY, byCategory.first().id)

        val unmatched = FaqSearchEngine.filterCategories(categories, "zzzz_no_such_faq_term_999")
        assertTrue(unmatched.isEmpty())
    }

    @Test
    fun `faq screen expands multiple questions filters search shows empty state and supports back`() {
        var backClicked = false
        var diagnosticsShared = false
        var repoOpened = false

        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                CompositionLocalProvider(LocalPrefersReducedMotion provides true) {
                    FaqScreen(
                        onBack = { backClicked = true },
                        onShareDiagnostics = { diagnosticsShared = true },
                        onOpenRepository = { repoOpened = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Header and subtitle visible
        composeRule.onNodeWithText("Frequently Asked Questions").assertIsDisplayed()
        composeRule.onNodeWithText("Find answers, explore features and solve common problems.")
            .assertIsDisplayed()

        // Expand two questions simultaneously
        composeRule.onNodeWithTag("faq_question_gs_what_is_prismplay").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("faq_answer_gs_what_is_prismplay").assertIsDisplayed()

        composeRule.onNodeWithTag("faq_question_gs_require_account").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("faq_answer_gs_require_account").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("faq_answer_gs_what_is_prismplay").assertExists()

        // Collapse first question while second remains expanded
        composeRule.onNodeWithTag("faq_question_gs_what_is_prismplay").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("faq_answer_gs_what_is_prismplay").assertDoesNotExist()
        composeRule.onNodeWithTag("faq_answer_gs_require_account").performScrollTo().assertIsDisplayed()

        // Search filters answers
        composeRule.onNodeWithTag("faq_list").performScrollToNode(hasTestTag("faq_header"))
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("widevine")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("faq_search_count").assertIsDisplayed()
        composeRule.onNodeWithTag("faq_question_os_drm").assertIsDisplayed()

        // Clear search using inline action
        composeRule.onNodeWithTag("faq_search_clear_action").performClick()
        composeRule.waitForIdle()

        // Unmatched query displays empty state with Clear Search action
        composeRule.onNode(hasSetTextAction()).performTextInput("no_matching_xyz_query")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("faq_empty_state").assertIsDisplayed()

        composeRule.onNodeWithText("Clear Search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("faq_category_getting_started").assertIsDisplayed()

        // Scroll to bottom support footer and trigger real actions
        composeRule.onNodeWithTag("faq_list").performScrollToNode(
            hasTestTag("faq_support_card")
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("faq_share_diagnostics_button").performClick()
        composeRule.onNodeWithTag("faq_open_github_button").performClick()
        assertTrue(diagnosticsShared)
        assertTrue(repoOpened)

        // Back button triggers callback
        composeRule.onNodeWithTag("faq_list").performScrollToNode(
            hasTestTag("faq_header")
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("faq_back_button").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun `faq screen renders cleanly in light theme and RTL layout`() {
        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.MinimalWhite) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalPrefersReducedMotion provides true
                ) {
                    FaqScreen(onBack = {})
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("faq_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Frequently Asked Questions").assertIsDisplayed()
        composeRule.onNodeWithTag("faq_category_getting_started").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(sdk = [36], qualifiers = "w320dp-h800dp")
    fun `faq header buttons and search clear fit cleanly across 320dp phone width`() {
        assertFaqResponsiveLayout(screenWidthDp = 320, expectStackedButtons = true)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(sdk = [36], qualifiers = "w360dp-h800dp")
    fun `faq header buttons and search clear fit cleanly across 360dp phone width`() {
        assertFaqResponsiveLayout(screenWidthDp = 360, expectStackedButtons = true)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(sdk = [36], qualifiers = "w393dp-h800dp")
    fun `faq header buttons and search clear fit cleanly across 393dp phone width`() {
        assertFaqResponsiveLayout(screenWidthDp = 393, expectStackedButtons = true)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(sdk = [36], qualifiers = "w412dp-h800dp")
    fun `faq header buttons and search clear fit cleanly across 412dp phone width`() {
        assertFaqResponsiveLayout(screenWidthDp = 412, expectStackedButtons = true)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(sdk = [36], qualifiers = "w600dp-h800dp")
    fun `faq support buttons render side by side on wide tablet width`() {
        assertFaqResponsiveLayout(screenWidthDp = 600, expectStackedButtons = false)
    }

    private fun assertFaqResponsiveLayout(screenWidthDp: Int, expectStackedButtons: Boolean) {
        var diagnosticsShared = false
        var repoOpened = false

        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                CompositionLocalProvider(LocalPrefersReducedMotion provides true) {
                    Box(
                        modifier = Modifier
                            .width(screenWidthDp.dp)
                            .fillMaxHeight()
                    ) {
                        FaqScreen(
                            onBack = {},
                            onShareDiagnostics = { diagnosticsShared = true },
                            onOpenRepository = { repoOpened = true }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Verify top-bar title & subtitle are displayed without overflow
        val titleNode = composeRule.onNodeWithText("Frequently Asked Questions")
        titleNode.assertIsDisplayed()
        val titleResults = mutableListOf<TextLayoutResult>()
        val titleActionOk = titleNode.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(titleResults) ?: false
        val titleLayout = requireNotNull(titleResults.firstOrNull()) {
            "Missing title TextLayoutResult at ${screenWidthDp}dp (ok=$titleActionOk)"
        }
        assertTextFitsWithoutTruncation(
            layout = titleLayout,
            label = "Title",
            screenWidthDp = screenWidthDp,
            maxAllowedLines = 2
        )

        val subtitleNode = composeRule.onNodeWithText("Find answers, explore features and solve common problems.")
        subtitleNode.assertIsDisplayed()
        val subtitleResults = mutableListOf<TextLayoutResult>()
        val subtitleActionOk = subtitleNode.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(subtitleResults) ?: false
        val subtitleLayout = requireNotNull(subtitleResults.firstOrNull()) {
            "Missing subtitle TextLayoutResult at ${screenWidthDp}dp (ok=$subtitleActionOk)"
        }
        assertTextFitsWithoutTruncation(
            layout = subtitleLayout,
            label = "Subtitle",
            screenWidthDp = screenWidthDp,
            maxAllowedLines = 2
        )

        // 2. Verify search clear button meets 48x48dp touch target and clears query
        composeRule.onNode(hasSetTextAction()).performTextInput("widevine")
        composeRule.waitForIdle()
        val clearNode = composeRule.onNode(hasContentDescription("Clear search"), useUnmergedTree = false)
        clearNode.assertIsDisplayed()
        val clearBounds = clearNode.getBoundsInRoot()
        assertTrue(
            "Clear button width ${clearBounds.width} < 48.dp at ${screenWidthDp}dp",
            clearBounds.width >= 48.dp - 0.5.dp
        )
        assertTrue(
            "Clear button height ${clearBounds.height} < 48.dp at ${screenWidthDp}dp",
            clearBounds.height >= 48.dp - 0.5.dp
        )
        composeRule.onNodeWithContentDescription("Clear search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("faq_search_count").assertDoesNotExist()

        // 3. Verify support buttons layout (stacked on phones, side-by-side on wider layouts) and >= 48dp height
        composeRule.onNodeWithTag("faq_list").performScrollToNode(hasTestTag("faq_support_card"))
        composeRule.waitForIdle()
        val shareBounds = composeRule.onNodeWithTag("faq_share_diagnostics_button").getUnclippedBoundsInRoot()
        val githubBounds = composeRule.onNodeWithTag("faq_open_github_button").getUnclippedBoundsInRoot()
        assertTrue(
            "Share Diagnostics height ${shareBounds.height} < 48.dp at ${screenWidthDp}dp",
            shareBounds.height >= 48.dp - 0.5.dp
        )
        assertTrue(
            "Open GitHub height ${githubBounds.height} < 48.dp at ${screenWidthDp}dp",
            githubBounds.height >= 48.dp - 0.5.dp
        )
        if (expectStackedButtons) {
            assertTrue(
                "Expected stacked buttons at ${screenWidthDp}dp (share.bottom=${shareBounds.bottom}, github.top=${githubBounds.top})",
                githubBounds.top >= shareBounds.bottom - 1.dp
            )
        } else {
            val topDiff = kotlin.math.abs((githubBounds.top - shareBounds.top).value)
            assertTrue(
                "Expected side-by-side buttons at ${screenWidthDp}dp (topDiff=${topDiff}dp)",
                topDiff < 2f
            )
        }

        // Verify labels fit and actions fire
        composeRule.onNodeWithTag("faq_share_diagnostics_button").performClick()
        composeRule.onNodeWithTag("faq_open_github_button").performClick()
        assertTrue(diagnosticsShared)
        assertTrue(repoOpened)
    }

    private fun assertTextFitsWithoutTruncation(
        layout: TextLayoutResult,
        label: String,
        screenWidthDp: Int,
        maxAllowedLines: Int
    ) {
        val lastLine = layout.lineCount - 1
        assertTrue(
            "$label exceeded $maxAllowedLines lines at ${screenWidthDp}dp (lines=${layout.lineCount})",
            layout.lineCount in 1..maxAllowedLines && !layout.multiParagraph.didExceedMaxLines
        )
        assertTrue(
            "$label overflowed vertically at ${screenWidthDp}dp (size=${layout.size})",
            !layout.didOverflowHeight
        )
        for (line in 0..lastLine) {
            assertTrue(
                "$label ellipsized on line $line at ${screenWidthDp}dp",
                !layout.isLineEllipsized(line)
            )
            val lineWidth = layout.getLineRight(line) - layout.getLineLeft(line)
            assertTrue(
                "$label line $line width $lineWidth exceeded layout width ${layout.size.width} at ${screenWidthDp}dp",
                lineWidth <= layout.size.width + 0.5f
            )
        }
        assertEquals(
            "$label truncated text at ${screenWidthDp}dp (lineEnd=${layout.getLineEnd(lastLine)}, len=${layout.layoutInput.text.length})",
            layout.layoutInput.text.length,
            layout.getLineEnd(lastLine)
        )
        assertTrue(
            "$label width ${layout.size.width} exceeded max constraint ${layout.layoutInput.constraints.maxWidth} at ${screenWidthDp}dp",
            layout.size.width <= layout.layoutInput.constraints.maxWidth
        )
    }
}
