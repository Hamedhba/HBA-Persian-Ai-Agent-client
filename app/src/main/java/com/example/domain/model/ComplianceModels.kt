package com.example.domain.model

enum class ReportCategory {
    HARMFUL_OR_DANGEROUS,
    SEXUAL_OR_INAPPROPRIATE,
    HATE_SPEECH,
    HARASSMENT_OR_BULLYING,
    VIOLENCE,
    MISINFORMATION,
    ILLEGAL_CONTENT,
    PRIVACY_VIOLATION,
    OTHER,
}

enum class ReportSubmissionStatus {
    SUBMITTED,
    FAILED,
    LOCAL_ONLY_NO_BACKEND,
}

data class ContentReport(
    val id: String,
    val messageId: String,
    val conversationId: String?,
    val reportedContent: String,
    val category: ReportCategory,
    val userExplanation: String?,
    val timestampMs: Long,
    val timestampIso: String,
    val appVersion: String,
    val providerId: String?,
    val providerName: String?,
    val modelId: String?,
    val submissionStatus: ReportSubmissionStatus,
    val endpointUsed: String? = null,
    val errorMessage: String? = null,
)

sealed interface ReportSubmissionResult {
    data class SubmittedSuccess(val report: ContentReport) : ReportSubmissionResult
    data class NoBackendConfigured(val savedReport: ContentReport, val sanitizedPayloadJson: String) : ReportSubmissionResult
    data class Failed(val savedReport: ContentReport, val errorMessage: String, val sanitizedPayloadJson: String) : ReportSubmissionResult
    data class DuplicateBlocked(val existingReport: ContentReport) : ReportSubmissionResult
}

data class LocalStorageSummary(
    val conversationCount: Int = 0,
    val messageCount: Int = 0,
    val projectCount: Int = 0,
    val attachmentFileCount: Int = 0,
    val attachmentBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val savedKeyCount: Int = 0,
    val savedReportCount: Int = 0,
)
