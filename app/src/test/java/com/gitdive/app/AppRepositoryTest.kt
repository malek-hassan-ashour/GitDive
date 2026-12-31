package com.gitdive.app

import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.CategoryType
import com.gitdive.app.data.model.DiscoverWindow
import com.gitdive.app.data.model.FDroidPackageResponse
import com.gitdive.app.data.model.FDroidVersionEntry
import com.gitdive.app.data.model.GhAsset
import com.gitdive.app.data.model.GhOwner
import com.gitdive.app.data.model.GhRelease
import com.gitdive.app.data.model.GhRepo
import com.gitdive.app.data.model.GhSearchResult
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.data.remote.FDroidApiService
import com.gitdive.app.data.remote.FDroidIndexV2Parser
import com.gitdive.app.data.model.GhContentEntry
import com.gitdive.app.data.model.GhCreateCommentRequest
import com.gitdive.app.data.model.GhGistRequest
import com.gitdive.app.data.model.GhGistResponse
import com.gitdive.app.data.model.GhIssue
import com.gitdive.app.data.model.GhIssueComment
import com.gitdive.app.data.remote.GitHubApiService
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.HttpException
import retrofit2.Response
import java.io.ByteArrayInputStream
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppRepositoryTest {

    private val sampleIndexV2 = """
        {
          "repo": {},
          "packages": {
            "org.schabi.newpipe": {
              "metadata": {
                "name": {"en-US": "NewPipe"},
                "summary": {"en-US": "Lightweight streaming frontend"},
                "license": "GPL-3.0-or-later",
                "sourceCode": "https://github.com/TeamNewPipe/NewPipe",
                "lastUpdated": 1735000000000
              },
              "versions": {
                "abc123": {
                  "file": {"name": "/org.schabi.newpipe_999.apk", "sha256": "${"d".repeat(64)}", "size": 11500000},
                  "manifest": {"versionName": "0.27.4", "versionCode": 999}
                }
              }
            }
          }
        }
    """.trimIndent()

    private class FakeGitHubApi(
        var searchResult: GhSearchResult = GhSearchResult(),
        var rateLimitSearch: Boolean = false,
        var repo: GhRepo = GhRepo(
            id = 1,
            name = "NewPipe",
            fullName = "TeamNewPipe/NewPipe",
            owner = GhOwner("TeamNewPipe", "https://avatars.githubusercontent.com/u/1"),
            description = "Streaming app",
            stars = 30000,
            pushedAt = "2026-12-27T10:00:00Z",
            htmlUrl = "https://github.com/TeamNewPipe/NewPipe"
        ),
        var releases: List<GhRelease> = listOf(
            GhRelease(
                id = 1,
                tag = "v0.27.4",
                publishedAt = "2026-12-27T09:00:00Z",
                assets = listOf(
                    GhAsset(
                        id = 10,
                        name = "NewPipe_v0.27.4.apk",
                        size = 11_000_000,
                        downloadUrl = "https://github.com/TeamNewPipe/NewPipe/releases/download/v0.27.4/NewPipe_v0.27.4.apk",
                        digest = "sha256:${"e".repeat(64)}"
                    )
                )
            )
        )
    ) : GitHubApiService {
        override suspend fun searchRepos(
            query: String,
            sort: String?,
            order: String,
            perPage: Int,
            page: Int
        ): GhSearchResult {
            if (rateLimitSearch) {
                throw HttpException(
                    Response.error<GhSearchResult>(403, "rate limit".toResponseBody("text/plain".toMediaType()))
                )
            }
            return searchResult
        }

        override suspend fun getRepo(owner: String, repo: String): GhRepo = this.repo

        override suspend fun getReleases(owner: String, repo: String, perPage: Int): List<GhRelease> = releases

        override suspend fun getReadme(owner: String, repo: String): ResponseBody =
            "# NewPipe\nhttps://f-droid.org/packages/org.schabi.newpipe/".toResponseBody("text/plain".toMediaType())

        override suspend fun getRepoContents(owner: String, repo: String, path: String): List<GhContentEntry> =
            emptyList()

        override suspend fun getIssues(owner: String, repo: String, state: String, perPage: Int, page: Int): List<GhIssue> =
            emptyList()

        override suspend fun getIssueComments(owner: String, repo: String, issueNumber: Int, perPage: Int): List<GhIssueComment> =
            emptyList()

        override suspend fun createIssueComment(owner: String, repo: String, issueNumber: Int, request: GhCreateCommentRequest): GhIssueComment =
            GhIssueComment(id = 1L, body = request.body)

        override suspend fun createGist(request: GhGistRequest): GhGistResponse =
            GhGistResponse(id = "gist1")

        override suspend fun updateGist(gistId: String, request: GhGistRequest): GhGistResponse =
            GhGistResponse(id = gistId)

        override suspend fun getGist(gistId: String): GhGistResponse =
            GhGistResponse(id = gistId)
    }

    private class FakeFDroidApi(private val indexJson: String) : FDroidApiService {
        override suspend fun getPackage(packageName: String): FDroidPackageResponse =
            FDroidPackageResponse(
                packageName = packageName,
                suggestedVersionCode = 999,
                packages = listOf(FDroidVersionEntry(versionName = "0.27.4", versionCode = 999))
            )

        override suspend fun getIndexV2(): ResponseBody =
            indexJson.toResponseBody("application/json".toMediaType())
    }

    @Test
    fun fdroidIndexV2Parser_readsPackageMetadataAndLatestVersion() {
        val entries = FDroidIndexV2Parser.parseStream(ByteArrayInputStream(sampleIndexV2.toByteArray()))
        assertEquals(1, entries.size)
        val e = entries.first()
        assertEquals("org.schabi.newpipe", e.packageName)
        assertEquals("NewPipe", e.name)
        assertEquals("0.27.4", e.versionName)
        assertEquals(999L, e.versionCode)
        assertEquals(11_500_000L, e.sizeBytes)
        assertEquals("d".repeat(64), e.sha256)
        assertEquals("https://f-droid.org/repo/org.schabi.newpipe_999.apk", e.downloadUrl)
    }

    @Test
    fun search_mergesGitHubAndFDroidAndLabelsSourceBoth() = runTest {
        val ghRepo = GhRepo(
            id = 1,
            name = "NewPipe",
            fullName = "TeamNewPipe/NewPipe",
            owner = GhOwner("TeamNewPipe", ""),
            stars = 30000,
            pushedAt = "2026-12-27T10:00:00Z"
        )
        val repo = AppRepository(
            api = FakeGitHubApi(searchResult = GhSearchResult(totalCount = 1, items = listOf(ghRepo))),
            fdroidApi = FakeFDroidApi(sampleIndexV2)
        )

        val (_, items) = repo.search("NewPipe", scopeAppsOnly = true)
        assertEquals(1, items.size)
        assertEquals(RepoSource.BOTH, items.first().source)
        assertEquals("org.schabi.newpipe", items.first().fdroidPackage)
        assertNotNull(items.first().fdroidInfo)
    }

    @Test
    fun getFreshDiscover_returnsHonestRateLimitEmptyState() = runTest {
        val repo = AppRepository(
            api = FakeGitHubApi(rateLimitSearch = true),
            fdroidApi = FakeFDroidApi(sampleIndexV2)
        )
        val res = repo.getFreshDiscover(
            window = DiscoverWindow.TODAY,
            categorySlug = "android",
            type = CategoryType.APPS,
            now = Instant.parse("2026-12-27T12:00:00Z")
        )
        assertTrue(res.rateLimited)
        assertTrue(res.items.isEmpty())
    }

    @Test
    fun getRepoDetail_attachesFDroidMetadataAndReleaseSha256() = runTest {
        val repo = AppRepository(
            api = FakeGitHubApi(),
            fdroidApi = FakeFDroidApi(sampleIndexV2)
        )
        val detail = repo.getRepoDetail("TeamNewPipe", "NewPipe")
        assertEquals(RepoSource.BOTH, detail.card.source)
        assertNotNull(detail.fdroidInfo)
        assertEquals("0.27.4", detail.fdroidInfo!!.versionName)
        assertEquals("e".repeat(64), detail.releases.first().assets.first().sha256)
    }

    @Test
    fun buildFreshQuery_allowsAllAppTypesPublishedJustNowWithoutStarFilter() {
        val now = Instant.parse("2026-12-27T12:00:00Z")
        val (justNowAll, sortJustNow) = AppRepository.buildFreshQuery(
            window = DiscoverWindow.JUST_NOW,
            categorySlug = "all",
            type = CategoryType.ALL,
            now = now
        )
        assertEquals("updated", sortJustNow)
        assertEquals("pushed:>2026-12-27T11:45:00Z", justNowAll)

        val (newReleasesAll, sortNew) = AppRepository.buildFreshQuery(
            window = DiscoverWindow.NEW_RELEASES,
            categorySlug = "all",
            type = CategoryType.ALL,
            now = now
        )
        assertEquals("updated", sortNew)
        assertTrue(!newReleasesAll.contains("stars:>"))
        assertEquals("created:>2026-12-20T12:00:00Z", newReleasesAll)
    }

    @Test
    fun analyzeReleases_acceptsSmallBrandNewApks() {
        val release = GhRelease(
            id = 2,
            tag = "v0.1.0",
            publishedAt = "2026-12-27T11:59:00Z",
            assets = listOf(
                GhAsset(
                    id = 22,
                    name = "TinyTool.apk",
                    size = 45_000,
                    downloadUrl = "https://github.com/dev/tiny/releases/download/v0.1.0/TinyTool.apk"
                )
            )
        )
        val (lite, state) = AppRepository.analyzeReleases(listOf(release))
        assertEquals(com.gitdive.app.data.model.ContentState.READY, state)
        assertNotNull(lite?.apk)
        assertEquals("TinyTool.apk", lite?.apk?.name)
    }
}
