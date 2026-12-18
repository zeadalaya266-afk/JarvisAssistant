"""Provider selection for the JARVIS assistant."""
from __future__ import annotations

CODING_HINTS = (
    "code", "python", "kotlin", "java", "javascript", "typescript",
    "debug", "bug", "stack trace", "refactor", "repository", "github",
    "برمج", "كود", "بايثون", "جافا", "كوتلن", "خطأ", "اصلح", "إصلاح",
    "مستودع", "مشروع", "حلل الملفات",
)


def choose_provider(prompt: str, mode: str, gemini_configured: bool) -> str:
    """Choose local Qwen or Gemini without silently requiring cloud access."""
    if mode == "local":
        return "local"
    if mode == "gemini":
        if not gemini_configured:
            raise ValueError("Gemini is not configured on the Windows core.")
        return "gemini"

    normalized = prompt.casefold()
    is_development_task = len(prompt) > 1200 or any(
        hint in normalized for hint in CODING_HINTS
    )
    if is_development_task and gemini_configured:
        return "gemini"
    return "local"
