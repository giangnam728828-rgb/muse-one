package com.giangnam728828.museone.domain.playback

import com.giangnam728828.museone.domain.model.MusicTrack
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.flow.Flow

/**
 * 播放请求：保留曲目元数据，并通过 [PlaybackSource] 明确表达播放身份
 * （[PlaybackSource.Provider] 平台曲目或 [PlaybackSource.LocalAudio] 本地音频文件）。
 * 本地音频请求不要求 ProviderId，也不得用虚构 ProviderId 表达本地来源。
 */
data class PlaybackRequest(
    val track: MusicTrack,
    val source: PlaybackSource,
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

/**
 * 统一播放状态快照。
 *
 * 所有播放状态（播放器内部或通过 [PlaybackController.observeSnapshot] 发布的状态）
 * 都必须通过该模型表达，并满足其构造校验规则（位置/时长不可为负）。
 */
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
 *
 * - [snapshot]：读取当前播放状态快照（一次性读取）。
 * - [observeSnapshot]：持续观察播放状态变化（响应式订阅）。
 *
 * 领域层只定义契约，不绑定 StateFlow、SharedFlow、Android 生命周期或 Media3；
 * 不承诺后台播放、跨进程同步、精确播放进度刷新频率或播放器恢复能力。
 */
interface PlaybackController {
    val capability: PlaybackCapability
    val snapshot: PlaybackSnapshot

    /**
     * 响应式观察播放状态快照。
     *
     * 观察者订阅后应能获得当前播放状态，并在后续状态发生变化时收到新快照；
     * 取消 Flow 收集后，具体实现应停止该观察者的订阅。
     * 具体实现不得让状态观察依赖 UI 生命周期才能正常工作，
     * 且发出的每个快照必须符合 [PlaybackSnapshot] 自身的数据校验规则。
     */
    fun observeSnapshot(): Flow<PlaybackSnapshot>

    suspend fun prepare(request: PlaybackRequest): DomainResult<Unit>

    suspend fun play()

    suspend fun pause()

    suspend fun seekTo(positionMs: Long)

    suspend fun release()
}
