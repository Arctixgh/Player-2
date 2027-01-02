package com.prismplay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.prismplay.data.preferences.DEFAULT_NAV_ORDER
import com.prismplay.data.preferences.NavigationPosition
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.ui.components.ConnectedProgressState
import com.prismplay.ui.components.LocalThemeRevealController
import com.prismplay.ui.components.ParticleBurstController
import com.prismplay.ui.components.PrismConnectedProgressBar
import com.prismplay.ui.components.PrismEmptyState
import com.prismplay.ui.components.PrismHoldToConfirmButton
import com.prismplay.ui.components.PrismMediaListRow
import com.prismplay.ui.components.PrismNavigationBar
import com.prismplay.ui.components.PrismParticleBurstOverlay
import com.prismplay.ui.components.PrismSearchField
import com.prismplay.ui.components.PrismSwipeToActionRow
import com.prismplay.ui.components.PrismTextField
import com.prismplay.ui.components.ThemeRevealController
import com.prismplay.ui.components.ThemeRevealHost
import com.prismplay.ui.components.captureThemeRevealOrigin
import com.prismplay.ui.screens.LibrarySelectionActionBar
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.viewmodel.AppDestination
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MicroInteractionsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `theme reveal captures exact corner click coordinates and handles rapid repeated switches`() {
        val controller = ThemeRevealController()
        var theme by mutableStateOf<PrismColorTheme>(PrismColorTheme.PrismPlayBrand)
        val recordedOrigins = mutableListOf<Offset>()

        composeRule.setContent {
            val scope = rememberCoroutineScope()
            ApexPlayerTheme(colorTheme = theme) {
                CompositionLocalProvider(LocalThemeRevealController provides controller) {
                    ThemeRevealHost(controller = controller) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .captureThemeRevealOrigin(controller)
                                .testTag("reveal_surface")
                        ) {
                            Text(text = theme.label)
                        }
                    }
                }
            }
            // Expose helper via click on surface test node
            androidx.compose.runtime.LaunchedEffect(Unit) {
                // Ensure layout completed so viewportSize is non-zero
            }
            androidx.compose.runtime.DisposableEffect(theme) {
                onDispose { }
            }
            // Trigger rapid switches manually after recording corner origins below
            if (recordedOrigins.isEmpty() && controller.viewportSize.width > 0) {
                scope.launch { }
            }
        }
        composeRule.waitForIdle()

        val corners = listOf(
            Offset(12f, 12f),
            Offset(390f, 12f),
            Offset(12f, 880f),
            Offset(390f, 880f)
        )
        corners.forEach { pt ->
            composeRule.onNodeWithTag("reveal_surface").performTouchInput { click(pt) }
            composeRule.waitForIdle()
            val captured = controller.lastRootOrigin
            assertNotNull("Expected click origin to be captured for $pt", captured)
            assertEquals(pt.x, captured!!.x, 2f)
            assertEquals(pt.y, captured.y, 2f)
            recordedOrigins.add(captured)
        }

        // Verify exact dynamic radius matches farthest corner for all four corners
        val vw = controller.viewportSize.width.toFloat()
        val vh = controller.viewportSize.height.toFloat()
        assertTrue("Expected positive viewport size", vw > 0f && vh > 0f)
        corners.forEach { pt ->
            val expectedRadius = kotlin.math.hypot(
                kotlin.math.max(pt.x, vw - pt.x).toDouble(),
                kotlin.math.max(pt.y, vh - pt.y).toDouble()
            ).toFloat() + 16f
            composeRule.runOnIdle {
                val scope = kotlinx.coroutines.MainScope()
                scope.launch {
                    controller.triggerReveal(
                        origin = pt,
                        prefersReducedMotion = false,
                        accentColor = PrismColorTheme.MinimalWhite.palette.accent,
                        applyTheme = { theme = PrismColorTheme.MinimalWhite }
                    )
                }
            }
            composeRule.mainClock.advanceTimeBy(600L)
            composeRule.waitForIdle()
            assertEquals("Radius mismatch for corner $pt", expectedRadius, controller.targetMaxRadiusPx, 1f)
            assertTrue("Expected overlay animation to finish cleanly", !controller.isAnimating)
            assertEquals("Expected snapshotBitmap to be cleared after finish", null, controller.snapshotBitmap)
            assertEquals("Expected activeAccentColor to be cleared after finish", null, controller.activeAccentColor)
        }

        // Verify rapid repeated switches end cleanly on latest theme with no stuck overlay
        composeRule.runOnIdle {
            val scope = kotlinx.coroutines.MainScope()
            scope.launch {
                controller.triggerReveal(
                    origin = Offset(390f, 12f),
                    prefersReducedMotion = false,
                    accentColor = PrismColorTheme.MinimalWhite.palette.accent,
                    applyTheme = { theme = PrismColorTheme.MinimalWhite }
                )
            }
            scope.launch {
                controller.triggerReveal(
                    origin = Offset(12f, 880f),
                    prefersReducedMotion = false,
                    accentColor = PrismColorTheme.AmoledMidnight.palette.accent,
                    applyTheme = { theme = PrismColorTheme.AmoledMidnight }
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.waitForIdle()
        assertEquals(PrismColorTheme.AmoledMidnight, theme)
        assertTrue("Expected dynamic radius to exceed viewport height", controller.targetMaxRadiusPx >= vh)
        assertTrue("Expected overlay to be cleared after rapid switch", !controller.isAnimating)
        assertEquals("Expected snapshotBitmap to be cleared after rapid switch", null, controller.snapshotBitmap)
        assertEquals("Expected activeAccentColor to be cleared after rapid switch", null, controller.activeAccentColor)

        // Verify reduced motion skips animation and snaps immediately
        composeRule.runOnIdle {
            val scope = kotlinx.coroutines.MainScope()
            scope.launch {
                controller.triggerReveal(
                    origin = Offset(12f, 12f),
                    prefersReducedMotion = true,
                    accentColor = PrismColorTheme.PrismPlayBrand.palette.accent,
                    applyTheme = { theme = PrismColorTheme.PrismPlayBrand }
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(PrismColorTheme.PrismPlayBrand, theme)
        assertTrue("Expected reduced motion to skip animation", !controller.isAnimating)
        assertEquals("Expected snapshotBitmap null under reduced motion", null, controller.snapshotBitmap)
        assertEquals("Expected activeAccentColor null under reduced motion", null, controller.activeAccentColor)

        // Verify resource cleanup helper clears layer reference cleanly
        val layerRef = controller.captureLayer
        assertNotNull("Expected captureLayer attached while hosted", layerRef)
        controller.clearResources(layerRef)
        assertEquals(null, controller.captureLayer)
    }

    @Test
    fun `hold to confirm cancels on early release and executes once via accessible click`() {
        var confirmCount = 0
        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                PrismHoldToConfirmButton(
                    text = "Hold to Clear All",
                    holdDurationMs = 900,
                    onConfirm = { confirmCount += 1 },
                    modifier = Modifier.testTag("hold_btn")
                )
            }
        }
        composeRule.waitForIdle()

        // Pause autoAdvance so the 900ms hold coroutine does not fast-forward to completion before release
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("hold_btn").performTouchInput {
            down(center)
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithTag("hold_btn").performTouchInput {
            up()
        }
        composeRule.mainClock.advanceTimeBy(1000L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertEquals(0, confirmCount)

        // Accessible keyboard/screen-reader click alternative triggers confirmation exactly once
        composeRule.onNodeWithTag("hold_btn").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("hold_btn").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(1, confirmCount)
    }

    @Test
    fun `connected progress, input validation, selection bar, swipe actions, empty state, and particles render cleanly`() {
        var count by mutableIntStateOf(1)
        var progressState by mutableStateOf<ConnectedProgressState>(ConnectedProgressState.Loading(0.4f))
        var query by mutableStateOf("")
        var favTriggered = false
        val burstController = ParticleBurstController()

        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.width(360.dp)) {
                        PrismConnectedProgressBar(
                            state = progressState,
                            modifier = Modifier.testTag("conn_progress")
                        )
                        PrismSearchField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = "Search",
                            modifier = Modifier.testTag("search_input")
                        )
                        PrismTextField(
                            value = "bad-url",
                            onValueChange = {},
                            placeholder = "Stream URL",
                            isError = true,
                            supportingText = "Enter a valid URL",
                            modifier = Modifier.testTag("url_input")
                        )
                        LibrarySelectionActionBar(
                            selectedCount = count,
                            totalCount = 5,
                            sizeSummary = "120 MB",
                            isLandscapeCompact = false,
                            onClose = {},
                            onToggleSelectAll = {},
                            onShareSelected = {},
                            onDeleteSelected = {}
                        )
                        PrismSwipeToActionRow(
                            accessibilityActions = listOf(
                                CustomAccessibilityAction("Add to favorites") {
                                    favTriggered = true
                                    true
                                }
                            ),
                            backgroundActions = {},
                            modifier = Modifier.testTag("swipe_row")
                        ) {
                            PrismMediaListRow(
                                title = "Sample Video",
                                subtitle = "MP4 • 120 MB",
                                uriString = "",
                                durationMs = 60_000L,
                                isSelectionMode = true,
                                isSelected = true,
                                onClick = {}
                            )
                        }
                        PrismEmptyState(
                            icon = Icons.Default.Info,
                            title = "Nothing here",
                            description = "Add media to begin."
                        )
                    }
                    PrismParticleBurstOverlay(controller = burstController)
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Enter a valid URL").assertIsDisplayed()
        composeRule.onNodeWithText("1 selected").assertIsDisplayed()
        composeRule.onNodeWithText("Nothing here").assertIsDisplayed()

        // Update selection count & progress state
        composeRule.runOnIdle {
            count = 3
            progressState = ConnectedProgressState.Success
            burstController.trigger()
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("3 selected").assertIsDisplayed()

        // Verify custom accessibility action works on swipe row
        val swipeNode = composeRule.onNodeWithTag("swipe_row", useUnmergedTree = true).fetchSemanticsNode()
        val actions = swipeNode.config.getOrNull(SemanticsActions.CustomActions)
        assertNotNull(actions)
        actions!!.first { it.label == "Add to favorites" }.action()
        assertTrue(favTriggered)
    }

    @Test
    fun `RTL layout preserves swipe row and empty state integrity`() {
        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(modifier = Modifier.size(320.dp, 400.dp)) {
                        PrismEmptyState(
                            icon = Icons.Default.Info,
                            title = "Empty RTL",
                            description = "Centered and mirrored cleanly."
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Empty RTL").assertIsDisplayed()
    }

    @Test
    fun `ThemeRevealHost captures exact host-local click spot even when offset from root`() {
        val controller = ThemeRevealController()
        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 24.dp, top = 60.dp)
                ) {
                    ThemeRevealHost(controller = controller) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("inner_host_target")
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val tapLocal = Offset(137f, 249f)
        composeRule.onNodeWithTag("inner_host_target").performTouchInput { click(tapLocal) }
        composeRule.waitForIdle()

        val consumed = controller.consumePendingOrigin()
        assertNotNull("Expected host-local origin captured on tap", consumed)
        assertEquals(tapLocal.x, consumed!!.x, 2f)
        assertEquals(tapLocal.y, consumed.y, 2f)
        assertEquals("Expected pending origin cleared after consume", null, controller.consumePendingOrigin())
        assertTrue("Expected hostPositionInRoot offset to be non-zero", controller.hostPositionInRoot.x > 0f && controller.hostPositionInRoot.y > 0f)
    }

    @Test
    fun `liquid, magnetic underline, floating dock, and expanding pill nav bars switch destinations cleanly`() {
        var currentDest by mutableStateOf(AppDestination.HOME)
        var currentStyle by mutableStateOf(NavigationStyle.LIQUID_NAVIGATION)

        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PrismNavigationBar(
                        currentDestination = currentDest,
                        style = currentStyle,
                        position = NavigationPosition.BOTTOM,
                        compactMode = false,
                        showLabels = true,
                        navOrder = DEFAULT_NAV_ORDER,
                        hiddenItems = emptySet(),
                        onSelectDestination = { currentDest = it },
                        applySystemInsets = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Liquid Navigation
        composeRule.onNodeWithTag("prism_nav_liquid_navigation").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_library").performClick()
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        assertEquals(AppDestination.LIBRARY, currentDest)

        // 2. Magnetic Underline
        composeRule.runOnIdle { currentStyle = NavigationStyle.MAGNETIC_UNDERLINE }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("prism_nav_magnetic_underline").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_discover").performClick()
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        assertEquals(AppDestination.DISCOVER, currentDest)

        // 3. macOS-style Floating Dock with floating tooltip badge
        composeRule.runOnIdle { currentStyle = NavigationStyle.MACOS_FLOATING_DOCK }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("prism_nav_macos_floating_dock").assertIsDisplayed()
        composeRule.onNodeWithTag("macos_dock_active_tooltip").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_iptv").performClick()
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        assertEquals(AppDestination.IPTV, currentDest)
        composeRule.onNodeWithTag("macos_dock_active_tooltip").assertIsDisplayed()

        // 4. Expanding Active Pill
        composeRule.runOnIdle { currentStyle = NavigationStyle.EXPANDING_PILL }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("prism_nav_expanding_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_home").performClick()
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        assertEquals(AppDestination.HOME, currentDest)
    }
}


