package com.example.core.utilities

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.model.MessageAttachment
import java.util.Locale

object AttachmentManager {

    const val MAX_ATTACHMENTS_PER_MESSAGE = 8

    fun createCameraUri(context: Context): Uri = ImageAttachmentService.createCameraCaptureUri(context)

    suspend fun attachUri(context: Context, uri: Uri): Result<MessageAttachment> {
        val resolver = context.contentResolver
        val (name, size) = queryNameAndSize(context, uri)
        val finalName = name ?: uri.lastPathSegment ?: "attachment"
        val mime = resolver.getType(uri) ?: FileExtractionService.guessMimeFromName(finalName)
        val isImage = mime.startsWith("image/", ignoreCase = true) ||
            finalName.substringAfterLast('.', "").lowercase(Locale.US) in setOf("jpg", "jpeg", "png", "webp", "gif", "heic")

        return if (isImage) {
            ImageAttachmentService.processImageUri(context, uri, finalName, size)
        } else {
            FileExtractionService.extractDocumentUri(context, uri, finalName, mime, size)
        }
    }

    suspend fun attachMultipleUris(
        context: Context,
        uris: List<Uri>,
        currentCount: Int,
    ): Pair<List<MessageAttachment>, List<String>> {
        val added = mutableListOf<MessageAttachment>()
        val errors = mutableListOf<String>()
        var remaining = (MAX_ATTACHMENTS_PER_MESSAGE - currentCount).coerceAtLeast(0)

        for (uri in uris) {
            if (remaining <= 0) {
                errors.add("Maximum $MAX_ATTACHMENTS_PER_MESSAGE attachments allowed per message.")
                break
            }
            attachUri(context, uri)
                .onSuccess {
                    added.add(it)
                    remaining--
                }
                .onFailure { err ->
                    errors.add(err.message ?: "Failed to attach file")
                }
        }
        return added to errors
    }

    private fun queryNameAndSize(context: Context, uri: Uri): Pair<String?, Long> {
        var displayName: String? = null
        var size = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return displayName to size
    }

    fun formatFileSize(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
