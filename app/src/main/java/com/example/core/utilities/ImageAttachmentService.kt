package com.example.core.utilities

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.domain.model.AttachmentType
import com.example.domain.model.MessageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

object ImageAttachmentService {

    const val MAX_RAW_IMAGE_BYTES = 18L * 1024 * 1024

    fun createCameraCaptureUri(context: Context): Uri {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "hba_cam_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun processImageUri(
        context: Context,
        uri: Uri,
        fileName: String,
        reportedSize: Long,
    ): Result<MessageAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            if (reportedSize > MAX_RAW_IMAGE_BYTES) {
                error("Image '$fileName' exceeds ${MAX_RAW_IMAGE_BYTES / (1024 * 1024)} MB limit.")
            }
            val resolver = context.contentResolver
            val bytes = resolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16_384)
                var total = 0L
                while (true) {
                    val read = stream.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RAW_IMAGE_BYTES) {
                        error("Image '$fileName' exceeds ${MAX_RAW_IMAGE_BYTES / (1024 * 1024)} MB limit.")
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: error("Unable to read selected image '$fileName'")

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                "Unsupported or corrupted image format for '$fileName'."
            }

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 1440, 1440)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: error("Failed to decode image '$fileName'.")

            val scaled = scaleDownIfNeeded(decoded, maxSide = 1440)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()

            val compressedBytes = out.toByteArray()
            val b64 = Base64.encodeToString(compressedBytes, Base64.NO_WRAP)

            MessageAttachment(
                id = UUID.randomUUID().toString(),
                name = fileName,
                mimeType = "image/jpeg",
                type = AttachmentType.IMAGE,
                base64Data = b64,
                localUri = uri.toString(),
                sizeBytes = compressedBytes.size.toLong(),
                formatLabel = "IMG",
            )
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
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
}
