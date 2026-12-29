package com.gitdive.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FavoriteEntity::class,
        CollectionEntity::class,
        CollectionFavoriteCrossRef::class,
        FollowEntity::class,
        SearchHistoryEntity::class,
        DownloadRecordEntity::class,
        CacheEntryEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class GitDiveDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun collectionDao(): CollectionDao
    abstract fun followDao(): FollowDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun downloadRecordDao(): DownloadRecordDao
    abstract fun hyperCacheDao(): HyperCacheDao

    companion object {
        const val DB_NAME = "gitdive.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hyper_cache` (
                        `cacheKey` TEXT NOT NULL,
                        `namespace` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `cachedAt` INTEGER NOT NULL,
                        `freshUntil` INTEGER NOT NULL,
                        `staleUntil` INTEGER NOT NULL,
                        `byteSize` INTEGER NOT NULL,
                        PRIMARY KEY(`cacheKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hyper_cache_namespace` ON `hyper_cache` (`namespace`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hyper_cache_staleUntil` ON `hyper_cache` (`staleUntil`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_addedAt` ON `favorites` (`addedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_follows_followedAt` ON `follows` (`followedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_searchedAt` ON `search_history` (`searchedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_download_records_startedAt` ON `download_records` (`startedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_download_records_status` ON `download_records` (`status`)")
            }
        }

        fun create(context: Context): GitDiveDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                GitDiveDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
