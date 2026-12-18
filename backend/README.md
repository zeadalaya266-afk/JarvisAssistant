# JARVIS Windows Core + Studio UI

Responsive browser dashboard for desktop and mobile, served by the local FastAPI
backend. It includes navigation, health status, authenticated Qwen/Gemini chat,
a lightweight browser code draft editor, project workspace placeholders, and a
small Canvas game preview.

## Setup (Windows PowerShell)

```powershell
cd backend
py -3 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install --upgrade pip
pip install -r requirements.txt
Copy-Item .env.example .env
```

Edit `.env` locally: set `GEMINI_API_KEY` and a long random
`JARVIS_API_TOKEN`. Never commit `.env`.

Install Ollama from https://ollama.com/download/windows and run:

```powershell
ollama pull qwen2.5-coder:1.5b-instruct
```

Start the dashboard and API:

```powershell
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

Open http://127.0.0.1:8000. Open Settings, enter `JARVIS_API_TOKEN`, then
use the Assistant view.

## Scope and security

- API binds to 127.0.0.1 by default; do not expose it to the public internet.
- Gemini credentials remain in the Windows `.env`; browser code never receives
  the Gemini API key.
- The code editor is a browser draft, not yet a disk-backed editor or VS Code
  extension.
- The mini-game runs in a browser canvas; it is not an arbitrary-code sandbox.
- GitHub browsing, local project file access, VS Code extension, Android-native
  integration, voice wake word / speaker verification, and Tailscale access
  are future integration steps and are not represented as connected yet.
