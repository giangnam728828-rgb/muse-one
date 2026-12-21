package com.giangnam728828.museone.domain.favorite

import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import com.giangnam728828.museone.domain.result.map
import com.giangnam728828.museone.domain.result.onFailure
import com.giangnam728828.museone.domain.result.onSuccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteModelsTest {

    @Test
    fun providerSource_validatesIdentityFields() {
        val provider = FavoriteSource.Provider(
            providerId = ProviderId("provider-a"),
            providerTrackId = "track-001",
        )
        assertEquals("provider-a", provider.providerId.value)
        assertEquals("track-001", provider.providerTrackId)

        assertThrows(IllegalArgumentException::class.java) {
            FavoriteSource.Provider(ProviderId("provider-a"), "   ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ProviderId("  ")
        }
    }

    @Test
    fun localSource_validatesIdentityFields() {
        val local = FavoriteSource.Local(localEntryId = "local-entry-001")
        assertEquals("local-entry-001", local.localEntryId)

        assertThrows(IllegalArgumentException::class.java) {
            FavoriteSource.Local(localEntryId = " ")
        }
    }

    @Test
    fun favoriteTrackDraft_validatesRequiredAndOptionalFields() {
        val draft = FavoriteTrackDraft(
            source = FavoriteSource.Local("local-entry-001"),
            title = "Frost Glass",
            artist = "MUSE",
            album = "Emerald",
            durationMs = 180_000,
            artworkUri = "content://muse/art/1",
        )
        assertEquals("Frost Glass", draft.title)
        assertEquals(180_000L, draft.durationMs)

        assertThrows(IllegalArgumentException::class.java) {
            FavoriteTrackDraft(FavoriteSource.Local("local-1"), title = " ", artist = "MUSE")
        }
        assertThrows(IllegalArgumentException::class.java) {
            FavoriteTrackDraft(FavoriteSource.Local("local-1"), title = "Frost", artist = " ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            FavoriteTrackDraft(
                FavoriteSource.Local("local-1"),
                title = "Frost",
                artist = "MUSE",
                durationMs = -1,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            FavoriteTrackDraft(
                FavoriteSource.Local("local-1"),
                title = "Frost",
                artist = "MUSE",
                album = " ",
            )
        }
    }

    @Test
    fun favoriteTrack_validatesDatabaseIdAndTimestamp() {
        val track = FavoriteTrack(
            favoriteId = 1L,
            source = FavoriteSource.Provider(ProviderId("provider-a"), "track-001"),
            title = "Frost Glass",
            artist = "MUSE",
            favoritedAtEpochMs = 1_700_000_000_000L,
        )
        assertEquals(1L, track.favoriteId)

        assertThrows(IllegalArgumentException::class.java) {
            track.copy(favoriteId = 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            track.copy(favoritedAtEpochMs = -1L)
        }
    }

    @Test
    fun providerSourcesWithSameTrackIdAreDistinctIdentities() {
        val providerA = FavoriteSource.Provider(ProviderId("provider-a"), "track-001")
        val providerB = FavoriteSource.Provider(ProviderId("provider-b"), "track-001")

        assertNotEquals(providerA, providerB)
    }

    @Test
    fun localAndProviderSourcesNeverCollide() {
        val local = FavoriteSource.Local("local-entry-001")
        val provider = FavoriteSource.Provider(ProviderId("local-entry-001"), "track-001")
        val providerWithSameText = FavoriteSource.Provider(ProviderId("provider-a"), "local-entry-001")

        assertNotEquals(local, provider)
        assertNotEquals(local, providerWithSameText)
    }

    @Test
    fun localFavorite_canOptionallyLinkToLocalAudio() {
        val draft = FavoriteTrackDraft(
            source = FavoriteSource.Local("local-entry-001"),
            title = "Linked Audio Track",
            artist = "MUSE",
            localAudioId = "audio-001",
        )
        assertEquals("audio-001", draft.localAudioId)

        val ordinaryDraft = FavoriteTrackDraft(
            source = FavoriteSource.Local("local-entry-002"),
            title = "Ordinary Local Track",
            artist = "MUSE",
        )
        assertEquals(null, ordinaryDraft.localAudioId)

        val track = FavoriteTrack(
            favoriteId = 9L,
            source = FavoriteSource.Local("local-entry-001"),
            title = "Linked Audio Track",
            artist = "MUSE",
            localAudioId = "audio-001",
            favoritedAtEpochMs = 1_700_000_000_000L,
        )
        assertEquals("audio-001", track.localAudioId)

        val unlinked = track.copy(localAudioId = null)
        assertEquals(null, unlinked.localAudioId)
    }

    @Test
    fun providerFavorite_mustNotLinkToLocalAudio() {
        assertThrows(IllegalArgumentException::class.java) {
            FavoriteTrackDraft(
                source = FavoriteSource.Provider(ProviderId("provider-a"), "track-001"),
                title = "Frost Glass",
                artist = "MUSE",
                localAudioId = "audio-001",
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            FavoriteTrack(
                favoriteId = 1L,
                source = FavoriteSource.Provider(ProviderId("provider-a"), "track-001"),
                title = "Frost Glass",
                artist = "MUSE",
                localAudioId = "audio-001",
                favoritedAtEpochMs = 1_700_000_000_000L,
            )
        }
    }

    @Test
    fun localAudioId_rejectsBlankValue() {
        assertThrows(IllegalArgumentException::class.java) {
            FavoriteTrackDraft(
                source = FavoriteSource.Local("local-entry-001"),
                title = "Frost Glass",
                artist = "MUSE",
                localAudioId = "   ",
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            FavoriteTrack(
                favoriteId = 1L,
                source = FavoriteSource.Local("local-entry-001"),
                title = "Frost Glass",
                artist = "MUSE",
                localAudioId = " ",
                favoritedAtEpochMs = 1_700_000_000_000L,
            )
        }
    }

    @Test
    fun domainResultSemanticsSupportMappingAndCallbacks() {
        var successSeen: Int? = null
        val mapped = DomainResult.Success(21).map { it * 2 }.onSuccess { successSeen = it }
        assertEquals(DomainResult.Success(42), mapped)
        assertEquals(42, successSeen)

        var failureSeen: DomainError? = null
        val failure: DomainResult<Int> = DomainResult.Failure(DomainError.NotFound("missing"))
        val mappedFailure = failure.map { it + 1 }.onFailure { failureSeen = it }
        assertEquals(failure, mappedFailure)
        assertTrue(failureSeen is DomainError.NotFound)
    }
}
