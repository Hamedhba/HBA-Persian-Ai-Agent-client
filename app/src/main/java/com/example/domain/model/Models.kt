package com.example.domain.model

import com.example.localization.AppLanguage

enum class ApiProtocol(val displayName: String) {
    OPENAI_COMPATIBLE("OpenAI Compatible"),
    ANTHROPIC_MESSAGES("Anthropic Messages"),
    GOOGLE_GEMINI("Google Gemini"),
    COHERE_V2("Cohere v2"),
}

enum class ProviderHealthStatus {
    UNKNOWN,
    HEALTHY,
    DEGRADED,
    UNREACHABLE,
}

enum class RoutingStrategy {
    MANUAL,
    PRIORITY_FAILOVER,
    COST_AND_HEALTH_AWARE,
}

data class ProviderConfig(
    val id: String,
    val name: String,
    val baseUrl: String,
    val protocol: ApiProtocol,
    val defaultModel: String,
    val isBuiltIn: Boolean = false,
    val isEnabled: Boolean = true,
    val isDefault: Boolean = false,
    val requiresApiKey: Boolean = true,
    val priority: Int = 100,
    val timeoutSeconds: Int = 60,
    val maxOutputTokens: Int = 4096,
    val temperature: Float = 0.7f,
    val customHeadersRaw: String = "",
    val extraParamsJson: String = "",
    val healthStatus: ProviderHealthStatus = ProviderHealthStatus.UNKNOWN,
    val lastError: String? = null,
) {
    fun parsedHeaders(): Map<String, String> {
        if (customHeadersRaw.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        customHeadersRaw.lines().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim()
                val value = line.substring(idx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    result[key] = value
                }
            }
        }
        return result
    }
}

data class ModelCapabilities(
    val vision: Boolean? = null,
    val tools: Boolean? = null,
    val reasoning: Boolean? = null,
    val audio: Boolean? = null,
)

data class ModelPricing(
    val inputPerMillionUsd: Double? = null,
    val outputPerMillionUsd: Double? = null,
    val source: PricingSource = PricingSource.UNAVAILABLE,
)

enum class PricingSource {
    PROVIDER_API,
    ESTIMATED,
    UNAVAILABLE,
}

data class AiModelInfo(
    val id: String,
    val displayName: String,
    val providerId: String,
    val providerName: String,
    val contextWindow: Int? = null,
    val pricing: ModelPricing = ModelPricing(),
    val capabilities: ModelCapabilities = ModelCapabilities(),
    val isCustom: Boolean = false,
)

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM,
    TOOL,
}

enum class AttachmentType {
    IMAGE,
    DOCUMENT,
}

data class MessageAttachment(
    val id: String,
    val name: String,
    val mimeType: String,
    val type: AttachmentType,
    val base64Data: String? = null,
    val extractedText: String? = null,
    val localUri: String? = null,
    val sizeBytes: Long = 0L,
    val formatLabel: String = "",
    val extractionWarning: String? = null,
)

enum class SearchEngineId(
    val displayName: String,
    val requiresApiKey: Boolean,
    val requiresSecondaryId: Boolean = false,
) {
    AUTOMATIC("Automatic", requiresApiKey = false),
    TAVILY("Tavily", requiresApiKey = true),
    BRAVE("Brave Search", requiresApiKey = true),
    EXA("Exa", requiresApiKey = true),
    SERPER("Serper", requiresApiKey = true),
    GOOGLE_CSE("Google Custom Search", requiresApiKey = true, requiresSecondaryId = true),
    BING("Bing Search", requiresApiKey = true),
    SERPAPI("SerpAPI", requiresApiKey = true),
    PERPLEXITY("Perplexity Search", requiresApiKey = true),
    DUCKDUCKGO("DuckDuckGo", requiresApiKey = false),
    PROVIDER_NATIVE("AI Provider Web Search", requiresApiKey = false),
    CUSTOM("Custom Search API", requiresApiKey = false),
}

enum class SearchEngineAvailability {
    READY,
    REQUIRES_CREDENTIALS,
    UNAVAILABLE,
}

data class SearchEngineStatusInfo(
    val engineId: SearchEngineId,
    val availability: SearchEngineAvailability,
    val statusDetail: String,
    val hasKeyConfigured: Boolean = false,
    val hasSecondaryConfigured: Boolean = false,
)

data class SearchCitation(
    val title: String,
    val url: String,
    val snippet: String = "",
    val publishedDate: String? = null,
    val pageExtract: String? = null,
    val engineName: String = "",
)

data class WebSearchMetadata(
    val query: String,
    val requestedEngineId: String,
    val actualEngineId: String,
    val actualEngineName: String,
    val usedFallback: Boolean = false,
    val isProviderNative: Boolean = false,
    val errorMessage: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val selectionMode: SearchSelectionMode = SearchSelectionMode.AUTO,
    val enginesAttempted: List<String> = emptyList(),
    val enginesSucceeded: List<String> = emptyList(),
    val engineErrors: Map<String, String> = emptyMap(),
    val deduplicatedCount: Int = 0,
)

enum class ReasoningEffort(val apiValue: String) {
    STANDARD("medium"),
    HIGH("high"),
    MAXIMUM("high"),
}

enum class ReasoningSupportLevel {
    FULL_CONFIGURABLE,
    MODEL_FIXED,
    UNSUPPORTED,
    UNKNOWN,
}

data class ReasoningConfiguration(
    val enabled: Boolean = false,
    val effort: ReasoningEffort = ReasoningEffort.STANDARD,
)

data class ReasoningMetadata(
    val requested: Boolean = false,
    val effort: ReasoningEffort = ReasoningEffort.STANDARD,
    val applied: Boolean = false,
    val supportLevel: ReasoningSupportLevel = ReasoningSupportLevel.UNKNOWN,
    val exposesSummary: Boolean = false,
    val note: String? = null,
)

data class DeviceTimeContext(
    val localDate: String,
    val localTime: String,
    val timeZoneId: String,
    val utcOffset: String,
    val utcTimestampIso: String,
    val localeTag: String,
    val jalaliDate: String = "",
    val isDstActive: Boolean = false,
    val unavailableReason: String? = null,
)

data class UsageMetrics(
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val totalTokens: Int? = null,
    val costUsd: Double? = null,
    val pricingSource: PricingSource = PricingSource.UNAVAILABLE,
)

data class ToolExecutionRecord(
    val id: String,
    val toolName: String,
    val argumentsJson: String,
    val output: String,
    val status: ToolExecutionStatus,
    val durationMs: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
)

enum class ToolExecutionStatus {
    SUCCESS,
    FAILED,
    DENIED,
}

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val role: MessageRole,
    val content: String,
    val reasoningContent: String? = null,
    val providerId: String? = null,
    val providerName: String? = null,
    val modelId: String? = null,
    val attachments: List<MessageAttachment> = emptyList(),
    val toolRecords: List<ToolExecutionRecord> = emptyList(),
    val citations: List<SearchCitation> = emptyList(),
    val searchMetadata: WebSearchMetadata? = null,
    val timeContext: DeviceTimeContext? = null,
    val reasoningMetadata: ReasoningMetadata? = null,
    val usage: UsageMetrics? = null,
    val isError: Boolean = false,
    val isStreaming: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class Project(
    val id: String,
    val name: String,
    val description: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class Conversation(
    val id: String,
    val title: String,
    val projectId: String? = null,
    val isPinned: Boolean = false,
    val providerId: String? = null,
    val modelId: String? = null,
    val agentEnabled: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

enum class ToolPermissionMode {
    ASK_EVERY_TIME,
    ALLOW_AUTO,
    BLOCKED,
}

data class AgentToolDefinition(
    val name: String,
    val displayTitle: String,
    val description: String,
    val parametersJsonSchema: String,
    val requiresExplicitPermissionByDefault: Boolean = false,
    val isCustomWebhook: Boolean = false,
    val webhookUrl: String? = null,
)

data class AgentSettings(
    val systemPrompt: String = "You are HBA Persian AI, a precise, helpful bilingual assistant fluent in Persian (Farsi) and English. Respond in the user's language, keep technical terms, code, URLs, and commands intact, and use tools honestly only when needed.",
    val customInstructions: String = "",
    val maxIterations: Int = 5,
    val maxExecutionSeconds: Int = 45,
    val toolPermissions: Map<String, ToolPermissionMode> = emptyMap(),
)

data class AppSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val darkTheme: Boolean = false,
    val defaultProviderId: String = "openai",
    val defaultModelId: String = "gpt-4o-mini",
    val routingStrategy: RoutingStrategy = RoutingStrategy.MANUAL,
    val autoFailover: Boolean = true,
    val maxRetries: Int = 1,
    val markdownEnabled: Boolean = true,
    val maxContextMessages: Int = 20,
    val defaultMaxOutputTokens: Int = 4096,
    val defaultTemperature: Float = 0.7f,
    val networkTimeoutSeconds: Int = 60,
    val defaultSearchEngine: SearchEngineId = SearchEngineId.AUTOMATIC,
    val searchFallbackEnabled: Boolean = true,
    val fetchSearchPageContent: Boolean = true,
    val customSearchUrl: String = "",
    val searchSelectionMode: SearchSelectionMode = SearchSelectionMode.AUTO,
    val selectedSearchEngineIds: Set<String> = emptySet(),
    val searchTimeoutSeconds: Int = 18,
    val searchMaxRetries: Int = 1,
    val searchMaxResults: Int = 6,
    val searchLanguage: String = "en",
    val autoSelectReasoningModel: Boolean = false,
    val alwaysIncludeCurrentTime: Boolean = false,
    val reportEndpointUrl: String = "",
    val agentSettings: AgentSettings = AgentSettings(),
)

data class UsageRecord(
    val id: String,
    val providerId: String,
    val providerName: String,
    val modelId: String,
    val inputTokens: Int,
    val outputTokens: Int,
    val totalTokens: Int,
    val costUsd: Double?,
    val pricingSource: PricingSource,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class AgentLogEntry(
    val id: String,
    val conversationId: String,
    val toolName: String,
    val status: ToolExecutionStatus,
    val inputSummary: String,
    val outputSummary: String,
    val durationMs: Long,
    val timestampMs: Long = System.currentTimeMillis(),
)

sealed interface StreamEvent {
    data class ContentDelta(val text: String) : StreamEvent
    data class ReasoningDelta(val text: String) : StreamEvent
    data class CitationsReceived(val citations: List<SearchCitation>) : StreamEvent
    data class ToolCallsRequested(val calls: List<ToolCallPayload>) : StreamEvent
    data class UsageUpdate(val usage: UsageMetrics) : StreamEvent
    data object Completed : StreamEvent
    data class Error(val message: String, val httpCode: Int? = null, val isRateLimit: Boolean = false, val isQuota: Boolean = false) : StreamEvent
}

data class ToolCallPayload(
    val id: String,
    val name: String,
    val argumentsJson: String,
)
