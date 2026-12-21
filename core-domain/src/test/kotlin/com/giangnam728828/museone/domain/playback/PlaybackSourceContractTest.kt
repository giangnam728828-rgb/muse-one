package com.giangnam728828.museone.domain.playback

import com.giangnam728828.museone.domain.model.MusicTrack
import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSourceContractTest {

    private val localTrack = MusicTrack(
        id = "track-001",
        title = "Frost Glass",
        artist = "MUSE",
        album = "Emerald",
        durationMs = 225_000L,
        providerId = null,
    )

    @Test
    fun providerSource_carriesNonBlankProviderIdentity() {
        val providerId = ProviderId("provider-a")
        val source = PlaybackSource.Provider(
            providerId = providerId,
            providerTrackId = "track-001",
        )

        assertEquals(providerId, source.providerId)
        assertEquals("provider-a", source.providerId.value)
        assertEquals("track-001", source.providerTrackId)

        assertThrows(IllegalArgumentException::class.java) {
            ProviderId("   ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackSource.Provider(providerId, "   ")
        }
    }

    @Test
    fun localAudioSource_doesNotRequireProviderId() {
        val source = PlaybackSource.LocalAudio(localAudioId = "local-audio-001")

        assertEquals("local-audio-001", source.localAudioId)
        assertNull(source.uri)

        val withUri = PlaybackSource.LocalAudio(
            localAudioId = "local-audio-002",
            uri = "content://muse/audio/2",
        )
        assertEquals("content://muse/audio/2", withUri.uri)

        assertThrows(IllegalArgumentException::class.java) {
            PlaybackSource.LocalAudio(localAudioId = "  ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackSource.LocalAudio(localAudioId = "local-audio-001", uri = "  ")
        }
    }

    @Test
    fun providerAndLocalAudioIdentities_areNotConfused() {
        val provider = PlaybackSource.Provider(
            providerId = ProviderId("provider-a"),
            providerTrackId = "shared-id",
        )
        val local = PlaybackSource.LocalAudio(localAudioId = "shared-id")
        val providerNamedShared = PlaybackSource.Provider(
            providerId = ProviderId("shared-id"),
            providerTrackId = "shared-id",
        )

        assertNotEquals(provider, local)
        assertNotEquals(providerNamedShared, local)
        assertEquals("provider-a", (provider as PlaybackSource.Provider).providerId.value)
        assertEquals("shared-id", (local as PlaybackSource.LocalAudio).localAudioId)
    }

    @Test
    fun playbackRequest_carriesProviderSource() {
        val source = PlaybackSource.Provider(
            providerId = ProviderId("provider-a"),
            providerTrackId = "track-001",
        )
        val request = PlaybackRequest(
            track = localTrack.copy(providerId = ProviderId("provider-a")),
            source = source,
            startPositionMs = 5_000L,
            autoPlay = false,
        )

        assertEquals(localTrack.title, request.track.title)
        assertEquals(source, request.source)
        assertEquals("provider-a", (request.source as PlaybackSource.Provider).providerId.value)
        assertEquals("track-001", (request.source as PlaybackSource.Provider).providerTrackId)
        assertEquals(5_000L, request.startPositionMs)
        assertEquals(false, request.autoPlay)
    }

    @Test
    fun playbackRequest_carriesLocalAudioSourceWithoutProviderId() {
        val source = PlaybackSource.LocalAudio(
            localAudioId = "local-audio-001",
            uri = "content://muse/audio/1",
        )
        val request = PlaybackRequest(
            track = localTrack,
            source = source,
        )

        assertNull(request.track.providerId)
        assertEquals(source, request.source)
        assertEquals("local-audio-001", (request.source as PlaybackSource.LocalAudio).localAudioId)
        assertEquals("content://muse/audio/1", (request.source as PlaybackSource.LocalAudio).uri)
        assertEquals(0L, request.startPositionMs)
        assertTrue(request.autoPlay)
    }

    @Test
    fun playbackRequest_rejectsNegativeStartPositionForBothSources() {
        val providerSource = PlaybackSource.Provider(ProviderId("provider-a"), "track-001")
        val localSource = PlaybackSource.LocalAudio("local-audio-001")

        assertThrows(IllegalArgumentException::class.java) {
            PlaybackRequest(track = localTrack, source = providerSource, startPositionMs = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackRequest(track = localTrack, source = localSource, startPositionMs = -1L)
        }
    }

    @Test
    fun playbackSnapshot_constraintsRemainUnchanged() {
        val providerSource = PlaybackSource.Provider(ProviderId("provider-a"), "track-001")
        val localSource = PlaybackSource.LocalAudio("local-audio-001")
        // 确认来源调整未影响 PlaybackSnapshot 的默认值与非负约束
        assertTrue(providerSource != localSource)
        assertEquals(PlaybackSnapshot(), PlaybackSnapshot(status = PlaybackStatus.IDLE))
        assertEquals(0L, PlaybackSnapshot().positionMs)
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackSnapshot(positionMs = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlaybackSnapshot(durationMs = -1L)
        }
    }

    @Test
    fun playbackController_prepareAcceptsBothSourcesWithoutContractBreak() = runBlocking {
        val providerRequest = PlaybackRequest(
            track = localTrack,
            source = PlaybackSource.Provider(ProviderId("provider-a"), "track-001"),
        )
        val localRequest = PlaybackRequest(
            track = localTrack,
            source = PlaybackSource.LocalAudio("local-audio-001"),
        )
        val controller = RecordingPlaybackController()

        assertEquals(DomainResult.Success(Unit), controller.prepare(providerRequest))
        assertEquals(DomainResult.Success(Unit), controller.prepare(localRequest))
        assertEquals(listOf(providerRequest, localRequest), controller.preparedRequests)
        assertEquals(PlaybackSnapshot(), controller.snapshot)
        assertEquals(PlaybackCapability(), controller.capability)
    }

    private class RecordingPlaybackController : PlaybackController {
        val preparedRequests = mutableListOf<PlaybackRequest>()
        override val capability: PlaybackCapability = PlaybackCapability()
        override val snapshot: PlaybackSnapshot = PlaybackSnapshot()

        override fun observeSnapshot(): Flow<PlaybackSnapshot> = flowOf(snapshot)

        override suspend fun prepare(request: PlaybackRequest): DomainResult<Unit> {
            preparedRequests += request
            return DomainResult.Success(Unit)
        }

        override suspend fun play() = Unit

        override suspend fun pause() = Unit

        override suspend fun seekTo(positionMs: Long) = Unit

        override suspend fun release() = Unit
    }
}
