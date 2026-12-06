package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.localization.BidiTextProcessor
import com.example.localization.LocalAppStrings
import com.example.localization.MarkdownBlock
import com.example.localization.TextBlockDirection
import com.example.ui.theme.CodeBlockBackground
import com.example.ui.theme.CodeBlockBorder
import com.example.ui.theme.CodeBlockHeaderBackground
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun BidiMarkdownView(
    content: String,
    markdownEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!markdownEnabled) {
        val dir = remember(content) { BidiTextProcessor.detectDirection(content) }
        val isolated = remember(content, dir) { BidiTextProcessor.isolateTechnicalTokensForDirection(content, dir) }
        CompositionLocalProvider(LocalLayoutDirection provides dir.toLayoutDirection()) {
            Text(
                text = isolated,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = modifier.fillMaxWidth(),
            )
        }
        return
    }

    val blocks = remember(content) { BidiTextProcessor.parseMarkdown(content) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> HeadingBlockView(block)
                is MarkdownBlock.Paragraph -> ParagraphBlockView(block)
                is MarkdownBlock.CodeBlock -> CodeBlockView(block)
                is MarkdownBlock.BlockQuote -> BlockQuoteView(block)
                is MarkdownBlock.BulletList -> ListBlockView(block)
                is MarkdownBlock.Table -> TableBlockView(block)
            }
        }
    }
}

@Composable
private fun HeadingBlockView(block: MarkdownBlock.Heading) {
    val style = when (block.level) {
        1 -> MaterialTheme.typography.headlineSmall
        2 -> MaterialTheme.typography.titleLarge
        else -> MaterialTheme.typography.titleMedium
    }
    CompositionLocalProvider(LocalLayoutDirection provides block.direction.toLayoutDirection()) {
        RichInlineText(
            rawText = block.text,
            direction = block.direction,
            baseStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        )
    }
}

@Composable
private fun ParagraphBlockView(block: MarkdownBlock.Paragraph) {
    CompositionLocalProvider(LocalLayoutDirection provides block.direction.toLayoutDirection()) {
        RichInlineText(
            rawText = block.text,
            direction = block.direction,
            baseStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        )
    }
}

@Composable
private fun BlockQuoteView(block: MarkdownBlock.BlockQuote) {
    CompositionLocalProvider(LocalLayoutDirection provides block.direction.toLayoutDirection()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(22.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
            RichInlineText(
                rawText = block.text,
                direction = block.direction,
                baseStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontStyle = FontStyle.Italic,
                ),
            )
        }
    }
}

@Composable
private fun ListBlockView(block: MarkdownBlock.BulletList) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        block.items.forEach { item ->
            CompositionLocalProvider(LocalLayoutDirection provides item.direction.toLayoutDirection()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = item.marker,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        ),
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    RichInlineText(
                        rawText = item.text,
                        direction = item.direction,
                        baseStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CodeBlockView(block: MarkdownBlock.CodeBlock) {
    val strings = LocalAppStrings.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    // Code blocks are ALWAYS strictly LTR regardless of UI language
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CodeBlockBackground)
                .border(1.dp, CodeBlockBorder, RoundedCornerShape(14.dp)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CodeBlockHeaderBackground)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = block.language.ifBlank { "code" }.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        color = Color(0xFFE5BF4F),
                    ),
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(block.code))
                        copied = true
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = strings.copyCode,
                        tint = if (copied) Color(0xFF6EE7B7) else Color(0xFFD1D5DB),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                Text(
                    text = highlightCode(block.code),
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = Color(0xFFF3F4F6),
                    ),
                )
            }
        }
    }
}

@Composable
private fun TableBlockView(block: MarkdownBlock.Table) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
    ) {
        Row(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                .padding(vertical = 8.dp, horizontal = 10.dp),
        ) {
            block.headers.forEach { cell ->
                CompositionLocalProvider(LocalLayoutDirection provides cell.direction.toLayoutDirection()) {
                    Text(
                        text = BidiTextProcessor.isolateTechnicalTokensForDirection(cell.text, cell.direction),
                        style = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier
                            .width(140.dp)
                            .padding(horizontal = 6.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        block.rows.forEachIndexed { idx, row ->
            Row(
                modifier = Modifier
                    .background(
                        if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.surface
                    )
                    .padding(vertical = 8.dp, horizontal = 10.dp),
            ) {
                val padded = List(maxOf(block.headers.size, row.size)) { col ->
                    row.getOrNull(col)
                }
                padded.forEach { cell ->
                    val dir = cell?.direction ?: TextBlockDirection.LTR
                    val txt = cell?.text.orEmpty()
                    CompositionLocalProvider(LocalLayoutDirection provides dir.toLayoutDirection()) {
                        Text(
                            text = BidiTextProcessor.isolateTechnicalTokensForDirection(txt, dir),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier
                                .width(140.dp)
                                .padding(horizontal = 6.dp),
                        )
                    }
                }
            }
            if (idx < block.rows.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun RichInlineText(
    rawText: String,
    direction: TextBlockDirection,
    baseStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val codeFg = MaterialTheme.colorScheme.onSurface

    val annotated = remember(rawText, direction, primaryColor, codeBg, codeFg) {
        buildInlineAnnotatedString(rawText, direction, primaryColor, codeBg, codeFg)
    }

    ClickableText(
        text = annotated,
        style = baseStyle,
        modifier = modifier.fillMaxWidth(),
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()?.let { ann ->
                    runCatching { uriHandler.openUri(ann.item) }
                }
        },
    )
}

private val inlineTokenRegex = Regex(
    """(`[^`]+`|\*\*[^*]+\*\*|\*[^*]+\*|\[([^\]]+)\]\((https?://[^)\s]+)\)|https?://[^\s\)\]]+)"""
)

private fun buildInlineAnnotatedString(
    rawText: String,
    direction: TextBlockDirection,
    linkColor: Color,
    codeBg: Color,
    codeFg: Color,
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in inlineTokenRegex.findAll(rawText)) {
        if (match.range.first > cursor) {
            val plain = rawText.substring(cursor, match.range.first)
            append(BidiTextProcessor.isolateTechnicalTokensForDirection(plain, direction))
        }
        val token = match.value
        when {
            token.startsWith("`") && token.endsWith("`") && token.length >= 2 -> {
                val code = token.substring(1, token.length - 1)
                withStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.5.sp,
                        background = codeBg,
                        color = codeFg,
                    )
                ) {
                    append("\u2066$code\u2069")
                }
            }
            token.startsWith("**") && token.endsWith("**") && token.length >= 4 -> {
                val inner = token.substring(2, token.length - 2)
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(BidiTextProcessor.isolateTechnicalTokensForDirection(inner, direction))
                }
            }
            token.startsWith("*") && token.endsWith("*") && token.length >= 2 -> {
                val inner = token.substring(1, token.length - 1)
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(BidiTextProcessor.isolateTechnicalTokensForDirection(inner, direction))
                }
            }
            token.startsWith("[") && match.groups[2] != null && match.groups[3] != null -> {
                val label = match.groups[2]!!.value
                val url = match.groups[3]!!.value
                pushStringAnnotation(tag = "URL", annotation = url)
                withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Medium)) {
                    append(BidiTextProcessor.isolateTechnicalTokensForDirection(label, direction))
                }
                pop()
            }
            token.startsWith("http://") || token.startsWith("https://") -> {
                pushStringAnnotation(tag = "URL", annotation = token)
                withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                    append("\u2066$token\u2069")
                }
                pop()
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < rawText.length) {
        val tail = rawText.substring(cursor)
        append(BidiTextProcessor.isolateTechnicalTokensForDirection(tail, direction))
    }
}

private val codeHighlightRegex = Regex(
    """(//[^\n]*|#[^\n]*|"[^"\n]*"|'[^'\n]*'|\b(?:fun|val|var|class|interface|object|return|if|else|when|for|while|import|package|def|async|await|const|let|function|from|export|true|false|null|None|sudo|apt|install|docker|curl)\b|\b\d+(?:\.\d+)?\b)"""
)

private fun highlightCode(code: String): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (m in codeHighlightRegex.findAll(code)) {
        if (m.range.first > cursor) {
            append(code.substring(cursor, m.range.first))
        }
        val tok = m.value
        val color = when {
            tok.startsWith("//") || tok.startsWith("#") -> Color(0xFF6B7280)
            tok.startsWith("\"") || tok.startsWith("'") -> Color(0xFF86EFAC)
            tok.first().isDigit() -> Color(0xFFFCA5A5)
            else -> Color(0xFFF3CF6A) // Brand gold keywords
        }
        withStyle(SpanStyle(color = color)) {
            append(tok)
        }
        cursor = m.range.last + 1
    }
    if (cursor < code.length) append(code.substring(cursor))
}
