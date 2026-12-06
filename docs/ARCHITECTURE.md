# Architecture & API Integration — HBA Persian AI Chat

## Layered Architecture
- **UI (`com.example.ui`)**: Jetpack Compose Material 3 screens (`ChatScreen`, `ProvidersScreen`, `ModelsScreen`, `CompareScreen`, `AgentScreen`, `UsageScreen`, `SettingsScreen`) and adaptive phone/tablet navigation (`HbaRootApp`), observing `StateFlow` from `MainViewModel`.
- **Localization & Bidi (`com.example.localization`)**: Instant bilingual `AppStrings` (`en` / `fa`) and `BidiTextProcessor` for per-block RTL/LTR detection, Markdown parsing, LTR code isolation, and Unicode LRI/PDI wrapping of technical tokens inside Persian prose.
- **Domain (`com.example.domain.model`)**: Immutable Kotlin data classes and sealed `StreamEvent` contract.
- **Provider Adapters (`com.example.providers`)**: Independent connectors implementing `AiProviderConnector`:
  - `OpenAiCompatibleConnector` (`/chat/completions` SSE + `/models`)
  - `AnthropicConnector` (`/messages` SSE + `/models`)
  - `GeminiConnector` (`/models/{id}:streamGenerateContent?alt=sse` + `/models`)
  - `CohereConnector` (`/v2/chat` SSE + `/v1/models`)
- **Agent Engine (`com.example.agent`)**: `AgentEngine` orchestrates iterative tool calling with `ToolRegistry`, timeout budgets, explicit `ToolPermissionRequester` approvals, and persistent `AgentLogEntry` records.
- **Routing (`com.example.routing`)**: `SmartProviderRouter` resolves provider candidates according to Manual, Priority Failover, or Health-aware strategies.
- **Persistence & Security (`com.example.data`, `com.example.core.security`)**: Room SQLite (`HbaDatabase`), Jetpack DataStore (`SettingsRepository`), and `AndroidKeyStoreSecureStorage` (AES-256-GCM).
