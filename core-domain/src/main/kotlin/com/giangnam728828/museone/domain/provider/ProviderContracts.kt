package com.giangnam728828.museone.domain.provider

import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.result.DomainResult
import com.giangnam728828.museone.domain.search.MusicSearchPage
import com.giangnam728828.museone.domain.search.MusicSearchQuery

/**
 * MUSE ONE 应用层面的音乐平台接入授权状态。
 *
 * 该状态描述的是 **MUSE ONE 应用** 与平台之间的官方接入/授权状态，
 * 与用户个人的平台账号登录状态（如 QQ 音乐、网易云音乐等账号）无关；
 * 本阶段不实现用户 OAuth、登录、Token、Cookie 或凭证存储。
 */
enum class ProviderAccessStatus {
    /** 尚未配置官方接入。 */
    NOT_CONFIGURED,

    /** 官方合作申请或审核中。 */
    APPLICATION_PENDING,

    /** 已经取得相应官方授权。 */
    AUTHORIZED,

    /** 申请被拒绝。 */
    REJECTED,

    /** 授权或服务暂时被暂停。 */
    SUSPENDED,

    /** 授权已被撤销。 */
    REVOKED,

    /** 授权已过期。 */
    EXPIRED,
}

/**
 * 当前构建在某个平台上实际可用的能力声明。
 *
 * 所有能力默认 **false**：声明 [MusicProvider] 接口不等于具备任何平台能力。
 * 每项能力必须由已获得官方授权且已经完成实现的适配器显式声明为 true。
 */
data class ProviderCapabilities(
    val supportsSearch: Boolean = false,
    val supportsStreaming: Boolean = false,
    val supportsOfflineCache: Boolean = false,
) {
    /** 是否存在任何真实平台能力声明。 */
    val hasAnyCapability: Boolean
        get() = supportsSearch || supportsStreaming || supportsOfflineCache

    companion object {
        /** 仅契约、无任何实际平台能力（全 false）。 */
        val CONTRACT_ONLY = ProviderCapabilities()
    }
}

/**
 * 平台描述信息。
 *
 * [accessStatus] 表示平台接入授权状态（应用层面），[capabilities] 表示当前构建
 * 实际已获准且已经实现的能力，两者不得混淆：未取得 [ProviderAccessStatus.AUTHORIZED]
 * 的平台不得宣称具备真实平台搜索、播放或离线缓存能力。
 *
 * 为保持已有调用兼容，[accessStatus] 作为可选参数追加在原有字段之后，默认
 * [ProviderAccessStatus.NOT_CONFIGURED]。
 */
data class ProviderDescriptor(
    val id: ProviderId,
    val displayName: String,
    val capabilities: ProviderCapabilities = ProviderCapabilities.CONTRACT_ONLY,
    val accessStatus: ProviderAccessStatus = ProviderAccessStatus.NOT_CONFIGURED,
) {
    init {
        require(displayName.isNotBlank()) { "Provider display name must not be blank" }
        require(
            accessStatus == ProviderAccessStatus.AUTHORIZED || !capabilities.hasAnyCapability,
        ) {
            "Provider capabilities must be disabled unless accessStatus is AUTHORIZED"
        }
    }
}

/**
 * 音乐平台适配契约。具体平台适配器必须实现此接口；本阶段不提供任何平台实现。
 *
 * 未取得 [ProviderAccessStatus.AUTHORIZED] 的平台不得调用任何平台接口，
 * 也不得声明真实搜索、播放或离线缓存能力。
 */
interface MusicProvider {
    val descriptor: ProviderDescriptor

    suspend fun search(query: MusicSearchQuery): DomainResult<MusicSearchPage>
}
