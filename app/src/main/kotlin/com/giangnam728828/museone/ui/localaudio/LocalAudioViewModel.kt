package com.giangnam728828.museone.ui.localaudio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giangnam728828.museone.domain.localaudio.ImportLocalAudioUseCase
import com.giangnam728828.museone.domain.localaudio.LocalAudioSelection
import com.giangnam728828.museone.domain.localaudio.RemoveLocalAudioUseCase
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
 * 本地音频库管理 ViewModel：导入（SAF 选择后）、列表观察与移除。
 * 只依赖领域用例与领域仓库接口，不直接访问 Room/Android 授权 API；错误信息均为不含 URI/文件名的通用文案。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocalAudioViewModel(
    private val importLocalAudioUseCase: ImportLocalAudioUseCase,
    private val removeLocalAudioUseCase: RemoveLocalAudioUseCase,
    private val localAudioRepository: LocalAudioRepository,
) : ViewModel() {

    private val retryTrigger = MutableStateFlow(0)
    private val importStatus = MutableStateFlow<LocalAudioImportStatus>(LocalAudioImportStatus.Idle)
    private val removeStatus = MutableStateFlow<LocalAudioRemoveStatus>(LocalAudioRemoveStatus.Idle)

    /**
     * 导入与移除共用的单次提交门闩：任一操作进行期间拒绝同时提交另一类操作。
     * 此门闩仅为 UI 交互层辅助保护，跨用例一致性仍由领域层共享协调器保证。
     */
    private val operationInFlight = AtomicBoolean(false)

    private val libraryState: Flow<LocalAudioLibraryState> = retryTrigger.flatMapLatest {
        flow {
            emit(LocalAudioLibraryState.Loading)
            localAudioRepository.observeAudioFiles()
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    emit(
                        DomainResult.Failure(
                            DomainError.Unavailable("Local audio storage unavailable"),
                        ),
                    )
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

    val uiState: StateFlow<LocalAudioUiState> = combine(
        libraryState,
        importStatus,
        removeStatus,
    ) { library, importing, removing ->
        LocalAudioUiState(
            library = library,
            importStatus = importing,
            removeStatus = removing,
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
     * 导入用户在系统文件选择器中选择的单个音频文件；已有同 contentUri 或并发重复提交时由用例与互斥保护。
     * 移除进行中时忽略新的导入请求。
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
     * 从 MUSE ONE 本地音频库移除资源登记（UI 层确认后调用）。导入进行中时忽略新的移除请求。
     */
    fun removeAudio(audioId: String) {
        if (!operationInFlight.compareAndSet(false, true)) return
        removeStatus.value = LocalAudioRemoveStatus.Removing(audioId)
        importStatus.value = LocalAudioImportStatus.Idle
        viewModelScope.launch {
            try {
                val result = removeLocalAudioUseCase(audioId)
                removeStatus.value = when (result) {
                    is DomainResult.Success -> LocalAudioRemoveStatus.Removed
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

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
