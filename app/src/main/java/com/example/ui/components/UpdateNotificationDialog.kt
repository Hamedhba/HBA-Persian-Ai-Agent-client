package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shop
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.utilities.AttachmentManager
import com.example.domain.model.ApkDownloadState
import com.example.domain.model.DistributionChannel
import com.example.domain.model.UpdateCheckState
import com.example.localization.LocalAppStrings
import com.example.localization.LocalUpdateStrings
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.update.VersionComparator
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Composable
fun UpdateNotificationDialog(
    updateState: UpdateCheckState,
    onDismissLater: () -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onGrantOrResumeInstall: () -> Unit,
    onResetAfterCancel: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onOpenPlayStore: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val uStrings = LocalUpdateStrings.current
    val release = updateState.latestRelease
    val isPlayChannel = updateState.distributionChannel == DistributionChannel.GOOGLE_PLAY
    val dlState = updateState.downloadState
    val isDownloadingOrVerifying =
        dlState is ApkDownloadState.Downloading || dlState is ApkDownloadState.Verifying

    AlertDialog(
        onDismissRequest = {
            if (!isDownloadingOrVerifying) {
                onDismissLater()
            }
        },
        icon = {
            val icon = when {
                isPlayChannel -> Icons.Outlined.Shop
                dlState is ApkDownloadState.Failed -> Icons.Outlined.ErrorOutline
                dlState is ApkDownloadState.ReadyToInstall || dlState is ApkDownloadState.LaunchedInstaller ->
                    Icons.Outlined.VerifiedUser
                dlState is ApkDownloadState.NeedsInstallPermission -> Icons.Outlined.Security
                else -> Icons.Outlined.SystemUpdate
            }
            val tint = when {
                dlState is ApkDownloadState.Failed -> MaterialTheme.colorScheme.error
                dlState is ApkDownloadState.ReadyToInstall || dlState is ApkDownloadState.LaunchedInstaller ->
                    EmeraldHealthy
                dlState is ApkDownloadState.NeedsInstallPermission -> AmberWarning
                else -> MaterialTheme.colorScheme.primary
            }
            Icon(icon, contentDescription = null, tint = tint)
        },
        title = {
            Text(
                text = if (isPlayChannel) uStrings.updatePlayDialogTitle else uStrings.updateDialogTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("update_dialog_title"),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Version Comparison Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = uStrings.installedVersionLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "${updateState.installedVersion.versionName} (${updateState.installedVersion.versionCode})",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                    modifier = Modifier.testTag("update_dialog_installed_version"),
                                )
                            }
                        }
                        if (release != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = uStrings.newVersionLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = VersionComparator.normalizeVersionLabel(release.tagName) ?: release.tagName,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.testTag("update_dialog_new_version"),
                                    )
                                }
                            }
                            if (release.publishedAt.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = uStrings.releaseDateLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = formatPublishedDate(release.publishedAt),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.testTag("update_dialog_release_date"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isPlayChannel) {
                    Text(
                        text = uStrings.playChannelDescription,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("update_dialog_play_notice"),
                    )
                }

                if (release != null) {
                    // Release Notes
                    Text(
                        text = uStrings.releaseNotesLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            val notes = release.body.trim().ifEmpty { uStrings.noReleaseNotes }
                            BidiMarkdownView(
                                content = notes,
                                markdownEnabled = true,
                                modifier = Modifier.testTag("update_dialog_release_notes"),
                            )
                        }
                    }

                    // APK Asset info (GitHub channel only)
                    if (!isPlayChannel) {
                        val apkAsset = release.selectedApkAsset
                        if (apkAsset != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = uStrings.packageAssetLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = apkAsset.name,
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                            )
                                        }
                                    }
                                    if (apkAsset.sizeBytes > 0L) {
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = AttachmentManager.formatFileSize(apkAsset.sizeBytes),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AmberWarning.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = release.assetSelectionError ?: uStrings.missingApkFallbackNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp).testTag("update_dialog_missing_apk"),
                                )
                            }
                        }
                    }
                }

                // Live Download / Verification / Permission Status (GitHub channel only)
                if (!isPlayChannel) {
                    when (dlState) {
                        is ApkDownloadState.Downloading -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth().testTag("update_download_progress_box"),
                            ) {
                                val pctText = "${dlState.progressPercent}%"
                                val dlStr = AttachmentManager.formatFileSize(dlState.downloadedBytes)
                                val totStr = if (dlState.totalBytes > 0L) {
                                    " / ${AttachmentManager.formatFileSize(dlState.totalBytes)}"
                                } else ""
                                Text(
                                    text = "${uStrings.downloadingProgress}: $pctText ($dlStr$totStr)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (dlState.totalBytes > 0L) {
                                    LinearProgressIndicator(
                                        progress = { (dlState.progressPercent / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }

                        is ApkDownloadState.Verifying -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth().testTag("update_verifying_box"),
                            ) {
                                Text(
                                    text = uStrings.verifyingApk,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }

                        is ApkDownloadState.NeedsInstallPermission -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AmberWarning.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth().testTag("update_install_permission_box"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = uStrings.installPermissionTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = uStrings.installPermissionBody,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }

                        is ApkDownloadState.ReadyToInstall,
                        is ApkDownloadState.LaunchedInstaller -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldHealthy.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, EmeraldHealthy.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth().testTag("update_installer_launched_box"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = EmeraldHealthy,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = uStrings.checksumVerifiedBadge,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldHealthy,
                                        )
                                    }
                                    Text(
                                        text = uStrings.installerLaunchedNotice,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }

                        is ApkDownloadState.Failed -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth().testTag("update_download_error_box"),
                            ) {
                                Text(
                                    text = dlState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        ApkDownloadState.Cancelled -> {
                            Text(
                                text = uStrings.downloadCancelledBanner,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("update_download_cancelled_text"),
                            )
                        }

                        ApkDownloadState.Idle -> Unit
                    }

                    // Browser fallback button (when idle, failed, or missing APK)
                    if (!isDownloadingOrVerifying && release != null) {
                        OutlinedButton(
                            onClick = onOpenInBrowser,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("update_browser_download_button"),
                        ) {
                            Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(uStrings.browserDownloadButton)
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                isPlayChannel -> {
                    Button(
                        onClick = onOpenPlayStore,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("update_play_store_button"),
                    ) {
                        Icon(Icons.Outlined.Shop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(uStrings.updateOnPlayButton)
                    }
                }

                dlState is ApkDownloadState.Downloading -> {
                    Button(
                        onClick = onCancelDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("update_cancel_download_button"),
                    ) {
                        Text(uStrings.cancelDownloadButton)
                    }
                }

                dlState is ApkDownloadState.Verifying -> Unit

                dlState is ApkDownloadState.NeedsInstallPermission -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onGrantOrResumeInstall,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("update_grant_permission_button"),
                        ) {
                            Text(uStrings.grantPermissionButton)
                        }
                        Button(
                            onClick = onGrantOrResumeInstall,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("update_resume_install_button"),
                        ) {
                            Text(uStrings.resumeInstallButton)
                        }
                    }
                }

                dlState is ApkDownloadState.ReadyToInstall || dlState is ApkDownloadState.LaunchedInstaller -> {
                    Button(
                        onClick = onGrantOrResumeInstall,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("update_relaunch_installer_button"),
                    ) {
                        Text(uStrings.resumeInstallButton)
                    }
                }

                dlState is ApkDownloadState.Failed -> {
                    if (release?.selectedApkAsset != null && dlState.canRetry) {
                        Button(
                            onClick = onStartDownload,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("update_retry_button"),
                        ) {
                            Text(uStrings.retryButton)
                        }
                    } else {
                        Button(
                            onClick = onOpenInBrowser,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(uStrings.browserDownloadButton)
                        }
                    }
                }

                else -> {
                    val hasApk = release?.selectedApkAsset != null
                    Button(
                        onClick = if (hasApk) onStartDownload else onOpenInBrowser,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("update_download_button"),
                    ) {
                        Icon(
                            if (hasApk) Icons.Outlined.Download else Icons.Outlined.OpenInBrowser,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (hasApk) uStrings.updateButton else uStrings.browserDownloadButton)
                    }
                }
            }
        },
        dismissButton = {
            if (!isDownloadingOrVerifying) {
                TextButton(
                    onClick = {
                        if (dlState is ApkDownloadState.LaunchedInstaller ||
                            dlState is ApkDownloadState.ReadyToInstall
                        ) {
                            onResetAfterCancel()
                        }
                        onDismissLater()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("update_later_button"),
                ) {
                    Text(
                        if (dlState is ApkDownloadState.LaunchedInstaller) strings.close
                        else uStrings.laterButton
                    )
                }
            }
        },
    )
}

private fun formatPublishedDate(rawIso: String): String {
    return runCatching {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = parser.parse(rawIso) ?: return rawIso.take(10)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
    }.getOrDefault(rawIso.take(10))
}
