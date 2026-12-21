package com.giangnam728828.museone.domain.localaudio

/**
 * 本地音频资源领域模型（与收藏记录分离的独立实体）。
 *
 * - [audioId] 为稳定且不可变的资源身份（非空），与收藏记录通过 `localAudioId` 可选关联；
 * - [contentUri] 为持久化的 content URI 字符串引用，领域层不解析、不执行任何文件 I/O；
 * - 仅使用纯 Kotlin 类型，不引入 Android `Uri` 或 Media3 类型。
 */
data class LocalAudioFile(
    val audioId: String,
    val contentUri: String,
    val displayName: String,
    val mimeType: String? = null,
    val durationMs: Long? = null,
    val titleFallback: String,
    val importedAtEpochMs: Long,
) {
    init {
        require(audioId.isNotBlank()) { "Audio id must not be blank" }
        require(contentUri.isNotBlank()) { "Audio content URI must not be blank" }
        require(displayName.isNotBlank()) { "Audio display name must not be blank" }
        require(mimeType == null || mimeType.isNotBlank()) { "Audio mime type must not be blank when provided" }
        require(durationMs == null || durationMs >= 0) { "Audio duration must be non-negative" }
        require(titleFallback.isNotBlank()) { "Audio title fallback must not be blank" }
        require(importedAtEpochMs >= 0) { "Audio import timestamp must be non-negative" }
    }
}
