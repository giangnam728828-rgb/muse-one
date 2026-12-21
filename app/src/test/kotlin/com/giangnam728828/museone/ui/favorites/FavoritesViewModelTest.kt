package com.giangnam728828.museone.ui.favorites

import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
class FavoritesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(repository: FakeFavoriteRepository): FavoritesViewModel =
        FavoritesViewModel(
            addFavoriteUseCase = AddFavoriteUseCase(repository),
            removeFavoriteUseCase = RemoveFavoriteUseCase(repository),
            observeFavoritesUseCase = ObserveFavoritesUseCase(repository),
        )

    private fun TestScope.collectUiStates(viewModel: FavoritesViewModel): MutableList<FavoritesUiState> {
        val states = mutableListOf<FavoritesUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { states += it }
        }
        return states
    }

    private fun TestScope.collectEvents(viewModel: FavoritesViewModel): MutableList<FavoritesEvent> {
        val events = mutableListOf<FavoritesEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.events.collect { events += it }
        }
        return events
    }

    @Test
    fun initialState_isLoading() = runTest(testDispatcher) {
        val viewModel = createViewModel(FakeFavoriteRepository())

        assertEquals(FavoritesUiState.Loading, viewModel.uiState.value)
    }

    @Test
    fun successFlow_displaysTracks() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val tracks = listOf(localTrack(1L), localTrack(2L, "Emerald Echo"))
        repository.observeFlow = { flowOf(DomainResult.Success(tracks)) }
        val viewModel = createViewModel(repository)

        collectUiStates(viewModel)
        advanceUntilIdle()

        assertEquals(FavoritesUiState.Success(tracks, isPending = false), viewModel.uiState.value)
    }

    @Test
    fun emptyFlow_producesSuccessWithEmptyList() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        repository.observeFlow = { flowOf(DomainResult.Success(emptyList())) }
        val viewModel = createViewModel(repository)

        collectUiStates(viewModel)
        advanceUntilIdle()

        assertEquals(FavoritesUiState.Success(emptyList(), isPending = false), viewModel.uiState.value)
    }

    @Test
    fun failureFlow_producesErrorState() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val error = DomainError.Unavailable("database read failed")
        repository.observeFlow = { flowOf(DomainResult.Failure(error)) }
        val viewModel = createViewModel(repository)

        collectUiStates(viewModel)
        advanceUntilIdle()

        assertEquals(FavoritesUiState.Error(error), viewModel.uiState.value)
    }

    @Test
    fun retry_resubscribesRepositoryFlowAndRecovers() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val recovered = listOf(localTrack(3L, "Recovered"))
        repository.observeFlow = { call ->
            if (call == 1) {
                flowOf(DomainResult.Failure(DomainError.Unavailable("first attempt failed")))
            } else {
                flowOf(DomainResult.Success(recovered))
            }
        }
        val viewModel = createViewModel(repository)

        val states = collectUiStates(viewModel)
        advanceUntilIdle()
        assertEquals(
            FavoritesUiState.Error(DomainError.Unavailable("first attempt failed")),
            viewModel.uiState.value,
        )
        assertEquals(1, repository.observeCalls)

        viewModel.retry()
        advanceUntilIdle()

        assertEquals(2, repository.observeCalls)
        assertEquals(FavoritesUiState.Success(recovered, isPending = false), viewModel.uiState.value)
        assertTrue(states.count { it == FavoritesUiState.Loading } >= 2)
    }

    @Test
    fun removeSuccess_emitsRemovedWithoutOptimisticRemoval() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val tracks = listOf(localTrack(1L))
        repository.observeFlow = { flowOf(DomainResult.Success(tracks)) }
        repository.removeResult = DomainResult.Success(Unit)
        val viewModel = createViewModel(repository)

        collectUiStates(viewModel)
        val events = collectEvents(viewModel)
        advanceUntilIdle()

        viewModel.removeFavorite(1L)
        advanceUntilIdle()

        assertEquals(listOf(1L), repository.removeCalls)
        assertEquals(listOf<FavoritesEvent>(FavoritesEvent.Removed(1L)), events)
        // 列表唯一事实来源为仓库 Flow：仓库未更新时不会因删除成功而乐观移除
        assertEquals(FavoritesUiState.Success(tracks, isPending = false), viewModel.uiState.value)
    }

    @Test
    fun removeFailure_keepsListAndEmitsFailed() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val tracks = listOf(localTrack(1L))
        val error = DomainError.NotFound("Favorite not found")
        repository.observeFlow = { flowOf(DomainResult.Success(tracks)) }
        repository.removeResult = DomainResult.Failure(error)
        val viewModel = createViewModel(repository)

        collectUiStates(viewModel)
        val events = collectEvents(viewModel)
        advanceUntilIdle()

        viewModel.removeFavorite(1L)
        advanceUntilIdle()

        assertEquals(listOf(1L), repository.removeCalls)
        assertEquals(listOf<FavoritesEvent>(FavoritesEvent.Failed(error)), events)
        assertEquals(FavoritesUiState.Success(tracks, isPending = false), viewModel.uiState.value)
    }

    @Test
    fun addSuccess_emitsAdded() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val saved = localTrack(5L, "Saved")
        val draft = FavoriteTrackDraft(
            source = FavoriteSource.Local("local-5"),
            title = "Saved",
            artist = "MUSE",
        )
        repository.observeFlow = { flowOf(DomainResult.Success(emptyList())) }
        repository.addResult = DomainResult.Success(saved)
        val viewModel = createViewModel(repository)

        collectUiStates(viewModel)
        val events = collectEvents(viewModel)
        advanceUntilIdle()

        viewModel.addFavorite(draft)
        advanceUntilIdle()

        assertEquals(listOf(draft), repository.addCalls)
        assertEquals(listOf<FavoritesEvent>(FavoritesEvent.Added), events)
    }

    @Test
    fun addFailure_emitsFailed() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val draft = FavoriteTrackDraft(
            source = FavoriteSource.Local("local-6"),
            title = "Rejected",
            artist = "MUSE",
        )
        val error = DomainError.InvalidInput("draft rejected")
        repository.observeFlow = { flowOf(DomainResult.Success(emptyList())) }
        repository.addResult = DomainResult.Failure(error)
        val viewModel = createViewModel(repository)

        collectUiStates(viewModel)
        val events = collectEvents(viewModel)
        advanceUntilIdle()

        viewModel.addFavorite(draft)
        advanceUntilIdle()

        assertEquals(listOf(draft), repository.addCalls)
        assertEquals(listOf<FavoritesEvent>(FavoritesEvent.Failed(error)), events)
    }

    @Test
    fun rapidRepeatedOperations_preventDuplicateSubmission() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        val tracks = listOf(localTrack(1L))
        repository.observeFlow = { flowOf(DomainResult.Success(tracks)) }
        repository.removeGate = CompletableDeferred()
        repository.removeResult = DomainResult.Success(Unit)
        val viewModel = createViewModel(repository)

        collectUiStates(viewModel)
        val events = collectEvents(viewModel)
        advanceUntilIdle()

        viewModel.removeFavorite(1L)
        viewModel.removeFavorite(1L)
        viewModel.removeFavorite(1L)
        runCurrent()

        assertEquals(listOf(1L), repository.removeCalls)
        val pendingState = viewModel.uiState.value
        assertTrue(pendingState is FavoritesUiState.Success && pendingState.isPending)

        repository.removeGate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(1L), repository.removeCalls)
        assertEquals(listOf<FavoritesEvent>(FavoritesEvent.Removed(1L)), events)
        val settledState = viewModel.uiState.value
        assertTrue(settledState is FavoritesUiState.Success && !settledState.isPending)
    }

    @Test
    fun cancellingViewModelScope_cancelsUpstreamObservation() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        var cancelled = false
        repository.observeFlow = {
            flow {
                try {
                    emit(DomainResult.Success(emptyList()))
                    awaitCancellation()
                } finally {
                    cancelled = true
                }
            }
        }
        val viewModel = createViewModel(repository)

        collectUiStates(viewModel)
        advanceUntilIdle()
        assertFalse(cancelled)
        assertEquals(1, repository.observeCalls)

        viewModel.viewModelScope.cancel()
        advanceUntilIdle()

        assertTrue(cancelled)
    }

    @Test
    fun uiState_sharesObservationAcrossCollectorsAndRestartsAfterStopTimeout() = runTest(testDispatcher) {
        val repository = FakeFavoriteRepository()
        var activeCollections = 0
        repository.observeFlow = {
            flow {
                activeCollections += 1
                try {
                    emit(DomainResult.Success(emptyList()))
                    awaitCancellation()
                } finally {
                    activeCollections -= 1
                }
            }
        }
        val viewModel = createViewModel(repository)

        val firstCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        val secondCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()

        assertEquals(1, repository.observeCalls)
        assertEquals(1, activeCollections)

        firstCollector.cancel()
        runCurrent()
        assertEquals(1, activeCollections)

        secondCollector.cancel()
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(0, activeCollections)
        assertEquals(1, repository.observeCalls)

        val thirdCollector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        advanceUntilIdle()
        assertEquals(2, repository.observeCalls)

        thirdCollector.cancel()
    }

    private fun localTrack(favoriteId: Long, title: String = "Track $favoriteId"): FavoriteTrack =
        FavoriteTrack(
            favoriteId = favoriteId,
            source = FavoriteSource.Local("local-$favoriteId"),
            title = title,
            artist = "MUSE",
            favoritedAtEpochMs = 1_700_000_000_000L + favoriteId,
        )

    private class FakeFavoriteRepository : FavoriteRepository {
        val addCalls = mutableListOf<FavoriteTrackDraft>()
        val removeCalls = mutableListOf<Long>()
        val getCalls = mutableListOf<Long>()
        var observeCalls = 0
        var removeGate: CompletableDeferred<Unit>? = null

        var addResult: DomainResult<FavoriteTrack> =
            DomainResult.Failure(DomainError.Unavailable("add not configured"))
        var removeResult: DomainResult<Unit> = DomainResult.Success(Unit)
        var observeFlow: (Int) -> Flow<DomainResult<List<FavoriteTrack>>> = {
            flowOf(DomainResult.Success(emptyList()))
        }

        override suspend fun addFavorite(draft: FavoriteTrackDraft): DomainResult<FavoriteTrack> {
            addCalls += draft
            return addResult
        }

        override suspend fun removeFavorite(favoriteId: Long): DomainResult<Unit> {
            removeCalls += favoriteId
            removeGate?.await()
            return removeResult
        }

        override suspend fun isFavorite(source: FavoriteSource): DomainResult<Boolean> =
            DomainResult.Success(false)

        override fun observeFavorites(): Flow<DomainResult<List<FavoriteTrack>>> {
            observeCalls += 1
            return observeFlow(observeCalls)
        }

        override suspend fun getFavorite(favoriteId: Long): DomainResult<FavoriteTrack> {
            getCalls += favoriteId
            return DomainResult.Failure(DomainError.NotFound("not used"))
        }
    }
}
