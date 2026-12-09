package com.example.update

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import com.example.domain.model.DistributionChannel

/**
 * Determines distribution channel strictly from compile-time BuildConfig and system installer metadata.
 * Never relies on user preferences so Google Play compliance cannot be bypassed at runtime.
 */
object DistributionChannelResolver {

    private const val PLAY_STORE_INSTALLER = "com.android.vending"

    fun resolve(
        context: Context,
        buildConfigChannel: String = BuildConfig.DISTRIBUTION_CHANNEL,
        installerOverride: String? = null,
    ): DistributionChannel {
        if (buildConfigChannel.equals("GOOGLE_PLAY", ignoreCase = true) ||
            buildConfigChannel.equals("PLAY", ignoreCase = true)
        ) {
            return DistributionChannel.GOOGLE_PLAY
        }

        val installer = installerOverride ?: readInstallerPackageName(context)
        if (installer.equals(PLAY_STORE_INSTALLER, ignoreCase = true)) {
            return DistributionChannel.GOOGLE_PLAY
        }

        return DistributionChannel.GITHUB
    }

    @Suppress("DEPRECATION")
    private fun readInstallerPackageName(context: Context): String? {
        return runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(pkg).installingPackageName
            } else {
                pm.getInstallerPackageName(pkg)
            }
        }.getOrNull()
    }
}
