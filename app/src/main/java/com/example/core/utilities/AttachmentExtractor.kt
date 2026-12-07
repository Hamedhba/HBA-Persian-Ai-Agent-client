package com.example.core.utilities

import android.content.Context
import android.net.Uri
import com.example.domain.model.MessageAttachment

/**
 * Backward-compatible facade delegating to AttachmentManager / ImageAttachmentService / FileExtractionService.
 */
object AttachmentExtractor {
    suspend fun fromImageUri(context: Context, uri: Uri): Result<MessageAttachment> =
        AttachmentManager.attachUri(context, uri)

    suspend fun fromDocumentUri(context: Context, uri: Uri): Result<MessageAttachment> =
        AttachmentManager.attachUri(context, uri)
}
