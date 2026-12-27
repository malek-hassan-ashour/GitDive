package com.gitdive.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.AppContainer
import com.gitdive.app.data.local.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val container: AppContainer
) : ViewModel() {

    val settings = MutableStateFlow<AppSettings?>(null)
    val tokenField = MutableStateFlow("")
    val cacheCount = MutableStateFlow(0)
    val savedTick = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            container.settings.settings.collect {
                settings.value = it
                if (tokenField.value.isEmpty()) tokenField.value = it.token
            }
        }
        cacheCount.value = container.cacheSize()
    }

    fun setLanguage(language: com.gitdive.app.data.local.AppLanguage) {
        viewModelScope.launch { container.settings.setLanguage(language) }
    }

    fun setTheme(mode: com.gitdive.app.data.local.ThemeMode) {
        viewModelScope.launch { container.settings.setTheme(mode) }
    }

    fun tokenLooksValid(token: String): Boolean {
        val t = token.trim()
        return t.isEmpty() || (t.length >= 20 &&
            (t.startsWith("ghp_") || t.startsWith("github_pat_") || t.startsWith("gho_")))
    }

    fun saveToken(token: String): Boolean {
        if (!tokenLooksValid(token)) return false
        viewModelScope.launch {
            container.settings.setToken(token)
            savedTick.value = true
        }
        return true
    }

    fun clearCache() {
        container.clearRepositoryCache()
        cacheCount.value = 0
    }

    fun refreshCacheCount() {
        cacheCount.value = container.cacheSize()
    }
}
