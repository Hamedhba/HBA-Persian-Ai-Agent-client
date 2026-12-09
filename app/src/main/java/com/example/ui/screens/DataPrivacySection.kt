package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderDelete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyOff
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.utilities.AttachmentManager
import com.example.domain.model.Conversation
import com.example.domain.model.LocalStorageSummary
import com.example.localization.LocalAppStrings
import com.example.localization.LocalComplianceStrings
import com.example.ui.theme.AmberWarning

enum class PendingDataCleanupAction {
    CLEAR_ALL_HISTORY,
    DELETE_LOCAL_FILES,
    CLEAR_CACHE,
    RESET_PREFERENCES,
    REMOVE_API_KEYS,
    CLEAR_ALL_DATA,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataAndPrivacyCard(
    conversations: List<Conversation>,
    storageSummary: LocalStorageSummary,
    reportEndpointUrl: String,
    isCleaningData: Boolean,
    onExportAllJsonClick: () -> Unit,
    onImportJsonClick: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onClearIndividualConversation: (String, Boolean) -> Unit,
    onClearAllChatHistory: () -> Unit,
    onDeleteLocalFilesAndAttachments: () -> Unit,
    onClearCachedData: () -> Unit,
    onResetPreferences: () -> Unit,
    onRemoveSavedApiKeys: () -> Unit,
    onClearAllLocalApplicationData: () -> Unit,
    onSaveReportEndpointUrl: (String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val cStrings = LocalComplianceStrings.current

    var showIndividualConvPicker by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<PendingDataCleanupAction?>(null) }
    var endpointDraft by remember(reportEndpointUrl) { mutableStateOf(reportEndpointUrl) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("data_and_privacy_section"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cStrings.dataAndPrivacyTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = cStrings.dataAndPrivacySubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isCleaningData) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().testTag("data_cleanup_progress"))
                Text(cStrings.operationInProgress, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }

            // Live local storage overview
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = cStrings.storageSummaryTitle,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            "${cStrings.storageConversationsLabel}: ${storageSummary.conversationCount} (${storageSummary.messageCount})",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Text(
                            "${cStrings.storageAttachmentsLabel}: ${storageSummary.attachmentFileCount} (${AttachmentManager.formatFileSize(storageSummary.attachmentBytes).ifBlank { "0 B" }})",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Text(
                            "${cStrings.storageCacheLabel}: ${AttachmentManager.formatFileSize(storageSummary.cacheBytes).ifBlank { "0 B" }}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Text(
                            "${cStrings.storageKeysLabel}: ${storageSummary.savedKeyCount}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            // Prominent Privacy Policy link
            DataPrivacyActionRow(
                icon = Icons.Outlined.Policy,
                title = cStrings.privacyPolicyTitle,
                subtitle = cStrings.privacyPolicySubtitle,
                isDestructive = false,
                enabled = !isCleaningData,
                tag = "settings_privacy_policy_button",
                onClick = onOpenPrivacyPolicy,
            )

            // Important Data Retention Distinction card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth().testTag("data_retention_distinction_card"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = cStrings.retentionDistinctionTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text("${cStrings.retentionLocalTitle}: ${cStrings.retentionLocalBody}", style = MaterialTheme.typography.bodySmall)
                    Text("${cStrings.retentionExternalTitle}: ${cStrings.retentionExternalBody}", style = MaterialTheme.typography.bodySmall)
                    Text("${cStrings.retentionThirdPartyTitle}: ${cStrings.retentionThirdPartyBody}", style = MaterialTheme.typography.bodySmall)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 1. Clear Individual Conversation
            DataPrivacyActionRow(
                icon = Icons.Outlined.DeleteOutline,
                title = cStrings.clearIndividualConv,
                subtitle = cStrings.clearIndividualConvDesc,
                isDestructive = false,
                enabled = !isCleaningData,
                tag = "privacy_clear_individual_conv_btn",
                onClick = { showIndividualConvPicker = true },
            )

            // 2. Clear All Chat History
            DataPrivacyActionRow(
                icon = Icons.Outlined.DeleteSweep,
                title = cStrings.clearAllChatHistory,
                subtitle = cStrings.clearAllChatHistoryDesc,
                isDestructive = true,
                enabled = !isCleaningData,
                tag = "privacy_clear_all_history_btn",
                onClick = { pendingAction = PendingDataCleanupAction.CLEAR_ALL_HISTORY },
            )

            // 3. Delete Locally Stored Files and Attachments
            DataPrivacyActionRow(
                icon = Icons.Outlined.FolderDelete,
                title = cStrings.deleteLocalFiles,
                subtitle = cStrings.deleteLocalFilesDesc,
                isDestructive = true,
                enabled = !isCleaningData,
                tag = "privacy_delete_local_files_btn",
                onClick = { pendingAction = PendingDataCleanupAction.DELETE_LOCAL_FILES },
            )

            // 4. Clear Cached Data
            DataPrivacyActionRow(
                icon = Icons.Outlined.CleaningServices,
                title = cStrings.clearCachedData,
                subtitle = cStrings.clearCachedDataDesc,
                isDestructive = false,
                enabled = !isCleaningData,
                tag = "privacy_clear_cache_btn",
                onClick = { pendingAction = PendingDataCleanupAction.CLEAR_CACHE },
            )

            // 5. Reset Application Preferences
            DataPrivacyActionRow(
                icon = Icons.Outlined.RestartAlt,
                title = cStrings.resetAppPreferences,
                subtitle = cStrings.resetAppPreferencesDesc,
                isDestructive = false,
                enabled = !isCleaningData,
                tag = "privacy_reset_prefs_btn",
                onClick = { pendingAction = PendingDataCleanupAction.RESET_PREFERENCES },
            )

            // 6. Remove Saved API Keys and Provider Credentials
            DataPrivacyActionRow(
                icon = Icons.Outlined.KeyOff,
                title = cStrings.removeApiKeys,
                subtitle = cStrings.removeApiKeysDesc,
                isDestructive = true,
                enabled = !isCleaningData,
                tag = "privacy_remove_api_keys_btn",
                onClick = { pendingAction = PendingDataCleanupAction.REMOVE_API_KEYS },
            )

            // 7. Clear All Local Application Data
            DataPrivacyActionRow(
                icon = Icons.Outlined.DeleteForever,
                title = cStrings.clearAllLocalData,
                subtitle = cStrings.clearAllLocalDataDesc,
                isDestructive = true,
                enabled = !isCleaningData,
                tag = "privacy_clear_all_data_btn",
                onClick = { pendingAction = PendingDataCleanupAction.CLEAR_ALL_DATA },
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Backup & Import (preserved from Data Management)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onExportAllJsonClick,
                    enabled = !isCleaningData,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.exportAllChats, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onImportJsonClick,
                    enabled = !isCleaningData,
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.importChats, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // Optional HTTPS Moderation Report Endpoint (for self-hosted / backend deployments)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = cStrings.reportEndpointTitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = endpointDraft,
                        onValueChange = { endpointDraft = it },
                        placeholder = { Text(cStrings.reportEndpointHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("report_endpoint_input"),
                    )
                }
                Text(
                    text = cStrings.reportEndpointHelp,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = {
                        val trimmed = endpointDraft.trim()
                        if (trimmed.isNotEmpty() && !trimmed.startsWith("https://", ignoreCase = true)) {
                            onShowMessage(cStrings.reportEndpointHttpsError)
                        } else {
                            onSaveReportEndpointUrl(trimmed)
                            onShowMessage(cStrings.reportEndpointSaved)
                        }
                    },
                    modifier = Modifier.align(Alignment.End).defaultMinSize(minHeight = 48.dp).testTag("report_endpoint_save_btn"),
                ) {
                    Text(strings.save)
                }
            }
        }
    }

    // Dialog 1: Clear/Delete Individual Conversation Picker
    if (showIndividualConvPicker) {
        AlertDialog(
            onDismissRequest = { showIndividualConvPicker = false },
            title = { Text(cStrings.clearIndividualConvDialogTitle) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (conversations.isEmpty()) {
                        Text(cStrings.noConversationsToClear, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        conversations.forEach { conv ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = conv.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                onClearIndividualConversation(conv.id, false)
                                                showIndividualConvPicker = false
                                            },
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                                                .testTag("clear_conv_messages_${conv.id}"),
                                        ) {
                                            Text(cStrings.clearIndividualConvMessagesAction, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Button(
                                            onClick = {
                                                onClearIndividualConversation(conv.id, true)
                                                showIndividualConvPicker = false
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                                                .testTag("delete_conv_row_${conv.id}"),
                                        ) {
                                            Text(cStrings.deleteIndividualConvAction, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showIndividualConvPicker = false }) { Text(strings.close) }
            },
        )
    }

    // Confirmation Dialogs for Actions 2..7
    pendingAction?.let { action ->
        val (title, body, isSevere) = when (action) {
            PendingDataCleanupAction.CLEAR_ALL_HISTORY -> Triple(
                cStrings.clearAllChatHistory,
                cStrings.confirmClearAllChatHistory,
                true,
            )
            PendingDataCleanupAction.DELETE_LOCAL_FILES -> Triple(
                cStrings.deleteLocalFiles,
                cStrings.confirmDeleteLocalFiles,
                true,
            )
            PendingDataCleanupAction.CLEAR_CACHE -> Triple(
                cStrings.clearCachedData,
                cStrings.confirmClearCachedData,
                false,
            )
            PendingDataCleanupAction.RESET_PREFERENCES -> Triple(
                cStrings.resetAppPreferences,
                cStrings.confirmResetAppPreferences,
                false,
            )
            PendingDataCleanupAction.REMOVE_API_KEYS -> Triple(
                cStrings.removeApiKeys,
                cStrings.confirmRemoveApiKeys,
                true,
            )
            PendingDataCleanupAction.CLEAR_ALL_DATA -> Triple(
                cStrings.clearAllLocalDataWarningTitle,
                cStrings.clearAllLocalDataWarningBody,
                true,
            )
        }
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            icon = {
                Icon(
                    if (isSevere) Icons.Outlined.WarningAmber else Icons.Outlined.Info,
                    contentDescription = null,
                    tint = if (isSevere) MaterialTheme.colorScheme.error else AmberWarning,
                )
            },
            title = { Text(title) },
            text = {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (action) {
                            PendingDataCleanupAction.CLEAR_ALL_HISTORY -> onClearAllChatHistory()
                            PendingDataCleanupAction.DELETE_LOCAL_FILES -> onDeleteLocalFilesAndAttachments()
                            PendingDataCleanupAction.CLEAR_CACHE -> onClearCachedData()
                            PendingDataCleanupAction.RESET_PREFERENCES -> onResetPreferences()
                            PendingDataCleanupAction.REMOVE_API_KEYS -> onRemoveSavedApiKeys()
                            PendingDataCleanupAction.CLEAR_ALL_DATA -> onClearAllLocalApplicationData()
                        }
                        pendingAction = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSevere) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("confirm_cleanup_${action.name}"),
                ) {
                    Text(strings.confirm)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingAction = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(strings.cancel)
                }
            },
        )
    }
}

@Composable
private fun DataPrivacyActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isDestructive: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val accentColor = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
