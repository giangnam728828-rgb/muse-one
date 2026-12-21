package com.giangnam728828.museone.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.giangnam728828.museone.domain.favorite.AddFavoriteUseCase
import com.giangnam728828.museone.domain.favorite.ObserveFavoritesUseCase
import com.giangnam728828.museone.domain.favorite.RemoveFavoriteUseCase

/**
 * 轻量 ViewModel 工厂：通过构造注入把 AppContainer 中的三个收藏 UseCase 传给 [FavoritesViewModel]。
 * 不引入 DI 框架，不在 Composable 内创建 UseCase 或 Repository。
 */
class FavoritesViewModelFactory(
    private val addFavoriteUseCase: AddFavoriteUseCase,
    private val removeFavoriteUseCase: RemoveFavoriteUseCase,
    private val observeFavoritesUseCase: ObserveFavoritesUseCase,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(FavoritesViewModel::class.java)) {
            return FavoritesViewModel(
                addFavoriteUseCase = addFavoriteUseCase,
                removeFavoriteUseCase = removeFavoriteUseCase,
                observeFavoritesUseCase = observeFavoritesUseCase,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
