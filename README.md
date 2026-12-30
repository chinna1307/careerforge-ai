# CareerForge AI

**Agentic AI Career Intelligence & ATS Scoring Engine** built with **Java 21**, **Spring Boot 3.3**, **Spring AI**, **Groq** (primary LLM), **OpenRouter** (free fallback LLM), and **Apache Tika** — accessible via **REST API**, **Telegram Bot**, and **Google Chat**.

> WhatsApp and other extra chat integrations have been removed. This project intentionally focuses on **Telegram** and **Google Chat** only.

---

## Architecture

```mermaid
flowchart LR
    U1[Telegram User] -->|Long-Polling or Webhook| TG[TelegramWebhookController]
    U2[Google Chat User / Space] -->|Card v2 / Workspace Add-on Webhook| GC[GoogleChatWebhookController]
    U3[REST Client] -->|Multipart Upload| API[AtsController]

    TG --> COORD[TelegramAtsCoordinatorService]
    GC --> COORD
    COORD -->|Parallel Virtual Threads + Session Cache| JDS[JobAnalysisService]
    COORD -->|Parallel Virtual Threads + Session Cache| RES[ResumeAnalysisService]
    API -->|Virtual Threads Batch| ATS[AtsService]

    JDS --> CHAIN[AiProviderChain]
    RES --> CHAIN
    ATS --> CHAIN
    CHAIN --> GROQ[Groq openai/gpt-oss-120b]
    CHAIN -->|Fallback| OR[OpenRouter openrouter/free]

    COORD --> SCORE[Deterministic Scoring Engines]
    ATS --> SCORE
```

---

## Key Features

- **Unified Dual-Channel Chatbot**: Works identically on **Telegram** (`@Bot` long-polling or webhook) and **Google Chat** (Card v2 interactive buttons + Workspace Add-on format + Google Drive link extraction).
- **Document Parsing**: Extracts text from `.pdf`, `.docx`, `.doc`, and `.txt` resumes and job descriptions via **Apache Tika**.
- **Deterministic Scoring (No LLM Math)**:
  - **ATS Weighted Score (0–100)**: Technical Skills (25%), Responsibilities (20%), Relevant Exp (15%), Total Exp (10%), Domain Fit (10%), Education (5%), Certifications (5%), Tools (5%), Seniority (5%).
  - **CareerForge Readiness Score (0–100)**: Technical Skills (30%), Project Evidence (20%), Experience Alignment (15%), Role Alignment (15%), Resume Quality (10%), Education & Certs (10%).
- **Role-Aware Certification Recommendations**: Always returns the top 3 targeted certifications for Cloud/DevOps, Java/Spring, Frontend/React, Python/Data, and Database gaps.
- **14-Day Personalized Study Roadmap (`/roadmap`)** & **Adaptive AI Mock Interview (`/interview`)** with real-time scoring and feedback.
- **Speed & Accuracy Engineering**:
  - Single-pass **parallel JD + Resume analysis** using Java 21 virtual threads (2 LLM calls instead of 4 sequential calls).
  - **Session caching** avoids re-analyzing an unchanged JD when evaluating multiple resumes.
  - **Word-boundary matching** prevents false positives (e.g., `Java` ≠ `JavaScript`, `Git` ≠ `digital`, `REST` ≠ `interest`).
  - **Token-overlap scoring** accurately credits paraphrased responsibilities and education entries.
  - **Graceful heuristic fallback** if both AI providers are temporarily unavailable or unconfigured.
  - Explicit **HTTP timeouts** (5s connect / 25s read) and `<think>` tag stripping for reasoning models.

---

## Chat Commands (Telegram & Google Chat)

| Command | Description |
| :--- | :--- |
| `/start` | Welcome message and session reset |
| `/jd [text]` | Paste or enter Job Description entry mode (or upload a JD file named with `jd`) |
| `/resume [text]` | Paste or enter Resume entry mode (or upload PDF/DOCX/TXT directly) |
| `/score` | Re-run full ATS & CareerForge evaluation |
| `/roadmap` | Generate a 14-day study plan targeting top skill gaps |
| `/interview` | Start an adaptive AI mock interview (send `/stop` to exit) |
| `/status` | Show currently loaded JD/Resume and session mode |
| `/reset` | Clear the current session |
| `/help` | Show quick usage guide |

You can also paste both in one message using either:
- `---JD--- ... ---RESUME--- ...`
- `Job Description: ... Resume: ...`

---

## API Endpoints

### Health
- `GET /actuator/health` — Spring Boot health check
- `GET /webhooks/telegram/health` — Telegram status (`configured: true|false`)
- `GET /webhooks/google-chat/health` — Google Chat status

### REST ATS API
- `POST /api/ats/{sessionId}/jd` — Upload JD (`multipart/form-data`, field `file`)
- `POST /api/ats/{sessionId}/resumes` — Upload one or more resumes (`multipart/form-data`, field `files`) and get ranked candidates
- `GET /api/ats/{sessionId}/ranking` — Retrieve ranking for a session

### Chat Webhooks
- `POST /webhooks/telegram` — Telegram Bot webhook (verifies `X-Telegram-Bot-Api-Secret-Token` if `TELEGRAM_WEBHOOK_SECRET` is set)
- `POST /webhooks/google-chat` — Google Chat HTTP endpoint / Workspace Add-on webhook

---

## Environment Variables

Copy `.env.example` to `.env` for local reference. **Never commit `.env` or real keys.**

| Variable | Required | Default | Purpose |
| :--- | :---: | :--- | :--- |
| `GROQ_API_KEY` | Recommended | `GROQ_KEY_NOT_SET` | Primary AI key from [console.groq.com/keys](https://console.groq.com/keys) |
| `GROQ_MODEL` | Optional | `openai/gpt-oss-120b` | Groq model (`openai/gpt-oss-120b` for best accuracy, `openai/gpt-oss-20b` for fastest speed) |
| `OPENROUTER_API_KEY` | Optional | `OPENROUTER_KEY_NOT_SET` | Fallback AI key from [openrouter.ai/keys](https://openrouter.ai/keys) |
| `OPENROUTER_MODEL` | Optional | `openrouter/free` | OpenRouter auto-router for free models (or `openai/gpt-4o-mini` if paid credits added) |
| `TELEGRAM_BOT_TOKEN` | For Telegram | *(empty)* | Bot token from `@BotFather` |
| `TELEGRAM_ENABLED` | Optional | `true` | Enable/disable Telegram bot integration |
| `TELEGRAM_POLLING_ENABLED` | Optional | `true` | `true` locally (long-polling); set `false` on cloud deployments using webhooks |
| `TELEGRAM_WEBHOOK_SECRET` | Optional | *(empty)* | Secret verified on `POST /webhooks/telegram` header `X-Telegram-Bot-Api-Secret-Token` |
| `PORT` | Optional | `8080` | Server port (Render injects this automatically) |
| `TOMCAT_MAX_THREADS` | Optional | `20` | Low-memory thread pool cap |
| `LAZY_INIT` | Optional | `false` | Optional Spring lazy initialization flag |
| `JAVA_TOOL_OPTIONS` | Optional | *(set in Dockerfile)* | JVM memory flags tuned for 512 MB free containers |

> **Important (2026 Groq Model Update):** `llama-3.1-8b-instant` and `llama-3.3-70b-versatile` were retired on August 16, 2026 for free/developer tiers. Always use `openai/gpt-oss-120b` or `openai/gpt-oss-20b`.

---

## Local Development

```powershell
cd "C:\My Projects\Hashira\careerforge-ai"

# Set environment variables in the current PowerShell session
$env:GROQ_API_KEY = "gsk_your_new_key"
$env:OPENROUTER_API_KEY = "sk-or-your_new_key"
$env:TELEGRAM_BOT_TOKEN = "your_bot_token"
$env:TELEGRAM_POLLING_ENABLED = "true"

# Run tests
.\mvnw.cmd test

# Start app
.\mvnw.cmd spring-boot:run
```

Verify health:
```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
```

---

## Free Cloud Deployment (Render — Recommended)

> **Why not Vercel?** Vercel serverless functions do not natively run Java / Spring Boot servers or custom Docker containers. Use **Render** (Docker free tier) instead.

### Step 1: Deploy on Render using `render.yaml` (or Manual Docker Web Service)
1. Push this repository to GitHub (make sure `.env` is ignored).
2. Sign in to [render.com](https://render.com) with GitHub.
3. Click **New + → Blueprint** (uses `render.yaml`) *or* **New + → Web Service** → select your repo → Runtime: **Docker**, Plan: **Free**.
4. Configure Environment Variables in Render:
   - `GROQ_API_KEY` = your fresh Groq key
   - `GROQ_MODEL` = `openai/gpt-oss-120b` (or `openai/gpt-oss-20b` for faster replies)
   - `OPENROUTER_API_KEY` = your fresh OpenRouter key (optional fallback)
   - `OPENROUTER_MODEL` = `openrouter/free`
   - `TELEGRAM_BOT_TOKEN` = your Telegram bot token
   - `TELEGRAM_ENABLED` = `true`
   - `TELEGRAM_POLLING_ENABLED` = `false` *(webhook mode prevents 409 conflicts on cloud)*
   - `TELEGRAM_WEBHOOK_SECRET` = any random secret string
   - `PORT` = `8080`
5. Set Health Check Path to `/actuator/health` and click **Deploy**.
6. Wait ~3–5 minutes for the first Docker build. You will get a live HTTPS URL:
   `https://<your-service>.onrender.com`

### Step 2: Register the Telegram Webhook
Replace `<BOT_TOKEN>`, `<YOUR_RENDER_URL>`, and `<WEBHOOK_SECRET>`:
```powershell
Invoke-RestMethod -Method Post `
  -Uri "https://api.telegram.org/bot<BOT_TOKEN>/setWebhook" `
  -ContentType "application/json" `
  -Body '{"url":"https://<YOUR_RENDER_URL>/webhooks/telegram","secret_token":"<WEBHOOK_SECRET>"}'
```
Verify:
```powershell
Invoke-RestMethod "https://api.telegram.org/bot<BOT_TOKEN>/getWebhookInfo"
```

### Step 3: Connect Google Chat
1. Open **Google Cloud Console → Google Chat API → Configuration**.
2. Set **Connection settings → HTTP endpoint URL** to:
   `https://<YOUR_RENDER_URL>/webhooks/google-chat`
3. Save and test with `/start` in Google Chat.

### Free-Tier Tips
- Render's free web service provides **512 MB RAM / 0.1 CPU** and sleeps after 15 minutes of inactivity (~50–60s cold start). The included `Dockerfile` is already tuned with `-XX:MaxRAMPercentage=65 -XX:+UseSerialGC -Xss512k`.
- Set up a free ping monitor (e.g., [cron-job.org](https://cron-job.org) or UptimeRobot) hitting `https://<YOUR_RENDER_URL>/actuator/health` every 10–14 minutes so Google Chat / Telegram webhooks don't wait for cold starts.

### Other Free / Trial Alternatives
- **Koyeb (Free Starter)**: Deploy directly from the `Dockerfile` on GitHub (512 MB RAM).
- **Hugging Face Spaces (Docker SDK)**: Free 2 vCPU / 16 GB RAM CPU Basic tier for public/demo apps (set `app_port: 8080` in Space README).
- **Oracle Cloud Always Free**: ARM VM (up to 4 OCPU / 24 GB RAM) — no sleep, full Docker support (requires card verification at signup).
- **Railway**: Offers a limited free trial credit, then usage-based paid plans.

---

## Testing

```powershell
.\mvnw.cmd clean test
```

Tests automatically disable Telegram live polling (`app.telegram.enabled=false`, `app.telegram.polling-enabled=false`) so running the test suite never connects to your live Telegram bot.

## Security Notes

- Never commit `.env` or real API keys.
- Real personal PDF/DOCX resumes under `test-data/` are excluded via `.gitignore`.
- Use `TELEGRAM_WEBHOOK_SECRET` in production to reject unauthorized webhook requests.
