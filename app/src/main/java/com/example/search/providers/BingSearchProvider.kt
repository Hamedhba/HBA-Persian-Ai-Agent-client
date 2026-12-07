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

class BingSearchProvider(
    private val httpClient: OkHttpClient = HttpClientProvider.clientWithTimeout(20),
) : SearchProviderInterface {
    override val engineId = SearchEngineId.BING
    override val displayName = SearchEngineId.BING.displayName

    override suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = request.apiKey?.trim().orEmpty()
            require(key.isNotBlank()) { "Bing Search subscription key is not configured." }
            val encoded = URLEncoder.encode(request.query.trim(), "UTF-8")
            val url = "https://api.bing.microsoft.com/v7.0/search?q=$encoded&count=${request.maxResults.coerceIn(1, 10)}"
            val req = Request.Builder()
                .url(url)
                .header("Ocp-Apim-Subscription-Key", key)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("Bing HTTP ${resp.code}: ${body.take(200)}")
                parseResponse(body)
            }
        }
    }

    fun parseResponse(rawJson: String): List<SearchCitation> {
        val values = JSONObject(rawJson)
            .optJSONObject("webPages")
            ?.optJSONArray("value")
            ?: return emptyList()
        return buildList {
            for (i in 0 until values.length()) {
                val item = values.getJSONObject(i)
                val url = item.optString("url")
                if (url.isBlank()) continue
                add(
                    SearchCitation(
                        title = item.optString("name").ifBlank { url },
                        url = url,
                        snippet = item.optString("snippet"),
                        publishedDate = item.optString("dateLastCrawled").takeIf { it.isNotBlank() },
                        engineName = displayName,
                    )
                )
            }
        }
    }
}
