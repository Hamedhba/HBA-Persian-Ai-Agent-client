package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.agent.engine.AgentEngine
import com.example.agent.engine.AgentStreamUpdate
import com.example.agent.engine.ToolPermissionRequester
import com.example.core.security.ApiKeyMasker
import com.example.data.repository.AppRepository
import com.example.domain.model.AgentLogEntry
import com.example.domain.model.AgentSettings
import com.example.domain.model.AgentToolDefinition
import com.example.domain.model.AiModelInfo
import com.example.domain.model.AppSettings
import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.MessageAttachment
import com.example.domain.model.MessageRole
import com.example.domain.model.PricingSource
import com.example.domain.model.Project
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ProviderHealthStatus
import com.example.domain.model.RoutingStrategy
import com.example.domain.model.StreamEvent
import com.example.domain.model.ToolExecutionRecord
import com.example.domain.model.UsageMetrics
import com.example.domain.model.UsageRecord
import com.example.localization.AppLanguage
import com.example.providers.interfaces.ChatRequest
import com.example.providers.interfaces.TestConnectionResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class PendingToolApproval(
    val toolName: String,
    val argumentsJson: String,
    val deferred: CompletableDeferred<Boolean>,
)

data class ComparisonPanelState(
    val id: String,
    val provider: ProviderConfig,
    val model: AiModelInfo,
    val content: String = "",
    val isStreaming: Boolean = false,
    val error: String? = null,
    val latencyMs: Long? = null,
    val usage: UsageMetrics? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: AppRepository,
) : ViewModel() {

    private val agentEngine = AgentEngine(repository.toolRegistry)

    val settings: StateFlow<AppSettings> = repository.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val projects: StateFlow<List<Project>> = repository.projectsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val conversations: StateFlow<List<Conversation>> = repository.conversationsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    val providers: StateFlow<List<ProviderConfig>> = repository.providersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val models: StateFlow<List<AiModelInfo>> = repository.modelsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val usageRecords: StateFlow<List<UsageRecord>> = repository.usageRecordsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val agentLogs: StateFlow<List<AgentLogEntry>> = repository.agentLogsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val customTools: StateFlow<List<AgentToolDefinition>> = repository.customToolsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _streamingMessage = MutableStateFlow<ChatMessage?>(null)

    val activeMessages: StateFlow<List<ChatMessage>> = combine(
        _activeConversationId.flatMapLatest { convId ->
            if (convId == null) flowOf(emptyList()) else repository.observeMessages(convId)
        },
        _streamingMessage
    ) { persisted, streaming ->
        if (streaming != null && streaming.conversationId == _activeConversationId.value) {
            val filtered = persisted.filterNot { it.id == streaming.id }
            filtered + streaming
        } else {
            persisted
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _configuredKeyProviderIds = MutableStateFlow<Set<String>>(emptySet())
    val configuredKeyProviderIds: StateFlow<Set<String>> = _configuredKeyProviderIds.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _pendingToolApproval = MutableStateFlow<PendingToolApproval?>(null)
    val pendingToolApproval: StateFlow<PendingToolApproval?> = _pendingToolApproval.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _testingProviderId = MutableStateFlow<String?>(null)
    val testingProviderId: StateFlow<String?> = _testingProviderId.asStateFlow()

    private val _lastTestResult = MutableStateFlow<Pair<String, TestConnectionResult>?>(null)
    val lastTestResult: StateFlow<Pair<String, TestConnectionResult>?> = _lastTestResult.asStateFlow()

    private val _comparisonPanels = MutableStateFlow<List<ComparisonPanelState>>(emptyList())
    val comparisonPanels: StateFlow<List<ComparisonPanelState>> = _comparisonPanels.asStateFlow()

    private val _isComparing = MutableStateFlow(false)
    val isComparing: StateFlow<Boolean> = _isComparing.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var activeComparisonJob: Job? = null

    init {
        viewModelScope.launch {
            repository.initializeDefaultsIfNeeded()
            refreshConfiguredKeys()
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun showStatus(message: String) {
        _statusBanner.value = message
    }

    fun refreshConfiguredKeys() {
        viewModelScope.launch {
            _configuredKeyProviderIds.value = repository.secureKeyStore.listConfiguredProviderIds()
        }
    }

    suspend fun getMaskedApiKey(providerId: String): String {
        val key = repository.secureKeyStore.getApiKey(providerId)
        return ApiKeyMasker.mask(key)
    }

    // --- Language & Theme & Settings ---
    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { repository.settingsRepository.updateLanguage(language) }
    }

    fun setDarkTheme(darkTheme: Boolean) {
        viewModelScope.launch { repository.settingsRepository.updateDarkTheme(darkTheme) }
    }

    fun updateRouting(strategy: RoutingStrategy, autoFailover: Boolean, maxRetries: Int) {
        viewModelScope.launch { repository.settingsRepository.updateRouting(strategy, autoFailover, maxRetries) }
    }

    fun updateChatPreferences(
        markdownEnabled: Boolean,
        maxContextMessages: Int,
        maxOutputTokens: Int,
        temperature: Float,
        networkTimeoutSeconds: Int,
    ) {
        viewModelScope.launch {
            repository.settingsRepository.updateChatPreferences(
                markdownEnabled,
                maxContextMessages,
                maxOutputTokens,
                temperature,
                networkTimeoutSeconds,
            )
        }
    }

    fun updateAgentSettings(agentSettings: AgentSettings) {
        viewModelScope.launch { repository.settingsRepository.updateAgentSettings(agentSettings) }
    }

    // --- Projects ---
    fun selectProjectFilter(projectId: String?) {
        _activeProjectId.value = projectId
    }

    fun createProject(name: String, description: String = "") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val created = repository.createProject(clean, description)
            _activeProjectId.value = created.id
        }
    }

    fun renameProject(project: Project, newName: String, newDescription: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.updateProject(project.copy(name = clean, description = newDescription.trim()))
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            if (_activeProjectId.value == projectId) {
                _activeProjectId.value = null
            }
            repository.deleteProject(projectId)
        }
    }

    fun moveConversationToProject(conversationId: String, projectId: String?) {
        viewModelScope.launch {
            repository.assignConversationToProject(conversationId, projectId)
        }
    }

    // --- Conversations ---
    fun selectConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
    }

    fun startNewConversation(agentEnabled: Boolean = false, projectId: String? = _activeProjectId.value) {
        viewModelScope.launch {
            val s = settings.value
            val conv = repository.createConversation(
                title = if (s.language == AppLanguage.PERSIAN) "گفتگوی جدید" else "New Chat",
                providerId = s.defaultProviderId,
                modelId = s.defaultModelId,
                agentEnabled = agentEnabled,
                projectId = projectId,
            )
            _activeConversationId.value = conv.id
        }
    }

    fun renameConversation(conv: Conversation, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { repository.updateConversation(conv.copy(title = clean)) }
    }

    fun togglePinConversation(conv: Conversation) {
        viewModelScope.launch { repository.updateConversation(conv.copy(isPinned = !conv.isPinned)) }
    }

    fun setConversationProviderAndModel(providerId: String, modelId: String) {
        viewModelScope.launch {
            val currentId = _activeConversationId.value
            val conv = conversations.value.firstOrNull { it.id == currentId }
            if (conv != null) {
                repository.updateConversation(conv.copy(providerId = providerId, modelId = modelId))
            }
            repository.settingsRepository.updateDefaultProviderAndModel(providerId, modelId)
        }
    }

    fun toggleActiveConversationAgentMode() {
        viewModelScope.launch {
            val currentId = _activeConversationId.value
            val conv = conversations.value.firstOrNull { it.id == currentId }
            if (conv != null) {
                repository.updateConversation(conv.copy(agentEnabled = !conv.agentEnabled))
            }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (_activeConversationId.value == conversationId) {
                _activeConversationId.value = null
            }
            repository.deleteConversation(conversationId)
        }
    }

    fun clearActiveConversation() {
        val id = _activeConversationId.value ?: return
        viewModelScope.launch { repository.clearConversationMessages(id) }
    }

    fun deleteAllConversations() {
        viewModelScope.launch {
            _activeConversationId.value = null
            repository.deleteAllConversations()
        }
    }

    // --- Chat Sending / Streaming / Agent ---
    fun sendMessage(prompt: String, attachments: List<MessageAttachment>, forceAgentMode: Boolean? = null) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() && attachments.isEmpty()) return
        if (_isGenerating.value) return

        activeGenerationJob = viewModelScope.launch {
            val s = settings.value
            val currentId = _activeConversationId.value
            val existingConv = if (currentId != null) {
                conversations.value.firstOrNull { it.id == currentId } ?: repository.getConversationOnce(currentId)
            } else {
                null
            }
            val conv = existingConv ?: repository.createConversation(
                title = deriveTitle(trimmed, attachments),
                providerId = s.defaultProviderId,
                modelId = s.defaultModelId,
                agentEnabled = forceAgentMode ?: false,
                projectId = _activeProjectId.value,
            ).also { _activeConversationId.value = it.id }

            val existingMsgs = repository.getMessagesOnce(conv.id)
            val effectiveConv = if (existingMsgs.isEmpty() && (conv.title == "New Chat" || conv.title == "گفتگوی جدید")) {
                val retitled = conv.copy(title = deriveTitle(trimmed, attachments))
                repository.updateConversation(retitled)
                retitled
            } else {
                conv
            }

            val userMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                conversationId = effectiveConv.id,
                role = MessageRole.USER,
                content = trimmed,
                attachments = attachments,
                timestampMs = System.currentTimeMillis(),
            )
            repository.upsertMessage(userMsg)

            val history = (existingMsgs + userMsg).takeLast(s.maxContextMessages)
            executeAssistantTurn(effectiveConv, history)
        }
    }

    fun regenerateLastResponse() {
        if (_isGenerating.value) return
        val currentId = _activeConversationId.value ?: return

        activeGenerationJob = viewModelScope.launch {
            val conv = conversations.value.firstOrNull { it.id == currentId }
                ?: repository.getConversationOnce(currentId)
                ?: return@launch
            val msgs = repository.getMessagesOnce(conv.id)
            val lastUserIdx = msgs.indexOfLast { it.role == MessageRole.USER }
            if (lastUserIdx < 0) return@launch

            val afterUser = msgs.drop(lastUserIdx + 1)
            afterUser.firstOrNull()?.let { firstAfter ->
                repository.deleteMessagesFrom(conv.id, firstAfter.timestampMs)
            }
            val trimmedHistory = msgs.take(lastUserIdx + 1).takeLast(settings.value.maxContextMessages)
            executeAssistantTurn(conv, trimmedHistory)
        }
    }

    fun editAndResend(message: ChatMessage, newContent: String) {
        if (_isGenerating.value) return
        val clean = newContent.trim()
        if (clean.isEmpty()) return
        val conv = conversations.value.firstOrNull { it.id == message.conversationId } ?: return

        activeGenerationJob = viewModelScope.launch {
            val msgs = repository.getMessagesOnce(conv.id)
            val idx = msgs.indexOfFirst { it.id == message.id }
            if (idx < 0) return@launch

            repository.deleteMessagesFrom(conv.id, message.timestampMs)
            val updatedUser = message.copy(content = clean, timestampMs = System.currentTimeMillis())
            repository.upsertMessage(updatedUser)
            val history = (msgs.take(idx) + updatedUser).takeLast(settings.value.maxContextMessages)
            executeAssistantTurn(conv, history)
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        val partial = _streamingMessage.value
        if (partial != null) {
            viewModelScope.launch {
                repository.upsertMessage(partial.copy(isStreaming = false))
                _streamingMessage.value = null
                _isGenerating.value = false
            }
        } else {
            _isGenerating.value = false
        }
        _pendingToolApproval.value?.let {
            it.deferred.complete(false)
            _pendingToolApproval.value = null
        }
    }

    fun respondToToolApproval(approved: Boolean) {
        val pending = _pendingToolApproval.value ?: return
        pending.deferred.complete(approved)
        _pendingToolApproval.value = null
    }

    private suspend fun executeAssistantTurn(conv: Conversation, history: List<ChatMessage>) {
        _isGenerating.value = true
        val s = settings.value
        val allProviders = providers.value
        val preferredProviderId = conv.providerId ?: s.defaultProviderId
        val preferredModelId = conv.modelId ?: s.defaultModelId

        val candidates = repository.router.resolveCandidates(
            preferredProviderId = preferredProviderId,
            preferredModelId = preferredModelId,
            allProviders = allProviders,
            strategy = s.routingStrategy,
            autoFailover = s.autoFailover,
        )

        if (candidates.isEmpty()) {
            val errMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                conversationId = conv.id,
                role = MessageRole.ASSISTANT,
                content = if (s.language == AppLanguage.PERSIAN) {
                    "هیچ ارائه‌دهنده فعالی با کلید API معتبر یافت نشد. لطفاً در بخش «ارائه‌دهندگان» کلید خود را وارد کنید."
                } else {
                    "No enabled provider with a configured API key was found. Open Providers to add your key."
                },
                isError = true,
                timestampMs = System.currentTimeMillis(),
            )
            repository.upsertMessage(errMsg)
            _isGenerating.value = false
            return
        }

        val attachmentsInContext = history.flatMap { it.attachments }
        val assistantMsgId = UUID.randomUUID().toString()
        var finalError: String? = null
        var succeeded = false

        for (candidate in candidates) {
            val connector = repository.providerFactory.connectorFor(candidate.provider.protocol)
            val maxAttempts = 1 + s.maxRetries.coerceIn(0, 3)

            for (attempt in 1..maxAttempts) {
                val contentBuilder = StringBuilder()
                val reasoningBuilder = StringBuilder()
                val toolRecords = mutableListOf<ToolExecutionRecord>()
                var latestUsage: UsageMetrics? = null
                var attemptError: AgentStreamUpdate.Failed? = null

                _streamingMessage.value = ChatMessage(
                    id = assistantMsgId,
                    conversationId = conv.id,
                    role = MessageRole.ASSISTANT,
                    content = "",
                    providerId = candidate.provider.id,
                    providerName = candidate.provider.name,
                    modelId = candidate.modelId,
                    isStreaming = true,
                    timestampMs = System.currentTimeMillis(),
                )

                val permissionRequester = ToolPermissionRequester { toolName, argsJson ->
                    val deferred = CompletableDeferred<Boolean>()
                    _pendingToolApproval.value = PendingToolApproval(toolName, argsJson, deferred)
                    deferred.await()
                }

                agentEngine.runAgentTurn(
                    conversationId = conv.id,
                    connector = connector,
                    provider = candidate.provider,
                    modelId = candidate.modelId,
                    apiKey = candidate.apiKey,
                    history = history,
                    attachmentsInContext = attachmentsInContext,
                    agentSettings = s.agentSettings,
                    agentEnabled = conv.agentEnabled,
                    maxTokens = minOf(s.defaultMaxOutputTokens, candidate.provider.maxOutputTokens),
                    temperature = candidate.provider.temperature,
                    permissionRequester = permissionRequester,
                ).collect { update ->
                    when (update) {
                        is AgentStreamUpdate.ContentDelta -> {
                            contentBuilder.append(update.text)
                            _streamingMessage.update { cur ->
                                cur?.copy(content = contentBuilder.toString())
                            }
                        }
                        is AgentStreamUpdate.ReasoningDelta -> {
                            reasoningBuilder.append(update.text)
                            _streamingMessage.update { cur ->
                                cur?.copy(reasoningContent = reasoningBuilder.toString())
                            }
                        }
                        is AgentStreamUpdate.ToolRecordAdded -> {
                            toolRecords.add(update.record)
                            _streamingMessage.update { cur ->
                                cur?.copy(toolRecords = toolRecords.toList())
                            }
                        }
                        is AgentStreamUpdate.UsageUpdated -> {
                            latestUsage = update.usage
                            _streamingMessage.update { cur ->
                                cur?.copy(usage = update.usage)
                            }
                        }
                        is AgentStreamUpdate.LogRecorded -> {
                            repository.recordAgentLog(update.log)
                        }
                        is AgentStreamUpdate.Failed -> {
                            attemptError = update
                        }
                        AgentStreamUpdate.Completed -> Unit
                    }
                }

                if (attemptError == null) {
                    repository.updateProviderHealth(candidate.provider.id, ProviderHealthStatus.HEALTHY, null)
                    val modelInfo = models.value.firstOrNull {
                        it.providerId == candidate.provider.id && it.id == candidate.modelId
                    }
                    val enrichedUsage = enrichUsageWithCost(latestUsage, modelInfo)
                    val finalized = ChatMessage(
                        id = assistantMsgId,
                        conversationId = conv.id,
                        role = MessageRole.ASSISTANT,
                        content = contentBuilder.toString(),
                        reasoningContent = reasoningBuilder.toString().takeIf { it.isNotBlank() },
                        providerId = candidate.provider.id,
                        providerName = candidate.provider.name,
                        modelId = candidate.modelId,
                        toolRecords = toolRecords.toList(),
                        usage = enrichedUsage,
                        isError = false,
                        isStreaming = false,
                        timestampMs = System.currentTimeMillis(),
                    )
                    repository.upsertMessage(finalized)
                    if (enrichedUsage != null && (enrichedUsage.inputTokens != null || enrichedUsage.outputTokens != null)) {
                        repository.recordUsage(
                            provider = candidate.provider,
                            modelId = candidate.modelId,
                            inputTokens = enrichedUsage.inputTokens ?: 0,
                            outputTokens = enrichedUsage.outputTokens ?: 0,
                            totalTokens = enrichedUsage.totalTokens ?: ((enrichedUsage.inputTokens ?: 0) + (enrichedUsage.outputTokens ?: 0)),
                            providerReportedCost = if (enrichedUsage.pricingSource == PricingSource.PROVIDER_API) enrichedUsage.costUsd else null,
                            modelPricing = modelInfo,
                        )
                    }
                    succeeded = true
                    break
                } else {
                    val err = attemptError!!
                    val nextHealth = if (err.isRateLimit || err.isQuota) ProviderHealthStatus.DEGRADED else ProviderHealthStatus.UNREACHABLE
                    repository.updateProviderHealth(candidate.provider.id, nextHealth, err.errorMessage)
                    finalError = "${candidate.provider.name} (${candidate.modelId}): ${err.errorMessage}"
                    if (err.isQuota) break // Don't retry quota exhaustion on same provider
                }
            }
            if (succeeded) break
        }

        if (!succeeded) {
            repository.upsertMessage(
                ChatMessage(
                    id = assistantMsgId,
                    conversationId = conv.id,
                    role = MessageRole.ASSISTANT,
                    content = finalError ?: "Request failed.",
                    isError = true,
                    isStreaming = false,
                    timestampMs = System.currentTimeMillis(),
                )
            )
        }

        _streamingMessage.value = null
        _isGenerating.value = false
    }

    private fun enrichUsageWithCost(usage: UsageMetrics?, modelInfo: AiModelInfo?): UsageMetrics? {
        if (usage == null) return null
        if (usage.pricingSource == PricingSource.PROVIDER_API && usage.costUsd != null) return usage
        val inPrice = modelInfo?.pricing?.inputPerMillionUsd
        val outPrice = modelInfo?.pricing?.outputPerMillionUsd
        return if (inPrice != null && outPrice != null && usage.inputTokens != null && usage.outputTokens != null) {
            val est = (usage.inputTokens / 1_000_000.0) * inPrice + (usage.outputTokens / 1_000_000.0) * outPrice
            usage.copy(costUsd = est, pricingSource = PricingSource.ESTIMATED)
        } else {
            usage
        }
    }

    // --- Providers & Models ---
    fun saveProvider(provider: ProviderConfig, apiKey: String?) {
        viewModelScope.launch {
            repository.saveProvider(provider, apiKey)
            refreshConfiguredKeys()
        }
    }

    fun deleteProvider(providerId: String) {
        viewModelScope.launch {
            repository.deleteProvider(providerId)
            refreshConfiguredKeys()
        }
    }

    fun deleteProviderKey(providerId: String) {
        viewModelScope.launch {
            repository.secureKeyStore.deleteApiKey(providerId)
            refreshConfiguredKeys()
        }
    }

    fun setDefaultProvider(provider: ProviderConfig) {
        viewModelScope.launch { repository.setDefaultProvider(provider) }
    }

    fun setProviderDefaultModel(provider: ProviderConfig, modelId: String) {
        viewModelScope.launch {
            repository.setProviderDefaultModel(provider, modelId)
            val msg = if (settings.value.language == AppLanguage.PERSIAN) {
                "مدل پیش‌فرض ${provider.name} روی $modelId ذخیره شد."
            } else {
                "${provider.name} default model saved: $modelId"
            }
            _statusBanner.value = msg
        }
    }

    fun toggleProviderEnabled(provider: ProviderConfig) {
        viewModelScope.launch {
            repository.saveProvider(provider.copy(isEnabled = !provider.isEnabled), null)
        }
    }

    fun testProviderConnection(provider: ProviderConfig) {
        viewModelScope.launch {
            _testingProviderId.value = provider.id
            val result = repository.testProviderConnection(provider)
            _lastTestResult.value = provider.id to result
            _testingProviderId.value = null
        }
    }

    fun refreshModels(provider: ProviderConfig) {
        viewModelScope.launch {
            _testingProviderId.value = provider.id
            val res = repository.refreshModelsForProvider(provider)
            _statusBanner.value = if (res.isSuccess) {
                "${provider.name}: ${res.getOrNull()?.size ?: 0} models fetched"
            } else {
                res.exceptionOrNull()?.message ?: "Failed to fetch models"
            }
            _testingProviderId.value = null
        }
    }

    fun addManualModel(provider: ProviderConfig, modelId: String) {
        viewModelScope.launch { repository.addManualModel(provider, modelId) }
    }

    // --- Custom Agent Tools ---
    fun addCustomWebhookTool(name: String, description: String, webhookUrl: String) {
        viewModelScope.launch { repository.addCustomWebhookTool(name, description, webhookUrl) }
    }

    fun deleteCustomTool(name: String) {
        viewModelScope.launch { repository.deleteCustomTool(name) }
    }

    // --- Multi-Model Comparison ---
    fun runComparison(prompt: String, targets: List<Pair<ProviderConfig, AiModelInfo>>) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || targets.isEmpty()) return
        activeComparisonJob?.cancel()
        _isComparing.value = true

        val initialPanels = targets.map { (provider, model) ->
            ComparisonPanelState(
                id = "${provider.id}::${model.id}",
                provider = provider,
                model = model,
                isStreaming = true,
            )
        }
        _comparisonPanels.value = initialPanels

        activeComparisonJob = viewModelScope.launch {
            val s = settings.value
            val jobs = initialPanels.map { panel ->
                async {
                    val startMs = System.currentTimeMillis()
                    val apiKey = repository.secureKeyStore.getApiKey(panel.provider.id)
                    if (panel.provider.requiresApiKey && apiKey.isNullOrBlank()) {
                        updatePanel(panel.id) {
                            it.copy(isStreaming = false, error = "API key missing for ${panel.provider.name}")
                        }
                        return@async
                    }
                    val connector = repository.providerFactory.connectorFor(panel.provider.protocol)
                    val request = ChatRequest(
                        provider = panel.provider,
                        modelId = panel.model.id,
                        apiKey = apiKey,
                        messages = listOf(
                            ChatMessage(
                                id = UUID.randomUUID().toString(),
                                conversationId = "compare",
                                role = MessageRole.USER,
                                content = cleanPrompt,
                            )
                        ),
                        systemPrompt = s.agentSettings.systemPrompt,
                        maxTokens = minOf(s.defaultMaxOutputTokens, panel.provider.maxOutputTokens),
                        temperature = panel.provider.temperature,
                    )
                    val buf = StringBuilder()
                    var latestUsage: UsageMetrics? = null
                    var errMsg: String? = null
                    connector.streamChat(request).collect { ev ->
                        when (ev) {
                            is StreamEvent.ContentDelta -> {
                                buf.append(ev.text)
                                updatePanel(panel.id) { it.copy(content = buf.toString()) }
                            }
                            is StreamEvent.UsageUpdate -> {
                                latestUsage = ev.usage
                                updatePanel(panel.id) { it.copy(usage = ev.usage) }
                            }
                            is StreamEvent.Error -> {
                                errMsg = ev.message
                            }
                            else -> Unit
                        }
                    }
                    val latency = System.currentTimeMillis() - startMs
                    updatePanel(panel.id) {
                        it.copy(
                            isStreaming = false,
                            error = errMsg,
                            latencyMs = latency,
                            usage = enrichUsageWithCost(latestUsage, panel.model),
                        )
                    }
                }
            }
            jobs.awaitAll()
            _isComparing.value = false
        }
    }

    fun adoptComparisonPanel(prompt: String, panel: ComparisonPanelState) {
        viewModelScope.launch {
            val conv = repository.createConversation(
                title = deriveTitle(prompt, emptyList()),
                providerId = panel.provider.id,
                modelId = panel.model.id,
                agentEnabled = false,
            )
            val now = System.currentTimeMillis()
            repository.upsertMessage(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    conversationId = conv.id,
                    role = MessageRole.USER,
                    content = prompt,
                    timestampMs = now,
                )
            )
            repository.upsertMessage(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    conversationId = conv.id,
                    role = MessageRole.ASSISTANT,
                    content = panel.content,
                    providerId = panel.provider.id,
                    providerName = panel.provider.name,
                    modelId = panel.model.id,
                    usage = panel.usage,
                    timestampMs = now + 1,
                )
            )
            _activeConversationId.value = conv.id
        }
    }

    private fun updatePanel(id: String, transform: (ComparisonPanelState) -> ComparisonPanelState) {
        _comparisonPanels.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
    }

    // --- Export / Import ---
    suspend fun exportAllConversations(): String = repository.exportAllConversationsJson()

    suspend fun exportConversation(conversationId: String): String =
        repository.exportSingleConversationJson(conversationId)

    suspend fun importConversations(rawJson: String): Result<Int> =
        runCatching { repository.importConversationsJson(rawJson) }

    private fun deriveTitle(text: String, attachments: List<MessageAttachment>): String {
        val raw = text.ifBlank { attachments.firstOrNull()?.name.orEmpty() }
        val clean = raw.replace('\n', ' ').trim()
        return if (clean.length > 42) clean.take(40) + "…" else clean.ifBlank { "New Chat" }
    }

    fun listBuiltInAndCustomTools(): List<AgentToolDefinition> = repository.toolRegistry.allDefinitions()

    companion object {
        fun factory(repository: AppRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    MainViewModel(repository) as T
            }
    }
}
