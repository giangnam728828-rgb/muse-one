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
}
