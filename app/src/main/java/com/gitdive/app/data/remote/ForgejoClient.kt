package com.gitdive.app.data.remote

import com.gitdive.app.data.core.HyperNetwork
import com.gitdive.app.data.model.ApkAsset
import com.gitdive.app.data.model.ContentKind
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.ForgejoRelease
import com.gitdive.app.data.model.ForgejoRepo
import com.gitdive.app.data.model.ForgejoSearchResponse
import com.gitdive.app.data.model.ReleaseAsset
import com.gitdive.app.data.model.ReleaseFull
import com.gitdive.app.data.model.ReleaseLite
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoDetail
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.util.SmartAbiSelector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Unified REST interface for Forgejo, Codeberg, and Gitea v1 APIs.
 */
interface ForgejoApiService {

    @GET("api/v1/repos/search")
    suspend fun searchRepos(
        @Query("q") query: String,
        @Query("topic") topic: Boolean = false,
        @Query("sort") sort: String = "updated",
        @Query("order") order: String = "desc",
        @Query("limit") limit: Int = 25,
        @Query("page") page: Int = 1
    ): ForgejoSearchResponse

    @GET("api/v1/repos/{owner}/{repo}")
    suspend fun getRepo(
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): ForgejoRepo

    @GET("api/v1/repos/{owner}/{repo}/releases")
    suspend fun getReleases(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("limit") limit: Int = 20
    ): List<ForgejoRelease>

    @GET("api/v1/repos/{owner}/{repo}/raw/README.md")
    suspend fun getReadme(
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): ResponseBody
}

/**
 * Multi-source client covering Codeberg, Forgejo, and Gitea instances.
 */
class ForgejoClient(
    val instanceUrl: String = CODEBERG_URL,
    val source: RepoSource = RepoSource.CODEBERG,
    private val service: ForgejoApiService = createService(instanceUrl)
) {
    companion object {
        const val CODEBERG_URL = "https://codeberg.org/"
        const val FORGEJO_URL = "https://forgejo.org/"
        const val GITEA_URL = "https://gitea.com/"

        fun createCodeberg(): ForgejoClient = ForgejoClient(CODEBERG_URL, RepoSource.CODEBERG)

        fun createForInstance(baseUrl: String, source: RepoSource): ForgejoClient? {
            val parsed = baseUrl.trim().toHttpUrlOrNull() ?: return null
            if (!parsed.isHttps) return null
            val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
            return ForgejoClient(normalized, source, createService(normalized))
        }

        private fun createService(baseUrl: String): ForgejoApiService {
            val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
            val okHttp = HyperNetwork.baseOkHttpBuilder(
                connectTimeoutSec = 8,
                readTimeoutSec = 12,
                writeTimeoutSec = 8,
                callTimeoutSec = 16
            )
                .addInterceptor { chain ->
                    chain.proceed(
                        chain.request().newBuilder()
                            .header("User-Agent", "GitDive-Android/1.0 (+multi-source)")
                            .header("Accept", "application/json")
                            .build()
                    )
                }
                .build()

            return Retrofit.Builder()
                .baseUrl(normalized)
                .client(okHttp)
                .addConverterFactory(HyperNetwork.json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(ForgejoApiService::class.java)
        }
    }

    suspend fun search(query: String, limit: Int = 20): List<RepoCard> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        try {
            val resp = service.searchRepos(query = q, sort = "stars", order = "desc", limit = limit)
            resp.data.filter { !it.archived && it.fullName.isNotBlank() }.map { toRepoCard(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getRecentAndroid(limit: Int = 20): List<RepoCard> = withContext(Dispatchers.IO) {
        try {
            val resp = service.searchRepos(query = "android", topic = true, sort = "updated", order = "desc", limit = limit)
            resp.data.filter { !it.archived && it.fullName.isNotBlank() }.map { toRepoCard(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getRepoDetail(owner: String, repo: String): RepoDetail? = withContext(Dispatchers.IO) {
        try {
            val info = service.getRepo(owner, repo)
            val rawReleases = runCatching { service.getReleases(owner, repo, limit = 20) }.getOrDefault(emptyList())
            val readme = runCatching { service.getReadme(owner, repo).string() }.getOrNull()

            val releases = rawReleases.map { rel ->
                ReleaseFull(
                    id = rel.id,
                    tag = rel.tag,
                    name = rel.name,
                    prerelease = rel.prerelease,
                    publishedAt = rel.publishedAt,
                    htmlUrl = rel.htmlUrl,
                    notes = rel.notes,
                    assets = rel.assets.map { asset ->
                        ReleaseAsset(
                            id = asset.id,
                            name = asset.name,
                            size = asset.size,
                            contentType = if (asset.name.endsWith(".apk", true)) {
                                "application/vnd.android.package-archive"
                            } else {
                                "application/octet-stream"
                            },
                            downloads = asset.downloads,
                            url = asset.downloadUrl,
                            sha256 = null
                        )
                    }
                )
            }

            val latest = releases.sortedBy { if (it.prerelease) 1 else 0 }.firstOrNull()
            val bestApk = latest?.let {
                SmartAbiSelector.rankReleaseAssets(it.assets).firstOrNull { r -> r.isRecommended }?.item
            }
            val lite = latest?.let {
                ReleaseLite(
                    tag = it.tag,
                    name = it.name,
                    publishedAt = it.publishedAt,
                    prerelease = it.prerelease,
                    htmlUrl = it.htmlUrl,
                    notes = it.notes,
                    apk = bestApk?.let { a ->
                        ApkAsset(a.id, a.name, a.size, a.url, a.downloads, a.sha256)
                    },
                    assetsCount = it.assets.size
                )
            }
            val state = when {
                bestApk != null -> ContentState.READY
                lite != null -> ContentState.RELEASE
                else -> ContentState.SOURCE
            }
            val card = toRepoCard(info).copy(
                contentState = state,
                kind = if (bestApk != null) ContentKind.APP else ContentKind.PROJECT,
                release = lite
            )
            RepoDetail(card = card, releases = releases, readme = readme, fdroidInfo = null)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun toRepoCard(repo: ForgejoRepo): RepoCard {
        val prefix = source.name.lowercase()
        val login = repo.owner.login.ifBlank { repo.fullName.substringBefore('/') }
        val repoName = repo.name.ifBlank { repo.fullName.substringAfter('/') }
        return RepoCard(
            id = "$prefix:${repo.fullName}",
            owner = prefix,
            repo = "$login/$repoName",
            display = repoName.replaceFirstChar { it.uppercase() },
            fullName = repo.fullName,
            description = repo.description,
            homepage = repo.website.takeIf { it.isNotBlank() },
            htmlUrl = repo.htmlUrl.ifBlank { "${instanceUrl.trimEnd('/')}/${repo.fullName}" },
            stars = repo.stars,
            forks = repo.forks,
            openIssues = repo.openIssues,
            language = repo.language.takeIf { it.isNotBlank() },
            license = null,
            topics = listOf("android", prefix),
            createdAt = repo.createdAt,
            updatedAt = repo.updatedAt,
            pushedAt = repo.updatedAt,
            avatar = repo.owner.avatarUrl,
            defaultBranch = repo.defaultBranch.ifBlank { "main" },
            archived = repo.archived,
            isFork = repo.isFork,
            kind = if (repo.hasReleases) ContentKind.APP else ContentKind.PROJECT,
            contentState = if (repo.hasReleases) ContentState.RELEASE else ContentState.SOURCE,
            release = null,
            source = source
        )
    }
}
