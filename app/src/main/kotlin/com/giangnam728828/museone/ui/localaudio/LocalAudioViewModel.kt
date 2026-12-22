package com.giangnam728828.museone.ui.localaudio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giangnam728828.museone.domain.localaudio.ImportLocalAudioUseCase
import com.giangnam728828.museone.domain.localaudio.LocalAudioSelection
import com.giangnam728828.museone.domain.localaudio.PrepareLocalAudioPlaybackUseCase
import com.giangnam728828.museone.domain.localaudio.RemoveLocalAudioUseCase
import com.giangnam728828.museone.domain.playback.PlaybackSnapshot
import com.giangnam728828.museone.domain.playback.PlaybackStatus
import com.giangnam728828.museone.domain.playback.StoppablePlaybackController
import com.giangnam728828.museone.domain.repository.LocalAudioRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 本地音频库管理 ViewModel：导入、列表观察、移除与本地播放控制。
 *
 * 只依赖领域用例/契约，不访问 ExoPlayer、Room 或 Android 授权 API；
 * 播放状态完全来自 [StoppablePlaybackController.observeSnapshot]，UI 不自行推断播放状态。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocalAudioViewModel(
    private val importLocalAudioUseCase: ImportLocalAudioUseCase,
    private val removeLocalAudioUseCase: RemoveLocalAudioUseCase,
    private val prepareLocalAudioPlaybackUseCase: PrepareLocalAudioPlaybackUseCase,
    private val playbackController: StoppablePlaybackController,
    private val localAudioRepository: LocalAudioRepository,
) : ViewModel() {

    private val retryTrigger = MutableStateFlow(0)
    private val importStatus = MutableStateFlow<LocalAudioImportStatus>(LocalAudioImportStatus.Idle)
    private val removeStatus = MutableStateFlow<LocalAudioRemoveStatus>(LocalAudioRemoveStatus.Idle)
    private val playbackPreparing = MutableStateFlow(false)
    private val playbackFailure = MutableStateFlow<String?>(null)
    private val lastPlaybackAudioId = MutableStateFlow<String?>(null)

    /**
     * 导入、移除与播放准备共用的单次提交门闩：仅为 UI 辅助保护，
     * 真正的跨入口一致性由领域层共享 LocalAudioOperationCoordinator 保证。
     */
    private val operationInFlight = AtomicBoolean(false)

    private val libraryState: Flow<LocalAudioLibraryState> = retryTrigger.flatMapLatest {
        flow {
            emit(LocalAudioLibraryState.Loading)
            localAudioRepository.observeAudioFiles()
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    emit(DomainResult.Failure(DomainError.Unavailable("Local audio storage unavailable")))
                }
                .collect { result ->
                    emit(
                        when (result) {
                            is DomainResult.Success -> LocalAudioLibraryState.Loaded(result.value)
                            is DomainResult.Failure -> LocalAudioLibraryState.Error(
                                LOCAL_AUDIO_LIBRARY_ERROR_MESSAGE,
                            )
                        },
                    )
                }
        }
    }

    private data class PlaybackUi(
        val snapshot: PlaybackSnapshot,
        val preparing: Boolean,
        val failure: String?,
    )

    private val playbackState: Flow<PlaybackUi> = combine(
        playbackController.observeSnapshot(),
        playbackPreparing,
        playbackFailure,
    ) { snapshot, preparing, failure ->
        PlaybackUi(snapshot, preparing, failure)
    }

    val uiState: StateFlow<LocalAudioUiState> = combine(
        libraryState,
        importStatus,
        removeStatus,
        playbackState,
    ) { library, importing, removing, playback ->
        LocalAudioUiState(
            library = library,
            importStatus = importing,
            removeStatus = removing,
            playback = playback.snapshot,
            playbackPreparing = playback.preparing,
            playbackFailure = playback.failure.takeIf { playback.snapshot.status == PlaybackStatus.ERROR }
                ?: playback.failure,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = LocalAudioUiState(),
    )

    fun retryLibrary() {
        retryTrigger.update { it + 1 }
    }

    /**
     * 导入用户在系统文件选择器中选择的单个音频文件；移除或播放准备进行中时忽略新请求。
     */
    fun importAudio(selection: LocalAudioSelection) {
        if (!operationInFlight.compareAndSet(false, true)) return
        importStatus.value = LocalAudioImportStatus.Importing
        removeStatus.value = LocalAudioRemoveStatus.Idle
        viewModelScope.launch {
            try {
                val result = importLocalAudioUseCase(selection)
                importStatus.value = when (result) {
                    is DomainResult.Success -> LocalAudioImportStatus.Imported
                    is DomainResult.Failure -> LocalAudioImportStatus.Failed(
                        LOCAL_AUDIO_IMPORT_FAILURE_MESSAGE,
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                importStatus.value = LocalAudioImportStatus.Failed(LOCAL_AUDIO_IMPORT_FAILURE_MESSAGE)
            } finally {
                operationInFlight.set(false)
            }
        }
    }

    /**
     * 从 MUSE ONE 本地音频库移除资源登记；导入或播放准备进行中时忽略新请求。
     */
    fun removeAudio(audioId: String) {
        if (!operationInFlight.compareAndSet(false, true)) return
        removeStatus.value = LocalAudioRemoveStatus.Removing(audioId)
        importStatus.value = LocalAudioImportStatus.Idle
        viewModelScope.launch {
            try {
                val result = removeLocalAudioUseCase(audioId)
                removeStatus.value = when (result) {
                    is DomainResult.Success -> {
                        if (lastPlaybackAudioId.value == audioId) lastPlaybackAudioId.value = null
                        LocalAudioRemoveStatus.Removed
                    }
                    is DomainResult.Failure -> LocalAudioRemoveStatus.Failed(
                        LOCAL_AUDIO_REMOVE_FAILURE_MESSAGE,
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                removeStatus.value = LocalAudioRemoveStatus.Failed(LOCAL_AUDIO_REMOVE_FAILURE_MESSAGE)
            } finally {
                operationInFlight.set(false)
            }
        }
    }

    /**
     * 以稳定 localAudioId 准备并播放本地音频。URI 由用例实时从数据库取得，不信任 UI 传入的引用。
     */
    fun playAudio(audioId: String, startPositionMs: Long = 0L) {
        if (!operationInFlight.compareAndSet(false, true)) return
        playbackPreparing.value = true
        playbackFailure.value = null
        lastPlaybackAudioId.value = audioId
        viewModelScope.launch {
            try {
                val result = prepareLocalAudioPlaybackUseCase(audioId, startPositionMs, autoPlay = true)
                if (result is DomainResult.Failure) {
                    playbackFailure.value = LOCAL_AUDIO_PLAYBACK_FAILURE_MESSAGE
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                playbackFailure.value = LOCAL_AUDIO_PLAYBACK_FAILURE_MESSAGE
            } finally {
                playbackPreparing.value = false
                operationInFlight.set(false)
            }
        }
    }

    /** 根据播放器实际快照切换播放/暂停，UI 不推断状态。 */
    fun togglePlayPause() {
        viewModelScope.launch {
            try {
                val current = playbackController.snapshot
                if (current.currentTrackId == null) return@launch
                when (current.status) {
                    PlaybackStatus.PLAYING -> playbackController.pause()
                    PlaybackStatus.READY, PlaybackStatus.PAUSED, PlaybackStatus.ENDED ->
                        playbackController.play()
                    else -> Unit
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                playbackFailure.value = LOCAL_AUDIO_PLAYBACK_FAILURE_MESSAGE
            }
        }
    }

    /** 拖动进度条结束后提交目标位置。 */
    fun seekTo(positionMs: Long) {
        viewModelScope.launch {
            try {
                playbackController.seekTo(positionMs)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                playbackFailure.value = LOCAL_AUDIO_PLAYBACK_FAILURE_MESSAGE
            }
        }
    }

    /** 停止并清空当前媒体项，但不销毁应用级播放器实例。 */
    fun stopPlayback() {
        viewModelScope.launch {
            try {
                playbackController.stopAndClear()
                lastPlaybackAudioId.value = null
                playbackFailure.value = null
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                playbackFailure.value = LOCAL_AUDIO_PLAYBACK_FAILURE_MESSAGE
            }
        }
    }

    /** 失败后重试最近一次本地曲目。 */
    fun retryPlayback() {
        lastPlaybackAudioId.value?.let { playAudio(it, 0L) }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
