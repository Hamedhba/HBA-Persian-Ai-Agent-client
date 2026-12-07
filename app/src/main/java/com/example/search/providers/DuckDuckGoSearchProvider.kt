package com.example.search.providers

import com.example.domain.model.SearchCitation
import com.example.domain.model.SearchEngineId
import com.example.providers.interfaces.HttpClientProvider
import com.example.search.SearchProviderInterface
import com.example.search.SearchQueryRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/**
 * Official DuckDuckGo Instant Answer JSON API (no HTML scraping, zero API key required).
 * Returns instant answers, abstracts, and related topic links where indexed by DDG Instant Answer.
 */
class DuckDuckGoSearchProvider(
    private val httpClient: OkHttpClient = HttpClientProvider.clientWithTimeout(15),
) : SearchProviderInterface {
    override val engineId = SearchEngineId.DUCKDUCKGO
    override val displayName = SearchEngineId.DUCKDUCKGO.displayName

    override suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>> = withContext(Dispatchers.IO) {
        runCatching {
            val query = request.query.trim()
            require(query.isNotBlank()) { "Search query cannot be empty." }
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("DuckDuckGo HTTP ${resp.code}: ${body.take(180)}")
                parseResponse(body, request.maxResults)
            }
        }
    }

    fun parseResponse(rawJson: String, maxResults: Int = 5): List<SearchCitation> {
        val json = JSONObject(rawJson)
        val out = mutableListOf<SearchCitation>()

        val abstractText = json.optString("AbstractText")
        val abstractUrl = json.optString("AbstractURL")
        val heading = json.optString("Heading")
        if (abstractUrl.isNotBlank() && abstractText.isNotBlank()) {
            out.add(
                SearchCitation(
                    title = heading.ifBlank { abstractUrl },
                    url = abstractUrl,
                    snippet = abstractText,
                    engineName = displayName,
                )
            )
        }

        val resultsArr = json.optJSONArray("Results") ?: JSONArray()
        for (i in 0 until resultsArr.length()) {
            val item = resultsArr.optJSONObject(i) ?: continue
            val link = item.optString("FirstURL")
            val text = item.optString("Text")
            if (link.isNotBlank() && text.isNotBlank()) {
                out.add(
                    SearchCitation(
                        title = text.take(80),
                        url = link,
                        snippet = text,
                        engineName = displayName,
                    )
                )
            }
        }

        val topics = json.optJSONArray("RelatedTopics") ?: JSONArray()
        collectTopicLinks(topics, out, maxResults)

        return out.distinctBy { it.url }.take(maxResults)
    }

    private fun collectTopicLinks(arr: JSONArray, out: MutableList<SearchCitation>, maxResults: Int) {
        for (i in 0 until arr.length()) {
            if (out.size >= maxResults) return
            val obj = arr.optJSONObject(i) ?: continue
            val nested = obj.optJSONArray("Topics")
            if (nested != null) {
                collectTopicLinks(nested, out, maxResults)
            } else {
                val url = obj.optString("FirstURL")
                val text = obj.optString("Text")
                if (url.isNotBlank() && text.isNotBlank()) {
                    out.add(
                        SearchCitation(
                            title = text.substringBefore(" - ").take(80).ifBlank { url },
                            url = url,
                            snippet = text,
                            engineName = displayName,
                        )
                    )
                }
            }
        }
    }
}
