package com.example.search.adapters

import com.example.domain.model.NormalizedSearchResult
import com.example.domain.model.SearchAuthType
import com.example.domain.model.SearchEngineConfig
import com.example.search.security.SearchErrorCategory
import com.example.search.security.SearchException
import com.example.search.security.SearchHttpTransport
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale

data class SearchAdapterContext(
    val config: SearchEngineConfig,
    val query: String,
    val apiKey: String? = null,
    val secondaryId: String? = null,
    val language: String = config.languageCode.ifBlank { "en" },
    val maxResults: Int = config.maxResults.coerceIn(1, 20),
    val timeoutSeconds: Int = config.timeoutSeconds.coerceIn(5, 60),
)

data class AdapterExecutionResult(
    val results: List<NormalizedSearchResult>,
    val httpCode: Int? = null,
    val rawCount: Int = results.size,
)

interface SearchEngineAdapter {
    suspend fun execute(context: SearchAdapterContext, transport: SearchHttpTransport): Result<AdapterExecutionResult>
    fun parseResponseBody(body: String, context: SearchAdapterContext): List<NormalizedSearchResult>
}

object SearchTemplateEngine {
    fun renderUrl(
        templateOrBase: String,
        queryParamName: String,
        query: String,
        apiKey: String?,
        language: String,
        maxResults: Int,
        authType: SearchAuthType,
        authQueryParamName: String,
    ): String {
        val raw = templateOrBase.trim()
        val encodedQuery = urlEncode(query)
        val encodedKey = urlEncode(apiKey.orEmpty())
        val encodedLang = urlEncode(language)
        val limitStr = maxResults.coerceIn(1, 50).toString()

        val hadQueryPlaceholder = raw.contains("{query}")
        val hadKeyPlaceholder = raw.contains("{api_key}")

        var url = raw
            .replace("{query}", encodedQuery)
            .replace("{api_key}", encodedKey)
            .replace("{language}", encodedLang)
            .replace("{limit}", limitStr)

        if (!hadQueryPlaceholder) {
            val qParam = queryParamName.trim().ifEmpty { "q" }
            val sep = if (url.contains('?')) "&" else "?"
            url = "$url$sep${urlEncode(qParam)}=$encodedQuery"
        }

        if (authType == SearchAuthType.QUERY_PARAM && !hadKeyPlaceholder && !apiKey.isNullOrBlank()) {
            val kParam = authQueryParamName.trim().ifEmpty { "api_key" }
            val sep = if (url.contains('?')) "&" else "?"
            url = "$url$sep${urlEncode(kParam)}=$encodedKey"
        }
        return url
    }

    fun renderJsonBody(
        template: String,
        queryParamName: String,
        query: String,
        apiKey: String?,
        language: String,
        maxResults: Int,
    ): String {
        val trimmed = template.trim()
        if (trimmed.isEmpty()) {
            val param = queryParamName.trim().ifEmpty { "q" }
            return JSONObject().apply {
                put(param, query)
            }.toString()
        }
        return trimmed
            .replace("{query}", jsonEscapeInner(query))
            .replace("{api_key}", jsonEscapeInner(apiKey.orEmpty()))
            .replace("{language}", jsonEscapeInner(language))
            .replace("{limit}", maxResults.coerceIn(1, 50).toString())
    }

    fun renderHeaders(
        headersJson: String,
        authType: SearchAuthType,
        authHeaderName: String,
        apiKey: String?,
        query: String,
        language: String,
        maxResults: Int,
    ): Map<String, String> {
        val map = linkedMapOf<String, String>()
        if (headersJson.isNotBlank() && headersJson.trim() != "{}") {
            val obj = try {
                JSONObject(headersJson)
            } catch (e: Exception) {
                throw SearchException(
                    category = SearchErrorCategory.BAD_REQUEST_400,
                    message = "Custom headers JSON is invalid: ${e.message}",
                    cause = e,
                )
            }
            obj.keys().forEach { key ->
                val rawVal = obj.optString(key)
                val rendered = rawVal
                    .replace("{query}", query)
                    .replace("{api_key}", apiKey.orEmpty())
                    .replace("{language}", language)
                    .replace("{limit}", maxResults.toString())
                if (key.isNotBlank() && rendered.isNotBlank()) {
                    map[key.trim()] = rendered
                }
            }
        }

        val cleanKey = apiKey?.trim().orEmpty()
        if (cleanKey.isNotEmpty()) {
            when (authType) {
                SearchAuthType.BEARER_TOKEN -> {
                    val hName = authHeaderName.trim().ifEmpty { "Authorization" }
                    if (!map.keys.any { it.equals(hName, ignoreCase = true) }) {
                        map[hName] = "Bearer $cleanKey"
                    }
                }
                SearchAuthType.API_KEY_HEADER -> {
                    val hName = authHeaderName.trim().ifEmpty { "X-API-KEY" }
                    if (!map.keys.any { it.equals(hName, ignoreCase = true) }) {
                        map[hName] = cleanKey
                    }
                }
                SearchAuthType.BASIC_AUTH -> {
                    val hName = authHeaderName.trim().ifEmpty { "Authorization" }
                    val token = if (cleanKey.contains(':')) {
                        Base64.getEncoder().encodeToString(cleanKey.toByteArray(Charsets.UTF_8))
                    } else {
                        Base64.getEncoder().encodeToString("$cleanKey:".toByteArray(Charsets.UTF_8))
                    }
                    if (!map.keys.any { it.equals(hName, ignoreCase = true) }) {
                        map[hName] = "Basic $token"
                    }
                }
                SearchAuthType.NONE, SearchAuthType.QUERY_PARAM -> Unit
            }
        }
        return map
    }

    fun urlEncode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun jsonEscapeInner(raw: String): String {
        // JSONObject.quote adds wrapping quotes; strip outer quotes to get escaped inner content
        val quoted = JSONObject.quote(raw)
        return if (quoted.length >= 2) quoted.substring(1, quoted.length - 1) else raw
    }
}
