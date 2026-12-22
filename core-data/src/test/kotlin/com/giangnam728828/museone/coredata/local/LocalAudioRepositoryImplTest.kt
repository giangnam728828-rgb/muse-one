package com.giangnam728828.museone.coredata.local

import com.giangnam728828.museone.domain.localaudio.LocalAudioFile
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAudioRepositoryImplTest {

    @Test
    fun registerAudioFile_persistsAndCanBeQueried() = runBlocking {
        val dao = FakeLocalAudioFileDao()
        val repository = createRepository(dao)
        val file = audioFile("audio-001", importedAt = 1_000L)

        assertEquals(DomainResult.Success(file), repository.registerAudioFile(file))
        assertEquals(DomainResult.Success(file), repository.getAudioFile("audio-001"))
        assertEquals(DomainResult.Success(listOf(file)), repository.observeAudioFiles().first())
    }

    @Test
    fun registerAudioFile_duplicateAudioIdIsIdempotentAndPreservesFirstMetadata() = runBlocking {
        val dao = FakeLocalAudioFileDao()
        val repository = createRepository(dao)
        val original = audioFile("audio-001", importedAt = 1_000L)
        val duplicate = original.copy(displayName = "Changed Name", importedAtEpochMs = 2_000L)

        assertEquals(DomainResult.Success(original), repository.registerAudioFile(original))
        assertEquals(DomainResult.Success(original), repository.registerAudioFile(duplicate))

        assertEquals(2, dao.insertCalls)
        assertEquals(DomainResult.Success(original), repository.getAudioFile("audio-001"))
        assertEquals(1, repository.observeAudioFiles().first().requireSuccess().size)
    }

    @Test
    fun observeAudioFiles_isSortedByImportedAtDescThenAudioIdDesc() = runBlocking {
        val dao = FakeLocalAudioFileDao()
        val repository = createRepository(dao)
        val first = audioFile("audio-a", importedAt = 100L)
        val second = audioFile("audio-b", importedAt = 200L)
        val third = audioFile("audio-c", importedAt = 200L)

        repository.registerAudioFile(first)
        repository.registerAudioFile(second)
        repository.registerAudioFile(third)

        assertEquals(
            listOf(third, second, first),
            repository.observeAudioFiles().first().requireSuccess(),
        )
    }

    @Test
    fun getAndRemove_handleMissingAndBlankInputs() = runBlocking {
        val repository = createRepository(FakeLocalAudioFileDao())

        assertTrue(repository.getAudioFile("missing") is DomainResult.Failure)
        assertTrue(
            (repository.getAudioFile("missing") as DomainResult.Failure).error is DomainError.NotFound,
        )
        assertTrue(repository.getAudioFile("   ") is DomainResult.Failure)
        assertTrue(
            (repository.getAudioFile("   ") as DomainResult.Failure).error is DomainError.InvalidInput,
        )

        assertTrue(repository.removeAudioFile("missing") is DomainResult.Failure)
        assertTrue(
            (repository.removeAudioFile("missing") as DomainResult.Failure).error is DomainError.NotFound,
        )
        assertTrue(repository.removeAudioFile("   ") is DomainResult.Failure)
        assertTrue(
            (repository.removeAudioFile("   ") as DomainResult.Failure).error is DomainError.InvalidInput,
        )
    }

    @Test
    fun removeAudioFile_deletesRecordAndFlowReflectsChange() = runBlocking {
        val dao = FakeLocalAudioFileDao()
        val repository = createRepository(dao)
        val file = audioFile("audio-001", importedAt = 1_000L)
        repository.registerAudioFile(file)

        assertEquals(DomainResult.Success(Unit), repository.removeAudioFile("audio-001"))

        assertEquals(DomainResult.Success(emptyList<LocalAudioFile>()), repository.observeAudioFiles().first())
        assertTrue(repository.getAudioFile("audio-001") is DomainResult.Failure)
        assertEquals(1, dao.deleteCalls)
    }

    @Test
    fun findAudioFileByContentUri_returnsExactMatchOrNull() = runBlocking {
        val dao = FakeLocalAudioFileDao()
        val repository = createRepository(dao)
        val file = audioFile("audio-001", importedAt = 1_000L)
        repository.registerAudioFile(file)

        assertEquals(DomainResult.Success(file), repository.findAudioFileByContentUri(file.contentUri))
        assertEquals(
            DomainResult.Success(null),
            repository.findAudioFileByContentUri("${file.contentUri}-other"),
        )
        assertEquals(
            DomainResult.Success(null),
            repository.findAudioFileByContentUri("content://muse/audio/missing"),
        )

        val blank = repository.findAudioFileByContentUri("   ")
        assertTrue(blank is DomainResult.Failure)
        assertTrue((blank as DomainResult.Failure).error is DomainError.InvalidInput)
    }

    @Test
    fun findAudioFileByContentUri_mapsStorageErrorAndPropagatesCancellation() = runBlocking {
        val dao = FakeLocalAudioFileDao()
        val repository = createRepository(dao)
        val cause = IllegalStateException("disk failure")

        dao.findByContentUriError = cause
        assertUnavailableWithCause(
            repository.findAudioFileByContentUri("content://muse/audio/1"),
            cause,
        )

        val cancellation = CancellationException("cancelled")
        dao.findByContentUriError = cancellation
        val thrown = runCatching {
            repository.findAudioFileByContentUri("content://muse/audio/1")
        }.exceptionOrNull()
        assertTrue(thrown is CancellationException)
    }

    @Test
    fun registerAudioFile_runsInsideTransaction() = runBlocking {
        val dao = FakeLocalAudioFileDao()
        val runner = CountingTransactionRunner()
        val repository = LocalAudioRepositoryImpl(dao, runner)

        repository.registerAudioFile(audioFile("audio-001", importedAt = 1L))

        assertEquals(1, runner.transactionCount)
    }

    @Test
    fun storageExceptions_areMappedToUnavailable() = runBlocking {
        val dao = FakeLocalAudioFileDao()
        val repository = createRepository(dao)
        val failureCause = IllegalStateException("disk failure")

        dao.findByError = failureCause
        val getResult = repository.getAudioFile("audio-001")
        assertUnavailableWithCause(getResult, failureCause)

        dao.insertError = failureCause
        val registerResult = repository.registerAudioFile(audioFile("audio-001", importedAt = 1L))
        assertUnavailableWithCause(registerResult, failureCause)

        dao.deleteError = failureCause
        val removeResult = repository.removeAudioFile("audio-001")
        assertUnavailableWithCause(removeResult, failureCause)

        dao.observeError = failureCause
        val observeResult = repository.observeAudioFiles().first()
        assertUnavailableWithCause(observeResult, failureCause)
    }

    @Test
    fun cancellationException_isPropagatedForSuspendAndFlowOperations() = runBlocking {
        val dao = FakeLocalAudioFileDao()
        val repository = createRepository(dao)
        val cancellation = CancellationException("cancelled")

        dao.findByError = cancellation
        val getThrown = runCatching { repository.getAudioFile("audio-001") }.exceptionOrNull()
        assertTrue(getThrown is CancellationException)

        dao.observeError = cancellation
        val flowThrown = runCatching { repository.observeAudioFiles().first() }.exceptionOrNull()
        assertTrue(flowThrown is CancellationException)
    }

    private fun createRepository(dao: FakeLocalAudioFileDao): LocalAudioRepositoryImpl =
        LocalAudioRepositoryImpl(dao, DirectTransactionRunner)

    private fun assertUnavailableWithCause(result: DomainResult<*>, cause: Throwable) {
        assertTrue("Expected failure but was $result", result is DomainResult.Failure)
        val error = (result as DomainResult.Failure).error
        assertTrue("Expected Unavailable but was $error", error is DomainError.Unavailable)
        assertEquals("Local audio storage unavailable", (error as DomainError.Unavailable).message)
        assertEquals(cause, error.cause)
    }

    private fun audioFile(audioId: String, importedAt: Long): LocalAudioFile = LocalAudioFile(
        audioId = audioId,
        contentUri = "content://muse/audio/$audioId",
        displayName = "$audioId.flac",
        mimeType = "audio/flac",
        durationMs = 120_000L,
        titleFallback = "Track $audioId",
        importedAtEpochMs = importedAt,
    )

    private fun <T> DomainResult<T>.requireSuccess(): T = (this as DomainResult.Success).value

    private class FakeLocalAudioFileDao : LocalAudioFileDao {
        private val state = MutableStateFlow<List<LocalAudioFileEntity>>(emptyList())
        var insertCalls = 0
        var deleteCalls = 0
        var findByError: Throwable? = null
        var findByContentUriError: Throwable? = null
        var insertError: Throwable? = null
        var deleteError: Throwable? = null
        var observeError: Throwable? = null

        override suspend fun findByAudioId(audioId: String): LocalAudioFileEntity? {
            findByError?.let { throw it }
            return state.value.firstOrNull { it.audioId == audioId }
        }

        override suspend fun findByContentUri(contentUri: String): LocalAudioFileEntity? {
            findByContentUriError?.let { throw it }
            return state.value.firstOrNull { it.contentUri == contentUri }
        }

        override suspend fun insert(entity: LocalAudioFileEntity): Long {
            insertCalls += 1
            insertError?.let { throw it }
            if (state.value.any { it.audioId == entity.audioId }) return -1L
            state.value = (state.value + entity).sortedWith(
                compareByDescending<LocalAudioFileEntity> { it.importedAtEpochMs }.thenByDescending { it.audioId },
            )
            return 1L
        }

        override suspend fun deleteByAudioId(audioId: String): Int {
            deleteCalls += 1
            deleteError?.let { throw it }
            val remaining = state.value.filterNot { it.audioId == audioId }
            val existed = remaining.size != state.value.size
            state.value = remaining
            return if (existed) 1 else 0
        }

        override fun observeAll(): Flow<List<LocalAudioFileEntity>> {
            observeError?.let { error -> return flow { throw error } }
            return state
        }
    }

    private object DirectTransactionRunner : LocalAudioTransactionRunner {
        override suspend fun <T> runInTransaction(block: suspend () -> T): T = block()
    }

    private class CountingTransactionRunner : LocalAudioTransactionRunner {
        var transactionCount = 0
        override suspend fun <T> runInTransaction(block: suspend () -> T): T {
            transactionCount += 1
            return block()
        }
    }
}
