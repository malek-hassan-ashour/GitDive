package com.gitdive.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.gitdive.app.data.LibraryRepository
import com.gitdive.app.data.local.db.DownloadRecordEntity
import com.gitdive.app.data.local.db.DownloadStatusCode
import com.gitdive.app.data.local.db.GitDiveDatabase
import com.gitdive.app.data.model.ContentKind
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryDatabaseTest {

    private lateinit var db: GitDiveDatabase
    private lateinit var library: LibraryRepository

    private fun sampleCard(id: String = "owner/app", display: String = "Sample App") = RepoCard(
        id = id,
        owner = id.substringBefore('/'),
        repo = id.substringAfter('/'),
        display = display,
        fullName = id,
        description = "Test description",
        homepage = null,
        htmlUrl = "https://github.com/$id",
        stars = 1234,
        forks = 10,
        openIssues = 2,
        language = "Kotlin",
        license = "MIT",
        topics = listOf("android"),
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-12-27T00:00:00Z",
        pushedAt = "2026-12-27T00:00:00Z",
        avatar = "",
        defaultBranch = "main",
        archived = false,
        isFork = false,
        kind = ContentKind.APP,
        contentState = ContentState.READY,
        release = null,
        source = RepoSource.BOTH,
        fdroidPackage = "org.example.app"
    )

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, GitDiveDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        library = LibraryRepository(
            favoriteDao = db.favoriteDao(),
            collectionDao = db.collectionDao(),
            followDao = db.followDao(),
            searchHistoryDao = db.searchHistoryDao(),
            downloadRecordDao = db.downloadRecordDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun favoritesCollectionsFollowsHistoryAndDownloads_persistAndExportImport() = runTest {
        val card = sampleCard()
        assertTrue(library.toggleFavorite(card))
        assertTrue(library.favorites.first().any { it.id == card.id })

        val collection = library.createCollection("Daily Drivers")!!
        library.setFavoriteInCollection(collection.id, card, included = true)
        val cols = library.collections.first()
        assertEquals(1, cols.size)
        assertEquals(1, cols.first().favorites.size)

        assertTrue(library.toggleFollow(card))
        assertEquals(1, library.follows.first().size)

        library.addSearchQuery("NewPipe")
        assertEquals(listOf("NewPipe"), library.recentSearches.first())

        library.upsertDownload(
            DownloadRecordEntity(
                id = "dl-1",
                owner = "owner",
                repo = "app",
                assetName = "app.apk",
                size = 1024,
                contentType = "application/vnd.android.package-archive",
                url = "https://github.com/owner/app/releases/download/v1/app.apk",
                status = DownloadStatusCode.VERIFIED,
                verificationLog = "PASS: SHA-256 verified"
            )
        )
        assertEquals(DownloadStatusCode.VERIFIED, library.downloads.first().first().status)

        // Export JSON, wipe favorites/collections, and re-import
        val exported = library.exportLibraryJson()
        library.deleteCollection(collection.id)
        assertFalse(library.toggleFavorite(card))
        assertTrue(library.favorites.first().isEmpty())
        assertTrue(library.collections.first().isEmpty())

        val result = library.importLibraryJson(exported)
        assertEquals(1, result.favoritesImported)
        assertEquals(1, result.collectionsImported)
        assertEquals(1, result.membershipsImported)
        assertEquals(1, library.collections.first().first().favorites.size)

        library.clearSearchHistory()
        assertTrue(library.recentSearches.first().isEmpty())
    }
}
