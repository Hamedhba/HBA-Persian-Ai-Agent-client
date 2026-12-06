package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.security.UrlValidator
import com.example.domain.model.ApiProtocol
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ProviderHealthStatus
import com.example.localization.LocalAppStrings
import com.example.providers.interfaces.TestConnectionResult
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProvidersScreen(
    providers: List<ProviderConfig>,
    configuredKeyIds: Set<String>,
    testingProviderId: String?,
    lastTestResult: Pair<String, TestConnectionResult>?,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onGetMaskedKey: suspend (String) -> String,
    onSaveProvider: (ProviderConfig, String?) -> Unit,
    onDeleteProvider: (String) -> Unit,
    onDeleteProviderKey: (String) -> Unit,
    onSetDefaultProvider: (ProviderConfig) -> Unit,
    onToggleEnabled: (ProviderConfig) -> Unit,
    onTestConnection: (ProviderConfig) -> Unit,
    onFetchModels: (ProviderConfig) -> Unit,
) {
    val strings = LocalAppStrings.current
    var editingProvider by remember { mutableStateOf<ProviderConfig?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.providersTitle) },
                navigationIcon = {
                    if (showDrawerButton) {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(Icons.Outlined.Menu, contentDescription = strings.conversations)
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    isCreatingNew = true
                    editingProvider = ProviderConfig(
                        id = "custom_${UUID.randomUUID().toString().take(8)}",
                        name = "",
                        baseUrl = "https://",
                        protocol = ApiProtocol.OPENAI_COMPATIBLE,
                        defaultModel = "",
                        isBuiltIn = false,
                        isEnabled = true,
                        priority = 50,
                    )
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_custom_provider_fab"),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = strings.addCustomProvider)
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Security Disclosure Banner
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.Security, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(strings.securityNoticeTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(strings.securityNoticeBody, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            items(providers, key = { it.id }) { provider ->
                val hasKey = configuredKeyIds.contains(provider.id)
                var maskedKey by remember(provider.id, hasKey) { mutableStateOf("") }
                LaunchedEffect(provider.id, hasKey) {
                    maskedKey = if (hasKey) onGetMaskedKey(provider.id) else ""
                }
                val testBanner = if (lastTestResult?.first == provider.id) lastTestResult.second else null

                ProviderCard(
                    provider = provider,
                    hasKey = hasKey,
                    maskedKey = maskedKey,
                    isTesting = testingProviderId == provider.id,
                    testResult = testBanner,
                    onEdit = {
                        isCreatingNew = false
                        editingProvider = provider
                    },
                    onToggleEnabled = { onToggleEnabled(provider) },
                    onSetDefault = { onSetDefaultProvider(provider) },
                    onTest = { onTestConnection(provider) },
                    onFetchModels = { onFetchModels(provider) },
                    onDelete = { onDeleteProvider(provider.id) },
                )
            }
            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    editingProvider?.let { target ->
        ProviderEditorDialog(
            initial = target,
            isNew = isCreatingNew,
            hasExistingKey = configuredKeyIds.contains(target.id),
            onDismiss = { editingProvider = null },
            onSave = { updated, newKey ->
                onSaveProvider(updated, newKey)
                editingProvider = null
            },
            onDeleteKey = {
                onDeleteProviderKey(target.id)
            },
        )
    }
}

@Composable
private fun ProviderCard(
    provider: ProviderConfig,
    hasKey: Boolean,
    maskedKey: String,
    isTesting: Boolean,
    testResult: TestConnectionResult?,
    onEdit: () -> Unit,
    onToggleEnabled: () -> Unit,
    onSetDefault: () -> Unit,
    onTest: () -> Unit,
    onFetchModels: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (provider.isDefault) 1.5.dp else 1.dp,
            color = if (provider.isDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HealthDot(provider.healthStatus)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(provider.name, style = MaterialTheme.typography.titleMedium)
                        if (provider.isDefault) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = strings.defaultBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "${provider.protocol.displayName} · ${provider.baseUrl}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = provider.isEnabled,
                    onCheckedChange = { onToggleEnabled() },
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(
                    onClick = onEdit,
                    leadingIcon = { Icon(Icons.Outlined.Key, null, modifier = Modifier.size(16.dp)) },
                    label = {
                        Text(
                            text = when {
                                hasKey -> maskedKey
                                !provider.requiresApiKey -> "Optional Key"
                                else -> "No API Key"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        )
                    },
                )
                Text(
                    text = provider.defaultModel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }

            if (testResult != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${if (testResult.success) strings.connectionSuccess else strings.connectionFailed}: ${testResult.message} (${testResult.latencyMs}ms)",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (testResult.success) EmeraldHealthy else MaterialTheme.colorScheme.error,
                )
            } else if (!provider.lastError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = provider.lastError,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onTest,
                    enabled = !isTesting,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.WifiTethering, null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.testConnection, style = MaterialTheme.typography.labelSmall)
                }

                OutlinedButton(
                    onClick = onFetchModels,
                    enabled = !isTesting,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.fetchModels, style = MaterialTheme.typography.labelSmall)
                }

                Spacer(modifier = Modifier.weight(1f))

                if (!provider.isDefault) {
                    IconButton(onClick = onSetDefault) {
                        Icon(Icons.Outlined.Star, contentDescription = strings.setAsDefault)
                    }
                } else {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = strings.defaultBadge, tint = MaterialTheme.colorScheme.primary)
                }

                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = strings.edit)
                }

                if (!provider.isBuiltIn) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = strings.deleteProvider, tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderEditorDialog(
    initial: ProviderConfig,
    isNew: Boolean,
    hasExistingKey: Boolean,
    onDismiss: () -> Unit,
    onSave: (ProviderConfig, String?) -> Unit,
    onDeleteKey: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf(initial.name) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var protocol by remember { mutableStateOf(initial.protocol) }
    var protocolMenuOpen by remember { mutableStateOf(false) }
    var apiKeyInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var defaultModel by remember { mutableStateOf(initial.defaultModel) }
    var customHeaders by remember { mutableStateOf(initial.customHeadersRaw) }
    var timeoutStr by remember { mutableStateOf(initial.timeoutSeconds.toString()) }
    var maxTokensStr by remember { mutableStateOf(initial.maxOutputTokens.toString()) }
    var temperature by remember { mutableFloatStateOf(initial.temperature) }
    var extraParams by remember { mutableStateOf(initial.extraParamsJson) }

    val urlValid = UrlValidator.isValidEndpointUrl(baseUrl)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) strings.addCustomProvider else "${strings.editProvider}: ${initial.name}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.providerName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("provider_name_input"),
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text(strings.apiBaseUrl) },
                        singleLine = true,
                        isError = baseUrl.isNotBlank() && !urlValid,
                        supportingText = if (baseUrl.isNotBlank() && !urlValid) {
                            { Text(strings.invalidUrlError) }
                        } else null,
                        modifier = Modifier.fillMaxWidth().testTag("provider_url_input"),
                    )
                }

                ExposedDropdownMenuBox(
                    expanded = protocolMenuOpen,
                    onExpandedChange = { protocolMenuOpen = it },
                ) {
                    OutlinedTextField(
                        value = protocol.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.apiProtocol) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = protocolMenuOpen) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = protocolMenuOpen,
                        onDismissRequest = { protocolMenuOpen = false },
                    ) {
                        ApiProtocol.entries.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.displayName) },
                                onClick = {
                                    protocol = p
                                    protocolMenuOpen = false
                                }
                            )
                        }
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text(strings.apiKey) },
                        placeholder = {
                            Text(if (hasExistingKey) "•••••••• (leave blank to keep existing)" else strings.apiKeyPlaceholder)
                        },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, null)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("provider_apikey_input"),
                    )
                }

                if (hasExistingKey) {
                    TextButton(onClick = onDeleteKey) {
                        Icon(Icons.Outlined.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.deleteApiKey, color = MaterialTheme.colorScheme.error)
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = defaultModel,
                        onValueChange = { defaultModel = it },
                        label = { Text(strings.defaultModel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("provider_model_input"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = timeoutStr,
                        onValueChange = { timeoutStr = it.filter(Char::isDigit) },
                        label = { Text(strings.timeoutSeconds) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = maxTokensStr,
                        onValueChange = { maxTokensStr = it.filter(Char::isDigit) },
                        label = { Text(strings.maxOutputTokens) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Column {
                    Text("${strings.temperature}: ${String.format(Locale.US, "%.2f", temperature)}", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = temperature,
                        onValueChange = { temperature = it },
                        valueRange = 0f..2f,
                    )
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = customHeaders,
                        onValueChange = { customHeaders = it },
                        label = { Text(strings.customHeaders) },
                        placeholder = { Text(strings.customHeadersHint) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = extraParams,
                        onValueChange = { extraParams = it },
                        label = { Text(strings.extraParameters) },
                        placeholder = { Text("{\"top_p\": 0.9}") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updated = initial.copy(
                        name = name.trim().ifBlank { "Custom Provider" },
                        baseUrl = UrlValidator.normalizeBaseUrl(baseUrl),
                        protocol = protocol,
                        defaultModel = defaultModel.trim().ifBlank { "default-model" },
                        timeoutSeconds = timeoutStr.toIntOrNull()?.coerceIn(10, 300) ?: 60,
                        maxOutputTokens = maxTokensStr.toIntOrNull()?.coerceIn(128, 200_000) ?: 4096,
                        temperature = temperature,
                        customHeadersRaw = customHeaders.trim(),
                        extraParamsJson = extraParams.trim(),
                    )
                    onSave(updated, apiKeyInput.takeIf { it.isNotBlank() })
                },
                enabled = name.isNotBlank() && urlValid && defaultModel.isNotBlank(),
                modifier = Modifier.testTag("save_provider_button"),
            ) { Text(strings.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}
