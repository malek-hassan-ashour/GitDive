package com.gitdive.app.ui.screens.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.CategoryType
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.DiscoverWindow
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.ui.components.UiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class DiscoverFeedState(
    val items: List<RepoCard>,
    val rateLimited: Boolean = false,
    val queryUsed: String = "",
    val isFreshMode: Boolean = false
)

class DiscoverViewModel(private val repository: AppRepository) : ViewModel() {

    val feedState = MutableStateFlow<UiState<DiscoverFeedState>>(UiState.Loading)

    private var loadJob: Job? = null
    private var currentSlug: String? = "all"
    private var currentType: CategoryType = CategoryType.ALL
    private var currentWindow: DiscoverWindow? = DiscoverWindow.JUST_NOW

    fun load(
        slug: String?,
        type: CategoryType,
        window: DiscoverWindow?,
        forceRefresh: Boolean = false
    ) {
        currentSlug = slug
        currentType = type
        currentWindow = window
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            feedState.value = UiState.Loading
            feedState.value = try {
                withTimeout(20_000L) {
                    if (window != null) {
                        val fresh = repository.getFreshDiscover(
                            window = window,
                            categorySlug = slug,
                            type = type,
                            forceRefresh = forceRefresh
                        )
                        UiState.Success(
                            DiscoverFeedState(
                                items = fresh.items,
                                rateLimited = fresh.rateLimited,
                                queryUsed = fresh.queryUsed,
                                isFreshMode = true
                            )
                        )
                    } else {
                        val list = repository.getCategoryItems(
                            slug = slug ?: "all",
                            type = type,
                            forceRefresh = forceRefresh
                        )
                        UiState.Success(
                            DiscoverFeedState(
                                items = list,
                                rateLimited = false,
                                isFreshMode = false
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val mapped = (e as? AppException) ?: AppException.Generic()
                if (mapped is AppException.RateLimit) {
                    UiState.Success(
                        DiscoverFeedState(
                            items = emptyList(),
                            rateLimited = true,
                            isFreshMode = window != null
                        )
                    )
                } else {
                    UiState.Error(mapped)
                }
            }
        }
    }

    fun retry() = load(currentSlug, currentType, currentWindow, forceRefresh = true)
}
