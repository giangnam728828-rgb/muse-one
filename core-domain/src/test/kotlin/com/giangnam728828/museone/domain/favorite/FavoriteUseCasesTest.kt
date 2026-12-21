package com.giangnam728828.museone.domain.favorite

import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.repository.FavoriteRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 使用内存 Fake 仓库验证四个收藏用例的委托、错误透传与 Flow 响应式语义。
 * 不依赖 Room、Android 或额外测试框架。
 */
class FavoriteUseCasesTest {

    private val providerA = ProviderId("provider-a")
    private val providerB = ProviderId("provider-b")

    private val localDraft = FavoriteTrackDraft(
        source = FavoriteSource.Local("local-entry-001"),
        title = "Frost Glass",
        artist = "MUSE",
        album = "Emerald",
        durationMs = 180_000,
        artworkUri = "content://muse/art/1",
    )

    private val savedLocalTrack = FavoriteTrack(
        favoriteId = 1L,
        source = FavoriteSource.Local("local-entry-001"),
        title = "Frost Glass",
        artist = "MUSE",
        album = "Emerald",
        durationMs = 180_000,
        artworkUri = "content://muse/art/1",
        favoritedAtEpochMs = 1_700_000_000_000L,
    )

    private val providerDraft = FavoriteTrackDraft(
        source = FavoriteSource.Provider(providerA, "track-001"),
        title = "Emerald Echo",
        artist = "MUSE",
    )

    private val savedProviderTrack = FavoriteTrack(
        favoriteId = 2L,
        source = FavoriteSource.Provider(providerA, "track-001"),
        title = "Emerald Echo",
        artist = "MUSE",
        favoritedAtEpochMs = 1_700_000_001_000L,
    )

    private class FakeFavoriteRepository(
        private val favoritesFlow: MutableStateFlow<DomainResult<List<FavoriteTrack>>> =
            MutableStateFlow(DomainResult.Success(emptyList())),
    ) : FavoriteRepository {
        val addCalls = mutableListOf<FavoriteTrackDraft>()
        val removeCalls = mutableListOf<Long>()
        val getCalls = mutableListOf<Long>()

        var addResult: DomainResult<FavoriteTrack> =
            DomainResult.Failure(DomainError.Unknown("add not stubbed"))
        var removeResult: DomainResult<Unit> = DomainResult.Success(Unit)
        var getResult: DomainResult<FavoriteTrack> =
            DomainResult.Failure(DomainError.Unknown("get not stubbed"))

        fun emit(result: DomainResult<List<FavoriteTrack>>) {
            favoritesFlow.value = result
        }

        override suspend fun addFavorite(draft: FavoriteTrackDraft): DomainResult<FavoriteTrack> {
            addCalls += draft
            return addResult
        }

        override suspend fun removeFavorite(favoriteId: Long): DomainResult<Unit> {
            removeCalls += favoriteId
            return removeResult
        }

        override suspend fun isFavorite(source: FavoriteSource): DomainResult<Boolean> =
            DomainResult.Success(false)

        override fun observeFavorites(): Flow<DomainResult<List<FavoriteTrack>>> = favoritesFlow

        override suspend fun getFavorite(favoriteId: Long): DomainResult<FavoriteTrack> {
            getCalls += favoriteId
            return getResult
        }
    }

    // ---------- AddFavoriteUseCase ----------

    @Test
    fun addFavorite_delegatesDraftAndReturnsSavedTrack() = runBlocking {
        val repository = FakeFavoriteRepository()
        repository.addResult = DomainResult.Success(savedLocalTrack)
        val useCase = AddFavoriteUseCase(repository)

        val result = useCase(localDraft)

        assertEquals(DomainResult.Success(savedLocalTrack), result)
        assertEquals(listOf(localDraft), repository.addCalls)
    }

    @Test
    fun addFavorite_preservesRepositoryFailure() = runBlocking {
        val repository = FakeFavoriteRepository()
        val failure = DomainResult.Failure(DomainError.InvalidInput("draft rejected"))
        repository.addResult = failure
        val useCase = AddFavoriteUseCase(repository)

        val result = useCase(providerDraft)

        assertEquals(failure, result)
        assertEquals(listOf(providerDraft), repository.addCalls)
    }

    // ---------- RemoveFavoriteUseCase ----------

    @Test
    fun removeFavorite_delegatesIdAndReturnsSuccessUnit() = runBlocking {
        val repository = FakeFavoriteRepository()
        repository.removeResult = DomainResult.Success(Unit)
        val useCase = RemoveFavoriteUseCase(repository)

        val result = useCase(42L)

        assertEquals(DomainResult.Success(Unit), result)
        assertEquals(listOf(42L), repository.removeCalls)
    }

    @Test
    fun removeFavorite_preservesNotFoundFailure() = runBlocking {
        val repository = FakeFavoriteRepository()
        val failure = DomainResult.Failure(DomainError.NotFound("Favorite not found"))
        repository.removeResult = failure
        val useCase = RemoveFavoriteUseCase(repository)

        val result = useCase(404L)

        assertEquals(failure, result)
        assertEquals(listOf(404L), repository.removeCalls)
    }

    // ---------- ObserveFavoritesUseCase ----------

    @Test
    fun observeFavorites_emitsInitialListFromRepository() = runBlocking {
        val initial = listOf(savedProviderTrack, savedLocalTrack)
        val repository = FakeFavoriteRepository(MutableStateFlow(DomainResult.Success(initial)))
        val useCase = ObserveFavoritesUseCase(repository)

        val result = useCase().first()

        assertEquals(DomainResult.Success(initial), result)
    }

    @Test
    fun observeFavorites_emitsSubsequentChangesWithoutOneShotConversion() = runBlocking {
        val repository = FakeFavoriteRepository()
        val useCase = ObserveFavoritesUseCase(repository)

        val collected = mutableListOf<DomainResult<List<FavoriteTrack>>>()
        val firstCollected = CompletableDeferred<Unit>()
        val job = launch {
            useCase()
                .take(3)
                .onEach { result ->
                    collected += result
                    if (collected.size == 1) firstCollected.complete(Unit)
                }
                .toList()
        }

        withTimeout(5_000) { firstCollected.await() }
        assertEquals(listOf<DomainResult<List<FavoriteTrack>>>(DomainResult.Success(emptyList())), collected)

        repository.emit(DomainResult.Success(listOf(savedLocalTrack)))
        withTimeout(5_000) {
            while (collected.size < 2) delay(10)
        }

        repository.emit(DomainResult.Success(listOf(savedProviderTrack, savedLocalTrack)))
        job.join()

        assertEquals(
            listOf(
                DomainResult.Success(emptyList<FavoriteTrack>()),
                DomainResult.Success(listOf(savedLocalTrack)),
                DomainResult.Success(listOf(savedProviderTrack, savedLocalTrack)),
            ),
            collected,
        )
    }

    @Test
    fun observeFavorites_preservesRepositoryFailure() = runBlocking {
        val failure = DomainResult.Failure(DomainError.Unavailable("storage unavailable"))
        val repository = FakeFavoriteRepository(MutableStateFlow(failure))
        val useCase = ObserveFavoritesUseCase(repository)

        val result = useCase().first()

        assertEquals(failure, result)
    }

    @Test
    fun observeFavorites_returnsFlowWithoutBlockingCollection() = runBlocking {
        val repository = FakeFavoriteRepository()
        repository.emit(DomainResult.Success(listOf(savedLocalTrack)))
        val useCase = ObserveFavoritesUseCase(repository)

        val flow: Flow<DomainResult<List<FavoriteTrack>>> = useCase()
        assertEquals(
            listOf(DomainResult.Success(listOf(savedLocalTrack))),
            flow.take(1).toList(),
        )
    }

    // ---------- GetFavoriteUseCase ----------

    @Test
    fun getFavorite_returnsExistingTrack() = runBlocking {
        val repository = FakeFavoriteRepository()
        repository.getResult = DomainResult.Success(savedProviderTrack)
        val useCase = GetFavoriteUseCase(repository)

        val result = useCase(2L)

        assertEquals(DomainResult.Success(savedProviderTrack), result)
        assertEquals(listOf(2L), repository.getCalls)
    }

    @Test
    fun getFavorite_preservesNotFoundFailure() = runBlocking {
        val repository = FakeFavoriteRepository()
        val failure = DomainResult.Failure(DomainError.NotFound("Favorite not found"))
        repository.getResult = failure
        val useCase = GetFavoriteUseCase(repository)

        val result = useCase(999L)

        assertEquals(failure, result)
        assertEquals(listOf(999L), repository.getCalls)
    }

    // ---------- 独立实例与无共享状态 ----------

    @Test
    fun useCases_areIndependentInstancesSharingRepositoryContract() = runBlocking {
        val repository = FakeFavoriteRepository()
        repository.addResult = DomainResult.Success(savedLocalTrack)
        repository.getResult = DomainResult.Success(savedLocalTrack)

        val add = AddFavoriteUseCase(repository)
        val remove = RemoveFavoriteUseCase(repository)
        val observe = ObserveFavoritesUseCase(repository)
        val get = GetFavoriteUseCase(repository)

        assertEquals(DomainResult.Success(savedLocalTrack), add(localDraft))
        assertEquals(DomainResult.Success(Unit), remove(1L))
        assertEquals(DomainResult.Success(savedLocalTrack), get(1L))
        assertEquals(
            DomainResult.Success(emptyList<FavoriteTrack>()),
            observe().first(),
        )
        assertEquals(1, repository.addCalls.size)
        assertEquals(listOf(1L), repository.removeCalls)
        assertEquals(listOf(1L), repository.getCalls)
    }
}
