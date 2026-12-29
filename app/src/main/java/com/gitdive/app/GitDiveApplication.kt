package com.gitdive.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.LibraryRepository
import com.gitdive.app.data.core.HyperMetrics
import com.gitdive.app.data.core.HyperNetwork
import com.gitdive.app.data.core.HyperRateLimiter
import com.gitdive.app.data.core.MultiLayerCache
import com.gitdive.app.data.download.DownloadEngine
import com.gitdive.app.data.explore.HyperExploreEngine
import com.gitdive.app.data.local.SettingsStore
import com.gitdive.app.data.local.db.GitDiveDatabase
import com.gitdive.app.data.remote.FDroidClient
import com.gitdive.app.data.remote.GitHubClient
import com.gitdive.app.data.search.HyperSearchEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/** Application-scoped service locator (manual DI, no framework overhead). */
class AppContainer(application: Application) {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settings: SettingsStore = SettingsStore(application)

    val database: GitDiveDatabase = GitDiveDatabase.create(application)

    val hyperMetrics: HyperMetrics = HyperMetrics()

    val rateLimiter: HyperRateLimiter = HyperRateLimiter()

    val multiLayerCache: MultiLayerCache = MultiLayerCache(
        dao = database.hyperCacheDao(),
        metrics = hyperMetrics
    )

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
        HyperNetwork.ensureHttpCache(application)
        appScope.launch {
            library.migrateFromDataStoreIfNeeded(settings)
        }
        appScope.launch {
            settings.settings.collect { currentToken = it.token }
        }
    }

    val repository: AppRepository = AppRepository(
        api = GitHubClient.create(
            tokenProvider = { currentToken.ifBlank { null } },
            rateLimiter = rateLimiter
        ),
        fdroidApi = FDroidClient.create(),
        multiLayerCache = multiLayerCache,
        rateLimiter = rateLimiter,
        metrics = hyperMetrics
    )

    val hyperSearch: HyperSearchEngine = HyperSearchEngine(
        repository = repository,
        cache = multiLayerCache,
        metrics = hyperMetrics
    )

    val hyperExplore: HyperExploreEngine = HyperExploreEngine(
        repository = repository,
        cache = multiLayerCache,
        metrics = hyperMetrics
    )

    fun cacheSize(): Int = repository.cacheSize()

    fun clearRepositoryCache() {
        repository.clearCache()
        appScope.launch {
            repository.clearAllCaches()
        }
    }
}

class GitDiveApplication : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        com.gitdive.app.data.download.DownloadNotificationHelper.ensureChannels(this)
    }

    override fun newImageLoader(): ImageLoader {
        val okHttp = HyperNetwork.baseOkHttpBuilder(
            connectTimeoutSec = 8,
            readTimeoutSec = 10,
            writeTimeoutSec = 10,
            callTimeoutSec = 14
        ).build()

        return ImageLoader.Builder(this)
            .okHttpClient(okHttp)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "hyper_images"))
                    .maxSizeBytes(48L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(120)
            .respectCacheHeaders(true)
            .build()
    }
}
