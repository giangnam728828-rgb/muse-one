package com.giangnam728828.museone.coredata.local

import androidx.room.withTransaction
import com.giangnam728828.museone.domain.localaudio.LocalAudioFile
import com.giangnam728828.museone.domain.repository.LocalAudioRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/**
 * 事务执行抽象，生产实现使用 Room withTransaction；便于在 JVM 测试中验证 Repository 逻辑。
 */
internal interface LocalAudioTransactionRunner {
    suspend fun <T> runInTransaction(block: suspend () -> T): T
}

private class RoomLocalAudioTransactionRunner(
    private val database: MuseDatabase,
) : LocalAudioTransactionRunner {
    override suspend fun <T> runInTransaction(block: suspend () -> T): T =
        database.withTransaction { block() }
}

/**
 * 本地音频资源仓库 Room 实现。
 *
 * - 仅依赖领域契约与 Room；
 * - 数据库异常统一映射为 [DomainError.Unavailable]，取消异常正常透传；
 * - 不记录用户音频 URI、标题或元数据日志，不执行文件 I/O / 复制 / 扫描 / SAF 授权操作。
 */
class LocalAudioRepositoryImpl internal constructor(
    private val dao: LocalAudioFileDao,
    private val transactionRunner: LocalAudioTransactionRunner,
) : LocalAudioRepository {

    constructor(database: MuseDatabase) : this(
        dao = database.localAudioFileDao(),
        transactionRunner = RoomLocalAudioTransactionRunner(database),
    )

    override suspend fun registerAudioFile(audioFile: LocalAudioFile): DomainResult<LocalAudioFile> =
        runStorage {
            val savedEntity = transactionRunner.runInTransaction {
                val candidate = LocalAudioFileMapper.toEntity(audioFile)
                val inserted = dao.insert(candidate)
                if (inserted != -1L) {
                    candidate
                } else {
                    // 主键冲突：幂等返回已存在记录，不覆盖已有元数据
                    dao.findByAudioId(audioFile.audioId)
                        ?: error("Audio file conflict occurred but existing row was not found")
                }
            }
            LocalAudioFileMapper.toDomain(savedEntity)
        }

    override suspend fun getAudioFile(audioId: String): DomainResult<LocalAudioFile> {
        if (audioId.isBlank()) {
            return DomainResult.Failure(DomainError.InvalidInput("audioId must not be blank"))
        }
        return runStorage<LocalAudioFile?> {
            dao.findByAudioId(audioId)?.let(LocalAudioFileMapper::toDomain)
        }.let { result ->
            when (result) {
                is DomainResult.Failure -> result
                is DomainResult.Success -> {
                    val file = result.value
                    if (file == null) {
                        DomainResult.Failure(DomainError.NotFound("Audio file not found"))
                    } else {
                        DomainResult.Success(file)
                    }
                }
            }
        }
    }

    override suspend fun findAudioFileByContentUri(contentUri: String): DomainResult<LocalAudioFile?> {
        if (contentUri.isBlank()) {
            return DomainResult.Failure(DomainError.InvalidInput("contentUri must not be blank"))
        }
        return runStorage {
            dao.findByContentUri(contentUri)?.let(LocalAudioFileMapper::toDomain)
        }
    }

    override fun observeAudioFiles(): Flow<DomainResult<List<LocalAudioFile>>> {
        return dao.observeAll()
            .map<List<LocalAudioFileEntity>, DomainResult<List<LocalAudioFile>>> { entities ->
                DomainResult.Success(entities.map(LocalAudioFileMapper::toDomain))
            }
            .catch { throwable ->
                if (throwable is CancellationException) throw throwable
                emit(
                    DomainResult.Failure(
                        DomainError.Unavailable(
                            message = "Local audio storage unavailable",
                            cause = throwable,
                        ),
                    ),
                )
            }
    }

    override suspend fun removeAudioFile(audioId: String): DomainResult<Unit> {
        if (audioId.isBlank()) {
            return DomainResult.Failure(DomainError.InvalidInput("audioId must not be blank"))
        }
        val deleted = runStorage { dao.deleteByAudioId(audioId) }
        return when (deleted) {
            is DomainResult.Failure -> deleted
            is DomainResult.Success -> {
                if (deleted.value > 0) {
                    DomainResult.Success(Unit)
                } else {
                    DomainResult.Failure(DomainError.NotFound("Audio file not found"))
                }
            }
        }
    }

    private suspend fun <T> runStorage(block: suspend () -> T): DomainResult<T> {
        return try {
            DomainResult.Success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            DomainResult.Failure(
                DomainError.Unavailable(
                    message = "Local audio storage unavailable",
                    cause = e,
                ),
            )
        }
    }
}
