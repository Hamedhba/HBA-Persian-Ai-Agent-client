# HBA Persian AI Chat

[English](#english-documentation) | [فارسی (Persian)](#persian-documentation)

---

<a id="english-documentation"></a>
## 🇬🇧 English Documentation

**HBA Persian AI Chat** (`com.hba.persianai.chat`) is a native Android multi-provider AI chatbot and extensible AI agent platform built with **Kotlin** and **Jetpack Compose (Material 3)**. It features a **Gold & Obsidian Black** brand identity (Light theme by default with Dark Obsidian & Gold mode), true bilingual **English & Persian (Farsi)** localization, intelligent **mixed RTL/LTR bidi Markdown** rendering, real-time SSE streaming, multi-step AI agent tool calling, concurrent multi-model comparison, and **Android Keystore AES-256-GCM** secret management.

> **Platform Note:** Implemented natively in Kotlin + Jetpack Compose (`AGP 9.1.1`, `compileSdk 36`, `minSdk 24`, Room SQLite, OkHttp SSE, Jetpack DataStore).

### Key Features

1. **Brand Identity & Custom Launcher Icon**
   - Obsidian black (`#090909`) and metallic brushed gold (`#D4AF37`) theme, light-first UI with Dark mode toggle in Settings.
   - Custom adaptive Android launcher icon (`ic_launcher` & `ic_launcher_round`) featuring a geometric **HBA** AI agent emblem without text clutter, plus density-specific PNG fallbacks across `mdpi`–`xxxhdpi`.
   - Responsive layouts for phones (RTL/LTR `ModalNavigationDrawer`) and tablets (`NavigationRail` + persistent sidebar).

2. **Bilingual EN / FA & Smart Mixed-Direction (Bidi) Engine**
   - Instant runtime switching between **English** and **Persian (فارسی)** without restarting the app.
   - Full RTL layout support (navigation drawer, bars, cards, chat bubbles, dialogs, forms) when Persian is active.
   - Bundled typography: **Vazirmatn** (Persian), **Plus Jakarta Sans** (Latin), and **JetBrains Mono** (code & endpoints).
   - **Per-block & token-level bidi rendering (`BidiTextProcessor` & `BidiMarkdownView`)**:
     - Automatic RTL/LTR direction detection per paragraph/list/table cell.
     - Unicode LRI/PDI isolates (`\u2066...\u2069`) around URLs, commands, file paths, IP addresses, version numbers, and technical terms inside Persian prose (e.g., `"برای نصب Nginx روی Ubuntu 24.04 از دستور apt استفاده کن."`).
     - Code blocks always render strictly **LTR** with syntax highlighting and one-tap Copy Code.

3. **Modular Multi-Provider Architecture (Real HTTP & SSE Streaming)**
   Every provider family uses an independent adapter implementing `AiProviderConnector`:
   - **OpenAI** (`https://api.openai.com/v1`) — Chat Completions SSE streaming, `/models` discovery, vision & tool calling
   - **Anthropic Claude** (`https://api.anthropic.com/v1`) — Messages API SSE streaming, `/models`, system prompts, tool use
   - **Google Gemini** (`https://generativelanguage.googleapis.com/v1beta`) — `streamGenerateContent?alt=sse`, `/models`, system instructions, function calling, image input
   - **DeepSeek** (`https://api.deepseek.com/v1`) — `deepseek-chat` & `deepseek-reasoner` with collapsible `reasoning_content` display
   - **OpenRouter** (`https://openrouter.ai/api/v1`) — Dynamic model discovery with pricing & capability metadata
   - **9Router** — Dedicated configurable profile with editable Base URL, key management, and OpenAI-compatible discovery/streaming
   - **Cohere v2** (`https://api.cohere.com/v2`), **Groq**, **Mistral AI**, **xAI / Grok**, **Together AI**, **Fireworks AI**, **Perplexity**, **Ollama** (`http://localhost:11434/v1`), **LM Studio** (`http://localhost:1234/v1`), plus unlimited **Custom Providers**

4. **Provider Management, Full Model Discovery & Quick Model Switching**
   - Test connectivity (`Test`) with live latency & health status indicators (`Healthy`, `Degraded`, `Unreachable`).
   - Fetch live models (`Fetch Models`), expand the full discovered model list directly inside each provider card (with search), and tap any model to save it as that provider's **default model**.
   - In-chat **Quick Model Selector** displays **all** models for the selected provider (or all enabled providers) with live search and provider filter chips—no artificial list truncation.

5. **Extensible AI Agent Engine & Tool Registry**
   - Toggle **Agent Mode** per conversation.
   - Built-in tools: **Calculator**, **Date & Persian Jalali Calendar**, **JSON Formatter/Validator**, **Text & Persian Normalizer**, **Attached File Reader**, **HTTPS Request** (permission-gated), and **Web Search** (permission-gated).
   - Add custom **HTTPS Webhook Tools** in Agent settings.
   - Explicit user permission prompt (`Allow Once` / `Deny`) for network-capable or ask-policy tools, configurable per-tool policy (`Ask` / `Auto` / `Blocked`), iteration/timeout limits, and persistent **Agent Execution Logs**.

6. **Multi-Model Comparison, Smart Routing & Analytics**
   - **Compare Screen**: Stream the same prompt concurrently across 2–4 selected models/providers and adopt the preferred response into a new chat.
   - **Smart Routing**: Manual, Priority Failover, or Cost/Health-Aware routing with automatic failover retries.
   - **Usage & Cost Analytics**: Tracks daily/monthly input, output, total tokens, and provider-reported or estimated USD costs per provider and model.

7. **Persistence, Export/Import & Security**
   - **Room SQLite (`HbaDatabase`)** for conversations, messages, providers, discovered models, usage records, agent logs, and custom tools—safely preserving message history across updates and allowing past conversations to be reopened and continued seamlessly.
   - **JSON Export / Import** for single chats or full backups via Android Storage Access Framework (`CreateDocument` / `OpenDocument`).
   - **Android Photo Picker (`PickVisualMedia`)** for images (zero storage permission required).
   - **Android Keystore AES-256-GCM (`AndroidKeyStoreSecureStorage`)** for API key encryption at rest (no keys stored in `SharedPreferences` or logs).
   - **Cleartext Restriction (`network_security_config.xml`)**: Enforces HTTPS globally; HTTP permitted only for local loopbacks (`localhost`, `127.0.0.1`, `10.0.2.2`).

### Project Structure

```text
app/src/main/java/com/example/
├── agent/          # AgentEngine & ToolRegistry (Calculator, Jalali Date, JSON, Text, Web, Webhook)
├── core/           # AndroidKeyStoreSecureStorage (AES-256-GCM), UrlValidator, AttachmentExtractor
├── data/           # Room Entities, AppDao, HbaDatabase, SettingsDataStore, AppRepository, Export/Import
├── domain/         # Domain models & StreamEvent contract
├── localization/   # AppLanguage, AppStrings (EN/FA), BidiTextProcessor
├── providers/      # OpenAiCompatibleConnector, AnthropicConnector, GeminiConnector, CohereConnector
├── routing/        # SmartProviderRouter (Manual, Priority Failover, Cost/Health Aware)
└── ui/             # MainViewModel, HbaRootApp, BidiMarkdownView, Material 3 Theme & Screens
```

### Build & Test

```bash
# Run Unit & Robolectric UI/DB Tests
gradle :app:testDebugUnitTest

# Build Debug APK
gradle :app:assembleDebug

# Build Release APK
gradle :app:assembleRelease
```

APK files are generated in `app/build/outputs/apk/debug/` and `app/build/outputs/apk/release/`.

### Documentation
- [Provider Setup Guide](docs/PROVIDER_SETUP.md)
- [Architecture & API Integration](docs/ARCHITECTURE.md)

### Author
- **Programmed & Developed by:** Hamed Bazargani
- **Email:** Hamed.bazargani@gmail.com

---

<a id="persian-documentation"></a>
<div dir="rtl">

## 🇮🇷 مستندات فارسی (HBA Persian AI Chat)

اپلیکیشن **چت هوش مصنوعی فارسی HBA** (`com.hba.persianai.chat`) یک کلاینت پیشرفته اندروید و پلتفرم عامل هوشمند (AI Agent) چندارائه‌دهنده است که با **Kotlin** و **Jetpack Compose (Material 3)** طراحی و پیاده‌سازی شده است. این برنامه دارای هویت بصری **طلایی و مشکی** (تم روشن پیش‌فرض به همراه تم تیره مشکی و طلایی)، پشتیبانی کامل دوزبانه **فارسی و انگلیسی**، موتور هوشمند تشخیص جهت متن ترکیبی (**RTL/LTR Bidi Markdown**)، استریم لحظه‌ای (SSE)، اجرای ابزارهای عامل هوشمند، مقایسه هم‌زمان چند مدل و نگهداری رمزنگاری‌شده کلیدهای API در **Android Keystore** است.

### ویژگی‌های کلیدی

1. **هویت برند و آیکون اختصاصی**
   - طراحی مدرن با رنگ‌بندی مشکی ابسیدین (`#090909`) و طلایی (`#D4AF37`)، تم روشن پیش‌فرض و قابلیت تغییر به تم تیره در تنظیمات.
   - آیکون تطبیق‌پذیر اختصاصی (Adaptive Launcher Icon) با نماد گرافیکی منحصربه‌فرد عامل هوش مصنوعی و حروف **HBA** بدون نوشته‌های اضافه.
   - طراحی واکنش‌گرا برای موبایل (منوی کشویی راست‌به‌چپ/چپ‌به‌راست) و تبلت (`NavigationRail` + نوار تاریخچه دائمی).

2. **پشتیبانی کامل فارسی و انگلیسی و پردازش هوشمند متن ترکیبی (Bidi)**
   - تغییر آنی زبان بین **فارسی** و **انگلیسی** از بخش تنظیمات بدون نیاز به راه‌اندازی مجدد برنامه.
   - راست‌چین شدن کامل رابط کاربری (منوها، دکمه‌ها، آیکون‌ها، فرم‌ها، گفتگوها و دیالوگ‌ها) در زبان فارسی.
   - فونت‌های داخلی اختصاصی: **Vazirmatn** (برای فارسی)، **Plus Jakarta Sans** (برای انگلیسی) و **JetBrains Mono** (برای کدها و نشانی‌ها).
   - **پردازش هوشمند جهت پاراگراف و کلمات فنی (`BidiTextProcessor`)**:
     - تشخیص خودکار جهت راست‌به‌چپ یا چپ‌به‌راست برای هر پاراگراف، لیست و جدول.
     - حفظ جهت چپ‌به‌راست (LTR) برای URLها، دستورات ترمینال، مسیر فایل‌ها، IPها و نام فناوری‌ها درون متن فارسی (مانند: `برای نصب Nginx روی Ubuntu 24.04 از دستور apt استفاده کن.`).
     - نمایش بلوک‌های کد همواره به‌صورت **LTR** همراه با هایلایت و دکمه کپی سریع.

3. **معماری ماژولار چندارائه‌دهنده (اتصال واقعی HTTP و استریم SSE)**
   هر پروتکل دارای آداپتور مستقل است:
   - **OpenAI**، **Anthropic Claude**، **Google Gemini**، **DeepSeek** (با پشتیبانی از نمایش بخش استدلال `reasoning_content`)
   - **OpenRouter** (با دریافت پویا و نمایش تعرفه و قابلیت مدل‌ها)
   - **9Router** (پروفایل اختصاصی با نشانی قابل ویرایش، مدیریت کلید و دریافت مدل‌ها)
   - **Cohere v2**، **Groq**، **Mistral AI**، **xAI / Grok**، **Together AI**، **Fireworks AI**، **Perplexity**، **Ollama**، **LM Studio** و امکان افزودن **ارائه‌دهنده سفارشی**.

4. **مدیریت ارائه‌دهندگان، مشاهده کامل مدل‌ها و انتخاب مدل پیش‌فرض**
   - آزمایش اتصال (`Test`) و نمایش وضعیت سلامت و تأخیر (سالم، ناپایدار، در دسترس نیست).
   - دریافت فهرست مدل‌ها (`Fetch Models`)، مشاهده و جستجوی **تمامی مدل‌های یافت‌شده** در کارت هر ارائه‌دهنده و ذخیره هر مدل به‌عنوان **مدل پیش‌فرض** آن ارائه‌دهنده.
   - در صفحه چت، انتخابگر سریع مدل **کل فهرست مدل‌ها** را بدون محدودیت تعداد، همراه با فیلتر ارائه‌دهنده و جستجوی لحظه‌ای نمایش می‌دهد.

5. **موتور عامل هوشمند (AI Agent) و ابزارها**
   - فعال‌سازی یا غیرفعال‌سازی حالت **عامل (Agent)** در هر گفتگو.
   - ابزارهای داخلی: ماشین‌حساب، تاریخ میلادی و **تقویم شمسی (جلالی)**، فرمت‌کننده و اعتبارسنج JSON، نرمال‌ساز و تحلیل‌گر متن فارسی، خواننده فایل پیوست، درخواست HTTPS و جستجوی وب، به‌علاوه افزودن **ابزار Webhook سفارشی**.
   - دریافت تأییدیه صریح کاربر برای ابزارهای نیازمند مجوز، تنظیم سیاست هر ابزار (پرسش / خودکار / مسدود)، محدودیت گام و زمان اجرا، و ثبت گزارش کامل اجراها.

6. **مقایسه هم‌زمان مدل‌ها، مسیریابی هوشمند و گزارش مصرف**
   - **مقایسه مدل‌ها**: ارسال یک پرسش به‌صورت هم‌زمان به ۲ تا ۴ مدل و انتخاب بهترین پاسخ برای ادامه در گفتگو.
   - **مسیریابی هوشمند**: انتخاب دستی، جایگزینی خودکار بر اساس اولویت، یا مسیریابی بهینه بر اساس سلامت و هزینه.
   - **تحلیل مصرف و هزینه**: محاسبه توکن‌های ورودی/خروجی و هزینه دلاری (اعلام‌شده توسط API یا تخمینی) به تفکیک روز، ماه، ارائه‌دهنده و مدل.

7. **ذخیره‌سازی پایدار و امنیت**
   - ذخیره‌سازی گفتگوها، پیام‌ها، مدل‌ها و گزارش‌ها در پایگاه‌داده **Room SQLite** با حفظ کامل تاریخچه جهت باز کردن و ادامه تمام چت‌های قبلی.
   - خروجی و ورود گفتگوها با فرمت JSON.
   - انتخاب تصویر با **Android Photo Picker** بدون نیاز به مجوز دسترسی به کل حافظه.
   - رمزنگاری کلیدهای API با استاندارد **AES-256-GCM** در **Android Keystore** و الزام HTTPS برای سرورهای راه دور.

### ساخت و اجرای تست‌ها

```bash
# اجرای تست‌های واحد و Robolectric
gradle :app:testDebugUnitTest

# ساخت APK نسخه آزمایشی (Debug)
gradle :app:assembleDebug

# ساخت APK نسخه نهایی (Release)
gradle :app:assembleRelease
```

### توسعه‌دهنده
- **برنامه‌نویسی و توسعه:** حامد بازرگانی (Hamed Bazargani)
- **ایمیل:** `Hamed.bazargani@gmail.com`

</div>
