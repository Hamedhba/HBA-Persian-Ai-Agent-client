package com.example.search

import com.example.core.security.UrlValidator
import com.example.domain.model.SearchCitation
import com.example.domain.model.SearchEngineId
import com.example.providers.interfaces.HttpClientProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class SearchQueryRequest(
    val query: String,
    val maxResults: Int = 5,
    val apiKey: String? = null,
    val secondaryId: String? = null,
    val customEndpointUrl: String? = null,
)

interface SearchProviderInterface {
    val engineId: SearchEngineId
    val displayName: String
    suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>>
}

object PageContentFetcher {
    private val fetchClient: OkHttpClient = HttpClientProvider.sharedClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun fetchReadableExcerpt(
        url: String,
        client: OkHttpClient = fetchClient,
        maxChars: Int = 2_400,
    ): String? = withContext(Dispatchers.IO) {
        if (!com.example.search.security.SearchUrlSecurityValidator.isSafeResultUrl(url)) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "HBA-Persian-AI/1.0 (+https://github.com/hba-persian-ai-chat)")
                .header("Accept", "text/html, text/plain, application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val contentType = resp.header("Content-Type").orEmpty()
                if (!contentType.contains("text", ignoreCase = true) &&
                    !contentType.contains("html", ignoreCase = true) &&
                    !contentType.contains("json", ignoreCase = true) &&
                    contentType.isNotBlank()
                ) {
                    return@use null
                }
                val raw = resp.body?.string().orEmpty().take(120_000)
                if (raw.isBlank()) return@use null
                stripHtmlToText(raw).take(maxChars).takeIf { it.length >= 40 }
            }
        }.getOrNull()
    }

    fun stripHtmlToText(html: String): String {
        val noScripts = html
            .replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<noscript[^>]*>.*?</noscript>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
        val noTags = noScripts.replace(Regex("<[^>]+>"), " ")
        val unescaped = noTags
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        return unescaped.replace(Regex("\\s+"), " ").trim()
    }
}
