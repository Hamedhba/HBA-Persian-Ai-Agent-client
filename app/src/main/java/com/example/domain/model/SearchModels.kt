package com.example.domain.model

enum class SearchHttpMethod {
    GET,
    POST,
}

enum class SearchAuthType {
    NONE,
    BEARER_TOKEN,
    API_KEY_HEADER,
    QUERY_PARAM,
    BASIC_AUTH,
}

enum class SearchResponseFormat {
    JSON,
    HTML,
}

enum class SearchSelectionMode {
    AUTO,
    ALL_ENGINES,
    SINGLE,
    MULTI_SELECT,
}

enum class SearchEngineTestStatus {
    UNTESTED,
    SUCCESS,
    FAILED,
    BLOCKED_OR_CAPTCHA,
    KEY_REQUIRED,
}

enum class SearchAdapterKind {
    DUCKDUCKGO_HTML,
    SEARXNG,
    WIKIPEDIA,
    GOOGLE_HTML,
    BING_HTML,
    TAVILY,
    SERPER,
    EXA,
    BRAVE,
    GOOGLE_CSE,
    BING_API,
    SERPAPI,
    PERPLEXITY,
    DUCKDUCKGO_INSTANT,
    PROVIDER_NATIVE,
    CONFIGURABLE_CUSTOM,
}

/**
 * Standardized normalized search result shared across all built-in and custom engines.
 */
data class NormalizedSearchResult(
    val title: String,
    val url: String,
    val snippet: String = "",
    val source: String,
    val publishedDate: String? = null,
    val pageExtract: String? = null,
    val engineId: String = "",
) {
    fun toCitation(): SearchCitation = SearchCitation(
        title = title,
        url = url,
        snippet = snippet,
        publishedDate = publishedDate,
        pageExtract = pageExtract,
        engineName = source,
    )
}

/**
 * Extensible persistent search engine configuration supporting both editable built-in
 * engines and user-defined custom GET/POST + JSON/HTML engines.
 */
data class SearchEngineConfig(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    val adapterKind: SearchAdapterKind = SearchAdapterKind.CONFIGURABLE_CUSTOM,
    val legacyEngineId: SearchEngineId? = null,
    val baseUrl: String = "",
    val searchUrlTemplate: String = "",
    val httpMethod: SearchHttpMethod = SearchHttpMethod.GET,
    val queryParamName: String = "q",
    val customHeadersJson: String = "{}",
    val requestBodyTemplate: String = "",
    val authType: SearchAuthType = SearchAuthType.NONE,
    val authHeaderName: String = "Authorization",
    val authQueryParamName: String = "api_key",
    val requiresApiKey: Boolean = false,
    val requiresSecondaryId: Boolean = false,
    val responseFormat: SearchResponseFormat = SearchResponseFormat.JSON,
    val resultsJsonPath: String = "results",
    val resultsHtmlSelector: String = "",
    val titleField: String = "title",
    val urlField: String = "url",
    val snippetField: String = "snippet",
    val publishedDateField: String = "",
    val isEnabled: Boolean = true,
    val isDefault: Boolean = false,
    val priority: Int = 100,
    val timeoutSeconds: Int = 18,
    val maxRetries: Int = 1,
    val maxResults: Int = 6,
    val languageCode: String = "en",
    val lastTestStatus: SearchEngineTestStatus = SearchEngineTestStatus.UNTESTED,
    val lastTestHttpCode: Int? = null,
    val lastTestError: String? = null,
    val lastTestedAtMs: Long? = null,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    val isCustom: Boolean get() = !isBuiltIn
}

data class EngineExecutionReport(
    val engineId: String,
    val engineName: String,
    val succeeded: Boolean,
    val resultCount: Int = 0,
    val httpStatusCode: Int? = null,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null,
    val errorCategory: String? = null,
)

data class EngineConnectivityTestResult(
    val engineId: String,
    val engineName: String,
    val success: Boolean,
    val status: SearchEngineTestStatus,
    val httpCode: Int? = null,
    val latencyMs: Long = 0L,
    val resultCount: Int = 0,
    val errorMessage: String? = null,
    val sampleTitles: List<String> = emptyList(),
)

data class SearchEngineUiState(
    val config: SearchEngineConfig,
    val availability: SearchEngineAvailability,
    val statusDetail: String,
    val hasKeyConfigured: Boolean = false,
    val hasSecondaryConfigured: Boolean = false,
)

object BuiltInSearchEngineDefaults {
    const val ENGINE_DUCKDUCKGO_HTML = "builtin_duckduckgo_html"
    const val ENGINE_SEARXNG = "builtin_searxng"
    const val ENGINE_WIKIPEDIA = "builtin_wikipedia"
    const val ENGINE_GOOGLE_HTML = "builtin_google_html"
    const val ENGINE_BING_HTML = "builtin_bing_html"
    const val ENGINE_TAVILY = "builtin_tavily"
    const val ENGINE_SERPER = "builtin_serper"
    const val ENGINE_EXA = "builtin_exa"
    const val ENGINE_BRAVE = "builtin_brave"
    const val ENGINE_GOOGLE_CSE = "builtin_google_cse"
    const val ENGINE_SERPAPI = "builtin_serpapi"
    const val ENGINE_PERPLEXITY = "builtin_perplexity"
    const val ENGINE_PROVIDER_NATIVE = "builtin_provider_native"

    fun defaultEngines(): List<SearchEngineConfig> = listOf(
        // API-Based Built-in Engines (Higher priority when user supplies API keys)
        SearchEngineConfig(
            id = ENGINE_TAVILY,
            name = "Tavily",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.TAVILY,
            legacyEngineId = SearchEngineId.TAVILY,
            baseUrl = "https://api.tavily.com",
            searchUrlTemplate = "https://api.tavily.com/search",
            httpMethod = SearchHttpMethod.POST,
            queryParamName = "query",
            customHeadersJson = """{"Content-Type":"application/json","Accept":"application/json"}""",
            requestBodyTemplate = """{"api_key":"{api_key}","query":"{query}","search_depth":"basic","max_results":{limit}}""",
            authType = SearchAuthType.BEARER_TOKEN,
            authHeaderName = "Authorization",
            requiresApiKey = true,
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "results",
            titleField = "title",
            urlField = "url",
            snippetField = "content",
            publishedDateField = "published_date",
            isEnabled = true,
            isDefault = false,
            priority = 10,
        ),
        SearchEngineConfig(
            id = ENGINE_SERPER,
            name = "Serper",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.SERPER,
            legacyEngineId = SearchEngineId.SERPER,
            baseUrl = "https://google.serper.dev",
            searchUrlTemplate = "https://google.serper.dev/search",
            httpMethod = SearchHttpMethod.POST,
            queryParamName = "q",
            customHeadersJson = """{"Content-Type":"application/json","Accept":"application/json"}""",
            requestBodyTemplate = """{"q":"{query}","num":{limit},"hl":"{language}"}""",
            authType = SearchAuthType.API_KEY_HEADER,
            authHeaderName = "X-API-KEY",
            requiresApiKey = true,
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "organic",
            titleField = "title",
            urlField = "link",
            snippetField = "snippet",
            publishedDateField = "date",
            isEnabled = true,
            isDefault = false,
            priority = 20,
        ),
        SearchEngineConfig(
            id = ENGINE_EXA,
            name = "Exa",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.EXA,
            legacyEngineId = SearchEngineId.EXA,
            baseUrl = "https://api.exa.ai",
            searchUrlTemplate = "https://api.exa.ai/search",
            httpMethod = SearchHttpMethod.POST,
            queryParamName = "query",
            customHeadersJson = """{"Content-Type":"application/json","Accept":"application/json"}""",
            requestBodyTemplate = """{"query":"{query}","numResults":{limit},"contents":{"text":{"maxCharacters":600}}}""",
            authType = SearchAuthType.API_KEY_HEADER,
            authHeaderName = "x-api-key",
            requiresApiKey = true,
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "results",
            titleField = "title",
            urlField = "url",
            snippetField = "text",
            publishedDateField = "publishedDate",
            isEnabled = true,
            isDefault = false,
            priority = 30,
        ),
        SearchEngineConfig(
            id = ENGINE_BRAVE,
            name = "Brave Search API",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.BRAVE,
            legacyEngineId = SearchEngineId.BRAVE,
            baseUrl = "https://api.search.brave.com",
            searchUrlTemplate = "https://api.search.brave.com/res/v1/web/search?q={query}&count={limit}",
            httpMethod = SearchHttpMethod.GET,
            queryParamName = "q",
            customHeadersJson = """{"Accept":"application/json"}""",
            authType = SearchAuthType.API_KEY_HEADER,
            authHeaderName = "X-Subscription-Token",
            requiresApiKey = true,
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "web.results",
            titleField = "title",
            urlField = "url",
            snippetField = "description",
            publishedDateField = "age",
            isEnabled = true,
            isDefault = false,
            priority = 40,
        ),
        // Keyless Built-in Engines (Ready out-of-the-box)
        SearchEngineConfig(
            id = ENGINE_DUCKDUCKGO_HTML,
            name = "DuckDuckGo HTML",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.DUCKDUCKGO_HTML,
            legacyEngineId = SearchEngineId.DUCKDUCKGO,
            baseUrl = "https://html.duckduckgo.com",
            searchUrlTemplate = "https://html.duckduckgo.com/html/?q={query}",
            httpMethod = SearchHttpMethod.GET,
            queryParamName = "q",
            customHeadersJson = """{"Accept":"text/html,application/xhtml+xml"}""",
            authType = SearchAuthType.NONE,
            requiresApiKey = false,
            responseFormat = SearchResponseFormat.HTML,
            resultsHtmlSelector = "div.result",
            titleField = "a.result__a",
            urlField = "a.result__a@href",
            snippetField = "a.result__snippet",
            isEnabled = true,
            isDefault = false,
            priority = 50,
        ),
        SearchEngineConfig(
            id = ENGINE_SEARXNG,
            name = "SearXNG",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.SEARXNG,
            baseUrl = "https://searx.be",
            searchUrlTemplate = "https://searx.be/search?q={query}&format=json",
            httpMethod = SearchHttpMethod.GET,
            queryParamName = "q",
            customHeadersJson = """{"Accept":"application/json"}""",
            authType = SearchAuthType.NONE,
            requiresApiKey = false,
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "results",
            titleField = "title",
            urlField = "url",
            snippetField = "content",
            publishedDateField = "publishedDate",
            isEnabled = true,
            isDefault = false,
            priority = 60,
        ),
        SearchEngineConfig(
            id = ENGINE_WIKIPEDIA,
            name = "Wikipedia",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.WIKIPEDIA,
            baseUrl = "https://en.wikipedia.org",
            searchUrlTemplate = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch={query}&format=json",
            httpMethod = SearchHttpMethod.GET,
            queryParamName = "srsearch",
            customHeadersJson = """{"Accept":"application/json"}""",
            authType = SearchAuthType.NONE,
            requiresApiKey = false,
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "query.search",
            titleField = "title",
            urlField = "title",
            snippetField = "snippet",
            publishedDateField = "timestamp",
            isEnabled = true,
            isDefault = false,
            priority = 70,
        ),
        SearchEngineConfig(
            id = ENGINE_GOOGLE_HTML,
            name = "Google HTML",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.GOOGLE_HTML,
            baseUrl = "https://www.google.com",
            searchUrlTemplate = "https://www.google.com/search?q={query}&hl={language}",
            httpMethod = SearchHttpMethod.GET,
            queryParamName = "q",
            customHeadersJson = """{"Accept":"text/html,application/xhtml+xml"}""",
            authType = SearchAuthType.NONE,
            requiresApiKey = false,
            responseFormat = SearchResponseFormat.HTML,
            resultsHtmlSelector = "div.g",
            titleField = "h3",
            urlField = "a@href",
            snippetField = "div.VwiC3b",
            isEnabled = true,
            isDefault = false,
            priority = 80,
        ),
        SearchEngineConfig(
            id = ENGINE_BING_HTML,
            name = "Bing HTML",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.BING_HTML,
            legacyEngineId = SearchEngineId.BING,
            baseUrl = "https://www.bing.com",
            searchUrlTemplate = "https://www.bing.com/search?q={query}&setlang={language}",
            httpMethod = SearchHttpMethod.GET,
            queryParamName = "q",
            customHeadersJson = """{"Accept":"text/html,application/xhtml+xml"}""",
            authType = SearchAuthType.NONE,
            requiresApiKey = false,
            responseFormat = SearchResponseFormat.HTML,
            resultsHtmlSelector = "li.b_algo",
            titleField = "h2 a",
            urlField = "h2 a@href",
            snippetField = "div.b_caption p",
            isEnabled = true,
            isDefault = false,
            priority = 90,
        ),
        // Additional optional API-based engines preserved from existing integration
        SearchEngineConfig(
            id = ENGINE_GOOGLE_CSE,
            name = "Google Custom Search",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.GOOGLE_CSE,
            legacyEngineId = SearchEngineId.GOOGLE_CSE,
            baseUrl = "https://www.googleapis.com",
            searchUrlTemplate = "https://www.googleapis.com/customsearch/v1?q={query}&num={limit}",
            httpMethod = SearchHttpMethod.GET,
            queryParamName = "q",
            authType = SearchAuthType.QUERY_PARAM,
            authQueryParamName = "key",
            requiresApiKey = true,
            requiresSecondaryId = true,
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "items",
            titleField = "title",
            urlField = "link",
            snippetField = "snippet",
            isEnabled = true,
            isDefault = false,
            priority = 100,
        ),
        SearchEngineConfig(
            id = ENGINE_SERPAPI,
            name = "SerpAPI",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.SERPAPI,
            legacyEngineId = SearchEngineId.SERPAPI,
            baseUrl = "https://serpapi.com",
            searchUrlTemplate = "https://serpapi.com/search.json?engine=google&q={query}&num={limit}&api_key={api_key}",
            httpMethod = SearchHttpMethod.GET,
            queryParamName = "q",
            authType = SearchAuthType.QUERY_PARAM,
            authQueryParamName = "api_key",
            requiresApiKey = true,
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "organic_results",
            titleField = "title",
            urlField = "link",
            snippetField = "snippet",
            publishedDateField = "date",
            isEnabled = true,
            isDefault = false,
            priority = 110,
        ),
        SearchEngineConfig(
            id = ENGINE_PERPLEXITY,
            name = "Perplexity Search",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.PERPLEXITY,
            legacyEngineId = SearchEngineId.PERPLEXITY,
            baseUrl = "https://api.perplexity.ai",
            searchUrlTemplate = "https://api.perplexity.ai/chat/completions",
            httpMethod = SearchHttpMethod.POST,
            queryParamName = "query",
            authType = SearchAuthType.BEARER_TOKEN,
            authHeaderName = "Authorization",
            requiresApiKey = true,
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "search_results",
            titleField = "title",
            urlField = "url",
            snippetField = "snippet",
            publishedDateField = "date",
            isEnabled = true,
            isDefault = false,
            priority = 120,
        ),
        SearchEngineConfig(
            id = ENGINE_PROVIDER_NATIVE,
            name = "AI Provider Web Search",
            isBuiltIn = true,
            adapterKind = SearchAdapterKind.PROVIDER_NATIVE,
            legacyEngineId = SearchEngineId.PROVIDER_NATIVE,
            baseUrl = "",
            searchUrlTemplate = "",
            requiresApiKey = false,
            isEnabled = true,
            isDefault = false,
            priority = 130,
        ),
    )

    fun mapLegacyIdToBuiltInEngineId(legacyId: SearchEngineId): String? = when (legacyId) {
        SearchEngineId.TAVILY -> ENGINE_TAVILY
        SearchEngineId.SERPER -> ENGINE_SERPER
        SearchEngineId.EXA -> ENGINE_EXA
        SearchEngineId.BRAVE -> ENGINE_BRAVE
        SearchEngineId.DUCKDUCKGO -> ENGINE_DUCKDUCKGO_HTML
        SearchEngineId.GOOGLE_CSE -> ENGINE_GOOGLE_CSE
        SearchEngineId.BING -> ENGINE_BING_HTML
        SearchEngineId.SERPAPI -> ENGINE_SERPAPI
        SearchEngineId.PERPLEXITY -> ENGINE_PERPLEXITY
        SearchEngineId.PROVIDER_NATIVE -> ENGINE_PROVIDER_NATIVE
        SearchEngineId.AUTOMATIC, SearchEngineId.CUSTOM -> null
    }
}
