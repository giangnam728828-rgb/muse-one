package com.giangnam728828.museone.domain.favorite

import com.giangnam728828.museone.domain.model.ProviderId

/**
 * 收藏来源身份。Provider 与 Local 明确区分，所有身份字段非空，
 * 避免使用 nullable 字段组合造成跨来源唯一性漏洞。
 */
sealed interface FavoriteSource {
    data class Provider(
        val providerId: ProviderId,
        val providerTrackId: String,
    ) : FavoriteSource {
        init {
            require(providerTrackId.isNotBlank()) { "Provider track id must not be blank" }
        }
    }

    data class Local(
        val localEntryId: String,
    ) : FavoriteSource {
        init {
            require(localEntryId.isNotBlank()) { "Local entry id must not be blank" }
        }
    }
}

/**
 * 待保存的收藏记录：不包含数据库生成的主键与收藏时间。
 */
data class FavoriteTrackDraft(
    val source: FavoriteSource,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val artworkUri: String? = null,
) {
    init {
        require(title.isNotBlank()) { "Favorite title must not be blank" }
        require(artist.isNotBlank()) { "Favorite artist must not be blank" }
        require(album == null || album.isNotBlank()) { "Favorite album must not be blank when provided" }
        require(durationMs == null || durationMs >= 0) { "Favorite duration must be non-negative" }
        require(artworkUri == null || artworkUri.isNotBlank()) {
            "Favorite artwork URI must not be blank when provided"
        }
    }
}

/**
 * 已持久化的收藏记录（歌曲元数据首次收藏时的快照）。
 */
data class FavoriteTrack(
    val favoriteId: Long,
    val source: FavoriteSource,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val artworkUri: String? = null,
    val favoritedAtEpochMs: Long,
) {
    init {
        require(favoriteId > 0) { "favoriteId must be positive" }
        require(title.isNotBlank()) { "Favorite title must not be blank" }
        require(artist.isNotBlank()) { "Favorite artist must not be blank" }
        require(album == null || album.isNotBlank()) { "Favorite album must not be blank when provided" }
        require(durationMs == null || durationMs >= 0) { "Favorite duration must be non-negative" }
        require(artworkUri == null || artworkUri.isNotBlank()) {
            "Favorite artwork URI must not be blank when provided"
        }
        require(favoritedAtEpochMs >= 0) { "Favorite timestamp must be non-negative" }
    }
}
