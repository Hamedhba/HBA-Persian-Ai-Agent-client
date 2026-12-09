package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AgentSettings
import com.example.domain.model.AppSettings
import com.example.domain.model.RoutingStrategy
import com.example.domain.model.SearchEngineId
import com.example.domain.model.SearchSelectionMode
import com.example.domain.model.ToolPermissionMode
import com.example.localization.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "hba_settings")

data class UpdateCacheSnapshot(
    val lastCheckAtMs: Long? = null,
    val cachedReleaseJson: String? = null,
    val dismissedVersionTag: String? = null,
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val DEFAULT_PROVIDER_ID = stringPreferencesKey("default_provider_id")
        val DEFAULT_MODEL_ID = stringPreferencesKey("default_model_id")
        val ROUTING_STRATEGY = stringPreferencesKey("routing_strategy")
        val AUTO_FAILOVER = booleanPreferencesKey("auto_failover")
        val MAX_RETRIES = intPreferencesKey("max_retries")
        val MARKDOWN_ENABLED = booleanPreferencesKey("markdown_enabled")
        val MAX_CONTEXT_MESSAGES = intPreferencesKey("max_context_messages")
        val DEFAULT_MAX_TOKENS = intPreferencesKey("default_max_tokens")
        val DEFAULT_TEMPERATURE = floatPreferencesKey("default_temperature")
        val NETWORK_TIMEOUT_SECONDS = intPreferencesKey("network_timeout_seconds")
        val DEFAULT_SEARCH_ENGINE = stringPreferencesKey("default_search_engine")
        val SEARCH_FALLBACK_ENABLED = booleanPreferencesKey("search_fallback_enabled")
        val FETCH_SEARCH_PAGE_CONTENT = booleanPreferencesKey("fetch_search_page_content")
        val CUSTOM_SEARCH_URL = stringPreferencesKey("custom_search_url")
        val SEARCH_SELECTION_MODE = stringPreferencesKey("search_selection_mode")
        val SELECTED_SEARCH_ENGINE_IDS = stringPreferencesKey("selected_search_engine_ids")
        val SEARCH_TIMEOUT_SECONDS = intPreferencesKey("search_timeout_seconds")
        val SEARCH_MAX_RETRIES = intPreferencesKey("search_max_retries")
        val SEARCH_MAX_RESULTS = intPreferencesKey("search_max_results")
        val SEARCH_LANGUAGE = stringPreferencesKey("search_language")
        val AUTO_SELECT_REASONING_MODEL = booleanPreferencesKey("auto_select_reasoning_model")
        val ALWAYS_INCLUDE_CURRENT_TIME = booleanPreferencesKey("always_include_current_time")
        val REPORT_ENDPOINT_URL = stringPreferencesKey("report_endpoint_url")
        val UPDATE_LAST_CHECK_MS = longPreferencesKey("update_last_check_ms")
        val UPDATE_CACHED_RELEASE_JSON = stringPreferencesKey("update_cached_release_json")
        val UPDATE_DISMISSED_TAG = stringPreferencesKey("update_dismissed_tag")
        val AGENT_SYSTEM_PROMPT = stringPreferencesKey("agent_system_prompt")
        val AGENT_CUSTOM_INSTRUCTIONS = stringPreferencesKey("agent_custom_instructions")
        val AGENT_MAX_ITERATIONS = intPreferencesKey("agent_max_iterations")
        val AGENT_MAX_EXEC_SECONDS = intPreferencesKey("agent_max_exec_seconds")
        val AGENT_TOOL_PERMISSIONS = stringPreferencesKey("agent_tool_permissions")
    }

    val updateCacheFlow: Flow<UpdateCacheSnapshot> = context.settingsDataStore.data.map { prefs ->
        UpdateCacheSnapshot(
            lastCheckAtMs = prefs[Keys.UPDATE_LAST_CHECK_MS],
            cachedReleaseJson = prefs[Keys.UPDATE_CACHED_RELEASE_JSON],
            dismissedVersionTag = prefs[Keys.UPDATE_DISMISSED_TAG],
        )
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val defaultAgent = AgentSettings()
        AppSettings(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            darkTheme = prefs[Keys.DARK_THEME] ?: false, // Light theme by default
            defaultProviderId = prefs[Keys.DEFAULT_PROVIDER_ID] ?: "openai",
            defaultModelId = prefs[Keys.DEFAULT_MODEL_ID] ?: "gpt-4o-mini",
            routingStrategy = runCatching {
                RoutingStrategy.valueOf(prefs[Keys.ROUTING_STRATEGY] ?: RoutingStrategy.MANUAL.name)
            }.getOrDefault(RoutingStrategy.MANUAL),
            autoFailover = prefs[Keys.AUTO_FAILOVER] ?: true,
            maxRetries = prefs[Keys.MAX_RETRIES] ?: 1,
            markdownEnabled = prefs[Keys.MARKDOWN_ENABLED] ?: true,
            maxContextMessages = prefs[Keys.MAX_CONTEXT_MESSAGES] ?: 20,
            defaultMaxOutputTokens = prefs[Keys.DEFAULT_MAX_TOKENS] ?: 4096,
            defaultTemperature = prefs[Keys.DEFAULT_TEMPERATURE] ?: 0.7f,
            networkTimeoutSeconds = prefs[Keys.NETWORK_TIMEOUT_SECONDS] ?: 60,
            defaultSearchEngine = runCatching {
                SearchEngineId.valueOf(prefs[Keys.DEFAULT_SEARCH_ENGINE] ?: SearchEngineId.AUTOMATIC.name)
            }.getOrDefault(SearchEngineId.AUTOMATIC),
            searchFallbackEnabled = prefs[Keys.SEARCH_FALLBACK_ENABLED] ?: true,
            fetchSearchPageContent = prefs[Keys.FETCH_SEARCH_PAGE_CONTENT] ?: true,
            customSearchUrl = prefs[Keys.CUSTOM_SEARCH_URL] ?: "",
            searchSelectionMode = runCatching {
                SearchSelectionMode.valueOf(prefs[Keys.SEARCH_SELECTION_MODE] ?: SearchSelectionMode.AUTO.name)
            }.getOrDefault(SearchSelectionMode.AUTO),
            selectedSearchEngineIds = decodeStringSet(prefs[Keys.SELECTED_SEARCH_ENGINE_IDS]),
            searchTimeoutSeconds = prefs[Keys.SEARCH_TIMEOUT_SECONDS] ?: 18,
            searchMaxRetries = prefs[Keys.SEARCH_MAX_RETRIES] ?: 1,
            searchMaxResults = prefs[Keys.SEARCH_MAX_RESULTS] ?: 6,
            searchLanguage = prefs[Keys.SEARCH_LANGUAGE] ?: "en",
            autoSelectReasoningModel = prefs[Keys.AUTO_SELECT_REASONING_MODEL] ?: false,
            alwaysIncludeCurrentTime = prefs[Keys.ALWAYS_INCLUDE_CURRENT_TIME] ?: false,
            reportEndpointUrl = prefs[Keys.REPORT_ENDPOINT_URL] ?: "",
            agentSettings = AgentSettings(
                systemPrompt = prefs[Keys.AGENT_SYSTEM_PROMPT] ?: defaultAgent.systemPrompt,
                customInstructions = prefs[Keys.AGENT_CUSTOM_INSTRUCTIONS] ?: "",
                maxIterations = prefs[Keys.AGENT_MAX_ITERATIONS] ?: 5,
                maxExecutionSeconds = prefs[Keys.AGENT_MAX_EXEC_SECONDS] ?: 45,
                toolPermissions = decodeToolPermissions(prefs[Keys.AGENT_TOOL_PERMISSIONS]),
            ),
        )
    }

    suspend fun updateLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun updateDarkTheme(darkTheme: Boolean) {
        context.settingsDataStore.edit { it[Keys.DARK_THEME] = darkTheme }
    }

    suspend fun updateDefaultProviderAndModel(providerId: String, modelId: String) {
        context.settingsDataStore.edit {
            it[Keys.DEFAULT_PROVIDER_ID] = providerId
            it[Keys.DEFAULT_MODEL_ID] = modelId
        }
    }

    suspend fun updateRouting(strategy: RoutingStrategy, autoFailover: Boolean, maxRetries: Int) {
        context.settingsDataStore.edit {
            it[Keys.ROUTING_STRATEGY] = strategy.name
            it[Keys.AUTO_FAILOVER] = autoFailover
            it[Keys.MAX_RETRIES] = maxRetries.coerceIn(0, 4)
        }
    }

    suspend fun updateChatPreferences(
        markdownEnabled: Boolean,
        maxContextMessages: Int,
        maxOutputTokens: Int,
        temperature: Float,
        networkTimeoutSeconds: Int,
    ) {
        context.settingsDataStore.edit {
            it[Keys.MARKDOWN_ENABLED] = markdownEnabled
            it[Keys.MAX_CONTEXT_MESSAGES] = maxContextMessages.coerceIn(2, 100)
            it[Keys.DEFAULT_MAX_TOKENS] = maxOutputTokens.coerceIn(128, 128_000)
            it[Keys.DEFAULT_TEMPERATURE] = temperature.coerceIn(0f, 2f)
            it[Keys.NETWORK_TIMEOUT_SECONDS] = networkTimeoutSeconds.coerceIn(10, 300)
        }
    }

    suspend fun updateSearchSettings(
        defaultEngine: SearchEngineId,
        fallbackEnabled: Boolean,
        fetchPageContent: Boolean,
        customSearchUrl: String,
    ) {
        context.settingsDataStore.edit {
            it[Keys.DEFAULT_SEARCH_ENGINE] = defaultEngine.name
            it[Keys.SEARCH_FALLBACK_ENABLED] = fallbackEnabled
            it[Keys.FETCH_SEARCH_PAGE_CONTENT] = fetchPageContent
            it[Keys.CUSTOM_SEARCH_URL] = customSearchUrl.trim()
        }
    }

    suspend fun updateMultiEngineSearchSelection(
        mode: SearchSelectionMode,
        selectedEngineIds: Set<String>,
    ) {
        context.settingsDataStore.edit {
            it[Keys.SEARCH_SELECTION_MODE] = mode.name
            it[Keys.SELECTED_SEARCH_ENGINE_IDS] = JSONArray(selectedEngineIds.toList()).toString()
        }
    }

    suspend fun updateGlobalSearchExecutionPolicy(
        timeoutSeconds: Int,
        maxRetries: Int,
        maxResults: Int,
        languageCode: String,
    ) {
        context.settingsDataStore.edit {
            it[Keys.SEARCH_TIMEOUT_SECONDS] = timeoutSeconds.coerceIn(5, 60)
            it[Keys.SEARCH_MAX_RETRIES] = maxRetries.coerceIn(0, 3)
            it[Keys.SEARCH_MAX_RESULTS] = maxResults.coerceIn(1, 20)
            it[Keys.SEARCH_LANGUAGE] = languageCode.trim().ifBlank { "en" }
        }
    }

    suspend fun updateAutoSelectReasoningModel(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_SELECT_REASONING_MODEL] = enabled }
    }

    suspend fun updateAlwaysIncludeCurrentTime(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.ALWAYS_INCLUDE_CURRENT_TIME] = enabled }
    }

    suspend fun updateReportEndpointUrl(url: String) {
        context.settingsDataStore.edit { it[Keys.REPORT_ENDPOINT_URL] = url.trim() }
    }

    suspend fun saveUpdateCache(lastCheckAtMs: Long, cachedReleaseJson: String?) {
        context.settingsDataStore.edit {
            it[Keys.UPDATE_LAST_CHECK_MS] = lastCheckAtMs
            if (cachedReleaseJson != null) {
                it[Keys.UPDATE_CACHED_RELEASE_JSON] = cachedReleaseJson
            }
        }
    }

    suspend fun setDismissedUpdateTag(tag: String?) {
        context.settingsDataStore.edit {
            if (tag.isNullOrBlank()) {
                it.remove(Keys.UPDATE_DISMISSED_TAG)
            } else {
                it[Keys.UPDATE_DISMISSED_TAG] = tag
            }
        }
    }

    suspend fun resetAllPreferences() {
        context.settingsDataStore.edit { it.clear() }
    }

    suspend fun updateAgentSettings(agentSettings: AgentSettings) {
        context.settingsDataStore.edit {
            it[Keys.AGENT_SYSTEM_PROMPT] = agentSettings.systemPrompt
            it[Keys.AGENT_CUSTOM_INSTRUCTIONS] = agentSettings.customInstructions
            it[Keys.AGENT_MAX_ITERATIONS] = agentSettings.maxIterations.coerceIn(1, 12)
            it[Keys.AGENT_MAX_EXEC_SECONDS] = agentSettings.maxExecutionSeconds.coerceIn(10, 180)
            it[Keys.AGENT_TOOL_PERMISSIONS] = encodeToolPermissions(agentSettings.toolPermissions)
        }
    }

    private fun encodeToolPermissions(map: Map<String, ToolPermissionMode>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v.name) }
        return obj.toString()
    }

    private fun decodeToolPermissions(raw: String?): Map<String, ToolPermissionMode> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, ToolPermissionMode>()
            obj.keys().forEach { key ->
                result[key] = runCatching { ToolPermissionMode.valueOf(obj.getString(key)) }
                    .getOrDefault(ToolPermissionMode.ASK_EVERY_TIME)
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun decodeStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrDefault(emptySet())
    }
}
