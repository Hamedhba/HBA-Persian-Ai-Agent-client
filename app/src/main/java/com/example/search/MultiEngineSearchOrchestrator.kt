package com.example.search

import com.example.core.security.ApiKeyMasker
import com.example.core.security.SecureKeyStore
import com.example.domain.model.AppSettings
import com.example.domain.model.EngineConnectivityTestResult
import com.example.domain.model.EngineExecutionReport
import com.example.domain.model.NormalizedSearchResult
import com.example.domain.model.ProviderConfig
import com.example.domain.model.SearchAdapterKind
import com.example.domain.model.SearchAuthType
import com.example.domain.model.SearchCitation
import com.example.domain.model.SearchEngineAvailability
import com.example.domain.model.SearchEngineConfig
import com.example.domain.model.SearchEngineTestStatus
import com.example.domain.model.SearchEngineUiState
import com.example.domain.model.SearchHttpMethod
import com.example.domain.model.SearchResponseFormat
import com.example.domain.model.SearchSelectionMode
import com.example.domain.model.WebSearchMetadata
import com.example.search.adapters.AdapterExecutionResult
import com.example.search.adapters.SearchAdapterContext
import com.example.search.adapters.SearchAdapterFactory
import com.example.search.adapters.SearchEngineAdapter
import com.example.search.security.SearchErrorCategory
import com.example.search.security.SearchErrorClassifier
import com.example.search.security.SearchErrorSanitizer
import com.example.search.security.SearchException
import com.example.search.security.SearchHttpTransport
import com.example.search.security.SearchUrlSecurityValidator
import com.example.search.security.UrlNormalizer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class MultiEngineSearchOrchestrator(
    private val keyStore: SecureKeyStore,
    private val selector: SearchEngineSelector = SearchEngineSelector(keyStore),
    private val transport: SearchHttpTransport = SearchHttpTransport(),
    private val adapterResolver: (SearchEngineConfig) -> SearchEngineAdapter = { SearchAdapterFactory.adapterFor(it) },
    private val pageContentEnricher: suspend (List<SearchCitation>) -> List<SearchCitation> = { defaultEnrichTop(it) },
) {
    suspend fun resolveApiKeyForEngine(config: SearchEngineConfig): String? {
        val legacy = config.legacyEngineId?.let { selector.resolveApiKey(it) }
        if (!legacy.isNullOrBlank()) return legacy
        return keyStore.getApiKey(SearchKeyStorage.engineApiKeyId(config))
    }

    suspend fun resolveSecondaryIdForEngine(config: SearchEngineConfig): String? =
        config.legacyEngineId?.let { selector.resolveSecondaryId(it) }

    suspend fun evaluateUiStates(
        engines: List<SearchEngineConfig>,
        activeProvider: ProviderConfig?,
        activeModelId: String?,
        configuredProviderKeyIds: Set<String>,
    ): List<SearchEngineUiState> = engines.sortedWith(compareBy<SearchEngineConfig> { it.priority }.thenBy { it.name })
        .map { cfg ->
            if (cfg.adapterKind == SearchAdapterKind.PROVIDER_NATIVE) {
                val (supported, reason) = selector.supportsProviderNativeSearch(
                    activeProvider,
                    activeModelId,
                    configuredProviderKeyIds,
                )
                SearchEngineUiState(
                    config = cfg,
                    availability = if (!cfg.isEnabled) SearchEngineAvailability.UNAVAILABLE
                    else if (supported) SearchEngineAvailability.READY
                    else SearchEngineAvailability.UNAVAILABLE,
                    statusDetail = reason,
                    hasKeyConfigured = supported,
                    hasSecondaryConfigured = true,
                )
            } else {
                val key = resolveApiKeyForEngine(cfg)
                val sec = resolveSecondaryIdForEngine(cfg)
                val hasKey = !key.isNullOrBlank()
                val hasSec = !cfg.requiresSecondaryId || !sec.isNullOrBlank()
                val hasUrl = cfg.searchUrlTemplate.isNotBlank() || cfg.baseUrl.isNotBlank()

                val availability = when {
                    !cfg.isEnabled -> SearchEngineAvailability.UNAVAILABLE
                    cfg.requiresApiKey && (!hasKey || !hasSec) -> SearchEngineAvailability.REQUIRES_CREDENTIALS
                    !hasUrl -> SearchEngineAvailability.REQUIRES_CREDENTIALS
                    else -> SearchEngineAvailability.READY
                }
                val detail = when {
                    !cfg.isEnabled -> "Disabled"
                    cfg.requiresApiKey && !hasKey -> "API key required"
                    cfg.requiresSecondaryId && !hasSec -> "Search Engine ID (cx) required"
                    !hasUrl -> "Search URL required"
                    cfg.requiresApiKey -> "Ready (API credentials configured)"
                    else -> "Ready (no API key required)"
                }
                SearchEngineUiState(
                    config = cfg,
                    availability = availability,
                    statusDetail = detail,
                    hasKeyConfigured = hasKey,
                    hasSecondaryConfigured = hasSec,
                )
            }
        }

    suspend fun testEngineConnectivity(
        config: SearchEngineConfig,
        testQuery: String = "Kotlin programming language",
    ): EngineConnectivityTestResult {
        val apiKey = resolveApiKeyForEngine(config)
        val secondaryId = resolveSecondaryIdForEngine(config)
        if (config.requiresApiKey && apiKey.isNullOrBlank()) {
            return EngineConnectivityTestResult(
                engineId = config.id,
                engineName = config.name,
                success = false,
                status = SearchEngineTestStatus.KEY_REQUIRED,
                errorMessage = "API key is missing for ${config.name}.",
            )
        }
        if (config.requiresSecondaryId && secondaryId.isNullOrBlank()) {
            return EngineConnectivityTestResult(
                engineId = config.id,
                engineName = config.name,
                success = false,
                status = SearchEngineTestStatus.KEY_REQUIRED,
                errorMessage = "Search Engine ID (cx) is missing for ${config.name}.",
            )
        }
        val startMs = System.currentTimeMillis()
        val outcome = executeSingleAttemptWithAdapter(
            config = config,
            query = testQuery,
            apiKey = apiKey,
            secondaryId = secondaryId,
            language = config.languageCode.ifBlank { "en" },
            maxResults = config.maxResults.coerceIn(1, 5),
            timeoutSeconds = config.timeoutSeconds.coerceIn(5, 30),
        )
        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        return outcome.fold(
            onSuccess = { res ->
                EngineConnectivityTestResult(
                    engineId = config.id,
                    engineName = config.name,
                    success = true,
                    status = SearchEngineTestStatus.SUCCESS,
                    httpCode = res.httpCode ?: 200,
                    latencyMs = latency,
                    resultCount = res.results.size,
                    sampleTitles = res.results.take(3).map { it.title },
                )
            },
            onFailure = { err ->
                val ex = SearchErrorClassifier.classifyThrowable(config.name, err, listOfNotNull(apiKey, secondaryId))
                val status = when (ex.category) {
                    SearchErrorCategory.CAPTCHA_CHALLENGE,
                    SearchErrorCategory.RATE_LIMITED_429,
                    SearchErrorCategory.FORBIDDEN_OR_BLOCKED_403 -> SearchEngineTestStatus.BLOCKED_OR_CAPTCHA
                    SearchErrorCategory.UNAUTHORIZED_401 -> SearchEngineTestStatus.KEY_REQUIRED
                    else -> SearchEngineTestStatus.FAILED
                }
                EngineConnectivityTestResult(
                    engineId = config.id,
                    engineName = config.name,
                    success = false,
                    status = status,
                    httpCode = ex.httpCode,
                    latencyMs = latency,
                    resultCount = 0,
                    errorMessage = ex.message,
                )
            }
        )
    }

    suspend fun executeMultiEngineSearch(
        query: String,
        selectionMode: SearchSelectionMode,
        selectedEngineIds: Set<String>,
        engines: List<SearchEngineConfig>,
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
                    requestedEngineId = selectionMode.name,
                    actualEngineId = selectionMode.name,
                    actualEngineName = "Web Search",
                    errorMessage = "Empty search query.",
                    selectionMode = selectionMode,
                ),
            )
        }

        val uiStates = evaluateUiStates(engines, activeProvider, activeModelId, configuredProviderKeyIds)
        val readyMap = uiStates.associateBy { it.config.id }

        // Handle explicit SINGLE selection pointing at AI Provider Native Search
        if (selectionMode == SearchSelectionMode.SINGLE) {
            val singleId = selectedEngineIds.firstOrNull()
            val singleState = singleId?.let { readyMap[it] }
            if (singleState?.config?.adapterKind == SearchAdapterKind.PROVIDER_NATIVE) {
                val (supported, reason) = selector.supportsProviderNativeSearch(
                    activeProvider,
                    activeModelId,
                    configuredProviderKeyIds,
                )
                if (supported) {
                    return WebSearchExecutionResult(
                        citations = emptyList(),
                        metadata = WebSearchMetadata(
                            query = cleanQuery,
                            requestedEngineId = singleState.config.id,
                            actualEngineId = singleState.config.id,
                            actualEngineName = "${activeProvider?.name.orEmpty()} Web Search",
                            isProviderNative = true,
                            selectionMode = selectionMode,
                            enginesAttempted = listOf(singleState.config.name),
                            enginesSucceeded = listOf(singleState.config.name),
                        ),
                        useProviderNativeSearch = true,
                    )
                } else if (!settings.searchFallbackEnabled) {
                    return WebSearchExecutionResult(
                        citations = emptyList(),
                        metadata = WebSearchMetadata(
                            query = cleanQuery,
                            requestedEngineId = singleState.config.id,
                            actualEngineId = singleState.config.id,
                            actualEngineName = singleState.config.name,
                            errorMessage = reason,
                            selectionMode = selectionMode,
                        ),
                    )
                }
            }
        }

        val runnableHttpEngines = uiStates
            .filter {
                it.config.isEnabled &&
                    it.config.adapterKind != SearchAdapterKind.PROVIDER_NATIVE &&
                    it.availability == SearchEngineAvailability.READY
            }
            .sortedWith(
                compareByDescending<SearchEngineUiState> { it.config.isDefault }
                    .thenByDescending { it.config.requiresApiKey && it.hasKeyConfigured }
                    .thenBy { it.config.priority }
            )
            .map { it.config }

        return when (selectionMode) {
            SearchSelectionMode.ALL_ENGINES -> {
                val targets = runnableHttpEngines
                if (targets.isEmpty()) {
                    return noEnginesResult(cleanQuery, selectionMode)
                }
                executeConcurrentAndMerge(
                    query = cleanQuery,
                    selectionMode = selectionMode,
                    targets = targets,
                    settings = settings,
                )
            }

            SearchSelectionMode.MULTI_SELECT -> {
                val chosen = engines.filter {
                    it.id in selectedEngineIds &&
                        it.isEnabled &&
                        it.adapterKind != SearchAdapterKind.PROVIDER_NATIVE
                }.sortedBy { it.priority }
                val targets = chosen.ifEmpty { runnableHttpEngines.take(2) }
                if (targets.isEmpty()) {
                    return noEnginesResult(cleanQuery, selectionMode)
                }
                val merged = executeConcurrentAndMerge(
                    query = cleanQuery,
                    selectionMode = selectionMode,
                    targets = targets,
                    settings = settings,
                )
                if (merged.citations.isEmpty() && settings.searchFallbackEnabled) {
                    val fallbackCandidates = runnableHttpEngines.filter { fb -> targets.none { it.id == fb.id } }
                    if (fallbackCandidates.isNotEmpty()) {
                        return executeSequentialAuto(
                            query = cleanQuery,
                            selectionMode = selectionMode,
                            orderedCandidates = fallbackCandidates,
                            settings = settings,
                            priorErrors = merged.metadata.engineErrors,
                            markUsedFallback = true,
                        )
                    }
                }
                merged
            }

            SearchSelectionMode.SINGLE -> {
                val requestedId = selectedEngineIds.firstOrNull()
                val primary = requestedId?.let { id -> engines.firstOrNull { it.id == id } }
                val ordered = buildList {
                    if (primary != null && primary.adapterKind != SearchAdapterKind.PROVIDER_NATIVE) {
                        add(primary)
                    }
                    if (settings.searchFallbackEnabled) {
                        addAll(runnableHttpEngines.filter { it.id != primary?.id })
                    }
                }
                if (ordered.isEmpty()) {
                    return noEnginesResult(cleanQuery, selectionMode)
                }
                executeSequentialAuto(
                    query = cleanQuery,
                    selectionMode = selectionMode,
                    orderedCandidates = ordered,
                    settings = settings,
                    markUsedFallback = false,
                )
            }

            SearchSelectionMode.AUTO -> {
                if (runnableHttpEngines.isEmpty()) {
                    return noEnginesResult(cleanQuery, selectionMode)
                }
                executeSequentialAuto(
                    query = cleanQuery,
                    selectionMode = selectionMode,
                    orderedCandidates = runnableHttpEngines,
                    settings = settings,
                    markUsedFallback = false,
                )
            }
        }
    }

    private suspend fun executeConcurrentAndMerge(
        query: String,
        selectionMode: SearchSelectionMode,
        targets: List<SearchEngineConfig>,
        settings: AppSettings,
    ): WebSearchExecutionResult {
        val reportsAndResults = coroutineScope {
            targets.map { cfg ->
                async {
                    val outcome = executeWithRetries(cfg, query, settings)
                    cfg to outcome
                }
            }.awaitAll()
        }

        val perEngineLists = mutableListOf<Pair<SearchEngineConfig, List<NormalizedSearchResult>>>()
        val attempted = mutableListOf<String>()
        val succeeded = mutableListOf<String>()
        val errors = linkedMapOf<String, String>()

        for ((cfg, pair) in reportsAndResults) {
            attempted.add(cfg.name)
            val (result, report) = pair
            if (result.isSuccess) {
                val list = result.getOrNull().orEmpty()
                if (list.isNotEmpty()) {
                    succeeded.add(cfg.name)
                    perEngineLists.add(cfg to list)
                } else {
                    errors[cfg.name] = "0 results returned"
                }
            } else {
                errors[cfg.name] = report.errorMessage ?: "failed"
            }
        }

        val maxTotal = settings.searchMaxResults.coerceIn(1, 20)
        val (mergedResults, dedupRemoved) = mergeDeduplicateAndRank(perEngineLists, maxTotal)
        var citations = mergedResults.map { it.toCitation() }
        if (settings.fetchSearchPageContent && citations.isNotEmpty()) {
            citations = pageContentEnricher(citations)
        }

        val summaryNames = when {
            succeeded.isEmpty() -> targets.joinToString(", ") { it.name }
            succeeded.size <= 3 -> succeeded.joinToString(" + ")
            else -> "${succeeded.take(2).joinToString(" + ")} +${succeeded.size - 2}"
        }
        val errorNote = if (errors.isNotEmpty()) {
            errors.entries.joinToString(" | ") { "${it.key}: ${it.value}" }
        } else null

        return WebSearchExecutionResult(
            citations = citations,
            metadata = WebSearchMetadata(
                query = query,
                requestedEngineId = selectionMode.name,
                actualEngineId = if (succeeded.size == 1) perEngineLists.first().first.id else selectionMode.name,
                actualEngineName = summaryNames,
                usedFallback = false,
                errorMessage = errorNote,
                selectionMode = selectionMode,
                enginesAttempted = attempted,
                enginesSucceeded = succeeded,
                engineErrors = errors,
                deduplicatedCount = dedupRemoved,
            ),
        )
    }

    private suspend fun executeSequentialAuto(
        query: String,
        selectionMode: SearchSelectionMode,
        orderedCandidates: List<SearchEngineConfig>,
        settings: AppSettings,
        priorErrors: Map<String, String> = emptyMap(),
        markUsedFallback: Boolean = false,
    ): WebSearchExecutionResult {
        val attempted = mutableListOf<String>()
        val errors = LinkedHashMap<String, String>(priorErrors)
        val maxTotal = settings.searchMaxResults.coerceIn(1, 20)

        for ((idx, cfg) in orderedCandidates.withIndex()) {
            attempted.add(cfg.name)
            val (res, report) = executeWithRetries(cfg, query, settings)
            if (res.isSuccess) {
                val items = res.getOrNull().orEmpty().take(maxTotal)
                if (items.isNotEmpty() || !settings.searchFallbackEnabled || idx == orderedCandidates.lastIndex) {
                    var citations = items.map { it.toCitation() }
                    if (settings.fetchSearchPageContent && citations.isNotEmpty()) {
                        citations = pageContentEnricher(citations)
                    }
                    val usedFallback = markUsedFallback || (idx > 0 && selectionMode == SearchSelectionMode.SINGLE)
                    val note = when {
                        citations.isEmpty() -> "No results returned by ${cfg.name}."
                        errors.isNotEmpty() -> "Fallback used after: ${errors.entries.first().let { "${it.key}: ${it.value}" }}"
                        else -> null
                    }
                    return WebSearchExecutionResult(
                        citations = citations,
                        metadata = WebSearchMetadata(
                            query = query,
                            requestedEngineId = orderedCandidates.first().id,
                            actualEngineId = cfg.id,
                            actualEngineName = cfg.name,
                            usedFallback = usedFallback,
                            errorMessage = note,
                            selectionMode = selectionMode,
                            enginesAttempted = attempted,
                            enginesSucceeded = if (citations.isNotEmpty()) listOf(cfg.name) else emptyList(),
                            engineErrors = errors,
                        ),
                    )
                } else {
                    errors[cfg.name] = "0 results"
                }
            } else {
                errors[cfg.name] = report.errorMessage ?: "failed"
            }
        }

        return WebSearchExecutionResult(
            citations = emptyList(),
            metadata = WebSearchMetadata(
                query = query,
                requestedEngineId = orderedCandidates.firstOrNull()?.id ?: selectionMode.name,
                actualEngineId = orderedCandidates.firstOrNull()?.id ?: selectionMode.name,
                actualEngineName = orderedCandidates.firstOrNull()?.name ?: "Web Search",
                errorMessage = errors.entries.joinToString(" | ") { "${it.key}: ${it.value}" }.ifBlank {
                    "No configured search engine succeeded."
                },
                selectionMode = selectionMode,
                enginesAttempted = attempted,
                enginesSucceeded = emptyList(),
                engineErrors = errors,
            ),
        )
    }

    private suspend fun executeWithRetries(
        config: SearchEngineConfig,
        query: String,
        settings: AppSettings,
    ): Pair<Result<List<NormalizedSearchResult>>, EngineExecutionReport> {
        val apiKey = resolveApiKeyForEngine(config)
        val secondaryId = resolveSecondaryIdForEngine(config)
        val retries = maxOf(config.maxRetries, settings.searchMaxRetries).coerceIn(0, 3)
        val timeoutSec = maxOf(config.timeoutSeconds, settings.searchTimeoutSeconds).coerceIn(5, 60)
        val lang = config.languageCode.ifBlank { settings.searchLanguage }.ifBlank { "en" }
        val maxRes = minOf(config.maxResults.coerceIn(1, 20), settings.searchMaxResults.coerceIn(1, 20)).coerceAtLeast(1)

        var lastError: SearchException? = null
        val startMs = System.currentTimeMillis()
        for (attempt in 0..retries) {
            val res = executeSingleAttemptWithAdapter(
                config = config,
                query = query,
                apiKey = apiKey,
                secondaryId = secondaryId,
                language = lang,
                maxResults = maxRes,
                timeoutSeconds = timeoutSec,
            )
            if (res.isSuccess) {
                val list = res.getOrNull()?.results.orEmpty()
                return Result.success(list) to EngineExecutionReport(
                    engineId = config.id,
                    engineName = config.name,
                    succeeded = true,
                    resultCount = list.size,
                    httpStatusCode = res.getOrNull()?.httpCode,
                    latencyMs = System.currentTimeMillis() - startMs,
                )
            }
            val ex = SearchErrorClassifier.classifyThrowable(
                config.name,
                res.exceptionOrNull() ?: IllegalStateException("Unknown failure"),
                listOfNotNull(apiKey, secondaryId),
            )
            lastError = ex
            val retryable = ex.category in setOf(
                SearchErrorCategory.TIMEOUT,
                SearchErrorCategory.SERVER_ERROR_5XX,
                SearchErrorCategory.RATE_LIMITED_429,
                SearchErrorCategory.NETWORK_ERROR,
            )
            if (!retryable || attempt == retries) break
            delay(250L * (attempt + 1))
        }
        val err = lastError ?: SearchException(SearchErrorCategory.NETWORK_ERROR, message = "${config.name} failed")
        return Result.failure<List<NormalizedSearchResult>>(err) to EngineExecutionReport(
            engineId = config.id,
            engineName = config.name,
            succeeded = false,
            httpStatusCode = err.httpCode,
            latencyMs = System.currentTimeMillis() - startMs,
            errorMessage = err.message,
            errorCategory = err.category.name,
        )
    }

    private suspend fun executeSingleAttemptWithAdapter(
        config: SearchEngineConfig,
        query: String,
        apiKey: String?,
        secondaryId: String?,
        language: String,
        maxResults: Int,
        timeoutSeconds: Int,
    ): Result<AdapterExecutionResult> {
        val adapter = adapterResolver(config)
        val ctx = SearchAdapterContext(
            config = config,
            query = query,
            apiKey = apiKey,
            secondaryId = secondaryId,
            language = language,
            maxResults = maxResults,
            timeoutSeconds = timeoutSeconds,
        )
        return adapter.execute(ctx, transport)
    }

    private fun noEnginesResult(query: String, mode: SearchSelectionMode): WebSearchExecutionResult =
        WebSearchExecutionResult(
            citations = emptyList(),
            metadata = WebSearchMetadata(
                query = query,
                requestedEngineId = mode.name,
                actualEngineId = mode.name,
                actualEngineName = "Web Search",
                errorMessage = "No enabled search engine is available.",
                selectionMode = mode,
            ),
        )

    companion object {
        /**
         * Merges results across multiple engines, deduplicates by normalized URL,
         * preserves original source attribution, and ranks results by cross-engine agreement,
         * in-list rank, and engine priority.
         */
        fun mergeDeduplicateAndRank(
            perEngineResults: List<Pair<SearchEngineConfig, List<NormalizedSearchResult>>>,
            maxResults: Int,
        ): Pair<List<NormalizedSearchResult>, Int> {
            data class ScoredCandidate(
                var bestItem: NormalizedSearchResult,
                var hitCount: Int,
                var bestScore: Double,
                val sources: LinkedHashSet<String>,
            )

            val byUrl = linkedMapOf<String, ScoredCandidate>()
            var totalRaw = 0

            for ((engine, items) in perEngineResults) {
                for ((rankIdx, item) in items.withIndex()) {
                    val normUrl = UrlNormalizer.normalizeForDedup(item.url)
                    if (normUrl.isBlank()) continue
                    totalRaw++
                    val baseScore = (1000 - engine.priority.coerceIn(0, 999)) * 0.05 + (30 - rankIdx.coerceAtMost(29))
                    val existing = byUrl[normUrl]
                    if (existing == null) {
                        byUrl[normUrl] = ScoredCandidate(
                            bestItem = item.copy(source = item.source.ifBlank { engine.name }),
                            hitCount = 1,
                            bestScore = baseScore,
                            sources = linkedSetOf(item.source.ifBlank { engine.name }),
                        )
                    } else {
                        existing.hitCount += 1
                        existing.sources.add(item.source.ifBlank { engine.name })
                        // Prefer richest snippet / date / higher priority attribution cleanly
                        val currentSnippetLen = existing.bestItem.snippet.length
                        val newSnippetLen = item.snippet.length
                        if (newSnippetLen > currentSnippetLen + 20 && existing.bestItem.snippet.isBlank()) {
                            existing.bestItem = item.copy(
                                source = existing.bestItem.source,
                                publishedDate = existing.bestItem.publishedDate ?: item.publishedDate,
                            )
                        } else if (existing.bestItem.publishedDate.isNullOrBlank() && !item.publishedDate.isNullOrBlank()) {
                            existing.bestItem = existing.bestItem.copy(publishedDate = item.publishedDate)
                        }
                        if (baseScore > existing.bestScore) {
                            existing.bestScore = baseScore
                        }
                    }
                }
            }

            val ranked = byUrl.values
                .sortedByDescending { cand -> (cand.hitCount * 120.0) + cand.bestScore }
                .take(maxResults.coerceIn(1, 20))
                .map { cand -> cand.bestItem }

            val deduplicatedCount = (totalRaw - byUrl.size).coerceAtLeast(0)
            return ranked to deduplicatedCount
        }

        private suspend fun defaultEnrichTop(citations: List<SearchCitation>): List<SearchCitation> = coroutineScope {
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
    }
}

object SearchEngineJsonCodec {
    /**
     * Exports search engine configurations as portable JSON.
     * Deliberately NEVER exports plaintext API keys or secrets.
     */
    fun exportEnginesToJson(
        engines: List<SearchEngineConfig>,
        maskedKeyProvider: suspend (SearchEngineConfig) -> String = { "" },
    ): String {
        val arr = JSONArray()
        for (cfg in engines) {
            arr.put(JSONObject().apply {
                put("id", cfg.id)
                put("name", cfg.name)
                put("isBuiltIn", cfg.isBuiltIn)
                put("adapterKind", cfg.adapterKind.name)
                put("baseUrl", cfg.baseUrl)
                put("searchUrlTemplate", cfg.searchUrlTemplate)
                put("httpMethod", cfg.httpMethod.name)
                put("queryParamName", cfg.queryParamName)
                put("customHeadersJson", cfg.customHeadersJson)
                put("requestBodyTemplate", cfg.requestBodyTemplate)
                put("authType", cfg.authType.name)
                put("authHeaderName", cfg.authHeaderName)
                put("authQueryParamName", cfg.authQueryParamName)
                put("requiresApiKey", cfg.requiresApiKey)
                put("responseFormat", cfg.responseFormat.name)
                put("resultsJsonPath", cfg.resultsJsonPath)
                put("resultsHtmlSelector", cfg.resultsHtmlSelector)
                put("titleField", cfg.titleField)
                put("urlField", cfg.urlField)
                put("snippetField", cfg.snippetField)
                put("publishedDateField", cfg.publishedDateField)
                put("isEnabled", cfg.isEnabled)
                put("isDefault", cfg.isDefault)
                put("priority", cfg.priority)
                put("timeoutSeconds", cfg.timeoutSeconds)
                put("maxRetries", cfg.maxRetries)
                put("maxResults", cfg.maxResults)
                put("languageCode", cfg.languageCode)
            })
        }
        return JSONObject().apply {
            put("schemaVersion", 1)
            put("exportedAtMs", System.currentTimeMillis())
            put("note", "API keys are intentionally omitted from export for security.")
            put("engines", arr)
        }.toString(2)
    }

    fun importEnginesFromJson(rawJson: String): Result<List<SearchEngineConfig>> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "JSON input is empty." }
        val arr = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            root.optJSONArray("engines")
                ?: throw IllegalArgumentException("Missing 'engines' JSON array.")
        }
        val now = System.currentTimeMillis()
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                require(name.isNotEmpty()) { "Engine at index $i is missing a name." }
                val searchUrl = obj.optString("searchUrlTemplate").ifBlank { obj.optString("searchUrl") }.trim()
                val baseUrl = obj.optString("baseUrl").trim()
                val checkUrl = searchUrl.ifBlank { baseUrl }
                if (checkUrl.isNotBlank()) {
                    SearchUrlSecurityValidator.validateTemplate(checkUrl).getOrThrow()
                }
                add(
                    SearchEngineConfig(
                        id = obj.optString("id").takeIf { it.startsWith("custom_") }
                            ?: "custom_${UUID.randomUUID().toString().take(8)}",
                        name = name,
                        isBuiltIn = false,
                        adapterKind = SearchAdapterKind.CONFIGURABLE_CUSTOM,
                        baseUrl = baseUrl,
                        searchUrlTemplate = searchUrl,
                        httpMethod = runCatching {
                            SearchHttpMethod.valueOf(obj.optString("httpMethod", "GET").uppercase())
                        }.getOrDefault(SearchHttpMethod.GET),
                        queryParamName = obj.optString("queryParamName", "q"),
                        customHeadersJson = obj.optString("customHeadersJson", "{}"),
                        requestBodyTemplate = obj.optString("requestBodyTemplate", ""),
                        authType = runCatching {
                            SearchAuthType.valueOf(obj.optString("authType", "NONE").uppercase())
                        }.getOrDefault(SearchAuthType.NONE),
                        authHeaderName = obj.optString("authHeaderName", "Authorization"),
                        authQueryParamName = obj.optString("authQueryParamName", "api_key"),
                        requiresApiKey = obj.optBoolean("requiresApiKey", false),
                        responseFormat = runCatching {
                            SearchResponseFormat.valueOf(obj.optString("responseFormat", "JSON").uppercase())
                        }.getOrDefault(SearchResponseFormat.JSON),
                        resultsJsonPath = obj.optString("resultsJsonPath", "results"),
                        resultsHtmlSelector = obj.optString("resultsHtmlSelector", ""),
                        titleField = obj.optString("titleField", "title"),
                        urlField = obj.optString("urlField", "url"),
                        snippetField = obj.optString("snippetField", "snippet"),
                        publishedDateField = obj.optString("publishedDateField", ""),
                        isEnabled = obj.optBoolean("isEnabled", true),
                        isDefault = false,
                        priority = obj.optInt("priority", 200 + i),
                        timeoutSeconds = obj.optInt("timeoutSeconds", 18).coerceIn(5, 60),
                        maxRetries = obj.optInt("maxRetries", 1).coerceIn(0, 3),
                        maxResults = obj.optInt("maxResults", 6).coerceIn(1, 20),
                        languageCode = obj.optString("languageCode", "en"),
                        createdAtMs = now,
                        updatedAtMs = now,
                    )
                )
            }
        }
    }
}
