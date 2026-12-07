package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import com.example.chat.ChatContextBuilder
import com.example.core.security.InMemorySecureKeyStore
import com.example.core.time.DeviceTimeService
import com.example.core.utilities.FileExtractionService
import com.example.data.local.EntityMappers.toDomain
import com.example.data.local.EntityMappers.toEntity
import com.example.data.local.HbaDatabase
import com.example.domain.model.AgentSettings
import com.example.domain.model.AiModelInfo
import com.example.domain.model.ApiProtocol
import com.example.domain.model.AppSettings
import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.DeviceTimeContext
import com.example.domain.model.MessageAttachment
import com.example.domain.model.MessageRole
import com.example.domain.model.AttachmentType
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ReasoningConfiguration
import com.example.domain.model.ReasoningEffort
import com.example.domain.model.ReasoningMetadata
import com.example.domain.model.ReasoningSupportLevel
import com.example.domain.model.SearchCitation
import com.example.domain.model.SearchEngineAvailability
import com.example.domain.model.SearchEngineId
import com.example.domain.model.SearchEngineStatusInfo
import com.example.domain.model.WebSearchMetadata
import com.example.localization.AppLanguage
import com.example.reasoning.ReasoningCapabilityManager
import com.example.search.SearchEngineSelector
import com.example.search.SearchKeyStorage
import com.example.search.SearchProviderInterface
import com.example.search.SearchQueryRequest
import com.example.search.WebSearchManager
import com.example.search.providers.BingSearchProvider
import com.example.search.providers.BraveSearchProvider
import com.example.search.providers.CustomSearchProvider
import com.example.search.providers.DuckDuckGoSearchProvider
import com.example.search.providers.ExaSearchProvider
import com.example.search.providers.GoogleCustomSearchProvider
import com.example.search.providers.PerplexitySearchProvider
import com.example.search.providers.SerpApiSearchProvider
import com.example.search.providers.SerperSearchProvider
import com.example.search.providers.TavilySearchProvider
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.SearchSettingsScreen
import com.example.ui.theme.HbaPersianAiTheme
import kotlinx.coroutines.test.runTest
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
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdvancedFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `file extraction parses docx xlsx csv code and warns on binary`() {
        // Synthetic minimal DOCX zip
        val docxBytes = buildZipBytes(
            "word/document.xml" to """
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:body>
                    <w:p><w:r><w:t>Hello HBA</w:t></w:r></w:p>
                    <w:p><w:r><w:t>Persian Test فارسی</w:t></w:r></w:p>
                  </w:body>
                </w:document>
            """.trimIndent()
        )
        val docxAtt = FileExtractionService.extractFromBytes(
            fileName = "report.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            bytes = docxBytes,
        )
        assertEquals("DOCX", docxAtt.formatLabel)
        assertTrue(docxAtt.extractedText.orEmpty().contains("Hello HBA"))
        assertTrue(docxAtt.extractedText.orEmpty().contains("Persian Test فارسی"))
        assertNull(docxAtt.extractionWarning)

        // Synthetic minimal XLSX zip
        val xlsxBytes = buildZipBytes(
            "xl/sharedStrings.xml" to """
                <sst><si><t>Product</t></si><si><t>Price</t></si><si><t>Gold</t></si></sst>
            """.trimIndent(),
            "xl/worksheets/sheet1.xml" to """
                <worksheet><sheetData>
                  <row><c t="s"><v>0</v></c><c t="s"><v>1</v></c></row>
                  <row><c t="s"><v>2</v></c><c><v>199</v></c></row>
                </sheetData></worksheet>
            """.trimIndent(),
        )
        val xlsxAtt = FileExtractionService.extractFromBytes(
            fileName = "prices.xlsx",
            mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            bytes = xlsxBytes,
        )
        assertEquals("XLSX", xlsxAtt.formatLabel)
        assertTrue(xlsxAtt.extractedText.orEmpty().contains("Product | Price"))
        assertTrue(xlsxAtt.extractedText.orEmpty().contains("Gold | 199"))

        // CSV summary
        val csvAtt = FileExtractionService.extractFromBytes(
            fileName = "metrics.csv",
            mimeType = "text/csv",
            bytes = "name,score\nalpha,98\nbeta,95\n".toByteArray(),
        )
        assertEquals("CSV", csvAtt.formatLabel)
        assertTrue(csvAtt.extractedText.orEmpty().contains("3 non-empty rows"))

        // Unsupported binary format produces clear warning
        val binAtt = FileExtractionService.extractFromBytes(
            fileName = "archive.bin",
            mimeType = "application/octet-stream",
            bytes = byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x00, 0x7F),
        )
        assertEquals("BIN", binAtt.formatLabel)
        assertNull(binAtt.extractedText)
        assertNotNull(binAtt.extractionWarning)
        assertTrue(binAtt.extractionWarning!!.contains("Unsupported binary format"))
    }

    @Test
    fun `device time service captures accurate DST-aware local and UTC time`() {
        val nyTz = TimeZone.getTimeZone("America/New_York")
        // 2026-01-15T17:00:00Z -> Winter EST (UTC-05:00)
        val winterMs = 1768496400_000L
        val winterCtx = DeviceTimeService(
            clockMillisProvider = { winterMs },
            timeZoneProvider = { nyTz },
            localeProvider = { Locale.US },
        ).captureCurrentTimeContext()
        assertEquals("2026-01-15", winterCtx.localDate)
        assertEquals("12:00:00", winterCtx.localTime)
        assertEquals("America/New_York", winterCtx.timeZoneId)
        assertEquals("UTC-05:00", winterCtx.utcOffset)
        assertFalse(winterCtx.isDstActive)

        // 2026-07-15T17:00:00Z -> Summer EDT (UTC-04:00)
        val summerMs = 1784134800_000L
        val summerCtx = DeviceTimeService(
            clockMillisProvider = { summerMs },
            timeZoneProvider = { nyTz },
            localeProvider = { Locale.US },
        ).captureCurrentTimeContext()
        assertEquals("2026-07-15", summerCtx.localDate)
        assertEquals("13:00:00", summerCtx.localTime)
        assertEquals("UTC-04:00", summerCtx.utcOffset)
        assertTrue(summerCtx.isDstActive)
        assertTrue(summerCtx.jalaliDate.startsWith("1405/"))

        // Invalid clock handles error cleanly
        val brokenCtx = DeviceTimeService(clockMillisProvider = { -1L }).captureCurrentTimeContext()
        assertNotNull(brokenCtx.unavailableReason)
    }

    @Test
    fun `search engine parsers extract citations cleanly across all providers`() {
        val tavily = TavilySearchProvider().parseResponse(
            """{"results":[{"title":"Tavily Doc","url":"https://tavily.com/doc","content":"Fast search","published_date":"2026-01-01"}]}"""
        )
        assertEquals("Tavily Doc", tavily.single().title)
        assertEquals("https://tavily.com/doc", tavily.single().url)

        val brave = BraveSearchProvider().parseResponse(
            """{"web":{"results":[{"title":"Brave Res","url":"https://search.brave.com","description":"Private web","age":"2 days ago"}]}}"""
        )
        assertEquals("Brave Res", brave.single().title)

        val bing = BingSearchProvider().parseResponse(
            """{"webPages":{"value":[{"name":"Bing Res","url":"https://bing.com","snippet":"Bing web","dateLastCrawled":"2026-02-01T00:00:00Z"}]}}"""
        )
        assertEquals("Bing Res", bing.single().title)

        val exa = ExaSearchProvider().parseResponse(
            """{"results":[{"title":"Exa Paper","url":"https://exa.ai/paper","text":"Neural search","publishedDate":"2026-03-01"}]}"""
        )
        assertEquals("Exa Paper", exa.single().title)

        val googleCse = GoogleCustomSearchProvider().parseResponse(
            """{"items":[{"title":"Google CSE","link":"https://developers.google.com","snippet":"Official API"}]}"""
        )
        assertEquals("Google CSE", googleCse.single().title)

        val serper = SerperSearchProvider().parseResponse(
            """{"organic":[{"title":"Serper Res","link":"https://serper.dev","snippet":"Google SERP"}]}"""
        )
        assertEquals("Serper Res", serper.single().title)

        val serpApi = SerpApiSearchProvider().parseResponse(
            """{"organic_results":[{"title":"SerpAPI Res","link":"https://serpapi.com","snippet":"Parsed SERP"}]}"""
        )
        assertEquals("SerpAPI Res", serpApi.single().title)

        val perplexity = PerplexitySearchProvider().parseResponse(
            """{"choices":[{"message":{"content":"Answer"}}],"citations":["https://example.org/p"]}"""
        )
        assertEquals("https://example.org/p", perplexity.single().url)

        val ddg = DuckDuckGoSearchProvider().parseResponse(
            """{"Heading":"Kotlin","AbstractText":"Modern language","AbstractURL":"https://kotlinlang.org","RelatedTopics":[{"Text":"Coroutines - Async","FirstURL":"https://kotlinlang.org/coroutines"}]}""",
            maxResults = 5,
        )
        assertEquals(2, ddg.size)
        assertEquals("https://kotlinlang.org", ddg.first().url)

        val custom = CustomSearchProvider().parseResponse(
            """{"results":[{"title":"SearXNG Hit","url":"https://searx.example/hit","content":"Self-hosted"}]}"""
        )
        assertEquals("SearXNG Hit", custom.single().title)
    }

    @Test
    fun `search selector readiness and web search manager automatic fallback work accurately`() = runTest {
        val keyStore = InMemorySecureKeyStore()
        keyStore.setApiKey(SearchKeyStorage.apiKeyId(SearchEngineId.TAVILY), "tvly-test-key")
        keyStore.setApiKey(SearchKeyStorage.apiKeyId(SearchEngineId.GOOGLE_CSE), "g-key")
        val selector = SearchEngineSelector(keyStore)

        val geminiProv = ProviderConfig("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta", ApiProtocol.GOOGLE_GEMINI, "gemini-2.5-flash")
        val statuses = selector.evaluateAllStatuses(
            customSearchUrl = "",
            activeProvider = geminiProv,
            activeModelId = "gemini-2.5-flash",
            configuredProviderKeyIds = setOf("gemini"),
        )
        assertEquals(SearchEngineAvailability.READY, statuses.first { it.engineId == SearchEngineId.TAVILY }.availability)
        assertEquals(SearchEngineAvailability.READY, statuses.first { it.engineId == SearchEngineId.DUCKDUCKGO }.availability)
        assertEquals(SearchEngineAvailability.READY, statuses.first { it.engineId == SearchEngineId.PROVIDER_NATIVE }.availability)
        // Google CSE has key without cx ID -> still REQUIRES_CREDENTIALS
        assertEquals(SearchEngineAvailability.REQUIRES_CREDENTIALS, statuses.first { it.engineId == SearchEngineId.GOOGLE_CSE }.availability)

        val failingTavily = object : SearchProviderInterface {
            override val engineId = SearchEngineId.TAVILY
            override val displayName = "Tavily"
            override suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>> =
                Result.failure(IllegalStateException("Simulated timeout"))
        }
        val workingDdg = object : SearchProviderInterface {
            override val engineId = SearchEngineId.DUCKDUCKGO
            override val displayName = "DuckDuckGo"
            override suspend fun search(request: SearchQueryRequest): Result<List<SearchCitation>> =
                Result.success(listOf(SearchCitation("Fallback Result", "https://duckduckgo.com/?q=test", "Snippet", engineName = "DuckDuckGo")))
        }

        val manager = WebSearchManager(
            keyStore = keyStore,
            selector = selector,
            providers = listOf(failingTavily, workingDdg),
        )
        val result = manager.executeSearch(
            query = "kotlin compose",
            requestedEngine = SearchEngineId.TAVILY,
            settings = AppSettings(searchFallbackEnabled = true, fetchSearchPageContent = false),
            activeProvider = null,
            activeModelId = null,
            configuredProviderKeyIds = emptySet(),
        )
        assertEquals(SearchEngineId.DUCKDUCKGO.name, result.metadata.actualEngineId)
        assertTrue(result.metadata.usedFallback)
        assertEquals(1, result.citations.size)
        assertTrue(result.metadata.errorMessage.orEmpty().contains("Fallback used"))
    }

    @Test
    fun `reasoning capability manager detects supported vs unsupported models honestly`() = runTest {
        val manager = ReasoningCapabilityManager()
        val openai = ProviderConfig("openai", "OpenAI", "https://api.openai.com/v1", ApiProtocol.OPENAI_COMPATIBLE, "gpt-4o-mini")
        val anthropic = ProviderConfig("anthropic", "Anthropic", "https://api.anthropic.com/v1", ApiProtocol.ANTHROPIC_MESSAGES, "claude-sonnet-4-20250514")
        val gemini = ProviderConfig("gemini", "Gemini", "https://generativelanguage.googleapis.com/v1beta", ApiProtocol.GOOGLE_GEMINI, "gemini-2.5-pro")
        val deepseek = ProviderConfig("deepseek", "DeepSeek", "https://api.deepseek.com/v1", ApiProtocol.OPENAI_COMPATIBLE, "deepseek-reasoner")

        val unsupportedCap = manager.inspectCapability(openai, "gpt-4o-mini", null)
        assertFalse(unsupportedCap.supportsReasoning)
        assertEquals(ReasoningSupportLevel.UNSUPPORTED, unsupportedCap.supportLevel)

        val (effCfg, meta) = manager.buildMetadata(
            config = ReasoningConfiguration(enabled = true, effort = ReasoningEffort.MAXIMUM),
            provider = openai,
            modelId = "gpt-4o-mini",
            modelInfo = null,
        )
        assertFalse(effCfg.enabled)
        assertFalse(meta.applied)
        assertTrue(meta.requested)

        assertTrue(manager.inspectCapability(openai, "o3-mini", null).supportsReasoning)
        assertTrue(manager.inspectCapability(anthropic, "claude-sonnet-4-20250514", null).supportsReasoning)
        assertTrue(manager.inspectCapability(gemini, "gemini-2.5-pro", null).supportsReasoning)
        assertEquals(ReasoningSupportLevel.MODEL_FIXED, manager.inspectCapability(deepseek, "deepseek-reasoner", null).supportLevel)

        val keyStore = InMemorySecureKeyStore()
        keyStore.setApiKey("openai", "sk-openai")
        keyStore.setApiKey("deepseek", "sk-ds")
        val smart = manager.selectBestReasoningCandidate(
            allProviders = listOf(openai, deepseek),
            allModels = listOf(
                AiModelInfo("gpt-4o-mini", "gpt-4o-mini", "openai", "OpenAI"),
                AiModelInfo("deepseek-reasoner", "deepseek-reasoner", "deepseek", "DeepSeek"),
            ),
            keyStore = keyStore,
            preferredProviderId = "openai",
            preferredModelId = "gpt-4o-mini",
        )
        assertNotNull(smart)
        assertEquals("deepseek-reasoner", smart!!.modelId)
    }

    @Test
    fun `chat context builder and room db roundtrip preserve citations time and reasoning metadata`() = runTest {
        val tc = DeviceTimeContext(
            localDate = "2026-04-10",
            localTime = "14:25:00",
            timeZoneId = "Asia/Tehran",
            utcOffset = "UTC+03:30",
            utcTimestampIso = "2026-04-10T10:55:00Z",
            localeTag = "fa-IR",
            jalaliDate = "1405/01/21",
        )
        val citations = listOf(
            SearchCitation("Test Result", "https://example.com/news", "Breaking summary", "2026-04-10", "Full page excerpt", "Tavily")
        )
        val searchMeta = WebSearchMetadata("latest release", "AUTOMATIC", "TAVILY", "Tavily")
        val reasoningMeta = ReasoningMetadata(requested = true, effort = ReasoningEffort.HIGH, applied = false, note = "Model does not support reasoning.")

        val prompt = ChatContextBuilder.buildSystemPrompt(
            agentSettings = AgentSettings(),
            timeContext = tc,
            searchCitations = citations,
            searchMetadata = searchMeta,
            attachments = listOf(
                MessageAttachment("a1", "old.bin", "application/octet-stream", AttachmentType.DOCUMENT, extractionWarning = "Unsupported binary")
            ),
            reasoningMetadata = reasoningMeta,
        )
        assertTrue(prompt.contains("[DEVICE SYSTEM CLOCK CONTEXT]"))
        assertTrue(prompt.contains("Asia/Tehran (UTC+03:30"))
        assertTrue(prompt.contains("NOT online-verified"))
        assertTrue(prompt.contains("[WEB SEARCH CONTEXT]"))
        assertTrue(prompt.contains("https://example.com/news"))
        assertTrue(prompt.contains("[ATTACHMENT LIMITATION NOTES]"))
        assertTrue(prompt.contains("[REASONING MODE NOTICE]"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = HbaDatabase.createInMemory(context)
        val dao = db.appDao()
        dao.upsertConversationSafe(Conversation(id = "c1", title = "Search & Time").toEntity())
        val msg = ChatMessage(
            id = "m1",
            conversationId = "c1",
            role = MessageRole.ASSISTANT,
            content = "Here are the search results.",
            citations = citations,
            searchMetadata = searchMeta,
            timeContext = tc,
            reasoningMetadata = reasoningMeta,
            timestampMs = 100L,
        )
        dao.upsertMessage(msg.toEntity())
        val reloaded = dao.getMessagesOnce("c1").map { it.toDomain() }.single()
        assertEquals(1, reloaded.citations.size)
        assertEquals("https://example.com/news", reloaded.citations.single().url)
        assertEquals("Asia/Tehran", reloaded.timeContext?.timeZoneId)
        assertEquals("TAVILY", reloaded.searchMetadata?.actualEngineId)
        assertEquals(ReasoningEffort.HIGH, reloaded.reasoningMetadata?.effort)
        db.close()
    }

    @Test
    fun `chat screen composer renders web search engine picker deep reasoning and current time toggles`() {
        var pickedEngine: SearchEngineId? = null
        var toggledTime = false
        var pickedEffort: ReasoningEffort? = null

        val assistantMsg = ChatMessage(
            id = "msg_search_1",
            conversationId = "c1",
            role = MessageRole.ASSISTANT,
            content = "Search summary answer.",
            citations = listOf(SearchCitation("Kotlin Docs", "https://kotlinlang.org", "Official docs", engineName = "DuckDuckGo")),
            searchMetadata = WebSearchMetadata("kotlin", "DUCKDUCKGO", "DUCKDUCKGO", "DuckDuckGo"),
            providerName = "OpenAI",
            modelId = "o3-mini",
        )

        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.ENGLISH) {
                ChatScreen(
                    activeConversation = Conversation("c1", "Test", providerId = "openai", modelId = "o3-mini"),
                    messages = listOf(assistantMsg),
                    providers = listOf(ProviderConfig("openai", "OpenAI", "https://api.openai.com/v1", ApiProtocol.OPENAI_COMPATIBLE, "o3-mini")),
                    models = listOf(AiModelInfo("o3-mini", "o3-mini", "openai", "OpenAI")),
                    configuredKeyIds = setOf("openai"),
                    settings = AppSettings(),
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
                    selectedSearchEngine = SearchEngineId.AUTOMATIC,
                    searchEngineStatuses = listOf(
                        SearchEngineStatusInfo(SearchEngineId.AUTOMATIC, SearchEngineAvailability.READY, "Auto → DuckDuckGo"),
                        SearchEngineStatusInfo(SearchEngineId.TAVILY, SearchEngineAvailability.REQUIRES_CREDENTIALS, "API key required"),
                        SearchEngineStatusInfo(SearchEngineId.DUCKDUCKGO, SearchEngineAvailability.READY, "Ready"),
                    ),
                    deepReasoningEnabled = true,
                    reasoningEffort = ReasoningEffort.HIGH,
                    includeCurrentTime = false,
                    onSelectSearchEngine = { pickedEngine = it },
                    onSetReasoningEffort = { pickedEffort = it },
                    onToggleIncludeCurrentTime = { toggledTime = true },
                )
            }
        }

        // Expand citations card
        composeRule.onNodeWithTag("sources_card_msg_search_1").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("https://kotlinlang.org").assertIsDisplayed()

        // Toggle Current Time chip
        composeRule.onNodeWithTag("current_time_toggle_chip").performScrollTo().performClick()
        assertTrue(toggledTime)

        // Pick Reasoning Effort
        composeRule.onNodeWithTag("reasoning_effort_chip").performScrollTo().performClick()
        composeRule.onNodeWithTag("reasoning_effort_option_MAXIMUM").performClick()
        assertEquals(ReasoningEffort.MAXIMUM, pickedEffort)

        // Open Search Engine selector sheet and select Tavily
        composeRule.onNodeWithTag("search_engine_picker_chip").performScrollTo().performClick()
        composeRule.onNodeWithTag("search_engine_option_TAVILY").performClick()
        assertEquals(SearchEngineId.TAVILY, pickedEngine)
    }

    @Test
    fun `search settings screen displays all engines and availability states`() {
        var defaultSet: SearchEngineId? = null
        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.ENGLISH) {
                SearchSettingsScreen(
                    settings = AppSettings(),
                    statuses = listOf(
                        SearchEngineStatusInfo(SearchEngineId.AUTOMATIC, SearchEngineAvailability.READY, "Auto → DuckDuckGo"),
                        SearchEngineStatusInfo(SearchEngineId.BRAVE, SearchEngineAvailability.REQUIRES_CREDENTIALS, "API key required"),
                        SearchEngineStatusInfo(SearchEngineId.DUCKDUCKGO, SearchEngineAvailability.READY, "Ready"),
                    ),
                    showDrawerButton = false,
                    onOpenDrawer = {},
                    onBack = {},
                    onUpdateSearchSettings = { eng, _, _, _ -> defaultSet = eng },
                    onSaveSearchCredentials = { _, _, _ -> },
                    onDeleteSearchCredentials = {},
                    onGetMaskedKey = { "" },
                    onGetMaskedCseId = { "" },
                )
            }
        }

        composeRule.onNodeWithTag("search_settings_list").performScrollToIndex(2)
        composeRule.onNodeWithTag("search_engine_card_BRAVE").assertIsDisplayed()
        composeRule.onNodeWithTag("search_settings_list").performScrollToIndex(3)
        composeRule.onNodeWithTag("set_default_search_DUCKDUCKGO").performClick()
        assertEquals(SearchEngineId.DUCKDUCKGO, defaultSet)
    }

    private fun buildZipBytes(vararg entries: Pair<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((path, content) in entries) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
