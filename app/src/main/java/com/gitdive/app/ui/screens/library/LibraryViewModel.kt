package com.gitdive.app.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.local.FavApp
import com.gitdive.app.data.local.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class LibraryViewModel(private val settings: SettingsStore) : ViewModel() {

    val favorites = MutableStateFlow<List<FavApp>>(emptyList())

    init {
        viewModelScope.launch {
            settings.favorites.collect { favorites.value = it }
        }
    }
}
