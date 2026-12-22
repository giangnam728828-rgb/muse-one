package com.giangnam728828.museone.coreplayer

import com.giangnam728828.museone.domain.playback.PlaybackStatus
import org.junit.Assert.assertEquals
import org.junit.Test

internal class PlaybackStatusMapperTest {

    @Test
    fun mapper_coversAllMedia3StateMappings() {
        assertEquals(
            PlaybackStatus.IDLE,
            PlaybackStatusMapper.map(PlayerStateKind.NO_MEDIA, hasStartedPlayback = false, isPlaying = false),
        )
        assertEquals(
            PlaybackStatus.PREPARING,
            PlaybackStatusMapper.map(PlayerStateKind.BUFFERING, hasStartedPlayback = true, isPlaying = false),
        )
        assertEquals(
            PlaybackStatus.READY,
            PlaybackStatusMapper.map(PlayerStateKind.READY, hasStartedPlayback = false, isPlaying = false),
        )
        assertEquals(
            PlaybackStatus.PLAYING,
            PlaybackStatusMapper.map(PlayerStateKind.READY, hasStartedPlayback = true, isPlaying = true),
        )
        assertEquals(
            PlaybackStatus.PAUSED,
            PlaybackStatusMapper.map(PlayerStateKind.READY, hasStartedPlayback = true, isPlaying = false),
        )
        assertEquals(
            PlaybackStatus.ENDED,
            PlaybackStatusMapper.map(PlayerStateKind.ENDED, hasStartedPlayback = true, isPlaying = false),
        )
        assertEquals(
            PlaybackStatus.ERROR,
            PlaybackStatusMapper.map(PlayerStateKind.ERROR, hasStartedPlayback = true, isPlaying = false),
        )
    }

    @Test
    fun replayMapping_followsActualPlayerStateInsteadOfForcingPlaying() {
        // ENDED 后发出 play，但播放器仍在缓冲：不得提前伪造 PLAYING。
        assertEquals(
            PlaybackStatus.PREPARING,
            PlaybackStatusMapper.map(
                kind = PlayerStateKind.BUFFERING,
                hasStartedPlayback = false,
                isPlaying = false,
            ),
        )
        // 播放器已真正开始输出：发布 PLAYING。
        assertEquals(
            PlaybackStatus.PLAYING,
            PlaybackStatusMapper.map(
                kind = PlayerStateKind.READY,
                hasStartedPlayback = true,
                isPlaying = true,
            ),
        )
        // READY 但尚未真正输出：保持 READY，不伪造 PLAYING。
        assertEquals(
            PlaybackStatus.READY,
            PlaybackStatusMapper.map(
                kind = PlayerStateKind.READY,
                hasStartedPlayback = false,
                isPlaying = false,
            ),
        )
    }
}
