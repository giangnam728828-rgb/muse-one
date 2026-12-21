package com.giangnam728828.museone.domain.repository

import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.flow.Flow

/**
 * 本地收藏仓库领域契约。实现位于 core-data，领域层不感知 Room / SQLite 细节。
 */
interface FavoriteRepository {
    /**
     * 添加收藏；相同来源身份已存在时幂等返回已存在记录，不覆盖元数据快照与收藏时间。
     */
    suspend fun addFavorite(draft: FavoriteTrackDraft): DomainResult<FavoriteTrack>

    /**
     * 按 favoriteId 删除收藏；记录不存在返回 DomainError.NotFound。
     */
    suspend fun removeFavorite(favoriteId: Long): DomainResult<Unit>

    /**
     * 判断指定来源身份是否已收藏。
     */
    suspend fun isFavorite(source: FavoriteSource): DomainResult<Boolean>

    /**
     * 观察收藏列表变化；排序为收藏时间倒序、id 倒序（稳定确定）。
     */
    fun observeFavorites(): Flow<DomainResult<List<FavoriteTrack>>>

    /**
     * 按 favoriteId 查询收藏；记录不存在返回 DomainError.NotFound。
     */
    suspend fun getFavorite(favoriteId: Long): DomainResult<FavoriteTrack>
}
