package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.Conversation
import com.example.domain.model.Project
import com.example.localization.AppStrings
import com.example.localization.LocalAppStrings
import com.example.ui.MainViewModel
import com.example.ui.components.UpdateNotificationDialog
import com.example.ui.screens.AgentScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CompareScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.PrivacyPolicyScreen
import com.example.ui.screens.ProvidersScreen
import com.example.ui.screens.SearchSettingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UsageScreen
import com.example.ui.theme.HbaPersianAiTheme
import kotlinx.coroutines.launch

enum class AppDestination {
    CHAT,
    PROVIDERS,
    MODELS,
    COMPARE,
    AGENT,
    USAGE,
    SETTINGS,
    SEARCH_SETTINGS,
    PRIVACY_POLICY,
}

@Composable
fun HbaRootApp(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val activeProjectId by viewModel.activeProjectId.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val configuredKeyIds by viewModel.configuredKeyProviderIds.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val pendingToolApproval by viewModel.pendingToolApproval.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val testingProviderId by viewModel.testingProviderId.collectAsStateWithLifecycle()
    val lastTestResult by viewModel.lastTestResult.collectAsStateWithLifecycle()
    val comparisonPanels by viewModel.comparisonPanels.collectAsStateWithLifecycle()
    val isComparing by viewModel.isComparing.collectAsStateWithLifecycle()
    val agentLogs by viewModel.agentLogs.collectAsStateWithLifecycle()
    val usageRecords by viewModel.usageRecords.collectAsStateWithLifecycle()
    val customTools by viewModel.customTools.collectAsStateWithLifecycle()
    val webSearchEnabled by viewModel.webSearchEnabled.collectAsStateWithLifecycle()
    val selectedSearchEngine by viewModel.selectedSearchEngine.collectAsStateWithLifecycle()
    val searchEngineStatuses by viewModel.searchEngineStatuses.collectAsStateWithLifecycle()
    val searchEngineUiStates by viewModel.searchEngineUiStates.collectAsStateWithLifecycle()
    val testingSearchEngineId by viewModel.testingSearchEngineId.collectAsStateWithLifecycle()
    val searchSelectionMode by viewModel.searchSelectionMode.collectAsStateWithLifecycle()
    val selectedSearchEngineIds by viewModel.selectedSearchEngineIds.collectAsStateWithLifecycle()
    val isSearchingWeb by viewModel.isSearchingWeb.collectAsStateWithLifecycle()
    val searchActivityLabel by viewModel.searchActivityLabel.collectAsStateWithLifecycle()
    val deepReasoningEnabled by viewModel.deepReasoningEnabled.collectAsStateWithLifecycle()
    val reasoningEffort by viewModel.reasoningEffort.collectAsStateWithLifecycle()
    val activeReasoningCapability by viewModel.activeReasoningCapability.collectAsStateWithLifecycle()
    val includeCurrentTime by viewModel.includeCurrentTime.collectAsStateWithLifecycle()
    val storageSummary by viewModel.storageSummary.collectAsStateWithLifecycle()
    val isCleaningData by viewModel.isCleaningData.collectAsStateWithLifecycle()
    val reportDialogState by viewModel.reportDialogState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumedForUpdateCheck()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    HbaPersianAiTheme(
        darkTheme = settings.darkTheme,
        language = settings.language,
    ) {
        val strings = LocalAppStrings.current
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }
        var currentDestination by remember { mutableStateOf(AppDestination.CHAT) }
        var compareReturnDestination by remember { mutableStateOf(AppDestination.CHAT) }
        var searchReturnDestination by remember { mutableStateOf(AppDestination.SETTINGS) }
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
        var pendingExportConv by remember { mutableStateOf<Conversation?>(null) }

        val exportConvLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
            val target = pendingExportConv
            pendingExportConv = null
            if (uri != null && target != null) {
                scope.launch {
                    val json = viewModel.exportConversation(target.id)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                    viewModel.showStatus(strings.exportSuccess)
                }
            }
        }

        LaunchedEffect(statusBanner) {
            statusBanner?.let { msg ->
                snackbarHostState.showSnackbar(msg)
                viewModel.clearStatusBanner()
            }
        }

        LaunchedEffect(currentDestination) {
            if (currentDestination == AppDestination.SETTINGS) {
                viewModel.refreshStorageSummary()
            }
        }

        // Settings-hosted sub-pages navigate back to Settings first; Chat is home
        BackHandler(enabled = currentDestination != AppDestination.CHAT) {
            currentDestination = when (currentDestination) {
                AppDestination.PROVIDERS,
                AppDestination.MODELS,
                AppDestination.AGENT,
                AppDestination.USAGE,
                AppDestination.PRIVACY_POLICY -> AppDestination.SETTINGS
                AppDestination.SEARCH_SETTINGS -> searchReturnDestination
                AppDestination.COMPARE -> compareReturnDestination
                AppDestination.SETTINGS,
                AppDestination.CHAT -> AppDestination.CHAT
            }
        }

        val activeConversation = conversations.firstOrNull { it.id == activeConversationId }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val isExpandedTablet = maxWidth >= 840.dp

            val contentSlot: @Composable (Boolean) -> Unit = { showDrawerButton ->
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        when (currentDestination) {
                            AppDestination.CHAT -> ChatScreen(
                                activeConversation = activeConversation,
                                messages = activeMessages,
                                providers = providers,
                                models = models,
                                configuredKeyIds = configuredKeyIds,
                                settings = settings,
                                isGenerating = isGenerating,
                                pendingToolApproval = pendingToolApproval,
                                showDrawerButton = showDrawerButton,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onNavigateToProviders = { currentDestination = AppDestination.PROVIDERS },
                                onSendMessage = { text, atts -> viewModel.sendMessage(text, atts) },
                                onStopGeneration = { viewModel.stopGeneration() },
                                onRegenerate = { viewModel.regenerateLastResponse() },
                                onEditAndResend = { msg, text -> viewModel.editAndResend(msg, text) },
                                onSelectProviderAndModel = { pId, mId -> viewModel.setConversationProviderAndModel(pId, mId) },
                                onToggleAgentMode = { viewModel.toggleActiveConversationAgentMode() },
                                onRespondToolApproval = { approved -> viewModel.respondToToolApproval(approved) },
                                onRenameConversation = { conv, title -> viewModel.renameConversation(conv, title) },
                                onClearConversation = { viewModel.clearActiveConversation() },
                                onExportConversation = { conv ->
                                    pendingExportConv = conv
                                    exportConvLauncher.launch("${conv.title.take(24).replace(' ', '_')}.json")
                                },
                                onDeleteConversation = { id -> viewModel.deleteConversation(id) },
                                projects = projects,
                                onMoveToProject = { conv, projectId ->
                                    viewModel.moveConversationToProject(conv.id, projectId)
                                },
                                webSearchEnabled = webSearchEnabled,
                                selectedSearchEngine = selectedSearchEngine,
                                searchEngineStatuses = searchEngineStatuses,
                                searchSelectionMode = searchSelectionMode,
                                selectedSearchEngineIds = selectedSearchEngineIds,
                                searchEngineUiStates = searchEngineUiStates,
                                isSearchingWeb = isSearchingWeb,
                                searchActivityLabel = searchActivityLabel,
                                deepReasoningEnabled = deepReasoningEnabled,
                                reasoningEffort = reasoningEffort,
                                activeReasoningCapability = activeReasoningCapability,
                                includeCurrentTime = includeCurrentTime,
                                onToggleWebSearch = { viewModel.toggleWebSearch() },
                                onSelectSearchEngine = { viewModel.selectSearchEngine(it) },
                                onSelectMultiSearchMode = { mode, ids ->
                                    viewModel.selectMultiSearchMode(mode, ids)
                                },
                                onOpenSearchSettings = {
                                    searchReturnDestination = AppDestination.CHAT
                                    currentDestination = AppDestination.SEARCH_SETTINGS
                                },
                                onToggleDeepReasoning = { viewModel.toggleDeepReasoning() },
                                onSetReasoningEffort = { viewModel.setReasoningEffort(it) },
                                onToggleIncludeCurrentTime = { viewModel.toggleIncludeCurrentTime() },
                                onRetryWebSearch = { msg -> viewModel.retryWebSearchForMessage(msg) },
                                onShowBanner = { viewModel.showStatus(it) },
                                reportDialogState = reportDialogState,
                                onSubmitContentReport = { msg, category, details ->
                                    viewModel.submitContentReport(msg, category, details)
                                },
                                onResetReportDialog = { viewModel.resetReportDialogState() },
                            )
                            AppDestination.PROVIDERS -> ProvidersScreen(
                                providers = providers,
                                models = models,
                                configuredKeyIds = configuredKeyIds,
                                testingProviderId = testingProviderId,
                                lastTestResult = lastTestResult,
                                showDrawerButton = showDrawerButton,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onGetMaskedKey = { viewModel.getMaskedApiKey(it) },
                                onSaveProvider = { prov, key -> viewModel.saveProvider(prov, key) },
                                onDeleteProvider = { viewModel.deleteProvider(it) },
                                onDeleteProviderKey = { viewModel.deleteProviderKey(it) },
                                onSetDefaultProvider = { viewModel.setDefaultProvider(it) },
                                onSelectProviderDefaultModel = { prov, modelId ->
                                    viewModel.setProviderDefaultModel(prov, modelId)
                                },
                                onToggleEnabled = { viewModel.toggleProviderEnabled(it) },
                                onTestConnection = { viewModel.testProviderConnection(it) },
                                onFetchModels = { viewModel.refreshModels(it) },
                                onBack = { currentDestination = AppDestination.SETTINGS },
                            )
                            AppDestination.MODELS -> ModelsScreen(
                                providers = providers,
                                models = models,
                                activeProviderId = activeConversation?.providerId ?: settings.defaultProviderId,
                                activeModelId = activeConversation?.modelId ?: settings.defaultModelId,
                                showDrawerButton = showDrawerButton,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onRefreshProvider = { viewModel.refreshModels(it) },
                                onAddManualModel = { prov, mId -> viewModel.addManualModel(prov, mId) },
                                onSelectModel = { pId, mId ->
                                    viewModel.setConversationProviderAndModel(pId, mId)
                                    currentDestination = AppDestination.CHAT
                                },
                                onBack = { currentDestination = AppDestination.SETTINGS },
                            )
                            AppDestination.COMPARE -> CompareScreen(
                                providers = providers,
                                models = models,
                                panels = comparisonPanels,
                                isComparing = isComparing,
                                markdownEnabled = settings.markdownEnabled,
                                showDrawerButton = showDrawerButton,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onRunComparison = { prompt, targets -> viewModel.runComparison(prompt, targets) },
                                onAdoptResponse = { prompt, panel ->
                                    viewModel.adoptComparisonPanel(prompt, panel)
                                    currentDestination = AppDestination.CHAT
                                },
                                onBack = if (compareReturnDestination == AppDestination.SETTINGS) {
                                    { currentDestination = AppDestination.SETTINGS }
                                } else null,
                            )
                            AppDestination.AGENT -> AgentScreen(
                                agentSettings = settings.agentSettings,
                                allTools = remember(customTools) { viewModel.listBuiltInAndCustomTools() },
                                logs = agentLogs,
                                showDrawerButton = showDrawerButton,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onUpdateAgentSettings = { viewModel.updateAgentSettings(it) },
                                onAddCustomTool = { name, desc, url -> viewModel.addCustomWebhookTool(name, desc, url) },
                                onDeleteCustomTool = { viewModel.deleteCustomTool(it) },
                                onBack = { currentDestination = AppDestination.SETTINGS },
                            )
                            AppDestination.USAGE -> UsageScreen(
                                records = usageRecords,
                                showDrawerButton = showDrawerButton,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onBack = { currentDestination = AppDestination.SETTINGS },
                            )
                            AppDestination.SETTINGS -> SettingsScreen(
                                settings = settings,
                                showDrawerButton = showDrawerButton,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onSetLanguage = { viewModel.setLanguage(it) },
                                onSetDarkTheme = { viewModel.setDarkTheme(it) },
                                onUpdateRouting = { s, af, r -> viewModel.updateRouting(s, af, r) },
                                onUpdateChatPreferences = { md, ctx, tok, temp, to ->
                                    viewModel.updateChatPreferences(md, ctx, tok, temp, to)
                                },
                                onExportAllJson = { viewModel.exportAllConversations() },
                                onImportJson = { viewModel.importConversations(it) },
                                onDeleteAllConversations = { viewModel.clearAllChatHistoryFromPrivacy() },
                                onShowMessage = { viewModel.showStatus(it) },
                                onOpenProviders = { currentDestination = AppDestination.PROVIDERS },
                                onOpenModels = { currentDestination = AppDestination.MODELS },
                                onOpenAgent = { currentDestination = AppDestination.AGENT },
                                onOpenUsage = { currentDestination = AppDestination.USAGE },
                                onOpenCompare = {
                                    compareReturnDestination = AppDestination.SETTINGS
                                    currentDestination = AppDestination.COMPARE
                                },
                                onOpenSearchSettings = {
                                    searchReturnDestination = AppDestination.SETTINGS
                                    currentDestination = AppDestination.SEARCH_SETTINGS
                                },
                                onUpdateAutoSelectReasoningModel = { viewModel.updateAutoSelectReasoningModel(it) },
                                onUpdateAlwaysIncludeCurrentTime = { viewModel.updateAlwaysIncludeCurrentTime(it) },
                                conversations = conversations,
                                storageSummary = storageSummary,
                                isCleaningData = isCleaningData,
                                onOpenPrivacyPolicy = { currentDestination = AppDestination.PRIVACY_POLICY },
                                onClearIndividualConversation = { convId, deleteRow ->
                                    viewModel.clearIndividualConversationFromPrivacy(convId, deleteRow)
                                },
                                onDeleteLocalFilesAndAttachments = { viewModel.deleteLocalFilesAndAttachmentsFromPrivacy() },
                                onClearCachedData = { viewModel.clearCachedDataFromPrivacy() },
                                onResetPreferences = { viewModel.resetApplicationPreferencesFromPrivacy() },
                                onRemoveSavedApiKeys = { viewModel.removeSavedApiKeysFromPrivacy() },
                                onClearAllLocalApplicationData = { viewModel.clearAllLocalApplicationDataFromPrivacy() },
                                onSaveReportEndpointUrl = { viewModel.updateReportEndpointUrl(it) },
                                updateState = updateState,
                                onCheckForUpdates = { viewModel.checkForUpdatesManually() },
                                onOpenUpdateDialog = { viewModel.openUpdateDialog() },
                                onOpenGitHubRepo = { viewModel.openGitHubRepo() },
                                onOpenGitHubReleases = { viewModel.openGitHubReleases() },
                            )
                            AppDestination.SEARCH_SETTINGS -> SearchSettingsScreen(
                                settings = settings,
                                statuses = searchEngineStatuses,
                                showDrawerButton = showDrawerButton,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onBack = { currentDestination = searchReturnDestination },
                                onUpdateSearchSettings = { defEng, fallback, fetchPage, url ->
                                    viewModel.updateSearchSettings(defEng, fallback, fetchPage, url)
                                },
                                onSaveSearchCredentials = { engine, key, cx ->
                                    viewModel.saveSearchCredentials(engine, key, cx)
                                },
                                onDeleteSearchCredentials = { viewModel.deleteSearchCredentials(it) },
                                onGetMaskedKey = { viewModel.getMaskedSearchApiKey(it) },
                                onGetMaskedCseId = { viewModel.getMaskedGoogleCseId() },
                                engineUiStates = searchEngineUiStates,
                                testingEngineId = testingSearchEngineId,
                                onUpdateGlobalPolicy = { timeout, retries, maxRes, lang ->
                                    viewModel.updateGlobalSearchPolicy(
                                        fallbackEnabled = settings.searchFallbackEnabled,
                                        fetchPageContent = settings.fetchSearchPageContent,
                                        timeoutSeconds = timeout,
                                        maxRetries = retries,
                                        maxResults = maxRes,
                                        language = lang,
                                    )
                                },
                                onSaveEngineConfig = { cfg, key, cx ->
                                    viewModel.saveSearchEngineConfig(cfg, key, cx)
                                },
                                onDeleteCustomEngine = { viewModel.deleteCustomSearchEngine(it) },
                                onToggleEngineEnabled = { id, en -> viewModel.toggleSearchEngineEnabled(id, en) },
                                onSetDefaultEngineConfig = { viewModel.setDefaultSearchEngineConfig(it) },
                                onMoveEnginePriority = { id, up -> viewModel.moveSearchEnginePriority(id, up) },
                                onTestEngineConnectivity = { viewModel.testSearchEngineConnectivity(it) },
                                onDuplicateEngine = { viewModel.duplicateSearchEngine(it) },
                                onRestoreBuiltInDefaults = { viewModel.restoreBuiltInSearchEngines() },
                                onGetMaskedEngineKey = { viewModel.getMaskedSearchEngineKey(it) },
                                onDeleteEngineKey = { viewModel.deleteSearchEngineKey(it) },
                                onExportEnginesJson = { viewModel.exportCustomSearchEnginesJson() },
                                onImportEnginesJson = { viewModel.importCustomSearchEnginesJson(it) },
                            )
                            AppDestination.PRIVACY_POLICY -> PrivacyPolicyScreen(
                                initialLanguage = settings.language,
                                showDrawerButton = showDrawerButton,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onBack = { currentDestination = AppDestination.SETTINGS },
                                onShowMessage = { viewModel.showStatus(it) },
                            )
                        }
                    }
                }
            }

            if (isExpandedTablet) {
                // Canonical Tablet Layout: Slim NavigationRail + Persistent Projects & Chats Sidebar + Content
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val isSettingsSection = currentDestination in setOf(
                            AppDestination.SETTINGS,
                            AppDestination.PROVIDERS,
                            AppDestination.MODELS,
                            AppDestination.AGENT,
                            AppDestination.USAGE,
                            AppDestination.SEARCH_SETTINGS,
                            AppDestination.PRIVACY_POLICY,
                        )
                        primaryNavItems(strings).forEach { (dest, label, icon) ->
                            val selected = if (dest == AppDestination.SETTINGS) isSettingsSection else currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (dest == AppDestination.COMPARE) compareReturnDestination = AppDestination.CHAT
                                    currentDestination = dest
                                },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) },
                            )
                        }
                    }
                    if (currentDestination == AppDestination.CHAT) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.width(296.dp).fillMaxHeight(),
                        ) {
                            ConversationSidebarContent(
                                projects = projects,
                                activeProjectId = activeProjectId,
                                conversations = conversations,
                                activeConversationId = activeConversationId,
                                currentDestination = currentDestination,
                                includeNavLinks = false,
                                onSelectProject = { viewModel.selectProjectFilter(it) },
                                onCreateProject = { name, desc -> viewModel.createProject(name, desc) },
                                onRenameProject = { proj, name, desc -> viewModel.renameProject(proj, name, desc) },
                                onDeleteProject = { viewModel.deleteProject(it) },
                                onMoveConversationToProject = { convId, projId ->
                                    viewModel.moveConversationToProject(convId, projId)
                                },
                                onNewChat = {
                                    viewModel.startNewConversation()
                                    currentDestination = AppDestination.CHAT
                                },
                                onSelectConversation = { id ->
                                    viewModel.selectConversation(id)
                                    currentDestination = AppDestination.CHAT
                                },
                                onTogglePin = { viewModel.togglePinConversation(it) },
                                onDeleteConversation = { viewModel.deleteConversation(it) },
                                onNavigate = { dest ->
                                    if (dest == AppDestination.COMPARE) compareReturnDestination = AppDestination.CHAT
                                    currentDestination = dest
                                },
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        contentSlot(false)
                    }
                }
            } else {
                // Phone Layout: RTL/LTR aware ModalNavigationDrawer dedicated to Projects & taller Chat List
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(modifier = Modifier.width(316.dp)) {
                            ConversationSidebarContent(
                                projects = projects,
                                activeProjectId = activeProjectId,
                                conversations = conversations,
                                activeConversationId = activeConversationId,
                                currentDestination = currentDestination,
                                includeNavLinks = true,
                                onSelectProject = { viewModel.selectProjectFilter(it) },
                                onCreateProject = { name, desc -> viewModel.createProject(name, desc) },
                                onRenameProject = { proj, name, desc -> viewModel.renameProject(proj, name, desc) },
                                onDeleteProject = { viewModel.deleteProject(it) },
                                onMoveConversationToProject = { convId, projId ->
                                    viewModel.moveConversationToProject(convId, projId)
                                },
                                onNewChat = {
                                    viewModel.startNewConversation()
                                    currentDestination = AppDestination.CHAT
                                    scope.launch { drawerState.close() }
                                },
                                onSelectConversation = { id ->
                                    viewModel.selectConversation(id)
                                    currentDestination = AppDestination.CHAT
                                    scope.launch { drawerState.close() }
                                },
                                onTogglePin = { viewModel.togglePinConversation(it) },
                                onDeleteConversation = { viewModel.deleteConversation(it) },
                                onNavigate = { dest ->
                                    if (dest == AppDestination.COMPARE) compareReturnDestination = AppDestination.CHAT
                                    currentDestination = dest
                                    scope.launch { drawerState.close() }
                                },
                            )
                        }
                    },
                ) {
                    contentSlot(true)
                }
            }

            if (updateState.shouldShowDialog) {
                UpdateNotificationDialog(
                    updateState = updateState,
                    onDismissLater = { viewModel.dismissUpdateDialog(postponeThisVersion = true) },
                    onStartDownload = { viewModel.startUpdateDownload() },
                    onCancelDownload = { viewModel.cancelUpdateDownload() },
                    onGrantOrResumeInstall = { viewModel.requestOrResumeUpdateInstall() },
                    onResetAfterCancel = { viewModel.resetUpdateDownloadState() },
                    onOpenInBrowser = { viewModel.openUpdateReleaseInBrowser() },
                    onOpenPlayStore = { viewModel.openGooglePlayForUpdate() },
                )
            }
        }
    }
}

@Composable
private fun ConversationSidebarContent(
    projects: List<Project>,
    activeProjectId: String?,
    conversations: List<Conversation>,
    activeConversationId: String?,
    currentDestination: AppDestination,
    includeNavLinks: Boolean,
    onSelectProject: (String?) -> Unit,
    onCreateProject: (String, String) -> Unit,
    onRenameProject: (Project, String, String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onMoveConversationToProject: (String, String?) -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onTogglePin: (Conversation) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onNavigate: (AppDestination) -> Unit,
) {
    val strings = LocalAppStrings.current
    var searchQuery by remember { mutableStateOf("") }
    var showCreateProjectDialog by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<Project?>(null) }
    var deletingProject by remember { mutableStateOf<Project?>(null) }
    var moveTargetConv by remember { mutableStateOf<Conversation?>(null) }

    val projectById = remember(projects) { projects.associateBy { it.id } }
    val activeProject = activeProjectId?.let { projectById[it] }

    val filtered = remember(conversations, activeProjectId, searchQuery) {
        conversations.filter { conv ->
            val matchesProj = activeProjectId == null || conv.projectId == activeProjectId
            val matchesQuery = searchQuery.isBlank() || conv.title.contains(searchQuery, ignoreCase = true)
            matchesProj && matchesQuery
        }
    }
    val pinned = filtered.filter { it.isPinned }
    val unpinned = filtered.filterNot { it.isPinned }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.appName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = strings.brandSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        // Top Actions: New Chat + New Project button on a single compact row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onNewChat,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
                    .testTag("new_chat_button"),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.newChat, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            FilledTonalIconButton(
                onClick = { showCreateProjectDialog = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("new_project_button"),
            ) {
                Icon(
                    Icons.Outlined.CreateNewFolder,
                    contentDescription = strings.newProject,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Projects Horizontal Filter Strip
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("drawer_projects_row"),
        ) {
            item {
                FilterChip(
                    selected = activeProjectId == null,
                    onClick = { onSelectProject(null) },
                    label = { Text("${strings.allChats} (${conversations.size})", maxLines = 1) },
                    modifier = Modifier.testTag("project_chip_all"),
                )
            }
            items(projects, key = { it.id }) { proj ->
                val count = conversations.count { it.projectId == proj.id }
                FilterChip(
                    selected = activeProjectId == proj.id,
                    onClick = {
                        onSelectProject(if (activeProjectId == proj.id) null else proj.id)
                    },
                    leadingIcon = {
                        Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("${proj.name} ($count)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("project_chip_${proj.id}"),
                )
            }
            if (projects.isEmpty()) {
                item {
                    AssistChip(
                        onClick = { showCreateProjectDialog = true },
                        leadingIcon = {
                            Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(strings.newProject, maxLines = 1) },
                    )
                }
            }
        }

        // Active Project Quick Actions (Rename / Delete)
        if (activeProject != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeProject.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (activeProject.description.isNotBlank()) {
                            Text(
                                text = activeProject.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(
                        onClick = { editingProject = activeProject },
                        modifier = Modifier.size(36.dp).testTag("project_edit_button"),
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = strings.editProject, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { deletingProject = activeProject },
                        modifier = Modifier.size(36.dp).testTag("project_delete_button"),
                    ) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = strings.deleteProject,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(strings.searchConversations, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Outlined.Search, null, modifier = Modifier.size(18.dp)) },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Outlined.Close, contentDescription = strings.close, modifier = Modifier.size(16.dp))
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("drawer_search_conversations"),
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Tall Conversation List occupying almost the entire drawer height
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .testTag("drawer_conversations_list"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            if (pinned.isNotEmpty()) {
                item {
                    Text(
                        text = strings.pinned,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                items(pinned, key = { "pin_${it.id}" }) { conv ->
                    val projName = if (activeProjectId == null) conv.projectId?.let { projectById[it]?.name } else null
                    ConversationDrawerRow(
                        conv = conv,
                        projectName = projName,
                        selected = conv.id == activeConversationId && currentDestination == AppDestination.CHAT,
                        onClick = { onSelectConversation(conv.id) },
                        onTogglePin = { onTogglePin(conv) },
                        onMoveToProject = { moveTargetConv = conv },
                        onDelete = { onDeleteConversation(conv.id) },
                    )
                }
            }

            if (unpinned.isNotEmpty()) {
                item {
                    Text(
                        text = strings.history,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                items(unpinned, key = { it.id }) { conv ->
                    val projName = if (activeProjectId == null) conv.projectId?.let { projectById[it]?.name } else null
                    ConversationDrawerRow(
                        conv = conv,
                        projectName = projName,
                        selected = conv.id == activeConversationId && currentDestination == AppDestination.CHAT,
                        onClick = { onSelectConversation(conv.id) },
                        onTogglePin = { onTogglePin(conv) },
                        onMoveToProject = { moveTargetConv = conv },
                        onDelete = { onDeleteConversation(conv.id) },
                    )
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Text(
                        text = strings.noConversationsTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        // Compact 1-Row Footer (Providers, Models, Agent, Usage are all inside Settings)
        if (includeNavLinks) {
            HorizontalDivider(modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
            val isSettingsSection = currentDestination in setOf(
                AppDestination.SETTINGS,
                AppDestination.PROVIDERS,
                AppDestination.MODELS,
                AppDestination.AGENT,
                AppDestination.USAGE,
                AppDestination.SEARCH_SETTINGS,
                AppDestination.PRIVACY_POLICY,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                primaryNavItems(strings).forEach { (dest, label, icon) ->
                    val selected = if (dest == AppDestination.SETTINGS) isSettingsSection else currentDestination == dest
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onNavigate(dest) }
                            .testTag("nav_${dest.name.lowercase()}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                icon,
                                contentDescription = label,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    // Create Project Dialog
    if (showCreateProjectDialog) {
        ProjectEditorDialog(
            title = strings.newProject,
            initialName = "",
            initialDescription = "",
            onDismiss = { showCreateProjectDialog = false },
            onSave = { name, desc ->
                onCreateProject(name, desc)
                showCreateProjectDialog = false
            },
        )
    }

    // Edit Project Dialog
    editingProject?.let { proj ->
        ProjectEditorDialog(
            title = strings.editProject,
            initialName = proj.name,
            initialDescription = proj.description,
            onDismiss = { editingProject = null },
            onSave = { name, desc ->
                onRenameProject(proj, name, desc)
                editingProject = null
            },
        )
    }

    // Delete Project Confirmation Dialog
    deletingProject?.let { proj ->
        AlertDialog(
            onDismissRequest = { deletingProject = null },
            title = { Text(strings.deleteProject) },
            text = { Text("${proj.name}\n\n${strings.confirm}?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProject(proj.id)
                        deletingProject = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(strings.delete) }
            },
            dismissButton = {
                TextButton(onClick = { deletingProject = null }) { Text(strings.cancel) }
            },
        )
    }

    // Move Conversation to Project Dialog
    moveTargetConv?.let { conv ->
        AlertDialog(
            onDismissRequest = { moveTargetConv = null },
            title = { Text(strings.moveToProject) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val isUnassigned = conv.projectId == null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isUnassigned) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            )
                            .clickable {
                                onMoveConversationToProject(conv.id, null)
                                moveTargetConv = null
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(strings.noProject, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        if (isUnassigned) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                    projects.forEach { proj ->
                        val isCurrent = conv.projectId == proj.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                )
                                .clickable {
                                    onMoveConversationToProject(conv.id, proj.id)
                                    moveTargetConv = null
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(proj.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            if (isCurrent) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { moveTargetConv = null }) { Text(strings.close) }
            },
        )
    }
}

@Composable
private fun ProjectEditorDialog(
    title: String,
    initialName: String,
    initialDescription: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.projectName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("project_name_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.projectDescription) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("project_desc_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, description) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_project_button"),
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
private fun ConversationDrawerRow(
    conv: Conversation,
    projectName: String?,
    selected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onMoveToProject: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.surface
            )
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            .testTag("conversation_row_${conv.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (conv.isPinned) {
            Icon(
                Icons.Outlined.PushPin,
                contentDescription = strings.pinned,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = conv.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (projectName != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = projectName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Box {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier.size(44.dp).testTag("conversation_more_${conv.id}"),
            ) {
                Icon(
                    Icons.Outlined.MoreVert,
                    contentDescription = strings.edit,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                DropdownMenuItem(
                    text = { Text(if (conv.isPinned) strings.unpin else strings.pin) },
                    leadingIcon = { Icon(Icons.Outlined.PushPin, null) },
                    onClick = {
                        showMenu = false
                        onTogglePin()
                    },
                )
                DropdownMenuItem(
                    text = { Text(strings.moveToProject) },
                    leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) },
                    onClick = {
                        showMenu = false
                        onMoveToProject()
                    },
                )
                DropdownMenuItem(
                    text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = {
                        showMenu = false
                        onDelete()
                    },
                )
            }
        }
    }
}

private fun primaryNavItems(strings: AppStrings): List<Triple<AppDestination, String, ImageVector>> = listOf(
    Triple(AppDestination.CHAT, strings.navChat, Icons.AutoMirrored.Outlined.Chat),
    Triple(AppDestination.COMPARE, strings.navCompare, Icons.Outlined.CompareArrows),
    Triple(AppDestination.SETTINGS, strings.navSettings, Icons.Outlined.Settings),
)
