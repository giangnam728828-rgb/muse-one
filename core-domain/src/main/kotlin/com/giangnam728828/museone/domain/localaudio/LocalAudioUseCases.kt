package com.giangnam728828.museone.domain.localaudio

import com.giangnam728828.museone.domain.playback.LocalAudioPlaybackResourceReleaser
import com.giangnam728828.museone.domain.repository.LocalAudioRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private val READ_PERMISSION_CHECK_FAILURE =
    DomainError.Unavailable("Unable to check audio read permission")

/**
 * 将授权状态查询结果归一化：任何检查失败都返回通用错误，不把“无法确认”误判为“未持有授权”，
 * 也不向调用方透出 URI 或原始异常文本。
 */
private fun UriPermissionGateway.checkedReadPermission(contentUri: String): DomainResult<Boolean> =
    try {
        when (val checked = hasPersistedReadPermission(contentUri)) {
            is DomainResult.Success -> checked
            is DomainResult.Failure -> DomainResult.Failure(READ_PERMISSION_CHECK_FAILURE)
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: RuntimeException) {
        DomainResult.Failure(READ_PERMISSION_CHECK_FAILURE)
    }

/**
 * 导入（注册）用户通过系统文件选择器主动选择的单个本地音频资源。
 *
 * 流程：校验 content:// 与授权 flags → 按 contentUri 查询已有记录（相同 URI 复用，不新建资源）
 * → 获取持久读取授权 → 读取元数据 → 生成稳定 audioId → 注册到 [LocalAudioRepository]。
 *
 * 并发与去重：本用例与 [RemoveLocalAudioUseCase] 共享由应用容器单例装配的
 * [LocalAudioOperationCoordinator]，整个“查询—授权—注册/回滚释放”流程在同一共享互斥锁内执行，
 * 避免与移除操作交错导致授权与数据库记录不一致。去重依赖完整 contentUri 精确匹配，
 * **不是**数据库唯一约束；本阶段不增加 contentUri 唯一索引、不升级 Schema、不做内容哈希。
 * 调用方必须注入与移除用例相同的协调器实例，不得在使用例内部各自创建互斥锁。
 *
 * 回滚说明：一旦本次导入取得持久授权，后续元数据读取或数据库注册失败（或协程被取消）时，
 * 必须尽力释放本次取得的授权（取消场景在 NonCancellable 上下文中清理后再重新抛出取消异常）。
 * 授权清理失败不会覆盖原始失败/取消语义，也不会记录 URI 或异常内容。
 *
 * 授权检查：已有记录分支必须先区分“已持有 / 未持有 / 无法确认”三种状态；
 * 检查失败时直接返回通用失败，不假定授权不存在，也不返回虚假的成功结果。
 */
class ImportLocalAudioUseCase(
    private val localAudioRepository: LocalAudioRepository,
    private val uriPermissionGateway: UriPermissionGateway,
    private val audioMetadataReader: AudioMetadataReader,
    private val coordinator: LocalAudioOperationCoordinator,
    private val audioIdGenerator: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend operator fun invoke(selection: LocalAudioSelection): DomainResult<LocalAudioFile> =
        coordinator.runImportExclusive {
            val contentUri = selection.contentUri
            if (!isContentUri(contentUri)) {
                return@runImportExclusive DomainResult.Failure(DomainError.InvalidInput("Invalid audio file selection"))
            }
            if (!selection.hasReadGrant || !selection.isPersistable) {
                return@runImportExclusive DomainResult.Failure(
                    DomainError.Unauthorized("Audio file selection is not persistable-readable"),
                )
            }

            val existing = when (val lookup = localAudioRepository.findAudioFileByContentUri(contentUri)) {
                is DomainResult.Failure -> return@runImportExclusive lookup
                is DomainResult.Success -> lookup.value
            }

            if (existing != null) {
                val hasPermission = when (val checked = uriPermissionGateway.checkedReadPermission(contentUri)) {
                    is DomainResult.Failure -> return@runImportExclusive checked
                    is DomainResult.Success -> checked.value
                }
                if (hasPermission) {
                    return@runImportExclusive DomainResult.Success(existing)
                }
                // 已有记录但确认持久授权已失效：利用本次选择重新取得读取授权并复用原记录，不新建资源
                return@runImportExclusive when (val taken = uriPermissionGateway.takePersistedReadPermission(contentUri)) {
                    is DomainResult.Failure -> taken
                    is DomainResult.Success -> DomainResult.Success(existing)
                }
            }

            when (val taken = uriPermissionGateway.takePersistedReadPermission(contentUri)) {
                is DomainResult.Failure -> return@runImportExclusive taken
                is DomainResult.Success -> Unit
            }

            try {
                val metadata = when (val read = audioMetadataReader.readMetadata(contentUri)) {
                    is DomainResult.Failure -> {
                        releasePermissionQuietly(contentUri)
                        return@runImportExclusive read
                    }

                    is DomainResult.Success -> read.value
                }

                val displayName = metadata.displayName.trim().ifEmpty { DEFAULT_DISPLAY_NAME }
                val titleFallback = metadata.titleFallback.trim().ifEmpty { displayName }
                val file = LocalAudioFile(
                    audioId = audioIdGenerator(),
                    contentUri = contentUri,
                    displayName = displayName,
                    mimeType = metadata.mimeType?.trim()?.takeIf { it.isNotEmpty() },
                    durationMs = metadata.durationMs?.takeIf { it >= 0L },
                    titleFallback = titleFallback,
                    importedAtEpochMs = clock().coerceAtLeast(0L),
                )

                when (val registered = localAudioRepository.registerAudioFile(file)) {
                    is DomainResult.Success -> registered
                    is DomainResult.Failure -> {
                        releasePermissionQuietly(contentUri)
                        registered
                    }
                }
            } catch (cancellation: CancellationException) {
                withContext(NonCancellable) { releasePermissionQuietly(contentUri) }
                throw cancellation
            } catch (_: Throwable) {
                releasePermissionQuietly(contentUri)
                DomainResult.Failure(DomainError.Unavailable("Local audio import failed"))
            }
        }

    private fun releasePermissionQuietly(contentUri: String) {
        try {
            uriPermissionGateway.releasePersistedReadPermission(contentUri)
        } catch (_: Throwable) {
            // 尽力清理，不覆盖原始失败/取消结果，也不记录 URI 或异常内容
        }
    }

    private fun isContentUri(value: String): Boolean =
        value.length > CONTENT_SCHEME.length &&
            value.startsWith(CONTENT_SCHEME) &&
            !value.any { it.isWhitespace() }

    private companion object {
        const val CONTENT_SCHEME = "content://"
        const val DEFAULT_DISPLAY_NAME = "未命名音频"
    }
}

/**
 * 从 MUSE ONE 本地音频库移除一项资源登记。
 *
 * 固定顺序（全部在 [LocalAudioOperationCoordinator.runRemovalExclusive] 共享资源锁内执行）：
 * 1. 按 audioId 查询目标记录；
 * 2. 通知 [LocalAudioPlaybackResourceReleaser] 释放匹配的当前播放资源（停止播放、清除媒体项、
 *    发布 IDLE 状态；未播放该资源时幂等成功，不影响其他曲目；失败则停止移除并保留记录）；
 * 3. 检查并释放持久读取授权（确认仍持有时先释放；确认不存在按幂等成功；检查或释放失败则停止
 *    删除并保留记录以便重试）；
 * 4. 释放成功后删除数据库记录；删除失败时保留既有语义，不伪造成功。
 *
 * 并发一致性：查询记录、播放资源释放、授权检查/释放与数据库删除均在与
 * [ImportLocalAudioUseCase] 及后续播放准备流程共享的 [LocalAudioOperationCoordinator] 内执行，
 * 避免导入、播放准备与移除交错导致授权、播放资源身份与数据库记录不一致。
 *
 * 仅移除 MUSE ONE 的本地资源登记并释放读取授权，不删除设备上的实际音频文件；
 * 关联收藏记录保留，其 `audioId` 由数据库外键 `ON DELETE SET NULL` 置空。
 */
class RemoveLocalAudioUseCase(
    private val localAudioRepository: LocalAudioRepository,
    private val uriPermissionGateway: UriPermissionGateway,
    private val playbackResourceReleaser: LocalAudioPlaybackResourceReleaser,
    private val coordinator: LocalAudioOperationCoordinator,
) {
    suspend operator fun invoke(audioId: String): DomainResult<Unit> {
        if (audioId.isBlank()) {
            return DomainResult.Failure(DomainError.InvalidInput("audioId must not be blank"))
        }

        return coordinator.runRemovalExclusive {
            val file = when (val found = localAudioRepository.getAudioFile(audioId)) {
                is DomainResult.Failure -> return@runRemovalExclusive found
                is DomainResult.Success -> found.value
            }

            try {
                when (val released = playbackResourceReleaser.releaseCurrentLocalAudio(audioId)) {
                    is DomainResult.Failure -> return@runRemovalExclusive released
                    is DomainResult.Success -> Unit
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                return@runRemovalExclusive DomainResult.Failure(
                    DomainError.Unavailable("Unable to release audio playback resource"),
                )
            }

            try {
                val hasPermission = when (
                    val checked = uriPermissionGateway.checkedReadPermission(file.contentUri)
                ) {
                    is DomainResult.Failure -> return@runRemovalExclusive checked
                    is DomainResult.Success -> checked.value
                }
                if (hasPermission) {
                    when (val released = uriPermissionGateway.releasePersistedReadPermission(file.contentUri)) {
                        is DomainResult.Failure -> return@runRemovalExclusive released
                        is DomainResult.Success -> Unit
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                return@runRemovalExclusive DomainResult.Failure(
                    DomainError.Unavailable("Unable to release audio read permission"),
                )
            }

            localAudioRepository.removeAudioFile(audioId)
        }
    }
}
