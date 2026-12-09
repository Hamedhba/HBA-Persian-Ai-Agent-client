# Public Privacy Policy Hosting & Google Play Setup Guide

**HBA Persian AI Chat** (`com.hba.persianai.chat`) has no hosted backend server of its own. To provide a public **HTTPS** Privacy Policy URL for **Google Play Console** (`App content -> Privacy policy`), a self-contained, responsive, bilingual (**English LTR** & **Persian RTL**) static HTML5 webpage is included in this repository at:

- `/privacy-policy/index.html` (root-hosted route `/privacy-policy/`)
- `/docs/privacy-policy/index.html` (identical copy for GitHub Pages `/docs` folder publishing)

## Option 1 — Publish via GitHub Pages (Recommended)

1. Push the repository changes to `Hamedhba/HBA-Persian-Ai-Agent-client` on GitHub.
2. Open the repository on GitHub and go to **Settings → Pages**.
3. Under **Build and deployment → Source**, select **Deploy from a branch**.
4. Choose your default branch (`main`) and choose either:
   - **`/ (root)`** → publishes at `https://hamedhba.github.io/HBA-Persian-Ai-Agent-client/privacy-policy/`
   - **`/docs`** → publishes at `https://hamedhba.github.io/HBA-Persian-Ai-Agent-client/privacy-policy/`
5. Verify the URL loads cleanly over `https://` in an incognito browser (check both the **English (LTR)** and **فارسی (RTL)** toggle buttons).
6. Paste that exact live HTTPS URL into **Google Play Console → App content → Privacy policy**.

*(Note: No live URL is hardcoded inside the app because GitHub Pages must be enabled and deployed in the repository settings first.)*

## Option 2 — Static Host (Cloudflare Pages, Netlify, Vercel, or Custom Domain)

Upload `privacy-policy/index.html` as a static site route (e.g. `https://yourdomain.com/privacy-policy/`) with HTTPS enabled, then verify public HTTP 200 access without authentication.

## Optional HTTPS Content Moderation Endpoint

If you later deploy an HTTPS backend endpoint to receive in-app AI content reports:

1. In the app, open **Settings → Data & Privacy → Moderation Report Endpoint (Optional HTTPS)**.
2. Enter your `https://...` endpoint URL and tap **Save**.
3. The app sends sanitized `POST` JSON payloads (`reportId`, `category`, `reportedAiResponse`, `conversationId`, `timestampMs`, `userExplanation`, `appVersion`, `providerId`, `providerName`, `modelId`) over HTTPS with duplicate submission prevention.
4. When left blank (default), the app never fakes remote submission—it stores the sanitized report locally and allows the user to email the developer or copy the sanitized JSON.
