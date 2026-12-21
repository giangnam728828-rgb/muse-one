package com.giangnam728828.museone.domain.repository

import com.giangnam728828.museone.domain.model.MusicTrack
import com.giangnam728828.museone.domain.model.ProviderId
import com.giangnam728828.museone.domain.provider.ProviderDescriptor
import com.giangnam728828.museone.domain.result.DomainResult
import com.giangnam728828.museone.domain.search.MusicSearchPage
import com.giangnam728828.museone.domain.search.MusicSearchQuery

/**
 * 音乐数据仓库契约，由 core-data 实现。
 */
interface MusicRepository {
    suspend fun search(query: MusicSearchQuery): DomainResult<MusicSearchPage>

    suspend fun getTrack(trackId: String, providerId: ProviderId): DomainResult<MusicTrack>
}

/**
 * 平台能力目录仓库契约，由 core-adapters / core-data 提供实现。
 */
interface ProviderCatalogRepository {
    suspend fun listProviders(): DomainResult<List<ProviderDescriptor>>

    suspend fun getProvider(providerId: ProviderId): DomainResult<ProviderDescriptor>
}
