"""ElevenLabs cloud TTS adapter.

Configuration is read only from the process environment. Never put API keys in
source control. Audio is requested as 22.05 kHz signed PCM and wrapped as WAV
so both FRIDAY's speaker pipeline and Android voice bridge can consume it.
"""
from __future__ import annotations

import json
import os
import tempfile
import urllib.error
import urllib.request
import wave
from pathlib import Path


API_ROOT = "https://api.elevenlabs.io/v1"


def _settings(voice: str | None = None) -> tuple[str, str, str]:
    api_key = os.environ.get("ELEVENLABS_API_KEY", "").strip()
    voice_id = (voice or os.environ.get("ELEVENLABS_VOICE_ID", "")).strip()
    model_id = os.environ.get("ELEVENLABS_MODEL_ID", "eleven_multilingual_v2").strip()
    if not api_key:
        raise RuntimeError("ELEVENLABS_API_KEY is not set; add it to the local .env file.")
    if not voice_id:
        raise RuntimeError("ELEVENLABS_VOICE_ID is not set; choose a voice ID from your ElevenLabs account.")
    if not model_id:
        raise RuntimeError("ELEVENLABS_MODEL_ID cannot be empty.")
    return api_key, voice_id, model_id


def list_voices() -> list[dict[str, str]]:
    """Return voices available to this API key (availability depends on plan)."""
    api_key = os.environ.get("ELEVENLABS_API_KEY", "").strip()
    if not api_key:
        raise RuntimeError("ELEVENLABS_API_KEY is not set.")
    request = urllib.request.Request(
        f"{API_ROOT}/voices",
        headers={"xi-api-key": api_key, "Accept": "application/json"},
        method="GET",
    )
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            payload = json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        detail = exc.read(1024).decode("utf-8", "replace")
        raise RuntimeError(f"ElevenLabs voice listing failed (HTTP {exc.code}): {detail}") from exc
    except (urllib.error.URLError, TimeoutError) as exc:
        raise RuntimeError(f"ElevenLabs voice listing network error: {exc}") from exc
    return [
        {"name": str(item.get("name", "")), "voice_id": str(item.get("voice_id", ""))}
        for item in payload.get("voices", [])
        if item.get("voice_id")
    ]


def synth(text: str, speed: float = 1.0, voice: str | None = None) -> Path:
    """Synthesize text to a temporary mono PCM16 WAV file."""
    spoken = str(text or "").strip()
    if not spoken:
        raise ValueError("ElevenLabs cannot synthesize empty text.")
    api_key, voice_id, model_id = _settings(voice)
    # ElevenLabs accepts speed in the 0.7–1.2 range.
    speech_speed = max(0.7, min(1.2, float(speed)))
    payload = {
        "text": spoken,
        "model_id": model_id,
        "voice_settings": {
            "stability": float(os.environ.get("ELEVENLABS_STABILITY", "0.5")),
            "similarity_boost": float(os.environ.get("ELEVENLABS_SIMILARITY", "0.75")),
            "style": float(os.environ.get("ELEVENLABS_STYLE", "0.0")),
            "use_speaker_boost": True,
            "speed": speech_speed,
        },
    }
    body = json.dumps(payload).encode("utf-8")
    request = urllib.request.Request(
        f"{API_ROOT}/text-to-speech/{voice_id}?output_format=pcm_22050",
        data=body,
        headers={
            "xi-api-key": api_key,
            "Content-Type": "application/json",
            "Accept": "application/octet-stream",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=45) as response:
            pcm = response.read()
    except urllib.error.HTTPError as exc:
        detail = exc.read(2048).decode("utf-8", "replace")
        if exc.code == 401:
            reason = "API key rejected"
        elif exc.code == 402 or exc.code == 429:
            reason = "quota or rate limit reached"
        else:
            reason = f"HTTP {exc.code}"
        raise RuntimeError(f"ElevenLabs {reason}: {detail}") from exc
    except (urllib.error.URLError, TimeoutError) as exc:
        raise RuntimeError(f"ElevenLabs network error: {exc}") from exc
    if not pcm or len(pcm) < 2:
        raise RuntimeError("ElevenLabs returned empty audio.")
    if len(pcm) % 2:
        pcm = pcm[:-1]
    fd, filename = tempfile.mkstemp(prefix="friday-elevenlabs-", suffix=".wav")
    os.close(fd)
    output = Path(filename)
    try:
        with wave.open(str(output), "wb") as wav:
            wav.setnchannels(1)
            wav.setsampwidth(2)
            wav.setframerate(22050)
            wav.writeframes(pcm)
    except Exception:
        output.unlink(missing_ok=True)
        raise
    return output
