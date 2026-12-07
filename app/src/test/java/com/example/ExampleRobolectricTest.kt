package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.agent.engine.AgentEngine
import com.example.agent.engine.AgentStreamUpdate
import com.example.agent.tools.CalculatorTool
import com.example.agent.tools.DateTimeTool
import com.example.agent.tools.JsonFormatterTool
import com.example.agent.tools.TextProcessingTool
import com.example.agent.tools.ToolRegistry
import com.example.core.security.InMemorySecureKeyStore
import com.example.data.local.ChatExportImportManager
import com.example.data.local.EntityMappers.toDomain
import com.example.data.local.EntityMappers.toEntity
import com.example.data.local.HbaDatabase
import com.example.data.local.SettingsRepository
import com.example.data.repository.AppRepository
import com.example.domain.model.AgentSettings
import com.example.domain.model.AiModelInfo
import com.example.domain.model.ApiProtocol
import com.example.domain.model.AppSettings
import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.MessageRole
import com.example.domain.model.ProviderConfig
import com.example.domain.model.RoutingStrategy
import com.example.domain.model.StreamEvent
import com.example.domain.model.ToolCallPayload
import com.example.domain.model.ToolExecutionStatus
import com.example.localization.AppLanguage
import com.example.providers.interfaces.AiProviderConnector
import com.example.providers.interfaces.ChatRequest
import com.example.providers.interfaces.TestConnectionResult
import com.example.ui.components.BidiMarkdownView
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CompareScreen
import com.example.ui.screens.ProvidersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.HbaPersianAiTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `read updated app name from resources`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("HBA Persian AI Chat", appName)
    }

    @Test
    fun `room database persists conversations across updates without cascading deletes`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = HbaDatabase.createInMemory(context)
        val dao = db.appDao()

        val conv = Conversation(id = "c1", title = "New Chat", isPinned = true)
        dao.upsertConversationSafe(conv.toEntity())

        val msg1 = ChatMessage(id = "m1", conversationId = "c1", role = MessageRole.USER, content = "سلام", timestampMs = 100L)
        dao.upsertMessage(msg1.toEntity())
        // Re-updating conversation title & timestamp must NOT cascade-delete messages!
        dao.upsertConversationSafe(conv.copy(title = "تست فارسی", updatedAtMs = 200L).toEntity())

        val msg2 = ChatMessage(id = "m2", conversationId = "c1", role = MessageRole.ASSISTANT, content = "درود!", timestampMs = 300L)
        dao.upsertMessage(msg2.toEntity())
        dao.touchConversationUpdatedAt("c1", 350L)

        val loadedConvs = dao.getAllConversationsOnce().map { it.toDomain() }
        val loadedMsgs = dao.getMessagesOnce("c1").map { it.toDomain() }
        assertEquals(1, loadedConvs.size)
        assertEquals("تست فارسی", loadedConvs[0].title)
        assertEquals(2, loadedMsgs.size)
        assertEquals("سلام", loadedMsgs[0].content)
        assertEquals("درود!", loadedMsgs[1].content)

        val exportedJson = ChatExportImportManager.exportConversationsToJson(loadedConvs, mapOf("c1" to loadedMsgs))
        val imported = ChatExportImportManager.importConversationsFromJson(exportedJson)
        assertEquals(1, imported.conversations.size)
        assertEquals(2, imported.messagesByConversation["c1"]?.size)
        db.close()
    }

    @Test
    fun `repository saves provider default model and retrieves past conversation messages`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = HbaDatabase.createInMemory(context)
        val settingsRepo = SettingsRepository(context)
        val repo = AppRepository(
            dao = db.appDao(),
            secureKeyStore = InMemorySecureKeyStore(),
            settingsRepository = settingsRepo,
        )
        repo.initializeDefaultsIfNeeded()

        val openAi = db.appDao().getProvidersOnce().first { it.id == "openai" }.toDomain()
        repo.setProviderDefaultModel(openAi, "gpt-4o-mini")
        val updatedOpenAi = db.appDao().getProvidersOnce().first { it.id == "openai" }.toDomain()
        assertEquals("gpt-4o-mini", updatedOpenAi.defaultModel)
        assertEquals("gpt-4o-mini", settingsRepo.settingsFlow.first().defaultModelId)

        val pastConv = repo.createConversation("Past Chat", "openai", "gpt-4o-mini", false)
        repo.upsertMessage(ChatMessage("pm1", pastConv.id, MessageRole.USER, "Hello", timestampMs = 1L))
        repo.upsertMessage(ChatMessage("pm2", pastConv.id, MessageRole.ASSISTANT, "Hi there", timestampMs = 2L))
        repo.updateConversation(pastConv.copy(title = "Past Chat Updated"))

        val reloaded = repo.getMessagesOnce(pastConv.id)
        assertEquals(2, reloaded.size)
        db.close()
    }

    @Test
    fun `providers screen shows discovered models and lets user save default model`() {
        val provider = ProviderConfig(
            id = "openrouter",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "openai/gpt-4o-mini",
            isDefault = true,
        )
        val discovered = (1..15).map { idx ->
            AiModelInfo(
                id = "vendor/model-$idx",
                displayName = "Model $idx",
                providerId = "openrouter",
                providerName = "OpenRouter",
            )
        }
        var savedDefault: String? = null

        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.ENGLISH) {
                ProvidersScreen(
                    providers = listOf(provider),
                    models = discovered,
                    configuredKeyIds = setOf("openrouter"),
                    testingProviderId = null,
                    lastTestResult = null,
                    showDrawerButton = false,
                    onOpenDrawer = {},
                    onGetMaskedKey = { "sk-...1234" },
                    onSaveProvider = { _, _ -> },
                    onDeleteProvider = {},
                    onDeleteProviderKey = {},
                    onSetDefaultProvider = {},
                    onSelectProviderDefaultModel = { _, modelId -> savedDefault = modelId },
                    onToggleEnabled = {},
                    onTestConnection = {},
                    onFetchModels = {},
                )
            }
        }

        composeRule.onNodeWithTag("providers_lazy_column").performScrollToIndex(1)
        composeRule.onNodeWithTag("toggle_models_openrouter").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("provider_model_search_openrouter").performScrollTo().performTextInput("model-14")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("provider_model_item_openrouter_vendor/model-14")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertEquals("vendor/model-14", savedDefault)
    }

    @Test
    fun `chat model selector shows all models beyond 8 and supports search`() {
        val provider = ProviderConfig(
            id = "openai",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "model-1",
            isDefault = true,
        )
        val manyModels = (1..25).map { idx ->
            AiModelInfo(
                id = "custom-model-$idx",
                displayName = "Custom Model $idx",
                providerId = "openai",
                providerName = "OpenAI",
            )
        }
        var pickedModel: String? = null

        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.ENGLISH) {
                ChatScreen(
                    activeConversation = null,
                    messages = emptyList(),
                    providers = listOf(provider),
                    models = manyModels,
                    configuredKeyIds = setOf("openai"),
                    settings = AppSettings(defaultProviderId = "openai", defaultModelId = "custom-model-1"),
                    isGenerating = false,
                    pendingToolApproval = null,
                    showDrawerButton = false,
                    onOpenDrawer = {},
                    onNavigateToProviders = {},
                    onSendMessage = { _, _ -> },
                    onStopGeneration = {},
                    onRegenerate = {},
                    onEditAndResend = { _, _ -> },
                    onSelectProviderAndModel = { _, mId -> pickedModel = mId },
                    onToggleAgentMode = {},
                    onRespondToolApproval = {},
                    onRenameConversation = { _, _ -> },
                    onClearConversation = {},
                    onExportConversation = {},
                    onDeleteConversation = {},
                )
            }
        }

        composeRule.onNodeWithTag("model_selector_pill").performClick()
        composeRule.onNodeWithTag("chat_model_search_input").performTextInput("model-22")
        composeRule.onNodeWithTag("chat_model_option_openai_custom-model-22").performClick()
        assertEquals("custom-model-22", pickedModel)
    }

    @Test
    fun `agent tools execute accurately`() = runTest {
        val calcResult = CalculatorTool().execute("""{"expression":"(12 + 8) * 3"}""", emptyList())
        assertTrue(calcResult.getOrThrow().contains("60"))

        val dtResult = DateTimeTool().execute("{}", emptyList())
        assertTrue(dtResult.getOrThrow().contains("jalaliDate"))

        val jsonResult = JsonFormatterTool().execute("""{"json":"{\"a\":1}","minify":true}""", emptyList())
        assertEquals("""{"a":1}""", jsonResult.getOrThrow())

        val textResult = TextProcessingTool().execute("""{"text":"كتاب","operation":"normalize_persian"}""", emptyList())
        assertTrue(textResult.getOrThrow().contains("کتاب"))
    }

    @Test
    fun `agent engine enforces user permission denial honestly`() = runTest {
        val fakeConnector = object : AiProviderConnector {
            var step = 0
            override fun streamChat(request: ChatRequest): Flow<StreamEvent> {
                step++
                return if (step == 1) {
                    flowOf(
                        StreamEvent.ToolCallsRequested(
                            listOf(ToolCallPayload("tc1", "web_search", """{"query":"test"}"""))
                        ),
                        StreamEvent.Completed
                    )
                } else {
                    flowOf(StreamEvent.ContentDelta("Search was denied."), StreamEvent.Completed)
                }
            }
            override suspend fun fetchModels(provider: ProviderConfig, apiKey: String?) = emptyList<AiModelInfo>()
            override suspend fun testConnection(provider: ProviderConfig, apiKey: String?) = TestConnectionResult(true, "ok", 1)
        }

        val engine = AgentEngine(ToolRegistry())
        val prov = ProviderConfig("openai", "OpenAI", "https://api.openai.com/v1", ApiProtocol.OPENAI_COMPATIBLE, "gpt-4o-mini")
        val updates = engine.runAgentTurn(
            conversationId = "c1",
            connector = fakeConnector,
            provider = prov,
            modelId = "gpt-4o-mini",
            apiKey = "sk-test",
            history = listOf(ChatMessage("u1", "c1", MessageRole.USER, "Search test")),
            attachmentsInContext = emptyList(),
            agentSettings = AgentSettings(),
            agentEnabled = true,
            maxTokens = 512,
            temperature = 0.5f,
            permissionRequester = { _, _ -> false },
        ).toList()

        val toolRec = updates.filterIsInstance<AgentStreamUpdate.ToolRecordAdded>().single().record
        assertEquals(ToolExecutionStatus.DENIED, toolRec.status)
    }

    @Test
    fun `bidi markdown renders mixed Persian and English in RTL theme`() {
        val mixedText = "برای نصب Nginx روی Ubuntu 24.04 از دستور apt استفاده کن."
        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.PERSIAN) {
                BidiMarkdownView(content = mixedText, markdownEnabled = true)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("برای نصب", substring = true).assertIsDisplayed()
    }

    @Test
    fun `settings hub exposes workspace sections and about card is English only`() {
        var openedProviders = false
        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.PERSIAN) {
                SettingsScreen(
                    settings = AppSettings(language = AppLanguage.PERSIAN),
                    showDrawerButton = false,
                    onOpenDrawer = {},
                    onSetLanguage = {},
                    onSetDarkTheme = {},
                    onUpdateRouting = { _: RoutingStrategy, _: Boolean, _: Int -> },
                    onUpdateChatPreferences = { _, _, _, _, _ -> },
                    onExportAllJson = { "{}" },
                    onImportJson = { Result.success(0) },
                    onDeleteAllConversations = {},
                    onShowMessage = {},
                    onOpenProviders = { openedProviders = true },
                )
            }
        }
        composeRule.onNodeWithTag("settings_nav_providers").assertIsDisplayed().performClick()
        assertTrue(openedProviders)
        composeRule.onNodeWithTag("settings_nav_models").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_nav_agent").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_nav_usage").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_lazy_column").performScrollToIndex(6)
        composeRule.onNodeWithText("Programmed & Developed by Hamed Bazargani", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("about_developer_email").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Hamed.bazargani@gmail.com").assertIsDisplayed()
        composeRule.onNodeWithText("حامد بازرگانی", substring = true).assertDoesNotExist()
    }

    @Test
    fun `projects organize chats and unassign safely on deletion`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = HbaDatabase.createInMemory(context)
        val repo = AppRepository(
            dao = db.appDao(),
            secureKeyStore = InMemorySecureKeyStore(),
            settingsRepository = SettingsRepository(context),
        )
        repo.initializeDefaultsIfNeeded()

        val project = repo.createProject("DevOps", "Linux & Nginx")
        val conv = repo.createConversation("Ubuntu Server", "openai", "gpt-4o-mini", false, projectId = project.id)
        repo.upsertMessage(ChatMessage("m1", conv.id, MessageRole.USER, "Install Nginx", timestampMs = 1L))

        val loadedWithProj = db.appDao().getAllConversationsOnce().first { it.id == conv.id }.toDomain()
        assertEquals(project.id, loadedWithProj.projectId)

        repo.deleteProject(project.id)
        val afterDelete = db.appDao().getAllConversationsOnce().first { it.id == conv.id }.toDomain()
        assertEquals(null, afterDelete.projectId)
        assertEquals(1, repo.getMessagesOnce(conv.id).size)
        db.close()
    }

    @Test
    fun `compare screen shows all models beyond 6 and supports search up to 4 selections`() {
        val provider = ProviderConfig(
            id = "openrouter",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "vendor/model-1",
            isDefault = true,
        )
        val models = (1..20).map { idx ->
            AiModelInfo(
                id = "vendor/model-$idx",
                displayName = "Vendor Model $idx",
                providerId = "openrouter",
                providerName = "OpenRouter",
            )
        }

        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.ENGLISH) {
                CompareScreen(
                    providers = listOf(provider),
                    models = models,
                    panels = emptyList(),
                    isComparing = false,
                    markdownEnabled = true,
                    showDrawerButton = false,
                    onOpenDrawer = {},
                    onRunComparison = { _, _ -> },
                    onAdoptResponse = { _, _ -> },
                )
            }
        }

        composeRule.onNodeWithTag("compare_model_search_input").performTextInput("model-18")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("compare_model_option_openrouter_vendor/model-18")
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithText("Selected: 1/4", substring = true).assertIsDisplayed()
    }
}
