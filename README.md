# PrismPlay — Android Media & IPTV Streaming Player

> **⚠️ MANDATORY AI AGENT & DEVELOPER INSTRUCTION: AUTOMATIC VERSION MANAGEMENT**
>
> Whenever **any** change, bug fix, UI tweak, refactor, or new feature is made to this project, the AI agent **MUST** update the application version in `app/build.gradle.kts` before completing the task:
>
> 1. **Always Increment `versionCode`**:
>    - Increment `versionCode` by `+1` on every update (never reuse or decrease a `versionCode`).
> 2. **Update `versionName` Following Semantic Versioning (`MAJOR.MINOR.PATCH`)**:
>    - **PATCH (`X.Y.Z` → `X.Y.(Z+1)`)**: Bug fixes, UI alignment/padding fixes, performance tuning, documentation, or small refinements.
>    - **MINOR (`X.Y.Z` → `X.(Y+1).0`)**: New features, new screens, new navigation bar styles, new gestures, or new player tools.
>    - **MAJOR (`X.Y.Z` → `(X+1).0.0`)**: Major architectural rewrites, database-wide overhauls, or complete app redesigns.
> 3. **Keep Tests & Feature Guide in Sync**:
>    - Update the version assertion in `app/src/test/java/com/example/ExampleRobolectricTest.kt` (`BuildConfig.VERSION_CODE` and `BuildConfig.VERSION_NAME`).
>    - If user-facing features or gestures are added or changed, update `PlayerGuideSheet` in `app/src/main/java/com/example/player/PlayerDialogs.kt`.

---

## Versioning Quick Reference (`app/build.gradle.kts`)

```kotlin
android {
    defaultConfig {
        applicationId = "com.aistudio.apexplayer.vqxlyt"
        minSdk = 24
        targetSdk = 36
        versionCode = 32        // MUST increment (+1) on every change
        versionName = "3.12.0"  // MUST bump MAJOR.MINOR.PATCH per change type
    }
}
```

### Decision Matrix for AI Updates

| Type of Change Made | `versionCode` Action | `versionName` Action | Example (`3.6.0` / `13`) |
| :--- | :--- | :--- | :--- |
| Bug fix, padding/layout fix, copy/docs update | `versionCode + 1` | Increment **PATCH** | `versionCode = 14`, `versionName = "3.6.1"` |
| New feature, new bar style, new dialog/tool | `versionCode + 1` | Increment **MINOR**, reset PATCH to `0` | `versionCode = 14`, `versionName = "3.7.0"` |
| Major architecture or breaking redesign | `versionCode + 1` | Increment **MAJOR**, reset MINOR & PATCH to `0` | `versionCode = 14`, `versionName = "4.0.0"` |

---

## Core Architecture Overview

- **UI & Navigation (`com.example.ui`)**:
  - Jetpack Compose + Material 3 with 53 curated color themes and 3 visual styles (`Default`, `Glassy`, `Neo Brutalism`).
  - `PrismNavigationBar` supports 18 customizable navigation bar styles and interactive horizontal finger-tracking swipe navigation.
- **Media3 Playback Engine (`com.example.player`)**:
  - `ApexPlayerManager` & `PrismPlaybackService` wrap AndroidX Media3 ExoPlayer with bundled FFmpeg audio decoding (`E-AC-3`, `AC-3`, `DTS`, `FLAC`), 200% LoudnessEnhancer booster, custom hours/minutes Sleep Timer, A-B repeat, frame stepping, and Picture-in-Picture.
  - `PlayerGestureOverlay` handles double-tap seek, vertical brightness/volume + 200% boost swipes, horizontal timeline scrubbing, and hold + downward swipe for 2x playback speed (with upward swipe or release restoring the exact prior playback speed).
- **IPTV M3U/M3U8, XMLTV EPG & ClearKey DRM (`com.example.iptv`)**:
  - `IptvM3uParser` & `IptvRepository` parse remote and local `.m3u` / `.m3u8` playlists, deduplicate channels while merging metadata, automatically refresh remote playlists on app startup while preserving cached channels offline, and configure W3C ClearKey DRM (`#KODIPROP`) for MPEG-DASH streams.
- **Universal Deep Links & Android Intent Integration (`com.example.deeplink`)**:
  - Supports `ACTION_VIEW`, `ACTION_SEND`, and `ACTION_SEND_MULTIPLE` for Android Open With and Sharesheet integration.
  - Custom URI scheme: **`prismplay://`**
    - `prismplay://play?url=https%3A%2F%2Fexample.com%2Fvideo.mp4`
    - `prismplay://play?url=https%3A%2F%2Fexample.com%2Fvideo.mp4%3Ftoken%3Dabc&t=120`
    - `prismplay://stream?url=https%3A%2F%2Fexample.com%2Flive%2Fmaster.m3u8`
    - `prismplay://playlist?url=https%3A%2F%2Fexample.com%2Fchannels.m3u`
    - `prismplay://queue?url=https%3A%2F%2Fexample.com%2Fepisode2.mkv`
    - `prismplay://subtitle?url=https%3A%2F%2Fexample.com%2Fsubs.srt`
    - `prismplay://history`
    - `prismplay://settings`
  - **Supported Media Formats**: Video (`MP4`, `MKV`, `WebM`, `AVI`, `MOV`, `M4V`, `3GP`, `TS`, `FLV`), Audio (`MP3`, `M4A`, `AAC`, `FLAC`, `WAV`, `OGG`, `OPUS`), Streaming (`HLS / .m3u8`, `MPEG-DASH / .mpd`, progressive HTTP/HTTPS), Playlists (`.m3u`, `.m3u8`), and Subtitles (`.srt`, `.vtt`, `.ass`, `.ssa`).
  - **Limitations**: Does not handle proprietary DRM schemes outside W3C ClearKey, unsupported protocols (`ftp://`, `rtsp://`), or Telegram channel/message links (`tg://`, `t.me`).
  - **Android App Links (`https://arctixgh.github.io/Player-2/open/<route>`)**:
    - Configured with `android:autoVerify="true"` for host `arctixgh.github.io` and path prefixes `/Player-2/open` and `/player-2/open`.
    - Ready-to-host statement file: `docs/.well-known/assetlinks.json` (with `docs/.nojekyll` and `docs/_config.yml` so hidden `.well-known/` files are never stripped), pre-populated with package `com.aistudio.apexplayer.vqxlyt` and the verified SHA-256 certificate fingerprint of the GitHub Releases signing key (`71:A7:5C:FE:E3:C5:5A:B3:E1:53:7D:C4:BD:76:63:09:E0:A0:2D:7E:08:09:C6:55:23:62:E5:E5:63:04:6F:10`).
    - **Hosting Requirement**: Android strictly fetches `https://arctixgh.github.io/.well-known/assetlinks.json` at the domain root. On GitHub Pages, the root domain `arctixgh.github.io` is published by the user-site repository **`Arctixgh/Arctixgh.github.io`** (not the `Player-2` project repository). Publish `.well-known/assetlinks.json` and `.nojekyll` in `Arctixgh/Arctixgh.github.io` (and append your `my-upload-key.jks` / Play App Signing SHA-256 fingerprint if distributing `assembleRelease` builds). Until verified on the host, the `prismplay://` custom URI scheme remains fully functional.
