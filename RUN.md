# Running CareerForge AI Locally

CareerForge AI is a Java 21 / Spring Boot 3.3 application supporting **Telegram** and **Google Chat** (plus REST API).

See [README.md](README.md) for full architecture, environment variable reference, and free cloud deployment (Render, Koyeb, Hugging Face Spaces, Oracle Cloud).

## Prerequisites

- Java 21 (`java -version`)
- Internet access for Maven dependencies (first run only)
- A fresh **Groq API key** (`https://console.groq.com/keys`)
- Optional **OpenRouter API key** (`https://openrouter.ai/keys`) for free fallback (`openrouter/free`)
- Optional **Telegram Bot Token** from `@BotFather`

## Quick Start (PowerShell)

```powershell
cd "C:\My Projects\Hashira\careerforge-ai"

# Copy template (never commit .env!)
Copy-Item .env.example .env

# Export variables into the current PowerShell session
# (Spring Boot does not auto-load .env except TelegramBotService fallback)
$env:GROQ_API_KEY = "gsk_your_new_key"
$env:GROQ_MODEL = "openai/gpt-oss-120b"       # or openai/gpt-oss-20b (faster)
$env:OPENROUTER_API_KEY = "sk-or-your_new_key"
$env:OPENROUTER_MODEL = "openrouter/free"
$env:TELEGRAM_BOT_TOKEN = "your_telegram_bot_token"
$env:TELEGRAM_ENABLED = "true"
$env:TELEGRAM_POLLING_ENABLED = "true"

.\mvnw.cmd spring-boot:run
```

## Verify

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8080/webhooks/telegram/health
Invoke-RestMethod http://localhost:8080/webhooks/google-chat/health
```

## Test

```powershell
.\mvnw.cmd clean test
```

## Build & Run Docker Locally

```powershell
docker build -t careerforge-ai .
docker run -p 8080:8080 `
  -e GROQ_API_KEY="$env:GROQ_API_KEY" `
  -e OPENROUTER_API_KEY="$env:OPENROUTER_API_KEY" `
  -e TELEGRAM_BOT_TOKEN="$env:TELEGRAM_BOT_TOKEN" `
  -e TELEGRAM_POLLING_ENABLED="true" `
  careerforge-ai
```
