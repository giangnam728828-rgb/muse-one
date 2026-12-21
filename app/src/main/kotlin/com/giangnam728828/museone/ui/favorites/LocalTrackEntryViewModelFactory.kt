package com.giangnam728828.museone.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.giangnam728828.museone.domain.favorite.AddFavoriteUseCase

/**
 * 手动录入页面的轻量 ViewModel 工厂：通过构造注入 AppContainer 中的 [AddFavoriteUseCase]。
 */
class LocalTrackEntryViewModelFactory(
    private val addFavoriteUseCase: AddFavoriteUseCase,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LocalTrackEntryViewModel::class.java)) {
            return LocalTrackEntryViewModel(addFavoriteUseCase) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
