package com.giangnam728828.museone.coredata.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {

    @Query(
        """
        SELECT * FROM favorite_tracks
        WHERE sourceType = :sourceType
          AND sourceNamespace = :sourceNamespace
          AND sourceItemId = :sourceItemId
        LIMIT 1
        """,
    )
    suspend fun findBySource(
        sourceType: String,
        sourceNamespace: String,
        sourceItemId: String,
    ): FavoriteTrackEntity?

    @Query("SELECT * FROM favorite_tracks WHERE id = :favoriteId LIMIT 1")
    suspend fun findById(favoriteId: Long): FavoriteTrackEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: FavoriteTrackEntity): Long

    @Query("DELETE FROM favorite_tracks WHERE id = :favoriteId")
    suspend fun deleteById(favoriteId: Long): Int

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM favorite_tracks
            WHERE sourceType = :sourceType
              AND sourceNamespace = :sourceNamespace
              AND sourceItemId = :sourceItemId
        )
        """,
    )
    suspend fun existsBySource(
        sourceType: String,
        sourceNamespace: String,
        sourceItemId: String,
    ): Boolean

    @Query("SELECT * FROM favorite_tracks ORDER BY favoritedAtEpochMs DESC, id DESC")
    fun observeAll(): Flow<List<FavoriteTrackEntity>>
}
