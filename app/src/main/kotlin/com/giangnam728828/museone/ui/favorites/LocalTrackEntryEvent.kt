package com.giangnam728828.museone.ui.favorites

/**
 * 手动录入页面的一次性保存事件。
 */
sealed interface LocalTrackEntryEvent {
    data object Saved : LocalTrackEntryEvent
    data class Failed(val message: String) : LocalTrackEntryEvent
}
