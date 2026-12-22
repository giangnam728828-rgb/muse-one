package com.giangnam728828.museone.domain.repository

import com.giangnam728828.museone.domain.localaudio.LocalAudioFile
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.flow.Flow

/**
 * 本地音频资源仓库领域契约。实现位于 core-data，领域层不感知 Room / SQLite 细节。
 *
 * 删除音频资源时保留关联收藏记录：数据库外键使用 `ON DELETE SET NULL`，
 * 仅将收藏记录的 `localAudioId` 置空，不删除用户已经录入的曲目元数据。
 */
interface LocalAudioRepository {
    /**
     * 注册本地音频资源。相同 audioId 重复注册时幂等返回已存在记录，不覆盖已有元数据。
     */
    suspend fun registerAudioFile(audioFile: LocalAudioFile): DomainResult<LocalAudioFile>

    /**
     * 按 audioId 查询本地音频资源；不存在返回 DomainError.NotFound。
     */
    suspend fun getAudioFile(audioId: String): DomainResult<LocalAudioFile>

    /**
     * 按完整 contentUri 精确匹配查询已注册的本地音频资源；不存在返回 `Success(null)`。
     *
     * 当前数据库未对 contentUri 建唯一约束，导入去重由应用层串行查询保证。
     */
    suspend fun findAudioFileByContentUri(contentUri: String): DomainResult<LocalAudioFile?>

    /**
     * 观察本地音频资源列表变化；按导入时间倒序、audioId 倒序稳定排序。
     */
    fun observeAudioFiles(): Flow<DomainResult<List<LocalAudioFile>>>

    /**
     * 按 audioId 删除本地音频资源；不存在返回 DomainError.NotFound。
     * 关联收藏记录保留，其 localAudioId 由数据库外键置空。
     */
    suspend fun removeAudioFile(audioId: String): DomainResult<Unit>
}
