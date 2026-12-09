package com.example.data.local

import android.content.Context
import android.net.Uri
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.example.core.security.SecureKeyStore
import com.example.data.local.EntityMappers.toDomain
import com.example.domain.model.LocalStorageSummary
import com.example.domain.model.MessageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Real local data & privacy cleanup service covering Room DB, DataStore preferences,
 * Android Keystore vault, app-private attachment files, and temporary/image caches.
 *
 * Never touches essential system directories when clearing caches/attachments, and never
 * claims deletion of data already transmitted to third-party AI providers or search engines.
 */
class LocalDataManagementService(
    private val context: Context,
    private val dao: AppDao,
    private val secureKeyStore: SecureKeyStore,
    private val settingsRepository: SettingsRepository,
) {
    private val appContext = context.applicationContext

    private val attachmentsDir: File
        get() = File(appContext.filesDir, "attachments")

    private val capturesCacheDir: File
        get() = File(appContext.cacheDir, "captures")

    suspend fun inspectStorageSummary(): LocalStorageSummary = withContext(Dispatchers.IO) {
        val convs = dao.getAllConversationsOnce()
        val msgCount = convs.sumOf { dao.getMessagesOnce(it.id).size }
        val projectsCount = dao.getProjectsOnce().size
        val reportsCount = dao.getContentReportsOnce().size
        val keyCount = secureKeyStore.listConfiguredProviderIds().size

        val (attFiles, attBytes) = measureDir(attachmentsDir)
        val (capFiles, capBytes) = measureDir(capturesCacheDir)
        val (_, totalCacheBytes) = measureDir(appContext.cacheDir)

        LocalStorageSummary(
            conversationCount = convs.size,
            messageCount = msgCount,
            projectCount = projectsCount,
            attachmentFileCount = attFiles + capFiles,
            attachmentBytes = attBytes + capBytes,
            cacheBytes = totalCacheBytes,
            savedKeyCount = keyCount,
            savedReportCount = reportsCount,
        )
    }

    suspend fun clearIndividualConversation(conversationId: String, deleteConversationRow: Boolean) = withContext(Dispatchers.IO) {
        val messages = dao.getMessagesOnce(conversationId).map { it.toDomain() }
        deleteAppPrivateAttachmentFiles(messages.flatMap { it.attachments })
        if (deleteConversationRow) {
            dao.deleteConversation(conversationId)
        } else {
            dao.clearConversationMessages(conversationId)
        }
    }

    suspend fun clearAllChatHistory() = withContext(Dispatchers.IO) {
        val convs = dao.getAllConversationsOnce()
        convs.forEach { conv ->
            val messages = dao.getMessagesOnce(conv.id).map { it.toDomain() }
            deleteAppPrivateAttachmentFiles(messages.flatMap { it.attachments })
        }
        deleteDirectoryContents(attachmentsDir)
        deleteDirectoryContents(capturesCacheDir)
        dao.deleteAllConversations()
        dao.clearAgentLogs()
    }

    suspend fun deleteLocallyStoredFilesAndAttachments() = withContext(Dispatchers.IO) {
        // 1. Delete physical files in app-private attachment & capture directories
        deleteDirectoryContents(attachmentsDir)
        deleteDirectoryContents(capturesCacheDir)

        // 2. Delete any loose temp/uploaded files in filesDir while preserving essential DB/vault/datastore files
        val preservedTopLevel = setOf("hba_secure_vault.enc", "datastore", "databases", "shared_prefs", "profileInstalled")
        appContext.filesDir.listFiles()?.forEach { child ->
            if (child.name !in preservedTopLevel) {
                child.deleteRecursively()
            }
        }

        // 3. Strip localUri & base64Data blobs cached inside Room message attachment JSON
        val convs = dao.getAllConversationsOnce()
        for (conv in convs) {
            val msgs = dao.getMessagesOnce(conv.id).map { it.toDomain() }
            for (msg in msgs) {
                if (msg.attachments.any { it.localUri != null || it.base64Data != null }) {
                    val cleaned = msg.attachments.map { att ->
                        att.copy(
                            base64Data = null,
                            localUri = null,
                            extractionWarning = att.extractionWarning ?: "Local attachment file removed by user",
                        )
                    }
                    dao.upsertMessage(msg.copy(attachments = cleaned).let {
                        with(EntityMappers) { it.toEntity() }
                    })
                }
            }
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun clearCachedData() = withContext(Dispatchers.IO) {
        runCatching {
            appContext.imageLoader.memoryCache?.clear()
            appContext.imageLoader.diskCache?.clear()
        }
        deleteDirectoryContents(appContext.cacheDir)
        appContext.codeCacheDir.takeIf { it.exists() }?.let { deleteDirectoryContents(it) }
    }

    suspend fun resetApplicationPreferences() = withContext(Dispatchers.IO) {
        settingsRepository.resetAllPreferences()
    }

    suspend fun removeSavedApiKeysAndCredentials() = withContext(Dispatchers.IO) {
        secureKeyStore.clearAllKeys()
    }

    suspend fun clearAllLocalApplicationData(reseedBuiltIns: suspend () -> Unit) = withContext(Dispatchers.IO) {
        clearAllChatHistory()
        deleteLocallyStoredFilesAndAttachments()
        dao.deleteAllProjects()
        dao.clearUsageRecords()
        dao.clearAgentLogs()
        dao.clearCustomTools()
        dao.clearContentReports()
        dao.deleteAllModels()
        dao.deleteAllProviders()
        secureKeyStore.clearAllKeys()
        settingsRepository.resetAllPreferences()
        clearCachedData()
        reseedBuiltIns()
    }

    fun deleteAppPrivateAttachmentFiles(attachments: List<MessageAttachment>) {
        attachments.forEach { att ->
            val rawUri = att.localUri ?: return@forEach
            resolveOwnedFile(rawUri)?.let { file ->
                if (file.exists()) {
                    file.delete()
                }
            }
        }
    }

    private fun resolveOwnedFile(rawUri: String): File? {
        return runCatching {
            val uri = Uri.parse(rawUri)
            when (uri.scheme?.lowercase()) {
                "file" -> {
                    val f = File(uri.path ?: return null).canonicalFile
                    if (isWithinOwnedStorage(f)) f else null
                }
                "content" -> {
                    val segs = uri.pathSegments
                    val fileName = segs.lastOrNull() ?: return null
                    val inCaptures = File(capturesCacheDir, fileName).canonicalFile
                    val inAttachments = File(attachmentsDir, fileName).canonicalFile
                    when {
                        segs.contains("camera_captures") && isWithinOwnedStorage(inCaptures) -> inCaptures
                        segs.contains("attachments") && isWithinOwnedStorage(inAttachments) -> inAttachments
                        else -> null
                    }
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun isWithinOwnedStorage(file: File): Boolean {
        val capRoot = capturesCacheDir.canonicalPath
        val attRoot = attachmentsDir.canonicalPath
        val target = file.canonicalPath
        return target.startsWith(capRoot) || target.startsWith(attRoot)
    }

    private fun measureDir(dir: File): Pair<Int, Long> {
        if (!dir.exists()) return 0 to 0L
        var count = 0
        var bytes = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) {
                count++
                bytes += f.length()
            }
        }
        return count to bytes
    }

    private fun deleteDirectoryContents(dir: File) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { child ->
            child.deleteRecursively()
        }
    }
}
