package com.example.agent.engine

import com.example.agent.tools.ToolRegistry
import com.example.domain.model.AgentLogEntry
import com.example.domain.model.AgentSettings
import com.example.domain.model.ChatMessage
import com.example.domain.model.MessageAttachment
import com.example.domain.model.MessageRole
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ReasoningConfiguration
import com.example.domain.model.SearchCitation
import com.example.domain.model.StreamEvent
import com.example.domain.model.ToolCallPayload
import com.example.domain.model.ToolExecutionRecord
import com.example.domain.model.ToolExecutionStatus
import com.example.domain.model.ToolPermissionMode
import com.example.domain.model.UsageMetrics
import com.example.providers.interfaces.AiProviderConnector
import com.example.providers.interfaces.ChatRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

sealed interface AgentStreamUpdate {
    data class ContentDelta(val text: String) : AgentStreamUpdate
    data class ReasoningDelta(val text: String) : AgentStreamUpdate
    data class CitationsUpdated(val citations: List<SearchCitation>) : AgentStreamUpdate
    data class ToolRecordAdded(val record: ToolExecutionRecord) : AgentStreamUpdate
    data class UsageUpdated(val usage: UsageMetrics) : AgentStreamUpdate
    data class LogRecorded(val log: AgentLogEntry) : AgentStreamUpdate
    data object Completed : AgentStreamUpdate
    data class Failed(val errorMessage: String, val isRateLimit: Boolean = false, val isQuota: Boolean = false) : AgentStreamUpdate
}

fun interface ToolPermissionRequester {
    suspend fun requestPermission(toolName: String, argumentsJson: String): Boolean
}

class AgentEngine(
    private val toolRegistry: ToolRegistry,
) {
    fun runAgentTurn(
        conversationId: String,
        connector: AiProviderConnector,
        provider: ProviderConfig,
        modelId: String,
        apiKey: String?,
        history: List<ChatMessage>,
        attachmentsInContext: List<MessageAttachment>,
        agentSettings: AgentSettings,
        agentEnabled: Boolean,
        maxTokens: Int,
        temperature: Float,
        permissionRequester: ToolPermissionRequester,
        systemPromptOverride: String? = null,
        reasoningConfig: ReasoningConfiguration = ReasoningConfiguration(),
        enableNativeWebSearch: Boolean = false,
    ): Flow<AgentStreamUpdate> = flow {
        val effectiveSystemPrompt = systemPromptOverride ?: buildString {
            append(agentSettings.systemPrompt.trim())
            if (agentSettings.customInstructions.isNotBlank()) {
                append("\n\nAdditional Instructions:\n")
                append(agentSettings.customInstructions.trim())
            }
        }

        val activeTools = if (agentEnabled) {
            toolRegistry.allDefinitions().filter { def ->
                agentSettings.toolPermissions[def.name] != ToolPermissionMode.BLOCKED
            }
        } else {
            emptyList()
        }

        val workingMessages = history.toMutableList()
        val maxLoops = if (agentEnabled) agentSettings.maxIterations.coerceIn(1, 10) else 1
        val deadlineMs = System.currentTimeMillis() + (agentSettings.maxExecutionSeconds * 1000L)

        for (step in 1..maxLoops) {
            if (agentEnabled && System.currentTimeMillis() > deadlineMs) {
                emit(AgentStreamUpdate.Failed("Agent execution time budget (${agentSettings.maxExecutionSeconds}s) exceeded."))
                return@flow
            }

            val assistantStepContent = StringBuilder()
            var requestedCalls: List<ToolCallPayload> = emptyList()
            var streamFailure: StreamEvent.Error? = null

            val request = ChatRequest(
                provider = provider,
                modelId = modelId,
                apiKey = apiKey,
                messages = workingMessages,
                systemPrompt = effectiveSystemPrompt,
                tools = activeTools,
                maxTokens = maxTokens,
                temperature = temperature,
                reasoningConfig = reasoningConfig,
                enableNativeWebSearch = enableNativeWebSearch,
            )

            connector.streamChat(request).collect { ev ->
                when (ev) {
                    is StreamEvent.ContentDelta -> {
                        assistantStepContent.append(ev.text)
                        emit(AgentStreamUpdate.ContentDelta(ev.text))
                    }
                    is StreamEvent.ReasoningDelta -> {
                        emit(AgentStreamUpdate.ReasoningDelta(ev.text))
                    }
                    is StreamEvent.CitationsReceived -> {
                        emit(AgentStreamUpdate.CitationsUpdated(ev.citations))
                    }
                    is StreamEvent.ToolCallsRequested -> {
                        requestedCalls = ev.calls
                    }
                    is StreamEvent.UsageUpdate -> {
                        emit(AgentStreamUpdate.UsageUpdated(ev.usage))
                    }
                    is StreamEvent.Error -> {
                        streamFailure = ev
                    }
                    StreamEvent.Completed -> Unit
                }
            }

            val err = streamFailure
            if (err != null) {
                emit(AgentStreamUpdate.Failed(err.message, err.isRateLimit, err.isQuota))
                return@flow
            }

            if (requestedCalls.isEmpty() || !agentEnabled) {
                emit(AgentStreamUpdate.Completed)
                return@flow
            }

            // Record assistant tool-call intent in working context
            if (assistantStepContent.isNotEmpty()) {
                workingMessages.add(
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        conversationId = conversationId,
                        role = MessageRole.ASSISTANT,
                        content = assistantStepContent.toString(),
                    )
                )
            }

            // Execute requested tools honestly with permission checks & logs
            val toolResultsSummary = StringBuilder()
            for (call in requestedCalls) {
                val tool = toolRegistry.findTool(call.name)
                val startMs = System.currentTimeMillis()

                if (tool == null) {
                    val rec = ToolExecutionRecord(
                        id = call.id,
                        toolName = call.name,
                        argumentsJson = call.argumentsJson,
                        output = "Tool '${call.name}' is not registered.",
                        status = ToolExecutionStatus.FAILED,
                        durationMs = 0L,
                    )
                    emit(AgentStreamUpdate.ToolRecordAdded(rec))
                    emit(
                        AgentStreamUpdate.LogRecorded(
                            AgentLogEntry(
                                id = UUID.randomUUID().toString(),
                                conversationId = conversationId,
                                toolName = call.name,
                                status = ToolExecutionStatus.FAILED,
                                inputSummary = call.argumentsJson.take(200),
                                outputSummary = rec.output,
                                durationMs = 0L,
                            )
                        )
                    )
                    toolResultsSummary.append("[Tool ${call.name} FAILED]: ${rec.output}\n")
                    continue
                }

                val configuredMode = agentSettings.toolPermissions[call.name]
                    ?: if (tool.definition.requiresExplicitPermissionByDefault) {
                        ToolPermissionMode.ASK_EVERY_TIME
                    } else {
                        ToolPermissionMode.ALLOW_AUTO
                    }

                val allowed = when (configuredMode) {
                    ToolPermissionMode.BLOCKED -> false
                    ToolPermissionMode.ALLOW_AUTO -> true
                    ToolPermissionMode.ASK_EVERY_TIME -> permissionRequester.requestPermission(call.name, call.argumentsJson)
                }

                if (!allowed) {
                    val rec = ToolExecutionRecord(
                        id = call.id,
                        toolName = call.name,
                        argumentsJson = call.argumentsJson,
                        output = "Execution denied by user or permission policy.",
                        status = ToolExecutionStatus.DENIED,
                        durationMs = System.currentTimeMillis() - startMs,
                    )
                    emit(AgentStreamUpdate.ToolRecordAdded(rec))
                    emit(
                        AgentStreamUpdate.LogRecorded(
                            AgentLogEntry(
                                id = UUID.randomUUID().toString(),
                                conversationId = conversationId,
                                toolName = call.name,
                                status = ToolExecutionStatus.DENIED,
                                inputSummary = call.argumentsJson.take(200),
                                outputSummary = rec.output,
                                durationMs = rec.durationMs,
                            )
                        )
                    )
                    toolResultsSummary.append("[Tool ${call.name} DENIED]: ${rec.output}\n")
                    continue
                }

                val remainingMs = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(3_000L)
                val execResult = withTimeoutOrNull(remainingMs) {
                    tool.execute(call.argumentsJson, attachmentsInContext)
                }

                val durationMs = System.currentTimeMillis() - startMs
                val record = when {
                    execResult == null -> ToolExecutionRecord(
                        id = call.id,
                        toolName = call.name,
                        argumentsJson = call.argumentsJson,
                        output = "Tool execution timed out.",
                        status = ToolExecutionStatus.FAILED,
                        durationMs = durationMs,
                    )
                    execResult.isSuccess -> ToolExecutionRecord(
                        id = call.id,
                        toolName = call.name,
                        argumentsJson = call.argumentsJson,
                        output = execResult.getOrNull().orEmpty(),
                        status = ToolExecutionStatus.SUCCESS,
                        durationMs = durationMs,
                    )
                    else -> ToolExecutionRecord(
                        id = call.id,
                        toolName = call.name,
                        argumentsJson = call.argumentsJson,
                        output = execResult.exceptionOrNull()?.message ?: "Tool error",
                        status = ToolExecutionStatus.FAILED,
                        durationMs = durationMs,
                    )
                }

                emit(AgentStreamUpdate.ToolRecordAdded(record))
                emit(
                    AgentStreamUpdate.LogRecorded(
                        AgentLogEntry(
                            id = UUID.randomUUID().toString(),
                            conversationId = conversationId,
                            toolName = call.name,
                            status = record.status,
                            inputSummary = call.argumentsJson.take(200),
                            outputSummary = record.output.take(300),
                            durationMs = durationMs,
                        )
                    )
                )
                toolResultsSummary.append("[Tool ${call.name} ${record.status}]: ${record.output}\n")
            }

            workingMessages.add(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    conversationId = conversationId,
                    role = MessageRole.USER,
                    content = "Tool execution results (do not fabricate unexecuted results):\n$toolResultsSummary",
                )
            )
        }

        emit(AgentStreamUpdate.Completed)
    }
}
