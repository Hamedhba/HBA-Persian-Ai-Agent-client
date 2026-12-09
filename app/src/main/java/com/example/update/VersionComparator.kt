package com.example.update

import com.example.domain.model.SemanticVersion

/**
 * Reliable semantic version parser & comparator (SemVer 2.0.0 aware).
 * Handles tags like "v1.10.0", "1.9.0", "v2.0", "1.2.3-beta.1", "v1.0.4+build.9".
 * Never confuses 1.10.0 as older than 1.9.0.
 */
object VersionComparator {

    private val SEMVER_REGEX = Regex(
        pattern = """^[vV]?\s*(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$"""
    )

    private val EMBEDDED_SEMVER_REGEX = Regex(
        pattern = """[vV]?(\d+)\.(\d+)(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?"""
    )

    fun normalizeVersionLabel(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val normalized = if (trimmed.startsWith("v", ignoreCase = true)) {
            trimmed.substring(1).trim()
        } else {
            trimmed
        }
        return normalized.takeIf { it.isNotEmpty() }
    }

    fun parseSemanticVersion(raw: String?): SemanticVersion? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null

        val exact = SEMVER_REGEX.matchEntire(cleaned)
        if (exact != null) {
            val major = exact.groupValues[1].toIntOrNull() ?: return null
            val minor = exact.groupValues[2].toIntOrNull() ?: 0
            val patch = exact.groupValues[3].toIntOrNull() ?: 0
            val pre = exact.groupValues[4].takeIf { it.isNotBlank() }
            return SemanticVersion(major, minor, patch, pre, cleaned)
        }

        val embedded = EMBEDDED_SEMVER_REGEX.find(cleaned) ?: return null
        val major = embedded.groupValues[1].toIntOrNull() ?: return null
        val minor = embedded.groupValues[2].toIntOrNull() ?: 0
        val patch = embedded.groupValues[3].toIntOrNull() ?: 0
        val pre = embedded.groupValues[4].takeIf { it.isNotBlank() }
        return SemanticVersion(major, minor, patch, pre, cleaned)
    }

    /**
     * Compares remote GitHub release version against installed versionName & versionCode.
     * Never mutates or overwrites the installed version.
     */
    fun isRemoteNewer(
        installedVersionName: String,
        installedVersionCode: Long,
        remoteVersionTagOrName: String,
        remoteVersionCode: Long? = null,
    ): Boolean {
        val localSemVer = parseSemanticVersion(installedVersionName)
        val remoteSemVer = parseSemanticVersion(remoteVersionTagOrName)

        if (localSemVer != null && remoteSemVer != null) {
            val cmp = remoteSemVer.compareTo(localSemVer)
            if (cmp != 0) return cmp > 0
            // Equal semantic version strings -> break tie only if remote declares a strictly higher versionCode
            return remoteVersionCode != null && remoteVersionCode > installedVersionCode
        }

        if (remoteVersionCode != null) {
            return remoteVersionCode > installedVersionCode
        }

        return false
    }
}
