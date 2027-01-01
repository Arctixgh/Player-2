package com.prismplay.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.prismplay.data.preferences.PlayerPreferences
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
 * writes the synchronous startup snapshot immediately on every change, atomically commits both
 * [selectedTheme] and [userStoreTheme] coalesced by epoch, ignores stale pre-write DataStore echoes
 * until the latest selection is confirmed, and still accepts external updates such as backup import.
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
    private val themeWriteEpoch = AtomicLong(0L)
    private val styleWriteEpoch = AtomicLong(0L)
    private val awaitingThemeEcho = AtomicReference<Pair<PrismColorTheme, PrismColorTheme>?>(null)
    private val awaitingStyleEcho = AtomicReference<PrismVisualStyle?>(null)
    private val writeMutex = Mutex()

    private val _selectedTheme = MutableStateFlow(initialTheme)
    val selectedTheme: StateFlow<PrismColorTheme> = _selectedTheme.asStateFlow()

    private val _userStoreTheme = MutableStateFlow(initialStoreTheme)
    val userStoreTheme: StateFlow<PrismColorTheme> = _userStoreTheme.asStateFlow()

    private val _selectedVisualStyle = MutableStateFlow(initialVisualStyle)
    val selectedVisualStyle: StateFlow<PrismVisualStyle> = _selectedVisualStyle.asStateFlow()

    private val _lastThemeError = MutableStateFlow<String?>(null)
    val lastThemeError: StateFlow<String?> = _lastThemeError.asStateFlow()

    val palette: StateFlow<ThemeColorPalette> = selectedTheme
        .map { it.palette }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = initialTheme.palette
        )

    init {
        scope.launch {
            combine(
                preferences.selectedColorTheme,
                preferences.userStoreTheme
            ) { persistedTheme, persistedStore ->
                persistedTheme to resolveStoreTheme(persistedStore)
            }.collect { emitted ->
                if (pendingThemeWrites.get() > 0 || writeMutex.isLocked) {
                    return@collect
                }
                val expected = awaitingThemeEcho.get()
                if (expected != null) {
                    if (emitted == expected) {
                        awaitingThemeEcho.compareAndSet(expected, null)
                    } else {
                        // Ignore stale pre-write DataStore emissions until our latest write echoes back.
                        return@collect
                    }
                }
                _selectedTheme.value = emitted.first
                _userStoreTheme.value = emitted.second
            }
        }
        scope.launch {
            preferences.selectedVisualStyle.collect { persistedStyle ->
                if (pendingStyleWrites.get() > 0 || writeMutex.isLocked) {
                    return@collect
                }
                val expected = awaitingStyleEcho.get()
                if (expected != null) {
                    if (persistedStyle == expected) {
                        awaitingStyleEcho.compareAndSet(expected, null)
                    } else {
                        return@collect
                    }
                }
                _selectedVisualStyle.value = persistedStyle
            }
        }
    }

    fun activeQuickSlot(theme: PrismColorTheme = _selectedTheme.value): QuickThemeSlot =
        quickSlotForTheme(theme)

    fun clearThemeError() {
        _lastThemeError.value = null
    }

    fun selectTheme(theme: PrismColorTheme) {
        val previousTheme = _selectedTheme.value
        val previousStoreTheme = _userStoreTheme.value
        val isCustomStoreTheme = isUserStoreTheme(theme)
        val nextStoreTheme = if (isCustomStoreTheme) theme else previousStoreTheme

        _selectedTheme.value = theme
        _userStoreTheme.value = nextStoreTheme
        awaitingThemeEcho.set(theme to nextStoreTheme)
        _lastThemeError.value = null
        preferences.writeColorThemeSnapshotSync(nextStoreTheme, persistAsStoreTheme = true)
        preferences.writeColorThemeSnapshotSync(theme, persistAsStoreTheme = false)

        persistThemeStateAsync(
            targetTheme = theme,
            targetStoreTheme = nextStoreTheme,
            fallbackTheme = previousTheme,
            fallbackStoreTheme = previousStoreTheme,
            errorMessage = "Couldn't save theme preference. Please try again."
        )
    }

    fun selectVisualStyle(style: PrismVisualStyle) {
        val previousStyle = _selectedVisualStyle.value
        _selectedVisualStyle.value = style
        awaitingStyleEcho.set(style)
        _lastThemeError.value = null
        preferences.writeVisualStyleSnapshotSync(style)

        val writeToken = styleWriteEpoch.incrementAndGet()
        pendingStyleWrites.incrementAndGet()
        scope.launch {
            try {
                writeMutex.withLock {
                    if (styleWriteEpoch.get() == writeToken) {
                        preferences.updateVisualStyle(style)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                if (styleWriteEpoch.get() == writeToken) {
                    _selectedVisualStyle.value = previousStyle
                    awaitingStyleEcho.set(null)
                    preferences.writeVisualStyleSnapshotSync(previousStyle)
                    _lastThemeError.value = "Couldn't save visual style. Please try again."
                }
            } finally {
                pendingStyleWrites.decrementAndGet()
            }
        }
    }

    /**
     * Resets both color theme (including saved Theme Store slot) and visual style to defaults.
     */
    fun resetToDefaults() {
        val previousTheme = _selectedTheme.value
        val previousStoreTheme = _userStoreTheme.value
        val previousStyle = _selectedVisualStyle.value
        val defaultTheme = PrismColorTheme.default
        val defaultStyle = PrismVisualStyle.default

        _selectedTheme.value = defaultTheme
        _userStoreTheme.value = defaultTheme
        _selectedVisualStyle.value = defaultStyle
        awaitingThemeEcho.set(defaultTheme to defaultTheme)
        awaitingStyleEcho.set(defaultStyle)
        _lastThemeError.value = null
        preferences.writeColorThemeSnapshotSync(defaultTheme, persistAsStoreTheme = true)
        preferences.writeVisualStyleSnapshotSync(defaultStyle)

        val themeToken = themeWriteEpoch.incrementAndGet()
        val styleToken = styleWriteEpoch.incrementAndGet()
        pendingThemeWrites.incrementAndGet()
        pendingStyleWrites.incrementAndGet()
        scope.launch {
            try {
                writeMutex.withLock {
                    if (themeWriteEpoch.get() == themeToken) {
                        preferences.updateThemeState(defaultTheme, defaultTheme)
                    }
                    if (styleWriteEpoch.get() == styleToken) {
                        preferences.updateVisualStyle(defaultStyle)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                if (themeWriteEpoch.get() == themeToken) {
                    _selectedTheme.value = previousTheme
                    _userStoreTheme.value = previousStoreTheme
                    awaitingThemeEcho.set(null)
                    preferences.writeColorThemeSnapshotSync(previousStoreTheme, persistAsStoreTheme = true)
                    preferences.writeColorThemeSnapshotSync(previousTheme, persistAsStoreTheme = false)
                }
                if (styleWriteEpoch.get() == styleToken) {
                    _selectedVisualStyle.value = previousStyle
                    awaitingStyleEcho.set(null)
                    preferences.writeVisualStyleSnapshotSync(previousStyle)
                }
                _lastThemeError.value = "Couldn't reset theme preferences. Please try again."
            } finally {
                pendingThemeWrites.decrementAndGet()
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
        awaitingThemeEcho.set(next to storeTheme)
        _lastThemeError.value = null
        preferences.writeColorThemeSnapshotSync(storeTheme, persistAsStoreTheme = true)
        preferences.writeColorThemeSnapshotSync(next, persistAsStoreTheme = false)

        persistThemeStateAsync(
            targetTheme = next,
            targetStoreTheme = storeTheme,
            fallbackTheme = current,
            fallbackStoreTheme = storeTheme,
            errorMessage = "Couldn't switch theme. Please try again."
        )
        return next
    }

    fun toggleLightDark() {
        cycleQuickTheme()
    }

    private fun persistThemeStateAsync(
        targetTheme: PrismColorTheme,
        targetStoreTheme: PrismColorTheme,
        fallbackTheme: PrismColorTheme,
        fallbackStoreTheme: PrismColorTheme,
        errorMessage: String
    ) {
        val writeToken = themeWriteEpoch.incrementAndGet()
        pendingThemeWrites.incrementAndGet()
        scope.launch {
            try {
                writeMutex.withLock {
                    if (themeWriteEpoch.get() == writeToken) {
                        preferences.updateThemeState(
                            colorTheme = targetTheme,
                            userStoreTheme = targetStoreTheme
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                if (themeWriteEpoch.get() == writeToken) {
                    _selectedTheme.value = fallbackTheme
                    _userStoreTheme.value = fallbackStoreTheme
                    awaitingThemeEcho.set(null)
                    preferences.writeColorThemeSnapshotSync(fallbackStoreTheme, persistAsStoreTheme = true)
                    preferences.writeColorThemeSnapshotSync(fallbackTheme, persistAsStoreTheme = false)
                    _lastThemeError.value = errorMessage
                }
            } finally {
                pendingThemeWrites.decrementAndGet()
            }
        }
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
