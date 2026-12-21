package com.example.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface SecureKeyStore {
    suspend fun setApiKey(providerId: String, apiKey: String)
    suspend fun getApiKey(providerId: String): String?
    suspend fun deleteApiKey(providerId: String)
    suspend fun hasApiKey(providerId: String): Boolean
    suspend fun listConfiguredProviderIds(): Set<String>
    suspend fun clearAllKeys()
}

/**
 * Hardware-backed / AndroidKeyStore AES-256-GCM vault storing encrypted keys in app-private file.
 * Never stores secrets in SharedPreferences and never logs plaintext keys.
 */
class AndroidKeyStoreSecureStorage(context: Context) : SecureKeyStore {

    private val appContext = context.applicationContext
    private val vaultFile = File(appContext.filesDir, "hba_secure_vault.enc")
    private val mutex = Mutex()

    override suspend fun setApiKey(providerId: String, apiKey: String) = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            deleteApiKey(providerId)
            return@withContext
        }
        mutex.withLock {
            val map = readEncryptedMap()
            map[providerId] = trimmed
            writeEncryptedMap(map)
        }
    }

    override suspend fun getApiKey(providerId: String): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            readEncryptedMap()[providerId]
        }
    }

    override suspend fun deleteApiKey(providerId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val map = readEncryptedMap()
            if (map.remove(providerId) != null) {
                writeEncryptedMap(map)
            }
        }
    }

    override suspend fun hasApiKey(providerId: String): Boolean = !getApiKey(providerId).isNullOrBlank()

    override suspend fun listConfiguredProviderIds(): Set<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            readEncryptedMap().keys.toSet()
        }
    }

    override suspend fun clearAllKeys() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (vaultFile.exists()) {
                vaultFile.delete()
            }
        }
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun readEncryptedMap(): MutableMap<String, String> {
        if (!vaultFile.exists()) return mutableMapOf()
        return try {
            val wrapper = JSONObject(vaultFile.readText(Charsets.UTF_8))
            val iv = Base64.decode(wrapper.getString("iv"), Base64.NO_WRAP)
            val cipherText = Base64.decode(wrapper.getString("data"), Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(128, iv))
            val plaintext = String(cipher.doFinal(cipherText), Charsets.UTF_8)
            val json = JSONObject(plaintext)
            val result = mutableMapOf<String, String>()
            json.keys().forEach { key ->
                result[key] = json.getString(key)
            }
            result
        } catch (_: Exception) {
            mutableMapOf()
        }
    }

    private fun writeEncryptedMap(map: Map<String, String>) {
        val json = JSONObject()
        map.forEach { (k, v) -> json.put(k, v) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val encrypted = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        val wrapper = JSONObject().apply {
            put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
        }
        vaultFile.writeText(wrapper.toString(), Charsets.UTF_8)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "hba_persian_ai_master_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

class InMemorySecureKeyStore : SecureKeyStore {
    private val store = mutableMapOf<String, String>()

    override suspend fun setApiKey(providerId: String, apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) store.remove(providerId) else store[providerId] = trimmed
    }

    override suspend fun getApiKey(providerId: String): String? = store[providerId]

    override suspend fun deleteApiKey(providerId: String) {
        store.remove(providerId)
    }

    override suspend fun hasApiKey(providerId: String): Boolean = !store[providerId].isNullOrBlank()

    override suspend fun listConfiguredProviderIds(): Set<String> = store.keys.toSet()

    override suspend fun clearAllKeys() {
        store.clear()
    }
}

object ApiKeyMasker {
    fun mask(key: String?): String {
        if (key.isNullOrBlank()) return ""
        val trimmed = key.trim()
        if (trimmed.length <= 8) return "•".repeat(trimmed.length)
        val prefix = trimmed.take(4)
        val suffix = trimmed.takeLast(4)
        return "$prefix••••$suffix"
    }

    fun redactSensitiveHeaders(headers: Map<String, String>): Map<String, String> =
        headers.mapValues { (name, value) ->
            val lower = name.lowercase()
            if (lower == "authorization" || lower == "x-api-key" || lower == "x-goog-api-key" || lower.contains("token") || lower.contains("secret")) {
                "***REDACTED***"
            } else {
                value
            }
        }
}

object UrlValidator {
    fun isValidEndpointUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase() ?: return false
            when (scheme) {
                "https" -> host.isNotBlank()
                "http" -> isLocalHost(host)
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun normalizeBaseUrl(rawUrl: String): String = rawUrl.trim().trimEnd('/')

    /**
     * Validates an AI Provider endpoint URL allowing both HTTP and HTTPS schemes without
     * rewriting or upgrading the protocol. Rejects non-HTTP(S) schemes, blank hosts,
     * embedded whitespace, and invalid ports using OkHttp's URL parser.
     */
    fun isValidProviderUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.any { it.isWhitespace() }) return false
        val hasHttpScheme = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        if (!hasHttpScheme) return false
        val parsed = trimmed.toHttpUrlOrNull() ?: return false
        val scheme = parsed.scheme.lowercase()
        return (scheme == "http" || scheme == "https") && parsed.host.isNotBlank()
    }

    /**
     * Normalizes an AI Provider base URL while preserving the exact protocol entered by the user.
     * - Preserves `http://` and `https://` verbatim (never converts HTTP to HTTPS).
     * - Strips trailing slashes only when a host/path is present after the scheme.
     * - Defaults to `https://` only when no protocol/scheme is specified.
     * - Leaves unsupported schemes (e.g., `ftp://`, `ws://`, `javascript:`) untouched so validation rejects them.
     */
    fun normalizeProviderBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val hasHttpScheme = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        if (hasHttpScheme) {
            val schemeEnd = trimmed.indexOf("://") + 3
            val rest = trimmed.substring(schemeEnd)
            return if (rest.isBlank()) trimmed else trimmed.trimEnd('/')
        }
        if (trimmed.startsWith("//")) return trimmed
        if (EXPLICIT_SCHEME_REGEX.containsMatchIn(trimmed)) return trimmed
        if (COLON_NON_PORT_SCHEME_REGEX.containsMatchIn(trimmed)) return trimmed
        return "https://${trimmed.trimEnd('/')}"
    }

    private fun isLocalHost(host: String): Boolean =
        host == "localhost" ||
            host == "127.0.0.1" ||
            host == "10.0.2.2" ||
            host.startsWith("192.168.") ||
            host.startsWith("10.")

    private val EXPLICIT_SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")
    private val COLON_NON_PORT_SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:(?!\\d+(?:/|$|\\?|#))")
}
