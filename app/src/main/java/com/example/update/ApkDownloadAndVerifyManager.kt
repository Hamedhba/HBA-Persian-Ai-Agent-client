package com.example.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import com.example.domain.model.GitHubReleaseAsset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext

data class InspectedApkArchive(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val signingCertSha256Set: Set<String>,
)

interface ApkArchiveInspector {
    fun inspect(apkFile: File): InspectedApkArchive?
}

class AndroidApkArchiveInspector(private val context: Context) : ApkArchiveInspector {
    @Suppress("DEPRECATION")
    override fun inspect(apkFile: File): InspectedApkArchive? {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) return null
        val pm = context.packageManager
        val flags = PackageManager.GET_META_DATA or InstalledAppInfoReader.signingFlags()
        val pkgInfo: PackageInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(flags.toLong()),
                )
            } else {
                pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            }
        }.getOrNull() ?: return null

        pkgInfo.applicationInfo?.apply {
            sourceDir = apkFile.absolutePath
            publicSourceDir = apkFile.absolutePath
        }

        val pkgName = pkgInfo.packageName?.takeIf { it.isNotBlank() } ?: return null
        val vName = pkgInfo.versionName?.takeIf { it.isNotBlank() } ?: ""
        val vCode = PackageInfoCompat.getLongVersionCode(pkgInfo)
        val certs = InstalledAppInfoReader.extractCertSha256Set(pkgInfo)
        return InspectedApkArchive(
            packageName = pkgName,
            versionName = vName,
            versionCode = vCode,
            signingCertSha256Set = certs,
        )
    }
}

sealed interface ApkVerificationResult {
    data class Verified(
        val apkFile: File,
        val archive: InspectedApkArchive,
        val computedSha256: String,
    ) : ApkVerificationResult

    data class Rejected(val reason: String) : ApkVerificationResult
}

/**
 * Downloads GitHub Release APKs into app-private cache/updates/, verifies SHA-256 integrity,
 * and validates package name, signing certificates, and monotonic versionCode before install.
 */
class ApkDownloadAndVerifyManager(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
    private val apkInspector: ApkArchiveInspector = AndroidApkArchiveInspector(context),
    private val installedCertsProvider: () -> Set<String> = {
        InstalledAppInfoReader.readInstalledSigningCertSha256Set(context)
    },
    private val installedVersionProvider: () -> com.example.domain.model.InstalledAppVersion = {
        InstalledAppInfoReader.readInstalledVersion(context)
    },
    private val availableBytesProvider: (File) -> Long = { dir ->
        runCatching {
            dir.mkdirs()
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes
        }.getOrDefault(Long.MAX_VALUE)
    },
) {
    private val activeCallRef = AtomicReference<Call?>(null)

    private val updatesDir: File
        get() = File(context.applicationContext.cacheDir, "updates")

    fun cancelActiveDownload() {
        activeCallRef.getAndSet(null)?.cancel()
    }

    fun clearDownloadedApks() {
        runCatching {
            if (updatesDir.exists()) {
                updatesDir.listFiles()?.forEach { it.deleteRecursively() }
            }
        }
    }

    suspend fun downloadAndVerify(
        asset: GitHubReleaseAsset,
        expectedSha256: String?,
        onProgress: (downloadedBytes: Long, totalBytes: Long, progressPercent: Int) -> Unit,
        onVerifying: (File) -> Unit = {},
    ): ApkVerificationResult = withContext(Dispatchers.IO) {
        if (!asset.downloadUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext ApkVerificationResult.Rejected("APK download URL must use HTTPS.")
        }
        if (!asset.name.trim().lowercase().endsWith(".apk")) {
            return@withContext ApkVerificationResult.Rejected("Selected release asset is not an APK file.")
        }

        updatesDir.mkdirs()
        val minRequired = if (asset.sizeBytes > 0L) asset.sizeBytes + 4L * 1024L * 1024L else 8L * 1024L * 1024L
        val available = availableBytesProvider(updatesDir)
        if (available < minRequired) {
            return@withContext ApkVerificationResult.Rejected(
                "Insufficient storage space available to download this update."
            )
        }

        val safeName = asset.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val partFile = File(updatesDir, "$safeName.part")
        val finalFile = File(updatesDir, safeName)
        if (partFile.exists()) partFile.delete()
        if (finalFile.exists()) finalFile.delete()

        val request = Request.Builder()
            .url(asset.downloadUrl)
            .get()
            .header("User-Agent", "HBA-Persian-AI-Agent/${BuildConfig.VERSION_NAME}")
            .build()

        val call = httpClient.newCall(request)
        activeCallRef.set(call)

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ApkVerificationResult.Rejected(
                        "Download failed with HTTP ${response.code}."
                    )
                }
                val body = response.body ?: return@withContext ApkVerificationResult.Rejected(
                    "Empty response body while downloading APK."
                )
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: asset.sizeBytes
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                var lastPct = -1

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val pct = if (totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(downloaded, totalBytes, pct)
                            }
                        }
                        output.flush()
                    }
                }

                if (downloaded <= 0L) {
                    partFile.delete()
                    return@withContext ApkVerificationResult.Rejected("Downloaded APK file is empty.")
                }

                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
            }
        } catch (ce: CancellationException) {
            partFile.delete()
            finalFile.delete()
            throw ce
        } catch (ex: Exception) {
            partFile.delete()
            finalFile.delete()
            val msg = ex.message?.takeIf { it.isNotBlank() } ?: "Download interrupted"
            return@withContext ApkVerificationResult.Rejected("APK download failed: $msg")
        } finally {
            activeCallRef.compareAndSet(call, null)
        }

        onVerifying(finalFile)
        val verification = verifyDownloadedApk(finalFile, expectedSha256)
        if (verification is ApkVerificationResult.Rejected) {
            finalFile.delete()
        }
        verification
    }

    fun verifyDownloadedApk(
        apkFile: File,
        expectedSha256: String?,
    ): ApkVerificationResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return ApkVerificationResult.Rejected("Downloaded APK file does not exist.")
        }

        val computedSha = computeFileSha256(apkFile)
            ?: return ApkVerificationResult.Rejected("Unable to calculate APK SHA-256 checksum.")

        val normalizedExpected = expectedSha256?.trim()?.lowercase()?.takeIf { it.length == 64 }
        if (normalizedExpected != null && !computedSha.equals(normalizedExpected, ignoreCase = true)) {
            return ApkVerificationResult.Rejected(
                "SHA-256 checksum mismatch. Downloaded APK could not be verified."
            )
        }

        val archive = apkInspector.inspect(apkFile)
            ?: return ApkVerificationResult.Rejected("Downloaded file is not a valid Android APK package.")

        val installed = installedVersionProvider()
        if (archive.packageName != installed.packageName) {
            return ApkVerificationResult.Rejected(
                "APK package mismatch (${archive.packageName} != ${installed.packageName})."
            )
        }

        val installedCerts = installedCertsProvider()
        if (installedCerts.isEmpty() || archive.signingCertSha256Set.isEmpty()) {
            return ApkVerificationResult.Rejected(
                "Unable to verify APK signing certificate against installed application."
            )
        }
        if (installedCerts.intersect(archive.signingCertSha256Set).isEmpty()) {
            return ApkVerificationResult.Rejected(
                "Signing certificate mismatch! Update APK was not signed with the app's official certificate."
            )
        }

        if (archive.versionCode <= installed.versionCode) {
            return ApkVerificationResult.Rejected(
                "Downloaded APK versionCode (${archive.versionCode}) is not newer than installed (${installed.versionCode})."
            )
        }

        return ApkVerificationResult.Verified(
            apkFile = apkFile,
            archive = archive,
            computedSha256 = computedSha,
        )
    }

    companion object {
        fun computeFileSha256(file: File): String? {
            return runCatching {
                val digest = MessageDigest.getInstance("SHA-256")
                val buf = ByteArray(16 * 1024)
                FileInputStream(file).use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        digest.update(buf, 0, read)
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }
    }
}
