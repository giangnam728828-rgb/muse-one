package com.giangnam728828.museone.coreplayer

import com.giangnam728828.museone.domain.playback.PlaybackStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class PlaybackRecoveryPolicyTest {

    @Test
    fun errorRetention_keepsIdentityUntilExplicitCleanup() {
        val retention = PlaybackErrorRetention()
        retention.onRuntimeError("audio-1")

        assertTrue(retention.hasPendingError)
        assertEquals("audio-1", retention.retainedLocalAudioId())
        assertTrue(retention.matches("audio-1"))
        assertFalse(retention.matches("audio-2"))

        retention.onCleared()
        assertFalse(retention.hasPendingError)
        assertNull(retention.retainedLocalAudioId())
        assertFalse(retention.matches("audio-1"))
    }

    @Test
    fun errorRetention_prepareFailureDoesNotRetainOldIdentity() {
        val retention = PlaybackErrorRetention()
        retention.onRuntimeError("audio-old")
        retention.onPrepareFailure()

        assertTrue(retention.hasPendingError)
        assertNull(retention.retainedLocalAudioId())
        assertFalse(retention.matches("audio-old"))
    }

    @Test
    fun errorRetention_newPreparationAndStopClearPendingError() {
        val retention = PlaybackErrorRetention()
        retention.onRuntimeError("audio-old")

        retention.onNewPreparation()
        assertFalse(retention.hasPendingError)
        assertFalse(retention.matches("audio-old"))

        retention.onRuntimeError("audio-other")
        retention.onCleared()
        assertFalse(retention.hasPendingError)
        assertFalse(retention.matches("audio-other"))
    }

    @Test
    fun replayPolicy_resetsOnlyEndedStateToDefaultPosition() {
        assertTrue(PlaybackRecoveryPolicy.shouldReplayFromStart(PlaybackStatus.ENDED))
        assertFalse(PlaybackRecoveryPolicy.shouldReplayFromStart(PlaybackStatus.PAUSED))
        assertFalse(PlaybackRecoveryPolicy.shouldReplayFromStart(PlaybackStatus.ERROR))
        assertFalse(PlaybackRecoveryPolicy.shouldReplayFromStart(PlaybackStatus.PLAYING))
        assertEquals(0L, PlaybackRecoveryPolicy.replayPositionMs())
    }
}
