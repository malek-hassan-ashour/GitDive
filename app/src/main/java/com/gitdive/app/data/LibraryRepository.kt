package com.gitdive.app.data

import com.gitdive.app.data.local.SettingsStore
import com.gitdive.app.data.local.db.CollectionDao
import com.gitdive.app.data.local.db.CollectionEntity
import com.gitdive.app.data.local.db.CollectionFavoriteCrossRef
import com.gitdive.app.data.local.db.CollectionWithFavorites
import com.gitdive.app.data.local.db.DownloadRecordDao
import com.gitdive.app.data.local.db.DownloadRecordEntity
import com.gitdive.app.data.local.db.FavoriteDao
import com.gitdive.app.data.local.db.FavoriteEntity
import com.gitdive.app.data.local.db.FollowDao
import com.gitdive.app.data.local.db.FollowEntity
import com.gitdive.app.data.local.db.SearchHistoryDao
import com.gitdive.app.data.local.db.SearchHistoryEntity
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.RepoCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import com.gitdive.app.util.ObtainiumExporter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class LibraryExportPayload(
    val formatVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val favorites: List<FavoriteEntity> = emptyList(),
    val collections: List<CollectionEntity> = emptyList(),
    val memberships: List<CollectionFavoriteCrossRef> = emptyList()
)

data class LibraryImportResult(
    val favoritesImported: Int,
    val collectionsImported: Int,
    val membershipsImported: Int
)

class LibraryRepository(
    private val favoriteDao: FavoriteDao,
    private val collectionDao: CollectionDao,
    private val followDao: FollowDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val downloadRecordDao: DownloadRecordDao
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    val favorites: Flow<List<FavoriteEntity>> = favoriteDao.observeAll()
    val collections: Flow<List<CollectionWithFavorites>> = collectionDao.observeAllWithFavorites()
    val follows: Flow<List<FollowEntity>> = followDao.observeAll()
    val recentSearches: Flow<List<String>> =
        searchHistoryDao.observeRecent(limit = 20).map { list -> list.map { it.query } }
    val downloads: Flow<List<DownloadRecordEntity>> = downloadRecordDao.observeAll()

    fun observeIsFavorite(id: String): Flow<Boolean> = favoriteDao.observeIsFavorite(id)
    fun observeIsFollowing(id: String): Flow<Boolean> = followDao.observeIsFollowing(id)
    fun observeCollectionIdsForFavorite(favoriteId: String): Flow<List<String>> =
        collectionDao.observeCollectionIdsForFavorite(favoriteId)

    /** One-time idempotent migration from legacy DataStore favorites & search history into Room. */
    suspend fun migrateFromDataStoreIfNeeded(settingsStore: SettingsStore) {
        val legacy = settingsStore.readLegacyLibraryIfPending() ?: return
        val now = System.currentTimeMillis()
        if (legacy.favorites.isNotEmpty()) {
            val entities = legacy.favorites.mapIndexed { idx, fav ->
                FavoriteEntity(
                    id = fav.id,
                    owner = fav.owner,
                    repo = fav.repo,
                    display = fav.display,
                    description = fav.description,
                    avatar = fav.avatar,
                    stars = fav.stars,
                    language = fav.language,
                    state = fav.state,
                    source = if (fav.id.startsWith("fdroid:")) "fdroid" else "github",
                    packageName = fav.id.removePrefix("fdroid:").takeIf { fav.id.startsWith("fdroid:") },
                    addedAt = now + idx
                )
            }
            favoriteDao.upsertAll(entities)
        }
        if (legacy.recentSearches.isNotEmpty()) {
            val entries = legacy.recentSearches
                .map { it.trim() }
                .filter { it.length >= 2 }
                .mapIndexed { idx, q ->
                    SearchHistoryEntity(query = q, searchedAt = now + idx)
                }
            searchHistoryDao.upsertAll(entries)
        }
        settingsStore.markLegacyLibraryMigrated()
    }

    suspend fun toggleFavorite(card: RepoCard): Boolean {
        val existing = favoriteDao.getById(card.id)
        return if (existing != null) {
            favoriteDao.deleteById(card.id)
            false
        } else {
            favoriteDao.upsert(card.toFavoriteEntity())
            true
        }
    }

    suspend fun ensureFavorite(card: RepoCard) {
        if (favoriteDao.getById(card.id) == null) {
            favoriteDao.upsert(card.toFavoriteEntity())
        }
    }

    suspend fun removeFavorite(id: String) = favoriteDao.deleteById(id)

    suspend fun createCollection(name: String, description: String = ""): CollectionEntity? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val entity = CollectionEntity(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            description = description.trim()
        )
        collectionDao.upsertCollection(entity)
        return entity
    }

    suspend fun deleteCollection(id: String) = collectionDao.deleteCollectionById(id)

    suspend fun setFavoriteInCollection(collectionId: String, card: RepoCard, included: Boolean) {
        if (included) {
            ensureFavorite(card)
            collectionDao.addFavoriteToCollection(
                CollectionFavoriteCrossRef(collectionId = collectionId, favoriteId = card.id)
            )
        } else {
            collectionDao.removeFavoriteFromCollection(collectionId, card.id)
        }
    }

    suspend fun removeFavoriteFromCollection(collectionId: String, favoriteId: String) {
        collectionDao.removeFavoriteFromCollection(collectionId, favoriteId)
    }

    suspend fun toggleFollow(card: RepoCard): Boolean {
        val isFollowingNow = followDao.getAll().any { it.id == card.id }
        return if (isFollowingNow) {
            followDao.deleteById(card.id)
            false
        } else {
            followDao.upsert(
                FollowEntity(
                    id = card.id,
                    owner = card.owner,
                    repo = card.repo,
                    display = card.display,
                    avatar = card.avatar,
                    source = card.source.name.lowercase(),
                    packageName = card.fdroidPackage,
                    lastKnownTag = card.release?.tag ?: card.fdroidInfo?.versionName
                )
            )
            true
        }
    }

    suspend fun unfollow(id: String) = followDao.deleteById(id)

    suspend fun getAllFollows(): List<FollowEntity> = followDao.getAll()

    suspend fun followFromRef(
        owner: String,
        repo: String,
        display: String,
        source: String,
        packageName: String? = null
    ) {
        val id = when (source.lowercase()) {
            "fdroid" -> "fdroid:${packageName ?: repo}"
            "codeberg" -> "codeberg:$repo"
            else -> "$owner/$repo"
        }
        followDao.upsert(
            FollowEntity(
                id = id,
                owner = owner,
                repo = repo,
                display = display.ifBlank { repo },
                avatar = "",
                source = source.lowercase(),
                packageName = packageName
            )
        )
    }

    /** Building the export JSON walks every follow and favourite: keep it off the main thread. */
    suspend fun exportObtainiumJson(): String = withContext(Dispatchers.Default) {
        val entries = followDao.getAll().map { f ->
            ObtainiumExporter.fromRepoEntry(
                id = f.id,
                owner = f.owner,
                repo = f.repo,
                display = f.display,
                source = f.source,
                packageName = f.packageName
            )
        } + favoriteDao.getAll().map { fav ->
            ObtainiumExporter.fromRepoEntry(
                id = fav.id,
                owner = fav.owner,
                repo = fav.repo,
                display = fav.display,
                source = fav.source,
                packageName = fav.packageName
            )
        }
        ObtainiumExporter.exportToJson(entries.distinctBy { it.url.lowercase() })
    }

    suspend fun importObtainiumJson(rawJson: String): Int {
        val refs = withContext(Dispatchers.Default) { ObtainiumExporter.parseImportedJson(rawJson) }
        refs.forEach { ref ->
            followFromRef(
                owner = ref.owner,
                repo = ref.repo,
                display = ref.name,
                source = ref.source,
                packageName = if (ref.source == "fdroid") ref.repo else null
            )
        }
        return refs.size
    }

    suspend fun addSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        searchHistoryDao.upsert(SearchHistoryEntity(query = trimmed))
    }

    suspend fun deleteSearchQuery(query: String) = searchHistoryDao.deleteByQuery(query)

    suspend fun clearSearchHistory() = searchHistoryDao.clearAll()

    suspend fun upsertDownload(record: DownloadRecordEntity) = downloadRecordDao.upsert(record)
    suspend fun getDownload(id: String): DownloadRecordEntity? = downloadRecordDao.getById(id)
    suspend fun getAllDownloads(): List<DownloadRecordEntity> = downloadRecordDao.getAll()
    suspend fun deleteDownload(id: String) = downloadRecordDao.deleteById(id)
    suspend fun clearDownloads() = downloadRecordDao.clearAll()

    suspend fun exportLibraryJson(): String = withContext(Dispatchers.Default) {
        val payload = LibraryExportPayload(
            favorites = favoriteDao.getAll(),
            collections = collectionDao.getAll(),
            memberships = collectionDao.getAllCrossRefs()
        )
        json.encodeToString(payload)
    }

    suspend fun importLibraryJson(rawJson: String): LibraryImportResult {
        val payload = withContext(Dispatchers.Default) {
            json.decodeFromString<LibraryExportPayload>(rawJson)
        }
        val validFavIds = payload.favorites.map { it.id }.toSet()
        val validColIds = payload.collections.map { it.id }.toSet()

        if (payload.favorites.isNotEmpty()) {
            favoriteDao.upsertAll(payload.favorites)
        }
        if (payload.collections.isNotEmpty()) {
            collectionDao.upsertCollections(payload.collections)
        }

        val existingFavIds = favoriteDao.getAll().map { it.id }.toSet()
        val existingColIds = collectionDao.getAll().map { it.id }.toSet()
        val safeRefs = payload.memberships.filter {
            (it.favoriteId in validFavIds || it.favoriteId in existingFavIds) &&
                (it.collectionId in validColIds || it.collectionId in existingColIds)
        }
        if (safeRefs.isNotEmpty()) {
            collectionDao.addCrossRefs(safeRefs)
        }
        return LibraryImportResult(
            favoritesImported = payload.favorites.size,
            collectionsImported = payload.collections.size,
            membershipsImported = safeRefs.size
        )
    }

    private fun RepoCard.toFavoriteEntity(): FavoriteEntity = FavoriteEntity(
        id = id,
        owner = owner,
        repo = repo,
        display = display,
        description = description,
        avatar = avatar,
        stars = stars,
        language = language,
        state = contentState.name.lowercase(),
        source = source.name.lowercase(),
        packageName = fdroidPackage
    )
}
