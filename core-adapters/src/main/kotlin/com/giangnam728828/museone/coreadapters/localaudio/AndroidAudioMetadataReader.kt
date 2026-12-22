package com.giangnam728828.museone.coreadapters.localaudio

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.giangnam728828.museone.domain.localaudio.AudioMetadataReader
import com.giangnam728828.museone.domain.localaudio.LocalAudioMetadata
import com.giangnam728828.museone.domain.result.DomainError
import com.giangnam728828.museone.domain.result.DomainResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class EmbeddedAudioMetadata(
    val title: String?,
    val durationRaw: String?,
)

internal interface AudioMetadataSource {
    fun resolveMimeType(contentUri: String): String?

    fun resolveDisplayName(contentUri: String): String?

    fun readEmbeddedMetadata(contentUri: String): EmbeddedAudioMetadata
}

internal interface AudioMetadataSession : AutoCloseable {
    fun open(contentUri: String)

    fun readTitle(): String?

    fun readDuration(): String?
}

internal interface AudioMetadataContentOperations {
    fun resolveMimeType(contentUri: String): String?

    fun resolveDisplayName(contentUri: String): String?
}

private class ContentResolverAudioMetadataOperations(
    private val resolver: ContentResolver,
) : AudioMetadataContentOperations {

    override fun resolveMimeType(contentUri: String): String? =
        resolver.getType(Uri.parse(contentUri))

    override fun resolveDisplayName(contentUri: String): String? {
        return try {
            resolver.query(
                Uri.parse(contentUri),
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) {
                    null
                } else {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                }
            }
        } catch (security: SecurityException) {
            throw security
        } catch (_: RuntimeException) {
            null
        }
    }
}

private class MediaMetadataRetrieverSession(
    private val context: Context,
) : AudioMetadataSession {
    private var retriever: MediaMetadataRetriever? = null

    override fun open(contentUri: String) {
        val created = MediaMetadataRetriever()
        retriever = created
        created.setDataSource(context, Uri.parse(contentUri))
    }

    override fun readTitle(): String? = try {
        retriever?.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
    } catch (_: RuntimeException) {
        null
    }

    override fun readDuration(): String? = try {
        retriever?.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
    } catch (_: RuntimeException) {
        null
    }

    override fun close() {
        val current = retriever
        retriever = null
        try {
            current?.release()
        } catch (_: RuntimeException) {
            // release 失败不影响读取结果或原始异常
        }
    }
}

/**
 * 读取原始元数据前先确定 URI 可访问性；资源不可访问时由 open 抛出平台异常。
 */
internal class AndroidAudioMetadataSource(
    private val contentOperations: AudioMetadataContentOperations,
    private val sessionFactory: () -> AudioMetadataSession,
) : AudioMetadataSource {

    override fun resolveMimeType(contentUri: String): String? =
        contentOperations.resolveMimeType(contentUri)

    override fun resolveDisplayName(contentUri: String): String? =
        contentOperations.resolveDisplayName(contentUri)

    override fun readEmbeddedMetadata(contentUri: String): EmbeddedAudioMetadata {
        val session = sessionFactory()
        return try {
            session.open(contentUri)
            EmbeddedAudioMetadata(
                title = session.readTitle(),
                durationRaw = session.readDuration(),
            )
        } finally {
            try {
                session.close()
            } catch (_: RuntimeException) {
                // 释放失败不得掩盖读取结果或异常；生产会话内部已释放 MediaMetadataRetriever
            }
        }
    }
}

/**
 * 基于 ContentResolver 与 MediaMetadataRetriever 的本地音频元数据读取器。
 *
 * - 只读取 `displayName`、`mimeType`、`durationMs`、`titleFallback`，不持久化 artist/album/artwork；
 * - 缺少嵌入式标题时使用显示名兜底，显示名为空使用通用名称，缺少时长返回 null，MIME 无法识别返回 null；
 * - 明确的非音频 MIME 类型拒绝导入；
 * - MediaMetadataRetriever 在所有执行路径（含异常）中通过 finally 释放；
 * - 不复制/上传/扫描文件，不输出 URI、文件名、标题或元数据日志；错误仅返回通用消息。
 */
class AndroidAudioMetadataReader internal constructor(
    private val source: AudioMetadataSource,
) : AudioMetadataReader {

    constructor(context: Context) : this(
        defaultSource(context.applicationContext ?: context),
    )

    override suspend fun readMetadata(contentUri: String): DomainResult<LocalAudioMetadata> =
        withContext(Dispatchers.IO) {
            if (!LocalAudioImportRules.isContentUri(contentUri)) {
                return@withContext DomainResult.Failure(
                    DomainError.InvalidInput("Invalid audio content URI"),
                )
            }
            try {
                val mimeType = LocalAudioImportRules.normalizeMimeType(source.resolveMimeType(contentUri))
                if (!LocalAudioImportRules.isAcceptableAudioMimeType(mimeType)) {
                    return@withContext DomainResult.Failure(
                        DomainError.InvalidInput("Selected file is not an audio file"),
                    )
                }
                val displayName = LocalAudioImportRules.resolveDisplayName(
                    source.resolveDisplayName(contentUri),
                )
                val embedded = source.readEmbeddedMetadata(contentUri)
                val titleFallback = LocalAudioImportRules.resolveTitleFallback(
                    embedded.title,
                    displayName,
                )
                val durationMs = LocalAudioImportRules.parseDurationMs(embedded.durationRaw)

                DomainResult.Success(
                    LocalAudioMetadata(
                        displayName = displayName,
                        mimeType = mimeType,
                        durationMs = durationMs,
                        titleFallback = titleFallback,
                    ),
                )
            } catch (_: SecurityException) {
                DomainResult.Failure(DomainError.Unauthorized("Audio file is not accessible"))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: RuntimeException) {
                DomainResult.Failure(DomainError.Unavailable("Audio file is not accessible"))
            }
        }

    private companion object {
        fun defaultSource(applicationContext: Context): AudioMetadataSource =
            AndroidAudioMetadataSource(
                contentOperations = ContentResolverAudioMetadataOperations(
                    applicationContext.contentResolver,
                ),
                sessionFactory = { MediaMetadataRetrieverSession(applicationContext) },
            )
    }
}
