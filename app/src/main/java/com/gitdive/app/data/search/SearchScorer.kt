package com.gitdive.app.data.search

import com.gitdive.app.data.model.ContentKind
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.util.Fmt

/**
 * Canonical deduplication + relevance scorer for HyperSearch.
 * - Prioritizes exact app/repository/package matches, prefixes, and word boundaries.
 * - Explicitly rewards recently created/updated repos AND never penalizes 0-star repos
 *   when they match the query well.
 */
object SearchScorer {

    /**
     * Canonical identifier for deduplication:
     * GitHub repos (and F-Droid apps mapped to GitHub URLs) share `owner/repo` lowercase;
     * pure F-Droid apps use `fdroid:<packageName>`.
     */
    fun canonicalKey(card: RepoCard): String {
        val full = card.fullName.trim().lowercase()
        val isPackageOnlySource = card.source == RepoSource.FDROID || card.source == RepoSource.IZZYONDROID
        if (card.source == RepoSource.CODEBERG || card.source == RepoSource.FORGEJO || card.source == RepoSource.GITEA) {
            return "${card.source.name.lowercase()}:$full"
        }
        if (!isPackageOnlySource || full.contains('/')) {
            return full
        }
        val pkg = card.fdroidPackage?.trim()?.lowercase()
        return if (!pkg.isNullOrBlank()) "fdroid:$pkg" else card.id.trim().lowercase()
    }

    /** Merges two cards representing the same canonical repository without losing source badges or APK readiness. */
    fun mergePair(a: RepoCard, b: RepoCard): RepoCard {
        val aPkgOnly = a.source == RepoSource.FDROID || a.source == RepoSource.IZZYONDROID
        val primary = if (!aPkgOnly) a else b
        val secondary = if (primary === a) b else a
        val combinedSource = if (
            primary.source != secondary.source &&
            (primary.source == RepoSource.GITHUB || secondary.source == RepoSource.GITHUB) &&
            (primary.source == RepoSource.FDROID || secondary.source == RepoSource.FDROID ||
                primary.source == RepoSource.IZZYONDROID || secondary.source == RepoSource.IZZYONDROID)
        ) RepoSource.BOTH else primary.source
        return primary.copy(
            source = combinedSource,
            fdroidPackage = primary.fdroidPackage ?: secondary.fdroidPackage,
            fdroidInfo = primary.fdroidInfo ?: secondary.fdroidInfo,
            contentState = when {
                primary.contentState == ContentState.READY -> ContentState.READY
                secondary.contentState == ContentState.READY -> ContentState.READY
                else -> primary.contentState
            },
            kind = if (primary.kind == ContentKind.APP || secondary.kind == ContentKind.APP) ContentKind.APP else primary.kind,
            release = primary.release ?: secondary.release,
            stars = maxOf(primary.stars, secondary.stars),
            forks = maxOf(primary.forks, secondary.forks),
            description = primary.description.ifBlank { secondary.description },
            avatar = primary.avatar.ifBlank { secondary.avatar }
        )
    }

    /** Deduplicates multiple provider lists into one canonical list. */
    fun deduplicate(vararg lists: List<RepoCard>): List<RepoCard> {
        val byKey = LinkedHashMap<String, RepoCard>()
        for (list in lists) {
            for (card in list) {
                val key = canonicalKey(card)
                val existing = byKey[key]
                byKey[key] = if (existing != null) mergePair(existing, card) else card
            }
        }
        return byKey.values.toList()
    }

    /**
     * Scores a single card against a normalized lowercase query.
     * Supports exact slug, exact name, prefix, token match, brand-new/0-star recency boost.
     */
    fun score(
        card: RepoCard,
        normalizedQuery: String,
        tokens: List<String>,
        nowMs: Long = System.currentTimeMillis()
    ): Double {
        if (normalizedQuery.isBlank()) return 0.0
        var s = 0.0
        val repoLower = card.repo.lowercase()
        val displayLower = card.display.lowercase()
        val fullLower = card.fullName.lowercase()
        val descLower = card.description.lowercase()
        val pkgLower = card.fdroidPackage?.lowercase().orEmpty()

        // 1. Exact matches
        when {
            fullLower == normalizedQuery -> s += 1200.0
            repoLower == normalizedQuery || displayLower == normalizedQuery -> s += 1000.0
            pkgLower.isNotEmpty() && pkgLower == normalizedQuery -> s += 980.0
            pkgLower.endsWith(".$normalizedQuery") -> s += 900.0
        }

        // 2. Prefix matches
        if (repoLower.startsWith(normalizedQuery) || displayLower.startsWith(normalizedQuery)) {
            s += 520.0
        } else if (fullLower.startsWith(normalizedQuery)) {
            s += 400.0
        }

        // 3. Substring & token matches
        if (repoLower.contains(normalizedQuery) || displayLower.contains(normalizedQuery)) {
            s += 220.0
        }
        if (descLower.contains(normalizedQuery)) {
            s += 90.0
        }

        for (t in tokens) {
            if (t.length < 2) continue
            if (repoLower == t || displayLower == t) s += 160.0
            else if (repoLower.contains(t) || displayLower.contains(t)) s += 75.0
            if (pkgLower.contains(t)) s += 55.0
            if (descLower.contains(t)) s += 25.0
            if (card.topics.any { it.lowercase() == t }) s += 60.0
            else if (card.topics.any { it.lowercase().contains(t) }) s += 30.0
        }

        // 4. Availability & source bonuses
        if (card.contentState == ContentState.READY) s += 70.0
        if (card.source == RepoSource.BOTH) s += 55.0
        if (card.kind == ContentKind.APP) s += 25.0
        if (card.archived) s -= 80.0

        // 5. Freshness boost (supports brand-new repos even with 0 stars!)
        val pushedMs = Fmt.parseEpochMs(card.pushedAt.ifBlank { card.updatedAt })
        val createdMs = Fmt.parseEpochMs(card.createdAt)
        val newestMs = maxOf(pushedMs, createdMs)
        if (newestMs > 0L) {
            val ageHours = ((nowMs - newestMs) / 3_600_000L).coerceAtLeast(0L)
            s += when {
                ageHours <= 24L -> 85.0
                ageHours <= 24L * 7L -> 55.0
                ageHours <= 24L * 30L -> 30.0
                ageHours <= 24L * 90L -> 12.0
                else -> 0.0
            }
        }
        // Small explicit fairness boost for very new repositories (< 14 days old, even 0 stars)
        if (createdMs > 0L && (nowMs - createdMs) <= 14L * 86_400_000L) {
            s += 40.0
        }

        // 6. Logarithmic popularity tie-breaker (capped so 0-star exact/new matches never get drowned out!)
        if (card.stars > 0) {
            s += (kotlin.math.ln1p(card.stars.toDouble()) * 8.0).coerceAtMost(95.0)
        }

        return s
    }

    /** Ranks cards using relevance scoring or recency-first (Schwartzian O(N) timestamp parse). */
    fun rank(
        cards: List<RepoCard>,
        rawQuery: String,
        sortNewest: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): List<RepoCard> {
        if (cards.size <= 1) return cards
        if (sortNewest) {
            // Pre-compute epoch millis once per item instead of inside comparator.
            val keyed = Array(cards.size) { i ->
                val c = cards[i]
                val ts = Fmt.parseEpochMs(c.pushedAt.ifBlank { c.updatedAt.ifBlank { c.createdAt } })
                val rel = if (rawQuery.length >= 2) {
                    val q = rawQuery.trim().lowercase()
                    val exact = c.repo.equals(q, ignoreCase = true) ||
                        c.display.equals(q, ignoreCase = true) ||
                        c.fullName.equals(q, ignoreCase = true)
                    if (exact) 1 else 0
                } else 0
                Triple(rel, ts, c)
            }
            keyed.sortWith(
                compareByDescending<Triple<Int, Long, RepoCard>> { it.first }
                    .thenByDescending { it.second }
            )
            return keyed.map { it.third }
        }

        val normalized = rawQuery.trim().lowercase()
        val tokens = normalized.split(' ', '/', '_', '-').filter { it.isNotBlank() }
        val scored = Array(cards.size) { i ->
            val c = cards[i]
            score(c, normalized, tokens, nowMs) to c
        }
        scored.sortByDescending { it.first }
        return scored.map { it.second }
    }
}
