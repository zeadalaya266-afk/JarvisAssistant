# JARVIS Windows Core (starter)

This backend is the first Windows-side foundation for JARVIS. It keeps provider
keys on the PC and exposes a small authenticated chat API for the Android app
to use in a later integration step.

## Requirements

- Windows 10/11
- Python 3.11 or newer
- Ollama for the local Qwen model
- Internet access only when using Gemini

## Setup (PowerShell)

From the repository root:

```powershell
cd backend
py -3 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install --upgrade pip
pip install -r requirements.txt
Copy-Item .env.example .env
```

Edit `.env` locally. Add your Gemini key to `GEMINI_API_KEY` and replace
`JARVIS_API_TOKEN` with a long random secret. Do not commit `.env`.

Install Ollama from https://ollama.com/download/windows, then run:

```powershell
ollama pull qwen2.5-coder:1.5b-instruct
ollama run qwen2.5-coder:1.5b-instruct
```

In another PowerShell window, start the API:

```powershell
cd backend
.\.venv\Scripts\Activate.ps1
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Check liveness at http://127.0.0.1:8000/health. The interactive API docs are
at http://127.0.0.1:8000/docs.

## Chat request

```powershell
$headers = @{ Authorization = "Bearer YOUR_JARVIS_API_TOKEN" }
$body = @{ message = "اكتب مثال Python بسيط"; mode = "auto" } | ConvertTo-Json
Invoke-RestMethod -Uri http://127.0.0.1:8000/api/chat -Method Post -Headers $headers -ContentType "application/json" -Body $body
```

Modes:
- `auto`: local Qwen for ordinary prompts; Gemini for likely development or
  long-context tasks when a Gemini key is configured.
- `local`: force Qwen.
- `gemini`: force Gemini; returns a clear error if it is not configured.

## Network safety

The server binds to `127.0.0.1` by default and is therefore reachable only from
the Windows PC. Keep it that way for the first local test. Phone access over
Tailscale will be enabled in a later step, with a Windows Firewall rule and
the bearer token in place. Do not expose this API directly to the public
internet.

## Current scope

This starter provides provider routing and chat only. GitHub tools, project
workspace access, controlled code execution, Android-to-PC transport, and
approval-based file changes are intentionally separate next steps.
