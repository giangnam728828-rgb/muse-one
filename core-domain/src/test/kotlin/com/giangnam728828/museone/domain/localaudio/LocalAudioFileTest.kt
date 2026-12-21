package com.giangnam728828.museone.domain.localaudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class LocalAudioFileTest {

    @Test
    fun localAudioFile_acceptsAllFieldsWithValidValues() {
        val file = LocalAudioFile(
            audioId = "audio-001",
            contentUri = "content://com.giangnam728828.museone.provider/audio/1",
            displayName = "Frost Glass.flac",
            mimeType = "audio/flac",
            durationMs = 225_000L,
            titleFallback = "Frost Glass",
            importedAtEpochMs = 1_700_000_000_000L,
        )

        assertEquals("audio-001", file.audioId)
        assertEquals("content://com.giangnam728828.museone.provider/audio/1", file.contentUri)
        assertEquals("Frost Glass.flac", file.displayName)
        assertEquals("audio/flac", file.mimeType)
        assertEquals(225_000L, file.durationMs)
        assertEquals("Frost Glass", file.titleFallback)
        assertEquals(1_700_000_000_000L, file.importedAtEpochMs)
    }

    @Test
    fun localAudioFile_allowsNullOptionalFields() {
        val file = LocalAudioFile(
            audioId = "audio-002",
            contentUri = "content://muse/audio/2",
            displayName = "mystery-audio.bin",
            titleFallback = "mystery-audio",
            importedAtEpochMs = 0L,
        )

        assertNull(file.mimeType)
        assertNull(file.durationMs)
    }

    @Test
    fun localAudioFile_rejectsBlankRequiredFields() {
        assertThrows(IllegalArgumentException::class.java) {
            validFile().copy(audioId = "   ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            validFile().copy(contentUri = " ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            validFile().copy(displayName = "")
        }
        assertThrows(IllegalArgumentException::class.java) {
            validFile().copy(titleFallback = "   ")
        }
    }

    @Test
    fun localAudioFile_rejectsInvalidOptionalAndTimestampValues() {
        assertThrows(IllegalArgumentException::class.java) {
            validFile().copy(mimeType = "  ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            validFile().copy(durationMs = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            validFile().copy(importedAtEpochMs = -1L)
        }
    }

    private fun validFile(): LocalAudioFile = LocalAudioFile(
        audioId = "audio-001",
        contentUri = "content://muse/audio/1",
        displayName = "Frost Glass.flac",
        mimeType = "audio/flac",
        durationMs = 225_000L,
        titleFallback = "Frost Glass",
        importedAtEpochMs = 1_000L,
    )
}
