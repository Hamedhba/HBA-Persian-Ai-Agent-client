package com.example.search.adapters

import com.example.domain.model.NormalizedSearchResult
import com.example.domain.model.SearchAuthType
import com.example.search.parser.HtmlDomParser
import com.example.search.parser.decodeHtmlEntities
import com.example.search.providers.DuckDuckGoSearchProvider
import com.example.search.security.SearchErrorCategory
import com.example.search.security.SearchErrorClassifier
import com.example.search.security.SearchException
import com.example.search.security.SearchHttpTransport
import com.example.search.security.SearchUrlSecurityValidator
import com.example.search.security.UrlNormalizer
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * 1. DuckDuckGo HTML Search (no API key required).
 * Parses HTML results from https://html.duckduckgo.com/html/?q={query}
 * and cleanly falls back to Instant Answer JSON if HTML returns 0 results or bot check.
 */
class DuckDuckGoHtmlAdapter : SearchEngineAdapter {
    override suspend fun execute(
        context: SearchAdapterContext,
        transport: SearchHttpTransport,
    ): Result<AdapterExecutionResult> = runCatching {
        val url = SearchTemplateEngine.renderUrl(
            templateOrBase = context.config.searchUrlTemplate.ifBlank { "https://html.duckduckgo.com/html/?q={query}" },
            queryParamName = context.config.queryParamName.ifBlank { "q" },
            query = context.query,
            apiKey = null,
            language = context.language,
            maxResults = context.maxResults,
            authType = SearchAuthType.NONE,
            authQueryParamName = "",
        )
        val headers = mapOf(
            "User-Agent" to DEFAULT_BROWSER_UA,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "${context.language},en-US;q=0.9,en;q=0.8",
        )
        val htmlOutcome = runCatching {
            val resp = transport.execute(
                engineName = context.config.name,
                url = url,
                method = "GET",
                headers = headers,
                timeoutSeconds = context.timeoutSeconds,
            )
            val parsed = parseResponseBody(resp.body, context)
            AdapterExecutionResult(results = parsed, httpCode = resp.code)
        }

        val htmlRes = htmlOutcome.getOrNull()
        if (htmlRes != null && htmlRes.results.isNotEmpty()) {
            return@runCatching htmlRes
        }

        // Fallback to DuckDuckGo Instant Answer JSON API when HTML yields 0 or hits anti-bot challenge
        val iaUrl = "https://api.duckduckgo.com/?q=${URLEncoder.encode(context.query.trim(), "UTF-8")}&format=json&no_html=1&skip_disambig=1"
        val iaResp = runCatching {
            transport.execute(
                engineName = context.config.name,
                url = iaUrl,
                method = "GET",
                headers = mapOf("Accept" to "application/json"),
                timeoutSeconds = context.timeoutSeconds,
            )
        }.getOrNull()

        if (iaResp != null) {
            val iaResults = DuckDuckGoSearchProvider().parseResponse(iaResp.body, context.maxResults).map { c ->
                NormalizedSearchResult(
                    title = c.title,
                    url = c.url,
                    snippet = c.snippet,
                    source = context.config.name,
                    publishedDate = c.publishedDate,
                    engineId = context.config.id,
                )
            }
            if (iaResults.isNotEmpty()) {
                return@runCatching AdapterExecutionResult(results = iaResults, httpCode = iaResp.code)
            }
        }

        htmlOutcome.getOrThrow()
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> {
        val lower = body.lowercase(Locale.US)
        if (SearchErrorClassifier.containsCaptchaMarker(lower) && !lower.contains("result__a")) {
            throw SearchException(
                category = SearchErrorCategory.CAPTCHA_CHALLENGE,
                message = "${context.config.name} presented a bot verification challenge.",
            )
        }
        val doc = HtmlDomParser.parse(body)
        val itemSelector = context.config.resultsHtmlSelector.ifBlank { "div.result" }
        var nodes = doc.select(itemSelector)
        if (nodes.isEmpty()) {
            nodes = doc.select("div.web-result, div.results_links")
        }
        val out = mutableListOf<NormalizedSearchResult>()
        for (node in nodes) {
            if (out.size >= context.maxResults) break
            val titleExpr = context.config.titleField.ifBlank { "a.result__a" }
            val urlExpr = context.config.urlField.ifBlank { "a.result__a@href" }
            val snippetExpr = context.config.snippetField.ifBlank { "a.result__snippet" }

            val title = HtmlDomParser.extractValue(node, titleExpr).ifBlank {
                HtmlDomParser.extractValue(node, "h2 a")
            }
            val rawUrl = HtmlDomParser.extractValue(node, urlExpr).ifBlank {
                HtmlDomParser.extractValue(node, "a@href")
            }
            val cleanUrl = unwrapDuckDuckGoUrl(rawUrl)
            if (cleanUrl.isBlank() || !SearchUrlSecurityValidator.isSafeResultUrl(cleanUrl)) continue
            val snippet = HtmlDomParser.extractValue(node, snippetExpr).ifBlank {
                HtmlDomParser.extractValue(node, ".result__snippet")
            }
            out.add(
                NormalizedSearchResult(
                    title = title.ifBlank { cleanUrl },
                    url = cleanUrl,
                    snippet = snippet,
                    source = context.config.name,
                    engineId = context.config.id,
                )
            )
        }
        return out
    }

    companion object {
        fun unwrapDuckDuckGoUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ""
            val full = if (trimmed.startsWith("//")) "https:$trimmed" else if (trimmed.startsWith("/")) "https://duckduckgo.com$trimmed" else trimmed
            return try {
                val uri = URI(full)
                val query = uri.rawQuery.orEmpty()
                if (uri.path.contains("/l/") && query.contains("uddg=")) {
                    val param = query.split('&').firstOrNull { it.startsWith("uddg=") }
                    val encoded = param?.substringAfter("uddg=").orEmpty()
                    URLDecoder.decode(encoded, "UTF-8").ifBlank { full }
                } else {
                    full
                }
            } catch (_: Exception) {
                full
            }
        }
    }
}

/**
 * 2. SearXNG JSON Search (no API key required for public anonymous JSON instances; instance URL user-configurable).
 */
class SearxngSearchAdapter : SearchEngineAdapter {
    override suspend fun execute(
        context: SearchAdapterContext,
        transport: SearchHttpTransport,
    ): Result<AdapterExecutionResult> = runCatching {
        val url = SearchTemplateEngine.renderUrl(
            templateOrBase = context.config.searchUrlTemplate.ifBlank { "https://searx.be/search?q={query}&format=json" },
            queryParamName = context.config.queryParamName.ifBlank { "q" },
            query = context.query,
            apiKey = context.apiKey,
            language = context.language,
            maxResults = context.maxResults,
            authType = context.config.authType,
            authQueryParamName = context.config.authQueryParamName,
        )
        val headers = SearchTemplateEngine.renderHeaders(
            headersJson = context.config.customHeadersJson,
            authType = context.config.authType,
            authHeaderName = context.config.authHeaderName,
            apiKey = context.apiKey,
            query = context.query,
            language = context.language,
            maxResults = context.maxResults,
        ).toMutableMap().apply {
            putIfAbsent("Accept", "application/json")
            putIfAbsent("User-Agent", DEFAULT_API_UA)
        }
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = context.config.httpMethod.name,
            headers = headers,
            requestBody = if (context.config.httpMethod.name == "POST") {
                SearchTemplateEngine.renderJsonBody(
                    template = context.config.requestBodyTemplate,
                    queryParamName = context.config.queryParamName,
                    query = context.query,
                    apiKey = context.apiKey,
                    language = context.language,
                    maxResults = context.maxResults,
                )
            } else null,
            timeoutSeconds = context.timeoutSeconds,
            secretsToRedact = listOfNotNull(context.apiKey),
        )
        val parsed = parseResponseBody(resp.body, context)
        AdapterExecutionResult(results = parsed, httpCode = resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> {
        val trimmed = body.trim()
        if (trimmed.startsWith("<")) {
            if (SearchErrorClassifier.containsCaptchaMarker(trimmed.lowercase(Locale.US))) {
                throw SearchException(
                    SearchErrorCategory.CAPTCHA_CHALLENGE,
                    message = "${context.config.name} instance returned a bot/rate challenge instead of JSON.",
                )
            }
            throw SearchException(
                SearchErrorCategory.UNSUPPORTED_FORMAT,
                message = "${context.config.name} instance returned HTML instead of JSON (anonymous JSON may be disabled on this instance).",
            )
        }
        val root = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            throw SearchException(
                SearchErrorCategory.INVALID_JSON,
                message = "${context.config.name} returned invalid JSON: ${e.message}",
                cause = e,
            )
        }
        val arr = root.optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until minOf(arr.length(), context.maxResults)) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").ifBlank { obj.optString("link") }.trim()
                if (url.isBlank() || !SearchUrlSecurityValidator.isSafeResultUrl(url)) continue
                add(
                    NormalizedSearchResult(
                        title = obj.optString("title").ifBlank { url },
                        url = url,
                        snippet = obj.optString("content").ifBlank { obj.optString("snippet") },
                        source = context.config.name,
                        publishedDate = obj.optString("publishedDate").takeIf { it.isNotBlank() && it != "null" },
                        engineId = context.config.id,
                    )
                )
            }
        }
    }
}

/**
 * 3. Wikipedia MediaWiki Search API (no API key required).
 * Extracts article titles, cleaned descriptions/snippets, and canonical Wikipedia URLs.
 */
class WikipediaSearchAdapter : SearchEngineAdapter {
    override suspend fun execute(
        context: SearchAdapterContext,
        transport: SearchHttpTransport,
    ): Result<AdapterExecutionResult> = runCatching {
        val url = SearchTemplateEngine.renderUrl(
            templateOrBase = context.config.searchUrlTemplate.ifBlank {
                "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch={query}&format=json"
            },
            queryParamName = context.config.queryParamName.ifBlank { "srsearch" },
            query = context.query,
            apiKey = null,
            language = context.language,
            maxResults = context.maxResults,
            authType = SearchAuthType.NONE,
            authQueryParamName = "",
        )
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = "GET",
            headers = mapOf(
                "Accept" to "application/json",
                "User-Agent" to DEFAULT_API_UA,
            ),
            timeoutSeconds = context.timeoutSeconds,
        )
        val parsed = parseResponseBody(resp.body, context)
        AdapterExecutionResult(results = parsed, httpCode = resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> {
        val root = try {
            JSONObject(body)
        } catch (e: Exception) {
            throw SearchException(
                SearchErrorCategory.INVALID_JSON,
                message = "${context.config.name} returned invalid JSON: ${e.message}",
                cause = e,
            )
        }
        val queryObj = root.optJSONObject("query") ?: return emptyList()
        val arr = queryObj.optJSONArray("search") ?: return emptyList()
        val baseOrigin = resolveWikiOrigin(context)
        return buildList {
            for (i in 0 until minOf(arr.length(), context.maxResults)) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                if (title.isBlank()) continue
                val encodedSlug = URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20")
                val articleUrl = "$baseOrigin/wiki/$encodedSlug"
                val rawSnippet = obj.optString("snippet")
                val cleanSnippet = decodeHtmlEntities(rawSnippet.replace(Regex("<[^>]+>"), " "))
                    .replace(Regex("\\s+"), " ")
                    .trim()
                add(
                    NormalizedSearchResult(
                        title = title,
                        url = articleUrl,
                        snippet = cleanSnippet,
                        source = context.config.name,
                        publishedDate = obj.optString("timestamp").takeIf { it.isNotBlank() },
                        engineId = context.config.id,
                    )
                )
            }
        }
    }

    private fun resolveWikiOrigin(context: SearchAdapterContext): String {
        val raw = context.config.baseUrl.ifBlank { context.config.searchUrlTemplate }
        return try {
            val uri = URI(raw.replace("{language}", context.language))
            if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
                "${uri.scheme}://${uri.host}"
            } else {
                "https://en.wikipedia.org"
            }
        } catch (_: Exception) {
            "https://en.wikipedia.org"
        }
    }
}

/**
 * 4. Google HTML Search (no API key required where permitted).
 * Explicitly detects CAPTCHA, JS-only consent/challenge gates, and HTTP 429/403 restrictions.
 */
class GoogleHtmlAdapter : SearchEngineAdapter {
    override suspend fun execute(
        context: SearchAdapterContext,
        transport: SearchHttpTransport,
    ): Result<AdapterExecutionResult> = runCatching {
        val url = SearchTemplateEngine.renderUrl(
            templateOrBase = context.config.searchUrlTemplate.ifBlank {
                "https://www.google.com/search?q={query}&hl={language}"
            },
            queryParamName = context.config.queryParamName.ifBlank { "q" },
            query = context.query,
            apiKey = null,
            language = context.language,
            maxResults = context.maxResults,
            authType = SearchAuthType.NONE,
            authQueryParamName = "",
        )
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = "GET",
            headers = mapOf(
                "User-Agent" to DEFAULT_BROWSER_UA,
                "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                "Accept-Language" to "${context.language},en-US;q=0.9,en;q=0.8",
            ),
            timeoutSeconds = context.timeoutSeconds,
        )
        val parsed = parseResponseBody(resp.body, context)
        AdapterExecutionResult(results = parsed, httpCode = resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> {
        val lower = body.lowercase(Locale.US)
        if (SearchErrorClassifier.containsCaptchaMarker(lower)) {
            throw SearchException(
                SearchErrorCategory.CAPTCHA_CHALLENGE,
                message = "${context.config.name} blocked automated access with a CAPTCHA or unusual-traffic check.",
            )
        }
        if (lower.contains("enablejs") || (lower.contains("<title>google search</title>") && !lower.contains("<h3"))) {
            throw SearchException(
                SearchErrorCategory.FORBIDDEN_OR_BLOCKED_403,
                message = "${context.config.name} requires JavaScript/consent verification and did not return HTML results.",
            )
        }
        val doc = HtmlDomParser.parse(body)
        val nodes = doc.select(context.config.resultsHtmlSelector.ifBlank { "div.g" })
            .ifEmpty { doc.select("div.tF2Cxc, div.MjjYud, div.Gx5Zad") }
        val out = mutableListOf<NormalizedSearchResult>()
        for (node in nodes) {
            if (out.size >= context.maxResults) break
            val title = HtmlDomParser.extractValue(node, context.config.titleField.ifBlank { "h3" })
            val rawHref = HtmlDomParser.extractValue(node, context.config.urlField.ifBlank { "a@href" })
            val cleanUrl = unwrapGoogleUrl(rawHref)
            if (title.isBlank() || cleanUrl.isBlank() || !SearchUrlSecurityValidator.isSafeResultUrl(cleanUrl)) continue
            if (cleanUrl.contains("google.com/search") || cleanUrl.contains("accounts.google.com")) continue
            val snippet = HtmlDomParser.extractValue(node, context.config.snippetField.ifBlank { "div.VwiC3b" })
                .ifBlank { HtmlDomParser.extractValue(node, "span.aCOpRe, div.s") }
            out.add(
                NormalizedSearchResult(
                    title = title,
                    url = cleanUrl,
                    snippet = snippet,
                    source = context.config.name,
                    engineId = context.config.id,
                )
            )
        }
        return out
    }

    companion object {
        fun unwrapGoogleUrl(rawHref: String): String {
            val trimmed = rawHref.trim()
            if (trimmed.isEmpty()) return ""
            return try {
                val full = if (trimmed.startsWith("/")) "https://www.google.com$trimmed" else trimmed
                val uri = URI(full)
                if (uri.path == "/url" || uri.path.startsWith("/url?")) {
                    val qParam = uri.rawQuery.orEmpty().split('&')
                        .firstOrNull { it.startsWith("q=") || it.startsWith("url=") }
                    val decoded = qParam?.substringAfter('=')?.let { URLDecoder.decode(it, "UTF-8") }.orEmpty()
                    decoded.ifBlank { full }
                } else {
                    full
                }
            } catch (_: Exception) {
                trimmed
            }
        }
    }
}

/**
 * 5. Bing HTML Search (no API key required where permitted).
 * Explicitly handles rate limits, CAPTCHA, and access restrictions.
 */
class BingHtmlAdapter : SearchEngineAdapter {
    override suspend fun execute(
        context: SearchAdapterContext,
        transport: SearchHttpTransport,
    ): Result<AdapterExecutionResult> = runCatching {
        val url = SearchTemplateEngine.renderUrl(
            templateOrBase = context.config.searchUrlTemplate.ifBlank {
                "https://www.bing.com/search?q={query}&setlang={language}"
            },
            queryParamName = context.config.queryParamName.ifBlank { "q" },
            query = context.query,
            apiKey = null,
            language = context.language,
            maxResults = context.maxResults,
            authType = SearchAuthType.NONE,
            authQueryParamName = "",
        )
        val resp = transport.execute(
            engineName = context.config.name,
            url = url,
            method = "GET",
            headers = mapOf(
                "User-Agent" to DEFAULT_BROWSER_UA,
                "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                "Accept-Language" to "${context.language},en-US;q=0.9,en;q=0.8",
            ),
            timeoutSeconds = context.timeoutSeconds,
        )
        val parsed = parseResponseBody(resp.body, context)
        AdapterExecutionResult(results = parsed, httpCode = resp.code)
    }

    override fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult> {
        val lower = body.lowercase(Locale.US)
        if (SearchErrorClassifier.containsCaptchaMarker(lower) || lower.contains("too many requests") || lower.contains("solve the puzzle")) {
            throw SearchException(
                SearchErrorCategory.CAPTCHA_CHALLENGE,
                message = "${context.config.name} rate-limited or challenged the request.",
            )
        }
        val doc = HtmlDomParser.parse(body)
        val nodes = doc.select(context.config.resultsHtmlSelector.ifBlank { "li.b_algo" })
        val out = mutableListOf<NormalizedSearchResult>()
        for (node in nodes) {
            if (out.size >= context.maxResults) break
            val title = HtmlDomParser.extractValue(node, context.config.titleField.ifBlank { "h2 a" })
                .ifBlank { HtmlDomParser.extractValue(node, "h2") }
            val rawHref = HtmlDomParser.extractValue(node, context.config.urlField.ifBlank { "h2 a@href" })
                .ifBlank { HtmlDomParser.extractValue(node, "a@href") }
            val cleanUrl = UrlNormalizer.resolveAgainstBase("https://www.bing.com", rawHref)
            if (title.isBlank() || cleanUrl.isBlank() || !SearchUrlSecurityValidator.isSafeResultUrl(cleanUrl)) continue
            val snippet = HtmlDomParser.extractValue(node, context.config.snippetField.ifBlank { "div.b_caption p" })
                .ifBlank { HtmlDomParser.extractValue(node, "p") }
            out.add(
                NormalizedSearchResult(
                    title = title,
                    url = cleanUrl,
                    snippet = snippet,
                    source = context.config.name,
                    engineId = context.config.id,
                )
            )
        }
        return out
    }
}

internal const val DEFAULT_BROWSER_UA =
    "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
internal const val DEFAULT_API_UA = "HBA-Persian-AI-Agent/1.0 (+https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client)"
