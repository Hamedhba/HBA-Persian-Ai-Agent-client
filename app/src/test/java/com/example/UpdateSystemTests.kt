package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SettingsRepository
import com.example.domain.model.ApkDownloadState
import com.example.domain.model.AppSettings
import com.example.domain.model.DistributionChannel
import com.example.domain.model.GitHubReleaseAsset
import com.example.domain.model.GitHubReleaseInfo
import com.example.domain.model.InstalledAppVersion
import com.example.domain.model.UpdateAvailabilityStatus
import com.example.domain.model.UpdateCheckState
import com.example.localization.AppLanguage
import com.example.ui.components.UpdateNotificationDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.HbaPersianAiTheme
import com.example.update.ApkArchiveInspector
import com.example.update.ApkDownloadAndVerifyManager
import com.example.update.ApkVerificationResult
import com.example.update.AppUpdateManager
import com.example.update.DistributionChannelResolver
import com.example.update.GitHubReleaseClient
import com.example.update.GitHubReleaseFetchResult
import com.example.update.InspectedApkArchive
import com.example.update.ReleaseAssetSelector
import com.example.update.VersionComparator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpdateSystemTests {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. Semantic version comparison & no-update case ---
    @Test
    fun `semantic version comparison handles multi-digit segments and 1_0_13 ordering accurately`() {
        assertTrue(VersionComparator.isRemoteNewer("1.9.0", 9L, "v1.10.0"))
        assertTrue(VersionComparator.isRemoteNewer("1.0.9", 1000009L, "v1.0.13"))
        assertTrue(VersionComparator.isRemoteNewer("1.0.12", 1000012L, "v1.0.13"))
        assertTrue(VersionComparator.isRemoteNewer("1.0.13", 1000013L, "v1.0.14"))
        assertFalse(VersionComparator.isRemoteNewer("1.0.13", 1000013L, "v1.0.13"))
        assertFalse(VersionComparator.isRemoteNewer("1.0.13", 1000013L, "1.0.12"))
        assertFalse(VersionComparator.isRemoteNewer("1.0.13", 1000013L, "1.0.9"))
        assertTrue(VersionComparator.isRemoteNewer("1.0", 1L, "v1.0.1"))
        assertTrue(VersionComparator.isRemoteNewer("1.2.0-beta.1", 12L, "v1.2.0"))
        assertFalse(VersionComparator.isRemoteNewer("1.10.0", 10L, "v1.9.9"))
        assertFalse(VersionComparator.isRemoteNewer("1.0", 1L, "v1.0.0"))
        assertFalse(VersionComparator.isRemoteNewer("1.2.0", 12L, "v1.2.0-rc.1"))
        assertTrue(VersionComparator.isRemoteNewer("1.0", 1L, "v1.0.0", remoteVersionCode = 2L))

        assertEquals("1.0.13", VersionComparator.normalizeVersionLabel("v1.0.13"))
        assertEquals("1.0.13", VersionComparator.normalizeVersionLabel("V1.0.13"))
        assertEquals("1.0.13", VersionComparator.normalizeVersionLabel("1.0.13"))
    }

    @Test
    fun `installed package metadata reads 1_0_13 from android PackageInfo and never falls back to 1 on null`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val installed = com.example.update.InstalledAppInfoReader.readInstalledVersion(context)
        assertEquals("1.0.13", BuildConfig.VERSION_NAME)
        assertEquals(1000013, BuildConfig.VERSION_CODE)
        assertEquals("1.0.13", installed.versionName)
        assertEquals(1000013L, installed.versionCode)
        assertEquals("com.hba.persianai.chat", installed.packageName)

        // When PackageInfo.versionName is null or blank, fallback must be explicit Unavailable, never "1"
        val nullPkgInfo = android.content.pm.PackageInfo().apply {
            packageName = "com.hba.persianai.chat"
            versionName = null
        }
        val missing = com.example.update.InstalledAppInfoReader.extractInstalledVersion(nullPkgInfo, "com.hba.persianai.chat")
        assertEquals("Unavailable", missing.versionName)
    }

    @Test
    fun `no update available keeps status UP_TO_DATE and preserves actual installed version`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settingsRepo = SettingsRepository(context)
        val releaseJson = """
            {
              "tag_name": "v1.0.0",
              "name": "HBA Persian AI Agent v1.0.0",
              "body": "Initial release",
              "published_at": "2026-12-01T10:00:00Z",
              "html_url": "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/tag/v1.0.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "id": 10,
                  "name": "app-release.apk",
                  "browser_download_url": "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/download/v1.0.0/app-release.apk",
                  "size": 1234567,
                  "content_type": "application/vnd.android.package-archive"
                }
              ]
            }
        """.trimIndent()
        val client = GitHubReleaseClient(httpClient = mockHttpJson(200, releaseJson))
        val installed = InstalledAppVersion("1.0", 1L, "com.hba.persianai.chat")

        val manager = AppUpdateManager(
            context = context,
            settingsRepository = settingsRepo,
            releaseClient = client,
            installedInfoReader = { installed },
            channelResolver = { DistributionChannel.GITHUB },
        )

        val result = manager.checkForUpdates(manual = true)
        assertEquals(UpdateAvailabilityStatus.UP_TO_DATE, result.status)
        assertEquals("1.0", result.installedVersion.versionName)
        assertEquals(1L, result.installedVersion.versionCode)
        assertFalse(result.shouldShowDialog)
    }

    // --- 2. New update available & Asset Selection ---
    @Test
    fun `new update selects compatible APK ignores non-apk archives and extracts sha256`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settingsRepo = SettingsRepository(context)
        val expectedHash = "a".repeat(64)
        val releaseJson = """
            {
              "tag_name": "v1.10.0",
              "name": "v1.10.0",
              "body": "Release notes\nSHA-256: $expectedHash",
              "published_at": "2026-12-08T12:00:00Z",
              "html_url": "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/tag/v1.10.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "id": 1,
                  "name": "source-code.zip",
                  "browser_download_url": "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/download/v1.10.0/source-code.zip",
                  "size": 50000
                },
                {
                  "id": 2,
                  "name": "app-release.aab",
                  "browser_download_url": "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/download/v1.10.0/app-release.aab",
                  "size": 700000
                },
                {
                  "id": 3,
                  "name": "app-release.apk.sha256",
                  "browser_download_url": "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/download/v1.10.0/app-release.apk.sha256",
                  "size": 120
                },
                {
                  "id": 4,
                  "name": "app-release.apk",
                  "browser_download_url": "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/download/v1.10.0/app-release.apk",
                  "size": 9500000
                }
              ]
            }
        """.trimIndent()
        val client = GitHubReleaseClient(httpClient = mockHttpJson(200, releaseJson))
        val installed = InstalledAppVersion("1.9.0", 9L, "com.hba.persianai.chat")

        val manager = AppUpdateManager(
            context = context,
            settingsRepository = settingsRepo,
            releaseClient = client,
            installedInfoReader = { installed },
            channelResolver = { DistributionChannel.GITHUB },
        )

        val result = manager.checkForUpdates(manual = false)
        assertEquals(UpdateAvailabilityStatus.UPDATE_AVAILABLE, result.status)
        assertTrue(result.shouldShowDialog)
        assertEquals("app-release.apk", result.latestRelease?.selectedApkAsset?.name)
        assertEquals("app-release.apk.sha256", result.latestRelease?.checksumAsset?.name)
        assertEquals(expectedHash, result.latestRelease?.expectedSha256)
        assertEquals("1.9.0", result.installedVersion.versionName)
    }

    // --- 3. GitHub unavailable & Rate limiting ---
    @Test
    fun `github network failure and rate limit return error state safely`() = runTest {
        val networkErrClient = GitHubReleaseClient(
            httpClient = OkHttpClient.Builder().addInterceptor {
                throw IOException("Connection timed out")
            }.build()
        )
        val errRes = networkErrClient.fetchLatestRelease()
        assertTrue(errRes is GitHubReleaseFetchResult.Error)
        assertTrue((errRes as GitHubReleaseFetchResult.Error).message.contains("Connection timed out"))

        val rateLimitClient = GitHubReleaseClient(
            httpClient = OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(403)
                    .message("Forbidden")
                    .header("X-RateLimit-Remaining", "0")
                    .header("X-RateLimit-Reset", ((System.currentTimeMillis() / 1000L) + 120).toString())
                    .body("""{"message":"API rate limit exceeded"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }.build()
        )
        val rateRes = rateLimitClient.fetchLatestRelease()
        assertTrue(rateRes is GitHubReleaseFetchResult.Error)
        val rateErr = rateRes as GitHubReleaseFetchResult.Error
        assertTrue(rateErr.isRateLimited)
        assertNotNull(rateErr.retryAfterSeconds)
    }

    // --- 4. Invalid metadata & Draft / Prerelease filtering ---
    @Test
    fun `invalid metadata drafts and prereleases are rejected`() = runTest {
        val malformedClient = GitHubReleaseClient(httpClient = mockHttpJson(200, "{not valid json"))
        assertTrue(malformedClient.fetchLatestRelease() is GitHubReleaseFetchResult.Error)

        val draftJson = """{"tag_name":"v2.0.0","draft":true,"prerelease":false,"assets":[]}"""
        val draftClient = GitHubReleaseClient(httpClient = mockHttpJson(200, draftJson))
        val draftRes = draftClient.fetchLatestRelease(allowPrerelease = false, allowDraft = false)
        assertTrue(draftRes is GitHubReleaseFetchResult.Error)

        val preJson = """{"tag_name":"v2.0.0-alpha.1","draft":false,"prerelease":true,"assets":[]}"""
        val preClient = GitHubReleaseClient(httpClient = mockHttpJson(200, preJson))
        val preRes = preClient.fetchLatestRelease(allowPrerelease = false, allowDraft = false)
        assertTrue(preRes is GitHubReleaseFetchResult.Error)
    }

    // --- 5. Missing APK or incompatible CPU architecture ---
    @Test
    fun `missing apk asset or incompatible ABI fails clearly with fallback notice`() = runTest {
        val noApkSelection = ReleaseAssetSelector.selectAssets(
            assets = listOf(
                GitHubReleaseAsset(1L, "source.zip", "https://github.com/a/b/source.zip", 100L),
                GitHubReleaseAsset(2L, "app.aab", "https://github.com/a/b/app.aab", 200L),
            ),
            releaseBody = "",
            supportedAbis = listOf("arm64-v8a"),
        )
        assertNull(noApkSelection.apkAsset)
        assertNotNull(noApkSelection.errorReason)

        val wrongAbiSelection = ReleaseAssetSelector.selectAssets(
            assets = listOf(
                GitHubReleaseAsset(3L, "app-x86-release.apk", "https://github.com/a/b/app-x86.apk", 300L),
            ),
            releaseBody = "",
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        )
        assertNull(wrongAbiSelection.apkAsset)
        assertTrue(wrongAbiSelection.errorReason?.contains("arm64-v8a") == true)
    }

    // --- 6. Interrupted download, insufficient storage & cancellation ---
    @Test
    fun `insufficient storage interrupted stream and manual cancel clean up temp files`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val asset = GitHubReleaseAsset(
            id = 1L,
            name = "app-release.apk",
            downloadUrl = "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/download/v2.0.0/app-release.apk",
            sizeBytes = 50_000_000L,
        )

        // Insufficient storage test
        val lowStorageManager = ApkDownloadAndVerifyManager(
            context = context,
            availableBytesProvider = { 1024L },
        )
        val lowRes = lowStorageManager.downloadAndVerify(asset, null, { _, _, _ -> })
        assertTrue(lowRes is ApkVerificationResult.Rejected)
        assertTrue((lowRes as ApkVerificationResult.Rejected).reason.contains("Insufficient storage"))

        // Interrupted download stream cleans up files
        val failingStreamClient = OkHttpClient.Builder().addInterceptor { chain ->
            val failingBody = object : okhttp3.ResponseBody() {
                override fun contentType() = "application/vnd.android.package-archive".toMediaType()
                override fun contentLength() = 4096L
                override fun source(): BufferedSource {
                    val src = object : ForwardingSource(Buffer().writeUtf8("partial-apk-bytes")) {
                        var threw = false
                        override fun read(sink: Buffer, byteCount: Long): Long {
                            if (!threw) {
                                threw = true
                                return super.read(sink, 8L)
                            }
                            throw IOException("Network stream reset")
                        }
                    }
                    return src.buffer()
                }
            }
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(failingBody)
                .build()
        }.build()

        val interruptManager = ApkDownloadAndVerifyManager(
            context = context,
            httpClient = failingStreamClient,
            availableBytesProvider = { 100_000_000L },
        )
        val interruptRes = interruptManager.downloadAndVerify(
            asset.copy(sizeBytes = 4096L),
            null,
            { _, _, _ -> },
        )
        assertTrue(interruptRes is ApkVerificationResult.Rejected)
        val updatesDir = File(context.cacheDir, "updates")
        assertFalse(File(updatesDir, "app-release.apk").exists())
        assertFalse(File(updatesDir, "app-release.apk.part").exists())

        // Cancel download removes temporary files and sets Cancelled state
        val slowClient = OkHttpClient.Builder().addInterceptor { chain ->
            val slowBody = object : okhttp3.ResponseBody() {
                override fun contentType() = "application/vnd.android.package-archive".toMediaType()
                override fun contentLength() = 10_000_000L
                override fun source(): BufferedSource {
                    return object : ForwardingSource(Buffer().write(ByteArray(1024))) {
                        override fun read(sink: Buffer, byteCount: Long): Long {
                            Thread.sleep(200)
                            sink.write(ByteArray(512))
                            return 512L
                        }
                    }.buffer()
                }
            }
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(slowBody)
                .build()
        }.build()
        val settingsRepo = SettingsRepository(context)
        val cancelDlMgr = ApkDownloadAndVerifyManager(
            context = context,
            httpClient = slowClient,
            availableBytesProvider = { 100_000_000L },
        )
        val releaseJson = """
            {"tag_name":"v2.0.0","name":"v2.0.0","body":"","published_at":"2026-12-08T00:00:00Z","html_url":"https://github.com/x/y","assets":[{"id":1,"name":"app-release.apk","browser_download_url":"https://github.com/x/y/app-release.apk","size":10000000}]}
        """.trimIndent()
        val updateMgr = AppUpdateManager(
            context = context,
            settingsRepository = settingsRepo,
            releaseClient = GitHubReleaseClient(httpClient = mockHttpJson(200, releaseJson)),
            apkDownloadManager = cancelDlMgr,
            installedInfoReader = { InstalledAppVersion("1.0", 1L, "com.hba.persianai.chat") },
            channelResolver = { DistributionChannel.GITHUB },
        )
        updateMgr.checkForUpdates(manual = true)
        updateMgr.startApkDownloadAndVerify(this)
        delay(80)
        updateMgr.cancelDownload()
        assertEquals(ApkDownloadState.Cancelled, updateMgr.state.value.downloadState)
    }

    // --- 7. Checksum mismatch ---
    @Test
    fun `sha256 checksum mismatch rejects APK and deletes file`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payload = "fake-apk-binary-content".toByteArray()
        val wrongHash = "0".repeat(64)
        val mgr = createMockedApkManager(
            context = context,
            apkBytes = payload,
            inspectedArchive = InspectedApkArchive(
                packageName = "com.hba.persianai.chat",
                versionName = "2.0.0",
                versionCode = 20L,
                signingCertSha256Set = setOf("CERT123"),
            ),
        )
        val asset = GitHubReleaseAsset(1L, "app-release.apk", "https://github.com/x/y/app-release.apk", payload.size.toLong())
        val res = mgr.downloadAndVerify(asset, wrongHash, { _, _, _ -> })
        assertTrue(res is ApkVerificationResult.Rejected)
        assertTrue((res as ApkVerificationResult.Rejected).reason.contains("SHA-256"))
        assertFalse(File(File(context.cacheDir, "updates"), "app-release.apk").exists())
    }

    // --- 8. Wrong package name ---
    @Test
    fun `wrong package name rejects APK and deletes file`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payload = "apk-bytes-package-check".toByteArray()
        val sha = sha256Hex(payload)
        val mgr = createMockedApkManager(
            context = context,
            apkBytes = payload,
            inspectedArchive = InspectedApkArchive(
                packageName = "com.malicious.spoofed",
                versionName = "2.0.0",
                versionCode = 20L,
                signingCertSha256Set = setOf("CERT123"),
            ),
        )
        val asset = GitHubReleaseAsset(1L, "app-release.apk", "https://github.com/x/y/app-release.apk", payload.size.toLong())
        val res = mgr.downloadAndVerify(asset, sha, { _, _, _ -> })
        assertTrue(res is ApkVerificationResult.Rejected)
        assertTrue((res as ApkVerificationResult.Rejected).reason.contains("package mismatch"))
        assertFalse(File(File(context.cacheDir, "updates"), "app-release.apk").exists())
    }

    // --- 9. Different signing certificate ---
    @Test
    fun `different signing certificate rejects APK and deletes file`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payload = "apk-bytes-cert-check".toByteArray()
        val sha = sha256Hex(payload)
        val mgr = createMockedApkManager(
            context = context,
            apkBytes = payload,
            installedCerts = setOf("OFFICIAL_CERT_ABC"),
            inspectedArchive = InspectedApkArchive(
                packageName = "com.hba.persianai.chat",
                versionName = "2.0.0",
                versionCode = 20L,
                signingCertSha256Set = setOf("ROGUE_CERT_XYZ"),
            ),
        )
        val asset = GitHubReleaseAsset(1L, "app-release.apk", "https://github.com/x/y/app-release.apk", payload.size.toLong())
        val res = mgr.downloadAndVerify(asset, sha, { _, _, _ -> })
        assertTrue(res is ApkVerificationResult.Rejected)
        assertTrue((res as ApkVerificationResult.Rejected).reason.contains("Signing certificate mismatch"))
        assertFalse(File(File(context.cacheDir, "updates"), "app-release.apk").exists())
    }

    // --- 10. Lower or equal versionCode ---
    @Test
    fun `lower or equal versionCode rejects APK`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payload = "apk-bytes-versioncode-check".toByteArray()
        val sha = sha256Hex(payload)
        val mgr = createMockedApkManager(
            context = context,
            apkBytes = payload,
            installedVersion = InstalledAppVersion("2.0.0", 20L, "com.hba.persianai.chat"),
            inspectedArchive = InspectedApkArchive(
                packageName = "com.hba.persianai.chat",
                versionName = "1.9.0",
                versionCode = 20L,
                signingCertSha256Set = setOf("CERT123"),
            ),
        )
        val asset = GitHubReleaseAsset(1L, "app-release.apk", "https://github.com/x/y/app-release.apk", payload.size.toLong())
        val res = mgr.downloadAndVerify(asset, sha, { _, _, _ -> })
        assertTrue(res is ApkVerificationResult.Rejected)
        assertTrue((res as ApkVerificationResult.Rejected).reason.contains("versionCode"))
    }

    // --- 11. Successful verified APK, permission flow & installer handoff ---
    @Test
    fun `successful verified APK checks install permission then launches official installer and handles cancel`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settingsRepo = SettingsRepository(context)
        val payload = "valid-signed-release-apk-bytes".toByteArray()
        val sha = sha256Hex(payload)

        val releaseJson = """
            {
              "tag_name": "v2.1.0",
              "name": "HBA Persian AI Agent v2.1.0",
              "body": "SHA-256: $sha\n- Faster streaming",
              "published_at": "2026-12-08T12:00:00Z",
              "html_url": "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/tag/v2.1.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "id": 99,
                  "name": "app-release.apk",
                  "browser_download_url": "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/download/v2.1.0/app-release.apk",
                  "size": ${payload.size}
                }
              ]
            }
        """.trimIndent()

        val canInstall = AtomicBoolean(false)
        val installerLaunchCount = AtomicInteger(0)
        val downloadMgr = createMockedApkManager(
            context = context,
            apkBytes = payload,
            installedVersion = InstalledAppVersion("1.0", 1L, "com.hba.persianai.chat"),
            installedCerts = setOf("OFFICIAL_CERT"),
            inspectedArchive = InspectedApkArchive(
                packageName = "com.hba.persianai.chat",
                versionName = "2.1.0",
                versionCode = 2L,
                signingCertSha256Set = setOf("OFFICIAL_CERT"),
            ),
        )

        val manager = AppUpdateManager(
            context = context,
            settingsRepository = settingsRepo,
            releaseClient = GitHubReleaseClient(httpClient = mockHttpJson(200, releaseJson)),
            apkDownloadManager = downloadMgr,
            installedInfoReader = { InstalledAppVersion("1.0", 1L, "com.hba.persianai.chat") },
            channelResolver = { DistributionChannel.GITHUB },
            canInstallProvider = { canInstall.get() },
            installerLauncher = {
                installerLaunchCount.incrementAndGet()
                Result.success(Unit)
            },
        )

        manager.checkForUpdates(manual = true)
        assertEquals(UpdateAvailabilityStatus.UPDATE_AVAILABLE, manager.state.value.status)

        manager.startApkDownloadAndVerify(this)
        val reachedPermission = withTimeout(5_000L) {
            manager.state.first { it.downloadState is ApkDownloadState.NeedsInstallPermission }
        }
        assertTrue(reachedPermission.downloadState is ApkDownloadState.NeedsInstallPermission)
        assertEquals(0, installerLaunchCount.get())

        // User grants unknown-sources permission and returns to app
        canInstall.set(true)
        assertTrue(manager.retryVerificationAndInstallAfterPermission())
        assertEquals(1, installerLaunchCount.get())
        assertTrue(manager.state.value.downloadState is ApkDownloadState.LaunchedInstaller)

        // User cancels system installer -> cleanly returns download state to Idle
        manager.notifyInstallationCancelledOrResetDownloadState()
        assertEquals(ApkDownloadState.Idle, manager.state.value.downloadState)
    }

    // --- 12. Google Play vs GitHub separation & Localized Dialog / About UI ---
    @Test
    fun `google play channel disables github apk installation and redirects to Play Store`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settingsRepo = SettingsRepository(context)
        assertEquals(
            DistributionChannel.GOOGLE_PLAY,
            DistributionChannelResolver.resolve(context, buildConfigChannel = "GOOGLE_PLAY"),
        )
        assertEquals(
            DistributionChannel.GOOGLE_PLAY,
            DistributionChannelResolver.resolve(context, buildConfigChannel = "GITHUB", installerOverride = "com.android.vending"),
        )
        assertEquals(
            DistributionChannel.GITHUB,
            DistributionChannelResolver.resolve(context, buildConfigChannel = "GITHUB", installerOverride = "com.google.android.packageinstaller"),
        )

        val playStoreOpened = AtomicInteger(0)
        val installerCalled = AtomicInteger(0)
        val releaseJson = """
            {"tag_name":"v2.5.0","name":"v2.5.0","body":"Play release","published_at":"2026-12-08T00:00:00Z","html_url":"https://github.com/x/y","assets":[{"id":1,"name":"app-release.apk","browser_download_url":"https://github.com/x/y/app-release.apk","size":1000}]}
        """.trimIndent()
        val manager = AppUpdateManager(
            context = context,
            settingsRepository = settingsRepo,
            releaseClient = GitHubReleaseClient(httpClient = mockHttpJson(200, releaseJson)),
            installedInfoReader = { InstalledAppVersion("1.0", 1L, "com.hba.persianai.chat") },
            channelResolver = { DistributionChannel.GOOGLE_PLAY },
            playStoreLauncher = {
                playStoreOpened.incrementAndGet()
                true
            },
            installerLauncher = {
                installerCalled.incrementAndGet()
                Result.success(Unit)
            },
        )

        // Startup must NOT interrupt or auto-download on Play Store builds
        manager.initializeAndCheckOnStartupIfEligible()
        assertFalse(manager.state.value.shouldShowDialog)

        // Even if update download requested, Play channel routes strictly to Play Store
        manager.checkForUpdates(manual = true)
        manager.startApkDownloadAndVerify(this)
        assertEquals(1, playStoreOpened.get())
        assertEquals(0, installerCalled.get())
    }

    @Test
    fun `persian and english update dialog renders version metadata and action buttons`() {
        val sampleRelease = GitHubReleaseInfo(
            tagName = "v1.4.0",
            name = "HBA Persian AI Agent v1.4.0",
            body = "- Added automatic release verifier",
            publishedAt = "2026-12-08T10:30:00Z",
            htmlUrl = "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/tag/v1.4.0",
            selectedApkAsset = GitHubReleaseAsset(
                id = 1L,
                name = "app-release.apk",
                downloadUrl = "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/download/v1.4.0/app-release.apk",
                sizeBytes = 12_582_912L,
            ),
        )
        val state = UpdateCheckState(
            distributionChannel = DistributionChannel.GITHUB,
            installedVersion = InstalledAppVersion("1.3.0", 13L, "com.hba.persianai.chat"),
            status = UpdateAvailabilityStatus.UPDATE_AVAILABLE,
            latestRelease = sampleRelease,
            lastCheckedAtMs = 1_733_650_000_000L,
            shouldShowDialog = true,
        )

        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = true, language = AppLanguage.PERSIAN) {
                UpdateNotificationDialog(
                    updateState = state,
                    onDismissLater = {},
                    onStartDownload = {},
                    onCancelDownload = {},
                    onGrantOrResumeInstall = {},
                    onResetAfterCancel = {},
                    onOpenInBrowser = {},
                    onOpenPlayStore = {},
                )
            }
        }

        composeRule.onNodeWithText("نسخه جدید آماده است").assertIsDisplayed()
        composeRule.onNodeWithTag("update_dialog_installed_version").assertIsDisplayed()
        composeRule.onNodeWithTag("update_dialog_new_version").assertIsDisplayed()
        composeRule.onNodeWithTag("update_dialog_release_date").assertIsDisplayed()
        composeRule.onNodeWithTag("update_download_button").assertIsDisplayed()
        composeRule.onNodeWithTag("update_later_button").assertIsDisplayed()
        composeRule.onNodeWithTag("update_browser_download_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `settings about section shows 1_0_13 installed and normalized github version independently`() {
        val release1013 = GitHubReleaseInfo(
            tagName = "v1.0.13",
            name = "HBA Persian AI Agent v1.0.13",
            body = "- Version sync fix",
            publishedAt = "2026-12-08T10:30:00Z",
            htmlUrl = "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/tag/v1.0.13",
            selectedApkAsset = GitHubReleaseAsset(
                id = 1L,
                name = "app-release.apk",
                downloadUrl = "https://github.com/Hamedhba/HBA-Persian-Ai-Agent-client/releases/download/v1.0.13/app-release.apk",
                sizeBytes = 12_582_912L,
            ),
        )
        val state = UpdateCheckState(
            distributionChannel = DistributionChannel.GITHUB,
            installedVersion = InstalledAppVersion("1.0.13", 1000013L, "com.hba.persianai.chat"),
            status = UpdateAvailabilityStatus.UP_TO_DATE,
            latestRelease = release1013,
            lastCheckedAtMs = 1_733_650_000_000L,
            shouldShowDialog = false,
        )

        var checkUpdatesClicks = 0
        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.ENGLISH) {
                SettingsScreen(
                    settings = AppSettings(language = AppLanguage.ENGLISH),
                    showDrawerButton = false,
                    onOpenDrawer = {},
                    onSetLanguage = {},
                    onSetDarkTheme = {},
                    onUpdateRouting = { _, _, _ -> },
                    onUpdateChatPreferences = { _, _, _, _, _ -> },
                    onExportAllJson = { "{}" },
                    onImportJson = { Result.success(0) },
                    onDeleteAllConversations = {},
                    onShowMessage = {},
                    updateState = state,
                    onCheckForUpdates = { checkUpdatesClicks++ },
                    onOpenUpdateDialog = {},
                    onOpenGitHubRepo = {},
                    onOpenGitHubReleases = {},
                )
            }
        }

        composeRule.onNodeWithTag("settings_lazy_column").performScrollToIndex(6)
        composeRule.onNodeWithText("Application Version").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("about_installed_version").assertIsDisplayed()
        composeRule.onNodeWithTag("about_installed_version_code").assertIsDisplayed()
        composeRule.onNodeWithTag("about_latest_version").assertIsDisplayed()
        composeRule.onNodeWithTag("about_update_status").assertIsDisplayed()
        composeRule.onNodeWithTag("about_last_check_time").assertIsDisplayed()
        composeRule.onNodeWithTag("about_distribution_channel").assertIsDisplayed()
        assertEquals("1.0.13", state.latestVersionLabel)
        composeRule.onNodeWithTag("about_check_updates_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("about_github_repo_link").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("about_github_releases_link").performScrollTo().assertIsDisplayed()
        assertEquals(1, checkUpdatesClicks)
    }

    // --- Helpers ---
    private fun mockHttpJson(code: Int, jsonBody: String): OkHttpClient =
        OkHttpClient.Builder().addInterceptor(
            Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code in 200..299) "OK" else "Error")
                    .body(jsonBody.toResponseBody("application/json".toMediaType()))
                    .build()
            }
        ).build()

    private fun createMockedApkManager(
        context: Context,
        apkBytes: ByteArray,
        installedVersion: InstalledAppVersion = InstalledAppVersion("1.0", 1L, "com.hba.persianai.chat"),
        installedCerts: Set<String> = setOf("CERT123"),
        inspectedArchive: InspectedApkArchive?,
    ): ApkDownloadAndVerifyManager {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(apkBytes.toResponseBody("application/vnd.android.package-archive".toMediaType()))
                .build()
        }.build()

        return ApkDownloadAndVerifyManager(
            context = context,
            httpClient = client,
            apkInspector = object : ApkArchiveInspector {
                override fun inspect(apkFile: File): InspectedApkArchive? = inspectedArchive
            },
            installedCertsProvider = { installedCerts },
            installedVersionProvider = { installedVersion },
            availableBytesProvider = { 100_000_000L },
        )
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
}
