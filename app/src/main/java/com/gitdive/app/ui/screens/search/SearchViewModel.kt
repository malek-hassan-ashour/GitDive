package com.gitdive.app.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.LibraryRepository
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.CacheFreshness
import com.gitdive.app.data.model.ProviderStatus
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.search.HyperSearchEngine
import com.gitdive.app.data.search.SearchScorer
import com.gitdive.app.ui.components.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

@OptIn(FlowPreview::class)
class SearchViewModel(
    private val repository: AppRepository,
    private val library: LibraryRepository,
    private val hyperSearch: HyperSearchEngine = HyperSearchEngine(repository)
) : ViewModel() {

    val results = MutableStateFlow<UiState<List<RepoCard>>?>(null)
    val query = MutableStateFlow("")
    val scopeAppsOnly = MutableStateFlow(false)
    val sortNewest = MutableStateFlow(true)
    val total = MutableStateFlow(0)
    val loadingMore = MutableStateFlow(false)
    val canLoadMore = MutableStateFlow(false)
    val isRefreshing = MutableStateFlow(false)
    val freshness = MutableStateFlow(CacheFreshness.LIVE_NETWORK)
    val githubStatus = MutableStateFlow(ProviderStatus.SKIPPED)
    val fdroidStatus = MutableStateFlow(ProviderStatus.SKIPPED)

    val recentSearches = MutableStateFlow<List<String>>(emptyList())

    private var page = 1
    private var searchJob: Job? = null
    private var lastSubmittedKey: String = ""

    init {
        viewModelScope.launch {
            library.recentSearches.collect { recentSearches.value = it }
        }
        viewModelScope.launch {
            // Adaptive debounce: faster response for longer queries (160ms) vs short prefixes (260ms).
            query
                .debounce { q ->
                    val len = q.trim().length
                    when {
                        len < 2 -> 0L
                        len >= 4 -> 160L
                        else -> 260L
                    }
                }
                .collect { q ->
                    val trimmed = q.trim()
                    if (trimmed.length >= 2) {
                        val key = queryKey(trimmed, scopeAppsOnly.value, sortNewest.value)
                        if (key != lastSubmittedKey || results.value == null) {
                            search(trimmed, fresh = true)
                        }
                    } else {
                        cancelActiveSearch()
                        lastSubmittedKey = ""
                        results.value = null
                    }
                }
        }
    }

    private fun queryKey(q: String, appsOnly: Boolean, newest: Boolean): String =
        "${q.lowercase()}|$appsOnly|$newest"

    fun setQuery(q: String) {
        query.value = q
        if (q.trim().length < 2) {
            cancelActiveSearch()
            lastSubmittedKey = ""
            results.value = null
        } else {
            // Cancel obsolete in-flight job immediately when user types a new character.
            val nextKey = queryKey(q.trim(), scopeAppsOnly.value, sortNewest.value)
            if (nextKey != lastSubmittedKey && searchJob?.isActive == true) {
                searchJob?.cancel()
            }
        }
    }

    fun setScope(appsOnly: Boolean) {
        if (scopeAppsOnly.value == appsOnly) return
        scopeAppsOnly.value = appsOnly
        val q = query.value.trim()
        if (q.length >= 2) search(q, fresh = true)
    }

    fun setSortNewest(newest: Boolean) {
        if (sortNewest.value == newest) return
        sortNewest.value = newest
        val q = query.value.trim()
        if (q.length >= 2) search(q, fresh = true)
    }

    fun cancelActiveSearch() {
        searchJob?.cancel()
        searchJob = null
        isRefreshing.value = false
        loadingMore.value = false
    }

    fun search(q: String, fresh: Boolean, forceRefresh: Boolean = false) {
        val trimmed = q.trim()
        if (trimmed.length < 2) return

        val key = queryKey(trimmed, scopeAppsOnly.value, sortNewest.value)
        if (fresh) {
            lastSubmittedKey = key
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (fresh) {
                page = 1
                // Keep previous results visible only during refresh of same query; show Loading for new query.
                if (results.value == null || !forceRefresh) {
                    results.value = UiState.Loading
                }
                isRefreshing.value = true
                githubStatus.value = ProviderStatus.LOADING
                fdroidStatus.value = if (repository.hasFDroid()) ProviderStatus.LOADING else ProviderStatus.SKIPPED
            } else {
                loadingMore.value = true
            }
            try {
                val requestPage = page
                withTimeout(18_000L) {
                    hyperSearch.searchProgressive(
                        query = trimmed,
                        scopeAppsOnly = scopeAppsOnly.value,
                        sortNewest = sortNewest.value,
                        page = requestPage,
                        perPage = 40,
                        forceRefresh = forceRefresh
                    ).collect { progress ->
                        total.value = progress.totalCount
                        githubStatus.value = progress.githubStatus
                        fdroidStatus.value = progress.fdroidStatus
                        freshness.value = progress.freshness
                        isRefreshing.value = progress.isRefreshing
                        canLoadMore.value = progress.hasMore

                        if (progress.error != null && progress.items.isEmpty() && fresh) {
                            results.value = UiState.Error(progress.error)
                        } else if (progress.items.isNotEmpty() || progress.isComplete) {
                            val merged = if (fresh) {
                                progress.items
                            } else {
                                val existing = (results.value as? UiState.Success)?.data.orEmpty()
                                SearchScorer.deduplicate(existing, progress.items)
                            }
                            results.value = UiState.Success(merged)
                        }
                        if (fresh && progress.isComplete && progress.items.isNotEmpty()) {
                            library.addSearchQuery(trimmed)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val current = results.value
                if (current !is UiState.Success || current.data.isEmpty()) {
                    results.value = UiState.Error((e as? AppException) ?: AppException.Generic())
                }
                canLoadMore.value = false
            } finally {
                isRefreshing.value = false
                loadingMore.value = false
            }
        }
    }

    fun loadMore() {
        val q = query.value.trim()
        if (q.length < 2 || loadingMore.value || !canLoadMore.value) return
        page += 1
        search(q, fresh = false)
    }

    fun clearRecent() {
        viewModelScope.launch { library.clearSearchHistory() }
    }
}
