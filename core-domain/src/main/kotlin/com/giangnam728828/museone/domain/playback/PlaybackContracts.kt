package com.giangnam728828.museone.domain.playback

import com.giangnam728828.museone.domain.model.MusicTrack
import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.result.DomainResult

data class PlaybackRequest(
    val track: MusicTrack,
    val providerId: ProviderId,
    val startPositionMs: Long = 0L,
    val autoPlay: Boolean = true,
) {
    init {
        require(startPositionMs >= 0) { "Start position must be non-negative" }
    }
}

data class PlaybackCapability(
    val supportsSeek: Boolean = true,
    val supportsQueue: Boolean = true,
    val supportsBackgroundPlayback: Boolean = false,
    val supportsOfflinePlayback: Boolean = false,
)

enum class PlaybackStatus {
    IDLE,
    PREPARING,
    READY,
    PLAYING,
    PAUSED,
    ENDED,
    ERROR,
}

data class PlaybackSnapshot(
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val currentTrackId: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long? = null,
) {
    init {
        require(positionMs >= 0) { "Playback position must be non-negative" }
        require(durationMs == null || durationMs >= 0) { "Playback duration must be non-negative" }
    }
}

/**
 * 播放能力契约，由 core-player 实现；本阶段仅定义接口，不含真实播放逻辑。
 */
interface PlaybackController {
    val capability: PlaybackCapability
    val snapshot: PlaybackSnapshot

    suspend fun prepare(request: PlaybackRequest): DomainResult<Unit>

    suspend fun play()

    suspend fun pause()

    suspend fun seekTo(positionMs: Long)

    suspend fun release()
}
