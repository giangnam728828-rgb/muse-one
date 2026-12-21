package com.giangnam728828.museone.coredata.local

import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.model.ProviderId

internal data class FavoriteSourceIdentity(
    val sourceType: String,
    val sourceNamespace: String,
    val sourceItemId: String,
)

/**
 * Room Entity 与领域模型之间的集中映射，防止数据库结构泄漏到 Domain。
 */
internal object FavoriteTrackMapper {
    const val SOURCE_TYPE_PROVIDER = "PROVIDER"
    const val SOURCE_TYPE_LOCAL = "LOCAL"
    const val LOCAL_NAMESPACE = "local"

    fun identityOf(source: FavoriteSource): FavoriteSourceIdentity = when (source) {
        is FavoriteSource.Provider -> FavoriteSourceIdentity(
            sourceType = SOURCE_TYPE_PROVIDER,
            sourceNamespace = source.providerId.value,
            sourceItemId = source.providerTrackId,
        )

        is FavoriteSource.Local -> FavoriteSourceIdentity(
            sourceType = SOURCE_TYPE_LOCAL,
            sourceNamespace = LOCAL_NAMESPACE,
            sourceItemId = source.localEntryId,
        )
    }

    fun toEntity(draft: FavoriteTrackDraft, favoritedAtEpochMs: Long): FavoriteTrackEntity {
        val identity = identityOf(draft.source)
        return FavoriteTrackEntity(
            id = 0L,
            sourceType = identity.sourceType,
            sourceNamespace = identity.sourceNamespace,
            sourceItemId = identity.sourceItemId,
            title = draft.title,
            artist = draft.artist,
            album = draft.album,
            durationMs = draft.durationMs,
            artworkUri = draft.artworkUri,
            favoritedAtEpochMs = favoritedAtEpochMs,
            audioId = draft.localAudioId,
        )
    }

    fun toDomain(entity: FavoriteTrackEntity): FavoriteTrack {
        val source = when (entity.sourceType) {
            SOURCE_TYPE_PROVIDER -> FavoriteSource.Provider(
                providerId = ProviderId(entity.sourceNamespace),
                providerTrackId = entity.sourceItemId,
            )

            SOURCE_TYPE_LOCAL -> {
                require(entity.sourceNamespace == LOCAL_NAMESPACE) {
                    "Invalid local favorite namespace"
                }
                FavoriteSource.Local(localEntryId = entity.sourceItemId)
            }

            else -> throw IllegalArgumentException("Unsupported favorite source type")
        }

        return FavoriteTrack(
            favoriteId = entity.id,
            source = source,
            title = entity.title,
            artist = entity.artist,
            album = entity.album,
            durationMs = entity.durationMs,
            artworkUri = entity.artworkUri,
            favoritedAtEpochMs = entity.favoritedAtEpochMs,
            localAudioId = entity.audioId,
        )
    }
}
