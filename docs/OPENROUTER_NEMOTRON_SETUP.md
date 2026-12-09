# OpenRouter + NVIDIA Nemotron Free Setup

This guide explains how to connect a free NVIDIA Nemotron model through OpenRouter to **HBA Persian AI Chat**. The app already includes an OpenRouter provider connector, so no custom endpoint or separate NVIDIA API key is required.

> **Current recommended text model:** `nvidia/nemotron-3-ultra-550b-a55b:free`  
> OpenRouter model page: https://openrouter.ai/nvidia/nemotron-3-ultra-550b-a55b:free

The model is listed at $0 per million input/output tokens, but free endpoints are rate-limited and availability can vary. OpenRouter's free-tier limits may change; check its current limits before relying on it.

## English — Step by step

### 1. Create an OpenRouter account
1. Open https://openrouter.ai/
2. Sign up or sign in.
3. Open the API Keys page: https://openrouter.ai/keys
4. Select **Create API Key**, enter a recognizable name (for example, `HBA Android`), and create it.
5. Copy the key. Treat it like a password; do not share it or publish it in screenshots.

### 2. Add OpenRouter in HBA Persian AI Chat
1. Open **HBA Persian AI Chat**.
2. Open **Settings**.
3. Enter **Providers** (or the provider management section).
4. Find the **OpenRouter** provider card.
5. Paste your OpenRouter key into its API Key field.
6. Keep the Base URL as:
   `https://openrouter.ai/api/v1`
7. Save the provider settings.

If OpenRouter is already configured, do not create another provider entry; update its API key instead.

### 3. Test the connection
1. On the OpenRouter provider card, tap **Test**.
2. Wait for the connection result.
3. If the test fails, verify the key and Base URL, then check your internet connection and OpenRouter service status.

### 4. Fetch and select the free Nemotron model
1. On the same provider card, tap **Fetch Models**.
2. Wait for the model list to load.
3. Search for:
   `nvidia/nemotron-3-ultra-550b-a55b:free`
4. Select the exact model whose ID ends with `:free`.
5. If the app offers **Set as Default Model**, use it to make Nemotron the default OpenRouter model.

You can also select the model from the chat's model selector after enabling OpenRouter.

### 5. Start chatting
1. Return to the chat screen.
2. Open the model selector.
3. Select **OpenRouter** and **Nemotron 3 Ultra (free)**.
4. Send a normal text prompt and wait for the streamed response.

### 6. Optional: use a free Nemotron vision model
For image-input experiments, search the fetched OpenRouter catalog for:
`nvidia/nemotron-3.5-super-vl:free`

This model is listed as a free multimodal model that accepts images. Image support still depends on the selected model and the app's attachment flow. Confirm the model's current OpenRouter page before use:
https://openrouter.ai/nvidia/nemotron-3.5-super-vl:free

### Troubleshooting
- **No model appears:** tap **Fetch Models** again, check the provider connection, and search by the full model ID.
- **Model unavailable / rate limit:** free endpoints have usage limits and can become temporarily unavailable. Retry later or select another currently free model.
- **Insufficient credits / payment prompt:** verify that the selected model ID ends in `:free`; a paid model with a similar name is not free.
- **401 / authentication error:** create a new OpenRouter key and replace the saved key.
- **429 / too many requests:** wait for the rate-limit window to reset.
- **Connection error:** verify `https://openrouter.ai/api/v1`, network access, and OpenRouter status.

### Important privacy note
Do not send passwords, API keys, financial records, confidential work documents, or other sensitive personal/business information to free model endpoints. OpenRouter and the upstream model provider may apply their own logging and data-handling terms. Review the model page and provider policies before sending data.

---

## فارسی — آموزش مرحله‌به‌مرحله

این راهنما روش اتصال مدل رایگان **NVIDIA Nemotron** از طریق **OpenRouter** به برنامه **HBA Persian AI Chat** را توضیح می‌دهد. اتصال OpenRouter از قبل در برنامه پیاده‌سازی شده است؛ بنابراین به آدرس سفارشی یا کلید API جداگانه NVIDIA نیازی ندارید.

> **مدل متنی پیشنهادی:** `nvidia/nemotron-3-ultra-550b-a55b:free`  
> صفحه رسمی مدل: https://openrouter.ai/nvidia/nemotron-3-ultra-550b-a55b:free

قیمت ورودی و خروجی این شناسه در حال حاضر صفر است؛ بااین‌حال مدل‌های رایگان محدودیت تعداد درخواست و محدودیت ظرفیت دارند و ممکن است موقتاً در دسترس نباشند. محدودیت‌های روز OpenRouter را بررسی کنید.

### مرحله ۱: ساخت حساب OpenRouter
1. وارد سایت https://openrouter.ai/ شوید.
2. ثبت‌نام کنید یا وارد حساب خود شوید.
3. صفحه کلیدهای API را باز کنید: https://openrouter.ai/keys
4. گزینه **Create API Key** را انتخاب کنید.
5. برای کلید یک نام مانند `HBA Android` بنویسید و آن را ایجاد کنید.
6. کلید ساخته‌شده را کپی کنید. این کلید محرمانه است و نباید آن را در اختیار دیگران قرار دهید یا در تصویر منتشر کنید.

### مرحله ۲: افزودن OpenRouter به برنامه
1. برنامه **HBA Persian AI Chat** را باز کنید.
2. وارد بخش **Settings (تنظیمات)** شوید.
3. بخش **Providers (ارائه‌دهندگان)** یا مدیریت ارائه‌دهندگان را باز کنید.
4. کارت **OpenRouter** را پیدا کنید.
5. کلید کپی‌شده را در فیلد **API Key** قرار دهید.
6. آدرس Base URL را به شکل زیر تنظیم کنید و آن را تغییر ندهید:
   `https://openrouter.ai/api/v1`
7. تنظیمات را ذخیره کنید.

اگر OpenRouter قبلاً اضافه شده است، ارائه‌دهنده جدید نسازید؛ فقط کلید API ذخیره‌شده را به‌روزرسانی کنید.

### مرحله ۳: آزمایش اتصال
1. در کارت OpenRouter روی **Test** بزنید.
2. منتظر نمایش نتیجه اتصال بمانید.
3. اگر اتصال ناموفق بود، صحت کلید و Base URL، اینترنت و وضعیت سرویس OpenRouter را بررسی کنید.

### مرحله ۴: دریافت و انتخاب مدل رایگان Nemotron
1. در همان کارت OpenRouter گزینه **Fetch Models** را انتخاب کنید.
2. منتظر بمانید فهرست مدل‌ها دریافت شود.
3. در قسمت جستجوی مدل‌ها این شناسه را وارد کنید:
   `nvidia/nemotron-3-ultra-550b-a55b:free`
4. دقیقاً مدلی را انتخاب کنید که شناسه آن به `:free` ختم می‌شود.
5. اگر گزینه **Set as Default Model** وجود دارد، آن را انتخاب کنید تا Nemotron مدل پیش‌فرض OpenRouter شود.

پس از فعال‌سازی OpenRouter، می‌توانید مدل را مستقیماً از انتخابگر مدل در صفحه چت نیز انتخاب کنید.

### مرحله ۵: شروع گفتگو
1. به صفحه چت برگردید.
2. انتخابگر مدل را باز کنید.
3. ارائه‌دهنده **OpenRouter** و مدل **Nemotron 3 Ultra (free)** را انتخاب کنید.
4. یک پیام متنی ارسال کنید و منتظر دریافت پاسخ استریم‌شده بمانید.

### مرحله ۶: مدل رایگان Nemotron برای آزمایش تصویر (اختیاری)
برای آزمایش ارسال تصویر، در فهرست مدل‌های OpenRouter این شناسه را جستجو کنید:
`nvidia/nemotron-3.5-super-vl:free`

این مدل به‌عنوان مدل چندرسانه‌ای رایگان با قابلیت دریافت تصویر معرفی شده است. پشتیبانی نهایی از تصویر به مدل انتخاب‌شده و مسیر پیوست فایل در برنامه بستگی دارد. پیش از استفاده، صفحه فعلی مدل را بررسی کنید:
https://openrouter.ai/nvidia/nemotron-3.5-super-vl:free

### رفع مشکلات متداول
- **مدل در فهرست دیده نمی‌شود:** دوباره **Fetch Models** را بزنید، اتصال ارائه‌دهنده را بررسی کنید و شناسه کامل مدل را جستجو کنید.
- **مدل در دسترس نیست یا محدودیت مصرف نمایش داده می‌شود:** مدل‌های رایگان محدودیت دارند و ممکن است موقتاً غیرفعال یا شلوغ باشند؛ بعداً دوباره امتحان کنید.
- **درخواست اعتبار یا پرداخت نمایش داده می‌شود:** مطمئن شوید شناسه انتخاب‌شده دقیقاً به `:free` ختم می‌شود؛ مدل پولی با نام مشابه رایگان نیست.
- **خطای 401 یا احراز هویت:** یک کلید جدید در OpenRouter بسازید و کلید ذخیره‌شده در برنامه را جایگزین کنید.
- **خطای 429 یا تعداد درخواست بیش از حد:** تا پایان بازه محدودیت درخواست صبر کنید.
- **خطای اتصال:** آدرس `https://openrouter.ai/api/v1`، دسترسی شبکه و وضعیت OpenRouter را بررسی کنید.

### نکته مهم درباره حریم خصوصی
رمز عبور، کلیدهای API، اطلاعات بانکی، اسناد محرمانه محل کار و اطلاعات حساس شخصی یا سازمانی را برای مدل‌های رایگان ارسال نکنید. OpenRouter و ارائه‌دهنده اصلی مدل ممکن است مطابق سیاست‌های خود داده‌های درخواست را ثبت یا پردازش کنند. پیش از ارسال اطلاعات، صفحه مدل و سیاست‌های حریم خصوصی ارائه‌دهنده را مطالعه کنید.

---

## Official links
- OpenRouter: https://openrouter.ai/
- OpenRouter API Keys: https://openrouter.ai/keys
- Nemotron 3 Ultra (free): https://openrouter.ai/nvidia/nemotron-3-ultra-550b-a55b:free
- Nemotron 3.5 Super VL (free): https://openrouter.ai/nvidia/nemotron-3.5-super-vl:free
- OpenRouter free models and current limits: https://openrouter.ai/collections/free-models/
