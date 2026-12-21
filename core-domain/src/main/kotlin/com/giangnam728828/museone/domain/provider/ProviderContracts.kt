package com.giangnam728828.museone.domain.provider

import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.result.DomainResult
import com.giangnam728828.museone.domain.search.MusicSearchPage
import com.giangnam728828.museone.domain.search.MusicSearchQuery

data class ProviderCapabilities(
    val supportsSearch: Boolean = true,
    val supportsStreaming: Boolean = false,
    val supportsOfflineCache: Boolean = false,
) {
    companion object {
        val CONTRACT_ONLY = ProviderCapabilities()
    }
}

data class ProviderDescriptor(
    val id: ProviderId,
    val displayName: String,
    val capabilities: ProviderCapabilities = ProviderCapabilities.CONTRACT_ONLY,
) {
    init {
        require(displayName.isNotBlank()) { "Provider display name must not be blank" }
    }
}

/**
 * 音乐平台适配契约。具体平台适配器必须实现此接口；本阶段不提供任何平台实现。
 */
interface MusicProvider {
    val descriptor: ProviderDescriptor

    suspend fun search(query: MusicSearchQuery): DomainResult<MusicSearchPage>
}
