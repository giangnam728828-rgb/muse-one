package com.giangnam728828.museone.ui.localaudio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.giangnam728828.museone.domain.localaudio.ImportLocalAudioUseCase
import com.giangnam728828.museone.domain.localaudio.RemoveLocalAudioUseCase
import com.giangnam728828.museone.domain.repository.LocalAudioRepository

/**
 * 轻量 ViewModel 工厂：从 AppContainer 注入本地音频导入/移除用例与领域仓库接口。
 */
class LocalAudioViewModelFactory(
    private val importLocalAudioUseCase: ImportLocalAudioUseCase,
    private val removeLocalAudioUseCase: RemoveLocalAudioUseCase,
    private val localAudioRepository: LocalAudioRepository,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LocalAudioViewModel::class.java)) {
            return LocalAudioViewModel(
                importLocalAudioUseCase = importLocalAudioUseCase,
                removeLocalAudioUseCase = removeLocalAudioUseCase,
                localAudioRepository = localAudioRepository,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
