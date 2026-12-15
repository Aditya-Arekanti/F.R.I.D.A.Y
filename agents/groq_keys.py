"""Load configured Groq API keys without storing credentials in source code.

The legacy assistant imports this module from several providers. Keep this
small compatibility module in the public source tree; actual credentials must
remain in the user's private environment or .env file.
"""
from __future__ import annotations

import os
import re


def get_groq_api_keys(env=None) -> list[str]:
    """Return unique Groq keys in priority order from supported env variables."""
    source = os.environ if env is None else env
    values = []
    for name in ("GROQ_API_KEY", "GROQ_API_KEYS"):
        raw = str(source.get(name, "") or "").replace(r"\n", "\n")
        values.extend(part.strip().strip('"\'') for part in re.split(r"[\s,;]+", raw))
    result = []
    seen = set()
    for value in values:
        if value and value not in seen:
            seen.add(value)
            result.append(value)
    return result
