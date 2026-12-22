package com.giangnam728828.museone.coreadapters.localaudio

import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidUriPermissionGatewayTest {

    private val uri = "content://muse.test/audio/1"

    @Test
    fun hasPersistedReadPermission_checksRecordedReadPermissionsOnly() {
        val operations = FakeUriPermissionOperations().apply { held += uri }
        val gateway = AndroidUriPermissionGateway(operations)

        assertEquals(DomainResult.Success(true), gateway.hasPersistedReadPermission(uri))
        assertEquals(
            DomainResult.Success(false),
            gateway.hasPersistedReadPermission("content://muse.test/audio/other"),
        )
        assertEquals(DomainResult.Success(false), gateway.hasPersistedReadPermission("file:///storage/a.flac"))
        assertEquals(DomainResult.Success(false), gateway.hasPersistedReadPermission("content://muse.test/audio 1"))
    }

    @Test
    fun hasPersistedReadPermission_returnsGenericFailureOnPlatformException() {
        val operations = FakeUriPermissionOperations()
        val gateway = AndroidUriPermissionGateway(operations)

        operations.listThrows = SecurityException("raw denied $uri")
        val securityResult = gateway.hasPersistedReadPermission(uri)
        assertTrue(securityResult is DomainResult.Failure)
        val securityError = (securityResult as DomainResult.Failure).error
        assertTrue(securityError is DomainError.Unavailable)
        assertEquals("Unable to check audio read permission", securityError.message)
        assertFalse(securityError.message.contains(uri))
        assertFalse(securityError.message.contains("raw denied"))

        operations.listThrows = IllegalStateException("raw broken $uri")
        val otherResult = gateway.hasPersistedReadPermission(uri)
        assertTrue(otherResult is DomainResult.Failure)
        val otherError = (otherResult as DomainResult.Failure).error
        assertTrue(otherError is DomainError.Unavailable)
        assertEquals("Unable to check audio read permission", otherError.message)
        assertFalse(otherError.message.contains(uri))
        assertFalse(otherError.message.contains("raw broken"))
    }

    @Test
    fun releasePersistedReadPermission_checkFailure_stopsWithoutReleasing() {
        val operations = FakeUriPermissionOperations().apply {
            held += uri
            listThrows = IllegalStateException("raw broken $uri")
        }
        val gateway = AndroidUriPermissionGateway(operations)

        val result = gateway.releasePersistedReadPermission(uri)

        assertTrue(result is DomainResult.Failure)
        val error = (result as DomainResult.Failure).error
        assertTrue(error is DomainError.Unavailable)
        assertEquals("Unable to check audio read permission", error.message)
        assertFalse(error.message.contains(uri))
        assertFalse(error.message.contains("raw broken"))
        assertTrue(operations.releaseCalls.isEmpty())
        assertTrue(operations.held.contains(uri))
    }

    @Test
    fun takePersistedReadPermission_requestsReadOnlyPermission() {
        val operations = FakeUriPermissionOperations()
        val gateway = AndroidUriPermissionGateway(operations)

        val result = gateway.takePersistedReadPermission(uri)

        assertEquals(DomainResult.Success(Unit), result)
        assertEquals(listOf(uri), operations.takeCalls)
        assertEquals(1, operations.held.size)
        assertEquals(listOf(uri), operations.held)
    }

    @Test
    fun takePersistedReadPermission_mapsFailuresToGenericErrors() {
        val operations = FakeUriPermissionOperations()
        val gateway = AndroidUriPermissionGateway(operations)

        operations.takeThrows = SecurityException("raw message $uri")
        val securityResult = gateway.takePersistedReadPermission(uri)
        assertTrue(securityResult is DomainResult.Failure)
        val securityError = (securityResult as DomainResult.Failure).error
        assertTrue(securityError is DomainError.Unauthorized)
        assertEquals("Unable to persist audio read permission", securityError.message)
        assertFalse(securityError.message.contains(uri))
        assertFalse(securityError.message.contains("raw message"))

        operations.takeThrows = IllegalStateException("raw platform error")
        val otherResult = gateway.takePersistedReadPermission(uri)
        assertTrue(otherResult is DomainResult.Failure)
        val otherError = (otherResult as DomainResult.Failure).error
        assertTrue(otherError is DomainError.Unavailable)
        assertEquals("Unable to persist audio read permission", otherError.message)
    }

    @Test
    fun takePersistedReadPermission_rejectsInvalidUriWithoutCallingPlatform() {
        val operations = FakeUriPermissionOperations()
        val gateway = AndroidUriPermissionGateway(operations)

        val result = gateway.takePersistedReadPermission("file:///storage/audio.flac")

        assertTrue(result is DomainResult.Failure)
        assertTrue((result as DomainResult.Failure).error is DomainError.InvalidInput)
        assertTrue(operations.takeCalls.isEmpty())
    }

    @Test
    fun releasePersistedReadPermission_isIdempotentWhenPermissionAlreadyAbsent() {
        val operations = FakeUriPermissionOperations()
        val gateway = AndroidUriPermissionGateway(operations)

        val result = gateway.releasePersistedReadPermission(uri)

        assertEquals(DomainResult.Success(Unit), result)
        assertTrue(operations.releaseCalls.isEmpty())
    }

    @Test
    fun releasePersistedReadPermission_releasesHeldReadPermission() {
        val operations = FakeUriPermissionOperations().apply { held += uri }
        val gateway = AndroidUriPermissionGateway(operations)

        val result = gateway.releasePersistedReadPermission(uri)

        assertEquals(DomainResult.Success(Unit), result)
        assertEquals(listOf(uri), operations.releaseCalls)
        assertFalse(operations.held.contains(uri))
    }

    @Test
    fun releasePersistedReadPermission_toleratesSecurityExceptionWhenGrantAlreadyGone() {
        val operations = FakeUriPermissionOperations().apply {
            held += uri
            releaseThrows = SecurityException("already gone")
            removeOnReleaseFailure = true
        }
        val gateway = AndroidUriPermissionGateway(operations)

        val result = gateway.releasePersistedReadPermission(uri)

        assertEquals(DomainResult.Success(Unit), result)
        assertEquals(listOf(uri), operations.releaseCalls)
    }

    @Test
    fun releasePersistedReadPermission_reportsFailureWhenGrantStillHeld() {
        val operations = FakeUriPermissionOperations().apply {
            held += uri
            releaseThrows = SecurityException("cannot release")
        }
        val gateway = AndroidUriPermissionGateway(operations)

        val result = gateway.releasePersistedReadPermission(uri)

        assertTrue(result is DomainResult.Failure)
        val error = (result as DomainResult.Failure).error
        assertTrue(error is DomainError.Unavailable)
        assertEquals("Unable to release audio read permission", error.message)
        assertFalse(error.message.contains(uri))
    }

    private class FakeUriPermissionOperations : UriPermissionOperations {
        val held = mutableListOf<String>()
        val takeCalls = mutableListOf<String>()
        val releaseCalls = mutableListOf<String>()
        var listThrows: Throwable? = null
        var takeThrows: Throwable? = null
        var releaseThrows: Throwable? = null
        var removeOnReleaseFailure = false

        override fun persistedReadPermissionUris(): List<String> {
            listThrows?.let { throw it }
            return held.toList()
        }

        override fun takeReadPermission(contentUri: String) {
            takeCalls += contentUri
            takeThrows?.let { throw it }
            held += contentUri
        }

        override fun releaseReadPermission(contentUri: String) {
            releaseCalls += contentUri
            releaseThrows?.let { error ->
                if (removeOnReleaseFailure) held.remove(contentUri)
                throw error
            }
            held.remove(contentUri)
        }
    }
}
