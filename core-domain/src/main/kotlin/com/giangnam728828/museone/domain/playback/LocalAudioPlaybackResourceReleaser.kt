package com.giangnam728828.museone.domain.playback

import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CancellationException

/**
 * 本地音频播放资源释放契约（纯 Kotlin 领域契约，不依赖 Media3、Android 或 Room）。
 *
 * 该契约供本地音频移除流程在 [com.giangnam728828.museone.domain.localaudio.LocalAudioOperationCoordinator]
 * 的移除关键区内调用，由后续播放层继承实现底层原语（例如 Media3 播放主体）。
 *
 * [releaseCurrentLocalAudio] 为模板方法，在领域层统一保证以下语义：
 * - 仅当当前播放器持有/正在准备/播放的资源是 `PlaybackSource.LocalAudio` 且其 `localAudioId`
 *   与入参匹配时，才调用 [stopAndClearCurrentLocalAudio] 停止播放、清除 MediaItem 并发布
 *   不再指向该曲目的 IDLE 快照（`status = PlaybackStatus.IDLE`、`currentTrackId = null`）；
 * - 当前空闲，或当前资源是其他本地音频、平台曲目（`PlaybackSource.Provider`）或其他正在准备/
 *   播放的曲目时，直接幂等返回 `DomainResult.Success(Unit)`，不触发任何停止/清除操作；
 * - 对同一 [localAudioId] 重复调用不会抛异常；
 * - 底层原语抛出的异常（取消异常除外）统一映射为不含 URI、文件路径或原始异常文本的通用
 *   [DomainError.Unavailable]，且失败不会发布指向失效曲目的新状态。
 *
 * 调用约束：
 * - 实现方的 [currentLocalAudioId] 与 [stopAndClearCurrentLocalAudio] 不得再次申请
 *   [com.giangnam728828.museone.domain.localaudio.LocalAudioOperationCoordinator] 的互斥锁
 *   （调用方已持锁，重复加锁会死锁）；
 * - 本契约只负责“判断并释放匹配的当前播放资源”，不负责查询本地音频仓库、持久 URI 授权或数据库删除。
 */
abstract class LocalAudioPlaybackResourceReleaser {

    suspend fun releaseCurrentLocalAudio(localAudioId: String): DomainResult<Unit> {
        if (localAudioId.isBlank()) {
            return DomainResult.Failure(DomainError.InvalidInput("localAudioId must not be blank"))
        }
        val currentId = try {
            currentLocalAudioId()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            return DomainResult.Failure(UNAVAILABLE_ERROR)
        }
        if (currentId != localAudioId) {
            return DomainResult.Success(Unit)
        }
        return try {
            stopAndClearCurrentLocalAudio()
            DomainResult.Success(Unit)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            DomainResult.Failure(UNAVAILABLE_ERROR)
        }
    }

    /**
     * 返回当前播放器持有/正在准备/播放的本地音频资源身份。
     * 空闲、当前为平台曲目或底层无法给出本地音频身份时返回 `null`，不得影响其他资源判断。
     */
    protected abstract suspend fun currentLocalAudioId(): String?

    /**
     * 停止当前匹配的播放、清除对应 MediaItem，并将播放快照发布为
     * `PlaybackSnapshot(status = PlaybackStatus.IDLE, currentTrackId = null)`（位置/时长归零或清空）。
     * 仅在 [currentLocalAudioId] 与目标 `localAudioId` 匹配时被调用。
     */
    protected abstract suspend fun stopAndClearCurrentLocalAudio()

    private companion object {
        val UNAVAILABLE_ERROR = DomainError.Unavailable("Unable to release audio playback resource")
    }
}
