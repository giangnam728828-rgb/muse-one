package com.giangnam728828.museone.ui.localaudio

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import com.giangnam728828.museone.domain.localaudio.LocalAudioSelection

/**
 * 系统文件选择器的结果：保留结果 Intent 的原始授权 flags（不丢失授权信息）。
 */
data class LocalAudioPickerResult(
    val contentUri: String,
    val grantFlags: Int,
) {
    /**
     * 将结果 Intent flags 转换为领域层纯 Kotlin 选择结果。
     */
    fun toSelection(): LocalAudioSelection = LocalAudioSelection(
        contentUri = contentUri,
        hasReadGrant = (grantFlags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0,
        isPersistable = (grantFlags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0,
    )
}

/**
 * SAF 单文件音频选择契约（Intent.ACTION_OPEN_DOCUMENT + CATEGORY_OPENABLE + 音频 MIME 过滤，不启用多选）。
 * 用户取消或未返回 content:// URI 时返回 null，调用方不执行任何数据库或授权操作。
 */
class OpenLocalAudioContract : ActivityResultContract<Unit, LocalAudioPickerResult?>() {

    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, SUPPORTED_AUDIO_MIME_TYPES)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            )
        }

    override fun parseResult(resultCode: Int, intent: Intent?): LocalAudioPickerResult? {
        if (resultCode != Activity.RESULT_OK) return null
        val data = intent ?: return null
        val uri = data.data ?: return null
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        return LocalAudioPickerResult(
            contentUri = uri.toString(),
            grantFlags = data.flags,
        )
    }

    companion object {
        val SUPPORTED_AUDIO_MIME_TYPES: Array<String> = arrayOf(
            "audio/mpeg",
            "audio/mp4",
            "audio/aac",
            "audio/flac",
            "audio/x-flac",
            "audio/ogg",
            "audio/wav",
            "audio/x-wav",
            "audio/3gpp",
            "audio/webm",
        )
    }
}
