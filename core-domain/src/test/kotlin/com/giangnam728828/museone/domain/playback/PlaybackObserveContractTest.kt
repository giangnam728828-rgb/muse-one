package com.giangnam728828.museone.domain.playback

import com.giangnam728828.museone.domain.model.MusicTrack
import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackObserveContractTest {

    @Test
    fun playbackControllerContract_declaresObserveSnapshotReturningFlow() {
        val method = PlaybackController::class.java.getMethod("observeSnapshot")
        assertEquals(Flow::class.java, method.returnType)

        val controller: PlaybackController = FakePlaybackController()
        assertTrue(controller.snapshot == PlaybackSnapshot())
    }

    @Test
    fun observeSnapshot_providesInitialSnapshot() = runBlocking {
        val initial = PlaybackSnapshot(
            status = PlaybackStatus.READY,
            currentTrackId = "track-001",
            positionMs = 12_000L,
            durationMs = 180_000L,
        )
        val controller = FakePlaybackController(initialSnapshot = initial)

        assertEquals(initial, controller.snapshot)
        assertEquals(initial, controller.observeSnapshot().first())
    }

    @Test
    fun observeSnapshot_canExpressAllPlaybackStatusSnapshotsThroughFlow() = runBlocking {
        val snapshots = PlaybackStatus.entries.mapIndexed { index, status ->
            PlaybackSnapshot(
                status = status,
                currentTrackId = if (index == 0) null else "track-00$index",
                positionMs = index * 1_000L,
                durationMs = 180_000L,
            )
        }
        val controller = FakePlaybackController(
            initialSnapshot = snapshots.first(),
            snapshotFlow = flowOf(*snapshots.toTypedArray()),
        )

        assertEquals(snapshots, controller.observeSnapshot().toList())
    }

    @Test
    fun observeSnapshot_emitsUpdatedSnapshotAfterStateChange() = runBlocking {
        val controller = FakePlaybackController()
        val state = MutableStateFlow(PlaybackSnapshot(status = PlaybackStatus.IDLE))
        val observedController = FakePlaybackController(
            initialSnapshot = state.value,
            snapshotFlow = state,
        )

        assertEquals(PlaybackStatus.IDLE, observedController.observeSnapshot().first().status)

        state.value = PlaybackSnapshot(
            status = PlaybackStatus.PLAYING,
            currentTrackId = "track-001",
            positionMs = 500L,
        )

        assertEquals(PlaybackStatus.PLAYING, observedController.observeSnapshot().first().status)
        assertEquals(PlaybackStatus.IDLE, controller.snapshot.status)
    }

    @Test
    fun existingSnapshotAndPlaybackRequestAndControls_remainCompatible() = runBlocking {
        val track = MusicTrack(
            id = "track-001",
            title = "Frost Glass",
            artist = "MUSE",
        )
        val request = PlaybackRequest(
            track = track,
            source = PlaybackSource.Provider(
                providerId = ProviderId("provider-a"),
                providerTrackId = "track-001",
            ),
        )
        assertEquals(0L, request.startPositionMs)
        assertTrue(request.autoPlay)

        val controller = FakePlaybackController()
        assertEquals(PlaybackCapability(), controller.capability)
        assertEquals(PlaybackSnapshot(), controller.snapshot)
        assertEquals(DomainResult.Success(Unit), controller.prepare(request))

        controller.play()
        controller.pause()
        controller.seekTo(1_000L)
        controller.release()

        assertEquals(
            listOf("prepare", "play", "pause", "seekTo:1000", "release"),
            controller.recordedCalls,
        )
        assertTrue(controller.capability.supportsSeek)
        assertTrue(controller.capability.supportsQueue)
    }

    @Test
    fun playbackSnapshot_rejectsInvalidValues() {
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackSnapshot(positionMs = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackSnapshot(durationMs = -1L)
        }
    }

    @Test
    fun observeSnapshot_canBeCollectedRepeatedlyWithoutSharedMutableState() {
        val observeMethod = PlaybackController::class.java.getMethod("observeSnapshot")
        assertEquals(Flow::class.java, observeMethod.returnType)

        val controller = FakePlaybackController(
            initialSnapshot = PlaybackSnapshot(status = PlaybackStatus.PAUSED),
        )
        val firstCollection = runBlocking { controller.observeSnapshot().first() }
        val secondCollection = runBlocking { controller.observeSnapshot().first() }

        assertEquals(PlaybackStatus.PAUSED, firstCollection.status)
        assertEquals(firstCollection, secondCollection)
    }

    private class FakePlaybackController(
        private val initialSnapshot: PlaybackSnapshot = PlaybackSnapshot(),
        private val snapshotFlow: Flow<PlaybackSnapshot> = flowOf(initialSnapshot),
    ) : PlaybackController {
        override val capability: PlaybackCapability = PlaybackCapability()
        override val snapshot: PlaybackSnapshot = initialSnapshot
        val recordedCalls = mutableListOf<String>()

        override fun observeSnapshot(): Flow<PlaybackSnapshot> = snapshotFlow

        override suspend fun prepare(request: PlaybackRequest): DomainResult<Unit> {
            recordedCalls += "prepare"
            return DomainResult.Success(Unit)
        }

        override suspend fun play() {
            recordedCalls += "play"
        }

        override suspend fun pause() {
            recordedCalls += "pause"
        }

        override suspend fun seekTo(positionMs: Long) {
            recordedCalls += "seekTo:$positionMs"
        }

        override suspend fun release() {
            recordedCalls += "release"
        }
    }
}
