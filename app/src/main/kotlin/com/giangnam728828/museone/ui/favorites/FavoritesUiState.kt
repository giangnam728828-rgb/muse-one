package com.giangnam728828.museone.ui.favorites

import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.result.DomainError

/**
 * 本地收藏页面的持久 UI 状态。
 *
 * - [Loading]：首次加载或重新加载中；
 * - [Success]：列表成功取得，空列表时由 UI 派生空收藏态；[Success.isPending] 表示添加/删除操作进行中；
 * - [Error]：当前观察过程发生存储错误，UI 展示错误与重试入口。
 *
 * 一次性操作反馈（如 Snackbar）通过独立事件通道传递，不放入本状态。
 */
sealed interface FavoritesUiState {
    data object Loading : FavoritesUiState

    data class Success(
        val tracks: List<FavoriteTrack>,
        val isPending: Boolean = false,
    ) : FavoritesUiState

    data class Error(
        val error: DomainError,
    ) : FavoritesUiState
}
