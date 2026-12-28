package com.gitdive.app.data

import com.gitdive.app.data.model.ApkAsset
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.ContentKind
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.DiscoverData
import com.gitdive.app.data.model.DiscoverWindow
import com.gitdive.app.data.model.FDroidPackageInfo
import com.gitdive.app.data.model.FreshDiscoverResult
import com.gitdive.app.data.model.GhAsset
import com.gitdive.app.data.model.GhRelease
import com.gitdive.app.data.model.GhRepo
import com.gitdive.app.data.model.ReleaseAsset
import com.gitdive.app.data.model.ReleaseFull
import com.gitdive.app.data.model.ReleaseLite
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoDetail
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.data.model.parseSha256Digest
import com.gitdive.app.data.remote.FDroidApiService
import com.gitdive.app.data.remote.FDroidIndexV2Parser
import com.gitdive.app.data.remote.GitHubApiService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException
import java.io.IOException
import java.io.InterruptedIOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap

/* =====================================================================
   GitHub + F-Droid data layer — single source of truth for the UI.
   - Memory cache with 10-minute TTL (protects the 60 req/h anonymous
     GitHub budget; a personal token raises it to 5,000 req/h).
   - Honest error taxonomy: rate_limit / not_found / network / generic.
   - Honest content state: READY only when a real APK asset exists.
   - Source labelling: GITHUB / FDROID / BOTH.
   ===================================================================== */

class AppRepository(
    private val api: GitHubApiService,
    private val fdroidApi: FDroidApiService? = null
) {

    private data class CacheEntry(val at: Long, val value: Any?)

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val callTimestamps = ArrayDeque<Long>()
    private val callTimestampsLock = Any()

    private val fdroidIndexMutex = Mutex()

    // Cached F-Droid index snapshot (lightweight list parsed from index-v2.json)
    @Volatile
    private var fdroidIndexCache: List<FDroidPackageInfo>? = null

    @Volatile
    private var fdroidIndexCachedAt: Long = 0L

    companion object {
        private const val TTL_MS = 10 * 60 * 1000L
        private const val FRESH_LIVE_TTL_MS = 30 * 1000L
        private const val MAX_CACHE_ENTRIES = 120
        private const val FDROID_INDEX_TTL_MS = 15 * 60 * 1000L
        private const val FDROID_INDEX_MAX_ITEMS = 4000
        private const val FDROID_INDEX_TIMEOUT_MS = 12_000L
        private const val FDROID_REPO_BASE = "https://f-droid.org/repo"

        private val GITHUB_URL_REGEX =
            Regex("""https?://github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\.git)?(?:/|$|\?|#)""")

        private val FDROID_PKG_REGEX =
            Regex("""https?://f-droid\.org/(?:[a-z]{2}(?:-[A-Z]{2})?/)?packages/([A-Za-z0-9_.]+)""")

        private val ISO_INSTANT_SECONDS: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC)

        private val ISO_DATE_UTC: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC)

        fun extractGitHubSlug(url: String?): Pair<String, String>? {
            if (url.isNullOrBlank()) return null
            val match = GITHUB_URL_REGEX.find(url) ?: return null
            val owner = match.groupValues[1]
            val repo = match.groupValues[2]
            if (owner.isBlank() || repo.isBlank()) return null
            return owner to repo
        }

        fun extractFDroidPackage(text: String?): String? {
            if (text.isNullOrBlank()) return null
            return FDROID_PKG_REGEX.find(text)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        }

        private val APP_TOPICS = setOf(
            "android", "android-app", "apk", "flutter", "react-native",
            "kotlin-multiplatform", "mobile-app", "desktop-app", "app",
            "electron", "tauri", "pwa", "webapp", "ios-app"
        )

        fun normalize(r: GhRepo, display: String? = null): RepoCard {
            val guessedKind =
                if (r.topics.any { it.lowercase() in APP_TOPICS }) {
                    ContentKind.APP
                } else {
                    ContentKind.PROJECT
                }
            val catalogMatch = findCatalogApp(r.owner.login, r.name)
            return RepoCard(
                id = r.fullName,
                owner = r.owner.login,
                repo = r.name,
                display = display ?: r.name.replaceFirstChar { it.uppercase() },
                fullName = r.fullName,
                description = r.description ?: "",
                homepage = r.homepage?.takeIf { it.isNotBlank() },
                htmlUrl = r.htmlUrl,
                stars = r.stars,
                forks = r.forks,
                openIssues = r.openIssues,
                language = r.language,
                license = r.license?.spdxId?.takeIf { it != "NOASSERTION" },
                topics = r.topics,
                createdAt = r.createdAt,
                updatedAt = r.updatedAt,
                pushedAt = r.pushedAt,
                avatar = r.owner.avatarUrl,
                defaultBranch = r.defaultBranch,
                archived = r.archived,
                isFork = r.isFork,
                kind = guessedKind,
                contentState = ContentState.UNKNOWN,
                release = null,
                source = RepoSource.GITHUB,
                fdroidPackage = catalogMatch?.fdroidPackage
            )
        }

        fun analyzeReleases(releases: List<GhRelease>): Pair<ReleaseLite?, ContentState> {
            if (releases.isEmpty()) return null to ContentState.SOURCE

            val stableFirst = releases.sortedBy { if (it.prerelease) 1 else 0 }
            val rel = stableFirst.first()

            val apkAssets = rel.assets.filter { a: GhAsset ->
                a.name.endsWith(".apk", true) &&
                    a.size in 10_000..2_000_000_000L &&
                    a.state != "failure"
            }
            val apk = apkAssets.firstOrNull()?.let {
                ApkAsset(
                    id = it.id,
                    name = it.name,
                    size = it.size,
                    url = it.downloadUrl,
                    downloads = it.downloads,
                    sha256 = parseSha256Digest(it.digest)
                )
            }
            val lite = ReleaseLite(
                tag = rel.tag,
                name = rel.name,
                publishedAt = rel.publishedAt,
                prerelease = rel.prerelease,
                htmlUrl = rel.htmlUrl,
                notes = rel.notes,
                apk = apk,
                assetsCount = rel.assets.size
            )
            return lite to (if (apk != null) ContentState.READY else ContentState.RELEASE)
        }

        fun fdroidToRepoCard(info: FDroidPackageInfo): RepoCard {
            val ghSlug = extractGitHubSlug(info.sourceCodeUrl)
            val owner = ghSlug?.first ?: "f-droid"
            val repo = ghSlug?.second ?: info.packageName
            val ts = info.lastUpdatedIso.orEmpty()
            return RepoCard(
                id = if (ghSlug != null) "${ghSlug.first}/${ghSlug.second}" else "fdroid:${info.packageName}",
                owner = owner,
                repo = repo,
                display = info.name,
                fullName = if (ghSlug != null) "${ghSlug.first}/${ghSlug.second}" else info.packageName,
                description = info.summary,
                homepage = "https://f-droid.org/packages/${info.packageName}/",
                htmlUrl = info.sourceCodeUrl ?: "https://f-droid.org/packages/${info.packageName}/",
                stars = 0,
                forks = 0,
                openIssues = 0,
                language = null,
                license = info.license,
                topics = listOf("android", "f-droid"),
                createdAt = ts,
                updatedAt = ts,
                pushedAt = ts,
                avatar = info.iconUrl.orEmpty(),
                defaultBranch = "main",
                archived = false,
                isFork = false,
                kind = ContentKind.APP,
                contentState = ContentState.READY,
                release = ReleaseLite(
                    tag = info.versionName,
                    name = info.versionName,
                    publishedAt = info.lastUpdatedIso,
                    prerelease = false,
                    htmlUrl = "https://f-droid.org/packages/${info.packageName}/",
                    notes = null,
                    apk = ApkAsset(
                        id = info.versionCode,
                        name = info.apkName.substringAfterLast('/'),
                        size = info.sizeBytes,
                        url = info.downloadUrl,
                        downloads = 0,
                        sha256 = info.sha256
                    ),
                    assetsCount = 1
                ),
                source = RepoSource.FDROID,
                fdroidPackage = info.packageName,
                fdroidInfo = info
            )
        }

        /**
         * Merges GitHub and F-Droid cards without losing source attribution.
         * Matching repos (same owner/repo ignoring case) become RepoSource.BOTH.
         */
        fun mergeSources(github: List<RepoCard>, fdroid: List<RepoCard>): List<RepoCard> {
            val byKey = LinkedHashMap<String, RepoCard>()
            for (g in github) {
                byKey[g.fullName.lowercase()] = g
            }
            for (f in fdroid) {
                val key = f.fullName.lowercase()
                val existing = byKey[key]
                if (existing != null) {
                    byKey[key] = existing.copy(
                        source = RepoSource.BOTH,
                        fdroidPackage = f.fdroidPackage ?: existing.fdroidPackage,
                        fdroidInfo = f.fdroidInfo ?: existing.fdroidInfo,
                        contentState = if (existing.contentState == ContentState.UNKNOWN && f.fdroidInfo != null) {
                            ContentState.READY
                        } else {
                            existing.contentState
                        }
                    )
                } else {
                    byKey[f.id.lowercase()] = f
                }
            }
            return byKey.values.toList()
        }

        /**
         * Builds real GitHub search query qualifiers and sort order for Fresh Discover.
         * Returns Pair(query, sort).
         */
        fun buildFreshQuery(
            window: DiscoverWindow,
            categorySlug: String?,
            type: CategoryType,
            now: Instant = Instant.now()
        ): Pair<String, String> {
            val isDefaultScope = categorySlug.isNullOrBlank() || categorySlug == "all"
            val scopeQualifier = when {
                type == CategoryType.ALL && isDefaultScope -> ""
                type == CategoryType.APPS && isDefaultScope ->
                    "topic:android-app OR topic:android OR topic:flutter"
                type == CategoryType.PROJECTS && isDefaultScope -> "topic:android OR topic:open-source"
                else -> ""
            }
            val categoryTopic = when (categorySlug) {
                "all" -> ""
                "android" -> "topic:android OR topic:android-app OR topic:apk"
                "crossplatform" -> "topic:flutter OR topic:react-native OR topic:kotlin-multiplatform"
                "desktop" -> "topic:desktop-app OR topic:electron OR topic:tauri"
                "media" -> "topic:media OR topic:music-player OR topic:video-player OR topic:podcast"
                "privacy" -> "topic:privacy OR topic:2fa OR topic:password-manager OR topic:security"
                "communication" -> "topic:messenger OR topic:chat-app OR topic:mastodon"
                "productivity" -> "topic:productivity OR topic:notes-app OR topic:todo-app OR topic:rss"
                "development" -> "topic:developer-tools OR topic:terminal OR topic:ide"
                "utilities" -> "topic:utilities OR topic:file-manager OR topic:launcher OR topic:cli"
                "web" -> "topic:web OR topic:webapp OR topic:pwa"
                "games" -> "topic:game OR topic:mobile-game"
                "libraries" -> "topic:android-library OR topic:kotlin-library OR topic:library"
                else -> scopeQualifier
            }
            val baseQualifier = if (isDefaultScope) {
                scopeQualifier
            } else {
                categoryTopic
            }

            val timeQualifier = when (window) {
                DiscoverWindow.JUST_NOW -> "pushed:>${ISO_INSTANT_SECONDS.format(now.minus(15, ChronoUnit.MINUTES))}"
                DiscoverWindow.LAST_HOUR -> "pushed:>${ISO_INSTANT_SECONDS.format(now.minus(1, ChronoUnit.HOURS))}"
                DiscoverWindow.TODAY -> "pushed:>${ISO_INSTANT_SECONDS.format(now.minus(24, ChronoUnit.HOURS))}"
                DiscoverWindow.THIS_WEEK -> "pushed:>${ISO_DATE_UTC.format(now.minus(7, ChronoUnit.DAYS))}"
                DiscoverWindow.NEW_RELEASES -> "created:>${ISO_INSTANT_SECONDS.format(now.minus(7, ChronoUnit.DAYS))}"
                DiscoverWindow.RECENTLY_UPDATED -> "pushed:>${ISO_DATE_UTC.format(now.minus(14, ChronoUnit.DAYS))}"
            }

            val combined = if (baseQualifier.isBlank()) timeQualifier else "$baseQualifier $timeQualifier"
            return combined to "updated"
        }
    }

    /* -------------------- cache + budget -------------------- */

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> cached(
        key: String,
        ttlMs: Long = TTL_MS,
        forceRefresh: Boolean = false,
        fetch: suspend () -> T
    ): T {
        if (!forceRefresh) {
            val entry = cache[key]
            if (entry != null && System.currentTimeMillis() - entry.at < ttlMs) {
                return entry.value as T
            }
        }
        val value = withCallBudget { fetch() }
        pruneCacheIfNeeded()
        cache[key] = CacheEntry(System.currentTimeMillis(), value)
        return value
    }

    private fun pruneCacheIfNeeded() {
        val now = System.currentTimeMillis()
        if (cache.size < MAX_CACHE_ENTRIES) return
        val expiredKeys = cache.entries.filter { now - it.value.at >= TTL_MS }.map { it.key }
        expiredKeys.forEach { cache.remove(it) }
        if (cache.size >= MAX_CACHE_ENTRIES) {
            val oldest = cache.entries.sortedBy { it.value.at }.take(cache.size - MAX_CACHE_ENTRIES + 16)
            oldest.forEach { cache.remove(it.key) }
        }
    }

    private suspend fun <T> withCallBudget(block: suspend () -> T): T {
        val now = System.currentTimeMillis()
        synchronized(callTimestampsLock) {
            while (callTimestamps.isNotEmpty() && now - callTimestamps.first() > 3_600_000L) {
                callTimestamps.removeFirst()
            }
            callTimestamps.addLast(now)
        }
        return try {
            block()
        } catch (e: CancellationException) {
            synchronized(callTimestampsLock) { callTimestamps.remove(now) }
            throw e
        } catch (e: Exception) {
            synchronized(callTimestampsLock) { callTimestamps.remove(now) }
            throw e
        }
    }

    fun cacheSize(): Int = cache.size + (fdroidIndexCache?.size ?: 0)

    fun clearCache() {
        cache.clear()
        fdroidIndexCache = null
        fdroidIndexCachedAt = 0L
    }

    fun callsThisHour(): Int = synchronized(callTimestampsLock) { callTimestamps.size }

    private fun mapError(e: Exception): AppException = when (e) {
        is AppException -> e
        is HttpException -> when {
            e.code() == 403 || e.code() == 429 -> AppException.RateLimit()
            e.response()?.headers()?.get("X-RateLimit-Remaining") == "0" -> AppException.RateLimit()
            e.code() == 404 -> AppException.NotFound()
            e.code() in 500..599 -> AppException.Network()
            else -> AppException.Generic()
        }
        is TimeoutCancellationException, is InterruptedIOException, is IOException -> AppException.Network()
        else -> AppException.Generic()
    }

    private suspend fun <T> guarded(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw mapError(e)
        }
    }

    /* -------------------- F-Droid helpers -------------------- */

    private suspend fun loadFDroidIndexIfNeeded(): List<FDroidPackageInfo> = fdroidIndexMutex.withLock {
        val service = fdroidApi ?: return@withLock emptyList()
        val cachedList = fdroidIndexCache
        if (cachedList != null && System.currentTimeMillis() - fdroidIndexCachedAt < FDROID_INDEX_TTL_MS) {
            return@withLock cachedList
        }
        return@withLock try {
            val parsed = withTimeoutOrNull(FDROID_INDEX_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    service.getIndexV2().byteStream().use { stream ->
                        FDroidIndexV2Parser.parseStream(stream, maxResults = FDROID_INDEX_MAX_ITEMS)
                    }
                }
            } ?: return@withLock cachedList ?: emptyList()
            fdroidIndexCache = parsed
            fdroidIndexCachedAt = System.currentTimeMillis()
            parsed
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            cachedList ?: emptyList()
        }
    }

    suspend fun searchFDroid(query: String, limit: Int = 15): List<RepoCard> {
        val service = fdroidApi ?: return emptyList()
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()

        // First search in cached index v2 entries.
        val index = loadFDroidIndexIfNeeded()
        val fromIndex = index.filter { entry ->
            entry.name.lowercase().contains(q) ||
                entry.summary.lowercase().contains(q) ||
                entry.packageName.lowercase().contains(q)
        }.take(limit).map { fdroidToRepoCard(it) }

        if (fromIndex.isNotEmpty()) return fromIndex

        // If query looks like a package name, probe /api/v1/packages/{packageName} directly.
        if (q.contains('.') && !q.contains(' ')) {
            val pkg = fetchFDroidPackage(q)
            if (pkg != null) return listOf(fdroidToRepoCard(pkg))
        }

        // Also match known catalog apps mapped to real F-Droid packages.
        val catalogMatches = APP_CATALOG.filter { app ->
            app.fdroidPackage != null && (
                app.display.lowercase().contains(q) ||
                    app.repo.lowercase().contains(q) ||
                    app.keywords.any { it.lowercase().contains(q) }
                )
        }.take(3)

        val resolved = mutableListOf<RepoCard>()
        for (app in catalogMatches) {
            val pkg = app.fdroidPackage ?: continue
            val info = fetchFDroidPackage(pkg) ?: continue
            val card = fdroidToRepoCard(info).copy(
                id = "${app.owner}/${app.repo}",
                owner = app.owner,
                repo = app.repo,
                fullName = "${app.owner}/${app.repo}",
                display = app.display,
                htmlUrl = "https://github.com/${app.owner}/${app.repo}"
            )
            resolved.add(card)
        }
        return resolved
    }

    suspend fun fetchFDroidPackage(packageName: String): FDroidPackageInfo? {
        val service = fdroidApi ?: return null
        val key = "fdroid:pkg:$packageName"
        val cachedEntry = cache[key]
        if (cachedEntry != null && System.currentTimeMillis() - cachedEntry.at < TTL_MS) {
            return cachedEntry.value as? FDroidPackageInfo
        }

        // Prefer richer info from index-v2 cache when already present (includes size, sha256, summary).
        val fromIndex = fdroidIndexCache?.firstOrNull { it.packageName == packageName }
        return try {
            val v1 = service.getPackage(packageName)
            val suggested = v1.packages.firstOrNull { it.versionCode == v1.suggestedVersionCode }
                ?: v1.packages.maxByOrNull { it.versionCode }
                ?: return fromIndex
            val apkName = "${packageName}_${suggested.versionCode}.apk"
            val merged = FDroidPackageInfo(
                packageName = packageName,
                name = fromIndex?.name ?: packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() },
                summary = fromIndex?.summary.orEmpty(),
                versionName = suggested.versionName.ifBlank { suggested.versionCode.toString() },
                versionCode = suggested.versionCode,
                sizeBytes = if (fromIndex?.versionCode == suggested.versionCode) fromIndex.sizeBytes else 0L,
                sha256 = if (fromIndex?.versionCode == suggested.versionCode) fromIndex.sha256 else null,
                downloadUrl = "$FDROID_REPO_BASE/$apkName",
                apkName = apkName,
                license = fromIndex?.license,
                sourceCodeUrl = fromIndex?.sourceCodeUrl,
                iconUrl = fromIndex?.iconUrl,
                lastUpdatedIso = fromIndex?.lastUpdatedIso
            )
            cache[key] = CacheEntry(System.currentTimeMillis(), merged)
            merged
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            fromIndex
        }
    }

    /* -------------------- public API -------------------- */

    suspend fun search(
        query: String,
        scopeAppsOnly: Boolean,
        page: Int = 1,
        perPage: Int = 50,
        sort: String? = null
    ): Pair<Int, List<RepoCard>> = guarded {
        val q = if (scopeAppsOnly) {
            "$query (topic:android OR topic:flutter OR topic:mobile-app)"
        } else {
            query
        }
        val ttl = if (sort == "updated") FRESH_LIVE_TTL_MS else TTL_MS
        var githubError: AppException? = null
        var resTotal = 0
        val githubCards = try {
            val res = cached("search:$q:${sort.orEmpty()}:$page:$perPage", ttlMs = ttl) {
                api.searchRepos(query = q, sort = sort, order = "desc", perPage = perPage, page = page)
            }
            resTotal = res.totalCount
            res.items.map { normalize(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            githubError = mapError(e)
            emptyList()
        }

        val fdroidCards = if (page == 1 && fdroidApi != null) {
            searchFDroid(query, limit = 25)
        } else {
            emptyList()
        }

        val merged = mergeSources(githubCards, fdroidCards)
        if (merged.isEmpty() && githubError != null) {
            throw githubError
        }
        val totalCount = resTotal + merged.count { it.source == RepoSource.FDROID }
        totalCount to merged
    }

    /** Repo card + honest release state (repo + releases calls). */
    suspend fun getRepoCard(owner: String, repo: String, forceRefresh: Boolean = false): RepoCard = guarded {
        val ghRepo = cached("repo:$owner/$repo", forceRefresh = forceRefresh) { api.getRepo(owner, repo) }
        var card = normalize(ghRepo)

        try {
            val releases = cached("releases:$owner/$repo:20", forceRefresh = forceRefresh) {
                api.getReleases(owner, repo, perPage = 20)
            }
            val (lite, state) = analyzeReleases(releases)
            card = card.copy(
                release = lite,
                contentState = state,
                kind = if (state == ContentState.READY) ContentKind.APP else card.kind
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            card = card.copy(contentState = ContentState.UNKNOWN)
        }
        card
    }

    /**
     * Loads a verified featured app independently:
     * - Queries up to 3 catalog apps in parallel (bounded timeout) so Home never stalls on a serial waterfall.
     * - If GitHub fails or returns no ready app, falls back to a real F-Droid catalog package.
     * - Never swallows CancellationException; throws real AppException only if ALL sources fail.
     */
    suspend fun getFeaturedApp(forceRefresh: Boolean = false): RepoCard? = guarded {
        val candidates = APP_CATALOG.take(3)
        var lastError: AppException? = null

        val ghResults = coroutineScope {
            candidates.map { entry ->
                async {
                    try {
                        val card = withTimeoutOrNull(8_000L) {
                            getRepoCard(entry.owner, entry.repo, forceRefresh = forceRefresh)
                        }
                        if (card != null && card.contentState == ContentState.READY) {
                            card.copy(display = entry.display)
                        } else {
                            card?.copy(display = entry.display)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastError = mapError(e)
                        null
                    }
                }
            }.awaitAll()
        }

        val readyGitHub = ghResults.firstOrNull { it != null && it.contentState == ContentState.READY }
        if (readyGitHub != null) return@guarded readyGitHub

        // Fallback: try real F-Droid package info for the first catalog app with an F-Droid package.
        if (fdroidApi != null) {
            for (entry in candidates) {
                val pkgName = entry.fdroidPackage ?: continue
                val info = withTimeoutOrNull(6_000L) { fetchFDroidPackage(pkgName) } ?: continue
                return@guarded fdroidToRepoCard(info).copy(
                    id = "${entry.owner}/${entry.repo}",
                    owner = entry.owner,
                    repo = entry.repo,
                    fullName = "${entry.owner}/${entry.repo}",
                    display = entry.display,
                    htmlUrl = "https://github.com/${entry.owner}/${entry.repo}"
                )
            }
        }

        val anyGitHub = ghResults.firstOrNull { it != null }
        if (anyGitHub != null) return@guarded anyGitHub

        if (lastError != null) throw lastError!!
        null
    }

    /**
     * Loads real trending apps independently using a valid GitHub Search query
     * (within GitHub's 5-boolean-operator limit to avoid HTTP 422).
     * Throws honest AppException (RateLimit / Network / Generic) on failure.
     */
    suspend fun getTrendingRepos(forceRefresh: Boolean = false): List<RepoCard> = guarded {
        val since = ISO_DATE_UTC.format(Instant.now().minus(7, ChronoUnit.DAYS))
        val primaryQuery = "topic:android-app pushed:>$since"
        val res = withTimeout(12_000L) {
            cached(
                key = "trending:android-app:$since",
                ttlMs = 5 * 60 * 1000L,
                forceRefresh = forceRefresh
            ) {
                api.searchRepos(
                    query = primaryQuery,
                    sort = "stars",
                    order = "desc",
                    perPage = 16,
                    page = 1
                )
            }
        }
        if (res.items.isNotEmpty()) {
            return@guarded res.items.map { normalize(it) }
        }

        // Secondary fallback query if no items matched the 7-day window.
        val fallback = withTimeout(12_000L) {
            cached(
                key = "trending:android:fallback",
                ttlMs = 5 * 60 * 1000L,
                forceRefresh = forceRefresh
            ) {
                api.searchRepos(
                    query = "topic:android",
                    sort = "stars",
                    order = "desc",
                    perPage = 16,
                    page = 1
                )
            }
        }
        fallback.items.map { normalize(it) }
    }

    /** Home combined helper (parallel & non-blocking across sources). */
    suspend fun getDiscover(forceRefresh: Boolean = false): DiscoverData = guarded {
        coroutineScope {
            val featuredDef = async {
                try {
                    getFeaturedApp(forceRefresh = forceRefresh)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            val trendingDef = async {
                try {
                    getTrendingRepos(forceRefresh = forceRefresh)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            }
            DiscoverData(featured = featuredDef.await(), trending = trendingDef.await())
        }
    }

    /**
     * Fresh Discover feed built on real timestamps with window qualifiers
     * (pushed:>, created:>) sorted by recency.
     * Never invents counters or fake items — when rate limited, returns an honest
     * empty result with rateLimited = true.
     */
    suspend fun getFreshDiscover(
        window: DiscoverWindow,
        categorySlug: String?,
        type: CategoryType,
        now: Instant = Instant.now(),
        forceRefresh: Boolean = false
    ): FreshDiscoverResult = guarded {
        val (query, sort) = buildFreshQuery(window, categorySlug, type, now)
        val ttl = when (window) {
            DiscoverWindow.JUST_NOW, DiscoverWindow.LAST_HOUR -> FRESH_LIVE_TTL_MS
            else -> TTL_MS
        }
        var rateLimited = false
        val githubItems = try {
            val res = cached(
                key = "fresh:$window:$categorySlug:$type:$query",
                ttlMs = ttl,
                forceRefresh = forceRefresh
            ) {
                api.searchRepos(
                    query = query,
                    sort = sort,
                    order = "desc",
                    perPage = 50,
                    page = 1
                )
            }
            res.items.map { normalize(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val mapped = mapError(e)
            if (mapped is AppException.RateLimit) {
                rateLimited = true
                emptyList()
            } else {
                throw mapped
            }
        }

        // Merge F-Droid entries when viewing Apps/All and category supports Android packages.
        val includeFDroid = type != CategoryType.PROJECTS &&
            categorySlug != "web" &&
            categorySlug != "libraries" &&
            categorySlug != "desktop" &&
            fdroidApi != null

        val fdroidItems = if (includeFDroid && !rateLimited) {
            if (forceRefresh) {
                fdroidIndexCachedAt = 0L
            }
            val cutoff = when (window) {
                DiscoverWindow.JUST_NOW -> now.minus(15, ChronoUnit.MINUTES)
                DiscoverWindow.LAST_HOUR -> now.minus(1, ChronoUnit.HOURS)
                DiscoverWindow.TODAY -> now.minus(24, ChronoUnit.HOURS)
                DiscoverWindow.THIS_WEEK -> now.minus(7, ChronoUnit.DAYS)
                DiscoverWindow.NEW_RELEASES -> now.minus(7, ChronoUnit.DAYS)
                DiscoverWindow.RECENTLY_UPDATED -> now.minus(14, ChronoUnit.DAYS)
            }
            loadFDroidIndexIfNeeded()
                .mapNotNull { pkg ->
                    val ts = pkg.lastUpdatedIso?.let { runCatching { Instant.parse(it) }.getOrNull() }
                    if (ts != null && !ts.isBefore(cutoff)) ts to pkg else null
                }
                .sortedByDescending { it.first }
                .take(30)
                .map { fdroidToRepoCard(it.second) }
        } else {
            emptyList()
        }

        val merged = mergeSources(githubItems, fdroidItems)
            .sortedByDescending { item ->
                val ts = if (window == DiscoverWindow.NEW_RELEASES) item.createdAt else item.pushedAt
                runCatching { Instant.parse(ts) }.getOrNull() ?: Instant.EPOCH
            }

        FreshDiscoverResult(
            items = merged,
            queryUsed = query,
            rateLimited = rateLimited,
            fdroidIncluded = fdroidItems.isNotEmpty()
        )
    }

    /** Category listing — merges the category's GitHub queries + F-Droid sorted by recency so brand-new apps appear. */
    suspend fun getCategoryItems(
        slug: String,
        type: CategoryType,
        forceRefresh: Boolean = false
    ): List<RepoCard> = guarded {
        val category = findCategory(slug) ?: return@guarded emptyList()
        val queries = when (type) {
            CategoryType.APPS -> category.appsQueries
            CategoryType.PROJECTS -> category.projectsQueries
            CategoryType.ALL -> (category.appsQueries + category.projectsQueries).distinct()
        }
        if (queries.isEmpty()) return@guarded emptyList()

        val merged = mutableListOf<RepoCard>()
        val seen = HashSet<String>()
        for (q in queries) {
            val res = try {
                cached(
                    key = "cat:$q:updated",
                    ttlMs = FRESH_LIVE_TTL_MS,
                    forceRefresh = forceRefresh
                ) {
                    api.searchRepos(query = q, sort = "updated", order = "desc", perPage = 25, page = 1)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (mapError(e) is AppException.RateLimit) throw AppException.RateLimit()
                continue
            }
            for (item in res.items) {
                if (seen.add(item.fullName)) merged.add(normalize(item))
            }
        }

        val fdroidCards = if (
            type != CategoryType.PROJECTS &&
            slug != "web" &&
            slug != "libraries" &&
            slug != "desktop" &&
            fdroidApi != null
        ) {
            val catalogApps = if (slug == "all" || slug == "android") {
                APP_CATALOG.filter { it.fdroidPackage != null }
            } else {
                APP_CATALOG.filter { it.category == slug && it.fdroidPackage != null }
            }
            catalogApps.take(6).mapNotNull { app ->
                fetchFDroidPackage(app.fdroidPackage!!)?.let { info ->
                    fdroidToRepoCard(info).copy(
                        id = "${app.owner}/${app.repo}",
                        owner = app.owner,
                        repo = app.repo,
                        fullName = "${app.owner}/${app.repo}",
                        display = app.display,
                        htmlUrl = "https://github.com/${app.owner}/${app.repo}"
                    )
                }
            }
        } else {
            emptyList()
        }

        mergeSources(merged, fdroidCards)
            .sortedByDescending { item ->
                runCatching { Instant.parse(item.pushedAt) }.getOrNull() ?: Instant.EPOCH
            }
            .take(50)
    }

    suspend fun getRepoDetail(owner: String, repo: String): RepoDetail = guarded {
        // Handle pure F-Droid entries (owner == "f-droid")
        if (owner.equals("f-droid", ignoreCase = true) && fdroidApi != null) {
            val pkgInfo = fetchFDroidPackage(repo) ?: throw AppException.NotFound()
            val card = fdroidToRepoCard(pkgInfo)
            return@guarded RepoDetail(
                card = card,
                releases = emptyList(),
                readme = pkgInfo.summary.takeIf { it.isNotBlank() },
                fdroidInfo = pkgInfo
            )
        }

        val card = getRepoCard(owner, repo)

        val releases = try {
            cached("releases:$owner/$repo:20") { api.getReleases(owner, repo, perPage = 20) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }.map { r ->
            ReleaseFull(
                id = r.id,
                tag = r.tag,
                name = r.name,
                prerelease = r.prerelease,
                publishedAt = r.publishedAt,
                htmlUrl = r.htmlUrl,
                notes = r.notes,
                assets = r.assets.map {
                    ReleaseAsset(
                        id = it.id,
                        name = it.name,
                        size = it.size,
                        contentType = it.contentType,
                        downloads = it.downloads,
                        url = it.downloadUrl,
                        sha256 = parseSha256Digest(it.digest)
                    )
                }
            )
        }

        val readme = try {
            cached("readme:$owner/$repo") { api.getReadme(owner, repo).string() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

        // Resolve F-Droid package name from catalog, homepage, or README link.
        val fdroidPkgName = card.fdroidPackage
            ?: extractFDroidPackage(card.homepage)
            ?: extractFDroidPackage(readme)

        val fdroidInfo = fdroidPkgName?.let { fetchFDroidPackage(it) }
        val enrichedCard = if (fdroidInfo != null) {
            card.copy(
                source = RepoSource.BOTH,
                fdroidPackage = fdroidInfo.packageName,
                fdroidInfo = fdroidInfo
            )
        } else {
            card
        }

        RepoDetail(
            card = enrichedCard,
            releases = releases,
            readme = readme,
            fdroidInfo = fdroidInfo
        )
    }
}

enum class CategoryType { APPS, PROJECTS, ALL }
