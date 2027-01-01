package com.prismplay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.player.PlayerGuideSheet
import com.prismplay.player.PlayerUiState
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.screens.CloudSyncHubScreen
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.theme.PrismColorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h2400dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UxPolishAndBackupHubRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun collectAll(node: SemanticsNode, out: MutableList<SemanticsNode>) {
        out.add(node)
        node.children.forEach { collectAll(it, out) }
    }

    @Test
    fun `PrismTopBar removes phantom 12dp gap when actions empty in LTR and RTL`() {
        var expectedWidthPx = 0f
        var emptyBarTitleWidthPx = 0f
        var conditionalEmptyTitleWidthPx = 0f
        var rtlEmptyTitleRightToLeftDistPx = 0f
        var withActionTitleWidthPx = 0f
        var gapPx = 0f

        composeRule.setContent {
            val density = LocalDensity.current
            gapPx = with(density) { 12.dp.toPx() }
            expectedWidthPx = with(density) { (320.dp - 32.dp).toPx() }
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                androidx.compose.foundation.layout.Column {
                    Box(modifier = Modifier.width(320.dp).testTag("bar_empty")) {
                        PrismTopBar(
                            title = "No Actions Header",
                            applyStatusBarPadding = false,
                            horizontalPadding = 16.dp
                        )
                    }
                    Box(modifier = Modifier.width(320.dp).testTag("bar_conditional_empty")) {
                        val show = false
                        PrismTopBar(
                            title = "Conditional Empty",
                            applyStatusBarPadding = false,
                            horizontalPadding = 16.dp,
                            actions = {
                                if (show) {
                                    PrismIconButton(
                                        icon = Icons.Default.Add,
                                        contentDescription = "Add",
                                        onClick = {}
                                    )
                                }
                            }
                        )
                    }
                    Box(modifier = Modifier.width(320.dp).testTag("bar_with_action")) {
                        PrismTopBar(
                            title = "With Action",
                            applyStatusBarPadding = false,
                            horizontalPadding = 16.dp,
                            actions = {
                                PrismIconButton(
                                    icon = Icons.Default.Add,
                                    contentDescription = "Add",
                                    onClick = {}
                                )
                            }
                        )
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Box(modifier = Modifier.width(320.dp).testTag("bar_rtl_empty")) {
                            PrismTopBar(
                                title = "RTL Empty Header",
                                applyStatusBarPadding = false,
                                horizontalPadding = 16.dp,
                                leading = {
                                    PrismIconButton(
                                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        onClick = {}
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        fun findTitleNode(tag: String, title: String): SemanticsNode {
            val root = composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
            val all = mutableListOf<SemanticsNode>()
            collectAll(root, all)
            return all.first {
                it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { t -> t.text } == title
            }
        }

        fun titleMaxWidthPx(tag: String, title: String): Int {
            val node = findTitleNode(tag, title)
            val list = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(list)
            return list.first().layoutInput.constraints.maxWidth
        }

        val emptyMaxW = titleMaxWidthPx("bar_empty", "No Actions Header")
        assertEquals(expectedWidthPx, emptyMaxW.toFloat(), 2f)

        val condMaxW = titleMaxWidthPx("bar_conditional_empty", "Conditional Empty")
        assertEquals(expectedWidthPx, condMaxW.toFloat(), 2f)

        val actionMaxW = titleMaxWidthPx("bar_with_action", "With Action")
        assertTrue(
            "Title with action ($actionMaxW) should be meaningfully narrower than empty bar ($emptyMaxW)",
            actionMaxW + gapPx < emptyMaxW
        )

        val rtlRoot = composeRule.onNodeWithTag("bar_rtl_empty", useUnmergedTree = true).fetchSemanticsNode()
        val rtlNode = findTitleNode("bar_rtl_empty", "RTL Empty Header")
        val rtlMaxW = titleMaxWidthPx("bar_rtl_empty", "RTL Empty Header")
        val expectedRtlMaxW = with(composeRule.density) { (320.dp - 32.dp - 48.dp - 12.dp).toPx() }
        assertEquals(expectedRtlMaxW, rtlMaxW.toFloat(), 2f)
        val expectedOuterPadPx = with(composeRule.density) { 16.dp.toPx() }
        assertEquals(expectedOuterPadPx, rtlNode.boundsInRoot.left - rtlRoot.boundsInRoot.left, 2f)
    }

    @Test
    fun `PlayerGuideSheet wraps audit badges and category chips cleanly at 320dp`() {
        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                Box(modifier = Modifier.width(320.dp).testTag("guide_host")) {
                    PlayerGuideSheet(
                        playerState = PlayerUiState(),
                        settings = PlayerSettings(),
                        onPlayWalkthrough = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val categoryRow = composeRule.onNodeWithTag("guide_category_filter_row", useUnmergedTree = true)
            .fetchSemanticsNode()
        val rowBounds = categoryRow.boundsInRoot
        val chipNodes = mutableListOf<SemanticsNode>()
        collectAll(categoryRow, chipNodes)
        val labeledChips = chipNodes.filter {
            it.config.getOrNull(SemanticsProperties.Text) != null
        }
        assertTrue("Expected category chips inside FlowRow", labeledChips.size >= 4)
        labeledChips.forEach { chip ->
            val bounds = chip.boundsInRoot
            assertTrue(
                "Chip bounds $bounds exceed FlowRow bounds $rowBounds",
                bounds.left >= rowBounds.left - 1f && bounds.right <= rowBounds.right + 1f
            )
            val layoutList = mutableListOf<TextLayoutResult>()
            chip.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layoutList)
            val layout = layoutList.firstOrNull()
            if (layout != null) {
                val lastLine = layout.lineCount - 1
                assertFalse(
                    "Chip text '${chip.config.getOrNull(SemanticsProperties.Text)}' ellipsized",
                    (0..lastLine).any { layout.isLineEllipsized(it) }
                )
            }
        }
    }

    @Test
    fun `CloudSyncHubScreen stacks buttons at 320dp and shows honest local empty-M3U notice`() {
        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                Box(modifier = Modifier.width(320.dp)) {
                    CloudSyncHubScreen(
                        onBack = {},
                        remoteM3uPlaylistCount = 0
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Local Backup & Restore").assertIsDisplayed()
        composeRule.onNodeWithText("LOCAL ONLY").assertIsDisplayed()

        val exportBounds = composeRule.onNodeWithTag("cloud_backup_button").fetchSemanticsNode().boundsInRoot
        val importBounds = composeRule.onNodeWithTag("cloud_restore_button").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected Export and Import buttons to stack vertically at 320dp (export=$exportBounds import=$importBounds)",
            exportBounds.bottom <= importBounds.top + 2f
        )

        composeRule.onNodeWithTag("backup_export_m3u_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ERROR").assertIsDisplayed()
    }
}
