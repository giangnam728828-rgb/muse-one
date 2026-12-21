package com.giangnam728828.museone.coredata.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "local_audio_files",
    indices = [
        Index(
            value = ["importedAtEpochMs", "audioId"],
            name = "index_local_audio_files_sort",
        ),
    ],
)
data class LocalAudioFileEntity(
    @PrimaryKey
    @ColumnInfo(name = "audioId")
    val audioId: String,
    @ColumnInfo(name = "contentUri")
    val contentUri: String,
    @ColumnInfo(name = "displayName")
    val displayName: String,
    @ColumnInfo(name = "mimeType")
    val mimeType: String?,
    @ColumnInfo(name = "durationMs")
    val durationMs: Long?,
    @ColumnInfo(name = "titleFallback")
    val titleFallback: String,
    @ColumnInfo(name = "importedAtEpochMs")
    val importedAtEpochMs: Long,
)
