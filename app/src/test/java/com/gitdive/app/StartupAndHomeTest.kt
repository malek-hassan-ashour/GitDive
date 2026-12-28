package com.gitdive.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.CATEGORIES
import com.gitdive.app.data.CategoryType
import com.gitdive.app.data.local.AccentPalette
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.local.ThemeMode
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.DiscoverWindow
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.data.remote.FDroidApiService
import com.gitdive.app.data.remote.GitHubApiService
import com.gitdive.app.data.remote.GitHubClient
import com.gitdive.app.ui.EnglishStrings
import com.gitdive.app.ui.LocalAppLanguage
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.UiState
import com.gitdive.app.ui.screens.home.HomeScreenContent
import com.gitdive.app.ui.screens.home.HomeViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavHostController
import com.gitdive.app.ui.nav.Routes
import com.gitdive.app.ui.nav.navigateHome
import com.gitdive.app.ui.nav.navigateSingle
import com.gitdive.app.ui.theme.GitDiveTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import java.util.concurrent.Executors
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
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
// A plain Application for the class: GitDiveApplication starts application-scoped coroutines on
// Dispatchers.IO, and those outlive the Robolectric environment of a single test, so their late
// failures were being collected and reported in whichever test created the next TestScope.
// The one test that needs the real container opts back in with a method-level @Config.
@Config(application = android.app.Application::class, sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class StartupAndHomeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var server: MockWebServer
    private lateinit var mainExecutor: java.util.concurrent.ExecutorService

    @Before
    fun setUp() {
        mainExecutor = Executors.newSingleThreadExecutor()
        Dispatchers.setMain(mainExecutor.asCoroutineDispatcher())
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
        mainExecutor.shutdownNow()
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
            .addConverterFactory(GitHubClient.json.asConverterFactory("application/json".toMediaType()))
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
            .addConverterFactory(GitHubClient.json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(FDroidApiService::class.java)
    }

    private val repoJson = """
        {
          "id": 101,
          "name": "NewPipe",
          "full_name": "TeamNewPipe/NewPipe",
          "owner": {"login": "TeamNewPipe", "avatar_url": ""},
          "description": "Lightweight YouTube frontend",
          "html_url": "https://github.com/TeamNewPipe/NewPipe",
          "stargazers_count": 32000,
          "forks_count": 3100,
          "open_issues_count": 400,
          "topics": ["android", "android-app"],
          "created_at": "2020-01-01T00:00:00Z",
          "updated_at": "2026-12-27T10:00:00Z",
          "pushed_at": "2026-12-27T10:00:00Z"
        }
    """.trimIndent()

    private val releasesJson = """
        [
          {
            "id": 1,
            "tag_name": "v0.27.4",
            "name": "0.27.4",
            "prerelease": false,
            "published_at": "2026-12-27T09:00:00Z",
            "html_url": "https://github.com/TeamNewPipe/NewPipe/releases/tag/v0.27.4",
            "assets": [
              {
                "id": 99,
                "name": "NewPipe_v0.27.4.apk",
                "size": 11500000,
                "content_type": "application/vnd.android.package-archive",
                "download_count": 10000,
                "browser_download_url": "https://github.com/TeamNewPipe/NewPipe/releases/download/v0.27.4/NewPipe_v0.27.4.apk",
                "state": "uploaded"
              }
            ]
          }
        ]
    """.trimIndent()

    private val searchJson = """
        {
          "total_count": 1,
          "items": [$repoJson]
        }
    """.trimIndent()

    private val fdroidPkgJson = """
        {
          "packageName": "org.schabi.newpipe",
          "suggestedVersionCode": 999,
          "packages": [{"versionName": "0.27.4", "versionCode": 999}]
        }
    """.trimIndent()

    @Test
    fun allSearchAndCategoryQueries_respectGitHubOperatorLimit() {
        val operatorRegex = Regex("""\b(AND|OR|NOT)\b""")
        val now = Instant.parse("2026-12-28T12:00:00Z")

        for (window in DiscoverWindow.entries) {
            for (type in CategoryType.entries) {
                val (query, sort) = AppRepository.buildFreshQuery(window, "all", type, now)
                val ops = operatorRegex.findAll(query).count()
                assertTrue("Query exceeded 5 boolean ops ($ops): $query", ops <= 5)
                assertEquals("updated", sort)
            }
        }
        for (cat in CATEGORIES) {
            for (q in cat.appsQueries + cat.projectsQueries) {
                val ops = operatorRegex.findAll(q).count()
                assertTrue("Category ${cat.slug} query exceeded 5 ops ($ops): $q", ops <= 5)
            }
        }
    }

    @Test
    fun homeViewModel_loadsRealDataFromHttpServer() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/search/repositories") -> MockResponse().setResponseCode(200).setBody(searchJson)
                    path.contains("/releases") -> MockResponse().setResponseCode(200).setBody(releasesJson)
                    path.startsWith("/repos/") -> MockResponse().setResponseCode(200).setBody(repoJson)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val repo = AppRepository(createGitHubApi(), createFDroidApi())
        val vm = HomeViewModel(repo)

        withTimeout(5_000L) {
            while (vm.featured.value is UiState.Loading || vm.trending.value is UiState.Loading) {
                delay(25)
            }
        }

        val featured = vm.featured.value as UiState.Success
        val trending = vm.trending.value as UiState.Success
        assertNotNull(featured.data)
        assertEquals("TeamNewPipe/NewPipe", featured.data?.fullName)
        assertEquals(1, trending.data.size)
        assertEquals("TeamNewPipe/NewPipe", trending.data.first().fullName)
    }

    @Test
    fun homePartialFailure_trendingStillLoadsWhenFeaturedFails() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/search/repositories") -> MockResponse().setResponseCode(200).setBody(searchJson)
                    else -> MockResponse().setResponseCode(500)
                }
            }
        }
        val repo = AppRepository(createGitHubApi(), createFDroidApi())
        val vm = HomeViewModel(repo)

        withTimeout(5_000L) {
            while (vm.featured.value is UiState.Loading || vm.trending.value is UiState.Loading) {
                delay(25)
            }
        }

        assertTrue(vm.featured.value is UiState.Error)
        val trending = vm.trending.value as UiState.Success
        assertEquals(1, trending.data.size)
    }

    @Test
    fun featuredApp_fallsBackToFDroidWhenGitHubFails() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/api/v1/packages/") -> MockResponse().setResponseCode(200).setBody(fdroidPkgJson)
                    else -> MockResponse().setResponseCode(500)
                }
            }
        }
        val repo = AppRepository(createGitHubApi(), createFDroidApi())
        val card = repo.getFeaturedApp(forceRefresh = true)
        assertNotNull(card)
        assertEquals(RepoSource.FDROID, card?.source)
        assertEquals("org.schabi.newpipe", card?.fdroidPackage)
    }

    @Test
    fun trending_surfacesRateLimitAndRecoversOnRetry() = runBlocking {
        // Fail every search until the test explicitly lets the API recover, so the
        // first state is a rate-limit error no matter how many queries trending issues.
        val failSearch = AtomicBoolean(true)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (path.startsWith("/search/repositories")) {
                    return if (failSearch.get()) {
                        MockResponse().setResponseCode(403).setBody("""{"message":"rate limit"}""")
                    } else {
                        MockResponse().setResponseCode(200).setBody(searchJson)
                    }
                }
                return MockResponse().setResponseCode(404)
            }
        }
        val repo = AppRepository(createGitHubApi(), createFDroidApi())
        val vm = HomeViewModel(repo)

        withTimeout(10_000L) {
            while (vm.trending.value is UiState.Loading) delay(25)
        }
        val failed = vm.trending.value
        assertTrue(
            "Expected UiState.Error(RateLimit) while search returns 403, got $failed",
            failed is UiState.Error && failed.error is AppException.RateLimit
        )

        // Retry after API recovers. Wait for a genuinely new state: retryTrending() sets
        // Loading inside a coroutine, so for a moment the value is still the old error.
        failSearch.set(false)
        vm.retryTrending()
        withTimeout(10_000L) {
            while (vm.trending.value.let { it is UiState.Loading || it === failed }) delay(25)
        }
        val recovered = vm.trending.value
        assertTrue(
            "Expected UiState.Success with one app after retry, got $recovered",
            recovered is UiState.Success && recovered.data.size == 1
        )

        // Let the featured load finish too: a job still in flight when the test server
        // shuts down throws into the next test as an uncaught exception.
        withTimeout(10_000L) {
            while (vm.featured.value is UiState.Loading) delay(25)
        }
    }

    @Test
    fun trending_slowNetworkTimesOutCleanlyAsNetworkError() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return MockResponse()
                    .setResponseCode(200)
                    .setBody(searchJson)
                    .setBodyDelay(3, TimeUnit.SECONDS)
            }
        }
        val repo = AppRepository(createGitHubApi(readTimeoutMs = 400L), createFDroidApi())
        val caught = try {
            repo.getTrendingRepos(forceRefresh = true)
            null
        } catch (e: AppException) {
            e
        }
        assertTrue("Expected AppException.Network on timeout, got $caught", caught is AppException.Network)
    }

    @Test
    fun homeScreen_rendersLoadingEmptyAndErrorStatesWithRetry() {
        var retried = false
        composeRule.setContent {
            GitDiveTheme(mode = ThemeMode.LIGHT, accentPalette = AccentPalette.OCEAN) {
                CompositionLocalProvider(
                    LocalAppStrings provides EnglishStrings,
                    LocalAppLanguage provides AppLanguage.ENGLISH
                ) {
                    HomeScreenContent(
                        featured = UiState.Loading,
                        trending = UiState.Success(emptyList()),
                        onOpenSearch = {},
                        onOpenDiscover = {},
                        onOpenSettings = {},
                        onOpenRepo = { _, _ -> },
                        onRetry = { retried = true },
                        onDownloadFeatured = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("trending_empty").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("home_refresh_button").performScrollTo().performClick()
        assertTrue(retried)
    }

    @Test
    @Config(application = GitDiveApplication::class)
    fun application_initializesCleanlyWithoutBlocking() {
        val app = ApplicationProvider.getApplicationContext<GitDiveApplication>()
        assertNotNull(app.container)
        assertNotNull(app.container.repository)
        assertNotNull(app.container.settings)
        assertNotNull(app.container.downloads)
    }

    @Test
    fun navigation_preventsDuplicatesAndReturnsHomeFromNestedScreens() {
        var controller: NavHostController? = null
        composeRule.setContent {
            val nav = rememberNavController()
            controller = nav
            NavHost(navController = nav, startDestination = Routes.HOME) {
                composable(Routes.HOME) {}
                composable(Routes.SEARCH) {}
                composable(Routes.SETTINGS) {}
                composable(Routes.DISCOVER) {}
                composable(Routes.REPO) {}
            }
        }
        composeRule.runOnIdle {
            val nav = requireNotNull(controller)
            // Rapid repeated taps on Search should not push duplicates
            nav.navigateSingle(Routes.SEARCH)
            nav.navigateSingle(Routes.SEARCH)
            nav.navigateSingle(Routes.SEARCH)
            assertEquals(Routes.SEARCH, nav.currentDestination?.route)
            assertEquals(true, nav.popBackStack())
            assertEquals(Routes.HOME, nav.currentDestination?.route)

            // Push nested Repo screen and Settings, verify navigateHome returns cleanly
            nav.navigateSingle(Routes.SEARCH)
            nav.navigateSingle(Routes.repo("TeamNewPipe", "NewPipe"))
            nav.navigateSingle(Routes.repo("TeamNewPipe", "NewPipe"))
            nav.navigateSingle(Routes.SETTINGS)
            assertEquals(Routes.SETTINGS, nav.currentDestination?.route)

            // Repeated navigateHome calls stay on HOME without crashing or duplicating
            nav.navigateHome()
            nav.navigateHome()
            assertEquals(Routes.HOME, nav.currentDestination?.route)
            assertEquals(false, nav.popBackStack())
        }
    }
}
