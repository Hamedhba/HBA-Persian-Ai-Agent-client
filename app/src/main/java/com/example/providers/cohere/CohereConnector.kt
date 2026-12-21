package com.example.providers.cohere

import com.example.core.security.UrlValidator
import com.example.domain.model.AiModelInfo
import com.example.domain.model.MessageRole
import com.example.domain.model.ModelCapabilities
import com.example.domain.model.ProviderConfig
import com.example.domain.model.StreamEvent
import com.example.domain.model.UsageMetrics
import com.example.providers.interfaces.AiProviderConnector
import com.example.providers.interfaces.ChatRequest
import com.example.providers.interfaces.HttpClientProvider
import com.example.providers.interfaces.SseStreamExecutor
import com.example.providers.interfaces.TestConnectionResult
import kotlinx.coroutines.flow.Flow
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject

/**
 * Connector for official Cohere v2 Chat API (https://api.cohere.com/v2/chat).
 */
class CohereConnector(
    private val httpClient: OkHttpClient = HttpClientProvider.sharedClient,
) : AiProviderConnector {

    override fun streamChat(request: ChatRequest): Flow<StreamEvent> {
        val baseUrl = UrlValidator.normalizeProviderBaseUrl(request.provider.baseUrl)
        val url = "$baseUrl/v2/chat"

        val headers = linkedMapOf(
            "Authorization" to "Bearer ${request.apiKey.orEmpty().trim()}",
        )
        headers.putAll(request.provider.parsedHeaders())

        val messagesArr = JSONArray()
        if (request.systemPrompt.isNotBlank()) {
            messagesArr.put(JSONObject().apply {
                put("role", "system")
                put("content", request.systemPrompt)
            })
        }
        request.messages.forEach { msg ->
            if (msg.role == MessageRole.SYSTEM) return@forEach
            val role = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user"
            val docsText = msg.attachments
                .filter { !it.extractedText.isNullOrBlank() }
                .joinToString("\n\n") { "[Attached file: ${it.name}]\n${it.extractedText}" }
            val text = if (docsText.isNotBlank()) "${msg.content}\n\n$docsText".trim() else msg.content
            messagesArr.put(JSONObject().apply {
                put("role", role)
                put("content", text)
            })
        }

        val body = JSONObject().apply {
            put("model", request.modelId)
            put("messages", messagesArr)
            put("stream", true)
            put("max_tokens", request.maxTokens)
            put("temperature", request.temperature.toDouble())
        }

        val client = if (httpClient === HttpClientProvider.sharedClient) {
            HttpClientProvider.clientWithTimeout(request.provider.timeoutSeconds)
        } else {
            httpClient
        }

        return SseStreamExecutor.streamPost(
            client = client,
            url = url,
            headers = headers,
            bodyJson = body,
            onEvent = { eventName, data ->
                val json = runCatching { JSONObject(data) }.getOrNull() ?: return@streamPost emptyList()
                val type = eventName ?: json.optString("type")
                val events = mutableListOf<StreamEvent>()

                when (type) {
                    "content-delta" -> {
                        val text = json.optJSONObject("delta")
                            ?.optJSONObject("message")
                            ?.optJSONObject("content")
                            ?.optString("text", "")
                            .orEmpty()
                        if (text.isNotEmpty()) events.add(StreamEvent.ContentDelta(text))
                    }
                    "message-end" -> {
                        val tokens = json.optJSONObject("delta")?.optJSONObject("usage")?.optJSONObject("tokens")
                        if (tokens != null) {
                            val input = tokens.optInt("input_tokens", -1).takeIf { it >= 0 }
                            val output = tokens.optInt("output_tokens", -1).takeIf { it >= 0 }
                            events.add(
                                StreamEvent.UsageUpdate(
                                    UsageMetrics(
                                        inputTokens = input,
                                        outputTokens = output,
                                        totalTokens = if (input != null && output != null) input + output else null,
                                    )
                                )
                            )
                        }
                        events.add(StreamEvent.Completed)
                    }
                }
                events
            }
        )
    }

    override suspend fun fetchModels(provider: ProviderConfig, apiKey: String?): List<AiModelInfo> {
        val baseUrl = UrlValidator.normalizeProviderBaseUrl(provider.baseUrl)
        val url = "$baseUrl/v1/models"
        val headers = linkedMapOf("Authorization" to "Bearer ${apiKey.orEmpty().trim()}")
        headers.putAll(provider.parsedHeaders())

        val client = if (httpClient === HttpClientProvider.sharedClient) {
            HttpClientProvider.clientWithTimeout(provider.timeoutSeconds)
        } else {
            httpClient
        }

        val raw = SseStreamExecutor.getJson(client, url, headers).getOrThrow()
        val root = JSONObject(raw)
        val arr = root.optJSONArray("models") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val name = obj.optString("name")
                if (name.isBlank()) continue
                add(
                    AiModelInfo(
                        id = name,
                        displayName = name,
                        providerId = provider.id,
                        providerName = provider.name,
                        contextWindow = obj.optInt("context_length", -1).takeIf { it > 0 },
                        capabilities = ModelCapabilities(tools = true),
                    )
                )
            }
        }
    }

    override suspend fun testConnection(provider: ProviderConfig, apiKey: String?): TestConnectionResult {
        val start = System.currentTimeMillis()
        return try {
            val models = fetchModels(provider, apiKey)
            TestConnectionResult(
                success = true,
                message = "Connected (${models.size} models)",
                latencyMs = System.currentTimeMillis() - start,
                discoveredModelCount = models.size,
            )
        } catch (e: Exception) {
            TestConnectionResult(
                success = false,
                message = e.message ?: "Connection failed",
                latencyMs = System.currentTimeMillis() - start,
            )
        }
    }
}
