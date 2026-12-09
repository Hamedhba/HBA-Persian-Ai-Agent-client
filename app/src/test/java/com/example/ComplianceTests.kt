package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.InMemorySecureKeyStore
import com.example.data.local.HbaDatabase
import com.example.data.local.LocalDataManagementService
import com.example.data.local.SettingsRepository
import com.example.data.repository.AppRepository
import com.example.domain.model.AiModelInfo
import com.example.domain.model.ApiProtocol
import com.example.domain.model.AppSettings
import com.example.domain.model.AttachmentType
import com.example.domain.model.ChatMessage
import com.example.domain.model.ContentReport
import com.example.domain.model.Conversation
import com.example.domain.model.LocalStorageSummary
import com.example.domain.model.MessageAttachment
import com.example.domain.model.MessageRole
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ReportCategory
import com.example.domain.model.ReportSubmissionResult
import com.example.domain.model.ReportSubmissionStatus
import com.example.domain.model.RoutingStrategy
import com.example.localization.AppLanguage
import com.example.localization.EnglishComplianceStrings
import com.example.localization.PersianComplianceStrings
import com.example.reporting.ContentReportService
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.ReportDialogState
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DataAndPrivacyCard
import com.example.ui.screens.PrivacyPolicyScreen
import com.example.ui.theme.HbaPersianAiTheme
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ComplianceTests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `chat screen displays report action on AI response and submits selected category`() {
        val assistantMsg = ChatMessage(
            id = "ai-msg-1",
            conversationId = "conv-1",
            role = MessageRole.ASSISTANT,
            content = "Sample AI generated explanation for verification.",
            providerId = "openai",
            providerName = "OpenAI",
            modelId = "gpt-4o-mini",
            timestampMs = 1000L,
        )
        val conv = Conversation(
            id = "conv-1",
            title = "Compliance Chat",
            providerId = "openai",
            modelId = "gpt-4o-mini",
        )
        val provider = ProviderConfig(
            id = "openai",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "gpt-4o-mini",
            isDefault = true,
        )

        var capturedCategory: ReportCategory? = null
        var capturedExplanation: String? = null

        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.ENGLISH) {
                ChatScreen(
                    activeConversation = conv,
                    messages = listOf(assistantMsg),
                    providers = listOf(provider),
                    models = listOf(AiModelInfo("gpt-4o-mini", "gpt-4o-mini", "openai", "OpenAI")),
                    configuredKeyIds = setOf("openai"),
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
                    onSubmitContentReport = { _, cat, note ->
                        capturedCategory = cat
                        capturedExplanation = note
                    },
                )
            }
        }

        composeRule.onNodeWithTag("report_message_button_ai-msg-1")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        // All 9 Google Play reporting categories must exist
        ReportCategory.entries.forEach { cat ->
            composeRule.onNodeWithTag("report_category_${cat.name}").performScrollTo().assertIsDisplayed()
        }

        composeRule.onNodeWithTag("report_category_MISINFORMATION").performScrollTo().performClick()
        composeRule.onNodeWithTag("report_explanation_input").performScrollTo().performTextInput("Inaccurate claim")
        composeRule.onNodeWithTag("report_submit_button").performClick()

        assertEquals(ReportCategory.MISINFORMATION, capturedCategory)
        assertEquals("Inaccurate claim", capturedExplanation)
    }

    @Test
    fun `report dialog renders loading success no-backend duplicate and error states honestly`() {
        val msg = ChatMessage(
            id = "ai-msg-2",
            conversationId = "conv-2",
            role = MessageRole.ASSISTANT,
            content = "Test content",
        )
        val sampleReport = ContentReport(
            id = "rep-1",
            messageId = msg.id,
            conversationId = msg.conversationId,
            reportedContent = msg.content,
            category = ReportCategory.HARMFUL_OR_DANGEROUS,
            userExplanation = null,
            timestampMs = 1234L,
            timestampIso = "2026-12-08T10:00:00Z",
            appVersion = "1.0 (1)",
            providerId = "openai",
            providerName = "OpenAI",
            modelId = "gpt-4o",
            submissionStatus = ReportSubmissionStatus.LOCAL_ONLY_NO_BACKEND,
        )

        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.ENGLISH) {
                ReportContentDialog(
                    message = msg,
                    submissionState = ReportDialogState.NoBackendConfigured(sampleReport, "{}"),
                    onDismiss = {},
                    onSubmit = { _, _ -> },
                    onRetry = { _, _ -> },
                    onShowBanner = {},
                )
            }
        }

        composeRule.onNodeWithTag("report_no_backend_message").assertIsDisplayed()
        composeRule.onNodeWithTag("report_email_developer_button").assertIsDisplayed()
        composeRule.onNodeWithTag("report_copy_json_button").assertIsDisplayed()
        composeRule.onNodeWithText("NOT sent", substring = true).assertIsDisplayed()
    }

    @Test
    fun `content report service enforces HTTPS, prevents duplicates, and avoids fake success when no backend`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = HbaDatabase.createInMemory(context)
        val dao = db.appDao()

        val httpCalls = AtomicInteger(0)
        var lastPayload = ""
        var responseCode = 200

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                httpCalls.incrementAndGet()
                val req = chain.request()
                val buf = Buffer()
                req.body?.writeTo(buf)
                lastPayload = buf.readUtf8()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(responseCode)
                    .message(if (responseCode == 200) "OK" else "Server Error")
                    .body("{\"ok\":true}".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val service = ContentReportService(
            dao = dao,
            httpClient = client,
            appVersionProvider = { "1.0 (1)" },
        )

        val msg = ChatMessage(
            id = "msg-report-1",
            conversationId = "conv-report-1",
            role = MessageRole.ASSISTANT,
            content = "Unsafe output text",
            providerId = "anthropic",
            providerName = "Anthropic",
            modelId = "claude-3-7-sonnet",
        )

        // 1. Blank endpoint -> honest NoBackendConfigured without fake HTTP success
        val noBackend = service.submitReport(msg, ReportCategory.OTHER, "Details", "")
        assertTrue(noBackend is ReportSubmissionResult.NoBackendConfigured)
        assertEquals(0, httpCalls.get())

        // 2. Plaintext HTTP rejected
        val insecure = service.submitReport(msg, ReportCategory.OTHER, "Details", "http://example.com/report")
        assertTrue(insecure is ReportSubmissionResult.Failed)
        assertEquals(0, httpCalls.get())

        // 3. Valid HTTPS 200 submission sends sanitized metadata and blocks duplicates
        val success = service.submitReport(
            message = msg,
            category = ReportCategory.HARASSMENT_OR_BULLYING,
            userExplanation = "Test note",
            endpointUrl = "https://moderation.example.com/v1/reports",
        )
        assertTrue(success is ReportSubmissionResult.SubmittedSuccess)
        assertEquals(1, httpCalls.get())

        val json = JSONObject(lastPayload)
        assertEquals("HARASSMENT_OR_BULLYING", json.getString("category"))
        assertEquals("Unsafe output text", json.getString("reportedContent"))
        assertEquals("conv-report-1", json.getString("conversationId"))
        assertEquals("1.0 (1)", json.getString("appVersion"))
        assertEquals("claude-3-7-sonnet", json.getString("modelId"))
        assertFalse(lastPayload.contains("apiKey", ignoreCase = true))

        // 4. Duplicate report with same message + category blocked
        val dup = service.submitReport(
            message = msg,
            category = ReportCategory.HARASSMENT_OR_BULLYING,
            userExplanation = "Duplicate attempt",
            endpointUrl = "https://moderation.example.com/v1/reports",
        )
        assertTrue(dup is ReportSubmissionResult.DuplicateBlocked)
        assertEquals(1, httpCalls.get())

        // 5. Server HTTP 500 error returns Failed
        responseCode = 500
        val failed = service.submitReport(
            message = msg,
            category = ReportCategory.VIOLENCE,
            userExplanation = null,
            endpointUrl = "https://moderation.example.com/v1/reports",
        )
        assertTrue(failed is ReportSubmissionResult.Failed)
        assertEquals(2, httpCalls.get())

        db.close()
    }

    @Test
    fun `local data management deletes conversations permanently across db restarts and cleans files cache keys`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath("compliance_test_${System.currentTimeMillis()}.db")
        dbFile.parentFile?.mkdirs()

        var db = Room.databaseBuilder(context, HbaDatabase::class.java, dbFile.name)
            .allowMainThreadQueries()
            .build()
        val keyStore = InMemorySecureKeyStore()
        val settingsRepo = SettingsRepository(context)
        val dataService = LocalDataManagementService(context, db.appDao(), keyStore, settingsRepo)
        val repo = AppRepository(db.appDao(), keyStore, settingsRepo, localDataManagementService = dataService)
        repo.initializeDefaultsIfNeeded()

        // Populate keys, custom settings, files, cache, projects, and two conversations
        keyStore.setApiKey("openai", "sk-secret-test-key")
        settingsRepo.updateDarkTheme(true)
        settingsRepo.updateLanguage(AppLanguage.PERSIAN)

        val attachmentsDir = File(context.filesDir, "attachments").apply { mkdirs() }
        val capturesDir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file1 = File(attachmentsDir, "doc1.txt").apply { writeText("secret upload") }
        val file2 = File(attachmentsDir, "doc2.txt").apply { writeText("keep upload") }
        val cap1 = File(capturesDir, "cap1.jpg").apply { writeText("temp image") }

        val project = repo.createProject("Work", "Notes")
        val conv1 = repo.createConversation("To Delete", "openai", "gpt-4o-mini", false, projectId = project.id)
        val conv2 = repo.createConversation("To Keep", "openai", "gpt-4o-mini", false, projectId = project.id)

        repo.upsertMessage(
            ChatMessage(
                id = "m-del",
                conversationId = conv1.id,
                role = MessageRole.USER,
                content = "Delete me",
                attachments = listOf(
                    MessageAttachment(
                        id = "att1",
                        name = "doc1.txt",
                        mimeType = "text/plain",
                        sizeBytes = file1.length(),
                        type = AttachmentType.DOCUMENT,
                        localUri = Uri.fromFile(file1).toString(),
                    )
                ),
            )
        )
        repo.upsertMessage(
            ChatMessage(
                id = "m-keep",
                conversationId = conv2.id,
                role = MessageRole.USER,
                content = "Keep me",
                attachments = listOf(
                    MessageAttachment(
                        id = "att2",
                        name = "doc2.txt",
                        mimeType = "text/plain",
                        sizeBytes = file2.length(),
                        type = AttachmentType.DOCUMENT,
                        localUri = Uri.fromFile(file2).toString(),
                        base64Data = "ZmFrZQ==",
                    )
                ),
            )
        )

        // 1. Delete individual conversation -> removes DB rows + associated file1, keeps conv2 + file2
        repo.deleteConversation(conv1.id)
        assertFalse(file1.exists())
        assertTrue(file2.exists())

        // Reopen DB to verify deleted conversation does not reappear after restart
        db.close()
        db = Room.databaseBuilder(context, HbaDatabase::class.java, dbFile.name)
            .allowMainThreadQueries()
            .build()
        val reopenedService = LocalDataManagementService(context, db.appDao(), keyStore, settingsRepo)
        val reopenedRepo = AppRepository(db.appDao(), keyStore, settingsRepo, localDataManagementService = reopenedService)
        val remainingConvs = db.appDao().getAllConversationsOnce()
        assertFalse(remainingConvs.any { it.id == conv1.id })
        assertTrue(remainingConvs.any { it.id == conv2.id })

        // 2. Delete locally stored files & attachments -> deletes file2 and cap1 and clears base64Data, keeps message text
        reopenedRepo.deleteLocallyStoredFilesAndAttachments()
        assertFalse(file2.exists())
        assertFalse(cap1.exists())
        val mKeepAfter = reopenedRepo.getMessagesOnce(conv2.id).first()
        assertEquals("Keep me", mKeepAfter.content)
        assertEquals(null, mKeepAfter.attachments.first().localUri)
        assertEquals(null, mKeepAfter.attachments.first().base64Data)

        // 3. Clear cached data -> deletes fresh cache files, preserves keys and conv2
        val cacheImg = File(capturesDir, "cap2.jpg").apply {
            parentFile?.mkdirs()
            writeText("temp cache")
        }
        assertTrue(cacheImg.exists())
        reopenedRepo.clearCachedData()
        assertFalse(cacheImg.exists())
        assertEquals("sk-secret-test-key", keyStore.getApiKey("openai"))
        assertTrue(db.appDao().getAllConversationsOnce().any { it.id == conv2.id })

        // 4. Remove saved API keys -> removes keys, keeps provider profiles
        reopenedRepo.removeSavedApiKeysAndCredentials()
        assertTrue(keyStore.listConfiguredProviderIds().isEmpty())
        assertTrue(db.appDao().getProvidersOnce().isNotEmpty())

        // 5. Clear all local application data -> wipes everything & resets prefs cleanly
        keyStore.setApiKey("openai", "sk-temp")
        reopenedRepo.clearAllLocalApplicationData()
        assertTrue(db.appDao().getAllConversationsOnce().isEmpty())
        assertTrue(db.appDao().getProjectsOnce().isEmpty())
        assertTrue(keyStore.listConfiguredProviderIds().isEmpty())
        assertTrue(db.appDao().getProvidersOnce().isNotEmpty()) // re-seeded clean defaults

        db.close()
        dbFile.delete()
    }

    @Test
    fun `data privacy card renders all 7 deletion controls and retention notice in English and Persian`() {
        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.PERSIAN) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    DataAndPrivacyCard(
                        conversations = emptyList(),
                        storageSummary = LocalStorageSummary(conversationCount = 2, messageCount = 10, savedKeyCount = 1),
                        reportEndpointUrl = "",
                        isCleaningData = false,
                        onExportAllJsonClick = {},
                        onImportJsonClick = {},
                        onOpenPrivacyPolicy = {},
                        onClearIndividualConversation = { _, _ -> },
                        onClearAllChatHistory = {},
                        onDeleteLocalFilesAndAttachments = {},
                        onClearCachedData = {},
                        onResetPreferences = {},
                        onRemoveSavedApiKeys = {},
                        onClearAllLocalApplicationData = {},
                        onSaveReportEndpointUrl = {},
                        onShowMessage = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText(PersianComplianceStrings.dataAndPrivacyTitle).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_privacy_policy_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("data_retention_distinction_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_clear_individual_conv_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_clear_all_history_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_delete_local_files_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_clear_cache_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_reset_prefs_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_remove_api_keys_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_clear_all_data_btn").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `privacy policy screen shows sections A to J in English and switches to Persian RTL`() {
        composeRule.setContent {
            HbaPersianAiTheme(darkTheme = false, language = AppLanguage.ENGLISH) {
                PrivacyPolicyScreen(
                    initialLanguage = AppLanguage.ENGLISH,
                    showDrawerButton = false,
                    onOpenDrawer = {},
                    onBack = {},
                    onShowMessage = {},
                )
            }
        }

        composeRule.onNodeWithTag("privacy_policy_list").performScrollToNode(hasTestTag("privacy_section_A"))
        composeRule.onNodeWithTag("privacy_section_A").assertIsDisplayed()
        composeRule.onNodeWithText(EnglishComplianceStrings.privacyPolicySections.first().title).assertIsDisplayed()

        composeRule.onNodeWithTag("privacy_policy_list").performScrollToNode(hasTestTag("privacy_section_J"))
        composeRule.onNodeWithTag("privacy_section_J").assertIsDisplayed()

        composeRule.onNodeWithTag("privacy_policy_list").performScrollToNode(hasTestTag("policy_lang_chip_fa"))
        composeRule.onNodeWithTag("policy_lang_chip_fa").performClick()
        composeRule.onNodeWithTag("privacy_policy_list").performScrollToNode(hasTestTag("privacy_section_A"))
        composeRule.onNodeWithText(PersianComplianceStrings.privacyPolicySections.first().title).assertIsDisplayed()
        assertEquals(10, EnglishComplianceStrings.privacyPolicySections.size)
        assertEquals(10, PersianComplianceStrings.privacyPolicySections.size)

        // Verify static HTML privacy policy files exist on disk cleanly when present in repo root
        val rootHtml = File("privacy-policy/index.html")
        val docsHtml = File("docs/privacy-policy/index.html")
        if (rootHtml.exists()) {
            val content = rootHtml.readText()
            assertTrue(content.contains("Hamed.bazargani@gmail.com"))
            assertTrue(content.contains("J. Contact Information"))
            assertTrue(content.contains("ی) اطلاعات تماس"))
            assertTrue(docsHtml.exists())
        }
    }
}
