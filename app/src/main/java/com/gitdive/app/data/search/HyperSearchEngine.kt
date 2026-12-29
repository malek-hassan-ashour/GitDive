package com.gitdive.app.data.search

import androidx.compose.runtime.Immutable
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.core.CachePolicy
import com.gitdive.app.data.core.HyperMetrics
import com.gitdive.app.data.core.MultiLayerCache
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.CacheFreshness
import com.gitdive.app.data.model.ProviderStatus
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class SearchPageSnapshot(
    val totalCount: Int,
    val items: List<RepoCard>
)

@Immutable
data class HyperSearchProgress(
    val items: List<RepoCard>,
    val totalCount: Int,
    val githubStatus: ProviderStatus,
    val fdroidStatus: ProviderStatus,
    val freshness: CacheFreshness,
    val isRefreshing: Boolean,
    val isComplete: Boolean,
    val error: AppException? = null,
    val hasMore: Boolean = false
)

/**
 * HyperSearch concurrent progressive search engine.
 *
 * Execution flow for page 1:
 * 1. L1/L2 cache lookup (< 15ms warm): emits immediately with honest freshness.
 *    If fresh, returns right away unless [forceRefresh] = true.
 * 2. Launches independent providers CONCURRENTLY:
 *    - Instant curated catalog + cached F-Droid pre-indexed search (sub-millisecond).
 *    - Live F-Droid index / package API lookup (isolated, never blocks GitHub).
 *    - GitHub Search REST API (coalesced, rate-limit aware, zero README/image downloads).
 * 3. Emits merged, canonically deduplicated, relevance-scored results AS EACH provider returns.
 *
 * Page > 1 only queries GitHub incrementally without repeating page-1 F-Droid/catalog work.
 */
class HyperSearchEngine(
    private val repository: AppRepository,
    private val cache: MultiLayerCache? = null,
    private val metrics: HyperMetrics? = null
) {

    fun searchProgressive(
        query: String,
        scopeAppsOnly: Boolean,
        sortNewest: Boolean,
        page: Int = 1,
        perPage: Int = 40,
        forceRefresh: Boolean = false
    ): Flow<HyperSearchProgress> = channelFlow {
        val startedNs = System.nanoTime()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            send(
                HyperSearchProgress(
                    items = emptyList(),
                    totalCount = 0,
                    githubStatus = ProviderStatus.SKIPPED,
                    fdroidStatus = ProviderStatus.SKIPPED,
                    freshness = CacheFreshness.LIVE_NETWORK,
                    isRefreshing = false,
                    isComplete = true,
                    hasMore = false
                )
            )
            return@channelFlow
        }

        val sort = if (sortNewest) "updated" else null
        val q = if (scopeAppsOnly) {
            "$trimmed (topic:android OR topic:flutter OR topic:mobile-app)"
        } else {
            trimmed
        }
        val cacheKey = "hsearch:${q.lowercase()}:${sort.orEmpty()}:$page:$perPage"
        val policy = if (sortNewest) CachePolicy.SEARCH_LIVE else CachePolicy.SEARCH

        var firstEmitted = false
        fun markFirst() {
            if (!firstEmitted) {
                firstEmitted = true
                metrics?.recordSearchFirstResult((System.nanoTime() - startedNs) / 1_000_000L)
            }
        }

        // Step 1: L1/L2 Cache Lookup (instant warm path)
        val cachedLookup = cache?.get(cacheKey, SearchPageSnapshot.serializer())
        if (cachedLookup != null) {
            val cachedItems = cachedLookup.value.items
            if (cachedLookup.isFresh && !forceRefresh) {
                markFirst()
                metrics?.recordSearchComplete((System.nanoTime() - startedNs) / 1_000_000L)
                send(
                    HyperSearchProgress(
                        items = cachedItems,
                        totalCount = cachedLookup.value.totalCount,
                        githubStatus = ProviderStatus.OK,
                        fdroidStatus = if (page == 1) ProviderStatus.OK else ProviderStatus.SKIPPED,
                        freshness = cachedLookup.freshness,
                        isRefreshing = false,
                        isComplete = true,
                        hasMore = cachedItems.isNotEmpty() && cachedItems.size < cachedLookup.value.totalCount
                    )
                )
                return@channelFlow
            }
            // Stale cache hit: render immediately while refreshing L3 in the background!
            markFirst()
            send(
                HyperSearchProgress(
                    items = cachedItems,
                    totalCount = cachedLookup.value.totalCount,
                    githubStatus = ProviderStatus.LOADING,
                    fdroidStatus = if (page == 1) ProviderStatus.LOADING else ProviderStatus.SKIPPED,
                    freshness = cachedLookup.freshness,
                    isRefreshing = true,
                    isComplete = false,
                    hasMore = cachedItems.size < cachedLookup.value.totalCount
                )
            )
        }

        // Incremental page > 1: query GitHub only (no duplicate F-Droid/catalog work).
        if (page > 1) {
            try {
                val (ghTotal, ghItems) = repository.searchGitHubOnly(
                    query = q,
                    sort = sort,
                    page = page,
                    perPage = perPage,
                    forceRefresh = forceRefresh
                )
                val ranked = SearchScorer.rank(ghItems, trimmed, sortNewest)
                cache?.put(cacheKey, SearchPageSnapshot(ghTotal, ranked), SearchPageSnapshot.serializer(), policy)
                markFirst()
                metrics?.recordSearchComplete((System.nanoTime() - startedNs) / 1_000_000L)
                send(
                    HyperSearchProgress(
                        items = ranked,
                        totalCount = ghTotal,
                        githubStatus = ProviderStatus.OK,
                        fdroidStatus = ProviderStatus.SKIPPED,
                        freshness = CacheFreshness.LIVE_NETWORK,
                        isRefreshing = false,
                        isComplete = true,
                        hasMore = ghItems.size >= perPage
                    )
                )
            } catch (e: CancellationException) {
                metrics?.recordCancelled()
                throw e
            } catch (e: Exception) {
                val err = (e as? AppException) ?: AppException.Generic()
                val status = if (err is AppException.RateLimit) ProviderStatus.RATE_LIMITED else ProviderStatus.ERROR
                val fallback = cachedLookup?.value
                send(
                    HyperSearchProgress(
                        items = fallback?.items.orEmpty(),
                        totalCount = fallback?.totalCount ?: 0,
                        githubStatus = status,
                        fdroidStatus = ProviderStatus.SKIPPED,
                        freshness = cachedLookup?.freshness ?: CacheFreshness.LIVE_NETWORK,
                        isRefreshing = false,
                        isComplete = true,
                        error = if (fallback == null) err else null,
                        hasMore = false
                    )
                )
            }
            return@channelFlow
        }

        // Page 1: Concurrent multi-provider progressive fan-out
        val stateMutex = Mutex()
        var ghCards: List<RepoCard> = emptyList()
        var ghTotal = 0
        var ghStatus = ProviderStatus.LOADING
        var ghError: AppException? = null

        var fdroidCards: List<RepoCard> = emptyList()
        var fdroidStatus = if (repository.hasFDroid()) ProviderStatus.LOADING else ProviderStatus.SKIPPED

        suspend fun emitSnapshot(complete: Boolean) {
            val (merged, total, finalGh, finalFd, errToShow) = stateMutex.withLock {
                val deduped = SearchScorer.deduplicate(ghCards, fdroidCards)
                val ranked = SearchScorer.rank(deduped, trimmed, sortNewest)
                val fdOnly = ranked.count { it.source == RepoSource.FDROID }
                val totalCnt = if (ghTotal > 0) ghTotal + fdOnly else ranked.size
                val showErr = if (complete && ranked.isEmpty()) ghError else null
                SnapshotTuple(ranked, totalCnt, finalGh = ghStatus, finalFd = fdroidStatus, err = showErr)
            }
            if (merged.isNotEmpty() || complete) {
                markFirst()
                send(
                    HyperSearchProgress(
                        items = merged,
                        totalCount = total,
                        githubStatus = finalGh,
                        fdroidStatus = finalFd,
                        freshness = CacheFreshness.LIVE_NETWORK,
                        isRefreshing = !complete,
                        isComplete = complete,
                        error = errToShow,
                        hasMore = ghCards.size >= perPage || total > merged.size
                    )
                )
            }
            if (complete) {
                metrics?.recordSearchComplete((System.nanoTime() - startedNs) / 1_000_000L)
                if (merged.isNotEmpty() && ghStatus == ProviderStatus.OK) {
                    cache?.put(
                        cacheKey,
                        SearchPageSnapshot(total, merged),
                        SearchPageSnapshot.serializer(),
                        policy
                    )
                }
            }
        }

        // Fast synchronous pre-indexed F-Droid hit (real verified F-Droid entries already in memory!)
        val warmFDroidHits = repository.searchFDroidIndexInstant(trimmed, limit = 25)
        if (warmFDroidHits.isNotEmpty() && cachedLookup == null) {
            stateMutex.withLock {
                fdroidCards = warmFDroidHits
            }
            emitSnapshot(complete = false)
        }

        // Launch GitHub and F-Droid concurrently — whichever finishes first emits immediately!
        val ghJob = launch(Dispatchers.IO) {
            try {
                val (cnt, list) = repository.searchGitHubOnly(
                    query = q,
                    sort = sort,
                    page = 1,
                    perPage = perPage,
                    forceRefresh = forceRefresh
                )
                stateMutex.withLock {
                    ghCards = list
                    ghTotal = cnt
                    ghStatus = ProviderStatus.OK
                    ghError = null
                }
            } catch (e: CancellationException) {
                metrics?.recordCancelled()
                throw e
            } catch (e: Exception) {
                val mapped = (e as? AppException) ?: AppException.Generic()
                stateMutex.withLock {
                    ghError = mapped
                    ghStatus = if (mapped is AppException.RateLimit) ProviderStatus.RATE_LIMITED else ProviderStatus.ERROR
                }
            }
            emitSnapshot(complete = stateMutex.withLock { fdroidStatus != ProviderStatus.LOADING })
        }

        val fdroidJob = if (repository.hasFDroid()) {
            launch(Dispatchers.IO) {
                try {
                    val list = if (warmFDroidHits.isNotEmpty()) {
                        warmFDroidHits
                    } else {
                        repository.searchFDroid(trimmed, limit = 25)
                    }
                    stateMutex.withLock {
                        fdroidCards = list
                        fdroidStatus = ProviderStatus.OK
                    }
                } catch (e: CancellationException) {
                    metrics?.recordCancelled()
                    throw e
                } catch (_: Exception) {
                    stateMutex.withLock {
                        fdroidStatus = ProviderStatus.ERROR
                    }
                }
                emitSnapshot(complete = stateMutex.withLock { ghStatus != ProviderStatus.LOADING })
            }
        } else {
            null
        }

        ghJob.join()
        fdroidJob?.join()
    }.flowOn(Dispatchers.IO)

    private data class SnapshotTuple(
        val items: List<RepoCard>,
        val total: Int,
        val finalGh: ProviderStatus,
        val finalFd: ProviderStatus,
        val err: AppException?
    )
}
