package com.gitdive.app.data.remote

import com.gitdive.app.data.core.CachePolicy
import com.gitdive.app.data.core.HyperNetwork
import com.gitdive.app.data.core.MultiLayerCache
import com.gitdive.app.data.model.ApkAsset
import com.gitdive.app.data.model.ContentKind
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.FDroidPackageInfo
import com.gitdive.app.data.model.ReleaseLite
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.data.search.FDroidSearchIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * IzzyOnDroid repository client (`https://apt.izzysoft.de/fdroid/repo`).
 * Reuses the streaming [FDroidIndexV2Parser] and caches snapshots in [MultiLayerCache].
 */
class IzzyOnDroidClient(
    private val multiLayerCache: MultiLayerCache? = null,
    private val okHttp: OkHttpClient = HyperNetwork.baseOkHttpBuilder(
        connectTimeoutSec = 10,
        readTimeoutSec = 20,
        writeTimeoutSec = 8,
        callTimeoutSec = 25
    ).build()
) {
    companion object {
        const val REPO_BASE = "https://apt.izzysoft.de/fdroid/repo"
        private const val INDEX_URL = "$REPO_BASE/index-v2.json"
        private const val L2_KEY = "izzyondroid:index-v2:snapshot"
        private const val INDEX_TTL_MS = 60 * 60 * 1000L
        private const val MAX_ITEMS = 2500
    }

    private val mutex = Mutex()

    @Volatile
    private var index: FDroidSearchIndex = FDroidSearchIndex.EMPTY

    @Volatile
    private var loadedAtMs: Long = 0L

    private suspend fun ensureIndex(forceRefresh: Boolean = false): FDroidSearchIndex = mutex.withLock {
        val now = System.currentTimeMillis()
        if (!forceRefresh && index.size > 0 && now - loadedAtMs < INDEX_TTL_MS) {
            return@withLock index
        }

        if (!forceRefresh && index.size == 0 && multiLayerCache != null) {
            val l2 = multiLayerCache.get(L2_KEY, ListSerializer(FDroidPackageInfo.serializer()), now)
            if (l2 != null && l2.value.isNotEmpty()) {
                val rebuilt = withContext(Dispatchers.Default) { FDroidSearchIndex.build(l2.value) }
                index = rebuilt
                loadedAtMs = l2.cachedAtMs
                if (l2.isFresh) return@withLock rebuilt
            }
        }

        return@withLock try {
            val parsed = withTimeoutOrNull(18_000L) {
                withContext(Dispatchers.IO) {
                    val req = Request.Builder()
                        .url(INDEX_URL)
                        .header("User-Agent", "GitDive-Android/1.0 (+izzyondroid)")
                        .build()
                    okHttp.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@withContext emptyList()
                        val body = resp.body ?: return@withContext emptyList()
                        body.byteStream().use { stream ->
                            FDroidIndexV2Parser.parseStream(
                                inputStream = stream,
                                maxResults = MAX_ITEMS,
                                repoBaseUrl = REPO_BASE
                            )
                        }
                    }
                }
            }.orEmpty()

            if (parsed.isEmpty()) return@withLock index
            val rebuilt = withContext(Dispatchers.Default) { FDroidSearchIndex.build(parsed) }
            index = rebuilt
            loadedAtMs = System.currentTimeMillis()
            multiLayerCache?.put(
                L2_KEY,
                parsed,
                ListSerializer(FDroidPackageInfo.serializer()),
                CachePolicy.FDROID_INDEX
            )
            rebuilt
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            index
        }
    }

    suspend fun search(query: String, limit: Int = 20): List<RepoCard> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        return ensureIndex().search(q, limit).map { toRepoCard(it) }
    }

    fun searchInstant(query: String, limit: Int = 20): List<RepoCard> {
        val current = index
        if (current.size == 0) return emptyList()
        return current.search(query, limit).map { toRepoCard(it) }
    }

    suspend fun findPackage(packageName: String): FDroidPackageInfo? =
        ensureIndex().findByPackage(packageName)

    fun toRepoCard(info: FDroidPackageInfo): RepoCard {
        val ts = info.lastUpdatedIso.orEmpty()
        return RepoCard(
            id = "izzyondroid:${info.packageName}",
            owner = "izzyondroid",
            repo = info.packageName,
            display = info.name,
            fullName = info.packageName,
            description = info.summary,
            homepage = "https://apt.izzysoft.de/fdroid/index/apk/${info.packageName}",
            htmlUrl = info.sourceCodeUrl ?: "https://apt.izzysoft.de/fdroid/index/apk/${info.packageName}",
            stars = 0,
            forks = 0,
            openIssues = 0,
            language = null,
            license = info.license,
            topics = listOf("android", "izzyondroid"),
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
                htmlUrl = "https://apt.izzysoft.de/fdroid/index/apk/${info.packageName}",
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
            source = RepoSource.IZZYONDROID,
            fdroidPackage = info.packageName,
            fdroidInfo = info
        )
    }
}
