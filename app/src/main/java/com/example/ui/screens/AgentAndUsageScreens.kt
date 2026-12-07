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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Token
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.security.UrlValidator
import com.example.domain.model.AgentLogEntry
import com.example.domain.model.AgentSettings
import com.example.domain.model.AgentToolDefinition
import com.example.domain.model.PricingSource
import com.example.domain.model.ToolExecutionStatus
import com.example.domain.model.ToolPermissionMode
import com.example.domain.model.UsageRecord
import com.example.localization.LocalAppStrings
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldHealthy
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentScreen(
    agentSettings: AgentSettings,
    allTools: List<AgentToolDefinition>,
    logs: List<AgentLogEntry>,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onUpdateAgentSettings: (AgentSettings) -> Unit,
    onAddCustomTool: (String, String, String) -> Unit,
    onDeleteCustomTool: (String) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    var systemPrompt by remember(agentSettings.systemPrompt) { mutableStateOf(agentSettings.systemPrompt) }
    var customInstructions by remember(agentSettings.customInstructions) { mutableStateOf(agentSettings.customInstructions) }
    var maxIterations by remember(agentSettings.maxIterations) { mutableIntStateOf(agentSettings.maxIterations) }
    var maxSeconds by remember(agentSettings.maxExecutionSeconds) { mutableIntStateOf(agentSettings.maxExecutionSeconds) }
    var showAddTool by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.agentTitle) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.close)
                        }
                    } else if (showDrawerButton) {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(Icons.Outlined.Menu, contentDescription = strings.conversations)
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddTool = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Outlined.Add, contentDescription = strings.addCustomTool)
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
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = systemPrompt,
                            onValueChange = { systemPrompt = it },
                            label = { Text(strings.systemPrompt) },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = customInstructions,
                            onValueChange = { customInstructions = it },
                            label = { Text(strings.customInstructions) },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("${strings.maxIterations}: $maxIterations", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = maxIterations.toFloat(),
                            onValueChange = { maxIterations = it.toInt() },
                            valueRange = 1f..10f,
                            steps = 8,
                        )
                        Text("${strings.maxExecutionSeconds}: $maxSeconds s", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = maxSeconds.toFloat(),
                            onValueChange = { maxSeconds = it.toInt() },
                            valueRange = 10f..180f,
                        )
                        Button(
                            onClick = {
                                onUpdateAgentSettings(
                                    agentSettings.copy(
                                        systemPrompt = systemPrompt,
                                        customInstructions = customInstructions,
                                        maxIterations = maxIterations,
                                        maxExecutionSeconds = maxSeconds,
                                    )
                                )
                            },
                            modifier = Modifier.align(Alignment.End),
                        ) { Text(strings.save) }
                    }
                }
            }

            item {
                Text(strings.toolPermissions, style = MaterialTheme.typography.titleMedium)
            }

            items(allTools, key = { it.name }) { tool ->
                val currentMode = agentSettings.toolPermissions[tool.name]
                    ?: if (tool.requiresExplicitPermissionByDefault) ToolPermissionMode.ASK_EVERY_TIME else ToolPermissionMode.ALLOW_AUTO

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Build, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${tool.displayTitle} (${tool.name})", style = MaterialTheme.typography.titleSmall)
                                Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (tool.isCustomWebhook) {
                                IconButton(onClick = { onDeleteCustomTool(tool.name) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ToolPermissionMode.ALLOW_AUTO to strings.permissionAuto,
                                ToolPermissionMode.ASK_EVERY_TIME to strings.permissionAsk,
                                ToolPermissionMode.BLOCKED to strings.permissionBlocked,
                            ).forEach { (mode, label) ->
                                FilterChip(
                                    selected = currentMode == mode,
                                    onClick = {
                                        val updatedMap = agentSettings.toolPermissions.toMutableMap()
                                        updatedMap[tool.name] = mode
                                        onUpdateAgentSettings(agentSettings.copy(toolPermissions = updatedMap))
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(strings.agentLogsTitle, style = MaterialTheme.typography.titleMedium)
            }

            if (logs.isEmpty()) {
                item {
                    Text(strings.noAgentLogs, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(logs.take(30), key = { it.id }) { log ->
                    val statusColor = when (log.status) {
                        ToolExecutionStatus.SUCCESS -> EmeraldHealthy
                        ToolExecutionStatus.FAILED -> MaterialTheme.colorScheme.error
                        ToolExecutionStatus.DENIED -> AmberWarning
                    }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(log.toolName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Text("${log.status.name} · ${log.durationMs}ms", style = MaterialTheme.typography.labelSmall, color = statusColor)
                            }
                            Text(log.inputSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(log.outputSummary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showAddTool) {
        var tName by remember { mutableStateOf("") }
        var tDesc by remember { mutableStateOf("") }
        var tUrl by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { showAddTool = false },
            title = { Text(strings.addCustomTool) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tName, onValueChange = { tName = it }, label = { Text(strings.toolName) }, singleLine = true)
                    OutlinedTextField(value = tDesc, onValueChange = { tDesc = it }, label = { Text(strings.toolDescription) }, minLines = 2)
                    OutlinedTextField(value = tUrl, onValueChange = { tUrl = it }, label = { Text(strings.toolEndpoint) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomTool(tName, tDesc, tUrl)
                        showAddTool = false
                    },
                    enabled = tName.isNotBlank() && tDesc.isNotBlank() && UrlValidator.isValidEndpointUrl(tUrl),
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showAddTool = false }) { Text(strings.cancel) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsageScreen(
    records: List<UsageRecord>,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current

    val startOfDayMs = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val startOfMonthMs = remember {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val todayRecords = remember(records) { records.filter { it.timestampMs >= startOfDayMs } }
    val monthRecords = remember(records) { records.filter { it.timestampMs >= startOfMonthMs } }

    val byProvider = remember(records) {
        records.groupBy { it.providerName }.mapValues { (_, list) ->
            Triple(
                list.sumOf { it.inputTokens },
                list.sumOf { it.outputTokens },
                list.mapNotNull { it.costUsd }.takeIf { it.isNotEmpty() }?.sum(),
            )
        }
    }

    val byModel = remember(records) {
        records.groupBy { "${it.providerName} · ${it.modelId}" }.mapValues { (_, list) ->
            Triple(
                list.sumOf { it.totalTokens },
                list.size,
                list.mapNotNull { it.costUsd }.takeIf { it.isNotEmpty() }?.sum(),
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.usageTitle) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.close)
                        }
                    } else if (showDrawerButton) {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(Icons.Outlined.Menu, contentDescription = strings.conversations)
                        }
                    }
                },
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    UsageSummaryCard(
                        title = strings.todayUsage,
                        tokens = todayRecords.sumOf { it.totalTokens },
                        cost = todayRecords.mapNotNull { it.costUsd }.takeIf { it.isNotEmpty() }?.sum(),
                        modifier = Modifier.weight(1f),
                    )
                    UsageSummaryCard(
                        title = strings.monthlyUsage,
                        tokens = monthRecords.sumOf { it.totalTokens },
                        cost = monthRecords.mapNotNull { it.costUsd }.takeIf { it.isNotEmpty() }?.sum(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (records.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Token, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.noUsageYet, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                item { Text(strings.usageByProvider, style = MaterialTheme.typography.titleMedium) }
                items(byProvider.entries.toList(), key = { it.key }) { (prov, stats) ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(prov, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${strings.inputTokens}: ${stats.first} · ${strings.outputTokens}: ${stats.second}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = stats.third?.let { "$${String.format(Locale.US, "%.4f", it)}" } ?: strings.costUnavailableTag,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                item {
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(strings.usageByModel, style = MaterialTheme.typography.titleMedium)
                }
                items(byModel.entries.toList(), key = { it.key }) { (modelKey, stats) ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(modelKey, style = MaterialTheme.typography.titleSmall)
                                Text("${stats.first} tok · ${stats.second} req", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = stats.third?.let { "$${String.format(Locale.US, "%.4f", it)}" } ?: strings.costUnavailableTag,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsageSummaryCard(
    title: String,
    tokens: Int,
    cost: Double?,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Text("$tokens", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(strings.totalTokens, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = cost?.let { "~$${String.format(Locale.US, "%.4f", it)}" } ?: strings.costUnavailableTag,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
