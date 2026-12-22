package com.giangnam728828.museone.di

import com.giangnam728828.museone.coredata.local.MuseDatabase
import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.localaudio.AudioMetadataReader
import com.giangnam728828.museone.domain.localaudio.LocalAudioFile
import com.giangnam728828.museone.domain.localaudio.LocalAudioMetadata
import com.giangnam728828.museone.domain.localaudio.LocalAudioOperationCoordinator
import com.giangnam728828.museone.domain.localaudio.UriPermissionGateway
import com.giangnam728828.museone.domain.playback.LocalAudioPlaybackResourceReleaser
import com.giangnam728828.museone.domain.playback.PlaybackCapability
import com.giangnam728828.museone.domain.playback.PlaybackRequest
import com.giangnam728828.museone.domain.playback.PlaybackSnapshot
import com.giangnam728828.museone.domain.playback.StoppablePlaybackController
import com.giangnam728828.museone.domain.repository.FavoriteRepository
import com.giangnam728828.museone.domain.repository.LocalAudioRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppContainerWiringTest {

    private val draft = FavoriteTrackDraft(
        source = FavoriteSource.Local("local-entry-001"),
        title = "Frost Glass",
        artist = "MUSE",
    )

    private val savedTrack = FavoriteTrack(
        favoriteId = 7L,
        source = FavoriteSource.Local("local-entry-001"),
        title = "Frost Glass",
        artist = "MUSE",
        favoritedAtEpochMs = 1_700_000_000_000L,
    )

    @Test
    fun container_doesNotInitializeDatabaseOrRepositoryOnConstruction() {
        val databaseLazy = UninitializedDatabaseLazy()
        val repositoryLazy = lazy { FakeFavoriteRepository() }

        val container = createContainer(databaseLazy, repositoryLazy)

        assertFalse(container.isDatabaseInitialized)
        assertFalse(container.isFavoriteRepositoryInitialized)
        assertFalse(container.isLocalAudioRepositoryInitialized)
        assertFalse(container.isImportLocalAudioUseCaseInitialized)
        assertFalse(container.isRemoveLocalAudioUseCaseInitialized)
        assertFalse(container.isLocalAudioOperationCoordinatorInitialized)
        assertFalse(container.isLocalAudioPlaybackResourceReleaserInitialized)
        assertFalse(databaseLazy.isInitialized())
        assertFalse(repositoryLazy.isInitialized())
    }

    @Test
    fun container_doesNotInitializeUseCasesOnConstruction() {
        val databaseLazy = UninitializedDatabaseLazy()
        val repositoryLazy = lazy { FakeFavoriteRepository() }

        val container = createContainer(databaseLazy, repositoryLazy)

        assertFalse(container.isAddFavoriteUseCaseInitialized)
        assertFalse(container.isRemoveFavoriteUseCaseInitialized)
        assertFalse(container.isObserveFavoritesUseCaseInitialized)
        assertFalse(container.isGetFavoriteUseCaseInitialized)
        assertFalse(container.isFavoriteRepositoryInitialized)
        assertFalse(container.isLocalAudioRepositoryInitialized)
        assertFalse(container.isImportLocalAudioUseCaseInitialized)
        assertFalse(container.isRemoveLocalAudioUseCaseInitialized)
        assertFalse(container.isLocalAudioOperationCoordinatorInitialized)
        assertFalse(container.isLocalAudioPlaybackResourceReleaserInitialized)
        assertFalse(container.isDatabaseInitialized)
    }

    @Test
    fun container_reusesSameRepositoryInstance() {
        val databaseLazy = UninitializedDatabaseLazy()
        val expected = FakeFavoriteRepository()
        val repositoryLazy = lazy { expected }

        val container = createContainer(databaseLazy, repositoryLazy)

        val first = container.favoriteRepository
        val second = container.favoriteRepository

        assertSame(expected, first)
        assertSame(first, second)
        assertTrue(container.isFavoriteRepositoryInitialized)
        assertFalse(container.isLocalAudioRepositoryInitialized)
        assertFalse(container.isDatabaseInitialized)
    }

    @Test
    fun firstUseCaseAccess_lazilyInitializesOnlyRequestedUseCase() {
        val databaseLazy = UninitializedDatabaseLazy()
        val repositoryLazy = lazy { FakeFavoriteRepository() }
        val container = createContainer(databaseLazy, repositoryLazy)

        val addUseCase = container.addFavoriteUseCase

        assertTrue(container.isAddFavoriteUseCaseInitialized)
        assertFalse(container.isRemoveFavoriteUseCaseInitialized)
        assertFalse(container.isObserveFavoritesUseCaseInitialized)
        assertFalse(container.isGetFavoriteUseCaseInitialized)
        assertTrue(container.isFavoriteRepositoryInitialized)
        assertFalse(container.isDatabaseInitialized)
        assertSame(addUseCase, container.addFavoriteUseCase)
        assertSame(repositoryLazy.value, container.favoriteRepository)
    }

    @Test
    fun repeatedUseCaseAccess_returnsSameInstances() {
        val repositoryLazy = lazy { FakeFavoriteRepository() }
        val container = createContainer(UninitializedDatabaseLazy(), repositoryLazy)

        val add = container.addFavoriteUseCase
        val remove = container.removeFavoriteUseCase
        val observe = container.observeFavoritesUseCase
        val get = container.getFavoriteUseCase

        assertSame(add, container.addFavoriteUseCase)
        assertSame(remove, container.removeFavoriteUseCase)
        assertSame(observe, container.observeFavoritesUseCase)
        assertSame(get, container.getFavoriteUseCase)
        assertTrue(container.isAddFavoriteUseCaseInitialized)
        assertTrue(container.isRemoveFavoriteUseCaseInitialized)
        assertTrue(container.isObserveFavoritesUseCaseInitialized)
        assertTrue(container.isGetFavoriteUseCaseInitialized)
    }

    @Test
    fun repeatedUseCaseAccess_reusesSingleRepositoryInstance() {
        var repositoryCreations = 0
        val repositoryLazy = lazy {
            repositoryCreations += 1
            FakeFavoriteRepository()
        }
        val container = createContainer(UninitializedDatabaseLazy(), repositoryLazy)

        repeat(3) {
            container.addFavoriteUseCase
            container.removeFavoriteUseCase
            container.observeFavoritesUseCase
            container.getFavoriteUseCase
            container.favoriteRepository
        }

        assertEquals(1, repositoryCreations)
        assertFalse(container.isDatabaseInitialized)
    }

    @Test
    fun allUseCases_delegateToTheSameFakeRepository() = runBlocking {
        val repository = FakeFavoriteRepository().apply {
            addResult = DomainResult.Success(savedTrack)
            removeResult = DomainResult.Success(Unit)
            getResult = DomainResult.Success(savedTrack)
            observeResult = DomainResult.Success(listOf(savedTrack))
        }
        val repositoryLazy = lazy { repository }
        val container = createContainer(UninitializedDatabaseLazy(), repositoryLazy)

        val addResult = container.addFavoriteUseCase(draft)
        val removeResult = container.removeFavoriteUseCase(7L)
        val getResult = container.getFavoriteUseCase(7L)
        val observeResult = container.observeFavoritesUseCase().first()

        assertEquals(DomainResult.Success(savedTrack), addResult)
        assertEquals(DomainResult.Success(Unit), removeResult)
        assertEquals(DomainResult.Success(savedTrack), getResult)
        assertEquals(DomainResult.Success(listOf(savedTrack)), observeResult)
        assertEquals(listOf(draft), repository.addCalls)
        assertEquals(listOf(7L), repository.removeCalls)
        assertEquals(listOf(7L), repository.getCalls)
        assertEquals(1, repository.observeCalls)
        assertSame(repository, container.favoriteRepository)
        assertFalse(container.isDatabaseInitialized)
    }

    @Test
    fun useCaseAccess_doesNotTouchDatabaseWhenRepositoryIsProvidedLazily() {
        val databaseLazy = UninitializedDatabaseLazy()
        val repositoryLazy = lazy { FakeFavoriteRepository() }
        val container = createContainer(databaseLazy, repositoryLazy)

        container.addFavoriteUseCase
        container.removeFavoriteUseCase
        container.observeFavoritesUseCase
        container.getFavoriteUseCase

        assertFalse(container.isDatabaseInitialized)
        assertFalse(databaseLazy.isInitialized())
    }

    @Test
    fun localAudioUseCases_areLazyAndShareSingleLocalAudioRepository() {
        var localAudioRepositoryCreations = 0
        val localAudioRepositoryLazy = lazy {
            localAudioRepositoryCreations += 1
            FakeLocalAudioRepository()
        }
        val container = createContainer(
            databaseLazy = UninitializedDatabaseLazy(),
            repositoryLazy = lazy { FakeFavoriteRepository() },
            localAudioRepositoryLazy = localAudioRepositoryLazy,
        )

        assertFalse(container.isImportLocalAudioUseCaseInitialized)
        assertFalse(container.isRemoveLocalAudioUseCaseInitialized)
        assertFalse(container.isPrepareLocalAudioPlaybackUseCaseInitialized)
        assertFalse(container.isPlaybackControllerInitialized)
        assertFalse(container.isLocalAudioOperationCoordinatorInitialized)
        assertFalse(container.isLocalAudioPlaybackResourceReleaserInitialized)
        assertFalse(container.isLocalAudioRepositoryInitialized)

        val importUseCase = container.importLocalAudioUseCase
        assertTrue(container.isImportLocalAudioUseCaseInitialized)
        assertTrue(container.isLocalAudioOperationCoordinatorInitialized)
        assertFalse(container.isLocalAudioPlaybackResourceReleaserInitialized)
        assertFalse(container.isRemoveLocalAudioUseCaseInitialized)
        assertTrue(container.isLocalAudioRepositoryInitialized)
        val coordinator = container.localAudioOperationCoordinator
        assertSame(importUseCase, container.importLocalAudioUseCase)

        val removeUseCase = container.removeLocalAudioUseCase
        assertTrue(container.isRemoveLocalAudioUseCaseInitialized)
        assertTrue(container.isLocalAudioPlaybackResourceReleaserInitialized)
        assertSame(coordinator, container.localAudioOperationCoordinator)
        assertSame(container.localAudioPlaybackResourceReleaser, container.localAudioPlaybackResourceReleaser)
        assertSame(removeUseCase, container.removeLocalAudioUseCase)
        assertFalse(container.isPrepareLocalAudioPlaybackUseCaseInitialized)
        assertFalse(container.isPlaybackControllerInitialized)

        val prepareUseCase = container.prepareLocalAudioPlaybackUseCase
        assertTrue(container.isPrepareLocalAudioPlaybackUseCaseInitialized)
        assertTrue(container.isPlaybackControllerInitialized)
        assertSame(prepareUseCase, container.prepareLocalAudioPlaybackUseCase)
        assertSame(container.playbackController, container.playbackController)
        assertSame(localAudioRepositoryLazy.value, container.localAudioRepository)
        assertEquals(1, localAudioRepositoryCreations)
        assertFalse(container.isDatabaseInitialized)
        assertFalse(container.isFavoriteRepositoryInitialized)
    }

    private fun createContainer(
        databaseLazy: Lazy<MuseDatabase>,
        repositoryLazy: Lazy<FavoriteRepository>,
        localAudioRepositoryLazy: Lazy<LocalAudioRepository> = lazy { FakeLocalAudioRepository() },
    ): AppContainer {
        return AppContainer(
            databaseLazy = databaseLazy,
            favoriteRepositoryLazy = repositoryLazy,
            localAudioRepositoryLazy = localAudioRepositoryLazy,
            uriPermissionGatewayLazy = lazy { NoopUriPermissionGateway },
            audioMetadataReaderLazy = lazy { NoopAudioMetadataReader },
            playbackControllerLazy = lazy { FakePlaybackController },
            localAudioPlaybackResourceReleaserLazy = lazy { FakePlaybackController },
            localAudioOperationCoordinatorLazy =
                lazy(LazyThreadSafetyMode.SYNCHRONIZED) { LocalAudioOperationCoordinator() },
        )
    }

    private object FakePlaybackController : LocalAudioPlaybackResourceReleaser(), StoppablePlaybackController {
        override val capability: PlaybackCapability = PlaybackCapability()
        override val snapshot: PlaybackSnapshot = PlaybackSnapshot()

        override fun observeSnapshot(): Flow<PlaybackSnapshot> = flowOf(snapshot)

        override suspend fun prepare(request: PlaybackRequest): DomainResult<Unit> =
            DomainResult.Success(Unit)

        override suspend fun play() = Unit

        override suspend fun pause() = Unit

        override suspend fun seekTo(positionMs: Long) = Unit

        override suspend fun stopAndClear() = Unit

        override suspend fun release() = Unit

        override suspend fun currentLocalAudioId(): String? = null

        override suspend fun stopAndClearCurrentLocalAudio() = Unit
    }

    private object NoopUriPermissionGateway : UriPermissionGateway {
        override fun hasPersistedReadPermission(contentUri: String): DomainResult<Boolean> =
            DomainResult.Success(false)

        override fun takePersistedReadPermission(contentUri: String): DomainResult<Unit> =
            DomainResult.Success(Unit)

        override fun releasePersistedReadPermission(contentUri: String): DomainResult<Unit> =
            DomainResult.Success(Unit)
    }

    private object NoopAudioMetadataReader : AudioMetadataReader {
        override suspend fun readMetadata(contentUri: String): DomainResult<LocalAudioMetadata> =
            DomainResult.Failure(DomainError.Unavailable("Not used in wiring test"))
    }

    private class FakeLocalAudioRepository : LocalAudioRepository {
        private val files = mutableListOf<LocalAudioFile>()

        override suspend fun registerAudioFile(audioFile: LocalAudioFile): DomainResult<LocalAudioFile> {
            files += audioFile
            return DomainResult.Success(audioFile)
        }

        override suspend fun getAudioFile(audioId: String): DomainResult<LocalAudioFile> =
            files.firstOrNull { it.audioId == audioId }
                ?.let { DomainResult.Success(it) }
                ?: DomainResult.Failure(DomainError.NotFound("Audio file not found"))

        override suspend fun findAudioFileByContentUri(contentUri: String): DomainResult<LocalAudioFile?> =
            DomainResult.Success(files.firstOrNull { it.contentUri == contentUri })

        override fun observeAudioFiles(): Flow<DomainResult<List<LocalAudioFile>>> =
            flowOf(DomainResult.Success(files.toList()))

        override suspend fun removeAudioFile(audioId: String): DomainResult<Unit> =
            if (files.removeAll { it.audioId == audioId }) {
                DomainResult.Success(Unit)
            } else {
                DomainResult.Failure(DomainError.NotFound("Audio file not found"))
            }
    }

    private class UninitializedDatabaseLazy : Lazy<MuseDatabase> {
        override val value: MuseDatabase
            get() = error("Database must not be initialized in this test")

        override fun isInitialized(): Boolean = false
    }

    private class FakeFavoriteRepository : FavoriteRepository {
        val addCalls = mutableListOf<FavoriteTrackDraft>()
        val removeCalls = mutableListOf<Long>()
        val getCalls = mutableListOf<Long>()
        var observeCalls = 0

        var addResult: DomainResult<FavoriteTrack> =
            DomainResult.Failure(DomainError.Unavailable("Not configured in wiring test"))
        var removeResult: DomainResult<Unit> =
            DomainResult.Failure(DomainError.Unavailable("Not configured in wiring test"))
        var getResult: DomainResult<FavoriteTrack> =
            DomainResult.Failure(DomainError.Unavailable("Not configured in wiring test"))
        var observeResult: DomainResult<List<FavoriteTrack>> =
            DomainResult.Failure(DomainError.Unavailable("Not configured in wiring test"))

        override suspend fun addFavorite(draft: FavoriteTrackDraft): DomainResult<FavoriteTrack> {
            addCalls += draft
            return addResult
        }

        override suspend fun removeFavorite(favoriteId: Long): DomainResult<Unit> {
            removeCalls += favoriteId
            return removeResult
        }

        override suspend fun isFavorite(source: FavoriteSource): DomainResult<Boolean> =
            DomainResult.Failure(DomainError.Unavailable("Not used in wiring test"))

        override fun observeFavorites(): Flow<DomainResult<List<FavoriteTrack>>> {
            observeCalls += 1
            return flowOf(observeResult)
        }

        override suspend fun getFavorite(favoriteId: Long): DomainResult<FavoriteTrack> {
            getCalls += favoriteId
            return getResult
        }
    }
}
