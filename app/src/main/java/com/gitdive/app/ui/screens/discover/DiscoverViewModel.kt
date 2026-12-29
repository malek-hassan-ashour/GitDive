package com.gitdive.app.ui.screens.discover

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.CategoryType
import com.gitdive.app.data.explore.HyperExploreEngine
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.CacheFreshness
import com.gitdive.app.data.model.DiscoverWindow
import com.gitdive.app.data.model.ProviderStatus
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.search.SearchScorer
import com.gitdive.app.ui.components.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

@Immutable
data class DiscoverFeedState(
    val items: List<RepoCard>,
    val rateLimited: Boolean = false,
    val queryUsed: String = "",
    val isFreshMode: Boolean = false,
    val isRefreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val canLoadMore: Boolean = false,
    val freshness: CacheFreshness = CacheFreshness.LIVE_NETWORK,
    val githubStatus: ProviderStatus = ProviderStatus.OK,
    val fdroidStatus: ProviderStatus = ProviderStatus.SKIPPED
)

class DiscoverViewModel(
    private val repository: AppRepository,
    private val hyperExplore: HyperExploreEngine = HyperExploreEngine(repository)
) : ViewModel() {

    val feedState = MutableStateFlow<UiState<DiscoverFeedState>>(UiState.Loading)

    private var loadJob: Job? = null
    private var currentSlug: String? = "all"
    private var currentType: CategoryType = CategoryType.ALL
    private var currentWindow: DiscoverWindow? = DiscoverWindow.JUST_NOW
    private var currentPage = 1
    private var lastLoadedKey: String? = null

    private fun keyFor(slug: String?, type: CategoryType, window: DiscoverWindow?): String =
        "${slug ?: "all"}|$type|${window?.name ?: "CAT"}"

    fun load(
        slug: String?,
        type: CategoryType,
        window: DiscoverWindow?,
        forceRefresh: Boolean = false
    ) {
        val nextKey = keyFor(slug, type, window)
        // Avoid reloading unchanged section when navigating back / recomposing.
        if (!forceRefresh && nextKey == lastLoadedKey && feedState.value is UiState.Success) {
            return
        }
        currentSlug = slug
        currentType = type
        currentWindow = window
        currentPage = 1
        lastLoadedKey = nextKey
        startLoad(page = 1, forceRefresh = forceRefresh, append = false)
    }

    fun loadMore() {
        val current = (feedState.value as? UiState.Success)?.data ?: return
        if (current.loadingMore || !current.canLoadMore || current.isRefreshing) return
        currentPage += 1
        startLoad(page = currentPage, forceRefresh = false, append = true)
    }

    private fun startLoad(page: Int, forceRefresh: Boolean, append: Boolean) {
        val slug = currentSlug
        val type = currentType
        val window = currentWindow

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (append) {
                val cur = (feedState.value as? UiState.Success)?.data
                if (cur != null) {
                    feedState.value = UiState.Success(cur.copy(loadingMore = true))
                }
            } else if (forceRefresh && feedState.value is UiState.Success) {
                // Keep existing content visible during manual refresh (stale-while-revalidate).
                val cur = (feedState.value as UiState.Success).data
                feedState.value = UiState.Success(cur.copy(isRefreshing = true))
            } else {
                feedState.value = UiState.Loading
            }

            try {
                withTimeout(20_000L) {
                    hyperExplore.loadExplore(
                        slug = slug,
                        type = type,
                        window = window,
                        page = page,
                        forceRefresh = forceRefresh
                    ).collect { progress ->
                        if (progress.error != null && progress.items.isEmpty() && !append) {
                            feedState.value = UiState.Error(progress.error)
                            return@collect
                        }

                        val merged = if (append) {
                            val existing = (feedState.value as? UiState.Success)?.data?.items.orEmpty()
                            SearchScorer.deduplicate(existing, progress.items)
                        } else {
                            progress.items
                        }

                        feedState.value = UiState.Success(
                            DiscoverFeedState(
                                items = merged,
                                rateLimited = progress.rateLimited && merged.isEmpty(),
                                queryUsed = progress.queryUsed,
                                isFreshMode = progress.isFreshMode,
                                isRefreshing = progress.isRefreshing,
                                loadingMore = false,
                                canLoadMore = progress.hasMore && !progress.rateLimited,
                                freshness = progress.freshness,
                                githubStatus = progress.githubStatus,
                                fdroidStatus = progress.fdroidStatus
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (append) {
                    val cur = (feedState.value as? UiState.Success)?.data
                    if (cur != null) {
                        feedState.value = UiState.Success(cur.copy(loadingMore = false, canLoadMore = false))
                    }
                } else {
                    val existing = (feedState.value as? UiState.Success)?.data
                    val mapped = (e as? AppException) ?: AppException.Generic()
                    if (existing != null && existing.items.isNotEmpty()) {
                        feedState.value = UiState.Success(existing.copy(isRefreshing = false))
                    } else if (mapped is AppException.RateLimit) {
                        feedState.value = UiState.Success(
                            DiscoverFeedState(
                                items = emptyList(),
                                rateLimited = true,
                                isFreshMode = window != null,
                                isRefreshing = false,
                                githubStatus = ProviderStatus.RATE_LIMITED
                            )
                        )
                    } else {
                        feedState.value = UiState.Error(mapped)
                    }
                }
            }
        }
    }

    fun retry() = load(currentSlug, currentType, currentWindow, forceRefresh = true)
}
