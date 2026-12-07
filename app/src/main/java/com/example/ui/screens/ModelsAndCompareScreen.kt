package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.domain.model.AiModelInfo
import com.example.domain.model.PricingSource
import com.example.domain.model.ProviderConfig
import com.example.localization.LocalAppStrings
import com.example.ui.ComparisonPanelState
import com.example.ui.components.BidiMarkdownView
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(
    providers: List<ProviderConfig>,
    models: List<AiModelInfo>,
    activeProviderId: String,
    activeModelId: String,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onRefreshProvider: (ProviderConfig) -> Unit,
    onAddManualModel: (ProviderConfig, String) -> Unit,
    onSelectModel: (String, String) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    var search by remember { mutableStateOf("") }
    var selectedProviderFilter by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(models, search, selectedProviderFilter) {
        models.filter { m ->
            val matchesProv = selectedProviderFilter == null || m.providerId == selectedProviderFilter
            val matchesQuery = search.isBlank() ||
                m.id.contains(search, ignoreCase = true) ||
                m.providerName.contains(search, ignoreCase = true)
            matchesProv && matchesQuery
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.modelsTitle) },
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
                actions = {
                    val targetProv = providers.firstOrNull { it.id == (selectedProviderFilter ?: activeProviderId) }
                    if (targetProv != null) {
                        IconButton(onClick = { onRefreshProvider(targetProv) }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = strings.refreshModels)
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Outlined.Add, contentDescription = strings.addManualModel)
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text(strings.searchModels) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedProviderFilter == null,
                    onClick = { selectedProviderFilter = null },
                    label = { Text(strings.allProviders) },
                )
                providers.filter { it.isEnabled }.forEach { prov ->
                    FilterChip(
                        selected = selectedProviderFilter == prov.id,
                        onClick = { selectedProviderFilter = if (selectedProviderFilter == prov.id) null else prov.id },
                        label = { Text(prov.name) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 84.dp),
            ) {
                items(filtered, key = { "${it.providerId}::${it.id}" }) { model ->
                    val isSelected = model.providerId == activeProviderId && model.id == activeModelId
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectModel(model.providerId, model.id) },
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(model.id, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(model.providerName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                if (isSelected) {
                                    Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                val ctxLabel = model.contextWindow?.let { "${it / 1000}K" } ?: strings.unavailable
                                Text("${strings.contextWindow}: $ctxLabel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                                val priceLabel = if (model.pricing.source == PricingSource.PROVIDER_API && model.pricing.inputPerMillionUsd != null) {
                                    "$${String.format(Locale.US, "%.2f", model.pricing.inputPerMillionUsd)}/1M in"
                                } else {
                                    strings.unavailable
                                }
                                Text("${strings.pricing}: $priceLabel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            val capTags = buildList {
                                if (model.capabilities.vision == true) add(strings.capVision)
                                if (model.capabilities.tools == true) add(strings.capTools)
                                if (model.capabilities.reasoning == true) add(strings.capReasoning)
                                if (model.capabilities.audio == true) add(strings.capAudio)
                            }
                            if (capTags.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    capTags.forEach { tag ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                        ) {
                                            Text(tag, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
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

    if (showAddDialog) {
        var targetProv by remember { mutableStateOf(providers.firstOrNull { it.id == (selectedProviderFilter ?: activeProviderId) } ?: providers.firstOrNull()) }
        var manualModelId by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(strings.addManualModel) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        providers.filter { it.isEnabled }.forEach { prov ->
                            FilterChip(
                                selected = targetProv?.id == prov.id,
                                onClick = { targetProv = prov },
                                label = { Text(prov.name) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = manualModelId,
                        onValueChange = { manualModelId = it },
                        label = { Text(strings.modelIdLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val prov = targetProv
                        if (prov != null && manualModelId.isNotBlank()) {
                            onAddManualModel(prov, manualModelId)
                            showAddDialog = false
                        }
                    },
                    enabled = targetProv != null && manualModelId.isNotBlank(),
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text(strings.cancel) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareScreen(
    providers: List<ProviderConfig>,
    models: List<AiModelInfo>,
    panels: List<ComparisonPanelState>,
    isComparing: Boolean,
    markdownEnabled: Boolean,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onRunComparison: (String, List<Pair<ProviderConfig, AiModelInfo>>) -> Unit,
    onAdoptResponse: (String, ComparisonPanelState) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val strings = LocalAppStrings.current
    var prompt by remember { mutableStateOf("") }
    val selectedKeys = remember { mutableStateListOf<String>() }
    var searchQuery by remember { mutableStateOf("") }
    var selectedProviderFilter by remember { mutableStateOf<String?>(null) }
    var pickerExpanded by remember { mutableStateOf(true) }

    val enabledProviders = remember(providers) { providers.filter { it.isEnabled } }

    // ALL models across all enabled providers (no truncation!), falling back to provider's defaultModel when none fetched yet
    val allAvailablePairs = remember(enabledProviders, models) {
        enabledProviders.flatMap { prov ->
            val pModels = models.filter { it.providerId == prov.id }.ifEmpty {
                if (prov.defaultModel.isNotBlank()) {
                    listOf(AiModelInfo(prov.defaultModel, prov.defaultModel, prov.id, prov.name))
                } else emptyList()
            }
            pModels.map { prov to it }
        }
    }

    val filteredPairs = remember(allAvailablePairs, selectedProviderFilter, searchQuery) {
        allAvailablePairs.filter { (prov, model) ->
            val matchesProv = selectedProviderFilter == null || prov.id == selectedProviderFilter
            val matchesQuery = searchQuery.isBlank() ||
                model.id.contains(searchQuery, ignoreCase = true) ||
                model.displayName.contains(searchQuery, ignoreCase = true) ||
                prov.name.contains(searchQuery, ignoreCase = true)
            matchesProv && matchesQuery
        }
    }

    val selectedPairs = remember(allAvailablePairs, selectedKeys.toList()) {
        allAvailablePairs.filter { (p, m) -> selectedKeys.contains("${p.id}::${m.id}") }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.compareTitle) },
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
                Text(strings.compareSubtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Selected Models Summary + Expand/Collapse Header
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { pickerExpanded = !pickerExpanded }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.selectModelsToCompare, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = "${strings.selectedCountLabel}: ${selectedKeys.size}/4 · ${allAvailablePairs.size} ${strings.navModels}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Icon(
                                if (pickerExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = strings.selectModelsToCompare,
                            )
                        }

                        if (selectedPairs.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(selectedPairs, key = { (p, m) -> "sel_${p.id}::${m.id}" }) { (prov, model) ->
                                    val key = "${prov.id}::${model.id}"
                                    AssistChip(
                                        onClick = { selectedKeys.remove(key) },
                                        label = {
                                            Text(
                                                "${prov.name}: ${model.id}",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        trailingIcon = {
                                            Icon(Icons.Outlined.Close, contentDescription = strings.delete, modifier = Modifier.size(14.dp))
                                        },
                                    )
                                }
                            }
                        }

                        if (pickerExpanded) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(strings.searchModels, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                                    .testTag("compare_model_search_input"),
                            )

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                item {
                                    FilterChip(
                                        selected = selectedProviderFilter == null,
                                        onClick = { selectedProviderFilter = null },
                                        label = { Text("${strings.allProviders} (${allAvailablePairs.size})") },
                                    )
                                }
                                items(enabledProviders, key = { it.id }) { prov ->
                                    val cnt = allAvailablePairs.count { it.first.id == prov.id }
                                    FilterChip(
                                        selected = selectedProviderFilter == prov.id,
                                        onClick = {
                                            selectedProviderFilter = if (selectedProviderFilter == prov.id) null else prov.id
                                        },
                                        label = { Text("${prov.name} ($cnt)") },
                                    )
                                }
                            }

                            if (filteredPairs.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = strings.noMatchingModels,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 160.dp, max = 280.dp)
                                        .testTag("compare_models_list"),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    items(
                                        items = filteredPairs,
                                        key = { (prov, model) -> "${prov.id}::${model.id}" },
                                    ) { (prov, model) ->
                                        val key = "${prov.id}::${model.id}"
                                        val isSel = selectedKeys.contains(key)
                                        val canAdd = isSel || selectedKeys.size < 4
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .border(
                                                    width = if (isSel) 1.5.dp else 1.dp,
                                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                    shape = RoundedCornerShape(12.dp),
                                                )
                                                .background(
                                                    if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                                    else MaterialTheme.colorScheme.surface
                                                )
                                                .clickable(enabled = canAdd) {
                                                    if (isSel) selectedKeys.remove(key)
                                                    else if (selectedKeys.size < 4) selectedKeys.add(key)
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                .testTag("compare_model_option_${prov.id}_${model.id}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Checkbox(
                                                checked = isSel,
                                                onCheckedChange = if (canAdd) {
                                                    { checked ->
                                                        if (checked && !isSel && selectedKeys.size < 4) selectedKeys.add(key)
                                                        else if (!checked) selectedKeys.remove(key)
                                                    }
                                                } else null,
                                                enabled = canAdd,
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                    Text(
                                                        text = model.id,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                                    )
                                                }
                                                Text(
                                                    text = prov.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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

            item {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    placeholder = { Text(strings.messagePlaceholder) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        pickerExpanded = false
                        onRunComparison(prompt, selectedPairs)
                    },
                    enabled = !isComparing && prompt.isNotBlank() && selectedPairs.size >= 2,
                    modifier = Modifier.fillMaxWidth().testTag("run_comparison_button"),
                ) {
                    if (isComparing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Outlined.CompareArrows, null)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("${strings.runComparison} (${selectedPairs.size})")
                }
            }

            items(panels, key = { it.id }) { panel ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(panel.model.id, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(panel.provider.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (panel.isStreaming) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else if (panel.latencyMs != null) {
                                AssistChip(onClick = {}, label = { Text("${panel.latencyMs} ms") })
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (panel.error != null) {
                            Text(panel.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        } else if (panel.content.isNotBlank()) {
                            BidiMarkdownView(content = panel.content, markdownEnabled = markdownEnabled)
                        }
                        if (!panel.isStreaming && panel.content.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(onClick = { onAdoptResponse(prompt, panel) }) {
                                Text(strings.choosePreferred)
                            }
                        }
                    }
                }
            }
        }
    }
}
