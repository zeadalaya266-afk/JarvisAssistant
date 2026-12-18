"""Small, local-first FastAPI gateway for JARVIS."""
from __future__ import annotations

import os
from pathlib import Path
import secrets
from typing import Literal

import httpx
from dotenv import load_dotenv
from fastapi import Depends, FastAPI, HTTPException
from fastapi.responses import FileResponse
from starlette.staticfiles import StaticFiles
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from pydantic import BaseModel, Field

from .router import choose_provider

load_dotenv()

APP_NAME = "JARVIS Windows Core"
BASE_DIR = Path(__file__).resolve().parent
STATIC_DIR = BASE_DIR / "static"
OLLAMA_URL = os.getenv("OLLAMA_URL", "http://127.0.0.1:11434")
OLLAMA_MODEL = os.getenv("OLLAMA_MODEL", "qwen2.5-coder:1.5b-instruct")
GEMINI_MODEL = os.getenv("GEMINI_MODEL", "gemini-2.5-flash")
GEMINI_API_KEY = os.getenv("GEMINI_API_KEY", "")
API_TOKEN = os.getenv("JARVIS_API_TOKEN", "")
REQUEST_TIMEOUT = float(os.getenv("REQUEST_TIMEOUT_SECONDS", "90"))

app = FastAPI(title=APP_NAME, version="0.2.0")
app.mount("/assets", StaticFiles(directory=STATIC_DIR), name="assets")
bearer = HTTPBearer(auto_error=False)


class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=20000)
    mode: Literal["auto", "local", "gemini"] = "auto"


class ChatResponse(BaseModel):
    reply: str
    provider: Literal["local", "gemini"]
    model: str


async def require_token(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer),
) -> None:
    if not API_TOKEN:
        raise HTTPException(
            status_code=503,
            detail="Set JARVIS_API_TOKEN in backend/.env before using chat.",
        )
    if credentials is None or not secrets.compare_digest(
        credentials.credentials, API_TOKEN
    ):
        raise HTTPException(status_code=401, detail="Invalid or missing API token.")


@app.get("/", include_in_schema=False)
async def dashboard() -> FileResponse:
    return FileResponse(STATIC_DIR / "index.html")


@app.get("/health")
async def health() -> dict[str, str]:
    """Non-sensitive liveness endpoint; does not expose secrets or model state."""
    return {"status": "ok", "service": APP_NAME}


async def ask_ollama(message: str) -> str:
    payload = {
        "model": OLLAMA_MODEL,
        "stream": False,
        "messages": [
            {"role": "system", "content": "You are JARVIS, a helpful Arabic-first assistant and careful programming partner. Never claim to have changed files unless a tool actually did so."},
            {"role": "user", "content": message},
        ],
    }
    async with httpx.AsyncClient(timeout=REQUEST_TIMEOUT) as client:
        response = await client.post(f"{OLLAMA_URL.rstrip('/')}/api/chat", json=payload)
        response.raise_for_status()
        data = response.json()
    return data["message"]["content"]


async def ask_gemini(message: str) -> str:
    if not GEMINI_API_KEY:
        raise HTTPException(status_code=503, detail="Gemini is not configured on the Windows core.")
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{GEMINI_MODEL}:generateContent"
    payload = {
        "system_instruction": {
            "parts": [{"text": "You are JARVIS, an Arabic-first assistant and careful senior programming partner. Explain assumptions and never claim to have executed code or changed files unless that actually happened."}]
        },
        "contents": [{"role": "user", "parts": [{"text": message}]}],
    }
    async with httpx.AsyncClient(timeout=REQUEST_TIMEOUT) as client:
        response = await client.post(
            url,
            headers={"x-goog-api-key": GEMINI_API_KEY},
            json=payload,
        )
        response.raise_for_status()
        data = response.json()
    try:
        return "".join(
            part.get("text", "")
            for part in data["candidates"][0]["content"]["parts"]
        )
    except (KeyError, IndexError, TypeError) as exc:
        raise HTTPException(status_code=502, detail="Gemini returned an unexpected response.") from exc


@app.post("/api/chat", response_model=ChatResponse, dependencies=[Depends(require_token)])
async def chat(request: ChatRequest) -> ChatResponse:
    try:
        provider = choose_provider(
            request.message, request.mode, gemini_configured=bool(GEMINI_API_KEY)
        )
    except ValueError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc

    try:
        if provider == "gemini":
            reply = await ask_gemini(request.message)
            return ChatResponse(reply=reply, provider="gemini", model=GEMINI_MODEL)
        reply = await ask_ollama(request.message)
        return ChatResponse(reply=reply, provider="local", model=OLLAMA_MODEL)
    except httpx.HTTPStatusError as exc:
        # Do not return provider response bodies: they can contain sensitive details.
        raise HTTPException(status_code=502, detail=f"{provider} provider request failed (HTTP {exc.response.status_code}).") from exc
    except httpx.RequestError as exc:
        raise HTTPException(status_code=502, detail=f"Cannot reach the {provider} provider.") from exc
    except (KeyError, TypeError) as exc:
        raise HTTPException(status_code=502, detail=f"{provider} returned an invalid response.") from exc
