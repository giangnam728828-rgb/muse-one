package com.giangnam728828.museone.coreadapters.localaudio

/**
 * 本地音频导入适配器的纯 Kotlin 规则（无 Android 类型，便于 JVM 单元测试）。
 */
internal object LocalAudioImportRules {
    const val DEFAULT_DISPLAY_NAME = "未命名音频"
    private const val CONTENT_SCHEME = "content://"

    fun isContentUri(value: String): Boolean =
        value.length > CONTENT_SCHEME.length &&
            value.startsWith(CONTENT_SCHEME) &&
            value.none { it.isWhitespace() }

    fun normalizeMimeType(raw: String?): String? =
        raw?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * 无法识别 MIME（null）允许导入；明确的非音频类型不得作为音频导入。
     */
    fun isAcceptableAudioMimeType(normalizedMimeType: String?): Boolean =
        normalizedMimeType == null || normalizedMimeType.startsWith("audio/", ignoreCase = true)

    fun resolveDisplayName(raw: String?): String =
        raw?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_DISPLAY_NAME

    fun resolveTitleFallback(embeddedTitle: String?, displayName: String): String =
        embeddedTitle?.trim()?.takeIf { it.isNotEmpty() } ?: displayName

    fun parseDurationMs(raw: String?): Long? =
        raw?.trim()?.toLongOrNull()?.takeIf { it >= 0L }
}
