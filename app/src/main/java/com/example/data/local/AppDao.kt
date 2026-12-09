package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // Projects
    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC, name ASC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC, name ASC")
    suspend fun getProjectsOnce(): List<ProjectEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProjectIgnore(project: ProjectEntity): Long

    @Update
    suspend fun updateProjectEntity(project: ProjectEntity)

    @Transaction
    suspend fun upsertProjectSafe(project: ProjectEntity) {
        val inserted = insertProjectIgnore(project)
        if (inserted == -1L) {
            updateProjectEntity(project)
        }
    }

    @Query("UPDATE conversations SET projectId = NULL WHERE projectId = :projectId")
    suspend fun unlinkConversationsFromProject(projectId: String)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)

    @Transaction
    suspend fun deleteProjectSafe(projectId: String) {
        unlinkConversationsFromProject(projectId)
        deleteProjectById(projectId)
    }

    // Conversations
    // IMPORTANT: Never use OnConflictStrategy.REPLACE on conversations because SQLite REPLACE
    // deletes the existing row and triggers ForeignKey.CASCADE, wiping all messages!
    @Query("SELECT * FROM conversations ORDER BY isPinned DESC, updatedAtMs DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations ORDER BY isPinned DESC, updatedAtMs DESC")
    suspend fun getAllConversationsOnce(): List<ConversationEntity>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversation(id: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertConversationIgnore(conversation: ConversationEntity): Long

    @Update
    suspend fun updateConversationEntity(conversation: ConversationEntity)

    @Transaction
    suspend fun upsertConversationSafe(conversation: ConversationEntity) {
        val insertedId = insertConversationIgnore(conversation)
        if (insertedId == -1L) {
            updateConversationEntity(conversation)
        }
    }

    @Query("UPDATE conversations SET updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun touchConversationUpdatedAt(id: String, updatedAtMs: Long)

    @Query("UPDATE conversations SET projectId = :projectId, updatedAtMs = :updatedAtMs WHERE id = :conversationId")
    suspend fun assignConversationToProject(conversationId: String, projectId: String?, updatedAtMs: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations()

    // Messages
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestampMs ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestampMs ASC")
    suspend fun getMessagesOnce(conversationId: String): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun clearConversationMessages(conversationId: String)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId AND timestampMs >= :fromTimestampMs")
    suspend fun deleteMessagesFrom(conversationId: String, fromTimestampMs: Long)

    // Providers
    @Query("SELECT * FROM providers ORDER BY priority ASC, name ASC")
    fun observeProviders(): Flow<List<ProviderEntity>>

    @Query("SELECT * FROM providers ORDER BY priority ASC, name ASC")
    suspend fun getProvidersOnce(): List<ProviderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProvider(provider: ProviderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProviders(providers: List<ProviderEntity>)

    @Query("DELETE FROM providers WHERE id = :id")
    suspend fun deleteProvider(id: String)

    @Transaction
    suspend fun setDefaultProvider(providerId: String) {
        clearDefaultProviderFlags()
        markDefaultProvider(providerId)
    }

    @Query("UPDATE providers SET isDefault = 0")
    suspend fun clearDefaultProviderFlags()

    @Query("UPDATE providers SET isDefault = 1 WHERE id = :providerId")
    suspend fun markDefaultProvider(providerId: String)

    @Query("UPDATE providers SET defaultModel = :modelId WHERE id = :providerId")
    suspend fun updateProviderDefaultModel(providerId: String, modelId: String)

    // Models
    @Query("SELECT * FROM models ORDER BY providerId ASC, id ASC")
    fun observeModels(): Flow<List<ModelEntity>>

    @Query("SELECT * FROM models WHERE providerId = :providerId ORDER BY id ASC")
    suspend fun getModelsForProvider(providerId: String): List<ModelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertModels(models: List<ModelEntity>)

    @Query("DELETE FROM models WHERE providerId = :providerId AND isCustom = 0")
    suspend fun deleteNonCustomModelsForProvider(providerId: String)

    @Query("DELETE FROM models WHERE providerId = :providerId AND id = :modelId")
    suspend fun deleteModel(providerId: String, modelId: String)

    // Usage Records
    @Query("SELECT * FROM usage_records ORDER BY timestampMs DESC")
    fun observeUsageRecords(): Flow<List<UsageRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsageRecord(record: UsageRecordEntity)

    @Query("DELETE FROM usage_records")
    suspend fun clearUsageRecords()

    // Agent Logs
    @Query("SELECT * FROM agent_logs ORDER BY timestampMs DESC LIMIT 200")
    fun observeAgentLogs(): Flow<List<AgentLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAgentLog(log: AgentLogEntity)

    @Query("DELETE FROM agent_logs")
    suspend fun clearAgentLogs()

    // Custom Webhook Tools
    @Query("SELECT * FROM custom_tools ORDER BY name ASC")
    fun observeCustomTools(): Flow<List<CustomToolEntity>>

    @Query("SELECT * FROM custom_tools ORDER BY name ASC")
    suspend fun getCustomToolsOnce(): List<CustomToolEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomTool(tool: CustomToolEntity)

    @Query("DELETE FROM custom_tools WHERE name = :name")
    suspend fun deleteCustomTool(name: String)

    @Query("DELETE FROM custom_tools")
    suspend fun clearCustomTools()

    @Query("DELETE FROM projects")
    suspend fun deleteAllProjects()

    @Query("DELETE FROM providers")
    suspend fun deleteAllProviders()

    @Query("DELETE FROM models")
    suspend fun deleteAllModels()

    // Content Reports
    @Query("SELECT * FROM content_reports ORDER BY timestampMs DESC")
    fun observeContentReports(): Flow<List<ContentReportEntity>>

    @Query("SELECT * FROM content_reports ORDER BY timestampMs DESC")
    suspend fun getContentReportsOnce(): List<ContentReportEntity>

    @Query("SELECT * FROM content_reports WHERE messageId = :messageId AND category = :category LIMIT 1")
    suspend fun findContentReport(messageId: String, category: String): ContentReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContentReport(report: ContentReportEntity)

    @Query("DELETE FROM content_reports")
    suspend fun clearContentReports()

    // Search Engines (Built-in & Custom)
    @Query("SELECT * FROM search_engines ORDER BY priority ASC, name ASC")
    fun observeSearchEngines(): Flow<List<SearchEngineEntity>>

    @Query("SELECT * FROM search_engines ORDER BY priority ASC, name ASC")
    suspend fun getSearchEnginesOnce(): List<SearchEngineEntity>

    @Query("SELECT * FROM search_engines WHERE id = :id LIMIT 1")
    suspend fun getSearchEngineById(id: String): SearchEngineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchEngine(engine: SearchEngineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchEngines(engines: List<SearchEngineEntity>)

    @Query("DELETE FROM search_engines WHERE id = :id")
    suspend fun deleteSearchEngineById(id: String)

    @Query("DELETE FROM search_engines WHERE isBuiltIn = 1")
    suspend fun deleteBuiltInSearchEngines()

    @Query("DELETE FROM search_engines")
    suspend fun deleteAllSearchEngines()

    @Query("UPDATE search_engines SET isDefault = 0")
    suspend fun clearDefaultSearchEngineFlags()

    @Query("UPDATE search_engines SET isDefault = 1 WHERE id = :engineId")
    suspend fun markDefaultSearchEngine(engineId: String)

    @Transaction
    suspend fun setDefaultSearchEngine(engineId: String) {
        clearDefaultSearchEngineFlags()
        markDefaultSearchEngine(engineId)
    }
}
