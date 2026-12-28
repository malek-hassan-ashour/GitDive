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
import kotlinx.coroutines.withTimeout

class HomeViewModel(private val repository: AppRepository) : ViewModel() {

    private val _featured = MutableStateFlow<UiState<RepoCard?>>(UiState.Loading)
    val featured: StateFlow<UiState<RepoCard?>> = _featured.asStateFlow()

    private val _trending = MutableStateFlow<UiState<List<RepoCard>>>(UiState.Loading)
    val trending: StateFlow<UiState<List<RepoCard>>> = _trending.asStateFlow()

    private var featuredJob: Job? = null
    private var trendingJob: Job? = null

    init {
        refresh(forceRefresh = false)
    }

    fun refresh(forceRefresh: Boolean = true) {
        loadFeatured(forceRefresh)
        loadTrending(forceRefresh)
    }

    fun retryFeatured() = loadFeatured(forceRefresh = true)

    fun retryTrending() = loadTrending(forceRefresh = true)

    private fun loadFeatured(forceRefresh: Boolean) {
        featuredJob?.cancel()
        featuredJob = viewModelScope.launch {
            _featured.value = UiState.Loading
            _featured.value = try {
                val card = withTimeout(15_000L) {
                    repository.getFeaturedApp(forceRefresh = forceRefresh)
                }
                UiState.Success(card)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = (e as? AppException) ?: AppException.Generic()
                UiState.Error(err)
            }
        }
    }

    private fun loadTrending(forceRefresh: Boolean) {
        trendingJob?.cancel()
        trendingJob = viewModelScope.launch {
            _trending.value = UiState.Loading
            _trending.value = try {
                val list = withTimeout(15_000L) {
                    repository.getTrendingRepos(forceRefresh = forceRefresh)
                }
                UiState.Success(list)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = (e as? AppException) ?: AppException.Generic()
                UiState.Error(err)
            }
        }
    }
}
