package com.example.core.utilities

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.domain.model.AttachmentType
import com.example.domain.model.MessageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

object AttachmentExtractor {

    suspend fun fromImageUri(context: Context, uri: Uri): Result<MessageAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val name = queryFileName(context, uri) ?: "image.jpg"
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Unable to read selected image")

                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: error("Unsupported image format")
                val scaled = scaleDownIfNeeded(bitmap, maxSide = 1280)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
                if (scaled !== bitmap) scaled.recycle()
                bitmap.recycle()

                val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                MessageAttachment(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    mimeType = "image/jpeg",
                    type = AttachmentType.IMAGE,
                    base64Data = b64,
                    localUri = uri.toString(),
                )
            }
        }

    suspend fun fromDocumentUri(context: Context, uri: Uri): Result<MessageAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val name = queryFileName(context, uri) ?: "document.txt"
                val mime = resolver.getType(uri) ?: guessMimeFromName(name)
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Unable to read selected file")

                val isPdf = mime.contains("pdf", ignoreCase = true) || name.endsWith(".pdf", ignoreCase = true)
                val b64 = if (bytes.size <= 2_500_000) Base64.encodeToString(bytes, Base64.NO_WRAP) else null
                val extractedText = if (isPdf) {
                    extractBasicPdfText(bytes).ifBlank {
                        "[PDF file '$name' (${bytes.size / 1024} KB) attached. Direct PDF binary is sent to providers that support inline PDF (such as Google Gemini).]"
                    }
                } else {
                    String(bytes.take(80_000).toByteArray(), Charsets.UTF_8)
                }

                MessageAttachment(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    mimeType = mime,
                    type = AttachmentType.DOCUMENT,
                    base64Data = if (isPdf) b64 else null,
                    extractedText = extractedText,
                    localUri = uri.toString(),
                )
            }
        }

    private fun scaleDownIfNeeded(src: Bitmap, maxSide: Int): Bitmap {
        val maxDim = maxOf(src.width, src.height)
        if (maxDim <= maxSide) return src
        val ratio = maxSide.toFloat() / maxDim.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).toInt().coerceAtLeast(1),
            (src.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    private fun queryFileName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment
    }

    private fun guessMimeFromName(name: String): String = when {
        name.endsWith(".pdf", true) -> "application/pdf"
        name.endsWith(".json", true) -> "application/json"
        name.endsWith(".md", true) -> "text/markdown"
        name.endsWith(".csv", true) -> "text/csv"
        else -> "text/plain"
    }

    private fun extractBasicPdfText(bytes: ByteArray): String {
        val raw = String(bytes, Charsets.ISO_8859_1)
        val matches = Regex("""\(([^()]{2,200})\)""").findAll(raw)
        val collected = matches
            .map { it.groupValues[1].replace("\\n", "\n").replace("\\(", "(").replace("\\)", ")") }
            .filter { segment -> segment.count { it.isLetterOrDigit() || it == ' ' } > segment.length * 0.6 }
            .take(250)
            .joinToString(" ")
        return collected.take(8_000)
    }
}
