<div align="center">

# PrismPlay

**Modern Android Media, IPTV & Universal Streaming Player**

[![Android](https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024%E2%80%9336)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20%2B%20Material%203-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Media3](https://img.shields.io/badge/Engine-AndroidX%20Media3%20%2B%20FFmpeg-4285F4?style=flat-square)](https://developer.android.com/media/media3)
[![Package](https://img.shields.io/badge/Package-com.prismplay-0EA5E9?style=flat-square)](#project-configuration)

</div>

---

## Overview

**PrismPlay** (`com.prismplay`) is a Jetpack Compose Android media player built around **AndroidX Media3 (ExoPlayer)** and a bundled **Jellyfin FFmpeg audio decoder**. It combines local library playback, universal HTTP/HTTPS/RTSP stream resolution, IPTV M3U/M3U8 & XMLTV EPG support, Google Cast / DLNA casting, rich gesture controls, and verified Android App Links.

---

## Screenshots

### Core Tabs & Playback

<div align="center">

| Home | Discover | Library | Media Vault | IPTV Studio |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" alt="PrismPlay Home screen" width="160" /> | <img src="docs/screenshots/discover.png" alt="PrismPlay Discover screen" width="160" /> | <img src="docs/screenshots/library.png" alt="PrismPlay Library screen" width="160" /> | <img src="docs/screenshots/vault.png" alt="PrismPlay Media Vault screen" width="160" /> | <img src="docs/screenshots/iptv.png" alt="PrismPlay IPTV Studio screen" width="160" /> |

</div>

### Player, Themes & Navigation

<div align="center">

| Player HUD | Color Theme Studio | Navigation & Transitions | HUD & Quick Menu | PiP & Audio Hub |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/player.png" alt="PrismPlay Video Player HUD" width="160" /> | <img src="docs/screenshots/themes.png" alt="PrismPlay Color Theme Studio" width="160" /> | <img src="docs/screenshots/navbar-style.png" alt="PrismPlay Navigation Bar & Transitions" width="160" /> | <img src="docs/screenshots/hud-presets.png" alt="PrismPlay HUD Presets" width="160" /> | <img src="docs/screenshots/pip-hub.png" alt="PrismPlay PiP & Background Audio Hub" width="160" /> |

</div>

### Player Customization & Settings

<div align="center">

| Playback & Decoder | Gestures & Lock | Audio & Equalizer | Settings | Casting, Backup & FAQ |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/playback-settings.png" alt="PrismPlay Playback Settings" width="160" /> | <img src="docs/screenshots/gestures.png" alt="PrismPlay Gestures Settings" width="160" /> | <img src="docs/screenshots/equalizer.png" alt="PrismPlay Audio & Equalizer" width="160" /> | <img src="docs/screenshots/settings.png" alt="PrismPlay Settings" width="160" /> | <img src="docs/screenshots/settings-more.png" alt="PrismPlay Casting, Backup & About" width="160" /> |

</div>

> See [`docs/screenshots/README.md`](docs/screenshots/README.md) for descriptions of all 15 screens and ADB capture instructions.

---

## Features

### Playback & Streaming Engine (`com.prismplay.player`, `com.prismplay.streaming`)
- **Media3 + FFmpeg**: Plays `MP4`, `MKV`, `WebM`, `AVI`, `MOV`, `M4V`, `3GP`, `TS`, `FLV`, `MP3`, `M4A`, `AAC`, `FLAC`, `WAV`, `OGG`, `OPUS`, plus `HLS (.m3u8)`, `MPEG-DASH (.mpd)`, `SmoothStreaming (.ism)`, and `RTSP`. Bundled FFmpeg decoding handles `E-AC-3`, `AC-3`, `DTS`, and `FLAC`.
- **Universal Stream Resolution**: `UniversalStreamResolver` and `MediaFormatDetector` follow multi-hop HTTP redirects (`301`/`302`/`303`/`307`/`308`) and inspect headers + bounded 16 KB body signatures to resolve extensionless, shortened, and tokenized stream URLs while rejecting HTML pages.
- **DRM Support**: `DrmSupportManager` supports Widevine, W3C ClearKey (local JWK / hex `kid:key` and remote servers), and PlayReady where device-supported.
- **Audio & Playback Tools**: 200% `LoudnessEnhancer` booster, multi-band audio equalizer, custom hours/minutes Sleep Timer, A-B repeat, frame stepping, playback speed controls, background audio queue, and Picture-in-Picture (PiP).

### Gesture HUD & Customization (`com.prismplay.ui`)
- **Interactive Gestures**: Double-tap seek, vertical brightness and volume/200%-boost edge sliders, horizontal timeline scrubbing with preview thumbnails, pinch-to-zoom/pan, and hold + downward swipe for 2× speed.
- **Themes & Navigation**: Jetpack Compose + Material 3 with curated color palettes, custom theme builder, visual styles (`Default`, `Glassy`, `Neo Brutalism`), animated theme reveal, and customizable navigation bar styles with horizontal swipe navigation.

### IPTV, Casting & Deep Links (`com.prismplay.iptv`, `com.prismplay.cast`, `com.prismplay.deeplink`)
- **IPTV & EPG**: Parses local and remote `.m3u`/`.m3u8` playlists and XMLTV EPG feeds, deduplicates channels, refreshes remote playlists with offline caching, and configures ClearKey DRM (`#KODIPROP`).
- **Casting**: Supports Google Cast (`Play Services Cast Framework`) and DLNA/UPnP (`SSDP` + `AVTransport`) with a local media server for local files.
- **Deep Links & App Links**: Integrates with Android `ACTION_VIEW`, `ACTION_SEND`, `ACTION_SEND_MULTIPLE`, `prismplay://` custom URIs, and verified HTTPS App Links via Cloudflare Workers.
- **In-App Updates**: Checks GitHub Releases (`Arctixgh/PrismPlay`), verifies downloaded APKs, and installs updates via `FileProvider`.

---

## Project Configuration

| Property | Value |
| :--- | :--- |
| **Application ID** | `com.prismplay` |
| **Namespace** | `com.prismplay` |
| **Min SDK / Target SDK / Compile SDK** | `24` / `36` / `36` |
| **Current Version** | `4.28.0` (`versionCode = 188`) |
| **Build System** | Gradle `9.3.1` (Kotlin DSL + Version Catalog) |

---

## Repository Structure

```text
PrismPlay/
├── app/
│   ├── build.gradle.kts                 # Android app configuration & dependencies
│   ├── proguard-rules.pro               # R8 keep rules for release builds
│   └── src/
│       ├── main/java/com/prismplay/     # App source (ui, player, streaming, iptv, cast, deeplink, data, updater)
│       ├── test/java/com/prismplay/     # JUnit & Robolectric unit/UI tests
│       └── androidTest/java/com/prismplay/
├── worker/
│   ├── index.js                         # Cloudflare Worker (App Links router & /.well-known/assetlinks.json)
│   └── index.test.mjs                   # Node test suite for the Worker
├── docs/
│   ├── .well-known/assetlinks.json      # Digital Asset Links JSON
│   ├── open/, prismplay/open/           # Static fallback pages
│   └── screenshots/                     # App screenshots for README & docs
├── .github/workflows/
│   ├── build-apk.yml                    # CI release/debug APK & AAB build + GitHub Release publishing
│   └── deploy-pages.yml                 # GitHub Pages fallback & assetlinks.json validation
└── wrangler.jsonc                       # Cloudflare Workers Static Assets config
```

---

## Deep Links & App Links

- **Custom Scheme**: `prismplay://`
  - `prismplay://play?url=<encoded-url>&t=<seconds>`
  - `prismplay://stream?url=<encoded-url>`
  - `prismplay://playlist?url=<encoded-url>`
  - `prismplay://queue?url=<encoded-url>`
  - `prismplay://subtitle?url=<encoded-url>`
  - `prismplay://history` · `prismplay://settings`
- **Verified HTTPS App Links**: `https://prismplay.arctixapis.workers.dev/open/<route>` (also `/PrismPlay/open` and `/prismplay/open`), backed by `/.well-known/assetlinks.json`.

Verify App Links on a connected device:

```bash
adb shell pm verify-app-links --re-verify com.prismplay
adb shell pm get-app-links com.prismplay
```

---

## Building & Testing

### Android App
Requires JDK 17+ and an Android SDK (`ANDROID_HOME` or `local.properties` `sdk.dir`).

```bash
# Build Debug APK
./gradlew :app:assembleDebug

# Build Release APKs (arm64-v8a, armeabi-v7a, universal)
./gradlew :app:assembleRelease

# Run Unit & Robolectric Tests
./gradlew :app:testDebugUnitTest
```

### Cloudflare Worker

```bash
node --test worker/index.test.mjs
```

---

## Versioning & Releases

- Release builds are automated via [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) on pushes to `main` or manual dispatch.
- Update `versionCode` (+1) and `versionName` (`MAJOR.MINOR.PATCH`) in [`app/build.gradle.kts`](app/build.gradle.kts) alongside the version assertion in [`ExampleRobolectricTest.kt`](app/src/test/java/com/prismplay/ExampleRobolectricTest.kt).
