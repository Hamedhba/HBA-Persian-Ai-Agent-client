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
import com.example.domain.model.MessageAttachment
import com.example.domain.model.MessageRole
import com.example.domain.model.ModelCapabilities
import com.example.domain.model.ModelPricing
import com.example.domain.model.PricingSource
import com.example.domain.model.Project
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ProviderHealthStatus
import com.example.domain.model.ToolExecutionRecord
import com.example.domain.model.ToolExecutionStatus
import com.example.domain.model.UsageMetrics
import com.example.domain.model.UsageRecord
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

    private fun encodeAttachments(list: List<MessageAttachment>): String {
        val arr = JSONArray()
        list.forEach { att ->
            arr.put(JSONObject().apply {
                put("id", att.id)
                put("name", att.name)
                put("mimeType", att.mimeType)
                put("type", att.type.name)
                if (att.extractedText != null) put("extractedText", att.extractedText)
                if (att.localUri != null) put("localUri", att.localUri)
                // Omit huge base64 from unbounded SQLite rows if overly large; keep thumbnails/reasonable sizes (< 512KB)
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
}
