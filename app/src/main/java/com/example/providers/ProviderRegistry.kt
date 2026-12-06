package com.example.providers

import com.example.domain.model.AiModelInfo
import com.example.domain.model.ApiProtocol
import com.example.domain.model.ModelCapabilities
import com.example.domain.model.ProviderConfig
import com.example.providers.anthropic.AnthropicConnector
import com.example.providers.cohere.CohereConnector
import com.example.providers.gemini.GeminiConnector
import com.example.providers.interfaces.AiProviderConnector
import com.example.providers.openai.OpenAiCompatibleConnector

class ProviderFactory(
    private val openAiConnector: OpenAiCompatibleConnector = OpenAiCompatibleConnector(),
    private val anthropicConnector: AnthropicConnector = AnthropicConnector(),
    private val geminiConnector: GeminiConnector = GeminiConnector(),
    private val cohereConnector: CohereConnector = CohereConnector(),
) {
    fun connectorFor(protocol: ApiProtocol): AiProviderConnector = when (protocol) {
        ApiProtocol.OPENAI_COMPATIBLE -> openAiConnector
        ApiProtocol.ANTHROPIC_MESSAGES -> anthropicConnector
        ApiProtocol.GOOGLE_GEMINI -> geminiConnector
        ApiProtocol.COHERE_V2 -> cohereConnector
    }
}

object BuiltInProviders {
    fun defaultProviders(): List<ProviderConfig> = listOf(
        ProviderConfig(
            id = "openai",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "gpt-4o-mini",
            isBuiltIn = true,
            isEnabled = true,
            isDefault = true,
            priority = 1,
        ),
        ProviderConfig(
            id = "anthropic",
            name = "Anthropic Claude",
            baseUrl = "https://api.anthropic.com/v1",
            protocol = ApiProtocol.ANTHROPIC_MESSAGES,
            defaultModel = "claude-sonnet-4-20250514",
            isBuiltIn = true,
            isEnabled = true,
            priority = 2,
        ),
        ProviderConfig(
            id = "gemini",
            name = "Google Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            protocol = ApiProtocol.GOOGLE_GEMINI,
            defaultModel = "gemini-2.5-flash",
            isBuiltIn = true,
            isEnabled = true,
            priority = 3,
        ),
        ProviderConfig(
            id = "deepseek",
            name = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "deepseek-chat",
            isBuiltIn = true,
            isEnabled = true,
            priority = 4,
        ),
        ProviderConfig(
            id = "openrouter",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "openai/gpt-4o-mini",
            isBuiltIn = true,
            isEnabled = true,
            priority = 5,
        ),
        ProviderConfig(
            id = "9router",
            name = "9Router",
            baseUrl = "http://localhost:20128/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "auto",
            isBuiltIn = true,
            isEnabled = true,
            requiresApiKey = false,
            priority = 6,
        ),
        ProviderConfig(
            id = "groq",
            name = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "llama-3.3-70b-versatile",
            isBuiltIn = true,
            isEnabled = true,
            priority = 7,
        ),
        ProviderConfig(
            id = "mistral",
            name = "Mistral AI",
            baseUrl = "https://api.mistral.ai/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "mistral-large-latest",
            isBuiltIn = true,
            isEnabled = true,
            priority = 8,
        ),
        ProviderConfig(
            id = "xai",
            name = "xAI / Grok",
            baseUrl = "https://api.x.ai/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "grok-3-mini",
            isBuiltIn = true,
            isEnabled = true,
            priority = 9,
        ),
        ProviderConfig(
            id = "together",
            name = "Together AI",
            baseUrl = "https://api.together.xyz/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "meta-llama/Llama-3.3-70B-Instruct-Turbo",
            isBuiltIn = true,
            isEnabled = true,
            priority = 10,
        ),
        ProviderConfig(
            id = "fireworks",
            name = "Fireworks AI",
            baseUrl = "https://api.fireworks.ai/inference/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "accounts/fireworks/models/llama-v3p3-70b-instruct",
            isBuiltIn = true,
            isEnabled = true,
            priority = 11,
        ),
        ProviderConfig(
            id = "cohere",
            name = "Cohere",
            baseUrl = "https://api.cohere.com",
            protocol = ApiProtocol.COHERE_V2,
            defaultModel = "command-a-03-2025",
            isBuiltIn = true,
            isEnabled = true,
            priority = 12,
        ),
        ProviderConfig(
            id = "perplexity",
            name = "Perplexity",
            baseUrl = "https://api.perplexity.ai",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "sonar",
            isBuiltIn = true,
            isEnabled = true,
            priority = 13,
        ),
        ProviderConfig(
            id = "ollama",
            name = "Ollama (Local)",
            baseUrl = "http://localhost:11434/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "llama3.2",
            isBuiltIn = true,
            isEnabled = true,
            requiresApiKey = false,
            priority = 14,
        ),
        ProviderConfig(
            id = "lmstudio",
            name = "LM Studio (Local)",
            baseUrl = "http://localhost:1234/v1",
            protocol = ApiProtocol.OPENAI_COMPATIBLE,
            defaultModel = "local-model",
            isBuiltIn = true,
            isEnabled = true,
            requiresApiKey = false,
            priority = 15,
        ),
    )

    fun seedModelsForBuiltIns(): List<AiModelInfo> = listOf(
        AiModelInfo("gpt-4o-mini", "GPT-4o mini", "openai", "OpenAI", 128_000, capabilities = ModelCapabilities(vision = true, tools = true)),
        AiModelInfo("gpt-4o", "GPT-4o", "openai", "OpenAI", 128_000, capabilities = ModelCapabilities(vision = true, tools = true)),
        AiModelInfo("o3-mini", "o3-mini", "openai", "OpenAI", 200_000, capabilities = ModelCapabilities(tools = true, reasoning = true)),
        AiModelInfo("claude-sonnet-4-20250514", "Claude Sonnet 4", "anthropic", "Anthropic Claude", 200_000, capabilities = ModelCapabilities(vision = true, tools = true, reasoning = true)),
        AiModelInfo("claude-3-5-haiku-20241022", "Claude 3.5 Haiku", "anthropic", "Anthropic Claude", 200_000, capabilities = ModelCapabilities(vision = true, tools = true)),
        AiModelInfo("gemini-2.5-flash", "Gemini 2.5 Flash", "gemini", "Google Gemini", 1_048_576, capabilities = ModelCapabilities(vision = true, tools = true, reasoning = true, audio = true)),
        AiModelInfo("gemini-2.5-pro", "Gemini 2.5 Pro", "gemini", "Google Gemini", 1_048_576, capabilities = ModelCapabilities(vision = true, tools = true, reasoning = true, audio = true)),
        AiModelInfo("deepseek-chat", "DeepSeek Chat", "deepseek", "DeepSeek", 64_000, capabilities = ModelCapabilities(tools = true)),
        AiModelInfo("deepseek-reasoner", "DeepSeek Reasoner (R1)", "deepseek", "DeepSeek", 64_000, capabilities = ModelCapabilities(reasoning = true)),
        AiModelInfo("openai/gpt-4o-mini", "OpenRouter: GPT-4o mini", "openrouter", "OpenRouter", 128_000, capabilities = ModelCapabilities(vision = true, tools = true)),
        AiModelInfo("auto", "9Router Auto", "9router", "9Router"),
        AiModelInfo("llama-3.3-70b-versatile", "Llama 3.3 70B Versatile", "groq", "Groq", 128_000, capabilities = ModelCapabilities(tools = true)),
        AiModelInfo("mistral-large-latest", "Mistral Large", "mistral", "Mistral AI", 128_000, capabilities = ModelCapabilities(tools = true)),
        AiModelInfo("grok-3-mini", "Grok 3 Mini", "xai", "xAI / Grok", 131_072, capabilities = ModelCapabilities(reasoning = true, tools = true)),
        AiModelInfo("meta-llama/Llama-3.3-70B-Instruct-Turbo", "Llama 3.3 70B Turbo", "together", "Together AI", 128_000, capabilities = ModelCapabilities(tools = true)),
        AiModelInfo("accounts/fireworks/models/llama-v3p3-70b-instruct", "Llama 3.3 70B Instruct", "fireworks", "Fireworks AI", 128_000, capabilities = ModelCapabilities(tools = true)),
        AiModelInfo("command-a-03-2025", "Command A", "cohere", "Cohere", 256_000, capabilities = ModelCapabilities(tools = true)),
        AiModelInfo("sonar", "Perplexity Sonar", "perplexity", "Perplexity", 128_000),
        AiModelInfo("llama3.2", "Llama 3.2 (Local)", "ollama", "Ollama (Local)"),
        AiModelInfo("local-model", "Local Loaded Model", "lmstudio", "LM Studio (Local)"),
    )
}
