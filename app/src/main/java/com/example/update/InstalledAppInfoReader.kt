package com.example.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import com.example.domain.model.InstalledAppVersion
import java.security.MessageDigest

/**
 * Reads the real installed Android PackageInfo (versionName, versionCode, packageName, signing certificates).
 * Never fabricates or caches fake installed version numbers.
 */
object InstalledAppInfoReader {

    fun readInstalledVersion(context: Context): InstalledAppVersion {
        return runCatching {
            val pm = context.packageManager
            val pkgInfo = getPackageInfoCompat(pm, context.packageName, 0)
            val vName = pkgInfo.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
            val vCode = PackageInfoCompat.getLongVersionCode(pkgInfo).takeIf { it > 0L }
                ?: BuildConfig.VERSION_CODE.toLong()
            InstalledAppVersion(
                versionName = vName,
                versionCode = vCode,
                packageName = context.packageName,
            )
        }.getOrElse {
            InstalledAppVersion(
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE.toLong(),
                packageName = context.packageName,
            )
        }
    }

    fun readInstalledSigningCertSha256Set(context: Context): Set<String> {
        return runCatching {
            val pm = context.packageManager
            val flags = signingFlags()
            val pkgInfo = getPackageInfoCompat(pm, context.packageName, flags)
            extractCertSha256Set(pkgInfo)
        }.getOrDefault(emptySet())
    }

    @Suppress("DEPRECATION")
    fun signingFlags(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
    }

    @Suppress("DEPRECATION")
    fun extractCertSha256Set(pkgInfo: PackageInfo?): Set<String> {
        if (pkgInfo == null) return emptySet()
        val signatures: List<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo
            when {
                signingInfo == null -> emptyList()
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners?.toList().orEmpty()
                else -> signingInfo.signingCertificateHistory?.toList().orEmpty()
            }
        } else {
            pkgInfo.signatures?.toList().orEmpty()
        }
        return signatures.mapNotNull { sig ->
            runCatching {
                val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                digest.joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun getPackageInfoCompat(pm: PackageManager, packageName: String, flags: Int): PackageInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(packageName, flags)
        }
    }
}
