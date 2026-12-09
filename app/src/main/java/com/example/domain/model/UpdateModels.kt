package com.example.domain.model

import com.example.BuildConfig
import com.example.update.VersionComparator
import java.io.File

enum class DistributionChannel {
    GITHUB,
    GOOGLE_PLAY,
}

enum class UpdateAvailabilityStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    ERROR,
}

data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
    val raw: String = "",
) : Comparable<SemanticVersion> {

    override fun compareTo(other: SemanticVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        // SemVer 2.0.0: normal version has higher precedence than pre-release
        val aPre = preRelease?.takeIf { it.isNotBlank() }
        val bPre = other.preRelease?.takeIf { it.isNotBlank() }
        if (aPre == null && bPre == null) return 0
        if (aPre == null) return 1
        if (bPre == null) return -1

        val aParts = aPre.split('.')
        val bParts = bPre.split('.')
        val maxLen = maxOf(aParts.size, bParts.size)
        for (i in 0 until maxLen) {
            if (i >= aParts.size) return -1
            if (i >= bParts.size) return 1
            val partA = aParts[i]
            val partB = bParts[i]
            val numA = partA.toLongOrNull()
            val numB = partB.toLongOrNull()
            val cmp = when {
                numA != null && numB != null -> numA.compareTo(numB)
                numA != null -> -1 // Numeric identifiers always have lower precedence than non-numeric
                numB != null -> 1
                else -> partA.compareTo(partB)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }
}

data class InstalledAppVersion(
    val versionName: String,
    val versionCode: Long,
    val packageName: String,
)

data class GitHubReleaseAsset(
    val id: Long,
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val contentType: String = "",
)

data class GitHubReleaseInfo(
    val tagName: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val isDraft: Boolean = false,
    val isPrerelease: Boolean = false,
    val assets: List<GitHubReleaseAsset> = emptyList(),
    val selectedApkAsset: GitHubReleaseAsset? = null,
    val checksumAsset: GitHubReleaseAsset? = null,
    val expectedSha256: String? = null,
    val assetSelectionError: String? = null,
)

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progressPercent: Int,
    ) : ApkDownloadState
    data class Verifying(val apkFile: File) : ApkDownloadState
    data class NeedsInstallPermission(val apkFile: File) : ApkDownloadState
    data class ReadyToInstall(
        val apkFile: File,
        val verifiedVersionCode: Long,
        val verifiedVersionName: String,
    ) : ApkDownloadState
    data class LaunchedInstaller(val apkFile: File) : ApkDownloadState
    data class Failed(
        val errorMessage: String,
        val canRetry: Boolean = true,
    ) : ApkDownloadState
    data object Cancelled : ApkDownloadState
}

data class UpdateCheckState(
    val distributionChannel: DistributionChannel = DistributionChannel.GITHUB,
    val installedVersion: InstalledAppVersion = InstalledAppVersion(
        versionName = BuildConfig.VERSION_NAME.takeIf { it.isNotBlank() } ?: "Unavailable",
        versionCode = BuildConfig.VERSION_CODE.toLong(),
        packageName = BuildConfig.APPLICATION_ID,
    ),
    val status: UpdateAvailabilityStatus = UpdateAvailabilityStatus.IDLE,
    val latestRelease: GitHubReleaseInfo? = null,
    val lastCheckedAtMs: Long? = null,
    val errorMessage: String? = null,
    val dismissedVersionTag: String? = null,
    val downloadState: ApkDownloadState = ApkDownloadState.Idle,
    val shouldShowDialog: Boolean = false,
) {
    val latestVersionLabel: String?
        get() = VersionComparator.normalizeVersionLabel(latestRelease?.tagName)
            ?: VersionComparator.normalizeVersionLabel(latestRelease?.name)
}
