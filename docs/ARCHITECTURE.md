# Architecture & API Integration — HBA Persian AI Chat

[English](#english) | [فارسی](#persian)

---

<a id="english"></a>
## 🇬🇧 Technical Architecture

- **UI (`com.example.ui`)**: Jetpack Compose Material 3 screens (`ChatScreen`, `CompareScreen`, `SettingsScreen`, `ProvidersScreen`, `ModelsScreen`, `AgentScreen`, `UsageScreen`, `SearchSettingsScreen`) and adaptive phone/tablet shell (`HbaRootApp`), observing `StateFlow` from `MainViewModel`.
- **Localization & Bidi (`com.example.localization`)**: Instant bilingual `AppStrings` (`en` / `fa`) and `BidiTextProcessor` for per-block RTL/LTR detection, Markdown parsing, strict LTR code blocks, and Unicode LRI/PDI wrapping of technical tokens inside Persian prose.
- **Domain (`com.example.domain.model`)**: Immutable Kotlin domain contracts (`Project`, `Conversation`, `ChatMessage`, `MessageAttachment`, `SearchEngineId`, `SearchCitation`, `WebSearchMetadata`, `ReasoningConfiguration`, `ReasoningMetadata`, `DeviceTimeContext`, `StreamEvent`).
- **Context Assembly (`com.example.chat`)**: `ChatContextBuilder` builds per-turn system instructions injecting optional send-time `DeviceTimeContext`, external `WebSearchManager` snippets/excerpts, attachment limitation notes, and honest reasoning notices.
- **Attachments & Time (`com.example.core`)**:
  - `AttachmentManager`, `ImageAttachmentService` (1440px downsampling + `FileProvider` camera capture), and `FileExtractionService` (pure-Kotlin DOCX/XLSX ZIP+XML extraction, PDF literal/FlateDecode extraction, CSV, JSON, XML, TXT, and source code with size guardrails).
  - `DeviceTimeService` capturing local date/time, DST-aware UTC offset, IANA time zone, UTC ISO timestamp, locale, and Iranian Jalali date strictly at send time.
- **Modular Web Search (`com.example.search`)**: `SearchEngineSelector` (live credential readiness & Automatic priority selection) and `WebSearchManager` (execution, multi-engine fallback, and top-3 `PageContentFetcher` excerpt retrieval) across Tavily, Brave, Exa, Serper, Google CSE, Bing, SerpAPI, Perplexity, DuckDuckGo, Provider Native Search, and Custom HTTPS endpoints.
- **Deep Reasoning (`com.example.reasoning`)**: `ReasoningCapabilityManager` maps provider/model reasoning capabilities and budgets (`reasoning_effort`, Anthropic `thinking.budget_tokens`, Gemini `thinkingConfig`, DeepSeek `deepseek-reasoner`, Grok `grok-3-mini`) and supports smart reasoning model selection.
- **Provider Adapters (`com.example.providers`)**: Independent connectors implementing `AiProviderConnector`:
  - `OpenAiCompatibleConnector` (`/chat/completions` SSE + `/models` + `reasoning_effort` + `web_search_options` + Perplexity `citations`)
  - `AnthropicConnector` (`/messages` SSE + `/models` + PDF `document` + `thinking` + `web_search_20250305`)
  - `GeminiConnector` (`/models/{id}:streamGenerateContent?alt=sse` + `/models` + `thinkingConfig` + `google_search` grounding citations)
  - `CohereConnector` (`/v2/chat` SSE + `/v1/models`)
- **Agent Engine (`com.example.agent`)**: `AgentEngine` orchestrates multi-step tool calling with `ToolRegistry`, timeout/iteration budgets, explicit `ToolPermissionRequester` approvals, and persistent `AgentLogEntry` logs.
- **Routing, Persistence & Security (`com.example.routing`, `com.example.data`, `com.example.core.security`)**: `SmartProviderRouter`, Room SQLite (`HbaDatabase` v3 with `MIGRATION_2_3`), Jetpack DataStore (`SettingsRepository`), JSON export/import, and `AndroidKeyStoreSecureStorage` (AES-256-GCM).

---

<a id="persian"></a>
<div dir="rtl">

## 🇮🇷 معماری فنی برنامه

- **رابط کاربری (`com.example.ui`)**: پیاده‌سازی‌شده با Jetpack Compose Material 3 شامل صفحات `ChatScreen`، `CompareScreen`، `SettingsScreen`، `ProvidersScreen`، `ModelsScreen`، `AgentScreen`، `UsageScreen` و `SearchSettingsScreen` با ناوبری واکنش‌گرای گوشی/تبلت (`HbaRootApp`) و مدیریت وضعیت در `MainViewModel`.
- **دوزبانه‌سازی و Bidi (`com.example.localization`)**: تعویض آنی رشته‌های فارسی/انگلیسی در `AppStrings` و پردازش هوشمند جهت پاراگراف، جداول، کدهای LTR و ایزوله‌سازی اصطلاحات فنی درون متن فارسی در `BidiTextProcessor`.
- **ساخت زمینه پیام (`com.example.chat`)**: کلاس `ChatContextBuilder` زمینه پیام را با ساعت سیستم دستگاه، نتایج جستجوی وب، هشدارهای فایل پیوست و وضعیت استدلال عمیق به‌صورت شفاف می‌سازد.
- **پیوست فایل و ساعت دستگاه (`com.example.core`)**:
  - `AttachmentManager`، `ImageAttachmentService` (بهینه‌سازی تصویر و ثبت عکس دوربین با `FileProvider`) و `FileExtractionService` (استخراج بومی DOCX، XLSX، PDF، CSV، JSON، XML و کدهای برنامه‌نویسی).
  - `DeviceTimeService` برای ثبت دقیق تاریخ میلادی/شمسی، ساعت محلی، منطقه زمانی IANA و اختلاف UTC با احتساب تغییر ساعت تابستانی در لحظه ارسال.
- **جستجوی وب ماژولار (`com.example.search`)**: `SearchEngineSelector` برای ارزیابی وضعیت آماده‌به‌کار موتورها و `WebSearchManager` برای اجرا، جایگزینی خودکار در خطا و دریافت متن صفحات برتر.
- **استدلال عمیق (`com.example.reasoning`)**: `ReasoningCapabilityManager` برای تشخیص پشتیبانی مدل‌ها از استدلال، تنظیم شدت (`Standard` / `High` / `Maximum`) و انتخاب خودکار مدل استدلال‌گر.
- **آداپتورهای ارائه‌دهندگان (`com.example.providers`)**: پیاده‌سازی‌های مستقل `OpenAiCompatibleConnector`، `AnthropicConnector`، `GeminiConnector` و `CohereConnector`.
- **عامل هوشمند، مسیریابی و ذخیره‌سازی**: `AgentEngine` به همراه `SmartProviderRouter`، پایگاه‌داده **Room SQLite** نسخه ۳ (`MIGRATION_2_3`)، `SettingsRepository` و گاوصندوق رمزنگاری‌شده **Android Keystore AES-256-GCM**.

</div>
