package com.giangnam728828.museone.coreadapters.localaudio

import com.giangnam728828.museone.domain.localaudio.LocalAudioMetadata
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAudioMetadataReaderTest {

    private val uri = "content://muse.test/audio/1"

    private fun readerFor(source: FakeAudioMetadataSource): AndroidAudioMetadataReader =
        AndroidAudioMetadataReader(source)

    @Test
    fun readMetadata_returnsAllSupportedFields() = runBlocking {
        val source = FakeAudioMetadataSource()
        val result = readerFor(source).readMetadata(uri)

        assertEquals(
            DomainResult.Success(
                LocalAudioMetadata(
                    displayName = "Frost Glass.flac",
                    mimeType = "audio/flac",
                    durationMs = 225_000L,
                    titleFallback = "Frost Glass",
                ),
            ),
            result,
        )
        assertEquals(1, source.metadataCalls)
    }

    @Test
    fun readMetadata_missingDisplayName_usesGenericFallback() = runBlocking {
        val source = FakeAudioMetadataSource().apply {
            displayName = "   "
            embedded = EmbeddedAudioMetadata(title = null, durationRaw = null)
        }

        val metadata = (readerFor(source).readMetadata(uri) as DomainResult.Success).value

        assertEquals("未命名音频", metadata.displayName)
        assertEquals("未命名音频", metadata.titleFallback)
        assertNull(metadata.durationMs)
    }

    @Test
    fun readMetadata_missingEmbeddedTitle_fallsBackToDisplayName() = runBlocking {
        val source = FakeAudioMetadataSource().apply {
            displayName = "Track File.mp3"
            embedded = EmbeddedAudioMetadata(title = "   ", durationRaw = "120000")
        }

        val metadata = (readerFor(source).readMetadata(uri) as DomainResult.Success).value

        assertEquals("Track File.mp3", metadata.titleFallback)
        assertEquals(120_000L, metadata.durationMs)
    }

    @Test
    fun readMetadata_unknownMime_returnsNullMimeAndStillImports() = runBlocking {
        val source = FakeAudioMetadataSource().apply { mimeType = null }
        val result = readerFor(source).readMetadata(uri)

        assertTrue(result is DomainResult.Success)
        assertNull((result as DomainResult.Success).value.mimeType)
        assertEquals(1, source.metadataCalls)
    }

    @Test
    fun readMetadata_explicitNonAudioMime_isRejected() = runBlocking {
        val source = FakeAudioMetadataSource().apply { mimeType = "text/plain" }

        val result = readerFor(source).readMetadata(uri)

        assertTrue(result is DomainResult.Failure)
        assertTrue((result as DomainResult.Failure).error is DomainError.InvalidInput)
        assertEquals(0, source.metadataCalls)
    }

    @Test
    fun readMetadata_invalidContentUri_isRejectedWithoutSourceAccess() = runBlocking {
        val source = FakeAudioMetadataSource()

        val result = readerFor(source).readMetadata("file:///storage/a.flac")

        assertTrue(result is DomainResult.Failure)
        assertTrue((result as DomainResult.Failure).error is DomainError.InvalidInput)
        assertEquals(0, source.mimeCalls)
    }

    @Test
    fun readMetadata_inaccessibleUri_securityExceptionMapsToGenericUnauthorized() = runBlocking {
        val source = FakeAudioMetadataSource().apply {
            metadataThrows = SecurityException("secret path $uri Frost Glass")
        }

        val result = readerFor(source).readMetadata(uri)

        assertTrue(result is DomainResult.Failure)
        val error = (result as DomainResult.Failure).error
        assertTrue(error is DomainError.Unauthorized)
        assertEquals("Audio file is not accessible", error.message)
        assertFalse(error.message.contains(uri))
        assertFalse(error.message.contains("Frost Glass"))
    }

    @Test
    fun readMetadata_inaccessibleUri_runtimeExceptionMapsToGenericUnavailable() = runBlocking {
        val source = FakeAudioMetadataSource().apply {
            metadataThrows = IllegalStateException("failed to open $uri")
        }

        val result = readerFor(source).readMetadata(uri)

        assertTrue(result is DomainResult.Failure)
        val error = (result as DomainResult.Failure).error
        assertTrue(error is DomainError.Unavailable)
        assertEquals("Audio file is not accessible", error.message)
        assertFalse(error.message.contains(uri))
    }

    @Test
    fun readMetadata_mimeQuerySecurityFailure_mapsToGenericUnauthorized() = runBlocking {
        val source = FakeAudioMetadataSource().apply {
            mimeThrows = SecurityException("denied")
        }

        val result = readerFor(source).readMetadata(uri)

        assertTrue(result is DomainResult.Failure)
        assertTrue((result as DomainResult.Failure).error is DomainError.Unauthorized)
    }

    private class FakeAudioMetadataSource : AudioMetadataSource {
        var mimeType: String? = "audio/flac"
        var displayName: String? = "Frost Glass.flac"
        var embedded = EmbeddedAudioMetadata(title = "Frost Glass", durationRaw = "225000")
        var mimeThrows: Throwable? = null
        var displayThrows: Throwable? = null
        var metadataThrows: Throwable? = null
        var mimeCalls = 0
        var metadataCalls = 0

        override fun resolveMimeType(contentUri: String): String? {
            mimeCalls += 1
            mimeThrows?.let { throw it }
            return mimeType
        }

        override fun resolveDisplayName(contentUri: String): String? {
            displayThrows?.let { throw it }
            return displayName
        }

        override fun readEmbeddedMetadata(contentUri: String): EmbeddedAudioMetadata {
            metadataCalls += 1
            metadataThrows?.let { throw it }
            return embedded
        }
    }
}
