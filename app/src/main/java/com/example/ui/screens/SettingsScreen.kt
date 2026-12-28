package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.text.style.TextAlign
import com.example.ui.components.PrismTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.cast.CastDisconnectBehavior
import com.example.cast.CastPlaybackUiState
import com.example.cast.CastProtocolPreference
import com.example.data.preferences.NavigationStyle
import com.example.data.preferences.PlayerSettings
import com.example.data.preferences.StreamBufferMode
import com.example.data.preferences.StreamingQualityLimit
import com.example.diagnostics.DiagnosticsShareHelper
import com.example.player.AspectRatioMode
import com.example.player.CustomizationCategory
import com.example.player.EqualizerPreset
import com.example.player.GestureSlot
import com.example.player.PlayerGuideSheet
import com.example.player.PlayerUiState
import com.example.ui.components.ALL_PRISM_NAV_ITEMS
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismChip
import com.example.ui.components.PrismDialog
import com.example.ui.components.PrismDivider
import com.example.ui.components.PrismIconButton
import com.example.ui.components.PrismTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrismColorTheme
import com.example.ui.theme.PrismTheme
import com.example.ui.theme.PrismVisualStyle
import com.example.ui.theme.SubtitleFontOption
import com.example.updater.AppUpdateUiState
import com.example.updater.WhatsNewCallbacks

@Suppress("UNUSED_PARAMETER")
@Composable
fun SettingsScreen(
    settings: PlayerSettings,
    selectedColorTheme: PrismColorTheme,
    selectedVisualStyle: PrismVisualStyle,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    onOpenColorThemes: () -> Unit,
    onOpenNavBarStyles: () -> Unit = {},
    onOpenPlayerCustomization: () -> Unit = {},
    onUpdateNavStyle: (NavigationStyle) -> Unit,
    onUpdateNavCompactMode: (Boolean) -> Unit,
    onUpdateNavShowLabels: (Boolean) -> Unit,
    onMoveNavItem: (String, Int) -> Unit,
    onToggleNavItemVisibility: (String) -> Unit,
    onUpdateStreamBufferMode: (StreamBufferMode) -> Unit,
    onUpdateSpeed: (Float) -> Unit,
    onUpdateTempSpeed: (Float) -> Unit,
    onUpdateSeekDuration: (Int) -> Unit,
    onUpdateBrightnessGesture: (Boolean) -> Unit,
    onUpdateVolumeGesture: (Boolean) -> Unit,
    onUpdateSeekGesture: (Boolean) -> Unit,
    onUpdateKeepAwake: (Boolean) -> Unit,
    onUpdateResumePlayback: (Boolean) -> Unit,
    onUpdateControlsTimeout: (Int) -> Unit,
    onOpenMainSubtitleSettings: () -> Unit = {},
    onOpenPipSubtitleSettings: () -> Unit = {},
    onUpdateAspectRatio: (String) -> Unit,
    onUpdateVideoUnderNotch: (Boolean) -> Unit,
    onUpdateStreamingQualityLimit: (StreamingQualityLimit) -> Unit,
    logCount: Int,
    crashReportCount: Int,
    onOpenDiagnostics: () -> Unit,
    onOpenCrashReports: () -> Unit,
    onClearDiagnosticLogs: () -> Unit,
    onNavigateToAbout: () -> Unit,
    updateState: AppUpdateUiState = AppUpdateUiState(),
    onCheckForUpdates: () -> Unit = {},
    onStartUpdateDownload: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {},
    onOpenGitHubReleasePage: () -> Unit = {},
    onToggleUpdateNotifications: (Boolean) -> Unit = {},
    onNotifyLatestVersion: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onRestartFreshUpdateDownload: () -> Unit = onStartUpdateDownload,
    remoteM3uPlaylistCount: Int = 0,
    onExportSettings: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    onImportSettings: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    onExportM3uLinks: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    onImportM3uLinks: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    playerState: PlayerUiState = PlayerUiState(),
    hasCompletedWalkthrough: Boolean = false,
    onPlayWalkthrough: (String?) -> Unit = {},
    castState: CastPlaybackUiState = CastPlaybackUiState(),
    onUpdateCastDiscoveryEnabled: (Boolean) -> Unit = {},
    onUpdateCastAutoDiscoverOnOpen: (Boolean) -> Unit = {},
    onUpdateCastStopDiscoveryOnClose: (Boolean) -> Unit = {},
    onUpdateCastPreferredProtocol: (CastProtocolPreference) -> Unit = {},
    onUpdateCastDisconnectBehavior: (CastDisconnectBehavior) -> Unit = {},
    onOpenCastDiagnostics: () -> Unit = {},
    onOpenCastQuickActions: () -> Unit = {},
    onOpenCastDevicePicker: () -> Unit = {},
    onOpenPlayerCustomizationCategory: (CustomizationCategory) -> Unit = { onOpenPlayerCustomization() },
    onNavigateToOnlineStream: () -> Unit = {},
    onNavigateToIptv: () -> Unit = {},
    onOpenBackgroundQueueHub: () -> Unit = {},
    onOpenGestureSpeedHub: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors
    var activePageName by rememberSaveable { mutableStateOf(SettingsPage.HUB.name) }
    val activePage = remember(activePageName) {
        SettingsPage.entries.firstOrNull { it.name == activePageName } ?: SettingsPage.HUB
    }
    var showNavOrderEditor by rememberSaveable { mutableStateOf(false) }
    var showClearLogsConfirm by remember { mutableStateOf(false) }
    var showGuideSheet by remember { mutableStateOf(false) }
    var backupBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searchableItems = remember(settings) {
        listOf(
            SearchableSettingItem(
                title = "Timeline Scrub Thumbnails",
                subtitle = "Display visual keyframe preview thumbnails when dragging the seekbar",
                categoryLabel = "Playback",
                keywords = listOf("scrub", "thumbnail", "preview", "seek", "timeline", "playback"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK) }
            ),
            SearchableSettingItem(
                title = "Remember Last Position",
                subtitle = "Resume videos and streams from where you left off",
                categoryLabel = "Playback",
                keywords = listOf("resume", "position", "remember", "history", "playback"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK) }
            ),
            SearchableSettingItem(
                title = "Auto-Resume on Reopen",
                subtitle = "Start playing immediately when opening media",
                categoryLabel = "Playback",
                keywords = listOf("auto", "resume", "reopen", "play", "playback"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK) }
            ),
            SearchableSettingItem(
                title = "Auto-Play Next Video",
                subtitle = "Show a 10s Up Next countdown and play next queued item",
                categoryLabel = "Playback",
                keywords = listOf("auto", "play", "next", "queue", "countdown", "playback"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK) }
            ),
            SearchableSettingItem(
                title = "Keep Screen Awake",
                subtitle = "Prevent display timeout during active playback",
                categoryLabel = "Playback",
                keywords = listOf("screen", "awake", "timeout", "display", "playback"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK) }
            ),
            SearchableSettingItem(
                title = "Video Decoder Preference",
                subtitle = "Choose hardware or software video decoding engine",
                categoryLabel = "Decoder",
                keywords = listOf("decoder", "hardware", "software", "codec", "stream"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK) }
            ),
            SearchableSettingItem(
                title = "Stream Buffer Profile",
                subtitle = "Configure anti-buffer and buffering memory parameters",
                categoryLabel = "Decoder",
                keywords = listOf("buffer", "stream", "network", "anti-buffer", "connection"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK) }
            ),
            SearchableSettingItem(
                title = "Adaptive Quality Cap",
                subtitle = "Cap maximum streaming resolution for stability",
                categoryLabel = "Decoder",
                keywords = listOf("quality", "cap", "resolution", "stream", "data", "limit"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK) }
            ),
            SearchableSettingItem(
                title = "Brightness Gesture",
                subtitle = "Swipe vertically on left side to adjust brightness",
                categoryLabel = "Gestures",
                keywords = listOf("brightness", "gesture", "swipe", "vertical"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES) }
            ),
            SearchableSettingItem(
                title = "Volume Gesture",
                subtitle = "Swipe vertically on right side to adjust volume",
                categoryLabel = "Gestures",
                keywords = listOf("volume", "gesture", "swipe", "audio"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES) }
            ),
            SearchableSettingItem(
                title = "Seek Gesture",
                subtitle = "Swipe horizontally to seek through timeline",
                categoryLabel = "Gestures",
                keywords = listOf("seek", "gesture", "swipe", "horizontal", "timeline"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES) }
            ),
            SearchableSettingItem(
                title = "Color Themes & Palettes",
                subtitle = "Customize app color theme and visual style",
                categoryLabel = "Appearance",
                keywords = listOf("theme", "color", "palette", "appearance", "style", "glass"),
                onClick = onOpenColorThemes
            ),
            SearchableSettingItem(
                title = "Navigation Bar Style",
                subtitle = "Customize floating navigation bar design and position",
                categoryLabel = "Appearance",
                keywords = listOf("nav", "navigation", "bar", "style", "pill", "dock", "appearance"),
                onClick = onOpenNavBarStyles
            ),
            SearchableSettingItem(
                title = "Main Video Subtitles",
                subtitle = "Configure font, size, color, background, and delay",
                categoryLabel = "Subtitles",
                keywords = listOf("subtitle", "subtitles", "caption", "captions", "font", "size", "color"),
                onClick = onOpenMainSubtitleSettings
            ),
            SearchableSettingItem(
                title = "PiP Subtitles",
                subtitle = "Customize independent Picture-in-Picture subtitle appearance",
                categoryLabel = "Subtitles",
                keywords = listOf("pip", "picture", "subtitle", "subtitles", "caption"),
                onClick = onOpenPipSubtitleSettings
            ),
            SearchableSettingItem(
                title = "Chromecast & DLNA Casting",
                subtitle = "Configure network discovery and casting preferences",
                categoryLabel = "Casting",
                keywords = listOf("cast", "chromecast", "dlna", "tv", "stream", "discovery"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.BACKUP) }
            ),
            SearchableSettingItem(
                title = "Backup & Restore Settings",
                subtitle = "Export or import your complete player configuration and settings",
                categoryLabel = "Backup",
                keywords = listOf("backup", "restore", "export", "import", "config", "settings"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.BACKUP) }
            ),
            SearchableSettingItem(
                title = "Check for Updates",
                subtitle = "Check GitHub releases for the latest PrismPlay version",
                categoryLabel = "Updates",
                keywords = listOf("update", "updates", "version", "github", "release", "check"),
                onClick = onCheckForUpdates
            ),
            SearchableSettingItem(
                title = "Diagnostic Logs & Crash Reports",
                subtitle = "View technical logs, app diagnostics, and crash records",
                categoryLabel = "Diagnostics",
                keywords = listOf("diagnostic", "diagnostics", "log", "logs", "crash", "bug", "troubleshoot"),
                onClick = onOpenDiagnostics
            )
        )
    }
    val filteredSettings = remember(searchQuery, searchableItems) {
        val q = searchQuery.trim().lowercase(java.util.Locale.US)
        if (q.isBlank()) emptyList()
        else searchableItems.filter { item ->
            item.title.lowercase(java.util.Locale.US).contains(q) ||
            item.subtitle.lowercase(java.util.Locale.US).contains(q) ||
            item.categoryLabel.lowercase(java.util.Locale.US).contains(q) ||
            item.keywords.any { it.contains(q) }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activePage) {
        listState.scrollToItem(0)
    }

    val navigateBackAction: () -> Unit = {
        if (activePage != SettingsPage.HUB) {
            activePageName = SettingsPage.HUB.name
        } else {
            onBack()
        }
    }

    BackHandler(onBack = navigateBackAction)

    val exportLogsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            DiagnosticsShareHelper.writeDiagnosticToUri(context, uri, useJson = false)
        }
    }

    val exportSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            onExportSettings(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportSettings(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportM3uLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            onExportM3uLinks(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importM3uLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportM3uLinks(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .statusBarsPadding()
                .testTag("settings_screen"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topNavClearance + 4.dp,
                bottom = bottomNavClearance + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "settings_top_bar") {
                PrismTopBar(
                    title = activePage.title,
                    subtitle = activePage.subtitle,
                    applyStatusBarPadding = false,
                    horizontalPadding = 0.dp,
                    leading = {
                        PrismIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (activePage == SettingsPage.HUB) "Back" else "Back to Settings",
                            onClick = navigateBackAction,
                            modifier = Modifier.testTag("settings_back_button")
                        )
                    }
                )
            }

            item(key = "settings_search_bar") {
                if (activePage == SettingsPage.HUB) {
                    PrismTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search settings (e.g. scrub, thumbnail, subtitle)...",
                        leadingIcon = Icons.Default.Search,
                        trailing = if (searchQuery.isNotBlank()) {
                            {
                                PrismIconButton(
                                    icon = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    onClick = { searchQuery = "" }
                                )
                            }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_search_input")
                    )
                }
            }
            when (activePage) {
                SettingsPage.HUB -> {
                    if (searchQuery.isNotBlank()) {
                        item(key = "search_results_header") {
                            Text(
                                text = "Search Results (${filteredSettings.size})",
                                color = colors.textMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                letterSpacing = 0.8.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                        if (filteredSettings.isEmpty()) {
                            item(key = "search_empty") {
                                PrismCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "No settings found matching \"$searchQuery\"",
                                            color = colors.textPrimary,
                                            style = MaterialTheme.typography.titleMedium,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = "Try searching for keywords like 'scrub', 'thumbnail', 'subtitle', 'gesture', 'buffer', or 'update'",
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.bodySmall,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            item(key = "search_results_card") {
                                PrismCard(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        filteredSettings.forEachIndexed { idx, item ->
                                            SettingsActionRow(
                                                title = item.title,
                                                subtitle = "${item.categoryLabel} • ${item.subtitle}",
                                                icon = Icons.Default.Search,
                                                accent = colors.accent,
                                                accentSoft = colors.accentSoft,
                                                onClick = {
                                                    searchQuery = ""
                                                    item.onClick()
                                                },
                                                testTag = "search_result_$idx"
                                            )
                                            if (idx < filteredSettings.lastIndex) {
                                                PrismDivider()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "hub_overview") {
                            val hudPreset = settings.resolvedHudPreset()
                        PrismCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_hub_overview_card"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(selectedColorTheme.palette.background)
                                            .border(
                                                1.dp,
                                                selectedColorTheme.palette.border,
                                                RoundedCornerShape(10.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(selectedColorTheme.palette.accent)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "${selectedColorTheme.label} · ${hudPreset.label} HUD",
                                            color = colors.textPrimary,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "v${BuildConfig.VERSION_NAME} · Tap any category to configure",
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                PrismBadge(
                                    text = hudPreset.label.uppercase(),
                                    color = colors.accent,
                                    containerColor = colors.accentSoft
                                )
                            }
                        }
                    }

                    item(key = "hub_appearance_nav") {
                        val visibleTabCount = (ALL_PRISM_NAV_ITEMS.size - settings.navHiddenItems.size)
                            .coerceAtLeast(1)
                        SettingsGroup(title = "Appearance & Navigation") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clickable(onClick = onOpenColorThemes)
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("settings_color_theme_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(selectedColorTheme.palette.background)
                                            .border(
                                                1.dp,
                                                selectedColorTheme.palette.border,
                                                RoundedCornerShape(10.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(selectedColorTheme.palette.accent)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "Color Theme",
                                            color = colors.textPrimary,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "${selectedColorTheme.label} · ${selectedVisualStyle.label}",
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Choose Color Theme",
                                    tint = colors.textSecondary
                                )
                            }

                            PrismDivider()
                            SettingsActionRow(
                                title = "Navigation Bar & Tabs",
                                subtitle = "${settings.navStyle.label} · ${if (settings.navCompactMode) "Compact" else "Standard"} · $visibleTabCount tabs",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_dns),
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = { activePageName = SettingsPage.APPEARANCE_NAV.name },
                                testTag = "settings_nav_category_row"
                            )
                        }
                    }

                    item(key = "hub_player_streaming") {
                        val hudPreset = settings.resolvedHudPreset()
                        val aspectLabel = AspectRatioMode.entries
                            .firstOrNull { it.name == settings.defaultAspectRatio }
                            ?.label ?: AspectRatioMode.BEST_FIT.label
                        val enabledGestureCount = GestureSlot.entries.count { slot ->
                            val action = settings.gestureActionMap[slot.id] ?: slot.defaultAction.id
                            action != "none"
                        }
                        SettingsGroup(title = "Player & Streaming") {
                            SettingsActionRow(
                                title = "HUD & Quick Menu",
                                subtitle = "${hudPreset.label} preset · ${hudPreset.shortDescription}",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_tune),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.HUD) },
                                testTag = "settings_player_customization_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Playback & Streaming",
                                subtitle = "${settings.defaultSpeed}x speed · ${settings.streamBufferMode.shortLabel} · ${settings.streamingQualityLimit.shortLabel} cap",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_speed),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK) },
                                testTag = "settings_playback_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Video & Display",
                                subtitle = "$aspectLabel · ${if (settings.videoUnderNotch) "Notch fill" else "Safe cutout"}",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_aspect_ratio),
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.VIDEO) },
                                testTag = "settings_video_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Gestures & Screen Lock",
                                subtitle = "${settings.seekDurationSec}s seek · $enabledGestureCount active gestures",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_touch_app),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES) },
                                testTag = "settings_gestures_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Audio & Equalizer",
                                subtitle = "${if (settings.eqEnabled) "EQ (${EqualizerPreset.fromId(settings.eqPreset).label})" else "EQ off"} · ${settings.resolvedDefaultAudioTrackMode().label}",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_equalizer),
                                accent = colors.success,
                                accentSoft = colors.successSoft,
                                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.AUDIO) },
                                testTag = "settings_audio_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "PiP & Background Audio Hub",
                                subtitle = "Floating PiP controls, background audio mode & Up Next queue",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_picture_in_picture_alt),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = onOpenBackgroundQueueHub,
                                testTag = "settings_pip_bg_queue_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Gestures & Speed Hub",
                                subtitle = "1-tap playback speed presets, seek step & touch sensitivity",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_speed),
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = onOpenGestureSpeedHub,
                                testTag = "settings_gesture_speed_hub_row"
                            )
                        }
                    }

                    item(key = "hub_subtitles") {
                        val mainFont = SubtitleFontOption.fromId(settings.subtitleFont)
                        val mainWeightLabel = when {
                            settings.subtitleFontWeight.equals("BOLD", ignoreCase = true) -> "Bold"
                            settings.subtitleFontWeight.equals("NORMAL", ignoreCase = true) -> "Normal"
                            else -> "Default"
                        }
                        val pipStyle = settings.toPipSubtitleStyle()
                        val pipFont = SubtitleFontOption.fromId(pipStyle.subtitleFontId)
                        val pipWeightLabel = if (pipStyle.isBoldWeight) "Bold" else "Normal"

                        SettingsGroup(title = "Subtitles") {
                            SettingsActionRow(
                                title = "Main Player Subtitles",
                                subtitle = "${mainFont.label} · ${settings.subtitleFontSize}sp · $mainWeightLabel",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_subtitles),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = onOpenMainSubtitleSettings,
                                testTag = "settings_main_subtitles_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "PiP Subtitles",
                                subtitle = "${pipFont.label} · ${pipStyle.fontSizeSp}sp · $pipWeightLabel · ${pipStyle.backgroundOpacityPercent}% backdrop",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_picture_in_picture_alt),
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = onOpenPipSubtitleSettings,
                                testTag = "settings_pip_subtitles_row"
                            )
                        }
                    }

                    item(key = "hub_device_utilities") {
                        val castSummary = if (settings.castDiscoveryEnabled) {
                            "${settings.resolvedCastProtocolPreference().shortLabel} · ${
                                if (castState.isCastingActive) "Casting active" else "Ready on Wi-Fi"
                            }"
                        } else {
                            "Discovery disabled"
                        }
                        val updateSummary = if (updateState.isUpdateAvailable && !updateState.latestAvailableVersion.isNullOrBlank()) {
                            "Update available: ${updateState.latestAvailableVersion}"
                        } else {
                            "Installed: v${BuildConfig.VERSION_NAME} • What's New"
                        }
                        SettingsGroup(title = "Device & Utilities") {
                            SettingsActionRow(
                                title = "TV Casting (Chromecast & DLNA)",
                                subtitle = castSummary,
                                icon = ImageVector.vectorResource(R.drawable.ic_m_cast),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = { activePageName = SettingsPage.CASTING.name },
                                testTag = "settings_casting_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Backup & Diagnostics",
                                subtitle = "JSON settings, $remoteM3uPlaylistCount M3U links & $logCount logs",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_upload),
                                accent = colors.success,
                                accentSoft = colors.successSoft,
                                onClick = { activePageName = SettingsPage.BACKUP_DIAGNOSTICS.name },
                                testTag = "settings_backup_diag_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Software Updates",
                                subtitle = updateSummary,
                                icon = ImageVector.vectorResource(R.drawable.ic_m_system_update),
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = { activePageName = SettingsPage.UPDATES.name },
                                testTag = "settings_updates_category_row"
                            )
                        }
                    }

                    item(key = "hub_help_about") {
                        SettingsGroup(title = "Help & About") {
                            SettingsActionRow(
                                title = "PrismPlay Feature Guide",
                                subtitle = "Interactive walkthrough, TV casting, IPTV guide, equalizer & live HUD audit",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_help_outline),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = { showGuideSheet = true },
                                testTag = "settings_open_guide_button"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "About PrismPlay",
                                subtitle = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                icon = Icons.Default.Info,
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = onNavigateToAbout,
                                testTag = "about_navigation_card"
                            )
                        }
                    }
                }
            }

            SettingsPage.APPEARANCE_NAV -> settingsNavigationSubPage(
                    settings = settings,
                    showNavOrderEditor = showNavOrderEditor,
                    onToggleNavOrderEditor = { showNavOrderEditor = !showNavOrderEditor },
                    onOpenNavBarStyles = onOpenNavBarStyles,
                    onUpdateNavCompactMode = onUpdateNavCompactMode,
                    onUpdateNavShowLabels = onUpdateNavShowLabels,
                    onMoveNavItem = onMoveNavItem,
                    onToggleNavItemVisibility = onToggleNavItemVisibility
                )

                SettingsPage.CASTING -> settingsCastingSubPage(
                    settings = settings,
                    castState = castState,
                    onUpdateCastDiscoveryEnabled = onUpdateCastDiscoveryEnabled,
                    onUpdateCastAutoDiscoverOnOpen = onUpdateCastAutoDiscoverOnOpen,
                    onUpdateCastStopDiscoveryOnClose = onUpdateCastStopDiscoveryOnClose,
                    onUpdateCastPreferredProtocol = onUpdateCastPreferredProtocol,
                    onUpdateCastDisconnectBehavior = onUpdateCastDisconnectBehavior,
                    onOpenCastDiagnostics = onOpenCastDiagnostics,
                    onOpenCastQuickActions = onOpenCastQuickActions,
                    onOpenCastDevicePicker = onOpenCastDevicePicker
                )

                SettingsPage.BACKUP_DIAGNOSTICS -> settingsBackupDiagnosticsSubPage(
                    backupBanner = backupBanner,
                    onDismissBackupBanner = { backupBanner = null },
                    remoteM3uPlaylistCount = remoteM3uPlaylistCount,
                    onLaunchExportSettings = { exportSettingsLauncher.launch("prismplay_settings.json") },
                    onLaunchImportSettings = {
                        importSettingsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onLaunchExportM3uLinks = { exportM3uLinksLauncher.launch("prismplay_m3u_links.json") },
                    onLaunchImportM3uLinks = {
                        importM3uLinksLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onShowEmptyM3uNotice = {
                        val msg = "No remote M3U playlist links to export. Add an M3U link in IPTV first."
                        backupBanner = false to msg
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    logCount = logCount,
                    crashReportCount = crashReportCount,
                    onOpenDiagnostics = onOpenDiagnostics,
                    onOpenCrashReports = onOpenCrashReports,
                    onLaunchExportLogs = { exportLogsLauncher.launch("prismplay_diagnostics.txt") },
                    onShareDiagnosticReport = {
                        DiagnosticsShareHelper.shareDiagnosticReport(context, useJson = false)
                    },
                    onRequestClearLogs = { showClearLogsConfirm = true }
                )

                SettingsPage.UPDATES -> settingsUpdatesSubPage(
                    updateState = updateState,
                    onCheckForUpdates = onCheckForUpdates,
                    onStartUpdateDownload = onStartUpdateDownload,
                    onOpenUpdateDialog = onOpenUpdateDialog,
                    onOpenGitHubReleasePage = onOpenGitHubReleasePage,
                    onToggleUpdateNotifications = onToggleUpdateNotifications,
                    onNotifyLatestVersion = onNotifyLatestVersion,
                    onCancelUpdateDownload = onCancelUpdateDownload,
                    onRestartFreshUpdateDownload = onRestartFreshUpdateDownload,
                    whatsNewCallbacks = WhatsNewCallbacks(
                        onOpenFeatureGuide = { showGuideSheet = true },
                        onOpenOnlineStream = onNavigateToOnlineStream,
                        onOpenHudSettings = {
                            onOpenPlayerCustomizationCategory(CustomizationCategory.HUD)
                        },
                        onOpenPlayerSettings = {
                            onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES)
                        },
                        onOpenIptv = onNavigateToIptv,
                        onCheckForUpdates = onCheckForUpdates,
                        onOpenGitHubReleases = onOpenGitHubReleasePage
                    )
                )
            }
        }
    }

    if (showGuideSheet) {
        PlayerGuideSheet(
            playerState = playerState,
            settings = settings,
            isInteractivePreviewFallback = playerState.uri.isBlank(),
            hasCompletedWalkthrough = hasCompletedWalkthrough,
            castState = castState,
            onPlayWalkthrough = { startFeatureId ->
                showGuideSheet = false
                onPlayWalkthrough(startFeatureId)
            },
            onDismiss = { showGuideSheet = false }
        )
    }

    if (showClearLogsConfirm) {
        PrismDialog(onDismissRequest = { showClearLogsConfirm = false }) {
            Text(
                text = "Clear Diagnostic Logs?",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "This permanently removes all local diagnostic logs and crash reports stored on this device.",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    style = PrismButtonStyle.TONAL,
                    onClick = { showClearLogsConfirm = false },
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Clear Logs",
                    style = PrismButtonStyle.DESTRUCTIVE,
                    onClick = {
                        showClearLogsConfirm = false
                        onClearDiagnosticLogs()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = PrismTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            color = colors.textMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        PrismCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            content = content
        )
    }
}

@Composable
internal fun <T> SettingsChipRow(
    label: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    useMonospace: Boolean = true
) {
    val colors = PrismTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleSmall
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                PrismChip(
                    label = labelOf(option),
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    useMonospace = useMonospace,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.surfaceContainer,
                uncheckedBorderColor = colors.border
            )
        )
    }
}

@Composable
internal fun SettingsActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    accentSoft: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary
        )
    }
}

@Composable
internal fun SmallSquareIconAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tint: Color = PrismTheme.colors.textPrimary
) {
    val colors = PrismTheme.colors
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surface)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else colors.textMuted.copy(alpha = 0.35f),
            modifier = Modifier.size(16.dp)
        )
    }
}

data class SearchableSettingItem(
    val title: String,
    val subtitle: String,
    val categoryLabel: String,
    val keywords: List<String>,
    val onClick: () -> Unit
)
