package com.example.data.local

import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.MessageRole
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ExportedBundle(
    val conversations: List<Conversation>,
    val messagesByConversation: Map<String, List<ChatMessage>>,
)

object ChatExportImportManager {

    fun exportConversationsToJson(
        conversations: List<Conversation>,
        messagesByConversation: Map<String, List<ChatMessage>>,
    ): String {
        val root = JSONObject().apply {
            put("app", "HBA Persian AI Chat")
            put("schemaVersion", 1)
            put("exportedAtMs", System.currentTimeMillis())
        }
        val convArray = JSONArray()
        conversations.forEach { conv ->
            val msgArray = JSONArray()
            messagesByConversation[conv.id].orEmpty().forEach { msg ->
                msgArray.put(JSONObject().apply {
                    put("id", msg.id)
                    put("role", msg.role.name)
                    put("content", msg.content)
                    msg.reasoningContent?.let { put("reasoningContent", it) }
                    msg.providerId?.let { put("providerId", it) }
                    msg.providerName?.let { put("providerName", it) }
                    msg.modelId?.let { put("modelId", it) }
                    if (msg.citations.isNotEmpty()) {
                        val cArr = JSONArray()
                        msg.citations.forEach { cit ->
                            cArr.put(JSONObject().apply {
                                put("title", cit.title)
                                put("url", cit.url)
                                put("snippet", cit.snippet)
                                cit.publishedDate?.let { put("publishedDate", it) }
                                put("engineName", cit.engineName)
                            })
                        }
                        put("citations", cArr)
                    }
                    put("timestampMs", msg.timestampMs)
                })
            }
            convArray.put(JSONObject().apply {
                put("id", conv.id)
                put("title", conv.title)
                conv.projectId?.let { put("projectId", it) }
                put("isPinned", conv.isPinned)
                conv.providerId?.let { put("providerId", it) }
                conv.modelId?.let { put("modelId", it) }
                put("agentEnabled", conv.agentEnabled)
                put("createdAtMs", conv.createdAtMs)
                put("updatedAtMs", conv.updatedAtMs)
                put("messages", msgArray)
            })
        }
        root.put("conversations", convArray)
        return root.toString(2)
    }

    fun importConversationsFromJson(rawJson: String): ExportedBundle {
        val root = JSONObject(rawJson)
        val convArray = root.getJSONArray("conversations")
        val conversations = mutableListOf<Conversation>()
        val msgMap = mutableMapOf<String, List<ChatMessage>>()

        for (i in 0 until convArray.length()) {
            val cObj = convArray.getJSONObject(i)
            val convId = cObj.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val conv = Conversation(
                id = convId,
                title = cObj.optString("title", "Imported Chat"),
                projectId = cObj.optString("projectId").takeIf { it.isNotBlank() },
                isPinned = cObj.optBoolean("isPinned", false),
                providerId = cObj.optString("providerId").takeIf { it.isNotBlank() },
                modelId = cObj.optString("modelId").takeIf { it.isNotBlank() },
                agentEnabled = cObj.optBoolean("agentEnabled", false),
                createdAtMs = cObj.optLong("createdAtMs", System.currentTimeMillis()),
                updatedAtMs = cObj.optLong("updatedAtMs", System.currentTimeMillis()),
            )
            conversations.add(conv)

            val mArr = cObj.optJSONArray("messages") ?: JSONArray()
            val msgs = mutableListOf<ChatMessage>()
            for (j in 0 until mArr.length()) {
                val mObj = mArr.getJSONObject(j)
                msgs.add(
                    ChatMessage(
                        id = mObj.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                        conversationId = convId,
                        role = runCatching { MessageRole.valueOf(mObj.optString("role")) }.getOrDefault(MessageRole.USER),
                        content = mObj.optString("content", ""),
                        reasoningContent = mObj.optString("reasoningContent").takeIf { it.isNotBlank() },
                        providerId = mObj.optString("providerId").takeIf { it.isNotBlank() },
                        providerName = mObj.optString("providerName").takeIf { it.isNotBlank() },
                        modelId = mObj.optString("modelId").takeIf { it.isNotBlank() },
                        timestampMs = mObj.optLong("timestampMs", System.currentTimeMillis() + j),
                    )
                )
            }
            msgMap[convId] = msgs
        }

        return ExportedBundle(conversations, msgMap)
    }
}
