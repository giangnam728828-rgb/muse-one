package com.giangnam728828.museone.coredata.local

import androidx.room.withTransaction
import com.giangnam728828.museone.domain.favorite.FavoriteSource
import com.giangnam728828.museone.domain.favorite.FavoriteTrack
import com.giangnam728828.museone.domain.favorite.FavoriteTrackDraft
import com.giangnam728828.museone.domain.repository.FavoriteRepository
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

class FavoriteRepositoryImpl(
    private val database: MuseDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : FavoriteRepository {

    private val dao: FavoriteDao = database.favoriteDao()

    override suspend fun addFavorite(draft: FavoriteTrackDraft): DomainResult<FavoriteTrack> {
        val identity = FavoriteTrackMapper.identityOf(draft.source)
        return runStorage {
            val savedEntity = database.withTransaction {
                val candidate = FavoriteTrackMapper.toEntity(draft, favoritedAtEpochMs = clock())
                val insertedId = dao.insert(candidate)
                if (insertedId != -1L) {
                    candidate.copy(id = insertedId)
                } else {
                    // 唯一约束冲突：返回已存在记录，不覆盖元数据快照与收藏时间
                    dao.findBySource(
                        sourceType = identity.sourceType,
                        sourceNamespace = identity.sourceNamespace,
                        sourceItemId = identity.sourceItemId,
                    ) ?: error("Favorite conflict occurred but existing row was not found")
                }
            }
            FavoriteTrackMapper.toDomain(savedEntity)
        }
    }

    override suspend fun removeFavorite(favoriteId: Long): DomainResult<Unit> {
        if (favoriteId <= 0L) {
            return DomainResult.Failure(DomainError.NotFound("Favorite not found"))
        }
        val deleted = runStorage {
            dao.deleteById(favoriteId)
        }
        return when (deleted) {
            is DomainResult.Failure -> deleted
            is DomainResult.Success -> {
                if (deleted.value > 0) {
                    DomainResult.Success(Unit)
                } else {
                    DomainResult.Failure(DomainError.NotFound("Favorite not found"))
                }
            }
        }
    }

    override suspend fun isFavorite(source: FavoriteSource): DomainResult<Boolean> {
        val identity = FavoriteTrackMapper.identityOf(source)
        return runStorage {
            dao.existsBySource(
                sourceType = identity.sourceType,
                sourceNamespace = identity.sourceNamespace,
                sourceItemId = identity.sourceItemId,
            )
        }
    }

    override fun observeFavorites(): Flow<DomainResult<List<FavoriteTrack>>> {
        return dao.observeAll()
            .map<List<FavoriteTrackEntity>, DomainResult<List<FavoriteTrack>>> { entities ->
                DomainResult.Success(entities.map(FavoriteTrackMapper::toDomain))
            }
            .catch { throwable ->
                if (throwable is CancellationException) throw throwable
                emit(
                    DomainResult.Failure(
                        DomainError.Unavailable(
                            message = "Local favorite storage unavailable",
                            cause = throwable,
                        ),
                    ),
                )
            }
    }

    override suspend fun getFavorite(favoriteId: Long): DomainResult<FavoriteTrack> {
        if (favoriteId <= 0L) {
            return DomainResult.Failure(DomainError.NotFound("Favorite not found"))
        }
        return runStorage<FavoriteTrack?> {
            dao.findById(favoriteId)?.let(FavoriteTrackMapper::toDomain)
        }.let { result ->
            when (result) {
                is DomainResult.Failure -> result
                is DomainResult.Success -> {
                    val track = result.value
                    if (track == null) {
                        DomainResult.Failure(DomainError.NotFound("Favorite not found"))
                    } else {
                        DomainResult.Success(track)
                    }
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
                    message = "Local favorite storage unavailable",
                    cause = e,
                ),
            )
        }
    }
}
