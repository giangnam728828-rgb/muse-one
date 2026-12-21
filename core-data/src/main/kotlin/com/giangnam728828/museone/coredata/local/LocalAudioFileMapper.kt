package com.giangnam728828.museone.coredata.local

import com.giangnam728828.museone.domain.localaudio.LocalAudioFile

/**
 * 本地音频 Entity 与领域模型之间的集中映射，防止数据库结构泄漏到 Domain。
 */
internal object LocalAudioFileMapper {

    fun toEntity(file: LocalAudioFile): LocalAudioFileEntity = LocalAudioFileEntity(
        audioId = file.audioId,
        contentUri = file.contentUri,
        displayName = file.displayName,
        mimeType = file.mimeType,
        durationMs = file.durationMs,
        titleFallback = file.titleFallback,
        importedAtEpochMs = file.importedAtEpochMs,
    )

    fun toDomain(entity: LocalAudioFileEntity): LocalAudioFile = LocalAudioFile(
        audioId = entity.audioId,
        contentUri = entity.contentUri,
        displayName = entity.displayName,
        mimeType = entity.mimeType,
        durationMs = entity.durationMs,
        titleFallback = entity.titleFallback,
        importedAtEpochMs = entity.importedAtEpochMs,
    )
}
