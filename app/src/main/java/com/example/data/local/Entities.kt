package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.AgentLogEntry
import com.example.domain.model.AiModelInfo
import com.example.domain.model.ApiProtocol
import com.example.domain.model.AttachmentType
import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.DeviceTimeContext
import com.example.domain.model.MessageAttachment
import com.example.domain.model.MessageRole
import com.example.domain.model.ModelCapabilities
import com.example.domain.model.ModelPricing
import com.example.domain.model.PricingSource
import com.example.domain.model.Project
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ProviderHealthStatus
import com.example.domain.model.ReasoningEffort
import com.example.domain.model.ReasoningMetadata
import com.example.domain.model.ReasoningSupportLevel
import com.example.domain.model.SearchAdapterKind
import com.example.domain.model.SearchAuthType
import com.example.domain.model.SearchCitation
import com.example.domain.model.SearchEngineConfig
import com.example.domain.model.SearchEngineId
import com.example.domain.model.SearchEngineTestStatus
import com.example.domain.model.SearchHttpMethod
import com.example.domain.model.SearchResponseFormat
import com.example.domain.model.SearchSelectionMode
import com.example.domain.model.ToolExecutionRecord
import com.example.domain.model.ToolExecutionStatus
import com.example.domain.model.UsageMetrics
import com.example.domain.model.UsageRecord
import com.example.domain.model.ContentReport
import com.example.domain.model.ReportCategory
import com.example.domain.model.ReportSubmissionStatus
import com.example.domain.model.WebSearchMetadata
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val projectId: String? = null,
    val isPinned: Boolean,
    val providerId: String?,
    val modelId: String?,
    val agentEnabled: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId"), Index("timestampMs")]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val content: String,
    val reasoningContent: String?,
    val providerId: String?,
    val providerName: String?,
    val modelId: String?,
    val attachmentsJson: String,
    val toolRecordsJson: String,
    val citationsJson: String = "[]",
    val searchMetaJson: String? = null,
    val timeContextJson: String? = null,
    val reasoningMetaJson: String? = null,
    val usageJson: String?,
    val isError: Boolean,
    val timestampMs: Long,
)

@Entity(tableName = "providers")
data class ProviderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val baseUrl: String,
    val protocol: String,
    val defaultModel: String,
    val isBuiltIn: Boolean,
    val isEnabled: Boolean,
    val isDefault: Boolean,
    val requiresApiKey: Boolean,
    val priority: Int,
    val timeoutSeconds: Int,
    val maxOutputTokens: Int,
    val temperature: Float,
    val customHeadersRaw: String,
    val extraParamsJson: String,
    val healthStatus: String,
    val lastError: String?,
)

@Entity(tableName = "models", primaryKeys = ["providerId", "id"])
data class ModelEntity(
    val id: String,
    val displayName: String,
    val providerId: String,
    val providerName: String,
    val contextWindow: Int?,
    val inputPricePerMillion: Double?,
    val outputPricePerMillion: Double?,
    val pricingSource: String,
    val capVision: Boolean?,
    val capTools: Boolean?,
    val capReasoning: Boolean?,
    val capAudio: Boolean?,
    val isCustom: Boolean,
)

@Entity(tableName = "usage_records", indices = [Index("timestampMs"), Index("providerId")])
data class UsageRecordEntity(
    @PrimaryKey val id: String,
    val providerId: String,
    val providerName: String,
    val modelId: String,
    val inputTokens: Int,
    val outputTokens: Int,
    val totalTokens: Int,
    val costUsd: Double?,
    val pricingSource: String,
    val timestampMs: Long,
)

@Entity(tableName = "agent_logs", indices = [Index("timestampMs")])
data class AgentLogEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val toolName: String,
    val status: String,
    val inputSummary: String,
    val outputSummary: String,
    val durationMs: Long,
    val timestampMs: Long,
)

@Entity(tableName = "custom_tools")
data class CustomToolEntity(
    @PrimaryKey val name: String,
    val displayTitle: String,
    val description: String,
    val webhookUrl: String,
    val parametersJsonSchema: String,
)

@Entity(tableName = "content_reports", indices = [Index("messageId"), Index("timestampMs")])
data class ContentReportEntity(
    @PrimaryKey val id: String,
    val messageId: String,
    val conversationId: String?,
    val reportedContent: String,
    val category: String,
    val userExplanation: String?,
    val timestampMs: Long,
    val timestampIso: String,
    val appVersion: String,
    val providerId: String?,
    val providerName: String?,
    val modelId: String?,
    val submissionStatus: String,
    val endpointUsed: String?,
    val errorMessage: String?,
)

@Entity(tableName = "search_engines", indices = [Index("priority"), Index("isBuiltIn")])
data class SearchEngineEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isBuiltIn: Boolean,
    val adapterKind: String,
    val legacyEngineId: String?,
    val baseUrl: String,
    val searchUrlTemplate: String,
    val httpMethod: String,
    val queryParamName: String,
    val customHeadersJson: String,
    val requestBodyTemplate: String,
    val authType: String,
    val authHeaderName: String,
    val authQueryParamName: String,
    val requiresApiKey: Boolean,
    val requiresSecondaryId: Boolean,
    val responseFormat: String,
    val resultsJsonPath: String,
    val resultsHtmlSelector: String,
    val titleField: String,
    val urlField: String,
    val snippetField: String,
    val publishedDateField: String,
    val isEnabled: Boolean,
    val isDefault: Boolean,
    val priority: Int,
    val timeoutSeconds: Int,
    val maxRetries: Int,
    val maxResults: Int,
    val languageCode: String,
    val lastTestStatus: String,
    val lastTestHttpCode: Int?,
    val lastTestError: String?,
    val lastTestedAtMs: Long?,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

object EntityMappers {
    fun ProjectEntity.toDomain() = Project(
        id = id,
        name = name,
        description = description,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    fun Project.toEntity() = ProjectEntity(
        id = id,
        name = name,
        description = description,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    fun ConversationEntity.toDomain() = Conversation(
        id = id,
        title = title,
        projectId = projectId,
        isPinned = isPinned,
        providerId = providerId,
        modelId = modelId,
        agentEnabled = agentEnabled,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    fun Conversation.toEntity() = ConversationEntity(
        id = id,
        title = title,
        projectId = projectId,
        isPinned = isPinned,
        providerId = providerId,
        modelId = modelId,
        agentEnabled = agentEnabled,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    fun ProviderEntity.toDomain() = ProviderConfig(
        id = id,
        name = name,
        baseUrl = baseUrl,
        protocol = runCatching { ApiProtocol.valueOf(protocol) }.getOrDefault(ApiProtocol.OPENAI_COMPATIBLE),
        defaultModel = defaultModel,
        isBuiltIn = isBuiltIn,
        isEnabled = isEnabled,
        isDefault = isDefault,
        requiresApiKey = requiresApiKey,
        priority = priority,
        timeoutSeconds = timeoutSeconds,
        maxOutputTokens = maxOutputTokens,
        temperature = temperature,
        customHeadersRaw = customHeadersRaw,
        extraParamsJson = extraParamsJson,
        healthStatus = runCatching { ProviderHealthStatus.valueOf(healthStatus) }.getOrDefault(ProviderHealthStatus.UNKNOWN),
        lastError = lastError,
    )

    fun ProviderConfig.toEntity() = ProviderEntity(
        id = id,
        name = name,
        baseUrl = baseUrl,
        protocol = protocol.name,
        defaultModel = defaultModel,
        isBuiltIn = isBuiltIn,
        isEnabled = isEnabled,
        isDefault = isDefault,
        requiresApiKey = requiresApiKey,
        priority = priority,
        timeoutSeconds = timeoutSeconds,
        maxOutputTokens = maxOutputTokens,
        temperature = temperature,
        customHeadersRaw = customHeadersRaw,
        extraParamsJson = extraParamsJson,
        healthStatus = healthStatus.name,
        lastError = lastError,
    )

    fun ModelEntity.toDomain() = AiModelInfo(
        id = id,
        displayName = displayName,
        providerId = providerId,
        providerName = providerName,
        contextWindow = contextWindow,
        pricing = ModelPricing(
            inputPerMillionUsd = inputPricePerMillion,
            outputPerMillionUsd = outputPricePerMillion,
            source = runCatching { PricingSource.valueOf(pricingSource) }.getOrDefault(PricingSource.UNAVAILABLE),
        ),
        capabilities = ModelCapabilities(
            vision = capVision,
            tools = capTools,
            reasoning = capReasoning,
            audio = capAudio,
        ),
        isCustom = isCustom,
    )

    fun AiModelInfo.toEntity() = ModelEntity(
        id = id,
        displayName = displayName,
        providerId = providerId,
        providerName = providerName,
        contextWindow = contextWindow,
        inputPricePerMillion = pricing.inputPerMillionUsd,
        outputPricePerMillion = pricing.outputPerMillionUsd,
        pricingSource = pricing.source.name,
        capVision = capabilities.vision,
        capTools = capabilities.tools,
        capReasoning = capabilities.reasoning,
        capAudio = capabilities.audio,
        isCustom = isCustom,
    )

    fun MessageEntity.toDomain(): ChatMessage = ChatMessage(
        id = id,
        conversationId = conversationId,
        role = runCatching { MessageRole.valueOf(role) }.getOrDefault(MessageRole.USER),
        content = content,
        reasoningContent = reasoningContent,
        providerId = providerId,
        providerName = providerName,
        modelId = modelId,
        attachments = decodeAttachments(attachmentsJson),
        toolRecords = decodeToolRecords(toolRecordsJson),
        citations = decodeCitations(citationsJson),
        searchMetadata = decodeSearchMetadata(searchMetaJson),
        timeContext = decodeTimeContext(timeContextJson),
        reasoningMetadata = decodeReasoningMetadata(reasoningMetaJson),
        usage = decodeUsage(usageJson),
        isError = isError,
        isStreaming = false,
        timestampMs = timestampMs,
    )

    fun ChatMessage.toEntity(): MessageEntity = MessageEntity(
        id = id,
        conversationId = conversationId,
        role = role.name,
        content = content,
        reasoningContent = reasoningContent,
        providerId = providerId,
        providerName = providerName,
        modelId = modelId,
        attachmentsJson = encodeAttachments(attachments),
        toolRecordsJson = encodeToolRecords(toolRecords),
        citationsJson = encodeCitations(citations),
        searchMetaJson = encodeSearchMetadata(searchMetadata),
        timeContextJson = encodeTimeContext(timeContext),
        reasoningMetaJson = encodeReasoningMetadata(reasoningMetadata),
        usageJson = encodeUsage(usage),
        isError = isError,
        timestampMs = timestampMs,
    )

    fun UsageRecordEntity.toDomain() = UsageRecord(
        id = id,
        providerId = providerId,
        providerName = providerName,
        modelId = modelId,
        inputTokens = inputTokens,
        outputTokens = outputTokens,
        totalTokens = totalTokens,
        costUsd = costUsd,
        pricingSource = runCatching { PricingSource.valueOf(pricingSource) }.getOrDefault(PricingSource.UNAVAILABLE),
        timestampMs = timestampMs,
    )

    fun UsageRecord.toEntity() = UsageRecordEntity(
        id = id,
        providerId = providerId,
        providerName = providerName,
        modelId = modelId,
        inputTokens = inputTokens,
        outputTokens = outputTokens,
        totalTokens = totalTokens,
        costUsd = costUsd,
        pricingSource = pricingSource.name,
        timestampMs = timestampMs,
    )

    fun AgentLogEntity.toDomain() = AgentLogEntry(
        id = id,
        conversationId = conversationId,
        toolName = toolName,
        status = runCatching { ToolExecutionStatus.valueOf(status) }.getOrDefault(ToolExecutionStatus.SUCCESS),
        inputSummary = inputSummary,
        outputSummary = outputSummary,
        durationMs = durationMs,
        timestampMs = timestampMs,
    )

    fun AgentLogEntry.toEntity() = AgentLogEntity(
        id = id,
        conversationId = conversationId,
        toolName = toolName,
        status = status.name,
        inputSummary = inputSummary,
        outputSummary = outputSummary,
        durationMs = durationMs,
        timestampMs = timestampMs,
    )

    fun ContentReportEntity.toDomain() = ContentReport(
        id = id,
        messageId = messageId,
        conversationId = conversationId,
        reportedContent = reportedContent,
        category = runCatching { ReportCategory.valueOf(category) }.getOrDefault(ReportCategory.OTHER),
        userExplanation = userExplanation,
        timestampMs = timestampMs,
        timestampIso = timestampIso,
        appVersion = appVersion,
        providerId = providerId,
        providerName = providerName,
        modelId = modelId,
        submissionStatus = runCatching { ReportSubmissionStatus.valueOf(submissionStatus) }
            .getOrDefault(ReportSubmissionStatus.LOCAL_ONLY_NO_BACKEND),
        endpointUsed = endpointUsed,
        errorMessage = errorMessage,
    )

    fun ContentReport.toEntity() = ContentReportEntity(
        id = id,
        messageId = messageId,
        conversationId = conversationId,
        reportedContent = reportedContent,
        category = category.name,
        userExplanation = userExplanation,
        timestampMs = timestampMs,
        timestampIso = timestampIso,
        appVersion = appVersion,
        providerId = providerId,
        providerName = providerName,
        modelId = modelId,
        submissionStatus = submissionStatus.name,
        endpointUsed = endpointUsed,
        errorMessage = errorMessage,
    )

    fun SearchEngineEntity.toDomain() = SearchEngineConfig(
        id = id,
        name = name,
        isBuiltIn = isBuiltIn,
        adapterKind = runCatching { SearchAdapterKind.valueOf(adapterKind) }
            .getOrDefault(SearchAdapterKind.CONFIGURABLE_CUSTOM),
        legacyEngineId = legacyEngineId?.let { raw -> runCatching { SearchEngineId.valueOf(raw) }.getOrNull() },
        baseUrl = baseUrl,
        searchUrlTemplate = searchUrlTemplate,
        httpMethod = runCatching { SearchHttpMethod.valueOf(httpMethod) }.getOrDefault(SearchHttpMethod.GET),
        queryParamName = queryParamName,
        customHeadersJson = customHeadersJson,
        requestBodyTemplate = requestBodyTemplate,
        authType = runCatching { SearchAuthType.valueOf(authType) }.getOrDefault(SearchAuthType.NONE),
        authHeaderName = authHeaderName,
        authQueryParamName = authQueryParamName,
        requiresApiKey = requiresApiKey,
        requiresSecondaryId = requiresSecondaryId,
        responseFormat = runCatching { SearchResponseFormat.valueOf(responseFormat) }.getOrDefault(SearchResponseFormat.JSON),
        resultsJsonPath = resultsJsonPath,
        resultsHtmlSelector = resultsHtmlSelector,
        titleField = titleField,
        urlField = urlField,
        snippetField = snippetField,
        publishedDateField = publishedDateField,
        isEnabled = isEnabled,
        isDefault = isDefault,
        priority = priority,
        timeoutSeconds = timeoutSeconds,
        maxRetries = maxRetries,
        maxResults = maxResults,
        languageCode = languageCode,
        lastTestStatus = runCatching { SearchEngineTestStatus.valueOf(lastTestStatus) }
            .getOrDefault(SearchEngineTestStatus.UNTESTED),
        lastTestHttpCode = lastTestHttpCode,
        lastTestError = lastTestError,
        lastTestedAtMs = lastTestedAtMs,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    fun SearchEngineConfig.toEntity() = SearchEngineEntity(
        id = id,
        name = name,
        isBuiltIn = isBuiltIn,
        adapterKind = adapterKind.name,
        legacyEngineId = legacyEngineId?.name,
        baseUrl = baseUrl,
        searchUrlTemplate = searchUrlTemplate,
        httpMethod = httpMethod.name,
        queryParamName = queryParamName,
        customHeadersJson = customHeadersJson,
        requestBodyTemplate = requestBodyTemplate,
        authType = authType.name,
        authHeaderName = authHeaderName,
        authQueryParamName = authQueryParamName,
        requiresApiKey = requiresApiKey,
        requiresSecondaryId = requiresSecondaryId,
        responseFormat = responseFormat.name,
        resultsJsonPath = resultsJsonPath,
        resultsHtmlSelector = resultsHtmlSelector,
        titleField = titleField,
        urlField = urlField,
        snippetField = snippetField,
        publishedDateField = publishedDateField,
        isEnabled = isEnabled,
        isDefault = isDefault,
        priority = priority,
        timeoutSeconds = timeoutSeconds,
        maxRetries = maxRetries,
        maxResults = maxResults,
        languageCode = languageCode,
        lastTestStatus = lastTestStatus.name,
        lastTestHttpCode = lastTestHttpCode,
        lastTestError = lastTestError,
        lastTestedAtMs = lastTestedAtMs,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    private fun encodeAttachments(list: List<MessageAttachment>): String {
        val arr = JSONArray()
        list.forEach { att ->
            arr.put(JSONObject().apply {
                put("id", att.id)
                put("name", att.name)
                put("mimeType", att.mimeType)
                put("type", att.type.name)
                put("sizeBytes", att.sizeBytes)
                put("formatLabel", att.formatLabel)
                if (att.extractionWarning != null) put("extractionWarning", att.extractionWarning)
                if (att.extractedText != null) put("extractedText", att.extractedText)
                if (att.localUri != null) put("localUri", att.localUri)
                // Omit huge base64 from unbounded SQLite rows if overly large; keep reasonable sizes (< 512KB)
                if (att.base64Data != null && att.base64Data.length <= 512_000) {
                    put("base64Data", att.base64Data)
                }
            })
        }
        return arr.toString()
    }

    private fun decodeAttachments(jsonStr: String): List<MessageAttachment> {
        if (jsonStr.isBlank() || jsonStr == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(jsonStr)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                MessageAttachment(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    mimeType = obj.optString("mimeType"),
                    type = runCatching { AttachmentType.valueOf(obj.optString("type")) }.getOrDefault(AttachmentType.DOCUMENT),
                    base64Data = obj.optString("base64Data").takeIf { it.isNotEmpty() },
                    extractedText = obj.optString("extractedText").takeIf { it.isNotEmpty() },
                    localUri = obj.optString("localUri").takeIf { it.isNotEmpty() },
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    formatLabel = obj.optString("formatLabel", ""),
                    extractionWarning = obj.optString("extractionWarning").takeIf { it.isNotEmpty() },
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeToolRecords(list: List<ToolExecutionRecord>): String {
        val arr = JSONArray()
        list.forEach { rec ->
            arr.put(JSONObject().apply {
                put("id", rec.id)
                put("toolName", rec.toolName)
                put("argumentsJson", rec.argumentsJson)
                put("output", rec.output)
                put("status", rec.status.name)
                put("durationMs", rec.durationMs)
                put("timestampMs", rec.timestampMs)
            })
        }
        return arr.toString()
    }

    private fun decodeToolRecords(jsonStr: String): List<ToolExecutionRecord> {
        if (jsonStr.isBlank() || jsonStr == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(jsonStr)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                ToolExecutionRecord(
                    id = obj.optString("id"),
                    toolName = obj.optString("toolName"),
                    argumentsJson = obj.optString("argumentsJson"),
                    output = obj.optString("output"),
                    status = runCatching { ToolExecutionStatus.valueOf(obj.optString("status")) }.getOrDefault(ToolExecutionStatus.SUCCESS),
                    durationMs = obj.optLong("durationMs"),
                    timestampMs = obj.optLong("timestampMs"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeUsage(usage: UsageMetrics?): String? {
        if (usage == null) return null
        return JSONObject().apply {
            usage.inputTokens?.let { put("inputTokens", it) }
            usage.outputTokens?.let { put("outputTokens", it) }
            usage.totalTokens?.let { put("totalTokens", it) }
            usage.costUsd?.let { put("costUsd", it) }
            put("pricingSource", usage.pricingSource.name)
        }.toString()
    }

    private fun decodeUsage(jsonStr: String?): UsageMetrics? {
        if (jsonStr.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(jsonStr)
            UsageMetrics(
                inputTokens = if (obj.has("inputTokens")) obj.getInt("inputTokens") else null,
                outputTokens = if (obj.has("outputTokens")) obj.getInt("outputTokens") else null,
                totalTokens = if (obj.has("totalTokens")) obj.getInt("totalTokens") else null,
                costUsd = if (obj.has("costUsd")) obj.getDouble("costUsd") else null,
                pricingSource = runCatching { PricingSource.valueOf(obj.optString("pricingSource")) }.getOrDefault(PricingSource.UNAVAILABLE),
            )
        }.getOrNull()
    }

    private fun encodeCitations(list: List<SearchCitation>): String {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().apply {
                put("title", c.title)
                put("url", c.url)
                put("snippet", c.snippet)
                c.publishedDate?.let { put("publishedDate", it) }
                c.pageExtract?.let { put("pageExtract", it.take(1500)) }
                put("engineName", c.engineName)
            })
        }
        return arr.toString()
    }

    private fun decodeCitations(jsonStr: String): List<SearchCitation> {
        if (jsonStr.isBlank() || jsonStr == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(jsonStr)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                SearchCitation(
                    title = obj.optString("title"),
                    url = obj.optString("url"),
                    snippet = obj.optString("snippet"),
                    publishedDate = obj.optString("publishedDate").takeIf { it.isNotBlank() },
                    pageExtract = obj.optString("pageExtract").takeIf { it.isNotBlank() },
                    engineName = obj.optString("engineName"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSearchMetadata(meta: WebSearchMetadata?): String? {
        if (meta == null) return null
        return JSONObject().apply {
            put("query", meta.query)
            put("requestedEngineId", meta.requestedEngineId)
            put("actualEngineId", meta.actualEngineId)
            put("actualEngineName", meta.actualEngineName)
            put("usedFallback", meta.usedFallback)
            put("isProviderNative", meta.isProviderNative)
            meta.errorMessage?.let { put("errorMessage", it) }
            put("timestampMs", meta.timestampMs)
            put("selectionMode", meta.selectionMode.name)
            put("enginesAttempted", JSONArray(meta.enginesAttempted))
            put("enginesSucceeded", JSONArray(meta.enginesSucceeded))
            put("engineErrors", JSONObject(meta.engineErrors))
            put("deduplicatedCount", meta.deduplicatedCount)
        }.toString()
    }

    private fun decodeSearchMetadata(jsonStr: String?): WebSearchMetadata? {
        if (jsonStr.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(jsonStr)
            val attempted = obj.optJSONArray("enginesAttempted")?.let { arr ->
                List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
            } ?: emptyList()
            val succeeded = obj.optJSONArray("enginesSucceeded")?.let { arr ->
                List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
            } ?: emptyList()
            val errsObj = obj.optJSONObject("engineErrors")
            val errsMap = buildMap<String, String> {
                if (errsObj != null) {
                    errsObj.keys().forEach { k -> put(k, errsObj.optString(k)) }
                }
            }
            WebSearchMetadata(
                query = obj.optString("query"),
                requestedEngineId = obj.optString("requestedEngineId"),
                actualEngineId = obj.optString("actualEngineId"),
                actualEngineName = obj.optString("actualEngineName"),
                usedFallback = obj.optBoolean("usedFallback", false),
                isProviderNative = obj.optBoolean("isProviderNative", false),
                errorMessage = obj.optString("errorMessage").takeIf { it.isNotBlank() },
                timestampMs = obj.optLong("timestampMs", 0L),
                selectionMode = runCatching {
                    SearchSelectionMode.valueOf(obj.optString("selectionMode"))
                }.getOrDefault(SearchSelectionMode.AUTO),
                enginesAttempted = attempted,
                enginesSucceeded = succeeded,
                engineErrors = errsMap,
                deduplicatedCount = obj.optInt("deduplicatedCount", 0),
            )
        }.getOrNull()
    }

    private fun encodeTimeContext(ctx: DeviceTimeContext?): String? {
        if (ctx == null) return null
        return JSONObject().apply {
            put("localDate", ctx.localDate)
            put("localTime", ctx.localTime)
            put("timeZoneId", ctx.timeZoneId)
            put("utcOffset", ctx.utcOffset)
            put("utcTimestampIso", ctx.utcTimestampIso)
            put("localeTag", ctx.localeTag)
            put("jalaliDate", ctx.jalaliDate)
            put("isDstActive", ctx.isDstActive)
            ctx.unavailableReason?.let { put("unavailableReason", it) }
        }.toString()
    }

    private fun decodeTimeContext(jsonStr: String?): DeviceTimeContext? {
        if (jsonStr.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(jsonStr)
            DeviceTimeContext(
                localDate = obj.optString("localDate"),
                localTime = obj.optString("localTime"),
                timeZoneId = obj.optString("timeZoneId"),
                utcOffset = obj.optString("utcOffset"),
                utcTimestampIso = obj.optString("utcTimestampIso"),
                localeTag = obj.optString("localeTag"),
                jalaliDate = obj.optString("jalaliDate"),
                isDstActive = obj.optBoolean("isDstActive", false),
                unavailableReason = obj.optString("unavailableReason").takeIf { it.isNotBlank() },
            )
        }.getOrNull()
    }

    private fun encodeReasoningMetadata(meta: ReasoningMetadata?): String? {
        if (meta == null) return null
        return JSONObject().apply {
            put("requested", meta.requested)
            put("effort", meta.effort.name)
            put("applied", meta.applied)
            put("supportLevel", meta.supportLevel.name)
            put("exposesSummary", meta.exposesSummary)
            meta.note?.let { put("note", it) }
        }.toString()
    }

    private fun decodeReasoningMetadata(jsonStr: String?): ReasoningMetadata? {
        if (jsonStr.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(jsonStr)
            ReasoningMetadata(
                requested = obj.optBoolean("requested", false),
                effort = runCatching { ReasoningEffort.valueOf(obj.optString("effort")) }.getOrDefault(ReasoningEffort.STANDARD),
                applied = obj.optBoolean("applied", false),
                supportLevel = runCatching { ReasoningSupportLevel.valueOf(obj.optString("supportLevel")) }.getOrDefault(ReasoningSupportLevel.UNKNOWN),
                exposesSummary = obj.optBoolean("exposesSummary", false),
                note = obj.optString("note").takeIf { it.isNotBlank() },
            )
        }.getOrNull()
    }
}
