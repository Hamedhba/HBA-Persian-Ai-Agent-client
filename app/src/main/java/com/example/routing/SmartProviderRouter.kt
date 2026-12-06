package com.example.routing

import com.example.core.security.SecureKeyStore
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ProviderHealthStatus
import com.example.domain.model.RoutingStrategy

data class RoutedCandidate(
    val provider: ProviderConfig,
    val modelId: String,
    val apiKey: String?,
)

class SmartProviderRouter(
    private val keyStore: SecureKeyStore,
) {
    /**
     * Builds the ordered list of provider/model candidates respecting user preferences:
     * - MANUAL: only the selected provider/model (plus failover candidates ONLY if autoFailover is enabled).
     * - PRIORITY_FAILOVER: ordered by priority, starting with preferred provider if healthy/enabled.
     * - COST_AND_HEALTH_AWARE: prioritizes healthy providers, then priority.
     */
    suspend fun resolveCandidates(
        preferredProviderId: String?,
        preferredModelId: String?,
        allProviders: List<ProviderConfig>,
        strategy: RoutingStrategy,
        autoFailover: Boolean,
    ): List<RoutedCandidate> {
        val enabled = allProviders.filter { it.isEnabled }
        if (enabled.isEmpty()) return emptyList()

        val withKeys = enabled.mapNotNull { provider ->
            val key = keyStore.getApiKey(provider.id)
            if (provider.requiresApiKey && key.isNullOrBlank()) {
                null
            } else {
                val model = if (provider.id == preferredProviderId && !preferredModelId.isNullOrBlank()) {
                    preferredModelId
                } else {
                    provider.defaultModel
                }
                RoutedCandidate(provider, model, key)
            }
        }

        if (withKeys.isEmpty()) return emptyList()

        val preferred = withKeys.firstOrNull { it.provider.id == preferredProviderId }

        return when (strategy) {
            RoutingStrategy.MANUAL -> {
                if (preferred != null) {
                    if (autoFailover) {
                        listOf(preferred) + withKeys.filter { it.provider.id != preferred.provider.id }
                            .sortedBy { it.provider.priority }
                    } else {
                        listOf(preferred)
                    }
                } else {
                    if (autoFailover) withKeys.sortedBy { it.provider.priority } else emptyList()
                }
            }
            RoutingStrategy.PRIORITY_FAILOVER -> {
                val sorted = withKeys.sortedWith(
                    compareBy<RoutedCandidate> { it.provider.healthStatus == ProviderHealthStatus.UNREACHABLE }
                        .thenBy { it.provider.priority }
                )
                if (preferred != null && preferred.provider.healthStatus != ProviderHealthStatus.UNREACHABLE) {
                    listOf(preferred) + sorted.filter { it.provider.id != preferred.provider.id }
                } else {
                    sorted
                }
            }
            RoutingStrategy.COST_AND_HEALTH_AWARE -> {
                withKeys.sortedWith(
                    compareBy<RoutedCandidate> { healthRank(it.provider.healthStatus) }
                        .thenByDescending { it.provider.id == preferredProviderId }
                        .thenBy { it.provider.priority }
                )
            }
        }
    }

    private fun healthRank(status: ProviderHealthStatus): Int = when (status) {
        ProviderHealthStatus.HEALTHY -> 0
        ProviderHealthStatus.UNKNOWN -> 1
        ProviderHealthStatus.DEGRADED -> 2
        ProviderHealthStatus.UNREACHABLE -> 3
    }
}
