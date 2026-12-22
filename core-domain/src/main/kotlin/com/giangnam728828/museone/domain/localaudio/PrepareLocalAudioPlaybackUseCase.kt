package com.giangnam728828.museone.domain.localaudio

import com.giangnam728828.museone.domain.model.MusicTrack
import com.giangnam728828.museone.domain.playback.LocalAudioPlaybackResourceReleaser
import com.giangnam728828.museone.domain.playback.PlaybackController
import com.giangnam728828.museone.domain.playback.PlaybackRequest
import com.giangnam728828.museone.domain.playback.PlaybackSource
import com.giangnam728828.museone.domain.repository.LocalAudioRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private val LOCAL_PLAYBACK_PERMISSION_CHECK_FAILURE =
    DomainError.Unavailable("Unable to check audio read permission")

/**
 * 本地音频播放准备用例。
 *
 * 严格流程（全程在 [LocalAudioOperationCoordinator.runPlaybackPreparationExclusive] 内）：
 * 1. 按稳定身份 `localAudioId` 实时查询 [LocalAudioRepository]（不信任 `PlaybackSource.LocalAudio.uri`）；
 * 2. 检查持久读取授权：确认未持有返回 Unavailable，无法确认返回安全错误；
 *    禁止在播放阶段自动重新申请 SAF 权限；
 * 3. 使用数据库中最新的 `contentUri` 构造现有 [PlaybackRequest] +
 *    [PlaybackSource.LocalAudio]，调用 [PlaybackController.prepare]；
 * 4. 准备完成或失败后立即释放共享锁，播放期间不持有锁；
 * 5. 准备失败时清理本次临时播放身份/错误资源引用，不遗留错误当前曲目，不伪造 READY/PLAYING。
 *
 * 本用例只处理本地音频；平台来源不在此实现范围。
 */
class PrepareLocalAudioPlaybackUseCase(
    private val localAudioRepository: LocalAudioRepository,
    private val uriPermissionGateway: UriPermissionGateway,
    private val playbackController: PlaybackController,
    private val playbackResourceReleaser: LocalAudioPlaybackResourceReleaser,
    private val coordinator: LocalAudioOperationCoordinator,
) {
    suspend operator fun invoke(
        localAudioId: String,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
    ): DomainResult<Unit> = coordinator.runPlaybackPreparationExclusive {
        if (localAudioId.isBlank()) {
            return@runPlaybackPreparationExclusive DomainResult.Failure(
                DomainError.InvalidInput("localAudioId must not be blank"),
            )
        }
        if (startPositionMs < 0L) {
            return@runPlaybackPreparationExclusive DomainResult.Failure(
                DomainError.InvalidInput("Start position must be non-negative"),
            )
        }

        val file = when (val found = localAudioRepository.getAudioFile(localAudioId)) {
            is DomainResult.Failure -> return@runPlaybackPreparationExclusive found
            is DomainResult.Success -> found.value
        }

        val hasPermission = try {
            when (val checked = uriPermissionGateway.hasPersistedReadPermission(file.contentUri)) {
                is DomainResult.Failure -> {
                    return@runPlaybackPreparationExclusive DomainResult.Failure(
                        LOCAL_PLAYBACK_PERMISSION_CHECK_FAILURE,
                    )
                }
                is DomainResult.Success -> checked.value
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            return@runPlaybackPreparationExclusive DomainResult.Failure(
                LOCAL_PLAYBACK_PERMISSION_CHECK_FAILURE,
            )
        }
        if (!hasPermission) {
            return@runPlaybackPreparationExclusive DomainResult.Failure(
                DomainError.Unavailable("Audio file is not accessible"),
            )
        }

        val request = PlaybackRequest(
            track = MusicTrack(
                id = file.audioId,
                title = file.titleFallback.trim().ifEmpty { file.displayName },
                artist = LOCAL_AUDIO_ARTIST,
                album = null,
                durationMs = file.durationMs,
                providerId = null,
                artworkUri = null,
            ),
            source = PlaybackSource.LocalAudio(
                localAudioId = file.audioId,
                uri = file.contentUri,
            ),
            startPositionMs = startPositionMs,
            autoPlay = autoPlay,
        )

        try {
            when (val prepared = playbackController.prepare(request)) {
                is DomainResult.Success -> prepared
                is DomainResult.Failure -> {
                    // 准备失败时不保留临时身份或错误 URI 引用；清理失败不覆盖原始错误
                    playbackResourceReleaser.releaseCurrentLocalAudio(file.audioId)
                    prepared
                }
            }
        } catch (cancellation: CancellationException) {
            // 调用协程已取消，播放器内部 Mutex 获取可能被取消；在 NonCancellable 中按 localAudioId
            // 精确清理本次准备引入的临时身份，不误停可能已切换到的其他曲目。
            // 清理失败不得覆盖原始取消异常，清理完成后重新抛出同一取消异常。
            withContext(NonCancellable) {
                try {
                    playbackResourceReleaser.releaseCurrentLocalAudio(file.audioId)
                } catch (_: Throwable) {
                    // 尽力清理，不覆盖取消语义
                }
            }
            throw cancellation
        } catch (_: Throwable) {
            try {
                playbackResourceReleaser.releaseCurrentLocalAudio(file.audioId)
            } catch (_: Throwable) {
                // 清理失败不覆盖原始失败
            }
            DomainResult.Failure(DomainError.Unavailable("Local audio playback preparation failed"))
        }
    }

    private companion object {
        const val LOCAL_AUDIO_ARTIST = "本地音频"
    }
}
