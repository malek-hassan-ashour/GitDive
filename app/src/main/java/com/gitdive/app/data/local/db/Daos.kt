package com.gitdive.app.data.local.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    suspend fun getAll(): List<FavoriteEntity>

    @Query("SELECT * FROM favorites WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): FavoriteEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE id = :id)")
    fun observeIsFavorite(id: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CollectionDao {
    @Transaction
    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    fun observeAllWithFavorites(): Flow<List<CollectionWithFavorites>>

    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    suspend fun getAll(): List<CollectionEntity>

    @Query("SELECT * FROM collection_favorites")
    suspend fun getAllCrossRefs(): List<CollectionFavoriteCrossRef>

    @Query("SELECT collectionId FROM collection_favorites WHERE favoriteId = :favoriteId")
    fun observeCollectionIdsForFavorite(favoriteId: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollection(collection: CollectionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollections(collections: List<CollectionEntity>)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteCollectionById(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFavoriteToCollection(ref: CollectionFavoriteCrossRef)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addCrossRefs(refs: List<CollectionFavoriteCrossRef>)

    @Query("DELETE FROM collection_favorites WHERE collectionId = :collectionId AND favoriteId = :favoriteId")
    suspend fun removeFavoriteFromCollection(collectionId: String, favoriteId: String)
}

@Dao
interface FollowDao {
    @Query("SELECT * FROM follows ORDER BY followedAt DESC")
    fun observeAll(): Flow<List<FollowEntity>>

    @Query("SELECT * FROM follows ORDER BY followedAt DESC")
    suspend fun getAll(): List<FollowEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM follows WHERE id = :id)")
    fun observeIsFollowing(id: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: FollowEntity)

    @Query("DELETE FROM follows WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 20): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC")
    suspend fun getAll(): List<SearchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<SearchHistoryEntity>)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteByQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface DownloadRecordDao {
    @Query("SELECT * FROM download_records ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<DownloadRecordEntity>>

    @Query("SELECT * FROM download_records ORDER BY startedAt DESC")
    suspend fun getAll(): List<DownloadRecordEntity>

    @Query("SELECT * FROM download_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadRecordEntity?

    @Query("SELECT * FROM download_records WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<DownloadRecordEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DownloadRecordEntity)

    @Query(
        """
        UPDATE download_records
        SET status = :status,
            bytesDownloaded = :bytesDownloaded,
            totalBytes = :totalBytes,
            finalUrl = COALESCE(:finalUrl, finalUrl),
            actualSha256 = COALESCE(:actualSha256, actualSha256),
            actualPackageId = COALESCE(:actualPackageId, actualPackageId),
            signingCertSha256 = COALESCE(:signingCertSha256, signingCertSha256),
            localFilePath = COALESCE(:localFilePath, localFilePath),
            verificationLog = :verificationLog,
            errorMessage = :errorMessage,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateState(
        id: String,
        status: String,
        bytesDownloaded: Long,
        totalBytes: Long,
        finalUrl: String? = null,
        actualSha256: String? = null,
        actualPackageId: String? = null,
        signingCertSha256: String? = null,
        localFilePath: String? = null,
        verificationLog: String,
        errorMessage: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM download_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM download_records")
    suspend fun clearAll()
}

@Dao
interface HyperCacheDao {
    @Query("SELECT * FROM hyper_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun get(key: String): CacheEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: CacheEntryEntity)

    @Query("DELETE FROM hyper_cache WHERE cacheKey = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM hyper_cache WHERE staleUntil <= :nowMs")
    suspend fun deleteExpired(nowMs: Long)

    @Query("DELETE FROM hyper_cache WHERE namespace = :namespace")
    suspend fun deleteNamespace(namespace: String)

    @Query("DELETE FROM hyper_cache")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM hyper_cache")
    suspend fun count(): Int

    @Query("SELECT COALESCE(SUM(byteSize), 0) FROM hyper_cache")
    suspend fun totalBytes(): Long

    @Query(
        """
        DELETE FROM hyper_cache
        WHERE cacheKey IN (
            SELECT cacheKey FROM hyper_cache
            ORDER BY cachedAt ASC
            LIMIT :limit
        )
        """
    )
    suspend fun evictOldest(limit: Int)
}
