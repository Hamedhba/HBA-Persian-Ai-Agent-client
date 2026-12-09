package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.ModelTraining
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.domain.model.AppSettings
import com.example.domain.model.Conversation
import com.example.domain.model.DistributionChannel
import com.example.domain.model.LocalStorageSummary
import com.example.domain.model.RoutingStrategy
import com.example.domain.model.UpdateAvailabilityStatus
import com.example.domain.model.UpdateCheckState
import com.example.localization.AppLanguage
import com.example.localization.EnglishStrings
import com.example.localization.LocalAppStrings
import com.example.localization.LocalUpdateStrings
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetDarkTheme: (Boolean) -> Unit,
    onUpdateRouting: (RoutingStrategy, Boolean, Int) -> Unit,
    onUpdateChatPreferences: (Boolean, Int, Int, Float, Int) -> Unit,
    onExportAllJson: suspend () -> String,
    onImportJson: suspend (String) -> Result<Int>,
    onDeleteAllConversations: () -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenProviders: () -> Unit = {},
    onOpenModels: () -> Unit = {},
    onOpenAgent: () -> Unit = {},
    onOpenUsage: () -> Unit = {},
    onOpenCompare: () -> Unit = {},
    onOpenSearchSettings: () -> Unit = {},
    onUpdateAutoSelectReasoningModel: (Boolean) -> Unit = {},
    onUpdateAlwaysIncludeCurrentTime: (Boolean) -> Unit = {},
    conversations: List<Conversation> = emptyList(),
    storageSummary: LocalStorageSummary = LocalStorageSummary(),
    isCleaningData: Boolean = false,
    onOpenPrivacyPolicy: () -> Unit = {},
    onClearIndividualConversation: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteLocalFilesAndAttachments: () -> Unit = {},
    onClearCachedData: () -> Unit = {},
    onResetPreferences: () -> Unit = {},
    onRemoveSavedApiKeys: () -> Unit = {},
    onClearAllLocalApplicationData: () -> Unit = {},
    onSaveReportEndpointUrl: (String) -> Unit = {},
    updateState: UpdateCheckState = UpdateCheckState(),
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {},
    onOpenGitHubRepo: () -> Unit = {},
    onOpenGitHubReleases: () -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val uStrings = LocalUpdateStrings.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var markdownEnabled by remember(settings.markdownEnabled) { mutableStateOf(settings.markdownEnabled) }
    var maxContext by remember(settings.maxContextMessages) { mutableIntStateOf(settings.maxContextMessages) }
    var maxTokens by remember(settings.defaultMaxOutputTokens) { mutableIntStateOf(settings.defaultMaxOutputTokens) }
    var temperature by remember(settings.defaultTemperature) { mutableFloatStateOf(settings.defaultTemperature) }
    var timeoutSec by remember(settings.networkTimeoutSeconds) { mutableIntStateOf(settings.networkTimeoutSeconds) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = onExportAllJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                onShowMessage(strings.exportSuccess)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = context.contentResolver.openInputStream(uri)?.use {
                    String(it.readBytes(), Charsets.UTF_8)
                }.orEmpty()
                val res = onImportJson(raw)
                onShowMessage(if (res.isSuccess) strings.importSuccess else strings.importFailed)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTitle) },
                navigationIcon = {
                    if (showDrawerButton) {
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
                .padding(padding)
                .testTag("settings_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // AI Workspace Hub (Providers, Models, Agent, Usage, Compare moved inside Settings)
            item {
                SettingsCard(
                    title = strings.managementHubTitle,
                    icon = { Icon(Icons.Outlined.Hub, null, tint = MaterialTheme.colorScheme.primary) },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsNavRow(
                            icon = Icons.Outlined.Hub,
                            title = strings.navProviders,
                            subtitle = strings.providersSubtitle,
                            tag = "settings_nav_providers",
                            onClick = onOpenProviders,
                        )
                        SettingsNavRow(
                            icon = Icons.Outlined.ModelTraining,
                            title = strings.navModels,
                            subtitle = strings.modelsSubtitle,
                            tag = "settings_nav_models",
                            onClick = onOpenModels,
                        )
                        SettingsNavRow(
                            icon = Icons.Outlined.Build,
                            title = strings.navAgent,
                            subtitle = strings.agentSubtitle,
                            tag = "settings_nav_agent",
                            onClick = onOpenAgent,
                        )
                        SettingsNavRow(
                            icon = Icons.Outlined.BarChart,
                            title = strings.navUsage,
                            subtitle = strings.usageSubtitle,
                            tag = "settings_nav_usage",
                            onClick = onOpenUsage,
                        )
                        SettingsNavRow(
                            icon = Icons.Outlined.CompareArrows,
                            title = strings.navCompare,
                            subtitle = strings.compareSubtitleShort,
                            tag = "settings_nav_compare",
                            onClick = onOpenCompare,
                        )
                        SettingsNavRow(
                            icon = Icons.Outlined.Public,
                            title = strings.searchSettingsTitle,
                            subtitle = strings.searchSettingsSubtitle,
                            tag = "settings_nav_search",
                            onClick = onOpenSearchSettings,
                        )
                        val updatesRowSubtitle = when (updateState.status) {
                            UpdateAvailabilityStatus.CHECKING -> uStrings.checkingForUpdatesBanner
                            UpdateAvailabilityStatus.UPDATE_AVAILABLE ->
                                "${uStrings.updateAvailableBanner} (${updateState.latestVersionLabel.orEmpty()})"
                            UpdateAvailabilityStatus.UP_TO_DATE ->
                                "${uStrings.upToDateBanner} (v${updateState.installedVersion.versionName})"
                            UpdateAvailabilityStatus.ERROR -> uStrings.checkFailedBanner
                            UpdateAvailabilityStatus.IDLE -> uStrings.navUpdatesSubtitle
                        }
                        SettingsNavRow(
                            icon = Icons.Outlined.SystemUpdate,
                            title = uStrings.navUpdatesTitle,
                            subtitle = updatesRowSubtitle,
                            tag = "settings_nav_updates",
                            onClick = {
                                if (updateState.status == UpdateAvailabilityStatus.UPDATE_AVAILABLE &&
                                    updateState.latestRelease != null
                                ) {
                                    onOpenUpdateDialog()
                                } else {
                                    onCheckForUpdates()
                                }
                            },
                        )
                    }
                }
            }

            // Language Card (Instant switch without restart)
            item {
                SettingsCard(title = strings.languageLabel, icon = { Icon(Icons.Outlined.Language, null, tint = MaterialTheme.colorScheme.primary) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.language == lang,
                                onClick = { onSetLanguage(lang) },
                                label = { Text(lang.displayName) },
                                modifier = Modifier.testTag("lang_chip_${lang.code}"),
                            )
                        }
                    }
                }
            }

            // Theme Card (Light default / Dark Obsidian & Gold)
            item {
                SettingsCard(
                    title = strings.themeLabel,
                    icon = {
                        Icon(
                            if (settings.darkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = !settings.darkTheme,
                            onClick = { onSetDarkTheme(false) },
                            label = { Text(strings.themeLight) },
                            modifier = Modifier.testTag("theme_light_chip"),
                        )
                        FilterChip(
                            selected = settings.darkTheme,
                            onClick = { onSetDarkTheme(true) },
                            label = { Text(strings.themeDark) },
                            modifier = Modifier.testTag("theme_dark_chip"),
                        )
                    }
                }
            }

            // Smart Routing & Failover
            item {
                SettingsCard(title = strings.routingTitle, icon = { Icon(Icons.Outlined.Route, null, tint = MaterialTheme.colorScheme.primary) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                RoutingStrategy.MANUAL to strings.routingManual,
                                RoutingStrategy.PRIORITY_FAILOVER to strings.routingSmartFailover,
                                RoutingStrategy.COST_AND_HEALTH_AWARE to strings.routingCostAware,
                            ).forEach { (strategy, label) ->
                                FilterChip(
                                    selected = settings.routingStrategy == strategy,
                                    onClick = { onUpdateRouting(strategy, settings.autoFailover, settings.maxRetries) },
                                    label = { Text(label) },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(strings.autoFailoverEnabled, style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = settings.autoFailover,
                                onCheckedChange = { onUpdateRouting(settings.routingStrategy, it, settings.maxRetries) },
                            )
                        }
                        Text("${strings.maxRetries}: ${settings.maxRetries}", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = settings.maxRetries.toFloat(),
                            onValueChange = { onUpdateRouting(settings.routingStrategy, settings.autoFailover, it.toInt()) },
                            valueRange = 0f..3f,
                            steps = 2,
                        )
                    }
                }
            }

            // Chat & Generation Defaults
            item {
                SettingsCard(title = strings.chatPreferences) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(strings.markdownEnabled, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(checked = markdownEnabled, onCheckedChange = { markdownEnabled = it })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(strings.autoSelectReasoningModel, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(
                                checked = settings.autoSelectReasoningModel,
                                onCheckedChange = onUpdateAutoSelectReasoningModel,
                                modifier = Modifier.testTag("auto_select_reasoning_switch"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(strings.alwaysIncludeTime, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(
                                checked = settings.alwaysIncludeCurrentTime,
                                onCheckedChange = onUpdateAlwaysIncludeCurrentTime,
                                modifier = Modifier.testTag("always_include_time_switch"),
                            )
                        }
                        Text("${strings.maxContextMessages}: $maxContext", style = MaterialTheme.typography.labelMedium)
                        Slider(value = maxContext.toFloat(), onValueChange = { maxContext = it.toInt() }, valueRange = 4f..60f)

                        Text("${strings.maxOutputTokens}: $maxTokens", style = MaterialTheme.typography.labelMedium)
                        Slider(value = maxTokens.toFloat(), onValueChange = { maxTokens = it.toInt() }, valueRange = 512f..16384f)

                        Text("${strings.temperature}: ${String.format(Locale.US, "%.2f", temperature)}", style = MaterialTheme.typography.labelMedium)
                        Slider(value = temperature, onValueChange = { temperature = it }, valueRange = 0f..2f)

                        Text("${strings.timeoutSeconds}: $timeoutSec s", style = MaterialTheme.typography.labelMedium)
                        Slider(value = timeoutSec.toFloat(), onValueChange = { timeoutSec = it.toInt() }, valueRange = 15f..180f)

                        Button(
                            onClick = {
                                onUpdateChatPreferences(markdownEnabled, maxContext, maxTokens, temperature, timeoutSec)
                            },
                            modifier = Modifier.align(Alignment.End),
                        ) { Text(strings.save) }
                    }
                }
            }

            // Data & Privacy (index 5 - preserves About card at index 6)
            item {
                DataAndPrivacyCard(
                    conversations = conversations,
                    storageSummary = storageSummary,
                    reportEndpointUrl = settings.reportEndpointUrl,
                    isCleaningData = isCleaningData,
                    onExportAllJsonClick = { exportLauncher.launch("hba_persian_ai_chats.json") },
                    onImportJsonClick = { importLauncher.launch(arrayOf("application/json")) },
                    onOpenPrivacyPolicy = onOpenPrivacyPolicy,
                    onClearIndividualConversation = onClearIndividualConversation,
                    onClearAllChatHistory = onDeleteAllConversations,
                    onDeleteLocalFilesAndAttachments = onDeleteLocalFilesAndAttachments,
                    onClearCachedData = onClearCachedData,
                    onResetPreferences = onResetPreferences,
                    onRemoveSavedApiKeys = onRemoveSavedApiKeys,
                    onClearAllLocalApplicationData = onClearAllLocalApplicationData,
                    onSaveReportEndpointUrl = onSaveReportEndpointUrl,
                    onShowMessage = onShowMessage,
                )
            }

            // About (English only with Hamed Bazargani credit & email)
            item {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    SettingsCard(
                        title = EnglishStrings.aboutTitle,
                        icon = { Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.primary) },
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().testTag("about_section_card"),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val installedVersionName = updateState.installedVersion.versionName
                                .trim()
                                .ifEmpty { "Unavailable" }
                            val installedCodeText = "${updateState.installedVersion.versionCode} (${BuildConfig.BUILD_TYPE})"
                            val latestGitHubText = updateState.latestVersionLabel
                                ?: if (updateState.status == UpdateAvailabilityStatus.ERROR) "Unavailable" else "Not checked yet"
                            val statusText = when (updateState.status) {
                                UpdateAvailabilityStatus.UP_TO_DATE -> "Up to date"
                                UpdateAvailabilityStatus.UPDATE_AVAILABLE -> "New update available"
                                UpdateAvailabilityStatus.CHECKING -> "Checking for updates..."
                                UpdateAvailabilityStatus.ERROR -> "Unable to check for updates"
                                UpdateAvailabilityStatus.IDLE -> "Not checked yet"
                            }
                            val lastCheckText = updateState.lastCheckedAtMs?.let { ts ->
                                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ts))
                            } ?: "Never"
                            val channelText = if (updateState.distributionChannel == DistributionChannel.GOOGLE_PLAY) {
                                "Google Play"
                            } else {
                                "GitHub Release"
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    AboutVersionRow(
                                        label = "Application Version",
                                        value = installedVersionName,
                                        tag = "about_installed_version",
                                    )
                                    AboutVersionRow(
                                        label = "Build Code",
                                        value = installedCodeText,
                                        tag = "about_installed_version_code",
                                    )
                                    AboutVersionRow(
                                        label = "Latest GitHub Version",
                                        value = latestGitHubText,
                                        tag = "about_latest_version",
                                    )
                                    AboutVersionRow(
                                        label = "Update Status",
                                        value = statusText,
                                        tag = "about_update_status",
                                    )
                                    AboutVersionRow(
                                        label = "Last Check",
                                        value = lastCheckText,
                                        tag = "about_last_check_time",
                                    )
                                    AboutVersionRow(
                                        label = "Distribution Channel",
                                        value = channelText,
                                        tag = "about_distribution_channel",
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onCheckForUpdates,
                                    enabled = updateState.status != UpdateAvailabilityStatus.CHECKING,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("about_check_updates_button"),
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        if (updateState.status == UpdateAvailabilityStatus.CHECKING) "Checking..."
                                        else "Check for Updates",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (updateState.status == UpdateAvailabilityStatus.UPDATE_AVAILABLE &&
                                    updateState.latestRelease != null
                                ) {
                                    Button(
                                        onClick = onOpenUpdateDialog,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("about_open_update_button"),
                                    ) {
                                        Text("Update")
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Outlined.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Programmed & Developed by Hamed Bazargani",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            Text(
                                text = EnglishStrings.architectureNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onOpenGitHubRepo,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("about_github_repo_link"),
                                ) {
                                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("GitHub Repo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = onOpenGitHubReleases,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("about_github_releases_link"),
                                ) {
                                    Icon(Icons.Outlined.SystemUpdate, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Releases", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            val developerEmail = "Hamed.bazargani@gmail.com"
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val launched = runCatching {
                                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                                data = Uri.parse("mailto:$developerEmail")
                                            }
                                            context.startActivity(intent)
                                        }.isSuccess
                                        if (!launched) {
                                            clipboard.setText(AnnotatedString(developerEmail))
                                            onShowMessage(strings.copied)
                                        }
                                    }
                                    .testTag("about_developer_email"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Outlined.Email,
                                        contentDescription = developerEmail,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = developerEmail,
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(developerEmail))
                                            onShowMessage(strings.copied)
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.ContentCopy,
                                            contentDescription = strings.copy,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    icon()
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AboutVersionRow(
    label: String,
    value: String,
    tag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag(tag),
        )
    }
}
