package com.giangnam728828.museone.di

import android.content.Context
import com.giangnam728828.museone.coredata.local.FavoriteRepositoryImpl
import com.giangnam728828.museone.coredata.local.MuseDatabase
import com.giangnam728828.museone.domain.repository.FavoriteRepository

/**
 * 应用级依赖装配入口。
 *
 * 持有延迟初始化的 [MuseDatabase]（复用 [MuseDatabase.getInstance] 单例）与
 * [FavoriteRepository]（由 core-data 的 [FavoriteRepositoryImpl] 实现）。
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

    internal val isDatabaseInitialized: Boolean
        get() = graph.databaseLazy.isInitialized()

    internal val isFavoriteRepositoryInitialized: Boolean
        get() = graph.favoriteRepositoryLazy.isInitialized()

    private class AppGraph(
        val databaseLazy: Lazy<MuseDatabase>,
        val favoriteRepositoryLazy: Lazy<FavoriteRepository>,
    )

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
