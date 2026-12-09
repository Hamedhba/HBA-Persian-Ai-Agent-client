package com.example.search.security

import com.example.providers.interfaces.HttpClientProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class SearchErrorCategory {
    BAD_REQUEST_400,
    UNAUTHORIZED_401,
    FORBIDDEN_OR_BLOCKED_403,
    NOT_FOUND_404,
    RATE_LIMITED_429,
    SERVER_ERROR_5XX,
    CAPTCHA_CHALLENGE,
    QUOTA_EXCEEDED,
    DNS_FAILURE,
    TIMEOUT,
    INVALID_JSON,
    INVALID_HTML,
    UNSUPPORTED_FORMAT,
    SECURITY_BLOCKED,
    NETWORK_ERROR,
}

class SearchException(
    val category: SearchErrorCategory,
    val httpCode: Int? = null,
    override val message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

object SearchErrorSanitizer {
    private val querySecretRegex = Regex("""([?&](?:api_?key|key|token|secret|auth|password|subscription-key)=)([^&\s]+)""", RegexOption.IGNORE_CASE)
    private val bearerRegex = Regex("""(Bearer\s+)[A-Za-z0-9._\-+/=]+""", RegexOption.IGNORE_CASE)
    private val basicRegex = Regex("""(Basic\s+)[A-Za-z0-9+/=]+""", RegexOption.IGNORE_CASE)

    fun sanitize(raw: String?, secretsToRedact: List<String> = emptyList()): String {
        var text = raw?.trim().orEmpty()
        if (text.isEmpty()) return "Unknown error"
        secretsToRedact.forEach { secret ->
            val trimmed = secret.trim()
            if (trimmed.length >= 4) {
                text = text.replace(trimmed, "***REDACTED***")
            }
        }
        text = querySecretRegex.replace(text) { m -> "${m.groupValues[1]}***REDACTED***" }
        text = bearerRegex.replace(text) { m -> "${m.groupValues[1]}***REDACTED***" }
        text = basicRegex.replace(text) { m -> "${m.groupValues[1]}***REDACTED***" }
        return text.take(280)
    }
}

object SearchUrlSecurityValidator {
    private val blockedHostNames = setOf(
        "localhost",
        "localhost.localdomain",
        "ip6-localhost",
        "ip6-loopback",
        "metadata",
        "metadata.google.internal",
        "metadata.goog",
        "169.254.169.254",
        "100.100.100.200",
        "0.0.0.0",
        "::1",
    )

    /**
     * Validates external search URLs against SSRF, unsafe schemes, embedded credentials,
     * loopback, private RFC1918/ULA ranges, and cloud metadata endpoints.
     */
    fun validate(
        rawUrl: String,
        allowHttpPublic: Boolean = false,
        allowLoopbackForTests: Boolean = false,
    ): Result<URI> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.length > 4096) {
            return Result.failure(
                SearchException(SearchErrorCategory.SECURITY_BLOCKED, message = "Search URL is empty or exceeds maximum length.")
            )
        }
        val uri = try {
            URI(trimmed)
        } catch (e: Exception) {
            return Result.failure(
                SearchException(SearchErrorCategory.SECURITY_BLOCKED, message = "Malformed URL: ${e.message}", cause = e)
            )
        }
        val scheme = uri.scheme?.lowercase(Locale.US)
        val allowedSchemes = if (allowHttpPublic || allowLoopbackForTests) setOf("https", "http") else setOf("https")
        if (scheme == null || scheme !in allowedSchemes) {
            val detail = if (scheme == "http") {
                "HTTPS is required for search engine URLs to protect queries and credentials in transit."
            } else {
                "Unsupported URL scheme '${scheme.orEmpty()}'. Only HTTPS URLs are permitted."
            }
            return Result.failure(SearchException(SearchErrorCategory.SECURITY_BLOCKED, message = detail))
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return Result.failure(
                SearchException(SearchErrorCategory.SECURITY_BLOCKED, message = "Embedded URL credentials (user:pass@) are blocked.")
            )
        }
        val host = uri.host?.trim()?.lowercase(Locale.US)?.trimEnd('.')
            ?: return Result.failure(SearchException(SearchErrorCategory.SECURITY_BLOCKED, message = "URL host is missing."))

        if (!allowLoopbackForTests) {
            val ssrfReason = checkBlockedHostOrIp(host)
            if (ssrfReason != null) {
                return Result.failure(SearchException(SearchErrorCategory.SECURITY_BLOCKED, message = ssrfReason))
            }
        }
        return Result.success(uri)
    }

    fun validateTemplate(
        rawTemplate: String,
        allowHttpPublic: Boolean = false,
        allowLoopbackForTests: Boolean = false,
    ): Result<URI> {
        val substituted = rawTemplate
            .replace("{query}", "test")
            .replace("{api_key}", "k")
            .replace("{language}", "en")
            .replace("{limit}", "5")
        return validate(
            rawUrl = substituted,
            allowHttpPublic = allowHttpPublic,
            allowLoopbackForTests = allowLoopbackForTests,
        )
    }

    fun isSafeResultUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
            val host = uri.host?.lowercase(Locale.US) ?: return false
            (scheme == "https" || scheme == "http") && host.isNotBlank() && checkBlockedHostOrIp(host) == null
        } catch (_: Exception) {
            false
        }
    }

    private fun checkBlockedHostOrIp(host: String): String? {
        val cleanHost = host.removePrefix("[").removeSuffix("]")
        if (cleanHost in blockedHostNames || cleanHost.endsWith(".local") || cleanHost.endsWith(".internal")) {
            return "Blocked private or metadata host: $cleanHost"
        }

        // Check numeric IPv4 literal or obfuscated IPv4 form (decimal/hex/octal)
        if (looksLikeIpLiteral(cleanHost)) {
            val addr = runCatching { InetAddress.getByName(cleanHost) }.getOrNull()
                ?: return "Blocked invalid IP address host."
            return checkInetAddressUnsafe(addr)
        }

        return null
    }

    internal fun checkResolvedAddresses(host: String): String? {
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull() ?: return null
        for (addr in addresses) {
            val reason = checkInetAddressUnsafe(addr)
            if (reason != null) return reason
        }
        return null
    }

    private fun checkInetAddressUnsafe(addr: InetAddress): String? {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress || addr.isMulticastAddress) {
            return "Blocked private, loopback, or link-local IP address (${addr.hostAddress})."
        }
        if (addr is Inet4Address) {
            val bytes = addr.address
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val isPrivate = b0 == 10 ||
                b0 == 127 ||
                b0 == 0 ||
                (b0 == 172 && b1 in 16..31) ||
                (b0 == 192 && b1 == 168) ||
                (b0 == 169 && b1 == 254) ||
                (b0 == 100 && b1 in 64..127)
            if (isPrivate) {
                return "Blocked non-public IPv4 address (${addr.hostAddress})."
            }
        } else if (addr is Inet6Address) {
            val bytes = addr.address
            val firstByte = bytes[0].toInt() and 0xFF
            val secondByte = bytes[1].toInt() and 0xFF
            val isUla = (firstByte and 0xFE) == 0xFC // fc00::/7
            val isLinkLocal = firstByte == 0xFE && (secondByte and 0xC0) == 0x80 // fe80::/10
            if (isUla || isLinkLocal) {
                return "Blocked private/link-local IPv6 address."
            }
        }
        return null
    }

    private fun looksLikeIpLiteral(host: String): Boolean {
        if (host.contains(':')) return true // IPv6
        if (host.all { it.isDigit() }) return true // Single-integer IPv4 e.g. 2130706433
        val parts = host.split('.')
        return parts.size <= 4 && parts.all { p ->
            p.startsWith("0x", ignoreCase = true) || p.all { it.isDigit() }
        }
    }
}

object UrlNormalizer {
    private val trackingParams = setOf(
        "fbclid", "gclid", "dclid", "msclkid", "mc_cid", "mc_eid",
        "yclid", "_hsenc", "_hsmi", "igshid", "ref_src",
    )

    fun normalizeForDedup(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        return try {
            val uri = URI(trimmed)
            val scheme = (uri.scheme ?: "https").lowercase(Locale.US)
            var host = (uri.host ?: return trimmed.lowercase(Locale.US)).lowercase(Locale.US)
            if (host.startsWith("www.")) host = host.removePrefix("www.")
            val port = when {
                uri.port == -1 -> ""
                scheme == "https" && uri.port == 443 -> ""
                scheme == "http" && uri.port == 80 -> ""
                else -> ":${uri.port}"
            }
            val rawPath = uri.rawPath.orEmpty().ifEmpty { "/" }
            val cleanPath = if (rawPath.length > 1) rawPath.trimEnd('/') else rawPath
            val filteredQuery = uri.rawQuery?.split('&')
                ?.filter { pair ->
                    val key = pair.substringBefore('=').lowercase(Locale.US)
                    key.isNotEmpty() && !key.startsWith("utm_") && key !in trackingParams
                }
                ?.sorted()
                ?.joinToString("&")
                ?.takeIf { it.isNotEmpty() }
            if (filteredQuery != null) {
                "$scheme://$host$port$cleanPath?$filteredQuery"
            } else {
                "$scheme://$host$port$cleanPath"
            }
        } catch (_: Exception) {
            trimmed.lowercase(Locale.US).trimEnd('/')
        }
    }

    fun resolveAgainstBase(baseUrl: String, maybeRelativeUrl: String): String {
        val candidate = maybeRelativeUrl.trim()
        if (candidate.isEmpty()) return ""
        if (candidate.startsWith("http://", ignoreCase = true) || candidate.startsWith("https://", ignoreCase = true)) {
            return candidate
        }
        return try {
            if (candidate.startsWith("//")) {
                "https:$candidate"
            } else {
                val baseUri = URI(baseUrl.trim())
                baseUri.resolve(candidate).toString()
            }
        } catch (_: Exception) {
            candidate
        }
    }
}

object SearchErrorClassifier {
    fun classifyHttpFailure(
        engineName: String,
        httpCode: Int,
        rawBody: String,
        secretsToRedact: List<String> = emptyList(),
    ): SearchException {
        val lower = rawBody.lowercase(Locale.US)
        val hasCaptcha = containsCaptchaMarker(lower)
        val hasQuota = containsQuotaMarker(lower)
        val category = when {
            hasCaptcha -> SearchErrorCategory.CAPTCHA_CHALLENGE
            httpCode == 429 && hasQuota -> SearchErrorCategory.QUOTA_EXCEEDED
            httpCode == 429 -> SearchErrorCategory.RATE_LIMITED_429
            httpCode == 400 -> SearchErrorCategory.BAD_REQUEST_400
            httpCode == 401 -> SearchErrorCategory.UNAUTHORIZED_401
            httpCode == 403 && hasQuota -> SearchErrorCategory.QUOTA_EXCEEDED
            httpCode == 403 -> SearchErrorCategory.FORBIDDEN_OR_BLOCKED_403
            httpCode == 404 -> SearchErrorCategory.NOT_FOUND_404
            httpCode >= 500 -> SearchErrorCategory.SERVER_ERROR_5XX
            else -> SearchErrorCategory.NETWORK_ERROR
        }
        val cleanSnippet = SearchErrorSanitizer.sanitize(rawBody.take(180), secretsToRedact)
        val msg = when (category) {
            SearchErrorCategory.BAD_REQUEST_400 -> "$engineName rejected request (HTTP 400 Bad Request): $cleanSnippet"
            SearchErrorCategory.UNAUTHORIZED_401 -> "$engineName authentication failed (HTTP 401 Unauthorized). Check API key."
            SearchErrorCategory.FORBIDDEN_OR_BLOCKED_403 -> "$engineName denied access (HTTP 403 Forbidden / anti-bot block)."
            SearchErrorCategory.NOT_FOUND_404 -> "$engineName endpoint not found (HTTP 404). Check Search URL."
            SearchErrorCategory.RATE_LIMITED_429 -> "$engineName rate limit reached (HTTP 429 Too Many Requests). Try another engine or retry shortly."
            SearchErrorCategory.QUOTA_EXCEEDED -> "$engineName API quota or credits exhausted (HTTP $httpCode)."
            SearchErrorCategory.CAPTCHA_CHALLENGE -> "$engineName triggered a CAPTCHA or bot verification challenge (HTTP $httpCode)."
            SearchErrorCategory.SERVER_ERROR_5XX -> "$engineName upstream server error (HTTP $httpCode)."
            else -> "$engineName HTTP $httpCode: $cleanSnippet"
        }
        return SearchException(category = category, httpCode = httpCode, message = msg)
    }

    fun classifyThrowable(
        engineName: String,
        t: Throwable,
        secretsToRedact: List<String> = emptyList(),
    ): SearchException {
        if (t is SearchException) return t
        val clean = SearchErrorSanitizer.sanitize(t.message, secretsToRedact)
        return when (t) {
            is UnknownHostException -> SearchException(
                category = SearchErrorCategory.DNS_FAILURE,
                message = "$engineName DNS lookup failed ($clean).",
                cause = t,
            )
            is SocketTimeoutException -> SearchException(
                category = SearchErrorCategory.TIMEOUT,
                message = "$engineName request timed out.",
                cause = t,
            )
            else -> SearchException(
                category = SearchErrorCategory.NETWORK_ERROR,
                message = "$engineName failed: $clean",
                cause = t,
            )
        }
    }

    fun containsCaptchaMarker(lowerBody: String): Boolean =
        lowerBody.contains("g-recaptcha") ||
            lowerBody.contains("captcha") ||
            lowerBody.contains("unusual traffic") ||
            lowerBody.contains("sorry/index") ||
            lowerBody.contains("cf-chl-bypass") ||
            lowerBody.contains("verify you are human") ||
            lowerBody.contains("anomaly.js")

    fun containsQuotaMarker(lowerBody: String): Boolean =
        lowerBody.contains("quota") ||
            lowerBody.contains("credit") ||
            lowerBody.contains("limit exceeded") ||
            lowerBody.contains("insufficient balance") ||
            lowerBody.contains("usage limit")
}

data class SearchHttpResponse(
    val code: Int,
    val body: String,
    val contentType: String,
    val finalUrl: String,
)

/**
 * Hardened HTTP executor for Web Search adapters:
 * - SSRF URL validation before initial request
 * - Redirect validation on every hop (max 3 hops), blocking redirects to private/metadata IPs
 * - Response size limit (2 MB)
 * - Secret redaction on all errors
 */
class SearchHttpTransport(
    private val baseClient: OkHttpClient = HttpClientProvider.sharedClient,
    private val allowLoopbackForTests: Boolean = false,
) {
    suspend fun execute(
        engineName: String,
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        requestBody: String? = null,
        contentType: String = "application/json; charset=utf-8",
        timeoutSeconds: Int = 18,
        secretsToRedact: List<String> = emptyList(),
    ): SearchHttpResponse = withContext(Dispatchers.IO) {
        val client = baseClient.newBuilder()
            .connectTimeout(timeoutSeconds.toLong().coerceIn(3, 60), TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds.toLong().coerceIn(3, 60), TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds.toLong().coerceIn(3, 60), TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        var currentUrl = url
        var currentMethod = method.uppercase(Locale.US)
        var currentBody = requestBody
        var currentHeaders = headers

        try {
            for (hop in 0..MAX_REDIRECT_HOPS) {
                val validatedUri = SearchUrlSecurityValidator.validate(
                    rawUrl = currentUrl,
                    allowHttpPublic = allowLoopbackForTests,
                    allowLoopbackForTests = allowLoopbackForTests,
                ).getOrThrow()

                if (!allowLoopbackForTests) {
                    val resolvedBlocked = SearchUrlSecurityValidator.checkResolvedAddresses(validatedUri.host)
                    if (resolvedBlocked != null) {
                        throw SearchException(SearchErrorCategory.SECURITY_BLOCKED, message = resolvedBlocked)
                    }
                }

                val reqBuilder = Request.Builder().url(currentUrl)
                val headersBuilder = Headers.Builder()
                currentHeaders.forEach { (k, v) ->
                    if (k.isNotBlank()) headersBuilder.add(k.trim(), v.trim())
                }
                reqBuilder.headers(headersBuilder.build())

                if (currentMethod == "POST") {
                    val bodyBytes = (currentBody ?: "{}").toRequestBody(contentType.toMediaTypeOrNull())
                    reqBuilder.post(bodyBytes)
                } else {
                    reqBuilder.get()
                }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val statusCode = resp.code
                    if (statusCode in setOf(301, 302, 303, 307, 308)) {
                        val location = resp.header("Location")?.trim().orEmpty()
                        if (location.isBlank() || hop == MAX_REDIRECT_HOPS) {
                            throw SearchException(
                                SearchErrorCategory.SECURITY_BLOCKED,
                                httpCode = statusCode,
                                message = "$engineName redirect chain exceeded safe limit or missing Location header.",
                            )
                        }
                        val nextUrl = UrlNormalizer.resolveAgainstBase(currentUrl, location)
                        val nextHost = runCatching { URI(nextUrl).host?.lowercase(Locale.US) }.getOrNull()
                        val origHost = validatedUri.host?.lowercase(Locale.US)
                        if (nextHost != origHost) {
                            // Strip sensitive auth headers across domain redirects
                            currentHeaders = currentHeaders.filterKeys { key ->
                                val lower = key.lowercase(Locale.US)
                                lower != "authorization" && !lower.contains("api-key") && !lower.contains("token")
                            }
                        }
                        if (statusCode in setOf(301, 302, 303)) {
                            currentMethod = "GET"
                            currentBody = null
                        }
                        currentUrl = nextUrl
                        return@use
                    }

                    val bodyBytes = readLimitedBody(resp)
                    val bodyText = bodyBytes.toString(Charsets.UTF_8)
                    val respContentType = resp.header("Content-Type").orEmpty()
                    if (statusCode !in 200..299) {
                        throw SearchErrorClassifier.classifyHttpFailure(
                            engineName = engineName,
                            httpCode = statusCode,
                            rawBody = bodyText,
                            secretsToRedact = secretsToRedact,
                        )
                    }
                    return@withContext SearchHttpResponse(
                        code = statusCode,
                        body = bodyText,
                        contentType = respContentType,
                        finalUrl = currentUrl,
                    )
                }
            }
            throw SearchException(SearchErrorCategory.SECURITY_BLOCKED, message = "Too many HTTP redirects.")
        } catch (e: SearchException) {
            throw e
        } catch (t: Throwable) {
            throw SearchErrorClassifier.classifyThrowable(engineName, t, secretsToRedact)
        }
    }

    private fun readLimitedBody(resp: okhttp3.Response): ByteArray {
        val body = resp.body ?: return ByteArray(0)
        val source = body.source()
        source.request(MAX_RESPONSE_BYTES.toLong() + 1L)
        val buffer = source.buffer
        if (buffer.size > MAX_RESPONSE_BYTES.toLong()) {
            return buffer.readByteArray(MAX_RESPONSE_BYTES.toLong())
        }
        return buffer.readByteArray()
    }

    companion object {
        private const val MAX_REDIRECT_HOPS = 3
        private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024 // 2 MB
    }
}
