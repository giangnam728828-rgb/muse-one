package com.giangnam728828.museone.coredata.local

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.localaudio.LocalAudioFile
import com.giangnam728828.museone.domain.repository.FavoriteRepository
import com.giangnam728828.museone.domain.repository.LocalAudioRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalAudioRepositoryInstrumentedTest {

    private lateinit var database: MuseDatabase
    private lateinit var audioRepository: LocalAudioRepository
    private lateinit var favoriteRepository: FavoriteRepository
    private var now: Long = 1_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MuseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        audioRepository = LocalAudioRepositoryImpl(database)
        favoriteRepository = FavoriteRepositoryImpl(database) { now }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun databaseVersion_isTwo() {
        assertEquals(2, database.openHelper.readableDatabase.version)
    }

    @Test
    fun registerQueryRemoveAudioFile_updatesFlow() = runBlocking {
        val first = audioFile("audio-001", importedAt = 100L)
        val second = audioFile("audio-002", importedAt = 200L)

        assertEquals(DomainResult.Success(first), audioRepository.registerAudioFile(first))
        assertEquals(DomainResult.Success(second), audioRepository.registerAudioFile(second))
        assertEquals(DomainResult.Success(first), audioRepository.getAudioFile("audio-001"))
        assertEquals(
            DomainResult.Success(listOf(second, first)),
            audioRepository.observeAudioFiles().first(),
        )

        assertEquals(DomainResult.Success(Unit), audioRepository.removeAudioFile("audio-001"))

        val missing = audioRepository.getAudioFile("audio-001")
        assertTrue(missing is DomainResult.Failure)
        assertTrue((missing as DomainResult.Failure).error is DomainError.NotFound)
        assertEquals(
            DomainResult.Success(listOf(second)),
            audioRepository.observeAudioFiles().first(),
        )
    }

    @Test
    fun findAudioFileByContentUri_matchesExactStoredUriOnly() = runBlocking {
        val file = audioFile("audio-001", importedAt = 100L)
        audioRepository.registerAudioFile(file).requireSuccess()

        assertEquals(DomainResult.Success(file), audioRepository.findAudioFileByContentUri(file.contentUri))
        assertEquals(
            DomainResult.Success(null),
            audioRepository.findAudioFileByContentUri("${file.contentUri}-other"),
        )
    }

    @Test
    fun duplicateAudioRegistration_isIdempotentAndPreservesOriginal() = runBlocking {
        val original = audioFile("audio-001", importedAt = 100L)
        val duplicate = original.copy(displayName = "Changed", importedAtEpochMs = 999L)

        audioRepository.registerAudioFile(original).requireSuccess()
        val second = audioRepository.registerAudioFile(duplicate).requireSuccess()

        assertEquals(original, second)
        assertEquals(DomainResult.Success(original), audioRepository.getAudioFile("audio-001"))
        assertEquals(1, audioRepository.observeAudioFiles().first().requireSuccess().size)
    }

    @Test
    fun linkedFavorite_isPreservedWithNullAudioIdAfterAudioRemoval() = runBlocking {
        val audio = audioFile("audio-001", importedAt = 100L)
        audioRepository.registerAudioFile(audio).requireSuccess()
        val draft = FavoriteTrackDraft(
            source = FavoriteSource.Local("local-linked-1"),
            title = "Linked Track",
            artist = "MUSE",
            album = "Emerald",
            durationMs = 180_000L,
            artworkUri = "content://muse/art/cover-1",
            localAudioId = "audio-001",
        )
        val saved = favoriteRepository.addFavorite(draft).requireSuccess()
        assertEquals("audio-001", saved.localAudioId)
        assertEquals("content://muse/art/cover-1", saved.artworkUri)

        assertEquals(DomainResult.Success(Unit), audioRepository.removeAudioFile("audio-001"))

        val reloaded = favoriteRepository.getFavorite(saved.favoriteId).requireSuccess()
        assertNull(reloaded.localAudioId)
        assertEquals(saved.favoriteId, reloaded.favoriteId)
        assertEquals("Linked Track", reloaded.title)
        assertEquals("MUSE", reloaded.artist)
        assertEquals("Emerald", reloaded.album)
        assertEquals(180_000L, reloaded.durationMs)
        assertEquals("content://muse/art/cover-1", reloaded.artworkUri)

        val favorites = favoriteRepository.observeFavorites().first().requireSuccess()
        assertEquals(listOf(reloaded), favorites)
        assertTrue(audioRepository.getAudioFile("audio-001") is DomainResult.Failure)
        assertEquals(DomainResult.Success(emptyList<LocalAudioFile>()), audioRepository.observeAudioFiles().first())
    }

    @Test
    fun ordinaryFavoriteWithoutAudio_savesWithNullAudioId() = runBlocking {
        val saved = favoriteRepository.addFavorite(
            FavoriteTrackDraft(
                source = FavoriteSource.Local("local-plain-1"),
                title = "Plain Track",
                artist = "MUSE",
            ),
        ).requireSuccess()

        assertNull(saved.localAudioId)
        assertNull(database.favoriteDao().findById(saved.favoriteId)?.audioId)
        assertEquals(DomainResult.Success(saved), favoriteRepository.getFavorite(saved.favoriteId))
    }

    @Test
    fun favoriteWithUnknownAudioId_isRejectedByForeignKeyConstraint() = runBlocking {
        val draft = FavoriteTrackDraft(
            source = FavoriteSource.Local("local-broken-link"),
            title = "Broken Link",
            artist = "MUSE",
            localAudioId = "missing-audio",
        )

        val result = favoriteRepository.addFavorite(draft)
        assertTrue(result is DomainResult.Failure)

        assertTrue(favoriteRepository.observeFavorites().first().requireSuccess().isEmpty())
    }

    @Test
    fun rawInsertWithUnknownAudioId_throwsConstraintException() {
        var failed = false
        try {
            database.openHelper.writableDatabase.execSQL(
                """
                INSERT INTO favorite_tracks
                    (sourceType, sourceNamespace, sourceItemId, title, artist, favoritedAtEpochMs, audioId)
                VALUES
                    ('LOCAL', 'local', 'fk-raw', 'Raw', 'MUSE', 1, 'missing-audio')
                """.trimIndent(),
            )
        } catch (_: SQLiteConstraintException) {
            failed = true
        }
        assertTrue(failed)
    }

    private fun audioFile(audioId: String, importedAt: Long): LocalAudioFile = LocalAudioFile(
        audioId = audioId,
        contentUri = "content://muse/audio/$audioId",
        displayName = "$audioId.flac",
        mimeType = "audio/flac",
        durationMs = 180_000L,
        titleFallback = "Track $audioId",
        importedAtEpochMs = importedAt,
    )

    private fun <T> DomainResult<T>.requireSuccess(): T {
        assertTrue("Expected success but was $this", this is DomainResult.Success)
        return (this as DomainResult.Success).value
    }
}
