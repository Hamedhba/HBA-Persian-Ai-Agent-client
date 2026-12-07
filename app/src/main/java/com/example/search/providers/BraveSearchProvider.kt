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
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

class BraveSearchProvider(
    private val httpClient: OkHttpClient = HttpClientProvider.clientWithTimeout(20),
) : SearchProviderInterface {
    override val engineId = SearchEngineId.BRAVE
    override val displayName = SearchEngineId.BRAVE.displayName

    override suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = request.apiKey?.trim().orEmpty()
            require(key.isNotBlank()) { "Brave Search API key is not configured." }
            val encoded = URLEncoder.encode(request.query.trim(), "UTF-8")
            val url = "https://api.search.brave.com/res/v1/web/search?q=$encoded&count=${request.maxResults.coerceIn(1, 10)}"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("X-Subscription-Token", key)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("Brave HTTP ${resp.code}: ${body.take(200)}")
                parseResponse(body)
            }
        }
    }

    fun parseResponse(rawJson: String): List<SearchCitation> {
        val results = JSONObject(rawJson)
            .optJSONObject("web")
            ?.optJSONArray("results")
            ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val item = results.getJSONObject(i)
                val url = item.optString("url")
                if (url.isBlank()) continue
                add(
                    SearchCitation(
                        title = item.optString("title").ifBlank { url },
                        url = url,
                        snippet = item.optString("description"),
                        publishedDate = item.optString("page_age").takeIf { it.isNotBlank() },
                        engineName = displayName,
                    )
                )
            }
        }
    }
}
