package com.giangnam728828.museone.di

import android.content.Context
import com.giangnam728828.museone.coreadapters.localaudio.AndroidAudioMetadataReader
import com.giangnam728828.museone.coreadapters.localaudio.AndroidUriPermissionGateway
import com.giangnam728828.museone.coreplayer.Media3PlaybackController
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
import com.giangnam728828.museone.domain.localaudio.PrepareLocalAudioPlaybackUseCase
import com.giangnam728828.museone.domain.localaudio.RemoveLocalAudioUseCase
import com.giangnam728828.museone.domain.localaudio.UriPermissionGateway
import com.giangnam728828.museone.domain.playback.LocalAudioPlaybackResourceReleaser
import com.giangnam728828.museone.domain.playback.StoppablePlaybackController
import com.giangnam728828.museone.domain.repository.FavoriteRepository
import com.giangnam728828.museone.domain.repository.LocalAudioRepository

/**
 * 应用级依赖装配入口。
 *
 * 持有延迟初始化的 [MuseDatabase]、[FavoriteRepository]、[LocalAudioRepository]、
 * 四个收藏用例，以及本地音频导入/移除/播放准备用例。
 *
 * 本地音频导入、移除与播放准备共享同一个 [LocalAudioOperationCoordinator] 实例；
 * [StoppablePlaybackController] 与 [LocalAudioPlaybackResourceReleaser] 由同一个
 * [Media3PlaybackController] 实例提供，确保播放控制与资源释放操作同一播放器。
 * 播放器为应用级单例，不放在 Activity、Composable 或 ViewModel 中。
 *
 * 仅 app 层可见 Room / Android / Media3 适配器类型，不向 core-domain / core-ui 泄漏。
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
        playbackControllerLazy: Lazy<StoppablePlaybackController>,
        localAudioPlaybackResourceReleaserLazy: Lazy<LocalAudioPlaybackResourceReleaser>,
        localAudioOperationCoordinatorLazy: Lazy<LocalAudioOperationCoordinator> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) { LocalAudioOperationCoordinator() },
    ) : this(
        AppGraph(
            databaseLazy = databaseLazy,
            favoriteRepositoryLazy = favoriteRepositoryLazy,
            localAudioRepositoryLazy = localAudioRepositoryLazy,
            uriPermissionGatewayLazy = uriPermissionGatewayLazy,
            audioMetadataReaderLazy = audioMetadataReaderLazy,
            playbackControllerLazy = playbackControllerLazy,
            localAudioPlaybackResourceReleaserLazy = localAudioPlaybackResourceReleaserLazy,
            localAudioOperationCoordinatorLazy = localAudioOperationCoordinatorLazy,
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

    /** 应用级单例导入用例：与移除/播放准备共享同一协调器。 */
    val importLocalAudioUseCase: ImportLocalAudioUseCase
        get() = graph.importLocalAudioUseCaseLazy.value

    /** 应用级单例移除用例：与导入/播放准备共享同一协调器。 */
    val removeLocalAudioUseCase: RemoveLocalAudioUseCase
        get() = graph.removeLocalAudioUseCaseLazy.value

    /** 应用级单例播放准备用例：实时查询数据库与授权，在共享锁内调用播放器准备。 */
    val prepareLocalAudioPlaybackUseCase: PrepareLocalAudioPlaybackUseCase
        get() = graph.prepareLocalAudioPlaybackUseCaseLazy.value

    /** 应用级播放器控制器，页面/ViewModel 不拥有其实例。 */
    val playbackController: StoppablePlaybackController
        get() = graph.playbackControllerLazy.value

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

    internal val isPrepareLocalAudioPlaybackUseCaseInitialized: Boolean
        get() = graph.prepareLocalAudioPlaybackUseCaseLazy.isInitialized()

    internal val isPlaybackControllerInitialized: Boolean
        get() = graph.playbackControllerLazy.isInitialized()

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
        val playbackControllerLazy: Lazy<StoppablePlaybackController>,
        val localAudioPlaybackResourceReleaserLazy: Lazy<LocalAudioPlaybackResourceReleaser>,
        val localAudioOperationCoordinatorLazy: Lazy<LocalAudioOperationCoordinator>,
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

        val prepareLocalAudioPlaybackUseCaseLazy: Lazy<PrepareLocalAudioPlaybackUseCase> =
            lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                PrepareLocalAudioPlaybackUseCase(
                    localAudioRepository = localAudioRepositoryLazy.value,
                    uriPermissionGateway = uriPermissionGatewayLazy.value,
                    playbackController = playbackControllerLazy.value,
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
            // 唯一播放器实例：PlaybackController 与 Releaser 共享同一个对象。
            val playbackControllerLazy: Lazy<Media3PlaybackController> =
                lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                    Media3PlaybackController(applicationContext)
                }
            val stoppableControllerLazy: Lazy<StoppablePlaybackController> = playbackControllerLazy
            val playbackReleaserLazy: Lazy<LocalAudioPlaybackResourceReleaser> = playbackControllerLazy
            return AppGraph(
                databaseLazy = databaseLazy,
                favoriteRepositoryLazy = favoriteRepositoryLazy,
                localAudioRepositoryLazy = localAudioRepositoryLazy,
                uriPermissionGatewayLazy = uriPermissionGatewayLazy,
                audioMetadataReaderLazy = audioMetadataReaderLazy,
                playbackControllerLazy = stoppableControllerLazy,
                localAudioPlaybackResourceReleaserLazy = playbackReleaserLazy,
                localAudioOperationCoordinatorLazy = localAudioOperationCoordinatorLazy,
            )
        }
    }
}
