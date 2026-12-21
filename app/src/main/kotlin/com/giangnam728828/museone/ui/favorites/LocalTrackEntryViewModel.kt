package com.giangnam728828.museone.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giangnam728828.museone.domain.favorite.AddFavoriteUseCase
import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.result.DomainResult
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 手动录入本地曲目 ViewModel。
 *
 * 仅通过构造注入 [AddFavoriteUseCase]，不直接创建 Repository、DAO 或数据库。
 * 每次有效提交在保存时生成新的 UUID v4 作为 [FavoriteSource.Local] 的 `localEntryId`，
 * 不对标题/艺人做确定性哈希或去重；重复录入同一首歌会得到两条独立记录。
 */
class LocalTrackEntryViewModel internal constructor(
    private val addFavoriteUseCase: AddFavoriteUseCase,
    private val draftFactory: (ValidatedLocalTrackInput, String) -> FavoriteTrackDraft,
) : ViewModel() {

    constructor(addFavoriteUseCase: AddFavoriteUseCase) : this(addFavoriteUseCase, ::createFavoriteDraft)

    private val _uiState = MutableStateFlow(LocalTrackEntryUiState())
    val uiState: StateFlow<LocalTrackEntryUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<LocalTrackEntryEvent>(extraBufferCapacity = EVENT_BUFFER_CAPACITY)
    val events: SharedFlow<LocalTrackEntryEvent> = _events

    private val saveInFlight = AtomicBoolean(false)

    fun updateTitle(value: String) = updateField { it.copy(title = value, titleError = null) }

    fun updateArtist(value: String) = updateField { it.copy(artist = value, artistError = null) }

    fun updateAlbum(value: String) = updateField { it.copy(album = value) }

    fun updateDuration(value: String) = updateField { it.copy(duration = value, durationError = null) }

    fun updateArtworkUri(value: String) = updateField { it.copy(artworkUri = value) }

    /**
     * 校验并保存表单。保存中或已有保存在途时忽略重复调用，避免并发提交产生多条意外记录。
     */
    fun submit() {
        val current = _uiState.value
        if (current.status == LocalTrackEntryStatus.Saving) return
        if (!saveInFlight.compareAndSet(false, true)) return

        val validation = LocalTrackFormValidator.validate(
            title = current.title,
            artist = current.artist,
            album = current.album,
            duration = current.duration,
            artworkUri = current.artworkUri,
        )

        if (validation is LocalTrackValidationResult.Invalid) {
            _uiState.value = current.copy(
                titleError = validation.titleError,
                artistError = validation.artistError,
                durationError = validation.durationError,
                status = LocalTrackEntryStatus.Idle,
            )
            saveInFlight.set(false)
            return
        }

        val input = (validation as LocalTrackValidationResult.Valid).input
        _uiState.value = current.copy(
            titleError = null,
            artistError = null,
            durationError = null,
            status = LocalTrackEntryStatus.Saving,
        )

        viewModelScope.launch {
            try {
                val draft = try {
                    draftFactory(input, UUID.randomUUID().toString())
                } catch (error: IllegalArgumentException) {
                    val message = error.message?.takeIf { it.isNotBlank() } ?: "输入内容无效"
                    _uiState.update { it.copy(status = LocalTrackEntryStatus.Error(message)) }
                    _events.emit(LocalTrackEntryEvent.Failed(message))
                    return@launch
                }

                when (val result = addFavoriteUseCase(draft)) {
                    is DomainResult.Success -> {
                        _uiState.update { it.copy(status = LocalTrackEntryStatus.Saved) }
                        _events.emit(LocalTrackEntryEvent.Saved)
                    }

                    is DomainResult.Failure -> {
                        val message = result.error.message.takeIf { it.isNotBlank() } ?: "保存失败"
                        _uiState.update { it.copy(status = LocalTrackEntryStatus.Error(message)) }
                        _events.emit(LocalTrackEntryEvent.Failed(message))
                    }
                }
            } finally {
                saveInFlight.set(false)
            }
        }
    }

    private fun updateField(transform: (LocalTrackEntryUiState) -> LocalTrackEntryUiState) {
        _uiState.update { current ->
            if (current.status == LocalTrackEntryStatus.Saving) {
                current
            } else {
                val next = transform(current)
                val shouldResetStatus = when (next.status) {
                    is LocalTrackEntryStatus.Error -> true
                    LocalTrackEntryStatus.Saved -> true
                    else -> false
                }
                if (shouldResetStatus) next.copy(status = LocalTrackEntryStatus.Idle) else next
            }
        }
    }

    private companion object {
        const val EVENT_BUFFER_CAPACITY = 8
    }
}

private fun createFavoriteDraft(
    input: ValidatedLocalTrackInput,
    localEntryId: String,
): FavoriteTrackDraft = FavoriteTrackDraft(
    source = FavoriteSource.Local(localEntryId = localEntryId),
    title = input.title,
    artist = input.artist,
    album = input.album,
    durationMs = input.durationMs,
    artworkUri = input.artworkUri,
)
