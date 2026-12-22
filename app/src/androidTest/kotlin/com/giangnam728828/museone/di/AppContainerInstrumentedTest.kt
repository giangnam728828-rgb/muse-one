package com.giangnam728828.museone.di

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giangnam728828.museone.MuseOneApplication
import com.giangnam728828.museone.coreplayer.Media3PlaybackController
import com.giangnam728828.museone.coredata.local.FavoriteRepositoryImpl
import com.giangnam728828.museone.coredata.local.LocalAudioRepositoryImpl
import com.giangnam728828.museone.coredata.local.MuseDatabase
import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.localaudio.ImportLocalAudioUseCase
import com.giangnam728828.museone.domain.localaudio.RemoveLocalAudioUseCase
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppContainerInstrumentedTest {

    private val app: MuseOneApplication
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun application_createsAndHoldsContainer() {
        assertTrue(app is MuseOneApplication)
        assertNotNull(app.container)
    }

    @Test
    fun container_providesFavoriteRepositoryImplementation() {
        val repository = app.container.favoriteRepository
        assertTrue(repository is FavoriteRepositoryImpl)
    }

    @Test
    fun container_reusesSameFavoriteRepositoryInstance() {
        val container = app.container
        val first = container.favoriteRepository
        val second = container.favoriteRepository
        assertSame(first, second)
    }

    @Test
    fun container_providesAndReusesLocalAudioRepository() {
        val container = app.container
        val first = container.localAudioRepository
        assertTrue(first is LocalAudioRepositoryImpl)
        assertSame(first, container.localAudioRepository)
    }

    @Test
    fun container_providesSingletonLocalAudioUseCases() {
        val container = app.container
        val importUseCase = container.importLocalAudioUseCase
        val removeUseCase = container.removeLocalAudioUseCase
        assertEquals(ImportLocalAudioUseCase::class.java, importUseCase.javaClass)
        assertEquals(RemoveLocalAudioUseCase::class.java, removeUseCase.javaClass)
        assertSame(importUseCase, container.importLocalAudioUseCase)
        assertSame(removeUseCase, container.removeLocalAudioUseCase)
    }

    @Test
    fun container_providesSingleRealPlaybackControllerAndReleaserInstance() {
        val container = app.container
        val controller = container.playbackController
        assertTrue(controller is Media3PlaybackController)
        assertSame(controller, container.playbackController)
        assertSame(controller, container.localAudioPlaybackResourceReleaser)
        assertSame(container.prepareLocalAudioPlaybackUseCase, container.prepareLocalAudioPlaybackUseCase)
    }

    @Test
    fun container_usesApplicationScopedDatabaseSingletonAndRepositoryRoundTrip() = runBlocking {
        val container = app.container
        assertSame(MuseDatabase.getInstance(app), container.database)
        assertSame(container.database, container.database)

        val localEntryId = "wiring-test-${System.nanoTime()}"
        val draft = FavoriteTrackDraft(
            source = FavoriteSource.Local(localEntryId),
            title = "Wiring Test",
            artist = "MUSE",
        )
        val repository = container.favoriteRepository
        val saved = (repository.addFavorite(draft) as DomainResult.Success).value
        try {
            assertEquals(DomainResult.Success(saved), repository.getFavorite(saved.favoriteId))
            assertEquals(DomainResult.Success(true), repository.isFavorite(draft.source))

            val entity = container.database.favoriteDao().findBySource(
                sourceType = "LOCAL",
                sourceNamespace = "local",
                sourceItemId = localEntryId,
            )
            assertNotNull(entity)
            assertEquals(saved.favoriteId, entity!!.id)
        } finally {
            assertEquals(DomainResult.Success(Unit), repository.removeFavorite(saved.favoriteId))
        }
    }

    @Test
    fun newContainer_isLazyUntilRepositoryAccessed() {
        val container = AppContainer(app)
        assertFalse(container.isDatabaseInitialized)
        assertFalse(container.isFavoriteRepositoryInitialized)
        assertFalse(container.isLocalAudioRepositoryInitialized)

        val repository = container.favoriteRepository
        assertTrue(container.isFavoriteRepositoryInitialized)
        assertTrue(container.isDatabaseInitialized)
        assertFalse(container.isLocalAudioRepositoryInitialized)
        assertSame(repository, container.favoriteRepository)
        assertSame(MuseDatabase.getInstance(app), container.database)

        val audioRepository = container.localAudioRepository
        assertTrue(container.isLocalAudioRepositoryInitialized)
        assertSame(audioRepository, container.localAudioRepository)
        assertFalse(container.isImportLocalAudioUseCaseInitialized)
        assertFalse(container.isRemoveLocalAudioUseCaseInitialized)

        val importUseCase = container.importLocalAudioUseCase
        assertTrue(container.isImportLocalAudioUseCaseInitialized)
        assertTrue(container.isLocalAudioOperationCoordinatorInitialized)
        assertFalse(container.isLocalAudioPlaybackResourceReleaserInitialized)
        assertFalse(container.isRemoveLocalAudioUseCaseInitialized)
        assertSame(importUseCase, container.importLocalAudioUseCase)
        val coordinator = container.localAudioOperationCoordinator
        container.removeLocalAudioUseCase
        assertTrue(container.isLocalAudioPlaybackResourceReleaserInitialized)
        assertSame(coordinator, container.localAudioOperationCoordinator)
        assertSame(
            container.localAudioPlaybackResourceReleaser,
            container.localAudioPlaybackResourceReleaser,
        )
    }
}
