package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import com.example.ui.screens.FaqCategoryId
import com.example.ui.screens.FaqContentRepository
import com.example.ui.screens.FaqScreen
import com.example.ui.screens.FaqSearchEngine
import com.example.ui.theme.ApexPlayerTheme
import com.example.ui.theme.LocalPrefersReducedMotion
import com.example.ui.theme.PrismColorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
}
