package com.giangnam728828.museone.domain.broker

import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.playback.PlaybackRequest
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import com.giangnam728828.museone.domain.search.MusicSearchPage
import com.giangnam728828.museone.domain.search.MusicSearchQuery

/**
 * Music Broker 领域接口：聚合平台适配、仓库与播放能力的基础契约。
 * 本阶段只定义结构，不接入任何真实音乐平台。
 */
interface MusicBroker {
    suspend fun search(query: MusicSearchQuery): DomainResult<MusicSearchPage>

    suspend fun preparePlayback(trackId: String, providerId: ProviderId): DomainResult<PlaybackRequest>
}

class SearchMusicUseCase(
    private val broker: MusicBroker,
) {
    suspend operator fun invoke(query: MusicSearchQuery): DomainResult<MusicSearchPage> {
        return broker.search(query)
    }
}

class PreparePlaybackUseCase(
    private val broker: MusicBroker,
) {
    suspend operator fun invoke(trackId: String, providerId: ProviderId): DomainResult<PlaybackRequest> {
        if (trackId.isBlank()) {
            return DomainResult.Failure(DomainError.InvalidInput("trackId must not be blank"))
        }
        return broker.preparePlayback(trackId.trim(), providerId)
    }
}
