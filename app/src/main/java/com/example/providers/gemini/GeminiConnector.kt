package com.example.providers.gemini

import com.example.core.security.UrlValidator
import com.example.domain.model.AiModelInfo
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
 * Connector for official Google Gemini REST API (https://generativelanguage.googleapis.com/v1beta).
 * Passes API key via x-goog-api-key header rather than query parameters to prevent URL logging leaks.
 */
class GeminiConnector(
    private val httpClient: OkHttpClient = HttpClientProvider.sharedClient,
) : AiProviderConnector {

    override fun streamChat(request: ChatRequest): Flow<StreamEvent> {
        val baseUrl = UrlValidator.normalizeProviderBaseUrl(request.provider.baseUrl)
        val cleanModel = request.modelId.removePrefix("models/")
        val url = "$baseUrl/models/$cleanModel:streamGenerateContent?alt=sse"

        val headers = linkedMapOf(
            "x-goog-api-key" to request.apiKey.orEmpty().trim(),
        )
        headers.putAll(request.provider.parsedHeaders())

        val body = buildGenerateContentPayload(request)
        val client = if (httpClient === HttpClientProvider.sharedClient) {
            HttpClientProvider.clientWithTimeout(request.provider.timeoutSeconds)
        } else {
            httpClient
        }

        val pendingCalls = mutableListOf<ToolCallPayload>()

        return SseStreamExecutor.streamPost(
            client = client,
            url = url,
            headers = headers,
            bodyJson = body,
            onEvent = { _, data ->
                val json = runCatching { JSONObject(data) }.getOrNull() ?: return@streamPost emptyList()
                val events = mutableListOf<StreamEvent>()

                val candidates = json.optJSONArray("candidates")
                if (candidates != null && candidates.length() > 0) {
                    val cand = candidates.getJSONObject(0)
                    val parts = cand.optJSONObject("content")?.optJSONArray("parts")
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val part = parts.getJSONObject(i)
                            if (part.optBoolean("thought", false)) {
                                val thoughtText = part.optString("text", "")
                                if (thoughtText.isNotEmpty()) events.add(StreamEvent.ReasoningDelta(thoughtText))
                            } else if (part.has("text")) {
                                val text = part.optString("text", "")
                                if (text.isNotEmpty()) events.add(StreamEvent.ContentDelta(text))
                            }
                            part.optJSONObject("functionCall")?.let { fc ->
                                val fnName = fc.optString("name")
                                val argsObj = fc.optJSONObject("args")?.toString() ?: "{}"
                                pendingCalls.add(
                                    ToolCallPayload(
                                        id = "gemini_${pendingCalls.size}_$fnName",
                                        name = fnName,
                                        argumentsJson = argsObj,
                                    )
                                )
                            }
                        }
                    }

                    // Extract Google Search grounding citations if returned
                    cand.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")?.let { chunks ->
                        val cits = buildList {
                            for (i in 0 until chunks.length()) {
                                val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                                val chunkUrl = web.optString("uri")
                                val title = web.optString("title").ifBlank { chunkUrl }
                                if (chunkUrl.isNotBlank()) {
                                    add(
                                        SearchCitation(
                                            title = title,
                                            url = chunkUrl,
                                            engineName = "Google Gemini Search",
                                        )
                                    )
                                }
                            }
                        }
                        if (cits.isNotEmpty()) {
                            events.add(StreamEvent.CitationsReceived(cits))
                        }
                    }
                }

                json.optJSONObject("usageMetadata")?.let { usage ->
                    val input = usage.optInt("promptTokenCount", -1).takeIf { it >= 0 }
                    val output = usage.optInt("candidatesTokenCount", -1).takeIf { it >= 0 }
                    val total = usage.optInt("totalTokenCount", -1).takeIf { it >= 0 }
                    events.add(
                        StreamEvent.UsageUpdate(
                            UsageMetrics(
                                inputTokens = input,
                                outputTokens = output,
                                totalTokens = total,
                            )
                        )
                    )
                }

                events
            },
            onCompletedWithoutDone = {
                val out = mutableListOf<StreamEvent>()
                if (pendingCalls.isNotEmpty()) {
                    out.add(StreamEvent.ToolCallsRequested(pendingCalls.toList()))
                }
                out.add(StreamEvent.Completed)
                out
            }
        )
    }

    override suspend fun fetchModels(provider: ProviderConfig, apiKey: String?): List<AiModelInfo> {
        val baseUrl = UrlValidator.normalizeProviderBaseUrl(provider.baseUrl)
        val url = "$baseUrl/models"
        val headers = linkedMapOf("x-goog-api-key" to apiKey.orEmpty().trim())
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
        val arr = root.optJSONArray("models") ?: JSONArray()
        val list = mutableListOf<AiModelInfo>()

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val methods = obj.optJSONArray("supportedGenerationMethods")?.let { m ->
                List(m.length()) { m.optString(it) }
            }.orEmpty()
            if (methods.isNotEmpty() && !methods.contains("generateContent")) continue

            val rawName = obj.optString("name")
            val id = rawName.removePrefix("models/")
            if (id.isBlank()) continue
            val displayName = obj.optString("displayName").ifBlank { id }
            val inputLimit = obj.optInt("inputTokenLimit", -1).takeIf { it > 0 }

            list.add(
                AiModelInfo(
                    id = id,
                    displayName = displayName,
                    providerId = provider.id,
                    providerName = provider.name,
                    contextWindow = inputLimit,
                    capabilities = ModelCapabilities(
                        vision = true,
                        tools = true,
                        reasoning = if (id.contains("2.5") || id.contains("thinking")) true else null,
                    ),
                )
            )
        }
        return list
    }

    private fun buildGenerateContentPayload(request: ChatRequest): JSONObject {
        val contentsArr = JSONArray()
        request.messages.forEach { msg ->
            if (msg.role == MessageRole.SYSTEM) return@forEach
            val role = if (msg.role == MessageRole.ASSISTANT) "model" else "user"
            val partsArr = JSONArray()

            val docsText = msg.attachments
                .filter { !it.extractedText.isNullOrBlank() }
                .joinToString("\n\n") { "[Attached file: ${it.name}]\n${it.extractedText}" }
            val combinedText = if (docsText.isNotBlank()) "${msg.content}\n\n$docsText".trim() else msg.content

            if (combinedText.isNotBlank()) {
                partsArr.put(JSONObject().apply { put("text", combinedText) })
            }

            msg.attachments.filter { !it.base64Data.isNullOrBlank() }.forEach { att ->
                partsArr.put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", att.mimeType)
                        put("data", att.base64Data)
                    })
                })
            }

            contentsArr.put(JSONObject().apply {
                put("role", role)
                put("parts", partsArr)
            })
        }

        val mLower = request.modelId.lowercase()
        val applyThinking = request.reasoningConfig.enabled &&
            (mLower.contains("2.5") || mLower.contains("gemini-3") || mLower.contains("thinking"))

        val genConfig = JSONObject().apply {
            put("temperature", request.temperature.toDouble())
            put("maxOutputTokens", request.maxTokens)
            if (applyThinking) {
                put("thinkingConfig", JSONObject().apply {
                    put("thinkingBudget", ReasoningCapabilityManager.geminiThinkingBudget(request.reasoningConfig.effort))
                    put("includeThoughts", true)
                })
            }
        }

        val payload = JSONObject().apply {
            put("contents", contentsArr)
            put("generationConfig", genConfig)
        }

        if (request.systemPrompt.isNotBlank()) {
            payload.put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().apply { put("text", request.systemPrompt) }))
            })
        }

        val toolsArr = JSONArray()
        if (request.enableNativeWebSearch) {
            toolsArr.put(JSONObject().apply {
                put("google_search", JSONObject())
            })
        }
        if (request.tools.isNotEmpty()) {
            val decls = JSONArray()
            request.tools.forEach { tool ->
                decls.put(JSONObject().apply {
                    put("name", tool.name)
                    put("description", tool.description)
                    put("parameters", JSONObject(tool.parametersJsonSchema))
                })
            }
            toolsArr.put(JSONObject().apply {
                put("functionDeclarations", decls)
            })
        }
        if (toolsArr.length() > 0) {
            payload.put("tools", toolsArr)
        }

        return payload
    }
}
