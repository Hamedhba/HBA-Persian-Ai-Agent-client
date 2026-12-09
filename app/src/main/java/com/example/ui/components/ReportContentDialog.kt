package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.ChatMessage
import com.example.domain.model.ContentReport
import com.example.domain.model.ReportCategory
import com.example.localization.LocalAppStrings
import com.example.localization.LocalComplianceStrings
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldHealthy

sealed interface ReportDialogState {
    data object Idle : ReportDialogState
    data object Submitting : ReportDialogState
    data class SubmittedSuccess(val report: ContentReport) : ReportDialogState
    data class NoBackendConfigured(val report: ContentReport, val payloadJson: String) : ReportDialogState
    data class Failed(val errorMessage: String, val payloadJson: String) : ReportDialogState
    data class DuplicateBlocked(val existingReport: ContentReport) : ReportDialogState
}

@Composable
fun ReportContentDialog(
    message: ChatMessage,
    submissionState: ReportDialogState,
    onDismiss: () -> Unit,
    onSubmit: (ReportCategory, String?) -> Unit,
    onRetry: (ReportCategory, String?) -> Unit,
    onShowBanner: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val cStrings = LocalComplianceStrings.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var selectedCategory by remember(message.id) { mutableStateOf(ReportCategory.HARMFUL_OR_DANGEROUS) }
    var explanation by remember(message.id) { mutableStateOf("") }

    val sendEmailAction: (String) -> Unit = { payloadJson ->
        val subject = Uri.encode("HBA Persian AI Content Report (${selectedCategory.name})")
        val body = Uri.encode(payloadJson.take(6000))
        val launched = runCatching {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:Hamed.bazargani@gmail.com?subject=$subject&body=$body")
            }
            context.startActivity(intent)
        }.isSuccess
        if (!launched) {
            clipboard.setText(AnnotatedString(payloadJson))
            onShowBanner(cStrings.reportCopiedJson)
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (submissionState !is ReportDialogState.Submitting) {
                onDismiss()
            }
        },
        icon = {
            val icon = when (submissionState) {
                is ReportDialogState.SubmittedSuccess -> Icons.Outlined.CheckCircle
                is ReportDialogState.Failed -> Icons.Outlined.ErrorOutline
                is ReportDialogState.NoBackendConfigured,
                is ReportDialogState.DuplicateBlocked -> Icons.Outlined.WarningAmber
                else -> Icons.Outlined.Flag
            }
            val tint = when (submissionState) {
                is ReportDialogState.SubmittedSuccess -> EmeraldHealthy
                is ReportDialogState.Failed -> MaterialTheme.colorScheme.error
                is ReportDialogState.NoBackendConfigured,
                is ReportDialogState.DuplicateBlocked -> AmberWarning
                else -> MaterialTheme.colorScheme.primary
            }
            Icon(icon, contentDescription = null, tint = tint)
        },
        title = {
            val titleText = when (submissionState) {
                is ReportDialogState.SubmittedSuccess -> cStrings.reportSuccessTitle
                is ReportDialogState.NoBackendConfigured -> cStrings.reportNoBackendTitle
                is ReportDialogState.Failed -> cStrings.reportErrorTitle
                is ReportDialogState.DuplicateBlocked -> cStrings.reportDuplicateTitle
                else -> cStrings.reportDialogTitle
            }
            Text(titleText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (submissionState) {
                    is ReportDialogState.Idle -> {
                        Text(
                            text = cStrings.reportDialogSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        // Preview snippet of reported response
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val meta = listOfNotNull(
                                    message.providerName,
                                    message.modelId,
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Text(
                                    text = message.content.take(180),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Text(
                            text = cStrings.reportCategoryLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ReportCategory.entries.forEach { category ->
                                val selected = selectedCategory == category
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedCategory = category }
                                        .testTag("report_category_${category.name}"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        RadioButton(
                                            selected = selected,
                                            onClick = { selectedCategory = category },
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = cStrings.categoryLabel(category),
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = explanation,
                            onValueChange = { explanation = it },
                            label = { Text(cStrings.reportExplanationLabel) },
                            placeholder = { Text(cStrings.reportExplanationHint) },
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_explanation_input"),
                        )

                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp).padding(top = 2.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = cStrings.reportMetadataNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    is ReportDialogState.Submitting -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                                .testTag("report_submitting_indicator"),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            Text(cStrings.reportSubmitting, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    is ReportDialogState.SubmittedSuccess -> {
                        Text(
                            text = cStrings.reportSuccessBody,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.testTag("report_success_message"),
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${cStrings.categoryLabel(submissionState.report.category)} • ${submissionState.report.timestampIso}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "ID: ${submissionState.report.id}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    is ReportDialogState.NoBackendConfigured -> {
                        Text(
                            text = cStrings.reportNoBackendBody,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("report_no_backend_message"),
                        )
                        OutlinedButton(
                            onClick = { sendEmailAction(submissionState.payloadJson) },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("report_email_developer_button"),
                        ) {
                            Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(cStrings.reportEmailDeveloper)
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(submissionState.payloadJson))
                                onShowBanner(cStrings.reportCopiedJson)
                            },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("report_copy_json_button"),
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(cStrings.reportCopyJson)
                        }
                    }

                    is ReportDialogState.Failed -> {
                        Text(
                            text = submissionState.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("report_error_message"),
                        )
                        OutlinedButton(
                            onClick = { sendEmailAction(submissionState.payloadJson) },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(cStrings.reportEmailDeveloper)
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(submissionState.payloadJson))
                                onShowBanner(cStrings.reportCopiedJson)
                            },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(cStrings.reportCopyJson)
                        }
                    }

                    is ReportDialogState.DuplicateBlocked -> {
                        Text(
                            text = cStrings.reportDuplicateBody,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.testTag("report_duplicate_message"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (submissionState) {
                is ReportDialogState.Idle -> {
                    Button(
                        onClick = { onSubmit(selectedCategory, explanation) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("report_submit_button"),
                    ) {
                        Text(cStrings.reportSubmitButton)
                    }
                }
                is ReportDialogState.Failed -> {
                    Button(
                        onClick = { onRetry(selectedCategory, explanation) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("report_retry_button"),
                    ) {
                        Text(cStrings.reportRetry)
                    }
                }
                is ReportDialogState.Submitting -> Unit
                else -> {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("report_done_close_button"),
                    ) {
                        Text(strings.close)
                    }
                }
            }
        },
        dismissButton = {
            if (submissionState is ReportDialogState.Idle || submissionState is ReportDialogState.Failed) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(strings.cancel)
                }
            }
        },
    )
}
