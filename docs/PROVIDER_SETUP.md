# Provider & Search Setup Guide — HBA Persian AI Chat
# راهنمای تنظیم ارائه‌دهندگان و موتورهای جستجو

[English](#english) | [فارسی](#persian)

---

<a id="english"></a>
## 🇬🇧 English Guide

### AI Providers & Models
1. Open the navigation drawer (or rail on tablet), tap **Settings**, and open **AI Providers & Keys**.
2. Choose a built-in provider (**OpenAI**, **Anthropic Claude**, **Google Gemini**, **DeepSeek**, **OpenRouter**, **9Router**, **Groq**, **Mistral AI**, **xAI / Grok**, **Together AI**, **Fireworks AI**, **Cohere**, **Perplexity**, **Ollama**, or **LM Studio**) and tap **Edit**.
3. Paste your personal API key (encrypted at rest via **Android Keystore AES-256-GCM**; never written to logs or `SharedPreferences`).
4. Tap **Test** to verify endpoint connectivity and **Fetch Models** to populate the complete live model catalog.
5. Expand **Discovered Models** on any provider card to search the full model list and tap any model to set it as that provider's **Default Model**.
6. For **Ollama** (`http://localhost:11434/v1`), **LM Studio** (`http://localhost:1234/v1`), or **9Router** (`http://localhost:20128/v1`), loopback `http://` is permitted by `network_security_config.xml`. Remote endpoints require `https://`.
7. To add any custom gateway, tap **Add Custom Provider** and configure Name, Base URL, Protocol (`OpenAI Compatible`, `Anthropic Messages`, `Google Gemini`, `Cohere v2`), Default Model, Custom HTTP Headers, Timeout, Max Output Tokens, Temperature, and Extra JSON Parameters.

### Web Search Engines & Credentials
1. Open **Settings → Web Search & Search APIs** (or tap the **Settings** shortcut inside the in-chat Search Engine selector).
2. **DuckDuckGo** (Instant Answer JSON API) works immediately with zero API keys.
3. **AI Provider Web Search** uses native grounding on supported providers/models (**Gemini**, **Anthropic Claude**, **Perplexity Sonar**, and OpenAI `search-preview`) using your existing AI provider key.
4. For **Tavily**, **Brave Search**, **Exa**, **Serper**, **Bing Search**, **SerpAPI**, **Perplexity Search**, or **Google Custom Search** (requires both API Key and Search Engine ID `cx`), tap the key button on that engine's card to store credentials securely in Android Keystore.
5. Optionally configure a **Custom Search JSON URL (HTTPS)** (such as a self-hosted SearXNG gateway), toggle **Automatic multi-engine fallback**, and toggle **Fetch full readable page excerpts**.

---

<a id="persian"></a>
<div dir="rtl">

## 🇮🇷 راهنمای فارسی

### تنظیم ارائه‌دهندگان هوش مصنوعی و مدل‌ها
۱. منوی کشویی (یا نوار کناری در تبلت) را باز کرده، وارد **تنظیمات** شوید و بخش **ارائه‌دهندگان هوش مصنوعی و کلیدها** را انتخاب کنید.
۲. یکی از ارائه‌دهندگان پیش‌فرض (**OpenAI**، **Anthropic Claude**، **Google Gemini**، **DeepSeek**، **OpenRouter**، **9Router**، **Groq**، **Mistral AI**، **xAI / Grok**، **Together AI**، **Fireworks AI**، **Cohere**، **Perplexity**، **Ollama** یا **LM Studio**) را انتخاب و ویرایش کنید.
۳. کلید API شخصی خود را وارد کنید (کلیدها با استاندارد **AES-256-GCM** در **Android Keystore** رمزنگاری می‌شوند).
۴. گزینه **آزمایش اتصال (Test)** را بزنید و سپس با **دریافت مدل‌ها (Fetch Models)** فهرست کامل مدل‌ها را دریافت کنید.
۵. با باز کردن بخش **مدل‌های یافت‌شده** روی کارت هر ارائه‌دهنده، می‌توانید در تمام مدل‌ها جستجو کرده و هر مدل را به‌عنوان **مدل پیش‌فرض** آن ارائه‌دهنده ذخیره کنید.
۶. برای سرویس‌های محلی **Ollama**، **LM Studio** یا **9Router** روی `localhost` پروتکل `http://` مجاز است؛ برای سرورهای راه دور استفاده از `https://` الزامی است.

### تنظیم موتورهای جستجوی وب
۱. به مسیر **تنظیمات ← جستجوی وب و کلیدهای جستجو** بروید (یا از داخل انتخابگر موتور جستجو در صفحه چت روی دکمه تنظیمات بزنید).
۲. موتور **DuckDuckGo** بدون نیاز به کلید API آماده استفاده است.
۳. گزینه **AI Provider Web Search** در صورت پشتیبانی مدل فعال (**Gemini**، **Claude**، **Perplexity** و مدل‌های `search-preview` در OpenAI) از جستجوی بومی همان ارائه‌دهنده استفاده می‌کند.
۴. برای موتورهای **Tavily**، **Brave Search**، **Exa**، **Serper**، **Bing Search**، **SerpAPI**، **Perplexity Search** و **Google Custom Search** (نیازمند کلید API و شناسه `cx`)، کلید خود را روی کارت هر موتور ثبت کنید تا در Android Keystore ذخیره شود.
۵. در صورت تمایل می‌توانید نشانی **جستجوی سفارشی HTTPS**، گزینه **جایگزینی خودکار** و گزینه **دریافت متن کامل صفحات برتر** را فعال یا غیرفعال کنید.

</div>
