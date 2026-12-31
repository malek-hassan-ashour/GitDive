package com.gitdive.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.ui.components.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Home feed, cache-first.
 *
 * The first emission comes from the persisted snapshot (Room) so a warm start paints the
 * featured card and the trending list without a spinner; the network refresh arrives behind
 * it and replaces the content in place. A failed refresh keeps whatever is already on screen.
 */
class HomeViewModel(private val repository: AppRepository) : ViewModel() {

    private val _featured = MutableStateFlow<UiState<RepoCard?>>(UiState.Loading)
    val featured: StateFlow<UiState<RepoCard?>> = _featured.asStateFlow()

    private val _trending = MutableStateFlow<UiState<List<RepoCard>>>(UiState.Loading)
    val trending: StateFlow<UiState<List<RepoCard>>> = _trending.asStateFlow()

    private var feedJob: Job? = null

    init {
        refresh(forceRefresh = false)
    }

    fun refresh(forceRefresh: Boolean = true) {
        feedJob?.cancel()
        feedJob = viewModelScope.launch {
            try {
                repository.homeFeedFlow(forceRefresh = forceRefresh).collect { emission ->
                    val snapshot = emission.data
                    if (snapshot != null) {
                        _trending.value = UiState.Success(snapshot.trending)
                        // A null featured card means every candidate failed: getFeaturedApp only
                        // returns null when there is nothing to try, and throws otherwise. Keep the
                        // section honest instead of rendering a fake empty success.
                        _featured.value = if (snapshot.featured != null) {
                            UiState.Success(snapshot.featured)
                        } else {
                            UiState.Error((emission.error as? AppException) ?: AppException.Generic())
                        }
                        return@collect
                    }
                    val failure = emission.error ?: return@collect
                    val error = (failure as? AppException) ?: AppException.Generic()
                    // Keep a section that already has content; only surface the error where there is none.
                    if (_featured.value !is UiState.Success<*>) _featured.value = UiState.Error(error)
                    if (_trending.value !is UiState.Success<*>) _trending.value = UiState.Error(error)
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun retryFeatured() = refresh(forceRefresh = true)

    fun retryTrending() = refresh(forceRefresh = true)
}
