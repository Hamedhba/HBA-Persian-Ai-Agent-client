package com.example.update

import android.content.Context
import com.example.data.local.SettingsRepository
import com.example.domain.model.ApkDownloadState
import com.example.domain.model.DistributionChannel
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.InstalledAppVersion
import com.example.domain.model.UpdateAvailabilityStatus
import com.example.domain.model.UpdateCheckState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * Coordinates automatic startup checks, manual update checks, Play vs GitHub channel rules,
 * release caching, APK download/verification, and official Android installation handoff.
 */
class AppUpdateManager(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val releaseClient: GitHubReleaseClient = GitHubReleaseClient(),
    private val apkDownloadManager: ApkDownloadAndVerifyManager = ApkDownloadAndVerifyManager(context),
    private val installedInfoReader: () -> InstalledAppVersion = { InstalledAppInfoReader.readInstalledVersion(context) },
    private val channelResolver: () -> DistributionChannel = { DistributionChannelResolver.resolve(context) },
    private val canInstallProvider: () -> Boolean = { UpdateIntentLaunchers.canRequestPackageInstalls(context) },
    private val installerLauncher: (File) -> Result<Unit> = { file ->
        UpdateIntentLaunchers.launchOfficialApkInstaller(context, file)
    },
    private val playStoreLauncher: () -> Boolean = { UpdateIntentLaunchers.openGooglePlayListing(context) },
    private val browserLauncher: (String) -> Boolean = { url -> UpdateIntentLaunchers.openHttpsUrl(context, url) },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val _state = MutableStateFlow(
        UpdateCheckState(
            distributionChannel = channelResolver(),
            installedVersion = installedInfoReader(),
        )
    )
    val state: StateFlow<UpdateCheckState> = _state.asStateFlow()

    private var activeDownloadJob: Job? = null
    private var startupCheckAttempted = false

    suspend fun initializeAndCheckOnStartupIfEligible() {
        if (startupCheckAttempted) return
        startupCheckAttempted = true

        val installed = installedInfoReader()
        val channel = channelResolver()
        val cache = runCatching { settingsRepository.updateCacheFlow.first() }.getOrNull()
        val cachedRelease = cache?.cachedReleaseJson?.let { GitHubReleaseClient.parseReleaseJson(it) }
        val cachedNewer = cachedRelease != null && VersionComparator.isRemoteNewer(
            installedVersionName = installed.versionName,
            installedVersionCode = installed.versionCode,
            remoteVersionTagOrName = cachedRelease.tagName,
        )

        _state.update {
            it.copy(
                distributionChannel = channel,
                installedVersion = installed,
                latestRelease = cachedRelease,
                lastCheckedAtMs = cache?.lastCheckAtMs,
                dismissedVersionTag = cache?.dismissedVersionTag,
                status = when {
                    cachedRelease == null -> UpdateAvailabilityStatus.IDLE
                    cachedNewer -> UpdateAvailabilityStatus.UPDATE_AVAILABLE
                    else -> UpdateAvailabilityStatus.UP_TO_DATE
                },
                shouldShowDialog = channel == DistributionChannel.GITHUB &&
                    cachedNewer &&
                    cachedRelease?.tagName != cache?.dismissedVersionTag,
            )
        }

        // Never auto-check GitHub APKs or interrupt Google Play builds on startup
        if (channel == DistributionChannel.GOOGLE_PLAY) {
            return
        }

        val lastCheck = cache?.lastCheckAtMs
        val needsRemoteFetch = lastCheck == null || (clockMs() - lastCheck) >= AUTO_CHECK_COOLDOWN_MS
        if (needsRemoteFetch) {
            checkForUpdates(manual = false)
        }
    }

    suspend fun checkForUpdates(manual: Boolean): UpdateCheckState {
        val installed = installedInfoReader()
        val channel = channelResolver()

        _state.update {
            it.copy(
                distributionChannel = channel,
                installedVersion = installed,
                status = UpdateAvailabilityStatus.CHECKING,
                errorMessage = null,
            )
        }

        val result = releaseClient.fetchLatestRelease(allowPrerelease = false, allowDraft = false)
        val now = clockMs()

        return when (result) {
            is GitHubReleaseFetchResult.Success -> {
                val release = result.release
                val serialized = GitHubReleaseClient.serializeReleaseToJson(release)
                runCatching { settingsRepository.saveUpdateCache(now, serialized) }

                val isNewer = VersionComparator.isRemoteNewer(
                    installedVersionName = installed.versionName,
                    installedVersionCode = installed.versionCode,
                    remoteVersionTagOrName = release.tagName,
                )
                val currentDismissed = _state.value.dismissedVersionTag
                val shouldPop = when {
                    channel == DistributionChannel.GOOGLE_PLAY -> manual && isNewer
                    manual -> isNewer || release.assetSelectionError != null
                    else -> isNewer && release.tagName != currentDismissed
                }

                _state.update {
                    it.copy(
                        installedVersion = installed,
                        distributionChannel = channel,
                        status = if (isNewer) UpdateAvailabilityStatus.UPDATE_AVAILABLE else UpdateAvailabilityStatus.UP_TO_DATE,
                        latestRelease = release,
                        lastCheckedAtMs = now,
                        errorMessage = null,
                        shouldShowDialog = shouldPop,
                        downloadState = if (!isNewer) ApkDownloadState.Idle else it.downloadState,
                    )
                }
                _state.value
            }

            is GitHubReleaseFetchResult.Error -> {
                _state.update {
                    it.copy(
                        installedVersion = installed,
                        distributionChannel = channel,
                        status = UpdateAvailabilityStatus.ERROR,
                        errorMessage = result.message,
                        shouldShowDialog = if (manual) it.shouldShowDialog else false,
                    )
                }
                _state.value
            }
        }
    }

    fun openUpdateDialog() {
        _state.update { it.copy(shouldShowDialog = true) }
    }

    suspend fun dismissUpdateDialog(postponeThisVersion: Boolean) {
        val tag = _state.value.latestRelease?.tagName
        if (postponeThisVersion && !tag.isNullOrBlank()) {
            runCatching { settingsRepository.setDismissedUpdateTag(tag) }
        }
        _state.update {
            it.copy(
                shouldShowDialog = false,
                dismissedVersionTag = if (postponeThisVersion && !tag.isNullOrBlank()) tag else it.dismissedVersionTag,
            )
        }
    }

    fun startApkDownloadAndVerify(scope: CoroutineScope) {
        val current = _state.value
        if (current.distributionChannel == DistributionChannel.GOOGLE_PLAY) {
            // Strictly prohibit GitHub APK download/install in Google Play builds
            openGooglePlayStore()
            return
        }

        val release = current.latestRelease ?: return
        val asset = release.selectedApkAsset
        if (asset == null) {
            _state.update {
                it.copy(
                    downloadState = ApkDownloadState.Failed(
                        release.assetSelectionError ?: "No compatible APK asset found in this release."
                    )
                )
            }
            return
        }

        activeDownloadJob?.cancel()
        activeDownloadJob = scope.launch {
            _state.update {
                it.copy(
                    downloadState = ApkDownloadState.Downloading(
                        downloadedBytes = 0L,
                        totalBytes = asset.sizeBytes,
                        progressPercent = 0,
                    )
                )
            }

            val resolvedSha = release.expectedSha256
                ?: release.checksumAsset?.let { releaseClient.fetchChecksumText(it, asset.name) }

            try {
                val res = apkDownloadManager.downloadAndVerify(
                    asset = asset,
                    expectedSha256 = resolvedSha,
                    onProgress = { dl, total, pct ->
                        _state.update { st ->
                            st.copy(downloadState = ApkDownloadState.Downloading(dl, total, pct))
                        }
                    },
                    onVerifying = { file ->
                        _state.update { st ->
                            st.copy(downloadState = ApkDownloadState.Verifying(file))
                        }
                    },
                )

                when (res) {
                    is ApkVerificationResult.Verified -> {
                        if (canInstallProvider()) {
                            _state.update { st ->
                                st.copy(
                                    downloadState = ApkDownloadState.ReadyToInstall(
                                        apkFile = res.apkFile,
                                        verifiedVersionCode = res.archive.versionCode,
                                        verifiedVersionName = res.archive.versionName,
                                    )
                                )
                            }
                            launchVerifiedInstaller(res.apkFile)
                        } else {
                            _state.update { st ->
                                st.copy(downloadState = ApkDownloadState.NeedsInstallPermission(res.apkFile))
                            }
                        }
                    }

                    is ApkVerificationResult.Rejected -> {
                        _state.update { st ->
                            st.copy(downloadState = ApkDownloadState.Failed(res.reason))
                        }
                    }
                }
            } catch (_: CancellationException) {
                _state.update { it.copy(downloadState = ApkDownloadState.Cancelled) }
            }
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        apkDownloadManager.cancelActiveDownload()
        _state.update { it.copy(downloadState = ApkDownloadState.Cancelled) }
    }

    fun requestInstallPermissionOrResume() {
        val current = _state.value
        if (current.distributionChannel == DistributionChannel.GOOGLE_PLAY) return

        val file = when (val dl = current.downloadState) {
            is ApkDownloadState.NeedsInstallPermission -> dl.apkFile
            is ApkDownloadState.ReadyToInstall -> dl.apkFile
            is ApkDownloadState.LaunchedInstaller -> dl.apkFile
            else -> return
        }

        if (canInstallProvider()) {
            launchVerifiedInstaller(file)
        } else {
            UpdateIntentLaunchers.launchManageUnknownSources(context)
        }
    }

    fun retryVerificationAndInstallAfterPermission(): Boolean {
        val file = when (val dl = _state.value.downloadState) {
            is ApkDownloadState.NeedsInstallPermission -> dl.apkFile
            is ApkDownloadState.ReadyToInstall -> dl.apkFile
            else -> return false
        }
        if (!canInstallProvider()) return false
        launchVerifiedInstaller(file)
        return true
    }

    fun notifyInstallationCancelledOrResetDownloadState() {
        _state.update { it.copy(downloadState = ApkDownloadState.Idle) }
    }

    private fun launchVerifiedInstaller(apkFile: File) {
        if (_state.value.distributionChannel == DistributionChannel.GOOGLE_PLAY) return
        val result = installerLauncher(apkFile)
        _state.update { st ->
            if (result.isSuccess) {
                st.copy(downloadState = ApkDownloadState.LaunchedInstaller(apkFile))
            } else {
                val msg = result.exceptionOrNull()?.message ?: "Unable to launch Android package installer."
                st.copy(downloadState = ApkDownloadState.Failed(msg))
            }
        }
    }

    fun openGooglePlayStore(): Boolean = playStoreLauncher()

    fun openReleaseInBrowser(): Boolean {
        val url = _state.value.latestRelease?.htmlUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: GitHubReleaseClient.RELEASES_PAGE_URL
        return browserLauncher(url)
    }

    fun openGitHubRepo(): Boolean = browserLauncher(GitHubReleaseClient.REPO_URL)

    fun openGitHubReleases(): Boolean = browserLauncher(GitHubReleaseClient.RELEASES_PAGE_URL)

    companion object {
        const val AUTO_CHECK_COOLDOWN_MS = 6L * 60L * 60L * 1000L // 6 hours
    }
}
