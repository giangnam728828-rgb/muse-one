package com.giangnam728828.museone.ui.localaudio

import com.giangnam728828.museone.domain.localaudio.AudioMetadataReader
import com.giangnam728828.museone.domain.localaudio.ImportLocalAudioUseCase
import com.giangnam728828.museone.domain.localaudio.LocalAudioFile
import com.giangnam728828.museone.domain.localaudio.LocalAudioMetadata
import com.giangnam728828.museone.domain.localaudio.LocalAudioOperationCoordinator
import com.giangnam728828.museone.domain.localaudio.LocalAudioSelection
import com.giangnam728828.museone.domain.localaudio.RemoveLocalAudioUseCase
import com.giangnam728828.museone.domain.localaudio.UriPermissionGateway
import com.giangnam728828.museone.domain.playback.LocalAudioPlaybackResourceReleaser
import com.giangnam728828.museone.domain.repository.LocalAudioRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocalAudioViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val contentUri = "content://muse.test/audio/1"

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun selection(uri: String = contentUri): LocalAudioSelection = LocalAudioSelection(
        contentUri = uri,
        hasReadGrant = true,
        isPersistable = true,
    )

    private fun audioFile(
        audioId: String,
        contentUri: String = "content://muse.test/audio/$audioId",
    ): LocalAudioFile = LocalAudioFile(
        audioId = audioId,
        contentUri = contentUri,
        displayName = "$audioId.flac",
        mimeType = "audio/flac",
        durationMs = 120_000L,
        titleFallback = "Track $audioId",
        importedAtEpochMs = 1_000L,
    )

    private fun createViewModel(
        repository: FakeLocalAudioRepository,
        gateway: FakeUriPermissionGateway = FakeUriPermissionGateway(),
        reader: FakeAudioMetadataReader = FakeAudioMetadataReader(),
    ): LocalAudioViewModel {
        var sequence = 0
        val coordinator = LocalAudioOperationCoordinator()
        return LocalAudioViewModel(
            importLocalAudioUseCase = ImportLocalAudioUseCase(
                localAudioRepository = repository,
                uriPermissionGateway = gateway,
                audioMetadataReader = reader,
                coordinator = coordinator,
                audioIdGenerator = { "audio-${++sequence}" },
                clock = { 5_000L },
            ),
            removeLocalAudioUseCase = RemoveLocalAudioUseCase(repository, gateway, NoOpPlaybackResourceReleaser, coordinator),
            localAudioRepository = repository,
        )
    }

    private fun TestScope.collectUiStates(viewModel: LocalAudioViewModel): MutableList<LocalAudioUiState> {
        val states = mutableListOf<LocalAudioUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { states += it }
        }
        return states
    }

    @Test
    fun initialState_isLoadingWithIdleOperations() = runTest(testDispatcher) {
        val viewModel = createViewModel(FakeLocalAudioRepository())

        assertEquals(LocalAudioUiState(), viewModel.uiState.value)
        assertEquals(LocalAudioLibraryState.Loading, viewModel.uiState.value.library)
        assertEquals(LocalAudioImportStatus.Idle, viewModel.uiState.value.importStatus)
        assertEquals(LocalAudioRemoveStatus.Idle, viewModel.uiState.value.removeStatus)
    }

    @Test
    fun libraryFlow_emitsEmptyAndLoadedLists() = runTest(testDispatcher) {
        val repository = FakeLocalAudioRepository()
        val viewModel = createViewModel(repository)
        collectUiStates(viewModel)
        advanceUntilIdle()
        assertEquals(LocalAudioLibraryState.Loaded(emptyList()), viewModel.uiState.value.library)

        val file = audioFile("audio-existing")
        repository.seed(file)
        advanceUntilIdle()
        assertEquals(LocalAudioLibraryState.Loaded(listOf(file)), viewModel.uiState.value.library)
    }

    @Test
    fun libraryFailure_mapsToGenericErrorAndRetryResubscribes() = runTest(testDispatcher) {
        val repository = FakeLocalAudioRepository().apply { failNextObserve = true }
        val viewModel = createViewModel(repository)
        collectUiStates(viewModel)
        advanceUntilIdle()

        assertEquals(
            LocalAudioLibraryState.Error(LOCAL_AUDIO_LIBRARY_ERROR_MESSAGE),
            viewModel.uiState.value.library,
        )
        assertEquals(1, repository.observeCalls)

        viewModel.retryLibrary()
        advanceUntilIdle()

        assertEquals(2, repository.observeCalls)
        assertEquals(LocalAudioLibraryState.Loaded(emptyList()), viewModel.uiState.value.library)
    }

    @Test
    fun libraryFlowException_mapsToGenericErrorWithoutLeakingDetails() = runTest(testDispatcher) {
        val repository = FakeLocalAudioRepository().apply {
            observeException = IllegalStateException("secret $contentUri Track Name")
        }
        val viewModel = createViewModel(repository)
        collectUiStates(viewModel)
        advanceUntilIdle()

        val library = viewModel.uiState.value.library
        assertEquals(LocalAudioLibraryState.Error(LOCAL_AUDIO_LIBRARY_ERROR_MESSAGE), library)
        assertFalse((library as LocalAudioLibraryState.Error).message.contains(contentUri))
        assertFalse(library.message.contains("secret"))
    }

    @Test
    fun importAudio_successPersistsFileAndUpdatesList() = runTest(testDispatcher) {
        val repository = FakeLocalAudioRepository()
        val gateway = FakeUriPermissionGateway()
        val reader = FakeAudioMetadataReader()
        val viewModel = createViewModel(repository, gateway, reader)
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.importAudio(selection())
        advanceUntilIdle()

        assertEquals(LocalAudioImportStatus.Imported, viewModel.uiState.value.importStatus)
        val file = repository.files.values.single()
        assertEquals(contentUri, file.contentUri)
        assertEquals("track.flac", file.displayName)
        assertEquals("Embedded Title", file.titleFallback)
        assertEquals(225_000L, file.durationMs)
        assertEquals(LocalAudioLibraryState.Loaded(listOf(file)), viewModel.uiState.value.library)
        assertEquals(listOf(contentUri), gateway.held.toList())
    }

    @Test
    fun importAudio_failureShowsGenericMessageAndKeepsList() = runTest(testDispatcher) {
        val repository = FakeLocalAudioRepository()
        val gateway = FakeUriPermissionGateway().apply {
            takeFailure = DomainError.Unauthorized("raw $contentUri track.flac")
        }
        val viewModel = createViewModel(repository, gateway)
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.importAudio(selection())
        advanceUntilIdle()

        val status = viewModel.uiState.value.importStatus
        assertEquals(LocalAudioImportStatus.Failed(LOCAL_AUDIO_IMPORT_FAILURE_MESSAGE), status)
        val message = (status as LocalAudioImportStatus.Failed).message
        assertFalse(message.contains(contentUri))
        assertFalse(message.contains("track.flac"))
        assertFalse(message.contains("raw"))
        assertTrue(repository.files.isEmpty())
        assertEquals(LocalAudioLibraryState.Loaded(emptyList()), viewModel.uiState.value.library)
    }

    @Test
    fun importAudio_duplicateUriReusesExistingRecord() = runTest(testDispatcher) {
        val repository = FakeLocalAudioRepository()
        val gateway = FakeUriPermissionGateway()
        val reader = FakeAudioMetadataReader()
        val viewModel = createViewModel(repository, gateway, reader)
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.importAudio(selection())
        advanceUntilIdle()
        viewModel.importAudio(selection())
        advanceUntilIdle()

        assertEquals(LocalAudioImportStatus.Imported, viewModel.uiState.value.importStatus)
        assertEquals(1, repository.files.size)
        assertEquals(1, reader.calls)
        assertEquals(1, gateway.takeCalls)
        assertEquals(1, repository.registerCalls)
    }

    @Test
    fun importAudio_whileImportingIgnoresDuplicateSubmission() = runTest(testDispatcher) {
        val repository = FakeLocalAudioRepository()
        val gateway = FakeUriPermissionGateway()
        val readerGate = CompletableDeferred<Unit>()
        val readerStarted = CompletableDeferred<Unit>()
        val reader = FakeAudioMetadataReader().apply {
            gate = readerGate
            started = readerStarted
        }
        val viewModel = createViewModel(repository, gateway, reader)
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.importAudio(selection())
        runCurrent()
        assertEquals(LocalAudioImportStatus.Importing, viewModel.uiState.value.importStatus)
        readerStarted.await()

        viewModel.importAudio(selection())
        runCurrent()
        assertEquals(1, reader.calls)
        assertEquals(1, gateway.takeCalls)

        readerGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(LocalAudioImportStatus.Imported, viewModel.uiState.value.importStatus)
        assertEquals(1, repository.files.size)
        assertEquals(1, repository.registerCalls)
    }

    @Test
    fun removeAudio_successReleasesPermissionAndUpdatesList() = runTest(testDispatcher) {        val file = audioFile("audio-remove-1")
        val repository = FakeLocalAudioRepository().apply { seed(file) }
        val gateway = FakeUriPermissionGateway().apply { held += file.contentUri }
        val viewModel = createViewModel(repository, gateway)
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.removeAudio(file.audioId)
        advanceUntilIdle()

        assertEquals(LocalAudioRemoveStatus.Removed, viewModel.uiState.value.removeStatus)
        assertEquals(1, gateway.releaseCalls)
        assertFalse(gateway.held.contains(file.contentUri))
        assertTrue(repository.files.isEmpty())
        assertEquals(LocalAudioLibraryState.Loaded(emptyList()), viewModel.uiState.value.library)
    }

    @Test
    fun removeAudio_failureShowsGenericMessageAndKeepsRecord() = runTest(testDispatcher) {
        val file = audioFile("audio-remove-2")
        val repository = FakeLocalAudioRepository().apply { seed(file) }
        val gateway = FakeUriPermissionGateway().apply {
            held += file.contentUri
            releaseFailure = DomainError.Unavailable("Unable to release audio read permission")
        }
        val viewModel = createViewModel(repository, gateway)
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.removeAudio(file.audioId)
        advanceUntilIdle()

        val status = viewModel.uiState.value.removeStatus
        assertEquals(LocalAudioRemoveStatus.Failed(LOCAL_AUDIO_REMOVE_FAILURE_MESSAGE), status)
        assertFalse((status as LocalAudioRemoveStatus.Failed).message.contains(file.contentUri))
        assertTrue(repository.files.containsKey(file.audioId))
        assertEquals(LocalAudioLibraryState.Loaded(listOf(file)), viewModel.uiState.value.library)
    }

    @Test
    fun importAudio_whileRemovingIgnoresSubmission() = runTest(testDispatcher) {
        val file = audioFile("audio-remove-3")
        val repository = FakeLocalAudioRepository().apply {
            seed(file)
            removeGate = CompletableDeferred()
            removeStarted = CompletableDeferred()
        }
        val gateway = FakeUriPermissionGateway().apply { held += file.contentUri }
        val reader = FakeAudioMetadataReader()
        val viewModel = createViewModel(repository, gateway, reader)
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.removeAudio(file.audioId)
        runCurrent()
        repository.removeStarted!!.await()

        viewModel.importAudio(selection(uri = file.contentUri))
        runCurrent()

        assertEquals(LocalAudioRemoveStatus.Removing(file.audioId), viewModel.uiState.value.removeStatus)
        assertEquals(LocalAudioImportStatus.Idle, viewModel.uiState.value.importStatus)
        assertEquals(0, reader.calls)
        assertEquals(0, gateway.takeCalls)
        assertEquals(0, repository.registerCalls)

        repository.removeGate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(LocalAudioRemoveStatus.Removed, viewModel.uiState.value.removeStatus)
        assertTrue(repository.files.isEmpty())
        assertEquals(0, reader.calls)
    }

    @Test
    fun removeAudio_whileImportingIgnoresSubmission() = runTest(testDispatcher) {
        val repository = FakeLocalAudioRepository()
        val gateway = FakeUriPermissionGateway()
        val readerGate = CompletableDeferred<Unit>()
        val readerStarted = CompletableDeferred<Unit>()
        val reader = FakeAudioMetadataReader().apply {
            gate = readerGate
            started = readerStarted
        }
        val viewModel = createViewModel(repository, gateway, reader)
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.importAudio(selection())
        runCurrent()
        readerStarted.await()
        assertEquals(LocalAudioImportStatus.Importing, viewModel.uiState.value.importStatus)

        viewModel.removeAudio("audio-1")
        runCurrent()

        assertEquals(LocalAudioRemoveStatus.Idle, viewModel.uiState.value.removeStatus)
        assertEquals(0, repository.getCalls)

        readerGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(LocalAudioImportStatus.Imported, viewModel.uiState.value.importStatus)
        assertEquals(LocalAudioRemoveStatus.Idle, viewModel.uiState.value.removeStatus)
        assertEquals(1, repository.files.size)
        assertEquals(1, repository.registerCalls)
    }

    private object NoOpPlaybackResourceReleaser : LocalAudioPlaybackResourceReleaser() {
        override suspend fun currentLocalAudioId(): String? = null

        override suspend fun stopAndClearCurrentLocalAudio() = Unit
    }

    private class FakeLocalAudioRepository : LocalAudioRepository {
        val files = linkedMapOf<String, LocalAudioFile>()
        private val state = MutableStateFlow<DomainResult<List<LocalAudioFile>>>(DomainResult.Success(emptyList()))
        var observeCalls = 0
        var registerCalls = 0
        var getCalls = 0
        var failNextObserve = false
        var observeException: Throwable? = null
        var removeGate: CompletableDeferred<Unit>? = null
        var removeStarted: CompletableDeferred<Unit>? = null

        fun seed(file: LocalAudioFile) {
            files[file.audioId] = file
            publish()
        }

        private fun publish() {
            state.value = DomainResult.Success(
                files.values.sortedWith(
                    compareByDescending<LocalAudioFile> { it.importedAtEpochMs }
                        .thenByDescending { it.audioId },
                ),
            )
        }

        override suspend fun registerAudioFile(audioFile: LocalAudioFile): DomainResult<LocalAudioFile> {
            registerCalls += 1
            files[audioFile.audioId] = audioFile
            publish()
            return DomainResult.Success(audioFile)
        }

        override suspend fun getAudioFile(audioId: String): DomainResult<LocalAudioFile> {
            getCalls += 1
            val file = files[audioId]
            return if (file == null) {
                DomainResult.Failure(DomainError.NotFound("Audio file not found"))
            } else {
                DomainResult.Success(file)
            }
        }

        override suspend fun findAudioFileByContentUri(contentUri: String): DomainResult<LocalAudioFile?> =
            DomainResult.Success(files.values.firstOrNull { it.contentUri == contentUri })

        override fun observeAudioFiles(): Flow<DomainResult<List<LocalAudioFile>>> {
            observeCalls += 1
            observeException?.let { error -> return flow { throw error } }
            if (failNextObserve) {
                failNextObserve = false
                return flowOf(DomainResult.Failure(DomainError.Unavailable("Local audio storage unavailable")))
            }
            return state
        }

        override suspend fun removeAudioFile(audioId: String): DomainResult<Unit> {
            removeStarted?.complete(Unit)
            removeGate?.await()
            return if (files.remove(audioId) != null) {
                publish()
                DomainResult.Success(Unit)
            } else {
                DomainResult.Failure(DomainError.NotFound("Audio file not found"))
            }
        }
    }

    private class FakeUriPermissionGateway : UriPermissionGateway {
        val held = mutableSetOf<String>()
        var takeCalls = 0
        var releaseCalls = 0
        var takeFailure: DomainError? = null
        var releaseFailure: DomainError? = null

        override fun hasPersistedReadPermission(contentUri: String): DomainResult<Boolean> =
            DomainResult.Success(contentUri in held)

        override fun takePersistedReadPermission(contentUri: String): DomainResult<Unit> {
            takeCalls += 1
            takeFailure?.let { return DomainResult.Failure(it) }
            held += contentUri
            return DomainResult.Success(Unit)
        }

        override fun releasePersistedReadPermission(contentUri: String): DomainResult<Unit> {
            releaseCalls += 1
            releaseFailure?.let { return DomainResult.Failure(it) }
            held -= contentUri
            return DomainResult.Success(Unit)
        }
    }

    private class FakeAudioMetadataReader : AudioMetadataReader {
        var calls = 0
        var gate: CompletableDeferred<Unit>? = null
        var started: CompletableDeferred<Unit>? = null
        var result: DomainResult<LocalAudioMetadata> = DomainResult.Success(
            LocalAudioMetadata(
                displayName = "track.flac",
                mimeType = "audio/flac",
                durationMs = 225_000L,
                titleFallback = "Embedded Title",
            ),
        )

        override suspend fun readMetadata(contentUri: String): DomainResult<LocalAudioMetadata> {
            calls += 1
            started?.complete(Unit)
            gate?.await()
            return result
        }
    }
}
