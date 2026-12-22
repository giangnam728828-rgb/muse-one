package com.giangnam728828.museone.coreadapters.localaudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAudioMetadataSourceTest {

    private val uri = "content://muse.test/audio/1"

    @Test
    fun readEmbeddedMetadata_opensReadsAndReleasesSession() {
        val session = FakeSession(title = "Embedded", duration = "225000")
        val source = AndroidAudioMetadataSource(FakeContentOperations(), { session })

        val result = source.readEmbeddedMetadata(uri)

        assertEquals(EmbeddedAudioMetadata(title = "Embedded", durationRaw = "225000"), result)
        assertEquals(1, session.openCalls)
        assertEquals(1, session.titleCalls)
        assertEquals(1, session.durationCalls)
        assertEquals(1, session.closeCalls)
    }

    @Test
    fun readEmbeddedMetadata_whenOpenFails_stillReleasesSession() {
        val session = FakeSession().apply { openThrows = IllegalArgumentException("cannot open") }
        val source = AndroidAudioMetadataSource(FakeContentOperations(), { session })

        val thrown = runCatching { source.readEmbeddedMetadata(uri) }.exceptionOrNull()

        assertTrue(thrown is IllegalArgumentException)
        assertEquals(1, session.openCalls)
        assertEquals(1, session.closeCalls)
        assertEquals(0, session.titleCalls)
    }

    @Test
    fun readEmbeddedMetadata_whenReadThrowsUnchecked_stillReleasesSession() {
        val session = FakeSession().apply { titleThrows = IllegalStateException("retriever failed") }
        val source = AndroidAudioMetadataSource(FakeContentOperations(), { session })

        val thrown = runCatching { source.readEmbeddedMetadata(uri) }.exceptionOrNull()

        assertTrue(thrown is IllegalStateException)
        assertEquals(1, session.closeCalls)
    }

    @Test
    fun readEmbeddedMetadata_whenCloseFails_originalResultIsPreserved() {
        val session = FakeSession(title = null, duration = null).apply {
            closeThrows = IllegalStateException("release failed")
        }
        val source = AndroidAudioMetadataSource(FakeContentOperations(), { session })

        val result = source.readEmbeddedMetadata(uri)

        assertEquals(EmbeddedAudioMetadata(title = null, durationRaw = null), result)
        assertEquals(1, session.closeCalls)
    }

    @Test
    fun resolveMimeAndDisplayName_delegateToContentOperations() {
        val operations = FakeContentOperations().apply {
            mime = "audio/mpeg"
            displayName = "song.mp3"
        }
        val source = AndroidAudioMetadataSource(operations, { FakeSession() })

        assertEquals("audio/mpeg", source.resolveMimeType(uri))
        assertEquals("song.mp3", source.resolveDisplayName(uri))
    }

    private class FakeContentOperations : AudioMetadataContentOperations {
        var mime: String? = null
        var displayName: String? = null

        override fun resolveMimeType(contentUri: String): String? = mime

        override fun resolveDisplayName(contentUri: String): String? = displayName
    }

    private class FakeSession(
        private val title: String? = "Embedded",
        private val duration: String? = "225000",
    ) : AudioMetadataSession {
        var openCalls = 0
        var titleCalls = 0
        var durationCalls = 0
        var closeCalls = 0
        var openThrows: RuntimeException? = null
        var titleThrows: RuntimeException? = null
        var closeThrows: RuntimeException? = null

        override fun open(contentUri: String) {
            openCalls += 1
            openThrows?.let { throw it }
        }

        override fun readTitle(): String? {
            titleCalls += 1
            titleThrows?.let { throw it }
            return title
        }

        override fun readDuration(): String? {
            durationCalls += 1
            return duration
        }

        override fun close() {
            closeCalls += 1
            closeThrows?.let { throw it }
        }
    }
}
