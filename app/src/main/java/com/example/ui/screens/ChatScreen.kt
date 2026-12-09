package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.utilities.AttachmentManager
import com.example.domain.model.AiModelInfo
import com.example.domain.model.AppSettings
import com.example.domain.model.AttachmentType
import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.MessageAttachment
import com.example.domain.model.MessageRole
import com.example.domain.model.PricingSource
import com.example.domain.model.Project
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ProviderHealthStatus
import com.example.domain.model.ReasoningEffort
import com.example.domain.model.SearchEngineAvailability
import com.example.domain.model.SearchEngineId
import com.example.domain.model.SearchEngineStatusInfo
import com.example.domain.model.SearchEngineUiState
import com.example.domain.model.SearchSelectionMode
import com.example.domain.model.ToolExecutionStatus
import com.example.localization.BidiTextProcessor
import com.example.localization.LocalAppStrings
import com.example.localization.LocalSearchManagerStrings
import com.example.reasoning.ReasoningCapabilityInfo
import com.example.ui.PendingToolApproval
import com.example.ui.components.BidiMarkdownView
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldHealthy
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.domain.model.ReportCategory
import com.example.localization.LocalComplianceStrings
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.ReportDialogState
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBlack
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    activeConversation: Conversation?,
    messages: List<ChatMessage>,
    providers: List<ProviderConfig>,
    models: List<AiModelInfo>,
    configuredKeyIds: Set<String>,
    settings: AppSettings,
    isGenerating: Boolean,
    pendingToolApproval: PendingToolApproval?,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onNavigateToProviders: () -> Unit,
    onSendMessage: (String, List<MessageAttachment>) -> Unit,
    onStopGeneration: () -> Unit,
    onRegenerate: () -> Unit,
    onEditAndResend: (ChatMessage, String) -> Unit,
    onSelectProviderAndModel: (String, String) -> Unit,
    onToggleAgentMode: () -> Unit,
    onRespondToolApproval: (Boolean) -> Unit,
    onRenameConversation: (Conversation, String) -> Unit,
    onClearConversation: () -> Unit,
    onExportConversation: (Conversation) -> Unit,
    onDeleteConversation: (String) -> Unit,
    projects: List<Project> = emptyList(),
    onMoveToProject: (Conversation, String?) -> Unit = { _, _ -> },
    // Advanced Composer Modes: Web Search, Deep Reasoning, Current Time
    webSearchEnabled: Boolean = false,
    selectedSearchEngine: SearchEngineId = SearchEngineId.AUTOMATIC,
    searchEngineStatuses: List<SearchEngineStatusInfo> = emptyList(),
    searchSelectionMode: SearchSelectionMode = SearchSelectionMode.AUTO,
    selectedSearchEngineIds: Set<String> = emptySet(),
    searchEngineUiStates: List<SearchEngineUiState> = emptyList(),
    isSearchingWeb: Boolean = false,
    searchActivityLabel: String? = null,
    deepReasoningEnabled: Boolean = false,
    reasoningEffort: ReasoningEffort = ReasoningEffort.STANDARD,
    activeReasoningCapability: ReasoningCapabilityInfo? = null,
    includeCurrentTime: Boolean = false,
    onToggleWebSearch: () -> Unit = {},
    onSelectSearchEngine: (SearchEngineId) -> Unit = {},
    onSelectMultiSearchMode: (SearchSelectionMode, Set<String>) -> Unit = { _, _ -> },
    onOpenSearchSettings: () -> Unit = {},
    onToggleDeepReasoning: () -> Unit = {},
    onSetReasoningEffort: (ReasoningEffort) -> Unit = {},
    onToggleIncludeCurrentTime: () -> Unit = {},
    onRetryWebSearch: (ChatMessage) -> Unit = {},
    onShowBanner: (String) -> Unit = {},
    reportDialogState: ReportDialogState = ReportDialogState.Idle,
    onSubmitContentReport: (ChatMessage, ReportCategory, String?) -> Unit = { _, _, _ -> },
    onResetReportDialog: () -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val sStrings = LocalSearchManagerStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    val pendingAttachments = remember { mutableStateListOf<MessageAttachment>() }
    var showModelPicker by remember { mutableStateOf(false) }
    var showSearchEnginePicker by remember { mutableStateOf(false) }
    var showEffortMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editBuffer by remember { mutableStateOf("") }
    var renamingConv by remember { mutableStateOf(false) }
    var renameBuffer by remember { mutableStateOf("") }
    var movingToProject by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var reportingMessage by remember { mutableStateOf<ChatMessage?>(null) }

    val activeProviderId = activeConversation?.providerId ?: settings.defaultProviderId
    val activeModelId = activeConversation?.modelId ?: settings.defaultModelId
    val activeProvider = providers.firstOrNull { it.id == activeProviderId }
    val activeModelInfo = models.firstOrNull { it.providerId == activeProviderId && it.id == activeModelId }
    val activeProject = remember(projects, activeConversation?.projectId) {
        activeConversation?.projectId?.let { pId -> projects.firstOrNull { it.id == pId } }
    }

    val hasAnyConfiguredProvider = providers.any { p ->
        p.isEnabled && (!p.requiresApiKey || configuredKeyIds.contains(p.id))
    }

    val multiImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(AttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val (added, errors) = AttachmentManager.attachMultipleUris(context, uris, pendingAttachments.size)
                pendingAttachments.addAll(added)
                errors.firstOrNull()?.let(onShowBanner)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            scope.launch {
                AttachmentManager.attachUri(context, uri)
                    .onSuccess { att ->
                        if (pendingAttachments.size < AttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE) {
                            pendingAttachments.add(att)
                        }
                    }
                    .onFailure { err ->
                        err.message?.let(onShowBanner)
                    }
            }
        }
    }

    val multiDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val (added, errors) = AttachmentManager.attachMultipleUris(context, uris, pendingAttachments.size)
                pendingAttachments.addAll(added)
                errors.firstOrNull()?.let(onShowBanner)
            }
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Editorial Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            shadowElevation = 1.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showDrawerButton) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier.testTag("open_drawer_button"),
                    ) {
                        Icon(Icons.Outlined.Menu, contentDescription = strings.conversations)
                    }
                }

                // Model + Provider Pill
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { showModelPicker = true }
                        .testTag("model_selector_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HealthDot(activeProvider?.healthStatus ?: ProviderHealthStatus.UNKNOWN)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeModelId,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val providerLabel = activeProvider?.name ?: activeProviderId
                            Text(
                                text = if (activeProject != null) "$providerLabel · ${activeProject.name}" else providerLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            Icons.Outlined.ExpandMore,
                            contentDescription = strings.selectModel,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Agent Mode Toggle Chip
                val agentOn = activeConversation?.agentEnabled ?: false
                FilterChip(
                    selected = agentOn,
                    onClick = onToggleAgentMode,
                    enabled = activeConversation != null,
                    label = { Text(strings.agentMode, style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.Build,
                            contentDescription = strings.agentMode,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.testTag("agent_mode_chip"),
                )

                if (activeConversation != null) {
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier.testTag("chat_more_menu"),
                        ) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = strings.edit)
                        }
                        DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(strings.rename) },
                                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                                onClick = {
                                    showMoreMenu = false
                                    renameBuffer = activeConversation.title
                                    renamingConv = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.moveToProject) },
                                leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) },
                                onClick = {
                                    showMoreMenu = false
                                    movingToProject = true
                                },
                                modifier = Modifier.testTag("chat_move_to_project_menu_item"),
                            )
                            DropdownMenuItem(
                                text = { Text(strings.exportChat) },
                                leadingIcon = { Icon(Icons.Outlined.Description, null) },
                                onClick = {
                                    showMoreMenu = false
                                    onExportConversation(activeConversation)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.clearConversation) },
                                leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                                onClick = {
                                    showMoreMenu = false
                                    onClearConversation()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showMoreMenu = false
                                    onDeleteConversation(activeConversation.id)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Message Canvas
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                EmptyChatCanvas(
                    hasConfiguredProvider = hasAnyConfiguredProvider,
                    onSetupProviders = onNavigateToProviders,
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(messages, key = { it.id }) { msg ->
                        val isLastAssistant = msg.role == MessageRole.ASSISTANT &&
                            msg.id == messages.lastOrNull { it.role == MessageRole.ASSISTANT }?.id
                        ChatMessageBubble(
                            message = msg,
                            markdownEnabled = settings.markdownEnabled,
                            isLastAssistant = isLastAssistant && !isGenerating,
                            onEdit = {
                                editingMessage = msg
                                editBuffer = msg.content
                            },
                            onRegenerate = onRegenerate,
                            onRetrySearch = { onRetryWebSearch(msg) },
                            onReport = {
                                onResetReportDialog()
                                reportingMessage = msg
                            },
                        )
                    }
                }
            }
        }

        // Pending Tool Permission Approval Card
        AnimatedVisibility(visible = pendingToolApproval != null) {
            pendingToolApproval?.let { approval ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${strings.toolApprovalRequired}: ${approval.toolName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                            Text(
                                text = approval.argumentsJson.take(260),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onRespondToolApproval(true) },
                                modifier = Modifier.testTag("approve_tool_button"),
                            ) {
                                Text(strings.approveTool)
                            }
                            OutlinedButton(
                                onClick = { onRespondToolApproval(false) },
                                modifier = Modifier.testTag("deny_tool_button"),
                            ) {
                                Text(strings.denyTool)
                            }
                        }
                    }
                }
            }
        }

        // Live Web Search Indicator
        AnimatedVisibility(visible = isSearchingWeb) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("searching_web_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = "${strings.searchingWeb} ${searchActivityLabel ?: selectedSearchEngine.displayName}...",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        // Composer Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            shadowElevation = 4.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                // Pending Attachment Cards + Vision / Extraction Warnings
                if (pendingAttachments.isNotEmpty()) {
                    val hasImages = pendingAttachments.any { it.type == AttachmentType.IMAGE }
                    if (hasImages && activeModelInfo?.capabilities?.vision == false) {
                        Text(
                            text = strings.attachmentUnsupported,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning,
                            modifier = Modifier.padding(bottom = 4.dp, start = 4.dp),
                        )
                    }
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .testTag("pending_attachments_strip"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(pendingAttachments, key = { it.id }) { att ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                border = BorderStroke(
                                    1.dp,
                                    if (att.extractionWarning != null) AmberWarning else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (att.type == AttachmentType.IMAGE && att.localUri != null) {
                                        AsyncImage(
                                            model = att.localUri,
                                            contentDescription = att.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Description,
                                            contentDescription = att.name,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.widthIn(max = 150.dp)) {
                                        Text(
                                            text = att.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val sizeStr = AttachmentManager.formatFileSize(att.sizeBytes)
                                        val metaLine = listOfNotNull(
                                            att.formatLabel.takeIf { it.isNotBlank() },
                                            sizeStr.takeIf { it.isNotBlank() },
                                        ).joinToString(" · ")
                                        if (metaLine.isNotBlank()) {
                                            Text(
                                                text = metaLine,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                        if (att.extractionWarning != null) {
                                            Text(
                                                text = att.extractionWarning,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AmberWarning,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { pendingAttachments.remove(att) },
                                        modifier = Modifier.size(30.dp).testTag("attach_remove_${att.id}"),
                                    ) {
                                        Icon(Icons.Outlined.Close, contentDescription = strings.delete, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact Composer Controls Strip: Web Search + Engine, Deep Reasoning + Effort, Current Time
                val engineShort = remember(
                    searchEngineUiStates,
                    searchSelectionMode,
                    selectedSearchEngineIds,
                    selectedSearchEngine,
                    strings,
                    sStrings,
                ) {
                    if (searchEngineUiStates.isNotEmpty()) {
                        when (searchSelectionMode) {
                            SearchSelectionMode.AUTO -> strings.searchAutomatic
                            SearchSelectionMode.ALL_ENGINES -> sStrings.searchModeAllEngines
                            SearchSelectionMode.SINGLE -> searchEngineUiStates
                                .firstOrNull { it.config.id in selectedSearchEngineIds }
                                ?.config
                                ?.name
                                ?: if (selectedSearchEngine == SearchEngineId.AUTOMATIC) strings.searchAutomatic else selectedSearchEngine.displayName
                            SearchSelectionMode.MULTI_SELECT -> "${selectedSearchEngineIds.size} ${sStrings.enginesSelectedCount}"
                        }
                    } else {
                        if (selectedSearchEngine == SearchEngineId.AUTOMATIC) strings.searchAutomatic else selectedSearchEngine.displayName
                    }
                }
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .testTag("composer_tools_row"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item {
                        FilterChip(
                            selected = webSearchEnabled,
                            onClick = onToggleWebSearch,
                            leadingIcon = {
                                Icon(Icons.Outlined.Public, contentDescription = strings.webSearch, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(
                                    text = if (webSearchEnabled) "${strings.webSearch}: $engineShort" else strings.webSearch,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("web_search_toggle_chip"),
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { showSearchEnginePicker = true },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = strings.searchEngine, modifier = Modifier.size(15.dp))
                            },
                            label = {
                                Text(
                                    text = engineShort,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingIcon = {
                                Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            modifier = Modifier.testTag("search_engine_picker_chip"),
                        )
                    }
                    item {
                        FilterChip(
                            selected = deepReasoningEnabled,
                            onClick = onToggleDeepReasoning,
                            leadingIcon = {
                                Icon(Icons.Outlined.Psychology, contentDescription = strings.deepReasoning, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(strings.deepReasoning, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("deep_reasoning_toggle_chip"),
                        )
                    }
                    if (deepReasoningEnabled) {
                        item {
                            Box {
                                val effortLabel = when (reasoningEffort) {
                                    ReasoningEffort.STANDARD -> strings.reasoningStandard
                                    ReasoningEffort.HIGH -> strings.reasoningHigh
                                    ReasoningEffort.MAXIMUM -> strings.reasoningMaximum
                                }
                                AssistChip(
                                    onClick = { showEffortMenu = true },
                                    label = { Text(effortLabel, maxLines = 1) },
                                    trailingIcon = {
                                        Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                    modifier = Modifier.testTag("reasoning_effort_chip"),
                                )
                                DropdownMenu(expanded = showEffortMenu, onDismissRequest = { showEffortMenu = false }) {
                                    ReasoningEffort.entries.forEach { eff ->
                                        val lbl = when (eff) {
                                            ReasoningEffort.STANDARD -> strings.reasoningStandard
                                            ReasoningEffort.HIGH -> strings.reasoningHigh
                                            ReasoningEffort.MAXIMUM -> strings.reasoningMaximum
                                        }
                                        DropdownMenuItem(
                                            text = { Text(lbl) },
                                            onClick = {
                                                onSetReasoningEffort(eff)
                                                showEffortMenu = false
                                            },
                                            modifier = Modifier.testTag("reasoning_effort_option_${eff.name}"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        FilterChip(
                            selected = includeCurrentTime,
                            onClick = onToggleIncludeCurrentTime,
                            leadingIcon = {
                                Icon(Icons.Outlined.AccessTime, contentDescription = strings.currentTime, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(
                                    text = if (includeCurrentTime) "${strings.currentTime}: ${TimeZone.getDefault().id}" else strings.currentTime,
                                    maxLines = 1,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("current_time_toggle_chip"),
                        )
                    }
                }

                // Honest Reasoning Model Capability Notice when Deep Reasoning is active on unsupported model
                if (deepReasoningEnabled && activeReasoningCapability != null && !activeReasoningCapability.supportsReasoning && !settings.autoSelectReasoningModel) {
                    Text(
                        text = activeReasoningCapability.notice,
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarning,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }

                val inputDir = remember(inputText) { BidiTextProcessor.detectDirection(inputText) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box {
                        IconButton(
                            onClick = { showAttachMenu = true },
                            modifier = Modifier.size(48.dp).testTag("attach_menu_button"),
                        ) {
                            Icon(Icons.Outlined.AttachFile, contentDescription = strings.attachmentMenuTitle)
                        }
                        DropdownMenu(expanded = showAttachMenu, onDismissRequest = { showAttachMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(strings.attachCamera) },
                                leadingIcon = { Icon(Icons.Outlined.CameraAlt, null) },
                                onClick = {
                                    showAttachMenu = false
                                    val captureUri = AttachmentManager.createCameraUri(context)
                                    pendingCameraUri = captureUri
                                    cameraLauncher.launch(captureUri)
                                },
                                modifier = Modifier.testTag("attach_camera_option"),
                            )
                            DropdownMenuItem(
                                text = { Text(strings.attachGallery) },
                                leadingIcon = { Icon(Icons.Outlined.Image, null) },
                                onClick = {
                                    showAttachMenu = false
                                    multiImagePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("attach_image_button"),
                            )
                            DropdownMenuItem(
                                text = { Text(strings.attachFiles) },
                                leadingIcon = { Icon(Icons.Outlined.Description, null) },
                                onClick = {
                                    showAttachMenu = false
                                    multiDocPicker.launch(arrayOf("*/*"))
                                },
                                modifier = Modifier.testTag("attach_doc_button"),
                            )
                        }
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides inputDir.toLayoutDirection()) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = { Text(strings.messagePlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            maxLines = 5,
                            shape = RoundedCornerShape(22.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_input_field"),
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    if (isGenerating) {
                        Button(
                            onClick = onStopGeneration,
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stop_generation_button"),
                        ) {
                            Icon(Icons.Outlined.Stop, contentDescription = strings.stopGeneration)
                        }
                    } else {
                        Button(
                            onClick = {
                                val text = inputText
                                val atts = pendingAttachments.toList()
                                inputText = ""
                                pendingAttachments.clear()
                                onSendMessage(text, atts)
                            },
                            enabled = inputText.isNotBlank() || pendingAttachments.isNotEmpty(),
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("send_message_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = strings.send)
                        }
                    }
                }
            }
        }
    }

    // Search Engine Selector Bottom Sheet (Multi-Engine & Legacy Fallback)
    if (showSearchEnginePicker) {
        ModalBottomSheet(onDismissRequest = { showSearchEnginePicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(strings.searchEngine, style = MaterialTheme.typography.titleLarge)
                    TextButton(
                        onClick = {
                            showSearchEnginePicker = false
                            onOpenSearchSettings()
                        },
                        modifier = Modifier.testTag("open_search_settings_from_sheet"),
                    ) {
                        Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(sStrings.manageSearchEnginesTitle)
                    }
                }

                if (searchEngineUiStates.isNotEmpty()) {
                    var draftMode by remember(showSearchEnginePicker, searchSelectionMode) {
                        mutableStateOf(searchSelectionMode)
                    }
                    var draftMultiIds by remember(showSearchEnginePicker, selectedSearchEngineIds) {
                        mutableStateOf(selectedSearchEngineIds)
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        item {
                            FilterChip(
                                selected = draftMode == SearchSelectionMode.AUTO,
                                onClick = {
                                    onSelectMultiSearchMode(SearchSelectionMode.AUTO, emptySet())
                                    onSelectSearchEngine(SearchEngineId.AUTOMATIC)
                                    showSearchEnginePicker = false
                                },
                                label = { Text(strings.searchAutomatic, maxLines = 1) },
                                modifier = Modifier.testTag("search_mode_chip_AUTO"),
                            )
                        }
                        item {
                            FilterChip(
                                selected = draftMode == SearchSelectionMode.ALL_ENGINES,
                                onClick = {
                                    onSelectMultiSearchMode(SearchSelectionMode.ALL_ENGINES, emptySet())
                                    showSearchEnginePicker = false
                                },
                                label = { Text(sStrings.searchModeAllEngines, maxLines = 1) },
                                modifier = Modifier.testTag("search_mode_chip_ALL_ENGINES"),
                            )
                        }
                        item {
                            FilterChip(
                                selected = draftMode == SearchSelectionMode.SINGLE,
                                onClick = { draftMode = SearchSelectionMode.SINGLE },
                                label = { Text(sStrings.searchModeSingle, maxLines = 1) },
                                modifier = Modifier.testTag("search_mode_chip_SINGLE"),
                            )
                        }
                        item {
                            FilterChip(
                                selected = draftMode == SearchSelectionMode.MULTI_SELECT,
                                onClick = { draftMode = SearchSelectionMode.MULTI_SELECT },
                                label = { Text(sStrings.searchModeMultiSelect, maxLines = 1) },
                                modifier = Modifier.testTag("search_mode_chip_MULTI_SELECT"),
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(searchEngineUiStates, key = { it.config.id }) { item ->
                            val cfg = item.config
                            val isSelected = when (draftMode) {
                                SearchSelectionMode.MULTI_SELECT -> cfg.id in draftMultiIds
                                SearchSelectionMode.SINGLE -> cfg.id in selectedSearchEngineIds
                                SearchSelectionMode.ALL_ENGINES -> item.availability == SearchEngineAvailability.READY
                                SearchSelectionMode.AUTO -> cfg.isDefault
                            }
                            val statusColor = when (item.availability) {
                                SearchEngineAvailability.READY -> EmeraldHealthy
                                SearchEngineAvailability.REQUIRES_CREDENTIALS -> AmberWarning
                                SearchEngineAvailability.UNAVAILABLE -> MaterialTheme.colorScheme.error
                            }
                            val tagSuffix = cfg.legacyEngineId?.name ?: cfg.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .clickable {
                                        if (draftMode == SearchSelectionMode.MULTI_SELECT) {
                                            draftMultiIds = if (cfg.id in draftMultiIds) {
                                                draftMultiIds - cfg.id
                                            } else {
                                                draftMultiIds + cfg.id
                                            }
                                        } else {
                                            onSelectMultiSearchMode(SearchSelectionMode.SINGLE, setOf(cfg.id))
                                            cfg.legacyEngineId?.let(onSelectSearchEngine)
                                            showSearchEnginePicker = false
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("search_engine_option_$tagSuffix"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (draftMode == SearchSelectionMode.MULTI_SELECT) {
                                    Checkbox(
                                        checked = cfg.id in draftMultiIds,
                                        onCheckedChange = { checked ->
                                            draftMultiIds = if (checked) draftMultiIds + cfg.id else draftMultiIds - cfg.id
                                        },
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = cfg.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        )
                                        if (!cfg.isBuiltIn) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                            ) {
                                                Text(
                                                    text = "Custom",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = item.statusDetail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = statusColor.copy(alpha = 0.14f),
                                ) {
                                    val statusLbl = when (item.availability) {
                                        SearchEngineAvailability.READY -> strings.searchStatusReady
                                        SearchEngineAvailability.REQUIRES_CREDENTIALS -> strings.searchStatusKeyRequired
                                        SearchEngineAvailability.UNAVAILABLE -> strings.searchStatusUnavailable
                                    }
                                    Text(
                                        text = statusLbl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (draftMode == SearchSelectionMode.MULTI_SELECT) {
                        Button(
                            onClick = {
                                if (draftMultiIds.isNotEmpty()) {
                                    onSelectMultiSearchMode(SearchSelectionMode.MULTI_SELECT, draftMultiIds)
                                    showSearchEnginePicker = false
                                }
                            },
                            enabled = draftMultiIds.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("apply_multi_search_button"),
                        ) {
                            Text("${sStrings.applyMultiSelection} (${draftMultiIds.size})")
                        }
                    }
                } else {
                    val displayStatuses = searchEngineStatuses.ifEmpty {
                        SearchEngineId.entries.map {
                            SearchEngineStatusInfo(
                                engineId = it,
                                availability = if (it.requiresApiKey) SearchEngineAvailability.REQUIRES_CREDENTIALS else SearchEngineAvailability.READY,
                                statusDetail = if (it.requiresApiKey) strings.searchStatusKeyRequired else strings.searchStatusReady,
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 440.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(displayStatuses, key = { it.engineId.name }) { st ->
                            val isSelected = selectedSearchEngine == st.engineId
                            val statusColor = when (st.availability) {
                                SearchEngineAvailability.READY -> EmeraldHealthy
                                SearchEngineAvailability.REQUIRES_CREDENTIALS -> AmberWarning
                                SearchEngineAvailability.UNAVAILABLE -> MaterialTheme.colorScheme.error
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .clickable {
                                        onSelectSearchEngine(st.engineId)
                                        showSearchEnginePicker = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("search_engine_option_${st.engineId.name}"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (st.engineId == SearchEngineId.AUTOMATIC) strings.searchAutomatic else st.engineId.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                    Text(
                                        text = st.statusDetail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = statusColor.copy(alpha = 0.14f),
                                ) {
                                    val statusLbl = when (st.availability) {
                                        SearchEngineAvailability.READY -> strings.searchStatusReady
                                        SearchEngineAvailability.REQUIRES_CREDENTIALS -> strings.searchStatusKeyRequired
                                        SearchEngineAvailability.UNAVAILABLE -> strings.searchStatusUnavailable
                                    }
                                    Text(
                                        text = statusLbl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Quick Model Selector Sheet — shows ALL models of selected/all providers with live search
    if (showModelPicker) {
        val enabledProviders = remember(providers) { providers.filter { it.isEnabled } }
        var modelSearchQuery by remember(showModelPicker) { mutableStateOf("") }
        var selectedSheetProviderId by remember(showModelPicker, activeProviderId) {
            mutableStateOf(
                if (enabledProviders.any { it.id == activeProviderId }) activeProviderId else null
            )
        }

        val matchingEntries = remember(enabledProviders, models, selectedSheetProviderId, modelSearchQuery) {
            val scopedProviders = if (selectedSheetProviderId == null) {
                enabledProviders
            } else {
                enabledProviders.filter { it.id == selectedSheetProviderId }
            }
            scopedProviders.flatMap { prov ->
                val provModels = models.filter { it.providerId == prov.id }
                val baseList = if (provModels.isNotEmpty()) {
                    provModels
                } else if (prov.defaultModel.isNotBlank()) {
                    listOf(AiModelInfo(prov.defaultModel, prov.defaultModel, prov.id, prov.name))
                } else {
                    emptyList()
                }
                baseList.filter { m ->
                    modelSearchQuery.isBlank() ||
                        m.id.contains(modelSearchQuery, ignoreCase = true) ||
                        m.displayName.contains(modelSearchQuery, ignoreCase = true) ||
                        prov.name.contains(modelSearchQuery, ignoreCase = true)
                }.map { prov to it }
            }
        }

        ModalBottomSheet(onDismissRequest = { showModelPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(strings.selectModel, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${matchingEntries.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                OutlinedTextField(
                    value = modelSearchQuery,
                    onValueChange = { modelSearchQuery = it },
                    placeholder = { Text(strings.searchModels, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (modelSearchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { modelSearchQuery = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = strings.close, modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_model_search_input"),
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item {
                        FilterChip(
                            selected = selectedSheetProviderId == null,
                            onClick = { selectedSheetProviderId = null },
                            label = { Text(strings.allProviders) },
                        )
                    }
                    items(enabledProviders, key = { it.id }) { prov ->
                        val count = models.count { it.providerId == prov.id }
                        FilterChip(
                            selected = selectedSheetProviderId == prov.id,
                            onClick = { selectedSheetProviderId = prov.id },
                            leadingIcon = { HealthDot(prov.healthStatus) },
                            label = { Text("${prov.name} ($count)") },
                        )
                    }
                }

                if (matchingEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.noMatchingModels,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 460.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(
                            items = matchingEntries,
                            key = { (prov, model) -> "${prov.id}::${model.id}" },
                        ) { (prov, model) ->
                            val selected = prov.id == activeProviderId && model.id == activeModelId
                            val isProviderDefault = model.id == prov.defaultModel
                            val hasKey = !prov.requiresApiKey || configuredKeyIds.contains(prov.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .clickable {
                                        onSelectProviderAndModel(prov.id, model.id)
                                        showModelPicker = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("chat_model_option_${prov.id}_${model.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    CompositionLocalProvider(LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                                        Text(
                                            text = model.id,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (selected || isProviderDefault) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = prov.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (isProviderDefault) {
                                            Text(
                                                text = "• ${strings.defaultBadge}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        if (!hasKey) {
                                            Text(
                                                text = "• Key Missing",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                                if (selected) {
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        contentDescription = strings.selectModel,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Edit & Resend Dialog
    editingMessage?.let { targetMsg ->
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text(strings.editAndResend) },
            text = {
                OutlinedTextField(
                    value = editBuffer,
                    onValueChange = { editBuffer = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                )
            },
            confirmButton = {
                Button(onClick = {
                    val updated = editBuffer
                    editingMessage = null
                    onEditAndResend(targetMsg, updated)
                }) { Text(strings.send) }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) { Text(strings.cancel) }
            },
        )
    }

    // Rename Conversation Dialog
    if (renamingConv && activeConversation != null) {
        AlertDialog(
            onDismissRequest = { renamingConv = false },
            title = { Text(strings.rename) },
            text = {
                OutlinedTextField(
                    value = renameBuffer,
                    onValueChange = { renameBuffer = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameConversation(activeConversation, renameBuffer)
                    renamingConv = false
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { renamingConv = false }) { Text(strings.cancel) }
            },
        )
    }

    // Move Conversation to Project Dialog
    if (movingToProject && activeConversation != null) {
        AlertDialog(
            onDismissRequest = { movingToProject = false },
            title = { Text(strings.moveToProject) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val isUnassigned = activeConversation.projectId == null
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
                                onMoveToProject(activeConversation, null)
                                movingToProject = false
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
                        val isCurrent = activeConversation.projectId == proj.id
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
                                    onMoveToProject(activeConversation, proj.id)
                                    movingToProject = false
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
                TextButton(onClick = { movingToProject = false }) { Text(strings.close) }
            },
        )
    }

    reportingMessage?.let { targetMsg ->
        ReportContentDialog(
            message = targetMsg,
            submissionState = reportDialogState,
            onDismiss = {
                onResetReportDialog()
                reportingMessage = null
            },
            onSubmit = { category, note ->
                onSubmitContentReport(targetMsg, category, note)
            },
            onRetry = { category, note ->
                onSubmitContentReport(targetMsg, category, note)
            },
            onShowBanner = onShowBanner,
        )
    }
}

@Composable
private fun EmptyChatCanvas(
    hasConfiguredProvider: Boolean,
    onSetupProviders: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(ObsidianBlack)
                .border(2.dp, Brush.linearGradient(listOf(GoldAccent, MaterialTheme.colorScheme.primary)), RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.hba_ai_agent_icon_1796645993878),
                contentDescription = strings.appName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = strings.emptyChatTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = strings.emptyChatSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 420.dp),
        )
        if (!hasConfiguredProvider) {
            Spacer(modifier = Modifier.height(18.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.widthIn(max = 420.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.configureProviderPrompt, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onSetupProviders,
                        modifier = Modifier.testTag("empty_setup_providers_btn"),
                    ) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.setupProvidersAction)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    markdownEnabled: Boolean,
    isLastAssistant: Boolean,
    onEdit: () -> Unit,
    onRegenerate: () -> Unit,
    onRetrySearch: () -> Unit = {},
    onReport: () -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val cStrings = LocalComplianceStrings.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showReasoning by remember { mutableStateOf(false) }
    var showToolLogs by remember { mutableStateOf(false) }
    var showSources by remember { mutableStateOf(false) }

    val isUser = message.role == MessageRole.USER
    val containerColor = when {
        message.isError -> MaterialTheme.colorScheme.errorContainer
        isUser -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 18.dp,
            ),
            color = containerColor,
            border = if (!isUser && !message.isError) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            } else null,
            modifier = Modifier.widthIn(max = 640.dp).let {
                if (!isUser) it.fillMaxWidth() else it
            },
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Provider & Model Attribution Header for Assistant
                if (!isUser && (message.providerName != null || message.modelId != null)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(bottom = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = "${message.providerName.orEmpty()} · ${message.modelId.orEmpty()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (message.reasoningMetadata?.applied == true) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = "${strings.deepReasoning}: ${message.reasoningMetadata.effort.name.lowercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (message.isStreaming) {
                            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp)
                        }
                    }
                }

                // Device Time Context Badge on User message (captured locally at send time)
                if (isUser && message.timeContext != null) {
                    val tc = message.timeContext
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                        modifier = Modifier.padding(bottom = 6.dp).testTag("message_time_badge_${message.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Outlined.AccessTime, null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "${tc.localDate} ${tc.localTime} · ${tc.timeZoneId} (${tc.utcOffset}) · ${strings.localClockBadge}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Honest Reasoning Notice if requested on unsupported model
                if (!isUser && message.reasoningMetadata?.requested == true && !message.reasoningMetadata.applied && !message.reasoningMetadata.note.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(bottom = 6.dp),
                    ) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = AmberWarning, modifier = Modifier.size(14.dp))
                        Text(
                            text = message.reasoningMetadata.note,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning,
                        )
                    }
                }

                // Attachments Preview
                if (message.attachments.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        items(message.attachments, key = { it.id }) { att ->
                            if (att.type == AttachmentType.IMAGE && att.localUri != null) {
                                AsyncImage(
                                    model = att.localUri,
                                    contentDescription = att.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                            } else {
                                val meta = listOfNotNull(
                                    att.formatLabel.takeIf { it.isNotBlank() },
                                    AttachmentManager.formatFileSize(att.sizeBytes).takeIf { it.isNotBlank() },
                                ).joinToString(" · ")
                                AssistChip(
                                    onClick = {},
                                    label = {
                                        Text(
                                            text = if (meta.isNotBlank()) "${att.name} ($meta)" else att.name,
                                            maxLines = 1,
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Outlined.Description, null, modifier = Modifier.size(16.dp)) },
                                )
                            }
                        }
                    }
                }

                // Reasoning / Thinking Collapsible (public summaries only)
                if (!message.reasoningContent.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clickable { showReasoning = !showReasoning },
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Psychology, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.deepReasoning, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                Icon(if (showReasoning) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, modifier = Modifier.size(16.dp))
                            }
                            AnimatedVisibility(visible = showReasoning) {
                                Text(
                                    text = message.reasoningContent,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }

                // Tool Execution Traces
                if (message.toolRecords.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clickable { showToolLogs = !showToolLogs },
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Build, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${strings.agentMode}: ${message.toolRecords.size} tool(s)",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(if (showToolLogs) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, modifier = Modifier.size(16.dp))
                            }
                            AnimatedVisibility(visible = showToolLogs) {
                                Column(
                                    modifier = Modifier.padding(top = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    message.toolRecords.forEach { rec ->
                                        val statusColor = when (rec.status) {
                                            ToolExecutionStatus.SUCCESS -> EmeraldHealthy
                                            ToolExecutionStatus.FAILED -> MaterialTheme.colorScheme.error
                                            ToolExecutionStatus.DENIED -> AmberWarning
                                        }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.surface)
                                                .padding(8.dp),
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(rec.toolName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                                Text("${rec.status.name} · ${rec.durationMs}ms", style = MaterialTheme.typography.labelSmall, color = statusColor)
                                            }
                                            Text(rec.output.take(300), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Error Icon if failed
                if (message.isError) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
                        Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.connectionFailed, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    }
                }

                // Main Content with Bidi Markdown
                if (message.content.isNotBlank()) {
                    SelectionContainer {
                        BidiMarkdownView(
                            content = message.content,
                            markdownEnabled = markdownEnabled && !message.isError,
                        )
                    }
                }

                // Web Search Sources / Citations Collapsible Card
                if (!isUser && (message.citations.isNotEmpty() || message.searchMetadata != null)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showSources = !showSources }
                            .testTag("sources_card_${message.id}"),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Public, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                val engineText = message.searchMetadata?.actualEngineName.orEmpty()
                                val fallbackTag = if (message.searchMetadata?.usedFallback == true) " · ${strings.searchFallbackNotice}" else ""
                                Text(
                                    text = "${strings.searchSourcesTitle} (${message.citations.size}) · $engineText$fallbackTag",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(if (showSources) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = strings.searchUnverifiedNotice,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            message.searchMetadata?.errorMessage?.let { note ->
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberWarning,
                                )
                            }
                            AnimatedVisibility(visible = showSources) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    message.citations.forEachIndexed { idx, cit ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    runCatching {
                                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cit.url))
                                                        context.startActivity(intent)
                                                    }
                                                },
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = "[${idx + 1}] ${cit.title}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    if (cit.engineName.isNotBlank()) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                                        ) {
                                                            Text(
                                                                text = cit.engineName,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                                            )
                                                        }
                                                    }
                                                    Icon(
                                                        Icons.AutoMirrored.Outlined.OpenInNew,
                                                        contentDescription = strings.openInBrowser,
                                                        modifier = Modifier.size(14.dp),
                                                        tint = MaterialTheme.colorScheme.primary,
                                                    )
                                                }
                                                Text(
                                                    text = cit.url,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (!cit.publishedDate.isNullOrBlank()) {
                                                    Text(
                                                        text = cit.publishedDate,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                if (cit.snippet.isNotBlank()) {
                                                    Text(
                                                        text = cit.snippet,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (!message.isStreaming) {
                                        OutlinedButton(
                                            onClick = onRetrySearch,
                                            modifier = Modifier.testTag("retry_search_button_${message.id}"),
                                        ) {
                                            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.retrySearch)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Usage & Actions Footer
                if (!message.isStreaming) {
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val usage = message.usage
                        if (usage != null && (usage.inputTokens != null || usage.outputTokens != null)) {
                            val costText = usage.costUsd?.let {
                                val tag = if (usage.pricingSource == PricingSource.PROVIDER_API) "" else "~"
                                " · $tag$${String.format(Locale.US, "%.5f", it)}"
                            }.orEmpty()
                            Text(
                                text = "${usage.inputTokens ?: 0}→${usage.outputTokens ?: 0} tok$costText",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { clipboard.setText(AnnotatedString(message.content)) },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = strings.copy, modifier = Modifier.size(16.dp))
                            }
                            if (isUser) {
                                IconButton(
                                    onClick = onEdit,
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = strings.editAndResend, modifier = Modifier.size(16.dp))
                                }
                            } else {
                                if (isLastAssistant) {
                                    IconButton(
                                        onClick = onRegenerate,
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Outlined.Refresh, contentDescription = if (message.isError) strings.retry else strings.regenerate, modifier = Modifier.size(16.dp))
                                    }
                                }
                                if (message.role == MessageRole.ASSISTANT && !message.isError) {
                                    IconButton(
                                        onClick = onReport,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("report_message_button_${message.id}"),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Flag,
                                            contentDescription = cStrings.reportActionLabel,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HealthDot(status: ProviderHealthStatus) {
    val color = when (status) {
        ProviderHealthStatus.HEALTHY -> EmeraldHealthy
        ProviderHealthStatus.DEGRADED -> AmberWarning
        ProviderHealthStatus.UNREACHABLE -> MaterialTheme.colorScheme.error
        ProviderHealthStatus.UNKNOWN -> MaterialTheme.colorScheme.outline
    }
    Box(
        modifier = Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(color)
    )
}
