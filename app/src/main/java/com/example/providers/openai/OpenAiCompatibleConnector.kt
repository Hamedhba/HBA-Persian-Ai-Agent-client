package com.example.providers.openai

import com.example.core.security.UrlValidator
import com.example.domain.model.AiModelInfo
import com.example.domain.model.AttachmentType
import com.example.domain.model.MessageRole
import com.example.domain.model.ModelCapabilities
import com.example.domain.model.ModelPricing
import com.example.domain.model.PricingSource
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
 * Connector for OpenAI Chat Completions API and compatible ecosystems:
 * OpenAI, DeepSeek, OpenRouter, 9Router, Groq, Mistral AI, xAI/Grok,
 * Together AI, Fireworks AI, Perplexity, Ollama, LM Studio, and custom OpenAI-compatible gateways.
 */
class OpenAiCompatibleConnector(
    private val httpClient: OkHttpClient = HttpClientProvider.sharedClient,
) : AiProviderConnector {

    override fun streamChat(request: ChatRequest): Flow<StreamEvent> {
        val baseUrl = UrlValidator.normalizeProviderBaseUrl(request.provider.baseUrl)
        val url = "$baseUrl/chat/completions"

        val headers = linkedMapOf<String, String>()
        if (!request.apiKey.isNullOrBlank()) {
            headers["Authorization"] = "Bearer ${request.apiKey.trim()}"
        }
        if (request.provider.id == "openrouter" || baseUrl.contains("openrouter.ai")) {
            headers["HTTP-Referer"] = "https://github.com/hba-persian-ai-chat"
            headers["X-Title"] = "HBA Persian AI Chat"
        }
        headers.putAll(request.provider.parsedHeaders())

        val body = buildChatCompletionsPayload(request)
        val client = if (httpClient === HttpClientProvider.sharedClient) {
            HttpClientProvider.clientWithTimeout(request.provider.timeoutSeconds)
        } else {
            httpClient
        }

        val pendingToolCalls = linkedMapOf<Int, MutableToolCallAccumulator>()
        var finishReasonTools = false

        return SseStreamExecutor.streamPost(
            client = client,
            url = url,
            headers = headers,
            bodyJson = body,
            onEvent = { _, data ->
                if (data == "[DONE]") {
                    val out = mutableListOf<StreamEvent>()
                    if (pendingToolCalls.isNotEmpty() && finishReasonTools) {
                        out.add(
                            StreamEvent.ToolCallsRequested(
                                pendingToolCalls.values.map {
                                    ToolCallPayload(
                                        id = it.id.ifBlank { "call_${it.index}" },
                                        name = it.name,
                                        argumentsJson = it.arguments.toString().ifBlank { "{}" },
                                    )
                                }
                            )
                        )
                    }
                    out.add(StreamEvent.Completed)
                    return@streamPost out
                }

                val events = mutableListOf<StreamEvent>()
                val json = runCatching { JSONObject(data) }.getOrNull() ?: return@streamPost emptyList()

                if (json.has("error")) {
                    val errObj = json.optJSONObject("error")
                    val errMsg = errObj?.optString("message") ?: json.optString("error")
                    events.add(StreamEvent.Error(errMsg.ifBlank { "Provider stream error" }))
                    return@streamPost events
                }

                // Usage object (OpenAI stream_options / OpenRouter / DeepSeek)
                json.optJSONObject("usage")?.let { usageObj ->
                    val input = usageObj.optInt("prompt_tokens", -1).takeIf { it >= 0 }
                    val output = usageObj.optInt("completion_tokens", -1).takeIf { it >= 0 }
                    val total = usageObj.optInt("total_tokens", -1).takeIf { it >= 0 }
                    val providerCost = if (usageObj.has("cost")) usageObj.optDouble("cost") else null
                    events.add(
                        StreamEvent.UsageUpdate(
                            UsageMetrics(
                                inputTokens = input,
                                outputTokens = output,
                                totalTokens = total ?: if (input != null && output != null) input + output else null,
                                costUsd = providerCost?.takeIf { !it.isNaN() },
                                pricingSource = if (providerCost != null && !providerCost.isNaN()) PricingSource.PROVIDER_API else PricingSource.UNAVAILABLE,
                            )
                        )
                    )
                }

                // Perplexity native citations array if present
                json.optJSONArray("citations")?.let { citArr ->
                    val parsedCitations = buildList {
                        for (i in 0 until citArr.length()) {
                            val url = citArr.optString(i)
                            if (url.isNotBlank()) {
                                add(
                                    SearchCitation(
                                        title = url.substringAfter("://").substringBefore('/'),
                                        url = url,
                                        engineName = request.provider.name,
                                    )
                                )
                            }
                        }
                    }
                    if (parsedCitations.isNotEmpty()) {
                        events.add(StreamEvent.CitationsReceived(parsedCitations))
                    }
                }

                val choices = json.optJSONArray("choices") ?: return@streamPost events
                if (choices.length() > 0) {
                    val choice = choices.getJSONObject(0)
                    val finishReason = choice.optString("finish_reason", "")
                    if (finishReason == "tool_calls") {
                        finishReasonTools = true
                    }
                    val delta = choice.optJSONObject("delta")
                    if (delta != null) {
                        val reasoning = delta.optString("reasoning_content", "")
                            .ifEmpty { delta.optString("reasoning", "") }
                        if (reasoning.isNotEmpty()) {
                            events.add(StreamEvent.ReasoningDelta(reasoning))
                        }
                        val content = delta.optString("content", "")
                        if (content.isNotEmpty()) {
                            events.add(StreamEvent.ContentDelta(content))
                        }
                        val toolCallsArr = delta.optJSONArray("tool_calls")
                        if (toolCallsArr != null) {
                            for (i in 0 until toolCallsArr.length()) {
                                val tc = toolCallsArr.getJSONObject(i)
                                val idx = tc.optInt("index", i)
                                val acc = pendingToolCalls.getOrPut(idx) { MutableToolCallAccumulator(idx) }
                                tc.optString("id").takeIf { it.isNotBlank() }?.let { acc.id = it }
                                val fn = tc.optJSONObject("function")
                                if (fn != null) {
                                    fn.optString("name").takeIf { it.isNotBlank() }?.let { acc.name = it }
                                    fn.optString("arguments").takeIf { it.isNotEmpty() }?.let { acc.arguments.append(it) }
                                }
                            }
                        }
                    }
                }
                events
            },
            onCompletedWithoutDone = {
                val out = mutableListOf<StreamEvent>()
                if (pendingToolCalls.isNotEmpty()) {
                    out.add(
                        StreamEvent.ToolCallsRequested(
                            pendingToolCalls.values.map {
                                ToolCallPayload(
                                    id = it.id.ifBlank { "call_${it.index}" },
                                    name = it.name,
                                    argumentsJson = it.arguments.toString().ifBlank { "{}" },
                                )
                            }
                        )
                    )
                }
                out.add(StreamEvent.Completed)
                out
            }
        )
    }

    override suspend fun fetchModels(provider: ProviderConfig, apiKey: String?): List<AiModelInfo> {
        val baseUrl = UrlValidator.normalizeProviderBaseUrl(provider.baseUrl)
        val url = "$baseUrl/models"
        val headers = linkedMapOf<String, String>()
        if (!apiKey.isNullOrBlank()) {
            headers["Authorization"] = "Bearer ${apiKey.trim()}"
        }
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
            val latency = System.currentTimeMillis() - start
            TestConnectionResult(
                success = true,
                message = "Connected (${models.size} models)",
                latencyMs = latency,
                discoveredModelCount = models.size,
            )
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            TestConnectionResult(
                success = false,
                message = e.message ?: "Connection failed",
                latencyMs = latency,
            )
        }
    }

    fun parseModelsResponse(rawJson: String, provider: ProviderConfig): List<AiModelInfo> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
        val result = mutableListOf<AiModelInfo>()

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val id = obj.optString("id").ifBlank { obj.optString("name") }
            if (id.isBlank()) continue
            val displayName = obj.optString("name").ifBlank { id }
            val contextWindow = obj.optInt("context_length", -1).takeIf { it > 0 }
                ?: obj.optInt("context_window", -1).takeIf { it > 0 }

            // Parse OpenRouter pricing when provided by the API
            val pricingObj = obj.optJSONObject("pricing")
            val promptPerToken = pricingObj?.optString("prompt")?.toDoubleOrNull()
            val completionPerToken = pricingObj?.optString("completion")?.toDoubleOrNull()
            val pricing = if (promptPerToken != null && completionPerToken != null && (promptPerToken >= 0.0 && completionPerToken >= 0.0)) {
                ModelPricing(
                    inputPerMillionUsd = promptPerToken * 1_000_000.0,
                    outputPerMillionUsd = completionPerToken * 1_000_000.0,
                    source = PricingSource.PROVIDER_API,
                )
            } else {
                ModelPricing()
            }

            // Parse OpenRouter / provider architecture & supported_parameters when explicitly present
            val arch = obj.optJSONObject("architecture")
            val inputModalities = arch?.optJSONArray("input_modalities")?.let { modArr ->
                List(modArr.length()) { modArr.optString(it) }
            }.orEmpty()
            val supportedParams = obj.optJSONArray("supported_parameters")?.let { paramArr ->
                List(paramArr.length()) { paramArr.optString(it) }
            }.orEmpty()

            val visionCap = if (inputModalities.isNotEmpty()) inputModalities.contains("image") else null
            val audioCap = if (inputModalities.isNotEmpty()) inputModalities.contains("audio") else null
            val toolsCap = if (supportedParams.isNotEmpty()) supportedParams.contains("tools") else null
            val reasoningCap = if (supportedParams.isNotEmpty()) supportedParams.contains("reasoning") || supportedParams.contains("include_reasoning") else null

            result.add(
                AiModelInfo(
                    id = id,
                    displayName = displayName,
                    providerId = provider.id,
                    providerName = provider.name,
                    contextWindow = contextWindow,
                    pricing = pricing,
                    capabilities = ModelCapabilities(
                        vision = visionCap,
                        tools = toolsCap,
                        reasoning = reasoningCap,
                        audio = audioCap,
                    ),
                )
            )
        }
        return result.sortedBy { it.id }
    }

    private fun buildChatCompletionsPayload(request: ChatRequest): JSONObject {
        val messagesJson = JSONArray()
        if (request.systemPrompt.isNotBlank()) {
            messagesJson.put(JSONObject().apply {
                put("role", "system")
                put("content", request.systemPrompt)
            })
        }

        request.messages.forEach { msg ->
            if (msg.role == MessageRole.SYSTEM) return@forEach
            val roleStr = when (msg.role) {
                MessageRole.USER -> "user"
                MessageRole.ASSISTANT -> "assistant"
                MessageRole.TOOL -> "tool"
                MessageRole.SYSTEM -> "system"
            }
            val images = msg.attachments.filter { it.type == AttachmentType.IMAGE && !it.base64Data.isNullOrBlank() }
            val docsText = msg.attachments
                .filter { !it.extractedText.isNullOrBlank() }
                .joinToString("\n\n") { "[Attached file: ${it.name}]\n${it.extractedText}" }

            val combinedText = if (docsText.isNotBlank()) {
                "${msg.content}\n\n$docsText".trim()
            } else {
                msg.content
            }

            if (images.isNotEmpty() && msg.role == MessageRole.USER) {
                val contentArr = JSONArray()
                contentArr.put(JSONObject().apply {
                    put("type", "text")
                    put("text", combinedText)
                })
                images.forEach { img ->
                    contentArr.put(JSONObject().apply {
                        put("type", "image_url")
                        put("image_url", JSONObject().apply {
                            put("url", "data:${img.mimeType};base64,${img.base64Data}")
                        })
                    })
                }
                messagesJson.put(JSONObject().apply {
                    put("role", roleStr)
                    put("content", contentArr)
                })
            } else {
                messagesJson.put(JSONObject().apply {
                    put("role", roleStr)
                    put("content", combinedText)
                })
            }
        }

        val isOpenAiReasoning = ReasoningCapabilityManager.isOpenAiReasoningModelId(request.modelId)
        val payload = JSONObject().apply {
            put("model", request.modelId)
            put("messages", messagesJson)
            put("stream", true)
            if (isOpenAiReasoning && request.provider.id == "openai") {
                put("max_completion_tokens", request.maxTokens)
            } else {
                put("max_tokens", request.maxTokens)
                put("temperature", request.temperature.toDouble())
            }
        }

        if (request.reasoningConfig.enabled) {
            val m = request.modelId.lowercase()
            when {
                isOpenAiReasoning || m.contains("grok-3-mini") || m.contains("grok-4") || request.provider.id == "openrouter" -> {
                    payload.put("reasoning_effort", request.reasoningConfig.effort.apiValue)
                }
            }
        }

        if (request.enableNativeWebSearch && request.provider.id == "openai" && request.modelId.contains("search-preview", ignoreCase = true)) {
            payload.put("web_search_options", JSONObject())
        }

        if (request.provider.id in setOf("openai", "openrouter", "deepseek", "groq", "together", "fireworks")) {
            payload.put("stream_options", JSONObject().apply {
                put("include_usage", true)
            })
        }

        if (request.tools.isNotEmpty()) {
            val toolsArr = JSONArray()
            request.tools.forEach { tool ->
                toolsArr.put(JSONObject().apply {
                    put("type", "function")
                    put("function", JSONObject().apply {
                        put("name", tool.name)
                        put("description", tool.description)
                        put("parameters", JSONObject(tool.parametersJsonSchema))
                    })
                })
            }
            payload.put("tools", toolsArr)
            payload.put("tool_choice", "auto")
        }

        if (request.provider.extraParamsJson.isNotBlank()) {
            runCatching {
                val extra = JSONObject(request.provider.extraParamsJson)
                extra.keys().forEach { key ->
                    payload.put(key, extra.get(key))
                }
            }
        }

        return payload
    }

    private class MutableToolCallAccumulator(val index: Int) {
        var id: String = ""
        var name: String = ""
        val arguments = StringBuilder()
    }
}
