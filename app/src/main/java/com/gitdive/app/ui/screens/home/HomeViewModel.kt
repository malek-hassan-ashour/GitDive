package com.gitdive.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.ui.components.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class HomeViewModel(private val repository: AppRepository) : ViewModel() {

    val featured = MutableStateFlow<UiState<RepoCard?>>(UiState.Loading)
    val trending = MutableStateFlow<UiState<List<RepoCard>>>(UiState.Loading)

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            featured.value = UiState.Loading
            trending.value = UiState.Loading
            try {
                val data = repository.getDiscover()
                featured.value = UiState.Success(data.featured)
                trending.value = UiState.Success(data.trending)
            } catch (e: Exception) {
                val err = (e as? AppException) ?: AppException.Generic()
                featured.value = UiState.Error(err)
                trending.value = UiState.Error(err)
            }
        }
    }
}
