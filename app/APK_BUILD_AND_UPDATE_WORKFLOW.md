# PrismPlay: Complete APK Build, Signing & Update Workflow Guide

This document serves as the master blueprint for building, signing, updating, and automating APK releases for **PrismPlay** (an advanced Android streaming and media playback application built with Kotlin and Jetpack Compose). You can share this document with any AI assistant or developer to seamlessly replicate, maintain, or update the application build pipeline without friction.

---

## 1. Project Architecture & Tech Stack

- **Language**: Kotlin 100%
- **UI Framework**: Jetpack Compose with Material Design 3 (M3) & Dynamic Color Theme Studio
- **Build System**: Gradle with Kotlin DSL (`build.gradle.kts`), Version Catalogs (`libs.versions.toml`)
- **Media Engine**: AndroidX Media3 ExoPlayer (`HLS`, `DASH`, `SmoothStreaming`, `RTSP`, Progressive HTTP/HTTPS, bundled FFmpeg audio decoder)
- **Local Persistence**: Room Database & DataStore Preferences
- **CI/CD Automation**: GitHub Actions (`.github/workflows/build-apk.yml`)

---

## 2. Mandatory Version Bumping & Release Rule

Every code change, feature addition, or bug fix must follow **Semantic Versioning (`MAJOR.MINOR.PATCH`)** and increment the version consistently across all reference points:
1. **`app/build.gradle.kts`**:
   - `versionCode` must be strictly monotonically increasing (e.g., `132`, `133`, ...).
   - `versionName` must reflect Semantic Versioning (e.g., `"3.72.1"`).
2. **`ExampleRobolectricTest.kt`**:
   - Update version assertions (`assertTrue(BuildConfig.VERSION_CODE >= 132)` and `assertEquals("3.72.1", BuildConfig.VERSION_NAME)`).
3. **`WhatsNewSection.kt` (`RecentUpdatesCatalog`)**:
   - Add a new `RecentUpdateRelease` entry at the top of `entries` with release notes and highlights.
4. **`WhatsNewUpdatesRobolectricTest.kt`**:
   - Update test action tags to match the new version string (e.g., `"whats_new_action_3.72.1"`).

---

## 3. Signing Key Configuration & Verification

To ensure seamless in-place APK updates on user devices without signature mismatch errors, signing keys are strictly managed via deterministic fallbacks or secure GitHub Secrets.

### A. Signing Configuration in `app/build.gradle.kts`
```kotlin
signingConfigs {
    create("release") {
        val envPath = System.getenv("KEYSTORE_PATH")
        val defaultPath = "${rootDir}/my-upload-key.jks"
        val fallbackPath = "${rootDir}/debug.keystore"
        val resolvedPath = if (envPath != null) envPath else if (file(defaultPath).exists()) defaultPath else fallbackPath
        storeFile = file(resolvedPath)
        storePassword = System.getenv("STORE_PASSWORD") ?: "android"
        keyAlias = if (envPath != null || file(defaultPath).exists()) "upload" else "androiddebugkey"
        keyPassword = System.getenv("KEY_PASSWORD") ?: "android"
    }
    create("debugConfig") {
        storeFile = file("${rootDir}/debug.keystore")
        storePassword = "android"
        keyAlias = "androiddebugkey"
        keyPassword = "android"
    }
}
```

### B. GitHub Repository Secrets for Production Releases
For production Google Play or signed release builds, configure these three secrets in your GitHub repository (`Settings -> Secrets and variables -> Actions`):
1. `UPLOAD_KEYSTORE_BASE64`: Base64-encoded JKS keystore file (`base64 my-upload-key.jks | tr -d '\n'`).
2. `STORE_PASSWORD`: Keystore store password.
3. `KEY_PASSWORD`: Keystore key password.

If these secrets are absent, the CI/CD pipeline automatically and deterministically falls back to the project's embedded `./debug.keystore` so builds never fail unpredictably while preventing ephemeral signing certificate mismatches.

---

## 4. GitHub Actions CI/CD Pipeline (`.github/workflows/build-apk.yml`)

Below is the complete, production-grade GitHub Actions YAML code used to compile release APKs, verify signatures with `apksigner`, and publish GitHub Releases automatically:

```yaml
name: Build and Publish APK & AAB

on:
  push:
    branches:
      - main
  workflow_dispatch:
    inputs:
      build_debug:
        description: 'Also build and upload Debug APK artifact'
        type: boolean
        required: false
        default: false
      build_aab:
        description: 'Also build Release AAB for Google Play'
        type: boolean
        required: false
        default: false

permissions:
  contents: write

concurrency:
  group: build-apk-${{ github.ref }}
  cancel-in-progress: true

jobs:
  build-and-publish:
    name: Build Release APKs & Publish Update
    runs-on: ubuntu-latest

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4
        with:
          fetch-depth: 1

      - name: Set up Temurin Java 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Verify Java environment
        shell: bash
        run: |
          set -euo pipefail
          java -version
          echo "JAVA_HOME=${JAVA_HOME:-<unset>}"

          JAVA_VERSION_LINE=$(java -version 2>&1 | head -n 1 || true)
          JAVA_RAW=$(printf '%s' "$JAVA_VERSION_LINE" | sed -n 's/.*"\([^"]*\)".*/\1/p')
          if [ -z "$JAVA_RAW" ]; then
            echo "::error::Unable to detect the active Java version."
            exit 1
          fi

          case "$JAVA_RAW" in
            1.*)
              JAVA_MAJOR=$(printf '%s' "$JAVA_RAW" | cut -d'.' -f2)
              ;;
            *)
              JAVA_MAJOR=$(printf '%s' "$JAVA_RAW" | cut -d'.' -f1 | sed 's/[^0-9].*//')
              ;;
          esac

          if ! [[ "$JAVA_MAJOR" =~ ^[0-9]+$ ]]; then
            echo "::error::Could not parse Java major version from '${JAVA_RAW}'."
            exit 1
          fi

          echo "Detected Java major version: ${JAVA_MAJOR}"
          if [ "$JAVA_MAJOR" -lt 17 ]; then
            echo "::error::Java 17 or newer is required, but detected Java ${JAVA_MAJOR}."
            exit 1
          fi

      - name: Set up Gradle 9.3.1
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '9.3.1'

      - name: Restore or create debug keystore
        shell: bash
        run: |
          set -euo pipefail
          if [ -f "./debug.keystore" ] && [ -s "./debug.keystore" ]; then
            echo "Debug keystore already present at ./debug.keystore; keeping existing keystore."
          elif [ -f "./debug.keystore.base64" ] && [ -s "./debug.keystore.base64" ]; then
            echo "Restoring project debug keystore from ./debug.keystore.base64..."
            base64 -d ./debug.keystore.base64 > ./debug.keystore 2>/dev/null || base64 --decode ./debug.keystore.base64 > ./debug.keystore
          else
            echo "Restoring deterministic project debug keystore from embedded base64..."
            FIXED_KEYSTORE_B64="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"
            printf '%s' "$FIXED_KEYSTORE_B64" | base64 -d > ./debug.keystore 2>/dev/null || printf '%s' "$FIXED_KEYSTORE_B64" | base64 --decode > ./debug.keystore
          fi

          if [ ! -f "./debug.keystore" ] || [ ! -s "./debug.keystore" ]; then
            echo "::error::Debug keystore ./debug.keystore could not be restored or created."
            exit 1
          fi
          echo "Debug keystore verified."

      - name: Configure release signing
        id: release_signing
        env:
          UPLOAD_KEYSTORE_BASE64: ${{ secrets.UPLOAD_KEYSTORE_BASE64 }}
          STORE_PASSWORD: ${{ secrets.STORE_PASSWORD }}
          KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}
        shell: bash
        run: |
          set -euo pipefail
          if [ -n "${UPLOAD_KEYSTORE_BASE64:-}" ] && [ -n "${STORE_PASSWORD:-}" ] && [ -n "${KEY_PASSWORD:-}" ]; then
            KEYSTORE_OUT="${RUNNER_TEMP}/my-upload-key.jks"
            printf '%s' "$UPLOAD_KEYSTORE_BASE64" | base64 -d > "$KEYSTORE_OUT" 2>/dev/null || printf '%s' "$UPLOAD_KEYSTORE_BASE64" | base64 --decode > "$KEYSTORE_OUT"
            if [ ! -s "$KEYSTORE_OUT" ]; then
              echo "::error::Decoded release upload keystore is empty."
              exit 1
            fi
            echo "KEYSTORE_PATH=${KEYSTORE_OUT}" >> "$GITHUB_ENV"
            echo "STORE_PASSWORD=${STORE_PASSWORD}" >> "$GITHUB_ENV"
            echo "KEY_PASSWORD=${KEY_PASSWORD}" >> "$GITHUB_ENV"
            echo "custom_secrets=true" >> "$GITHUB_OUTPUT"
            echo "enabled=true (custom upload keystore)" >> "$GITHUB_OUTPUT"
            echo "Release signing keystore restored from repository UPLOAD_KEYSTORE_BASE64 secret."
          elif [ -f "./my-upload-key.jks" ] && [ -n "${STORE_PASSWORD:-}" ] && [ -n "${KEY_PASSWORD:-}" ]; then
            echo "KEYSTORE_PATH=$(pwd)/my-upload-key.jks" >> "$GITHUB_ENV"
            echo "STORE_PASSWORD=${STORE_PASSWORD}" >> "$GITHUB_ENV"
            echo "KEY_PASSWORD=${KEY_PASSWORD}" >> "$GITHUB_ENV"
            echo "custom_secrets=true" >> "$GITHUB_OUTPUT"
            echo "enabled=true (repository upload keystore)" >> "$GITHUB_OUTPUT"
            echo "Using repository ./my-upload-key.jks with provided store/key password secrets."
          else
            if [ ! -f "./debug.keystore" ] || [ ! -s "./debug.keystore" ]; then
              echo "::error::Deterministic fallback keystore ./debug.keystore is missing."
              exit 1
            fi
            echo "custom_secrets=false" >> "$GITHUB_OUTPUT"
            echo "enabled=true (deterministic project keystore)" >> "$GITHUB_OUTPUT"
            echo "Custom release secrets not configured; signing release builds with deterministic project keystore (./debug.keystore)."
          fi

      - name: Build release ABI-split & universal APKs
        shell: bash
        run: |
          set -euo pipefail
          gradle :app:assembleRelease --stacktrace --build-cache
          ls -lh app/build/outputs/apk/release/*.apk

      - name: Build debug APK (optional)
        if: inputs.build_debug == true
        shell: bash
        run: |
          set -euo pipefail
          gradle :app:assembleDebug --stacktrace --build-cache

      - name: Build release Android App Bundle (AAB) (optional)
        if: inputs.build_aab == true
        shell: bash
        run: |
          set -euo pipefail
          gradle :app:bundleRelease --stacktrace --build-cache

      - name: Verify release APKs (and optional AAB)
        id: verify_release
        shell: bash
        run: |
          set -euo pipefail
          SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
          APKSIGNER_BIN=$(ls -1 "${SDK_ROOT}"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -n 1 || true)
          EXPECTED_DIGEST=""

          FILES=(
            "app/build/outputs/apk/release/app-arm64-v8a-release.apk"
            "app/build/outputs/apk/release/app-armeabi-v7a-release.apk"
            "app/build/outputs/apk/release/app-universal-release.apk"
          )
          if [ "${{ inputs.build_aab == true }}" = "true" ]; then
            FILES+=("app/build/outputs/bundle/release/app-release.aab")
          fi

          for f in "${FILES[@]}"; do
            if [ ! -f "$f" ] || [ ! -s "$f" ]; then
              echo "::error::Expected release output missing or empty: ${f}"
              exit 1
            fi
            echo "Verified ${f}: $(wc -c < "$f") bytes"
            if [[ "$f" == *.apk ]] && [ -n "$APKSIGNER_BIN" ]; then
              APKSIGNER_OUT=$("$APKSIGNER_BIN" verify --print-certs "$f" 2>&1)
              CERT_SHA256=$(printf '%s\n' "$APKSIGNER_OUT" | tr -d '\r' | grep -iE 'certificate.*sha-256|sha-256 digest' | grep -oE '[0-9a-fA-F]{64}' | head -n 1 | tr '[:upper:]' '[:lower:]' || true)
              echo "  Signer SHA-256: ${CERT_SHA256:-unknown}"
              if [ -z "$CERT_SHA256" ]; then
                echo "::error::Release APK has no valid signing certificate: ${f}"
                exit 1
              fi
              if [ -z "$EXPECTED_DIGEST" ]; then
                EXPECTED_DIGEST="$CERT_SHA256"
              elif [ "$CERT_SHA256" != "$EXPECTED_DIGEST" ]; then
                echo "::error::Signing certificate mismatch on ${f}: expected ${EXPECTED_DIGEST}, got ${CERT_SHA256}"
                exit 1
              fi
            fi
          done

      - name: Prepare release assets
        id: prepare_asset
        shell: bash
        run: |
          set -euo pipefail
          APP_VERSION_NAME=$(sed -n 's/.*versionName[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' app/build.gradle.kts | head -n 1)
          if [ -z "$APP_VERSION_NAME" ]; then
            APP_VERSION_NAME="1.0.${GITHUB_RUN_NUMBER}"
          fi

          RELEASE_DIR="${RUNNER_TEMP}/release-asset-${GITHUB_RUN_NUMBER}-${GITHUB_RUN_ATTEMPT}"
          mkdir -p "$RELEASE_DIR"

          cp "app/build/outputs/apk/release/app-universal-release.apk" "${RELEASE_DIR}/PrismPlay-v${APP_VERSION_NAME}-universal-release-build-${GITHUB_RUN_NUMBER}.apk"
          cp "app/build/outputs/apk/release/app-arm64-v8a-release.apk" "${RELEASE_DIR}/PrismPlay-v${APP_VERSION_NAME}-arm64-v8a-release-build-${GITHUB_RUN_NUMBER}.apk"
          cp "app/build/outputs/apk/release/app-armeabi-v7a-release.apk" "${RELEASE_DIR}/PrismPlay-v${APP_VERSION_NAME}-armeabi-v7a-release-build-${GITHUB_RUN_NUMBER}.apk"
          PRIMARY_NAME="PrismPlay-v${APP_VERSION_NAME}-universal-release-build-${GITHUB_RUN_NUMBER}.apk"

          echo "release_dir=${RELEASE_DIR}" >> "$GITHUB_OUTPUT"
          echo "asset_name=${PRIMARY_NAME}" >> "$GITHUB_OUTPUT"

      - name: Publish artifacts to GitHub Releases
        id: publish_release
        continue-on-error: true
        env:
          GH_TOKEN: ${{ github.token }}
          RELEASE_DIR: ${{ steps.prepare_asset.outputs.release_dir }}
        shell: bash
        run: |
          set -euo pipefail
          APP_VERSION_NAME=$(sed -n 's/.*versionName[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' app/build.gradle.kts | head -n 1)
          APP_VERSION_CODE=$(sed -n 's/.*versionCode[[:space:]]*=[[:space:]]*\([0-9][0-9]*\).*/\1/p' app/build.gradle.kts | head -n 1)
          RELEASE_TAG="v${APP_VERSION_NAME}-build.${GITHUB_RUN_NUMBER}.${GITHUB_RUN_ATTEMPT}"
          RELEASE_TITLE="PrismPlay v${APP_VERSION_NAME} (Build #${APP_VERSION_CODE})"

          gh release create "$RELEASE_TAG" "${RELEASE_DIR}"/* \
            --target "$GITHUB_SHA" \
            --title "$RELEASE_TITLE" \
            --notes "Automated release build for PrismPlay v${APP_VERSION_NAME} (versionCode ${APP_VERSION_CODE})" \
            --latest
```

---

## 5. Sharing with Any AI Assistant

When prompting any AI assistant to build or update this repository, provide this concise prompt block:

> "This is an Android project built with Kotlin and Jetpack Compose (Material 3). It uses Gradle Kotlin DSL, AndroidX Media3 ExoPlayer, Room, and a GitHub Actions workflow (`.github/workflows/build-apk.yml`) for building signed APKs and AABs. Always follow Semantic Versioning, bump `versionCode` monotonically in `app/build.gradle.kts`, update version assertions in Robolectric tests, and maintain deterministic signing key fallback support."
