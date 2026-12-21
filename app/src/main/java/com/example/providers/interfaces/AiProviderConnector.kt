package com.example.providers.interfaces

import com.example.core.security.UrlValidator
import com.example.domain.model.AgentToolDefinition
import com.example.domain.model.AiModelInfo
import com.example.domain.model.ChatMessage
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ReasoningConfiguration
import com.example.domain.model.StreamEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ChatRequest(
    val provider: ProviderConfig,
    val modelId: String,
    val apiKey: String?,
    val messages: List<ChatMessage>,
    val systemPrompt: String,
    val tools: List<AgentToolDefinition> = emptyList(),
    val maxTokens: Int = provider.maxOutputTokens,
    val temperature: Float = provider.temperature,
    val reasoningConfig: ReasoningConfiguration = ReasoningConfiguration(),
    val enableNativeWebSearch: Boolean = false,
)

data class TestConnectionResult(
    val success: Boolean,
    val message: String,
    val latencyMs: Long,
    val discoveredModelCount: Int = 0,
)

interface AiProviderConnector {
    fun streamChat(request: ChatRequest): Flow<StreamEvent>
    suspend fun fetchModels(provider: ProviderConfig, apiKey: String?): List<AiModelInfo>
    suspend fun testConnection(provider: ProviderConfig, apiKey: String?): TestConnectionResult
}

object HttpClientProvider {
    val sharedClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    fun clientWithTimeout(timeoutSeconds: Int): OkHttpClient {
        val clamped = timeoutSeconds.coerceIn(10, 300).toLong()
        return sharedClient.newBuilder()
            .connectTimeout(minOf(clamped, 30L), TimeUnit.SECONDS)
            .readTimeout(clamped, TimeUnit.SECONDS)
            .writeTimeout(minOf(clamped, 60L), TimeUnit.SECONDS)
            .build()
    }
}

object SseStreamExecutor {
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    fun streamPost(
        client: OkHttpClient,
        url: String,
        headers: Map<String, String>,
        bodyJson: JSONObject,
        onEvent: (eventName: String?, data: String) -> List<StreamEvent>,
        onCompletedWithoutDone: () -> List<StreamEvent> = { listOf(StreamEvent.Completed) },
    ): Flow<StreamEvent> = callbackFlow {
        if (!UrlValidator.isValidProviderUrl(url)) {
            trySend(StreamEvent.Error("Invalid provider endpoint URL (must use http:// or https://): $url"))
            close()
            return@callbackFlow
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")

        headers.forEach { (k, v) -> reqBuilder.header(k, v) }

        val call = client.newCall(reqBuilder.build())
        val worker = Thread {
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string().orEmpty().take(500)
                        val msg = extractErrorMessage(errBody, response.code, response.message)
                        val isQuota = response.code == 402 || msg.contains("quota", ignoreCase = true) || msg.contains("insufficient_quota", ignoreCase = true)
                        trySend(
                            StreamEvent.Error(
                                message = msg,
                                httpCode = response.code,
                                isRateLimit = response.code == 429,
                                isQuota = isQuota,
                            )
                        )
                        close()
                        return@use
                    }

                    val source = response.body?.source()
                    if (source == null) {
                        trySend(StreamEvent.Error("Empty response body from provider"))
                        close()
                        return@use
                    }

                    var currentEvent: String? = null
                    val dataBuffer = StringBuilder()
                    var completedSent = false

                    while (!source.exhausted()) {
                        if (call.isCanceled()) break
                        val line = source.readUtf8Line() ?: break
                        when {
                            line.startsWith("event:") -> {
                                currentEvent = line.removePrefix("event:").trim()
                            }
                            line.startsWith("data:") -> {
                                if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                                dataBuffer.append(line.removePrefix("data:").trim())
                            }
                            line.isBlank() -> {
                                if (dataBuffer.isNotEmpty()) {
                                    val events = onEvent(currentEvent, dataBuffer.toString())
                                    events.forEach { ev ->
                                        if (ev is StreamEvent.Completed) completedSent = true
                                        trySend(ev)
                                    }
                                    dataBuffer.clear()
                                    currentEvent = null
                                }
                            }
                        }
                    }

                    if (dataBuffer.isNotEmpty()) {
                        val events = onEvent(currentEvent, dataBuffer.toString())
                        events.forEach { ev ->
                            if (ev is StreamEvent.Completed) completedSent = true
                            trySend(ev)
                        }
                    }

                    if (!completedSent && !call.isCanceled()) {
                        onCompletedWithoutDone().forEach { trySend(it) }
                    }
                    close()
                }
            } catch (e: IOException) {
                if (!call.isCanceled()) {
                    trySend(StreamEvent.Error("Network error: ${e.message ?: "Connection interrupted"}"))
                }
                close()
            } catch (e: Exception) {
                if (!call.isCanceled()) {
                    trySend(StreamEvent.Error("Stream parse error: ${e.message ?: "Unknown error"}"))
                }
                close()
            }
        }
        worker.isDaemon = true
        worker.start()

        awaitClose {
            call.cancel()
        }
    }

    suspend fun getJson(
        client: OkHttpClient,
        url: String,
        headers: Map<String, String>,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!UrlValidator.isValidProviderUrl(url)) {
            return@withContext Result.failure(
                IllegalArgumentException("Invalid provider endpoint URL (must use http:// or https://): $url")
            )
        }
        val reqBuilder = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    Result.failure(IOException(extractErrorMessage(bodyStr, resp.code, resp.message)))
                } else {
                    Result.success(bodyStr)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun extractErrorMessage(body: String, code: Int, fallbackMessage: String): String {
        val parsed = runCatching {
            val json = JSONObject(body)
            when {
                json.has("error") -> {
                    val err = json.get("error")
                    if (err is JSONObject) err.optString("message", err.toString()) else err.toString()
                }
                json.has("message") -> json.getString("message")
                else -> ""
            }
        }.getOrDefault("")
        val detail = parsed.ifBlank { body.take(220).ifBlank { fallbackMessage } }
        return "HTTP $code: $detail"
    }
}
