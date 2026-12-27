package com.gitdive.app

import android.app.Application
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.local.DownloadsTracker
import com.gitdive.app.data.local.SettingsStore
import com.gitdive.app.data.remote.GitHubClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Simple application-scoped service locator (no DI framework needed). */
class AppContainer(application: Application) {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings: SettingsStore = SettingsStore(application)

    val downloads: DownloadsTracker = DownloadsTracker(application)

    /** In-memory token mirror: DataStore values are pushed here by a
     *  collector, and the OkHttp interceptor reads them synchronously.
     *  Saving a new token takes effect immediately. */
    @Volatile
    private var currentToken: String = ""

    init {
        appScope.launch {
            settings.settings.collect { currentToken = it.token }
        }
    }

    val repository: AppRepository = AppRepository(
        api = GitHubClient.create(tokenProvider = {
            currentToken.ifBlank { null }
        })
    )

    fun cacheSize(): Int = repository.cacheSize()

    fun clearRepositoryCache() = repository.clearCache()
}

class GitDiveApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
