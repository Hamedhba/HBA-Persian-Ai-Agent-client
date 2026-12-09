package com.example.update

import com.example.BuildConfig
import com.example.domain.model.GitHubReleaseAsset
import com.example.domain.model.GitHubReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed interface GitHubReleaseFetchResult {
    data class Success(val release: GitHubReleaseInfo) : GitHubReleaseFetchResult
    data class Error(
        val message: String,
        val isRateLimited: Boolean = false,
        val retryAfterSeconds: Long? = null,
    ) : GitHubReleaseFetchResult
}

/**
 * Unauthenticated HTTPS client for the official public GitHub Releases REST API.
 * Never embeds personal access tokens and enforces HTTPS strictly.
 */
class GitHubReleaseClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
    private val latestReleaseEndpoint: String = DEFAULT_LATEST_RELEASE_URL,
) {
    suspend fun fetchLatestRelease(
        allowPrerelease: Boolean = false,
        allowDraft: Boolean = false,
    ): GitHubReleaseFetchResult = withContext(Dispatchers.IO) {
        if (!latestReleaseEndpoint.startsWith("https://", ignoreCase = true)) {
            return@withContext GitHubReleaseFetchResult.Error("GitHub Releases endpoint must use HTTPS.")
        }

        val request = Request.Builder()
            .url(latestReleaseEndpoint)
            .get()
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "HBA-Persian-AI-Agent/${BuildConfig.VERSION_NAME}")
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                val bodyString = response.body?.string().orEmpty()

                if (code == 403 || code == 429) {
                    val remaining = response.header("X-RateLimit-Remaining")
                    val resetEpoch = response.header("X-RateLimit-Reset")?.toLongOrNull()
                    val nowSec = System.currentTimeMillis() / 1000L
                    val waitSec = resetEpoch?.let { (it - nowSec).coerceAtLeast(0L) }
                    val isRateLimit = code == 429 || remaining == "0" ||
                        bodyString.contains("rate limit", ignoreCase = true)
                    val msg = if (isRateLimit) {
                        "GitHub API rate limit reached. Please try again later."
                    } else {
                        "GitHub API rejected request (HTTP $code)."
                    }
                    return@use GitHubReleaseFetchResult.Error(
                        message = msg,
                        isRateLimited = isRateLimit,
                        retryAfterSeconds = waitSec,
                    )
                }

                if (code == 404) {
                    return@use GitHubReleaseFetchResult.Error("No published GitHub Release was found yet.")
                }

                if (!response.isSuccessful) {
                    return@use GitHubReleaseFetchResult.Error(
                        "Unable to reach GitHub Releases (HTTP $code)."
                    )
                }

                val parsed = parseReleaseJson(bodyString)
                    ?: return@use GitHubReleaseFetchResult.Error("Invalid GitHub Release metadata received.")

                if (parsed.isDraft && !allowDraft) {
                    return@use GitHubReleaseFetchResult.Error("Latest release is a draft and is ignored.")
                }
                if (parsed.isPrerelease && !allowPrerelease) {
                    return@use GitHubReleaseFetchResult.Error("Latest release is a prerelease and is ignored.")
                }

                GitHubReleaseFetchResult.Success(parsed)
            }
        }.getOrElse { ex ->
            GitHubReleaseFetchResult.Error(
                ex.message?.takeIf { it.isNotBlank() }?.let { "Network error checking updates: $it" }
                    ?: "Unable to connect to GitHub Releases."
            )
        }
    }

    suspend fun fetchChecksumText(checksumAsset: GitHubReleaseAsset, apkName: String): String? =
        withContext(Dispatchers.IO) {
            if (!checksumAsset.downloadUrl.startsWith("https://", ignoreCase = true)) return@withContext null
            if (checksumAsset.sizeBytes > 256 * 1024L) return@withContext null
            runCatching {
                val req = Request.Builder()
                    .url(checksumAsset.downloadUrl)
                    .get()
                    .header("User-Agent", "HBA-Persian-AI-Agent/${BuildConfig.VERSION_NAME}")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val raw = resp.body?.string().orEmpty()
                    ReleaseAssetSelector.extractSha256FromText(raw, apkName)
                }
            }.getOrNull()
        }

    companion object {
        const val REPO_URL = "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client"
        const val RELEASES_PAGE_URL = "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/"
        const val DEFAULT_LATEST_RELEASE_URL =
            "https://api.github.com/repos/Hamedhba/HBA-Persian-Ai-Agent-client/releases/latest"

        fun parseReleaseJson(rawJson: String): GitHubReleaseInfo? {
            if (rawJson.isBlank()) return null
            return runCatching {
                val obj = JSONObject(rawJson)
                val tagName = obj.optString("tag_name").trim()
                if (tagName.isEmpty()) return null

                val name = obj.optString("name").trim().ifEmpty { tagName }
                val body = obj.optString("body", "")
                val publishedAt = obj.optString("published_at", "")
                val htmlUrl = obj.optString("html_url").trim().ifEmpty { RELEASES_PAGE_URL }
                val isDraft = obj.optBoolean("draft", false)
                val isPrerelease = obj.optBoolean("prerelease", false)

                val assetsArr = obj.optJSONArray("assets") ?: JSONArray()
                val assets = buildList {
                    for (i in 0 until assetsArr.length()) {
                        val aObj = assetsArr.optJSONObject(i) ?: continue
                        val aName = aObj.optString("name").trim()
                        val dlUrl = aObj.optString("browser_download_url").trim()
                        if (aName.isNotEmpty() && dlUrl.isNotEmpty()) {
                            add(
                                GitHubReleaseAsset(
                                    id = aObj.optLong("id", i.toLong()),
                                    name = aName,
                                    downloadUrl = dlUrl,
                                    sizeBytes = aObj.optLong("size", 0L),
                                    contentType = aObj.optString("content_type", ""),
                                )
                            )
                        }
                    }
                }

                val selection = ReleaseAssetSelector.selectAssets(assets, body)
                GitHubReleaseInfo(
                    tagName = tagName,
                    name = name,
                    body = body,
                    publishedAt = publishedAt,
                    htmlUrl = htmlUrl,
                    isDraft = isDraft,
                    isPrerelease = isPrerelease,
                    assets = assets,
                    selectedApkAsset = selection.apkAsset,
                    checksumAsset = selection.checksumAsset,
                    expectedSha256 = selection.inlineSha256,
                    assetSelectionError = selection.errorReason,
                )
            }.getOrNull()
        }

        fun serializeReleaseToJson(info: GitHubReleaseInfo): String = JSONObject().apply {
            put("tag_name", info.tagName)
            put("name", info.name)
            put("body", info.body)
            put("published_at", info.publishedAt)
            put("html_url", info.htmlUrl)
            put("draft", info.isDraft)
            put("prerelease", info.isPrerelease)
            put("assets", JSONArray().apply {
                info.assets.forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id)
                        put("name", a.name)
                        put("browser_download_url", a.downloadUrl)
                        put("size", a.sizeBytes)
                        put("content_type", a.contentType)
                    })
                }
            })
        }.toString()
    }
}
