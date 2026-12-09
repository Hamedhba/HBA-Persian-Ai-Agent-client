package com.example.data.repository

import android.content.Context
import com.example.agent.tools.ToolRegistry
import com.example.core.security.AndroidKeyStoreSecureStorage
import com.example.core.security.ApiKeyMasker
import com.example.core.security.SecureKeyStore
import com.example.core.time.DeviceTimeService
import com.example.data.local.AppDao
import com.example.data.local.ChatExportImportManager
import com.example.data.local.CustomToolEntity
import com.example.data.local.EntityMappers.toDomain
import com.example.data.local.EntityMappers.toEntity
import com.example.data.local.HbaDatabase
import com.example.data.local.SettingsRepository
import com.example.domain.model.AgentLogEntry
import com.example.domain.model.AgentToolDefinition
import com.example.domain.model.AiModelInfo
import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.PricingSource
import com.example.domain.model.Project
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ProviderHealthStatus
import com.example.domain.model.SearchEngineId
import com.example.domain.model.UsageRecord
import com.example.providers.BuiltInProviders
import com.example.providers.ProviderFactory
import com.example.providers.interfaces.TestConnectionResult
import com.example.reasoning.ReasoningCapabilityManager
import com.example.data.local.LocalDataManagementService
import com.example.domain.model.ContentReport
import com.example.domain.model.LocalStorageSummary
import com.example.domain.model.ReportCategory
import com.example.domain.model.ReportSubmissionResult
import com.example.reporting.ContentReportService
import com.example.routing.SmartProviderRouter
import com.example.search.SearchEngineSelector
import com.example.search.SearchKeyStorage
import com.example.search.WebSearchManager
import com.example.update.ApkDownloadAndVerifyManager
import com.example.update.AppUpdateManager
import com.example.update.GitHubReleaseClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

class AppRepository(
    private val dao: AppDao,
    val secureKeyStore: SecureKeyStore,
    val settingsRepository: SettingsRepository,
    val providerFactory: ProviderFactory = ProviderFactory(),
    val toolRegistry: ToolRegistry = ToolRegistry(),
    val router: SmartProviderRouter = SmartProviderRouter(secureKeyStore),
    val searchEngineSelector: SearchEngineSelector = SearchEngineSelector(secureKeyStore),
    val webSearchManager: WebSearchManager = WebSearchManager(secureKeyStore, searchEngineSelector),
    val reasoningManager: ReasoningCapabilityManager = ReasoningCapabilityManager(),
    val deviceTimeService: DeviceTimeService = DeviceTimeService(),
    val contentReportService: ContentReportService = ContentReportService(dao),
    private val localDataManagementService: LocalDataManagementService? = null,
    val gitHubReleaseClient: GitHubReleaseClient = GitHubReleaseClient(),
    val apkDownloadManager: ApkDownloadAndVerifyManager? = null,
    val appUpdateManager: AppUpdateManager? = null,
) {
    val projectsFlow: Flow<List<Project>> =
        dao.observeProjects().map { list -> list.map { it.toDomain() } }

    val conversationsFlow: Flow<List<Conversation>> =
        dao.observeConversations().map { list -> list.map { it.toDomain() } }

    val providersFlow: Flow<List<ProviderConfig>> =
        dao.observeProviders().map { list -> list.map { it.toDomain() } }

    val modelsFlow: Flow<List<AiModelInfo>> =
        dao.observeModels().map { list -> list.map { it.toDomain() } }

    val usageRecordsFlow: Flow<List<UsageRecord>> =
        dao.observeUsageRecords().map { list -> list.map { it.toDomain() } }

    val agentLogsFlow: Flow<List<AgentLogEntry>> =
        dao.observeAgentLogs().map { list -> list.map { it.toDomain() } }

    val contentReportsFlow: Flow<List<ContentReport>> =
        dao.observeContentReports().map { list -> list.map { it.toDomain() } }

    val customToolsFlow: Flow<List<AgentToolDefinition>> =
        dao.observeCustomTools().map { list ->
            list.map {
                AgentToolDefinition(
                    name = it.name,
                    displayTitle = it.displayTitle,
                    description = it.description,
                    parametersJsonSchema = it.parametersJsonSchema,
                    requiresExplicitPermissionByDefault = true,
                    isCustomWebhook = true,
                    webhookUrl = it.webhookUrl,
                )
            }
        }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { list -> list.map { it.toDomain() } }

    suspend fun initializeDefaultsIfNeeded() {
        val existingProviders = dao.getProvidersOnce()
        if (existingProviders.isEmpty()) {
            dao.upsertProviders(BuiltInProviders.defaultProviders().map { it.toEntity() })
            dao.upsertModels(BuiltInProviders.seedModelsForBuiltIns().map { it.toEntity() })
        }
        val customTools = dao.getCustomToolsOnce().map {
            AgentToolDefinition(
                name = it.name,
                displayTitle = it.displayTitle,
                description = it.description,
                parametersJsonSchema = it.parametersJsonSchema,
                requiresExplicitPermissionByDefault = true,
                isCustomWebhook = true,
                webhookUrl = it.webhookUrl,
            )
        }
        toolRegistry.setCustomTools(customTools)
    }

    suspend fun createProject(name: String, description: String = ""): Project {
        val now = System.currentTimeMillis()
        val project = Project(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            description = description.trim(),
            createdAtMs = now,
            updatedAtMs = now,
        )
        dao.upsertProjectSafe(project.toEntity())
        return project
    }

    suspend fun updateProject(project: Project) {
        dao.upsertProjectSafe(project.copy(updatedAtMs = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteProject(projectId: String) {
        dao.deleteProjectSafe(projectId)
    }

    suspend fun assignConversationToProject(conversationId: String, projectId: String?) {
        dao.assignConversationToProject(conversationId, projectId, System.currentTimeMillis())
    }

    suspend fun createConversation(
        title: String,
        providerId: String?,
        modelId: String?,
        agentEnabled: Boolean,
        projectId: String? = null,
    ): Conversation {
        val now = System.currentTimeMillis()
        val conv = Conversation(
            id = UUID.randomUUID().toString(),
            title = title,
            projectId = projectId,
            providerId = providerId,
            modelId = modelId,
            agentEnabled = agentEnabled,
            createdAtMs = now,
            updatedAtMs = now,
        )
        dao.upsertConversationSafe(conv.toEntity())
        return conv
    }

    suspend fun getConversationOnce(conversationId: String): Conversation? =
        dao.getConversation(conversationId)?.toDomain()

    suspend fun getMessagesOnce(conversationId: String): List<ChatMessage> =
        dao.getMessagesOnce(conversationId).map { it.toDomain() }

    suspend fun updateConversation(conv: Conversation) {
        dao.upsertConversationSafe(conv.copy(updatedAtMs = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteConversation(id: String) {
        if (localDataManagementService != null) {
            localDataManagementService.clearIndividualConversation(id, deleteConversationRow = true)
        } else {
            dao.deleteConversation(id)
        }
    }

    suspend fun clearConversationMessages(id: String) {
        if (localDataManagementService != null) {
            localDataManagementService.clearIndividualConversation(id, deleteConversationRow = false)
        } else {
            dao.clearConversationMessages(id)
        }
    }

    suspend fun deleteAllConversations() {
        if (localDataManagementService != null) {
            localDataManagementService.clearAllChatHistory()
        } else {
            dao.deleteAllConversations()
            dao.clearAgentLogs()
        }
    }

    suspend fun upsertMessage(message: ChatMessage) {
        dao.upsertMessage(message.toEntity())
        dao.touchConversationUpdatedAt(message.conversationId, System.currentTimeMillis())
    }

    suspend fun deleteMessagesFrom(conversationId: String, fromTimestampMs: Long) {
        dao.deleteMessagesFrom(conversationId, fromTimestampMs)
    }

    suspend fun saveProvider(provider: ProviderConfig, apiKey: String?) {
        dao.upsertProvider(provider.toEntity())
        if (apiKey != null) {
            secureKeyStore.setApiKey(provider.id, apiKey)
        }
        if (provider.isDefault) {
            dao.setDefaultProvider(provider.id)
            settingsRepository.updateDefaultProviderAndModel(provider.id, provider.defaultModel)
        }
        val existingModels = dao.getModelsForProvider(provider.id)
        if (existingModels.none { it.id == provider.defaultModel } && provider.defaultModel.isNotBlank()) {
            dao.upsertModels(
                listOf(
                    AiModelInfo(
                        id = provider.defaultModel,
                        displayName = provider.defaultModel,
                        providerId = provider.id,
                        providerName = provider.name,
                        isCustom = true,
                    ).toEntity()
                )
            )
        }
    }

    suspend fun deleteProvider(providerId: String) {
        dao.deleteProvider(providerId)
        secureKeyStore.deleteApiKey(providerId)
    }

    suspend fun setDefaultProvider(provider: ProviderConfig) {
        dao.setDefaultProvider(provider.id)
        settingsRepository.updateDefaultProviderAndModel(provider.id, provider.defaultModel)
    }

    suspend fun setProviderDefaultModel(provider: ProviderConfig, modelId: String) {
        val clean = modelId.trim()
        if (clean.isEmpty()) return
        dao.updateProviderDefaultModel(provider.id, clean)
        if (provider.isDefault) {
            settingsRepository.updateDefaultProviderAndModel(provider.id, clean)
        }
    }

    suspend fun updateProviderHealth(providerId: String, status: ProviderHealthStatus, error: String? = null) {
        val existing = dao.getProvidersOnce().firstOrNull { it.id == providerId } ?: return
        dao.upsertProvider(existing.copy(healthStatus = status.name, lastError = error))
    }

    suspend fun testProviderConnection(provider: ProviderConfig): TestConnectionResult {
        val key = secureKeyStore.getApiKey(provider.id)
        if (provider.requiresApiKey && key.isNullOrBlank()) {
            updateProviderHealth(provider.id, ProviderHealthStatus.DEGRADED, "API key missing")
            return TestConnectionResult(false, "API key is not configured", 0L)
        }
        val connector = providerFactory.connectorFor(provider.protocol)
        val result = connector.testConnection(provider, key)
        updateProviderHealth(
            provider.id,
            if (result.success) ProviderHealthStatus.HEALTHY else ProviderHealthStatus.UNREACHABLE,
            if (result.success) null else result.message,
        )
        return result
    }

    suspend fun refreshModelsForProvider(provider: ProviderConfig): Result<List<AiModelInfo>> {
        val key = secureKeyStore.getApiKey(provider.id)
        if (provider.requiresApiKey && key.isNullOrBlank()) {
            return Result.failure(IllegalStateException("API key is missing for ${provider.name}"))
        }
        return runCatching {
            val connector = providerFactory.connectorFor(provider.protocol)
            val discovered = connector.fetchModels(provider, key)
            if (discovered.isNotEmpty()) {
                dao.deleteNonCustomModelsForProvider(provider.id)
                dao.upsertModels(discovered.map { it.toEntity() })
            }
            updateProviderHealth(provider.id, ProviderHealthStatus.HEALTHY, null)
            discovered
        }.onFailure { err ->
            updateProviderHealth(provider.id, ProviderHealthStatus.DEGRADED, err.message)
        }
    }

    suspend fun addManualModel(provider: ProviderConfig, modelId: String) {
        val clean = modelId.trim()
        if (clean.isEmpty()) return
        dao.upsertModels(
            listOf(
                AiModelInfo(
                    id = clean,
                    displayName = clean,
                    providerId = provider.id,
                    providerName = provider.name,
                    isCustom = true,
                ).toEntity()
            )
        )
    }

    suspend fun recordUsage(
        provider: ProviderConfig,
        modelId: String,
        inputTokens: Int,
        outputTokens: Int,
        totalTokens: Int,
        providerReportedCost: Double?,
        modelPricing: AiModelInfo?,
    ) {
        val estimatedCost: Double?
        val source: PricingSource
        if (providerReportedCost != null) {
            estimatedCost = providerReportedCost
            source = PricingSource.PROVIDER_API
        } else if (modelPricing?.pricing?.inputPerMillionUsd != null && modelPricing.pricing.outputPerMillionUsd != null) {
            estimatedCost = (inputTokens / 1_000_000.0) * modelPricing.pricing.inputPerMillionUsd +
                (outputTokens / 1_000_000.0) * modelPricing.pricing.outputPerMillionUsd
            source = PricingSource.ESTIMATED
        } else {
            estimatedCost = null
            source = PricingSource.UNAVAILABLE
        }

        dao.insertUsageRecord(
            UsageRecord(
                id = UUID.randomUUID().toString(),
                providerId = provider.id,
                providerName = provider.name,
                modelId = modelId,
                inputTokens = inputTokens,
                outputTokens = outputTokens,
                totalTokens = totalTokens,
                costUsd = estimatedCost,
                pricingSource = source,
            ).toEntity()
        )
    }

    suspend fun recordAgentLog(entry: AgentLogEntry) {
        dao.insertAgentLog(entry.toEntity())
    }

    suspend fun addCustomWebhookTool(name: String, description: String, webhookUrl: String) {
        val cleanName = name.trim().lowercase().replace(Regex("[^a-z0-9_]"), "_")
        if (cleanName.isBlank()) return
        dao.upsertCustomTool(
            CustomToolEntity(
                name = cleanName,
                displayTitle = cleanName,
                description = description.trim(),
                webhookUrl = webhookUrl.trim(),
                parametersJsonSchema = """{"type":"object","properties":{"payload":{"type":"string"}}}""",
            )
        )
        val allCustom = dao.getCustomToolsOnce().map {
            AgentToolDefinition(
                name = it.name,
                displayTitle = it.displayTitle,
                description = it.description,
                parametersJsonSchema = it.parametersJsonSchema,
                requiresExplicitPermissionByDefault = true,
                isCustomWebhook = true,
                webhookUrl = it.webhookUrl,
            )
        }
        toolRegistry.setCustomTools(allCustom)
    }

    suspend fun deleteCustomTool(name: String) {
        dao.deleteCustomTool(name)
        val allCustom = dao.getCustomToolsOnce().map {
            AgentToolDefinition(
                name = it.name,
                displayTitle = it.displayTitle,
                description = it.description,
                parametersJsonSchema = it.parametersJsonSchema,
                requiresExplicitPermissionByDefault = true,
                isCustomWebhook = true,
                webhookUrl = it.webhookUrl,
            )
        }
        toolRegistry.setCustomTools(allCustom)
    }

    suspend fun saveSearchApiKey(engineId: SearchEngineId, apiKey: String) {
        val clean = apiKey.trim()
        if (clean.isNotEmpty()) {
            secureKeyStore.setApiKey(SearchKeyStorage.apiKeyId(engineId), clean)
        }
    }

    suspend fun saveGoogleCseId(cx: String) {
        val clean = cx.trim()
        if (clean.isNotEmpty()) {
            secureKeyStore.setApiKey(SearchKeyStorage.GOOGLE_CSE_ID_KEY, clean)
        }
    }

    suspend fun getMaskedSearchApiKey(engineId: SearchEngineId): String {
        val raw = secureKeyStore.getApiKey(SearchKeyStorage.apiKeyId(engineId))
        return ApiKeyMasker.mask(raw)
    }

    suspend fun getMaskedGoogleCseId(): String {
        val raw = secureKeyStore.getApiKey(SearchKeyStorage.GOOGLE_CSE_ID_KEY)
        return ApiKeyMasker.mask(raw)
    }

    suspend fun deleteSearchApiKey(engineId: SearchEngineId) {
        secureKeyStore.deleteApiKey(SearchKeyStorage.apiKeyId(engineId))
        if (engineId == SearchEngineId.GOOGLE_CSE) {
            secureKeyStore.deleteApiKey(SearchKeyStorage.GOOGLE_CSE_ID_KEY)
        }
    }

    suspend fun exportAllConversationsJson(): String {
        val convs = dao.getAllConversationsOnce().map { it.toDomain() }
        val map = convs.associate { conv ->
            conv.id to dao.getMessagesOnce(conv.id).map { it.toDomain() }
        }
        return ChatExportImportManager.exportConversationsToJson(convs, map)
    }

    suspend fun exportSingleConversationJson(conversationId: String): String {
        val conv = dao.getConversation(conversationId)?.toDomain() ?: return "{}"
        val msgs = dao.getMessagesOnce(conversationId).map { it.toDomain() }
        return ChatExportImportManager.exportConversationsToJson(listOf(conv), mapOf(conv.id to msgs))
    }

    suspend fun importConversationsJson(rawJson: String): Int {
        val bundle = ChatExportImportManager.importConversationsFromJson(rawJson)
        bundle.conversations.forEach { conv ->
            dao.upsertConversationSafe(conv.toEntity())
            bundle.messagesByConversation[conv.id].orEmpty().forEach { msg ->
                dao.upsertMessage(msg.toEntity())
            }
        }
        return bundle.conversations.size
    }

    // --- Compliance: Reporting & Local Data Management ---
    suspend fun submitContentReport(
        message: ChatMessage,
        category: ReportCategory,
        userExplanation: String?,
        endpointUrl: String,
    ): ReportSubmissionResult = contentReportService.submitReport(
        message = message,
        category = category,
        userExplanation = userExplanation,
        endpointUrl = endpointUrl,
    )

    suspend fun inspectLocalStorageSummary(): LocalStorageSummary =
        localDataManagementService?.inspectStorageSummary() ?: LocalStorageSummary(
            conversationCount = dao.getAllConversationsOnce().size,
            projectCount = dao.getProjectsOnce().size,
            savedKeyCount = secureKeyStore.listConfiguredProviderIds().size,
            savedReportCount = dao.getContentReportsOnce().size,
        )

    suspend fun deleteLocallyStoredFilesAndAttachments() {
        localDataManagementService?.deleteLocallyStoredFilesAndAttachments()
    }

    suspend fun clearCachedData() {
        localDataManagementService?.clearCachedData()
    }

    suspend fun resetApplicationPreferences() {
        settingsRepository.resetAllPreferences()
    }

    suspend fun removeSavedApiKeysAndCredentials() {
        secureKeyStore.clearAllKeys()
    }

    suspend fun clearAllLocalApplicationData() {
        if (localDataManagementService != null) {
            localDataManagementService.clearAllLocalApplicationData {
                initializeDefaultsIfNeeded()
            }
        } else {
            dao.deleteAllConversations()
            dao.deleteAllProjects()
            dao.clearUsageRecords()
            dao.clearAgentLogs()
            dao.clearCustomTools()
            dao.clearContentReports()
            dao.deleteAllModels()
            dao.deleteAllProviders()
            secureKeyStore.clearAllKeys()
            settingsRepository.resetAllPreferences()
            initializeDefaultsIfNeeded()
        }
    }
}

class AppContainer(context: Context) {
    val database: HbaDatabase = HbaDatabase.create(context)
    val secureKeyStore: SecureKeyStore = AndroidKeyStoreSecureStorage(context)
    val settingsRepository: SettingsRepository = SettingsRepository(context)
    val localDataManagementService: LocalDataManagementService = LocalDataManagementService(
        context = context,
        dao = database.appDao(),
        secureKeyStore = secureKeyStore,
        settingsRepository = settingsRepository,
    )
    val apkDownloadManager: ApkDownloadAndVerifyManager = ApkDownloadAndVerifyManager(context)
    val gitHubReleaseClient: GitHubReleaseClient = GitHubReleaseClient()
    val appUpdateManager: AppUpdateManager = AppUpdateManager(
        context = context,
        settingsRepository = settingsRepository,
        releaseClient = gitHubReleaseClient,
        apkDownloadManager = apkDownloadManager,
    )
    val repository: AppRepository = AppRepository(
        dao = database.appDao(),
        secureKeyStore = secureKeyStore,
        settingsRepository = settingsRepository,
        localDataManagementService = localDataManagementService,
        gitHubReleaseClient = gitHubReleaseClient,
        apkDownloadManager = apkDownloadManager,
        appUpdateManager = appUpdateManager,
    )
}
