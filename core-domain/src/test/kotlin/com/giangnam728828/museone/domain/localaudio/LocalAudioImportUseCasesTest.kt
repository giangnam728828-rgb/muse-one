package com.giangnam728828.museone.domain.localaudio

import com.giangnam728828.museone.domain.repository.LocalAudioRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAudioImportUseCasesTest {

    private val contentUri = "content://muse.test/audio/1"
    private val validSelection = LocalAudioSelection(
        contentUri = contentUri,
        hasReadGrant = true,
        isPersistable = true,
    )
    private val defaultMetadata = LocalAudioMetadata(
        displayName = "Frost Glass.flac",
        mimeType = "audio/flac",
        durationMs = 225_000L,
        titleFallback = "Frost Glass",
    )

    // ---------- ImportLocalAudioUseCase ----------

    @Test
    fun import_validSelection_persistsPermissionAndRegistersFile() = runBlocking {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline)
        val gateway = FakeUriPermissionGateway(timeline)
        val reader = FakeAudioMetadataReader().apply { result = DomainResult.Success(defaultMetadata) }
        val useCase = ImportLocalAudioUseCase(
            localAudioRepository = repository,
            uriPermissionGateway = gateway,
            audioMetadataReader = reader,
            audioIdGenerator = { "audio-fixed" },
            clock = { 1_700_000_000_000L },
        )

        val result = useCase(validSelection)

        val expected = LocalAudioFile(
            audioId = "audio-fixed",
            contentUri = contentUri,
            displayName = "Frost Glass.flac",
            mimeType = "audio/flac",
            durationMs = 225_000L,
            titleFallback = "Frost Glass",
            importedAtEpochMs = 1_700_000_000_000L,
        )
        assertEquals(DomainResult.Success(expected), result)
        assertEquals(1, gateway.takeCalls)
        assertEquals(0, gateway.releaseCalls)
        assertEquals(listOf(contentUri), reader.calls)
        assertEquals(listOf(expected), repository.registerCalls)
        assertEquals(1, repository.files.size)
        assertTrue(gateway.held.contains(contentUri))
    }

    @Test
    fun import_invalidContentUri_isRejectedWithoutSideEffects() = runBlocking {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline)
        val gateway = FakeUriPermissionGateway(timeline)
        val reader = FakeAudioMetadataReader()
        val useCase = ImportLocalAudioUseCase(repository, gateway, reader)

        val invalidSelections = listOf(
            validSelection.copy(contentUri = ""),
            validSelection.copy(contentUri = "   "),
            validSelection.copy(contentUri = "file:///storage/audio.flac"),
            validSelection.copy(contentUri = "http://example.invalid/audio.flac"),
            validSelection.copy(contentUri = "content://"),
            validSelection.copy(contentUri = "content://muse.test/a b"),
        )

        invalidSelections.forEach { selection ->
            val result = useCase(selection)
            assertTrue("Expected failure for ${selection.contentUri}", result is DomainResult.Failure)
            assertTrue((result as DomainResult.Failure).error is DomainError.InvalidInput)
        }
        assertEquals(0, gateway.takeCalls)
        assertEquals(0, gateway.releaseCalls)
        assertTrue(reader.calls.isEmpty())
        assertTrue(repository.registerCalls.isEmpty())
    }

    @Test
    fun import_missingReadGrantFlag_isRejected() = runBlocking {
        val timeline = mutableListOf<String>()
        val gateway = FakeUriPermissionGateway(timeline)
        val useCase = ImportLocalAudioUseCase(
            FakeLocalAudioRepository(timeline),
            gateway,
            FakeAudioMetadataReader(),
        )

        val result = useCase(validSelection.copy(hasReadGrant = false, isPersistable = true))

        assertTrue(result is DomainResult.Failure)
        assertTrue((result as DomainResult.Failure).error is DomainError.Unauthorized)
        assertEquals(0, gateway.takeCalls)
    }

    @Test
    fun import_missingPersistableFlag_isRejected() = runBlocking {
        val timeline = mutableListOf<String>()
        val gateway = FakeUriPermissionGateway(timeline)
        val useCase = ImportLocalAudioUseCase(
            FakeLocalAudioRepository(timeline),
            gateway,
            FakeAudioMetadataReader(),
        )

        val result = useCase(validSelection.copy(hasReadGrant = true, isPersistable = false))

        assertTrue(result is DomainResult.Failure)
        assertTrue((result as DomainResult.Failure).error is DomainError.Unauthorized)
        assertEquals(0, gateway.takeCalls)
    }

    @Test
    fun import_permissionTakeFailure_doesNotRegisterFile() = runBlocking {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline)
        val gateway = FakeUriPermissionGateway(timeline).apply {
            takeFailure = DomainError.Unauthorized("Unable to persist audio read permission")
        }
        val reader = FakeAudioMetadataReader()
        val useCase = ImportLocalAudioUseCase(repository, gateway, reader)

        val result = useCase(validSelection)

        assertTrue(result is DomainResult.Failure)
        assertTrue((result as DomainResult.Failure).error is DomainError.Unauthorized)
        assertTrue(repository.registerCalls.isEmpty())
        assertTrue(reader.calls.isEmpty())
        assertEquals(0, gateway.releaseCalls)
        assertFalse(gateway.held.contains(contentUri))
    }

    @Test
    fun import_metadataFailure_releasesAcquiredPermission() = runBlocking {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline)
        val gateway = FakeUriPermissionGateway(timeline)
        val reader = FakeAudioMetadataReader().apply {
            result = DomainResult.Failure(DomainError.Unavailable("Audio file is not accessible"))
        }
        val useCase = ImportLocalAudioUseCase(repository, gateway, reader)

        val result = useCase(validSelection)

        assertTrue(result is DomainResult.Failure)
        assertEquals(1, gateway.takeCalls)
        assertEquals(1, gateway.releaseCalls)
        assertFalse(gateway.held.contains(contentUri))
        assertTrue(repository.registerCalls.isEmpty())
    }

    @Test
    fun import_registerFailure_releasesAcquiredPermission() = runBlocking {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline).apply {
            registerFailure = DomainError.Unavailable("Local audio storage unavailable")
        }
        val gateway = FakeUriPermissionGateway(timeline)
        val reader = FakeAudioMetadataReader().apply { result = DomainResult.Success(defaultMetadata) }
        val useCase = ImportLocalAudioUseCase(repository, gateway, reader)

        val result = useCase(validSelection)

        assertTrue(result is DomainResult.Failure)
        assertEquals(1, repository.registerCalls.size)
        assertEquals(1, gateway.releaseCalls)
        assertFalse(gateway.held.contains(contentUri))
        assertTrue(repository.files.isEmpty())
    }

    @Test
    fun import_cleanupFailure_doesNotMaskOriginalFailure() = runBlocking {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline)
        val gateway = FakeUriPermissionGateway(timeline).apply {
            releaseFailure = DomainError.Unavailable("Unable to release audio read permission")
        }
        val reader = FakeAudioMetadataReader().apply {
            result = DomainResult.Failure(DomainError.Unavailable("Audio file is not accessible"))
        }
        val useCase = ImportLocalAudioUseCase(repository, gateway, reader)

        val result = useCase(validSelection)

        assertEquals(1, gateway.releaseCalls)
        assertTrue(result is DomainResult.Failure)
        val message = (result as DomainResult.Failure).error.message
        assertNotNull(message)
        assertFalse(message.contains(contentUri))
        assertFalse(message.contains("Frost Glass"))
        assertFalse(message.contains("muse.test"))
    }

    @Test
    fun import_duplicateContentUri_reusesExistingRecordWithoutNewRegistration() = runBlocking {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline)
        val gateway = FakeUriPermissionGateway(timeline)
        val reader = FakeAudioMetadataReader().apply { result = DomainResult.Success(defaultMetadata) }
        val useCase = ImportLocalAudioUseCase(
            localAudioRepository = repository,
            uriPermissionGateway = gateway,
            audioMetadataReader = reader,
            audioIdGenerator = { "audio-first" },
        )

        val first = (useCase(validSelection) as DomainResult.Success).value
        val second = (useCase(validSelection) as DomainResult.Success).value

        assertEquals(first, second)
        assertEquals("audio-first", second.audioId)
        assertEquals(1, repository.registerCalls.size)
        assertEquals(1, repository.files.size)
        assertEquals(1, gateway.takeCalls)
        assertEquals(1, reader.calls.size)
        assertEquals(0, gateway.releaseCalls)
    }

    @Test
    fun import_existingRecordWithLostPermission_retakesPermissionAndReusesRecord() = runBlocking {
        val timeline = mutableListOf<String>()
        val existing = LocalAudioFile(
            audioId = "audio-existing",
            contentUri = contentUri,
            displayName = "Existing.flac",
            mimeType = "audio/flac",
            durationMs = 30_000L,
            titleFallback = "Existing",
            importedAtEpochMs = 100L,
        )
        val repository = FakeLocalAudioRepository(timeline).apply { files[existing.audioId] = existing }
        val gateway = FakeUriPermissionGateway(timeline)
        val reader = FakeAudioMetadataReader()
        val useCase = ImportLocalAudioUseCase(
            localAudioRepository = repository,
            uriPermissionGateway = gateway,
            audioMetadataReader = reader,
        )

        val result = useCase(validSelection)

        assertEquals(DomainResult.Success(existing), result)
        assertEquals(1, gateway.takeCalls)
        assertTrue(gateway.held.contains(contentUri))
        assertEquals(0, gateway.releaseCalls)
        assertTrue(reader.calls.isEmpty())
        assertTrue(repository.registerCalls.isEmpty())
        assertEquals(1, repository.files.size)
    }

    @Test
    fun import_concurrentSameUri_createsSingleRecord() = runBlocking {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline)
        val gateway = FakeUriPermissionGateway(timeline)
        val readerGate = CompletableDeferred<Unit>()
        val readerStarted = CompletableDeferred<Unit>()
        val reader = FakeAudioMetadataReader().apply {
            result = DomainResult.Success(defaultMetadata)
            gate = readerGate
            onReadStarted = readerStarted
        }
        var sequence = 0
        val useCase = ImportLocalAudioUseCase(
            localAudioRepository = repository,
            uriPermissionGateway = gateway,
            audioMetadataReader = reader,
            audioIdGenerator = { "audio-${++sequence}" },
        )

        val first = async { useCase(validSelection) }
        readerStarted.await()
        val second = async { useCase(validSelection) }
        yield()
        readerGate.complete(Unit)

        val firstResult = first.await()
        val secondResult = second.await()

        assertTrue(firstResult is DomainResult.Success)
        assertTrue(secondResult is DomainResult.Success)
        assertEquals(
            (firstResult as DomainResult.Success).value.audioId,
            (secondResult as DomainResult.Success).value.audioId,
        )
        assertEquals(1, repository.registerCalls.size)
        assertEquals(1, repository.files.size)
        assertEquals(1, reader.calls.size)
        assertEquals(1, gateway.takeCalls)
    }

    @Test
    fun import_cancellationAfterPermission_releasesPermissionAndRethrowsCancellation() = runBlocking {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline)
        val gateway = FakeUriPermissionGateway(timeline)
        val readerStarted = CompletableDeferred<Unit>()
        val never = CompletableDeferred<Unit>()
        val reader = FakeAudioMetadataReader().apply {
            gate = never
            onReadStarted = readerStarted
        }
        val useCase = ImportLocalAudioUseCase(repository, gateway, reader)

        val deferred = async { useCase(validSelection) }
        readerStarted.await()
        assertTrue(gateway.held.contains(contentUri))

        deferred.cancel()
        val thrown = runCatching { deferred.await() }.exceptionOrNull()

        assertTrue("Expected cancellation but was $thrown", thrown is CancellationException)
        assertEquals(1, gateway.releaseCalls)
        assertFalse(gateway.held.contains(contentUri))
        assertTrue(repository.registerCalls.isEmpty())
    }

    @Test
    fun import_metadataBlankValues_applySafeFallbacks() = runBlocking {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline)
        val gateway = FakeUriPermissionGateway(timeline)
        val reader = FakeAudioMetadataReader().apply {
            result = DomainResult.Success(
                LocalAudioMetadata(
                    displayName = "   ",
                    mimeType = "   ",
                    durationMs = -5L,
                    titleFallback = "  ",
                ),
            )
        }
        val useCase = ImportLocalAudioUseCase(
            localAudioRepository = repository,
            uriPermissionGateway = gateway,
            audioMetadataReader = reader,
            audioIdGenerator = { "audio-fallback" },
            clock = { 50L },
        )

        val result = (useCase(validSelection) as DomainResult.Success).value

        assertEquals("未命名音频", result.displayName)
        assertEquals("未命名音频", result.titleFallback)
        assertNull(result.mimeType)
        assertNull(result.durationMs)
        assertEquals(50L, result.importedAtEpochMs)
    }

    // ---------- RemoveLocalAudioUseCase ----------

    @Test
    fun remove_releasesPermissionBeforeDeletingRecord() = runBlocking {
        val timeline = mutableListOf<String>()
        val existing = audioFile("audio-1")
        val repository = FakeLocalAudioRepository(timeline).apply { files[existing.audioId] = existing }
        val gateway = FakeUriPermissionGateway(timeline).apply { held += existing.contentUri }
        val useCase = RemoveLocalAudioUseCase(repository, gateway)

        val result = useCase("audio-1")

        assertEquals(DomainResult.Success(Unit), result)
        val releaseIndex = timeline.indexOf("release:${existing.contentUri}")
        val removeIndex = timeline.indexOf("remove:audio-1")
        assertTrue("Expected release before remove, timeline=$timeline", releaseIndex >= 0)
        assertTrue("Expected release before remove, timeline=$timeline", removeIndex > releaseIndex)
        assertFalse(gateway.held.contains(existing.contentUri))
        assertTrue(repository.files.isEmpty())
    }

    @Test
    fun remove_permissionReleaseFailure_keepsDatabaseRecord() = runBlocking {
        val timeline = mutableListOf<String>()
        val existing = audioFile("audio-1")
        val repository = FakeLocalAudioRepository(timeline).apply { files[existing.audioId] = existing }
        val gateway = FakeUriPermissionGateway(timeline).apply {
            held += existing.contentUri
            releaseFailure = DomainError.Unavailable("Unable to release audio read permission")
        }
        val useCase = RemoveLocalAudioUseCase(repository, gateway)

        val result = useCase("audio-1")

        assertTrue(result is DomainResult.Failure)
        assertTrue(repository.removeCalls.isEmpty())
        assertEquals(existing, repository.files["audio-1"])
        assertEquals(1, gateway.releaseCalls)
    }

    @Test
    fun remove_permissionAlreadyAbsent_treatedAsIdempotentSuccessAndDeletesRecord() = runBlocking {
        val timeline = mutableListOf<String>()
        val existing = audioFile("audio-1")
        val repository = FakeLocalAudioRepository(timeline).apply { files[existing.audioId] = existing }
        val gateway = FakeUriPermissionGateway(timeline)
        val useCase = RemoveLocalAudioUseCase(repository, gateway)

        val result = useCase("audio-1")

        assertEquals(DomainResult.Success(Unit), result)
        assertEquals(0, gateway.releaseCalls)
        assertEquals(listOf("audio-1"), repository.removeCalls)
        assertTrue(repository.files.isEmpty())
    }

    @Test
    fun remove_databaseFailureAfterRelease_allowsRetryWhenPermissionAlreadyAbsent() = runBlocking {
        val timeline = mutableListOf<String>()
        val existing = audioFile("audio-1")
        val repository = FakeLocalAudioRepository(timeline).apply {
            files[existing.audioId] = existing
            removeFailure = DomainError.Unavailable("Local audio storage unavailable")
        }
        val gateway = FakeUriPermissionGateway(timeline).apply { held += existing.contentUri }
        val useCase = RemoveLocalAudioUseCase(repository, gateway)

        val first = useCase("audio-1")
        assertTrue(first is DomainResult.Failure)
        assertTrue(repository.files.containsKey("audio-1"))
        assertEquals(1, gateway.releaseCalls)
        assertFalse(gateway.held.contains(existing.contentUri))

        repository.removeFailure = null
        val second = useCase("audio-1")

        assertEquals(DomainResult.Success(Unit), second)
        assertEquals(1, gateway.releaseCalls)
        assertEquals(listOf("audio-1", "audio-1"), repository.removeCalls)
        assertTrue(repository.files.isEmpty())
    }

    @Test
    fun remove_releaseThrowsUnexpectedError_returnsGenericFailureAndKeepsRecord() = runBlocking {
        val timeline = mutableListOf<String>()
        val existing = audioFile("audio-1")
        val repository = FakeLocalAudioRepository(timeline).apply { files[existing.audioId] = existing }
        val gateway = FakeUriPermissionGateway(timeline).apply {
            held += existing.contentUri
            releaseThrows = IllegalStateException("raw platform error containing $contentUri")
        }
        val useCase = RemoveLocalAudioUseCase(repository, gateway)

        val result = useCase("audio-1")

        assertTrue(result is DomainResult.Failure)
        val error = (result as DomainResult.Failure).error
        assertEquals("Unable to release audio read permission", error.message)
        assertFalse(error.message.contains(contentUri))
        assertTrue(repository.files.containsKey("audio-1"))
        assertTrue(repository.removeCalls.isEmpty())
    }

    @Test
    fun remove_missingAudioIdOrBlank_returnsFailureWithoutGatewayAccess() = runBlocking {
        val timeline = mutableListOf<String>()
        val repository = FakeLocalAudioRepository(timeline)
        val gateway = FakeUriPermissionGateway(timeline)
        val useCase = RemoveLocalAudioUseCase(repository, gateway)

        val blank = useCase("  ")
        assertTrue(blank is DomainResult.Failure)
        assertTrue((blank as DomainResult.Failure).error is DomainError.InvalidInput)

        val missing = useCase("missing-audio")
        assertTrue(missing is DomainResult.Failure)
        assertTrue((missing as DomainResult.Failure).error is DomainError.NotFound)

        assertEquals(0, gateway.hasCalls)
        assertEquals(0, gateway.releaseCalls)
        assertTrue(repository.removeCalls.isEmpty())
    }

    private fun audioFile(audioId: String): LocalAudioFile = LocalAudioFile(
        audioId = audioId,
        contentUri = "content://muse.test/audio/$audioId",
        displayName = "$audioId.flac",
        mimeType = "audio/flac",
        durationMs = 180_000L,
        titleFallback = "Track $audioId",
        importedAtEpochMs = 100L,
    )

    private class FakeLocalAudioRepository(
        private val timeline: MutableList<String> = mutableListOf(),
    ) : LocalAudioRepository {
        val files = linkedMapOf<String, LocalAudioFile>()
        val registerCalls = mutableListOf<LocalAudioFile>()
        val removeCalls = mutableListOf<String>()
        var registerFailure: DomainError? = null
        var removeFailure: DomainError? = null

        override suspend fun registerAudioFile(audioFile: LocalAudioFile): DomainResult<LocalAudioFile> {
            registerCalls += audioFile
            registerFailure?.let { return DomainResult.Failure(it) }
            if (files.containsKey(audioFile.audioId)) {
                return DomainResult.Success(files.getValue(audioFile.audioId))
            }
            files[audioFile.audioId] = audioFile
            return DomainResult.Success(audioFile)
        }

        override suspend fun getAudioFile(audioId: String): DomainResult<LocalAudioFile> {
            timeline += "get:$audioId"
            val file = files[audioId]
            return if (file != null) {
                DomainResult.Success(file)
            } else {
                DomainResult.Failure(DomainError.NotFound("Audio file not found"))
            }
        }

        override suspend fun findAudioFileByContentUri(contentUri: String): DomainResult<LocalAudioFile?> {
            timeline += "findByUri:$contentUri"
            return DomainResult.Success(files.values.firstOrNull { it.contentUri == contentUri })
        }

        override fun observeAudioFiles(): Flow<DomainResult<List<LocalAudioFile>>> =
            flowOf(DomainResult.Success(files.values.toList()))

        override suspend fun removeAudioFile(audioId: String): DomainResult<Unit> {
            timeline += "remove:$audioId"
            removeCalls += audioId
            removeFailure?.let { return DomainResult.Failure(it) }
            return if (files.remove(audioId) != null) {
                DomainResult.Success(Unit)
            } else {
                DomainResult.Failure(DomainError.NotFound("Audio file not found"))
            }
        }
    }

    private class FakeUriPermissionGateway(
        private val timeline: MutableList<String> = mutableListOf(),
    ) : UriPermissionGateway {
        val held = mutableSetOf<String>()
        var takeCalls = 0
        var releaseCalls = 0
        var hasCalls = 0
        var takeFailure: DomainError? = null
        var releaseFailure: DomainError? = null
        var takeThrows: Throwable? = null
        var releaseThrows: Throwable? = null

        override fun hasPersistedReadPermission(contentUri: String): Boolean {
            hasCalls += 1
            timeline += "has:$contentUri"
            return contentUri in held
        }

        override fun takePersistedReadPermission(contentUri: String): DomainResult<Unit> {
            takeCalls += 1
            timeline += "take:$contentUri"
            takeThrows?.let { throw it }
            takeFailure?.let { return DomainResult.Failure(it) }
            held += contentUri
            return DomainResult.Success(Unit)
        }

        override fun releasePersistedReadPermission(contentUri: String): DomainResult<Unit> {
            releaseCalls += 1
            timeline += "release:$contentUri"
            releaseThrows?.let { throw it }
            releaseFailure?.let { return DomainResult.Failure(it) }
            held -= contentUri
            return DomainResult.Success(Unit)
        }
    }

    private class FakeAudioMetadataReader : AudioMetadataReader {
        val calls = mutableListOf<String>()
        var result: DomainResult<LocalAudioMetadata> =
            DomainResult.Failure(DomainError.Unavailable("metadata not configured"))
        var throwable: Throwable? = null
        var gate: CompletableDeferred<Unit>? = null
        var onReadStarted: CompletableDeferred<Unit>? = null

        override suspend fun readMetadata(contentUri: String): DomainResult<LocalAudioMetadata> {
            calls += contentUri
            onReadStarted?.complete(Unit)
            gate?.await()
            throwable?.let { throw it }
            return result
        }
    }
}
