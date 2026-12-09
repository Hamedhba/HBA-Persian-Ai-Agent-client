package com.example.reporting

import com.example.BuildConfig
import com.example.data.local.AppDao
import com.example.data.local.EntityMappers.toDomain
import com.example.data.local.EntityMappers.toEntity
import com.example.domain.model.ChatMessage
import com.example.domain.model.ContentReport
import com.example.domain.model.ReportCategory
import com.example.domain.model.ReportSubmissionResult
import com.example.domain.model.ReportSubmissionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Modular, HTTPS-only reporting service for AI-generated responses.
 *
 * - Validates HTTPS endpoints strictly (no plaintext HTTP reporting allowed).
 * - Prevents duplicate submissions (in-flight guard + persisted DB check).
 * - Never fabricates remote submission success when no backend endpoint is configured:
 *   saves a local record with LOCAL_ONLY_NO_BACKEND and provides the sanitized JSON payload
 *   so users can optionally email or configure a moderation endpoint.
 * - Never includes API keys or unnecessary personal user identifiers in payloads.
 */
class ContentReportService(
    private val dao: AppDao,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build(),
    private val appVersionProvider: () -> String = { "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})" },
) {
    private val submitMutex = Mutex()
    private val inFlightKeys = mutableSetOf<String>()

    fun buildSanitizedPayloadJson(report: ContentReport): String = JSONObject().apply {
        put("reportId", report.id)
        put("category", report.category.name)
        put("reportedContent", report.reportedContent)
        report.conversationId?.takeIf { it.isNotBlank() }?.let { put("conversationId", it) }
        put("timestampMs", report.timestampMs)
        put("timestampIso", report.timestampIso)
        report.userExplanation?.takeIf { it.isNotBlank() }?.let { put("userExplanation", it) }
        put("appVersion", report.appVersion)
        report.providerId?.takeIf { it.isNotBlank() }?.let { put("providerId", it) }
        report.providerName?.takeIf { it.isNotBlank() }?.let { put("providerName", it) }
        report.modelId?.takeIf { it.isNotBlank() }?.let { put("modelId", it) }
    }.toString(2)

    fun isValidHttpsReportEndpoint(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun submitReport(
        message: ChatMessage,
        category: ReportCategory,
        userExplanation: String?,
        endpointUrl: String,
    ): ReportSubmissionResult {
        val dedupeKey = "${message.id}::${category.name}"

        val existingSubmitted = submitMutex.withLock {
            if (!inFlightKeys.add(dedupeKey)) {
                val placeholder = buildReport(
                    message = message,
                    category = category,
                    userExplanation = userExplanation,
                    status = ReportSubmissionStatus.LOCAL_ONLY_NO_BACKEND,
                    endpointUsed = null,
                    errorMessage = "Submission already in progress",
                )
                return ReportSubmissionResult.DuplicateBlocked(placeholder)
            }
            val existing = dao.findContentReport(message.id, category.name)?.toDomain()
            if (existing != null && existing.submissionStatus == ReportSubmissionStatus.SUBMITTED) {
                inFlightKeys.remove(dedupeKey)
                existing
            } else {
                null
            }
        }

        if (existingSubmitted != null) {
            return ReportSubmissionResult.DuplicateBlocked(existingSubmitted)
        }

        return try {
            val cleanEndpoint = endpointUrl.trim()
            val cleanNote = userExplanation?.trim()?.takeIf { it.isNotEmpty() }?.take(2000)

            if (cleanEndpoint.isEmpty()) {
                val localReport = buildReport(
                    message = message,
                    category = category,
                    userExplanation = cleanNote,
                    status = ReportSubmissionStatus.LOCAL_ONLY_NO_BACKEND,
                    endpointUsed = null,
                    errorMessage = "No remote moderation backend endpoint configured.",
                )
                dao.upsertContentReport(localReport.toEntity())
                return ReportSubmissionResult.NoBackendConfigured(
                    savedReport = localReport,
                    sanitizedPayloadJson = buildSanitizedPayloadJson(localReport),
                )
            }

            if (!isValidHttpsReportEndpoint(cleanEndpoint)) {
                val invalidReport = buildReport(
                    message = message,
                    category = category,
                    userExplanation = cleanNote,
                    status = ReportSubmissionStatus.FAILED,
                    endpointUsed = cleanEndpoint,
                    errorMessage = "Report endpoint must use HTTPS.",
                )
                dao.upsertContentReport(invalidReport.toEntity())
                return ReportSubmissionResult.Failed(
                    savedReport = invalidReport,
                    errorMessage = "Report endpoint must use a valid HTTPS URL.",
                    sanitizedPayloadJson = buildSanitizedPayloadJson(invalidReport),
                )
            }

            val draftReport = buildReport(
                message = message,
                category = category,
                userExplanation = cleanNote,
                status = ReportSubmissionStatus.LOCAL_ONLY_NO_BACKEND,
                endpointUsed = cleanEndpoint,
                errorMessage = null,
            )
            val payloadJson = buildSanitizedPayloadJson(draftReport)

            val networkResult = withContext(Dispatchers.IO) {
                runCatching {
                    val request = Request.Builder()
                        .url(cleanEndpoint)
                        .post(payloadJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .header("Content-Type", "application/json")
                        .header("X-App-Version", draftReport.appVersion)
                        .build()

                    httpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            Result.success(response.code)
                        } else {
                            Result.failure(IllegalStateException("HTTP ${response.code}: ${response.message.ifBlank { "Request rejected" }}"))
                        }
                    }
                }.getOrElse { Result.failure(it) }
            }

            if (networkResult.isSuccess) {
                val submitted = draftReport.copy(
                    submissionStatus = ReportSubmissionStatus.SUBMITTED,
                    errorMessage = null,
                )
                dao.upsertContentReport(submitted.toEntity())
                ReportSubmissionResult.SubmittedSuccess(submitted)
            } else {
                val safeErr = networkResult.exceptionOrNull()?.message?.take(220) ?: "Failed to submit report."
                val failed = draftReport.copy(
                    submissionStatus = ReportSubmissionStatus.FAILED,
                    errorMessage = safeErr,
                )
                dao.upsertContentReport(failed.toEntity())
                ReportSubmissionResult.Failed(
                    savedReport = failed,
                    errorMessage = safeErr,
                    sanitizedPayloadJson = payloadJson,
                )
            }
        } finally {
            submitMutex.withLock {
                inFlightKeys.remove(dedupeKey)
            }
        }
    }

    private fun buildReport(
        message: ChatMessage,
        category: ReportCategory,
        userExplanation: String?,
        status: ReportSubmissionStatus,
        endpointUsed: String?,
        errorMessage: String?,
    ): ContentReport {
        val now = System.currentTimeMillis()
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return ContentReport(
            id = UUID.randomUUID().toString(),
            messageId = message.id,
            conversationId = message.conversationId.takeIf { it.isNotBlank() },
            reportedContent = message.content.take(12_000),
            category = category,
            userExplanation = userExplanation,
            timestampMs = now,
            timestampIso = isoFormatter.format(Date(now)),
            appVersion = appVersionProvider(),
            providerId = message.providerId,
            providerName = message.providerName,
            modelId = message.modelId,
            submissionStatus = status,
            endpointUsed = endpointUsed,
            errorMessage = errorMessage,
        )
    }
}
