package com.giangnam728828.museone.domain.provider

import com.giangnam728828.museone.domain.model.ProviderId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderContractsTest {

    @Test
    fun providerCapabilities_defaultsAreAllFalse() {
        val capabilities = ProviderCapabilities()

        assertFalse(capabilities.supportsSearch)
        assertFalse(capabilities.supportsStreaming)
        assertFalse(capabilities.supportsOfflineCache)
        assertFalse(capabilities.hasAnyCapability)
    }

    @Test
    fun contractOnly_hasNoCapabilities() {
        val capabilities = ProviderCapabilities.CONTRACT_ONLY

        assertFalse(capabilities.supportsSearch)
        assertFalse(capabilities.supportsStreaming)
        assertFalse(capabilities.supportsOfflineCache)
        assertFalse(capabilities.hasAnyCapability)
        assertEquals(ProviderCapabilities(), capabilities)
    }

    @Test
    fun providerDescriptor_defaultsToNotConfiguredAndContractOnlyCapabilities() {
        val descriptor = ProviderDescriptor(
            id = ProviderId("provider-a"),
            displayName = "Provider A",
        )

        assertEquals(ProviderAccessStatus.NOT_CONFIGURED, descriptor.accessStatus)
        assertEquals(ProviderCapabilities.CONTRACT_ONLY, descriptor.capabilities)
    }

    @Test
    fun authorizedStatus_canExpressGrantedCapabilities() {
        val capabilities = ProviderCapabilities(
            supportsSearch = true,
            supportsStreaming = true,
            supportsOfflineCache = false,
        )
        val descriptor = ProviderDescriptor(
            id = ProviderId("provider-a"),
            displayName = "Provider A",
            capabilities = capabilities,
            accessStatus = ProviderAccessStatus.AUTHORIZED,
        )

        assertEquals(ProviderAccessStatus.AUTHORIZED, descriptor.accessStatus)
        assertTrue(descriptor.capabilities.supportsSearch)
        assertTrue(descriptor.capabilities.supportsStreaming)
        assertFalse(descriptor.capabilities.supportsOfflineCache)
        assertTrue(descriptor.capabilities.hasAnyCapability)
    }

    @Test
    fun allAccessStatuses_areExpressible() {
        val expectedStatuses = listOf(
            ProviderAccessStatus.NOT_CONFIGURED,
            ProviderAccessStatus.APPLICATION_PENDING,
            ProviderAccessStatus.AUTHORIZED,
            ProviderAccessStatus.REJECTED,
            ProviderAccessStatus.SUSPENDED,
            ProviderAccessStatus.REVOKED,
            ProviderAccessStatus.EXPIRED,
        )

        expectedStatuses.forEach { status ->
            val descriptor = ProviderDescriptor(
                id = ProviderId("provider-${status.name.lowercase()}"),
                displayName = "Provider ${status.name}",
                accessStatus = status,
            )
            assertEquals(status, descriptor.accessStatus)
            assertEquals(ProviderCapabilities.CONTRACT_ONLY, descriptor.capabilities)
        }
        assertEquals(7, ProviderAccessStatus.entries.size)
    }

    @Test
    fun nonAuthorizedStatuses_rejectDeclaredPlatformCapabilities() {
        val unauthorizedStatuses = ProviderAccessStatus.entries.filter {
            it != ProviderAccessStatus.AUTHORIZED
        }
        val activeCapabilities = listOf(
            ProviderCapabilities(supportsSearch = true),
            ProviderCapabilities(supportsStreaming = true),
            ProviderCapabilities(supportsOfflineCache = true),
        )

        unauthorizedStatuses.forEach { status ->
            activeCapabilities.forEach { capabilities ->
                assertThrows(IllegalArgumentException::class.java) {
                    ProviderDescriptor(
                        id = ProviderId("provider-a"),
                        displayName = "Provider A",
                        capabilities = capabilities,
                        accessStatus = status,
                    )
                }
            }
        }
    }

    @Test
    fun authorizedDescriptor_requiresExplicitCapabilitiesAndDoesNotAffectOthers() {
        val contractOnlyBefore = ProviderCapabilities.CONTRACT_ONLY
        val pendingDescriptor = ProviderDescriptor(
            id = ProviderId("provider-pending"),
            displayName = "Pending Platform",
            accessStatus = ProviderAccessStatus.APPLICATION_PENDING,
        )
        val authorizedDescriptor = ProviderDescriptor(
            id = ProviderId("provider-authorized"),
            displayName = "Authorized Platform",
            capabilities = ProviderCapabilities(supportsSearch = true),
            accessStatus = ProviderAccessStatus.AUTHORIZED,
        )

        // 互不共享可变状态：各自的身份、状态、能力独立
        assertNotEquals(pendingDescriptor.id, authorizedDescriptor.id)
        assertEquals(ProviderAccessStatus.APPLICATION_PENDING, pendingDescriptor.accessStatus)
        assertEquals(ProviderAccessStatus.AUTHORIZED, authorizedDescriptor.accessStatus)
        assertFalse(pendingDescriptor.capabilities.hasAnyCapability)
        assertTrue(authorizedDescriptor.capabilities.supportsSearch)

        // 另一个 Descriptor 的授权能力不会污染 CONTRACT_ONLY 或其他实例
        assertFalse(contractOnlyBefore.hasAnyCapability)
        assertEquals(ProviderCapabilities.CONTRACT_ONLY, ProviderCapabilities.CONTRACT_ONLY)
        assertFalse(ProviderCapabilities().hasAnyCapability)
        assertEquals(ProviderCapabilities.CONTRACT_ONLY, pendingDescriptor.capabilities)
    }
}
