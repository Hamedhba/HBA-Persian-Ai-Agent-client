package com.example

import android.content.Context
import android.content.res.XmlResourceParser
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.InMemorySecureKeyStore
import com.example.core.security.UrlValidator
import com.example.data.local.EntityMappers.toDomain
import com.example.data.local.EntityMappers.toEntity
import com.example.data.local.HbaDatabase
import com.example.data.local.SettingsRepository
import com.example.data.repository.AppRepository
import com.example.domain.model.ApiProtocol
import com.example.domain.model.ChatMessage
import com.example.domain.model.MessageRole
import com.example.domain.model.ProviderConfig
import com.example.domain.model.StreamEvent
import com.example.providers.ProviderFactory
import com.example.providers.anthropic.AnthropicConnector
import com.example.providers.cohere.CohereConnector
import com.example.providers.gemini.GeminiConnector
import com.example.providers.interfaces.ChatRequest
import com.example.providers.openai.OpenAiCompatibleConnector
import com.example.ui.screens.ProvidersScreen
import com.example.ui.theme.HbaPersianAiTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProviderHttpHttpsSupportTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `provider url validator accepts http and https and rejects invalid schemes`() {
        // Valid HTTP URLs (local, LAN, IPv6, custom port, remote domain, uppercase scheme)
        assertTrue(UrlValidator.isValidProviderUrl("http://localhost:11434/v1"))
        assertTrue(UrlValidator.isValidProviderUrl("http://127.0.0.1:20128/v1"))
        assertTrue(UrlValidator.isValidProviderUrl("http://10.0.2.2:8000/v1"))
        assertTrue(UrlValidator.isValidProviderUrl("http://192.168.1.42:8080/v1"))
        assertTrue(UrlValidator.isValidProviderUrl("http://172.16.0.10:11434/v1"))
        assertTrue(UrlValidator.isValidProviderUrl("http://[::1]:11434/v1"))
        assertTrue(UrlValidator.isValidProviderUrl("http://api.example.com/v1"))
        assertTrue(UrlValidator.isValidProviderUrl("http://custom-llm.internal:9000/openai/v1"))
        assertTrue(UrlValidator.isValidProviderUrl("HTTP://API.EXAMPLE.COM/v1"))

        // Valid HTTPS URLs
        assertTrue(UrlValidator.isValidProviderUrl("https://api.openai.com/v1"))
        assertTrue(UrlValidator.isValidProviderUrl("https://api.anthropic.com/v1"))
        assertTrue(UrlValidator.isValidProviderUrl("https://my-gateway.example.com:8443/v1"))
        assertTrue(UrlValidator.isValidProviderUrl("HTTPS://api.deepseek.com/v1"))

        // Rejected invalid URLs / non-HTTP(S) schemes
        assertFalse(UrlValidator.isValidProviderUrl(""))
        assertFalse(UrlValidator.isValidProviderUrl("   "))
        assertFalse(UrlValidator.isValidProviderUrl("http://"))
        assertFalse(UrlValidator.isValidProviderUrl("https://"))
        assertFalse(UrlValidator.isValidProviderUrl("ftp://example.com/v1"))
        assertFalse(UrlValidator.isValidProviderUrl("ws://example.com:8080/v1"))
        assertFalse(UrlValidator.isValidProviderUrl("file:///etc/passwd"))
        assertFalse(UrlValidator.isValidProviderUrl("javascript:alert(1)"))
        assertFalse(UrlValidator.isValidProviderUrl("//example.com/v1"))
        assertFalse(UrlValidator.isValidProviderUrl("http://bad host.com/v1"))
        assertFalse(UrlValidator.isValidProviderUrl("http://example.com:99999/v1"))
        assertFalse(UrlValidator.isValidProviderUrl("example.com/v1"))

        // Non-provider strict validator remains unchanged
        assertFalse(UrlValidator.isValidEndpointUrl("http://api.openai.com/v1"))
        assertTrue(UrlValidator.isValidEndpointUrl("https://api.openai.com/v1"))
    }

    @Test
    fun `normalizeProviderBaseUrl preserves exact protocol and defaults omitted scheme to https`() {
        assertEquals("http://api.example.com/v1", UrlValidator.normalizeProviderBaseUrl("http://api.example.com/v1/"))
        assertEquals("http://192.168.1.5:8080/v1", UrlValidator.normalizeProviderBaseUrl("  http://192.168.1.5:8080/v1///  "))
        assertEquals("HTTP://api.example.com/v1", UrlValidator.normalizeProviderBaseUrl("HTTP://api.example.com/v1/"))
        assertEquals("https://api.openai.com/v1", UrlValidator.normalizeProviderBaseUrl("https://api.openai.com/v1/"))
        assertEquals("http://", UrlValidator.normalizeProviderBaseUrl("http://"))
        assertEquals("https://", UrlValidator.normalizeProviderBaseUrl("https://"))

        // Omitted scheme defaults to HTTPS
        assertEquals("https://api.example.com/v1", UrlValidator.normalizeProviderBaseUrl("api.example.com/v1/"))
        assertEquals("https://localhost:11434/v1", UrlValidator.normalizeProviderBaseUrl("localhost:11434/v1"))

        // Unsupported schemes are not silently rewritten to HTTPS
        assertEquals("ftp://example.com/v1", UrlValidator.normalizeProviderBaseUrl("ftp://example.com/v1"))
        assertEquals("javascript:alert(1)", UrlValidator.normalizeProviderBaseUrl("javascript:alert(1)"))
        assertEquals("//example.com/v1", UrlValidator.normalizeProviderBaseUrl("//example.com/v1"))
    }

    @Test
    fun `saving editing and loading providers via Room preserves exact http and https protocols`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = HbaDatabase.createInMemory(context)
        try {
            val httpProvider = ProviderConfig(
                id = "custom_http",
                name = "Custom HTTP LLM",
                baseUrl = "http://gateway.example.com:8080/v1",
                protocol = ApiProtocol.OPENAI_COMPATIBLE,
                defaultModel = "my-http-model",
                requiresApiKey = false,
            )
            val httpsProvider = ProviderConfig(
                id = "custom_https",
                name = "Custom HTTPS LLM",
                baseUrl = "https://secure.example.com/v1",
                protocol = ApiProtocol.OPENAI_COMPATIBLE,
                defaultModel = "my-https-model",
                requiresApiKey = true,
            )

            db.appDao().upsertProvider(httpProvider.toEntity())
            db.appDao().upsertProvider(httpsProvider.toEntity())

            val loaded = db.appDao().getProvidersOnce().map { it.toDomain() }.associateBy { it.id }
            assertEquals("http://gateway.example.com:8080/v1", loaded["custom_http"]?.baseUrl)
            assertEquals("https://secure.example.com/v1", loaded["custom_https"]?.baseUrl)

            // Edit HTTP provider to another HTTP URL and HTTPS provider to HTTP URL without forced conversion
            db.appDao().upsertProvider(httpProvider.copy(baseUrl = "http://10.20.30.40:9000/api/v1").toEntity())
            db.appDao().upsertProvider(httpsProvider.copy(baseUrl = "http://migrated.example.com/v1").toEntity())

            val reloaded = db.appDao().getProvidersOnce().map { it.toDomain() }.associateBy { it.id }
            assertEquals("http://10.20.30.40:9000/api/v1", reloaded["custom_http"]?.baseUrl)
            assertEquals("http://migrated.example.com/v1", reloaded["custom_https"]?.baseUrl)

            val repo = AppRepository(
                dao = db.appDao(),
                secureKeyStore = InMemorySecureKeyStore(),
                settingsRepository = SettingsRepository(context),
            )
            val observed = repo.providersFlow.first().associateBy { it.id }
            assertEquals("http://10.20.30.40:9000/api/v1", observed["custom_http"]?.baseUrl)
            assertEquals("http://migrated.example.com/v1", observed["custom_https"]?.baseUrl)
        } finally {
            db.close()
        }
    }

    @Test
    fun `all provider connectors preserve exact http and https schemes for models chat and streaming`() = runTest {
        val capturedUrls = mutableListOf<String>()

        fun clientReturning(bodyForUrl: (String) -> Pair<Int, String>): OkHttpClient =
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val url = chain.request().url.toString()
                    capturedUrls.add(url)
                    val (code, body) = bodyForUrl(url)
                    val mediaType = if (body.contains("data:")) "text/event-stream" else "application/json"
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message(if (code in 200..299) "OK" else "Error")
                        .body(body.toResponseBody(mediaType.toMediaType()))
                        .build()
                }
                .build()

        val testCases = listOf(
            ApiProtocol.OPENAI_COMPATIBLE to "http://remote-openai.example.com:8080/v1",
            ApiProtocol.OPENAI_COMPATIBLE to "https://secure-openai.example.com/v1",
            ApiProtocol.ANTHROPIC_MESSAGES to "http://remote-claude.example.com/v1",
            ApiProtocol.ANTHROPIC_MESSAGES to "https://secure-claude.example.com/v1",
            ApiProtocol.GOOGLE_GEMINI to "http://remote-gemini.example.com/v1beta",
            ApiProtocol.GOOGLE_GEMINI to "https://secure-gemini.example.com/v1beta",
            ApiProtocol.COHERE_V2 to "http://remote-cohere.example.com",
            ApiProtocol.COHERE_V2 to "https://secure-cohere.example.com",
        )

        testCases.forEach { (protocol, baseUrl) ->
            val expectedScheme = if (baseUrl.startsWith("http://")) "http://" else "https://"
            val modelsJson = when (protocol) {
                ApiProtocol.OPENAI_COMPATIBLE -> """{"data":[{"id":"m1","name":"Model 1"}]}"""
                ApiProtocol.ANTHROPIC_MESSAGES -> """{"data":[{"id":"claude-test","display_name":"Claude Test"}]}"""
                ApiProtocol.GOOGLE_GEMINI -> """{"models":[{"name":"models/gemini-test","displayName":"Gemini Test","supportedGenerationMethods":["generateContent"]}]}"""
                ApiProtocol.COHERE_V2 -> """{"models":[{"name":"command-test"}]}"""
            }
            val sseBody = when (protocol) {
                ApiProtocol.OPENAI_COMPATIBLE -> "data: {\"choices\":[{\"delta\":{\"content\":\"OK\"}}]}\n\ndata: [DONE]\n\n"
                ApiProtocol.ANTHROPIC_MESSAGES -> "event: content_block_delta\ndata: {\"type\":\"content_block_delta\",\"index\":0,\"delta\":{\"type\":\"text_delta\",\"text\":\"OK\"}}\n\nevent: message_stop\ndata: {\"type\":\"message_stop\"}\n\n"
                ApiProtocol.GOOGLE_GEMINI -> "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"OK\"}]}}]}\n\n"
                ApiProtocol.COHERE_V2 -> "event: content-delta\ndata: {\"type\":\"content-delta\",\"delta\":{\"message\":{\"content\":{\"text\":\"OK\"}}}}\n\nevent: message-end\ndata: {\"type\":\"message-end\"}\n\n"
            }

            val client = clientReturning { url ->
                if (url.contains("/models") && !url.contains(":streamGenerateContent")) {
                    200 to modelsJson
                } else {
                    200 to sseBody
                }
            }
            val factory = ProviderFactory(
                openAiConnector = OpenAiCompatibleConnector(client),
                anthropicConnector = AnthropicConnector(client),
                geminiConnector = GeminiConnector(client),
                cohereConnector = CohereConnector(client),
            )
            val connector = factory.connectorFor(protocol)
            val provider = ProviderConfig(
                id = "p_${protocol.name}_${expectedScheme.dropLast(3)}",
                name = "Test ${protocol.name}",
                baseUrl = baseUrl,
                protocol = protocol,
                defaultModel = "m1",
                requiresApiKey = false,
            )

            capturedUrls.clear()
            val connResult = connector.testConnection(provider, "test-key")
            assertTrue("Expected testConnection success for $baseUrl: ${connResult.message}", connResult.success)
            assertTrue("Models request URL must preserve scheme $expectedScheme: $capturedUrls", capturedUrls.single().startsWith(expectedScheme))

            capturedUrls.clear()
            val events = connector.streamChat(
                ChatRequest(
                    provider = provider,
                    modelId = "m1",
                    apiKey = "test-key",
                    messages = listOf(ChatMessage("1", "c1", MessageRole.USER, "Hello")),
                    systemPrompt = "",
                )
            ).toList()

            assertTrue("Stream request URL must preserve scheme $expectedScheme: $capturedUrls", capturedUrls.single().startsWith(expectedScheme))
            assertEquals("OK", events.filterIsInstance<StreamEvent.ContentDelta>().joinToString("") { it.text })
            assertTrue(events.last() is StreamEvent.Completed)
        }
    }

    @Test
    fun `connectors handle error responses and invalid schemes for both http and https`() = runTest {
        val errorClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(500)
                    .message("Internal Server Error")
                    .body("""{"error":{"message":"Upstream failure"}}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val connector = OpenAiCompatibleConnector(errorClient)
        listOf("http://err.example.com/v1", "https://err.example.com/v1").forEach { url ->
            val provider = ProviderConfig("err", "Err", url, ApiProtocol.OPENAI_COMPATIBLE, "gpt-test", requiresApiKey = false)
            val testRes = connector.testConnection(provider, null)
            assertFalse(testRes.success)
            assertTrue(testRes.message.contains("HTTP 500"))

            val events = connector.streamChat(
                ChatRequest(
                    provider = provider,
                    modelId = "gpt-test",
                    apiKey = null,
                    messages = listOf(ChatMessage("1", "c1", MessageRole.USER, "hi")),
                    systemPrompt = "",
                )
            ).toList()
            val errEvent = events.filterIsInstance<StreamEvent.Error>().singleOrNull()
            assertNotNull(errEvent)
            assertEquals(500, errEvent?.httpCode)
        }

        // Unsupported scheme rejected before network call
        val badProvider = ProviderConfig("bad", "Bad", "ftp://example.com/v1", ApiProtocol.OPENAI_COMPATIBLE, "gpt-test")
        val badEvents = connector.streamChat(
            ChatRequest(
                provider = badProvider,
                modelId = "gpt-test",
                apiKey = null,
                messages = listOf(ChatMessage("1", "c1", MessageRole.USER, "hi")),
                systemPrompt = "",
            )
        ).toList()
        assertTrue(badEvents.single() is StreamEvent.Error)
        assertFalse(connector.testConnection(badProvider, null).success)
    }

    @Test
    fun `real local HTTP server handles models and SSE streaming over cleartext HTTP`() = runTest {
        val serverSocket = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        val port = serverSocket.localPort
        val serverThread = thread(isDaemon = true) {
            try {
                repeat(2) {
                    serverSocket.accept().use { socket ->
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                        val requestLine = reader.readLine() ?: return@use
                        var contentLength = 0
                        while (true) {
                            val header = reader.readLine() ?: break
                            if (header.isEmpty()) break
                            if (header.startsWith("Content-Length:", ignoreCase = true)) {
                                contentLength = header.substringAfter(":").trim().toIntOrNull() ?: 0
                            }
                        }
                        if (contentLength > 0) {
                            val buf = CharArray(contentLength)
                            reader.read(buf, 0, contentLength)
                        }
                        val out = socket.getOutputStream()
                        if (requestLine.startsWith("GET /v1/models")) {
                            val body = """{"data":[{"id":"local-http-model","name":"Local HTTP Model"}]}"""
                            val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body"
                            out.write(resp.toByteArray(Charsets.UTF_8))
                        } else {
                            val sse = "data: {\"choices\":[{\"delta\":{\"content\":\"Hello HTTP\"}}]}\n\ndata: [DONE]\n\n"
                            val resp = "HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nContent-Length: ${sse.toByteArray().size}\r\nConnection: close\r\n\r\n$sse"
                            out.write(resp.toByteArray(Charsets.UTF_8))
                        }
                        out.flush()
                    }
                }
            } catch (_: Exception) {
            }
        }

        try {
            val connector = OpenAiCompatibleConnector()
            val provider = ProviderConfig(
                id = "live_http",
                name = "Live HTTP Server",
                baseUrl = "http://127.0.0.1:$port/v1",
                protocol = ApiProtocol.OPENAI_COMPATIBLE,
                defaultModel = "local-http-model",
                requiresApiKey = false,
            )

            val models = connector.fetchModels(provider, null)
            assertEquals("local-http-model", models.single().id)

            val events = connector.streamChat(
                ChatRequest(
                    provider = provider,
                    modelId = "local-http-model",
                    apiKey = null,
                    messages = listOf(ChatMessage("1", "c1", MessageRole.USER, "ping")),
                    systemPrompt = "",
                )
            ).toList()
            assertEquals("Hello HTTP", events.filterIsInstance<StreamEvent.ContentDelta>().joinToString("") { it.text })
            assertTrue(events.last() is StreamEvent.Completed)
        } finally {
            serverSocket.close()
            serverThread.join(2000)
        }
    }

    @Test
    fun `network security config permits cleartext HTTP while preserving system-only trust anchors`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parser: XmlResourceParser = context.resources.getXml(R.xml.network_security_config)
        var baseCleartext: String? = null
        val certSources = mutableListOf<String>()

        var eventType = parser.eventType
        while (eventType != XmlResourceParser.END_DOCUMENT) {
            if (eventType == XmlResourceParser.START_TAG) {
                when (parser.name) {
                    "base-config" -> baseCleartext = parser.getAttributeValue(null, "cleartextTrafficPermitted")
                    "certificates" -> parser.getAttributeValue(null, "src")?.let(certSources::add)
                }
            }
            eventType = parser.next()
        }
        parser.close()

        assertEquals("true", baseCleartext)
        assertEquals(listOf("system"), certSources)
    }

    @Test
    fun `provider editor defaults to https, accepts http without conversion, and rejects ftp`() {
        var savedProvider: ProviderConfig? = null

        composeTestRule.setContent {
            HbaPersianAiTheme {
                ProvidersScreen(
                    providers = emptyList(),
                    models = emptyList(),
                    configuredKeyIds = emptySet(),
                    testingProviderId = null,
                    lastTestResult = null,
                    showDrawerButton = false,
                    onOpenDrawer = {},
                    onGetMaskedKey = { "" },
                    onSaveProvider = { cfg, _ -> savedProvider = cfg },
                    onDeleteProvider = {},
                    onDeleteProviderKey = {},
                    onSetDefaultProvider = {},
                    onSelectProviderDefaultModel = { _, _ -> },
                    onToggleEnabled = {},
                    onTestConnection = {},
                    onFetchModels = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("add_custom_provider_fab").performClick()
        composeTestRule.waitForIdle()

        // Default protocol for a new provider must be https://
        composeTestRule.onNodeWithTag("provider_url_input").assertTextContains("https://")

        composeTestRule.onNodeWithTag("provider_name_input").performTextInput("My HTTP Gateway")
        composeTestRule.onNodeWithTag("provider_model_input").performTextInput("llama-local")

        // Invalid scheme disables save
        composeTestRule.onNodeWithTag("provider_url_input").performTextClearance()
        composeTestRule.onNodeWithTag("provider_url_input").performTextInput("ftp://gateway.example.com/v1")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_provider_button").assertIsNotEnabled()

        // Remote HTTP URL is accepted and saved verbatim (never converted to HTTPS)
        composeTestRule.onNodeWithTag("provider_url_input").performTextClearance()
        composeTestRule.onNodeWithTag("provider_url_input").performTextInput("http://gateway.example.com:8080/v1/")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_provider_button").assertIsEnabled()
        composeTestRule.onNodeWithTag("save_provider_button").performClick()
        composeTestRule.waitForIdle()

        assertNotNull(savedProvider)
        assertEquals("http://gateway.example.com:8080/v1", savedProvider?.baseUrl)
    }
}
