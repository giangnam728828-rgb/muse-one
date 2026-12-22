package com.giangnam728828.museone.coreadapters.localaudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAudioImportRulesTest {

    @Test
    fun isContentUri_acceptsOnlyContentSchemeWithoutWhitespace() {
        assertTrue(LocalAudioImportRules.isContentUri("content://muse/audio/1"))
        assertFalse(LocalAudioImportRules.isContentUri("content://"))
        assertFalse(LocalAudioImportRules.isContentUri("file:///storage/music/a.flac"))
        assertFalse(LocalAudioImportRules.isContentUri("http://example.invalid/a.flac"))
        assertFalse(LocalAudioImportRules.isContentUri(" content://muse/audio/1"))
        assertFalse(LocalAudioImportRules.isContentUri("content://muse/audio 1"))
        assertFalse(LocalAudioImportRules.isContentUri(""))
    }

    @Test
    fun mimeRules_allowAudioOrUnknownAndRejectExplicitNonAudio() {
        assertNull(LocalAudioImportRules.normalizeMimeType(null))
        assertNull(LocalAudioImportRules.normalizeMimeType("   "))
        assertEquals("audio/mpeg", LocalAudioImportRules.normalizeMimeType("  audio/mpeg  "))

        assertTrue(LocalAudioImportRules.isAcceptableAudioMimeType(null))
        assertTrue(LocalAudioImportRules.isAcceptableAudioMimeType("audio/flac"))
        assertTrue(LocalAudioImportRules.isAcceptableAudioMimeType("AUDIO/MPEG"))
        assertFalse(LocalAudioImportRules.isAcceptableAudioMimeType("text/plain"))
        assertFalse(LocalAudioImportRules.isAcceptableAudioMimeType("video/mp4"))
        assertFalse(LocalAudioImportRules.isAcceptableAudioMimeType("application/pdf"))
    }

    @Test
    fun displayNameFallback_handlesMissingAndBlankNames() {
        assertEquals("Frost Glass.flac", LocalAudioImportRules.resolveDisplayName("  Frost Glass.flac  "))
        assertEquals("未命名音频", LocalAudioImportRules.resolveDisplayName(null))
        assertEquals("未命名音频", LocalAudioImportRules.resolveDisplayName("  "))
    }

    @Test
    fun titleFallback_prefersEmbeddedTitleThenDisplayName() {
        assertEquals("Embedded", LocalAudioImportRules.resolveTitleFallback(" Embedded ", "track.flac"))
        assertEquals("track.flac", LocalAudioImportRules.resolveTitleFallback(null, "track.flac"))
        assertEquals("track.flac", LocalAudioImportRules.resolveTitleFallback("   ", "track.flac"))
    }

    @Test
    fun durationParsing_returnsNullForMissingOrInvalidAndRejectsNegative() {
        assertNull(LocalAudioImportRules.parseDurationMs(null))
        assertNull(LocalAudioImportRules.parseDurationMs("  "))
        assertNull(LocalAudioImportRules.parseDurationMs("not-a-number"))
        assertNull(LocalAudioImportRules.parseDurationMs("-1"))
        assertNull(LocalAudioImportRules.parseDurationMs("12.5"))
        assertEquals(0L, LocalAudioImportRules.parseDurationMs("0"))
        assertEquals(225_000L, LocalAudioImportRules.parseDurationMs(" 225000 "))
    }
}
