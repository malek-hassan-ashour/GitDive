package com.gitdive.app.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.LibraryRepository
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.RepoCard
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
    private val library: LibraryRepository
) : ViewModel() {

    val results = MutableStateFlow<UiState<List<RepoCard>>?>(null)
    val query = MutableStateFlow("")
    val scopeAppsOnly = MutableStateFlow(false)
    val sortNewest = MutableStateFlow(true)
    val total = MutableStateFlow(0)
    val loadingMore = MutableStateFlow(false)
    val canLoadMore = MutableStateFlow(false)

    val recentSearches = MutableStateFlow<List<String>>(emptyList())

    private var page = 1
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            library.recentSearches.collect { recentSearches.value = it }
        }
        viewModelScope.launch {
            query.debounce(500).collect { q ->
                if (q.trim().length >= 2) {
                    search(q, fresh = true)
                } else {
                    searchJob?.cancel()
                    results.value = null
                }
            }
        }
    }

    fun setQuery(q: String) {
        query.value = q
        if (q.trim().length < 2) {
            searchJob?.cancel()
            results.value = null
        }
    }

    fun setScope(appsOnly: Boolean) {
        scopeAppsOnly.value = appsOnly
        val q = query.value
        if (q.trim().length >= 2) search(q, fresh = true)
    }

    fun setSortNewest(newest: Boolean) {
        sortNewest.value = newest
        val q = query.value
        if (q.trim().length >= 2) search(q, fresh = true)
    }

    fun search(q: String, fresh: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (fresh) {
                page = 1
                results.value = UiState.Loading
            } else {
                loadingMore.value = true
            }
            try {
                val (count, items) = withTimeout(18_000L) {
                    repository.search(
                        query = q.trim(),
                        scopeAppsOnly = scopeAppsOnly.value,
                        page = page,
                        sort = if (sortNewest.value) "updated" else null
                    )
                }
                total.value = count
                val merged = if (fresh) {
                    items
                } else {
                    (results.value as? UiState.Success)?.let { it.data + items } ?: items
                }
                results.value = UiState.Success(merged.distinctBy { it.id })
                canLoadMore.value = items.isNotEmpty()
                if (fresh && items.isNotEmpty()) library.addSearchQuery(q.trim())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                results.value = UiState.Error((e as? AppException) ?: AppException.Generic())
                canLoadMore.value = false
            } finally {
                loadingMore.value = false
            }
        }
    }

    fun loadMore() {
        val q = query.value
        if (q.trim().length < 2 || loadingMore.value) return
        page += 1
        search(q, fresh = false)
    }

    fun clearRecent() {
        viewModelScope.launch { library.clearSearchHistory() }
    }
}
