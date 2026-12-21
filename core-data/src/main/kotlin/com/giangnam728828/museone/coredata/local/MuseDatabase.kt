package com.giangnam728828.museone.coredata.local

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * MUSE ONE 本地数据库（当前 version = 2，Schema 导出至 core-data/schemas/）。
 *
 * v1 → v2 为加性迁移（autoMigrations = [AutoMigration(from = 1, to = 2)]）：
 * 新增 `local_audio_files` 表，`favorite_tracks` 新增可空 `audioId` 外键列（ON DELETE SET NULL）与索引。
 * 明确不配置任何破坏性迁移策略，后续版本升级通过可测试的 Migration 完成。
 */
@Database(
    entities = [FavoriteTrackEntity::class, LocalAudioFileEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class MuseDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao

    abstract fun localAudioFileDao(): LocalAudioFileDao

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
