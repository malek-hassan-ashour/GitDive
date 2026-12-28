package com.gitdive.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.gitdive.app.data.CategoryType
import com.gitdive.app.data.local.AccentPalette
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.local.AppSettings
import com.gitdive.app.data.local.ThemeMode
import com.gitdive.app.data.local.db.CollectionEntity
import com.gitdive.app.data.local.db.CollectionWithFavorites
import com.gitdive.app.data.local.db.DownloadRecordEntity
import com.gitdive.app.data.local.db.DownloadStatusCode
import com.gitdive.app.data.local.db.FavoriteEntity
import com.gitdive.app.data.local.db.FollowEntity
import com.gitdive.app.data.model.ApkAsset
import com.gitdive.app.data.model.ContentKind
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.DiscoverWindow
import com.gitdive.app.data.model.FDroidPackageInfo
import com.gitdive.app.data.model.ReleaseLite
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoDetail
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.ui.EnglishStrings
import com.gitdive.app.ui.LocalAppLanguage
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.UiState
import com.gitdive.app.ui.screens.discover.DiscoverFeedState
import com.gitdive.app.ui.screens.discover.DiscoverScreenContent
import com.gitdive.app.ui.screens.downloads.DownloadsScreenContent
import com.gitdive.app.ui.screens.home.HomeScreenContent
import com.gitdive.app.ui.screens.library.LibraryScreenContent
import com.gitdive.app.ui.screens.repo.RepoDetailScreenContent
import com.gitdive.app.ui.screens.search.SearchScreenContent
import com.gitdive.app.ui.screens.settings.SettingsScreenContent
import com.gitdive.app.ui.theme.GitDiveTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreensUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setEnglishContent(content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent {
            GitDiveTheme(mode = ThemeMode.LIGHT, accentPalette = AccentPalette.OCEAN) {
                CompositionLocalProvider(
                    LocalAppStrings provides EnglishStrings,
                    LocalAppLanguage provides AppLanguage.ENGLISH
                ) {
                    content()
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun sampleFDroidInfo() = FDroidPackageInfo(
        packageName = "org.schabi.newpipe",
        name = "NewPipe",
        summary = "Lightweight streaming frontend",
        versionName = "0.27.4",
        versionCode = 999,
        sizeBytes = 12_000_000,
        sha256 = "a".repeat(64),
        downloadUrl = "https://f-droid.org/repo/org.schabi.newpipe_999.apk",
        apkName = "org.schabi.newpipe_999.apk",
        license = "GPL-3.0",
        sourceCodeUrl = "https://github.com/TeamNewPipe/NewPipe",
        iconUrl = null,
        lastUpdatedIso = "2026-12-27T10:00:00Z"
    )

    private fun sampleCard(source: RepoSource = RepoSource.BOTH) = RepoCard(
        id = "TeamNewPipe/NewPipe",
        owner = "TeamNewPipe",
        repo = "NewPipe",
        display = "NewPipe",
        fullName = "TeamNewPipe/NewPipe",
        description = "Open-source streaming app",
        homepage = null,
        htmlUrl = "https://github.com/TeamNewPipe/NewPipe",
        stars = 30000,
        forks = 3000,
        openIssues = 500,
        language = "Java",
        license = "GPL-3.0",
        topics = listOf("android"),
        createdAt = "2020-01-01T00:00:00Z",
        updatedAt = "2026-12-27T10:00:00Z",
        pushedAt = "2026-12-27T10:00:00Z",
        avatar = "",
        defaultBranch = "dev",
        archived = false,
        isFork = false,
        kind = ContentKind.APP,
        contentState = ContentState.READY,
        release = ReleaseLite(
            tag = "v0.27.4",
            name = "0.27.4",
            publishedAt = "2026-12-27T09:00:00Z",
            prerelease = false,
            htmlUrl = "https://github.com/TeamNewPipe/NewPipe/releases/tag/v0.27.4",
            notes = null,
            apk = ApkAsset(1, "NewPipe.apk", 12_000_000, "https://github.com/TeamNewPipe/NewPipe/releases/download/v0.27.4/NewPipe.apk", 50000),
            assetsCount = 1
        ),
        source = source,
        fdroidPackage = "org.schabi.newpipe",
        fdroidInfo = sampleFDroidInfo()
    )

    @Test
    fun homeScreen_rendersHeroAndFeaturedAndTriggersDownload() {
        var downloadClicked = false
        setEnglishContent {
            HomeScreenContent(
                featured = UiState.Success(sampleCard()),
                trending = UiState.Success(listOf(sampleCard())),
                onOpenSearch = {},
                onOpenDiscover = {},
                onOpenSettings = {},
                onOpenRepo = { _, _ -> },
                onRetry = {},
                onDownloadFeatured = { downloadClicked = true }
            )
        }
        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Discover. Explore. Download.").assertIsDisplayed()
        composeRule.onNodeWithTag("featured_download_button").performScrollTo().performClick()
        assertTrue(downloadClicked)
    }

    @Test
    fun discoverScreen_showsFreshWindowsAndRateLimitedEmptyState() {
        setEnglishContent {
            DiscoverScreenContent(
                state = UiState.Success(
                    DiscoverFeedState(items = emptyList(), rateLimited = true, isFreshMode = true)
                ),
                selectedSlug = "android",
                type = CategoryType.APPS,
                selectedWindow = DiscoverWindow.TODAY,
                onSelectType = {},
                onSelectWindow = {},
                onSelectCategory = {},
                onRetry = {},
                onOpenRepo = { _, _ -> }
            )
        }
        composeRule.onNodeWithTag("discover_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("fresh_window_row").assertIsDisplayed()
        composeRule.onNodeWithText("Rate limit reached").assertIsDisplayed()
    }

    @Test
    fun searchScreen_showsMergedSourceBadges() {
        setEnglishContent {
            SearchScreenContent(
                query = "NewPipe",
                results = UiState.Success(listOf(sampleCard(RepoSource.BOTH))),
                appsOnly = true,
                recent = emptyList(),
                loadingMore = false,
                total = 1,
                onQueryChange = {},
                onScopeChange = {},
                onPickRecent = {},
                onClearRecent = {},
                onRetry = {},
                onLoadMore = {},
                onOpenRepo = { _, _ -> }
            )
        }
        composeRule.onNodeWithTag("search_screen").assertIsDisplayed()
        composeRule.onNodeWithText("GitHub + F-Droid").assertIsDisplayed()
    }

    @Test
    fun repoDetailScreen_showsFDroidCardAndDownloadAction() {
        var fdroidClicked = false
        setEnglishContent {
            RepoDetailScreenContent(
                owner = "TeamNewPipe",
                repo = "NewPipe",
                state = UiState.Success(
                    RepoDetail(
                        card = sampleCard(RepoSource.BOTH),
                        releases = emptyList(),
                        readme = null,
                        fdroidInfo = sampleFDroidInfo()
                    )
                ),
                isFavorite = false,
                isFollowing = false,
                collections = emptyList(),
                selectedCollectionIds = emptySet(),
                onBack = {},
                onRetry = {},
                onToggleFavorite = {},
                onToggleFollow = {},
                onToggleCollection = { _, _ -> },
                onCreateCollection = {},
                onDownloadAsset = { _, _, _, _, source, _, _ ->
                    if (source == "fdroid") fdroidClicked = true
                }
            )
        }
        composeRule.onNodeWithTag("repo_detail_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("fdroid_info_card").assertIsDisplayed()
        composeRule.onNodeWithTag("fdroid_download_button").performClick()
        assertTrue(fdroidClicked)
    }

    @Test
    fun downloadsScreen_showsVerifiedInstallButtonAndTogglesLog() {
        val verifiedRecord = DownloadRecordEntity(
            id = "dl-verified",
            owner = "TeamNewPipe",
            repo = "NewPipe",
            assetName = "NewPipe.apk",
            size = 12_000_000,
            contentType = "application/vnd.android.package-archive",
            url = "https://f-droid.org/repo/org.schabi.newpipe_999.apk",
            source = "fdroid",
            status = DownloadStatusCode.VERIFIED,
            actualSha256 = "a".repeat(64),
            verificationLog = "PASS: SHA-256 matches upstream digest"
        )
        setEnglishContent {
            DownloadsScreenContent(
                records = listOf(verifiedRecord),
                onPause = {},
                onResume = {},
                onInstall = {},
                onRemove = {}
            )
        }
        composeRule.onNodeWithTag("downloads_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("install_verified_button").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_verification_log").performClick()
        composeRule.onNodeWithTag("verification_log_text").assertIsDisplayed()
    }

    @Test
    fun libraryScreen_showsFavoritesCollectionsAndFollows() {
        val fav = FavoriteEntity(
            id = "TeamNewPipe/NewPipe",
            owner = "TeamNewPipe",
            repo = "NewPipe",
            display = "NewPipe",
            stars = 30000,
            state = "ready",
            source = "both"
        )
        val col = CollectionWithFavorites(
            collection = CollectionEntity(id = "c1", name = "Media Apps"),
            favorites = listOf(fav)
        )
        val follow = FollowEntity(
            id = "beemdevelopment/Aegis",
            owner = "beemdevelopment",
            repo = "Aegis",
            display = "Aegis",
            lastKnownTag = "v3.2"
        )
        setEnglishContent {
            LibraryScreenContent(
                favorites = listOf(fav),
                collections = listOf(col),
                follows = listOf(follow),
                onOpenDiscover = {},
                onOpenRepo = { _, _ -> },
                onCreateCollection = {},
                onDeleteCollection = {},
                onRemoveFromCollection = { _, _ -> },
                onUnfollow = {}
            )
        }
        composeRule.onNodeWithTag("library_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Media Apps (1)").assertIsDisplayed()
        composeRule.onNodeWithText("beemdevelopment/Aegis • v3.2").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_rendersAllSectionsAndTriggersLanguageChange() {
        var switchedToArabic = false
        setEnglishContent {
            SettingsScreenContent(
                settings = AppSettings(language = AppLanguage.ENGLISH, fontScalePercent = 100),
                tokenField = "",
                tokenInvalid = false,
                savedTick = false,
                cacheCount = 4,
                apiCalls = 7,
                cacheCleared = false,
                historyCleared = false,
                onBack = {},
                onThemeChange = {},
                onAccentChange = {},
                onFontScaleChange = {},
                onLanguageChange = { if (it == AppLanguage.ARABIC) switchedToArabic = true },
                onTokenChange = {},
                onSaveToken = {},
                onClearCache = {},
                onWifiOnlyChange = {},
                onVerifyChecksumsChange = {},
                onStorageChange = {},
                onClearHistory = {},
                onExportLibrary = {},
                onImportLibrary = {}
            )
        }
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_tab_appearance").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_tab_language").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_tab_network").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_tab_downloads").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_tab_data").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_tab_about").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_tab_language").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_arabic").performClick()
        assertTrue(switchedToArabic)
    }
}
