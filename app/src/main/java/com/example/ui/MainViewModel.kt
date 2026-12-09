package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.agent.engine.AgentEngine
import com.example.agent.engine.AgentStreamUpdate
import com.example.agent.engine.ToolPermissionRequester
import com.example.chat.ChatContextBuilder
import com.example.core.security.ApiKeyMasker
import com.example.data.repository.AppRepository
import com.example.domain.model.AgentLogEntry
import com.example.domain.model.AgentSettings
import com.example.domain.model.AgentToolDefinition
import com.example.domain.model.AiModelInfo
import com.example.domain.model.AppSettings
import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.DeviceTimeContext
import com.example.domain.model.MessageAttachment
import com.example.domain.model.MessageRole
import com.example.domain.model.PricingSource
import com.example.domain.model.Project
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ProviderHealthStatus
import com.example.domain.model.ReasoningConfiguration
import com.example.domain.model.ReasoningEffort
import com.example.domain.model.ReasoningMetadata
import com.example.domain.model.RoutingStrategy
import com.example.domain.model.BuiltInSearchEngineDefaults
import com.example.domain.model.EngineConnectivityTestResult
import com.example.domain.model.SearchCitation
import com.example.domain.model.SearchEngineConfig
import com.example.domain.model.SearchEngineId
import com.example.domain.model.SearchEngineStatusInfo
import com.example.domain.model.SearchEngineTestStatus
import com.example.domain.model.SearchEngineUiState
import com.example.domain.model.SearchSelectionMode
import com.example.domain.model.StreamEvent
import com.example.domain.model.ToolExecutionRecord
import com.example.domain.model.UsageMetrics
import com.example.domain.model.UsageRecord
import com.example.domain.model.WebSearchMetadata
import com.example.domain.model.LocalStorageSummary
import com.example.domain.model.ReportCategory
import com.example.domain.model.ReportSubmissionResult
import com.example.domain.model.UpdateAvailabilityStatus
import com.example.domain.model.UpdateCheckState
import com.example.localization.AppLanguage
import com.example.localization.complianceStringsForLanguage
import com.example.localization.updateStringsForLanguage
import com.example.providers.interfaces.ChatRequest
import com.example.providers.interfaces.TestConnectionResult
import com.example.reasoning.ReasoningCapabilityInfo
import com.example.ui.components.ReportDialogState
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

    // --- Composer Mode States (Web Search, Deep Reasoning, Current Time) ---
    private val _webSearchEnabled = MutableStateFlow(false)
    val webSearchEnabled: StateFlow<Boolean> = _webSearchEnabled.asStateFlow()

    private val _selectedSearchEngine = MutableStateFlow<SearchEngineId?>(null)
    val selectedSearchEngine: StateFlow<SearchEngineId> = combine(
        _selectedSearchEngine,
        settings,
    ) { overrideEngine, currentSettings ->
        overrideEngine ?: currentSettings.defaultSearchEngine
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SearchEngineId.AUTOMATIC)

    private val _deepReasoningEnabled = MutableStateFlow(false)
    val deepReasoningEnabled: StateFlow<Boolean> = _deepReasoningEnabled.asStateFlow()

    private val _reasoningEffort = MutableStateFlow(ReasoningEffort.STANDARD)
    val reasoningEffort: StateFlow<ReasoningEffort> = _reasoningEffort.asStateFlow()

    private val _includeCurrentTime = MutableStateFlow<Boolean?>(null)
    val includeCurrentTime: StateFlow<Boolean> = combine(
        _includeCurrentTime,
        settings,
    ) { overrideTime, currentSettings ->
        overrideTime ?: currentSettings.alwaysIncludeCurrentTime
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _isSearchingWeb = MutableStateFlow(false)
    val isSearchingWeb: StateFlow<Boolean> = _isSearchingWeb.asStateFlow()

    private val _searchActivityLabel = MutableStateFlow<String?>(null)
    val searchActivityLabel: StateFlow<String?> = _searchActivityLabel.asStateFlow()

    private val _searchKeyChangeTrigger = MutableStateFlow(0)

    private val _searchEngineStatuses = MutableStateFlow<List<SearchEngineStatusInfo>>(emptyList())
    val searchEngineStatuses: StateFlow<List<SearchEngineStatusInfo>> = _searchEngineStatuses.asStateFlow()

    val searchEngineConfigs: StateFlow<List<SearchEngineConfig>> = repository.searchEnginesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _searchEngineUiStates = MutableStateFlow<List<SearchEngineUiState>>(emptyList())
    val searchEngineUiStates: StateFlow<List<SearchEngineUiState>> = _searchEngineUiStates.asStateFlow()

    private val _testingSearchEngineId = MutableStateFlow<String?>(null)
    val testingSearchEngineId: StateFlow<String?> = _testingSearchEngineId.asStateFlow()

    private val _searchSelectionModeOverride = MutableStateFlow<SearchSelectionMode?>(null)
    val searchSelectionMode: StateFlow<SearchSelectionMode> = combine(
        _searchSelectionModeOverride,
        settings,
    ) { ov, s -> ov ?: s.searchSelectionMode }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SearchSelectionMode.AUTO)

    private val _selectedSearchEngineIdsOverride = MutableStateFlow<Set<String>?>(null)
    val selectedSearchEngineIds: StateFlow<Set<String>> = combine(
        _selectedSearchEngineIdsOverride,
        settings,
    ) { ov, s -> ov ?: s.selectedSearchEngineIds }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val _storageSummary = MutableStateFlow(LocalStorageSummary())
    val storageSummary: StateFlow<LocalStorageSummary> = _storageSummary.asStateFlow()

    private val _isCleaningData = MutableStateFlow(false)
    val isCleaningData: StateFlow<Boolean> = _isCleaningData.asStateFlow()

    private val _reportDialogState = MutableStateFlow<ReportDialogState>(ReportDialogState.Idle)
    val reportDialogState: StateFlow<ReportDialogState> = _reportDialogState.asStateFlow()

    val updateState: StateFlow<UpdateCheckState> =
        repository.appUpdateManager?.state ?: MutableStateFlow(UpdateCheckState()).asStateFlow()

    val activeReasoningCapability: StateFlow<ReasoningCapabilityInfo?> = combine(
        conversations,
        _activeConversationId,
        providers,
        models,
        settings,
    ) { convList, activeConvId, provList, modelList, curSettings ->
        val activeConv = convList.firstOrNull { it.id == activeConvId }
        val pId = activeConv?.providerId ?: curSettings.defaultProviderId
        val mId = activeConv?.modelId ?: curSettings.defaultModelId
        val prov = provList.firstOrNull { it.id == pId } ?: return@combine null
        val mInfo = modelList.firstOrNull { it.providerId == pId && it.id == mId }
        repository.reasoningManager.inspectCapability(prov, mId, mInfo)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var activeGenerationJob: Job? = null
    private var activeComparisonJob: Job? = null

    init {
        viewModelScope.launch {
            repository.initializeDefaultsIfNeeded()
            refreshConfiguredKeys()
            refreshStorageSummary()
        }
        viewModelScope.launch {
            repository.appUpdateManager?.initializeAndCheckOnStartupIfEligible()
        }
        viewModelScope.launch {
            combine(
                settings,
                conversations,
                _activeConversationId,
                providers,
                _configuredKeyProviderIds,
                _searchKeyChangeTrigger,
            ) { arr ->
                val curSettings = arr[0] as AppSettings
                @Suppress("UNCHECKED_CAST")
                val convList = arr[1] as List<Conversation>
                val activeConvId = arr[2] as String?
                @Suppress("UNCHECKED_CAST")
                val provList = arr[3] as List<ProviderConfig>
                @Suppress("UNCHECKED_CAST")
                val configuredIds = arr[4] as Set<String>
                val activeConv = convList.firstOrNull { it.id == activeConvId }
                val pId = activeConv?.providerId ?: curSettings.defaultProviderId
                val mId = activeConv?.modelId ?: curSettings.defaultModelId
                val activeProv = provList.firstOrNull { it.id == pId }
                repository.searchEngineSelector.evaluateAllStatuses(
                    customSearchUrl = curSettings.customSearchUrl,
                    activeProvider = activeProv,
                    activeModelId = mId,
                    configuredProviderKeyIds = configuredIds,
                )
            }.collect { statuses ->
                _searchEngineStatuses.value = statuses
            }
        }
        viewModelScope.launch {
            combine(
                searchEngineConfigs,
                settings,
                conversations,
                _activeConversationId,
                providers,
                _configuredKeyProviderIds,
                _searchKeyChangeTrigger,
            ) { arr ->
                @Suppress("UNCHECKED_CAST")
                val engineConfigs = arr[0] as List<SearchEngineConfig>
                val curSettings = arr[1] as AppSettings
                @Suppress("UNCHECKED_CAST")
                val convList = arr[2] as List<Conversation>
                val activeConvId = arr[3] as String?
                @Suppress("UNCHECKED_CAST")
                val provList = arr[4] as List<ProviderConfig>
                @Suppress("UNCHECKED_CAST")
                val configuredIds = arr[5] as Set<String>
                val activeConv = convList.firstOrNull { it.id == activeConvId }
                val pId = activeConv?.providerId ?: curSettings.defaultProviderId
                val mId = activeConv?.modelId ?: curSettings.defaultModelId
                val activeProv = provList.firstOrNull { it.id == pId }
                repository.webSearchManager.orchestrator.evaluateUiStates(
                    engines = engineConfigs,
                    activeProvider = activeProv,
                    activeModelId = mId,
                    configuredProviderKeyIds = configuredIds,
                )
            }.collect { uiStates ->
                _searchEngineUiStates.value = uiStates
            }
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

    // --- Web Search, Deep Reasoning, Current Time Settings & Toggles ---
    fun toggleWebSearch() {
        _webSearchEnabled.value = !_webSearchEnabled.value
    }

    fun selectSearchEngine(engineId: SearchEngineId) {
        _selectedSearchEngine.value = engineId
        if (engineId == SearchEngineId.AUTOMATIC) {
            _searchSelectionModeOverride.value = SearchSelectionMode.AUTO
            _selectedSearchEngineIdsOverride.value = emptySet()
            viewModelScope.launch {
                repository.settingsRepository.updateMultiEngineSearchSelection(SearchSelectionMode.AUTO, emptySet())
            }
        } else {
            val mappedId = BuiltInSearchEngineDefaults.mapLegacyIdToBuiltInEngineId(engineId)
            if (mappedId != null) {
                val ids = setOf(mappedId)
                _searchSelectionModeOverride.value = SearchSelectionMode.SINGLE
                _selectedSearchEngineIdsOverride.value = ids
                viewModelScope.launch {
                    repository.settingsRepository.updateMultiEngineSearchSelection(SearchSelectionMode.SINGLE, ids)
                }
            }
        }
        if (!_webSearchEnabled.value) {
            _webSearchEnabled.value = true
        }
    }

    fun selectMultiSearchMode(mode: SearchSelectionMode, engineIds: Set<String>) {
        _searchSelectionModeOverride.value = mode
        _selectedSearchEngineIdsOverride.value = engineIds
        if (!_webSearchEnabled.value) {
            _webSearchEnabled.value = true
        }
        viewModelScope.launch {
            repository.settingsRepository.updateMultiEngineSearchSelection(mode, engineIds)
        }
    }

    fun toggleDeepReasoning() {
        _deepReasoningEnabled.value = !_deepReasoningEnabled.value
    }

    fun setReasoningEffort(effort: ReasoningEffort) {
        _reasoningEffort.value = effort
        if (!_deepReasoningEnabled.value) {
            _deepReasoningEnabled.value = true
        }
    }

    fun toggleIncludeCurrentTime() {
        val current = includeCurrentTime.value
        _includeCurrentTime.value = !current
    }

    fun updateSearchSettings(
        defaultEngine: SearchEngineId,
        fallbackEnabled: Boolean,
        fetchPageContent: Boolean,
        customSearchUrl: String,
    ) {
        viewModelScope.launch {
            repository.settingsRepository.updateSearchSettings(
                defaultEngine = defaultEngine,
                fallbackEnabled = fallbackEnabled,
                fetchPageContent = fetchPageContent,
                customSearchUrl = customSearchUrl,
            )
            _selectedSearchEngine.value = defaultEngine
            _searchKeyChangeTrigger.update { it + 1 }
        }
    }

    fun updateGlobalSearchPolicy(
        fallbackEnabled: Boolean,
        fetchPageContent: Boolean,
        timeoutSeconds: Int,
        maxRetries: Int,
        maxResults: Int,
        language: String,
    ) {
        viewModelScope.launch {
            repository.settingsRepository.updateSearchSettings(
                defaultEngine = settings.value.defaultSearchEngine,
                fallbackEnabled = fallbackEnabled,
                fetchPageContent = fetchPageContent,
                customSearchUrl = settings.value.customSearchUrl,
            )
            repository.settingsRepository.updateGlobalSearchExecutionPolicy(
                timeoutSeconds = timeoutSeconds,
                maxRetries = maxRetries,
                maxResults = maxResults,
                languageCode = language,
            )
            _statusBanner.value = if (settings.value.language == AppLanguage.PERSIAN) {
                "تنظیمات اجرای جستجو ذخیره شد."
            } else {
                "Search execution settings saved."
            }
        }
    }

    fun saveSearchEngineConfig(
        config: SearchEngineConfig,
        apiKey: String?,
        secondaryId: String? = null,
    ) {
        viewModelScope.launch {
            repository.saveSearchEngineConfig(config, apiKey, secondaryId)
            _searchKeyChangeTrigger.update { it + 1 }
            _statusBanner.value = if (settings.value.language == AppLanguage.PERSIAN) {
                "موتور جستجو ذخیره شد: ${config.name}"
            } else {
                "Saved search engine: ${config.name}"
            }
        }
    }

    fun deleteCustomSearchEngine(engineId: String) {
        viewModelScope.launch {
            repository.deleteCustomSearchEngine(engineId)
            val remaining = selectedSearchEngineIds.value - engineId
            if (remaining != selectedSearchEngineIds.value) {
                _selectedSearchEngineIdsOverride.value = remaining
                repository.settingsRepository.updateMultiEngineSearchSelection(searchSelectionMode.value, remaining)
            }
            _searchKeyChangeTrigger.update { it + 1 }
        }
    }

    fun toggleSearchEngineEnabled(engineId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleSearchEngineEnabled(engineId, enabled)
            _searchKeyChangeTrigger.update { it + 1 }
        }
    }

    fun setDefaultSearchEngineConfig(engineId: String) {
        viewModelScope.launch {
            repository.setDefaultSearchEngineConfig(engineId)
            _searchKeyChangeTrigger.update { it + 1 }
        }
    }

    fun moveSearchEnginePriority(engineId: String, moveUp: Boolean) {
        viewModelScope.launch {
            repository.moveSearchEnginePriority(engineId, moveUp)
        }
    }

    fun duplicateSearchEngine(config: SearchEngineConfig) {
        viewModelScope.launch {
            val copy = repository.duplicateSearchEngine(config)
            _searchKeyChangeTrigger.update { it + 1 }
            _statusBanner.value = if (settings.value.language == AppLanguage.PERSIAN) {
                "موتور کپی شد: ${copy.name}"
            } else {
                "Duplicated engine: ${copy.name}"
            }
        }
    }

    fun restoreBuiltInSearchEngines() {
        viewModelScope.launch {
            repository.restoreBuiltInSearchEngines()
            _searchKeyChangeTrigger.update { it + 1 }
            _statusBanner.value = if (settings.value.language == AppLanguage.PERSIAN) {
                "تنظیمات پیش‌فرض موتورهای داخلی بازیابی شد."
            } else {
                "Built-in search engines restored to defaults."
            }
        }
    }

    fun testSearchEngineConnectivity(config: SearchEngineConfig) {
        viewModelScope.launch {
            _testingSearchEngineId.value = config.id
            val result: EngineConnectivityTestResult = repository.testSearchEngineConnectivity(config)
            _testingSearchEngineId.value = null
            _searchKeyChangeTrigger.update { it + 1 }
            _statusBanner.value = if (result.success) {
                if (settings.value.language == AppLanguage.PERSIAN) {
                    "${config.name}: اتصال موفق (${result.resultCount} نتیجه · ${result.latencyMs}ms)"
                } else {
                    "${config.name}: OK (${result.resultCount} results · ${result.latencyMs}ms)"
                }
            } else {
                val codeText = result.httpCode?.let { "HTTP $it · " }.orEmpty()
                "${config.name}: $codeText${result.errorMessage ?: result.status.name}"
            }
        }
    }

    suspend fun getMaskedSearchEngineKey(config: SearchEngineConfig): String =
        repository.getMaskedSearchEngineKey(config)

    fun deleteSearchEngineKey(config: SearchEngineConfig) {
        viewModelScope.launch {
            repository.deleteSearchEngineKey(config)
            _searchKeyChangeTrigger.update { it + 1 }
        }
    }

    suspend fun exportCustomSearchEnginesJson(): String =
        repository.exportCustomSearchEnginesJson()

    fun importCustomSearchEnginesJson(rawJson: String) {
        viewModelScope.launch {
            val res = repository.importCustomSearchEnginesJson(rawJson)
            _searchKeyChangeTrigger.update { it + 1 }
            _statusBanner.value = res.fold(
                onSuccess = { count ->
                    if (settings.value.language == AppLanguage.PERSIAN) {
                        "$count موتور جستجو وارد شد."
                    } else {
                        "Imported $count search engine(s)."
                    }
                },
                onFailure = { err ->
                    err.message ?: "Import failed"
                },
            )
        }
    }

    fun updateAutoSelectReasoningModel(enabled: Boolean) {
        viewModelScope.launch {
            repository.settingsRepository.updateAutoSelectReasoningModel(enabled)
        }
    }

    fun updateAlwaysIncludeCurrentTime(enabled: Boolean) {
        viewModelScope.launch {
            repository.settingsRepository.updateAlwaysIncludeCurrentTime(enabled)
            _includeCurrentTime.value = enabled
        }
    }

    fun saveSearchCredentials(engineId: SearchEngineId, apiKey: String?, secondaryId: String? = null) {
        viewModelScope.launch {
            if (!apiKey.isNullOrBlank()) {
                repository.saveSearchApiKey(engineId, apiKey)
            }
            if (engineId == SearchEngineId.GOOGLE_CSE && !secondaryId.isNullOrBlank()) {
                repository.saveGoogleCseId(secondaryId)
            }
            _searchKeyChangeTrigger.update { it + 1 }
        }
    }

    fun deleteSearchCredentials(engineId: SearchEngineId) {
        viewModelScope.launch {
            repository.deleteSearchApiKey(engineId)
            _searchKeyChangeTrigger.update { it + 1 }
        }
    }

    suspend fun getMaskedSearchApiKey(engineId: SearchEngineId): String =
        repository.getMaskedSearchApiKey(engineId)

    suspend fun getMaskedGoogleCseId(): String =
        repository.getMaskedGoogleCseId()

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
            refreshStorageSummary()
        }
    }

    fun clearActiveConversation() {
        val id = _activeConversationId.value ?: return
        viewModelScope.launch {
            repository.clearConversationMessages(id)
            refreshStorageSummary()
        }
    }

    fun deleteAllConversations() {
        viewModelScope.launch {
            _activeConversationId.value = null
            repository.deleteAllConversations()
            refreshStorageSummary()
        }
    }

    // --- Compliance: In-App Reporting & Local Data Management ---
    fun refreshStorageSummary() {
        viewModelScope.launch {
            _storageSummary.value = repository.inspectLocalStorageSummary()
        }
    }

    fun resetReportDialogState() {
        _reportDialogState.value = ReportDialogState.Idle
    }

    fun submitContentReport(message: ChatMessage, category: ReportCategory, explanation: String?) {
        if (_reportDialogState.value is ReportDialogState.Submitting) return
        viewModelScope.launch {
            _reportDialogState.value = ReportDialogState.Submitting
            val endpoint = settings.value.reportEndpointUrl
            val outcome = repository.submitContentReport(
                message = message,
                category = category,
                userExplanation = explanation,
                endpointUrl = endpoint,
            )
            _reportDialogState.value = when (outcome) {
                is ReportSubmissionResult.SubmittedSuccess -> ReportDialogState.SubmittedSuccess(outcome.report)
                is ReportSubmissionResult.NoBackendConfigured -> ReportDialogState.NoBackendConfigured(
                    outcome.savedReport,
                    outcome.sanitizedPayloadJson,
                )
                is ReportSubmissionResult.Failed -> ReportDialogState.Failed(
                    outcome.errorMessage,
                    outcome.sanitizedPayloadJson,
                )
                is ReportSubmissionResult.DuplicateBlocked -> ReportDialogState.DuplicateBlocked(outcome.existingReport)
            }
            refreshStorageSummary()
        }
    }

    fun updateReportEndpointUrl(url: String) {
        viewModelScope.launch {
            repository.settingsRepository.updateReportEndpointUrl(url)
        }
    }

    fun clearIndividualConversationFromPrivacy(conversationId: String, deleteRow: Boolean) {
        runLocalCleanupOperation {
            if (deleteRow && _activeConversationId.value == conversationId) {
                _activeConversationId.value = null
            }
            if (deleteRow) {
                repository.deleteConversation(conversationId)
            } else {
                repository.clearConversationMessages(conversationId)
            }
            complianceStringsForLanguage(settings.value.language).doneClearConv
        }
    }

    fun clearAllChatHistoryFromPrivacy() {
        runLocalCleanupOperation {
            _activeConversationId.value = null
            repository.deleteAllConversations()
            complianceStringsForLanguage(settings.value.language).doneClearAllHistory
        }
    }

    fun deleteLocalFilesAndAttachmentsFromPrivacy() {
        runLocalCleanupOperation {
            repository.deleteLocallyStoredFilesAndAttachments()
            complianceStringsForLanguage(settings.value.language).doneDeleteLocalFiles
        }
    }

    fun clearCachedDataFromPrivacy() {
        runLocalCleanupOperation {
            repository.clearCachedData()
            complianceStringsForLanguage(settings.value.language).doneClearCache
        }
    }

    fun resetApplicationPreferencesFromPrivacy() {
        runLocalCleanupOperation {
            val langBefore = settings.value.language
            repository.resetApplicationPreferences()
            _webSearchEnabled.value = false
            _selectedSearchEngine.value = null
            _deepReasoningEnabled.value = false
            _reasoningEffort.value = ReasoningEffort.STANDARD
            _includeCurrentTime.value = null
            complianceStringsForLanguage(langBefore).doneResetPrefs
        }
    }

    fun removeSavedApiKeysFromPrivacy() {
        runLocalCleanupOperation {
            repository.removeSavedApiKeysAndCredentials()
            refreshConfiguredKeys()
            _searchKeyChangeTrigger.update { it + 1 }
            complianceStringsForLanguage(settings.value.language).doneRemoveKeys
        }
    }

    fun clearAllLocalApplicationDataFromPrivacy() {
        runLocalCleanupOperation {
            val langBefore = settings.value.language
            activeGenerationJob?.cancel()
            activeComparisonJob?.cancel()
            _isGenerating.value = false
            _streamingMessage.value = null
            _pendingToolApproval.value = null
            _activeConversationId.value = null
            _activeProjectId.value = null
            _comparisonPanels.value = emptyList()
            _webSearchEnabled.value = false
            _selectedSearchEngine.value = null
            _deepReasoningEnabled.value = false
            _reasoningEffort.value = ReasoningEffort.STANDARD
            _includeCurrentTime.value = null
            repository.clearAllLocalApplicationData()
            refreshConfiguredKeys()
            _searchKeyChangeTrigger.update { it + 1 }
            complianceStringsForLanguage(langBefore).doneClearAllData
        }
    }

    private fun runLocalCleanupOperation(block: suspend () -> String) {
        if (_isCleaningData.value) return
        viewModelScope.launch {
            _isCleaningData.value = true
            val cStrings = complianceStringsForLanguage(settings.value.language)
            runCatching {
                block()
            }.onSuccess { message ->
                refreshStorageSummary()
                _statusBanner.value = "${cStrings.operationSuccessPrefix}$message"
            }.onFailure { err ->
                refreshStorageSummary()
                _statusBanner.value = "${cStrings.operationFailedPrefix}${err.message ?: "Error"}"
            }
            _isCleaningData.value = false
        }
    }

    // --- GitHub / Google Play App Update Management ---
    fun checkForUpdatesManually() {
        val manager = repository.appUpdateManager ?: return
        viewModelScope.launch {
            val uStrings = updateStringsForLanguage(settings.value.language)
            val result = manager.checkForUpdates(manual = true)
            when (result.status) {
                UpdateAvailabilityStatus.UP_TO_DATE -> _statusBanner.value = uStrings.upToDateBanner
                UpdateAvailabilityStatus.ERROR -> _statusBanner.value = result.errorMessage ?: uStrings.checkFailedBanner
                else -> Unit
            }
        }
    }

    fun openUpdateDialog() {
        repository.appUpdateManager?.openUpdateDialog()
    }

    fun dismissUpdateDialog(postponeThisVersion: Boolean = true) {
        viewModelScope.launch {
            repository.appUpdateManager?.dismissUpdateDialog(postponeThisVersion)
        }
    }

    fun startUpdateDownload() {
        repository.appUpdateManager?.startApkDownloadAndVerify(viewModelScope)
    }

    fun cancelUpdateDownload() {
        repository.appUpdateManager?.cancelDownload()
    }

    fun requestOrResumeUpdateInstall() {
        repository.appUpdateManager?.requestInstallPermissionOrResume()
    }

    fun onAppResumedForUpdateCheck() {
        repository.appUpdateManager?.retryVerificationAndInstallAfterPermission()
    }

    fun resetUpdateDownloadState() {
        repository.appUpdateManager?.notifyInstallationCancelledOrResetDownloadState()
    }

    fun openUpdateReleaseInBrowser() {
        repository.appUpdateManager?.openReleaseInBrowser()
    }

    fun openGooglePlayForUpdate() {
        repository.appUpdateManager?.openGooglePlayStore()
    }

    fun openGitHubRepo() {
        repository.appUpdateManager?.openGitHubRepo()
    }

    fun openGitHubReleases() {
        repository.appUpdateManager?.openGitHubReleases()
    }

    // --- Chat Sending / Streaming / Agent ---
    fun sendMessage(prompt: String, attachments: List<MessageAttachment>, forceAgentMode: Boolean? = null) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() && attachments.isEmpty()) return
        if (_isGenerating.value) return

        val captureTimeAtSend = includeCurrentTime.value
        val useWebSearch = _webSearchEnabled.value
        val engineToUse = selectedSearchEngine.value
        val useDeepReasoning = _deepReasoningEnabled.value
        val requestedEffort = _reasoningEffort.value

        activeGenerationJob = viewModelScope.launch {
            val s = settings.value
            // Capture real device clock strictly at send time when requested
            val capturedTimeContext: DeviceTimeContext? = if (captureTimeAtSend || s.alwaysIncludeCurrentTime) {
                repository.deviceTimeService.captureCurrentTimeContext()
            } else {
                null
            }
            // Reset one-shot toggle back to user's persistent preference
            _includeCurrentTime.value = s.alwaysIncludeCurrentTime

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
                timeContext = capturedTimeContext,
                timestampMs = System.currentTimeMillis(),
            )
            repository.upsertMessage(userMsg)

            val history = (existingMsgs + userMsg).takeLast(s.maxContextMessages)
            executeAssistantTurn(
                conv = effectiveConv,
                history = history,
                timeContext = capturedTimeContext,
                useWebSearch = useWebSearch,
                searchEngine = engineToUse,
                reasoningConfig = ReasoningConfiguration(enabled = useDeepReasoning, effort = requestedEffort),
            )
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
            val lastUser = msgs[lastUserIdx]
            val trimmedHistory = msgs.take(lastUserIdx + 1).takeLast(settings.value.maxContextMessages)
            executeAssistantTurn(
                conv = conv,
                history = trimmedHistory,
                timeContext = lastUser.timeContext,
                useWebSearch = _webSearchEnabled.value,
                searchEngine = selectedSearchEngine.value,
                reasoningConfig = ReasoningConfiguration(
                    enabled = _deepReasoningEnabled.value,
                    effort = _reasoningEffort.value,
                ),
            )
        }
    }

    fun retryWebSearchForMessage(assistantMessage: ChatMessage) {
        if (_isGenerating.value) return
        activeGenerationJob = viewModelScope.launch {
            val conv = conversations.value.firstOrNull { it.id == assistantMessage.conversationId }
                ?: repository.getConversationOnce(assistantMessage.conversationId)
                ?: return@launch
            val msgs = repository.getMessagesOnce(conv.id)
            val assistantIdx = msgs.indexOfFirst { it.id == assistantMessage.id }
            val precedingUserIdx = if (assistantIdx > 0) {
                msgs.take(assistantIdx).indexOfLast { it.role == MessageRole.USER }
            } else {
                msgs.indexOfLast { it.role == MessageRole.USER }
            }
            if (precedingUserIdx < 0) return@launch

            val afterUser = msgs.drop(precedingUserIdx + 1)
            afterUser.firstOrNull()?.let { firstAfter ->
                repository.deleteMessagesFrom(conv.id, firstAfter.timestampMs)
            }
            val userMsg = msgs[precedingUserIdx]
            val trimmedHistory = msgs.take(precedingUserIdx + 1).takeLast(settings.value.maxContextMessages)
            executeAssistantTurn(
                conv = conv,
                history = trimmedHistory,
                timeContext = userMsg.timeContext,
                useWebSearch = true,
                searchEngine = selectedSearchEngine.value,
                reasoningConfig = ReasoningConfiguration(
                    enabled = _deepReasoningEnabled.value,
                    effort = _reasoningEffort.value,
                ),
            )
        }
    }

    fun editAndResend(message: ChatMessage, newContent: String) {
        if (_isGenerating.value) return
        val clean = newContent.trim()
        if (clean.isEmpty()) return
        val conv = conversations.value.firstOrNull { it.id == message.conversationId } ?: return

        activeGenerationJob = viewModelScope.launch {
            val s = settings.value
            val captureTime = includeCurrentTime.value || s.alwaysIncludeCurrentTime
            val timeCtx = if (captureTime) repository.deviceTimeService.captureCurrentTimeContext() else null
            val msgs = repository.getMessagesOnce(conv.id)
            val idx = msgs.indexOfFirst { it.id == message.id }
            if (idx < 0) return@launch

            repository.deleteMessagesFrom(conv.id, message.timestampMs)
            val updatedUser = message.copy(
                content = clean,
                timeContext = timeCtx,
                timestampMs = System.currentTimeMillis(),
            )
            repository.upsertMessage(updatedUser)
            val history = (msgs.take(idx) + updatedUser).takeLast(s.maxContextMessages)
            executeAssistantTurn(
                conv = conv,
                history = history,
                timeContext = timeCtx,
                useWebSearch = _webSearchEnabled.value,
                searchEngine = selectedSearchEngine.value,
                reasoningConfig = ReasoningConfiguration(
                    enabled = _deepReasoningEnabled.value,
                    effort = _reasoningEffort.value,
                ),
            )
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _isSearchingWeb.value = false
        _searchActivityLabel.value = null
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

    private suspend fun executeAssistantTurn(
        conv: Conversation,
        history: List<ChatMessage>,
        timeContext: DeviceTimeContext? = null,
        useWebSearch: Boolean = false,
        searchEngine: SearchEngineId = SearchEngineId.AUTOMATIC,
        selectionMode: SearchSelectionMode = searchSelectionMode.value,
        selectedEngineIds: Set<String> = selectedSearchEngineIds.value,
        reasoningConfig: ReasoningConfiguration = ReasoningConfiguration(),
    ) {
        _isGenerating.value = true
        val s = settings.value
        val allProviders = providers.value
        val allModels = models.value
        var preferredProviderId = conv.providerId ?: s.defaultProviderId
        var preferredModelId = conv.modelId ?: s.defaultModelId

        // Optional smart reasoning model switch when enabled and user selected Deep Reasoning
        if (reasoningConfig.enabled && s.autoSelectReasoningModel) {
            val currentProv = allProviders.firstOrNull { it.id == preferredProviderId }
            val currentModelInfo = allModels.firstOrNull { it.providerId == preferredProviderId && it.id == preferredModelId }
            val currentSupports = currentProv?.let {
                repository.reasoningManager.inspectCapability(it, preferredModelId, currentModelInfo).supportsReasoning
            } ?: false
            if (!currentSupports) {
                val smart = repository.reasoningManager.selectBestReasoningCandidate(
                    allProviders = allProviders,
                    allModels = allModels,
                    keyStore = repository.secureKeyStore,
                    preferredProviderId = preferredProviderId,
                    preferredModelId = preferredModelId,
                )
                if (smart != null) {
                    preferredProviderId = smart.provider.id
                    preferredModelId = smart.modelId
                }
            }
        }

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

        // Execute modular Multi-Engine Web Search prior to model turn when enabled
        var searchCitations: List<SearchCitation> = emptyList()
        var searchMetadata: WebSearchMetadata? = null
        var enableNativeWebSearch = false
        val lastUserQuery = history.lastOrNull { it.role == MessageRole.USER }?.content.orEmpty()

        if (useWebSearch && lastUserQuery.isNotBlank()) {
            val primaryCandidate = candidates.first()
            val configs = searchEngineConfigs.value
            _isSearchingWeb.value = true
            if (configs.isNotEmpty()) {
                _searchActivityLabel.value = when (selectionMode) {
                    SearchSelectionMode.AUTO -> SearchEngineId.AUTOMATIC.displayName
                    SearchSelectionMode.ALL_ENGINES -> "All Engines"
                    SearchSelectionMode.SINGLE -> configs.firstOrNull { it.id in selectedEngineIds }?.name ?: searchEngine.displayName
                    SearchSelectionMode.MULTI_SELECT -> "${selectedEngineIds.size} Engines"
                }
                val searchResult = repository.webSearchManager.executeMultiEngineSearch(
                    query = lastUserQuery,
                    selectionMode = selectionMode,
                    selectedEngineIds = selectedEngineIds,
                    engines = configs,
                    settings = s,
                    activeProvider = primaryCandidate.provider,
                    activeModelId = primaryCandidate.modelId,
                    configuredProviderKeyIds = _configuredKeyProviderIds.value,
                )
                searchCitations = searchResult.citations
                searchMetadata = searchResult.metadata
                enableNativeWebSearch = searchResult.useProviderNativeSearch
            } else {
                _searchActivityLabel.value = searchEngine.displayName
                val searchResult = repository.webSearchManager.executeSearch(
                    query = lastUserQuery,
                    requestedEngine = searchEngine,
                    settings = s,
                    activeProvider = primaryCandidate.provider,
                    activeModelId = primaryCandidate.modelId,
                    configuredProviderKeyIds = _configuredKeyProviderIds.value,
                )
                searchCitations = searchResult.citations
                searchMetadata = searchResult.metadata
                enableNativeWebSearch = searchResult.useProviderNativeSearch
            }
            _isSearchingWeb.value = false
            _searchActivityLabel.value = null
        }

        val attachmentsInContext = history.flatMap { it.attachments }
        val assistantMsgId = UUID.randomUUID().toString()
        var finalError: String? = null
        var succeeded = false

        for (candidate in candidates) {
            val connector = repository.providerFactory.connectorFor(candidate.provider.protocol)
            val maxAttempts = 1 + s.maxRetries.coerceIn(0, 3)
            val modelInfo = allModels.firstOrNull {
                it.providerId == candidate.provider.id && it.id == candidate.modelId
            }
            val (effectiveReasoningConfig, reasoningMeta) = repository.reasoningManager.buildMetadata(
                config = reasoningConfig,
                provider = candidate.provider,
                modelId = candidate.modelId,
                modelInfo = modelInfo,
            )
            val assembledSystemPrompt = ChatContextBuilder.buildSystemPrompt(
                agentSettings = s.agentSettings,
                timeContext = timeContext,
                searchCitations = searchCitations,
                searchMetadata = searchMetadata,
                attachments = attachmentsInContext,
                reasoningMetadata = reasoningMeta,
            )

            for (attempt in 1..maxAttempts) {
                val contentBuilder = StringBuilder()
                val reasoningBuilder = StringBuilder()
                val nativeCitations = mutableListOf<SearchCitation>()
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
                    citations = searchCitations,
                    searchMetadata = searchMetadata,
                    timeContext = timeContext,
                    reasoningMetadata = reasoningMeta,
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
                    systemPromptOverride = assembledSystemPrompt,
                    reasoningConfig = effectiveReasoningConfig,
                    enableNativeWebSearch = enableNativeWebSearch,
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
                        is AgentStreamUpdate.CitationsUpdated -> {
                            nativeCitations.addAll(update.citations)
                            val merged = (searchCitations + nativeCitations).distinctBy { it.url }
                            _streamingMessage.update { cur ->
                                cur?.copy(citations = merged)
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

                val err = attemptError
                if (err == null) {
                    repository.updateProviderHealth(candidate.provider.id, ProviderHealthStatus.HEALTHY, null)
                    val enrichedUsage = enrichUsageWithCost(latestUsage, modelInfo)
                    val mergedCitations = (searchCitations + nativeCitations).distinctBy { it.url }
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
                        citations = mergedCitations,
                        searchMetadata = searchMetadata,
                        timeContext = timeContext,
                        reasoningMetadata = reasoningMeta,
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
                    citations = searchCitations,
                    searchMetadata = searchMetadata,
                    timeContext = timeContext,
                    isError = true,
                    isStreaming = false,
                    timestampMs = System.currentTimeMillis(),
                )
            )
        }

        _isSearchingWeb.value = false
        _searchActivityLabel.value = null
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
