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
        versionCode = 14        // MUST increment (+1) on every change
        versionName = "3.6.1"   // MUST bump MAJOR.MINOR.PATCH per change type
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
  - Jetpack Compose + Material 3 with 30 curated color themes and 3 visual styles (`Default`, `Glassy`, `Neo Brutalism`).
  - `PrismNavigationBar` supports 18 customizable navigation bar styles and interactive horizontal finger-tracking swipe navigation.
- **Media3 Playback Engine (`com.example.player`)**:
  - `ApexPlayerManager` & `PrismPlaybackService` wrap AndroidX Media3 ExoPlayer with bundled FFmpeg audio decoding (`E-AC-3`, `AC-3`, `DTS`, `FLAC`), 200% LoudnessEnhancer booster, custom hours/minutes Sleep Timer, A-B repeat, frame stepping, and Picture-in-Picture.
  - `PlayerGestureOverlay` handles double-tap seek, vertical brightness/volume + 200% boost swipes, horizontal timeline scrubbing, and hold + downward swipe for 2x playback speed (with upward swipe or release restoring the exact prior playback speed).
- **IPTV M3U/M3U8, XMLTV EPG & ClearKey DRM (`com.example.iptv`)**:
  - `IptvM3uParser` & `IptvRepository` parse remote and local `.m3u` / `.m3u8` playlists, deduplicate channels while merging metadata, automatically refresh remote playlists on app startup while preserving cached channels offline, and configure W3C ClearKey DRM (`#KODIPROP`) for MPEG-DASH streams.
