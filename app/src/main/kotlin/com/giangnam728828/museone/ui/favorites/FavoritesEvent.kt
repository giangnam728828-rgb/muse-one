package com.giangnam728828.museone.ui.favorites

import com.giangnam728828.museone.domain.result.DomainError

/**
 * 本地收藏页面的一次性操作事件，仅用于 Snackbar 等瞬时反馈，不作为列表数据来源。
 */
sealed interface FavoritesEvent {
    data object Added : FavoritesEvent

    data class Removed(val favoriteId: Long) : FavoritesEvent

    data class Failed(val error: DomainError) : FavoritesEvent
}
