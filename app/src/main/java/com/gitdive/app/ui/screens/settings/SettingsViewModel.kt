package com.gitdive.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.AppContainer
import com.gitdive.app.data.LibraryImportResult
import com.gitdive.app.data.local.AccentPalette
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.local.AppSettings
import com.gitdive.app.data.local.StorageLocation
import com.gitdive.app.data.local.ThemeMode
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

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { container.settings.setLanguage(language) }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { container.settings.setTheme(mode) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        viewModelScope.launch { container.settings.setAccentPalette(palette) }
    }

    fun setFontScalePercent(percent: Int) {
        viewModelScope.launch { container.settings.setFontScalePercent(percent) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { container.settings.setWifiOnlyDownloads(enabled) }
    }

    fun setVerifyChecksums(enabled: Boolean) {
        viewModelScope.launch { container.settings.setVerifyChecksums(enabled) }
    }

    fun setStorageLocation(location: StorageLocation) {
        viewModelScope.launch { container.settings.setStorageLocation(location) }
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

    fun clearHistory(onDone: () -> Unit) {
        viewModelScope.launch {
            container.library.clearSearchHistory()
            onDone()
        }
    }

    suspend fun exportLibraryJson(): String = container.library.exportLibraryJson()

    suspend fun importLibraryJson(raw: String): LibraryImportResult =
        container.library.importLibraryJson(raw)
}
