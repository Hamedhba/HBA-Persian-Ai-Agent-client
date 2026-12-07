package com.example.core.utilities

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.domain.model.AttachmentType
import com.example.domain.model.MessageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.util.Locale
import java.util.UUID
import java.util.zip.InflaterInputStream
import java.util.zip.ZipInputStream

object FileExtractionService {

    const val MAX_DOCUMENT_BYTES = 20L * 1024 * 1024
    const val MAX_INLINE_PDF_BYTES = 4 * 1024 * 1024
    private const val MAX_EXTRACTED_CHARS = 65_000

    private val CODE_AND_TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "json", "xml", "yaml", "yml", "csv", "tsv", "log",
        "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx", "dart", "go", "rs",
        "c", "cpp", "cc", "h", "hpp", "cs", "swift", "rb", "php", "sh", "bash",
        "sql", "html", "htm", "css", "scss", "gradle", "properties", "toml", "ini", "conf", "env",
    )

    suspend fun extractDocumentUri(
        context: Context,
        uri: Uri,
        fileName: String,
        mimeType: String,
        reportedSize: Long,
    ): Result<MessageAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            if (reportedSize > MAX_DOCUMENT_BYTES) {
                error("File '$fileName' exceeds ${MAX_DOCUMENT_BYTES / (1024 * 1024)} MB limit.")
            }
            val resolver = context.contentResolver
            val bytes = resolver.openInputStream(uri)?.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16_384)
                var total = 0L
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_DOCUMENT_BYTES) {
                        error("File '$fileName' exceeds ${MAX_DOCUMENT_BYTES / (1024 * 1024)} MB limit.")
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: error("Unable to read selected file '$fileName'")

            extractFromBytes(
                fileName = fileName,
                mimeType = mimeType,
                bytes = bytes,
                localUri = uri.toString(),
            )
        }
    }

    fun extractFromBytes(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        localUri: String? = null,
    ): MessageAttachment {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val isPdf = mimeType.contains("pdf", ignoreCase = true) || ext == "pdf"
        val isDocx = mimeType.contains("wordprocessingml", ignoreCase = true) || ext == "docx"
        val isXlsx = mimeType.contains("spreadsheetml", ignoreCase = true) || ext == "xlsx"
        val isCsv = mimeType.contains("csv", ignoreCase = true) || ext == "csv" || ext == "tsv"

        return when {
            isPdf -> {
                val b64 = if (bytes.size <= MAX_INLINE_PDF_BYTES) {
                    Base64.encodeToString(bytes, Base64.NO_WRAP)
                } else null
                val extracted = extractPdfText(bytes)
                val warning = buildList {
                    if (b64 == null) {
                        add("PDF exceeds 4 MB inline binary threshold; using extracted text fallback only.")
                    }
                    if (extracted.isBlank()) {
                        add("PDF appears scanned or image-based; text-only models may not read its pages.")
                    }
                }.joinToString(" ").ifBlank { null }

                val finalText = extracted.ifBlank {
                    "[PDF file '$fileName' (${AttachmentManager.formatFileSize(bytes.size.toLong())}) attached. Sent natively where supported (e.g., Google Gemini, Anthropic Claude).]"
                }
                MessageAttachment(
                    id = UUID.randomUUID().toString(),
                    name = fileName,
                    mimeType = "application/pdf",
                    type = AttachmentType.DOCUMENT,
                    base64Data = b64,
                    extractedText = finalText.take(MAX_EXTRACTED_CHARS),
                    localUri = localUri,
                    sizeBytes = bytes.size.toLong(),
                    formatLabel = "PDF",
                    extractionWarning = warning,
                )
            }

            isDocx -> {
                val parsed = extractDocxText(bytes)
                val warning = if (parsed.isBlank()) "Unable to extract readable text from DOCX '$fileName'." else null
                MessageAttachment(
                    id = UUID.randomUUID().toString(),
                    name = fileName,
                    mimeType = mimeType.ifBlank { "application/vnd.openxmlformats-officedocument.wordprocessingml.document" },
                    type = AttachmentType.DOCUMENT,
                    extractedText = parsed.ifBlank { null }?.take(MAX_EXTRACTED_CHARS),
                    localUri = localUri,
                    sizeBytes = bytes.size.toLong(),
                    formatLabel = "DOCX",
                    extractionWarning = warning,
                )
            }

            isXlsx -> {
                val parsed = extractXlsxText(bytes)
                val warning = if (parsed.isBlank()) "Unable to extract cells from XLSX '$fileName'." else null
                MessageAttachment(
                    id = UUID.randomUUID().toString(),
                    name = fileName,
                    mimeType = mimeType.ifBlank { "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" },
                    type = AttachmentType.DOCUMENT,
                    extractedText = parsed.ifBlank { null }?.take(MAX_EXTRACTED_CHARS),
                    localUri = localUri,
                    sizeBytes = bytes.size.toLong(),
                    formatLabel = "XLSX",
                    extractionWarning = warning,
                )
            }

            isCsv -> {
                val text = decodeUtf8Safely(bytes)
                val lines = text.lines().filter { it.isNotBlank() }
                val summaryHeader = "[CSV '$fileName': ${lines.size} non-empty rows]\n"
                MessageAttachment(
                    id = UUID.randomUUID().toString(),
                    name = fileName,
                    mimeType = mimeType.ifBlank { "text/csv" },
                    type = AttachmentType.DOCUMENT,
                    extractedText = (summaryHeader + text).take(MAX_EXTRACTED_CHARS),
                    localUri = localUri,
                    sizeBytes = bytes.size.toLong(),
                    formatLabel = "CSV",
                )
            }

            isLikelyTextFile(mimeType, ext, bytes) -> {
                val text = decodeUtf8Safely(bytes).take(MAX_EXTRACTED_CHARS)
                val label = ext.uppercase(Locale.US).ifBlank { "TXT" }.take(6)
                MessageAttachment(
                    id = UUID.randomUUID().toString(),
                    name = fileName,
                    mimeType = mimeType.ifBlank { guessMimeFromName(fileName) },
                    type = AttachmentType.DOCUMENT,
                    extractedText = text,
                    localUri = localUri,
                    sizeBytes = bytes.size.toLong(),
                    formatLabel = label,
                )
            }

            else -> {
                val label = ext.uppercase(Locale.US).ifBlank { "BIN" }.take(6)
                MessageAttachment(
                    id = UUID.randomUUID().toString(),
                    name = fileName,
                    mimeType = mimeType.ifBlank { "application/octet-stream" },
                    type = AttachmentType.DOCUMENT,
                    extractedText = null,
                    localUri = localUri,
                    sizeBytes = bytes.size.toLong(),
                    formatLabel = label,
                    extractionWarning = "Unsupported binary format (.$ext) for text extraction; model will only receive file metadata unless supported natively.",
                )
            }
        }
    }

    fun extractDocxText(bytes: ByteArray): String {
        val sb = StringBuilder()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (name == "word/document.xml" || name.startsWith("word/header") || name.startsWith("word/footer")) {
                        val xml = readZipEntryText(zis)
                        sb.append(parseWordXmlText(xml)).append('\n')
                    }
                    entry = zis.nextEntry
                }
            }
        }
        return sb.toString().trim()
    }

    fun extractXlsxText(bytes: ByteArray): String {
        val sharedStrings = mutableListOf<String>()
        val sheets = linkedMapOf<String, String>()

        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    when {
                        name == "xl/sharedStrings.xml" -> {
                            val xml = readZipEntryText(zis)
                            sharedStrings.addAll(parseSharedStringsXml(xml))
                        }
                        name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml") -> {
                            sheets[name] = readZipEntryText(zis)
                        }
                    }
                    entry = zis.nextEntry
                }
            }
        }

        if (sheets.isEmpty()) return ""
        val out = StringBuilder()
        sheets.keys.sorted().forEach { sheetPath ->
            val sheetName = sheetPath.substringAfterLast('/').removeSuffix(".xml")
            out.append("=== $sheetName ===\n")
            out.append(parseWorksheetXml(sheets.getValue(sheetPath), sharedStrings))
            out.append('\n')
        }
        return out.toString().trim()
    }

    private fun parseWordXmlText(xml: String): String {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    when (tag) {
                        "t", "instrText" -> sb.append(parser.nextText())
                        "tab" -> sb.append('\t')
                        "br" -> sb.append('\n')
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    if (tag == "p") sb.append('\n')
                }
            }
            event = parser.next()
        }
        return sb.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun parseSharedStringsXml(xml: String): List<String> {
        val list = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }
        var currentItem = StringBuilder()
        var inSi = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    if (tag == "si") {
                        inSi = true
                        currentItem = StringBuilder()
                    } else if (inSi && tag == "t") {
                        currentItem.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    if (tag == "si" && inSi) {
                        list.add(currentItem.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetXml(xml: String, sharedStrings: List<String>): String {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }
        val out = StringBuilder()
        var currentRow = mutableListOf<String>()
        var currentCellType: String? = null
        var currentVal = ""
        var rowCount = 0

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && rowCount < 500) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    when (tag) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            currentCellType = parser.getAttributeValue(null, "t")
                            currentVal = ""
                        }
                        "v", "t" -> {
                            val text = parser.nextText()
                            currentVal = if (currentCellType == "s") {
                                val idx = text.toIntOrNull()
                                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else text
                            } else {
                                text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    when (tag) {
                        "c" -> currentRow.add(currentVal)
                        "row" -> {
                            if (currentRow.any { it.isNotBlank() }) {
                                out.append(currentRow.joinToString(" | ")).append('\n')
                                rowCount++
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return out.toString()
    }

    private fun readZipEntryText(zis: ZipInputStream): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val read = zis.read(buf)
            if (read <= 0) break
            if (out.size() + read > 2_000_000) break
            out.write(buf, 0, read)
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    private fun extractPdfText(bytes: ByteArray): String {
        val collected = StringBuilder()
        val raw = String(bytes, Charsets.ISO_8859_1)

        // Direct text literals
        extractPdfTextLiterals(raw, collected)

        // Also attempt FlateDecode compressed stream decompression
        if (collected.length < 4_000) {
            val streamRegex = Regex("stream\\r?\\n(.*?)\\r?\\nendstream", RegexOption.DOT_MATCHES_ALL)
            for (match in streamRegex.findAll(raw).take(25)) {
                val compressed = match.groupValues[1].toByteArray(Charsets.ISO_8859_1)
                val inflated = runCatching {
                    InflaterInputStream(ByteArrayInputStream(compressed)).use { inf ->
                        val out = ByteArrayOutputStream()
                        val b = ByteArray(4096)
                        while (out.size() < 100_000) {
                            val r = inf.read(b)
                            if (r <= 0) break
                            out.write(b, 0, r)
                        }
                        String(out.toByteArray(), Charsets.ISO_8859_1)
                    }
                }.getOrNull() ?: continue
                extractPdfTextLiterals(inflated, collected)
                if (collected.length >= 16_000) break
            }
        }
        return collected.toString().trim().take(16_000)
    }

    private fun extractPdfTextLiterals(source: String, dest: StringBuilder) {
        val matches = Regex("""\(([^()]{2,220})\)""").findAll(source)
        for (m in matches) {
            val seg = m.groupValues[1]
                .replace("\\n", "\n")
                .replace("\\r", " ")
                .replace("\\(", "(")
                .replace("\\)", ")")
            val printable = seg.count { !it.isISOControl() }
            if (printable > seg.length * 0.75) {
                if (dest.isNotEmpty()) dest.append(' ')
                dest.append(seg)
                if (dest.length >= 16_000) break
            }
        }
    }

    private fun isLikelyTextFile(mimeType: String, ext: String, bytes: ByteArray): Boolean {
        if (mimeType.startsWith("text/", ignoreCase = true) ||
            mimeType.contains("json", ignoreCase = true) ||
            mimeType.contains("xml", ignoreCase = true) ||
            mimeType.contains("javascript", ignoreCase = true) ||
            mimeType.contains("yaml", ignoreCase = true) ||
            ext in CODE_AND_TEXT_EXTENSIONS
        ) {
            return true
        }
        // Heuristic check on first 1024 bytes: reject if null bytes exist
        val sample = bytes.take(1024)
        return sample.isNotEmpty() && sample.none { it == 0.toByte() }
    }

    private fun decodeUtf8Safely(bytes: ByteArray): String {
        val slice = if (bytes.size > 160_000) bytes.copyOfRange(0, 160_000) else bytes
        return String(slice, Charsets.UTF_8)
    }

    fun guessMimeFromName(name: String): String = when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
        "pdf" -> "application/pdf"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "md", "markdown" -> "text/markdown"
        "csv" -> "text/csv"
        "html", "htm" -> "text/html"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        else -> "text/plain"
    }
}
