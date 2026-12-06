package com.example.agent.tools

import com.example.core.security.UrlValidator
import com.example.domain.model.AgentToolDefinition
import com.example.domain.model.MessageAttachment
import com.example.providers.interfaces.HttpClientProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

interface AgentTool {
    val definition: AgentToolDefinition
    suspend fun execute(argumentsJson: String, attachedDocuments: List<MessageAttachment>): Result<String>
}

class CalculatorTool : AgentTool {
    override val definition = AgentToolDefinition(
        name = "calculator",
        displayTitle = "Calculator",
        description = "Evaluates mathematical expressions supporting +, -, *, /, ^, %, parentheses, sqrt(), sin(), cos(), tan(), log(), ln().",
        parametersJsonSchema = """
            {
              "type": "object",
              "properties": {
                "expression": { "type": "string", "description": "Math expression, e.g. (12.5 * 4) + sqrt(81)" }
              },
              "required": ["expression"]
            }
        """.trimIndent(),
        requiresExplicitPermissionByDefault = false,
    )

    override suspend fun execute(argumentsJson: String, attachedDocuments: List<MessageAttachment>): Result<String> {
        return runCatching {
            val expr = JSONObject(argumentsJson).optString("expression").trim()
            require(expr.isNotBlank()) { "Expression cannot be empty" }
            val value = ExpressionEvaluator(expr).parse()
            val formatted = if (value % 1.0 == 0.0 && value in -1e15..1e15) {
                value.toLong().toString()
            } else {
                String.format(Locale.US, "%.8f", value).trimEnd('0').trimEnd('.')
            }
            JSONObject().apply {
                put("expression", expr)
                put("result", formatted)
            }.toString()
        }
    }

    private class ExpressionEvaluator(private val input: String) {
        private var pos = -1
        private var ch = 0

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < input.length) throw IllegalArgumentException("Unexpected character '${ch.toChar()}'")
            return x
        }

        private fun nextChar() {
            ch = if (++pos < input.length) input[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when {
                    eat('+'.code) -> x += parseTerm()
                    eat('-'.code) -> x -= parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                when {
                    eat('*'.code) -> x *= parseFactor()
                    eat('/'.code) -> {
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("Division by zero")
                        x /= d
                    }
                    eat('%'.code) -> x %= parseFactor()
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            var x: Double
            val startPos = pos
            when {
                eat('('.code) -> {
                    x = parseExpression()
                    if (!eat(')'.code)) throw IllegalArgumentException("Missing closing parenthesis")
                }
                ch in '0'.code..'9'.code || ch == '.'.code -> {
                    while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                    x = input.substring(startPos, pos).toDouble()
                }
                ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code -> {
                    while (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code) nextChar()
                    val func = input.substring(startPos, pos).lowercase(Locale.US)
                    if (func == "pi") {
                        x = Math.PI
                    } else if (func == "e") {
                        x = Math.E
                    } else {
                        x = parseFactor()
                        x = when (func) {
                            "sqrt" -> sqrt(x)
                            "sin" -> sin(Math.toRadians(x))
                            "cos" -> cos(Math.toRadians(x))
                            "tan" -> tan(Math.toRadians(x))
                            "log" -> log10(x)
                            "ln" -> ln(x)
                            else -> throw IllegalArgumentException("Unknown function: $func")
                        }
                    }
                }
                else -> throw IllegalArgumentException("Unexpected symbol")
            }
            if (eat('^'.code)) x = x.pow(parseFactor())
            return x
        }
    }
}

class DateTimeTool : AgentTool {
    override val definition = AgentToolDefinition(
        name = "date_time",
        displayTitle = "Date & Persian Calendar",
        description = "Returns the current date and time in ISO-8601 UTC, local timezone, and the Iranian Jalali (Shamsi) calendar.",
        parametersJsonSchema = """
            {
              "type": "object",
              "properties": {
                "timezone": { "type": "string", "description": "Optional IANA timezone ID like Asia/Tehran or UTC" }
              }
            }
        """.trimIndent(),
        requiresExplicitPermissionByDefault = false,
    )

    override suspend fun execute(argumentsJson: String, attachedDocuments: List<MessageAttachment>): Result<String> {
        return runCatching {
            val args = if (argumentsJson.isBlank()) JSONObject() else JSONObject(argumentsJson)
            val tzId = args.optString("timezone").takeIf { it.isNotBlank() }
            val tz = if (tzId != null) TimeZone.getTimeZone(tzId) else TimeZone.getDefault()
            val now = Date()

            val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply { timeZone = tz }
            val utcFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

            val cal = Calendar.getInstance(tz).apply { time = now }
            val jalali = gregorianToJalali(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
            )

            JSONObject().apply {
                put("timezone", tz.id)
                put("localIso", isoFmt.format(now))
                put("utcIso", utcFmt.format(now))
                put("jalaliDate", jalali)
                put("unixSeconds", now.time / 1000L)
            }.toString()
        }
    }

    private fun gregorianToJalali(gy: Int, gm: Int, gd: Int): String {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + (days / 31)
            jd = 1 + (days % 31)
        } else {
            jm = 7 + ((days - 186) / 30)
            jd = 1 + ((days - 186) % 30)
        }
        return String.format(Locale.US, "%04d/%02d/%02d", jy, jm, jd)
    }
}

class JsonFormatterTool : AgentTool {
    override val definition = AgentToolDefinition(
        name = "json_formatter",
        displayTitle = "JSON Formatter",
        description = "Validates, pretty-prints, or minifies a JSON string.",
        parametersJsonSchema = """
            {
              "type": "object",
              "properties": {
                "json": { "type": "string" },
                "minify": { "type": "boolean" }
              },
              "required": ["json"]
            }
        """.trimIndent(),
        requiresExplicitPermissionByDefault = false,
    )

    override suspend fun execute(argumentsJson: String, attachedDocuments: List<MessageAttachment>): Result<String> {
        return runCatching {
            val args = JSONObject(argumentsJson)
            val raw = args.getString("json").trim()
            val minify = args.optBoolean("minify", false)
            if (raw.startsWith("[")) {
                val arr = JSONArray(raw)
                if (minify) arr.toString() else arr.toString(2)
            } else {
                val obj = JSONObject(raw)
                if (minify) obj.toString() else obj.toString(2)
            }
        }
    }
}

class TextProcessingTool : AgentTool {
    override val definition = AgentToolDefinition(
        name = "text_processor",
        displayTitle = "Text & Persian Normalizer",
        description = "Analyzes word/character counts, normalizes Arabic/Persian characters (ي/ك to ی/ک and digits), or transforms text case.",
        parametersJsonSchema = """
            {
              "type": "object",
              "properties": {
                "text": { "type": "string" },
                "operation": { "type": "string", "enum": ["stats", "normalize_persian", "uppercase", "lowercase"] }
              },
              "required": ["text", "operation"]
            }
        """.trimIndent(),
        requiresExplicitPermissionByDefault = false,
    )

    override suspend fun execute(argumentsJson: String, attachedDocuments: List<MessageAttachment>): Result<String> {
        return runCatching {
            val args = JSONObject(argumentsJson)
            val text = args.getString("text")
            val op = args.optString("operation", "stats")
            when (op) {
                "normalize_persian" -> {
                    val normalized = text
                        .replace('ي', 'ی')
                        .replace('ك', 'ک')
                        .replace('ة', 'ه')
                    JSONObject().put("normalized", normalized).toString()
                }
                "uppercase" -> JSONObject().put("result", text.uppercase(Locale.US)).toString()
                "lowercase" -> JSONObject().put("result", text.lowercase(Locale.US)).toString()
                else -> {
                    val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.size
                    val lines = text.lines().size
                    JSONObject().apply {
                        put("characters", text.length)
                        put("words", words)
                        put("lines", lines)
                    }.toString()
                }
            }
        }
    }
}

class AttachedFileReadTool : AgentTool {
    override val definition = AgentToolDefinition(
        name = "read_attached_file",
        displayTitle = "Read Attached Document",
        description = "Reads text content from documents explicitly attached by the user in the current conversation.",
        parametersJsonSchema = """
            {
              "type": "object",
              "properties": {
                "filename": { "type": "string", "description": "Optional filename filter" }
              }
            }
        """.trimIndent(),
        requiresExplicitPermissionByDefault = false,
    )

    override suspend fun execute(argumentsJson: String, attachedDocuments: List<MessageAttachment>): Result<String> {
        return runCatching {
            val args = if (argumentsJson.isBlank()) JSONObject() else JSONObject(argumentsJson)
            val filter = args.optString("filename").trim()
            val matches = attachedDocuments.filter {
                !it.extractedText.isNullOrBlank() && (filter.isEmpty() || it.name.contains(filter, ignoreCase = true))
            }
            if (matches.isEmpty()) {
                "No readable attached documents found in the current context."
            } else {
                val arr = JSONArray()
                matches.forEach { att ->
                    arr.put(JSONObject().apply {
                        put("name", att.name)
                        put("mimeType", att.mimeType)
                        put("content", att.extractedText?.take(12_000))
                    })
                }
                arr.toString()
            }
        }
    }
}

class HttpRequestTool(
    private val httpClient: OkHttpClient = HttpClientProvider.sharedClient,
) : AgentTool {
    override val definition = AgentToolDefinition(
        name = "http_request",
        displayTitle = "HTTP Request",
        description = "Performs a controlled HTTPS GET or POST request to an external URL. Requires explicit user permission.",
        parametersJsonSchema = """
            {
              "type": "object",
              "properties": {
                "url": { "type": "string" },
                "method": { "type": "string", "enum": ["GET", "POST"] },
                "body": { "type": "string" }
              },
              "required": ["url"]
            }
        """.trimIndent(),
        requiresExplicitPermissionByDefault = true,
    )

    override suspend fun execute(argumentsJson: String, attachedDocuments: List<MessageAttachment>): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val args = JSONObject(argumentsJson)
                val url = args.getString("url").trim()
                require(UrlValidator.isValidEndpointUrl(url)) { "Blocked invalid or non-HTTPS URL: $url" }
                val method = args.optString("method", "GET").uppercase(Locale.US)
                val reqBuilder = Request.Builder().url(url)
                if (method == "POST") {
                    val bodyStr = args.optString("body", "{}")
                    reqBuilder.post(bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
                } else {
                    reqBuilder.get()
                }
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val text = resp.body?.string().orEmpty().take(8_000)
                    JSONObject().apply {
                        put("status", resp.code)
                        put("body", text)
                    }.toString()
                }
            }
        }
}

class WebSearchTool(
    private val httpClient: OkHttpClient = HttpClientProvider.sharedClient,
) : AgentTool {
    override val definition = AgentToolDefinition(
        name = "web_search",
        displayTitle = "Web Search",
        description = "Searches public reference summaries via DuckDuckGo Instant Answer API. Requires explicit user permission.",
        parametersJsonSchema = """
            {
              "type": "object",
              "properties": {
                "query": { "type": "string" }
              },
              "required": ["query"]
            }
        """.trimIndent(),
        requiresExplicitPermissionByDefault = true,
    )

    override suspend fun execute(argumentsJson: String, attachedDocuments: List<MessageAttachment>): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val query = JSONObject(argumentsJson).getString("query").trim()
                require(query.isNotBlank()) { "Query cannot be empty" }
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
                val req = Request.Builder().url(url).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val json = JSONObject(raw)
                    val related = JSONArray()
                    val topics = json.optJSONArray("RelatedTopics") ?: JSONArray()
                    for (i in 0 until minOf(topics.length(), 5)) {
                        val t = topics.optJSONObject(i) ?: continue
                        val text = t.optString("Text")
                        val link = t.optString("FirstURL")
                        if (text.isNotBlank()) {
                            related.put(JSONObject().apply {
                                put("snippet", text)
                                put("url", link)
                            })
                        }
                    }
                    JSONObject().apply {
                        put("heading", json.optString("Heading"))
                        put("abstract", json.optString("AbstractText"))
                        put("sourceUrl", json.optString("AbstractURL"))
                        put("related", related)
                    }.toString()
                }
            }
        }
}

class CustomWebhookTool(
    override val definition: AgentToolDefinition,
    private val httpClient: OkHttpClient = HttpClientProvider.sharedClient,
) : AgentTool {
    override suspend fun execute(argumentsJson: String, attachedDocuments: List<MessageAttachment>): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = definition.webhookUrl.orEmpty()
                require(UrlValidator.isValidEndpointUrl(url)) { "Invalid webhook URL: $url" }
                val req = Request.Builder()
                    .url(url)
                    .post(argumentsJson.ifBlank { "{}" }.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    JSONObject().apply {
                        put("status", resp.code)
                        put("response", resp.body?.string().orEmpty().take(6_000))
                    }.toString()
                }
            }
        }
}

class ToolRegistry(
    httpClient: OkHttpClient = HttpClientProvider.sharedClient,
) {
    private val builtInTools: Map<String, AgentTool> = listOf(
        CalculatorTool(),
        DateTimeTool(),
        JsonFormatterTool(),
        TextProcessingTool(),
        AttachedFileReadTool(),
        HttpRequestTool(httpClient),
        WebSearchTool(httpClient),
    ).associateBy { it.definition.name }

    private val customTools = linkedMapOf<String, AgentTool>()

    fun setCustomTools(definitions: List<AgentToolDefinition>) {
        customTools.clear()
        definitions.forEach { def ->
            customTools[def.name] = CustomWebhookTool(def)
        }
    }

    fun allDefinitions(): List<AgentToolDefinition> =
        builtInTools.values.map { it.definition } + customTools.values.map { it.definition }

    fun findTool(name: String): AgentTool? = builtInTools[name] ?: customTools[name]
}
