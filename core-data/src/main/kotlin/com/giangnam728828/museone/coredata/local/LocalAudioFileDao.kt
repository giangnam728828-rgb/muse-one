package com.giangnam728828.museone.coredata.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalAudioFileDao {

    @Query("SELECT * FROM local_audio_files WHERE audioId = :audioId LIMIT 1")
    suspend fun findByAudioId(audioId: String): LocalAudioFileEntity?

    @Query(
        """
        SELECT * FROM local_audio_files
        WHERE contentUri = :contentUri
        ORDER BY importedAtEpochMs DESC, audioId DESC
        LIMIT 1
        """,
    )
    suspend fun findByContentUri(contentUri: String): LocalAudioFileEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: LocalAudioFileEntity): Long

    @Query("DELETE FROM local_audio_files WHERE audioId = :audioId")
    suspend fun deleteByAudioId(audioId: String): Int

    @Query("SELECT * FROM local_audio_files ORDER BY importedAtEpochMs DESC, audioId DESC")
    fun observeAll(): Flow<List<LocalAudioFileEntity>>
}
