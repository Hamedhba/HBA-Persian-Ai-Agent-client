package com.example

import com.example.localization.AppLanguage
import com.example.localization.BidiTextProcessor
import com.example.localization.MarkdownBlock
import com.example.localization.TextBlockDirection
import com.example.localization.stringsForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BidiAndLocalizationTest {

    @Test
    fun `detects RTL for mixed Persian and English technical sentence`() {
        val sample = "برای نصب Nginx روی Ubuntu 24.04 از دستور apt استفاده کن."
        val direction = BidiTextProcessor.detectDirection(sample)
        assertEquals(TextBlockDirection.RTL, direction)

        val isolated = BidiTextProcessor.isolateTechnicalTokensForDirection(sample, direction)
        assertTrue(isolated.contains("\u2066Nginx\u2069"))
        assertTrue(isolated.contains("\u2066Ubuntu 24.04\u2069"))
        assertTrue(isolated.contains("\u2066apt\u2069"))
    }

    @Test
    fun `detects LTR for pure English or URLs`() {
        val sample = "Install Nginx on Ubuntu 24.04 using https://nginx.org"
        assertEquals(TextBlockDirection.LTR, BidiTextProcessor.detectDirection(sample))
    }

    @Test
    fun `parses fenced code block as CodeBlock and mixed table cells per direction`() {
        val md = """
            # راهنمای Nginx

            برای نصب Nginx روی Ubuntu 24.04 از دستور `apt` استفاده کن.

            ```bash
            sudo apt update && sudo apt install -y nginx
            ```

            | ابزار | Description |
            | --- | --- |
            | تنظیمات | Server Config |
        """.trimIndent()

        val blocks = BidiTextProcessor.parseMarkdown(md)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(TextBlockDirection.RTL, (blocks[0] as MarkdownBlock.Heading).direction)

        assertTrue(blocks[1] is MarkdownBlock.Paragraph)
        assertEquals(TextBlockDirection.RTL, (blocks[1] as MarkdownBlock.Paragraph).direction)

        assertTrue(blocks[2] is MarkdownBlock.CodeBlock)
        assertEquals("bash", (blocks[2] as MarkdownBlock.CodeBlock).language)

        assertTrue(blocks[3] is MarkdownBlock.Table)
        val table = blocks[3] as MarkdownBlock.Table
        assertEquals(TextBlockDirection.RTL, table.headers[0].direction)
        assertEquals(TextBlockDirection.LTR, table.headers[1].direction)
        assertEquals(TextBlockDirection.RTL, table.rows[0][0].direction)
        assertEquals(TextBlockDirection.LTR, table.rows[0][1].direction)
    }

    @Test
    fun `localization bundles provide distinct English and Persian strings`() {
        val en = stringsForLanguage(AppLanguage.ENGLISH)
        val fa = stringsForLanguage(AppLanguage.PERSIAN)
        assertEquals("HBA Persian AI Chat", en.appName)
        assertEquals("چت هوش مصنوعی فارسی HBA", fa.appName)
        assertTrue(en.newChat != fa.newChat)
        assertTrue(en.settingsTitle != fa.settingsTitle)
    }
}
