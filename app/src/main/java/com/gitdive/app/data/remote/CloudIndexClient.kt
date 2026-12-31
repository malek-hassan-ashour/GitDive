package com.gitdive.app.data.remote

import com.gitdive.app.data.core.CachePolicy
import com.gitdive.app.data.core.HyperNetwork
import com.gitdive.app.data.core.MultiLayerCache
import com.gitdive.app.data.model.CloudIndexApp
import com.gitdive.app.data.model.CloudIndexSnapshot
import com.gitdive.app.data.model.RepoCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * Zero-cost cloud index reader for GitDive.
 * Fetches and caches the gzip-compressed `index.json.gz` published by
 * `.github/workflows/build-index.yml` on GitHub Pages — zero GitHub API quota cost.
 */
class CloudIndexClient(
    private val multiLayerCache: MultiLayerCache? = null,
    private val okHttp: OkHttpClient = HyperNetwork.baseOkHttpBuilder(
        connectTimeoutSec = 8,
        readTimeoutSec = 15,
        writeTimeoutSec = 8,
        callTimeoutSec = 20
    ).build()
) {
    companion object {
        private const val CACHE_KEY = "cloud_index:snapshot:v1"
        private const val MEMORY_TTL_MS = 30 * 60 * 1000L
        private const val STALE_TTL_MS = 24 * 60 * 60 * 1000L
        private val CLOUD_CACHE_POLICY = CachePolicy(
            namespace = "cloud_index",
            freshTtlMs = 6 * 60 * 60 * 1000L, // Matches 6-hour GitHub Actions schedule
            staleTtlMs = STALE_TTL_MS
        )

        /** Rejects blank or non-HTTPS URLs before any network request is made. */
        fun isValidIndexUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            val trimmed = url.trim()
            return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > "https://".length
        }

        /**
         * Safely decodes either raw gzip bytes (`0x1F 0x8B` magic header) or plain UTF-8 JSON
         * (handles servers/proxies where OkHttp already transparently decompressed Content-Encoding: gzip).
         */
        fun decodeSnapshotBytes(bytes: ByteArray): CloudIndexSnapshot {
            val stream: InputStream = if (isGzipStream(bytes)) {
                GZIPInputStream(BufferedInputStream(ByteArrayInputStream(bytes)))
            } else {
                ByteArrayInputStream(bytes)
            }
            val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return HyperNetwork.json.decodeFromString(CloudIndexSnapshot.serializer(), text)
        }

        private fun isGzipStream(bytes: ByteArray): Boolean =
            bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()
    }

    private val mutex = Mutex()

    @Volatile
    private var memorySnapshot: CloudIndexSnapshot? = null

    @Volatile
    private var memoryLoadedAtMs: Long = 0L

    /** Fetches or returns a cached [CloudIndexSnapshot]. Returns null if URL is unset or fetch fails. */
    suspend fun loadSnapshot(
        indexUrl: String,
        forceRefresh: Boolean = false
    ): CloudIndexSnapshot? {
        if (!isValidIndexUrl(indexUrl)) return null
        val normalizedUrl = indexUrl.trim()

        return mutex.withLock {
            val now = System.currentTimeMillis()
            val cachedMem = memorySnapshot
            if (!forceRefresh && cachedMem != null && now - memoryLoadedAtMs < MEMORY_TTL_MS) {
                return@withLock cachedMem
            }

            if (!forceRefresh && cachedMem == null && multiLayerCache != null) {
                val l2 = multiLayerCache.get(CACHE_KEY, CloudIndexSnapshot.serializer(), now)
                if (l2 != null && l2.value.apps.isNotEmpty()) {
                    memorySnapshot = l2.value
                    memoryLoadedAtMs = l2.cachedAtMs
                    if (l2.isFresh) return@withLock l2.value
                }
            }

            try {
                val fetched = withContext(Dispatchers.IO) {
                    val req = Request.Builder()
                        .url(normalizedUrl)
                        .header("User-Agent", "GitDive-Android/1.0 (+cloud-index)")
                        .header("Accept", "application/gzip, application/json")
                        .build()
                    okHttp.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@withContext null
                        val bodyBytes = resp.body?.bytes() ?: return@withContext null
                        if (bodyBytes.isEmpty()) return@withContext null
                        decodeSnapshotBytes(bodyBytes)
                    }
                } ?: return@withLock memorySnapshot

                memorySnapshot = fetched
                memoryLoadedAtMs = System.currentTimeMillis()
                multiLayerCache?.put(
                    CACHE_KEY,
                    fetched,
                    CloudIndexSnapshot.serializer(),
                    CLOUD_CACHE_POLICY
                )
                fetched
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                memorySnapshot
            }
        }
    }

    /** Instant in-memory search across already-loaded cloud index entries (zero network I/O). */
    fun searchInstant(query: String, limit: Int = 30): List<RepoCard> {
        val snap = memorySnapshot ?: return emptyList()
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        return snap.apps
            .asSequence()
            .filter { matches(it, q) }
            .take(limit)
            .map { it.toRepoCard() }
            .toList()
    }

    /** Instant category slice across already-loaded cloud index entries (zero network I/O). */
    fun byCategoryInstant(categorySlug: String, limit: Int = 40): List<RepoCard> {
        val snap = memorySnapshot ?: return emptyList()
        val normalized = categorySlug.trim().lowercase()
        val seq = if (normalized.isBlank() || normalized == "all" || normalized == "android") {
            snap.apps.asSequence()
        } else {
            snap.apps.asSequence().filter { it.category.equals(normalized, ignoreCase = true) }
        }
        return seq.take(limit).map { it.toRepoCard() }.toList()
    }

    private fun matches(app: CloudIndexApp, q: String): Boolean =
        app.name.contains(q, ignoreCase = true) ||
            app.fullName.contains(q, ignoreCase = true) ||
            app.description.contains(q, ignoreCase = true) ||
            (app.packageName?.contains(q, ignoreCase = true) == true) ||
            app.topics.any { it.contains(q, ignoreCase = true) }
}
