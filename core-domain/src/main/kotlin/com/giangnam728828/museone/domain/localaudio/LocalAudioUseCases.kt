package com.giangnam728828.museone.domain.localaudio

import com.giangnam728828.museone.domain.repository.LocalAudioRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 导入（注册）用户通过系统文件选择器主动选择的单个本地音频资源。
 *
 * 流程：校验 content:// 与授权 flags → 按 contentUri 查询已有记录（相同 URI 复用，不新建资源）
 * → 获取持久读取授权 → 读取元数据 → 生成稳定 audioId → 注册到 [LocalAudioRepository]。
 *
 * 去重说明：当前依赖应用层在单例 UseCase 内通过 [Mutex] 串行查询/注册（完整 contentUri 精确匹配），
 * **不是**数据库唯一约束；本阶段不增加 contentUri 唯一索引、不升级 Schema、不做内容哈希。
 * 因此 [ImportLocalAudioUseCase] 必须在应用容器中保持单例，以共享同一互斥锁。
 *
 * 回滚说明：一旦本次导入取得持久授权，后续元数据读取或数据库注册失败（或协程被取消）时，
 * 必须尽力释放本次取得的授权（取消场景在 NonCancellable 上下文中清理后再重新抛出取消异常）。
 * 授权清理失败不会覆盖原始失败/取消语义，也不会记录 URI 或异常内容。
 */
class ImportLocalAudioUseCase(
    private val localAudioRepository: LocalAudioRepository,
    private val uriPermissionGateway: UriPermissionGateway,
    private val audioMetadataReader: AudioMetadataReader,
    private val audioIdGenerator: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val importMutex = Mutex()

    suspend operator fun invoke(selection: LocalAudioSelection): DomainResult<LocalAudioFile> =
        importMutex.withLock {
            val contentUri = selection.contentUri
            if (!isContentUri(contentUri)) {
                return@withLock DomainResult.Failure(DomainError.InvalidInput("Invalid audio file selection"))
            }
            if (!selection.hasReadGrant || !selection.isPersistable) {
                return@withLock DomainResult.Failure(
                    DomainError.Unauthorized("Audio file selection is not persistable-readable"),
                )
            }

            val existing = when (val lookup = localAudioRepository.findAudioFileByContentUri(contentUri)) {
                is DomainResult.Failure -> return@withLock lookup
                is DomainResult.Success -> lookup.value
            }

            if (existing != null) {
                if (uriPermissionGateway.hasPersistedReadPermission(contentUri)) {
                    return@withLock DomainResult.Success(existing)
                }
                // 已有记录但持久授权已失效：利用本次选择重新取得读取授权并复用原记录，不新建资源
                return@withLock when (val taken = uriPermissionGateway.takePersistedReadPermission(contentUri)) {
                    is DomainResult.Failure -> taken
                    is DomainResult.Success -> DomainResult.Success(existing)
                }
            }

            when (val taken = uriPermissionGateway.takePersistedReadPermission(contentUri)) {
                is DomainResult.Failure -> return@withLock taken
                is DomainResult.Success -> Unit
            }

            try {
                val metadata = when (val read = audioMetadataReader.readMetadata(contentUri)) {
                    is DomainResult.Failure -> {
                        releasePermissionQuietly(contentUri)
                        return@withLock read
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
 * 固定顺序：按 audioId 获取记录 → 若仍持有持久读取授权则先释放（授权已不存在按幂等成功处理）
 * → 释放成功后删除数据库记录。授权释放失败时停止删除并保留记录以便重试；
 * 数据库删除失败时记录可能仍在但授权已释放，重试时因授权不存在仍可继续完成删除。
 *
 * 仅移除 MUSE ONE 的本地资源登记并释放读取授权，不删除设备上的实际音频文件；
 * 关联收藏记录保留，其 `audioId` 由数据库外键 `ON DELETE SET NULL` 置空。
 */
class RemoveLocalAudioUseCase(
    private val localAudioRepository: LocalAudioRepository,
    private val uriPermissionGateway: UriPermissionGateway,
) {
    suspend operator fun invoke(audioId: String): DomainResult<Unit> {
        if (audioId.isBlank()) {
            return DomainResult.Failure(DomainError.InvalidInput("audioId must not be blank"))
        }

        val file = when (val found = localAudioRepository.getAudioFile(audioId)) {
            is DomainResult.Failure -> return found
            is DomainResult.Success -> found.value
        }

        try {
            if (uriPermissionGateway.hasPersistedReadPermission(file.contentUri)) {
                when (val released = uriPermissionGateway.releasePersistedReadPermission(file.contentUri)) {
                    is DomainResult.Failure -> return released
                    is DomainResult.Success -> Unit
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            return DomainResult.Failure(DomainError.Unavailable("Unable to release audio read permission"))
        }

        return localAudioRepository.removeAudioFile(audioId)
    }
}
