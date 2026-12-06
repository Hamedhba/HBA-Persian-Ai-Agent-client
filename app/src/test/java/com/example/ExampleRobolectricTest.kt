package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.agent.engine.AgentEngine
import com.example.agent.engine.AgentStreamUpdate
import com.example.agent.tools.CalculatorTool
import com.example.agent.tools.DateTimeTool
import com.example.agent.tools.JsonFormatterTool
import com.example.agent.tools.TextProcessingTool
import com.example.agent.tools.ToolRegistry
import com.example.data.local.ChatExportImportManager
import com.example.data.local.EntityMappers.toDomain
import com.example.data.local.EntityMappers.toEntity
import com.example.data.local.HbaDatabase
import com.example.domain.model.AgentSettings
import com.example.domain.model.AiModelInfo
import com.example.domain.model.ApiProtocol
import com.example.domain.model.ChatMessage
import com.example.domain.model.Conversation
import com.example.domain.model.MessageRole
import com.example.domain.model.ProviderConfig
import com.example.domain.model.StreamEvent
import com.example.domain.model.ToolCallPayload
import com.example.domain.model.ToolExecutionStatus
import com.example.localization.AppLanguage
import com.example.providers.interfaces.AiProviderConnector
import com.example.providers.interfaces.ChatRequest
import com.example.providers.interfaces.TestConnectionResult
import com.example.ui.components.BidiMarkdownView
import com.example.ui.theme.HbaPersianAiTheme
import kotlinx.coroutines.flow.Flow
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
    fun `room database persists conversations and export import roundtrips`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = HbaDatabase.createInMemory(context)
        val dao = db.appDao()

        val conv = Conversation(id = "c1", title = "تست فارسی", isPinned = true)
        val msg = ChatMessage(id = "m1", conversationId = "c1", role = MessageRole.USER, content = "سلام")
        dao.upsertConversation(conv.toEntity())
        dao.upsertMessage(msg.toEntity())

        val loadedConvs = dao.getAllConversationsOnce().map { it.toDomain() }
        val loadedMsgs = dao.getMessagesOnce("c1").map { it.toDomain() }
        assertEquals(1, loadedConvs.size)
        assertEquals("تست فارسی", loadedConvs[0].title)
        assertEquals("سلام", loadedMsgs[0].content)

        val exportedJson = ChatExportImportManager.exportConversationsToJson(loadedConvs, mapOf("c1" to loadedMsgs))
        val imported = ChatExportImportManager.importConversationsFromJson(exportedJson)
        assertEquals(1, imported.conversations.size)
        assertEquals("سلام", imported.messagesByConversation["c1"]?.first()?.content)
        db.close()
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
}
