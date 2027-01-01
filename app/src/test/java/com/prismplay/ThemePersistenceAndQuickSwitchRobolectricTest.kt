package com.prismplay

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.backup.PrismBackupSerializer
import com.prismplay.data.preferences.PlayerPreferences
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.ui.components.PrismSplashOverlay
import com.prismplay.ui.screens.ColorThemeScreen
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.theme.ThemeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class ThemePersistenceAndQuickSwitchRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `theme and visual style lookup trims whitespace handles legacy aliases and rejects invalid ids`() {
        val ids = PrismColorTheme.all.map { it.id.uppercase() }
        assertEquals("Theme IDs must be unique", ids.size, ids.toSet().size)

        PrismColorTheme.all.forEach { theme ->
            assertTrue("Theme ID must not be blank", theme.id.isNotBlank())
            assertEquals(theme, PrismColorTheme.fromIdOrNull("  ${theme.id}  "))
            assertEquals(theme, PrismColorTheme.fromIdOrNull(theme.id.lowercase()))
        }

        assertEquals(PrismColorTheme.ClassicDark, PrismColorTheme.fromIdOrNull("  dark "))
        assertEquals(PrismColorTheme.MinimalWhite, PrismColorTheme.fromIdOrNull("MINIMAL_LIGHT"))
        assertEquals(PrismColorTheme.Nord, PrismColorTheme.fromIdOrNull("  nord\t"))
        assertNull(PrismColorTheme.fromIdOrNull(null))
        assertNull(PrismColorTheme.fromIdOrNull("   "))
        assertNull(PrismColorTheme.fromIdOrNull("totally_unknown_theme_xyz"))
        assertEquals(PrismColorTheme.default, PrismColorTheme.fromId("totally_unknown_theme_xyz"))

        assertEquals(PrismVisualStyle.GLASSY, PrismVisualStyle.fromIdOrNull("  glassy "))
        assertEquals(PrismVisualStyle.NEO_BRUTALISM, PrismVisualStyle.fromIdOrNull("NEO_BRUTALISM"))
        assertNull(PrismVisualStyle.fromIdOrNull(null))
        assertNull(PrismVisualStyle.fromIdOrNull("  "))
        assertNull(PrismVisualStyle.fromIdOrNull("cyberpunk_3000"))
        assertEquals(PrismVisualStyle.default, PrismVisualStyle.fromId("cyberpunk_3000"))
    }

    @Test
    fun `rapid theme switches and quick cycles converge and persist across cold start`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PlayerPreferences(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val provider = ThemeProvider(prefs, scope)
            provider.selectTheme(PrismColorTheme.Nord)
            provider.selectTheme(PrismColorTheme.Dracula)
            provider.selectVisualStyle(PrismVisualStyle.NEO_BRUTALISM)
            provider.selectVisualStyle(PrismVisualStyle.GLASSY)

            // Cycle: Dracula -> MinimalWhite -> ClassicDark -> Dracula -> MinimalWhite
            assertEquals(PrismColorTheme.MinimalWhite, provider.cycleQuickTheme())
            assertEquals(PrismColorTheme.ClassicDark, provider.cycleQuickTheme())
            assertEquals(PrismColorTheme.Dracula, provider.cycleQuickTheme())
            assertEquals(PrismColorTheme.MinimalWhite, provider.cycleQuickTheme())

            assertEquals(
                PrismColorTheme.MinimalWhite,
                kotlinx.coroutines.withTimeout(3_000L) {
                    prefs.selectedColorTheme.first { it == PrismColorTheme.MinimalWhite }
                }
            )
            assertEquals(
                PrismColorTheme.Dracula,
                kotlinx.coroutines.withTimeout(3_000L) {
                    prefs.userStoreTheme.first { it == PrismColorTheme.Dracula }
                }
            )
            assertEquals(
                PrismVisualStyle.GLASSY,
                kotlinx.coroutines.withTimeout(3_000L) {
                    prefs.selectedVisualStyle.first { it == PrismVisualStyle.GLASSY }
                }
            )

            val coldProvider = ThemeProvider(PlayerPreferences(context), scope)
            assertEquals(PrismColorTheme.MinimalWhite, coldProvider.selectedTheme.value)
            assertEquals(PrismColorTheme.Dracula, coldProvider.userStoreTheme.value)
            assertEquals(PrismVisualStyle.GLASSY, coldProvider.selectedVisualStyle.value)

            coldProvider.resetToDefaults()
            assertEquals(PrismColorTheme.default, coldProvider.selectedTheme.value)
            assertEquals(PrismColorTheme.default, coldProvider.userStoreTheme.value)
            assertEquals(PrismVisualStyle.default, coldProvider.selectedVisualStyle.value)
            assertEquals(
                PrismColorTheme.default,
                kotlinx.coroutines.withTimeout(3_000L) {
                    prefs.selectedColorTheme.first { it == PrismColorTheme.default }
                }
            )
            assertEquals(
                PrismVisualStyle.default,
                kotlinx.coroutines.withTimeout(3_000L) {
                    prefs.selectedVisualStyle.first { it == PrismVisualStyle.default }
                }
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `corrupted startup snapshot heals cleanly from valid datastore values`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PlayerPreferences(context)
        prefs.updateColorTheme(PrismColorTheme.MinimalWhite, persistAsStoreTheme = false)
        prefs.updateUserStoreTheme(PrismColorTheme.TokyoNight)
        prefs.updateVisualStyle(PrismVisualStyle.NEO_BRUTALISM)

        // Corrupt the synchronous SharedPreferences snapshot
        val snapshot = context.getSharedPreferences("prism_startup_ui_snapshot", Context.MODE_PRIVATE)
        snapshot.edit()
            .putString("color_theme", "INVALID_CORRUPT_ID")
            .putString("user_store_color_theme", "BOGUS_STORE_ID")
            .putString("visual_style", "NON_EXISTENT_STYLE")
            .commit()

        assertEquals(PrismColorTheme.default, prefs.readStartupColorThemeSync())
        assertEquals(PrismVisualStyle.default, prefs.readStartupVisualStyleSync())

        // Collecting DataStore flows should automatically repair the corrupted snapshot entries
        assertEquals(PrismColorTheme.MinimalWhite, prefs.selectedColorTheme.first())
        assertEquals(PrismColorTheme.TokyoNight, prefs.userStoreTheme.first())
        assertEquals(PrismVisualStyle.NEO_BRUTALISM, prefs.selectedVisualStyle.first())

        assertEquals(PrismColorTheme.MinimalWhite, prefs.readStartupColorThemeSync())
        assertEquals(PrismColorTheme.TokyoNight, prefs.readStartupUserStoreThemeSync())
        assertEquals(PrismVisualStyle.NEO_BRUTALISM, prefs.readStartupVisualStyleSync())
    }

    @Test
    fun `settings backup preserves userStoreTheme and keeps fallback on invalid theme ids`() {
        val current = PlayerSettings(
            colorTheme = PrismColorTheme.MinimalWhite,
            visualStyle = PrismVisualStyle.GLASSY,
            userStoreTheme = PrismColorTheme.Dracula
        )

        val json = PrismBackupSerializer.encodeSettingsToJson(current)
        val restored = PrismBackupSerializer.decodeSettingsFromJson(
            rawJson = json,
            fallback = PlayerSettings()
        ).getOrNull()
        assertNotNull(restored)
        assertEquals(PrismColorTheme.MinimalWhite, restored!!.colorTheme)
        assertEquals(PrismVisualStyle.GLASSY, restored.visualStyle)
        assertEquals(PrismColorTheme.Dracula, restored.userStoreTheme)

        // Corrupt/unknown theme & style IDs must keep fallback instead of wiping to default
        val corruptJson = """
            {
              "type": "prismplay_settings",
              "schemaVersion": 1,
              "settings": {
                "colorTheme": "FUTURE_THEME_99",
                "visualStyle": "UNKNOWN_STYLE",
                "userStoreTheme": "CLASSIC_DARK"
              }
            }
        """.trimIndent()
        val preserved = PrismBackupSerializer.decodeSettingsFromJson(
            rawJson = corruptJson,
            fallback = current
        ).getOrNull()
        assertNotNull(preserved)
        assertEquals(PrismColorTheme.MinimalWhite, preserved!!.colorTheme)
        assertEquals(PrismVisualStyle.GLASSY, preserved.visualStyle)
        assertEquals(PrismColorTheme.Dracula, preserved.userStoreTheme)
    }

    @Test
    fun `ColorThemeScreen portrait shows quick slots error banner and reset button`() {
        var dismissed = false
        var resetClicked = false

        composeRule.setContent {
            ApexPlayerTheme(
                colorTheme = PrismColorTheme.MinimalWhite,
                visualStyle = PrismVisualStyle.GLASSY
            ) {
                ColorThemeScreen(
                    selectedTheme = PrismColorTheme.MinimalWhite,
                    selectedVisualStyle = PrismVisualStyle.GLASSY,
                    userStoreTheme = PrismColorTheme.Dracula,
                    themeError = "Couldn't save theme preference. Please try again.",
                    onDismissError = { dismissed = true },
                    onResetDefaults = { resetClicked = true },
                    onSelectTheme = {},
                    onSelectVisualStyle = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("theme_error_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_reset_default_button").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_slot_light").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_slot_store").assertIsDisplayed()
        composeRule.onNodeWithText("Store: Dracula", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("theme_error_dismiss_button").performClick()
        assertTrue(dismissed)

        composeRule.onNodeWithTag("theme_reset_default_button").performClick()
        assertTrue(resetClicked)
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-land")
    fun `ColorThemeScreen landscape renders adaptive grid with STORE badge on saved custom theme`() {
        var selected: PrismColorTheme? = null

        composeRule.setContent {
            ApexPlayerTheme(
                colorTheme = PrismColorTheme.MinimalWhite,
                visualStyle = PrismVisualStyle.DEFAULT
            ) {
                ColorThemeScreen(
                    selectedTheme = PrismColorTheme.MinimalWhite,
                    selectedVisualStyle = PrismVisualStyle.DEFAULT,
                    userStoreTheme = PrismColorTheme.Dracula,
                    onSelectTheme = { selected = it },
                    onSelectVisualStyle = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("color_theme_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("color_theme_screen").performScrollToNode(hasTestTag("color_theme_dracula"))
        composeRule.onNodeWithTag("color_theme_dracula").assertIsDisplayed()
        composeRule.onNodeWithText("STORE", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("color_theme_dracula").performClick()
        assertEquals(PrismColorTheme.Dracula, selected)
    }

    @Test
    fun `ColorThemeScreen highlights PrismPlay Brand theme with BRAND badge and selects it`() {
        var selected: PrismColorTheme? = null

        composeRule.setContent {
            ApexPlayerTheme(
                colorTheme = PrismColorTheme.PrismPlayBrand,
                visualStyle = PrismVisualStyle.DEFAULT
            ) {
                ColorThemeScreen(
                    selectedTheme = PrismColorTheme.PrismPlayBrand,
                    selectedVisualStyle = PrismVisualStyle.DEFAULT,
                    userStoreTheme = PrismColorTheme.PrismPlayBrand,
                    onSelectTheme = { selected = it },
                    onSelectVisualStyle = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("color_theme_screen").performScrollToNode(hasTestTag("color_theme_prism_brand"))
        composeRule.onNodeWithTag("color_theme_prism_brand").assertIsDisplayed()
        composeRule.onNodeWithText("PrismPlay Brand", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("BRAND", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("color_theme_prism_brand").performClick()
        assertEquals(PrismColorTheme.PrismPlayBrand, selected)
    }

    @Test
    fun `PrismSplashOverlay animates logo startup pulse and calls onFinished cleanly`() {
        var finished = false

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                PrismSplashOverlay(onFinished = { finished = true })
            }
        }

        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("prism_splash_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("prism_splash_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("prism_splash_title").assertIsDisplayed()
        org.junit.Assert.assertFalse(finished)

        composeRule.mainClock.advanceTimeBy(1_600L)
        composeRule.waitForIdle()
        assertTrue(finished)
    }

    @Test
    fun `ColorThemeScreen search bar filters themes handles empty matches and resets cleanly`() {
        var selected: PrismColorTheme? = null

        composeRule.setContent {
            ApexPlayerTheme(
                colorTheme = PrismColorTheme.AmoledMidnight,
                visualStyle = PrismVisualStyle.DEFAULT
            ) {
                ColorThemeScreen(
                    selectedTheme = PrismColorTheme.AmoledMidnight,
                    selectedVisualStyle = PrismVisualStyle.DEFAULT,
                    userStoreTheme = PrismColorTheme.AmoledMidnight,
                    onSelectTheme = { selected = it },
                    onSelectVisualStyle = {},
                    onBack = {}
                )
            }
        }

        val searchInput = composeRule.onNode(
            hasSetTextAction() and hasAnyAncestor(hasTestTag("color_theme_search_input"))
        )
        searchInput.assertIsDisplayed()
        searchInput.performTextInput("prism")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("color_theme_screen").performScrollToNode(hasTestTag("color_theme_prism_brand"))
        composeRule.onNodeWithTag("color_theme_prism_brand").assertIsDisplayed()
        composeRule.onNodeWithTag("color_theme_dracula").assertDoesNotExist()

        composeRule.onNodeWithTag("color_theme_prism_brand").performClick()
        assertEquals(PrismColorTheme.PrismPlayBrand, selected)

        composeRule.onNodeWithTag("color_theme_search_clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_theme_screen").performScrollToNode(hasTestTag("color_theme_dracula"))
        composeRule.onNodeWithTag("color_theme_dracula").assertIsDisplayed()

        composeRule.onNodeWithTag("color_theme_screen").performScrollToNode(hasTestTag("color_theme_search_input"))
        searchInput.performTextInput("nonexistent_theme_xyz")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_theme_screen").performScrollToNode(hasTestTag("color_theme_search_empty"))
        composeRule.onNodeWithTag("color_theme_search_empty").assertIsDisplayed()

        composeRule.onNodeWithTag("color_theme_search_reset_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_theme_search_empty").assertDoesNotExist()
    }
}
