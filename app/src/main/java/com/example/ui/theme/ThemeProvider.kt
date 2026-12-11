package com.example.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.preferences.PlayerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Centralized observable theme & visual-style state manager backed by [PlayerPreferences] DataStore.
 * Keeps color themes (30 palettes) and visual styles (Default, Glassy, Neo Brutalism) independent.
 */
class ThemeProvider(
    private val preferences: PlayerPreferences,
    private val scope: CoroutineScope
) {
    private val initialTheme = preferences.readStartupColorThemeSync()
    private val initialVisualStyle = preferences.readStartupVisualStyleSync()

    private var lastDarkTheme: PrismColorTheme =
        if (initialTheme.palette.isDark) initialTheme else PrismColorTheme.AmoledMidnight
    private var lastLightTheme: PrismColorTheme =
        if (!initialTheme.palette.isDark) initialTheme else PrismColorTheme.MinimalWhite

    val selectedTheme: StateFlow<PrismColorTheme> = preferences.selectedColorTheme
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = initialTheme
        )

    val selectedVisualStyle: StateFlow<PrismVisualStyle> = preferences.selectedVisualStyle
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = initialVisualStyle
        )

    val palette: StateFlow<ThemeColorPalette> = selectedTheme
        .map { it.palette }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = initialTheme.palette
        )

    fun selectTheme(theme: PrismColorTheme) {
        if (theme.palette.isDark) {
            lastDarkTheme = theme
        } else {
            lastLightTheme = theme
        }
        scope.launch {
            preferences.updateColorTheme(theme)
        }
    }

    fun selectVisualStyle(style: PrismVisualStyle) {
        scope.launch {
            preferences.updateVisualStyle(style)
        }
    }

    fun toggleLightDark() {
        val current = selectedTheme.value
        val next = if (current.palette.isDark) {
            lastDarkTheme = current
            lastLightTheme
        } else {
            lastLightTheme = current
            lastDarkTheme
        }
        selectTheme(next)
    }
}

val LocalThemeProvider = staticCompositionLocalOf<ThemeProvider?> { null }
