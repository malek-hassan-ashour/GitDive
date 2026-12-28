package com.gitdive.app.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.LibraryRepository
import com.gitdive.app.data.local.db.CollectionWithFavorites
import com.gitdive.app.data.local.db.FavoriteEntity
import com.gitdive.app.data.local.db.FollowEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class LibraryViewModel(private val library: LibraryRepository) : ViewModel() {

    val favorites = MutableStateFlow<List<FavoriteEntity>>(emptyList())
    val collections = MutableStateFlow<List<CollectionWithFavorites>>(emptyList())
    val follows = MutableStateFlow<List<FollowEntity>>(emptyList())

    init {
        viewModelScope.launch { library.favorites.collect { favorites.value = it } }
        viewModelScope.launch { library.collections.collect { collections.value = it } }
        viewModelScope.launch { library.follows.collect { follows.value = it } }
    }

    fun createCollection(name: String, description: String = "") {
        viewModelScope.launch { library.createCollection(name, description) }
    }

    fun deleteCollection(id: String) {
        viewModelScope.launch { library.deleteCollection(id) }
    }

    fun removeFromCollection(collectionId: String, favoriteId: String) {
        viewModelScope.launch { library.removeFavoriteFromCollection(collectionId, favoriteId) }
    }

    fun unfollow(id: String) {
        viewModelScope.launch { library.unfollow(id) }
    }
}
