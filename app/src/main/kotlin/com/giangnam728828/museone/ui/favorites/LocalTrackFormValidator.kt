package com.giangnam728828.museone.ui.favorites

/**
 * 手动录入表单校验后的规范化输入（所有文本已 trim，空可选字段为 null）。
 */
internal data class ValidatedLocalTrackInput(
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long?,
    val artworkUri: String?,
)

internal sealed interface LocalTrackValidationResult {
    data class Valid(val input: ValidatedLocalTrackInput) : LocalTrackValidationResult

    data class Invalid(
        val titleError: String? = null,
        val artistError: String? = null,
        val durationError: String? = null,
    ) : LocalTrackValidationResult
}

internal sealed interface DurationParseResult {
    data object Empty : DurationParseResult
    data class Valid(val durationMs: Long) : DurationParseResult
    data class Invalid(val message: String) : DurationParseResult
}

/**
 * 手动录入本地曲目的纯函数校验与时长解析逻辑。
 *
 * 时长输入格式固定为 `mm:ss`：分钟为非负整数，秒数为 00–59；空字符串表示不填写。
 * 解析在换算毫秒时使用精确运算防止 Long 溢出，不抛出未捕获异常。
 */
internal object LocalTrackFormValidator {
    const val ERROR_TITLE_REQUIRED = "请输入歌曲标题"
    const val ERROR_ARTIST_REQUIRED = "请输入艺人名称"
    const val ERROR_DURATION_FORMAT = "时长格式应为 mm:ss（例如 03:45）"
    const val ERROR_DURATION_RANGE = "秒数必须在 00–59 之间"
    const val ERROR_DURATION_OVERFLOW = "时长超出可记录范围"

    private val DURATION_REGEX = Regex("^([0-9]+):([0-9]{2})$")

    fun validate(
        title: String,
        artist: String,
        album: String,
        duration: String,
        artworkUri: String,
    ): LocalTrackValidationResult {
        val trimmedTitle = title.trim()
        val trimmedArtist = artist.trim()
        val titleError = if (trimmedTitle.isEmpty()) ERROR_TITLE_REQUIRED else null
        val artistError = if (trimmedArtist.isEmpty()) ERROR_ARTIST_REQUIRED else null

        val durationResult = parseDuration(duration)
        val durationError = (durationResult as? DurationParseResult.Invalid)?.message

        if (titleError != null || artistError != null || durationError != null) {
            return LocalTrackValidationResult.Invalid(
                titleError = titleError,
                artistError = artistError,
                durationError = durationError,
            )
        }

        val durationMs = (durationResult as? DurationParseResult.Valid)?.durationMs

        return LocalTrackValidationResult.Valid(
            ValidatedLocalTrackInput(
                title = trimmedTitle,
                artist = trimmedArtist,
                album = album.trim().ifEmpty { null },
                durationMs = durationMs,
                artworkUri = artworkUri.trim().ifEmpty { null },
            ),
        )
    }

    fun parseDuration(raw: String): DurationParseResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return DurationParseResult.Empty

        val match = DURATION_REGEX.matchEntire(trimmed)
            ?: return DurationParseResult.Invalid(ERROR_DURATION_FORMAT)

        val minutes = match.groupValues[1].toLongOrNull()
            ?: return DurationParseResult.Invalid(ERROR_DURATION_OVERFLOW)
        val seconds = match.groupValues[2].toInt()
        if (seconds !in 0..59) {
            return DurationParseResult.Invalid(ERROR_DURATION_RANGE)
        }

        return try {
            val minuteMillis = Math.multiplyExact(minutes, 60_000L)
            val totalMillis = Math.addExact(minuteMillis, seconds * 1_000L)
            DurationParseResult.Valid(totalMillis)
        } catch (error: ArithmeticException) {
            DurationParseResult.Invalid(ERROR_DURATION_OVERFLOW)
        }
    }
}
