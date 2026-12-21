package com.giangnam728828.museone.coredata.local

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.repository.FavoriteRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FavoriteRepositoryInstrumentedTest {

    private lateinit var database: MuseDatabase
    private lateinit var dao: FavoriteDao
    private lateinit var repository: FavoriteRepository
    private var now: Long = 1_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MuseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.favoriteDao()
        repository = FavoriteRepositoryImpl(database) { now }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun addFavorite_persistsAndCanBeQueried() = runBlocking {
        now = 1_700_000_000_000L
        val draft = providerDraft("provider-a", "track-001", title = "Frost Glass")

        val saved = repository.addFavorite(draft).requireSuccess()

        assertTrue(saved.favoriteId > 0L)
        assertEquals(now, saved.favoritedAtEpochMs)
        assertEquals("Frost Glass", saved.title)
        assertEquals(DomainResult.Success(saved), repository.getFavorite(saved.favoriteId))
        assertEquals(DomainResult.Success(true), repository.isFavorite(draft.source))
        assertEquals(DomainResult.Success(listOf(saved)), repository.observeFavorites().first())
    }

    @Test
    fun duplicateAdd_isIdempotentAndPreservesOriginalSnapshotAndTimestamp() = runBlocking {
        now = 1_000L
        val originalDraft = providerDraft("provider-a", "track-001", title = "Original Title")
        val first = repository.addFavorite(originalDraft).requireSuccess()

        now = 2_000L
        val duplicateDraft = FavoriteTrackDraft(
            source = FavoriteSource.Provider(ProviderId("provider-a"), "track-001"),
            title = "Changed Title",
            artist = "Changed Artist",
            album = "Changed Album",
            durationMs = 999_999L,
            artworkUri = "content://changed",
        )
        val second = repository.addFavorite(duplicateDraft).requireSuccess()

        assertEquals(first, second)
        assertEquals(1_000L, second.favoritedAtEpochMs)
        assertEquals("Original Title", second.title)
        assertEquals("MUSE", second.artist)
        assertEquals(1, repository.observeFavorites().first().requireSuccess().size)
    }

    @Test
    fun removeFavorite_deletesExistingAndReturnsNotFoundForMissing() = runBlocking {
        val saved = repository.addFavorite(providerDraft("provider-a", "track-001")).requireSuccess()

        assertEquals(DomainResult.Success(Unit), repository.removeFavorite(saved.favoriteId))
        assertEquals(DomainResult.Success(false), repository.isFavorite(saved.source))

        val missing = repository.getFavorite(saved.favoriteId)
        assertTrue(missing is DomainResult.Failure)
        assertTrue((missing as DomainResult.Failure).error is DomainError.NotFound)

        val removeAgain = repository.removeFavorite(saved.favoriteId)
        assertTrue(removeAgain is DomainResult.Failure)
        assertTrue((removeAgain as DomainResult.Failure).error is DomainError.NotFound)
    }

    @Test
    fun providersWithSameTrackId_areIsolated() = runBlocking {
        val providerA = repository.addFavorite(providerDraft("provider-a", "track-001")).requireSuccess()
        val providerB = repository.addFavorite(providerDraft("provider-b", "track-001")).requireSuccess()

        assertNotEquals(providerA.favoriteId, providerB.favoriteId)
        assertEquals(
            setOf(providerA.favoriteId, providerB.favoriteId),
            repository.observeFavorites().first().requireSuccess().map { it.favoriteId }.toSet(),
        )
        assertEquals(DomainResult.Success(true), repository.isFavorite(providerA.source))
        assertEquals(DomainResult.Success(true), repository.isFavorite(providerB.source))
    }

    @Test
    fun localSource_isUniqueAndIsolatedFromProviderSource() = runBlocking {
        val provider = repository.addFavorite(providerDraft("provider-a", "track-001")).requireSuccess()
        val local = repository.addFavorite(localDraft("local-entry-001")).requireSuccess()
        val localWithSameProviderText = repository.addFavorite(
            providerDraft("local", "local-entry-001"),
        ).requireSuccess()

        assertNotEquals(provider.favoriteId, local.favoriteId)
        assertNotEquals(local.favoriteId, localWithSameProviderText.favoriteId)
        assertNotEquals(provider.favoriteId, localWithSameProviderText.favoriteId)

        val duplicateLocal = repository.addFavorite(localDraft("local-entry-001")).requireSuccess()
        assertEquals(local.favoriteId, duplicateLocal.favoriteId)
        assertEquals(3, repository.observeFavorites().first().requireSuccess().size)
    }

    @Test
    fun observeFavorites_isSortedByTimestampDescThenIdDesc() = runBlocking {
        now = 100L
        val first = repository.addFavorite(providerDraft("provider-a", "track-001")).requireSuccess()
        now = 200L
        val second = repository.addFavorite(providerDraft("provider-a", "track-002")).requireSuccess()
        now = 200L
        val third = repository.addFavorite(providerDraft("provider-a", "track-003")).requireSuccess()

        val list = repository.observeFavorites().first().requireSuccess()

        assertEquals(listOf(third.favoriteId, second.favoriteId, first.favoriteId), list.map { it.favoriteId })
    }

    @Test
    fun emptyDatabase_returnsEmptyListAndNotFavorite() = runBlocking {
        assertEquals(DomainResult.Success(emptyList<FavoriteTrack>()), repository.observeFavorites().first())
        assertEquals(
            DomainResult.Success(false),
            repository.isFavorite(FavoriteSource.Local("not-exists")),
        )
    }

    @Test
    fun getFavorite_returnsExistingRecordAndNotFoundForMissing() = runBlocking {
        val saved = repository.addFavorite(providerDraft("provider-a", "track-006")).requireSuccess()

        assertEquals(DomainResult.Success(saved), repository.getFavorite(saved.favoriteId))

        val missing = repository.getFavorite(saved.favoriteId + 999L)
        assertTrue(missing is DomainResult.Failure)
        assertTrue((missing as DomainResult.Failure).error is DomainError.NotFound)
    }

    @Test
    fun observeFavorites_reflectsAddAndRemove() = runBlocking {
        assertTrue(repository.observeFavorites().first().requireSuccess().isEmpty())

        val saved = repository.addFavorite(providerDraft("provider-a", "track-007")).requireSuccess()
        assertEquals(listOf(saved), repository.observeFavorites().first().requireSuccess())

        assertEquals(DomainResult.Success(Unit), repository.removeFavorite(saved.favoriteId))
        assertTrue(repository.observeFavorites().first().requireSuccess().isEmpty())
    }

    @Test
    fun databaseUniqueIndex_rejectsDuplicateSourceIdentity() {
        val entity = FavoriteTrackEntity(
            sourceType = FavoriteTrackMapper.SOURCE_TYPE_PROVIDER,
            sourceNamespace = "provider-a",
            sourceItemId = "track-001",
            title = "Frost Glass",
            artist = "MUSE",
            album = null,
            durationMs = null,
            artworkUri = null,
            favoritedAtEpochMs = 100L,
        )

        val firstId = runBlocking { dao.insert(entity) }
        assertTrue(firstId > 0L)

        val secondId = runBlocking { dao.insert(entity.copy(title = "Duplicate")) }
        assertEquals(-1L, secondId)

        val cursor = database.openHelper.readableDatabase.query(
            "PRAGMA index_list('favorite_tracks')",
        )
        var hasUniqueSourceIndex = false
        cursor.use {
            val nameIndex = it.getColumnIndex("name")
            val uniqueIndex = it.getColumnIndex("unique")
            while (it.moveToNext()) {
                if (it.getString(nameIndex) == "index_favorite_tracks_source_identity" &&
                    it.getInt(uniqueIndex) == 1
                ) {
                    hasUniqueSourceIndex = true
                }
            }
        }
        assertTrue(hasUniqueSourceIndex)

        var constraintViolation = false
        try {
            database.openHelper.writableDatabase.execSQL(
                """
                INSERT INTO favorite_tracks
                    (sourceType, sourceNamespace, sourceItemId, title, artist, favoritedAtEpochMs)
                VALUES
                    ('PROVIDER', 'provider-a', 'track-001', 'Raw Duplicate', 'MUSE', 200)
                """.trimIndent(),
            )
        } catch (_: SQLiteConstraintException) {
            constraintViolation = true
        }
        assertTrue(constraintViolation)
    }

    private fun providerDraft(
        providerId: String,
        trackId: String,
        title: String = "Frost Glass",
    ): FavoriteTrackDraft = FavoriteTrackDraft(
        source = FavoriteSource.Provider(ProviderId(providerId), trackId),
        title = title,
        artist = "MUSE",
        album = "Emerald",
        durationMs = 180_000L,
        artworkUri = "content://muse/art/1",
    )

    private fun localDraft(entryId: String): FavoriteTrackDraft = FavoriteTrackDraft(
        source = FavoriteSource.Local(entryId),
        title = "Local Entry",
        artist = "Local Artist",
    )

    private fun <T> DomainResult<T>.requireSuccess(): T {
        assertTrue("Expected success but was $this", this is DomainResult.Success)
        return (this as DomainResult.Success).value
    }
}
