# HBA Persian AI Chat

A bilingual (English & Persian/Farsi) multi-provider AI chatbot and extensible AI agent Android application (`com.hba.persianai.chat`) featuring a Gold & Black brand identity, Light theme default with Dark Obsidian & Gold mode, intelligent mixed RTL/LTR bidi Markdown rendering, real-time SSE streaming, multi-step tool calling, multi-model comparison, and Android Keystore AES-256-GCM secret storage.

> **Platform Note:** Built with native Android (Kotlin + Jetpack Compose, Material 3, Room SQLite, OkHttp SSE, Jetpack DataStore) because this build environment provides the Android SDK/Gradle toolchain without a Flutter SDK.

## Implemented Features
- **Brand & Adaptive Launcher Icon**: Black (`#0A0A0A`) & Gold (`#D4AF37`) adaptive launcher icon (`HBA Persian AI`) with density-specific PNG fallbacks.
- **Bilingual EN / FA & Smart Bidi Engine**: Instant language switching without restart, full RTL drawer/navigation/bubbles, bundled `Vazirmatn` + `Plus Jakarta Sans` + `JetBrains Mono` fonts, per-block RTL/LTR detection, Unicode LRI/PDI isolates for inline technical tokens (`Nginx`, `Ubuntu 24.04`, URLs, paths, commands), strictly LTR syntax-highlighted code blocks with copy button, and mixed Persian/English Markdown tables.
- **Multi-Provider Connectors (Real HTTP & SSE)**:
  - OpenAI (`https://api.openai.com/v1`)
  - Anthropic Claude (`https://api.anthropic.com/v1`)
  - Google Gemini (`https://generativelanguage.googleapis.com/v1beta`)
  - DeepSeek (`https://api.deepseek.com/v1`, including `reasoning_content`)
  - OpenRouter (`https://openrouter.ai/api/v1`, with dynamic model pricing/capabilities)
  - 9Router (configurable endpoint & OpenAI-compatible protocol)
  - Groq, Mistral AI, xAI/Grok, Together AI, Fireworks AI, Cohere v2, Perplexity, Ollama, LM Studio, and Custom Providers.
- **Universal Custom Provider System**: Add/edit/delete providers, choose protocol, configure headers, timeouts, max tokens, temperature, extra JSON params, test connectivity, and discover/add models.
- **AI Agent Engine & Tool Registry**: Calculator, Date & Persian Jalali Calendar, JSON Formatter, Text & Persian Normalizer, Attached File Reader, permission-gated HTTPS Request & Web Search tools, plus Custom Webhook tools and Agent Execution Logs.
- **Multi-Model Comparison & Smart Routing**: Concurrent streaming comparison across 2–4 models, preferred response adoption, Manual / Priority Failover / Health-aware routing, and per-message attribution.
- **Multimodal Attachments**: Zero-permission Android Photo Picker (`PickVisualMedia`) for images and SAF (`OpenDocument`) for documents/PDFs.
- **Security & Persistence**: Room SQLite (`HbaDatabase`), Jetpack DataStore preferences, JSON export/import, and Android Keystore AES-256-GCM vault (`AndroidKeyStoreSecureStorage`).

## Pending / Scope Notes
- Voice input (microphone speech-to-text) and audio/video playback pipelines are architected in model capabilities and attachments for future iteration and are intentionally omitted from active UI controls rather than mocked.
- Direct device-side API key storage uses Android Keystore AES-256-GCM; as disclosed in-app, client-side secrets cannot achieve absolute extraction immunity on rooted/compromised devices without an optional backend proxy gateway.

## Build & Test Instructions
```bash
# Run unit & Robolectric tests
gradle :app:testDebugUnitTest

# Build Debug APK
gradle :app:assembleDebug

# Build Release APK
gradle :app:assembleRelease
```
APK outputs are generated under `app/build/outputs/apk/debug/` and `app/build/outputs/apk/release/`.
