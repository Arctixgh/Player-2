package com.prismplay.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object AppUpdateConfig {
    const val REPO_OWNER = "Arctixgh"
    const val REPO_NAME = "PrismPlay"
    const val REPO_PATH = "$REPO_OWNER/$REPO_NAME"
    const val REPO_URL = "https://github.com/$REPO_PATH"
    const val RELEASES_PAGE_URL = "$REPO_URL/releases"
    const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/$REPO_PATH/releases/latest"
    const val RELEASES_LIST_API_URL = "https://api.github.com/repos/$REPO_PATH/releases"
    const val WHATS_NEW_PAGE_SIZE = 10

    fun releasesPageApiUrl(page: Int, perPage: Int = WHATS_NEW_PAGE_SIZE): String {
        val safePage = page.coerceAtLeast(1)
        val safePerPage = perPage.coerceIn(1, 50)
        return "$RELEASES_LIST_API_URL?per_page=$safePerPage&page=$safePage"
    }

    /** Minimum interval between repeated in-session automatic checks (15 minutes) to avoid redundant API calls. */
    const val AUTO_CHECK_MIN_INTERVAL_MS = 15 * 60 * 1000L

    /** Optional periodic recheck interval while the application remains running (6 hours). */
    const val PERIODIC_RECHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
}

/**
 * Semantic Version parser and comparator (SemVer 2.0 compatible).
 * Compares version numbers numerically segment-by-segment rather than alphabetically
 * (e.g., v3.10.0 > v3.9.0 and v1.2.10 > v1.2.2).
 */
data class SemanticVersion(
    val numbers: List<Int>,
    val preRelease: String? = null,
    val raw: String = ""
) : Comparable<SemanticVersion> {

    val major: Int get() = numbers.getOrElse(0) { 0 }
    val minor: Int get() = numbers.getOrElse(1) { 0 }
    val patch: Int get() = numbers.getOrElse(2) { 0 }
    val isPreRelease: Boolean get() = !preRelease.isNullOrBlank()

    val normalizedDisplay: String
        get() {
            val base = "${major}.${minor}.${patch}" +
                if (numbers.size > 3) "." + numbers.drop(3).joinToString(".") else ""
            return if (preRelease.isNullOrBlank()) base else "$base-$preRelease"
        }

    override fun compareTo(other: SemanticVersion): Int {
        val maxLen = maxOf(this.numbers.size, other.numbers.size, 3)
        for (i in 0 until maxLen) {
            val a = this.numbers.getOrElse(i) { 0 }
            val b = other.numbers.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        // In SemVer, a normal release (no preRelease) is newer than a pre-release of the same version
        val aPre = this.preRelease
        val bPre = other.preRelease
        return when {
            aPre.isNullOrBlank() && bPre.isNullOrBlank() -> 0
            aPre.isNullOrBlank() && !bPre.isNullOrBlank() -> 1
            !aPre.isNullOrBlank() && bPre.isNullOrBlank() -> -1
            else -> aPre.orEmpty().compareTo(bPre.orEmpty(), ignoreCase = true)
        }
    }

    companion object {
        private val PRERELEASE_KEYWORD_REGEX = Regex(
            "^(alpha|beta|rc|dev|preview|canary|snapshot|pre)([._-].*)?$",
            RegexOption.IGNORE_CASE
        )

        private val SEMVER_EXTRACT_REGEX = Regex(
            "(?:^|[^0-9A-Za-z._-])(?:[vV]|version\\s*|release[-_\\s]*)?(\\d+\\.\\d+(?:\\.\\d+)*)(?:-([0-9A-Za-z._-]+))?(?:\\+[0-9A-Za-z._-]+)?",
            RegexOption.IGNORE_CASE
        )

        private val CI_BUILD_TAG_REGEX = Regex(
            "(?:build|run)[-_#\\s:]*(\\d+)(?:[-_.](\\d+))?",
            RegexOption.IGNORE_CASE
        )

        fun parseOrNull(input: String?): SemanticVersion? {
            if (input.isNullOrBlank()) return null
            val trimmed = input.trim()

            // 1. Try extracting a standard dotted semantic version (e.g., "v3.10.0", "PrismPlay v1.2.0", "v3.10.1-build.18")
            val semVerMatch = SEMVER_EXTRACT_REGEX.find(trimmed)
            if (semVerMatch != null) {
                val numberPart = semVerMatch.groupValues[1]
                val rawSuffix = semVerMatch.groupValues.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
                val parsedNumbers = numberPart.split('.').mapNotNull { it.toIntOrNull() }.toMutableList()
                if (parsedNumbers.isNotEmpty()) {
                    while (parsedNumbers.size < 3) {
                        parsedNumbers.add(0)
                    }
                    // Distinguish actual pre-release tags (-beta.1, -rc.2) from CI build suffixes (-build.18, -1)
                    val preRelease = if (rawSuffix != null && PRERELEASE_KEYWORD_REGEX.matches(rawSuffix)) {
                        rawSuffix
                    } else {
                        null
                    }
                    return SemanticVersion(
                        numbers = parsedNumbers,
                        preRelease = preRelease,
                        raw = trimmed
                    )
                }
            }

            // 2. Fallback for automated GitHub Actions build tags without dotted semver
            //    (e.g., "debug-apk-build-18-1", "Debug APK Build #18", "Workflow Run Number: 18")
            val buildMatch = CI_BUILD_TAG_REGEX.find(trimmed)
            if (buildMatch != null) {
                val runNumber = buildMatch.groupValues[1].toIntOrNull()
                if (runNumber != null) {
                    return SemanticVersion(
                        numbers = listOf(0, 0, runNumber),
                        preRelease = null,
                        raw = trimmed
                    )
                }
            }

            // 3. Fallback for any remaining digit sequence in the tag (e.g. "v18")
            val singleNumber = Regex("(?:^|[vV])(\\d+)$").find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (singleNumber != null) {
                return SemanticVersion(
                    numbers = listOf(singleNumber, 0, 0),
                    preRelease = null,
                    raw = trimmed
                )
            }

            return null
        }

        fun isNewerVersion(installedVersion: String, candidateVersion: String): Boolean {
            val installed = parseOrNull(installedVersion) ?: return false
            val candidate = parseOrNull(candidateVersion) ?: return false
            return candidate > installed
        }
    }
}

data class GitHubReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val contentType: String,
    val sizeBytes: Long,
    val sha256Digest: String? = null
) {
    val isApk: Boolean
        get() = name.endsWith(".apk", ignoreCase = true) ||
            contentType.equals("application/vnd.android.package-archive", ignoreCase = true)
}

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val changelog: String,
    val publishedAtIso: String,
    val formattedReleaseDate: String,
    val htmlUrl: String,
    val isDraft: Boolean,
    val isPrerelease: Boolean,
    val assets: List<GitHubReleaseAsset>
)

data class ParsedReleasesPage(
    val releases: List<GitHubReleaseInfo>,
    val rawItemCount: Int
)

object GitHubReleaseParser {

    fun parseReleaseJson(jsonString: String): GitHubReleaseInfo? {
        if (jsonString.isBlank()) return null
        return try {
            val trimmed = jsonString.trim()
            if (trimmed.startsWith("[")) {
                val array = JSONArray(trimmed)
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val parsed = parseReleaseObject(obj)
                    if (parsed != null && !parsed.isDraft && !parsed.isPrerelease) {
                        return parsed
                    }
                }
                if (array.length() > 0) {
                    array.optJSONObject(0)?.let { parseReleaseObject(it) }
                } else {
                    null
                }
            } else {
                val root = JSONObject(trimmed)
                parseReleaseObject(root)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun parseReleasesArrayJson(
        jsonString: String,
        includePrereleases: Boolean = false
    ): ParsedReleasesPage? {
        if (jsonString.isBlank()) return null
        return try {
            val trimmed = jsonString.trim()
            if (trimmed.startsWith("[")) {
                val array = JSONArray(trimmed)
                val parsedList = mutableListOf<GitHubReleaseInfo>()
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val release = parseReleaseObject(obj) ?: continue
                    if (release.isDraft) continue
                    if (!includePrereleases && release.isPrerelease) continue
                    parsedList.add(release)
                }
                ParsedReleasesPage(
                    releases = parsedList,
                    rawItemCount = array.length()
                )
            } else {
                val root = JSONObject(trimmed)
                val single = parseReleaseObject(root) ?: return null
                val list = if (single.isDraft || (!includePrereleases && single.isPrerelease)) {
                    emptyList()
                } else {
                    listOf(single)
                }
                ParsedReleasesPage(releases = list, rawItemCount = 1)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun serializeReleasesToJson(releases: List<GitHubReleaseInfo>): String {
        val array = JSONArray()
        releases.forEach { release ->
            val obj = JSONObject().apply {
                put("tag_name", release.tagName)
                put("name", release.title)
                put("body", release.changelog)
                put("published_at", release.publishedAtIso)
                put("html_url", release.htmlUrl)
                put("draft", release.isDraft)
                put("prerelease", release.isPrerelease)
                val assetsArray = JSONArray()
                release.assets.forEach { asset ->
                    assetsArray.put(
                        JSONObject().apply {
                            put("name", asset.name)
                            put("browser_download_url", asset.downloadUrl)
                            put("content_type", asset.contentType)
                            put("size", asset.sizeBytes)
                            if (!asset.sha256Digest.isNullOrBlank()) {
                                put("digest", "sha256:${asset.sha256Digest}")
                            }
                        }
                    )
                }
                put("assets", assetsArray)
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun parseReleaseObject(root: JSONObject): GitHubReleaseInfo? {
        val tagName = root.optString("tag_name", "").trim()
        val rawTitle = root.optString("name", "").trim()
        val rawBody = root.optString("body", "").trim()

        // Must look like a valid GitHub release payload
        if (tagName.isEmpty() && rawTitle.isEmpty() && !root.has("assets") && !root.has("id")) {
            return null
        }

        val assetsArray: JSONArray? = root.optJSONArray("assets")
        val assets = mutableListOf<GitHubReleaseAsset>()
        if (assetsArray != null) {
            for (i in 0 until assetsArray.length()) {
                val assetObj = assetsArray.optJSONObject(i) ?: continue
                val assetName = assetObj.optString("name", "").trim()
                val downloadUrl = assetObj.optString("browser_download_url", "").trim()
                val contentType = assetObj.optString("content_type", "").trim()
                val sizeBytes = assetObj.optLong("size", 0L)
                val sha256Digest = parseSha256Digest(assetObj.optString("digest", ""))
                if (assetName.isNotEmpty() && downloadUrl.startsWith("https://", ignoreCase = true)) {
                    assets.add(
                        GitHubReleaseAsset(
                            name = assetName,
                            downloadUrl = downloadUrl,
                            contentType = contentType,
                            sizeBytes = sizeBytes,
                            sha256Digest = sha256Digest
                        )
                    )
                }
            }
        }

        val semVer = SemanticVersion.parseOrNull(tagName)
            ?: SemanticVersion.parseOrNull(rawTitle)
            ?: assets.firstNotNullOfOrNull { SemanticVersion.parseOrNull(it.name) }
            ?: SemanticVersion.parseOrNull(rawBody)
            ?: SemanticVersion(numbers = listOf(0, 0, 0), raw = tagName.ifBlank { rawTitle })

        val isDraft = root.optBoolean("draft", false)
        val isPrerelease = root.optBoolean("prerelease", false) || semVer.isPreRelease
        val body = rawBody.ifBlank {
            "Performance improvements, playback stability updates, and bug fixes."
        }
        val publishedAt = root.optString("published_at", "").trim()
            .ifBlank { root.optString("created_at", "").trim() }
        val htmlUrl = root.optString("html_url", "").trim()
            .ifBlank { AppUpdateConfig.RELEASES_PAGE_URL }

        return GitHubReleaseInfo(
            tagName = tagName.ifBlank { "v${semVer.normalizedDisplay}" },
            versionName = semVer.normalizedDisplay,
            title = rawTitle.ifBlank { "PrismPlay v${semVer.normalizedDisplay}" },
            changelog = body,
            publishedAtIso = publishedAt,
            formattedReleaseDate = formatIsoDate(publishedAt),
            htmlUrl = htmlUrl,
            isDraft = isDraft,
            isPrerelease = isPrerelease,
            assets = assets
        )
    }

    fun formatIsoDate(isoDate: String): String {
        if (isoDate.isBlank()) return "Recent Release"
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed: Date = parser.parse(isoDate) ?: continue
                val formatter = SimpleDateFormat("MMM d, yyyy", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                return formatter.format(parsed)
            } catch (_: Exception) {
            }
        }
        return isoDate.substringBefore('T').ifBlank { isoDate }
    }

    internal fun parseSha256Digest(rawDigest: String?): String? {
        if (rawDigest.isNullOrBlank()) return null
        val cleaned = rawDigest.trim()
            .removePrefix("sha256:")
            .removePrefix("SHA256:")
            .trim()
            .lowercase(Locale.US)
        return cleaned.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' } }
    }
}

/**
 * Selects the best compatible APK asset from a GitHub Release without hardcoding APK filenames.
 * Supports both universal APKs and ABI-specific APKs matching the device's supported ABIs.
 */
object ApkAssetSelector {

    private val KNOWN_ABI_TOKENS = mapOf(
        "arm64-v8a" to listOf("arm64-v8a", "arm64_v8a", "arm64", "aarch64"),
        "armeabi-v7a" to listOf("armeabi-v7a", "armeabi_v7a", "armv7a", "armv7", "arm32"),
        "x86_64" to listOf("x86_64", "x86-64", "amd64"),
        "x86" to listOf("x86")
    )

    fun selectBestApkAsset(
        assets: List<GitHubReleaseAsset>,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList() ?: listOf("arm64-v8a", "armeabi-v7a")
    ): GitHubReleaseAsset? {
        val apkAssets = assets.filter { it.isApk }
        if (apkAssets.isEmpty()) return null

        val normalizedDeviceAbis = supportedAbis.map { it.lowercase(Locale.US) }

        val scoredCandidates = apkAssets.mapNotNull { asset ->
            val lowerName = asset.name.lowercase(Locale.US)
            val detectedAbis = detectAssetAbis(lowerName)
            val isExplicitUniversal = lowerName.contains("universal") || lowerName.contains("all")

            val abiScore: Int = when {
                isExplicitUniversal || detectedAbis.isEmpty() -> {
                    // Universal APK (no restricted ABI token or explicitly marked universal)
                    500
                }
                else -> {
                    val bestDeviceIndex = normalizedDeviceAbis.indexOfFirst { it in detectedAbis }
                    if (bestDeviceIndex < 0) {
                        // Asset is restricted to an ABI not supported by this device
                        return@mapNotNull null
                    }
                    // Prefer primary device ABI (index 0 -> 1000, index 1 -> 900, etc.)
                    1000 - (bestDeviceIndex * 100)
                }
            }

            val buildVariantBonus = when {
                lowerName.contains("unsigned") -> -200
                lowerName.contains("release") -> 50
                else -> 0
            }

            asset to (abiScore + buildVariantBonus)
        }

        return scoredCandidates.maxByOrNull { it.second }?.first
    }

    private fun detectAssetAbis(lowerFileName: String): Set<String> {
        val matched = mutableSetOf<String>()
        // Check x86_64 before x86 so "x86_64" doesn't falsely match standalone "x86"
        val cleanedForX86Check = lowerFileName
            .replace("x86_64", "")
            .replace("x86-64", "")

        for ((canonicalAbi, aliases) in KNOWN_ABI_TOKENS) {
            val targetName = if (canonicalAbi == "x86") cleanedForX86Check else lowerFileName
            val hasAlias = aliases.any { alias ->
                Regex("(^|[^a-z0-9])${Regex.escape(alias)}([^a-z0-9]|$)").containsMatchIn(targetName)
            }
            if (hasAlias) {
                matched.add(canonicalAbi)
            }
        }
        return matched
    }

    fun describeAssetArchitecture(assetName: String): String {
        val lower = assetName.lowercase(Locale.US)
        if (lower.contains("universal") || lower.contains("all")) return "Universal"
        val detected = detectAssetAbis(lower)
        return when {
            "arm64-v8a" in detected -> "arm64-v8a (64-bit)"
            "armeabi-v7a" in detected -> "armeabi-v7a (32-bit)"
            "x86_64" in detected -> "x86_64"
            "x86" in detected -> "x86"
            else -> "Universal"
        }
    }
}

sealed class ApkVerificationResult {
    data class Valid(
        val packageName: String,
        val versionName: String,
        val versionCode: Long,
        val verifiedSha256Hex: String? = null
    ) : ApkVerificationResult()

    data class Invalid(
        val reason: String,
        val errorKind: UpdateErrorKind = UpdateErrorKind.CORRUPTED_PACKAGE
    ) : ApkVerificationResult()
}

interface ApkVerifier {
    fun verifyDownloadedApk(apkFile: File): ApkVerificationResult

    fun verifyDownloadedApk(apkFile: File, expectedSha256Hex: String?): ApkVerificationResult =
        verifyDownloadedApk(apkFile)
}

/**
 * Verifies a downloaded APK's optional SHA-256 digest, ZIP header integrity, package name,
 * version progression, and signing certificate compatibility with the currently installed app.
 */
class AndroidApkPackageVerifier(
    private val context: Context,
    private val installedPackageName: String = context.packageName,
    private val installedVersionName: String = com.prismplay.BuildConfig.VERSION_NAME,
    private val installedVersionCode: Long = com.prismplay.BuildConfig.VERSION_CODE.toLong()
) : ApkVerifier {

    override fun verifyDownloadedApk(apkFile: File): ApkVerificationResult =
        verifyDownloadedApk(apkFile, expectedSha256Hex = null)

    override fun verifyDownloadedApk(apkFile: File, expectedSha256Hex: String?): ApkVerificationResult {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() < 64L) {
            return ApkVerificationResult.Invalid(
                reason = "Downloaded APK file is missing or incomplete. Please retry the download.",
                errorKind = UpdateErrorKind.CORRUPTED_PACKAGE
            )
        }

        val normalizedExpected = GitHubReleaseParser.parseSha256Digest(expectedSha256Hex)
        val actualSha256 = computeFileSha256Hex(apkFile)
        if (normalizedExpected != null) {
            if (actualSha256 == null || !actualSha256.equals(normalizedExpected, ignoreCase = true)) {
                return ApkVerificationResult.Invalid(
                    reason = "Integrity check failed: the downloaded APK checksum does not match the GitHub Release digest. Please retry the download.",
                    errorKind = UpdateErrorKind.CHECKSUM_MISMATCH
                )
            }
        }

        if (!hasValidZipMagicHeader(apkFile)) {
            return ApkVerificationResult.Invalid(
                reason = "The downloaded file is not a valid Android APK package (corrupted archive header).",
                errorKind = UpdateErrorKind.CORRUPTED_PACKAGE
            )
        }

        val pm = context.packageManager
        val archiveInfo: PackageInfo = getArchivePackageInfo(pm, apkFile.absolutePath)
            ?: return ApkVerificationResult.Invalid(
                reason = "Android Package Manager could not parse the downloaded APK file. It may be corrupted or incomplete.",
                errorKind = UpdateErrorKind.CORRUPTED_PACKAGE
            )

        val apkPackageName = archiveInfo.packageName.orEmpty()
        if (apkPackageName != installedPackageName) {
            return ApkVerificationResult.Invalid(
                reason = "Package ID mismatch: Update APK has package '$apkPackageName', expected '$installedPackageName'.",
                errorKind = UpdateErrorKind.CORRUPTED_PACKAGE
            )
        }

        val apkVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        val apkVersionName = archiveInfo.versionName ?: ""

        val semVerNewer = SemanticVersion.isNewerVersion(installedVersionName, apkVersionName)
        if (apkVersionCode < installedVersionCode && !semVerNewer) {
            return ApkVerificationResult.Invalid(
                reason = "Downgrade blocked: Downloaded APK version ($apkVersionName / build $apkVersionCode) is older than installed version ($installedVersionName / build $installedVersionCode).",
                errorKind = UpdateErrorKind.DOWNGRADE_BLOCKED
            )
        }

        val installedCertDigests = getInstalledCertificateDigests(pm, installedPackageName)
        val archiveCertDigests = extractCertificateDigests(archiveInfo)
            .ifEmpty { extractZipMetaInfCertificateDigests(apkFile) }

        // If both installed and archive certificates are available, verify signature compatibility
        if (installedCertDigests.isNotEmpty()) {
            if (archiveCertDigests.isNotEmpty()) {
                val matchesCertificate = archiveCertDigests.any { it in installedCertDigests }
                if (!matchesCertificate) {
                    return ApkVerificationResult.Invalid(
                        reason = "Incompatible signing certificate: The downloaded APK was signed with a different key than the installed app. Open the GitHub Release page to download and clean-install this release once (uninstall the old build first if Android blocks the update).",
                        errorKind = UpdateErrorKind.SIGNATURE_MISMATCH
                    )
                }
            } else if (!hasApkSignatureSchemeBlockOrMetaInf(apkFile)) {
                return ApkVerificationResult.Invalid(
                    reason = "The downloaded APK is unsigned and cannot be installed over the existing application.",
                    errorKind = UpdateErrorKind.SIGNATURE_MISMATCH
                )
            }
        }

        return ApkVerificationResult.Valid(
            packageName = apkPackageName,
            versionName = apkVersionName.ifBlank { installedVersionName },
            versionCode = apkVersionCode,
            verifiedSha256Hex = actualSha256
        )
    }

    companion object {
        fun hasValidZipMagicHeader(file: File): Boolean {
            if (!file.exists() || file.length() < 4L) return false
            return try {
                RandomAccessFile(file, "r").use { raf ->
                    val b0 = raf.read()
                    val b1 = raf.read()
                    val b2 = raf.read()
                    val b3 = raf.read()
                    // ZIP local file header signature: 0x50 0x4B 0x03 0x04 ("PK\x03\x04")
                    b0 == 0x50 && b1 == 0x4B && b2 == 0x03 && b3 == 0x04
                }
            } catch (_: Exception) {
                false
            }
        }

        @Suppress("DEPRECATION")
        private fun getArchivePackageInfo(pm: PackageManager, archivePath: String): PackageInfo? {
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val flags = PackageManager.PackageInfoFlags.of(
                        (PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES).toLong()
                    )
                    pm.getPackageArchiveInfo(archivePath, flags)
                        ?: pm.getPackageArchiveInfo(
                            archivePath,
                            PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                        )
                        ?: pm.getPackageArchiveInfo(archivePath, PackageManager.PackageInfoFlags.of(0L))
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pm.getPackageArchiveInfo(
                        archivePath,
                        PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
                    )
                        ?: pm.getPackageArchiveInfo(archivePath, PackageManager.GET_SIGNING_CERTIFICATES)
                        ?: pm.getPackageArchiveInfo(archivePath, PackageManager.GET_SIGNATURES)
                        ?: pm.getPackageArchiveInfo(archivePath, 0)
                } else {
                    pm.getPackageArchiveInfo(archivePath, PackageManager.GET_SIGNATURES)
                        ?: pm.getPackageArchiveInfo(archivePath, 0)
                }
            } catch (_: Exception) {
                null
            }
        }

        @Suppress("DEPRECATION")
        private fun getInstalledCertificateDigests(pm: PackageManager, packageName: String): Set<String> {
            return try {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(
                            (PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES).toLong()
                        )
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pm.getPackageInfo(
                        packageName,
                        PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
                    )
                } else {
                    pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                }
                extractCertificateDigests(info)
            } catch (_: Exception) {
                emptySet()
            }
        }

        @Suppress("DEPRECATION")
        internal fun extractCertificateDigests(info: PackageInfo): Set<String> {
            val signatures = mutableListOf<ByteArray>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = info.signingInfo
                if (signingInfo != null) {
                    val signers = if (signingInfo.hasMultipleSigners()) {
                        signingInfo.apkContentsSigners
                    } else {
                        signingInfo.signingCertificateHistory
                    }
                    signers?.forEach { sig ->
                        signatures.add(sig.toByteArray())
                    }
                }
            }
            if (signatures.isEmpty()) {
                info.signatures?.forEach { sig ->
                    signatures.add(sig.toByteArray())
                }
            }
            return signatures.map { sha256Hex(it) }.toSet()
        }

        internal fun extractZipMetaInfCertificateDigests(apkFile: File): Set<String> {
            val digests = mutableSetOf<String>()
            try {
                java.util.zip.ZipFile(apkFile).use { zip ->
                    val certFactory = java.security.cert.CertificateFactory.getInstance("X.509")
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        val upperName = entry.name.uppercase(Locale.US)
                        if (upperName.startsWith("META-INF/") &&
                            (upperName.endsWith(".RSA") || upperName.endsWith(".DSA") || upperName.endsWith(".EC"))
                        ) {
                            zip.getInputStream(entry).use { input ->
                                val certs = certFactory.generateCertificates(input)
                                for (cert in certs) {
                                    digests.add(sha256Hex(cert.encoded))
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
            return digests
        }

        internal fun hasApkSignatureSchemeBlockOrMetaInf(apkFile: File): Boolean {
            if (extractZipMetaInfCertificateDigests(apkFile).isNotEmpty()) return true
            // Check for APK Signature Scheme v2/v3 magic ("APK Sig Block 42") near the end of the file
            return try {
                RandomAccessFile(apkFile, "r").use { raf ->
                    val len = raf.length()
                    val tailSize = minOf(len, 65536L).toInt()
                    if (tailSize < 32) return@use false
                    raf.seek(len - tailSize)
                    val buffer = ByteArray(tailSize)
                    raf.readFully(buffer)
                    val ascii = String(buffer, Charsets.ISO_8859_1)
                    ascii.contains("APK Sig Block 42")
                }
            } catch (_: Exception) {
                false
            }
        }

        internal fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun computeFileSha256Hex(file: File): String? {
            if (!file.exists() || !file.isFile) return null
            return try {
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(16 * 1024)
                file.inputStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            } catch (_: Exception) {
                null
            }
        }
    }
}
