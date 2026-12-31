package com.gitdive.app.util

import java.net.URI

sealed interface DeepLinkTarget {
    data class GitHubRepo(val owner: String, val repo: String) : DeepLinkTarget
    data class CodebergRepo(val owner: String, val repo: String) : DeepLinkTarget
}

/**
 * Safely parses `github.com/<owner>/<repo>` and `codeberg.org/<owner>/<repo>` deep links.
 * Filters out non-repository reserved site paths (e.g. `/topics`, `/settings`, `/explore`).
 */
object DeepLinkParser {

    private val RESERVED_OWNERS = setOf(
        "topics", "settings", "explore", "trending", "search", "orgs", "features",
        "pricing", "login", "signup", "join", "about", "security", "sponsors",
        "marketplace", "notifications", "pulls", "issues", "new", "user", "api"
    )

    private val SAFE_SEGMENT = Regex("""^[A-Za-z0-9._-]+$""")

    fun parse(rawUrl: String?): DeepLinkTarget? {
        if (rawUrl.isNullOrBlank()) return null
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https" && scheme != "http") return null

        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        val segments = uri.path
            ?.split('/')
            ?.filter { it.isNotBlank() }
            ?: return null
        if (segments.size < 2) return null

        val owner = segments[0]
        val repo = segments[1].removeSuffix(".git")
        if (owner.lowercase() in RESERVED_OWNERS) return null
        if (!SAFE_SEGMENT.matches(owner) || !SAFE_SEGMENT.matches(repo)) return null

        return when (host) {
            "github.com" -> DeepLinkTarget.GitHubRepo(owner, repo)
            "codeberg.org" -> DeepLinkTarget.CodebergRepo(owner, repo)
            else -> null
        }
    }
}
