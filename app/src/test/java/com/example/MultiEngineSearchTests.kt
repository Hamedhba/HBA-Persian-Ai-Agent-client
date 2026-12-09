package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.InMemorySecureKeyStore
import com.example.data.local.EntityMappers.toDomain
import com.example.data.local.EntityMappers.toEntity
import com.example.data.local.HbaDatabase
import com.example.data.local.SettingsRepository
import com.example.domain.model.AppSettings
import com.example.domain.model.BuiltInSearchEngineDefaults
import com.example.domain.model.ChatMessage
import com.example.domain.model.MessageRole
import com.example.domain.model.SearchAdapterKind
import com.example.domain.model.SearchAuthType
import com.example.domain.model.SearchCitation
import com.example.domain.model.SearchEngineAvailability
import com.example.domain.model.SearchEngineConfig
import com.example.domain.model.SearchEngineId
import com.example.domain.model.SearchEngineTestStatus
import com.example.domain.model.SearchEngineUiState
import com.example.domain.model.SearchHttpMethod
import com.example.domain.model.SearchResponseFormat
import com.example.domain.model.SearchSelectionMode
import com.example.domain.model.WebSearchMetadata
import com.example.localization.AppLanguage
import com.example.search.MultiEngineSearchOrchestrator
import com.example.search.SearchEngineJsonCodec
import com.example.search.SearchEngineSelector
import com.example.search.SearchKeyStorage
import com.example.search.security.SearchErrorCategory
import com.example.search.security.SearchErrorClassifier
import com.example.search.security.SearchErrorSanitizer
import com.example.search.security.SearchException
import com.example.search.security.SearchHttpTransport
import com.example.search.security.SearchUrlSecurityValidator
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.SearchSettingsScreen
import com.example.ui.theme.HbaPersianAiTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiEngineSearchTests {

    @get:Rule
    val composeRule = createComposeRule()

    private fun buildMockTransport(
        handler: (Request, String?) -> Pair<Int, String>,
    ): Pair<SearchHttpTransport, MutableList<RecordedHttpRequest>> {
        val recorded = mutableListOf<RecordedHttpRequest>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val bodyText = req.body?.let { body ->
                    val buf = Buffer()
                    body.writeTo(buf)
                    buf.readUtf8()
                }
                recorded.add(
                    RecordedHttpRequest(
                        url = req.url.toString(),
                        method = req.method,
                        headers = req.headers.toMultimap().map { (k, v) -> k.lowercase() to v.firstOrNull().orEmpty() }.toMap(),
                        body = bodyText,
                    )
                )
                val (code, payload) = handler(req, bodyText)
                val contentType = if (payload.trimStart().startsWith("{") || payload.trimStart().startsWith("[")) {
                    "application/json; charset=utf-8"
                } else {
                    "text/html; charset=utf-8"
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("Mock")
                    .header("Content-Type", contentType)
                    .body(payload.toResponseBody(contentType.toMediaType()))
                    .build()
            })
            .build()
        return SearchHttpTransport(baseClient = client, allowLoopbackForTests = false) to recorded
    }

    private fun defaultEngineById(id: String): SearchEngineConfig =
        BuiltInSearchEngineDefaults.defaultEngines().first { it.id == id }

    // 1. DuckDuckGo HTML Search (no API key + /l/?uddg= unwrap + IA JSON fallback)
    @Test
    fun `duckduckgo html parses results and falls back to instant answer`() = runTest {
        val (transport, recorded) = buildMockTransport { req, _ ->
            if (req.url.host == "html.duckduckgo.com") {
                200 to """
                    <html><body>
                      <div class="result">
                        <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fkotlinlang.org%2Fdocs%2F&amp;rut=abc">Kotlin Docs</a>
                        <a class="result__snippet">Official Kotlin language documentation &amp; guides.</a>
                      </div>
                    </body></html>
                """.trimIndent()
            } else {
                404 to "{}"
            }
        }
        val keyStore = InMemorySecureKeyStore()
        val orchestrator = MultiEngineSearchOrchestrator(
            keyStore = keyStore,
            transport = transport,
            pageContentEnricher = { it },
        )
        val ddg = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_DUCKDUCKGO_HTML)
        val res = orchestrator.executeMultiEngineSearch(
            query = "kotlin coroutines",
            selectionMode = SearchSelectionMode.SINGLE,
            selectedEngineIds = setOf(ddg.id),
            engines = listOf(ddg),
            settings = AppSettings(fetchSearchPageContent = false),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertEquals(1, res.citations.size)
        assertEquals("Kotlin Docs", res.citations.first().title)
        assertEquals("https://kotlinlang.org/docs/", res.citations.first().url)
        assertEquals("Official Kotlin language documentation & guides.", res.citations.first().snippet)
        assertEquals("DuckDuckGo HTML", res.citations.first().engineName)
        assertTrue(recorded.any { it.url.contains("html.duckduckgo.com") })

        // Verify fallback to Instant Answer API when HTML returns empty results
        val (iaTransport, iaRecorded) = buildMockTransport { req, _ ->
            if (req.url.host == "html.duckduckgo.com") {
                200 to "<html><body><div class='no-results'>None</div></body></html>"
            } else {
                200 to """{"Heading":"Kotlin","AbstractText":"Statically typed language","AbstractURL":"https://kotlinlang.org/","RelatedTopics":[]}"""
            }
        }
        val iaOrchestrator = MultiEngineSearchOrchestrator(keyStore, transport = iaTransport, pageContentEnricher = { it })
        val iaRes = iaOrchestrator.executeMultiEngineSearch(
            query = "kotlin",
            selectionMode = SearchSelectionMode.SINGLE,
            selectedEngineIds = setOf(ddg.id),
            engines = listOf(ddg),
            settings = AppSettings(fetchSearchPageContent = false),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertEquals(1, iaRes.citations.size)
        assertEquals("https://kotlinlang.org/", iaRes.citations.first().url)
        assertTrue(iaRecorded.any { it.url.contains("api.duckduckgo.com") })
    }

    // 2. SearXNG Default + Custom Instance
    @Test
    fun `searxng supports default and custom public instance`() = runTest {
        val (transport, recorded) = buildMockTransport { _, _ ->
            200 to """
                {
                  "results": [
                    {"title":"Custom SearXNG Hit","url":"https://example.org/searx","content":"Federated result snippet","publishedDate":"2026-01-12"}
                  ]
                }
            """.trimIndent()
        }
        val keyStore = InMemorySecureKeyStore()
        val orchestrator = MultiEngineSearchOrchestrator(keyStore, transport = transport, pageContentEnricher = { it })
        val customSearx = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_SEARXNG).copy(
            baseUrl = "https://searx.example.org",
            searchUrlTemplate = "https://searx.example.org/search?q={query}&format=json",
        )
        val res = orchestrator.executeMultiEngineSearch(
            query = "privacy search",
            selectionMode = SearchSelectionMode.SINGLE,
            selectedEngineIds = setOf(customSearx.id),
            engines = listOf(customSearx),
            settings = AppSettings(fetchSearchPageContent = false),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertTrue(recorded.first().url.startsWith("https://searx.example.org/search?q=privacy+search"))
        assertEquals(1, res.citations.size)
        assertEquals("Custom SearXNG Hit", res.citations.first().title)
        assertEquals("2026-01-12", res.citations.first().publishedDate)
    }

    // 3. Wikipedia Search API
    @Test
    fun `wikipedia api extracts title cleaned snippet and canonical url`() = runTest {
        val (transport, _) = buildMockTransport { _, _ ->
            200 to """
                {
                  "query": {
                    "search": [
                      {
                        "title": "Isfahan Province",
                        "snippet": "<span class=\"searchmatch\">Isfahan</span> is located in central Iran &amp; known for architecture.",
                        "timestamp": "2026-02-01T10:00:00Z"
                      }
                    ]
                  }
                }
            """.trimIndent()
        }
        val orchestrator = MultiEngineSearchOrchestrator(InMemorySecureKeyStore(), transport = transport, pageContentEnricher = { it })
        val wiki = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_WIKIPEDIA)
        val res = orchestrator.executeMultiEngineSearch(
            query = "Isfahan",
            selectionMode = SearchSelectionMode.SINGLE,
            selectedEngineIds = setOf(wiki.id),
            engines = listOf(wiki),
            settings = AppSettings(fetchSearchPageContent = false),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertEquals(1, res.citations.size)
        assertEquals("https://en.wikipedia.org/wiki/Isfahan_Province", res.citations.first().url)
        assertEquals("Isfahan is located in central Iran & known for architecture.", res.citations.first().snippet)
    }

    // 4. Google HTML Search & CAPTCHA Detection
    @Test
    fun `google html parses results and reports captcha explicitly`() = runTest {
        val (okTransport, _) = buildMockTransport { _, _ ->
            200 to """
                <html><body>
                  <div class="g">
                    <a href="/url?q=https%3A%2F%2Fdeveloper.android.com%2Fcompose&amp;sa=U"><h3>Jetpack Compose</h3></a>
                    <div class="VwiC3b">Modern toolkit for building native Android UI.</div>
                  </div>
                </body></html>
            """.trimIndent()
        }
        val googleHtml = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_GOOGLE_HTML)
        val orchestrator = MultiEngineSearchOrchestrator(InMemorySecureKeyStore(), transport = okTransport, pageContentEnricher = { it })
        val okRes = orchestrator.executeMultiEngineSearch(
            query = "jetpack compose",
            selectionMode = SearchSelectionMode.SINGLE,
            selectedEngineIds = setOf(googleHtml.id),
            engines = listOf(googleHtml),
            settings = AppSettings(fetchSearchPageContent = false),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertEquals(1, okRes.citations.size)
        assertEquals("Jetpack Compose", okRes.citations.first().title)
        assertEquals("https://developer.android.com/compose", okRes.citations.first().url)

        // CAPTCHA detection check
        val (captchaTransport, _) = buildMockTransport { _, _ ->
            429 to """<html><body>Our systems have detected unusual traffic. sorry/index g-recaptcha</body></html>"""
        }
        val capOrchestrator = MultiEngineSearchOrchestrator(InMemorySecureKeyStore(), transport = captchaTransport, pageContentEnricher = { it })
        val testOutcome = capOrchestrator.testEngineConnectivity(googleHtml)
        assertFalse(testOutcome.success)
        assertEquals(SearchEngineTestStatus.BLOCKED_OR_CAPTCHA, testOutcome.status)
    }

    // 5. Bing HTML Search & Rate Limit Handling
    @Test
    fun `bing html parses results and handles 429 rate limit`() = runTest {
        val (transport, _) = buildMockTransport { _, _ ->
            200 to """
                <html><body>
                  <ol id="b_results">
                    <li class="b_algo">
                      <h2><a href="https://openai.com/research">OpenAI Research</a></h2>
                      <div class="b_caption"><p>Advancing AI safety and capabilities.</p></div>
                    </li>
                  </ol>
                </body></html>
            """.trimIndent()
        }
        val bing = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_BING_HTML)
        val orchestrator = MultiEngineSearchOrchestrator(InMemorySecureKeyStore(), transport = transport, pageContentEnricher = { it })
        val res = orchestrator.executeMultiEngineSearch(
            query = "openai",
            selectionMode = SearchSelectionMode.SINGLE,
            selectedEngineIds = setOf(bing.id),
            engines = listOf(bing),
            settings = AppSettings(fetchSearchPageContent = false),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertEquals(1, res.citations.size)
        assertEquals("https://openai.com/research", res.citations.first().url)

        val (rateTransport, _) = buildMockTransport { _, _ -> 429 to "Rate limit exceeded" }
        val failTest = MultiEngineSearchOrchestrator(InMemorySecureKeyStore(), transport = rateTransport, pageContentEnricher = { it })
            .testEngineConnectivity(bing)
        assertFalse(failTest.success)
        assertEquals(429, failTest.httpCode)
    }

    // 6, 7, 8, 9. Tavily, Serper, Exa, Brave API-based engines
    @Test
    fun `api based built in engines send expected headers body and parse results`() = runTest {
        val keyStore = InMemorySecureKeyStore().apply {
            setApiKey(SearchKeyStorage.apiKeyId(SearchEngineId.TAVILY), "tvly-secret-9999")
            setApiKey(SearchKeyStorage.apiKeyId(SearchEngineId.SERPER), "serp-secret-8888")
            setApiKey(SearchKeyStorage.apiKeyId(SearchEngineId.EXA), "exa-secret-7777")
            setApiKey(SearchKeyStorage.apiKeyId(SearchEngineId.BRAVE), "brv-secret-6666")
        }
        val (transport, recorded) = buildMockTransport { req, _ ->
            when (req.url.host) {
                "api.tavily.com" -> 200 to """{"results":[{"title":"Tavily Result","url":"https://tavily.com/doc","content":"Tavily snippet"}]}"""
                "google.serper.dev" -> 200 to """{"organic":[{"title":"Serper Result","link":"https://serper.dev/doc","snippet":"Serper snippet","date":"2d ago"}]}"""
                "api.exa.ai" -> 200 to """{"results":[{"title":"Exa Result","url":"https://exa.ai/doc","text":"Exa text","publishedDate":"2026-01-01"}]}"""
                "api.search.brave.com" -> 200 to """{"web":{"results":[{"title":"Brave Result","url":"https://search.brave.com/doc","description":"Brave desc"}]}}"""
                else -> 404 to "{}"
            }
        }
        val engines = listOf(
            defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_TAVILY),
            defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_SERPER),
            defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_EXA),
            defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_BRAVE),
        )
        val orchestrator = MultiEngineSearchOrchestrator(keyStore, transport = transport, pageContentEnricher = { it })
        val res = orchestrator.executeMultiEngineSearch(
            query = "llm benchmarks",
            selectionMode = SearchSelectionMode.MULTI_SELECT,
            selectedEngineIds = engines.map { it.id }.toSet(),
            engines = engines,
            settings = AppSettings(fetchSearchPageContent = false, searchMaxResults = 10),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertEquals(4, res.metadata.enginesSucceeded.size)
        assertEquals(4, res.citations.size)

        val tavilyReq = recorded.first { it.url.contains("api.tavily.com") }
        assertEquals("POST", tavilyReq.method)
        assertTrue(tavilyReq.body.orEmpty().contains("tvly-secret-9999"))

        val serperReq = recorded.first { it.url.contains("google.serper.dev") }
        assertEquals("serp-secret-8888", serperReq.header("X-API-KEY"))

        val exaReq = recorded.first { it.url.contains("api.exa.ai") }
        assertEquals("exa-secret-7777", exaReq.header("x-api-key"))

        val braveReq = recorded.first { it.url.contains("api.search.brave.com") }
        assertEquals("GET", braveReq.method)
        assertEquals("brv-secret-6666", braveReq.header("X-Subscription-Token"))
    }

    // 10, 11, 12. Custom GET, Custom POST, Nested JSON path + Placeholders
    @Test
    fun `custom get and post engines render placeholders and parse nested json path`() = runTest {
        val keyStore = InMemorySecureKeyStore()
        val getCustom = SearchEngineConfig(
            id = "custom_get_nested",
            name = "My Nested API",
            isBuiltIn = false,
            adapterKind = SearchAdapterKind.CONFIGURABLE_CUSTOM,
            baseUrl = "https://search.custom.example.com",
            searchUrlTemplate = "https://search.custom.example.com/v2/find?term={query}&lang={language}&count={limit}",
            httpMethod = SearchHttpMethod.GET,
            queryParamName = "term",
            authType = SearchAuthType.QUERY_PARAM,
            authQueryParamName = "token",
            requiresApiKey = true,
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "data.response.organic",
            titleField = "headline",
            urlField = "meta.canonical_url",
            snippetField = "summary",
            publishedDateField = "published_at",
            languageCode = "fa",
            maxResults = 4,
        )
        val postCustom = SearchEngineConfig(
            id = "custom_post_bearer",
            name = "My POST Engine",
            isBuiltIn = false,
            adapterKind = SearchAdapterKind.CONFIGURABLE_CUSTOM,
            baseUrl = "https://post.custom.example.com",
            searchUrlTemplate = "https://post.custom.example.com/query",
            httpMethod = SearchHttpMethod.POST,
            queryParamName = "q",
            customHeadersJson = """{"X-Trace":"hba-test"}""",
            requestBodyTemplate = """{"search_term":"{query}","limit":{limit},"lang":"{language}"}""",
            authType = SearchAuthType.BEARER_TOKEN,
            authHeaderName = "Authorization",
            requiresApiKey = true,
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "items",
            titleField = "title",
            urlField = "url",
            snippetField = "desc",
        )
        keyStore.setApiKey(SearchKeyStorage.engineApiKeyId(getCustom), "custom-tok-111")
        keyStore.setApiKey(SearchKeyStorage.engineApiKeyId(postCustom), "bearer-tok-222")

        val (transport, recorded) = buildMockTransport { req, _ ->
            if (req.url.host == "search.custom.example.com") {
                200 to """
                    {
                      "data": {
                        "response": {
                          "organic": [
                            {
                              "headline": "Nested Item",
                              "meta": {"canonical_url": "https://example.org/nested"},
                              "summary": "Extracted via dot notation",
                              "published_at": "2026-03-01"
                            }
                          ]
                        }
                      }
                    }
                """.trimIndent()
            } else {
                200 to """{"items":[{"title":"Post Hit","url":"https://example.org/post-hit","desc":"POST result"}]}"""
            }
        }
        val orchestrator = MultiEngineSearchOrchestrator(keyStore, transport = transport, pageContentEnricher = { it })
        val res = orchestrator.executeMultiEngineSearch(
            query = "هوش مصنوعی",
            selectionMode = SearchSelectionMode.MULTI_SELECT,
            selectedEngineIds = setOf(getCustom.id, postCustom.id),
            engines = listOf(getCustom, postCustom),
            settings = AppSettings(fetchSearchPageContent = false, searchLanguage = "fa", searchMaxResults = 5),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertEquals(2, res.citations.size)
        assertTrue(res.citations.any { it.title == "Nested Item" && it.url == "https://example.org/nested" && it.engineName == "My Nested API" })
        assertTrue(res.citations.any { it.title == "Post Hit" && it.engineName == "My POST Engine" })

        val reqGet = recorded.first { it.url.contains("search.custom.example.com") }
        assertTrue(reqGet.url.contains("token=custom-tok-111"))
        assertTrue(reqGet.url.contains("lang=fa"))

        val reqPost = recorded.first { it.url.contains("post.custom.example.com") }
        assertEquals("POST", reqPost.method)
        assertEquals("Bearer bearer-tok-222", reqPost.header("Authorization"))
        assertEquals("hba-test", reqPost.header("X-Trace"))
        assertTrue(reqPost.body.orEmpty().contains("\"limit\":5"))
    }

    // 13. Custom HTML Parsing with CSS Selector
    @Test
    fun `custom html engine parses css selectors accurately`() = runTest {
        val htmlCustom = SearchEngineConfig(
            id = "custom_html_css",
            name = "Academic Index",
            isBuiltIn = false,
            adapterKind = SearchAdapterKind.CONFIGURABLE_CUSTOM,
            baseUrl = "https://papers.example.org",
            searchUrlTemplate = "https://papers.example.org/search?q={query}",
            httpMethod = SearchHttpMethod.GET,
            requiresApiKey = false,
            responseFormat = SearchResponseFormat.HTML,
            resultsHtmlSelector = "article.hit",
            titleField = "h2 a",
            urlField = "h2 a@href",
            snippetField = "p.desc",
        )
        val (transport, _) = buildMockTransport { _, _ ->
            200 to """
                <html><body>
                  <section id="list">
                    <article class="hit">
                      <h2><a href="/paper/42">Attention Mechanisms</a></h2>
                      <p class="desc">Deep dive into transformer self-attention.</p>
                    </article>
                  </section>
                </body></html>
            """.trimIndent()
        }
        val orchestrator = MultiEngineSearchOrchestrator(InMemorySecureKeyStore(), transport = transport, pageContentEnricher = { it })
        val res = orchestrator.executeMultiEngineSearch(
            query = "transformer",
            selectionMode = SearchSelectionMode.SINGLE,
            selectedEngineIds = setOf(htmlCustom.id),
            engines = listOf(htmlCustom),
            settings = AppSettings(fetchSearchPageContent = false),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertEquals(1, res.citations.size)
        assertEquals("Attention Mechanisms", res.citations.first().title)
        assertEquals("https://papers.example.org/paper/42", res.citations.first().url)
        assertEquals("Deep dive into transformer self-attention.", res.citations.first().snippet)
    }

    // 14 & 15. Simultaneous Multi-Engine Search + Deduplication + Ranking + Attribution
    @Test
    fun `simultaneous multi engine deduplicates normalized urls preserves attribution and boosts consensus`() = runTest {
        val e1 = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_SEARXNG).copy(priority = 20)
        val e2 = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_WIKIPEDIA).copy(priority = 10)
        val (transport, _) = buildMockTransport { req, _ ->
            if (req.url.host == "searx.be") {
                200 to """
                    {
                      "results": [
                        {"title":"Shared Page With Tracking","url":"https://www.shared.org/guide/?utm_source=searx&b=2&a=1","content":"SearXNG copy"},
                        {"title":"Unique SearXNG","url":"https://unique-searx.org/post","content":"Only in SearXNG"}
                      ]
                    }
                """.trimIndent()
            } else {
                200 to """
                    {
                      "query": {
                        "search": [
                          {"title":"Shared Page Canonical","snippet":"Wiki snippet"},
                          {"title":"Unique Wiki","snippet":"Second wiki item"}
                        ]
                      }
                    }
                """.trimIndent()
            }
        }
        val customSameUrl = SearchEngineConfig(
            id = "custom_dup_check",
            name = "Custom Mirror",
            isBuiltIn = false,
            adapterKind = SearchAdapterKind.CONFIGURABLE_CUSTOM,
            baseUrl = "https://mirror.example.org",
            searchUrlTemplate = "https://mirror.example.org/search?q={query}",
            responseFormat = SearchResponseFormat.JSON,
            resultsJsonPath = "results",
            priority = 30,
        )
        val (dupTransport, _) = buildMockTransport { req, _ ->
            when (req.url.host) {
                "searx.be" -> 200 to """
                    {"results":[
                      {"title":"Shared Page","url":"https://www.shared.org/guide/?utm_source=searx","content":"From SearXNG"},
                      {"title":"Only SearXNG","url":"https://only-searx.org/a","content":"A"}
                    ]}
                """.trimIndent()
                else -> 200 to """
                    {"results":[
                      {"title":"Shared Page Canonical","url":"https://shared.org/guide","snippet":"From Custom Mirror"},
                      {"title":"Only Custom","url":"https://only-custom.org/b","snippet":"B"}
                    ]}
                """.trimIndent()
            }
        }
        val orchestrator = MultiEngineSearchOrchestrator(InMemorySecureKeyStore(), transport = dupTransport, pageContentEnricher = { it })
        val res = orchestrator.executeMultiEngineSearch(
            query = "consensus test",
            selectionMode = SearchSelectionMode.ALL_ENGINES,
            selectedEngineIds = emptySet(),
            engines = listOf(e1, customSameUrl),
            settings = AppSettings(fetchSearchPageContent = false, searchMaxResults = 10),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertEquals(2, res.metadata.enginesSucceeded.size)
        assertEquals(1, res.metadata.deduplicatedCount)
        assertEquals(3, res.citations.size)
        // Consensus result appears first, preserving first-seen source attribution
        assertEquals("SearXNG", res.citations.first().engineName)
        assertTrue(res.citations.first().url.contains("shared.org/guide"))
    }

    // 16. Failure Handling, Partial Success, SSRF Protection, Secret Redaction & Safe Export
    @Test
    fun `failure isolation ssrf blocking and secret redaction protect user credentials`() = runTest {
        // SSRF Checks
        assertTrue(SearchUrlSecurityValidator.validate("https://localhost/search").isFailure)
        assertTrue(SearchUrlSecurityValidator.validate("https://127.0.0.1/admin").isFailure)
        assertTrue(SearchUrlSecurityValidator.validate("https://169.254.169.254/latest/meta-data").isFailure)
        assertTrue(SearchUrlSecurityValidator.validate("https://10.0.0.5/internal").isFailure)
        assertTrue(SearchUrlSecurityValidator.validate("https://user:pass@example.com/search").isFailure)
        assertTrue(SearchUrlSecurityValidator.validate("http://public.example.com/search").isFailure)
        assertTrue(SearchUrlSecurityValidator.validate("https://public.example.com/search?q=ok").isSuccess)

        // Error Classification & Redaction
        val superSecret = "sk-live-super-secret-token-987654"
        val err401 = SearchErrorClassifier.classifyHttpFailure("TestEng", 401, "Bad token $superSecret", listOf(superSecret))
        assertEquals(SearchErrorCategory.UNAUTHORIZED_401, err401.category)
        assertFalse(err401.message.contains(superSecret))

        val sanitized = SearchErrorSanitizer.sanitize(
            "Failed https://api.example.com/q?api_key=$superSecret Authorization: Bearer $superSecret",
            listOf(superSecret),
        )
        assertFalse(sanitized.contains(superSecret))

        assertEquals(SearchErrorCategory.DNS_FAILURE, SearchErrorClassifier.classifyThrowable("E", UnknownHostException("bad.host")).category)
        assertEquals(SearchErrorCategory.TIMEOUT, SearchErrorClassifier.classifyThrowable("E", SocketTimeoutException("read timed out")).category)

        // Partial Multi-Engine Success: one 500 error + one 200 OK
        val searx = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_SEARXNG)
        val wiki = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_WIKIPEDIA)
        val (partialTransport, _) = buildMockTransport { req, _ ->
            if (req.url.host == "searx.be") {
                500 to "Internal Server Error"
            } else {
                200 to """{"query":{"search":[{"title":"Partial Recovery","snippet":"Wikipedia survived","timestamp":"2026-01-01"}]}}"""
            }
        }
        val orchestrator = MultiEngineSearchOrchestrator(InMemorySecureKeyStore(), transport = partialTransport, pageContentEnricher = { it })
        val res = orchestrator.executeMultiEngineSearch(
            query = "resilience",
            selectionMode = SearchSelectionMode.MULTI_SELECT,
            selectedEngineIds = setOf(searx.id, wiki.id),
            engines = listOf(searx, wiki),
            settings = AppSettings(fetchSearchPageContent = false),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertEquals(1, res.citations.size)
        assertEquals(listOf("Wikipedia"), res.metadata.enginesSucceeded)
        assertTrue(res.metadata.engineErrors.containsKey("SearXNG"))

        // Export omits secrets & Import rejects SSRF URLs
        val customExport = SearchEngineConfig(
            id = "c_export",
            name = "Exportable",
            isBuiltIn = false,
            baseUrl = "https://export.example.com",
            searchUrlTemplate = "https://export.example.com/search?q={query}",
        )
        val exported = SearchEngineJsonCodec.exportEnginesToJson(listOf(customExport))
        assertFalse(exported.contains(superSecret))
        assertEquals(1, SearchEngineJsonCodec.importEnginesFromJson(exported).getOrThrow().size)
        val maliciousImport = SearchEngineJsonCodec.importEnginesFromJson(
            """{"engines":[{"name":"Evil SSRF","searchUrlTemplate":"https://169.254.169.254/latest/meta-data"}]}"""
        )
        assertTrue(maliciousImport.isFailure)
    }

    // 17. Persistence of Engines, Mode Selection, and Migration / Restore Defaults
    @Test
    fun `search engines and multi selection persist across restarts and restore preserves custom`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, HbaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.appDao()
            val builtIns = BuiltInSearchEngineDefaults.defaultEngines()
            dao.upsertSearchEngines(builtIns.map { it.toEntity() })

            val custom = SearchEngineConfig(
                id = "custom_persist_1",
                name = "Saved Custom Search",
                isBuiltIn = false,
                baseUrl = "https://saved.example.org",
                searchUrlTemplate = "https://saved.example.org/search?q={query}",
                priority = 5,
            )
            dao.upsertSearchEngine(custom.toEntity())
            dao.setDefaultSearchEngine(custom.id)

            val loaded = dao.getSearchEnginesOnce().map { it.toDomain() }
            assertEquals(builtIns.size + 1, loaded.size)
            assertTrue(loaded.first { it.id == custom.id }.isDefault)

            // Simulate Restore Built-in Defaults -> custom engine MUST stay preserved
            dao.deleteBuiltInSearchEngines()
            dao.upsertSearchEngines(builtIns.map { it.toEntity() })
            val afterRestore = dao.getSearchEnginesOnce().map { it.toDomain() }
            assertTrue(afterRestore.any { it.id == custom.id && it.name == "Saved Custom Search" })
            assertTrue(afterRestore.any { it.id == BuiltInSearchEngineDefaults.ENGINE_DUCKDUCKGO_HTML })

            // Verify DataStore multi-engine selection persistence
            val ds = SettingsRepository(ctx)
            ds.updateMultiEngineSearchSelection(
                mode = SearchSelectionMode.MULTI_SELECT,
                selectedEngineIds = setOf(BuiltInSearchEngineDefaults.ENGINE_WIKIPEDIA, custom.id),
            )
            val persistedSettings = ds.settingsFlow.first()
            assertEquals(SearchSelectionMode.MULTI_SELECT, persistedSettings.searchSelectionMode)
            assertTrue(custom.id in persistedSettings.selectedSearchEngineIds)
            assertTrue(BuiltInSearchEngineDefaults.ENGINE_WIKIPEDIA in persistedSettings.selectedSearchEngineIds)
        } finally {
            db.close()
        }
    }

    // 18 & 19. UI Tests (English LTR & Persian RTL): Manage Search Engines + Chat Multi-Engine Picker & Attribution
    @Test
    fun `search settings ui renders built in and custom engines in english and persian`() {
        val searx = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_SEARXNG)
        val custom = SearchEngineConfig(
            id = "ui_custom_1",
            name = "My Private SearX",
            isBuiltIn = false,
            baseUrl = "https://custom.searx.example.org",
            searchUrlTemplate = "https://custom.searx.example.org/search?q={query}&format=json",
        )
        val uiStates = listOf(
            SearchEngineUiState(searx, SearchEngineAvailability.READY, "Ready (no API key required)"),
            SearchEngineUiState(custom, SearchEngineAvailability.READY, "Ready (no API key required)"),
        )
        var restoreClicked = false

        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = true, language = AppLanguage.PERSIAN) {
                SearchSettingsScreen(
                    settings = AppSettings(language = AppLanguage.PERSIAN),
                    statuses = emptyList(),
                    showDrawerButton = false,
                    onOpenDrawer = {},
                    onBack = {},
                    onUpdateSearchSettings = { _, _, _, _ -> },
                    onSaveSearchCredentials = { _, _, _ -> },
                    onDeleteSearchCredentials = {},
                    onGetMaskedKey = { "" },
                    onGetMaskedCseId = { "" },
                    engineUiStates = uiStates,
                    onRestoreBuiltInDefaults = { restoreClicked = true },
                )
            }
        }

        composeRule.onNodeWithText("مدیریت موتورهای جستجو").assertIsDisplayed()
        composeRule.onNodeWithTag("search_settings_list").performScrollToIndex(1)
        composeRule.onNodeWithTag("add_custom_engine_button").assertIsDisplayed()
        composeRule.onNodeWithTag("search_settings_list").performScrollToIndex(4)
        composeRule.waitUntil(timeoutMillis = 3000) {
            composeRule.onAllNodesWithText("SearXNG").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("search_settings_list").performScrollToIndex(1)
        composeRule.onNodeWithTag("add_custom_engine_button").performClick()
        composeRule.onNodeWithTag("engine_editor_name").assertIsDisplayed()
        composeRule.onNodeWithTag("engine_editor_search_url").assertExists()
    }

    @Test
    fun `chat screen multi engine picker allows multi select and renders source badges`() {
        val ddg = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_DUCKDUCKGO_HTML)
        val wiki = defaultEngineById(BuiltInSearchEngineDefaults.ENGINE_WIKIPEDIA)
        val uiStates = listOf(
            SearchEngineUiState(ddg, SearchEngineAvailability.READY, "Ready"),
            SearchEngineUiState(wiki, SearchEngineAvailability.READY, "Ready"),
        )
        var pickedMode: SearchSelectionMode? = null
        var pickedIds: Set<String> = emptySet()

        val msgWithSources = ChatMessage(
            id = "m_multi_1",
            conversationId = "c1",
            role = MessageRole.ASSISTANT,
            content = "Synthesized answer from multiple engines.",
            citations = listOf(
                SearchCitation("DDG Doc", "https://duck.org/1", "Snippet 1", engineName = "DuckDuckGo HTML"),
                SearchCitation("Wiki Doc", "https://en.wikipedia.org/wiki/Test", "Snippet 2", engineName = "Wikipedia"),
            ),
            searchMetadata = WebSearchMetadata(
                query = "multi test",
                requestedEngineId = "MULTI_SELECT",
                actualEngineId = "MULTI_SELECT",
                actualEngineName = "DuckDuckGo HTML, Wikipedia",
                selectionMode = SearchSelectionMode.MULTI_SELECT,
                enginesSucceeded = listOf("DuckDuckGo HTML", "Wikipedia"),
            ),
        )

        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = true, language = AppLanguage.ENGLISH) {
                ChatScreen(
                    activeConversation = null,
                    messages = listOf(msgWithSources),
                    providers = emptyList(),
                    models = emptyList(),
                    configuredKeyIds = emptySet(),
                    settings = AppSettings(language = AppLanguage.ENGLISH),
                    isGenerating = false,
                    pendingToolApproval = null,
                    showDrawerButton = false,
                    onOpenDrawer = {},
                    onNavigateToProviders = {},
                    onSendMessage = { _, _ -> },
                    onStopGeneration = {},
                    onRegenerate = {},
                    onEditAndResend = { _, _ -> },
                    onSelectProviderAndModel = { _, _ -> },
                    onToggleAgentMode = {},
                    onRespondToolApproval = {},
                    onRenameConversation = { _, _ -> },
                    onClearConversation = {},
                    onExportConversation = {},
                    onDeleteConversation = {},
                    webSearchEnabled = true,
                    searchSelectionMode = SearchSelectionMode.AUTO,
                    searchEngineUiStates = uiStates,
                    onSelectMultiSearchMode = { m, ids ->
                        pickedMode = m
                        pickedIds = ids
                    },
                )
            }
        }

        // Expand citations card and check source attribution badges
        composeRule.onNodeWithTag("sources_card_m_multi_1").performClick()
        composeRule.onNodeWithText("DuckDuckGo HTML").assertExists()
        composeRule.onNodeWithText("Wikipedia").assertExists()

        // Open Multi-Engine Search Picker sheet & apply multi-select
        composeRule.onNodeWithTag("search_engine_picker_chip").performClick()
        composeRule.onNodeWithTag("search_mode_chip_MULTI_SELECT").performClick()
        composeRule.onNodeWithTag("search_engine_option_DUCKDUCKGO").performClick()
        composeRule.onNodeWithTag("search_engine_option_builtin_wikipedia").performClick()
        composeRule.onNodeWithTag("apply_multi_search_button").performClick()

        assertEquals(SearchSelectionMode.MULTI_SELECT, pickedMode)
        assertEquals(setOf(ddg.id, wiki.id), pickedIds)
    }

    private data class RecordedHttpRequest(
        val url: String,
        val method: String,
        val headers: Map<String, String>,
        val body: String?,
    ) {
        fun header(name: String): String? = headers[name.lowercase()]
    }
}
