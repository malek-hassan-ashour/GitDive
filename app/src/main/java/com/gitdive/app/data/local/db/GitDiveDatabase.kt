package com.gitdive.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FavoriteEntity::class,
        CollectionEntity::class,
        CollectionFavoriteCrossRef::class,
        FollowEntity::class,
        SearchHistoryEntity::class,
        DownloadRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class GitDiveDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun collectionDao(): CollectionDao
    abstract fun followDao(): FollowDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun downloadRecordDao(): DownloadRecordDao

    companion object {
        const val DB_NAME = "gitdive.db"

        fun create(context: Context): GitDiveDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                GitDiveDatabase::class.java,
                DB_NAME
            ).build()
    }
}
