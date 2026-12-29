package com.gitdive.app.data.local.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import kotlinx.serialization.Serializable

object DownloadStatusCode {
    const val QUEUED = "QUEUED"
    const val RUNNING = "RUNNING"
    const val PAUSED = "PAUSED"
    const val VERIFYING = "VERIFYING"
    const val VERIFIED = "VERIFIED"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"
}

@Serializable
@Entity(
    tableName = "favorites",
    indices = [Index(value = ["addedAt"])]
)
data class FavoriteEntity(
    @PrimaryKey val id: String,          // "owner/repo" or "fdroid:<packageName>"
    val owner: String,
    val repo: String,
    val display: String,
    val description: String = "",
    val avatar: String = "",
    val stars: Int = 0,
    val language: String? = null,
    val state: String = "unknown",
    val source: String = "github",       // "github" | "fdroid" | "both"
    val packageName: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "collection_favorites",
    primaryKeys = ["collectionId", "favoriteId"],
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FavoriteEntity::class,
            parentColumns = ["id"],
            childColumns = ["favoriteId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["collectionId"]),
        Index(value = ["favoriteId"])
    ]
)
data class CollectionFavoriteCrossRef(
    val collectionId: String,
    val favoriteId: String,
    val addedAt: Long = System.currentTimeMillis()
)

data class CollectionWithFavorites(
    @Embedded val collection: CollectionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = CollectionFavoriteCrossRef::class,
            parentColumn = "collectionId",
            entityColumn = "favoriteId"
        )
    )
    val favorites: List<FavoriteEntity>
)

@Serializable
@Entity(
    tableName = "follows",
    indices = [Index(value = ["followedAt"])]
)
data class FollowEntity(
    @PrimaryKey val id: String,          // "owner/repo" or "fdroid:<packageName>"
    val owner: String,
    val repo: String,
    val display: String,
    val avatar: String = "",
    val source: String = "github",       // "github" | "fdroid" | "both"
    val packageName: String? = null,
    val lastKnownTag: String? = null,
    val lastCheckedAt: Long = 0L,
    val followedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "search_history",
    indices = [Index(value = ["searchedAt"])]
)
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "download_records",
    indices = [
        Index(value = ["startedAt"]),
        Index(value = ["status"])
    ]
)
data class DownloadRecordEntity(
    @PrimaryKey val id: String,
    val owner: String,
    val repo: String,
    val assetName: String,
    val size: Long,
    val contentType: String,
    val url: String,
    val finalUrl: String? = null,
    val source: String = "github",
    val expectedSha256: String? = null,
    val actualSha256: String? = null,
    val expectedPackageId: String? = null,
    val actualPackageId: String? = null,
    val signingCertSha256: String? = null,
    val status: String = DownloadStatusCode.QUEUED,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = size,
    val localFilePath: String? = null,
    val verificationLog: String = "",
    val errorMessage: String? = null,
    val workId: String? = null,
    val startedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "hyper_cache",
    indices = [
        Index(value = ["namespace"]),
        Index(value = ["staleUntil"])
    ]
)
data class CacheEntryEntity(
    @PrimaryKey val cacheKey: String,
    val namespace: String,
    val payloadJson: String,
    val cachedAt: Long,
    val freshUntil: Long,
    val staleUntil: Long,
    val byteSize: Int
)
