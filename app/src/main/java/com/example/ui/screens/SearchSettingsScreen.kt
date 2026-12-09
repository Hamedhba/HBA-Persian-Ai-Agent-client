package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.security.UrlValidator
import com.example.domain.model.AppSettings
import com.example.domain.model.SearchAdapterKind
import com.example.domain.model.SearchEngineAvailability
import com.example.domain.model.SearchEngineConfig
import com.example.domain.model.SearchEngineId
import com.example.domain.model.SearchEngineStatusInfo
import com.example.domain.model.SearchEngineTestStatus
import com.example.domain.model.SearchEngineUiState
import com.example.localization.LocalAppStrings
import com.example.localization.LocalSearchManagerStrings
import com.example.ui.components.SearchEngineEditorDialog
import com.example.ui.components.SearchImportExportDialog
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchSettingsScreen(
    settings: AppSettings,
    statuses: List<SearchEngineStatusInfo>,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onBack: () -> Unit,
    onUpdateSearchSettings: (SearchEngineId, Boolean, Boolean, String) -> Unit,
    onSaveSearchCredentials: (SearchEngineId, String?, String?) -> Unit,
    onDeleteSearchCredentials: (SearchEngineId) -> Unit,
    onGetMaskedKey: suspend (SearchEngineId) -> String,
    onGetMaskedCseId: suspend () -> String,
    // Extended Manage Search Engines parameters (optional with defaults for full backward compatibility)
    engineUiStates: List<SearchEngineUiState> = emptyList(),
    testingEngineId: String? = null,
    onUpdateGlobalPolicy: (Int, Int, Int, String) -> Unit = { _, _, _, _ -> },
    onSaveEngineConfig: (SearchEngineConfig, String?, String?) -> Unit = { _, _, _ -> },
    onDeleteCustomEngine: (String) -> Unit = {},
    onToggleEngineEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onSetDefaultEngineConfig: (String) -> Unit = {},
    onMoveEnginePriority: (String, Boolean) -> Unit = { _, _ -> },
    onTestEngineConnectivity: (SearchEngineConfig) -> Unit = {},
    onDuplicateEngine: (SearchEngineConfig) -> Unit = {},
    onRestoreBuiltInDefaults: () -> Unit = {},
    onGetMaskedEngineKey: suspend (SearchEngineConfig) -> String = { "" },
    onDeleteEngineKey: (SearchEngineConfig) -> Unit = {},
    onExportEnginesJson: suspend () -> String = { "{}" },
    onImportEnginesJson: (String) -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val sStrings = LocalSearchManagerStrings.current
    val scope = rememberCoroutineScope()

    var fallbackEnabled by remember(settings.searchFallbackEnabled) { mutableStateOf(settings.searchFallbackEnabled) }
    var fetchPageContent by remember(settings.fetchSearchPageContent) { mutableStateOf(settings.fetchSearchPageContent) }
    var timeoutStr by remember(settings.searchTimeoutSeconds) { mutableStateOf(settings.searchTimeoutSeconds.toString()) }
    var retriesStr by remember(settings.searchMaxRetries) { mutableStateOf(settings.searchMaxRetries.toString()) }
    var maxResultsStr by remember(settings.searchMaxResults) { mutableStateOf(settings.searchMaxResults.toString()) }
    var languageStr by remember(settings.searchLanguage) { mutableStateOf(settings.searchLanguage) }

    var customUrl by remember(settings.customSearchUrl) { mutableStateOf(settings.customSearchUrl) }
    var customUrlError by remember { mutableStateOf<String?>(null) }

    var editingLegacyEngine by remember { mutableStateOf<SearchEngineId?>(null) }
    var showEngineEditor by remember { mutableStateOf(false) }
    var editingEngineConfig by remember { mutableStateOf<SearchEngineConfig?>(null) }
    var showRestoreConfirm by remember { mutableStateOf(false) }
    var importExportMode by remember { mutableStateOf<Pair<Boolean, String?>?>(null) } // (visible, exportJsonOrNullForImport)

    val builtInStates = remember(engineUiStates) { engineUiStates.filter { it.config.isBuiltIn } }
    val customStates = remember(engineUiStates) { engineUiStates.filter { !it.config.isBuiltIn } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (engineUiStates.isNotEmpty()) sStrings.manageSearchEnginesTitle else strings.searchSettingsTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    Row {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("search_settings_back")) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.close)
                        }
                        if (showDrawerButton) {
                            IconButton(onClick = onOpenDrawer) {
                                Icon(Icons.Outlined.Menu, contentDescription = strings.conversations)
                            }
                        }
                    }
                },
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("search_settings_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (engineUiStates.isEmpty()) {
                // Legacy fallback layout preserved for isolated unit tests passing only legacy `statuses`
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Public, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.searchSettingsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text(strings.searchAutoFallback, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = fallbackEnabled,
                                    onCheckedChange = {
                                        fallbackEnabled = it
                                        onUpdateSearchSettings(settings.defaultSearchEngine, it, fetchPageContent, customUrl)
                                    },
                                    modifier = Modifier.testTag("search_fallback_switch"),
                                )
                            }
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text(strings.searchFetchPageContent, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = fetchPageContent,
                                    onCheckedChange = {
                                        fetchPageContent = it
                                        onUpdateSearchSettings(settings.defaultSearchEngine, fallbackEnabled, it, customUrl)
                                    },
                                    modifier = Modifier.testTag("search_page_extract_switch"),
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(
                                    value = customUrl,
                                    onValueChange = { customUrl = it; customUrlError = null },
                                    label = { Text(strings.searchCustomEndpoint) },
                                    singleLine = true,
                                    isError = customUrlError != null,
                                    supportingText = customUrlError?.let { { Text(it) } },
                                    modifier = Modifier.fillMaxWidth().testTag("custom_search_url_input"),
                                )
                            }
                            Button(
                                onClick = {
                                    val trimmed = customUrl.trim()
                                    if (trimmed.isNotEmpty() && !UrlValidator.isValidEndpointUrl(trimmed)) {
                                        customUrlError = strings.invalidUrlError
                                    } else {
                                        onUpdateSearchSettings(settings.defaultSearchEngine, fallbackEnabled, fetchPageContent, trimmed)
                                    }
                                },
                                modifier = Modifier.align(Alignment.End).testTag("save_custom_search_url"),
                            ) { Text(strings.save) }
                        }
                    }
                }
                items(statuses, key = { it.engineId.name }) { status ->
                    LegacySearchEngineCard(
                        status = status,
                        isSelectedDefault = settings.defaultSearchEngine == status.engineId,
                        onSetDefault = {
                            onUpdateSearchSettings(status.engineId, fallbackEnabled, fetchPageContent, customUrl.trim())
                        },
                        onEditKey = { editingLegacyEngine = status.engineId },
                    )
                }
            } else {
                // Full Multi-Engine Management UI
                item(key = "execution_policy_card") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Public, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(sStrings.executionPolicyTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text(strings.searchAutoFallback, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = fallbackEnabled,
                                    onCheckedChange = {
                                        fallbackEnabled = it
                                        onUpdateSearchSettings(settings.defaultSearchEngine, it, fetchPageContent, customUrl)
                                    },
                                    modifier = Modifier.testTag("search_fallback_switch"),
                                )
                            }
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text(strings.searchFetchPageContent, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = fetchPageContent,
                                    onCheckedChange = {
                                        fetchPageContent = it
                                        onUpdateSearchSettings(settings.defaultSearchEngine, fallbackEnabled, it, customUrl)
                                    },
                                    modifier = Modifier.testTag("search_page_extract_switch"),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = timeoutStr,
                                    onValueChange = { timeoutStr = it.filter { c -> c.isDigit() } },
                                    label = { Text(sStrings.fieldTimeoutSeconds) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = retriesStr,
                                    onValueChange = { retriesStr = it.filter { c -> c.isDigit() } },
                                    label = { Text(sStrings.fieldMaxRetries) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = maxResultsStr,
                                    onValueChange = { maxResultsStr = it.filter { c -> c.isDigit() } },
                                    label = { Text(sStrings.fieldMaxResults) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = languageStr,
                                    onValueChange = { languageStr = it },
                                    label = { Text(sStrings.fieldLanguageCode) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Button(
                                onClick = {
                                    onUpdateGlobalPolicy(
                                        (timeoutStr.toIntOrNull() ?: 18).coerceIn(5, 60),
                                        (retriesStr.toIntOrNull() ?: 1).coerceIn(0, 3),
                                        (maxResultsStr.toIntOrNull() ?: 6).coerceIn(1, 20),
                                        languageStr.trim().ifBlank { "en" },
                                    )
                                },
                                modifier = Modifier.align(Alignment.End).testTag("save_global_search_policy"),
                            ) { Text(strings.save) }
                        }
                    }
                }

                item(key = "management_actions_bar") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                editingEngineConfig = null
                                showEngineEditor = true
                            },
                            modifier = Modifier.testTag("add_custom_engine_button"),
                        ) {
                            Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(sStrings.addCustomEngine)
                        }
                        OutlinedButton(
                            onClick = { importExportMode = true to null },
                            modifier = Modifier.testTag("import_engines_button"),
                        ) {
                            Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(sStrings.importEngines)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val json = onExportEnginesJson()
                                    importExportMode = true to json
                                }
                            },
                            modifier = Modifier.testTag("export_engines_button"),
                        ) {
                            Icon(Icons.Outlined.Upload, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(sStrings.exportEngines)
                        }
                        OutlinedButton(
                            onClick = { showRestoreConfirm = true },
                            modifier = Modifier.testTag("restore_builtin_engines_button"),
                        ) {
                            Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(sStrings.restoreDefaults)
                        }
                    }
                }

                // Custom Search Engines Section (separate from built-in defaults)
                item(key = "custom_engines_header") {
                    Text(
                        text = "${sStrings.customEnginesHeader} (${customStates.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                if (customStates.isEmpty()) {
                    item(key = "no_custom_engines_hint") {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = sStrings.noCustomEnginesHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                } else {
                    items(customStates, key = { it.config.id }) { state ->
                        EngineConfigCard(
                            uiState = state,
                            isTesting = testingEngineId == state.config.id,
                            onToggleEnabled = { onToggleEngineEnabled(state.config.id, it) },
                            onSetDefault = { onSetDefaultEngineConfig(state.config.id) },
                            onMoveUp = { onMoveEnginePriority(state.config.id, true) },
                            onMoveDown = { onMoveEnginePriority(state.config.id, false) },
                            onTest = { onTestEngineConnectivity(state.config) },
                            onEdit = {
                                editingEngineConfig = state.config
                                showEngineEditor = true
                            },
                            onDuplicate = { onDuplicateEngine(state.config) },
                            onDelete = { onDeleteCustomEngine(state.config.id) },
                        )
                    }
                }

                // Built-in Search Engines Section
                item(key = "builtin_engines_header") {
                    Text(
                        text = "${sStrings.builtInEnginesHeader} (${builtInStates.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }

                items(builtInStates, key = { it.config.id }) { state ->
                    EngineConfigCard(
                        uiState = state,
                        isTesting = testingEngineId == state.config.id,
                        onToggleEnabled = { onToggleEngineEnabled(state.config.id, it) },
                        onSetDefault = { onSetDefaultEngineConfig(state.config.id) },
                        onMoveUp = { onMoveEnginePriority(state.config.id, true) },
                        onMoveDown = { onMoveEnginePriority(state.config.id, false) },
                        onTest = { onTestEngineConnectivity(state.config) },
                        onEdit = {
                            editingEngineConfig = state.config
                            showEngineEditor = true
                        },
                        onDuplicate = { onDuplicateEngine(state.config) },
                        onDelete = null,
                    )
                }

                // Security Notice Card
                item(key = "search_security_notice") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Security, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(sStrings.securityNoticeSearchTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                text = sStrings.securityNoticeSearchBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEngineEditor) {
        SearchEngineEditorDialog(
            initialConfig = editingEngineConfig,
            onGetMaskedKey = onGetMaskedEngineKey,
            onGetMaskedCseId = onGetMaskedCseId,
            onDismiss = { showEngineEditor = false },
            onSave = { cfg, key, cx ->
                onSaveEngineConfig(cfg, key, cx)
                showEngineEditor = false
            },
            onDeleteKey = { onDeleteEngineKey(it) },
        )
    }

    importExportMode?.let { (visible, exportJson) ->
        if (visible) {
            SearchImportExportDialog(
                initialExportJson = exportJson,
                onDismiss = { importExportMode = null },
                onImportJson = { raw ->
                    onImportEnginesJson(raw)
                    importExportMode = null
                },
            )
        }
    }

    if (showRestoreConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            title = { Text(sStrings.restoreDefaultsConfirmTitle) },
            text = { Text(sStrings.restoreDefaultsConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showRestoreConfirm = false
                        onRestoreBuiltInDefaults()
                    },
                    modifier = Modifier.testTag("confirm_restore_defaults_btn"),
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirm = false }) { Text(strings.cancel) }
            },
        )
    }

    editingLegacyEngine?.let { engineId ->
        LegacySearchCredentialsDialog(
            engineId = engineId,
            onGetMaskedKey = { onGetMaskedKey(engineId) },
            onGetMaskedCseId = onGetMaskedCseId,
            onDismiss = { editingLegacyEngine = null },
            onSave = { key, cx ->
                onSaveSearchCredentials(engineId, key, cx)
                editingLegacyEngine = null
            },
            onDelete = {
                onDeleteSearchCredentials(engineId)
                editingLegacyEngine = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EngineConfigCard(
    uiState: SearchEngineUiState,
    isTesting: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSetDefault: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val strings = LocalAppStrings.current
    val sStrings = LocalSearchManagerStrings.current
    val cfg = uiState.config
    val (badgeColor, badgeText) = when (uiState.availability) {
        SearchEngineAvailability.READY -> EmeraldHealthy to strings.searchStatusReady
        SearchEngineAvailability.REQUIRES_CREDENTIALS -> AmberWarning to strings.searchStatusKeyRequired
        SearchEngineAvailability.UNAVAILABLE -> MaterialTheme.colorScheme.error to strings.searchStatusUnavailable
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (cfg.isDefault) 1.5.dp else 1.dp,
            color = if (cfg.isDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth().testTag("search_engine_card_${cfg.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(cfg.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (cfg.adapterKind != SearchAdapterKind.PROVIDER_NATIVE) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = "${cfg.httpMethod.name} · ${cfg.responseFormat.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "${uiState.statusDetail} · ${sStrings.priorityLabel} #${cfg.priority}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (cfg.searchUrlTemplate.isNotBlank()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = cfg.searchUrlTemplate,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Switch(
                    checked = cfg.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("engine_enable_switch_${cfg.id}"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = badgeColor.copy(alpha = 0.14f)) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                if (cfg.lastTestStatus != SearchEngineTestStatus.UNTESTED) {
                    val (tColor, tLabel) = when (cfg.lastTestStatus) {
                        SearchEngineTestStatus.SUCCESS -> EmeraldHealthy to sStrings.testStatusSuccess
                        SearchEngineTestStatus.BLOCKED_OR_CAPTCHA -> AmberWarning to sStrings.testStatusBlocked
                        SearchEngineTestStatus.KEY_REQUIRED -> AmberWarning to sStrings.testStatusKeyRequired
                        SearchEngineTestStatus.FAILED -> MaterialTheme.colorScheme.error to sStrings.testStatusFailed
                        SearchEngineTestStatus.UNTESTED -> MaterialTheme.colorScheme.outline to sStrings.testStatusUntested
                    }
                    val httpPart = cfg.lastTestHttpCode?.let { " ($it)" }.orEmpty()
                    Text(
                        text = "${sStrings.lastTestPrefix}: $tLabel$httpPart",
                        style = MaterialTheme.typography.labelSmall,
                        color = tColor,
                    )
                }
            }

            if (!cfg.lastTestError.isNullOrBlank()) {
                Text(
                    text = cfg.lastTestError,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = cfg.isDefault,
                    onClick = onSetDefault,
                    label = { Text(if (cfg.isDefault) strings.defaultBadge else strings.setAsDefault) },
                    modifier = Modifier.testTag("set_default_engine_${cfg.id}"),
                )

                if (cfg.adapterKind != SearchAdapterKind.PROVIDER_NATIVE) {
                    OutlinedButton(
                        onClick = onTest,
                        enabled = !isTesting,
                        modifier = Modifier.defaultMinSize(minHeight = 38.dp).testTag("test_engine_btn_${cfg.id}"),
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.NetworkCheck, null, modifier = Modifier.size(15.dp))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isTesting) sStrings.testingEngineStatus else sStrings.testEngineAction)
                    }
                }

                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.defaultMinSize(minHeight = 38.dp).testTag("edit_engine_btn_${cfg.id}"),
                ) {
                    Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.edit)
                }

                if (cfg.adapterKind != SearchAdapterKind.PROVIDER_NATIVE) {
                    IconButton(
                        onClick = onDuplicate,
                        modifier = Modifier.testTag("duplicate_engine_btn_${cfg.id}"),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = sStrings.duplicateEngine, modifier = Modifier.size(18.dp))
                    }
                }

                IconButton(
                    onClick = onMoveUp,
                    modifier = Modifier.testTag("move_up_engine_${cfg.id}"),
                ) {
                    Icon(Icons.Outlined.ArrowUpward, contentDescription = sStrings.moveUp, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onMoveDown,
                    modifier = Modifier.testTag("move_down_engine_${cfg.id}"),
                ) {
                    Icon(Icons.Outlined.ArrowDownward, contentDescription = sStrings.moveDown, modifier = Modifier.size(18.dp))
                }

                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_engine_btn_${cfg.id}"),
                    ) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = strings.delete,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegacySearchEngineCard(
    status: SearchEngineStatusInfo,
    isSelectedDefault: Boolean,
    onSetDefault: () -> Unit,
    onEditKey: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val (badgeColor, badgeText) = when (status.availability) {
        SearchEngineAvailability.READY -> EmeraldHealthy to strings.searchStatusReady
        SearchEngineAvailability.REQUIRES_CREDENTIALS -> AmberWarning to strings.searchStatusKeyRequired
        SearchEngineAvailability.UNAVAILABLE -> MaterialTheme.colorScheme.error to strings.searchStatusUnavailable
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isSelectedDefault) 1.5.dp else 1.dp,
            color = if (isSelectedDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth().testTag("search_engine_card_${status.engineId.name}"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (status.availability == SearchEngineAvailability.READY) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                        contentDescription = badgeText,
                        tint = badgeColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (status.engineId == SearchEngineId.AUTOMATIC) strings.searchAutomatic else status.engineId.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(status.statusDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Surface(shape = RoundedCornerShape(8.dp), color = badgeColor.copy(alpha = 0.14f)) {
                    Text(badgeText, style = MaterialTheme.typography.labelSmall, color = badgeColor, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = isSelectedDefault,
                    onClick = onSetDefault,
                    label = { Text(if (isSelectedDefault) strings.defaultBadge else strings.setAsDefault) },
                    modifier = Modifier.testTag("set_default_search_${status.engineId.name}"),
                )
                if (status.engineId.requiresApiKey || status.engineId == SearchEngineId.CUSTOM) {
                    OutlinedButton(
                        onClick = onEditKey,
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("configure_search_key_${status.engineId.name}"),
                    ) {
                        Icon(Icons.Outlined.Key, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (status.hasKeyConfigured) strings.edit else strings.apiKey)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegacySearchCredentialsDialog(
    engineId: SearchEngineId,
    onGetMaskedKey: suspend () -> String,
    onGetMaskedCseId: suspend () -> String,
    onDismiss: () -> Unit,
    onSave: (String?, String?) -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var apiKey by remember(engineId) { mutableStateOf("") }
    var cseId by remember(engineId) { mutableStateOf("") }
    var maskedKey by remember(engineId) { mutableStateOf("") }
    var maskedCse by remember(engineId) { mutableStateOf("") }

    LaunchedEffect(engineId) {
        maskedKey = onGetMaskedKey()
        if (engineId.requiresSecondaryId) maskedCse = onGetMaskedCseId()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(engineId.displayName) },
        text = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (maskedKey.isNotBlank()) {
                        Text("Stored key: $maskedKey", style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily), color = MaterialTheme.colorScheme.primary)
                    }
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text(strings.apiKey) },
                        placeholder = { Text(strings.apiKeyPlaceholder) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("search_api_key_dialog_input"),
                    )
                    if (engineId.requiresSecondaryId) {
                        if (maskedCse.isNotBlank()) {
                            Text("Stored cx: $maskedCse", style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily), color = MaterialTheme.colorScheme.primary)
                        }
                        OutlinedTextField(
                            value = cseId,
                            onValueChange = { cseId = it },
                            label = { Text(strings.searchCseIdLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("search_cse_id_dialog_input"),
                        )
                    }
                    if (maskedKey.isNotBlank() || maskedCse.isNotBlank()) {
                        OutlinedButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.deleteApiKey)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(apiKey.takeIf { it.isNotBlank() }, cseId.takeIf { it.isNotBlank() }) },
                modifier = Modifier.testTag("save_search_credentials_btn"),
            ) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
    )
}
