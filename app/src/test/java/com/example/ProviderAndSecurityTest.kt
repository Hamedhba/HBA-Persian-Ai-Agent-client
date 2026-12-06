package com.example

import com.example.core.security.ApiKeyMasker
import com.example.core.security.InMemorySecureKeyStore
import com.example.core.security.UrlValidator
import com.example.domain.model.ApiProtocol
import com.example.domain.model.ChatMessage
import com.example.domain.model.MessageRole
import com.example.domain.model.PricingSource
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ProviderHealthStatus
import com.example.domain.model.RoutingStrategy
import com.example.domain.model.StreamEvent
import com.example.providers.anthropic.AnthropicConnector
import com.example.providers.gemini.GeminiConnector
import com.example.providers.interfaces.ChatRequest
import com.example.providers.openai.OpenAiCompatibleConnector
import com.example.routing.SmartProviderRouter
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProviderAndSecurityTest {

    @Test
    fun `url validator enforces HTTPS for remote and allows localhost HTTP`() {
        assertTrue(UrlValidator.isValidEndpointUrl("https://api.openai.com/v1"))
        assertTrue(UrlValidator.isValidEndpointUrl("http://localhost:11434/v1"))
        assertTrue(UrlValidator.isValidEndpointUrl("http://127.0.0.1:20128/v1"))
        assertFalse(UrlValidator.isValidEndpointUrl("http://api.openai.com/v1"))
        assertFalse(UrlValidator.isValidEndpointUrl("ftp://example.com"))
        assertFalse(UrlValidator.isValidEndpointUrl(""))
    }

    @Test
    fun `api key masker hides middle characters and redacts headers`() {
        assertEquals("sk-p••••wxyz", ApiKeyMasker.mask("sk-proj-12345678wxyz"))
        val redacted = ApiKeyMasker.redactSensitiveHeaders(
            mapOf("Authorization" to "Bearer secret123", "X-Title" to "HBA")
        )
        assertEquals("***REDACTED***", redacted["Authorization"])
        assertEquals("HBA", redacted["X-Title"])
    }

    @Test
    fun `openrouter models parser extracts pricing and capabilities accurately`() {
        val sampleJson = """
            {
              "data": [
                {
                  "id": "openai/gpt-4o",
                  "name": "GPT-4o",
                  "context_length": 128000,
                  "pricing": { "prompt": "0.0000025", "completion": "0.000010" },
                  "architecture": { "input_modalities": ["text", "image"] },
                  "supported_parameters": ["tools", "temperature"]
                }
              ]
            }
        """.trimIndent()
        val provider = ProviderConfig("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", ApiProtocol.OPENAI_COMPATIBLE, "openai/gpt-4o")
        val models = OpenAiCompatibleConnector().parseModelsResponse(sampleJson, provider)
        assertEquals(1, models.size)
        val m = models[0]
        assertEquals(128000, m.contextWindow)
        assertEquals(PricingSource.PROVIDER_API, m.pricing.source)
        assertEquals(2.5, m.pricing.inputPerMillionUsd!!, 0.01)
        assertEquals(true, m.capabilities.vision)
        assertEquals(true, m.capabilities.tools)
    }

    @Test
    fun `anthropic and gemini model parsers handle official schemas`() {
        val anthJson = """{"data":[{"id":"claude-sonnet-4-20250514","display_name":"Claude Sonnet 4"}]}"""
        val anthProv = ProviderConfig("anthropic", "Anthropic", "https://api.anthropic.com/v1", ApiProtocol.ANTHROPIC_MESSAGES, "claude-sonnet-4-20250514")
        val anthModels = AnthropicConnector().parseModelsResponse(anthJson, anthProv)
        assertEquals("claude-sonnet-4-20250514", anthModels.single().id)

        val gemJson = """{"models":[{"name":"models/gemini-2.5-flash","displayName":"Gemini 2.5 Flash","inputTokenLimit":1048576,"supportedGenerationMethods":["generateContent"]}]}"""
        val gemProv = ProviderConfig("gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta", ApiProtocol.GOOGLE_GEMINI, "gemini-2.5-flash")
        val gemModels = GeminiConnector().parseModelsResponse(gemJson, gemProv)
        assertEquals("gemini-2.5-flash", gemModels.single().id)
        assertEquals(1048576, gemModels.single().contextWindow)
    }

    @Test
    fun `openai sse stream parses deltas, reasoning, tool calls, and usage`() = runTest {
        val ssePayload = """
            data: {"choices":[{"delta":{"reasoning_content":"Thinking..."}}]}

            data: {"choices":[{"delta":{"content":"سلام "}}]}

            data: {"choices":[{"delta":{"content":"دنیا"}}]}

            data: {"usage":{"prompt_tokens":12,"completion_tokens":4,"total_tokens":16}}

            data: [DONE]

        """.trimIndent()

        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ssePayload.toResponseBody("text/event-stream".toMediaType()))
                    .build()
            }
            .build()

        val connector = OpenAiCompatibleConnector(fakeClient)
        val provider = ProviderConfig("deepseek", "DeepSeek", "https://api.deepseek.com/v1", ApiProtocol.OPENAI_COMPATIBLE, "deepseek-reasoner")
        val events = connector.streamChat(
            ChatRequest(
                provider = provider,
                modelId = "deepseek-reasoner",
                apiKey = "sk-test",
                messages = listOf(ChatMessage("1", "c1", MessageRole.USER, "Hi")),
                systemPrompt = "Be concise",
            )
        ).toList()

        assertTrue(events.any { it is StreamEvent.ReasoningDelta && it.text == "Thinking..." })
        val content = events.filterIsInstance<StreamEvent.ContentDelta>().joinToString("") { it.text }
        assertEquals("سلام دنیا", content)
        val usage = events.filterIsInstance<StreamEvent.UsageUpdate>().lastOrNull()?.usage
        assertNotNull(usage)
        assertEquals(16, usage?.totalTokens)
        assertTrue(events.last() is StreamEvent.Completed)
    }

    @Test
    fun `smart provider router respects manual vs failover preferences`() = runTest {
        val keys = InMemorySecureKeyStore().apply {
            setApiKey("openai", "sk-1")
            setApiKey("anthropic", "sk-2")
        }
        val router = SmartProviderRouter(keys)
        val providers = listOf(
            ProviderConfig("openai", "OpenAI", "https://api.openai.com/v1", ApiProtocol.OPENAI_COMPATIBLE, "gpt-4o-mini", priority = 2, healthStatus = ProviderHealthStatus.DEGRADED),
            ProviderConfig("anthropic", "Anthropic", "https://api.anthropic.com/v1", ApiProtocol.ANTHROPIC_MESSAGES, "claude-sonnet-4-20250514", priority = 1, healthStatus = ProviderHealthStatus.HEALTHY),
        )

        val manualNoFailover = router.resolveCandidates("openai", "gpt-4o", providers, RoutingStrategy.MANUAL, autoFailover = false)
        assertEquals(1, manualNoFailover.size)
        assertEquals("openai", manualNoFailover[0].provider.id)

        val healthAware = router.resolveCandidates("openai", "gpt-4o", providers, RoutingStrategy.COST_AND_HEALTH_AWARE, autoFailover = true)
        assertEquals("anthropic", healthAware[0].provider.id)
    }
}
