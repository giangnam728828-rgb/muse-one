package com.giangnam728828.museone.ui.localaudio

import com.giangnam728828.museone.domain.localaudio.LocalAudioFile
import com.giangnam728828.museone.domain.playback.PlaybackSnapshot

/**
 * 本地音频库列表状态。
 */
sealed interface LocalAudioLibraryState {
    data object Loading : LocalAudioLibraryState

    data class Loaded(val files: List<LocalAudioFile>) : LocalAudioLibraryState

    data class Error(val message: String) : LocalAudioLibraryState
}

/**
 * 单次导入流程状态。
 */
sealed interface LocalAudioImportStatus {
    data object Idle : LocalAudioImportStatus
    data object Importing : LocalAudioImportStatus
    data object Imported : LocalAudioImportStatus
    data class Failed(val message: String) : LocalAudioImportStatus
}

/**
 * 单次移除流程状态。
 */
sealed interface LocalAudioRemoveStatus {
    data object Idle : LocalAudioRemoveStatus
    data class Removing(val audioId: String) : LocalAudioRemoveStatus
    data object Removed : LocalAudioRemoveStatus
    data class Failed(val message: String) : LocalAudioRemoveStatus
}

data class LocalAudioUiState(
    val library: LocalAudioLibraryState = LocalAudioLibraryState.Loading,
    val importStatus: LocalAudioImportStatus = LocalAudioImportStatus.Idle,
    val removeStatus: LocalAudioRemoveStatus = LocalAudioRemoveStatus.Idle,
    val playback: PlaybackSnapshot = PlaybackSnapshot(),
    val playbackPreparing: Boolean = false,
    val playbackFailure: String? = null,
)

const val LOCAL_AUDIO_IMPORT_SUCCESS_MESSAGE = "已导入本地音频"
const val LOCAL_AUDIO_IMPORT_FAILURE_MESSAGE = "文件不可访问，请重新选择或移除"
const val LOCAL_AUDIO_REMOVE_SUCCESS_MESSAGE = "已移除本地音频资源"
const val LOCAL_AUDIO_REMOVE_FAILURE_MESSAGE = "移除失败，请重试"
const val LOCAL_AUDIO_LIBRARY_ERROR_MESSAGE = "本地音频库读取失败，请重试"
const val LOCAL_AUDIO_PLAYBACK_FAILURE_MESSAGE = "音频不可播放，请检查文件或重新导入"
