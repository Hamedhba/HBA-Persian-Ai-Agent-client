package com.example.update

import android.os.Build
import com.example.domain.model.GitHubReleaseAsset

data class AssetSelectionResult(
    val apkAsset: GitHubReleaseAsset? = null,
    val checksumAsset: GitHubReleaseAsset? = null,
    val inlineSha256: String? = null,
    val errorReason: String? = null,
)

/**
 * Selects the safest, compatible APK asset from a GitHub Release while rejecting
 * source ZIPs/TAR.GZs, AAB bundles, debug-only mismatch artifacts when release exists,
 * and incompatible CPU architectures.
 */
object ReleaseAssetSelector {

    private val ABI_TOKENS = listOf(
        "arm64-v8a" to listOf("arm64-v8a", "arm64", "aarch64"),
        "armeabi-v7a" to listOf("armeabi-v7a", "armeabi", "armv7"),
        "x86_64" to listOf("x86_64", "x64", "amd64"),
        "x86" to listOf("x86"),
    )

    private val SHA256_LINE_REGEX = Regex(
        pattern = """(?i)(?:sha[-_ ]?256[:=\s]+)?\b([a-f0-9]{64})\b"""
    )

    fun selectAssets(
        assets: List<GitHubReleaseAsset>,
        releaseBody: String,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS?.toList().orEmpty(),
    ): AssetSelectionResult {
        val candidateApks = assets.filter { asset ->
            val lower = asset.name.trim().lowercase()
            lower.endsWith(".apk") &&
                !lower.endsWith(".apk.sha256") &&
                !lower.endsWith(".aab") &&
                !lower.endsWith(".zip") &&
                !lower.endsWith(".tar.gz") &&
                !lower.endsWith(".tgz") &&
                asset.downloadUrl.startsWith("https://", ignoreCase = true)
        }

        if (candidateApks.isEmpty()) {
            return AssetSelectionResult(
                errorReason = "No installable APK asset found in this GitHub Release."
            )
        }

        // Prefer release-signed non-debug APKs when both exist
        val releasePreferred = candidateApks.filterNot { it.name.contains("debug", ignoreCase = true) }
            .ifEmpty { candidateApks }

        val compatible = releasePreferred.mapNotNull { asset ->
            val abiScore = scoreAssetCompatibility(asset.name, supportedAbis)
            if (abiScore < 0) null else asset to abiScore
        }

        if (compatible.isEmpty()) {
            val deviceAbis = supportedAbis.joinToString(", ").ifBlank { "unknown" }
            return AssetSelectionResult(
                errorReason = "No APK asset matches this device's CPU architecture ($deviceAbis)."
            )
        }

        val selectedApk = compatible.maxWithOrNull(
            compareBy<Pair<GitHubReleaseAsset, Int>> { it.second }
                .thenBy { !it.first.name.contains("unsigned", ignoreCase = true) }
                .thenBy { it.first.sizeBytes }
        )?.first

        val checksumAsset = selectedApk?.let { apk -> findMatchingChecksumAsset(assets, apk.name) }
        val inlineSha256 = selectedApk?.let { apk -> extractSha256FromText(releaseBody, apk.name) }

        return AssetSelectionResult(
            apkAsset = selectedApk,
            checksumAsset = checksumAsset,
            inlineSha256 = inlineSha256,
        )
    }

    fun extractSha256FromText(rawText: String, targetFileName: String? = null): String? {
        if (rawText.isBlank()) return null
        val lines = rawText.lines()
        if (!targetFileName.isNullOrBlank()) {
            val matchingLine = lines.firstOrNull { line ->
                line.contains(targetFileName, ignoreCase = true) && SHA256_LINE_REGEX.containsMatchIn(line)
            }
            if (matchingLine != null) {
                return SHA256_LINE_REGEX.find(matchingLine)?.groupValues?.getOrNull(1)?.lowercase()
            }
        }
        // Fallback: single 64-hex hash explicitly labeled SHA-256 or standalone checksum file
        val labeled = lines.firstOrNull { it.contains("sha", ignoreCase = true) && SHA256_LINE_REGEX.containsMatchIn(it) }
        if (labeled != null) {
            return SHA256_LINE_REGEX.find(labeled)?.groupValues?.getOrNull(1)?.lowercase()
        }
        if (lines.size <= 3) {
            val single = SHA256_LINE_REGEX.find(rawText.trim())?.groupValues?.getOrNull(1)?.lowercase()
            if (single != null) return single
        }
        return null
    }

    private fun findMatchingChecksumAsset(
        assets: List<GitHubReleaseAsset>,
        apkName: String,
    ): GitHubReleaseAsset? {
        val lowerApk = apkName.lowercase()
        val httpsAssets = assets.filter { it.downloadUrl.startsWith("https://", ignoreCase = true) }
        return httpsAssets.firstOrNull { it.name.equals("$apkName.sha256", ignoreCase = true) }
            ?: httpsAssets.firstOrNull { it.name.equals("$apkName.sha256sum", ignoreCase = true) }
            ?: httpsAssets.firstOrNull {
                val n = it.name.lowercase()
                n.contains(lowerApk) && n.contains("sha256")
            }
            ?: httpsAssets.firstOrNull {
                val n = it.name.lowercase()
                n == "checksums.txt" || n == "sha256sums" || n == "sha256sums.txt" || n.endsWith(".sha256")
            }
    }

    private fun scoreAssetCompatibility(assetName: String, supportedAbis: List<String>): Int {
        val lower = assetName.lowercase()
        if (lower.contains("universal") || lower.contains("-all") || lower.contains("_all")) {
            return 100
        }

        val matchedAbi = ABI_TOKENS.firstOrNull { (_, aliases) ->
            aliases.any { alias -> containsAbiToken(lower, alias) }
        }?.first

        if (matchedAbi == null) {
            // Generic release APK name (e.g. app-release.apk) is treated as universal APK
            return 90
        }

        if (supportedAbis.isEmpty()) return 50
        val idx = supportedAbis.indexOfFirst { it.equals(matchedAbi, ignoreCase = true) }
        return if (idx >= 0) {
            85 - idx // Prefer highest-priority supported ABI if no universal APK exists
        } else {
            -1 // Incompatible CPU architecture
        }
    }

    private fun containsAbiToken(lowerName: String, token: String): Boolean {
        val escaped = Regex.escape(token)
        return Regex("""(^|[-_. ])$escaped([-_. ]|$)""").containsMatchIn(lowerName)
    }
}
