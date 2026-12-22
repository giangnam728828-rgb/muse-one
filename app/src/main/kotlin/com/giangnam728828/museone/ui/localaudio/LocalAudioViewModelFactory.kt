package com.giangnam728828.museone.ui.localaudio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.giangnam728828.museone.domain.localaudio.ImportLocalAudioUseCase
import com.giangnam728828.museone.domain.localaudio.PrepareLocalAudioPlaybackUseCase
import com.giangnam728828.museone.domain.localaudio.RemoveLocalAudioUseCase
import com.giangnam728828.museone.domain.playback.StoppablePlaybackController
import com.giangnam728828.museone.domain.repository.LocalAudioRepository

/**
 * 轻量 ViewModel 工厂：从 AppContainer 注入本地音频导入/移除/播放准备用例、
 * 应用级播放器控制器与领域仓库接口。
 */
class LocalAudioViewModelFactory(
    private val importLocalAudioUseCase: ImportLocalAudioUseCase,
    private val removeLocalAudioUseCase: RemoveLocalAudioUseCase,
    private val prepareLocalAudioPlaybackUseCase: PrepareLocalAudioPlaybackUseCase,
    private val playbackController: StoppablePlaybackController,
    private val localAudioRepository: LocalAudioRepository,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LocalAudioViewModel::class.java)) {
            return LocalAudioViewModel(
                importLocalAudioUseCase = importLocalAudioUseCase,
                removeLocalAudioUseCase = removeLocalAudioUseCase,
                prepareLocalAudioPlaybackUseCase = prepareLocalAudioPlaybackUseCase,
                playbackController = playbackController,
                localAudioRepository = localAudioRepository,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
