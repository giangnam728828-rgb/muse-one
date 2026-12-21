package com.giangnam728828.museone.coredata.local

import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.model.ProviderId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FavoriteTrackMapperTest {

    @Test
    fun providerDraft_mapsToEntityAndBackToDomain() {
        val draft = FavoriteTrackDraft(
            source = FavoriteSource.Provider(ProviderId("provider-a"), "track-001"),
            title = "Frost Glass",
            artist = "MUSE",
            album = "Emerald",
            durationMs = 180_000L,
            artworkUri = "content://muse/art/1",
        )

        val entity = FavoriteTrackMapper.toEntity(draft, favoritedAtEpochMs = 1_700_000_000_000L)

        assertEquals(0L, entity.id)
        assertEquals("PROVIDER", entity.sourceType)
        assertEquals("provider-a", entity.sourceNamespace)
        assertEquals("track-001", entity.sourceItemId)
        assertEquals("Frost Glass", entity.title)
        assertEquals("MUSE", entity.artist)
        assertEquals("Emerald", entity.album)
        assertEquals(180_000L, entity.durationMs)
        assertEquals("content://muse/art/1", entity.artworkUri)
        assertEquals(1_700_000_000_000L, entity.favoritedAtEpochMs)

        val domain = FavoriteTrackMapper.toDomain(entity.copy(id = 7L))
        assertEquals(
            FavoriteTrack(
                favoriteId = 7L,
                source = FavoriteSource.Provider(ProviderId("provider-a"), "track-001"),
                title = "Frost Glass",
                artist = "MUSE",
                album = "Emerald",
                durationMs = 180_000L,
                artworkUri = "content://muse/art/1",
                favoritedAtEpochMs = 1_700_000_000_000L,
            ),
            domain,
        )
    }

    @Test
    fun localDraft_mapsToEntityWithFixedNamespaceAndBackToDomain() {
        val draft = FavoriteTrackDraft(
            source = FavoriteSource.Local("local-entry-001"),
            title = "Local Draft",
            artist = "Unknown Artist",
        )

        val entity = FavoriteTrackMapper.toEntity(draft, favoritedAtEpochMs = 42L)

        assertEquals("LOCAL", entity.sourceType)
        assertEquals("local", entity.sourceNamespace)
        assertEquals("local-entry-001", entity.sourceItemId)

        val domain = FavoriteTrackMapper.toDomain(entity.copy(id = 3L))
        assertEquals(FavoriteSource.Local("local-entry-001"), domain.source)
        assertEquals(42L, domain.favoritedAtEpochMs)
    }

    @Test
    fun sameTrackIdAcrossProviders_producesDistinctIdentityTriples() {
        val providerA = FavoriteTrackMapper.identityOf(
            FavoriteSource.Provider(ProviderId("provider-a"), "track-001"),
        )
        val providerB = FavoriteTrackMapper.identityOf(
            FavoriteSource.Provider(ProviderId("provider-b"), "track-001"),
        )

        assertNotEquals(providerA, providerB)
        assertEquals("PROVIDER", providerA.sourceType)
        assertEquals("provider-a", providerA.sourceNamespace)
        assertEquals("track-001", providerA.sourceItemId)
        assertEquals("provider-b", providerB.sourceNamespace)
        assertEquals("track-001", providerB.sourceItemId)
    }

    @Test
    fun localAndProviderIdentities_neverCollideEvenWithSameText() {
        val local = FavoriteTrackMapper.identityOf(FavoriteSource.Local("local-entry-001"))
        val providerSameNamespace = FavoriteTrackMapper.identityOf(
            FavoriteSource.Provider(ProviderId("local"), "local-entry-001"),
        )
        val providerSameItemId = FavoriteTrackMapper.identityOf(
            FavoriteSource.Provider(ProviderId("provider-a"), "track-001"),
        )

        assertNotEquals(local, providerSameNamespace)
        assertNotEquals("LOCAL", providerSameNamespace.sourceType)
        assertNotEquals(local, providerSameItemId)
        assertEquals("local", local.sourceNamespace)
        assertEquals("local-entry-001", local.sourceItemId)
    }

    @Test
    fun invalidLocalNamespace_isRejectedOnMappingToDomain() {
        val entity = FavoriteTrackEntity(
            id = 1L,
            sourceType = FavoriteTrackMapper.SOURCE_TYPE_LOCAL,
            sourceNamespace = "provider-a",
            sourceItemId = "local-entry-001",
            title = "Frost",
            artist = "MUSE",
            album = null,
            durationMs = null,
            artworkUri = null,
            favoritedAtEpochMs = 1L,
        )

        assertThrows(IllegalArgumentException::class.java) {
            FavoriteTrackMapper.toDomain(entity)
        }
    }

    @Test
    fun unknownSourceType_isRejectedOnMappingToDomain() {
        val entity = FavoriteTrackEntity(
            id = 1L,
            sourceType = "UNKNOWN",
            sourceNamespace = "x",
            sourceItemId = "y",
            title = "Frost",
            artist = "MUSE",
            album = null,
            durationMs = null,
            artworkUri = null,
            favoritedAtEpochMs = 1L,
        )

        assertThrows(IllegalArgumentException::class.java) {
            FavoriteTrackMapper.toDomain(entity)
        }
    }
}
