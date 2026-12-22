package com.giangnam728828.museone.coreplayer

import com.giangnam728828.museone.domain.playback.PlaybackStatus

/**
 * ENDED 后再次播放的策略（纯 Kotlin）。
 *
 * 播放器处于结束态时，直接 `play()` 可能残留 ENDED 展示；必须先回到默认播放位置（0ms），
 * 再开始播放并发布新的 PLAYING/PREPARING 快照。暂停恢复不受该策略影响。
 */
internal object PlaybackRecoveryPolicy {
    const val DEFAULT_REPLAY_POSITION_MS: Long = 0L

    fun shouldReplayFromStart(status: PlaybackStatus): Boolean = status == PlaybackStatus.ENDED

    fun replayPositionMs(): Long = DEFAULT_REPLAY_POSITION_MS
}
