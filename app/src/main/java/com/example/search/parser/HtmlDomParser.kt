package com.example.search.parser

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Pure-Kotlin lightweight HTML DOM + CSS selector engine (zero third-party dependency).
 * Supports tags, #id, .class, [attr], [attr=val], [attr*=val], [attr^=val], [attr$=val],
 * descendant/child combinators, comma-separated selectors, and @attribute extraction.
 */
data class HtmlNode(
    val tag: String,
    val attributes: Map<String, String> = emptyMap(),
    val children: MutableList<HtmlNode> = mutableListOf(),
    val textSegments: MutableList<String> = mutableListOf(),
) {
    fun attr(name: String): String =
        attributes[name.lowercase(Locale.US)] ?: ""

    fun ownText(): String =
        decodeHtmlEntities(textSegments.joinToString(" ")).replace(Regex("\\s+"), " ").trim()

    fun text(): String {
        val sb = StringBuilder()
        collectText(this, sb)
        return decodeHtmlEntities(sb.toString()).replace(Regex("\\s+"), " ").trim()
    }

    private fun collectText(node: HtmlNode, sb: StringBuilder) {
        if (node.tag in skippedTextTags) return
        if (node.textSegments.isNotEmpty()) {
            node.textSegments.forEach {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(it)
            }
        }
        for (child in node.children) {
            collectText(child, sb)
        }
    }

    fun select(cssSelector: String): List<HtmlNode> = HtmlDomParser.select(this, cssSelector)

    fun selectFirst(cssSelector: String): HtmlNode? = select(cssSelector).firstOrNull()

    companion object {
        private val skippedTextTags = setOf("script", "style", "noscript", "template")
    }
}

object HtmlDomParser {
    private val voidTags = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr",
    )
    private val rawTextTags = setOf("script", "style", "noscript")

    fun parse(html: String): HtmlNode {
        val root = HtmlNode("#root")
        val stack = ArrayDeque<HtmlNode>().apply { addLast(root) }
        var pos = 0
        val len = html.length

        while (pos < len) {
            val lt = html.indexOf('<', pos)
            if (lt < 0) {
                val tail = html.substring(pos)
                if (tail.isNotBlank()) stack.last().textSegments.add(tail)
                break
            }
            if (lt > pos) {
                val text = html.substring(pos, lt)
                if (text.isNotBlank()) stack.last().textSegments.add(text)
            }
            // HTML comment
            if (html.startsWith("<!--", lt)) {
                val endComment = html.indexOf("-->", lt + 4)
                pos = if (endComment < 0) len else endComment + 3
                continue
            }
            // DOCTYPE or processing instruction
            if (html.startsWith("<!", lt) || html.startsWith("<?", lt)) {
                val gt = html.indexOf('>', lt + 2)
                pos = if (gt < 0) len else gt + 1
                continue
            }
            val gt = findTagEnd(html, lt + 1)
            if (gt < 0) break

            val rawInside = html.substring(lt + 1, gt).trim()
            pos = gt + 1
            if (rawInside.isEmpty()) continue

            if (rawInside.startsWith("/")) {
                val closeTag = rawInside.substring(1).trim().lowercase(Locale.US)
                // Pop until matching tag (except root)
                val matchIdx = stack.indexOfLast { it.tag == closeTag }
                if (matchIdx > 0) {
                    while (stack.size > matchIdx) {
                        stack.removeLast()
                    }
                }
            } else {
                val selfClosing = rawInside.endsWith("/")
                val tagContent = if (selfClosing) rawInside.dropLast(1).trim() else rawInside
                val (tagName, attrs) = parseTagNameAndAttrs(tagContent)
                if (tagName.isNotEmpty()) {
                    val elem = HtmlNode(tag = tagName, attributes = attrs)
                    stack.last().children.add(elem)
                    if (tagName in rawTextTags && !selfClosing) {
                        val closeIdx = html.indexOf("</$tagName", pos, ignoreCase = true)
                        if (closeIdx >= 0) {
                            val closeGt = html.indexOf('>', closeIdx)
                            pos = if (closeGt >= 0) closeGt + 1 else len
                        } else {
                            pos = len
                        }
                    } else if (!selfClosing && tagName !in voidTags) {
                        stack.addLast(elem)
                    }
                }
            }
        }
        return root
    }

    fun select(root: HtmlNode, selector: String): List<HtmlNode> {
        val alternatives = selector.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (alternatives.isEmpty()) return emptyList()
        val results = LinkedHashSet<HtmlNode>()
        for (alt in alternatives) {
            val steps = tokenizeSelectorChain(alt)
            if (steps.isEmpty()) continue
            var currentNodes = collectAllDescendants(root)
            for ((idx, step) in steps.withIndex()) {
                currentNodes = if (idx == 0) {
                    currentNodes.filter { matchesCompound(it, step.compound) }
                } else if (step.directChild) {
                    currentNodes.flatMap { parent -> parent.children.filter { matchesCompound(it, step.compound) } }
                } else {
                    currentNodes.flatMap { ancestor ->
                        collectAllDescendants(ancestor, includeSelf = false).filter { matchesCompound(it, step.compound) }
                    }
                }
            }
            results.addAll(currentNodes)
        }
        return results.toList()
    }

    /**
     * Extracts text or attribute value using selector expressions like:
     * - "a.result__a" -> element text
     * - "a.result__a@href" -> href attribute
     * - "@href" -> attribute on current node itself
     * - "self" or "." -> text on current node itself
     */
    fun extractValue(node: HtmlNode, expr: String): String {
        val trimmed = expr.trim()
        if (trimmed.isEmpty() || trimmed == "." || trimmed.equals("self", ignoreCase = true)) {
            return node.text()
        }
        if (trimmed.startsWith("@")) {
            return decodeHtmlEntities(node.attr(trimmed.substring(1))).trim()
        }
        val atIdx = trimmed.lastIndexOf('@')
        val selectorPart = if (atIdx > 0) trimmed.substring(0, atIdx).trim() else trimmed
        val attrPart = if (atIdx > 0) trimmed.substring(atIdx + 1).trim() else null

        val target = if (selectorPart.isEmpty()) node else node.selectFirst(selectorPart) ?: return ""
        return if (!attrPart.isNullOrBlank()) {
            decodeHtmlEntities(target.attr(attrPart)).trim()
        } else {
            target.text()
        }
    }

    private data class SelectorStep(val directChild: Boolean, val compound: String)

    private fun tokenizeSelectorChain(expr: String): List<SelectorStep> {
        val tokens = mutableListOf<String>()
        val sb = StringBuilder()
        var inBracket = false
        for (ch in expr.trim()) {
            when {
                ch == '[' -> {
                    inBracket = true
                    sb.append(ch)
                }
                ch == ']' -> {
                    inBracket = false
                    sb.append(ch)
                }
                !inBracket && ch == '>' -> {
                    if (sb.isNotEmpty()) {
                        tokens.add(sb.toString())
                        sb.clear()
                    }
                    tokens.add(">")
                }
                !inBracket && ch.isWhitespace() -> {
                    if (sb.isNotEmpty()) {
                        tokens.add(sb.toString())
                        sb.clear()
                    }
                }
                else -> sb.append(ch)
            }
        }
        if (sb.isNotEmpty()) tokens.add(sb.toString())

        val steps = mutableListOf<SelectorStep>()
        var nextDirect = false
        for (tok in tokens) {
            if (tok == ">") {
                nextDirect = true
            } else {
                steps.add(SelectorStep(directChild = nextDirect, compound = tok))
                nextDirect = false
            }
        }
        return steps
    }

    private fun collectAllDescendants(node: HtmlNode, includeSelf: Boolean = false): List<HtmlNode> {
        val out = mutableListOf<HtmlNode>()
        if (includeSelf && node.tag != "#root") out.add(node)
        fun dfs(n: HtmlNode) {
            for (c in n.children) {
                out.add(c)
                dfs(c)
            }
        }
        dfs(node)
        return out
    }

    private fun matchesCompound(node: HtmlNode, compound: String): Boolean {
        if (node.tag == "#root") return false
        var remaining = compound.trim()
        if (remaining.isEmpty()) return false

        // Parse optional attribute selectors [attr], [attr=val], [attr*=val], etc.
        val attrConditions = mutableListOf<String>()
        while (true) {
            val open = remaining.indexOf('[')
            val close = if (open >= 0) remaining.indexOf(']', open) else -1
            if (open >= 0 && close > open) {
                attrConditions.add(remaining.substring(open + 1, close))
                remaining = remaining.removeRange(open, close + 1)
            } else {
                break
            }
        }

        // Parse tag, #id, .class parts
        var requiredTag: String? = null
        val requiredIds = mutableListOf<String>()
        val requiredClasses = mutableListOf<String>()

        val parts = Regex("""([#.]?[A-Za-z0-9_*\-]+)""").findAll(remaining).map { it.value }.toList()
        if (parts.isEmpty() && attrConditions.isEmpty()) return false
        for (p in parts) {
            when {
                p == "*" -> {}
                p.startsWith("#") -> requiredIds.add(p.substring(1))
                p.startsWith(".") -> requiredClasses.add(p.substring(1))
                else -> requiredTag = p.lowercase(Locale.US)
            }
        }

        if (requiredTag != null && node.tag != requiredTag) return false
        if (requiredIds.isNotEmpty() && requiredIds.any { node.attr("id") != it }) return false
        if (requiredClasses.isNotEmpty()) {
            val classes = node.attr("class").split(Regex("\\s+")).filter { it.isNotBlank() }.toSet()
            if (requiredClasses.any { it !in classes }) return false
        }

        for (cond in attrConditions) {
            if (!matchesAttributeCondition(node, cond)) return false
        }
        return true
    }

    private fun matchesAttributeCondition(node: HtmlNode, cond: String): Boolean {
        val operators = listOf("*=", "^=", "$=", "=")
        for (op in operators) {
            val idx = cond.indexOf(op)
            if (idx > 0) {
                val attrName = cond.substring(0, idx).trim().lowercase(Locale.US)
                val expected = cond.substring(idx + op.length).trim().trim('"', '\'')
                val actual = node.attr(attrName)
                return when (op) {
                    "=" -> actual == expected
                    "*=" -> actual.contains(expected, ignoreCase = true)
                    "^=" -> actual.startsWith(expected, ignoreCase = true)
                    "$=" -> actual.endsWith(expected, ignoreCase = true)
                    else -> false
                }
            }
        }
        return node.attributes.containsKey(cond.trim().lowercase(Locale.US))
    }

    private fun findTagEnd(html: String, start: Int): Int {
        var quote: Char? = null
        for (i in start until html.length) {
            val c = html[i]
            if (quote != null) {
                if (c == quote) quote = null
            } else {
                when (c) {
                    '"', '\'' -> quote = c
                    '>' -> return i
                }
            }
        }
        return -1
    }

    private fun parseTagNameAndAttrs(raw: String): Pair<String, Map<String, String>> {
        var i = 0
        val len = raw.length
        while (i < len && !raw[i].isWhitespace()) i++
        val tagName = raw.substring(0, i).lowercase(Locale.US)
        val attrs = linkedMapOf<String, String>()
        while (i < len) {
            while (i < len && raw[i].isWhitespace()) i++
            if (i >= len) break
            val nameStart = i
            while (i < len && !raw[i].isWhitespace() && raw[i] != '=') i++
            val attrName = raw.substring(nameStart, i).lowercase(Locale.US)
            while (i < len && raw[i].isWhitespace()) i++
            var attrVal = ""
            if (i < len && raw[i] == '=') {
                i++
                while (i < len && raw[i].isWhitespace()) i++
                if (i < len && (raw[i] == '"' || raw[i] == '\'')) {
                    val q = raw[i++]
                    val valStart = i
                    while (i < len && raw[i] != q) i++
                    attrVal = raw.substring(valStart, i)
                    if (i < len) i++
                } else {
                    val valStart = i
                    while (i < len && !raw[i].isWhitespace()) i++
                    attrVal = raw.substring(valStart, i)
                }
            }
            if (attrName.isNotEmpty()) {
                attrs[attrName] = attrVal
            }
        }
        return tagName to attrs
    }
}

fun decodeHtmlEntities(input: String): String {
    if (!input.contains('&')) return input
    var out = input
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&ndash;", "-")
        .replace("&mdash;", "—")
        .replace("&hellip;", "...")
        .replace("&laquo;", "«")
        .replace("&raquo;", "»")

    out = Regex("""&#(\d+);""").replace(out) { m ->
        val code = m.groupValues[1].toIntOrNull()
        if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
    }
    out = Regex("""&#x([0-9A-Fa-f]+);""").replace(out) { m ->
        val code = m.groupValues[1].toIntOrNull(16)
        if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
    }
    return out
}

object JsonPathExtractor {
    fun resolveValue(root: Any?, path: String): Any? {
        val clean = path.trim()
        if (clean.isEmpty() || clean == "." || clean == "$") return root
        val segments = clean.removePrefix("$.").removePrefix("$").split('.').filter { it.isNotBlank() }
        var current: Any? = root
        for (seg in segments) {
            if (current == null || current == JSONObject.NULL) return null
            val bracketIdx = seg.indexOf('[')
            if (bracketIdx >= 0 && seg.endsWith(']')) {
                val field = seg.substring(0, bracketIdx)
                val index = seg.substring(bracketIdx + 1, seg.length - 1).toIntOrNull()
                if (field.isNotEmpty() && current is JSONObject) {
                    current = current.opt(field)
                }
                current = if (index != null && current is JSONArray && index in 0 until current.length()) {
                    current.opt(index)
                } else {
                    null
                }
            } else {
                current = when (current) {
                    is JSONObject -> current.opt(seg)
                    is JSONArray -> seg.toIntOrNull()?.let { idx ->
                        if (idx in 0 until current.length()) current.opt(idx) else null
                    }
                    else -> null
                }
            }
        }
        return if (current == JSONObject.NULL) null else current
    }

    fun resolveArray(root: JSONObject, path: String): JSONArray? {
        val resolved = resolveValue(root, path)
        return when (resolved) {
            is JSONArray -> resolved
            is JSONObject -> JSONArray().put(resolved)
            else -> null
        }
    }

    fun resolveString(obj: JSONObject, path: String): String {
        val v = resolveValue(obj, path) ?: return ""
        return when (v) {
            is String -> v.trim()
            is JSONArray -> (0 until v.length()).mapNotNull { v.optString(it).takeIf { s -> s.isNotBlank() } }.joinToString(" ").trim()
            else -> v.toString().trim()
        }
    }
}
