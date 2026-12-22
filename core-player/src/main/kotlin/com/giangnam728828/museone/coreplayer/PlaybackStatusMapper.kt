package com.giangnam728828.museone.coreplayer

import com.giangnam728828.museone.domain.playback.PlaybackStatus

/** 与 Media3 播放器状态解耦的纯 Kotlin 状态种类，便于 JVM 单元测试映射规则。 */
internal enum class PlayerStateKind {
    NO_MEDIA,
    BUFFERING,
    READY,
    ENDED,
    ERROR,
}

/**
 * Media3 播放状态 → 领域 [PlaybackStatus] 的映射规则。
 * READY 且未播放时：尚未开始过播放为 READY，曾经播放过为 PAUSED。
 */
internal object PlaybackStatusMapper {
    fun map(
        kind: PlayerStateKind,
        hasStartedPlayback: Boolean,
        isPlaying: Boolean,
    ): PlaybackStatus = when (kind) {
        PlayerStateKind.NO_MEDIA -> PlaybackStatus.IDLE
        PlayerStateKind.BUFFERING -> PlaybackStatus.PREPARING
        PlayerStateKind.READY -> when {
            isPlaying -> PlaybackStatus.PLAYING
            hasStartedPlayback -> PlaybackStatus.PAUSED
            else -> PlaybackStatus.READY
        }
        PlayerStateKind.ENDED -> PlaybackStatus.ENDED
        PlayerStateKind.ERROR -> PlaybackStatus.ERROR
    }
}
