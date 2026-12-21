package com.giangnam728828.museone.ui.favorites

/**
 * 手动录入页面的保存阶段状态。
 */
sealed interface LocalTrackEntryStatus {
    data object Idle : LocalTrackEntryStatus
    data object Saving : LocalTrackEntryStatus
    data object Saved : LocalTrackEntryStatus
    data class Error(val message: String) : LocalTrackEntryStatus
}

/**
 * 手动录入本地曲目的表单与保存状态。
 * 字段保留用户原始输入（保存时才 trim），字段级错误在各自输入框附近展示。
 */
data class LocalTrackEntryUiState(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val duration: String = "",
    val artworkUri: String = "",
    val titleError: String? = null,
    val artistError: String? = null,
    val durationError: String? = null,
    val status: LocalTrackEntryStatus = LocalTrackEntryStatus.Idle,
)
