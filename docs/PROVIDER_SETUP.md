# Provider Setup Guide — HBA Persian AI Chat

1. Open the navigation drawer and select **Providers**.
2. Choose a built-in provider (e.g., **OpenAI**, **Anthropic Claude**, **Google Gemini**, **DeepSeek**, **OpenRouter**, **9Router**, **Groq**, **Mistral AI**, **xAI / Grok**, **Together AI**, **Fireworks AI**, **Cohere**, **Perplexity**, **Ollama**, or **LM Studio**) and tap **Edit**.
3. Paste your personal API key (stored encrypted via Android Keystore AES-256-GCM; never logged or saved in `SharedPreferences`).
4. Tap **Test** to verify endpoint connectivity and **Fetch Models** to populate the live model catalog.
5. For **Ollama** (`http://localhost:11434/v1`), **LM Studio** (`http://localhost:1234/v1`), or **9Router** (`http://localhost:20128/v1`), loopback `http://` is permitted by `network_security_config.xml`. Remote endpoints require `https://`.
6. To add any other gateway, tap the **+** button and configure Name, Base URL, Protocol (`OpenAI Compatible`, `Anthropic Messages`, `Google Gemini`, `Cohere v2`), Default Model, Custom HTTP Headers, Timeout, Max Output Tokens, Temperature, and Extra JSON Parameters.
