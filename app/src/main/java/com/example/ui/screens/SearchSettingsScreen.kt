package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.security.UrlValidator
import com.example.domain.model.AppSettings
import com.example.domain.model.SearchEngineAvailability
import com.example.domain.model.SearchEngineId
import com.example.domain.model.SearchEngineStatusInfo
import com.example.localization.LocalAppStrings
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalMaterial3Api::class)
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
) {
    val strings = LocalAppStrings.current
    var fallbackEnabled by remember(settings.searchFallbackEnabled) { mutableStateOf(settings.searchFallbackEnabled) }
    var fetchPageContent by remember(settings.fetchSearchPageContent) { mutableStateOf(settings.fetchSearchPageContent) }
    var customUrl by remember(settings.customSearchUrl) { mutableStateOf(settings.customSearchUrl) }
    var customUrlError by remember { mutableStateOf<String?>(null) }

    var editingEngine by remember { mutableStateOf<SearchEngineId?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.searchSettingsTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.searchSettingsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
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
                                onValueChange = {
                                    customUrl = it
                                    customUrlError = null
                                },
                                label = { Text(strings.searchCustomEndpoint) },
                                placeholder = { Text("https://my-search-gateway.example.com/search") },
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
                        ) {
                            Text(strings.save)
                        }
                    }
                }
            }

            items(statuses, key = { it.engineId.name }) { status ->
                val isSelectedDefault = settings.defaultSearchEngine == status.engineId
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
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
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
                                    Text(
                                        text = status.statusDetail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = badgeColor.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(
                                selected = isSelectedDefault,
                                onClick = {
                                    onUpdateSearchSettings(status.engineId, fallbackEnabled, fetchPageContent, customUrl.trim())
                                },
                                label = { Text(if (isSelectedDefault) strings.defaultBadge else strings.setAsDefault) },
                                modifier = Modifier.testTag("set_default_search_${status.engineId.name}"),
                            )

                            if (status.engineId.requiresApiKey || status.engineId == SearchEngineId.CUSTOM) {
                                OutlinedButton(
                                    onClick = { editingEngine = status.engineId },
                                    modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("configure_search_key_${status.engineId.name}"),
                                ) {
                                    Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (status.hasKeyConfigured) strings.edit else strings.apiKey)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingEngine?.let { engineId ->
        SearchCredentialsDialog(
            engineId = engineId,
            onGetMaskedKey = { onGetMaskedKey(engineId) },
            onGetMaskedCseId = onGetMaskedCseId,
            onDismiss = { editingEngine = null },
            onSave = { key, cx ->
                onSaveSearchCredentials(engineId, key, cx)
                editingEngine = null
            },
            onDelete = {
                onDeleteSearchCredentials(engineId)
                editingEngine = null
            },
        )
    }
}

@Composable
private fun SearchCredentialsDialog(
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
        if (engineId.requiresSecondaryId) {
            maskedCse = onGetMaskedCseId()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(engineId.displayName) },
        text = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (maskedKey.isNotBlank()) {
                        Text(
                            text = "Stored key: $maskedKey",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary,
                        )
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
                            Text(
                                text = "Stored cx: $maskedCse",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.primary,
                            )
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
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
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
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}
