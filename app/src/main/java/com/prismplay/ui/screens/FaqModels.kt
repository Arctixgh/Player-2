package com.prismplay.ui.screens

import com.prismplay.BuildConfig
import com.prismplay.updater.AppUpdateConfig
import java.util.Locale

/**
 * Stable category identifiers for PrismPlay's in-app FAQ.
 */
enum class FaqCategoryId(val title: String) {
    GETTING_STARTED("Getting Started"),
    ONLINE_STREAMING("Online Streaming"),
    IPTV("IPTV"),
    DISCOVER("Discover"),
    PLAYLISTS("Playlists"),
    PLAYER("Video and Audio Player"),
    APPEARANCE("Appearance and Customization"),
    TROUBLESHOOTING("Troubleshooting"),
    PRIVACY_SECURITY("Privacy and Security"),
    UPDATES_SUPPORT("Updates and Support")
}

/**
 * Structured FAQ entry supporting multiline paragraphs, bullet lists,
 * an optional verified external link, and extra search keywords.
 */
data class FaqItem(
    val id: String,
    val question: String,
    val answerParagraphs: List<String>,
    val bullets: List<String> = emptyList(),
    val linkLabel: String? = null,
    val linkUrl: String? = null,
    val keywords: List<String> = emptyList()
)

/**
 * Grouped FAQ category containing ordered questions.
 */
data class FaqCategory(
    val id: FaqCategoryId,
    val subtitle: String,
    val items: List<FaqItem>
)

/**
 * Reusable, case-insensitive FAQ search filter that preserves category order.
 */
object FaqSearchEngine {
    fun filterCategories(
        categories: List<FaqCategory>,
        rawQuery: String
    ): List<FaqCategory> {
        val normalized = rawQuery.trim().lowercase(Locale.US)
        if (normalized.isEmpty()) return categories

        val tokens = normalized.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return categories

        return categories.mapNotNull { category ->
            val categoryTitle = category.id.title.lowercase(Locale.US)
            val categoryMatchesAll = tokens.all { categoryTitle.contains(it) }
            val matchingItems = if (categoryMatchesAll) {
                category.items
            } else {
                category.items.filter { item ->
                    val haystack = buildString {
                        append(categoryTitle)
                        append(' ')
                        append(item.question.lowercase(Locale.US))
                        append(' ')
                        item.answerParagraphs.forEach {
                            append(it.lowercase(Locale.US))
                            append(' ')
                        }
                        item.bullets.forEach {
                            append(it.lowercase(Locale.US))
                            append(' ')
                        }
                        item.keywords.forEach {
                            append(it.lowercase(Locale.US))
                            append(' ')
                        }
                    }
                    tokens.all { token -> haystack.contains(token) }
                }
            }
            if (matchingItems.isEmpty()) null else category.copy(items = matchingItems)
        }
    }

    fun countItems(categories: List<FaqCategory>): Int =
        categories.sumOf { it.items.size }
}

/**
 * Verified FAQ content strictly matching PrismPlay's current implementation.
 * Do not add unverified features, privacy claims, or invented support URLs.
 */
object FaqContentRepository {

    val categories: List<FaqCategory> by lazy {
        listOf(
            FaqCategory(
                id = FaqCategoryId.GETTING_STARTED,
                subtitle = "Basics, formats, and offline usage",
                items = listOf(
                    FaqItem(
                        id = "gs_what_is_prismplay",
                        question = "What is PrismPlay?",
                        answerParagraphs = listOf(
                            "PrismPlay is an Android media player built on Media3/ExoPlayer and FFmpeg audio decoding for playing local videos, audio tracks, online streaming URLs, and IPTV M3U playlists in one app.",
                            "It includes customizable player controls, Picture-in-Picture (PiP), a floating mini-player, subtitle styling, themes, and local diagnostic logging."
                        ),
                        keywords = listOf("about", "overview", "media player", "exoplayer", "ffmpeg")
                    ),
                    FaqItem(
                        id = "gs_media_formats",
                        question = "What media formats does PrismPlay support?",
                        answerParagraphs = listOf(
                            "PrismPlay detects and plays common video, audio, streaming, playlist, and subtitle formats:"
                        ),
                        bullets = listOf(
                            "Video files: MP4, M4V, MKV, WebM, MOV, AVI, 3GP, 3G2, FLV, OGV, WMV, TS, M2TS, MTS",
                            "Audio files: MP3, AAC, M4A, FLAC, WAV, OGG, OGA, Opus, WMA, AMR, MKA (with FFmpeg support for formats like AC-3, E-AC-3, DTS, and FLAC)",
                            "Streaming manifests: HLS (.m3u8), DASH (.mpd), Smooth Streaming (.ism/manifest), and RTSP/RTSPS",
                            "Playlists: Multi-channel M3U and M3U8 IPTV lists",
                            "Subtitles: SRT, VTT, TTML, DFXP, ASS, and SSA"
                        ),
                        keywords = listOf("codecs", "extensions", "mkv", "mp4", "flac", "ac3", "dts", "subtitles", "srt")
                    ),
                    FaqItem(
                        id = "gs_add_first_stream",
                        question = "How do I add my first stream?",
                        answerParagraphs = listOf(
                            "You can start playing an online stream in two ways:"
                        ),
                        bullets = listOf(
                            "Open the Online tab, paste a direct video or streaming URL (or tap the Smart Paste card if a valid URL is on your clipboard), and tap Play.",
                            "For live TV channel lists, open the IPTV tab, add an M3U/M3U8 link or local playlist file, and choose a channel to watch."
                        ),
                        keywords = listOf("start", "url", "paste", "m3u", "beginner")
                    ),
                    FaqItem(
                        id = "gs_require_account",
                        question = "Does PrismPlay require an account?",
                        answerParagraphs = listOf(
                            "No. PrismPlay does not require sign-in, registration, or an account to play local media, online streams, or IPTV playlists."
                        ),
                        keywords = listOf("login", "signup", "sign in", "register")
                    ),
                    FaqItem(
                        id = "gs_offline_use",
                        question = "Can I use PrismPlay without an internet connection?",
                        answerParagraphs = listOf(
                            "Yes for local content. Once media permission is granted (or when opening files manually via the system file picker), you can browse and play local videos and audio files, manage playlists, and use all bundled themes and subtitle fonts offline.",
                            "An internet connection is only required for online streaming URLs, remote IPTV playlists, channel logos, and checking GitHub for software updates."
                        ),
                        keywords = listOf("offline", "local", "wifi", "no internet")
                    ),
                    FaqItem(
                        id = "gs_is_free",
                        question = "Is PrismPlay free to use?",
                        answerParagraphs = listOf(
                            "The current app build includes no in-app purchases, subscriptions, paywalls, or account tiers. Official release APKs are published through the project's GitHub Releases page.",
                            "Please verify pricing or licensing terms on the project repository if you plan to redistribute or use it commercially."
                        ),
                        linkLabel = "Open GitHub Releases",
                        linkUrl = AppUpdateConfig.RELEASES_PAGE_URL,
                        keywords = listOf("price", "cost", "paid", "subscription", "license")
                    )
                )
            ),
            FaqCategory(
                id = FaqCategoryId.ONLINE_STREAMING,
                subtitle = "Direct URLs, adaptive protocols, headers, and DRM",
                items = listOf(
                    FaqItem(
                        id = "os_play_url",
                        question = "How do I play an online video URL?",
                        answerParagraphs = listOf(
                            "Open the Online tab, paste your stream link into the URL field, optionally expand Custom HTTP Headers & DRM if the server requires extra headers or license info, and start playback.",
                            "When a supported stream URL is already on your clipboard, the Smart Paste card detects it so you can launch it in one tap."
                        ),
                        keywords = listOf("paste", "smart paste", "link", "stream")
                    ),
                    FaqItem(
                        id = "os_supported_urls",
                        question = "Which streaming URL formats are supported?",
                        answerParagraphs = listOf(
                            "PrismPlay inspects URL extensions, query hints, HTTP Content-Type headers, and bounded manifest previews to detect:"
                        ),
                        bullets = listOf(
                            "HLS playlists (.m3u8 or #EXTM3U media/master manifests)",
                            "DASH manifests (.mpd or format=mpd / manifest=mpd)",
                            "Smooth Streaming (.ism/manifest and .isml/manifest)",
                            "RTSP and RTSPS live streams (rtsp://, rtsps://)",
                            "Direct progressive HTTP/HTTPS video and audio files (MP4, MKV, WebM, MOV, MP3, FLAC, etc.) and MPEG-TS (.ts, .m2ts, .mts)"
                        ),
                        keywords = listOf("hls", "dash", "rtsp", "smooth streaming", "m3u8", "mpd", "ts")
                    ),
                    FaqItem(
                        id = "os_hls_dash_direct",
                        question = "What is the difference between HLS, DASH and direct streams?",
                        answerParagraphs = listOf(
                            "Direct streams point to a single media file (such as an .mp4 or .mkv) downloaded progressively as you watch.",
                            "HLS (.m3u8) and DASH (.mpd) are adaptive streaming formats that split media into small segments and often offer multiple quality levels so playback can adjust to changing network speeds."
                        ),
                        keywords = listOf("adaptive", "bitrate", "manifest", "progressive")
                    ),
                    FaqItem(
                        id = "os_not_loading",
                        question = "Why is my stream not loading?",
                        answerParagraphs = listOf(
                            "Common causes include:"
                        ),
                        bullets = listOf(
                            "An expired, mistyped, or unreachable URL (or a server that is currently offline).",
                            "Missing HTTP headers such as User-Agent, Referer, Origin, or Authorization required by the host.",
                            "A webpage link instead of a direct media or manifest URL.",
                            "An unsupported DRM scheme (such as Apple FairPlay) or missing DRM license information.",
                            "Blocked network access, DNS errors, VPN filtering, or strict firewalls."
                        ),
                        keywords = listOf("fail", "broken", "403", "404", "timeout")
                    ),
                    FaqItem(
                        id = "os_buffering",
                        question = "Why does my stream keep buffering?",
                        answerParagraphs = listOf(
                            "Buffering happens when the network cannot deliver video segments faster than playback consumes them.",
                            "Try switching to a stronger connection, adjusting the Stream Buffer Mode and Streaming Quality Limit in Settings, or lowering the video resolution from the player menu if the stream offers multiple tracks."
                        ),
                        keywords = listOf("slow", "lag", "stall", "buffer mode", "quality")
                    ),
                    FaqItem(
                        id = "os_custom_headers",
                        question = "Can I add custom HTTP headers?",
                        answerParagraphs = listOf(
                            "Yes. On the Online tab, expand Custom HTTP Headers & DRM to supply User-Agent, Referer, Origin, Authorization, Cookie, and other custom HTTP headers.",
                            "PrismPlay also parses supported #EXTVLCOPT and inline pipe headers inside IPTV M3U playlists."
                        ),
                        keywords = listOf("user-agent", "referer", "origin", "authorization", "cookie")
                    ),
                    FaqItem(
                        id = "os_drm",
                        question = "What are DRM-protected streams?",
                        answerParagraphs = listOf(
                            "DRM (Digital Rights Management) encrypts a stream so only authorized players with a valid license or key can decrypt it.",
                            "PrismPlay supports:"
                        ),
                        bullets = listOf(
                            "Widevine (using Android's hardware or software CDM when supported by your device)",
                            "W3C ClearKey (local JWK JSON, hex kid:key pairs, or a remote ClearKey license server)",
                            "PlayReady (only on Android devices that natively support PlayReady)"
                        ),
                        keywords = listOf("widevine", "clearkey", "playready", "fairplay", "license", "encrypted")
                    ),
                    FaqItem(
                        id = "os_auth",
                        question = "Why does a stream require authentication?",
                        answerParagraphs = listOf(
                            "Some servers restrict access using short-lived tokens, cookies, User-Agent/Referer checks, or an Authorization header (for example, Bearer tokens or signed CDN URLs). If those values are missing or expired, the server typically rejects playback with an HTTP 401 or 403 error."
                        ),
                        keywords = listOf("401", "403", "token", "bearer", "cookie", "unauthorized")
                    )
                )
            ),
            FaqCategory(
                id = FaqCategoryId.IPTV,
                subtitle = "M3U playlists, channels, EPG, and logos",
                items = listOf(
                    FaqItem(
                        id = "iptv_what_is",
                        question = "What is IPTV?",
                        answerParagraphs = listOf(
                            "IPTV (Internet Protocol Television) delivers live channels and video streams over the internet instead of cable or satellite. In PrismPlay, you bring your own IPTV playlist source — PrismPlay does not bundle or provide commercial TV channels."
                        ),
                        keywords = listOf("live tv", "channels", "television")
                    ),
                    FaqItem(
                        id = "iptv_add_playlist",
                        question = "How do I add an IPTV playlist?",
                        answerParagraphs = listOf(
                            "Open the IPTV tab, tap the add playlist action, and either enter a remote M3U/M3U8 playlist URL or import a local playlist file from your device. You can optionally configure advanced HTTP headers if your provider requires them."
                        ),
                        keywords = listOf("import", "add m3u", "remote url", "file")
                    ),
                    FaqItem(
                        id = "iptv_formats",
                        question = "Which IPTV playlist formats are supported?",
                        answerParagraphs = listOf(
                            "PrismPlay parses standard multi-channel M3U and M3U8 playlists containing #EXTM3U and #EXTINF metadata (such as tvg-id, tvg-name, tvg-logo, group-title, tvg-country, and tvg-language), plus #EXTGRP, #EXTVLCOPT, and inline pipe headers.",
                            "Channel stream URLs can use HTTP, HTTPS, RTSP, RTMP, RTMPS, MMS, UDP, or RTP schemes. XMLTV EPG program guides are also parsed when an EPG URL is supplied. Single-stream HLS manifests are detected automatically so they are not misread as channel lists."
                        ),
                        keywords = listOf("m3u", "m3u8", "xmltv", "epg", "extinf", "extvlcopt")
                    ),
                    FaqItem(
                        id = "iptv_refresh",
                        question = "How do I refresh my IPTV channels?",
                        answerParagraphs = listOf(
                            "Inside the IPTV tab, use the playlist refresh action to re-fetch remote M3U/M3U8 sources and update the channel list. Local file playlists must be re-imported if the underlying file changes."
                        ),
                        keywords = listOf("reload", "sync", "update channels")
                    ),
                    FaqItem(
                        id = "iptv_unavailable",
                        question = "Why are some IPTV channels unavailable?",
                        answerParagraphs = listOf(
                            "Live IPTV links frequently go offline or rotate tokens. A channel may fail to play because the upstream server is down, geo-blocked, overloaded, requires specific headers, or has been quarantined after repeated failures. Refreshing your playlist or checking with your provider usually resolves expired links."
                        ),
                        keywords = listOf("dead", "offline", "geo", "error", "quarantine")
                    ),
                    FaqItem(
                        id = "iptv_what_is_m3u",
                        question = "What is an M3U playlist?",
                        answerParagraphs = listOf(
                            "An M3U (or UTF-8 M3U8) file is a plain-text list of stream URLs paired with optional metadata lines such as channel name, logo URL, group/category, and EPG identifier. PrismPlay reads it locally to build your channel directory."
                        ),
                        keywords = listOf("extm3u", "playlist file", "text")
                    ),
                    FaqItem(
                        id = "iptv_organize",
                        question = "Can I organize IPTV channels?",
                        answerParagraphs = listOf(
                            "Yes. Channels are automatically grouped using playlist metadata (such as group-title, country, and language tags). You can also filter, search, rename playlists, and save channels to quick-access lists or favorites."
                        ),
                        keywords = listOf("groups", "filter", "rename", "favorites", "categories")
                    ),
                    FaqItem(
                        id = "iptv_missing_logos",
                        question = "Why are some channel logos missing?",
                        answerParagraphs = listOf(
                            "Channel logos come from the tvg-logo attribute inside your playlist. A logo will be blank or fall back to a placeholder if the playlist omits tvg-logo, the image URL is broken or blocked, the host uses slow or insecure redirects, or you are offline."
                        ),
                        keywords = listOf("icons", "tvg-logo", "images", "placeholder")
                    )
                )
            ),
            FaqCategory(
                id = FaqCategoryId.DISCOVER,
                subtitle = "Exploring local media, folders, and saved streams",
                items = listOf(
                    FaqItem(
                        id = "disc_what_is",
                        question = "What is the Discover section?",
                        answerParagraphs = listOf(
                            "Discover brings your available media together in one browsable view — organizing local videos, audio files, folders, and IPTV/stream entries so you can search and jump into playback quickly."
                        ),
                        keywords = listOf("browse", "explore", "hub")
                    ),
                    FaqItem(
                        id = "disc_find_content",
                        question = "How do I discover available content?",
                        answerParagraphs = listOf(
                            "Use the search bar at the top of Discover to filter across media, folders, and channels, or browse through the Spotlight, Shelves, Folders, and Streams views. PrismPlay only surfaces media stored on your device and streams or playlists you have added yourself."
                        ),
                        keywords = listOf("search", "spotlight", "shelves", "folders", "streams")
                    ),
                    FaqItem(
                        id = "disc_missing_content",
                        question = "Why is some content not appearing?",
                        answerParagraphs = listOf(
                            "Check whether media storage permission has been granted for local files, or pull/tap refresh in Library after adding new files. If you only want specific stream entries, confirm that your IPTV playlists have been imported and that the search box or filters are cleared."
                        ),
                        keywords = listOf("empty", "permission", "hidden", "not showing")
                    ),
                    FaqItem(
                        id = "disc_switch_tabs",
                        question = "How do I switch between Discover tabs?",
                        answerParagraphs = listOf(
                            "Tap Spotlight, Shelves, Folders, or Streams in the segmented control near the top of Discover, or swipe horizontally between pages (unless horizontal tab swiping is locked to Tap Only in Settings)."
                        ),
                        keywords = listOf("tabs", "swipe", "segmented")
                    )
                )
            ),
            FaqCategory(
                id = FaqCategoryId.PLAYLISTS,
                subtitle = "Managing playlists, favorites, history, and bookmarks",
                items = listOf(
                    FaqItem(
                        id = "pl_create",
                        question = "How do I create a playlist?",
                        answerParagraphs = listOf(
                            "Open the Vault (Playlists) tab, make sure Playlists is selected, and tap the create playlist action to give your new local playlist a name."
                        ),
                        keywords = listOf("vault", "new playlist", "add")
                    ),
                    FaqItem(
                        id = "pl_add_videos",
                        question = "How do I add videos to a playlist?",
                        answerParagraphs = listOf(
                            "From Library or Discover, open the item options menu on a video or audio track, choose Add to Playlist, and pick an existing playlist (or create a new one from the picker sheet)."
                        ),
                        keywords = listOf("insert", "save", "collection", "picker")
                    ),
                    FaqItem(
                        id = "pl_edit_delete",
                        question = "Can I edit or delete playlists?",
                        answerParagraphs = listOf(
                            "Yes. You can delete local playlists and remove individual items from them inside the Vault tab. For IPTV playlists, you can also rename playlists and update their source URL or configuration."
                        ),
                        keywords = listOf("remove", "rename", "manage")
                    ),
                    FaqItem(
                        id = "pl_empty",
                        question = "Why is my playlist empty?",
                        answerParagraphs = listOf(
                            "A newly created local playlist starts empty until you add tracks or videos. If an existing playlist appears empty, its linked files may have been moved or deleted from your device, or media permissions may need to be re-granted."
                        ),
                        keywords = listOf("no items", "missing files", "deleted")
                    ),
                    FaqItem(
                        id = "pl_refresh",
                        question = "How do I refresh playlist content?",
                        answerParagraphs = listOf(
                            "Local playlists update automatically in the app database as soon as you add or remove items. To detect newly downloaded device files, refresh in the Library tab. For remote IPTV M3U playlists, use the refresh action inside the IPTV tab."
                        ),
                        keywords = listOf("reload", "sync", "rescan")
                    )
                )
            ),
            FaqCategory(
                id = FaqCategoryId.PLAYER,
                subtitle = "Speed, PiP, mini-player, audio, and background playback",
                items = listOf(
                    FaqItem(
                        id = "p_speed",
                        question = "How do I control playback speed?",
                        answerParagraphs = listOf(
                            "Inside the video player, open the speed selector to adjust playback rate between 0.25x and 3.0x. You can also press and hold the center of the video for temporary fast-forward speed, and customize default and hold speeds under Settings."
                        ),
                        keywords = listOf("rate", "slow motion", "fast", "hold", "0.25", "3.0")
                    ),
                    FaqItem(
                        id = "p_pip",
                        question = "Does PrismPlay support picture-in-picture?",
                        answerParagraphs = listOf(
                            "Yes. PrismPlay supports Android Picture-in-Picture (PiP) for video playback as well as dedicated PiP subtitle styling under Settings."
                        ),
                        keywords = listOf("pip", "floating window", "overlay")
                    ),
                    FaqItem(
                        id = "p_mini_player",
                        question = "How do I use the mini-player?",
                        answerParagraphs = listOf(
                            "When audio playback continues while browsing the app, the floating mini-player bar stays above the navigation bar. Tap it to expand controls or return to the full player, or expand the chevron to view quick details."
                        ),
                        keywords = listOf("mini bar", "audio bar", "dock", "compact")
                    ),
                    FaqItem(
                        id = "p_no_sound",
                        question = "Why is there no sound?",
                        answerParagraphs = listOf(
                            "Check the following in order:"
                        ),
                        bullets = listOf(
                            "Confirm your device media volume is turned up and PrismPlay is not muted inside the player.",
                            "If the file has multiple audio tracks, open the Audio track picker and try another track.",
                            "Check Bluetooth or cast output — audio may be routed to a connected headset or TV.",
                            "Drag above the 100% mark on the right volume gesture (or open the Audio Boost control) if the source audio is simply recorded very quietly (up to 200% boost)."
                        ),
                        keywords = listOf("mute", "silent", "volume", "boost", "audio track")
                    ),
                    FaqItem(
                        id = "p_stops_unexpectedly",
                        question = "Why does video playback stop unexpectedly?",
                        answerParagraphs = listOf(
                            "Playback can stop if another app takes audio focus, Android kills background processes to save battery, a remote stream expires or drops connection, or the file ends or contains a decoding error. Checking Settings > Backup & Diagnostics logs can show the exact reason."
                        ),
                        keywords = listOf("interrupted", "battery", "pause", "audio focus")
                    ),
                    FaqItem(
                        id = "p_customize_ui",
                        question = "How do I customize the player interface?",
                        answerParagraphs = listOf(
                            "Open Settings and select Player Customization (or Main/PiP Subtitle Settings) to adjust the HUD layout, gestures, seek durations, aspect ratio, video enhancements, stats overlay, and subtitle fonts, colors, sizes, and background opacity."
                        ),
                        keywords = listOf("hud", "gestures", "subtitles", "aspect ratio", "equalizer")
                    ),
                    FaqItem(
                        id = "p_background_audio",
                        question = "Does PrismPlay support background audio playback?",
                        answerParagraphs = listOf(
                            "Yes. PrismPlay includes a background audio service with lockscreen and notification shade playback controls, plus the PiP & Background Audio Hub accessible from Settings."
                        ),
                        keywords = listOf("screen off", "notification", "lockscreen", "service")
                    )
                )
            ),
            FaqCategory(
                id = FaqCategoryId.APPEARANCE,
                subtitle = "Themes, navigation bars, motion, and tab layout",
                items = listOf(
                    FaqItem(
                        id = "app_theme",
                        question = "How do I change the app theme?",
                        answerParagraphs = listOf(
                            "Go to Settings and open Color Theme to browse PrismPlay's built-in palette library (40 dark palettes and 15 light palettes) and switch between visual styles (Default, Glassy, and Neo Brutalism)."
                        ),
                        keywords = listOf("color", "palette", "glassy", "brutalism", "style")
                    ),
                    FaqItem(
                        id = "app_customize_controls",
                        question = "Can I customize player controls?",
                        answerParagraphs = listOf(
                            "Yes. Under Settings you can configure controls auto-hide timeout, brightness/volume/seek gestures, default and hold speeds, seek step duration, keep-screen-awake behavior, aspect ratio, and HUD customization options."
                        ),
                        keywords = listOf("buttons", "timeout", "gestures", "hud")
                    ),
                    FaqItem(
                        id = "app_nav_styles",
                        question = "How do I change navigation styles?",
                        answerParagraphs = listOf(
                            "Go to Settings > Navigation Bar & Tabs > Bar Style to pick from 18 navigation bar designs, toggle compact mode or labels, and choose a horizontal swipe screen transition style (or lock tab switching to Tap Only)."
                        ),
                        keywords = listOf("bottom bar", "floating pill", "dock", "compact", "labels")
                    ),
                    FaqItem(
                        id = "app_dark_mode",
                        question = "Does PrismPlay support dark mode?",
                        answerParagraphs = listOf(
                            "Yes. PrismPlay ships with 40 dark color themes (including AMOLED and high-contrast options) alongside 15 light color themes. You pick the exact palette in Settings > Color Theme."
                        ),
                        keywords = listOf("light mode", "amoled", "night", "contrast")
                    ),
                    FaqItem(
                        id = "app_reduced_motion",
                        question = "What does the reduced-motion setting do?",
                        answerParagraphs = listOf(
                            "PrismPlay automatically listens to Android's system Remove Animations setting (animator duration scale). When enabled, nonessential UI transitions, chevron rotations, tab auto-scroll animations, infinite glow pulses, and loading shimmers are reduced or disabled while preserving essential playback feedback."
                        ),
                        keywords = listOf("accessibility", "remove animations", "motion", "pulse", "shimmer")
                    ),
                    FaqItem(
                        id = "app_media_tabs",
                        question = "How do I customize media tabs?",
                        answerParagraphs = listOf(
                            "Open Settings > Navigation Bar & Tabs and expand Reorder & Hide Tabs to move primary navigation tabs up or down or toggle individual tab visibility."
                        ),
                        keywords = listOf("reorder", "hide tabs", "sequence", "order")
                    )
                )
            ),
            FaqCategory(
                id = FaqCategoryId.TROUBLESHOOTING,
                subtitle = "Fixing crashes, blank video, audio-only playback, and errors",
                items = listOf(
                    FaqItem(
                        id = "tr_crash",
                        question = "Why does the app crash?",
                        answerParagraphs = listOf(
                            "Crashes can be triggered by corrupted media containers, unsupported hardware decoder drivers, low device memory, or unexpected plugin/network errors.",
                            "Open Settings > Backup & Diagnostics > Crash Reports to inspect the captured stack trace, and export or share a diagnostic report to help identify the root cause."
                        ),
                        keywords = listOf("force close", "crash report", "stack trace", "logs")
                    ),
                    FaqItem(
                        id = "tr_black_screen",
                        question = "Why is a video showing a black screen?",
                        answerParagraphs = listOf(
                            "A black video surface usually means:"
                        ),
                        bullets = listOf(
                            "The stream is DRM-protected and the device lacks a compatible CDM or valid license key.",
                            "A hardware video codec (for example, certain 10-bit or HEVC profiles) is unsupported by the device.",
                            "The app is currently in background/audio-only mode or transitioning out of PiP.",
                            "The stream contains only an audio track or stalled before delivering the first video frame."
                        ),
                        keywords = listOf("blank", "no video", "codec", "hevc", "drm")
                    ),
                    FaqItem(
                        id = "tr_audio_no_video",
                        question = "Why is audio playing without video?",
                        answerParagraphs = listOf(
                            "This happens when the media file is audio-only, when you switched to background/audio-only playback, or when your device can decode the audio stream but not the video codec inside the container. Check the track info or playback stats overlay to confirm whether a video track is active."
                        ),
                        keywords = listOf("audio only", "video codec", "decoder")
                    ),
                    FaqItem(
                        id = "tr_freeze",
                        question = "Why does playback freeze?",
                        answerParagraphs = listOf(
                            "Freezing on online streams is usually caused by packet loss, unstable Wi-Fi/cellular connections, or slow upstream servers. On local files, it can be caused by damaged frames or heavy storage I/O. Try pausing briefly, seeking forward/backward a few seconds, or switching Stream Buffer Mode in Settings."
                        ),
                        keywords = listOf("stuck", "hang", "stutter", "buffer")
                    ),
                    FaqItem(
                        id = "tr_stream_error",
                        question = "Why are some streams showing an error?",
                        answerParagraphs = listOf(
                            "PrismPlay classifies playback errors into categories such as network/timeout, HTTP auth (401/403), missing manifest (404), unsupported format, or DRM failure. Read the error title shown on screen to pinpoint whether the fix requires new headers, a fresh URL, a different network, or DRM keys."
                        ),
                        keywords = listOf("error message", "403", "404", "drm failure")
                    ),
                    FaqItem(
                        id = "tr_network",
                        question = "How do I troubleshoot network issues?",
                        answerParagraphs = listOf(
                            "Try these quick checks:"
                        ),
                        bullets = listOf(
                            "Test the link on a different connection (Wi-Fi vs mobile data).",
                            "Temporarily pause any VPN, ad blocker, or private DNS filter that might block streaming hosts.",
                            "Confirm the URL starts with the correct scheme (http://, https://, rtsp://) and has not expired.",
                            "Open Settings > Backup & Diagnostics to view recent network timeout or HTTP error logs."
                        ),
                        keywords = listOf("wifi", "dns", "vpn", "firewall", "timeout")
                    ),
                    FaqItem(
                        id = "tr_feature_stopped",
                        question = "What should I do if a feature stops working?",
                        answerParagraphs = listOf(
                            "First force-close and reopen PrismPlay. If the issue persists, check whether you are on the latest release under Settings > Software Updates, export your settings backup if you plan to reinstall, and review Settings > Backup & Diagnostics for logged warnings or errors."
                        ),
                        keywords = listOf("bug", "broken", "reset", "restart")
                    )
                )
            ),
            FaqCategory(
                id = FaqCategoryId.PRIVACY_SECURITY,
                subtitle = "Local storage, headers, and stream safety",
                items = listOf(
                    FaqItem(
                        id = "pr_what_stored",
                        question = "What information does PrismPlay store?",
                        answerParagraphs = listOf(
                            "PrismPlay stores app data locally on your device:"
                        ),
                        bullets = listOf(
                            "Player preferences, theme selection, navigation layout, and subtitle settings (DataStore).",
                            "Local playlists, favorites, watch history progress, stream bookmarks, and imported IPTV playlists/channels (local Room database).",
                            "Local diagnostic logs (up to 600 rotated lines) and up to 15 crash reports stored in app-private storage, which you can clear anytime in Settings > Backup & Diagnostics."
                        ),
                        keywords = listOf("data", "storage", "database", "logs", "datastore", "room")
                    ),
                    FaqItem(
                        id = "pr_upload_playlists",
                        question = "Does PrismPlay upload my playlists?",
                        answerParagraphs = listOf(
                            "No. PrismPlay does not automatically upload your playlists, watch history, or settings to a remote server in this build. You can manually export your settings or remote M3U playlist links to a JSON file under Settings > Backup & Diagnostics whenever you want a backup."
                        ),
                        keywords = listOf("cloud", "backup", "sync", "upload", "export")
                    ),
                    FaqItem(
                        id = "pr_personal_info",
                        question = "Does PrismPlay collect personal information?",
                        answerParagraphs = listOf(
                            "PrismPlay does not require an account and has no sign-in flow or built-in advertising/analytics SDK wired in the source code. Network requests only go to URLs you play, IPTV/EPG sources you add, avatar/logo image hosts referenced in playlists or the About page, and GitHub when checking for updates."
                        ),
                        keywords = listOf("tracking", "analytics", "ads", "telemetry")
                    ),
                    FaqItem(
                        id = "pr_custom_headers",
                        question = "How are custom stream headers handled?",
                        answerParagraphs = listOf(
                            "Custom headers such as User-Agent, Referer, Origin, Authorization, and Cookie are attached only to playback and probe requests for that stream. To prevent accidental leaks during redirects or segment loads, PrismPlay strips sensitive Authorization, Proxy-Authorization, and Cookie headers when contacting unrelated third-party hosts."
                        ),
                        keywords = listOf("security", "redirect", "leak", "cookie", "authorization")
                    ),
                    FaqItem(
                        id = "pr_safe_urls",
                        question = "Is it safe to add third-party streaming URLs?",
                        answerParagraphs = listOf(
                            "Only add URLs and playlists from sources you trust. When you play a remote URL, your device connects directly to that server (and any CDN hosts it redirects to), so the server operator can see your IP address and requested stream. Prefer HTTPS links and avoid sharing private tokens publicly."
                        ),
                        keywords = listOf("trust", "https", "ip address", "malware", "phishing")
                    )
                )
            ),
            FaqCategory(
                id = FaqCategoryId.UPDATES_SUPPORT,
                subtitle = "Versions, GitHub releases, and diagnostics",
                items = listOf(
                    FaqItem(
                        id = "us_version",
                        question = "How do I check my PrismPlay version?",
                        answerParagraphs = listOf(
                            "You are currently running PrismPlay v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}). You can also check the version anytime under Settings > Help & Support > About PrismPlay or in Settings > Software Updates."
                        ),
                        keywords = listOf("build", "release", "current version")
                    ),
                    FaqItem(
                        id = "us_update",
                        question = "How do I update PrismPlay?",
                        answerParagraphs = listOf(
                            "Open Settings > Software Updates to check for newer releases published on GitHub, review release notes, toggle update alerts, or download a compatible APK asset when available."
                        ),
                        linkLabel = "View GitHub Releases",
                        linkUrl = AppUpdateConfig.RELEASES_PAGE_URL,
                        keywords = listOf("apk", "upgrade", "github", "new version")
                    ),
                    FaqItem(
                        id = "us_report_bug",
                        question = "Where can I report a bug?",
                        answerParagraphs = listOf(
                            "PrismPlay does not have an in-app ticket form or dedicated support email configured. To share bug details, open Settings > Backup & Diagnostics (or use Share Diagnostics below) to export or share your diagnostic logs and crash reports, or check the project repository on GitHub."
                        ),
                        linkLabel = "Open PrismPlay on GitHub",
                        linkUrl = AppUpdateConfig.REPO_URL,
                        keywords = listOf("issue", "crash", "feedback", "github")
                    ),
                    FaqItem(
                        id = "us_feature_request",
                        question = "How can I request a new feature?",
                        answerParagraphs = listOf(
                            "No separate feature-request portal is configured inside the app. You can visit the PrismPlay GitHub repository linked below to check project updates and community channels if available."
                        ),
                        linkLabel = "Open PrismPlay on GitHub",
                        linkUrl = AppUpdateConfig.REPO_URL,
                        keywords = listOf("idea", "suggestion", "roadmap")
                    ),
                    FaqItem(
                        id = "us_more_support",
                        question = "Where can I get additional support?",
                        answerParagraphs = listOf(
                            "Use the PrismPlay Feature Guide in Settings > Help & Support for an interactive walkthrough of player gestures, casting, IPTV, and equalizer tools. For playback problems, inspect Settings > Backup & Diagnostics or share a diagnostic report with someone helping you troubleshoot."
                        ),
                        keywords = listOf("guide", "walkthrough", "help", "contact")
                    )
                )
            )
        )
    }
}
