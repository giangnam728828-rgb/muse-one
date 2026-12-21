package com.giangnam728828.museone.di

import com.giangnam728828.museone.coredata.local.MuseDatabase
import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.repository.FavoriteRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppContainerWiringTest {

    @Test
    fun container_doesNotInitializeDatabaseOrRepositoryOnConstruction() {
        val databaseLazy = UninitializedDatabaseLazy()
        val repositoryLazy = lazy { FakeFavoriteRepository() }

        val container = AppContainer(databaseLazy, repositoryLazy)

        assertFalse(container.isDatabaseInitialized)
        assertFalse(container.isFavoriteRepositoryInitialized)
        assertFalse(databaseLazy.isInitialized())
        assertFalse(repositoryLazy.isInitialized())
    }

    @Test
    fun container_reusesSameRepositoryInstance() {
        val databaseLazy = UninitializedDatabaseLazy()
        val expected = FakeFavoriteRepository()
        val repositoryLazy = lazy { expected }

        val container = AppContainer(databaseLazy, repositoryLazy)

        val first = container.favoriteRepository
        val second = container.favoriteRepository

        assertSame(expected, first)
        assertSame(first, second)
        assertTrue(container.isFavoriteRepositoryInitialized)
        assertFalse(container.isDatabaseInitialized)
    }

    private class UninitializedDatabaseLazy : Lazy<MuseDatabase> {
        override val value: MuseDatabase
            get() = error("Database must not be initialized in this test")

        override fun isInitialized(): Boolean = false
    }

    private class FakeFavoriteRepository : FavoriteRepository {
        override suspend fun addFavorite(draft: FavoriteTrackDraft): DomainResult<FavoriteTrack> =
            DomainResult.Failure(DomainError.Unavailable("Not used in wiring test"))

        override suspend fun removeFavorite(favoriteId: Long): DomainResult<Unit> =
            DomainResult.Failure(DomainError.Unavailable("Not used in wiring test"))

        override suspend fun isFavorite(source: FavoriteSource): DomainResult<Boolean> =
            DomainResult.Failure(DomainError.Unavailable("Not used in wiring test"))

        override fun observeFavorites(): Flow<DomainResult<List<FavoriteTrack>>> = emptyFlow()

        override suspend fun getFavorite(favoriteId: Long): DomainResult<FavoriteTrack> =
            DomainResult.Failure(DomainError.Unavailable("Not used in wiring test"))
    }
}
