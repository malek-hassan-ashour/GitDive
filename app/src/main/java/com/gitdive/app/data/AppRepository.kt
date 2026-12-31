package com.gitdive.app.data

import com.gitdive.app.data.core.CacheFirst
import com.gitdive.app.data.core.CacheFirstEmission
import com.gitdive.app.data.core.CachePolicy
import com.gitdive.app.data.core.HyperMetrics
import com.gitdive.app.data.core.HyperNetwork
import com.gitdive.app.data.core.HyperRateLimiter
import com.gitdive.app.data.core.LruMemoryCache
import com.gitdive.app.data.core.MultiLayerCache
import com.gitdive.app.data.core.RequestCoalescer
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
import com.gitdive.app.data.model.HomeFeedSnapshot
import com.gitdive.app.data.model.ReleaseAsset
import com.gitdive.app.data.model.ReleaseFull
import com.gitdive.app.data.model.ReleaseLite
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoDetail
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.data.model.parseSha256Digest
import com.gitdive.app.data.remote.FDroidApiService
import com.gitdive.app.data.remote.FDroidIndexV2Parser
import com.gitdive.app.data.remote.ForgejoClient
import com.gitdive.app.data.remote.GitHubApiService
import com.gitdive.app.data.remote.IzzyOnDroidClient
import com.gitdive.app.data.search.FDroidSearchIndex
import com.gitdive.app.data.search.SearchScorer
import com.gitdive.app.util.Fmt
import com.gitdive.app.util.SmartAbiSelector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import retrofit2.HttpException
import java.io.IOException
import java.io.InterruptedIOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/* =====================================================================
   GitDive HyperCore data layer — single source of truth for the UI.
   - L1 LRU memory cache + optional L2 persistent Room cache (MultiLayerCache).
   - Single-flight RequestCoalescer prevents duplicate identical network calls.
   - Header-driven HyperRateLimiter stops aggressive retries when rate-limited.
   - Pre-indexed FDroidSearchIndex for sub-millisecond local search & recency.
   - Concurrent parallel provider execution across Search, Explore, and Detail.
   ===================================================================== */

class AppRepository(
    private val api: GitHubApiService,
    private val fdroidApi: FDroidApiService? = null,
    private val multiLayerCache: MultiLayerCache? = null,
    val rateLimiter: HyperRateLimiter = HyperRateLimiter(),
    val metrics: HyperMetrics = HyperMetrics(),
    private val codebergClient: ForgejoClient? = null,
    private val izzyOnDroidClient: IzzyOnDroidClient? = null
) {

    private val l1Cache = LruMemoryCache<Any?>(maxEntries = MAX_CACHE_ENTRIES)
    private val coalescer = RequestCoalescer(metrics)
    private val callTimestamps = ArrayDeque<Long>()
    private val callTimestampsLock = Any()

    private val fdroidIndexMutex = Mutex()
    private val fdroidPkgSemaphore = Semaphore(4)
    private val githubFanoutSemaphore = Semaphore(3)

    // Pre-indexed F-Droid snapshot (lowercased strings + sorted recency order).
    @Volatile
    private var fdroidIndex: FDroidSearchIndex = FDroidSearchIndex.EMPTY

    @Volatile
    private var fdroidIndexCachedAt: Long = 0L

    companion object {
        private const val TTL_MS = 10 * 60 * 1000L
        private const val STALE_TTL_MS = 60 * 60 * 1000L
        private const val FRESH_LIVE_TTL_MS = 45 * 1000L
        private const val MAX_CACHE_ENTRIES = 256
        private const val FDROID_INDEX_TTL_MS = 30 * 60 * 1000L
        private const val FDROID_INDEX_MAX_ITEMS = 4000
        private const val FDROID_INDEX_TIMEOUT_MS = 12_000L
        private const val FDROID_INDEX_L2_KEY = "fdroid:index-v2:snapshot"
        private const val FDROID_REPO_BASE = "https://f-droid.org/repo"
        private const val HOME_FEED_CACHE_KEY = "home:feed:v1"
        private val HOME_FEED_POLICY = CachePolicy(
            namespace = "home",
            freshTtlMs = 5 * 60 * 1000L,       // 5 min fresh
            staleTtlMs = 24 * 60 * 60 * 1000L  // 24 h offline/SWR fallback
        )
        private val REPO_DETAIL_POLICY = CachePolicy(
            namespace = "repo-detail",
            freshTtlMs = 10 * 60 * 1000L,
            staleTtlMs = 24 * 60 * 60 * 1000L
        )

        private fun repoDetailCacheKey(owner: String, repo: String): String =
            "repo-detail:${owner.lowercase()}/${repo.lowercase()}"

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

        fun analyzeReleases(
            releases: List<GhRelease>,
            supportedAbis: List<String> = SmartAbiSelector.deviceAbis()
        ): Pair<ReleaseLite?, ContentState> {
            if (releases.isEmpty()) return null to ContentState.SOURCE

            val stableFirst = releases.sortedBy { if (it.prerelease) 1 else 0 }
            val rel = stableFirst.first()

            val bestAsset = SmartAbiSelector.pickBestGhAsset(rel.assets, supportedAbis)
            val installableCount = rel.assets.count {
                SmartAbiSelector.isInstallableApk(it.name, it.size, it.state)
            }
            val apk = bestAsset?.let {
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
                assetsCount = if (installableCount > 0) installableCount else rel.assets.size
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

        /** Merges GitHub and F-Droid cards canonically without losing source attribution. */
        fun mergeSources(github: List<RepoCard>, fdroid: List<RepoCard>): List<RepoCard> =
            SearchScorer.deduplicate(github, fdroid)

        /** Builds real GitHub search query qualifiers and sort order for Fresh Discover. */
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
            val baseQualifier = if (isDefaultScope) scopeQualifier else categoryTopic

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

        private fun cutoffFor(window: DiscoverWindow, now: Instant): Instant = when (window) {
            DiscoverWindow.JUST_NOW -> now.minus(15, ChronoUnit.MINUTES)
            DiscoverWindow.LAST_HOUR -> now.minus(1, ChronoUnit.HOURS)
            DiscoverWindow.TODAY -> now.minus(24, ChronoUnit.HOURS)
            DiscoverWindow.THIS_WEEK -> now.minus(7, ChronoUnit.DAYS)
            DiscoverWindow.NEW_RELEASES -> now.minus(7, ChronoUnit.DAYS)
            DiscoverWindow.RECENTLY_UPDATED -> now.minus(14, ChronoUnit.DAYS)
        }
    }

    fun hasFDroid(): Boolean = fdroidApi != null

    /* -------------------- cache + coalescing + budget -------------------- */

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> cached(
        key: String,
        ttlMs: Long = TTL_MS,
        forceRefresh: Boolean = false,
        isSearchEndpoint: Boolean = false,
        fetch: suspend () -> T
    ): T {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val entry = l1Cache.get(key, now)
            if (entry != null && now < entry.freshUntil) {
                metrics.recordL1Hit()
                return entry.value as T
            }
        }

        if (!forceRefresh && rateLimiter.isBlocked(isSearchEndpoint, now)) {
            metrics.recordRateLimitHit()
            val stale = l1Cache.get(key, now)
            if (stale != null) {
                return stale.value as T
            }
            throw AppException.RateLimit()
        }

        return coalescer.coalesce(key) {
            // Double-check L1 after acquiring single-flight slot.
            val checkNow = System.currentTimeMillis()
            if (!forceRefresh) {
                val entry = l1Cache.get(key, checkNow)
                if (entry != null && checkNow < entry.freshUntil) {
                    metrics.recordL1Hit()
                    return@coalesce entry.value as T
                }
            }
            val value = try {
                withCallBudget {
                    metrics.recordNetworkFetch()
                    HyperNetwork.withBackoff(maxAttempts = 2) {
                        fetch()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val mapped = mapError(e, isSearchEndpoint)
                if (mapped is AppException.RateLimit) {
                    rateLimiter.markLimited(isSearchEndpoint)
                    metrics.recordRateLimitHit()
                }
                throw mapped
            }
            l1Cache.put(key, value, freshTtlMs = ttlMs, staleTtlMs = maxOf(ttlMs, STALE_TTL_MS))
            value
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

    fun cacheSize(): Int = l1Cache.size() + (multiLayerCache?.l1Size() ?: 0) + fdroidIndex.size

    fun clearCache() {
        l1Cache.clear()
        multiLayerCache?.clearL1Only()
        fdroidIndex = FDroidSearchIndex.EMPTY
        fdroidIndexCachedAt = 0L
        rateLimiter.reset()
    }

    suspend fun clearAllCaches() {
        clearCache()
        multiLayerCache?.clearAll()
    }

    fun callsThisHour(): Int = synchronized(callTimestampsLock) { callTimestamps.size }

    private fun mapError(e: Exception, isSearchEndpoint: Boolean = false): AppException = when (e) {
        is AppException -> e
        is HttpException -> when {
            e.code() == 403 || e.code() == 429 -> {
                rateLimiter.markLimited(isSearchEndpoint)
                AppException.RateLimit()
            }
            e.response()?.headers()?.get("X-RateLimit-Remaining") == "0" -> {
                rateLimiter.markLimited(isSearchEndpoint)
                AppException.RateLimit()
            }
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

    /* -------------------- F-Droid helpers (pre-indexed + L2) -------------------- */

    private suspend fun loadFDroidIndexIfNeeded(forceRefresh: Boolean = false): FDroidSearchIndex =
        fdroidIndexMutex.withLock {
            val service = fdroidApi ?: return@withLock FDroidSearchIndex.EMPTY
            val now = System.currentTimeMillis()
            if (!forceRefresh && fdroidIndex.size > 0 && now - fdroidIndexCachedAt < FDROID_INDEX_TTL_MS) {
                return@withLock fdroidIndex
            }

            // Try L2 persistent snapshot first when cold (avoids re-downloading multi-MB index-v2.json!)
            if (!forceRefresh && fdroidIndex.size == 0 && multiLayerCache != null) {
                val l2 = multiLayerCache.get(
                    FDROID_INDEX_L2_KEY,
                    ListSerializer(FDroidPackageInfo.serializer()),
                    now
                )
                if (l2 != null && l2.value.isNotEmpty()) {
                    val rebuilt = withContext(Dispatchers.Default) {
                        FDroidSearchIndex.build(l2.value)
                    }
                    fdroidIndex = rebuilt
                    fdroidIndexCachedAt = l2.cachedAtMs
                    if (l2.isFresh) return@withLock rebuilt
                }
            }

            return@withLock try {
                val parsed = withTimeoutOrNull(FDROID_INDEX_TIMEOUT_MS) {
                    val raw = withContext(Dispatchers.IO) {
                        service.getIndexV2().byteStream().use { stream ->
                            FDroidIndexV2Parser.parseStream(stream, maxResults = FDROID_INDEX_MAX_ITEMS)
                        }
                    }
                    raw
                } ?: return@withLock fdroidIndex

                val indexed = withContext(Dispatchers.Default) {
                    FDroidSearchIndex.build(parsed)
                }
                fdroidIndex = indexed
                fdroidIndexCachedAt = System.currentTimeMillis()
                multiLayerCache?.put(
                    FDROID_INDEX_L2_KEY,
                    parsed,
                    ListSerializer(FDroidPackageInfo.serializer()),
                    CachePolicy.FDROID_INDEX
                )
                indexed
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fdroidIndex
            }
        }

    /** Instant allocation-free lookup against already-loaded F-Droid index (zero I/O). */
    fun searchFDroidIndexInstant(query: String, limit: Int = 25): List<RepoCard> {
        val current = fdroidIndex
        if (current.size == 0) return emptyList()
        return current.search(query, limit).map { fdroidToRepoCard(it) }
    }

    /** Instant recency slice against already-loaded F-Droid index (zero I/O). */
    fun getFDroidFreshInstant(window: DiscoverWindow, now: Instant = Instant.now(), limit: Int = 30): List<RepoCard> {
        val current = fdroidIndex
        if (current.size == 0) return emptyList()
        val cutoffMs = cutoffFor(window, now).toEpochMilli()
        return current.updatedSince(cutoffMs, limit).map { fdroidToRepoCard(it) }
    }

    suspend fun getFDroidFresh(
        window: DiscoverWindow,
        now: Instant = Instant.now(),
        forceRefresh: Boolean = false,
        limit: Int = 30
    ): List<RepoCard> {
        if (fdroidApi == null) return emptyList()
        val idx = loadFDroidIndexIfNeeded(forceRefresh = forceRefresh)
        val cutoffMs = cutoffFor(window, now).toEpochMilli()
        return idx.updatedSince(cutoffMs, limit).map { fdroidToRepoCard(it) }
    }

    suspend fun searchFDroid(query: String, limit: Int = 15): List<RepoCard> {
        if (fdroidApi == null) return emptyList()
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()

        // First search in pre-indexed F-Droid index v2 snapshot.
        val index = loadFDroidIndexIfNeeded()
        val fromIndex = index.search(q, limit).map { fdroidToRepoCard(it) }
        if (fromIndex.isNotEmpty()) return fromIndex

        // Direct package-id probe if query looks like a reverse-DNS package name.
        if (q.contains('.') && !q.contains(' ')) {
            val pkg = fetchFDroidPackage(q)
            if (pkg != null) return listOf(fdroidToRepoCard(pkg))
        }

        // Parallel bounded lookup for matching catalog F-Droid packages (instead of serial loop).
        val catalogMatches = APP_CATALOG.filter { app ->
            app.fdroidPackage != null && (
                app.display.lowercase().contains(q) ||
                    app.repo.lowercase().contains(q) ||
                    app.keywords.any { it.lowercase().contains(q) }
                )
        }.take(3)

        if (catalogMatches.isEmpty()) return emptyList()
        return coroutineScope {
            catalogMatches.map { app ->
                async {
                    val pkg = app.fdroidPackage ?: return@async null
                    val info = fdroidPkgSemaphore.withPermit { fetchFDroidPackage(pkg) } ?: return@async null
                    fdroidToRepoCard(info).copy(
                        id = "${app.owner}/${app.repo}",
                        owner = app.owner,
                        repo = app.repo,
                        fullName = "${app.owner}/${app.repo}",
                        display = app.display,
                        htmlUrl = "https://github.com/${app.owner}/${app.repo}"
                    )
                }
            }.awaitAll().filterNotNull()
        }
    }

    suspend fun fetchFDroidPackage(packageName: String): FDroidPackageInfo? {
        val service = fdroidApi ?: return null
        val key = "fdroid:pkg:$packageName"
        val now = System.currentTimeMillis()
        l1Cache.get(key, now)?.let { entry ->
            if (now < entry.freshUntil) {
                metrics.recordL1Hit()
                return entry.value as? FDroidPackageInfo
            }
        }

        val fromIndex = fdroidIndex.findByPackage(packageName)
        return coalescer.coalesce(key) {
            try {
                val v1 = HyperNetwork.withBackoff(maxAttempts = 2) {
                    service.getPackage(packageName)
                }
                val suggested = v1.packages.firstOrNull { it.versionCode == v1.suggestedVersionCode }
                    ?: v1.packages.maxByOrNull { it.versionCode }
                    ?: return@coalesce fromIndex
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
                l1Cache.put(key, merged, freshTtlMs = TTL_MS, staleTtlMs = STALE_TTL_MS)
                merged
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fromIndex
            }
        }
    }

    /* -------------------- public HyperSpeed API -------------------- */

    /** Coalesced, rate-limit-aware GitHub Search query used by HyperSearch and HyperExplore. */
    suspend fun searchGitHubOnly(
        query: String,
        sort: String? = null,
        page: Int = 1,
        perPage: Int = 40,
        forceRefresh: Boolean = false
    ): Pair<Int, List<RepoCard>> = guarded {
        val ttl = if (sort == "updated") FRESH_LIVE_TTL_MS else TTL_MS
        val res = cached(
            key = "search:$query:${sort.orEmpty()}:$page:$perPage",
            ttlMs = ttl,
            forceRefresh = forceRefresh,
            isSearchEndpoint = true
        ) {
            api.searchRepos(query = query, sort = sort, order = "desc", perPage = perPage, page = page)
        }
        val cards = withContext(Dispatchers.Default) { res.items.map { normalize(it) } }
        res.totalCount to cards
    }

    /** Concurrent GitHub + F-Droid search with canonical deduplication and relevance scoring. */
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
        var githubError: AppException? = null
        var resTotal = 0

        coroutineScope {
            val ghDef = async {
                try {
                    searchGitHubOnly(q, sort, page, perPage)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    githubError = mapError(e, isSearchEndpoint = true)
                    0 to emptyList()
                }
            }
            val fdDef = if (page == 1 && fdroidApi != null) {
                async<List<RepoCard>> {
                    try {
                        searchFDroid(query, limit = 25)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            } else {
                null
            }

            val cbDef = if (page == 1 && codebergClient != null) {
                async<List<RepoCard>> {
                    try {
                        codebergClient.search(query, limit = 15)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            } else null

            val izzyDef = if (page == 1 && izzyOnDroidClient != null) {
                async<List<RepoCard>> {
                    try {
                        izzyOnDroidClient.search(query, limit = 15)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            } else null

            val (cnt, ghCards) = ghDef.await()
            resTotal = cnt
            val fdCards = fdDef?.await().orEmpty()
            val cbCards = cbDef?.await().orEmpty()
            val izzyCards = izzyDef?.await().orEmpty()

            val merged = SearchScorer.rank(
                SearchScorer.deduplicate(ghCards, fdCards, izzyCards, cbCards),
                rawQuery = query,
                sortNewest = (sort == "updated")
            )
            if (merged.isEmpty() && githubError != null) {
                throw githubError!!
            }
            val totalCount = resTotal + merged.count {
                it.source == RepoSource.FDROID ||
                    it.source == RepoSource.IZZYONDROID ||
                    it.source == RepoSource.CODEBERG
            }
            totalCount to merged
        }
    }

    /** Repo card + honest release state (repo + releases fetched CONCURRENTLY). */
    suspend fun getRepoCard(owner: String, repo: String, forceRefresh: Boolean = false): RepoCard = guarded {
        coroutineScope {
            val repoDef = async {
                cached("repo:$owner/$repo", forceRefresh = forceRefresh) { api.getRepo(owner, repo) }
            }
            val relDef = async {
                try {
                    cached("releases:$owner/$repo:20", forceRefresh = forceRefresh) {
                        api.getReleases(owner, repo, perPage = 20)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }

            val ghRepo = repoDef.await()
            val releases = relDef.await()
            val base = normalize(ghRepo)
            if (releases != null) {
                val (lite, state) = analyzeReleases(releases)
                base.copy(
                    release = lite,
                    contentState = state,
                    kind = if (state == ContentState.READY) ContentKind.APP else base.kind
                )
            } else {
                base.copy(contentState = ContentState.UNKNOWN)
            }
        }
    }

    /** Featured catalog app fetched in parallel with F-Droid fallback. */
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
                        card?.copy(display = entry.display)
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

    /** Trending repos using a valid GitHub Search query (<= 5 boolean operators). */
    suspend fun getTrendingRepos(forceRefresh: Boolean = false): List<RepoCard> = guarded {
        val since = ISO_DATE_UTC.format(Instant.now().minus(7, ChronoUnit.DAYS))
        val primaryQuery = "topic:android-app pushed:>$since"
        val res = withTimeout(12_000L) {
            cached(
                key = "trending:android-app:$since",
                ttlMs = 5 * 60 * 1000L,
                forceRefresh = forceRefresh,
                isSearchEndpoint = true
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
            return@guarded withContext(Dispatchers.Default) { res.items.map { normalize(it) } }
        }

        val fallback = withTimeout(12_000L) {
            cached(
                key = "trending:android:fallback",
                ttlMs = 5 * 60 * 1000L,
                forceRefresh = forceRefresh,
                isSearchEndpoint = true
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
        withContext(Dispatchers.Default) { fallback.items.map { normalize(it) } }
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

    /** Concurrent Fresh Discover (GitHub + F-Droid fetched in parallel). */
    suspend fun getFreshDiscover(
        window: DiscoverWindow,
        categorySlug: String?,
        type: CategoryType,
        now: Instant = Instant.now(),
        forceRefresh: Boolean = false
    ): FreshDiscoverResult = guarded {
        val (query, sort) = buildFreshQuery(window, categorySlug, type, now)
        val includeFDroid = type != CategoryType.PROJECTS &&
            categorySlug != "web" &&
            categorySlug != "libraries" &&
            categorySlug != "desktop" &&
            fdroidApi != null

        coroutineScope {
            val ghDef = async {
                try {
                    val (_, list) = searchGitHubOnly(query, sort, page = 1, perPage = 50, forceRefresh = forceRefresh)
                    false to list
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val mapped = mapError(e, isSearchEndpoint = true)
                    if (mapped is AppException.RateLimit) {
                        true to emptyList()
                    } else {
                        throw mapped
                    }
                }
            }
            val fdDef = if (includeFDroid) {
                async<List<RepoCard>> {
                    try {
                        getFDroidFresh(window, now, forceRefresh = forceRefresh, limit = 30)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            } else {
                null
            }

            val (rateLimited, githubItems) = ghDef.await()
            val fdroidItems = if (!rateLimited) fdDef?.await().orEmpty() else emptyList()

            val merged = sortByRecency(
                SearchScorer.deduplicate(githubItems, fdroidItems),
                byCreated = (window == DiscoverWindow.NEW_RELEASES)
            )
            FreshDiscoverResult(
                items = merged,
                queryUsed = query,
                rateLimited = rateLimited,
                fdroidIncluded = fdroidItems.isNotEmpty()
            )
        }
    }

    /** Parallel GitHub category fetch bounded by githubFanoutSemaphore. */
    suspend fun getCategoryGitHubParallel(
        slug: String,
        type: CategoryType,
        page: Int = 1,
        forceRefresh: Boolean = false
    ): List<RepoCard> = guarded {
        val category = findCategory(slug) ?: return@guarded emptyList()
        val queries = when (type) {
            CategoryType.APPS -> category.appsQueries
            CategoryType.PROJECTS -> category.projectsQueries
            CategoryType.ALL -> (category.appsQueries + category.projectsQueries).distinct()
        }
        if (queries.isEmpty()) return@guarded emptyList()

        var sawRateLimit = false
        val lists = coroutineScope {
            queries.map { q ->
                async {
                    githubFanoutSemaphore.withPermit {
                        try {
                            val res = cached(
                                key = "cat:$q:updated:p$page",
                                ttlMs = FRESH_LIVE_TTL_MS,
                                forceRefresh = forceRefresh,
                                isSearchEndpoint = true
                            ) {
                                api.searchRepos(
                                    query = q,
                                    sort = "updated",
                                    order = "desc",
                                    perPage = 25,
                                    page = page
                                )
                            }
                            res.items.map { normalize(it) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (mapError(e, isSearchEndpoint = true) is AppException.RateLimit) {
                                sawRateLimit = true
                            }
                            emptyList()
                        }
                    }
                }
            }.awaitAll()
        }
        val merged = SearchScorer.deduplicate(*lists.toTypedArray())
        if (merged.isEmpty() && sawRateLimit) throw AppException.RateLimit()
        merged
    }

    /** Parallel bounded F-Droid category catalog lookups. */
    suspend fun getCategoryFDroidParallel(
        slug: String,
        forceRefresh: Boolean = false
    ): List<RepoCard> = guarded {
        if (fdroidApi == null) return@guarded emptyList()
        val catalogApps = if (slug == "all" || slug == "android") {
            APP_CATALOG.filter { it.fdroidPackage != null }
        } else {
            APP_CATALOG.filter { it.category == slug && it.fdroidPackage != null }
        }
        if (catalogApps.isEmpty()) return@guarded emptyList()

        coroutineScope {
            catalogApps.take(6).map { app ->
                async {
                    fdroidPkgSemaphore.withPermit {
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
                }
            }.awaitAll().filterNotNull()
        }
    }

    /** Category listing — executes GitHub & F-Droid in parallel and sorts with O(N) epoch keys. */
    suspend fun getCategoryItems(
        slug: String,
        type: CategoryType,
        forceRefresh: Boolean = false
    ): List<RepoCard> = guarded {
        val includeFDroid = type != CategoryType.PROJECTS &&
            slug != "web" &&
            slug != "libraries" &&
            slug != "desktop" &&
            fdroidApi != null

        coroutineScope {
            val ghDef = async { getCategoryGitHubParallel(slug, type, page = 1, forceRefresh = forceRefresh) }
            val fdDef = if (includeFDroid) {
                async<List<RepoCard>> {
                    try {
                        getCategoryFDroidParallel(slug, forceRefresh = forceRefresh)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            } else {
                null
            }
            val gh = ghDef.await()
            val fd = fdDef?.await().orEmpty()
            sortByRecency(SearchScorer.deduplicate(gh, fd), byCreated = false).take(50)
        }
    }

    /** Repo Detail — fetches repo, releases, and README CONCURRENTLY instead of 3 serial round trips! */
    suspend fun getRepoDetail(owner: String, repo: String): RepoDetail = guarded {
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

        if (owner.equals("izzyondroid", ignoreCase = true) && izzyOnDroidClient != null) {
            val pkgInfo = izzyOnDroidClient.findPackage(repo) ?: throw AppException.NotFound()
            val card = izzyOnDroidClient.toRepoCard(pkgInfo)
            return@guarded RepoDetail(
                card = card,
                releases = emptyList(),
                readme = pkgInfo.summary.takeIf { it.isNotBlank() },
                fdroidInfo = pkgInfo
            )
        }

        if (owner.equals("codeberg", ignoreCase = true) && codebergClient != null) {
            val clean = repo.removePrefix("codeberg:").trim('/')
            val cbOwner = clean.substringBefore('/')
            val cbRepo = clean.substringAfter('/')
            if (cbOwner.isNotBlank() && cbRepo.isNotBlank()) {
                return@guarded codebergClient.getRepoDetail(cbOwner, cbRepo) ?: throw AppException.NotFound()
            }
        }

        coroutineScope {
            val repoDef = async { cached("repo:$owner/$repo") { api.getRepo(owner, repo) } }
            val releasesDef = async {
                try {
                    cached("releases:$owner/$repo:20") { api.getReleases(owner, repo, perPage = 20) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            }
            val readmeDef = async {
                try {
                    cached("readme:$owner/$repo") { api.getReadme(owner, repo).string() }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }

            val ghRepo = repoDef.await()
            val rawReleases = releasesDef.await()
            val readme = readmeDef.await()

            val (lite, state) = analyzeReleases(rawReleases)
            val card = normalize(ghRepo).copy(
                release = lite,
                contentState = state,
                kind = if (state == ContentState.READY) ContentKind.APP else normalize(ghRepo).kind
            )

            val releases = rawReleases.map { r ->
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

    /* -------------------- cache-first screen feeds -------------------- */

    /**
     * Home feed as a cache-first flow.
     *
     * Emission 1 comes from the persisted snapshot (L1 memory, then L2 Room `hyper_cache`), so a
     * warm start paints the featured card and the trending list before any network call. The
     * refresh then loads both sections concurrently and re-emits; a failed refresh never
     * overwrites a good snapshot with an empty one.
     */
    fun homeFeedFlow(forceRefresh: Boolean = false): Flow<CacheFirstEmission<HomeFeedSnapshot>> =
        CacheFirst.flow(
            cache = multiLayerCache,
            key = HOME_FEED_CACHE_KEY,
            serializer = HomeFeedSnapshot.serializer(),
            policy = HOME_FEED_POLICY,
            forceRefresh = forceRefresh
        ) {
            coroutineScope {
                val featuredDef = async { resultOf { getFeaturedApp(forceRefresh = forceRefresh) } }
                val trendingDef = async { resultOf { getTrendingRepos(forceRefresh = forceRefresh) } }
                val featured = featuredDef.await()
                val trending = trendingDef.await()
                val snapshot = HomeFeedSnapshot(
                    featured = featured.getOrNull(),
                    trending = trending.getOrNull().orEmpty(),
                    cachedAtMs = System.currentTimeMillis()
                )
                if (snapshot.featured == null && snapshot.trending.isEmpty()) {
                    val featuredError = featured.exceptionOrNull()
                    val trendingError = trending.exceptionOrNull()
                    // A rate limit is the actionable message when either provider hit one, so it
                    // wins over a plain provider error from the other section.
                    val rateLimited = featuredError is AppException.RateLimit ||
                        trendingError is AppException.RateLimit
                    if (rateLimited) throw AppException.RateLimit()
                    (featuredError ?: trendingError)?.let { throw it }
                }
                snapshot
            }
        }

    /**
     * Repo detail (card + releases + README) as a cache-first flow: the last snapshot renders
     * instantly, the network refresh replaces it in place.
     */
    fun repoDetailFlow(
        owner: String,
        repo: String,
        forceRefresh: Boolean = false
    ): Flow<CacheFirstEmission<RepoDetail>> =
        CacheFirst.flow(
            cache = multiLayerCache,
            key = repoDetailCacheKey(owner, repo),
            serializer = RepoDetail.serializer(),
            policy = REPO_DETAIL_POLICY,
            forceRefresh = forceRefresh
        ) {
            getRepoDetail(owner, repo)
        }

    /** Runs [block] and keeps the failure instead of throwing it, without swallowing cancellation. */
    private suspend fun <T> resultOf(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun sortByRecency(items: List<RepoCard>, byCreated: Boolean): List<RepoCard> {
        if (items.size <= 1) return items
        val keyed = Array(items.size) { i ->
            val item = items[i]
            val ts = if (byCreated) {
                Fmt.parseEpochMs(item.createdAt)
            } else {
                Fmt.parseEpochMs(item.pushedAt.ifBlank { item.updatedAt })
            }
            ts to item
        }
        keyed.sortByDescending { it.first }
        return keyed.map { it.second }
    }
}

enum class CategoryType { APPS, PROJECTS, ALL }
