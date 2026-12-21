package com.example.providers.anthropic

import com.example.core.security.UrlValidator
import com.example.domain.model.AiModelInfo
import com.example.domain.model.AttachmentType
import com.example.domain.model.MessageRole
import com.example.domain.model.ModelCapabilities
import com.example.domain.model.ProviderConfig
import com.example.domain.model.SearchCitation
import com.example.domain.model.StreamEvent
import com.example.domain.model.ToolCallPayload
import com.example.domain.model.UsageMetrics
import com.example.providers.interfaces.AiProviderConnector
import com.example.providers.interfaces.ChatRequest
import com.example.providers.interfaces.HttpClientProvider
import com.example.providers.interfaces.SseStreamExecutor
import com.example.providers.interfaces.TestConnectionResult
import com.example.reasoning.ReasoningCapabilityManager
import kotlinx.coroutines.flow.Flow
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject

/**
 * Connector for official Anthropic Claude Messages API (https://api.anthropic.com/v1).
 */
class AnthropicConnector(
    private val httpClient: OkHttpClient = HttpClientProvider.sharedClient,
) : AiProviderConnector {

    override fun streamChat(request: ChatRequest): Flow<StreamEvent> {
        val baseUrl = UrlValidator.normalizeProviderBaseUrl(request.provider.baseUrl)
        val url = "$baseUrl/messages"

        val headers = linkedMapOf(
            "x-api-key" to request.apiKey.orEmpty().trim(),
            "anthropic-version" to ANTHROPIC_VERSION,
        )
        headers.putAll(request.provider.parsedHeaders())

        val body = buildMessagesPayload(request)
        val client = if (httpClient === HttpClientProvider.sharedClient) {
            HttpClientProvider.clientWithTimeout(request.provider.timeoutSeconds)
        } else {
            httpClient
        }

        var inputTokens: Int? = null
        var outputTokens: Int? = null
        val toolAccumulators = linkedMapOf<Int, ToolBlockAccumulator>()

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
                    "message_start" -> {
                        val usage = json.optJSONObject("message")?.optJSONObject("usage")
                        inputTokens = usage?.optInt("input_tokens", -1)?.takeIf { it >= 0 }
                    }
                    "content_block_start" -> {
                        val idx = json.optInt("index", 0)
                        val block = json.optJSONObject("content_block")
                        if (block?.optString("type") == "tool_use") {
                            toolAccumulators[idx] = ToolBlockAccumulator(
                                id = block.optString("id"),
                                name = block.optString("name"),
                            )
                        }
                    }
                    "content_block_delta" -> {
                        val idx = json.optInt("index", 0)
                        val delta = json.optJSONObject("delta")
                        when (delta?.optString("type")) {
                            "text_delta" -> {
                                val text = delta.optString("text", "")
                                if (text.isNotEmpty()) events.add(StreamEvent.ContentDelta(text))
                            }
                            "thinking_delta" -> {
                                val thinking = delta.optString("thinking", "")
                                if (thinking.isNotEmpty()) events.add(StreamEvent.ReasoningDelta(thinking))
                            }
                            "input_json_delta" -> {
                                val partial = delta.optString("partial_json", "")
                                toolAccumulators[idx]?.inputJson?.append(partial)
                            }
                        }
                    }
                    "message_delta" -> {
                        val usage = json.optJSONObject("usage")
                        outputTokens = usage?.optInt("output_tokens", -1)?.takeIf { it >= 0 }
                        if (inputTokens != null || outputTokens != null) {
                            events.add(
                                StreamEvent.UsageUpdate(
                                    UsageMetrics(
                                        inputTokens = inputTokens,
                                        outputTokens = outputTokens,
                                        totalTokens = (inputTokens ?: 0) + (outputTokens ?: 0),
                                    )
                                )
                            )
                        }
                    }
                    "message_stop" -> {
                        if (toolAccumulators.isNotEmpty()) {
                            events.add(
                                StreamEvent.ToolCallsRequested(
                                    toolAccumulators.values.map {
                                        ToolCallPayload(
                                            id = it.id.ifBlank { "tool_${it.name}" },
                                            name = it.name,
                                            argumentsJson = it.inputJson.toString().ifBlank { "{}" },
                                        )
                                    }
                                )
                            )
                        }
                        events.add(StreamEvent.Completed)
                    }
                    "error" -> {
                        val errMsg = json.optJSONObject("error")?.optString("message") ?: "Anthropic error"
                        events.add(StreamEvent.Error(errMsg))
                    }
                }
                events
            },
        )
    }

    override suspend fun fetchModels(provider: ProviderConfig, apiKey: String?): List<AiModelInfo> {
        val baseUrl = UrlValidator.normalizeProviderBaseUrl(provider.baseUrl)
        val url = "$baseUrl/models"
        val headers = linkedMapOf(
            "x-api-key" to apiKey.orEmpty().trim(),
            "anthropic-version" to ANTHROPIC_VERSION,
        )
        headers.putAll(provider.parsedHeaders())

        val client = if (httpClient === HttpClientProvider.sharedClient) {
            HttpClientProvider.clientWithTimeout(provider.timeoutSeconds)
        } else {
            httpClient
        }
        val body = SseStreamExecutor.getJson(client, url, headers).getOrThrow()
        return parseModelsResponse(body, provider)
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

    fun parseModelsResponse(rawJson: String, provider: ProviderConfig): List<AiModelInfo> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("data") ?: JSONArray()
        val list = mutableListOf<AiModelInfo>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val id = obj.optString("id")
            if (id.isBlank()) continue
            val displayName = obj.optString("display_name").ifBlank { id }
            val mLower = id.lowercase()
            val supportsThinking = mLower.contains("claude-3-7") || mLower.contains("claude-sonnet-4") ||
                mLower.contains("claude-opus-4") || mLower.contains("claude-haiku-4")
            list.add(
                AiModelInfo(
                    id = id,
                    displayName = displayName,
                    providerId = provider.id,
                    providerName = provider.name,
                    capabilities = ModelCapabilities(vision = true, tools = true, reasoning = supportsThinking),
                )
            )
        }
        return list
    }

    private fun buildMessagesPayload(request: ChatRequest): JSONObject {
        val messagesArr = JSONArray()
        request.messages.forEach { msg ->
            if (msg.role == MessageRole.SYSTEM) return@forEach
            val role = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user"
            val images = msg.attachments.filter { it.type == AttachmentType.IMAGE && !it.base64Data.isNullOrBlank() }
            val pdfDocs = msg.attachments.filter {
                it.type == AttachmentType.DOCUMENT &&
                    it.mimeType.contains("pdf", ignoreCase = true) &&
                    !it.base64Data.isNullOrBlank()
            }
            val docsText = msg.attachments
                .filter { !it.extractedText.isNullOrBlank() }
                .joinToString("\n\n") { "[Attached file: ${it.name}]\n${it.extractedText}" }
            val textBody = if (docsText.isNotBlank()) "${msg.content}\n\n$docsText".trim() else msg.content

            val contentBlocks = JSONArray()
            images.forEach { img ->
                contentBlocks.put(JSONObject().apply {
                    put("type", "image")
                    put("source", JSONObject().apply {
                        put("type", "base64")
                        put("media_type", img.mimeType)
                        put("data", img.base64Data)
                    })
                })
            }
            pdfDocs.forEach { pdf ->
                contentBlocks.put(JSONObject().apply {
                    put("type", "document")
                    put("source", JSONObject().apply {
                        put("type", "base64")
                        put("media_type", "application/pdf")
                        put("data", pdf.base64Data)
                    })
                })
            }
            contentBlocks.put(JSONObject().apply {
                put("type", "text")
                put("text", textBody.ifBlank { " " })
            })
            messagesArr.put(JSONObject().apply {
                put("role", role)
                put("content", contentBlocks)
            })
        }

        val mLower = request.modelId.lowercase()
        val applyThinking = request.reasoningConfig.enabled &&
            (mLower.contains("claude-3-7") || mLower.contains("claude-sonnet-4") || mLower.contains("claude-opus-4") || mLower.contains("claude-haiku-4"))

        val payload = JSONObject().apply {
            put("model", request.modelId)
            put("stream", true)
            put("messages", messagesArr)
            if (request.systemPrompt.isNotBlank()) {
                put("system", request.systemPrompt)
            }
            if (applyThinking) {
                val budget = ReasoningCapabilityManager.anthropicThinkingBudget(request.reasoningConfig.effort)
                val effectiveMaxTokens = maxOf(request.maxTokens, budget + 1024)
                put("max_tokens", effectiveMaxTokens)
                put("temperature", 1.0) // Required by Anthropic Extended Thinking API
                put("thinking", JSONObject().apply {
                    put("type", "enabled")
                    put("budget_tokens", budget)
                })
            } else {
                put("max_tokens", request.maxTokens)
                put("temperature", request.temperature.toDouble())
            }
        }

        val toolsArr = JSONArray()
        if (request.enableNativeWebSearch) {
            toolsArr.put(JSONObject().apply {
                put("type", "web_search_20250305")
                put("name", "web_search")
                put("max_uses", 5)
            })
        }
        if (request.tools.isNotEmpty()) {
            request.tools.forEach { tool ->
                toolsArr.put(JSONObject().apply {
                    put("name", tool.name)
                    put("description", tool.description)
                    put("input_schema", JSONObject(tool.parametersJsonSchema))
                })
            }
        }
        if (toolsArr.length() > 0) {
            payload.put("tools", toolsArr)
        }

        if (request.provider.extraParamsJson.isNotBlank()) {
            runCatching {
                val extra = JSONObject(request.provider.extraParamsJson)
                extra.keys().forEach { key -> payload.put(key, extra.get(key)) }
            }
        }
        return payload
    }

    private class ToolBlockAccumulator(
        val id: String,
        val name: String,
        val inputJson: StringBuilder = StringBuilder(),
    )

    companion object {
        const val ANTHROPIC_VERSION = "2023-06-01"
    }
}
