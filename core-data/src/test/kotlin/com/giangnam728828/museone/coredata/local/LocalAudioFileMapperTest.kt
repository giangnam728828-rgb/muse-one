package com.giangnam728828.museone.coredata.local

import com.giangnam728828.museone.domain.localaudio.LocalAudioFile
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalAudioFileMapperTest {

    @Test
    fun toEntity_mapsAllFields() {
        val file = LocalAudioFile(
            audioId = "audio-001",
            contentUri = "content://muse/audio/1",
            displayName = "Frost Glass.flac",
            mimeType = "audio/flac",
            durationMs = 225_000L,
            titleFallback = "Frost Glass",
            importedAtEpochMs = 1_700_000_000_000L,
        )

        val entity = LocalAudioFileMapper.toEntity(file)

        assertEquals("audio-001", entity.audioId)
        assertEquals("content://muse/audio/1", entity.contentUri)
        assertEquals("Frost Glass.flac", entity.displayName)
        assertEquals("audio/flac", entity.mimeType)
        assertEquals(225_000L, entity.durationMs)
        assertEquals("Frost Glass", entity.titleFallback)
        assertEquals(1_700_000_000_000L, entity.importedAtEpochMs)
    }

    @Test
    fun toDomain_mapsAllFieldsIncludingNullOptionals() {
        val entity = LocalAudioFileEntity(
            audioId = "audio-002",
            contentUri = "content://muse/audio/2",
            displayName = "mystery.bin",
            mimeType = null,
            durationMs = null,
            titleFallback = "mystery",
            importedAtEpochMs = 42L,
        )

        val domain = LocalAudioFileMapper.toDomain(entity)

        assertEquals(
            LocalAudioFile(
                audioId = "audio-002",
                contentUri = "content://muse/audio/2",
                displayName = "mystery.bin",
                mimeType = null,
                durationMs = null,
                titleFallback = "mystery",
                importedAtEpochMs = 42L,
            ),
            domain,
        )
    }

    @Test
    fun roundTrip_preservesEquality() {
        val files = listOf(
            LocalAudioFile(
                audioId = "audio-003",
                contentUri = "content://muse/audio/3",
                displayName = "Emerald Echo.mp3",
                mimeType = "audio/mpeg",
                durationMs = 0L,
                titleFallback = "Emerald Echo",
                importedAtEpochMs = 0L,
            ),
            LocalAudioFile(
                audioId = "audio-004",
                contentUri = "content://muse/audio/4",
                displayName = "No Meta",
                titleFallback = "No Meta",
                importedAtEpochMs = 100L,
            ),
        )

        files.forEach { file ->
            assertEquals(file, LocalAudioFileMapper.toDomain(LocalAudioFileMapper.toEntity(file)))
        }
    }
}
