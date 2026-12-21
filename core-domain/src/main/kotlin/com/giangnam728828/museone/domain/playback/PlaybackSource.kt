package com.giangnam728828.museone.domain.playback

import com.giangnam728828.museone.domain.model.ProviderId

/**
 * 播放来源身份契约，明确区分平台曲目与本地音频文件。
 *
 * - 平台来源必须携带真实 [ProviderId] 与非空平台曲目标识，不得用虚构 ProviderId 表示本地文件；
 * - 本地来源不要求 [ProviderId]，使用稳定非空的本地音频标识作为身份，不依赖标题/艺人；
 * - 仅使用纯 Kotlin 类型（[ProviderId]、字符串），不引入 Android `Uri`、Media3 或 Android `Context`。
 *
 * 该类型只描述“从哪里播放”，不代表平台已获授权或已具备真实播放能力。
 */
sealed interface PlaybackSource {
    /**
     * 平台曲目播放来源。
     */
    data class Provider(
        val providerId: ProviderId,
        val providerTrackId: String,
    ) : PlaybackSource {
        init {
            require(providerTrackId.isNotBlank()) { "Provider track id must not be blank" }
        }
    }

    /**
     * 本地音频文件播放来源。不要求 ProviderId；[localAudioId] 为稳定非空的本地音频身份标识，
     * [uri] 为可选的本地资源引用字符串（本阶段仅保存字符串，不解析、不访问、不下载）。
     */
    data class LocalAudio(
        val localAudioId: String,
        val uri: String? = null,
    ) : PlaybackSource {
        init {
            require(localAudioId.isNotBlank()) { "Local audio id must not be blank" }
            require(uri == null || uri.isNotBlank()) { "Local audio uri must not be blank when provided" }
        }
    }
}
