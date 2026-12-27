package com.gitdive.app.data

import com.gitdive.app.data.model.ApkAsset
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.ContentKind
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.DiscoverData
import com.gitdive.app.data.model.GhAsset
import com.gitdive.app.data.model.GhRepo
import com.gitdive.app.data.model.ReleaseFull
import com.gitdive.app.data.model.ReleaseLite
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoDetail
import com.gitdive.app.data.remote.GitHubApiService
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/* =====================================================================
   GitHub data layer — single source of truth for the UI.
   - Memory cache with 10-minute TTL (protects the 60 req/h anonymous
     budget; a personal token raises it to 5,000 req/h).
   - Honest error taxonomy: rate_limit / not_found / network / generic.
   - Honest content state: READY only when a real APK asset exists.
   ===================================================================== */

class AppRepository(private val api: GitHubApiService) {

    private data class CacheEntry(val at: Long, val value: Any?)

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val callTimestamps = ArrayDeque<Long>()
    private val callTimestampsLock = Any()

    companion object {
        private const val TTL_MS = 10 * 60 * 1000L
        private const val SOFT_BUDGET = 50
    }

    /* -------------------- cache + budget -------------------- */

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> cached(key: String, fetch: suspend () -> T): T {
        val entry = cache[key]
        if (entry != null && System.currentTimeMillis() - entry.at < TTL_MS) {
            return entry.value as T
        }
        val value = withCallBudget { fetch() }
        cache[key] = CacheEntry(System.currentTimeMillis(), value)
        return value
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
        } catch (e: Exception) {
            // Failed calls don't count against the budget.
            synchronized(callTimestampsLock) {
                if (callTimestamps.isNotEmpty()) callTimestamps.removeLast()
            }
            throw e
        }
    }

    fun cacheSize(): Int = cache.size

    fun clearCache() = cache.clear()

    fun callsThisHour(): Int = synchronized(callTimestampsLock) { callTimestamps.size }

    /* -------------------- normalization (spec: honest states) -------------------- */

    private fun normalize(r: GhRepo, display: String? = null): RepoCard {
        val guessedKind =
            if (r.topics.any { it.equals("android", true) || it.equals("android-app", true) }) {
                ContentKind.APP
            } else {
                ContentKind.PROJECT
            }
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
            release = null
        )
    }

    /** Determine the honest content state from the release list. */
    private fun analyzeReleases(releases: List<com.gitdive.app.data.model.GhRelease>):
        Pair<ReleaseLite?, ContentState> {
        if (releases.isEmpty()) return null to ContentState.SOURCE

        val stableFirst = releases.sortedBy { if (it.prerelease) 1 else 0 }
        val rel = stableFirst.first()

        val apkAssets = rel.assets.filter { a: GhAsset ->
            a.name.endsWith(".apk", true) &&
                a.size in 300_000..400_000_000 &&
                a.state != "failure"
        }
        val apk = apkAssets.firstOrNull()?.let {
            ApkAsset(it.id, it.name, it.size, it.downloadUrl, it.downloads)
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

    private fun mapError(e: Exception): AppException = when (e) {
        is AppException -> e
        is HttpException -> when (e.code()) {
            403, 429 -> AppException.RateLimit()
            404 -> AppException.NotFound()
            in 500..599 -> AppException.Network()
            else -> AppException.Generic()
        }
        is IOException -> AppException.Network()
        else -> AppException.Generic()
    }

    private suspend fun <T> guarded(block: suspend () -> T): T = try {
        block()
    } catch (e: Exception) {
        throw mapError(e)
    }

    /* -------------------- public API -------------------- */

    suspend fun search(
        query: String,
        scopeAppsOnly: Boolean,
        page: Int = 1,
        perPage: Int = 30
    ): Pair<Int, List<RepoCard>> = guarded {
        val q = if (scopeAppsOnly) "$query topic:android" else query
        val res = cached("search:$q:$page:$perPage") {
            api.searchRepos(query = q, sort = null, order = "desc", perPage = perPage, page = page)
        }
        res.totalCount to res.items.map { normalize(it) }
    }

    /** Repo card + honest release state (repo + releases calls). */
    suspend fun getRepoCard(owner: String, repo: String): RepoCard = guarded {
        val ghRepo = cached("repo:$owner/$repo") { api.getRepo(owner, repo) }
        var card = normalize(ghRepo)

        try {
            val releases = cached("releases:$owner/$repo:20") {
                api.getReleases(owner, repo, perPage = 20)
            }
            val (lite, state) = analyzeReleases(releases)
            card = card.copy(
                release = lite,
                contentState = state,
                kind = if (state == ContentState.READY) ContentKind.APP else card.kind
            )
        } catch (e: Exception) {
            // Releases unavailable — keep UNKNOWN state, never claim readiness.
            card = card.copy(contentState = ContentState.UNKNOWN)
        }
        card
    }

    /** Home: verified featured catalog app + real trending search. */
    suspend fun getDiscover(): DiscoverData = guarded {
        // Featured: walk the curated catalog in order and pick the first
        // entry whose latest release contains a real APK asset.
        var featured: RepoCard? = null
        for (entry in APP_CATALOG.take(5)) {
            val card = try {
                getRepoCard(entry.owner, entry.repo)
            } catch (e: Exception) {
                null
            }
            if (card != null && card.contentState == ContentState.READY) {
                featured = card.copy(display = entry.display)
                break
            }
        }

        val trending = try {
            val res = cached("trending:android-app") {
                api.searchRepos(
                    query = "topic:android-app stars:>100",
                    sort = "stars",
                    order = "desc",
                    perPage = 12,
                    page = 1
                )
            }
            res.items.map { normalize(it) }
        } catch (e: Exception) {
            emptyList()
        }

        DiscoverData(featured = featured, trending = trending)
    }

    /** Category listing — merges the category's GitHub queries, dedup by id. */
    suspend fun getCategoryItems(slug: String, type: CategoryType): List<RepoCard> = guarded {
        val category = findCategory(slug) ?: return@guarded emptyList()
        val queries = when (type) {
            CategoryType.APPS -> category.appsQueries
            CategoryType.PROJECTS -> category.projectsQueries
            CategoryType.ALL -> category.appsQueries + category.projectsQueries
        }
        if (queries.isEmpty()) return@guarded emptyList()

        val merged = mutableListOf<RepoCard>()
        val seen = HashSet<String>()
        for (q in queries) {
            val res = try {
                cached("cat:$q") { api.searchRepos(query = q, sort = "stars", perPage = 15, page = 1) }
            } catch (e: Exception) {
                continue
            }
            for (item in res.items) {
                if (seen.add(item.fullName)) merged.add(normalize(item))
            }
        }
        merged.sortedByDescending { it.stars }.take(30)
    }

    suspend fun getRepoDetail(owner: String, repo: String): RepoDetail = guarded {
        val card = getRepoCard(owner, repo)

        val releases = try {
            cached("releases:$owner/$repo:20") { api.getReleases(owner, repo, perPage = 20) }
        } catch (e: Exception) {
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
                    com.gitdive.app.data.model.ReleaseAsset(
                        id = it.id, name = it.name, size = it.size,
                        contentType = it.contentType, downloads = it.downloads, url = it.downloadUrl
                    )
                }
            )
        }

        val readme = try {
            cached("readme:$owner/$repo") { api.getReadme(owner, repo).string() }
        } catch (e: Exception) {
            null
        }

        RepoDetail(card = card, releases = releases, readme = readme)
    }
}

enum class CategoryType { APPS, PROJECTS, ALL }
