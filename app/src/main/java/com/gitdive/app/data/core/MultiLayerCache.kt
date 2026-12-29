package com.gitdive.app.data.core

import com.gitdive.app.data.local.db.CacheEntryEntity
import com.gitdive.app.data.local.db.HyperCacheDao
import com.gitdive.app.data.model.CacheFreshness
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import java.util.concurrent.atomic.AtomicInteger

/**
 * Explicit cache TTL policy distinguishing fresh hits from stale-while-revalidate hits.
 */
data class CachePolicy(
    val namespace: String,
    val freshTtlMs: Long,
    val staleTtlMs: Long
) {
    companion object {
        val SEARCH = CachePolicy(
            namespace = "search",
            freshTtlMs = 5 * 60 * 1000L,       // 5 min fresh
            staleTtlMs = 6 * 60 * 60 * 1000L   // 6 h offline/SWR fallback
        )
        val SEARCH_LIVE = CachePolicy(
            namespace = "search",
            freshTtlMs = 45 * 1000L,           // 45 sec fresh for newest sort
            staleTtlMs = 30 * 60 * 1000L       // 30 min SWR fallback
        )
        val EXPLORE_LIVE = CachePolicy(
            namespace = "explore",
            freshTtlMs = 45 * 1000L,           // 45 sec fresh for JUST_NOW / LAST_HOUR
            staleTtlMs = 60 * 60 * 1000L       // 1 h SWR fallback
        )
        val EXPLORE = CachePolicy(
            namespace = "explore",
            freshTtlMs = 10 * 60 * 1000L,      // 10 min fresh
            staleTtlMs = 24 * 60 * 60 * 1000L  // 24 h SWR fallback
        )
        val REPO_META = CachePolicy(
            namespace = "repo",
            freshTtlMs = 10 * 60 * 1000L,
            staleTtlMs = 24 * 60 * 60 * 1000L
        )
        val FDROID_INDEX = CachePolicy(
            namespace = "fdroid",
            freshTtlMs = 30 * 60 * 1000L,
            staleTtlMs = 48 * 60 * 60 * 1000L
        )
    }
}

data class CacheLookup<T>(
    val value: T,
    val freshness: CacheFreshness,
    val cachedAtMs: Long
) {
    val isFresh: Boolean get() =
        freshness == CacheFreshness.FRESH_L1 || freshness == CacheFreshness.FRESH_L2
    val isStale: Boolean get() =
        freshness == CacheFreshness.STALE_L1 || freshness == CacheFreshness.STALE_L2
}

/**
 * Multi-layer cache engine:
 * - L1: Fast bounded access-order LRU memory cache (sub-millisecond).
 * - L2: Persistent Room `hyper_cache` table with namespace & TTL indexes (survives restarts).
 * - L3: Coordinated by callers (HyperSearch / HyperExplore / AppRepository) via SWR.
 */
class MultiLayerCache(
    private val dao: HyperCacheDao? = null,
    private val metrics: HyperMetrics = HyperMetrics(),
    maxL1Entries: Int = 256,
    private val maxL2Bytes: Long = 12L * 1024L * 1024L // 12 MB cap
) {
    private val l1 = LruMemoryCache<Any>(maxEntries = maxL1Entries)
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writesSinceSweep = AtomicInteger(0)

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : Any> get(
        key: String,
        serializer: KSerializer<T>,
        nowMs: Long = System.currentTimeMillis()
    ): CacheLookup<T>? {
        // L1 lookup (instant, lock-minimal)
        l1.get(key, nowMs)?.let { entry ->
            val freshness = if (nowMs < entry.freshUntil) CacheFreshness.FRESH_L1 else CacheFreshness.STALE_L1
            metrics.recordL1Hit()
            return CacheLookup(entry.value as T, freshness, entry.cachedAt)
        }

        // L2 persistent lookup on Dispatchers.IO
        val cacheDao = dao ?: return null
        return withContext(Dispatchers.IO) {
            val row = try {
                cacheDao.get(key)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } ?: return@withContext null

            if (nowMs >= row.staleUntil) {
                try {
                    cacheDao.delete(key)
                } catch (_: Exception) {
                }
                return@withContext null
            }

            val decoded = try {
                HyperNetwork.json.decodeFromString(serializer, row.payloadJson)
            } catch (_: Exception) {
                try {
                    cacheDao.delete(key)
                } catch (_: Exception) {
                }
                return@withContext null
            }

            // Promote to L1 for subsequent instant hits
            l1.put(
                key = key,
                value = decoded,
                freshTtlMs = (row.freshUntil - nowMs).coerceAtLeast(0L),
                staleTtlMs = (row.staleUntil - nowMs).coerceAtLeast(0L),
                nowMs = nowMs
            )
            metrics.recordL2Hit()
            val freshness = if (nowMs < row.freshUntil) CacheFreshness.FRESH_L2 else CacheFreshness.STALE_L2
            CacheLookup(decoded, freshness, row.cachedAt)
        }
    }

    /** Writes L1 immediately and persists L2 asynchronously off the caller's critical path. */
    fun <T : Any> put(
        key: String,
        value: T,
        serializer: KSerializer<T>,
        policy: CachePolicy,
        nowMs: Long = System.currentTimeMillis()
    ) {
        l1.put(key, value, policy.freshTtlMs, policy.staleTtlMs, nowMs)
        val cacheDao = dao ?: return
        writeScope.launch {
            persistToL2(cacheDao, key, value, serializer, policy, nowMs)
        }
    }

    /** Synchronous L2 write variant for tests and deterministic startup snapshots. */
    suspend fun <T : Any> putSync(
        key: String,
        value: T,
        serializer: KSerializer<T>,
        policy: CachePolicy,
        nowMs: Long = System.currentTimeMillis()
    ) {
        l1.put(key, value, policy.freshTtlMs, policy.staleTtlMs, nowMs)
        val cacheDao = dao ?: return
        withContext(Dispatchers.IO) {
            persistToL2(cacheDao, key, value, serializer, policy, nowMs)
        }
    }

    private suspend fun <T : Any> persistToL2(
        cacheDao: HyperCacheDao,
        key: String,
        value: T,
        serializer: KSerializer<T>,
        policy: CachePolicy,
        nowMs: Long
    ) {
        try {
            val payload = HyperNetwork.json.encodeToString(serializer, value)
            val bytes = payload.toByteArray(Charsets.UTF_8).size
            // Guard against storing single huge blobs (> 1.5 MB)
            if (bytes > 1_500_000) return
            cacheDao.put(
                CacheEntryEntity(
                    cacheKey = key,
                    namespace = policy.namespace,
                    payloadJson = payload,
                    cachedAt = nowMs,
                    freshUntil = nowMs + policy.freshTtlMs,
                    staleUntil = nowMs + policy.staleTtlMs.coerceAtLeast(policy.freshTtlMs),
                    byteSize = bytes
                )
            )
            if (writesSinceSweep.incrementAndGet() % 20 == 0) {
                cacheDao.deleteExpired(nowMs)
                if (cacheDao.totalBytes() > maxL2Bytes) {
                    cacheDao.evictOldest(32)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Persistent cache write failure must never break foreground UX.
        }
    }

    fun l1Size(): Int = l1.size()

    suspend fun clearAll() {
        l1.clear()
        val cacheDao = dao ?: return
        withContext(Dispatchers.IO) {
            try {
                cacheDao.clearAll()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun clearNamespace(namespace: String) {
        l1.clear()
        val cacheDao = dao ?: return
        withContext(Dispatchers.IO) {
            try {
                cacheDao.deleteNamespace(namespace)
            } catch (_: Exception) {
            }
        }
    }

    fun clearL1Only() {
        l1.clear()
    }
}
