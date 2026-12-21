package com.giangnam728828.museone.coredata.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "favorite_tracks",
    foreignKeys = [
        ForeignKey(
            entity = LocalAudioFileEntity::class,
            parentColumns = ["audioId"],
            childColumns = ["audioId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(
            value = ["sourceType", "sourceNamespace", "sourceItemId"],
            unique = true,
            name = "index_favorite_tracks_source_identity",
        ),
        Index(
            value = ["favoritedAtEpochMs", "id"],
            name = "index_favorite_tracks_sort",
        ),
        Index(
            value = ["audioId"],
            name = "index_favorite_tracks_audio_id",
        ),
    ],
)
data class FavoriteTrackEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "sourceType")
    val sourceType: String,
    @ColumnInfo(name = "sourceNamespace")
    val sourceNamespace: String,
    @ColumnInfo(name = "sourceItemId")
    val sourceItemId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "album")
    val album: String?,
    @ColumnInfo(name = "durationMs")
    val durationMs: Long?,
    @ColumnInfo(name = "artworkUri")
    val artworkUri: String?,
    @ColumnInfo(name = "favoritedAtEpochMs")
    val favoritedAtEpochMs: Long,
    @ColumnInfo(name = "audioId")
    val audioId: String? = null,
)
