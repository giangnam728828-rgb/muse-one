package com.giangnam728828.museone.coredata.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * MUSE ONE 本地数据库（当前 version = 1，Schema 导出至 core-data/schemas/）。
 * 明确不配置任何破坏性迁移策略，后续升级通过可测试的 Migration 完成。
 */
@Database(
    entities = [FavoriteTrackEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class MuseDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao

    companion object {
        private const val DATABASE_NAME = "muse_one.db"

        @Volatile
        private var instance: MuseDatabase? = null

        fun getInstance(context: Context): MuseDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MuseDatabase::class.java,
                    DATABASE_NAME,
                ).build().also { instance = it }
            }
        }
    }
}
