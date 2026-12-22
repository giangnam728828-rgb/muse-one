package com.giangnam728828.museone.di

import com.giangnam728828.museone.domain.playback.LocalAudioPlaybackResourceReleaser

/**
 * 当前阶段的安全占位实现：core-player 尚未接入真实播放器，因此没有任何正在准备或播放的本地音频，
 * 按契约幂等返回成功且不触碰任何资源。后续 Media3 播放主体继承
 * [LocalAudioPlaybackResourceReleaser] 实现底层原语后，由 [AppContainer] 替换注入真实实现
 * （仍与导入/移除/播放准备共享同一协调器边界）。
 */
internal object NoOpLocalAudioPlaybackResourceReleaser : LocalAudioPlaybackResourceReleaser() {
    override suspend fun currentLocalAudioId(): String? = null

    override suspend fun stopAndClearCurrentLocalAudio() = Unit
}
