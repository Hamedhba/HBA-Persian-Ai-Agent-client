package com.example.search

import com.example.core.security.SecureKeyStore
import com.example.domain.model.AppSettings
import com.example.domain.model.ProviderConfig
import com.example.domain.model.SearchCitation
import com.example.domain.model.SearchEngineId
import com.example.domain.model.WebSearchMetadata
import com.example.search.providers.BingSearchProvider
import com.example.search.providers.BraveSearchProvider
import com.example.search.providers.CustomSearchProvider
import com.example.search.providers.DuckDuckGoSearchProvider
import com.example.search.providers.ExaSearchProvider
import com.example.search.providers.GoogleCustomSearchProvider
import com.example.search.providers.PerplexitySearchProvider
import com.example.search.providers.SerpApiSearchProvider
import com.example.search.providers.SerperSearchProvider
import com.example.search.providers.TavilySearchProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class WebSearchExecutionResult(
    val citations: List<SearchCitation>,
    val metadata: WebSearchMetadata,
    val useProviderNativeSearch: Boolean = false,
)

class WebSearchManager(
    private val keyStore: SecureKeyStore,
    private val selector: SearchEngineSelector = SearchEngineSelector(keyStore),
    providers: List<SearchProviderInterface> = defaultSearchProviders(),
    val orchestrator: MultiEngineSearchOrchestrator = MultiEngineSearchOrchestrator(keyStore, selector),
) {
    private val providerMap: Map<SearchEngineId, SearchProviderInterface> = providers.associateBy { it.engineId }

    suspend fun executeMultiEngineSearch(
        query: String,
        selectionMode: com.example.domain.model.SearchSelectionMode,
        selectedEngineIds: Set<String>,
        engines: List<com.example.domain.model.SearchEngineConfig>,
        settings: AppSettings,
        activeProvider: ProviderConfig?,
        activeModelId: String?,
        configuredProviderKeyIds: Set<String>,
    ): WebSearchExecutionResult = orchestrator.executeMultiEngineSearch(
        query = query,
        selectionMode = selectionMode,
        selectedEngineIds = selectedEngineIds,
        engines = engines,
        settings = settings,
        activeProvider = activeProvider,
        activeModelId = activeModelId,
        configuredProviderKeyIds = configuredProviderKeyIds,
    )

    suspend fun executeSearch(
        query: String,
        requestedEngine: SearchEngineId,
        settings: AppSettings,
        activeProvider: ProviderConfig?,
        activeModelId: String?,
        configuredProviderKeyIds: Set<String>,
    ): WebSearchExecutionResult {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return WebSearchExecutionResult(
                citations = emptyList(),
                metadata = WebSearchMetadata(
                    query = query,
                    requestedEngineId = requestedEngine.name,
                    actualEngineId = requestedEngine.name,
                    actualEngineName = requestedEngine.displayName,
                    errorMessage = "Empty search query.",
                ),
            )
        }

        // Handle explicit AI Provider Native Web Search selection
        if (requestedEngine == SearchEngineId.PROVIDER_NATIVE) {
            val (supported, reason) = selector.supportsProviderNativeSearch(activeProvider, activeModelId, configuredProviderKeyIds)
            if (supported) {
                return WebSearchExecutionResult(
                    citations = emptyList(),
                    metadata = WebSearchMetadata(
                        query = cleanQuery,
                        requestedEngineId = requestedEngine.name,
                        actualEngineId = SearchEngineId.PROVIDER_NATIVE.name,
                        actualEngineName = "${activeProvider?.name.orEmpty()} Web Search",
                        isProviderNative = true,
                    ),
                    useProviderNativeSearch = true,
                )
            } else if (!settings.searchFallbackEnabled) {
                return WebSearchExecutionResult(
                    citations = emptyList(),
                    metadata = WebSearchMetadata(
                        query = cleanQuery,
                        requestedEngineId = requestedEngine.name,
                        actualEngineId = requestedEngine.name,
                        actualEngineName = requestedEngine.displayName,
                        errorMessage = reason,
                    ),
                )
            }
        }

        val autoOrder = selector.selectAutomaticOrder(
            customSearchUrl = settings.customSearchUrl,
            activeProvider = activeProvider,
            activeModelId = activeModelId,
            configuredProviderKeyIds = configuredProviderKeyIds,
        )

        val candidateOrder = when {
            requestedEngine == SearchEngineId.AUTOMATIC -> autoOrder
            settings.searchFallbackEnabled -> listOf(requestedEngine) + autoOrder.filter { it != requestedEngine }
            else -> listOf(requestedEngine)
        }

        val errors = mutableListOf<String>()

        for ((idx, candidateId) in candidateOrder.withIndex()) {
            if (candidateId == SearchEngineId.PROVIDER_NATIVE) {
                val (supported, _) = selector.supportsProviderNativeSearch(activeProvider, activeModelId, configuredProviderKeyIds)
                if (supported) {
                    return WebSearchExecutionResult(
                        citations = emptyList(),
                        metadata = WebSearchMetadata(
                            query = cleanQuery,
                            requestedEngineId = requestedEngine.name,
                            actualEngineId = SearchEngineId.PROVIDER_NATIVE.name,
                            actualEngineName = "${activeProvider?.name.orEmpty()} Web Search",
                            usedFallback = idx > 0 && requestedEngine != SearchEngineId.AUTOMATIC,
                            isProviderNative = true,
                        ),
                        useProviderNativeSearch = true,
                    )
                }
                continue
            }

            val provider = providerMap[candidateId] ?: continue
            val apiKey = selector.resolveApiKey(candidateId)
            val secondaryId = selector.resolveSecondaryId(candidateId)

            val res = provider.search(
                SearchQueryRequest(
                    query = cleanQuery,
                    maxResults = 5,
                    apiKey = apiKey,
                    secondaryId = secondaryId,
                    customEndpointUrl = settings.customSearchUrl,
                )
            )

            if (res.isSuccess) {
                val rawCitations = res.getOrNull().orEmpty()
                if (rawCitations.isNotEmpty() || !settings.searchFallbackEnabled || candidateId == SearchEngineId.DUCKDUCKGO && idx == candidateOrder.lastIndex) {
                    val enriched = if (settings.fetchSearchPageContent && rawCitations.isNotEmpty()) {
                        enrichTopCitationsWithPageContent(rawCitations)
                    } else {
                        rawCitations
                    }
                    val note = if (enriched.isEmpty()) {
                        "No indexed results returned by ${provider.displayName} for this query."
                    } else if (errors.isNotEmpty()) {
                        "Fallback used after: ${errors.first()}"
                    } else {
                        null
                    }
                    return WebSearchExecutionResult(
                        citations = enriched,
                        metadata = WebSearchMetadata(
                            query = cleanQuery,
                            requestedEngineId = requestedEngine.name,
                            actualEngineId = candidateId.name,
                            actualEngineName = provider.displayName,
                            usedFallback = idx > 0 && requestedEngine != SearchEngineId.AUTOMATIC,
                            errorMessage = note,
                        ),
                    )
                } else {
                    errors.add("${provider.displayName}: 0 results")
                }
            } else {
                errors.add("${provider.displayName}: ${res.exceptionOrNull()?.message ?: "failed"}")
            }
        }

        return WebSearchExecutionResult(
            citations = emptyList(),
            metadata = WebSearchMetadata(
                query = cleanQuery,
                requestedEngineId = requestedEngine.name,
                actualEngineId = requestedEngine.name,
                actualEngineName = requestedEngine.displayName,
                errorMessage = errors.joinToString(" | ").ifBlank { "No configured search engine succeeded." },
            ),
        )
    }

    private suspend fun enrichTopCitationsWithPageContent(
        citations: List<SearchCitation>,
    ): List<SearchCitation> = coroutineScope {
        citations.mapIndexed { index, item ->
            async {
                if (index < 3 && item.pageExtract.isNullOrBlank()) {
                    val excerpt = PageContentFetcher.fetchReadableExcerpt(item.url)
                    if (excerpt != null) item.copy(pageExtract = excerpt) else item
                } else {
                    item
                }
            }
        }.awaitAll()
    }

    companion object {
        fun defaultSearchProviders(): List<SearchProviderInterface> = listOf(
            TavilySearchProvider(),
            BraveSearchProvider(),
            ExaSearchProvider(),
            SerperSearchProvider(),
            GoogleCustomSearchProvider(),
            BingSearchProvider(),
            SerpApiSearchProvider(),
            PerplexitySearchProvider(),
            DuckDuckGoSearchProvider(),
            CustomSearchProvider(),
        )
    }
}
