package com.giangnam728828.museone.ui.favorites

import com.giangnam728828.museone.domain.favorite.AddFavoriteUseCase
import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.favorite.ObserveFavoritesUseCase
import com.giangnam728828.museone.domain.favorite.RemoveFavoriteUseCase
import com.giangnam728828.museone.domain.repository.FavoriteRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocalTrackEntryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val uuidV4Regex = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(repository: FakeFavoriteRepository): LocalTrackEntryViewModel =
        LocalTrackEntryViewModel(AddFavoriteUseCase(repository))

    private fun LocalTrackEntryViewModel.fillBaseForm(
        title: String = "Frost Glass",
        artist: String = "MUSE",
    ) {
        updateTitle(title)
        updateArtist(artist)
    }

    private fun TestScope.collectEvents(
        viewModel: LocalTrackEntryViewModel,
    ): MutableList<LocalTrackEntryEvent> {
        val events = mutableListOf<LocalTrackEntryEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.events.collect { events += it }
        }
        return events
    }

    @Test
    fun initialState_isEmptyIdleForm() = runTest(testDispatcher) {
        val viewModel = createViewModel(FakeFavoriteRepository())

        val state = viewModel.uiState.value
        assertEquals("", state.title)
        assertEquals("", state.artist)
        assertEquals("", state.album)
        assertEquals("", state.duration)
        assertEquals("", state.artworkUri)
        assertNull(state.titleError)
        assertNull(state.artistError)
        assertNull(state.durationError)
        assertEquals(LocalTrackEntryStatus.Idle, state.status)
    }

    @Test
    fun blankTitle_blocksSubmitAndShowsTitleError() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        val events = collectEvents(viewModel)
        viewModel.updateTitle("   ")
        viewModel.updateArtist("MUSE")

        viewModel.submit()
        advanceUntilIdle()

        assertTrue(repository.addCalls.isEmpty())
        assertTrue(events.isEmpty())
        assertEquals(LocalTrackFormValidator.ERROR_TITLE_REQUIRED, viewModel.uiState.value.titleError)
        assertNull(viewModel.uiState.value.artistError)
        assertEquals(LocalTrackEntryStatus.Idle, viewModel.uiState.value.status)
    }

    @Test
    fun blankArtist_blocksSubmitAndShowsArtistError() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        viewModel.updateTitle("Frost Glass")
        viewModel.updateArtist("  ")

        viewModel.submit()
        advanceUntilIdle()

        assertTrue(repository.addCalls.isEmpty())
        assertNull(viewModel.uiState.value.titleError)
        assertEquals(LocalTrackFormValidator.ERROR_ARTIST_REQUIRED, viewModel.uiState.value.artistError)
        assertEquals(LocalTrackEntryStatus.Idle, viewModel.uiState.value.status)
    }

    @Test
    fun validForm_trimsTitleAndArtistBeforeSaving() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        viewModel.updateTitle("  Frost Glass  ")
        viewModel.updateArtist("  MUSE  ")

        viewModel.submit()
        advanceUntilIdle()

        val draft = repository.addCalls.single()
        assertEquals("Frost Glass", draft.title)
        assertEquals("MUSE", draft.artist)
        assertEquals(LocalTrackEntryStatus.Saved, viewModel.uiState.value.status)
    }

    @Test
    fun optionalAlbum_isTrimmedAndPassedThrough() = runTest(testDispatcher) {
        val trimmedRepo = FakeFavoriteRepository()
        val trimmedVm = createViewModel(trimmedRepo)
        trimmedVm.fillBaseForm()
        trimmedVm.updateAlbum("  Emerald  ")
        trimmedVm.submit()
        advanceUntilIdle()
        assertEquals("Emerald", trimmedRepo.addCalls.single().album)

        val blankRepo = FakeFavoriteRepository()
        val blankVm = createViewModel(blankRepo)
        blankVm.fillBaseForm()
        blankVm.updateAlbum("   ")
        blankVm.submit()
        advanceUntilIdle()
        assertNull(blankRepo.addCalls.single().album)
    }

    @Test
    fun durationMmSs_isConvertedToMilliseconds() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        viewModel.fillBaseForm()
        viewModel.updateDuration("03:45")

        viewModel.submit()
        advanceUntilIdle()

        val draft = repository.addCalls.single()
        assertEquals(225_000L, draft.durationMs)
        assertNull(viewModel.uiState.value.durationError)
    }

    @Test
    fun invalidDurationFormat_isRejected() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        viewModel.fillBaseForm()
        viewModel.updateDuration("3:45:00")

        viewModel.submit()
        advanceUntilIdle()

        assertTrue(repository.addCalls.isEmpty())
        assertEquals(LocalTrackFormValidator.ERROR_DURATION_FORMAT, viewModel.uiState.value.durationError)
        assertEquals(LocalTrackEntryStatus.Idle, viewModel.uiState.value.status)
    }

    @Test
    fun durationWithSecondsOver59_isRejected() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        viewModel.fillBaseForm()
        viewModel.updateDuration("03:60")

        viewModel.submit()
        advanceUntilIdle()

        assertTrue(repository.addCalls.isEmpty())
        assertEquals(LocalTrackFormValidator.ERROR_DURATION_RANGE, viewModel.uiState.value.durationError)
    }

    @Test
    fun negativeDuration_isRejected() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        viewModel.fillBaseForm()
        viewModel.updateDuration("-01:30")

        viewModel.submit()
        advanceUntilIdle()

        assertTrue(repository.addCalls.isEmpty())
        assertEquals(LocalTrackFormValidator.ERROR_DURATION_FORMAT, viewModel.uiState.value.durationError)
    }

    @Test
    fun overflowingDuration_isRejectedWithoutCrashing() = runTest(testDispatcher) {
        val tooManyDigitsRepo = FakeFavoriteRepository()
        val tooManyDigitsVm = createViewModel(tooManyDigitsRepo)
        tooManyDigitsVm.fillBaseForm()
        tooManyDigitsVm.updateDuration("99999999999999999999:00")
        tooManyDigitsVm.submit()
        advanceUntilIdle()

        assertTrue(tooManyDigitsRepo.addCalls.isEmpty())
        assertEquals(LocalTrackFormValidator.ERROR_DURATION_OVERFLOW, tooManyDigitsVm.uiState.value.durationError)

        val multiplyOverflowRepo = FakeFavoriteRepository()
        val multiplyOverflowVm = createViewModel(multiplyOverflowRepo)
        multiplyOverflowVm.fillBaseForm()
        multiplyOverflowVm.updateDuration("9223372036854775807:00")
        multiplyOverflowVm.submit()
        advanceUntilIdle()

        assertTrue(multiplyOverflowRepo.addCalls.isEmpty())
        assertEquals(
            LocalTrackFormValidator.ERROR_DURATION_OVERFLOW,
            multiplyOverflowVm.uiState.value.durationError,
        )
    }

    @Test
    fun optionalFields_arePassedThroughAndBlankBecomesNull() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        viewModel.fillBaseForm()
        viewModel.updateAlbum("Emerald")
        viewModel.updateDuration("  ") // 空白时长表示不填写
        viewModel.updateArtworkUri("  content://muse/art/1  ")

        viewModel.submit()
        advanceUntilIdle()

        val draft = repository.addCalls.single()
        assertEquals("Emerald", draft.album)
        assertNull(draft.durationMs)
        assertEquals("content://muse/art/1", draft.artworkUri)
    }

    @Test
    fun blankOptionalFields_becomeNullInDraft() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        viewModel.fillBaseForm()
        viewModel.updateAlbum("   ")
        viewModel.updateDuration("   ")
        viewModel.updateArtworkUri("   ")

        viewModel.submit()
        advanceUntilIdle()

        val draft = repository.addCalls.single()
        assertNull(draft.album)
        assertNull(draft.durationMs)
        assertNull(draft.artworkUri)
    }

    @Test
    fun savedDraft_usesNonEmptyUuidV4AsLocalSource() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        viewModel.fillBaseForm()

        viewModel.submit()
        advanceUntilIdle()

        val source = repository.addCalls.single().source
        assertTrue(source is FavoriteSource.Local)
        val localEntryId = (source as FavoriteSource.Local).localEntryId
        assertTrue(localEntryId.isNotBlank())
        assertTrue("Expected UUID v4 but was $localEntryId", uuidV4Regex.matches(localEntryId))
    }

    @Test
    fun submittingSameTrackTwice_generatesDifferentUuids() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        viewModel.fillBaseForm(title = "Frost Glass", artist = "MUSE")

        viewModel.submit()
        advanceUntilIdle()
        viewModel.submit()
        advanceUntilIdle()

        assertEquals(2, repository.addCalls.size)
        val firstId = (repository.addCalls[0].source as FavoriteSource.Local).localEntryId
        val secondId = (repository.addCalls[1].source as FavoriteSource.Local).localEntryId
        assertNotEquals(firstId, secondId)
        assertEquals("Frost Glass", repository.addCalls[0].title)
        assertEquals("Frost Glass", repository.addCalls[1].title)
    }

    @Test
    fun saveSuccess_emitsSavedEventAndSavedStatus() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = createViewModel(repository)
        val events = collectEvents(viewModel)
        viewModel.fillBaseForm()

        viewModel.submit()
        advanceUntilIdle()

        assertEquals(listOf<LocalTrackEntryEvent>(LocalTrackEntryEvent.Saved), events)
        assertEquals(LocalTrackEntryStatus.Saved, viewModel.uiState.value.status)
    }

    @Test
    fun saveFailure_emitsFailedEventAndKeepsFormContent() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        repository.addFailure = DomainError.Unavailable("磁盘写入失败")
        val viewModel = createViewModel(repository)
        val events = collectEvents(viewModel)
        viewModel.updateTitle("  Frost Glass  ")
        viewModel.updateArtist("  MUSE  ")
        viewModel.updateAlbum("  Emerald  ")
        viewModel.updateDuration("  03:45  ")
        viewModel.updateArtworkUri("  content://muse/art/1  ")

        viewModel.submit()
        advanceUntilIdle()

        assertEquals(
            listOf<LocalTrackEntryEvent>(LocalTrackEntryEvent.Failed("磁盘写入失败")),
            events,
        )
        assertEquals(LocalTrackEntryStatus.Error("磁盘写入失败"), viewModel.uiState.value.status)
        val state = viewModel.uiState.value
        assertEquals("  Frost Glass  ", state.title)
        assertEquals("  MUSE  ", state.artist)
        assertEquals("  Emerald  ", state.album)
        assertEquals("  03:45  ", state.duration)
        assertEquals("  content://muse/art/1  ", state.artworkUri)
        assertEquals("Frost Glass", repository.addCalls.single().title)
    }

    @Test
    fun savingState_blocksDuplicateSubmissions() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        repository.addGate = CompletableDeferred()
        val viewModel = createViewModel(repository)
        val events = collectEvents(viewModel)
        viewModel.fillBaseForm()

        viewModel.submit()
        runCurrent()

        assertEquals(LocalTrackEntryStatus.Saving, viewModel.uiState.value.status)
        assertEquals(1, repository.addCalls.size)

        viewModel.submit()
        viewModel.submit()
        runCurrent()

        assertEquals(1, repository.addCalls.size)
        assertEquals(LocalTrackEntryStatus.Saving, viewModel.uiState.value.status)

        repository.addGate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repository.addCalls.size)
        assertEquals(LocalTrackEntryStatus.Saved, viewModel.uiState.value.status)
        assertEquals(listOf<LocalTrackEntryEvent>(LocalTrackEntryEvent.Saved), events)
    }

    @Test
    fun draftConstructionException_isCaughtAndReported() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val viewModel = LocalTrackEntryViewModel(
            addFavoriteUseCase = AddFavoriteUseCase(repository),
            draftFactory = { _, _ -> throw IllegalArgumentException("title rejected by domain") },
        )
        val events = collectEvents(viewModel)
        viewModel.fillBaseForm()

        viewModel.submit()
        advanceUntilIdle()

        assertTrue(repository.addCalls.isEmpty())
        assertEquals(
            LocalTrackEntryStatus.Error("title rejected by domain"),
            viewModel.uiState.value.status,
        )
        assertEquals(
            listOf<LocalTrackEntryEvent>(LocalTrackEntryEvent.Failed("title rejected by domain")),
            events,
        )
        assertEquals("Frost Glass", viewModel.uiState.value.title)
        assertEquals("MUSE", viewModel.uiState.value.artist)
    }

    @Test
    fun savedTrack_isReflectedInFavoritesObservationFlow() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val favoritesViewModel = FavoritesViewModel(
            addFavoriteUseCase = AddFavoriteUseCase(repository),
            removeFavoriteUseCase = RemoveFavoriteUseCase(repository),
            observeFavoritesUseCase = ObserveFavoritesUseCase(repository),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            favoritesViewModel.uiState.collect {}
        }
        advanceUntilIdle()
        assertEquals(FavoritesUiState.Success(emptyList(), isPending = false), favoritesViewModel.uiState.value)

        val entryViewModel = createViewModel(repository)
        entryViewModel.fillBaseForm(title = "Fresh Local Track", artist = "MUSE")
        entryViewModel.updateAlbum("Emerald")
        entryViewModel.updateDuration("03:45")
        entryViewModel.submit()
        advanceUntilIdle()

        assertEquals(LocalTrackEntryStatus.Saved, entryViewModel.uiState.value.status)
        val observed = ObserveFavoritesUseCase(repository)().first()
        val tracks = (observed as DomainResult.Success).value
        assertEquals(1, tracks.size)
        assertEquals("Fresh Local Track", tracks.single().title)
        assertEquals("Emerald", tracks.single().album)
        assertEquals(225_000L, tracks.single().durationMs)

        val favoritesState = favoritesViewModel.uiState.value
        assertTrue(favoritesState is FavoritesUiState.Success)
        val displayedTracks = (favoritesState as FavoritesUiState.Success).tracks
        assertEquals(listOf("Fresh Local Track"), displayedTracks.map { it.title })
    }

    private class FakeFavoriteRepository : FavoriteRepository {
        val addCalls = mutableListOf<FavoriteTrackDraft>()
        var addGate: CompletableDeferred<Unit>? = null
        var addFailure: DomainError? = null
        private var nextId = 1L
        private val tracksState = MutableStateFlow<DomainResult<List<FavoriteTrack>>>(
            DomainResult.Success(emptyList()),
        )

        override suspend fun addFavorite(draft: FavoriteTrackDraft): DomainResult<FavoriteTrack> {
            addCalls += draft
            addGate?.await()
            addFailure?.let { error -> return DomainResult.Failure(error) }
            val track = FavoriteTrack(
                favoriteId = nextId++,
                source = draft.source,
                title = draft.title,
                artist = draft.artist,
                album = draft.album,
                durationMs = draft.durationMs,
                artworkUri = draft.artworkUri,
                favoritedAtEpochMs = 1_700_000_000_000L,
            )
            val existing = (tracksState.value as? DomainResult.Success)?.value.orEmpty()
            tracksState.value = DomainResult.Success(existing + track)
            return DomainResult.Success(track)
        }

        override suspend fun removeFavorite(favoriteId: Long): DomainResult<Unit> = DomainResult.Success(Unit)

        override suspend fun isFavorite(source: FavoriteSource): DomainResult<Boolean> = DomainResult.Success(false)

        override fun observeFavorites(): Flow<DomainResult<List<FavoriteTrack>>> = tracksState

        override suspend fun getFavorite(favoriteId: Long): DomainResult<FavoriteTrack> =
            DomainResult.Failure(DomainError.NotFound("not used"))
    }
}
