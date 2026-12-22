package com.giangnam728828.museone.domain.playback

/**
 * 应用内前台播放控制器扩展：在既有 [PlaybackController] 基础上提供“停止并清空当前媒体项”。
 *
 * - `release()` 仍表示释放播放器实例资源（幂等，释放后不得继续播放）；
 * - `stopAndClear()` 仅清空当前播放资源并发布 IDLE 快照，不销毁应用级播放器实例，
 *   可继续用于下一次准备/播放。
 *
 * 具体播放器必须保证该操作与 prepare/切换/release 在同一内部控制流内串行，不与资源身份检查交错。
 */
interface StoppablePlaybackController : PlaybackController {
    suspend fun stopAndClear()
}
