package com.example.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.preferences.PlayerPreferences
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Three-way quick switch modes for the Home header theme button:
 * 1. [LIGHT] -> [PrismColorTheme.MinimalWhite]
 * 2. [DARK] -> [PrismColorTheme.ClassicDark]
 * 3. [CUSTOM] -> User's chosen theme from the Theme Store
 */
enum class QuickThemeSlot(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    CUSTOM("Custom Theme")
}

/**
 * Centralized observable theme & visual-style state manager backed by [PlayerPreferences] DataStore.
 * Keeps color themes (54 palettes) and visual styles (Default, Glassy, Neo Brutalism) independent,
 * and remembers the user's Theme Store selection for 3-way quick theme cycling (Light -> Classic Dark -> Store Theme).
 */
class ThemeProvider(
    private val preferences: PlayerPreferences,
    private val scope: CoroutineScope
) {
    private val initialTheme = preferences.readStartupColorThemeSync()
    private val initialStoreTheme = resolveStoreTheme(
        preferences.readStartupUserStoreThemeSync(fallbackFromCurrent = initialTheme)
    )
    private val initialVisualStyle = preferences.readStartupVisualStyleSync()

    private val pendingThemeWrites = AtomicInteger(0)
    private val pendingStyleWrites = AtomicInteger(0)

    private val _selectedTheme = MutableStateFlow(initialTheme)
    val selectedTheme: StateFlow<PrismColorTheme> = _selectedTheme.asStateFlow()

    private val _userStoreTheme = MutableStateFlow(initialStoreTheme)
    val userStoreTheme: StateFlow<PrismColorTheme> = _userStoreTheme.asStateFlow()

    private val _selectedVisualStyle = MutableStateFlow(initialVisualStyle)
    val selectedVisualStyle: StateFlow<PrismVisualStyle> = _selectedVisualStyle.asStateFlow()

    val palette: StateFlow<ThemeColorPalette> = selectedTheme
        .map { it.palette }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = initialTheme.palette
        )

    init {
        scope.launch {
            preferences.selectedColorTheme.collect { persisted ->
                if (pendingThemeWrites.get() == 0) {
                    _selectedTheme.value = persisted
                }
            }
        }
        scope.launch {
            preferences.userStoreTheme.collect { persistedStore ->
                if (pendingThemeWrites.get() == 0) {
                    _userStoreTheme.value = resolveStoreTheme(persistedStore)
                }
            }
        }
        scope.launch {
            preferences.selectedVisualStyle.collect { persistedStyle ->
                if (pendingStyleWrites.get() == 0) {
                    _selectedVisualStyle.value = persistedStyle
                }
            }
        }
    }

    fun activeQuickSlot(theme: PrismColorTheme = _selectedTheme.value): QuickThemeSlot =
        quickSlotForTheme(theme)

    fun selectTheme(theme: PrismColorTheme) {
        _selectedTheme.value = theme
        val isCustomStoreTheme = isUserStoreTheme(theme)
        if (isCustomStoreTheme) {
            _userStoreTheme.value = theme
        }
        pendingThemeWrites.incrementAndGet()
        scope.launch {
            try {
                preferences.updateColorTheme(theme, persistAsStoreTheme = isCustomStoreTheme)
            } finally {
                pendingThemeWrites.decrementAndGet()
            }
        }
    }

    fun selectVisualStyle(style: PrismVisualStyle) {
        _selectedVisualStyle.value = style
        pendingStyleWrites.incrementAndGet()
        scope.launch {
            try {
                preferences.updateVisualStyle(style)
            } finally {
                pendingStyleWrites.decrementAndGet()
            }
        }
    }

    /**
     * Cycles across 3 slots:
     * Light ([PrismColorTheme.MinimalWhite]) -> Dark ([PrismColorTheme.ClassicDark]) -> User's Theme Store theme -> Light.
     */
    fun cycleQuickTheme(): PrismColorTheme {
        val current = _selectedTheme.value
        val storeTheme = resolveStoreTheme(_userStoreTheme.value)
        val next = when (quickSlotForTheme(current)) {
            QuickThemeSlot.LIGHT -> PrismColorTheme.ClassicDark
            QuickThemeSlot.DARK -> storeTheme
            QuickThemeSlot.CUSTOM -> PrismColorTheme.MinimalWhite
        }
        _selectedTheme.value = next
        pendingThemeWrites.incrementAndGet()
        scope.launch {
            try {
                preferences.updateColorTheme(next, persistAsStoreTheme = false)
            } finally {
                pendingThemeWrites.decrementAndGet()
            }
        }
        return next
    }

    fun toggleLightDark() {
        cycleQuickTheme()
    }

    companion object {
        fun isUserStoreTheme(theme: PrismColorTheme): Boolean =
            theme != PrismColorTheme.MinimalWhite && theme != PrismColorTheme.ClassicDark

        fun resolveStoreTheme(candidate: PrismColorTheme): PrismColorTheme =
            if (isUserStoreTheme(candidate)) candidate else PrismColorTheme.default

        fun quickSlotForTheme(theme: PrismColorTheme): QuickThemeSlot = when (theme) {
            PrismColorTheme.MinimalWhite -> QuickThemeSlot.LIGHT
            PrismColorTheme.ClassicDark -> QuickThemeSlot.DARK
            else -> QuickThemeSlot.CUSTOM
        }
    }
}

val LocalThemeProvider = staticCompositionLocalOf<ThemeProvider?> { null }
