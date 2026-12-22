package com.giangnam728828.museone.coreplayer

/**
 * 播放运行时错误后的资源身份保留策略（纯 Kotlin，可在 JVM 单元测试中直接验证）。
 *
 * 背景：Media3 回调进入 ERROR 时，MediaItem 可能仍留在播放器队列中。若此时立即清空 localAudioId，
 * 后续移除流程将无法识别并原子清理该资源。因此运行时错误只保留内部身份用于匹配清理，
 * 对外快照仍发布 ERROR 且 `currentTrackId = null`，不伪造 READY/PLAYING。
 */
internal class PlaybackErrorRetention {

    private var retainedLocalAudioId: String? = null
    private var errorPending: Boolean = false

    val hasPendingError: Boolean
        get() = errorPending

    /** 运行时错误：保留当前本地音频身份，等待显式清理/切歌/release。 */
    fun onRuntimeError(currentLocalAudioId: String?) {
        retainedLocalAudioId = currentLocalAudioId
        errorPending = true
    }

    /** 准备阶段失败：调用方已在同一命令临界区清理 MediaItem，不保留旧身份。 */
    fun onPrepareFailure() {
        retainedLocalAudioId = null
        errorPending = true
    }

    /** 新准备开始时由调用方清理旧资源后调用，清除错误保留状态。 */
    fun onNewPreparation() {
        retainedLocalAudioId = null
        errorPending = false
    }

    /** 显式停止/原子释放/release 清理完成后调用。 */
    fun onCleared() {
        retainedLocalAudioId = null
        errorPending = false
    }

    /** 仅当处于错误保留状态且身份匹配时返回 true；不匹配时不得停止/清除当前播放器。 */
    fun matches(localAudioId: String): Boolean =
        errorPending && retainedLocalAudioId == localAudioId

    /** 错误保留期间的内部身份；非错误状态返回 null。 */
    fun retainedLocalAudioId(): String? = retainedLocalAudioId.takeIf { errorPending }
}
