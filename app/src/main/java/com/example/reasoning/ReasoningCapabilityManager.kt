package com.example.reasoning

import com.example.core.security.SecureKeyStore
import com.example.domain.model.AiModelInfo
import com.example.domain.model.ApiProtocol
import com.example.domain.model.ProviderConfig
import com.example.domain.model.ProviderHealthStatus
import com.example.domain.model.ReasoningConfiguration
import com.example.domain.model.ReasoningEffort
import com.example.domain.model.ReasoningMetadata
import com.example.domain.model.ReasoningSupportLevel

data class ReasoningCapabilityInfo(
    val supportsReasoning: Boolean,
    val supportLevel: ReasoningSupportLevel,
    val availableLevels: List<ReasoningEffort>,
    val supportsEffortConfig: Boolean,
    val exposesSummary: Boolean,
    val notice: String,
)

data class SmartReasoningSelection(
    val provider: ProviderConfig,
    val modelId: String,
    val apiKey: String?,
    val capability: ReasoningCapabilityInfo,
)

class ReasoningCapabilityManager {

    fun inspectCapability(
        provider: ProviderConfig,
        modelId: String,
        modelInfo: AiModelInfo?,
    ): ReasoningCapabilityInfo {
        val m = modelId.lowercase()
        return when {
            // Anthropic Extended Thinking
            provider.protocol == ApiProtocol.ANTHROPIC_MESSAGES &&
                (m.contains("claude-3-7") || m.contains("claude-sonnet-4") || m.contains("claude-opus-4") || m.contains("claude-haiku-4")) ->
                ReasoningCapabilityInfo(
                    supportsReasoning = true,
                    supportLevel = ReasoningSupportLevel.FULL_CONFIGURABLE,
                    availableLevels = listOf(ReasoningEffort.STANDARD, ReasoningEffort.HIGH, ReasoningEffort.MAXIMUM),
                    supportsEffortConfig = true,
                    exposesSummary = true,
                    notice = "Anthropic Extended Thinking enabled via budget_tokens.",
                )

            // Google Gemini Thinking
            provider.protocol == ApiProtocol.GOOGLE_GEMINI &&
                (m.contains("2.5") || m.contains("gemini-3") || m.contains("thinking")) ->
                ReasoningCapabilityInfo(
                    supportsReasoning = true,
                    supportLevel = ReasoningSupportLevel.FULL_CONFIGURABLE,
                    availableLevels = listOf(ReasoningEffort.STANDARD, ReasoningEffort.HIGH, ReasoningEffort.MAXIMUM),
                    supportsEffortConfig = true,
                    exposesSummary = true,
                    notice = "Google Gemini Thinking enabled via thinkingConfig.",
                )

            // OpenAI reasoning models (o1 / o3 / o4 / gpt-5)
            isOpenAiReasoningModelId(m) ->
                ReasoningCapabilityInfo(
                    supportsReasoning = true,
                    supportLevel = ReasoningSupportLevel.FULL_CONFIGURABLE,
                    availableLevels = listOf(ReasoningEffort.STANDARD, ReasoningEffort.HIGH, ReasoningEffort.MAXIMUM),
                    supportsEffortConfig = true,
                    exposesSummary = provider.id == "openrouter",
                    notice = if (provider.id == "openrouter") {
                        "OpenAI/OpenRouter reasoning_effort enabled."
                    } else {
                        "OpenAI reasoning_effort enabled (internal chain-of-thought remains private)."
                    },
                )

            // DeepSeek Reasoner / R1 / QwQ
            m.contains("deepseek-reasoner") || m.contains("deepseek-r1") || m.contains("qwq") ->
                ReasoningCapabilityInfo(
                    supportsReasoning = true,
                    supportLevel = ReasoningSupportLevel.MODEL_FIXED,
                    availableLevels = listOf(ReasoningEffort.STANDARD),
                    supportsEffortConfig = false,
                    exposesSummary = true,
                    notice = "Fixed reasoning model ($modelId); emits public reasoning summary.",
                )

            // xAI Grok reasoning models
            m.contains("grok-3-mini") || m.contains("grok-4") ->
                ReasoningCapabilityInfo(
                    supportsReasoning = true,
                    supportLevel = ReasoningSupportLevel.FULL_CONFIGURABLE,
                    availableLevels = listOf(ReasoningEffort.STANDARD, ReasoningEffort.HIGH),
                    supportsEffortConfig = true,
                    exposesSummary = true,
                    notice = "Grok reasoning_effort enabled.",
                )

            // Explicit model metadata capability discovered from provider API
            modelInfo?.capabilities?.reasoning == true ->
                ReasoningCapabilityInfo(
                    supportsReasoning = true,
                    supportLevel = ReasoningSupportLevel.MODEL_FIXED,
                    availableLevels = listOf(ReasoningEffort.STANDARD, ReasoningEffort.HIGH),
                    supportsEffortConfig = true,
                    exposesSummary = true,
                    notice = "Provider metadata indicates reasoning support for $modelId.",
                )

            else ->
                ReasoningCapabilityInfo(
                    supportsReasoning = false,
                    supportLevel = ReasoningSupportLevel.UNSUPPORTED,
                    availableLevels = emptyList(),
                    supportsEffortConfig = false,
                    exposesSummary = false,
                    notice = "Model '$modelId' (${provider.name}) does not expose an official Deep Reasoning mode.",
                )
        }
    }

    fun buildMetadata(
        config: ReasoningConfiguration,
        provider: ProviderConfig,
        modelId: String,
        modelInfo: AiModelInfo?,
    ): Pair<ReasoningConfiguration, ReasoningMetadata> {
        if (!config.enabled) {
            return config to ReasoningMetadata(requested = false, applied = false)
        }
        val cap = inspectCapability(provider, modelId, modelInfo)
        val effectiveConfig = if (cap.supportsReasoning) config else ReasoningConfiguration(enabled = false)
        val meta = ReasoningMetadata(
            requested = true,
            effort = config.effort,
            applied = cap.supportsReasoning,
            supportLevel = cap.supportLevel,
            exposesSummary = cap.exposesSummary,
            note = cap.notice,
        )
        return effectiveConfig to meta
    }

    suspend fun selectBestReasoningCandidate(
        allProviders: List<ProviderConfig>,
        allModels: List<AiModelInfo>,
        keyStore: SecureKeyStore,
        preferredProviderId: String?,
        preferredModelId: String?,
    ): SmartReasoningSelection? {
        val enabled = allProviders.filter { it.isEnabled && it.healthStatus != ProviderHealthStatus.UNREACHABLE }
        val candidates = mutableListOf<Triple<SmartReasoningSelection, Double, Int>>()

        for (prov in enabled) {
            val key = keyStore.getApiKey(prov.id)
            if (prov.requiresApiKey && key.isNullOrBlank()) continue

            val provModels = allModels.filter { it.providerId == prov.id }.ifEmpty {
                listOf(AiModelInfo(prov.defaultModel, prov.defaultModel, prov.id, prov.name))
            }
            for (model in provModels) {
                val cap = inspectCapability(prov, model.id, model)
                if (!cap.supportsReasoning) continue
                val isCurrentMatch = prov.id == preferredProviderId && model.id == preferredModelId
                val costScore = (model.pricing.inputPerMillionUsd ?: 5.0) + (if (isCurrentMatch) -1.0 else 0.0)
                val healthPenalty = when (prov.healthStatus) {
                    ProviderHealthStatus.HEALTHY -> 0
                    ProviderHealthStatus.UNKNOWN -> 1
                    ProviderHealthStatus.DEGRADED -> 2
                    ProviderHealthStatus.UNREACHABLE -> 5
                }
                val selection = SmartReasoningSelection(prov, model.id, key, cap)
                candidates.add(Triple(selection, costScore, healthPenalty * 100 + prov.priority))
            }
        }

        return candidates
            .sortedWith(compareBy<Triple<SmartReasoningSelection, Double, Int>> { it.third }.thenBy { it.second })
            .firstOrNull()
            ?.first
    }

    companion object {
        fun isOpenAiReasoningModelId(modelId: String): Boolean {
            val m = modelId.lowercase()
            return m.startsWith("o1") || m.contains("/o1") ||
                m.startsWith("o3") || m.contains("/o3") ||
                m.startsWith("o4") || m.contains("/o4") ||
                m.startsWith("gpt-5") || m.contains("/gpt-5")
        }

        fun anthropicThinkingBudget(effort: ReasoningEffort): Int = when (effort) {
            ReasoningEffort.STANDARD -> 2048
            ReasoningEffort.HIGH -> 8192
            ReasoningEffort.MAXIMUM -> 16384
        }

        fun geminiThinkingBudget(effort: ReasoningEffort): Int = when (effort) {
            ReasoningEffort.STANDARD -> 2048
            ReasoningEffort.HIGH -> 8192
            ReasoningEffort.MAXIMUM -> 24576
        }
    }
}
