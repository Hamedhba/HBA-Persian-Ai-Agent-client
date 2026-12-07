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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.ModelTraining
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.Conversation
import com.example.localization.LocalAppStrings
import com.example.ui.MainViewModel
import com.example.ui.screens.AgentScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CompareScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.ProvidersScreen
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
}

@Composable
fun HbaRootApp(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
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

    HbaPersianAiTheme(
        darkTheme = settings.darkTheme,
        language = settings.language,
    ) {
        val strings = LocalAppStrings.current
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val snackbarHostState = remember { SnackbarHostState() }
        var currentDestination by remember { mutableStateOf(AppDestination.CHAT) }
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

        // Handle hardware back button cleanly from secondary destinations
        BackHandler(enabled = currentDestination != AppDestination.CHAT) {
            currentDestination = AppDestination.CHAT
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
                            )
                            AppDestination.USAGE -> UsageScreen(
                                records = usageRecords,
                                showDrawerButton = showDrawerButton,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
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
                                onDeleteAllConversations = { viewModel.deleteAllConversations() },
                                onShowMessage = { viewModel.showStatus(it) },
                            )
                        }
                    }
                }
            }

            if (isExpandedTablet) {
                // Canonical Tablet Layout: NavigationRail + Persistent Sidebar + Content
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        destinationItems(strings).forEach { (dest, label, icon) ->
                            NavigationRailItem(
                                selected = currentDestination == dest,
                                onClick = { currentDestination = dest },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) },
                            )
                        }
                    }
                    if (currentDestination == AppDestination.CHAT) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.width(280.dp).fillMaxHeight(),
                        ) {
                            ConversationSidebarContent(
                                conversations = conversations,
                                activeConversationId = activeConversationId,
                                currentDestination = currentDestination,
                                includeNavLinks = false,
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
                                onNavigate = { currentDestination = it },
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        contentSlot(false)
                    }
                }
            } else {
                // Phone Layout: RTL/LTR aware ModalNavigationDrawer
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet(modifier = Modifier.width(310.dp)) {
                            ConversationSidebarContent(
                                conversations = conversations,
                                activeConversationId = activeConversationId,
                                currentDestination = currentDestination,
                                includeNavLinks = true,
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
        }
    }
}

@Composable
private fun ConversationSidebarContent(
    conversations: List<Conversation>,
    activeConversationId: String?,
    currentDestination: AppDestination,
    includeNavLinks: Boolean,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onTogglePin: (Conversation) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onNavigate: (AppDestination) -> Unit,
) {
    val strings = LocalAppStrings.current
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(conversations, searchQuery) {
        if (searchQuery.isBlank()) conversations
        else conversations.filter { it.title.contains(searchQuery, ignoreCase = true) }
    }
    val pinned = filtered.filter { it.isPinned }
    val unpinned = filtered.filterNot { it.isPinned }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
    ) {
        Text(
            text = strings.appName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = strings.brandSubtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = onNewChat,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("new_chat_button"),
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(strings.newChat)
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(strings.searchConversations, maxLines = 1) },
            leadingIcon = { Icon(Icons.Outlined.Search, null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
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
                    ConversationDrawerRow(
                        conv = conv,
                        selected = conv.id == activeConversationId && currentDestination == AppDestination.CHAT,
                        onClick = { onSelectConversation(conv.id) },
                        onTogglePin = { onTogglePin(conv) },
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
                    ConversationDrawerRow(
                        conv = conv,
                        selected = conv.id == activeConversationId && currentDestination == AppDestination.CHAT,
                        onClick = { onSelectConversation(conv.id) },
                        onTogglePin = { onTogglePin(conv) },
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

        if (includeNavLinks) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            destinationItems(strings).forEach { (dest, label, icon) ->
                NavigationDrawerItem(
                    selected = currentDestination == dest,
                    onClick = { onNavigate(dest) },
                    icon = { Icon(icon, contentDescription = label) },
                    label = { Text(label) },
                    modifier = Modifier.height(44.dp).testTag("nav_${dest.name.lowercase()}"),
                )
            }
        }
    }
}

@Composable
private fun ConversationDrawerRow(
    conv: Conversation,
    selected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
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
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("conversation_row_${conv.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = conv.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onTogglePin, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Outlined.PushPin,
                contentDescription = if (conv.isPinned) LocalAppStrings.current.unpin else LocalAppStrings.current.pin,
                tint = if (conv.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = LocalAppStrings.current.delete,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun destinationItems(strings: com.example.localization.AppStrings) = listOf(
    Triple(AppDestination.CHAT, strings.navChat, Icons.AutoMirrored.Outlined.Chat),
    Triple(AppDestination.PROVIDERS, strings.navProviders, Icons.Outlined.Hub),
    Triple(AppDestination.MODELS, strings.navModels, Icons.Outlined.ModelTraining),
    Triple(AppDestination.COMPARE, strings.navCompare, Icons.Outlined.CompareArrows),
    Triple(AppDestination.AGENT, strings.navAgent, Icons.Outlined.Build),
    Triple(AppDestination.USAGE, strings.navUsage, Icons.Outlined.BarChart),
    Triple(AppDestination.SETTINGS, strings.navSettings, Icons.Outlined.Settings),
)
