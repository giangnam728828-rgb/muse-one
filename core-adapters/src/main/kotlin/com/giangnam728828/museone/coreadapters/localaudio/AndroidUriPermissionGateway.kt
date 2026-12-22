package com.giangnam728828.museone.coreadapters.localaudio

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.giangnam728828.museone.domain.localaudio.UriPermissionGateway
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult

/**
 * 仅操作读取授权的持久 URI 权限底层接口（内部接缝，便于 JVM 单元测试）。
 */
internal interface UriPermissionOperations {
    fun persistedReadPermissionUris(): List<String>

    fun takeReadPermission(contentUri: String)

    fun releaseReadPermission(contentUri: String)
}

private class ContentResolverUriPermissionOperations(
    private val resolver: ContentResolver,
) : UriPermissionOperations {
    override fun persistedReadPermissionUris(): List<String> =
        resolver.persistedUriPermissions
            .filter { permission -> permission.isReadPermission }
            .map { permission -> permission.uri.toString() }

    override fun takeReadPermission(contentUri: String) {
        // 只申请读取授权，绝不申请写入授权
        resolver.takePersistableUriPermission(
            Uri.parse(contentUri),
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
    }

    override fun releaseReadPermission(contentUri: String) {
        // 只释放读取授权，绝不涉及写入授权
        resolver.releasePersistableUriPermission(
            Uri.parse(contentUri),
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
    }
}

/**
 * 基于 Android ContentResolver 的持久 URI 读取授权网关。
 *
 * - 只申请/释放 [Intent.FLAG_GRANT_READ_URI_PERMISSION]，不获取写入权限；
 * - 授权已不存在时释放按幂等成功处理；
 * - 失败时返回通用错误，不携带 URI、文件名或原始异常文本，也不输出日志。
 */
class AndroidUriPermissionGateway internal constructor(
    private val operations: UriPermissionOperations,
) : UriPermissionGateway {

    constructor(context: Context) : this(
        ContentResolverUriPermissionOperations(
            (context.applicationContext ?: context).contentResolver,
        ),
    )

    override fun hasPersistedReadPermission(contentUri: String): Boolean {
        if (!LocalAudioImportRules.isContentUri(contentUri)) return false
        return try {
            operations.persistedReadPermissionUris().any { persistedUri -> persistedUri == contentUri }
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    override fun takePersistedReadPermission(contentUri: String): DomainResult<Unit> {
        if (!LocalAudioImportRules.isContentUri(contentUri)) {
            return DomainResult.Failure(DomainError.InvalidInput("Invalid audio content URI"))
        }
        return try {
            operations.takeReadPermission(contentUri)
            DomainResult.Success(Unit)
        } catch (_: SecurityException) {
            DomainResult.Failure(DomainError.Unauthorized("Unable to persist audio read permission"))
        } catch (_: RuntimeException) {
            DomainResult.Failure(DomainError.Unavailable("Unable to persist audio read permission"))
        }
    }

    override fun releasePersistedReadPermission(contentUri: String): DomainResult<Unit> {
        if (!LocalAudioImportRules.isContentUri(contentUri)) {
            return DomainResult.Failure(DomainError.InvalidInput("Invalid audio content URI"))
        }
        if (!hasPersistedReadPermission(contentUri)) {
            return DomainResult.Success(Unit)
        }
        return try {
            operations.releaseReadPermission(contentUri)
            DomainResult.Success(Unit)
        } catch (_: SecurityException) {
            if (!hasPersistedReadPermission(contentUri)) {
                DomainResult.Success(Unit)
            } else {
                DomainResult.Failure(DomainError.Unavailable("Unable to release audio read permission"))
            }
        } catch (_: RuntimeException) {
            DomainResult.Failure(DomainError.Unavailable("Unable to release audio read permission"))
        }
    }
}
