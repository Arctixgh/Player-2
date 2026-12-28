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
        versionCode = 72        // MUST increment (+1) on every change
        versionName = "3.28.2"  // MUST bump MAJOR.MINOR.PATCH per change type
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
  - Jetpack Compose + Material 3 with 54 curated color themes and 3 visual styles (`Default`, `Glassy`, `Neo Brutalism`).
  - `PrismNavigationBar` supports 18 customizable navigation bar styles and interactive horizontal finger-tracking swipe navigation.
- **Universal Streaming Pipeline (`com.example.streaming`)**:
  - `UniversalStreamResolver` & `MediaFormatDetector` automatically follow multi-hop HTTP redirects (`301`/`302`/`303`/`307`/`308`, relative `Location`, loop detection) and inspect headers + bounded 16 KB body signatures to resolve extensionless, shortened, and tokenized stream links (HLS, DASH, SmoothStreaming, MPEG-TS, MP4/MKV/WebM, audio, M3U playlists, SRT/VTT/TTML/ASS subtitles) while rejecting HTML pages.
  - `StreamingHttpClientFactory` powers Media3 playback with `OkHttpDataSource.Factory` (shared HTTP/2 connection pool, domain-scoped session cookies, and host-scoped `Authorization`/`Cookie` protection across redirects).
  - `DrmSupportManager` supports device-capable Widevine (multi-session key rotation + license headers), W3C ClearKey (local JWK / hex `kid:key` & remote servers), and PlayReady where supported, with honest diagnostics for FairPlay/unsupported DRM.
- **Media3 Playback Engine (`com.example.player`)**:
  - `ApexPlayerManager` & `PrismPlaybackService` wrap AndroidX Media3 ExoPlayer (`HLS`, `DASH`, `SmoothStreaming`, `RTSP`, progressive HTTP/HTTPS) with bundled FFmpeg audio decoding (`E-AC-3`, `AC-3`, `DTS`, `FLAC`), live-edge catch-up & auto-reconnect, non-fatal subtitle error isolation, 200% LoudnessEnhancer booster, custom hours/minutes Sleep Timer, A-B repeat, frame stepping, and Picture-in-Picture.
  - `PlayerGestureOverlay` handles double-tap seek, incremental vertical brightness/volume + 200% boost slides with interactive on-overlay edge sliders, horizontal timeline scrubbing, pinch-to-zoom/pan, and hold + downward swipe for 2x playback speed (with upward swipe or release restoring the exact prior playback speed).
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
  - **Supported Media Formats**: Video (`MP4`, `MKV`, `WebM`, `AVI`, `MOV`, `M4V`, `3GP`, `TS`, `FLV`), Audio (`MP3`, `M4A`, `AAC`, `FLAC`, `WAV`, `OGG`, `OPUS`), Streaming (`HLS / .m3u8`, `MPEG-DASH / .mpd`, `SmoothStreaming / .ism`, `RTSP`, `MPEG-TS`, progressive HTTP/HTTPS, and shortened/redirected URLs), Playlists (`.m3u`, `.m3u8`), and Subtitles (`.srt`, `.vtt`, `.ttml`, `.dfxp`, `.ass`, `.ssa`).
  - **Limitations**: Does not support Apple FairPlay DRM, RTMP/RTMPS (native RTMP library intentionally omitted), FTP, or Telegram channel/message links (`tg://`, `t.me`).
  - **Verified Android App Links (`https://prismplay.arctixapis.workers.dev/open/<route>`)**:
    - Configured with `android:autoVerify="true"` for host `prismplay.arctixapis.workers.dev` and path prefixes `/open`, `/PrismPlay/open`, `/prismplay/open` (plus backward-compatible `/Player-2/open` and `/player-2/open`).
    - Live Digital Asset Links endpoint (served via Cloudflare Workers Static Assets from `wrangler.jsonc` + `docs/`): `https://prismplay.arctixapis.workers.dev/.well-known/assetlinks.json` (HTTP `200 OK`, `application/json; charset=utf-8`, package `com.aistudio.apexplayer.vqxlyt`, SHA-256 `71:A7:5C:FE:E3:C5:5A:B3:E1:53:7D:C4:BD:76:63:09:E0:A0:2D:7E:08:09:C6:55:23:62:E5:E5:63:04:6F:10`).
    - On-device verification commands after installing the updated APK:
      - `adb shell pm verify-app-links --re-verify com.aistudio.apexplayer.vqxlyt`
      - `adb shell pm get-app-links com.aistudio.apexplayer.vqxlyt`
    - The `prismplay://` custom URI scheme remains completely independent and always functional.
