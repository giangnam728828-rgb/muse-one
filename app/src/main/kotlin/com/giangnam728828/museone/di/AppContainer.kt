package com.giangnam728828.museone.di

import android.content.Context
import com.giangnam728828.museone.coredata.local.FavoriteRepositoryImpl
import com.giangnam728828.museone.coredata.local.LocalAudioRepositoryImpl
import com.giangnam728828.museone.coredata.local.MuseDatabase
import com.giangnam728828.museone.domain.favorite.AddFavoriteUseCase
import com.giangnam728828.museone.domain.favorite.GetFavoriteUseCase
import com.giangnam728828.museone.domain.favorite.ObserveFavoritesUseCase
import com.giangnam728828.museone.domain.favorite.RemoveFavoriteUseCase
import com.giangnam728828.museone.domain.repository.FavoriteRepository
import com.giangnam728828.museone.domain.repository.LocalAudioRepository

/**
 * 应用级依赖装配入口。
 *
 * 持有延迟初始化的 [MuseDatabase]（复用 [MuseDatabase.getInstance] 单例）、
 * [FavoriteRepository]（由 core-data 的 [FavoriteRepositoryImpl] 实现）、
 * [LocalAudioRepository]（由 core-data 的 [LocalAudioRepositoryImpl] 实现），以及共享收藏仓库实例的
 * 四个收藏用例：[AddFavoriteUseCase]、[RemoveFavoriteUseCase]、[ObserveFavoritesUseCase]、[GetFavoriteUseCase]。
 * 仅 app 层可见 Room 相关类型，不向 core-domain / core-ui 泄漏。
 */
class AppContainer private constructor(
    private val graph: AppGraph,
) {
    constructor(context: Context) : this(
        createAppGraph(context.applicationContext ?: context),
    )

    internal constructor(
        databaseLazy: Lazy<MuseDatabase>,
        favoriteRepositoryLazy: Lazy<FavoriteRepository>,
    ) : this(AppGraph(databaseLazy, favoriteRepositoryLazy))

    val database: MuseDatabase
        get() = graph.databaseLazy.value

    val favoriteRepository: FavoriteRepository
        get() = graph.favoriteRepositoryLazy.value

    val localAudioRepository: LocalAudioRepository
        get() = graph.localAudioRepositoryLazy.value

    val addFavoriteUseCase: AddFavoriteUseCase
        get() = graph.addFavoriteUseCaseLazy.value

    val removeFavoriteUseCase: RemoveFavoriteUseCase
        get() = graph.removeFavoriteUseCaseLazy.value

    val observeFavoritesUseCase: ObserveFavoritesUseCase
        get() = graph.observeFavoritesUseCaseLazy.value

    val getFavoriteUseCase: GetFavoriteUseCase
        get() = graph.getFavoriteUseCaseLazy.value

    internal val isDatabaseInitialized: Boolean
        get() = graph.databaseLazy.isInitialized()

    internal val isFavoriteRepositoryInitialized: Boolean
        get() = graph.favoriteRepositoryLazy.isInitialized()

    internal val isLocalAudioRepositoryInitialized: Boolean
        get() = graph.localAudioRepositoryLazy.isInitialized()

    internal val isAddFavoriteUseCaseInitialized: Boolean
        get() = graph.addFavoriteUseCaseLazy.isInitialized()

    internal val isRemoveFavoriteUseCaseInitialized: Boolean
        get() = graph.removeFavoriteUseCaseLazy.isInitialized()

    internal val isObserveFavoritesUseCaseInitialized: Boolean
        get() = graph.observeFavoritesUseCaseLazy.isInitialized()

    internal val isGetFavoriteUseCaseInitialized: Boolean
        get() = graph.getFavoriteUseCaseLazy.isInitialized()

    private class AppGraph(
        val databaseLazy: Lazy<MuseDatabase>,
        val favoriteRepositoryLazy: Lazy<FavoriteRepository>,
    ) {
        val localAudioRepositoryLazy: Lazy<LocalAudioRepository> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { LocalAudioRepositoryImpl(databaseLazy.value) }

        val addFavoriteUseCaseLazy: Lazy<AddFavoriteUseCase> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { AddFavoriteUseCase(favoriteRepositoryLazy.value) }

        val removeFavoriteUseCaseLazy: Lazy<RemoveFavoriteUseCase> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { RemoveFavoriteUseCase(favoriteRepositoryLazy.value) }

        val observeFavoritesUseCaseLazy: Lazy<ObserveFavoritesUseCase> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { ObserveFavoritesUseCase(favoriteRepositoryLazy.value) }

        val getFavoriteUseCaseLazy: Lazy<GetFavoriteUseCase> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { GetFavoriteUseCase(favoriteRepositoryLazy.value) }
    }

    private companion object {
        fun createAppGraph(applicationContext: Context): AppGraph {
            val databaseLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                MuseDatabase.getInstance(applicationContext)
            }
            val favoriteRepositoryLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                FavoriteRepositoryImpl(databaseLazy.value)
            }
            return AppGraph(databaseLazy, favoriteRepositoryLazy)
        }
    }
}
