package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.domain.model.SearchAdapterKind
import com.example.domain.model.SearchAuthType
import com.example.domain.model.SearchEngineConfig
import com.example.domain.model.SearchHttpMethod
import com.example.domain.model.SearchResponseFormat
import com.example.localization.LocalAppStrings
import com.example.localization.LocalSearchManagerStrings
import com.example.search.security.SearchUrlSecurityValidator
import com.example.ui.theme.JetBrainsMonoFamily
import org.json.JSONObject
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchEngineEditorDialog(
    initialConfig: SearchEngineConfig?,
    onGetMaskedKey: suspend (SearchEngineConfig) -> String,
    onGetMaskedCseId: suspend () -> String,
    onDismiss: () -> Unit,
    onSave: (SearchEngineConfig, String?, String?) -> Unit,
    onDeleteKey: (SearchEngineConfig) -> Unit,
) {
    val strings = LocalAppStrings.current
    val sStrings = LocalSearchManagerStrings.current
    val isNew = initialConfig == null
    val baseConfig = remember(initialConfig) {
        initialConfig ?: SearchEngineConfig(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = "",
            isBuiltIn = false,
            adapterKind = SearchAdapterKind.CONFIGURABLE_CUSTOM,
            priority = 200,
        )
    }

    var name by remember(baseConfig.id) { mutableStateOf(baseConfig.name) }
    var baseUrl by remember(baseConfig.id) { mutableStateOf(baseConfig.baseUrl) }
    var searchUrl by remember(baseConfig.id) { mutableStateOf(baseConfig.searchUrlTemplate) }
    var httpMethod by remember(baseConfig.id) { mutableStateOf(baseConfig.httpMethod) }
    var queryParamName by remember(baseConfig.id) { mutableStateOf(baseConfig.queryParamName) }
    var authType by remember(baseConfig.id) { mutableStateOf(baseConfig.authType) }
    var authHeaderName by remember(baseConfig.id) { mutableStateOf(baseConfig.authHeaderName) }
    var authQueryParamName by remember(baseConfig.id) { mutableStateOf(baseConfig.authQueryParamName) }
    var customHeadersJson by remember(baseConfig.id) { mutableStateOf(baseConfig.customHeadersJson) }
    var requestBodyTemplate by remember(baseConfig.id) { mutableStateOf(baseConfig.requestBodyTemplate) }
    var responseFormat by remember(baseConfig.id) { mutableStateOf(baseConfig.responseFormat) }
    var resultsJsonPath by remember(baseConfig.id) { mutableStateOf(baseConfig.resultsJsonPath) }
    var resultsHtmlSelector by remember(baseConfig.id) { mutableStateOf(baseConfig.resultsHtmlSelector) }
    var titleField by remember(baseConfig.id) { mutableStateOf(baseConfig.titleField) }
    var urlField by remember(baseConfig.id) { mutableStateOf(baseConfig.urlField) }
    var snippetField by remember(baseConfig.id) { mutableStateOf(baseConfig.snippetField) }
    var publishedDateField by remember(baseConfig.id) { mutableStateOf(baseConfig.publishedDateField) }
    var isEnabled by remember(baseConfig.id) { mutableStateOf(baseConfig.isEnabled) }
    var isDefault by remember(baseConfig.id) { mutableStateOf(baseConfig.isDefault) }
    var priorityStr by remember(baseConfig.id) { mutableStateOf(baseConfig.priority.toString()) }
    var timeoutStr by remember(baseConfig.id) { mutableStateOf(baseConfig.timeoutSeconds.toString()) }
    var retriesStr by remember(baseConfig.id) { mutableStateOf(baseConfig.maxRetries.toString()) }
    var maxResultsStr by remember(baseConfig.id) { mutableStateOf(baseConfig.maxResults.toString()) }
    var languageCode by remember(baseConfig.id) { mutableStateOf(baseConfig.languageCode) }

    var apiKeyInput by remember(baseConfig.id) { mutableStateOf("") }
    var cseIdInput by remember(baseConfig.id) { mutableStateOf("") }
    var maskedKey by remember(baseConfig.id) { mutableStateOf("") }
    var maskedCse by remember(baseConfig.id) { mutableStateOf("") }
    var validationError by remember(baseConfig.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(baseConfig.id) {
        if (!isNew) {
            maskedKey = onGetMaskedKey(baseConfig)
            if (baseConfig.requiresSecondaryId) {
                maskedCse = onGetMaskedCseId()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isNew) sStrings.addCustomEngine else sStrings.editSearchEngine,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text(sStrings.fieldEngineName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("engine_editor_name"),
                )

                val isNative = baseConfig.adapterKind == SearchAdapterKind.PROVIDER_NATIVE

                if (!isNative) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = baseUrl,
                                onValueChange = {
                                    baseUrl = it
                                    validationError = null
                                },
                                label = { Text(sStrings.fieldBaseUrl) },
                                placeholder = { Text("https://api.example.com") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("engine_editor_base_url"),
                            )
                            OutlinedTextField(
                                value = searchUrl,
                                onValueChange = {
                                    searchUrl = it
                                    validationError = null
                                },
                                label = { Text(sStrings.fieldSearchUrl) },
                                placeholder = { Text("https://api.example.com/search?q={query}&limit={limit}") },
                                modifier = Modifier.fillMaxWidth().testTag("engine_editor_search_url"),
                            )
                            Text(
                                text = sStrings.placeholdersHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                listOf("{query}", "{api_key}", "{language}", "{limit}").forEach { token ->
                                    AssistChip(
                                        onClick = { searchUrl += token },
                                        label = { Text(token, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                            }
                        }
                    }

                    // HTTP Method & Response Format
                    Text(sStrings.fieldHttpMethod, style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SearchHttpMethod.entries.forEach { method ->
                            FilterChip(
                                selected = httpMethod == method,
                                onClick = { httpMethod = method },
                                label = { Text(method.name) },
                                modifier = Modifier.testTag("engine_editor_method_${method.name}"),
                            )
                        }
                    }

                    Text(sStrings.fieldResponseFormat, style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SearchResponseFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = responseFormat == fmt,
                                onClick = { responseFormat = fmt },
                                label = { Text(fmt.name) },
                                modifier = Modifier.testTag("engine_editor_format_${fmt.name}"),
                            )
                        }
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = queryParamName,
                            onValueChange = { queryParamName = it },
                            label = { Text(sStrings.fieldQueryParamName) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("engine_editor_query_param"),
                        )
                    }

                    // Authentication Type
                    Text(sStrings.fieldAuthType, style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SearchAuthType.entries.forEach { type ->
                            FilterChip(
                                selected = authType == type,
                                onClick = { authType = type },
                                label = { Text(type.name, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("engine_editor_auth_${type.name}"),
                            )
                        }
                    }

                    if (authType != SearchAuthType.NONE || baseConfig.requiresApiKey) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (authType == SearchAuthType.API_KEY_HEADER || authType == SearchAuthType.BEARER_TOKEN) {
                                    OutlinedTextField(
                                        value = authHeaderName,
                                        onValueChange = { authHeaderName = it },
                                        label = { Text(sStrings.fieldAuthHeaderOrParamName) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else if (authType == SearchAuthType.QUERY_PARAM) {
                                    OutlinedTextField(
                                        value = authQueryParamName,
                                        onValueChange = { authQueryParamName = it },
                                        label = { Text(sStrings.fieldAuthHeaderOrParamName) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (maskedKey.isNotBlank()) {
                                    Text(
                                        text = "Stored key: $maskedKey",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                OutlinedTextField(
                                    value = apiKeyInput,
                                    onValueChange = { apiKeyInput = it },
                                    label = { Text(sStrings.fieldApiKey) },
                                    placeholder = { Text(strings.apiKeyPlaceholder) },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("engine_editor_api_key"),
                                )
                                if (baseConfig.requiresSecondaryId) {
                                    if (maskedCse.isNotBlank()) {
                                        Text(
                                            text = "Stored cx: $maskedCse",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    OutlinedTextField(
                                        value = cseIdInput,
                                        onValueChange = { cseIdInput = it },
                                        label = { Text(strings.searchCseIdLabel) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("engine_editor_cse_id"),
                                    )
                                }
                                if (!isNew && (maskedKey.isNotBlank() || maskedCse.isNotBlank())) {
                                    OutlinedButton(
                                        onClick = {
                                            onDeleteKey(baseConfig)
                                            maskedKey = ""
                                            maskedCse = ""
                                        },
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
                    }

                    // Custom Headers & Body JSON
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customHeadersJson,
                                onValueChange = {
                                    customHeadersJson = it
                                    validationError = null
                                },
                                label = { Text(sStrings.fieldCustomHeadersJson) },
                                placeholder = { Text("""{"Accept":"application/json"}""") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth().testTag("engine_editor_headers_json"),
                            )
                            if (httpMethod == SearchHttpMethod.POST || requestBodyTemplate.isNotBlank()) {
                                OutlinedTextField(
                                    value = requestBodyTemplate,
                                    onValueChange = {
                                        requestBodyTemplate = it
                                        validationError = null
                                    },
                                    label = { Text(sStrings.fieldRequestBodyJson) },
                                    placeholder = { Text("""{"query":"{query}","limit":{limit}}""") },
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth().testTag("engine_editor_body_json"),
                                )
                            }

                            if (responseFormat == SearchResponseFormat.JSON) {
                                OutlinedTextField(
                                    value = resultsJsonPath,
                                    onValueChange = { resultsJsonPath = it },
                                    label = { Text(sStrings.fieldResultsJsonPath) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("engine_editor_json_path"),
                                )
                            } else {
                                OutlinedTextField(
                                    value = resultsHtmlSelector,
                                    onValueChange = { resultsHtmlSelector = it },
                                    label = { Text(sStrings.fieldResultsHtmlSelector) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("engine_editor_html_selector"),
                                )
                            }

                            OutlinedTextField(
                                value = titleField,
                                onValueChange = { titleField = it },
                                label = { Text(sStrings.fieldTitleField) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("engine_editor_title_field"),
                            )
                            OutlinedTextField(
                                value = urlField,
                                onValueChange = { urlField = it },
                                label = { Text(sStrings.fieldUrlField) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("engine_editor_url_field"),
                            )
                            OutlinedTextField(
                                value = snippetField,
                                onValueChange = { snippetField = it },
                                label = { Text(sStrings.fieldSnippetField) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("engine_editor_snippet_field"),
                            )
                            OutlinedTextField(
                                value = publishedDateField,
                                onValueChange = { publishedDateField = it },
                                label = { Text(sStrings.fieldPublishedDateField) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("engine_editor_date_field"),
                            )
                        }
                    }
                }

                // Scheduling / Priority / Timeouts
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priorityStr,
                        onValueChange = { priorityStr = it.filter { c -> c.isDigit() } },
                        label = { Text(sStrings.priorityLabel) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = timeoutStr,
                        onValueChange = { timeoutStr = it.filter { c -> c.isDigit() } },
                        label = { Text(sStrings.fieldTimeoutSeconds) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = retriesStr,
                        onValueChange = { retriesStr = it.filter { c -> c.isDigit() } },
                        label = { Text(sStrings.fieldMaxRetries) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = maxResultsStr,
                        onValueChange = { maxResultsStr = it.filter { c -> c.isDigit() } },
                        label = { Text(sStrings.fieldMaxResults) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = languageCode,
                    onValueChange = { languageCode = it },
                    label = { Text(sStrings.fieldLanguageCode) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(strings.enabled, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isEnabled, onCheckedChange = { isEnabled = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(strings.setAsDefault, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isDefault, onCheckedChange = { isDefault = it })
                }

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = name.trim()
                    if (trimmedName.isEmpty()) {
                        validationError = "${sStrings.fieldEngineName} is required."
                        return@Button
                    }
                    val trimmedBase = baseUrl.trim()
                    val trimmedSearch = searchUrl.trim()
                    val isNative = baseConfig.adapterKind == SearchAdapterKind.PROVIDER_NATIVE
                    if (!isNative) {
                        val checkUrl = trimmedSearch.ifBlank { trimmedBase }
                        val checkRes = SearchUrlSecurityValidator.validateTemplate(rawTemplate = checkUrl)
                        if (checkRes.isFailure) {
                            validationError = sStrings.invalidHttpsUrlError
                            return@Button
                        }
                        if (customHeadersJson.isNotBlank()) {
                            val validHeaders = runCatching { JSONObject(customHeadersJson) }.isSuccess
                            if (!validHeaders) {
                                validationError = "${sStrings.fieldCustomHeadersJson}: ${sStrings.invalidJsonError}"
                                return@Button
                            }
                        }
                        if (httpMethod == SearchHttpMethod.POST && requestBodyTemplate.isNotBlank()) {
                            val testJson = requestBodyTemplate
                                .replace("{query}", "test")
                                .replace("{api_key}", "key")
                                .replace("{language}", "en")
                                .replace("{limit}", "5")
                            if (runCatching { JSONObject(testJson) }.isFailure) {
                                validationError = "${sStrings.fieldRequestBodyJson}: ${sStrings.invalidJsonError}"
                                return@Button
                            }
                        }
                    }

                    val requiresKey = baseConfig.requiresApiKey ||
                        authType in setOf(SearchAuthType.BEARER_TOKEN, SearchAuthType.API_KEY_HEADER, SearchAuthType.QUERY_PARAM, SearchAuthType.BASIC_AUTH)

                    val saved = baseConfig.copy(
                        name = trimmedName,
                        baseUrl = trimmedBase,
                        searchUrlTemplate = trimmedSearch,
                        httpMethod = httpMethod,
                        queryParamName = queryParamName.trim().ifBlank { "q" },
                        customHeadersJson = customHeadersJson.trim().ifBlank { "{}" },
                        requestBodyTemplate = requestBodyTemplate.trim(),
                        authType = authType,
                        authHeaderName = authHeaderName.trim().ifBlank { "Authorization" },
                        authQueryParamName = authQueryParamName.trim().ifBlank { "api_key" },
                        requiresApiKey = requiresKey,
                        responseFormat = responseFormat,
                        resultsJsonPath = resultsJsonPath.trim(),
                        resultsHtmlSelector = resultsHtmlSelector.trim(),
                        titleField = titleField.trim(),
                        urlField = urlField.trim(),
                        snippetField = snippetField.trim(),
                        publishedDateField = publishedDateField.trim(),
                        isEnabled = isEnabled,
                        isDefault = isDefault,
                        priority = priorityStr.toIntOrNull() ?: baseConfig.priority,
                        timeoutSeconds = (timeoutStr.toIntOrNull() ?: baseConfig.timeoutSeconds).coerceIn(5, 60),
                        maxRetries = (retriesStr.toIntOrNull() ?: baseConfig.maxRetries).coerceIn(0, 3),
                        maxResults = (maxResultsStr.toIntOrNull() ?: baseConfig.maxResults).coerceIn(1, 20),
                        languageCode = languageCode.trim().ifBlank { "en" },
                    )
                    onSave(
                        saved,
                        apiKeyInput.trim().takeIf { it.isNotEmpty() },
                        cseIdInput.trim().takeIf { it.isNotEmpty() },
                    )
                },
                modifier = Modifier.testTag("engine_editor_save_btn"),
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
fun SearchImportExportDialog(
    initialExportJson: String?,
    onDismiss: () -> Unit,
    onImportJson: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val sStrings = LocalSearchManagerStrings.current
    val clipboard = LocalClipboardManager.current
    var textBuffer by remember(initialExportJson) { mutableStateOf(initialExportJson.orEmpty()) }
    val isExportMode = initialExportJson != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(sStrings.importExportTitle, fontWeight = FontWeight.Bold) },
        text = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isExportMode) {
                        Text(
                            text = sStrings.exportReadyHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    OutlinedTextField(
                        value = textBuffer,
                        onValueChange = { if (!isExportMode) textBuffer = it },
                        readOnly = isExportMode,
                        minLines = 6,
                        maxLines = 12,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        modifier = Modifier.fillMaxWidth().testTag("search_import_export_input"),
                    )
                    if (isExportMode) {
                        OutlinedButton(
                            onClick = { clipboard.setText(AnnotatedString(textBuffer)) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.copy)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isExportMode) {
                Button(
                    onClick = { onImportJson(textBuffer) },
                    enabled = textBuffer.isNotBlank(),
                    modifier = Modifier.testTag("confirm_import_engines_btn"),
                ) {
                    Text(sStrings.importEngines)
                }
            } else {
                Button(onClick = onDismiss) { Text(strings.close) }
            }
        },
        dismissButton = {
            if (!isExportMode) {
                TextButton(onClick = onDismiss) { Text(strings.cancel) }
            }
        },
    )
}
