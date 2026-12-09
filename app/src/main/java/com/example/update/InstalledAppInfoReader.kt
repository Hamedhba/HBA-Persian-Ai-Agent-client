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

    const val UNAVAILABLE_VERSION_LABEL = "Unavailable"

    fun readInstalledVersion(context: Context): InstalledAppVersion {
        return runCatching {
            val pm = context.packageManager
            val pkgInfo = getPackageInfoCompat(pm, context.packageName, 0)
            extractInstalledVersion(pkgInfo, context.packageName)
        }.getOrElse {
            InstalledAppVersion(
                versionName = BuildConfig.VERSION_NAME.trim().takeIf { it.isNotEmpty() }
                    ?: UNAVAILABLE_VERSION_LABEL,
                versionCode = BuildConfig.VERSION_CODE.toLong().coerceAtLeast(0L),
                packageName = context.packageName,
            )
        }
    }

    fun extractInstalledVersion(pkgInfo: PackageInfo?, packageName: String): InstalledAppVersion {
        if (pkgInfo == null) {
            return InstalledAppVersion(
                versionName = UNAVAILABLE_VERSION_LABEL,
                versionCode = 0L,
                packageName = packageName,
            )
        }
        val vName = pkgInfo.versionName?.trim()?.takeIf { it.isNotEmpty() } ?: UNAVAILABLE_VERSION_LABEL
        val vCode = PackageInfoCompat.getLongVersionCode(pkgInfo).coerceAtLeast(0L)
        return InstalledAppVersion(
            versionName = vName,
            versionCode = vCode,
            packageName = pkgInfo.packageName.takeIf { it.isNotBlank() } ?: packageName,
        )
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
