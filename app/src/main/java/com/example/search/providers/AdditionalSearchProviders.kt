package com.example.search.providers

import com.example.core.security.UrlValidator
import com.example.domain.model.SearchCitation
import com.example.domain.model.SearchEngineId
import com.example.providers.interfaces.HttpClientProvider
import com.example.search.SearchProviderInterface
import com.example.search.SearchQueryRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/**
 * Official Google Programmable Search Engine (Custom Search JSON API).
 */
class GoogleCustomSearchProvider(
    private val httpClient: OkHttpClient = HttpClientProvider.clientWithTimeout(20),
) : SearchProviderInterface {
    override val engineId = SearchEngineId.GOOGLE_CSE
    override val displayName = SearchEngineId.GOOGLE_CSE.displayName

    override suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = request.apiKey?.trim().orEmpty()
            val cx = request.secondaryId?.trim().orEmpty()
            require(key.isNotBlank() && cx.isNotBlank()) {
                "Google Custom Search requires both an API key and a Search Engine ID (cx)."
            }
            val encodedQ = URLEncoder.encode(request.query.trim(), "UTF-8")
            val encodedKey = URLEncoder.encode(key, "UTF-8")
            val encodedCx = URLEncoder.encode(cx, "UTF-8")
            val num = request.maxResults.coerceIn(1, 10)
            val url = "https://www.googleapis.com/customsearch/v1?key=$encodedKey&cx=$encodedCx&q=$encodedQ&num=$num"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("Google CSE HTTP ${resp.code}: ${raw.take(200)}")
                parseResponse(raw)
            }
        }
    }

    fun parseResponse(rawJson: String): List<SearchCitation> {
        val items = JSONObject(rawJson).optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                val obj = items.getJSONObject(i)
                val url = obj.optString("link")
                if (url.isBlank()) continue
                add(
                    SearchCitation(
                        title = obj.optString("title").ifBlank { url },
                        url = url,
                        snippet = obj.optString("snippet"),
                        engineName = displayName,
                    )
                )
            }
        }
    }
}

class SerperSearchProvider(
    private val httpClient: OkHttpClient = HttpClientProvider.clientWithTimeout(20),
) : SearchProviderInterface {
    override val engineId = SearchEngineId.SERPER
    override val displayName = SearchEngineId.SERPER.displayName

    override suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = request.apiKey?.trim().orEmpty()
            require(key.isNotBlank()) { "Serper API key is not configured." }
            val body = JSONObject().apply {
                put("q", request.query.trim())
                put("num", request.maxResults.coerceIn(1, 10))
            }
            val req = Request.Builder()
                .url("https://google.serper.dev/search")
                .header("X-API-KEY", key)
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("Serper HTTP ${resp.code}: ${raw.take(200)}")
                parseResponse(raw)
            }
        }
    }

    fun parseResponse(rawJson: String): List<SearchCitation> {
        val organic = JSONObject(rawJson).optJSONArray("organic") ?: return emptyList()
        return buildList {
            for (i in 0 until organic.length()) {
                val obj = organic.getJSONObject(i)
                val url = obj.optString("link")
                if (url.isBlank()) continue
                add(
                    SearchCitation(
                        title = obj.optString("title").ifBlank { url },
                        url = url,
                        snippet = obj.optString("snippet"),
                        publishedDate = obj.optString("date").takeIf { it.isNotBlank() },
                        engineName = displayName,
                    )
                )
            }
        }
    }
}

class SerpApiSearchProvider(
    private val httpClient: OkHttpClient = HttpClientProvider.clientWithTimeout(25),
) : SearchProviderInterface {
    override val engineId = SearchEngineId.SERPAPI
    override val displayName = SearchEngineId.SERPAPI.displayName

    override suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = request.apiKey?.trim().orEmpty()
            require(key.isNotBlank()) { "SerpAPI key is not configured." }
            val encodedQ = URLEncoder.encode(request.query.trim(), "UTF-8")
            val encodedKey = URLEncoder.encode(key, "UTF-8")
            val url = "https://serpapi.com/search.json?engine=google&q=$encodedQ&num=${request.maxResults.coerceIn(1, 10)}&api_key=$encodedKey"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("SerpAPI HTTP ${resp.code}: ${raw.take(200)}")
                parseResponse(raw)
            }
        }
    }

    fun parseResponse(rawJson: String): List<SearchCitation> {
        val organic = JSONObject(rawJson).optJSONArray("organic_results") ?: return emptyList()
        return buildList {
            for (i in 0 until organic.length()) {
                val obj = organic.getJSONObject(i)
                val url = obj.optString("link")
                if (url.isBlank()) continue
                add(
                    SearchCitation(
                        title = obj.optString("title").ifBlank { url },
                        url = url,
                        snippet = obj.optString("snippet"),
                        publishedDate = obj.optString("date").takeIf { it.isNotBlank() },
                        engineName = displayName,
                    )
                )
            }
        }
    }
}

class PerplexitySearchProvider(
    private val httpClient: OkHttpClient = HttpClientProvider.clientWithTimeout(30),
) : SearchProviderInterface {
    override val engineId = SearchEngineId.PERPLEXITY
    override val displayName = SearchEngineId.PERPLEXITY.displayName

    override suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = request.apiKey?.trim().orEmpty()
            require(key.isNotBlank()) { "Perplexity API key is not configured." }
            val body = JSONObject().apply {
                put("model", "sonar")
                put("messages", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("content", request.query.trim())
                }))
                put("max_tokens", 700)
                put("temperature", 0.2)
                put("stream", false)
            }
            val req = Request.Builder()
                .url("https://api.perplexity.ai/chat/completions")
                .header("Authorization", "Bearer $key")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("Perplexity HTTP ${resp.code}: ${raw.take(200)}")
                parseResponse(raw, request.maxResults)
            }
        }
    }

    fun parseResponse(rawJson: String, maxResults: Int = 6): List<SearchCitation> {
        val root = JSONObject(rawJson)
        val summary = root.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content", "")
            .orEmpty()

        val citations = root.optJSONArray("citations") ?: JSONArray()
        val searchResults = root.optJSONArray("search_results")
        if (searchResults != null && searchResults.length() > 0) {
            return buildList {
                for (i in 0 until minOf(searchResults.length(), maxResults)) {
                    val item = searchResults.getJSONObject(i)
                    val url = item.optString("url")
                    if (url.isBlank()) continue
                    add(
                        SearchCitation(
                            title = item.optString("title").ifBlank { url },
                            url = url,
                            snippet = item.optString("snippet").ifBlank { summary.take(280) },
                            publishedDate = item.optString("date").takeIf { it.isNotBlank() },
                            engineName = displayName,
                        )
                    )
                }
            }
        }

        return buildList {
            for (i in 0 until minOf(citations.length(), maxResults)) {
                val url = citations.optString(i)
                if (url.isBlank()) continue
                add(
                    SearchCitation(
                        title = url.substringAfter("://").substringBefore('/'),
                        url = url,
                        snippet = if (i == 0) summary.take(350) else "",
                        engineName = displayName,
                    )
                )
            }
        }
    }
}

/**
 * Supports user-provided custom HTTPS search endpoints (e.g. SearXNG JSON / self-hosted search gateway).
 */
class CustomSearchProvider(
    private val httpClient: OkHttpClient = HttpClientProvider.clientWithTimeout(20),
) : SearchProviderInterface {
    override val engineId = SearchEngineId.CUSTOM
    override val displayName = SearchEngineId.CUSTOM.displayName

    override suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = request.customEndpointUrl?.trim().orEmpty()
            require(UrlValidator.isValidEndpointUrl(baseUrl)) {
                "Custom search endpoint must be a valid HTTPS (or local) URL."
            }
            val encodedQ = URLEncoder.encode(request.query.trim(), "UTF-8")
            val sep = if (baseUrl.contains('?')) "&" else "?"
            val url = "${baseUrl}${sep}q=$encodedQ&format=json"
            val reqBuilder = Request.Builder().url(url).header("Accept", "application/json").get()
            if (!request.apiKey.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer ${request.apiKey.trim()}")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("Custom search HTTP ${resp.code}: ${raw.take(200)}")
                parseResponse(raw, request.maxResults)
            }
        }
    }

    fun parseResponse(rawJson: String, maxResults: Int = 5): List<SearchCitation> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("results")
            ?: root.optJSONArray("items")
            ?: root.optJSONArray("webPages")
            ?: return emptyList()
        return buildList {
            for (i in 0 until minOf(arr.length(), maxResults)) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").ifBlank { obj.optString("link") }
                if (url.isBlank()) continue
                add(
                    SearchCitation(
                        title = obj.optString("title").ifBlank { obj.optString("name").ifBlank { url } },
                        url = url,
                        snippet = obj.optString("content").ifBlank { obj.optString("snippet").ifBlank { obj.optString("description") } },
                        publishedDate = obj.optString("publishedDate").takeIf { it.isNotBlank() },
                        engineName = displayName,
                    )
                )
            }
        }
    }
}
