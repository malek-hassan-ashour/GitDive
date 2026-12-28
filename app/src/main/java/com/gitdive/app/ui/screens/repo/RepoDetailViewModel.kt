package com.gitdive.app.ui.screens.repo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.LibraryRepository
import com.gitdive.app.data.local.db.CollectionWithFavorites
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.RepoDetail
import com.gitdive.app.ui.components.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class RepoDetailViewModel(
    private val repository: AppRepository,
    private val library: LibraryRepository,
    private val owner: String,
    private val repo: String
) : ViewModel() {

    private val repoId = if (owner.equals("f-droid", ignoreCase = true)) "fdroid:$repo" else "$owner/$repo"

    val detail = MutableStateFlow<UiState<RepoDetail>>(UiState.Loading)
    val isFavorite = MutableStateFlow(false)
    val isFollowing = MutableStateFlow(false)
    val collections = MutableStateFlow<List<CollectionWithFavorites>>(emptyList())
    val selectedCollectionIds = MutableStateFlow<Set<String>>(emptySet())

    init {
        load()
        viewModelScope.launch {
            library.observeIsFavorite(repoId).collect { isFavorite.value = it }
        }
        viewModelScope.launch {
            library.observeIsFollowing(repoId).collect { isFollowing.value = it }
        }
        viewModelScope.launch {
            library.collections.collect { collections.value = it }
        }
        viewModelScope.launch {
            library.observeCollectionIdsForFavorite(repoId).collect { selectedCollectionIds.value = it.toSet() }
        }
    }

    private var loadJob: Job? = null

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            detail.value = UiState.Loading
            detail.value = try {
                withTimeout(20_000L) {
                    UiState.Success(repository.getRepoDetail(owner, repo))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UiState.Error((e as? AppException) ?: AppException.Generic())
            }
        }
    }

    fun toggleFavorite(onAdded: () -> Unit, onRemoved: () -> Unit) {
        val card = (detail.value as? UiState.Success)?.data?.card ?: return
        viewModelScope.launch {
            val added = library.toggleFavorite(card)
            if (added) onAdded() else onRemoved()
        }
    }

    fun toggleFollow() {
        val card = (detail.value as? UiState.Success)?.data?.card ?: return
        viewModelScope.launch { library.toggleFollow(card) }
    }

    fun toggleCollectionMembership(collectionId: String, included: Boolean) {
        val card = (detail.value as? UiState.Success)?.data?.card ?: return
        viewModelScope.launch {
            library.setFavoriteInCollection(collectionId, card, included)
        }
    }

    fun createCollectionAndAdd(name: String) {
        val card = (detail.value as? UiState.Success)?.data?.card ?: return
        viewModelScope.launch {
            val created = library.createCollection(name) ?: return@launch
            library.setFavoriteInCollection(created.id, card, true)
        }
    }
}
