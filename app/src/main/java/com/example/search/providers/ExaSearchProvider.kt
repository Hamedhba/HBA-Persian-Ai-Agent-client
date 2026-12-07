package com.example.search.providers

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
import org.json.JSONObject
import java.io.IOException

class ExaSearchProvider(
    private val httpClient: OkHttpClient = HttpClientProvider.clientWithTimeout(25),
) : SearchProviderInterface {
    override val engineId = SearchEngineId.EXA
    override val displayName = SearchEngineId.EXA.displayName

    override suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = request.apiKey?.trim().orEmpty()
            require(key.isNotBlank()) { "Exa API key is not configured." }
            val body = JSONObject().apply {
                put("query", request.query.trim())
                put("numResults", request.maxResults.coerceIn(1, 10))
                put("contents", JSONObject().apply {
                    put("text", JSONObject().apply { put("maxCharacters", 1500) })
                })
            }
            val req = Request.Builder()
                .url("https://api.exa.ai/search")
                .header("x-api-key", key)
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("Exa HTTP ${resp.code}: ${raw.take(200)}")
                parseResponse(raw)
            }
        }
    }

    fun parseResponse(rawJson: String): List<SearchCitation> {
        val results = JSONObject(rawJson).optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val obj = results.getJSONObject(i)
                val url = obj.optString("url")
                if (url.isBlank()) continue
                val text = obj.optString("text")
                add(
                    SearchCitation(
                        title = obj.optString("title").ifBlank { url },
                        url = url,
                        snippet = text.take(400),
                        publishedDate = obj.optString("publishedDate").takeIf { it.isNotBlank() },
                        pageExtract = text.takeIf { it.isNotBlank() },
                        engineName = displayName,
                    )
                )
            }
        }
    }
}
