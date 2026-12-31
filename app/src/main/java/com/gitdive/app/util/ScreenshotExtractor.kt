package com.gitdive.app.util

import com.gitdive.app.data.remote.GitHubApiService
import kotlinx.coroutines.CancellationException

/**
 * Extracts real app screenshots from:
 * 1. GitHub `fastlane/metadata/android/{locale}/images/phoneScreenshots/`
 * 2. Markdown & HTML `<img>` URLs inside `README.md` (filtering out shields, badges, and tiny icons).
 */
object ScreenshotExtractor {

    private val MD_IMAGE_REGEX = Regex("""!\[[^\]]*]\(([^)\s]+)(?:\s+"[^"]*")?\)""")
    private val HTML_IMG_REGEX = Regex("""<img[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    private val IGNORED_HOSTS = listOf(
        "img.shields.io",
        "badgen.net",
        "badges.frapsoft.com",
        "codecov.io",
        "coveralls.io",
        "api.codacy.com",
        "sonarcloud.io",
        "travis-ci.org",
        "travis-ci.com",
        "circleci.com",
        "jitpack.io",
        "github.com/badges",
        "star-history.com",
        "contrib.rocks",
        "repology.org",
        "hosted.weblate.org",
        "fdroid.gitlab.io"
    )

    private val IMAGE_EXTS = listOf(".png", ".jpg", ".jpeg", ".webp")

    /** Resolves relative README image URLs to raw.githubusercontent.com HTTPS URLs. */
    fun extractFromReadme(
        markdown: String?,
        owner: String,
        repo: String,
        defaultBranch: String = "main",
        maxItems: Int = 12
    ): List<String> {
        if (markdown.isNullOrBlank()) return emptyList()
        val rawUrls = mutableListOf<String>()
        MD_IMAGE_REGEX.findAll(markdown).forEach { rawUrls.add(it.groupValues[1]) }
        HTML_IMG_REGEX.findAll(markdown).forEach { rawUrls.add(it.groupValues[1]) }

        return rawUrls
            .mapNotNull { normalizeImageUrl(it, owner, repo, defaultBranch) }
            .filterNot { isBadgeOrIcon(it) }
            .distinct()
            .take(maxItems)
    }

    /** Probes standard fastlane screenshot paths via GitHub Contents API. */
    suspend fun fetchFastlaneScreenshots(
        api: GitHubApiService,
        owner: String,
        repo: String,
        maxItems: Int = 12
    ): List<String> {
        val candidatePaths = listOf(
            "fastlane/metadata/android/en-US/images/phoneScreenshots",
            "fastlane/metadata/android/en/images/phoneScreenshots",
            "fastlane/metadata/android/ar/images/phoneScreenshots"
        )
        for (path in candidatePaths) {
            try {
                val entries = api.getRepoContents(owner, repo, path)
                val urls = entries
                    .filter { it.type == "file" && isSupportedImage(it.name) }
                    .sortedBy { it.name }
                    .mapNotNull { it.downloadUrl?.takeIf { u -> u.startsWith("https://") } }
                    .take(maxItems)
                if (urls.isNotEmpty()) return urls
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Path does not exist in this repo — continue to next candidate.
            }
        }
        return emptyList()
    }

    private fun normalizeImageUrl(
        raw: String,
        owner: String,
        repo: String,
        defaultBranch: String
    ): String? {
        val trimmed = raw.trim().removePrefix("<").removeSuffix(">")
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> {
                if (trimmed.contains("github.com/$owner/$repo/blob/", ignoreCase = true)) {
                    trimmed
                        .replace("https://github.com/", "https://raw.githubusercontent.com/")
                        .replace("/blob/", "/")
                } else {
                    trimmed
                }
            }
            trimmed.startsWith("http://", ignoreCase = true) -> null // HTTPS only
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> {
                val clean = trimmed.removePrefix("./").removePrefix("/")
                if (clean.isBlank() || clean.startsWith("#")) null
                else "https://raw.githubusercontent.com/$owner/$repo/$defaultBranch/$clean"
            }
        }
    }

    private fun isSupportedImage(name: String): Boolean {
        val lower = name.substringBefore('?').lowercase()
        return IMAGE_EXTS.any { lower.endsWith(it) }
    }

    private fun isBadgeOrIcon(url: String): Boolean {
        val lower = url.lowercase()
        if (IGNORED_HOSTS.any { lower.contains(it) }) return true
        val path = lower.substringBefore('?')
        if (path.endsWith(".svg") || path.endsWith(".gif")) return true
        if (path.contains("/badge") || path.contains("shield") || path.contains("workflow")) return true
        if (path.contains("buymeacoffee") || path.contains("ko-fi") || path.contains("paypal") || path.contains("liberapay")) {
            return true
        }
        if (path.endsWith("/logo.png") || path.endsWith("/icon.png") || path.endsWith("ic_launcher.png")) {
            return true
        }
        return false
    }
}
