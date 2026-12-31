package com.gitdive.app

import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.core.CachePolicy
import com.gitdive.app.data.core.MultiLayerCache
import com.gitdive.app.data.core.StartupPrefetcher
import com.gitdive.app.data.explore.HyperExploreEngine
import com.gitdive.app.data.model.CacheFreshness
import com.gitdive.app.data.model.FDroidPackageResponse
import com.gitdive.app.data.model.GhAsset
import com.gitdive.app.data.model.GhContentEntry
import com.gitdive.app.data.model.GhCreateCommentRequest
import com.gitdive.app.data.model.GhGistRequest
import com.gitdive.app.data.model.GhGistResponse
import com.gitdive.app.data.model.GhIssue
import com.gitdive.app.data.model.GhIssueComment
import com.gitdive.app.data.model.GhOwner
import com.gitdive.app.data.model.GhRelease
import com.gitdive.app.data.model.GhRepo
import com.gitdive.app.data.model.GhSearchResult
import com.gitdive.app.data.model.HomeFeedSnapshot
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoDetail
import com.gitdive.app.data.remote.FDroidApiService
import com.gitdive.app.data.remote.GitHubApiService
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/**
 * Cache-first contract for the home feed and the repo detail screen, plus the silent startup
 * warm-up. These are the three places where the UI used to block on the network with a spinner.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CacheFirstAndPrefetchTest {

    private val homeFeedKey = "home:feed:v1"
    private val freshPolicy = CachePolicy("test-fresh", freshTtlMs = 60_000L, staleTtlMs = 600_000L)
    private val stalePolicy = CachePolicy("test-stale", freshTtlMs = -1L, staleTtlMs = 600_000L)

    private class FakeGitHubApi(var failAll: Boolean = false) : GitHubApiService {

        var attempts = 0

        private val repo = GhRepo(
            id = 7,
            name = "one",
            fullName = "acme/one",
            owner = GhOwner("acme", "https://avatars.githubusercontent.com/u/7"),
            description = "Cached-first demo app",
            stars = 1200,
            pushedAt = "2026-12-30T10:00:00Z",
            htmlUrl = "https://github.com/acme/one"
        )

        private val releases = listOf(
            GhRelease(
                id = 11,
                tag = "v1.2.0",
                publishedAt = "2026-12-30T09:00:00Z",
                htmlUrl = "https://github.com/acme/one/releases/tag/v1.2.0",
                assets = listOf(
                    GhAsset(
                        id = 12,
                        name = "one-v1.2.0.apk",
                        size = 8_000_000,
                        downloadUrl = "https://github.com/acme/one/releases/download/v1.2.0/one-v1.2.0.apk",
                        state = "uploaded",
                        digest = "sha256:${"a".repeat(64)}"
                    )
                )
            )
        )

        override suspend fun searchRepos(
            query: String,
            sort: String?,
            order: String,
            perPage: Int,
            page: Int
        ): GhSearchResult {
            attempts++
            if (failAll) throw IOException("offline")
            return GhSearchResult()
        }

        override suspend fun getRepo(owner: String, repo: String): GhRepo {
            attempts++
            if (failAll) throw IOException("offline")
            return this.repo
        }

        override suspend fun getReleases(owner: String, repo: String, perPage: Int): List<GhRelease> {
            attempts++
            if (failAll) throw IOException("offline")
            return releases
        }

        override suspend fun getReadme(owner: String, repo: String): ResponseBody {
            attempts++
            if (failAll) throw IOException("offline")
            return "# one".toResponseBody("text/plain".toMediaType())
        }

        override suspend fun getRepoContents(owner: String, repo: String, path: String): List<GhContentEntry> {
            attempts++
            return emptyList()
        }

        override suspend fun getIssues(
            owner: String,
            repo: String,
            state: String,
            perPage: Int,
            page: Int
        ): List<GhIssue> = emptyList()

        override suspend fun getIssueComments(
            owner: String,
            repo: String,
            issueNumber: Int,
            perPage: Int
        ): List<GhIssueComment> = emptyList()

        override suspend fun createIssueComment(
            owner: String,
            repo: String,
            issueNumber: Int,
            request: GhCreateCommentRequest
        ): GhIssueComment = GhIssueComment(id = 1L, body = request.body)

        override suspend fun createGist(request: GhGistRequest): GhGistResponse = GhGistResponse(id = "gist1")

        override suspend fun updateGist(gistId: String, request: GhGistRequest): GhGistResponse =
            GhGistResponse(id = gistId)

        override suspend fun getGist(gistId: String): GhGistResponse = GhGistResponse(id = gistId)
    }

    private class FakeFDroidApi : FDroidApiService {
        override suspend fun getPackage(packageName: String): FDroidPackageResponse =
            throw IOException("offline")

        override suspend fun getIndexV2(): ResponseBody = throw IOException("offline")
    }

    private fun card(id: String): RepoCard = RepoCard(
        id = id,
        owner = id.substringBefore('/'),
        repo = id.substringAfter('/'),
        display = id.substringAfter('/'),
        fullName = id,
        description = "",
        homepage = null,
        htmlUrl = "https://github.com/$id",
        stars = 10,
        forks = 1,
        openIssues = 0,
        language = "Kotlin",
        license = null,
        topics = emptyList(),
        createdAt = "2026-12-01T00:00:00Z",
        updatedAt = "2026-12-30T00:00:00Z",
        pushedAt = "2026-12-30T00:00:00Z",
        avatar = "",
        defaultBranch = "main",
        archived = false,
        isFork = false,
        kind = com.gitdive.app.data.model.ContentKind.APP,
        contentState = com.gitdive.app.data.model.ContentState.READY,
        release = null
    )

    @Test
    fun homeFeedFlow_servesFreshSnapshotWithoutTouchingTheNetwork() = runTest {
        val cache = MultiLayerCache(dao = null)
        val snapshot = HomeFeedSnapshot(featured = card("cached/one"), trending = listOf(card("cached/two")))
        cache.putSync(homeFeedKey, snapshot, HomeFeedSnapshot.serializer(), freshPolicy)

        val api = FakeGitHubApi()
        val repository = AppRepository(api = api, multiLayerCache = cache)

        val emissions = repository.homeFeedFlow().toList()

        assertEquals(1, emissions.size)
        assertEquals("cached/one", emissions[0].data?.featured?.id)
        assertEquals(1, emissions[0].data?.trending?.size)
        assertTrue(
            "expected a cache hit, got ${emissions[0].freshness}",
            emissions[0].freshness == CacheFreshness.FRESH_L1 ||
                emissions[0].freshness == CacheFreshness.FRESH_L2
        )
        assertFalse(emissions[0].isRefreshing)
        assertNull(emissions[0].error)
        assertEquals("a fresh snapshot must not hit the network", 0, api.attempts)
    }

    @Test
    fun homeFeedFlow_servesStaleSnapshotThenRefreshes() = runTest {
        val cache = MultiLayerCache(dao = null)
        val snapshot = HomeFeedSnapshot(featured = card("cached/one"), trending = listOf(card("cached/two")))
        cache.putSync(homeFeedKey, snapshot, HomeFeedSnapshot.serializer(), stalePolicy)

        val api = FakeGitHubApi()
        val repository = AppRepository(api = api, multiLayerCache = cache)

        val emissions = repository.homeFeedFlow().toList()

        assertEquals(2, emissions.size)
        // The stale snapshot paints first, flagged as refreshing.
        assertEquals("cached/one", emissions[0].data?.featured?.id)
        assertTrue(emissions[0].isRefreshing)
        // Then the live refresh replaces it.
        assertEquals(CacheFreshness.LIVE_NETWORK, emissions[1].freshness)
        assertNull(emissions[1].error)
        assertFalse(emissions[1].isRefreshing)
        assertTrue(api.attempts > 0)
    }

    @Test
    fun homeFeedFlow_keepsTheStaleSnapshotWhenTheRefreshFails() = runTest {
        val cache = MultiLayerCache(dao = null)
        val snapshot = HomeFeedSnapshot(featured = card("cached/one"), trending = listOf(card("cached/two")))
        cache.putSync(homeFeedKey, snapshot, HomeFeedSnapshot.serializer(), stalePolicy)

        val repository = AppRepository(api = FakeGitHubApi(failAll = true), multiLayerCache = cache)

        val emissions = repository.homeFeedFlow().toList()

        assertEquals(2, emissions.size)
        // The failed refresh must not wipe what the user was already looking at.
        assertEquals("cached/one", emissions[1].data?.featured?.id)
        assertNotNull(emissions[1].error)
        assertFalse(emissions[1].isRefreshing)
    }

    @Test
    fun homeFeedFlow_persistsTheRefreshedSnapshotForTheNextStart() = runTest {
        val cache = MultiLayerCache(dao = null)
        val repository = AppRepository(api = FakeGitHubApi(), multiLayerCache = cache)

        val emissions = repository.homeFeedFlow().toList()
        assertEquals(1, emissions.size)

        val persisted = cache.get(homeFeedKey, HomeFeedSnapshot.serializer())
        assertNotNull("the refreshed snapshot should be cached for the next launch", persisted)
        assertEquals(emissions[0].data?.featured?.id, persisted?.value?.featured?.id)
    }

    @Test
    fun repoDetailFlow_emitsCachedDetailThenRefreshes() = runTest {
        val cache = MultiLayerCache(dao = null)
        val cachedDetail = RepoDetail(
            card = card("acme/one"),
            releases = emptyList(),
            readme = "# cached readme",
            fdroidInfo = null
        )
        cache.putSync("repo-detail:acme/one", cachedDetail, RepoDetail.serializer(), stalePolicy)

        val repository = AppRepository(api = FakeGitHubApi(), multiLayerCache = cache)

        val emissions = repository.repoDetailFlow("acme", "one").toList()

        assertEquals(2, emissions.size)
        assertEquals("acme/one", emissions[0].data?.card?.id)
        assertEquals("# cached readme", emissions[0].data?.readme)
        assertEquals(CacheFreshness.LIVE_NETWORK, emissions[1].freshness)
        assertNull(emissions[1].error)
        assertNotNull(emissions[1].data?.readme)
    }

    @Test
    fun startupPrefetcher_staysSilentWhenEveryProviderFails() = runTest {
        val api = FakeGitHubApi(failAll = true)
        val repository = AppRepository(api = api, fdroidApi = FakeFDroidApi(), multiLayerCache = MultiLayerCache(dao = null))
        val prefetcher = StartupPrefetcher(
            repository = repository,
            explore = HyperExploreEngine(repository),
            startDelayMs = 0L
        )

        // Must complete without throwing: a warm-up failure is not a user-facing error.
        prefetcher.warm()

        assertTrue("the warm-up should have tried the network", api.attempts > 0)
    }
}
