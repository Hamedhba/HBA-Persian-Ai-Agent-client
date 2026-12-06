package com.example.localization

import androidx.compose.ui.unit.LayoutDirection

enum class TextBlockDirection {
    LTR,
    RTL;

    fun toLayoutDirection(): LayoutDirection =
        if (this == RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
}

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String, val direction: TextBlockDirection) : MarkdownBlock
    data class Paragraph(val text: String, val direction: TextBlockDirection) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class BlockQuote(val text: String, val direction: TextBlockDirection) : MarkdownBlock
    data class BulletList(val items: List<ListItem>, val ordered: Boolean) : MarkdownBlock
    data class Table(val headers: List<TableCell>, val rows: List<List<TableCell>>) : MarkdownBlock
}

data class ListItem(val marker: String, val text: String, val direction: TextBlockDirection)
data class TableCell(val text: String, val direction: TextBlockDirection)

/**
 * Intelligent Bilingual (Persian/Arabic + English/Technical) Bidi & Markdown processor.
 * - Detects per-paragraph natural direction without blindly forcing entire messages to RTL or LTR.
 * - Preserves LTR direction for fenced code blocks, URLs, IP addresses, CLI commands, file paths,
 *   and inline Latin technical expressions inside Persian RTL prose via Unicode LRI/PDI isolates.
 */
object BidiTextProcessor {

    private const val LRI = '\u2066' // Left-to-Right Isolate
    private const val PDI = '\u2069' // Pop Directional Isolate

    private val technicalRunRegex = Regex(
        """(`[^`]+`|https?://[^\s\)\]]+|(?:\d{1,3}\.){3}\d{1,3}(?::\d+)?(?:/[^\s]*)?|(?:/[A-Za-z0-9._-]+)+/?|(?:--?[A-Za-z0-9][A-Za-z0-9_-]*)|(?:[A-Za-z][A-Za-z0-9._/+:-]*(?:\s+[A-Za-z0-9][A-Za-z0-9._/+:-]*)*))"""
    )

    private val inlineCodeStripRegex = Regex("""`[^`]*`""")
    private val urlStripRegex = Regex("""https?://\S+""")
    private val orderedItemRegex = Regex("""^(\d+)[.)]\s+(.*)$""")

    fun isRtlChar(c: Char): Boolean {
        val code = c.code
        return (code in 0x0600..0x06FF) ||
            (code in 0x0750..0x077F) ||
            (code in 0x08A0..0x08FF) ||
            (code in 0xFB50..0xFDFF) ||
            (code in 0xFE70..0xFEFF)
    }

    fun isAsciiLetter(c: Char): Boolean = (c in 'A'..'Z') || (c in 'a'..'z')

    /**
     * Detects dominant natural direction of a paragraph/heading/cell.
     * Strips URLs and inline code before counting strong characters so technical tokens
     * inside a Persian sentence do not flip the paragraph to LTR.
     */
    fun detectDirection(text: String): TextBlockDirection {
        val cleaned = text
            .replace(inlineCodeStripRegex, " ")
            .replace(urlStripRegex, " ")

        var rtlCount = 0
        var ltrCount = 0
        var firstStrong: TextBlockDirection? = null

        for (ch in cleaned) {
            if (isRtlChar(ch)) {
                rtlCount++
                if (firstStrong == null) firstStrong = TextBlockDirection.RTL
            } else if (isAsciiLetter(ch)) {
                ltrCount++
                if (firstStrong == null) firstStrong = TextBlockDirection.LTR
            }
        }

        if (rtlCount == 0 && ltrCount == 0) return TextBlockDirection.LTR
        if (rtlCount == 0) return TextBlockDirection.LTR
        if (ltrCount == 0) return TextBlockDirection.RTL

        // If the sentence opens in Persian/Arabic or has substantial Persian prose, treat paragraph as RTL
        if (firstStrong == TextBlockDirection.RTL) return TextBlockDirection.RTL
        return if (rtlCount >= ltrCount) TextBlockDirection.RTL else TextBlockDirection.LTR
    }

    /**
     * Wraps inline Latin/technical expressions, URLs, IP addresses, commands, file paths,
     * and versioned identifiers with Unicode LRI...PDI isolates when inside an RTL paragraph.
     * Example: "برای نصب Nginx روی Ubuntu 24.04 از دستور apt استفاده کن."
     */
    fun isolateTechnicalTokensForDirection(text: String, direction: TextBlockDirection): String {
        if (direction == TextBlockDirection.LTR || text.isEmpty()) return text

        return technicalRunRegex.replace(text) { match ->
            val value = match.value
            if (value.any { isAsciiLetter(it) } || value.contains('/') || value.contains('.')) {
                "$LRI$value$PDI"
            } else {
                value
            }
        }
    }

    fun parseMarkdown(markdown: String): List<MarkdownBlock> {
        if (markdown.isBlank()) return emptyList()
        val lines = markdown.replace("\r\n", "\n").split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // 1. Fenced code block (always LTR)
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++ // consume closing ```
                blocks.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
                continue
            }

            // 2. Markdown Heading
            val headingMatch = Regex("""^(#{1,6})\s+(.*)$""").matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length
                val headingText = headingMatch.groupValues[2].trim()
                blocks.add(MarkdownBlock.Heading(level, headingText, detectDirection(headingText)))
                i++
                continue
            }

            // 3. Markdown Table
            if (trimmed.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1])) {
                val headers = splitTableRow(trimmed).map { TableCell(it, detectDirection(it)) }
                i += 2
                val rows = mutableListOf<List<TableCell>>()
                while (i < lines.size && lines[i].trim().startsWith("|")) {
                    val rowCells = splitTableRow(lines[i].trim()).map { TableCell(it, detectDirection(it)) }
                    rows.add(rowCells)
                    i++
                }
                blocks.add(MarkdownBlock.Table(headers, rows))
                continue
            }

            // 4. Blockquote
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
                    i++
                }
                val combined = quoteLines.joinToString("\n")
                blocks.add(MarkdownBlock.BlockQuote(combined, detectDirection(combined)))
                continue
            }

            // 5. Unordered List
            if (isBulletLine(trimmed)) {
                val items = mutableListOf<ListItem>()
                while (i < lines.size && isBulletLine(lines[i].trim())) {
                    val itemText = lines[i].trim().drop(2).trim()
                    items.add(ListItem("•", itemText, detectDirection(itemText)))
                    i++
                }
                blocks.add(MarkdownBlock.BulletList(items, ordered = false))
                continue
            }

            // 6. Ordered List
            val orderedMatch = orderedItemRegex.matchEntire(trimmed)
            if (orderedMatch != null) {
                val items = mutableListOf<ListItem>()
                while (i < lines.size) {
                    val m = orderedItemRegex.matchEntire(lines[i].trim()) ?: break
                    val marker = "${m.groupValues[1]}."
                    val itemText = m.groupValues[2].trim()
                    items.add(ListItem(marker, itemText, detectDirection(itemText)))
                    i++
                }
                blocks.add(MarkdownBlock.BulletList(items, ordered = true))
                continue
            }

            // 7. Paragraph (preserve line breaks within paragraph until blank line or block starter)
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i]
                val curTrim = cur.trim()
                if (curTrim.isEmpty() ||
                    curTrim.startsWith("```") ||
                    curTrim.startsWith("#") ||
                    curTrim.startsWith(">") ||
                    isBulletLine(curTrim) ||
                    orderedItemRegex.matches(curTrim) ||
                    (curTrim.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1]))
                ) {
                    break
                }
                paraLines.add(curTrim)
                i++
            }
            val paraText = paraLines.joinToString("\n")
            blocks.add(MarkdownBlock.Paragraph(paraText, detectDirection(paraText)))
        }

        return blocks
    }

    private fun isBulletLine(trimmed: String): Boolean =
        trimmed.startsWith("- ") || trimmed.startsWith("* ")

    private fun isTableSeparator(line: String): Boolean {
        val trimmed = line.trim()
        if (!trimmed.contains("|") || !trimmed.contains("-")) return false
        val cleaned = trimmed.replace("|", "").replace("-", "").replace(":", "").trim()
        return cleaned.isEmpty()
    }

    private fun splitTableRow(line: String): List<String> =
        line.trim()
            .removePrefix("|")
            .removeSuffix("|")
            .split("|")
            .map { it.trim() }
}
