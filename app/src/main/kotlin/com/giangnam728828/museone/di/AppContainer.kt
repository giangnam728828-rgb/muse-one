package com.giangnam728828.museone.di

import android.content.Context
import com.giangnam728828.museone.coreadapters.localaudio.AndroidAudioMetadataReader
import com.giangnam728828.museone.coreadapters.localaudio.AndroidUriPermissionGateway
import com.giangnam728828.museone.coredata.local.FavoriteRepositoryImpl
import com.giangnam728828.museone.coredata.local.LocalAudioRepositoryImpl
import com.giangnam728828.museone.coredata.local.MuseDatabase
import com.giangnam728828.museone.domain.favorite.AddFavoriteUseCase
import com.giangnam728828.museone.domain.favorite.GetFavoriteUseCase
import com.giangnam728828.museone.domain.favorite.ObserveFavoritesUseCase
import com.giangnam728828.museone.domain.favorite.RemoveFavoriteUseCase
import com.giangnam728828.museone.domain.localaudio.AudioMetadataReader
import com.giangnam728828.museone.domain.localaudio.ImportLocalAudioUseCase
import com.giangnam728828.museone.domain.localaudio.LocalAudioOperationCoordinator
import com.giangnam728828.museone.domain.localaudio.RemoveLocalAudioUseCase
import com.giangnam728828.museone.domain.localaudio.UriPermissionGateway
import com.giangnam728828.museone.domain.playback.LocalAudioPlaybackResourceReleaser
import com.giangnam728828.museone.domain.repository.FavoriteRepository
import com.giangnam728828.museone.domain.repository.LocalAudioRepository

/**
 * 应用级依赖装配入口。
 *
 * 持有延迟初始化的 [MuseDatabase]（复用 [MuseDatabase.getInstance] 单例）、
 * [FavoriteRepository]（由 core-data 的 [FavoriteRepositoryImpl] 实现）、
 * [LocalAudioRepository]（由 core-data 的 [LocalAudioRepositoryImpl] 实现）、
 * 共享收藏仓库实例的四个收藏用例（[AddFavoriteUseCase]、[RemoveFavoriteUseCase]、
 * [ObserveFavoritesUseCase]、[GetFavoriteUseCase]），以及单例的本地音频导入/移除用例
 * （[ImportLocalAudioUseCase] 与 [RemoveLocalAudioUseCase]）。两个本地音频用例必须注入
 * 同一个 [LocalAudioOperationCoordinator] 实例，以共享同一互斥锁串行化授权与数据库变更；
 * 移除用例同时注入 [LocalAudioPlaybackResourceReleaser]（当前为安全占位实现，后续由播放层替换）。
 *
 * 仅 app 层可见 Room / Android 适配器相关类型，不向 core-domain / core-ui 泄漏。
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
        localAudioRepositoryLazy: Lazy<LocalAudioRepository>,
        uriPermissionGatewayLazy: Lazy<UriPermissionGateway>,
        audioMetadataReaderLazy: Lazy<AudioMetadataReader>,
        localAudioOperationCoordinatorLazy: Lazy<LocalAudioOperationCoordinator> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { LocalAudioOperationCoordinator() },
        localAudioPlaybackResourceReleaserLazy: Lazy<LocalAudioPlaybackResourceReleaser> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { NoOpLocalAudioPlaybackResourceReleaser },
    ) : this(
        AppGraph(
            databaseLazy = databaseLazy,
            favoriteRepositoryLazy = favoriteRepositoryLazy,
            localAudioRepositoryLazy = localAudioRepositoryLazy,
            uriPermissionGatewayLazy = uriPermissionGatewayLazy,
            audioMetadataReaderLazy = audioMetadataReaderLazy,
            localAudioOperationCoordinatorLazy = localAudioOperationCoordinatorLazy,
            localAudioPlaybackResourceReleaserLazy = localAudioPlaybackResourceReleaserLazy,
        ),
    )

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

    /** 应用级单例导入用例：与移除用例共享同一协调器进行授权/数据库变更串行化。 */
    val importLocalAudioUseCase: ImportLocalAudioUseCase
        get() = graph.importLocalAudioUseCaseLazy.value

    /** 应用级单例移除用例：与导入用例共享同一协调器进行授权/数据库变更串行化。 */
    val removeLocalAudioUseCase: RemoveLocalAudioUseCase
        get() = graph.removeLocalAudioUseCaseLazy.value

    internal val localAudioOperationCoordinator: LocalAudioOperationCoordinator
        get() = graph.localAudioOperationCoordinatorLazy.value

    internal val localAudioPlaybackResourceReleaser: LocalAudioPlaybackResourceReleaser
        get() = graph.localAudioPlaybackResourceReleaserLazy.value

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

    internal val isImportLocalAudioUseCaseInitialized: Boolean
        get() = graph.importLocalAudioUseCaseLazy.isInitialized()

    internal val isRemoveLocalAudioUseCaseInitialized: Boolean
        get() = graph.removeLocalAudioUseCaseLazy.isInitialized()

    internal val isLocalAudioOperationCoordinatorInitialized: Boolean
        get() = graph.localAudioOperationCoordinatorLazy.isInitialized()

    internal val isLocalAudioPlaybackResourceReleaserInitialized: Boolean
        get() = graph.localAudioPlaybackResourceReleaserLazy.isInitialized()

    private class AppGraph(
        val databaseLazy: Lazy<MuseDatabase>,
        val favoriteRepositoryLazy: Lazy<FavoriteRepository>,
        val localAudioRepositoryLazy: Lazy<LocalAudioRepository>,
        val uriPermissionGatewayLazy: Lazy<UriPermissionGateway>,
        val audioMetadataReaderLazy: Lazy<AudioMetadataReader>,
        val localAudioOperationCoordinatorLazy: Lazy<LocalAudioOperationCoordinator>,
        val localAudioPlaybackResourceReleaserLazy: Lazy<LocalAudioPlaybackResourceReleaser>,
    ) {
        val addFavoriteUseCaseLazy: Lazy<AddFavoriteUseCase> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { AddFavoriteUseCase(favoriteRepositoryLazy.value) }

        val removeFavoriteUseCaseLazy: Lazy<RemoveFavoriteUseCase> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { RemoveFavoriteUseCase(favoriteRepositoryLazy.value) }

        val observeFavoritesUseCaseLazy: Lazy<ObserveFavoritesUseCase> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { ObserveFavoritesUseCase(favoriteRepositoryLazy.value) }

        val getFavoriteUseCaseLazy: Lazy<GetFavoriteUseCase> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { GetFavoriteUseCase(favoriteRepositoryLazy.value) }

        val importLocalAudioUseCaseLazy: Lazy<ImportLocalAudioUseCase> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                ImportLocalAudioUseCase(
                    localAudioRepository = localAudioRepositoryLazy.value,
                    uriPermissionGateway = uriPermissionGatewayLazy.value,
                    audioMetadataReader = audioMetadataReaderLazy.value,
                    coordinator = localAudioOperationCoordinatorLazy.value,
                )
            }

        val removeLocalAudioUseCaseLazy: Lazy<RemoveLocalAudioUseCase> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                RemoveLocalAudioUseCase(
                    localAudioRepository = localAudioRepositoryLazy.value,
                    uriPermissionGateway = uriPermissionGatewayLazy.value,
                    playbackResourceReleaser = localAudioPlaybackResourceReleaserLazy.value,
                    coordinator = localAudioOperationCoordinatorLazy.value,
                )
            }
    }

    private companion object {
        fun createAppGraph(applicationContext: Context): AppGraph {
            val databaseLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                MuseDatabase.getInstance(applicationContext)
            }
            val favoriteRepositoryLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                FavoriteRepositoryImpl(databaseLazy.value)
            }
            val localAudioRepositoryLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                LocalAudioRepositoryImpl(databaseLazy.value)
            }
            val uriPermissionGatewayLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                AndroidUriPermissionGateway(applicationContext)
            }
            val audioMetadataReaderLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                AndroidAudioMetadataReader(applicationContext)
            }
            val localAudioOperationCoordinatorLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                LocalAudioOperationCoordinator()
            }
            val localAudioPlaybackResourceReleaserLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                NoOpLocalAudioPlaybackResourceReleaser
            }
            return AppGraph(
                databaseLazy = databaseLazy,
                favoriteRepositoryLazy = favoriteRepositoryLazy,
                localAudioRepositoryLazy = localAudioRepositoryLazy,
                uriPermissionGatewayLazy = uriPermissionGatewayLazy,
                audioMetadataReaderLazy = audioMetadataReaderLazy,
                localAudioOperationCoordinatorLazy = localAudioOperationCoordinatorLazy,
                localAudioPlaybackResourceReleaserLazy = localAudioPlaybackResourceReleaserLazy,
            )
        }
    }
}
