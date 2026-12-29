package com.gitdive.app.data.explore

import androidx.compose.runtime.Immutable
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.CategoryType
import com.gitdive.app.data.core.CachePolicy
import com.gitdive.app.data.core.HyperMetrics
import com.gitdive.app.data.core.MultiLayerCache
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.CacheFreshness
import com.gitdive.app.data.model.DiscoverWindow
import com.gitdive.app.data.model.ProviderStatus
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.data.search.SearchScorer
import com.gitdive.app.util.Fmt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.temporal.ChronoUnit

@Immutable
@Serializable
data class ExploreSectionSnapshot(
    val items: List<RepoCard>,
    val queryUsed: String = "",
    val hasMore: Boolean = false
)

@Immutable
data class HyperExploreProgress(
    val items: List<RepoCard>,
    val queryUsed: String,
    val githubStatus: ProviderStatus,
    val fdroidStatus: ProviderStatus,
    val rateLimited: Boolean,
    val freshness: CacheFreshness,
    val isRefreshing: Boolean,
    val isComplete: Boolean,
    val isFreshMode: Boolean,
    val hasMore: Boolean,
    val error: AppException? = null
)

/**
 * HyperExplore progressive discovery engine.
 * - Immediately emits L1/L2 cached sections (stale-while-revalidate!).
 * - Runs GitHub and F-Droid sections CONCURRENTLY so one slow or rate-limited API
 *   never blocks the rest of the Discover page.
 * - Supports incremental pagination (`page`) for lazy loading.
 * - Uses O(N) Schwartzian timestamp sorting via Fmt.parseEpochMs.
 */
class HyperExploreEngine(
    private val repository: AppRepository,
    private val cache: MultiLayerCache? = null,
    private val metrics: HyperMetrics? = null
) {

    fun loadExplore(
        slug: String?,
        type: CategoryType,
        window: DiscoverWindow?,
        page: Int = 1,
        now: Instant = Instant.now(),
        forceRefresh: Boolean = false
    ): Flow<HyperExploreProgress> = channelFlow {
        val startedNs = System.nanoTime()
        val effectiveSlug = slug?.takeIf { it.isNotBlank() } ?: "all"
        val isFreshMode = window != null
        val isLiveWindow = window == DiscoverWindow.JUST_NOW || window == DiscoverWindow.LAST_HOUR
        val policy = if (isLiveWindow) CachePolicy.EXPLORE_LIVE else CachePolicy.EXPLORE

        val queryUsed = if (window != null) {
            AppRepository.buildFreshQuery(window, effectiveSlug, type, now).first
        } else {
            "category:$effectiveSlug:$type"
        }

        val cacheKey = "hexplore:${window?.name ?: "CAT"}:$effectiveSlug:$type:p$page"
        var firstEmitted = false
        fun markFirst() {
            if (!firstEmitted) {
                firstEmitted = true
                metrics?.recordExploreFirstResult((System.nanoTime() - startedNs) / 1_000_000L)
            }
        }

        // Step 1: L1 / L2 cache lookup (instant warm load)
        val cachedLookup = cache?.get(cacheKey, ExploreSectionSnapshot.serializer())
        if (cachedLookup != null) {
            val cachedItems = cachedLookup.value.items
            if (cachedLookup.isFresh && !forceRefresh) {
                markFirst()
                metrics?.recordExploreComplete((System.nanoTime() - startedNs) / 1_000_000L)
                send(
                    HyperExploreProgress(
                        items = cachedItems,
                        queryUsed = cachedLookup.value.queryUsed.ifBlank { queryUsed },
                        githubStatus = ProviderStatus.OK,
                        fdroidStatus = ProviderStatus.OK,
                        rateLimited = false,
                        freshness = cachedLookup.freshness,
                        isRefreshing = false,
                        isComplete = true,
                        isFreshMode = isFreshMode,
                        hasMore = cachedLookup.value.hasMore
                    )
                )
                return@channelFlow
            }
            // Serve stale content immediately while refreshing L3 in background!
            markFirst()
            send(
                HyperExploreProgress(
                    items = cachedItems,
                    queryUsed = cachedLookup.value.queryUsed.ifBlank { queryUsed },
                    githubStatus = ProviderStatus.LOADING,
                    fdroidStatus = if (page == 1) ProviderStatus.LOADING else ProviderStatus.SKIPPED,
                    rateLimited = false,
                    freshness = cachedLookup.freshness,
                    isRefreshing = true,
                    isComplete = false,
                    isFreshMode = isFreshMode,
                    hasMore = cachedLookup.value.hasMore
                )
            )
        }

        val includeFDroid = page == 1 &&
            type != CategoryType.PROJECTS &&
            effectiveSlug != "web" &&
            effectiveSlug != "libraries" &&
            effectiveSlug != "desktop" &&
            repository.hasFDroid()

        val stateMutex = Mutex()
        var ghItems: List<RepoCard> = emptyList()
        var ghStatus = ProviderStatus.LOADING
        var ghError: AppException? = null
        var ghRateLimited = false
        var ghHasMore = false

        var fdItems: List<RepoCard> = emptyList()
        var fdStatus = if (includeFDroid) ProviderStatus.LOADING else ProviderStatus.SKIPPED

        fun sortByRecency(list: List<RepoCard>): List<RepoCard> {
            if (list.size <= 1) return list
            val keyed = Array(list.size) { i ->
                val item = list[i]
                val ts = if (window == DiscoverWindow.NEW_RELEASES) {
                    Fmt.parseEpochMs(item.createdAt)
                } else {
                    Fmt.parseEpochMs(item.pushedAt.ifBlank { item.updatedAt })
                }
                ts to item
            }
            keyed.sortByDescending { it.first }
            return keyed.map { it.second }
        }

        suspend fun emitSnapshot(complete: Boolean) {
            val snap = stateMutex.withLock {
                val merged = sortByRecency(SearchScorer.deduplicate(ghItems, fdItems))
                val keepStale = complete && merged.isEmpty() && cachedLookup != null && !ghRateLimited
                val finalItems = if (keepStale) cachedLookup!!.value.items else merged
                val showError = if (complete && finalItems.isEmpty() && !ghRateLimited) ghError else null
                ExploreEmitTuple(
                    items = finalItems,
                    ghStatus = ghStatus,
                    fdStatus = fdStatus,
                    rateLimited = ghRateLimited && finalItems.isEmpty(),
                    hasMore = ghHasMore,
                    error = showError,
                    freshness = if (keepStale) cachedLookup!!.freshness else CacheFreshness.LIVE_NETWORK
                )
            }
            if (snap.items.isNotEmpty() || complete) {
                markFirst()
                send(
                    HyperExploreProgress(
                        items = snap.items,
                        queryUsed = queryUsed,
                        githubStatus = snap.ghStatus,
                        fdroidStatus = snap.fdStatus,
                        rateLimited = snap.rateLimited,
                        freshness = snap.freshness,
                        isRefreshing = !complete,
                        isComplete = complete,
                        isFreshMode = isFreshMode,
                        hasMore = snap.hasMore,
                        error = snap.error
                    )
                )
            }
            if (complete) {
                metrics?.recordExploreComplete((System.nanoTime() - startedNs) / 1_000_000L)
                if (snap.items.isNotEmpty() && ghStatus == ProviderStatus.OK) {
                    cache?.put(
                        cacheKey,
                        ExploreSectionSnapshot(snap.items, queryUsed, snap.hasMore),
                        ExploreSectionSnapshot.serializer(),
                        policy
                    )
                }
            }
        }

        // Fast instant F-Droid slice from pre-indexed snapshot (zero wait!)
        if (includeFDroid && cachedLookup == null) {
            val warmFd = if (window != null) {
                repository.getFDroidFreshInstant(window, now, limit = 25)
            } else {
                emptyList()
            }
            if (warmFd.isNotEmpty()) {
                stateMutex.withLock { fdItems = warmFd }
                emitSnapshot(complete = false)
            }
        }

        // Launch GitHub section concurrently
        val ghJob = launch(Dispatchers.IO) {
            try {
                val (list, hasMore) = if (window != null) {
                    val (q, sort) = AppRepository.buildFreshQuery(window, effectiveSlug, type, now)
                    val (total, items) = repository.searchGitHubOnly(
                        query = q,
                        sort = sort,
                        page = page,
                        perPage = 40,
                        forceRefresh = forceRefresh
                    )
                    items to (items.size >= 40 || (page * 40) < total)
                } else {
                    val items = repository.getCategoryGitHubParallel(
                        slug = effectiveSlug,
                        type = type,
                        page = page,
                        forceRefresh = forceRefresh
                    )
                    items to (items.size >= 20)
                }
                stateMutex.withLock {
                    ghItems = list
                    ghStatus = ProviderStatus.OK
                    ghHasMore = hasMore
                }
            } catch (e: CancellationException) {
                metrics?.recordCancelled()
                throw e
            } catch (e: Exception) {
                val mapped = (e as? AppException) ?: AppException.Generic()
                stateMutex.withLock {
                    if (mapped is AppException.RateLimit) {
                        ghRateLimited = true
                        ghStatus = ProviderStatus.RATE_LIMITED
                    } else {
                        ghError = mapped
                        ghStatus = ProviderStatus.ERROR
                    }
                }
            }
            emitSnapshot(complete = stateMutex.withLock { fdStatus != ProviderStatus.LOADING })
        }

        // Launch F-Droid section concurrently — isolated from GitHub failures/rate limits!
        val fdJob = if (includeFDroid) {
            launch(Dispatchers.IO) {
                try {
                    val list = if (window != null) {
                        repository.getFDroidFresh(window, now, forceRefresh = forceRefresh, limit = 30)
                    } else {
                        repository.getCategoryFDroidParallel(effectiveSlug, forceRefresh = forceRefresh)
                    }
                    stateMutex.withLock {
                        fdItems = list
                        fdStatus = ProviderStatus.OK
                    }
                } catch (e: CancellationException) {
                    metrics?.recordCancelled()
                    throw e
                } catch (_: Exception) {
                    stateMutex.withLock { fdStatus = ProviderStatus.ERROR }
                }
                emitSnapshot(complete = stateMutex.withLock { ghStatus != ProviderStatus.LOADING })
            }
        } else {
            null
        }

        ghJob.join()
        fdJob?.join()
    }.flowOn(Dispatchers.IO)

    private data class ExploreEmitTuple(
        val items: List<RepoCard>,
        val ghStatus: ProviderStatus,
        val fdStatus: ProviderStatus,
        val rateLimited: Boolean,
        val hasMore: Boolean,
        val error: AppException?,
        val freshness: CacheFreshness
    )
}
