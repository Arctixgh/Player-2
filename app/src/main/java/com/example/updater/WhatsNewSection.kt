package com.example.updater

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismDialog
import com.example.ui.components.PrismDivider
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismTheme

enum class RecentUpdateActionType(val label: String) {
    OPEN_FEATURE_GUIDE("Open Guide"),
    OPEN_ONLINE_STREAM("Try Network Stream"),
    OPEN_HUD_SETTINGS("HUD Settings"),
    OPEN_PLAYER_SETTINGS("Player Settings"),
    OPEN_IPTV("Open Live TV"),
    CHECK_UPDATES("Check Updates")
}

enum class WhatsNewCatalogSource {
    GITHUB_LIVE,
    CACHED,
    LOCAL_FALLBACK
}

data class RecentUpdateRelease(
    val version: String,
    val tagLabel: String,
    val title: String,
    val summary: String,
    val highlights: List<String>,
    val actionType: RecentUpdateActionType,
    val formattedDate: String = "",
    val publishedAtIso: String = "",
    val htmlUrl: String = "",
    val isRemote: Boolean = false
)

data class WhatsNewCatalogState(
    val releases: List<RecentUpdateRelease> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasLoadedRemoteOnce: Boolean = false,
    val currentPage: Int = 0,
    val hasMorePages: Boolean = false,
    val lastSyncedEpochMs: Long = 0L,
    val source: WhatsNewCatalogSource = WhatsNewCatalogSource.LOCAL_FALLBACK,
    val errorMessage: String? = null
)

object WhatsNewReleaseMapper {
    private val markdownLinkRegex = Regex("\\[([^\\]]+)]\\(([^)]+)\\)")
    private val boldItalicRegex = Regex("(\\*\\*|__|~~|`)")
    private val headingPrefixRegex = Regex("^#{1,6}\\s*")
    private val bulletPrefixRegex = Regex("^([-*+•]|\\d+[.)])\\s+")
    private val leadingVersionTitleRegex = Regex(
        "^(?:PrismPlay\\s+)?v?\\d+\\.\\d+(?:\\.\\d+)*(?:-[0-9A-Za-z._-]+)?\\s*[-:—–|]*\\s*",
        RegexOption.IGNORE_CASE
    )

    fun fromGitHubRelease(release: GitHubReleaseInfo): RecentUpdateRelease {
        val rawBodyLines = release.changelog
            .replace("\r\n", "\n")
            .split('\n')
            .map { it.trim() }

        val cleanedHighlights = rawBodyLines
            .filter { line ->
                line.isNotBlank() &&
                    !line.startsWith("---") &&
                    !line.startsWith("***") &&
                    !line.startsWith("Full Changelog:", ignoreCase = true) &&
                    !line.startsWith("**Full Changelog**", ignoreCase = true)
            }
            .mapNotNull { line ->
                val noHeading = line.replace(headingPrefixRegex, "").trim()
                val noBullet = noHeading.replace(bulletPrefixRegex, "").trim()
                val plain = stripMarkdown(noBullet)
                plain.takeIf { it.length >= 4 && !it.startsWith("https://", ignoreCase = true) }
            }
            .distinct()
            .take(6)

        val resolvedHighlights = if (cleanedHighlights.isNotEmpty()) {
            cleanedHighlights
        } else {
            val fallbackText = stripMarkdown(release.changelog).ifBlank {
                "Performance improvements, stability updates, and bug fixes."
            }
            listOf(fallbackText)
        }

        val cleanedRawTitle = stripMarkdown(release.title)
            .replace(leadingVersionTitleRegex, "")
            .trim()
        val resolvedTitle = when {
            cleanedRawTitle.length >= 4 -> cleanedRawTitle
            release.title.isNotBlank() &&
                !release.title.equals("v${release.versionName}", ignoreCase = true) &&
                !release.title.equals(release.versionName, ignoreCase = true) -> stripMarkdown(release.title)
            else -> resolvedHighlights.firstOrNull()?.take(72) ?: "PrismPlay v${release.versionName}"
        }

        val resolvedSummary = resolvedHighlights.firstOrNull()
            ?: "Release v${release.versionName} published on ${release.formattedReleaseDate}"

        val combinedText = "$resolvedTitle ${resolvedHighlights.joinToString(" ")}".lowercase()
        val semVer = SemanticVersion.parseOrNull(release.versionName)
        val tagLabel = when {
            semVer != null && semVer.minor == 0 && semVer.patch == 0 && semVer.major >= 1 -> "MAJOR"
            combinedText.contains("fix") ||
                combinedText.contains("bug") ||
                combinedText.contains("crash") ||
                combinedText.contains("overlap") ||
                combinedText.contains("patch") -> "FIX"
            combinedText.contains("new") ||
                combinedText.contains("add") ||
                combinedText.contains("introduc") ||
                combinedText.contains("design") ||
                combinedText.contains("feature") -> "FEATURE"
            else -> "IMPROVED"
        }

        val actionType = when {
            combinedText.contains("iptv") ||
                combinedText.contains("m3u") ||
                combinedText.contains("channel") ||
                combinedText.contains("epg") -> RecentUpdateActionType.OPEN_IPTV
            combinedText.contains("stream") ||
                combinedText.contains("hls") ||
                combinedText.contains("dash") ||
                combinedText.contains("drm") -> RecentUpdateActionType.OPEN_ONLINE_STREAM
            combinedText.contains("hud") ||
                combinedText.contains("mini") ||
                combinedText.contains("theme") -> RecentUpdateActionType.OPEN_HUD_SETTINGS
            combinedText.contains("guide") ||
                combinedText.contains("walkthrough") -> RecentUpdateActionType.OPEN_FEATURE_GUIDE
            combinedText.contains("update") -> RecentUpdateActionType.CHECK_UPDATES
            else -> RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        }

        return RecentUpdateRelease(
            version = release.versionName,
            tagLabel = tagLabel,
            title = resolvedTitle,
            summary = resolvedSummary,
            highlights = resolvedHighlights,
            actionType = actionType,
            formattedDate = release.formattedReleaseDate,
            publishedAtIso = release.publishedAtIso,
            htmlUrl = release.htmlUrl,
            isRemote = true
        )
    }

    private fun stripMarkdown(input: String): String {
        return input
            .replace(markdownLinkRegex, "$1")
            .replace(boldItalicRegex, "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

object RecentUpdatesCatalog {
    val entries: List<RecentUpdateRelease> = listOf(
        RecentUpdateRelease(
            version = "3.77.0",
            tagLabel = "ENHANCEMENT",
            title = "Free-Position Floating Video PiP Window",
            summary = "Freely position the in-app floating video PiP window anywhere on screen without automatic corner snapping",
            highlights = listOf(
                "Removed automatic four-corner snapping so the floating video stays exactly where dropped.",
                "Added smooth zero-lag dragging with strict screen-boundary clamping across all usable screen areas.",
                "Preserved dropped PiP position across in-app navigation, window resizing, and device rotation."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.76.0",
            tagLabel = "FEATURE",
            title = "Multi-Source Playlist Merging & Customizable Category Favorites",
            summary = "Advanced multi-source playlist merging with duplicate deduplication, customizable category favorites drawer, and adaptive two-pane polish",
            highlights = listOf(
                "Added multi-source playlist merging and duplicate deduplication engine.",
                "Introduced customizable category favorites drawer for instant channel filtering.",
                "Optimized responsive two-pane layouts for phones and foldables."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.75.0",
            tagLabel = "UPDATE",
            title = "PrismPlay Version 3.75.0 Stable Release",
            summary = "Latest stable update with enhanced player stability, optimized streaming performance, and refined UI responsiveness",
            highlights = listOf(
                "Upgraded core media playback stability and buffer management.",
                "Enhanced UI responsiveness across all screen sizes and device orientations.",
                "Polished playback controls and updated Whats New catalog."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.73.1",
            tagLabel = "FIX",
            title = "Compact Initial PiP Layout & Metadata Scaling Fix",
            summary = "Optimized initial compact floating PiP window layout to display channel name and LIVE badge perfectly without clipping",
            highlights = listOf(
                "Upgraded in-app floating PiP controls overlay to use a responsive vertical Column layout with SpaceBetween.",
                "Ensured channel title, LIVE badge, and progress indicators display crisply and unclipped in both initial compact and expanded states.",
                "Tuned compact button sizing and padding to maintain 48dp touch targets while maximizing readable metadata space."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.73.0",
            tagLabel = "FEATURE",
            title = "Advanced Cloud Sync Vault & Interactive Gesture Guide",
            summary = "New cross-device cloud sync backup hub and interactive gesture walkthrough studio",
            highlights = listOf(
                "Added Advanced Cloud Sync & Watch History Backup Hub for cross-device synchronization.",
                "Introduced Interactive Gesture Guide walkthrough studio for mastering player shortcuts and edge slides.",
                "Optimized responsive two-pane layout support and touch responsiveness across portrait and landscape."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.72.1",
            tagLabel = "FIX",
            title = "Compact In-App PiP Channel & LIVE Label Fix",
            summary = "Fixed initial compact floating PiP window clipping channel title and LIVE badge at the bottom edge",
            highlights = listOf(
                "Replaced fixed-height PiP controls Column with a responsive Box overlay so compact PiP never clips bottom metadata.",
                "Tuned initial compact PiP dimensions (232dp width) and compact button visuals while preserving 48dp touch targets.",
                "Added crisp pill styling and progress-bar clearance for the channel name and LIVE status badge."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.72.0",
            tagLabel = "NAVIGATION",
            title = "Ultra-Smooth Pager Pre-Caching & Spring Fling Physics",
            summary = "Enhanced swipeable screen navigation with offscreen page pre-caching and custom spring fling snap physics",
            highlights = listOf(
                "Increased HorizontalPager offscreen pre-caching limit for instant zero-latency tab switching.",
                "Integrated spring-backed custom fling behavior for butter-smooth snap physics.",
                "Optimized responsive two-pane layout support and touch responsiveness across portrait and landscape."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.71.0",
            tagLabel = "STUDIO",
            title = "Dynamic Theme Studio & Live Color Preview Builder",
            summary = "Dedicated Theme Studio with live component preview, color palette presets, and navigation spring physics tuning",
            highlights = listOf(
                "Added Dynamic Theme Studio with real-time component color preview stage.",
                "Included instant preset palette selectors and swipeable navigation spring physics tuning controls.",
                "Optimized adaptive two-pane layout support across portrait and landscape viewports."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.70.0",
            tagLabel = "ANIMATION",
            title = "Predictive Back Animations & Spring Physics Pane-Switching",
            summary = "Fluid predictive back gesture animations and bouncy spring physics for butter-smooth pane navigation",
            highlights = listOf(
                "Integrated spring physics and page-transformation scaling/alpha effects in HorizontalPager.",
                "Upgraded main screen transitions and back navigation with spring-based motion and depth scaling.",
                "Enhanced predictive back touch responsiveness across portrait and landscape viewports."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.69.0",
            tagLabel = "PERFORMANCE",
            title = "Hardware-Accelerated HorizontalPager Tab Paging",
            summary = "Upgraded primary tab swiping to Jetpack Compose HorizontalPager for butter-smooth, zero-lag physics",
            highlights = listOf(
                "Integrated Compose HorizontalPager for primary screen navigation (Home, Library, Online, IPTV).",
                "Synchronized pager and bottom navigation seamlessly with spring physics and zero frame drops.",
                "Optimized responsive two-pane layout support and touch responsiveness across portrait and landscape."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.68.0",
            tagLabel = "NAVIGATION",
            title = "Swipeable Screen Navigation & Gesture Tabs",
            summary = "Smooth horizontal edge-to-edge screen swapping between Home, Library, Online, and IPTV tabs",
            highlights = listOf(
                "Added horizontal swipe gesture navigation across primary main screens for instant tab switching.",
                "Optimized responsive two-pane layout support and smooth animated transitions in portrait and landscape.",
                "Focused performance and touch feedback polish across all primary viewing destinations."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.67.0",
            tagLabel = "CASTING",
            title = "Refreshed TV Casting & Quick Controls Sheet",
            summary = "Cleaner portrait/landscape Cast stage, filterable receiver picker & instant remote controls",
            highlights = listOf(
                "Added Cast Quick Controls sheet with 1-tap Play/Pause, ±15s skip, TV volume/mute slider, and live protocol & disconnect mode switching.",
                "Refreshed Cast Device Picker & Active Cast Stage for portrait and landscape phones with protocol filter pills and 48dp accessible touch targets.",
                "Updated Settings -> TV Casting with a live Wireless Device Sync card and instant Quick Controls & Pick TV shortcuts."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.66.0",
            tagLabel = "FEATURE",
            title = "Unified Hub Access Across Player, Settings & Live TV",
            summary = "Direct access to PiP & Background Audio Hub, Gestures & Speed Hub, and EPG & Zapper Hub",
            highlights = listOf(
                "Wired PiP & Background Audio Hub into Player Tools, Settings, Mini Audio Bar, Audio-Only quick controls, and Floating In-App PiP.",
                "Added Gestures & Speed Hub in Player Tools & Settings, plus 1-tap EPG & Zapper Hub in IPTV Studio and Live TV player tools."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.65.0",
            tagLabel = "FEATURE",
            title = "Multi-Window PiP & Background Audio Queue Hub",
            summary = "Dedicated action hub for floating PiP windows, background audio persistence & queue management",
            highlights = listOf(
                "Added a comprehensive Multi-Window PiP & Background Audio Queue Hub with dedicated action screens.",
                "Features live background queue management, track shuffling, one-tap item jumping, and multi-window floating PiP persistence optimized for portrait and landscape phones."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.64.0",
            tagLabel = "FIX",
            title = "Robust Hardware Decoder Fallback & Recovery",
            summary = "Automatic secondary recovery step switching to software preferred decoding on persistent decoder failure",
            highlights = listOf(
                "Upgraded decoder recovery to automatically transition from hardware MediaCodec to software preferred decoding and 480p safe profile upon persistent decode errors.",
                "Prevents codec exception crashes on high-profile HEVC streams and ensures seamless playback resilience."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.63.0",
            tagLabel = "FIX",
            title = "Hardware Decoder Crash Auto-Software Fallback",
            summary = "Automatic fallback to software/FFmpeg decoding on MediaCodec decoder failure",
            highlights = listOf(
                "Added bulletproof resilience against hardware MediaCodec decoding crashes (such as MediaTek/Qualcomm HEVC 10-bit decoder failures).",
                "Automatically steps down to software preferred decoding and retries playback seamlessly without interrupting the user."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.62.0",
            tagLabel = "IMPROVED",
            title = "Network Stream Quick Strip Side Gaps",
            summary = "Refined horizontal stream strip padding matching IPTV style side gaps",
            highlights = listOf(
                "Polished the horizontal quick stream selection strip in Network Stream to respect clean side gap margins instead of spanning full edge-to-edge width.",
                "Aligns seamlessly with IPTV quick strip and card padding conventions across portrait and landscape phone layouts."
            ),
            actionType = RecentUpdateActionType.OPEN_ONLINE_STREAM
        ),
        RecentUpdateRelease(
            version = "3.61.0",
            tagLabel = "FEATURE",
            title = "IPTV EPG Channel Zapper & Quick Discovery Hub",
            summary = "1-tap quick zapping, live EPG now & next program viewer",
            highlights = listOf(
                "Added a comprehensive IPTV EPG Channel Zapper & Quick Discovery Hub with dedicated action screens.",
                "Features 1-tap quick channel zapping strips, live EPG now/next program timelines, and instant category filters optimized for portrait and landscape phone viewing."
            ),
            actionType = RecentUpdateActionType.OPEN_IPTV
        ),
        RecentUpdateRelease(
            version = "3.60.0",
            tagLabel = "FEATURE",
            title = "Advanced Playback Gestures & Speed Hub",
            summary = "Dedicated action screen, 1-tap quick speed presets & gesture controls",
            highlights = listOf(
                "Added a comprehensive Advanced Video Playback Gestures and Speed Control Hub with dedicated action screens.",
                "Features 1-tap quick speed presets (0.5x to 3.0x), adjustable seek jump durations, gesture sensitivity sliders, and quick floating control strips optimized for portrait and landscape phone layouts."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.59.0",
            tagLabel = "FEATURE",
            title = "Optimized PiP Transition & Paused Exit",
            summary = "Lag-free PiP state handling & smart back-press exit when paused",
            highlights = listOf(
                "Optimized Picture-in-Picture transition state handling for smooth, lag-free entry, exit, and return flow back to the main activity.",
                "Pressing back while a video is paused now exits the player normally without triggering in-app PiP."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.58.0",
            tagLabel = "NEW",
            title = "Subtitle & Audio Track Management Hub",
            summary = "One-tap quick switching, sync offset shortcuts & font presets",
            highlights = listOf(
                "Added comprehensive Subtitle and Audio Track management hubs in the unified player menu with one-tap quick switching and preset language filters.",
                "Added lightning-fast sync offset shortcuts (-500ms, -100ms, 0, +100ms, +500ms), 200% audio boost, and live preview of caption typography in portrait and landscape."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.57.0",
            tagLabel = "NEW",
            title = "Library Browse Speed & Quick Actions",
            summary = "One-tap Play All, Shuffle, and 1-tap Sort cycle chip",
            highlights = listOf(
                "Added a lightning-fast quick action bar in Video & Audio Library with direct Play All and Shuffle All playback buttons.",
                "Added a 1-tap Sort cycle chip to instantly cycle through Recently Added, Title (A-Z), Duration, and File Size without opening menus."
            ),
            actionType = RecentUpdateActionType.OPEN_FEATURE_GUIDE
        ),
        RecentUpdateRelease(
            version = "3.56.0",
            tagLabel = "FEATURE",
            title = "Instant Lag-Free System PiP",
            summary = "Smooth, buttery PiP entry when leaving the app or exiting video",
            highlights = listOf(
                "Upgraded system Picture-in-Picture entry eligibility and window parameter syncing for instant, lag-free transitions when leaving the app.",
                "Enables seamless auto-enter PiP instantly whether playing or paused without any stutter or frame drop."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.55.0",
            tagLabel = "FEATURE",
            title = "Auto-Minimize to In-App PiP",
            summary = "Pressing back from the player minimizes video to floating PiP instantly",
            highlights = listOf(
                "Pressing back while watching a video now automatically minimizes playback into the interactive in-app floating PiP window instead of stopping.",
                "Keep listening and watching your videos seamlessly while browsing the home, library, and settings."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.54.0",
            tagLabel = "FEATURE",
            title = "Upgraded Floating PiP",
            summary = "Seek ±10s, corner snapping, resize & tidy landscape bounds",
            highlights = listOf(
                "Added 10-second seek back/forward buttons and left/right double-tap seeking directly inside the in-app floating PiP window.",
                "Added magnetic corner snapping on drag release, a one-tap Compact/Expanded resize toggle, and tidy bounds across portrait and landscape."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.53.0",
            tagLabel = "FEATURE",
            title = "Instant Resume Last Card",
            summary = "One-tap Resume, Restart & Dismiss actions on Home",
            highlights = listOf(
                "Upgraded Home Continue Watching with an adaptive Resume Last hero card featuring instant Resume, Restart, and Dismiss controls.",
                "Switches automatically between a stacked portrait layout and a compact horizontal band in phone landscape."
            ),
            actionType = RecentUpdateActionType.OPEN_FEATURE_GUIDE
        ),
        RecentUpdateRelease(
            version = "3.52.0",
            tagLabel = "FEATURE",
            title = "What's New & Recent Updates",
            summary = "Interactive release notes right inside Software Updates",
            highlights = listOf(
                "Added an interactive What's New timeline showing recently shipped PrismPlay features and fixes.",
                "Expand any version to read highlights, copy release notes, or jump straight to try the updated feature."
            ),
            actionType = RecentUpdateActionType.OPEN_FEATURE_GUIDE
        ),
        RecentUpdateRelease(
            version = "3.51.0",
            tagLabel = "FEATURE",
            title = "Smart Stream Composer",
            summary = "Recent stream URLs strip, clipboard auto-parse & animated badge",
            highlights = listOf(
                "Added a horizontal scrolling strip of recent online stream URLs above the composer for one-tap reloading.",
                "Auto-detects and parses valid stream URLs from your clipboard when opening Network Stream.",
                "Added smooth fade-in and pulse animation to the Smart Paste-and-Play protocol badge."
            ),
            actionType = RecentUpdateActionType.OPEN_ONLINE_STREAM
        ),
        RecentUpdateRelease(
            version = "3.50.3",
            tagLabel = "FEATURE",
            title = "Smart Paste-and-Play",
            summary = "Instant clipboard stream card with protocol badge",
            highlights = listOf(
                "Surfaces a one-tap Smart Paste-and-Play card above the composer with automatic HLS, DASH, RTSP, and MP4 detection."
            ),
            actionType = RecentUpdateActionType.OPEN_ONLINE_STREAM
        ),
        RecentUpdateRelease(
            version = "3.50.2",
            tagLabel = "IMPROVED",
            title = "Direct Standard HUD Controls",
            summary = "Bottom HUD buttons jump straight to their menu sections",
            highlights = listOf(
                "Tapping Audio, Subs, Video, or Tools buttons in the Standard HUD bar now opens directly to the matching tab."
            ),
            actionType = RecentUpdateActionType.OPEN_HUD_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.50.1",
            tagLabel = "FIX",
            title = "Gesture, Zoom & Rotation",
            summary = "Smoother pinch-zoom, HUD auto-hide & orientation switches",
            highlights = listOf(
                "Hardened gesture conflict handling, zoom transforms, and flicker-free transitions between portrait and landscape."
            ),
            actionType = RecentUpdateActionType.OPEN_PLAYER_SETTINGS
        ),
        RecentUpdateRelease(
            version = "3.50.0",
            tagLabel = "FEATURE",
            title = "IPTV Quick-Access Strip",
            summary = "Favorites, Recent, and Resume Last bar in Live TV",
            highlights = listOf(
                "Added a compact adaptive quick-access strip for Favorites, Recent channels, and Resume Last across portrait and landscape."
            ),
            actionType = RecentUpdateActionType.OPEN_IPTV
        )
    )

    fun resolveReleases(updateState: AppUpdateUiState): List<RecentUpdateRelease> {
        val dynamic = updateState.whatsNewState.releases
        if (dynamic.isNotEmpty()) {
            val latest = updateState.latestRelease
            if (latest != null && !latest.isDraft && !latest.isPrerelease &&
                dynamic.none { SemanticVersion.parseOrNull(it.version) == SemanticVersion.parseOrNull(latest.versionName) }
            ) {
                return listOf(WhatsNewReleaseMapper.fromGitHubRelease(latest)) + dynamic
            }
            return dynamic
        }
        val latest = updateState.latestRelease
        if (latest != null && !latest.isDraft && !latest.isPrerelease) {
            return listOf(WhatsNewReleaseMapper.fromGitHubRelease(latest)) + entries
        }
        return entries
    }

    fun currentRelease(
        installedVersion: String = BuildConfig.VERSION_NAME,
        releases: List<RecentUpdateRelease> = entries
    ): RecentUpdateRelease {
        val pool = releases.ifEmpty { entries }
        val installedSemVer = SemanticVersion.parseOrNull(installedVersion)
        return pool.firstOrNull { entry ->
            entry.version == installedVersion ||
                (installedSemVer != null && SemanticVersion.parseOrNull(entry.version) == installedSemVer)
        } ?: pool.first()
    }

    fun formatReleaseNotesText(entry: RecentUpdateRelease): String = buildString {
        val dateSuffix = entry.formattedDate.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        appendLine("PrismPlay v${entry.version}$dateSuffix — ${entry.title}")
        entry.highlights.forEach { bullet ->
            appendLine("• $bullet")
        }
    }.trim()
}

data class WhatsNewCallbacks(
    val onOpenFeatureGuide: () -> Unit = {},
    val onOpenOnlineStream: () -> Unit = {},
    val onOpenHudSettings: () -> Unit = {},
    val onOpenPlayerSettings: () -> Unit = {},
    val onOpenIptv: () -> Unit = {},
    val onCheckForUpdates: () -> Unit = {},
    val onOpenGitHubReleases: () -> Unit = {},
    val onRefreshCatalog: () -> Unit = {},
    val onLoadMoreReleases: () -> Unit = {},
    val onEnsureCatalogLoaded: () -> Unit = {},
    val onOpenReleaseUrl: (String) -> Unit = {}
)

internal fun dispatchWhatsNewAction(
    actionType: RecentUpdateActionType,
    callbacks: WhatsNewCallbacks
) {
    when (actionType) {
        RecentUpdateActionType.OPEN_FEATURE_GUIDE -> callbacks.onOpenFeatureGuide()
        RecentUpdateActionType.OPEN_ONLINE_STREAM -> callbacks.onOpenOnlineStream()
        RecentUpdateActionType.OPEN_HUD_SETTINGS -> callbacks.onOpenHudSettings()
        RecentUpdateActionType.OPEN_PLAYER_SETTINGS -> callbacks.onOpenPlayerSettings()
        RecentUpdateActionType.OPEN_IPTV -> callbacks.onOpenIptv()
        RecentUpdateActionType.CHECK_UPDATES -> callbacks.onCheckForUpdates()
    }
}

@Composable
internal fun WhatsNewRecentUpdatesCard(
    updateState: AppUpdateUiState,
    callbacks: WhatsNewCallbacks,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val catalogState = updateState.whatsNewState
    val releases = remember(
        catalogState.releases,
        updateState.latestRelease
    ) {
        RecentUpdatesCatalog.resolveReleases(updateState)
    }

    LaunchedEffect(Unit) {
        callbacks.onEnsureCatalogLoaded()
    }

    var expandedVersion by remember(updateState.installedVersionName, releases.firstOrNull()?.version) {
        mutableStateOf(
            RecentUpdatesCatalog.currentRelease(
                installedVersion = updateState.installedVersionName,
                releases = releases
            ).version
        )
    }

    val sourceLabel = when (catalogState.source) {
        WhatsNewCatalogSource.GITHUB_LIVE -> "GitHub Live"
        WhatsNewCatalogSource.CACHED -> "Cached Sync"
        WhatsNewCatalogSource.LOCAL_FALLBACK -> if (catalogState.releases.isEmpty()) "Offline Archive" else "Cached"
    }

    PrismCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_whats_new_card"),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        if (catalogState.isLoading && catalogState.releases.isEmpty()) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "What's New",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            PrismBadge(
                                text = "v${updateState.installedVersionName}",
                                color = colors.accent,
                                containerColor = colors.accentSoft
                            )
                            PrismBadge(
                                text = sourceLabel,
                                color = if (catalogState.source == WhatsNewCatalogSource.GITHUB_LIVE) colors.success else colors.textSecondary,
                                containerColor = colors.surfaceSubtle,
                                modifier = Modifier.testTag("whats_new_source_badge")
                            )
                        }
                        Text(
                            text = if (catalogState.isLoading) {
                                "Syncing release notes from GitHub Releases..."
                            } else {
                                "Live GitHub Releases catalog • tap any version to inspect"
                            },
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceSubtle)
                            .clickable(enabled = !catalogState.isLoading) {
                                callbacks.onRefreshCatalog()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("whats_new_refresh_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (catalogState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh What's New from GitHub",
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceSubtle)
                            .clickable {
                                val allNotes = releases.joinToString("\n\n") {
                                    RecentUpdatesCatalog.formatReleaseNotesText(it)
                                }
                                clipboard.setText(AnnotatedString(allNotes))
                                Toast.makeText(context, "Copied recent release notes", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("whats_new_copy_all_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_content_copy),
                            contentDescription = "Copy all recent release notes",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (!catalogState.errorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.warningSoft)
                        .border(1.dp, colors.warning.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("whats_new_error_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = catalogState.errorMessage,
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontFamily = PlusJakartaFontFamily,
                        modifier = Modifier.weight(1f)
                    )
                    PrismButton(
                        text = "Retry",
                        style = PrismButtonStyle.TONAL,
                        onClick = callbacks.onRefreshCatalog,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("whats_new_retry_button")
                    )
                }
            }

            if (updateState.isUpdateAvailable && updateState.latestRelease != null) {
                val remoteRelease = updateState.latestRelease
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft.copy(alpha = 0.5f))
                        .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PrismBadge(
                            text = "INCOMING v${remoteRelease.versionName}",
                            color = colors.accent,
                            containerColor = colors.surfaceElevated
                        )
                        Text(
                            text = remoteRelease.formattedReleaseDate,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                    Text(
                        text = remoteRelease.changelog,
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                releases.forEach { entry ->
                    val isExpanded = expandedVersion == entry.version
                    val installedSemVer = SemanticVersion.parseOrNull(updateState.installedVersionName)
                    val entrySemVer = SemanticVersion.parseOrNull(entry.version)
                    val isCurrent = entry.version == updateState.installedVersionName ||
                        (installedSemVer != null && entrySemVer == installedSemVer)
                    RecentUpdateAccordionRow(
                        entry = entry,
                        isCurrent = isCurrent,
                        isExpanded = isExpanded,
                        onToggleExpand = {
                            expandedVersion = if (isExpanded) "" else entry.version
                        },
                        onRunAction = {
                            dispatchWhatsNewAction(entry.actionType, callbacks)
                        },
                        onCopyEntry = {
                            clipboard.setText(
                                AnnotatedString(RecentUpdatesCatalog.formatReleaseNotesText(entry))
                            )
                            Toast.makeText(
                                context,
                                "Copied v${entry.version} release notes",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onOpenReleasePage = if (entry.htmlUrl.isNotBlank()) {
                            {
                                callbacks.onOpenReleaseUrl(entry.htmlUrl)
                            }
                        } else null
                    )
                }
            }

            if (catalogState.hasMorePages) {
                PrismButton(
                    text = if (catalogState.isLoadingMore) "Loading Older Releases..." else "Load Older Releases",
                    icon = if (catalogState.isLoadingMore) null else Icons.Default.Refresh,
                    style = PrismButtonStyle.OUTLINED,
                    enabled = !catalogState.isLoadingMore && !catalogState.isLoading,
                    onClick = callbacks.onLoadMoreReleases,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whats_new_load_more_button")
                )
            }

            PrismDivider()

            PrismButton(
                text = "View All Releases on GitHub",
                icon = ImageVector.vectorResource(R.drawable.ic_m_open_in_new),
                style = PrismButtonStyle.TONAL,
                onClick = callbacks.onOpenGitHubReleases,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whats_new_github_releases_button")
            )
        }
    }
}

@Composable
private fun RecentUpdateAccordionRow(
    entry: RecentUpdateRelease,
    isCurrent: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onRunAction: () -> Unit,
    onCopyEntry: () -> Unit,
    onOpenReleasePage: (() -> Unit)? = null
) {
    val colors = PrismTheme.colors
    val badgeColor = when {
        isCurrent -> colors.accent
        entry.tagLabel == "FIX" -> colors.success
        entry.tagLabel == "MAJOR" -> colors.warning
        else -> colors.secondaryAccent
    }
    val badgeBg = when {
        isCurrent -> colors.accentSoft
        entry.tagLabel == "FIX" -> colors.successSoft
        entry.tagLabel == "MAJOR" -> colors.warningSoft
        else -> colors.secondaryAccent.copy(alpha = 0.16f)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceSubtle,
        border = BorderStroke(
            width = 1.dp,
            color = if (isExpanded) colors.accent.copy(alpha = 0.45f) else colors.borderSubtle
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("whats_new_release_${entry.version}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "v${entry.version}",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                            PrismBadge(
                                text = if (isCurrent) "CURRENT" else entry.tagLabel,
                                color = badgeColor,
                                containerColor = badgeBg
                            )
                        }
                        if (entry.formattedDate.isNotBlank()) {
                            Text(
                                text = entry.formattedDate,
                                color = colors.textMuted,
                                fontSize = 10.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }
                    Text(
                        text = entry.title,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OutfitFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!isExpanded) {
                        Text(
                            text = entry.summary,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }
                }

                Icon(
                    imageVector = ImageVector.vectorResource(
                        if (isExpanded) R.drawable.ic_m_expand_less else R.drawable.ic_m_expand_more
                    ),
                    contentDescription = if (isExpanded) "Collapse v${entry.version}" else "Expand v${entry.version}",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrismDivider()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        entry.highlights.forEach { bullet ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                                Text(
                                    text = bullet,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    fontFamily = PlusJakartaFontFamily
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PrismButton(
                            text = entry.actionType.label,
                            icon = Icons.Default.PlayArrow,
                            style = PrismButtonStyle.TONAL,
                            onClick = onRunAction,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("whats_new_action_${entry.version}")
                        )
                        PrismButton(
                            text = "Copy",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_content_copy),
                            style = PrismButtonStyle.OUTLINED,
                            onClick = onCopyEntry,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                            modifier = Modifier.testTag("whats_new_copy_${entry.version}")
                        )
                        if (onOpenReleasePage != null) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceElevated)
                                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(10.dp))
                                    .clickable(onClick = onOpenReleasePage)
                                    .padding(horizontal = 10.dp, vertical = 9.dp)
                                    .testTag("whats_new_open_url_${entry.version}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_open_in_new),
                                    contentDescription = "Open v${entry.version} on GitHub",
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WhatsNewDialog(
    installedVersionName: String,
    callbacks: WhatsNewCallbacks,
    onDismiss: () -> Unit,
    updateState: AppUpdateUiState = AppUpdateUiState(installedVersionName = installedVersionName)
) {
    val colors = PrismTheme.colors
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val releases = remember(updateState.whatsNewState.releases, updateState.latestRelease) {
        RecentUpdatesCatalog.resolveReleases(updateState)
    }
    val current = remember(installedVersionName, releases) {
        RecentUpdatesCatalog.currentRelease(installedVersionName, releases)
    }

    LaunchedEffect(Unit) {
        callbacks.onEnsureCatalogLoaded()
    }

    PrismDialog(onDismissRequest = onDismiss) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactHeight = maxHeight < 460.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whats_new_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "What's New",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = OutfitFontFamily
                            )
                            PrismBadge(
                                text = "v${current.version}",
                                color = colors.accent,
                                containerColor = colors.accentSoft
                            )
                        }
                        Text(
                            text = current.title,
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = if (isCompactHeight) 180.dp else 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    releases.take(5).forEach { entry ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceSubtle)
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "v${entry.version}",
                                        color = colors.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                    Text(
                                        text = "• ${entry.title}",
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (entry.formattedDate.isNotBlank()) {
                                    Text(
                                        text = entry.formattedDate,
                                        color = colors.textMuted,
                                        fontSize = 10.sp,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            }
                            entry.highlights.forEach { bullet ->
                                Text(
                                    text = "• $bullet",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontFamily = PlusJakartaFontFamily
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PrismButton(
                        text = "Copy",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_content_copy),
                        style = PrismButtonStyle.TONAL,
                        onClick = {
                            val summary = releases.take(5).joinToString("\n\n") {
                                RecentUpdatesCatalog.formatReleaseNotesText(it)
                            }
                            clipboard.setText(AnnotatedString(summary))
                            Toast.makeText(context, "Copied release notes", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("whats_new_dialog_copy_button")
                    )
                    PrismButton(
                        text = current.actionType.label,
                        icon = Icons.Default.PlayArrow,
                        style = PrismButtonStyle.PRIMARY,
                        onClick = {
                            onDismiss()
                            dispatchWhatsNewAction(current.actionType, callbacks)
                        },
                        modifier = Modifier
                            .weight(1.35f)
                            .testTag("whats_new_dialog_action_button")
                    )
                }
            }
        }
    }
}
