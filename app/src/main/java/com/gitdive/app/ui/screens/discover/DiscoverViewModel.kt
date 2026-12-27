package com.gitdive.app.ui.screens.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.CategoryType
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.ui.components.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class DiscoverViewModel(private val repository: AppRepository) : ViewModel() {

    val items = MutableStateFlow<UiState<List<RepoCard>>>(UiState.Loading)

    private var currentSlug: String = "android"
    private var currentType: CategoryType = CategoryType.APPS

    // Initial load is driven by the screen's LaunchedEffect to avoid a
    // duplicated first fetch; retry() covers manual refresh.

    fun load(slug: String, type: CategoryType) {
        currentSlug = slug
        currentType = type
        viewModelScope.launch {
            items.value = UiState.Loading
            items.value = try {
                UiState.Success(repository.getCategoryItems(slug, type))
            } catch (e: Exception) {
                UiState.Error((e as? AppException) ?: AppException.Generic())
            }
        }
    }

    fun retry() = load(currentSlug, currentType)
}
