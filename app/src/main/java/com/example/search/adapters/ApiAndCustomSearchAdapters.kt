package com.example.search.adapters

import com.example.domain.model.NormalizedSearchResult
import com.example.domain.model.SearchAdapterKind
import com.example.domain.model.SearchEngineConfig
import com.example.domain.model.SearchHttpMethod
import com.example.domain.model.SearchResponseFormat
import com.example.search.parser.HtmlDomParser
import com.example.search.parser.JsonPathExtractor
import com.example.search.providers.BingSearchProvider
import com.example.search.providers.BraveSearchProvider
import com.example.search.providers.DuckDuckGoSearchProvider
import com.example.search.providers.ExaSearchProvider
import com.example.search.providers.GoogleCustomSearchProvider
import com.example.search.providers.PerplexitySearchProvider
import com.example.search.providers.SerpApiSearchProvider
import com.example.search.providers.SerperSearchProvider
import com.example.search.providers.TavilySearchProvider
import com.example.search.security.SearchErrorCategory
import com.example.search.security.SearchException
import com.example.search.security.SearchHttpTransport
import com.example.search.security.SearchUrlSecurityValidator
import com.example.search.security.UrlNormalizer
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

class TavilyEngineAdapter : SearchEngineAdapter {
    override suspend fun execute(context: SearchAdapterContext, transport: SearchHttpTransport): Result<AdapterExecutionResult> = runCatching {
        val key = context.apiKey?.trim().orEmpty()
        if (key.isEmpty()) throw SearchException(SearchErrorCategory.UNAUTHORIZED_401, 401, "Tavily API key is not configured.")
        val url = context.config.searchUrlTemplate.ifBlank { "https://api.tavily.com/search" }
        val body = JSONObject().apply {
            put("api_key", key)
            put("query", context.query.trim())
            put("search_depth", "basic")
            put("max_results", context.maxResults.coerceIn(1, 10))
            put("include_answer", false)
        }.toString()
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = "POST",
            headers = mapOf("Content-Type" to "application/json", "Accept" to "application/json"),
            requestBody = body,
            timeoutSeconds = context.timeoutSeconds,
            secretsToRedact = listOf(key),
        )
        AdapterExecutionResult(parseResponseBody(resp.body, context), resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> =
        TavilySearchProvider().parseResponse(body).take(context.maxResults).map { c ->
            NormalizedSearchResult(c.title, c.url, c.snippet, context.config.name, c.publishedDate, engineId = context.config.id)
        }
}

class SerperEngineAdapter : SearchEngineAdapter {
    override suspend fun execute(context: SearchAdapterContext, transport: SearchHttpTransport): Result<AdapterExecutionResult> = runCatching {
        val key = context.apiKey?.trim().orEmpty()
        if (key.isEmpty()) throw SearchException(SearchErrorCategory.UNAUTHORIZED_401, 401, "Serper API key is not configured.")
        val url = context.config.searchUrlTemplate.ifBlank { "https://google.serper.dev/search" }
        val body = JSONObject().apply {
            put("q", context.query.trim())
            put("num", context.maxResults.coerceIn(1, 10))
            if (context.language.isNotBlank()) put("hl", context.language)
        }.toString()
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = "POST",
            headers = mapOf("X-API-KEY" to key, "Content-Type" to "application/json", "Accept" to "application/json"),
            requestBody = body,
            timeoutSeconds = context.timeoutSeconds,
            secretsToRedact = listOf(key),
        )
        AdapterExecutionResult(parseResponseBody(resp.body, context), resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> =
        SerperSearchProvider().parseResponse(body).take(context.maxResults).map { c ->
            NormalizedSearchResult(c.title, c.url, c.snippet, context.config.name, c.publishedDate, engineId = context.config.id)
        }
}

class ExaEngineAdapter : SearchEngineAdapter {
    override suspend fun execute(context: SearchAdapterContext, transport: SearchHttpTransport): Result<AdapterExecutionResult> = runCatching {
        val key = context.apiKey?.trim().orEmpty()
        if (key.isEmpty()) throw SearchException(SearchErrorCategory.UNAUTHORIZED_401, 401, "Exa API key is not configured.")
        val url = context.config.searchUrlTemplate.ifBlank { "https://api.exa.ai/search" }
        val body = JSONObject().apply {
            put("query", context.query.trim())
            put("numResults", context.maxResults.coerceIn(1, 10))
            put("contents", JSONObject().apply {
                put("text", JSONObject().apply { put("maxCharacters", 600) })
            })
        }.toString()
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = "POST",
            headers = mapOf("x-api-key" to key, "Content-Type" to "application/json", "Accept" to "application/json"),
            requestBody = body,
            timeoutSeconds = context.timeoutSeconds,
            secretsToRedact = listOf(key),
        )
        AdapterExecutionResult(parseResponseBody(resp.body, context), resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> =
        ExaSearchProvider().parseResponse(body).take(context.maxResults).map { c ->
            NormalizedSearchResult(c.title, c.url, c.snippet, context.config.name, c.publishedDate, engineId = context.config.id)
        }
}

class BraveEngineAdapter : SearchEngineAdapter {
    override suspend fun execute(context: SearchAdapterContext, transport: SearchHttpTransport): Result<AdapterExecutionResult> = runCatching {
        val key = context.apiKey?.trim().orEmpty()
        if (key.isEmpty()) throw SearchException(SearchErrorCategory.UNAUTHORIZED_401, 401, "Brave Search API key is not configured.")
        val encoded = URLEncoder.encode(context.query.trim(), "UTF-8")
        val url = "https://api.search.brave.com/res/v1/web/search?q=$encoded&count=${context.maxResults.coerceIn(1, 10)}"
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = "GET",
            headers = mapOf("X-Subscription-Token" to key, "Accept" to "application/json"),
            timeoutSeconds = context.timeoutSeconds,
            secretsToRedact = listOf(key),
        )
        AdapterExecutionResult(parseResponseBody(resp.body, context), resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> =
        BraveSearchProvider().parseResponse(body).take(context.maxResults).map { c ->
            NormalizedSearchResult(c.title, c.url, c.snippet, context.config.name, c.publishedDate, engineId = context.config.id)
        }
}

class GoogleCseEngineAdapter : SearchEngineAdapter {
    override suspend fun execute(context: SearchAdapterContext, transport: SearchHttpTransport): Result<AdapterExecutionResult> = runCatching {
        val key = context.apiKey?.trim().orEmpty()
        val cx = context.secondaryId?.trim().orEmpty()
        if (key.isEmpty() || cx.isEmpty()) {
            throw SearchException(SearchErrorCategory.UNAUTHORIZED_401, 401, "Google Custom Search requires both an API key and Search Engine ID (cx).")
        }
        val url = "https://www.googleapis.com/customsearch/v1?key=${URLEncoder.encode(key, "UTF-8")}&cx=${URLEncoder.encode(cx, "UTF-8")}&q=${URLEncoder.encode(context.query.trim(), "UTF-8")}&num=${context.maxResults.coerceIn(1, 10)}"
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = "GET",
            headers = mapOf("Accept" to "application/json"),
            timeoutSeconds = context.timeoutSeconds,
            secretsToRedact = listOf(key, cx),
        )
        AdapterExecutionResult(parseResponseBody(resp.body, context), resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> =
        GoogleCustomSearchProvider().parseResponse(body).take(context.maxResults).map { c ->
            NormalizedSearchResult(c.title, c.url, c.snippet, context.config.name, c.publishedDate, engineId = context.config.id)
        }
}

class BingApiEngineAdapter : SearchEngineAdapter {
    override suspend fun execute(context: SearchAdapterContext, transport: SearchHttpTransport): Result<AdapterExecutionResult> = runCatching {
        val key = context.apiKey?.trim().orEmpty()
        if (key.isEmpty()) throw SearchException(SearchErrorCategory.UNAUTHORIZED_401, 401, "Bing API key is not configured.")
        val url = "https://api.bing.microsoft.com/v7.0/search?q=${URLEncoder.encode(context.query.trim(), "UTF-8")}&count=${context.maxResults.coerceIn(1, 10)}"
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = "GET",
            headers = mapOf("Ocp-Apim-Subscription-Key" to key, "Accept" to "application/json"),
            timeoutSeconds = context.timeoutSeconds,
            secretsToRedact = listOf(key),
        )
        AdapterExecutionResult(parseResponseBody(resp.body, context), resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> =
        BingSearchProvider().parseResponse(body).take(context.maxResults).map { c ->
            NormalizedSearchResult(c.title, c.url, c.snippet, context.config.name, c.publishedDate, engineId = context.config.id)
        }
}

class SerpApiEngineAdapter : SearchEngineAdapter {
    override suspend fun execute(context: SearchAdapterContext, transport: SearchHttpTransport): Result<AdapterExecutionResult> = runCatching {
        val key = context.apiKey?.trim().orEmpty()
        if (key.isEmpty()) throw SearchException(SearchErrorCategory.UNAUTHORIZED_401, 401, "SerpAPI key is not configured.")
        val url = "https://serpapi.com/search.json?engine=google&q=${URLEncoder.encode(context.query.trim(), "UTF-8")}&num=${context.maxResults.coerceIn(1, 10)}&api_key=${URLEncoder.encode(key, "UTF-8")}"
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = "GET",
            headers = mapOf("Accept" to "application/json"),
            timeoutSeconds = context.timeoutSeconds,
            secretsToRedact = listOf(key),
        )
        AdapterExecutionResult(parseResponseBody(resp.body, context), resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> =
        SerpApiSearchProvider().parseResponse(body).take(context.maxResults).map { c ->
            NormalizedSearchResult(c.title, c.url, c.snippet, context.config.name, c.publishedDate, engineId = context.config.id)
        }
}

class PerplexityEngineAdapter : SearchEngineAdapter {
    override suspend fun execute(context: SearchAdapterContext, transport: SearchHttpTransport): Result<AdapterExecutionResult> = runCatching {
        val key = context.apiKey?.trim().orEmpty()
        if (key.isEmpty()) throw SearchException(SearchErrorCategory.UNAUTHORIZED_401, 401, "Perplexity API key is not configured.")
        val body = JSONObject().apply {
            put("model", "sonar")
            put("messages", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("content", context.query.trim())
            }))
            put("max_tokens", 700)
            put("temperature", 0.2)
            put("stream", false)
        }.toString()
        val resp = transport.execute(
            engineName = context.config.name,
            url = "https://api.perplexity.ai/chat/completions",
            method = "POST",
            headers = mapOf("Authorization" to "Bearer $key", "Content-Type" to "application/json", "Accept" to "application/json"),
            requestBody = body,
            timeoutSeconds = context.timeoutSeconds,
            secretsToRedact = listOf(key),
        )
        AdapterExecutionResult(parseResponseBody(resp.body, context), resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> =
        PerplexitySearchProvider().parseResponse(body, context.maxResults).map { c ->
            NormalizedSearchResult(c.title, c.url, c.snippet, context.config.name, c.publishedDate, engineId = context.config.id)
        }
}

class DuckDuckGoInstantAdapter : SearchEngineAdapter {
    override suspend fun execute(context: SearchAdapterContext, transport: SearchHttpTransport): Result<AdapterExecutionResult> = runCatching {
        val url = "https://api.duckduckgo.com/?q=${URLEncoder.encode(context.query.trim(), "UTF-8")}&format=json&no_html=1&skip_disambig=1"
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = "GET",
            headers = mapOf("Accept" to "application/json"),
            timeoutSeconds = context.timeoutSeconds,
        )
        AdapterExecutionResult(parseResponseBody(resp.body, context), resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> =
        DuckDuckGoSearchProvider().parseResponse(body, context.maxResults).map { c ->
            NormalizedSearchResult(c.title, c.url, c.snippet, context.config.name, c.publishedDate, engineId = context.config.id)
        }
}

/**
 * Dynamic, no-code user-configurable Search Engine adapter.
 * Supports GET/POST, URL/Header/Body placeholders ({query}, {api_key}, {language}, {limit}),
 * Bearer/Header/Query/Basic authentication, nested dot-path JSON extraction, and CSS-selector HTML parsing.
 */
class ConfigurableCustomSearchAdapter : SearchEngineAdapter {
    override suspend fun execute(
        context: SearchAdapterContext,
        transport: SearchHttpTransport,
    ): Result<AdapterExecutionResult> = runCatching {
        val cfg = context.config
        if (cfg.requiresApiKey && context.apiKey.isNullOrBlank()) {
            throw SearchException(
                SearchErrorCategory.UNAUTHORIZED_401,
                httpCode = 401,
                message = "${cfg.name} requires an API key.",
            )
        }
        val templateUrl = cfg.searchUrlTemplate.ifBlank { cfg.baseUrl }.trim()
        if (templateUrl.isBlank()) {
            throw SearchException(
                SearchErrorCategory.BAD_REQUEST_400,
                message = "${cfg.name} Search URL is empty.",
            )
        }
        val finalUrl = if (cfg.httpMethod == SearchHttpMethod.GET) {
            SearchTemplateEngine.renderUrl(
                templateOrBase = templateUrl,
                queryParamName = cfg.queryParamName,
                query = context.query,
                apiKey = context.apiKey,
                language = context.language,
                maxResults = context.maxResults,
                authType = cfg.authType,
                authQueryParamName = cfg.authQueryParamName,
            )
        } else {
            // For POST, substitute placeholders in URL if present without forcibly appending query param
            templateUrl
                .replace("{query}", SearchTemplateEngine.urlEncode(context.query))
                .replace("{api_key}", SearchTemplateEngine.urlEncode(context.apiKey.orEmpty()))
                .replace("{language}", SearchTemplateEngine.urlEncode(context.language))
                .replace("{limit}", context.maxResults.toString())
        }

        val headers = SearchTemplateEngine.renderHeaders(
            headersJson = cfg.customHeadersJson,
            authType = cfg.authType,
            authHeaderName = cfg.authHeaderName,
            apiKey = context.apiKey,
            query = context.query,
            language = context.language,
            maxResults = context.maxResults,
        ).toMutableMap()

        headers.putIfAbsent(
            "Accept",
            if (cfg.responseFormat == SearchResponseFormat.HTML) "text/html,application/xhtml+xml" else "application/json",
        )
        headers.putIfAbsent("User-Agent", DEFAULT_API_UA)

        val requestBody = if (cfg.httpMethod == SearchHttpMethod.POST) {
            SearchTemplateEngine.renderJsonBody(
                template = cfg.requestBodyTemplate,
                queryParamName = cfg.queryParamName,
                query = context.query,
                apiKey = context.apiKey,
                language = context.language,
                maxResults = context.maxResults,
            )
        } else {
            null
        }

        val contentType = headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
            ?: "application/json; charset=utf-8"

        val resp = transport.execute(
            engineName = cfg.name,
            url = finalUrl,
            method = cfg.httpMethod.name,
            headers = headers,
            requestBody = requestBody,
            contentType = contentType,
            timeoutSeconds = context.timeoutSeconds,
            secretsToRedact = listOfNotNull(context.apiKey),
        )
        val results = parseResponseBody(resp.body, context)
        AdapterExecutionResult(results = results, httpCode = resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> {
        val cfg = context.config
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return emptyList()
        return when (cfg.responseFormat) {
            SearchResponseFormat.JSON -> parseJsonResponse(trimmed, cfg, context.maxResults)
            SearchResponseFormat.HTML -> parseHtmlResponse(trimmed, cfg, context.maxResults)
        }
    }

    private fun parseJsonResponse(rawJson: String, cfg: SearchEngineConfig, maxResults: Int): List<NormalizedSearchResult> {
        if (rawJson.startsWith("<")) {
            throw SearchException(
                SearchErrorCategory.UNSUPPORTED_FORMAT,
                message = "${cfg.name} expected JSON response but received HTML.",
            )
        }
        val parsedRoot: Any = try {
            if (rawJson.startsWith("[")) JSONArray(rawJson) else JSONObject(rawJson)
        } catch (e: Exception) {
            throw SearchException(
                SearchErrorCategory.INVALID_JSON,
                message = "${cfg.name} returned invalid JSON: ${e.message}",
                cause = e,
            )
        }

        val itemsArray: JSONArray? = when {
            parsedRoot is JSONArray -> parsedRoot
            parsedRoot is JSONObject -> {
                val configuredPath = cfg.resultsJsonPath.trim()
                if (configuredPath.isNotEmpty()) {
                    JsonPathExtractor.resolveArray(parsedRoot, configuredPath)
                } else {
                    JsonPathExtractor.resolveArray(parsedRoot, "results")
                        ?: JsonPathExtractor.resolveArray(parsedRoot, "items")
                        ?: JsonPathExtractor.resolveArray(parsedRoot, "data.items")
                        ?: JsonPathExtractor.resolveArray(parsedRoot, "data.results")
                        ?: JsonPathExtractor.resolveArray(parsedRoot, "organic")
                }
            }
            else -> null
        }

        if (itemsArray == null) return emptyList()

        val titleKey = cfg.titleField.ifBlank { "title" }
        val urlKey = cfg.urlField.ifBlank { "url" }
        val snippetKey = cfg.snippetField.ifBlank { "snippet" }
        val dateKey = cfg.publishedDateField.trim()
        val resolveBase = cfg.baseUrl.ifBlank { cfg.searchUrlTemplate }

        return buildList {
            for (i in 0 until minOf(itemsArray.length(), maxResults)) {
                val obj = itemsArray.optJSONObject(i) ?: continue
                val rawUrl = JsonPathExtractor.resolveString(obj, urlKey)
                    .ifBlank { JsonPathExtractor.resolveString(obj, "url") }
                    .ifBlank { JsonPathExtractor.resolveString(obj, "link") }
                val finalUrl = if (resolveBase.isNotBlank()) UrlNormalizer.resolveAgainstBase(resolveBase, rawUrl) else rawUrl
                if (finalUrl.isBlank() || !SearchUrlSecurityValidator.isSafeResultUrl(finalUrl)) continue

                val title = JsonPathExtractor.resolveString(obj, titleKey)
                    .ifBlank { JsonPathExtractor.resolveString(obj, "title") }
                    .ifBlank { JsonPathExtractor.resolveString(obj, "name") }
                    .ifBlank { finalUrl }

                val snippet = JsonPathExtractor.resolveString(obj, snippetKey)
                    .ifBlank { JsonPathExtractor.resolveString(obj, "content") }
                    .ifBlank { JsonPathExtractor.resolveString(obj, "description") }
                    .ifBlank { JsonPathExtractor.resolveString(obj, "snippet") }

                val date = if (dateKey.isNotEmpty()) {
                    JsonPathExtractor.resolveString(obj, dateKey).takeIf { it.isNotBlank() && it != "null" }
                } else null

                add(
                    NormalizedSearchResult(
                        title = title,
                        url = finalUrl,
                        snippet = snippet,
                        source = cfg.name,
                        publishedDate = date,
                        engineId = cfg.id,
                    )
                )
            }
        }
    }

    private fun parseHtmlResponse(rawHtml: String, cfg: SearchEngineConfig, maxResults: Int): List<NormalizedSearchResult> {
        val lower = rawHtml.lowercase(Locale.US)
        if (!lower.contains("<") || !lower.contains(">")) {
            throw SearchException(
                SearchErrorCategory.INVALID_HTML,
                message = "${cfg.name} expected HTML response but content does not look like HTML.",
            )
        }
        val selector = cfg.resultsHtmlSelector.trim()
        if (selector.isEmpty()) {
            throw SearchException(
                SearchErrorCategory.INVALID_HTML,
                message = "${cfg.name} has HTML format selected but Results HTML Selector is empty.",
            )
        }
        val doc = HtmlDomParser.parse(rawHtml)
        val items = doc.select(selector)
        val titleExpr = cfg.titleField.ifBlank { "a" }
        val urlExpr = cfg.urlField.ifBlank { "a@href" }
        val snippetExpr = cfg.snippetField.ifBlank { "p" }
        val dateExpr = cfg.publishedDateField.trim()
        val resolveBase = cfg.baseUrl.ifBlank { cfg.searchUrlTemplate }

        return buildList {
            for (node in items) {
                if (size >= maxResults) break
                val rawHref = HtmlDomParser.extractValue(node, urlExpr)
                val resolvedUrl = if (resolveBase.isNotBlank()) {
                    UrlNormalizer.resolveAgainstBase(resolveBase, rawHref)
                } else rawHref
                if (resolvedUrl.isBlank() || !SearchUrlSecurityValidator.isSafeResultUrl(resolvedUrl)) continue
                val title = HtmlDomParser.extractValue(node, titleExpr).ifBlank { resolvedUrl }
                val snippet = HtmlDomParser.extractValue(node, snippetExpr)
                val date = if (dateExpr.isNotEmpty()) HtmlDomParser.extractValue(node, dateExpr).takeIf { it.isNotBlank() } else null
                add(
                    NormalizedSearchResult(
                        title = title,
                        url = resolvedUrl,
                        snippet = snippet,
                        source = cfg.name,
                        publishedDate = date,
                        engineId = cfg.id,
                    )
                )
            }
        }
    }
}

object SearchAdapterFactory {
    fun adapterFor(config: SearchEngineConfig): SearchEngineAdapter = when (config.adapterKind) {
        SearchAdapterKind.DUCKDUCKGO_HTML -> DuckDuckGoHtmlAdapter()
        SearchAdapterKind.SEARXNG -> SearxngSearchAdapter()
        SearchAdapterKind.WIKIPEDIA -> WikipediaSearchAdapter()
        SearchAdapterKind.GOOGLE_HTML -> GoogleHtmlAdapter()
        SearchAdapterKind.BING_HTML -> BingHtmlAdapter()
        SearchAdapterKind.TAVILY -> TavilyEngineAdapter()
        SearchAdapterKind.SERPER -> SerperEngineAdapter()
        SearchAdapterKind.EXA -> ExaEngineAdapter()
        SearchAdapterKind.BRAVE -> BraveEngineAdapter()
        SearchAdapterKind.GOOGLE_CSE -> GoogleCseEngineAdapter()
        SearchAdapterKind.BING_API -> BingApiEngineAdapter()
        SearchAdapterKind.SERPAPI -> SerpApiEngineAdapter()
        SearchAdapterKind.PERPLEXITY -> PerplexityEngineAdapter()
        SearchAdapterKind.DUCKDUCKGO_INSTANT -> DuckDuckGoInstantAdapter()
        SearchAdapterKind.PROVIDER_NATIVE -> ConfigurableCustomSearchAdapter() // Handled natively before transport
        SearchAdapterKind.CONFIGURABLE_CUSTOM -> ConfigurableCustomSearchAdapter()
    }
}
