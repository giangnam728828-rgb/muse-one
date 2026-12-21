package com.giangnam728828.museone.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giangnam728828.museone.domain.favorite.AddFavoriteUseCase
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.favorite.ObserveFavoritesUseCase
import com.giangnam728828.museone.domain.favorite.RemoveFavoriteUseCase
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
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
 * 本地收藏 Presentation 层 ViewModel。
 *
 * 仅依赖领域用例（[AddFavoriteUseCase]、[RemoveFavoriteUseCase]、[ObserveFavoritesUseCase]），
 * 不直接创建 Repository、DAO 或数据库。
 *
 * 观察链路使用 [flatMapLatest] + 重试触发器：仓库 Flow 在发出 `DomainResult.Failure` 后会完成，
 * 因此 [retry] 会真正重新订阅 [ObserveFavoritesUseCase]，而不是只把 UI 状态改回 Loading。
 * 列表的唯一事实来源是仓库 Flow，添加/删除成功后不会乐观修改列表。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FavoritesViewModel(
    private val addFavoriteUseCase: AddFavoriteUseCase,
    private val removeFavoriteUseCase: RemoveFavoriteUseCase,
    private val observeFavoritesUseCase: ObserveFavoritesUseCase,
) : ViewModel() {

    private val retryTrigger = MutableStateFlow(0)
    private val isPendingState = MutableStateFlow(false)
    private val operationInFlight = AtomicBoolean(false)

    private val _events = MutableSharedFlow<FavoritesEvent>(extraBufferCapacity = EVENT_BUFFER_CAPACITY)
    val events: SharedFlow<FavoritesEvent> = _events

    private val favoritesState: Flow<FavoritesUiState> = retryTrigger.flatMapLatest {
        flow {
            emit(FavoritesUiState.Loading)
            observeFavoritesUseCase()
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    emit(
                        DomainResult.Failure(
                            DomainError.Unavailable(throwable.message ?: "无法读取本地收藏"),
                        ),
                    )
                }
                .collect { result -> emit(result.toUiState()) }
        }
    }

    val uiState: StateFlow<FavoritesUiState> = combine(favoritesState, isPendingState) { state, pending ->
        if (state is FavoritesUiState.Success) state.copy(isPending = pending) else state
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = FavoritesUiState.Loading,
    )

    /**
     * 重新订阅收藏观察 Flow。仓库 Flow 在 Failure 后已完成，仅重置 UI 状态无法恢复数据，
     * 这里通过递增重试触发器取消旧订阅并重新调用 [ObserveFavoritesUseCase]。
     */
    fun retry() {
        retryTrigger.update { it + 1 }
    }

    fun addFavorite(draft: FavoriteTrackDraft) {
        launchOperation {
            when (val result = addFavoriteUseCase(draft)) {
                is DomainResult.Success -> _events.emit(FavoritesEvent.Added)
                is DomainResult.Failure -> _events.emit(FavoritesEvent.Failed(result.error))
            }
        }
    }

    fun removeFavorite(favoriteId: Long) {
        launchOperation {
            when (val result = removeFavoriteUseCase(favoriteId)) {
                is DomainResult.Success -> _events.emit(FavoritesEvent.Removed(favoriteId))
                is DomainResult.Failure -> _events.emit(FavoritesEvent.Failed(result.error))
            }
        }
    }

    private fun launchOperation(block: suspend () -> Unit) {
        if (!operationInFlight.compareAndSet(false, true)) return
        isPendingState.value = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                isPendingState.value = false
                operationInFlight.set(false)
            }
        }
    }

    private fun DomainResult<List<FavoriteTrack>>.toUiState(): FavoritesUiState = when (this) {
        is DomainResult.Success -> FavoritesUiState.Success(tracks = value)
        is DomainResult.Failure -> FavoritesUiState.Error(error)
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val EVENT_BUFFER_CAPACITY = 16
    }
}
