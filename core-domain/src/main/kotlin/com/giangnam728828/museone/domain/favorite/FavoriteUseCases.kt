package com.giangnam728828.museone.domain.favorite

import com.giangnam728828.museone.domain.repository.FavoriteRepository
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.flow.Flow

/**
 * 添加收藏用例。委托 [FavoriteRepository.addFavorite]，保持重复添加的幂等语义：
 * 相同来源身份已存在时由仓库返回既有记录，不重复创建、不覆盖元数据快照与收藏时间。
 */
class AddFavoriteUseCase(
    private val repository: FavoriteRepository,
) {
    suspend operator fun invoke(draft: FavoriteTrackDraft): DomainResult<FavoriteTrack> =
        repository.addFavorite(draft)
}

/**
 * 删除收藏用例。按收藏记录 ID 删除，保留仓库的 [com.giangnam728828.museone.domain.result.DomainError.NotFound] 语义。
 */
class RemoveFavoriteUseCase(
    private val repository: FavoriteRepository,
) {
    suspend operator fun invoke(favoriteId: Long): DomainResult<Unit> =
        repository.removeFavorite(favoriteId)
}

/**
 * 观察收藏列表用例。直接返回仓库提供的响应式 [Flow]，保留列表排序与增删变化，
 * 不在用例内将 Flow 转换为一次性结果，也不拦截取消与异常语义。
 */
class ObserveFavoritesUseCase(
    private val repository: FavoriteRepository,
) {
    operator fun invoke(): Flow<DomainResult<List<FavoriteTrack>>> =
        repository.observeFavorites()
}

/**
 * 查询单条收藏用例。按收藏记录 ID 查询，保留仓库的 `NotFound` 与其他失败结果。
 */
class GetFavoriteUseCase(
    private val repository: FavoriteRepository,
) {
    suspend operator fun invoke(favoriteId: Long): DomainResult<FavoriteTrack> =
        repository.getFavorite(favoriteId)
}
