package com.gitdive.app.util

import android.os.Build
import com.gitdive.app.data.model.ApkAsset
import com.gitdive.app.data.model.CloudIndexApk
import com.gitdive.app.data.model.GhAsset
import com.gitdive.app.data.model.ReleaseAsset

/**
 * Detected Android CPU architecture (ABI) from an APK filename.
 */
enum class ApkAbi(val rawName: String, val displayLabel: String) {
    ARM64_V8A("arm64-v8a", "arm64-v8a"),
    ARMEABI_V7A("armeabi-v7a", "armeabi-v7a"),
    X86_64("x86_64", "x86_64"),
    X86("x86", "x86"),
    UNIVERSAL("universal", "universal"),
    UNKNOWN("unknown", "")
}

/**
 * Ranked APK asset with Smart ABI matching metadata.
 */
data class RankedApkAsset<T>(
    val item: T,
    val name: String,
    val abi: ApkAbi,
    val isCompatible: Boolean,
    val isRecommended: Boolean,
    val rankScore: Int
)

/**
 * Smart ABI Selector for GitDive.
 *
 * - Matches `Build.SUPPORTED_ABIS` priority order against APK asset filenames.
 * - Filters out checksum, signature, and metadata files (`.sha256`, `.asc`, `.idsig`, etc.).
 * - Distinguishes compatible vs incompatible architectures and picks one recommended APK.
 */
object SmartAbiSelector {

    private val IGNORED_EXTENSIONS = listOf(
        ".sha256",
        ".sha256sum",
        ".sha1",
        ".sha512",
        ".md5",
        ".asc",
        ".sig",
        ".minisig",
        ".gpg",
        ".pem",
        ".idsig",
        ".txt",
        ".json",
        ".yml",
        ".yaml",
        ".xml",
        ".sum",
        ".checksum",
        ".checksums",
        ".zsync"
    )

    private val ARM64_REGEX = Regex(
        """(?:^|[^a-z0-9])(arm64[-_]?v8a|arm64|aarch64|armv8l?|v8a)(?:[^a-z0-9]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val ARMEABI_V7A_REGEX = Regex(
        """(?:^|[^a-z0-9])(armeabi[-_]?v7a|armeabi|armv7a?|arm32|v7a)(?:[^a-z0-9]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val X86_64_REGEX = Regex(
        """(?:^|[^a-z0-9])(x86[-_]?64|amd64|x64)(?:[^a-z0-9]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val X86_REGEX = Regex(
        """(?:^|[^a-z0-9])(x86|i686|i386|ia32)(?:[^a-z0-9]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val UNIVERSAL_REGEX = Regex(
        """(?:^|[^a-z0-9])(universal|fat|all|noarch)(?:[^a-z0-9]|$)""",
        RegexOption.IGNORE_CASE
    )

    private val DEBUG_HINT_REGEX = Regex(
        """(?:^|[^a-z0-9])(debug|unsigned|nightly-unsigned)(?:[^a-z0-9]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val RELEASE_HINT_REGEX = Regex(
        """(?:^|[^a-z0-9])(release|signed|stable|prod)(?:[^a-z0-9]|$)""",
        RegexOption.IGNORE_CASE
    )

    /** Returns the current device's supported ABIs in priority order (safe under JVM tests). */
    fun deviceAbis(): List<String> =
        try {
            Build.SUPPORTED_ABIS?.filter { it.isNotBlank() }.orEmpty()
                .ifEmpty { listOf("arm64-v8a", "armeabi-v7a") }
        } catch (_: Throwable) {
            listOf("arm64-v8a", "armeabi-v7a")
        }

    /** True for checksum, signature, or non-installer sidecar files that must be ignored as APKs. */
    fun isChecksumOrSignatureFile(fileName: String): Boolean {
        val lower = fileName.trim().lowercase()
        if (lower.isEmpty()) return true
        if (IGNORED_EXTENSIONS.any { lower.endsWith(it) }) return true
        if (lower == "checksums" || lower == "sha256sums" || lower == "shasums") return true
        return false
    }

    /**
     * True only when [fileName] is a genuine APK installer and not a checksum/signature file
     * (e.g. rejects `app-release.apk.sha256`, `app.apk.asc`, `app.apk.idsig`).
     */
    fun isInstallableApk(
        fileName: String,
        sizeBytes: Long = -1L,
        assetState: String = ""
    ): Boolean {
        val lower = fileName.trim().lowercase()
        if (isChecksumOrSignatureFile(lower)) return false
        if (!lower.endsWith(".apk")) return false
        if (assetState.equals("failure", ignoreCase = true)) return false
        if (sizeBytes >= 0L && sizeBytes !in 10_000L..2_000_000_000L) return false
        return true
    }

    /** Detects the ABI encoded inside an APK filename using word-boundary-safe regexes. */
    fun detectAbi(fileName: String): ApkAbi {
        val base = fileName.substringAfterLast('/').removeSuffix(".apk").removeSuffix(".APK")
        return when {
            ARM64_REGEX.containsMatchIn(base) -> ApkAbi.ARM64_V8A
            ARMEABI_V7A_REGEX.containsMatchIn(base) -> ApkAbi.ARMEABI_V7A
            X86_64_REGEX.containsMatchIn(base) -> ApkAbi.X86_64
            X86_REGEX.containsMatchIn(base) -> ApkAbi.X86
            UNIVERSAL_REGEX.containsMatchIn(base) -> ApkAbi.UNIVERSAL
            else -> ApkAbi.UNKNOWN
        }
    }

    /** Normalizes arbitrary ABI strings (from `Build.SUPPORTED_ABIS` or JSON metadata) to [ApkAbi]. */
    fun normalizeAbi(raw: String?): ApkAbi {
        if (raw.isNullOrBlank()) return ApkAbi.UNKNOWN
        return when (raw.trim().lowercase().replace('_', '-')) {
            "arm64-v8a", "arm64", "aarch64", "armv8", "armv8a" -> ApkAbi.ARM64_V8A
            "armeabi-v7a", "armeabi", "armv7", "armv7a", "arm32" -> ApkAbi.ARMEABI_V7A
            "x86-64", "amd64", "x64" -> ApkAbi.X86_64
            "x86", "i686", "i386", "ia32" -> ApkAbi.X86
            "universal", "fat", "all", "noarch" -> ApkAbi.UNIVERSAL
            else -> ApkAbi.UNKNOWN
        }
    }

    /**
     * Ranks installable APK assets for [supportedAbis] and flags the single best compatible APK
     * with `isRecommended = true`. Non-APK and checksum/signature files are excluded automatically.
     */
    fun <T> rankAssets(
        assets: List<T>,
        supportedAbis: List<String> = deviceAbis(),
        nameOf: (T) -> String,
        sizeOf: (T) -> Long = { -1L },
        stateOf: (T) -> String = { "" },
        abiHintOf: (T) -> String? = { null }
    ): List<RankedApkAsset<T>> {
        val deviceOrder = supportedAbis
            .map { normalizeAbi(it) }
            .filter { it != ApkAbi.UNKNOWN && it != ApkAbi.UNIVERSAL }
            .distinct()

        val installable = assets.filter { item ->
            isInstallableApk(nameOf(item), sizeOf(item), stateOf(item))
        }
        if (installable.isEmpty()) return emptyList()

        val scored = installable.mapIndexed { index, item ->
            val fileName = nameOf(item)
            val abi = normalizeAbi(abiHintOf(item)).takeIf { it != ApkAbi.UNKNOWN }
                ?: detectAbi(fileName)

            val abiMatchIndex = deviceOrder.indexOf(abi)
            val isCompatible: Boolean
            val baseScore: Int

            when {
                abiMatchIndex >= 0 -> {
                    // Higher priority for earlier entries in Build.SUPPORTED_ABIS (e.g. primary arm64-v8a).
                    isCompatible = true
                    baseScore = 1000 - (abiMatchIndex * 120)
                }
                abi == ApkAbi.UNIVERSAL -> {
                    isCompatible = true
                    baseScore = 650
                }
                abi == ApkAbi.UNKNOWN -> {
                    // Unlabelled APKs (common on F-Droid or single-APK releases) are usually universal.
                    isCompatible = true
                    baseScore = 600
                }
                else -> {
                    isCompatible = false
                    baseScore = 50
                }
            }

            var bonus = 0
            if (DEBUG_HINT_REGEX.containsMatchIn(fileName)) bonus -= 180
            if (RELEASE_HINT_REGEX.containsMatchIn(fileName)) bonus += 25
            // Prefer exact-named APK slightly over fdroid/foss flavor duplicates only as a gentle tie-breaker.
            if (fileName.contains("standard", ignoreCase = true) || fileName.contains("normal", ignoreCase = true)) {
                bonus += 10
            }

            // Preserve original relative order slightly on ties.
            val finalScore = baseScore + bonus - index.coerceAtMost(20)
            RankedApkAsset(
                item = item,
                name = fileName,
                abi = abi,
                isCompatible = isCompatible,
                isRecommended = false,
                rankScore = finalScore
            )
        }.sortedByDescending { it.rankScore }

        val recommendedIndex = scored.indexOfFirst { it.isCompatible }
        if (recommendedIndex < 0) return scored

        return scored.mapIndexed { idx, ranked ->
            if (idx == recommendedIndex) ranked.copy(isRecommended = true) else ranked
        }
    }

    /** Picks the single best [GhAsset] for this device (ignores checksums/signatures). */
    fun pickBestGhAsset(
        assets: List<GhAsset>,
        supportedAbis: List<String> = deviceAbis()
    ): GhAsset? = rankAssets(
        assets = assets,
        supportedAbis = supportedAbis,
        nameOf = { it.name },
        sizeOf = { it.size },
        stateOf = { it.state }
    ).firstOrNull { it.isRecommended }?.item

    /** Ranks [ReleaseAsset] list for display inside RepoDetailScreen. */
    fun rankReleaseAssets(
        assets: List<ReleaseAsset>,
        supportedAbis: List<String> = deviceAbis()
    ): List<RankedApkAsset<ReleaseAsset>> = rankAssets(
        assets = assets,
        supportedAbis = supportedAbis,
        nameOf = { it.name },
        sizeOf = { it.size }
    )

    /** Picks the single best [CloudIndexApk] for this device. */
    fun pickBestCloudApk(
        apks: List<CloudIndexApk>,
        supportedAbis: List<String> = deviceAbis()
    ): CloudIndexApk? = rankAssets(
        assets = apks,
        supportedAbis = supportedAbis,
        nameOf = { it.name },
        sizeOf = { if (it.size > 0L) it.size else -1L },
        abiHintOf = { it.abi }
    ).firstOrNull { it.isRecommended }?.item

    /** Picks the single best [ApkAsset] for this device. */
    fun pickBestApkAsset(
        apks: List<ApkAsset>,
        supportedAbis: List<String> = deviceAbis()
    ): ApkAsset? = rankAssets(
        assets = apks,
        supportedAbis = supportedAbis,
        nameOf = { it.name },
        sizeOf = { if (it.size > 0L) it.size else -1L }
    ).firstOrNull { it.isRecommended }?.item
}
