package com.giangnam728828.museone.domain.model

data class ProviderId(val value: String) {
    init {
        require(value.isNotBlank()) { "ProviderId must not be blank" }
    }
}

data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val providerId: ProviderId? = null,
    val artworkUri: String? = null,
) {
    init {
        require(id.isNotBlank()) { "Track id must not be blank" }
        require(title.isNotBlank()) { "Track title must not be blank" }
        require(artist.isNotBlank()) { "Track artist must not be blank" }
        require(durationMs == null || durationMs >= 0) { "Track duration must be non-negative" }
    }
}

data class MusicArtist(
    val id: String,
    val name: String,
) {
    init {
        require(id.isNotBlank()) { "Artist id must not be blank" }
        require(name.isNotBlank()) { "Artist name must not be blank" }
    }
}

data class MusicAlbum(
    val id: String,
    val title: String,
    val artworkUri: String? = null,
) {
    init {
        require(id.isNotBlank()) { "Album id must not be blank" }
        require(title.isNotBlank()) { "Album title must not be blank" }
    }
}
