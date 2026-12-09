package com.example.search

import com.example.core.security.SecureKeyStore
import com.example.core.security.UrlValidator
import com.example.domain.model.ApiProtocol
import com.example.domain.model.ProviderConfig
import com.example.domain.model.SearchEngineAvailability
import com.example.domain.model.SearchEngineId
import com.example.domain.model.SearchEngineStatusInfo

object SearchKeyStorage {
    fun apiKeyId(engineId: SearchEngineId): String = "search_key_${engineId.name}"
    fun engineApiKeyId(config: com.example.domain.model.SearchEngineConfig): String =
        config.legacyEngineId?.let { apiKeyId(it) } ?: "search_engine_key_${config.id}"
    const val GOOGLE_CSE_ID_KEY = "search_cx_google_cse"
}

class SearchEngineSelector(
    private val keyStore: SecureKeyStore,
) {
    /**
     * Evaluates readiness of every supported search engine cleanly and honestly.
     */
    suspend fun evaluateAllStatuses(
        customSearchUrl: String,
        activeProvider: ProviderConfig?,
        activeModelId: String?,
        configuredProviderKeyIds: Set<String>,
    ): List<SearchEngineStatusInfo> {
        val statuses = mutableListOf<SearchEngineStatusInfo>()
        val nativeSupport = supportsProviderNativeSearch(activeProvider, activeModelId, configuredProviderKeyIds)

        for (engine in SearchEngineId.entries) {
            if (engine == SearchEngineId.AUTOMATIC) {
                val best = selectAutomaticOrder(customSearchUrl, activeProvider, activeModelId, configuredProviderKeyIds)
                val firstLabel = best.firstOrNull()?.displayName ?: SearchEngineId.DUCKDUCKGO.displayName
                statuses.add(
                    SearchEngineStatusInfo(
                        engineId = SearchEngineId.AUTOMATIC,
                        availability = SearchEngineAvailability.READY,
                        statusDetail = "Auto → $firstLabel",
                    )
                )
                continue
            }

            if (engine == SearchEngineId.PROVIDER_NATIVE) {
                statuses.add(
                    SearchEngineStatusInfo(
                        engineId = engine,
                        availability = if (nativeSupport.first) SearchEngineAvailability.READY else SearchEngineAvailability.UNAVAILABLE,
                        statusDetail = nativeSupport.second,
                    )
                )
                continue
            }

            if (engine == SearchEngineId.CUSTOM) {
                val validUrl = UrlValidator.isValidEndpointUrl(customSearchUrl)
                val hasKey = !keyStore.getApiKey(SearchKeyStorage.apiKeyId(engine)).isNullOrBlank()
                statuses.add(
                    SearchEngineStatusInfo(
                        engineId = engine,
                        availability = if (validUrl) SearchEngineAvailability.READY else SearchEngineAvailability.REQUIRES_CREDENTIALS,
                        statusDetail = if (validUrl) "Endpoint configured" else "Set HTTPS custom JSON endpoint in Settings",
                        hasKeyConfigured = hasKey,
                    )
                )
                continue
            }

            if (engine == SearchEngineId.DUCKDUCKGO) {
                statuses.add(
                    SearchEngineStatusInfo(
                        engineId = engine,
                        availability = SearchEngineAvailability.READY,
                        statusDetail = "Ready (Instant Answer API, no key required)",
                        hasKeyConfigured = true,
                    )
                )
                continue
            }

            val directKey = keyStore.getApiKey(SearchKeyStorage.apiKeyId(engine))
            val effectiveKey = when (engine) {
                SearchEngineId.PERPLEXITY -> directKey ?: keyStore.getApiKey("perplexity")
                else -> directKey
            }
            val hasKey = !effectiveKey.isNullOrBlank()
            val hasSecondary = if (engine.requiresSecondaryId) {
                !keyStore.getApiKey(SearchKeyStorage.GOOGLE_CSE_ID_KEY).isNullOrBlank()
            } else {
                true
            }

            val ready = hasKey && hasSecondary
            val detail = when {
                ready -> "Ready (API credentials configured)"
                engine == SearchEngineId.GOOGLE_CSE && hasKey && !hasSecondary -> "Search Engine ID (cx) required"
                engine == SearchEngineId.GOOGLE_CSE && !hasKey -> "API key & Search Engine ID (cx) required"
                else -> "API key required"
            }

            statuses.add(
                SearchEngineStatusInfo(
                    engineId = engine,
                    availability = if (ready) SearchEngineAvailability.READY else SearchEngineAvailability.REQUIRES_CREDENTIALS,
                    statusDetail = detail,
                    hasKeyConfigured = hasKey,
                    hasSecondaryConfigured = hasSecondary,
                )
            )
        }
        return statuses
    }

    /**
     * Returns true + human explanation if the selected AI provider + model supports native web grounding.
     */
    fun supportsProviderNativeSearch(
        provider: ProviderConfig?,
        modelId: String?,
        configuredProviderKeyIds: Set<String>,
    ): Pair<Boolean, String> {
        if (provider == null) return false to "No provider selected"
        if (provider.requiresApiKey && !configuredProviderKeyIds.contains(provider.id)) {
            return false to "${provider.name} API key is not configured"
        }
        val m = modelId.orEmpty().lowercase()
        return when {
            provider.protocol == ApiProtocol.GOOGLE_GEMINI -> true to "Google Gemini Google Search grounding"
            provider.protocol == ApiProtocol.ANTHROPIC_MESSAGES &&
                (m.contains("claude-3-5") || m.contains("claude-3-7") || m.contains("claude-sonnet-4") || m.contains("claude-opus-4")) ->
                true to "Anthropic Claude Web Search tool"
            provider.id == "perplexity" || m.contains("sonar") ->
                true to "Perplexity native Sonar web search"
            provider.id == "openai" && m.contains("search-preview") ->
                true to "OpenAI Search Preview model"
            else -> false to "Native search unavailable on ${provider.name} ($modelId)"
        }
    }

    suspend fun resolveApiKey(engineId: SearchEngineId): String? {
        val direct = keyStore.getApiKey(SearchKeyStorage.apiKeyId(engineId))
        return if (!direct.isNullOrBlank()) {
            direct
        } else if (engineId == SearchEngineId.PERPLEXITY) {
            keyStore.getApiKey("perplexity")
        } else {
            null
        }
    }

    suspend fun resolveSecondaryId(engineId: SearchEngineId): String? =
        if (engineId == SearchEngineId.GOOGLE_CSE) keyStore.getApiKey(SearchKeyStorage.GOOGLE_CSE_ID_KEY) else null

    /**
     * Ordered candidate list for Automatic engine selection & fallback.
     * Prefers configured keyed search engines first, then Custom if configured, then DuckDuckGo.
     */
    suspend fun selectAutomaticOrder(
        customSearchUrl: String,
        activeProvider: ProviderConfig?,
        activeModelId: String?,
        configuredProviderKeyIds: Set<String>,
    ): List<SearchEngineId> {
        val ordered = mutableListOf<SearchEngineId>()
        val keyedPriority = listOf(
            SearchEngineId.TAVILY,
            SearchEngineId.BRAVE,
            SearchEngineId.EXA,
            SearchEngineId.SERPER,
            SearchEngineId.GOOGLE_CSE,
            SearchEngineId.BING,
            SearchEngineId.SERPAPI,
            SearchEngineId.PERPLEXITY,
        )
        for (eng in keyedPriority) {
            val hasKey = !resolveApiKey(eng).isNullOrBlank()
            val hasSec = !eng.requiresSecondaryId || !resolveSecondaryId(eng).isNullOrBlank()
            if (hasKey && hasSec) ordered.add(eng)
        }
        if (UrlValidator.isValidEndpointUrl(customSearchUrl)) {
            ordered.add(SearchEngineId.CUSTOM)
        }
        val (nativeReady, _) = supportsProviderNativeSearch(activeProvider, activeModelId, configuredProviderKeyIds)
        if (nativeReady) {
            ordered.add(SearchEngineId.PROVIDER_NATIVE)
        }
        ordered.add(SearchEngineId.DUCKDUCKGO)
        return ordered
    }
}
