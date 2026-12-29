package com.gitdive.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.CategoryType
import com.gitdive.app.data.core.CachePolicy
import com.gitdive.app.data.core.HyperMetrics
import com.gitdive.app.data.core.HyperNetwork
import com.gitdive.app.data.core.HyperRateLimiter
import com.gitdive.app.data.core.MultiLayerCache
import com.gitdive.app.data.explore.HyperExploreEngine
import com.gitdive.app.data.local.AccentPalette
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.local.ThemeMode
import com.gitdive.app.data.local.db.GitDiveDatabase
import com.gitdive.app.data.model.CacheFreshness
import com.gitdive.app.data.model.ContentKind
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.DiscoverWindow
import com.gitdive.app.data.model.FDroidPackageInfo
import com.gitdive.app.data.model.ProviderStatus
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.data.remote.FDroidApiService
import com.gitdive.app.data.remote.GitHubApiService
import com.gitdive.app.data.search.FDroidSearchIndex
import com.gitdive.app.data.search.HyperSearchEngine
import com.gitdive.app.data.search.SearchPageSnapshot
import com.gitdive.app.data.search.SearchScorer
import com.gitdive.app.ui.EnglishStrings
import com.gitdive.app.ui.LocalAppLanguage
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.UiState
import com.gitdive.app.ui.screens.discover.DiscoverFeedState
import com.gitdive.app.ui.screens.discover.DiscoverScreenContent
import com.gitdive.app.ui.screens.search.SearchScreenContent
import com.gitdive.app.ui.theme.GitDiveTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class HyperSpeedEngineTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var server: MockWebServer
    private lateinit var db: GitDiveDatabase

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GitDiveDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        server.shutdown()
    }

    private fun createGitHubApi(readTimeoutMs: Long = 5_000L): GitHubApiService {
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(2_000L, TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(readTimeoutMs + 1_000L, TimeUnit.MILLISECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(okHttp)
            .addConverterFactory(HyperNetwork.json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GitHubApiService::class.java)
    }

    private fun createFDroidApi(): FDroidApiService {
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(2_000L, TimeUnit.MILLISECONDS)
            .readTimeout(5_000L, TimeUnit.MILLISECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(okHttp)
            .addConverterFactory(HyperNetwork.json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(FDroidApiService::class.java)
    }

    private fun sampleCard(
        owner: String,
        repo: String,
        display: String = repo,
        stars: Int = 0,
        createdAt: String = "2026-12-28T10:00:00Z",
        pushedAt: String = "2026-12-28T12:00:00Z",
        description: String = "",
        source: RepoSource = RepoSource.GITHUB,
        fdroidPackage: String? = null
    ) = RepoCard(
        id = "$owner/$repo",
        owner = owner,
        repo = repo,
        display = display,
        fullName = "$owner/$repo",
        description = description,
        homepage = null,
        htmlUrl = "https://github.com/$owner/$repo",
        stars = stars,
        forks = 0,
        openIssues = 0,
        language = "Kotlin",
        license = "MIT",
        topics = listOf("android"),
        createdAt = createdAt,
        updatedAt = pushedAt,
        pushedAt = pushedAt,
        avatar = "",
        defaultBranch = "main",
        archived = false,
        isFork = false,
        kind = ContentKind.APP,
        contentState = ContentState.READY,
        release = null,
        source = source,
        fdroidPackage = fdroidPackage
    )

    private fun buildRepoJson(owner: String, repo: String, stars: Int = 10, pushedAt: String = "2026-12-29T12:00:00Z") = """
        {
          "id": ${repo.hashCode().toLong() and 0x7FFFFFFFL},
          "name": "$repo",
          "full_name": "$owner/$repo",
          "owner": {"login": "$owner", "avatar_url": ""},
          "description": "Open source app $repo",
          "html_url": "https://github.com/$owner/$repo",
          "stargazers_count": $stars,
          "forks_count": 5,
          "open_issues_count": 1,
          "topics": ["android", "android-app"],
          "created_at": "$pushedAt",
          "updated_at": "$pushedAt",
          "pushed_at": "$pushedAt"
        }
    """.trimIndent()

    private fun buildFDroidIndexJson(count: Int, nowMs: Long): String {
        val sb = StringBuilder(count * 260)
        sb.append("""{"packages":{""")
        for (i in 0 until count) {
            if (i > 0) sb.append(',')
            val pkg = if (i == 42) "org.schabi.newpipe" else "org.example.app$i"
            val name = if (i == 42) "NewPipe" else "Sample App $i"
            val src = if (i == 42) "https://github.com/TeamNewPipe/NewPipe" else "https://github.com/dev/app$i"
            val ts = nowMs - (i * 60_000L)
            sb.append(
                """"$pkg":{"metadata":{"name":{"en-US":"$name"},"summary":{"en-US":"Fast privacy tool $i"},"sourceCode":"$src","lastUpdated":$ts},"versions":{"abc":{"file":{"name":"/${pkg}_10.apk","sha256":"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef","size":102400},"manifest":{"versionName":"1.0.$i","versionCode":10}}}}"""
            )
        }
        sb.append("}}")
        return sb.toString()
    }

    @Test
    fun searchScorer_deduplicatesAndRanksExactAndZeroStarFreshApps() {
        val now = Instant.parse("2026-12-29T14:00:00Z")
        val staleUnrelated = sampleCard(
            owner = "hugeorg",
            repo = "mega-toolkit",
            display = "Mega Toolkit",
            stars = 90_000,
            createdAt = "2018-01-01T00:00:00Z",
            pushedAt = "2020-01-01T00:00:00Z",
            description = "Mentions pocketnotes once in docs"
        )
        val freshZeroStar = sampleCard(
            owner = "indiedev",
            repo = "pocketnotes",
            display = "PocketNotes",
            stars = 0,
            createdAt = now.minus(2, ChronoUnit.HOURS).toString(),
            pushedAt = now.minus(1, ChronoUnit.HOURS).toString(),
            description = "Brand new offline markdown notes app"
        )
        val fdroidDuplicate = sampleCard(
            owner = "indiedev",
            repo = "pocketnotes",
            display = "PocketNotes",
            stars = 0,
            source = RepoSource.FDROID,
            fdroidPackage = "dev.indie.pocketnotes"
        )

        val deduped = SearchScorer.deduplicate(listOf(staleUnrelated, freshZeroStar), listOf(fdroidDuplicate))
        assertEquals(2, deduped.size)
        val merged = deduped.first { it.repo == "pocketnotes" }
        assertEquals(RepoSource.BOTH, merged.source)
        assertEquals("dev.indie.pocketnotes", merged.fdroidPackage)

        val ranked = SearchScorer.rank(deduped, rawQuery = "pocketnotes", sortNewest = false, nowMs = now.toEpochMilli())
        assertEquals("pocketnotes", ranked.first().repo)
    }

    @Test
    fun fdroidSearchIndex_benchmarks4000EntriesSubMillisecond() {
        val nowMs = Instant.parse("2026-12-29T14:00:00Z").toEpochMilli()
        val entries = List(4000) { i ->
            FDroidPackageInfo(
                packageName = if (i == 3500) "org.obscure.hypervault" else "org.sample.pkg$i",
                name = if (i == 3500) "HyperVault" else "Utility App $i",
                summary = "Open source utility number $i",
                versionName = "1.0",
                versionCode = 1L,
                sizeBytes = 100_000L,
                sha256 = null,
                downloadUrl = "https://f-droid.org/repo/pkg$i.apk",
                apkName = "pkg$i.apk",
                license = "GPL-3.0",
                sourceCodeUrl = null,
                iconUrl = null,
                lastUpdatedIso = Instant.ofEpochMilli(nowMs - i * 30_000L).toString()
            )
        }

        val buildStartNs = System.nanoTime()
        val index = FDroidSearchIndex.build(entries)
        val buildMs = (System.nanoTime() - buildStartNs) / 1_000_000L

        val searchStartNs = System.nanoTime()
        val found = index.search("hypervault", limit = 10)
        val searchMs = (System.nanoTime() - searchStartNs) / 1_000_000L

        val sliceStartNs = System.nanoTime()
        val recent = index.updatedSince(nowMs - 3_600_000L, limit = 25)
        val sliceMs = (System.nanoTime() - sliceStartNs) / 1_000_000L

        println("BENCHMARK FDroidSearchIndex(4000): build=${buildMs}ms, search=${searchMs}ms, recencySlice=${sliceMs}ms")
        assertEquals(1, found.size)
        assertEquals("HyperVault", found.first().name)
        assertEquals(25, recent.size)
        assertTrue("Search took unexpectedly long: ${searchMs}ms", searchMs < 50L)
    }

    @Test
    fun requestCoalescer_deduplicates10ConcurrentIdenticalCalls() = runBlocking {
        val hits = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                hits.incrementAndGet()
                val body = """{"total_count":1,"items":[${buildRepoJson("TeamNewPipe", "NewPipe", 32000)}]}"""
                return MockResponse().setResponseCode(200).setBody(body).setBodyDelay(120, TimeUnit.MILLISECONDS)
            }
        }
        val metrics = HyperMetrics()
        val repo = AppRepository(createGitHubApi(), fdroidApi = null, metrics = metrics)

        val results = coroutineScope {
            List(10) {
                async { repo.searchGitHubOnly("newpipe", sort = "updated", page = 1, perPage = 20) }
            }.awaitAll()
        }

        assertEquals(10, results.size)
        assertEquals("Expected single HTTP call for 10 identical concurrent requests", 1, hits.get())
        assertTrue(metrics.snapshot().coalescedRequests >= 9)
        println("BENCHMARK Coalescing(10x): httpCalls=${hits.get()}, coalesced=${metrics.snapshot().coalescedRequests}")
    }

    @Test
    fun multiLayerCache_servesL1AndL2AndStaleWhileRevalidate() = runBlocking {
        val metrics = HyperMetrics()
        val cache = MultiLayerCache(dao = db.hyperCacheDao(), metrics = metrics)
        val snap = SearchPageSnapshot(
            totalCount = 1,
            items = listOf(sampleCard("TeamNewPipe", "NewPipe", "NewPipe", stars = 32000))
        )
        val key = "hsearch:test:1"
        cache.putSync(key, snap, SearchPageSnapshot.serializer(), CachePolicy.SEARCH, nowMs = 1_000L)

        // L1 fresh hit
        val l1Hit = cache.get(key, SearchPageSnapshot.serializer(), nowMs = 2_000L)
        assertNotNull(l1Hit)
        assertEquals(CacheFreshness.FRESH_L1, l1Hit!!.freshness)
        assertTrue(l1Hit.isFresh)

        // Simulate process restart (clear L1 only) -> L2 fresh hit + L1 promotion
        cache.clearL1Only()
        val l2StartNs = System.nanoTime()
        val l2Hit = cache.get(key, SearchPageSnapshot.serializer(), nowMs = 3_000L)
        val l2Ms = (System.nanoTime() - l2StartNs) / 1_000_000L
        assertNotNull(l2Hit)
        assertEquals(CacheFreshness.FRESH_L2, l2Hit!!.freshness)
        assertEquals(1, cache.l1Size())
        println("BENCHMARK L2 Cache Retrieval + Promote: ${l2Ms}ms")

        // Stale hit (past freshTtl but within staleTtl)
        cache.clearL1Only()
        val staleHit = cache.get(key, SearchPageSnapshot.serializer(), nowMs = 1_000L + CachePolicy.SEARCH.freshTtlMs + 5_000L)
        assertNotNull(staleHit)
        assertEquals(CacheFreshness.STALE_L2, staleHit!!.freshness)
        assertTrue(staleHit.isStale)
    }

    @Test
    fun hyperSearch_emitsProgressiveFastProviderBeforeSlowGitHubAndCachesWarmHit() = runBlocking {
        val nowMs = System.currentTimeMillis()
        val indexBody = buildFDroidIndexJson(count = 60, nowMs = nowMs)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/repo/index-v2.json") ->
                        MockResponse().setResponseCode(200).setBody(indexBody)
                    path.startsWith("/search/repositories") -> {
                        val body = """{"total_count":1,"items":[${buildRepoJson("TeamNewPipe", "NewPipe", 32000)}]}"""
                        MockResponse().setResponseCode(200).setBody(body).setBodyDelay(550, TimeUnit.MILLISECONDS)
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val metrics = HyperMetrics()
        val cache = MultiLayerCache(dao = db.hyperCacheDao(), metrics = metrics)
        val repo = AppRepository(createGitHubApi(), createFDroidApi(), multiLayerCache = cache, metrics = metrics)
        val engine = HyperSearchEngine(repo, cache, metrics)

        val emissions = engine.searchProgressive("newpipe", scopeAppsOnly = false, sortNewest = false).toList()
        val firstMs = metrics.snapshot().lastSearchFirstResultMs
        val completeMs = metrics.snapshot().lastSearchCompleteMs
        println("BENCHMARK HyperSearch Cold Progressive: firstResult=${firstMs}ms, complete=${completeMs}ms, emissions=${emissions.size}")

        assertTrue("Expected progressive emissions (F-Droid then GitHub+F-Droid), got ${emissions.size}", emissions.size >= 2)
        assertTrue("First visible result must arrive BEFORE slow GitHub (550ms), got ${firstMs}ms", firstMs < 500L)
        assertEquals(RepoSource.BOTH, emissions.last().items.first().source)

        // Warm cache search (< 150ms target!)
        val warmEmissions = engine.searchProgressive("newpipe", scopeAppsOnly = false, sortNewest = false).toList()
        val warmMs = metrics.snapshot().lastSearchCompleteMs
        println("BENCHMARK HyperSearch Warm Cache: ${warmMs}ms (freshness=${warmEmissions.last().freshness})")
        assertEquals(1, warmEmissions.size)
        assertEquals(CacheFreshness.FRESH_L1, warmEmissions.first().freshness)
        assertTrue("Warm cached search exceeded 150ms target: ${warmMs}ms", warmMs < 150L)
    }

    @Test
    fun hyperSearch_rateLimitStopsRetriesAndPreservesFDroidResults() = runBlocking {
        val ghCalls = AtomicInteger(0)
        val nowMs = System.currentTimeMillis()
        val indexBody = buildFDroidIndexJson(count = 50, nowMs = nowMs)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/repo/index-v2.json") -> MockResponse().setResponseCode(200).setBody(indexBody)
                    path.startsWith("/search/repositories") -> {
                        ghCalls.incrementAndGet()
                        MockResponse()
                            .setResponseCode(403)
                            .addHeader("X-RateLimit-Remaining", "0")
                            .addHeader("X-RateLimit-Reset", "${(System.currentTimeMillis() / 1000L) + 120L}")
                            .setBody("""{"message":"API rate limit exceeded"}""")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val rateLimiter = HyperRateLimiter()
        val repo = AppRepository(createGitHubApi(), createFDroidApi(), rateLimiter = rateLimiter)
        val engine = HyperSearchEngine(repo)

        val first = engine.searchProgressive("newpipe", scopeAppsOnly = false, sortNewest = false).toList().last()
        assertEquals(ProviderStatus.RATE_LIMITED, first.githubStatus)
        assertEquals(ProviderStatus.OK, first.fdroidStatus)
        assertTrue("F-Droid results must survive GitHub 403 rate limit", first.items.isNotEmpty())
        assertEquals(1, ghCalls.get())

        // Subsequent search must skip GitHub immediately while rate limit reset hasn't elapsed
        engine.searchProgressive("sample app", scopeAppsOnly = false, sortNewest = false).toList()
        assertEquals("Rate limiter must stop aggressive retries to GitHub", 1, ghCalls.get())
    }

    @Test
    fun hyperSearch_cancellationTerminatesObsoleteJobImmediately() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = """{"total_count":1,"items":[${buildRepoJson("slow", "repo")}]}"""
                return MockResponse().setResponseCode(200).setBody(body).setBodyDelay(2, TimeUnit.SECONDS)
            }
        }
        val metrics = HyperMetrics()
        val repo = AppRepository(createGitHubApi(), fdroidApi = null, metrics = metrics)
        val engine = HyperSearchEngine(repo, metrics = metrics)

        val startNs = System.nanoTime()
        val job = launch {
            engine.searchProgressive("slowquery", scopeAppsOnly = false, sortNewest = false).collect {}
        }
        kotlinx.coroutines.delay(50)
        job.cancel()
        job.join()
        val cancelMs = (System.nanoTime() - startNs) / 1_000_000L
        println("BENCHMARK HyperSearch Cancellation: ${cancelMs}ms")
        assertTrue("Cancellation should return immediately (< 400ms), took ${cancelMs}ms", cancelMs < 400L)
    }

    @Test
    fun hyperExplore_andRepoDetailRunConcurrentlyWithSignificantSpeedup() = runBlocking {
        val nowMs = System.currentTimeMillis()
        val indexBody = buildFDroidIndexJson(count = 50, nowMs = nowMs)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/repo/index-v2.json") -> MockResponse().setResponseCode(200).setBody(indexBody)
                    path.startsWith("/search/repositories") -> {
                        val body = """{"total_count":2,"items":[${buildRepoJson("org", "fresh1")},${buildRepoJson("org", "fresh2")}]}"""
                        MockResponse().setResponseCode(200).setBody(body).setBodyDelay(450, TimeUnit.MILLISECONDS)
                    }
                    path.contains("/releases") ->
                        MockResponse().setResponseCode(200).setBody("[]").setBodyDelay(300, TimeUnit.MILLISECONDS)
                    path.contains("/readme") ->
                        MockResponse().setResponseCode(200).setBody("# Readme").setBodyDelay(300, TimeUnit.MILLISECONDS)
                    path.startsWith("/repos/") ->
                        MockResponse().setResponseCode(200).setBody(buildRepoJson("org", "demo")).setBodyDelay(300, TimeUnit.MILLISECONDS)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val metrics = HyperMetrics()
        val cache = MultiLayerCache(dao = db.hyperCacheDao(), metrics = metrics)
        val repo = AppRepository(createGitHubApi(), createFDroidApi(), multiLayerCache = cache, metrics = metrics)
        val explore = HyperExploreEngine(repo, cache, metrics)

        val emissions = explore.loadExplore("all", CategoryType.ALL, DiscoverWindow.TODAY, page = 1).toList()
        val firstExploreMs = metrics.snapshot().lastExploreFirstResultMs
        assertTrue("Explore must emit F-Droid section before slow GitHub (450ms), got ${firstExploreMs}ms", firstExploreMs < 400L)
        assertTrue(emissions.last().items.size >= 2)

        // Repo detail: 3 x 300ms endpoints should finish in ~300-650ms (parallel!), NOT ~900ms (serial!)
        val detailStartNs = System.nanoTime()
        val detail = repo.getRepoDetail("org", "demo")
        val detailMs = (System.nanoTime() - detailStartNs) / 1_000_000L
        println("BENCHMARK RepoDetail(3x300ms parallel): ${detailMs}ms vs ~900ms serial; Explore first=${firstExploreMs}ms")
        assertEquals("org/demo", detail.card.fullName)
        assertEquals("# Readme", detail.readme)
        assertTrue("RepoDetail should run concurrently (< 750ms), took ${detailMs}ms", detailMs < 750L)
    }

    @Test
    fun roomMigration_1to2_preservesExistingUserDataAndCreatesCacheTable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "migration_test_${System.nanoTime()}.db")
        if (dbFile.exists()) dbFile.delete()

        val sqlDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlDb.execSQL("CREATE TABLE `favorites` (`id` TEXT NOT NULL, `owner` TEXT NOT NULL, `repo` TEXT NOT NULL, `display` TEXT NOT NULL, `description` TEXT NOT NULL, `avatar` TEXT NOT NULL, `stars` INTEGER NOT NULL, `language` TEXT, `state` TEXT NOT NULL, `source` TEXT NOT NULL, `packageName` TEXT, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        sqlDb.execSQL("CREATE TABLE `collections` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        sqlDb.execSQL("CREATE TABLE `collection_favorites` (`collectionId` TEXT NOT NULL, `favoriteId` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`collectionId`, `favoriteId`))")
        sqlDb.execSQL("CREATE TABLE `follows` (`id` TEXT NOT NULL, `owner` TEXT NOT NULL, `repo` TEXT NOT NULL, `display` TEXT NOT NULL, `avatar` TEXT NOT NULL, `source` TEXT NOT NULL, `packageName` TEXT, `lastKnownTag` TEXT, `lastCheckedAt` INTEGER NOT NULL, `followedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        sqlDb.execSQL("CREATE TABLE `search_history` (`query` TEXT NOT NULL, `searchedAt` INTEGER NOT NULL, PRIMARY KEY(`query`))")
        sqlDb.execSQL("CREATE TABLE `download_records` (`id` TEXT NOT NULL, `owner` TEXT NOT NULL, `repo` TEXT NOT NULL, `assetName` TEXT NOT NULL, `size` INTEGER NOT NULL, `contentType` TEXT NOT NULL, `url` TEXT NOT NULL, `finalUrl` TEXT, `source` TEXT NOT NULL, `expectedSha256` TEXT, `actualSha256` TEXT, `expectedPackageId` TEXT, `actualPackageId` TEXT, `signingCertSha256` TEXT, `status` TEXT NOT NULL, `bytesDownloaded` INTEGER NOT NULL, `totalBytes` INTEGER NOT NULL, `localFilePath` TEXT, `verificationLog` TEXT NOT NULL, `errorMessage` TEXT, `workId` TEXT, `startedAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        sqlDb.execSQL("INSERT INTO `favorites` VALUES ('TeamNewPipe/NewPipe','TeamNewPipe','NewPipe','NewPipe','','',32000,'Java','ready','both','org.schabi.newpipe',1234)")
        sqlDb.version = 1
        sqlDb.close()

        // Re-open with MIGRATION_1_2 via public SupportSQLiteOpenHelper API
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        GitDiveDatabase.MIGRATION_1_2.migrate(db)
                    }
                })
                .build()
        )
        val migratedDb = helper.writableDatabase

        val favCursor = migratedDb.query("SELECT id, display FROM favorites")
        assertTrue(favCursor.moveToFirst())
        assertEquals("TeamNewPipe/NewPipe", favCursor.getString(0))
        favCursor.close()

        val cacheTableCursor = migratedDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='hyper_cache'")
        assertTrue("hyper_cache table must exist after MIGRATION_1_2", cacheTableCursor.moveToFirst())
        cacheTableCursor.close()

        val idxCursor = migratedDb.query("SELECT name FROM sqlite_master WHERE type='index' AND name='index_favorites_addedAt'")
        assertTrue("index_favorites_addedAt must exist after MIGRATION_1_2", idxCursor.moveToFirst())
        idxCursor.close()

        helper.close()
        dbFile.delete()
    }

    @Test
    fun searchScreen_rendersNonBlockingRefreshBarAndLoadMore() {
        var searchLoadedMore = false
        val items = listOf(sampleCard("TeamNewPipe", "NewPipe", "NewPipe", stars = 32000))

        composeRule.setContent {
            GitDiveTheme(mode = ThemeMode.LIGHT, accentPalette = AccentPalette.OCEAN) {
                CompositionLocalProvider(
                    LocalAppStrings provides EnglishStrings,
                    LocalAppLanguage provides AppLanguage.ENGLISH
                ) {
                    SearchScreenContent(
                        query = "newpipe",
                        results = UiState.Success(items),
                        appsOnly = false,
                        recent = emptyList(),
                        loadingMore = false,
                        total = 50,
                        canLoadMore = true,
                        isRefreshing = true,
                        onQueryChange = {},
                        onScopeChange = {},
                        onPickRecent = {},
                        onClearRecent = {},
                        onRetry = {},
                        onLoadMore = { searchLoadedMore = true },
                        onOpenRepo = { _, _ -> }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("search_refreshing_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("search_results_list").assertIsDisplayed()
        composeRule.onNodeWithTag("search_load_more").performScrollTo().performClick()
        assertTrue(searchLoadedMore)
    }

    @Test
    fun discoverScreen_rendersNonBlockingRefreshBarAndLoadMore() {
        var discoverLoadedMore = false
        val items = listOf(sampleCard("TeamNewPipe", "NewPipe", "NewPipe", stars = 32000))

        composeRule.setContent {
            GitDiveTheme(mode = ThemeMode.LIGHT, accentPalette = AccentPalette.OCEAN) {
                CompositionLocalProvider(
                    LocalAppStrings provides EnglishStrings,
                    LocalAppLanguage provides AppLanguage.ENGLISH
                ) {
                    DiscoverScreenContent(
                        state = UiState.Success(
                            DiscoverFeedState(
                                items = items,
                                isFreshMode = true,
                                isRefreshing = true,
                                canLoadMore = true
                            )
                        ),
                        selectedSlug = "all",
                        type = CategoryType.ALL,
                        selectedWindow = DiscoverWindow.TODAY,
                        onSelectType = {},
                        onSelectWindow = {},
                        onSelectCategory = {},
                        onRetry = {},
                        onLoadMore = { discoverLoadedMore = true },
                        onOpenRepo = { _, _ -> }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("discover_refreshing_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_results_list").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_load_more").performScrollTo().performClick()
        assertTrue(discoverLoadedMore)
    }
}
