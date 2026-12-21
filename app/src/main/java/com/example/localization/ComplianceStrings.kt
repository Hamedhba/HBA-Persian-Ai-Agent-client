package com.example.localization

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.domain.model.ReportCategory

data class PrivacyPolicySection(
    val id: String,
    val title: String,
    val body: String,
)

data class ComplianceStrings(
    // Content Reporting
    val reportActionLabel: String,
    val reportDialogTitle: String,
    val reportDialogSubtitle: String,
    val reportCategoryLabel: String,
    val reportExplanationLabel: String,
    val reportExplanationHint: String,
    val reportMetadataNote: String,
    val reportSubmitButton: String,
    val reportSubmitting: String,
    val reportSuccessTitle: String,
    val reportSuccessBody: String,
    val reportErrorTitle: String,
    val reportNoBackendTitle: String,
    val reportNoBackendBody: String,
    val reportDuplicateTitle: String,
    val reportDuplicateBody: String,
    val reportEmailDeveloper: String,
    val reportCopyJson: String,
    val reportCopiedJson: String,
    val reportRetry: String,
    val catHarmful: String,
    val catSexual: String,
    val catHate: String,
    val catHarassment: String,
    val catViolence: String,
    val catMisinformation: String,
    val catIllegal: String,
    val catPrivacy: String,
    val catOther: String,

    // Data & Privacy Section
    val dataAndPrivacyTitle: String,
    val dataAndPrivacySubtitle: String,
    val storageSummaryTitle: String,
    val storageConversationsLabel: String,
    val storageAttachmentsLabel: String,
    val storageCacheLabel: String,
    val storageKeysLabel: String,
    val noAccountNotice: String,
    val retentionDistinctionTitle: String,
    val retentionLocalTitle: String,
    val retentionLocalBody: String,
    val retentionExternalTitle: String,
    val retentionExternalBody: String,
    val retentionThirdPartyTitle: String,
    val retentionThirdPartyBody: String,
    // 7 Deletion Operations
    val clearIndividualConv: String,
    val clearIndividualConvDesc: String,
    val clearIndividualConvDialogTitle: String,
    val clearIndividualConvMessagesAction: String,
    val deleteIndividualConvAction: String,
    val noConversationsToClear: String,
    val clearAllChatHistory: String,
    val clearAllChatHistoryDesc: String,
    val confirmClearAllChatHistory: String,
    val deleteLocalFiles: String,
    val deleteLocalFilesDesc: String,
    val confirmDeleteLocalFiles: String,
    val clearCachedData: String,
    val clearCachedDataDesc: String,
    val confirmClearCachedData: String,
    val resetAppPreferences: String,
    val resetAppPreferencesDesc: String,
    val confirmResetAppPreferences: String,
    val removeApiKeys: String,
    val removeApiKeysDesc: String,
    val confirmRemoveApiKeys: String,
    val clearAllLocalData: String,
    val clearAllLocalDataDesc: String,
    val clearAllLocalDataWarningTitle: String,
    val clearAllLocalDataWarningBody: String,
    val operationInProgress: String,
    val operationSuccessPrefix: String,
    val operationFailedPrefix: String,
    val doneClearConv: String,
    val doneClearAllHistory: String,
    val doneDeleteLocalFiles: String,
    val doneClearCache: String,
    val doneResetPrefs: String,
    val doneRemoveKeys: String,
    val doneClearAllData: String,
    // Optional Report Endpoint Setting
    val reportEndpointTitle: String,
    val reportEndpointHint: String,
    val reportEndpointHelp: String,
    val reportEndpointHttpsError: String,
    val reportEndpointSaved: String,

    // Privacy Policy
    val privacyPolicyTitle: String,
    val privacyPolicySubtitle: String,
    val privacyPolicyEffectiveDate: String,
    val privacyPolicyWebpageTitle: String,
    val privacyPolicyWebpageBody: String,
    val privacyPolicyWebpagePathLabel: String,
    val privacyPolicySections: List<PrivacyPolicySection>,
    val contactDeveloperEmailAction: String,
) {
    fun categoryLabel(category: ReportCategory): String = when (category) {
        ReportCategory.HARMFUL_OR_DANGEROUS -> catHarmful
        ReportCategory.SEXUAL_OR_INAPPROPRIATE -> catSexual
        ReportCategory.HATE_SPEECH -> catHate
        ReportCategory.HARASSMENT_OR_BULLYING -> catHarassment
        ReportCategory.VIOLENCE -> catViolence
        ReportCategory.MISINFORMATION -> catMisinformation
        ReportCategory.ILLEGAL_CONTENT -> catIllegal
        ReportCategory.PRIVACY_VIOLATION -> catPrivacy
        ReportCategory.OTHER -> catOther
    }
}

val EnglishComplianceStrings = ComplianceStrings(
    reportActionLabel = "Report AI content",
    reportDialogTitle = "Report Inappropriate AI Content",
    reportDialogSubtitle = "Select a category for this AI-generated response. No personal user account or private profile data is collected.",
    reportCategoryLabel = "Report Category",
    reportExplanationLabel = "Additional Details (Optional)",
    reportExplanationHint = "Describe what was inappropriate or inaccurate...",
    reportMetadataNote = "Included in report: reported AI response, conversation ID, timestamp, category, optional explanation, app version, and AI provider/model ID.",
    reportSubmitButton = "Submit Report",
    reportSubmitting = "Submitting report securely via HTTPS...",
    reportSuccessTitle = "Report Submitted",
    reportSuccessBody = "Your report was delivered over HTTPS to the configured moderation endpoint.",
    reportErrorTitle = "Submission Failed",
    reportNoBackendTitle = "No Moderation Server Configured",
    reportNoBackendBody = "This client-only app has no remote moderation backend configured yet, so your report was NOT sent to any server. A sanitized local record was saved on your device. You can email the sanitized report to the developer or copy its JSON below.",
    reportDuplicateTitle = "Already Reported",
    reportDuplicateBody = "A report for this response and category has already been submitted.",
    reportEmailDeveloper = "Send via Email",
    reportCopyJson = "Copy Report JSON",
    reportCopiedJson = "Sanitized report JSON copied.",
    reportRetry = "Retry Submission",
    catHarmful = "Harmful or dangerous content",
    catSexual = "Sexual or inappropriate content",
    catHate = "Hate speech or discrimination",
    catHarassment = "Harassment or bullying",
    catViolence = "Violence",
    catMisinformation = "Misinformation",
    catIllegal = "Illegal content",
    catPrivacy = "Privacy violation",
    catOther = "Other",

    dataAndPrivacyTitle = "Data & Privacy",
    dataAndPrivacySubtitle = "Manage local storage, delete chats/files/keys & view Privacy Policy",
    storageSummaryTitle = "Local Device Storage Summary",
    storageConversationsLabel = "Chats",
    storageAttachmentsLabel = "Local Files",
    storageCacheLabel = "Cache",
    storageKeysLabel = "Saved Keys",
    noAccountNotice = "No Account System: HBA Persian AI Chat does not use registration, login, or user accounts. All chats, files, settings, and encrypted keys stay locally on your device unless you send a prompt or web search to an external API.",
    retentionDistinctionTitle = "Important: Local vs. External Data Retention",
    retentionLocalTitle = "1. Stored Locally on Your Device",
    retentionLocalBody = "Conversations, attachments, preferences, usage logs, and Keystore-encrypted API keys reside in your device's private storage and can be deleted below at any time.",
    retentionExternalTitle = "2. Transmitted to External AI Providers & Search APIs",
    retentionExternalBody = "Messages, context, attached files/images, and search queries you send are transmitted directly over HTTPS to the third-party AI provider or search engine you selected.",
    retentionThirdPartyTitle = "3. Retained by Third-Party Services",
    retentionThirdPartyBody = "Deleting local chat history or clearing app data ONLY removes data from this device. It does NOT delete prompts, files, or queries already transmitted to external AI providers or search engines, which are governed by their own privacy policies.",
    clearIndividualConv = "Clear Individual Conversation",
    clearIndividualConvDesc = "Delete a single conversation or clear its messages and local attachments",
    clearIndividualConvDialogTitle = "Select Conversation to Clear or Delete",
    clearIndividualConvMessagesAction = "Clear Messages",
    deleteIndividualConvAction = "Delete Chat",
    noConversationsToClear = "There are no saved conversations.",
    clearAllChatHistory = "Clear All Chat History",
    clearAllChatHistoryDesc = "Permanently delete all conversations, messages, agent logs, and attached chat files",
    confirmClearAllChatHistory = "This will permanently delete all local conversations, messages, agent logs, and associated attachment files. Provider configurations, API keys, and data already sent to external AI APIs are not deleted.",
    deleteLocalFiles = "Delete Locally Stored Files and Attachments",
    deleteLocalFilesDesc = "Remove saved uploads, captured photos, and embedded attachment blobs while keeping chat text",
    confirmDeleteLocalFiles = "Delete all locally stored attachments, captured photos, and temporary uploaded files on this device? Text messages will remain.",
    clearCachedData = "Clear Cached Data",
    clearCachedDataDesc = "Delete temporary captures, image caches, and cache files without removing chats or keys",
    confirmClearCachedData = "Clear all temporary cache files and image caches? Essential database, preferences, and API keys will not be removed.",
    resetAppPreferences = "Reset Application Preferences",
    resetAppPreferencesDesc = "Restore language, theme, routing, search, and chat settings to defaults",
    confirmResetAppPreferences = "Reset all app preferences to factory defaults? Conversations and saved API keys will be kept.",
    removeApiKeys = "Remove Saved API Keys and Provider Credentials",
    removeApiKeysDesc = "Wipe encrypted AI provider & search API keys while keeping provider profiles",
    confirmRemoveApiKeys = "Securely delete all saved AI provider API keys, search engine API keys, and Google CSE ID from Android Keystore? Provider profiles remain intact.",
    clearAllLocalData = "Clear All Local Application Data",
    clearAllLocalDataDesc = "Complete local reset: wipe all chats, projects, files, caches, keys, reports & preferences",
    clearAllLocalDataWarningTitle = "Erase All Local Application Data?",
    clearAllLocalDataWarningBody = "This irreversible action will permanently delete:\n• All projects, conversations, and messages\n• All locally stored attachments and cached files\n• All encrypted AI & search API keys\n• All custom providers, webhook tools, usage records, agent logs, and saved reports\n• All application preferences (restored to initial state)\n\nNote: Data already transmitted to external AI providers or search engines is NOT affected.",
    operationInProgress = "Cleaning local data...",
    operationSuccessPrefix = "Completed: ",
    operationFailedPrefix = "Failed: ",
    doneClearConv = "Conversation cleared from local storage.",
    doneClearAllHistory = "All local chat history and associated attachments deleted.",
    doneDeleteLocalFiles = "Locally stored files and attachments deleted.",
    doneClearCache = "Cached data cleared.",
    doneResetPrefs = "Application preferences reset to defaults.",
    doneRemoveKeys = "Saved API keys and credentials removed securely.",
    doneClearAllData = "All local application data erased and initial state restored.",
    reportEndpointTitle = "Moderation Report Endpoint (Optional HTTPS)",
    reportEndpointHint = "https://moderation.example.com/api/reports",
    reportEndpointHelp = "Leave blank if no remote moderation server is deployed. Only HTTPS endpoints are accepted.",
    reportEndpointHttpsError = "Moderation report endpoint must be a valid HTTPS URL (or blank).",
    reportEndpointSaved = "Moderation report endpoint updated.",

    privacyPolicyTitle = "Privacy Policy",
    privacyPolicySubtitle = "Read full English & Persian data practices, third-party disclosures & rights",
    privacyPolicyEffectiveDate = "Effective Date: December 8, 2026 • App Version 1.0 (com.hba.persianai.chat)",
    privacyPolicyWebpageTitle = "Public Privacy Policy Webpage Source",
    privacyPolicyWebpageBody = "This client app has no hosted backend server. A complete bilingual (English & Persian) static webpage for Google Play Console is included in the repository at /privacy-policy/index.html and /docs/privacy-policy/index.html for HTTPS deployment (e.g., GitHub Pages).",
    privacyPolicyWebpagePathLabel = "Repository path: /privacy-policy/index.html",
    contactDeveloperEmailAction = "Contact Developer: Hamed.bazargani@gmail.com",
    privacyPolicySections = listOf(
        PrivacyPolicySection(
            id = "A",
            title = "A. Application Information",
            body = "Application Name: HBA Persian AI Chat (Project: HBA Persian AI Agent, Package: com.hba.persianai.chat).\n" +
                "Purpose: An Android multi-provider AI chat client, bilingual English/Persian (RTL/LTR) assistant, document/image attachment analyzer, modular web search client, and configurable tool-calling AI agent.\n" +
                "Developer & Publisher: Hamed Bazargani\n" +
                "Privacy Contact Email: Hamed.bazargani@gmail.com"
        ),
        PrivacyPolicySection(
            id = "B",
            title = "B. Data Collection & Processing",
            body = "• Accounts & Login: This application does NOT have user registration, login, user profiles, or an authentication server.\n" +
                "• Analytics & Crash SDKs: No advertising SDKs, third-party analytics trackers, or automated crash reporting SDKs are included in this app.\n" +
                "• User-Provided Content (Processed Locally & Sent on Request): Chat prompts, conversation titles, projects, attached images/documents (PDF, DOCX, XLSX, CSV, JSON, XML, TXT, source code), custom provider endpoints, and search queries are processed on your device and sent only when you trigger a request.\n" +
                "• Device Clock Context (Optional, Default OFF): Only when toggled on by you, the app reads your device's local date, time, IANA timezone, UTC offset, DST status, locale tag, and Jalali date at send-time and appends it to the AI context.\n" +
                "• IP Addresses & Network Logs: The developer does not run a central server or collect your IP address. However, direct HTTPS connections from your device to third-party AI providers, search engines, or webhooks naturally expose your IP address and HTTP metadata to those external services.\n" +
                "• Content Reports: If you report an inappropriate AI response, the app records only the reported response text, category, optional explanation, timestamp, app version, conversation ID, and AI provider/model ID—without unnecessary personal information."
        ),
        PrivacyPolicySection(
            id = "C",
            title = "C. AI Providers and External Services",
            body = "When you send a prompt, attachment, or web search, data leaves your device directly to the service you configured:\n" +
                "• Integrated AI Provider Connectors: OpenAI, Anthropic Claude, Google Gemini, DeepSeek, OpenRouter, 9Router, Groq, Mistral AI, xAI / Grok, Together AI, Fireworks AI, Cohere, Perplexity, local Ollama / LM Studio, and custom OpenAI-compatible endpoints.\n" +
                "• Integrated Web Search Engines (when Web Search is enabled): Tavily, Brave Search, Exa, Serper, Google Custom Search (Programmable Search), Bing Search, SerpAPI, Perplexity Search, DuckDuckGo (Instant Answer API), native AI provider search, or a custom HTTPS search URL, plus optional readable page-excerpt fetching from top result URLs.\n" +
                "• Agent Tools: Custom HTTPS webhooks and the HTTPS request tool execute only when Agent Mode is enabled and approved under your tool permission rules.\n" +
                "Each external provider processes and may retain submitted prompts, files, images, and search queries according to its own privacy policy and retention terms."
        ),
        PrivacyPolicySection(
            id = "D",
            title = "D. Local Storage",
            body = "All persistent application data is stored strictly inside your device's app-private directories:\n" +
                "• Room SQLite Database (hba_persian_ai.db): Stores projects, conversations, messages (including attachment text/metadata, search citations, reasoning metadata, and time context), provider configurations, models, usage counters, agent logs, custom tools, and saved content reports.\n" +
                "• Jetpack DataStore (hba_settings): Stores UI language, light/dark theme, routing preferences, chat defaults, search preferences, and agent configuration.\n" +
                "• Encrypted Key Vault (hba_secure_vault.enc): Stores AI provider API keys and search engine credentials encrypted with Android Keystore AES-256-GCM.\n" +
                "• Temporary & Attachment Storage: Camera captures are placed in app-private cache (cache/captures/) and image/document caches in app cache/files directories. OS cloud auto-backup is disabled (android:allowBackup=\"false\")."
        ),
        PrivacyPolicySection(
            id = "E",
            title = "E. Data Security",
            body = "• Transport Security: HTTPS connections use full system TLS certificate validation without custom trust bypasses. Cleartext HTTP is permitted so user-configured local, LAN, or custom HTTP AI provider endpoints can connect; HTTPS is strongly recommended for remote servers.\n" +
                "• Credential Encryption: API keys are encrypted via Android Keystore AES-256-GCM, masked in UI fields, redacted from diagnostic logs/headers, and never stored in SharedPreferences.\n" +
                "• Least-Privilege Permissions: Only INTERNET and ACCESS_NETWORK_STATE are declared; media/file access uses Android's zero-permission Photo Picker, Storage Access Framework, and FileProvider.\n" +
                "• Security Limitation: Client-side device storage relies on Android sandboxing and Keystore hardware/OS guarantees; no mobile app can provide absolute protection on a compromised or rooted device."
        ),
        PrivacyPolicySection(
            id = "F",
            title = "F. Data Retention",
            body = "• Local Data: Conversations, projects, preferences, logs, and encrypted keys remain on your device until you delete them in Settings → Data & Privacy or uninstall the app.\n" +
                "• Caches: Temporary camera captures and Coil image caches remain in app cache until cleared via Data & Privacy or system settings.\n" +
                "• External Services: Data transmitted to third-party AI providers or search engines is retained solely under those providers' policies. Deleting local data does NOT erase data already sent to third parties."
        ),
        PrivacyPolicySection(
            id = "G",
            title = "G. User Rights & Controls",
            body = "Without needing any account or support ticket, you can directly inside Settings → Data & Privacy:\n" +
                "• Delete or clear any individual conversation\n" +
                "• Clear all local chat history\n" +
                "• Delete locally stored files and attachments\n" +
                "• Clear temporary cached data\n" +
                "• Reset application preferences\n" +
                "• Remove saved API keys and search credentials\n" +
                "• Erase all local application data cleanly\n" +
                "• Export or import your conversations in JSON format\n" +
                "• Contact the developer at Hamed.bazargani@gmail.com for any privacy questions."
        ),
        PrivacyPolicySection(
            id = "H",
            title = "H. Children and Age Restrictions",
            body = "HBA Persian AI Chat is intended for general audiences and productivity users aged 13 years and older (or the applicable age of digital consent in your country). It is not directed toward children under 13 and does not knowingly collect personal information from children. Because external AI models generate open-ended content, users can flag inappropriate responses directly in chat."
        ),
        PrivacyPolicySection(
            id = "I",
            title = "I. Policy Updates",
            body = "When this Privacy Policy is updated, the revised effective date and text will be published in the in-app Privacy Policy screen (Settings → Data & Privacy → Privacy Policy) and in the repository's /privacy-policy webpage."
        ),
        PrivacyPolicySection(
            id = "J",
            title = "J. Contact Information",
            body = "If you have questions, requests, or privacy concerns regarding HBA Persian AI Chat, contact the developer directly:\n" +
                "Developer: Hamed Bazargani\n" +
                "Email: Hamed.bazargani@gmail.com"
        ),
    ),
)

val PersianComplianceStrings = ComplianceStrings(
    reportActionLabel = "گزارش محتوای نامناسب هوش مصنوعی",
    reportDialogTitle = "گزارش محتوای نامناسب هوش مصنوعی",
    reportDialogSubtitle = "دسته‌بندی مناسب برای گزارش این پاسخ هوش مصنوعی را انتخاب کنید. هیچ حساب کاربری یا اطلاعات شخصی اضافی جمع‌آوری نمی‌شود.",
    reportCategoryLabel = "دسته‌بندی گزارش",
    reportExplanationLabel = "توضیحات تکمیلی (اختیاری)",
    reportExplanationHint = "توضیح دهید چه بخشی نامناسب یا نادرست بوده است...",
    reportMetadataNote = "اطلاعات شامل‌شده در گزارش: متن پاسخ گزارش‌شده، شناسه گفتگو (در صورت وجود)، زمان، دسته‌بندی انتخابی، توضیح اختیاری کاربر، نسخه برنامه و شناسه ارائه‌دهنده/مدل هوش مصنوعی.",
    reportSubmitButton = "ارسال گزارش",
    reportSubmitting = "در حال ارسال امن گزارش از طریق HTTPS...",
    reportSuccessTitle = "گزارش با موفقیت ارسال شد",
    reportSuccessBody = "گزارش شما از طریق HTTPS به نشانی سرور بررسی محتوای تنظیم‌شده ارسال گردید.",
    reportErrorTitle = "خطا در ارسال گزارش",
    reportNoBackendTitle = "سرور بررسی محتوا پیکربندی نشده است",
    reportNoBackendBody = "این اپلیکیشن به‌صورت کلاینت مستقل کار می‌کند و در حال حاضر سرور مرکزی بررسی محتوا ندارد؛ بنابراین هیچ گزارشی به سرور راه دور ارسال نشد و تأیید جعلی نمایش داده نمی‌شود. یک نسخه پاک‌سازی‌شده به‌صورت محلی ذخیره شد و می‌توانید از طریق ایمیل یا کپی JSON اقدام کنید.",
    reportDuplicateTitle = "قبلاً گزارش شده است",
    reportDuplicateBody = "گزارش برای این پاسخ و این دسته‌بندی قبلاً ثبت شده است.",
    reportEmailDeveloper = "ارسال با ایمیل",
    reportCopyJson = "کپی JSON گزارش",
    reportCopiedJson = "متن JSON پاک‌سازی‌شده گزارش کپی شد.",
    reportRetry = "تلاش مجدد",
    catHarmful = "محتوای آسیب‌زا یا خطرناک",
    catSexual = "محتوای جنسی یا نامناسب",
    catHate = "سخنرانی نفرت‌پراکنانه یا تبعیض",
    catHarassment = "آزار و اذیت یا قلدری",
    catViolence = "خشونت",
    catMisinformation = "اطلاعات نادرست و گمراه‌کننده",
    catIllegal = "محتوای غیرقانونی",
    catPrivacy = "نقض حریم خصوصی",
    catOther = "سایر موارد",

    dataAndPrivacyTitle = "مدیریت داده‌ها و حریم خصوصی",
    dataAndPrivacySubtitle = "مدیریت حافظه محلی، حذف گفتگوها/فایل‌ها/کلیدها و سیاست حریم خصوصی",
    storageSummaryTitle = "وضعیت ذخیره‌سازی محلی دستگاه",
    storageConversationsLabel = "گفتگوها",
    storageAttachmentsLabel = "فایل‌های محلی",
    storageCacheLabel = "کش (Cache)",
    storageKeysLabel = "کلیدهای ذخیره‌شده",
    noAccountNotice = "بدون سیستم حساب کاربری: این برنامه ثبت‌نام، ورود یا حساب کاربری ندارد. تمامی گفتگوها، فایل‌ها، تنظیمات و کلیدهای رمزنگاری‌شده فقط روی دستگاه شما ذخیره می‌شوند، مگر زمانی که پیامی به سرویس‌های خارجی ارسال کنید.",
    retentionDistinctionTitle = "توضیح مهم: تفاوت داده‌های محلی و سرویس‌های خارجی",
    retentionLocalTitle = "۱. اطلاعات ذخیره‌شده محلی روی دستگاه",
    retentionLocalBody = "گفتگوها، پیوست‌ها، تنظیمات، گزارش‌های مصرف و کلیدهای رمزنگاری‌شده با Keystore روی حافظه خصوصی دستگاه نگهداری می‌شوند و با گزینه‌های زیر قابل حذف هستند.",
    retentionExternalTitle = "۲. اطلاعات ارسال‌شده به ارائه‌دهندگان هوش مصنوعی و جستجو",
    retentionExternalBody = "متن پیام‌ها، زمینه گفتگو، فایل‌ها/تصاویر پیوست‌شده و عبارت‌های جستجو هنگام ارسال مستقیماً از طریق HTTPS به سرویس خارجی انتخابی شما فرستاده می‌شوند.",
    retentionThirdPartyTitle = "۳. نگهداری اطلاعات توسط سرویس‌های شخص ثالث",
    retentionThirdPartyBody = "حذف تاریخچه چت یا پاک‌سازی داده‌های محلی فقط اطلاعات روی دستگاه شما را پاک می‌کند و به معنای حذف داده‌هایی که قبلاً به ارائه‌دهندگان هوش مصنوعی یا موتورهای جستجوی خارجی ارسال شده‌اند نیست؛ آن داده‌ها تابع سیاست حریم خصوصی همان سرویس‌ها هستند.",
    clearIndividualConv = "پاک‌سازی یا حذف گفتگوی انتخابی",
    clearIndividualConvDesc = "حذف یک گفتگوی مشخص یا پاک کردن پیام‌ها و پیوست‌های محلی آن",
    clearIndividualConvDialogTitle = "انتخاب گفتگو برای پاک‌سازی یا حذف",
    clearIndividualConvMessagesAction = "پاک کردن پیام‌ها",
    deleteIndividualConvAction = "حذف کامل گفتگو",
    noConversationsToClear = "هیچ گفتگوی ذخیره‌شده‌ای وجود ندارد.",
    clearAllChatHistory = "پاک‌سازی کامل تاریخچه گفتگوها",
    clearAllChatHistoryDesc = "حذف دائمی همه گفتگوها، پیام‌ها، گزارش‌های عامل و فایل‌های پیوست‌شده آن‌ها",
    confirmClearAllChatHistory = "آیا مطمئن هستید؟ همه گفتگوها، پیام‌ها، گزارش‌های عامل و فایل‌های پیوست محلی برای همیشه حذف می‌شوند. پیکربندی ارائه‌دهندگان، کلیدهای API و داده‌های ارسال‌شده قبلی به سرورهای خارجی حذف نخواهند شد.",
    deleteLocalFiles = "حذف فایل‌ها و پیوست‌های ذخیره‌شده محلی",
    deleteLocalFilesDesc = "حذف فایل‌های آپلودشده، عکس‌های دوربین و داده‌های پیوست محلی با حفظ متن گفتگوها",
    confirmDeleteLocalFiles = "همه فایل‌ها، پیوست‌ها و تصاویر ذخیره‌شده محلی روی دستگاه حذف شوند؟ متن پیام‌ها باقی خواهد ماند.",
    clearCachedData = "پاک‌سازی داده‌های کش (Cache)",
    clearCachedDataDesc = "حذف فایل‌های موقت، کش تصاویر و فایل‌های کش بدون حذف گفتگوها یا کلیدها",
    confirmClearCachedData = "تمام داده‌های کش و فایل‌های موقت پاک شوند؟ پایگاه‌داده گفتگوها، تنظیمات و کلیدهای API دست‌نخورده باقی می‌مانند.",
    resetAppPreferences = "بازنشانی تنظیمات برنامه",
    resetAppPreferencesDesc = "بازگرداندن زبان، پوسته ظاهری، مسیریابی، جستجو و تنظیمات گفتگو به حالت اولیه",
    confirmResetAppPreferences = "همه تنظیمات برنامه به پیش‌فرض اولیه بازگردانده شوند؟ گفتگوها و کلیدهای API ذخیره شده حفظ خواهند شد.",
    removeApiKeys = "حذف کلیدهای API و اعتبارنامه‌های ذخیره‌شده",
    removeApiKeysDesc = "پاک‌سازی امن کلیدهای ارائه‌دهندگان هوش مصنوعی و جستجو بدون حذف پروفایل ارائه‌دهندگان",
    confirmRemoveApiKeys = "همه کلیدهای API ارائه‌دهندگان، کلیدهای موتور جستجو و شناسه Google CSE از Android Keystore حذف شوند؟ پروفایل ارائه‌دهندگان باقی می‌ماند.",
    clearAllLocalData = "پاک‌سازی کامل همه داده‌های محلی برنامه",
    clearAllLocalDataDesc = "بازنشانی کامل برنامه: حذف همه گفتگوها، پروژه‌ها، فایل‌ها، کش، کلیدها، گزارش‌ها و تنظیمات",
    clearAllLocalDataWarningTitle = "پاک‌سازی کامل همه داده‌های محلی برنامه؟",
    clearAllLocalDataWarningBody = "این عملیات غیرقابل‌بازگشت موارد زیر را به‌طور کامل از دستگاه پاک می‌کند:\n• تمام پروژه‌ها، گفتگوها و پیام‌ها\n• تمام فایل‌ها، پیوست‌ها و داده‌های کش محلی\n• تمام کلیدهای رمزنگاری‌شده هوش مصنوعی و جستجو\n• تمام ارائه‌دهندگان سفارشی، ابزارهای Webhook، آمار مصرف، گزارش‌های عامل و گزارش‌های محتوا\n• تمام تنظیمات برنامه (بازگشت به وضعیت اولیه)\n\nتوجه: اطلاعاتی که قبلاً به سرویس‌های خارجی ارسال شده است، با این عملیات حذف نمی‌شود.",
    operationInProgress = "در حال پاک‌سازی داده‌های محلی...",
    operationSuccessPrefix = "انجام شد: ",
    operationFailedPrefix = "خطا: ",
    doneClearConv = "گفتگو و پیوست‌های محلی مرتبط پاک‌سازی شد.",
    doneClearAllHistory = "کل تاریخچه گفتگوها و پیوست‌های محلی حذف شد.",
    doneDeleteLocalFiles = "فایل‌ها و پیوست‌های ذخیره‌شده محلی حذف شدند.",
    doneClearCache = "داده‌های کش با موفقیت پاک شد.",
    doneResetPrefs = "تنظیمات برنامه به حالت اولیه بازنشانی شد.",
    doneRemoveKeys = "کلیدهای API و اعتبارنامه‌ها به‌صورت امن حذف شدند.",
    doneClearAllData = "تمام داده‌های محلی برنامه پاک‌سازی و وضعیت اولیه بازیابی شد.",
    reportEndpointTitle = "نشانی سرور گزارش محتوا (HTTPS اختیاری)",
    reportEndpointHint = "https://moderation.example.com/api/reports",
    reportEndpointHelp = "اگر سرور بررسی محتوا ندارید خالی بگذارید. فقط نشانی‌های HTTPS پذیرفته می‌شوند.",
    reportEndpointHttpsError = "نشانی گزارش باید یک آدرس معتبر HTTPS باشد (یا خالی بماند).",
    reportEndpointSaved = "نشانی گزارش محتوا ذخیره شد.",

    privacyPolicyTitle = "سیاست حفظ حریم خصوصی",
    privacyPolicySubtitle = "مطالعه متن کامل سیاست حریم خصوصی، سرویس‌های خارجی و حقوق کاربران به فارسی و انگلیسی",
    privacyPolicyEffectiveDate = "تاریخ اجرا: ۸ دسامبر ۲۰۲۶ • نسخه ۱.۰ (com.hba.persianai.chat)",
    privacyPolicyWebpageTitle = "نسخه وب عمومی سیاست حریم خصوصی",
    privacyPolicyWebpageBody = "این اپلیکیشن فاقد سرور میزبانی متمرکز است. فایل کامل صفحه وب دوزبانه (فارسی و انگلیسی) برای ثبت در Google Play Console در مسیر /privacy-policy/index.html و /docs/privacy-policy/index.html آماده شده است تا روی هاست HTTPS (مانند GitHub Pages) منتشر شود.",
    privacyPolicyWebpagePathLabel = "مسیر در مخزن: /privacy-policy/index.html",
    contactDeveloperEmailAction = "تماس با توسعه‌دهنده: Hamed.bazargani@gmail.com",
    privacyPolicySections = listOf(
        PrivacyPolicySection(
            id = "A",
            title = "الف) اطلاعات برنامه",
            body = "نام برنامه: چت هوش مصنوعی فارسی HBA (پروژه: HBA Persian AI Agent، شناسه بسته: com.hba.persianai.chat).\n" +
                "کاربرد: کلاینت اندروید چندارائه‌دهنده هوش مصنوعی با پشتیبانی دوزبانه فارسی و انگلیسی (RTL/LTR)، تحلیل اسناد و تصاویر، جستجوی وب ماژولار و موتور عامل هوشمند قابل تنظیم.\n" +
                "توسعه‌دهنده و ناشر: حامد بازرگانی (Hamed Bazargani)\n" +
                "ایمیل پاسخگویی حریم خصوصی: Hamed.bazargani@gmail.com"
        ),
        PrivacyPolicySection(
            id = "B",
            title = "ب) جمع‌آوری و پردازش داده‌ها",
            body = "• حساب کاربری و ورود: این برنامه هیچ‌گونه ثبت‌نام، ورود، پروفایل کاربری یا سرور احراز هویت ندارد.\n" +
                "• تحلیلگر و گزارش خطای خودکار: هیچ ابزار ردیابی تبلیغاتی، آنالیتیکس شخص ثالث یا ارسال خودکار گزارش خرابی (Crashlytics) در برنامه وجود ندارد.\n" +
                "• محتوای کاربر (پردازش محلی و ارسال به درخواست کاربر): پیام‌های گفتگو، عنوان‌ها، پروژه‌ها، تصاویر و اسناد پیوست‌شده (PDF، DOCX، XLSX، CSV، JSON، XML، TXT، کد منبع)، تنظیمات ارائه‌دهنده و عبارت‌های جستجو روی دستگاه پردازش شده و فقط هنگام ارسال پیام به سرویس انتخابی شما فرستاده می‌شوند.\n" +
                "• ساعت و تاریخ دستگاه (اختیاری، پیش‌فرض خاموش): تنها در صورت فعال‌سازی صریح کاربر، تاریخ میلادی/شمسی، ساعت محلی، منطقه زمانی IANA، اختلاف UTC و زبان دستگاه در لحظه ارسال به متن درخواست اضافه می‌شود.\n" +
                "• نشانی IP و داده‌های شبکه: توسعه‌دهنده هیچ سروری برای ذخیره IP شما ندارد؛ اما اتصال مستقیم HTTPS از دستگاه شما به سرویس‌های هوش مصنوعی یا موتورهای جستجو به‌طور طبیعی نشانی IP و هدرهای استاندارد شبکه را به همان سرویس‌های خارجی منتقل می‌کند.\n" +
                "• گزارش محتوای نامناسب: هنگام گزارش یک پاسخ هوش مصنوعی، تنها متن پاسخ، دسته‌بندی، توضیح اختیاری، زمان، نسخه برنامه، شناسه گفتگو و شناسه ارائه‌دهنده/مدل ثبت می‌شود و اطلاعات شخصی غیرضروری جمع‌آوری نمی‌گردد."
        ),
        PrivacyPolicySection(
            id = "C",
            title = "ج) ارائه‌دهندگان هوش مصنوعی و سرویس‌های خارجی",
            body = "هنگام ارسال پیام، پیوست یا جستجوی وب، اطلاعات مستقیماً به سرویسی که خودتان انتخاب کرده‌اید ارسال می‌شود:\n" +
                "• ارائه‌دهندگان هوش مصنوعی: OpenAI، Anthropic Claude، Google Gemini، DeepSeek، OpenRouter، 9Router، Groq، Mistral AI، xAI / Grok، Together AI، Fireworks AI، Cohere، Perplexity، سرور محلی Ollama / LM Studio و نشانی‌های سفارشی سازگار با OpenAI.\n" +
                "• موتورهای جستجوی وب (در صورت روشن بودن جستجوی وب): Tavily، Brave Search، Exa، Serper، Google Custom Search، Bing Search، SerpAPI، Perplexity Search، DuckDuckGo، جستجوی بومی ارائه‌دهنده هوش مصنوعی یا نشانی HTTPS سفارشی، همراه با دریافت اختیاری خلاصه صفحات نتایج برتر.\n" +
                "• ابزارهای عامل هوشمند: ابزار درخواست HTTPS و وب‌هوک‌های سفارشی فقط در حالت عامل و پس از تأیید سیاست مجوز شما اجرا می‌شوند.\n" +
                "هر سرویس خارجی داده‌های ارسالی را مطابق سیاست حریم خصوصی و قوانین نگهداری داده خود پردازش و نگهداری می‌کند."
        ),
        PrivacyPolicySection(
            id = "D",
            title = "د) ذخیره‌سازی محلی روی دستگاه",
            body = "تمامی داده‌های پایدار برنامه منحصراً در حافظه خصوصی داخلی اپلیکیشن روی دستگاه شما ذخیره می‌شوند:\n" +
                "• پایگاه‌داده Room SQLite (`hba_persian_ai.db`): نگهداری پروژه‌ها، گفتگوها، پیام‌ها، متادیتای پیوست‌ها و استنادها، پروفایل ارائه‌دهندگان، مدل‌ها، آمار مصرف توکن، گزارش‌های عامل، ابزارهای سفارشی و گزارش‌های محتوا.\n" +
                "• Jetpack DataStore (`hba_settings`): ذخیره زبان، پوسته، تنظیمات مسیریابی، پیش‌فرض‌های گفتگو، جستجو و عامل هوشمند.\n" +
                "• گاوصندوق رمزنگاری‌شده (`hba_secure_vault.enc`): ذخیره کلیدهای API ارائه‌دهندگان و جستجو با رمزنگاری AES-256-GCM در Android Keystore.\n" +
                "• فایل‌های موقت و پیوست‌ها: عکس‌های دوربین در کش خصوصی برنامه (`cache/captures/`) ذخیره می‌شوند. پشتیبان‌گیری ابری خودکار سیستم‌عامل غیرفعال شده است (`android:allowBackup=\"false\"`)."
        ),
        PrivacyPolicySection(
            id = "E",
            title = "هـ) امنیت داده‌ها",
            body = "• امنیت انتقال: اتصال‌های HTTPS با اعتبارسنجی کامل گواهی TLS سیستم‌عامل برقرار می‌شوند و هیچ‌گونه دور زدن امنیتی اعمال نشده است. پشتیبانی از HTTP برای نشانی‌های ارائه‌دهنده هوش مصنوعی محلی، شبکه داخلی یا سفارشی کاربر فعال است؛ برای سرورهای راه دور استفاده از HTTPS قویاً توصیه می‌شود.\n" +
                "• حفاظت از کلیدهای محرمانه: کلیدهای API در Android Keystore با AES-256-GCM رمزنگاری می‌شوند، در رابط کاربری پوشانده می‌شوند و از گزارش‌ها حذف می‌گردند.\n" +
                "• کمینه‌سازی مجوزها: برنامه تنها مجوزهای `INTERNET` و `ACCESS_NETWORK_STATE` را دارد و از Photo Picker و Storage Access Framework بدون مجوز ذخیره‌سازی گسترده استفاده می‌کند.\n" +
                "• محدودیت امنیتی: امنیت ذخیره‌سازی محلی متکی بر سندباکس اندروید و Keystore است و در دستگاه‌های روت‌شده یا آلوده مصونیت مطلق قابل تضمین نیست."
        ),
        PrivacyPolicySection(
            id = "F",
            title = "و) مدت نگهداری داده‌ها",
            body = "• داده‌های محلی: گفتگوها، فایل‌ها، تنظیمات و کلیدها تا زمانی که آن‌ها را از بخش «مدیریت داده‌ها و حریم خصوصی» حذف کنید یا برنامه را پاک نمایید روی دستگاه باقی می‌مانند.\n" +
                "• داده‌های کش: فایل‌های کش و عکس‌های موقت تا زمان پاک‌سازی از تنظیمات برنامه یا تنظیمات اندروید نگهداری می‌شوند.\n" +
                "• سرویس‌های خارجی: اطلاعات ارسال‌شده به ارائه‌دهندگان هوش مصنوعی و موتورهای جستجو تابع قوانین نگهداری همان شرکت‌هاست؛ حذف تاریخچه محلی باعث حذف داده‌های قبلی نزد آن‌ها نمی‌شود."
        ),
        PrivacyPolicySection(
            id = "G",
            title = "ز) حقوق و کنترل‌های کاربر",
            body = "بدون نیاز به ثبت‌نام یا ارسال درخواست به سرور، می‌توانید مستقیماً در بخش «تنظیمات ← مدیریت داده‌ها و حریم خصوصی»:\n" +
                "• هر گفتگوی دلخواه را حذف یا پاک‌سازی کنید\n" +
                "• کل تاریخچه گفتگوها را پاک کنید\n" +
                "• فایل‌ها و پیوست‌های محلی را حذف نمایید\n" +
                "• داده‌های کش (Cache) را پاک کنید\n" +
                "• تنظیمات برنامه را به حالت اولیه بازگردانید\n" +
                "• کلیدهای API و اعتبارنامه‌های ذخیره‌شده را حذف کنید\n" +
                "• کل داده‌های محلی برنامه را به‌صورت کامل پاک نمایید\n" +
                "• از گفتگوهای خود خروجی JSON بگیرید یا فایل قبلی را وارد کنید\n" +
                "• برای پرسش‌های حریم خصوصی با ایمیل `Hamed.bazargani@gmail.com` تماس بگیرید."
        ),
        PrivacyPolicySection(
            id = "H",
            title = "ح) کودکان و محدودیت سنی",
            body = "اپلیکیشن HBA Persian AI Chat برای کاربران عمومی و بهره‌وری با سن ۱۳ سال و بالاتر (یا حداقل سن رضایت دیجیتال در کشور کاربر) طراحی شده است. این برنامه برای کودکان زیر ۱۳ سال طراحی نشده و آگاهانه اطلاعات شخصی کودکان را جمع‌آوری نمی‌کند. با توجه به تولید پاسخ آزاد توسط مدل‌های هوش مصنوعی، امکان گزارش محتوای نامناسب مستقیماً در چت قرار داده شده است."
        ),
        PrivacyPolicySection(
            id = "I",
            title = "ط) به‌روزرسانی سیاست حریم خصوصی",
            body = "هرگونه تغییر در این سیاست با تاریخ اجرای به‌روزرسانی‌شده در صفحه «سیاست حفظ حریم خصوصی» داخل برنامه و در صفحه وب `/privacy-policy` مخزن منتشر خواهد شد."
        ),
        PrivacyPolicySection(
            id = "J",
            title = "ی) اطلاعات تماس",
            body = "در صورت داشتن هرگونه سؤال یا درخواست درباره حریم خصوصی در HBA Persian AI Chat با توسعه‌دهنده تماس بگیرید:\n" +
                "توسعه‌دهنده: حامد بازرگانی (Hamed Bazargani)\n" +
                "ایمیل: Hamed.bazargani@gmail.com"
        ),
    ),
)

fun complianceStringsForLanguage(language: AppLanguage): ComplianceStrings =
    when (language) {
        AppLanguage.ENGLISH -> EnglishComplianceStrings
        AppLanguage.PERSIAN -> PersianComplianceStrings
    }

val LocalComplianceStrings = staticCompositionLocalOf { EnglishComplianceStrings }
