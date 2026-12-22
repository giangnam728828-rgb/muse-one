package com.giangnam728828.museone.domain.localaudio

import com.giangnam728828.museone.domain.result.DomainResult

/**
 * 用户在系统文件选择器中选择的单个文件结果（纯 Kotlin）。
 *
 * [hasReadGrant] 与 [isPersistable] 由 app 层从结果 Intent 的授权 flags 解析后传入，
 * 领域层不引用 Android `Intent` 常量或 `Uri` 类型。
 */
data class LocalAudioSelection(
    val contentUri: String,
    val hasReadGrant: Boolean,
    val isPersistable: Boolean,
)

/**
 * 从本地音频资源读取到的元数据（纯 Kotlin，不包含 artist/album/artwork 等未建模字段）。
 */
data class LocalAudioMetadata(
    val displayName: String,
    val mimeType: String?,
    val durationMs: Long?,
    val titleFallback: String,
)

/**
 * URI 持久读取授权网关。仅处理读取权限，从不申请写入权限。
 * Android 实现位于 `core-adapters`；领域层不引用 Android `Uri` / `Context`。
 */
interface UriPermissionGateway {
    /**
     * 查询当前应用是否已持有该 URI 的持久化读取授权。
     *
     * 必须区分三种状态：
     * - `Success(true)`：已持有持久读取授权；
     * - `Success(false)`：确认未持有持久读取授权（含非 `content://` 输入）；
     * - `Failure`：无法确认授权状态（平台检查失败），错误信息必须是通用文案，
     *   不得包含 URI、文件名或原始异常文本。
     *
     * 调用方不得将 `Failure` 当作“未持有授权”处理。
     */
    fun hasPersistedReadPermission(contentUri: String): DomainResult<Boolean>

    /**
     * 获取该 URI 的持久化读取授权（仅读取）。
     */
    fun takePersistedReadPermission(contentUri: String): DomainResult<Unit>

    /**
     * 释放该 URI 的持久化读取授权；授权已不存在时按幂等成功处理。
     */
    fun releasePersistedReadPermission(contentUri: String): DomainResult<Unit>
}

/**
 * 本地音频元数据读取接口。Android 实现位于 `core-adapters`（ContentResolver + MediaMetadataRetriever）。
 * 失败时返回通用 [com.giangnam728828.museone.domain.result.DomainError]，不携带 URI、文件名或原始异常信息。
 */
interface AudioMetadataReader {
    suspend fun readMetadata(contentUri: String): DomainResult<LocalAudioMetadata>
}
