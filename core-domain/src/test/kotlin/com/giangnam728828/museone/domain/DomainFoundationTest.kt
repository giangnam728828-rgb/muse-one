package com.giangnam728828.museone.domain

import com.giangnam728828.museone.domain.broker.MusicBroker
import com.giangnam728828.museone.domain.broker.PreparePlaybackUseCase
import com.giangnam728828.museone.domain.broker.SearchMusicUseCase
import com.giangnam728828.museone.domain.model.MusicTrack
import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.playback.PlaybackRequest
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import com.giangnam728828.museone.domain.result.map
import com.giangnam728828.museone.domain.search.MusicSearchPage
import com.giangnam728828.museone.domain.search.MusicSearchQuery
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainFoundationTest {

    @Test
    fun musicTrack_validatesRequiredFieldsAndDuration() {
        val track = MusicTrack(
            id = "track-1",
            title = "Frost",
            artist = "MUSE",
            durationMs = 120_000,
            providerId = ProviderId("local"),
        )
        assertEquals("track-1", track.id)
        assertEquals(120_000L, track.durationMs)

        assertThrows(IllegalArgumentException::class.java) {
            MusicTrack(id = " ", title = "Frost", artist = "MUSE")
        }
        assertThrows(IllegalArgumentException::class.java) {
            MusicTrack(id = "track-1", title = "Frost", artist = "MUSE", durationMs = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MusicSearchQuery(text = "   ")
        }
    }

    @Test
    fun searchQuery_trimsAndNormalizes() {
        val query = MusicSearchQuery(text = "  emerald  ", page = 0, pageSize = 10)
        assertEquals("emerald", query.normalizedText)
    }

    @Test
    fun domainResult_mapTransformsSuccessAndPreservesFailure() {
        val success: DomainResult<Int> = DomainResult.Success(21)
        assertEquals(DomainResult.Success("21"), success.map { it.toString() })

        val failure: DomainResult<Int> = DomainResult.Failure(DomainError.NotFound("missing"))
        assertEquals(failure, failure.map { it + 1 })
    }

    @Test
    fun preparePlaybackUseCase_rejectsBlankTrackIdWithoutCallingBroker() = runBlocking {
        val broker = FakeMusicBroker()
        val useCase = PreparePlaybackUseCase(broker)

        val result = useCase("   ", ProviderId("local"))

        assertTrue(result is DomainResult.Failure)
        assertEquals(DomainError.InvalidInput("trackId must not be blank"), (result as DomainResult.Failure).error)
        assertEquals(0, broker.prepareCalls)
    }

    @Test
    fun searchMusicUseCase_delegatesToBroker() = runBlocking {
        val expected = MusicSearchPage(tracks = emptyList(), page = 0)
        val broker = FakeMusicBroker(searchResult = DomainResult.Success(expected))
        val useCase = SearchMusicUseCase(broker)

        val result = useCase(MusicSearchQuery(text = "muse"))

        assertEquals(DomainResult.Success(expected), result)
        assertEquals(1, broker.searchCalls)
    }

    private class FakeMusicBroker(
        private val searchResult: DomainResult<MusicSearchPage> = DomainResult.Success(
            MusicSearchPage(tracks = emptyList(), page = 0),
        ),
        private val playbackResult: DomainResult<PlaybackRequest> = DomainResult.Failure(
            DomainError.Unavailable(),
        ),
    ) : MusicBroker {
        var searchCalls = 0
        var prepareCalls = 0

        override suspend fun search(query: MusicSearchQuery): DomainResult<MusicSearchPage> {
            searchCalls++
            return searchResult
        }

        override suspend fun preparePlayback(trackId: String, providerId: ProviderId): DomainResult<PlaybackRequest> {
            prepareCalls++
            return playbackResult
        }
    }
}
