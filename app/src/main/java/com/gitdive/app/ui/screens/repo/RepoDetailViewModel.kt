package com.gitdive.app.ui.screens.repo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.local.SettingsStore
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.RepoDetail
import com.gitdive.app.ui.components.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class RepoDetailViewModel(
    private val repository: AppRepository,
    private val settings: SettingsStore,
    private val owner: String,
    private val repo: String
) : ViewModel() {

    val detail = MutableStateFlow<UiState<RepoDetail>>(UiState.Loading)
    val isFavorite = MutableStateFlow(false)
    val snackbar = MutableStateFlow<String?>(null)

    init {
        load()
        viewModelScope.launch {
            settings.favorites.collect { list ->
                isFavorite.value = list.any { it.id == "$owner/$repo" }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            detail.value = UiState.Loading
            detail.value = try {
                UiState.Success(repository.getRepoDetail(owner, repo))
            } catch (e: Exception) {
                UiState.Error((e as? AppException) ?: AppException.Generic())
            }
        }
    }

    fun toggleFavorite(onAdded: () -> Unit, onRemoved: () -> Unit) {
        val current = detail.value
        val card = (current as? UiState.Success)?.data?.card ?: return
        viewModelScope.launch {
            val added = settings.toggleFavorite(
                id = card.fullName,
                owner = card.owner,
                repo = card.repo,
                display = card.display,
                description = card.description,
                avatar = card.avatar,
                stars = card.stars,
                language = card.language,
                state = card.contentState
            )
            if (added) onAdded() else onRemoved()
        }
    }
}
