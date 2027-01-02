# PrismPlay Screenshots

15 screenshots captured from a physical Android device (`CPH2495`, `720×1612`) via `adb` with Android Demo Mode enabled and no personal local media exposed.

## Core Tabs & Playback

| File | Screen | Highlights |
| :--- | :--- | :--- |
| [`home.png`](home.png) | **Home** | Dark-mode Home with quick tiles, Reference Streams (*Big Buck Bunny* HLS & DASH), and 6-tab navigation bar. |
| [`discover.png`](discover.png) | **Discover** | Spotlight, Shelves, Folders, and Streams tabs with search and duration/quality filters. |
| [`library.png`](library.png) | **Library** | Local video & audio browser with layout switchers, search, sort controls, and folder picker. |
| [`vault.png`](vault.png) | **Media Vault** | Playlists, Favorites, History, and Bookmarks hub. |
| [`iptv.png`](iptv.png) | **IPTV Studio** | Live TV channels, EPG guide, playlist sources, language & category chips, and channel search. |
| [`player.png`](player.png) | **Player HUD** | Media3 playback of *Big Buck Bunny* (DASH) with brightness/volume gesture sliders and Audio/Subs/Speed/Quality/Aspect/Tools dock. |

## Customization, Player Controls & Settings

| File | Screen | Highlights |
| :--- | :--- | :--- |
| [`themes.png`](themes.png) | **Color Theme Studio** | 55 curated themes, Dynamic Theme Studio, and visual styles (`Default`, `Glassy`, `Neo Brutalism`). |
| [`navbar-style.png`](navbar-style.png) | **Navigation Bar & Tabs** | Bar styles, compact mode, tab reordering, and 14 swappable screen transition animations. |
| [`hud-presets.png`](hud-presets.png) | **HUD & Quick Menu** | `Easy`, `Standard`, and `Pro` HUD density presets and customizable bottom dock order/visibility. |
| [`playback-settings.png`](playback-settings.png) | **Playback & Streaming** | Default & long-press speeds, seek intervals, resume behavior, and decoder engine (`Auto`, `Hardware`, `FFmpeg`). |
| [`gestures.png`](gestures.png) | **Gestures & Screen Lock** | Double-tap, vertical brightness/volume swipes, horizontal scrub, pinch-to-zoom, IPTV channel zap, and sensitivity. |
| [`equalizer.png`](equalizer.png) | **Audio & Equalizer** | 10-band audio equalizer, preset chips, bass booster strength, and preferred audio track language. |
| [`pip-hub.png`](pip-hub.png) | **PiP & Background Audio Hub** | Floating in-app PiP, system multi-window PiP, audio-only background mode, mini bar, and Up Next queue. |
| [`settings.png`](settings.png) | **Settings** | Main configuration hub for appearance, navigation, player, streaming, and subtitles. |
| [`settings-more.png`](settings-more.png) | **Casting, Diagnostics & FAQ** | Subtitles, TV Casting (Chromecast & DLNA), Backup & Diagnostics, Software Updates, FAQ, Feature Guide, and About. |

## Refreshing Screenshots via ADB

With a device connected over USB or wireless ADB:

```powershell
$adb = "D:\AndroidDev\Sdk\platform-tools\adb.exe"
& $adb shell screencap -p /sdcard/ss_tmp.png
& $adb pull /sdcard/ss_tmp.png docs\screenshots\home.png
& $adb shell rm -f /sdcard/ss_tmp.png
```
