package com.gitdive.app

import android.app.Application
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.LibraryRepository
import com.gitdive.app.data.download.DownloadEngine
import com.gitdive.app.data.local.SettingsStore
import com.gitdive.app.data.local.db.GitDiveDatabase
import com.gitdive.app.data.remote.FDroidClient
import com.gitdive.app.data.remote.GitHubClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Application-scoped service locator (manual DI, no framework overhead). */
class AppContainer(application: Application) {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settings: SettingsStore = SettingsStore(application)

    val database: GitDiveDatabase = GitDiveDatabase.create(application)

    val library: LibraryRepository = LibraryRepository(
        favoriteDao = database.favoriteDao(),
        collectionDao = database.collectionDao(),
        followDao = database.followDao(),
        searchHistoryDao = database.searchHistoryDao(),
        downloadRecordDao = database.downloadRecordDao()
    )

    val downloads: DownloadEngine = DownloadEngine(
        context = application,
        library = library,
        settings = settings
    )

    /** In-memory token mirror read synchronously by the OkHttp interceptor. */
    @Volatile
    private var currentToken: String = ""

    init {
        appScope.launch {
            library.migrateFromDataStoreIfNeeded(settings)
        }
        appScope.launch {
            settings.settings.collect { currentToken = it.token }
        }
    }

    val repository: AppRepository = AppRepository(
        api = GitHubClient.create(tokenProvider = {
            currentToken.ifBlank { null }
        }),
        fdroidApi = FDroidClient.create()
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
        com.gitdive.app.data.download.DownloadNotificationHelper.ensureChannels(this)
    }
}
