package com.gitdive.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.AppContainer
import com.gitdive.app.data.LibraryImportResult
import com.gitdive.app.data.download.InstallMethod
import com.gitdive.app.data.download.SilentInstaller
import com.gitdive.app.data.local.AccentPalette
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.local.AppSettings
import com.gitdive.app.data.local.StorageLocation
import com.gitdive.app.data.local.ThemeMode
import com.gitdive.app.data.remote.CloudIndexClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val container: AppContainer
) : ViewModel() {

    val settings = MutableStateFlow<AppSettings?>(null)
    val tokenField = MutableStateFlow("")
    val cloudIndexUrlField = MutableStateFlow("")
    val syncGistIdField = MutableStateFlow("")
    val cacheCount = MutableStateFlow(0)
    val savedTick = MutableStateFlow(false)
    val shizukuAvailable = MutableStateFlow(false)
    val shizukuGranted = MutableStateFlow(false)
    val rootAvailable = MutableStateFlow(false)
    val cloudIndexLoading = MutableStateFlow(false)
    val syncBusy = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            container.settings.settings.collect {
                settings.value = it
                if (tokenField.value.isEmpty()) tokenField.value = it.token
                if (cloudIndexUrlField.value.isEmpty()) cloudIndexUrlField.value = it.cloudIndexUrl
                if (syncGistIdField.value.isEmpty()) syncGistIdField.value = it.syncGistId
            }
        }
        cacheCount.value = container.cacheSize()
        refreshInstallerCapabilities()
    }

    fun refreshInstallerCapabilities() {
        shizukuAvailable.value = SilentInstaller.isShizukuAvailable()
        shizukuGranted.value = SilentInstaller.hasShizukuPermission()
        viewModelScope.launch {
            rootAvailable.value = SilentInstaller.isRootAvailable()
        }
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

    fun setAutoUpdateCheck(enabled: Boolean) {
        viewModelScope.launch { container.settings.setAutoUpdateCheck(enabled) }
    }

    fun setInstallMethod(method: InstallMethod) {
        viewModelScope.launch { container.settings.setInstallMethod(method) }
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

    fun saveAndLoadCloudIndex(url: String, onDone: (Result<Int>) -> Unit) {
        val trimmed = url.trim()
        if (trimmed.isNotEmpty() && !CloudIndexClient.isValidIndexUrl(trimmed)) {
            onDone(Result.failure(IllegalArgumentException("Invalid URL")))
            return
        }
        cloudIndexLoading.value = true
        viewModelScope.launch {
            try {
                container.settings.setCloudIndexUrl(trimmed)
                if (trimmed.isEmpty()) {
                    onDone(Result.success(0))
                } else {
                    val snap = container.cloudIndexClient.loadSnapshot(trimmed, forceRefresh = true)
                    onDone(Result.success(snap?.apps?.size ?: 0))
                }
            } catch (e: Exception) {
                onDone(Result.failure(e))
            } finally {
                cloudIndexLoading.value = false
            }
        }
    }

    fun pushToSecretGist(onDone: (Result<String>) -> Unit) {
        syncBusy.value = true
        viewModelScope.launch {
            try {
                val res = container.gitHubSyncClient.pushToSecretGist()
                if (res.gistId.isNotBlank()) {
                    syncGistIdField.value = res.gistId
                }
                onDone(Result.success(res.gistId))
            } catch (e: Exception) {
                onDone(Result.failure(e))
            } finally {
                syncBusy.value = false
            }
        }
    }

    fun pullFromSecretGist(gistIdOverride: String, onDone: (Result<LibraryImportResult>) -> Unit) {
        syncBusy.value = true
        viewModelScope.launch {
            try {
                val res = container.gitHubSyncClient.pullFromSecretGist(gistIdOverride.ifBlank { null })
                onDone(Result.success(res))
            } catch (e: Exception) {
                onDone(Result.failure(e))
            } finally {
                syncBusy.value = false
            }
        }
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

    suspend fun exportObtainiumJson(): String = container.library.exportObtainiumJson()

    suspend fun importObtainiumJson(raw: String): Int = container.library.importObtainiumJson(raw)
}
