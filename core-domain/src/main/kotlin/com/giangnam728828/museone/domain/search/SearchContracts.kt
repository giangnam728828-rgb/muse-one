package com.giangnam728828.museone.domain.search

import com.giangnam728828.museone.domain.model.MusicTrack
import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.result.DomainResult

data class MusicSearchQuery(
    val text: String,
    val providerId: ProviderId? = null,
    val page: Int = 0,
    val pageSize: Int = DEFAULT_PAGE_SIZE,
) {
    init {
        require(text.isNotBlank()) { "Search text must not be blank" }
        require(page >= 0) { "Page must be non-negative" }
        require(pageSize in 1..MAX_PAGE_SIZE) { "Page size must be between 1 and $MAX_PAGE_SIZE" }
    }

    val normalizedText: String
        get() = text.trim()

    companion object {
        const val DEFAULT_PAGE_SIZE = 20
        const val MAX_PAGE_SIZE = 100
    }
}

data class MusicSearchPage(
    val tracks: List<MusicTrack>,
    val page: Int,
    val pageSize: Int = MusicSearchQuery.DEFAULT_PAGE_SIZE,
    val hasMore: Boolean = false,
    val providerId: ProviderId? = null,
) {
    init {
        require(page >= 0) { "Page must be non-negative" }
        require(pageSize in 1..MusicSearchQuery.MAX_PAGE_SIZE) {
            "Page size must be between 1 and ${MusicSearchQuery.MAX_PAGE_SIZE}"
        }
    }
}

/**
 * 音乐搜索领域接口，由数据层 / Broker 实现，UI 只依赖此契约。
 */
interface MusicSearchGateway {
    suspend fun search(query: MusicSearchQuery): DomainResult<MusicSearchPage>
}
