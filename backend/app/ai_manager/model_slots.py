"""Persistent registry for the platform's 50 independently configured AI model slots.

Provider credentials are never stored here. Each slot stores only the name of the
environment variable from which its provider adapter should read the credential.
"""
from __future__ import annotations

import json
import os
import re
import tempfile
import threading
from pathlib import Path
from typing import Literal, Optional

from pydantic import BaseModel, ConfigDict, Field, field_validator


SLOT_COUNT = 50
DEFAULT_STORAGE = Path(__file__).resolve().parents[2] / "data" / "model_slots.json"
_STORAGE_PATH = Path(os.getenv("STAR_MODEL_SLOTS_FILE", str(DEFAULT_STORAGE)))
_LOCK = threading.RLock()
_ENV_NAME = re.compile(r"^[A-Z][A-Z0-9_]{1,127}$")
_PROVIDER_NAME = re.compile(r"^[a-z][a-z0-9_-]{1,79}$")
_RESERVED_PROVIDERS = {"openai", "anthropic", "deepseek"}


class ModelSlotUpdate(BaseModel):
    """Fields that an administrator may set for one slot; never accepts raw secrets."""

    model_config = ConfigDict(extra="forbid")

    display_name: Optional[str] = Field(default=None, min_length=1, max_length=100)
    provider: Optional[str] = Field(default=None, min_length=2, max_length=80)
    adapter: Optional[Literal["openai_compatible", "anthropic"]] = None
    model_id: Optional[str] = Field(default=None, min_length=1, max_length=200)
    base_url: Optional[str] = Field(default=None, min_length=8, max_length=500)
    api_key_env: Optional[str] = Field(default=None, min_length=2, max_length=128)
    enabled: Optional[bool] = None
    max_tokens: Optional[int] = Field(default=None, ge=1, le=200000)

    @field_validator("provider")
    @classmethod
    def validate_provider_name(cls, value: Optional[str]) -> Optional[str]:
        if value is not None and (not _PROVIDER_NAME.fullmatch(value) or value in _RESERVED_PROVIDERS):
            raise ValueError("provider must be a unique lowercase provider slug, not a built-in provider name")
        return value

    @field_validator("api_key_env")
    @classmethod
    def validate_env_name(cls, value: Optional[str]) -> Optional[str]:
        if value is not None and not _ENV_NAME.fullmatch(value):
            raise ValueError("api_key_env must be an uppercase environment-variable name")
        return value

    @field_validator("base_url")
    @classmethod
    def validate_base_url(cls, value: Optional[str]) -> Optional[str]:
        if value is not None and not value.startswith(("https://", "http://localhost", "http://127.0.0.1")):
            raise ValueError("base_url must use HTTPS (HTTP is allowed only for localhost)")
        return value.rstrip("/") if value else value


def _empty_slots() -> list[dict]:
    return [
        {
            "slot_id": f"model-{index:02d}",
            "display_name": f"Model Slot {index:02d}",
            "provider": None,
            "adapter": "openai_compatible",
            "model_id": None,
            "base_url": None,
            "api_key_env": None,
            "enabled": False,
            "max_tokens": 4096,
        }
        for index in range(1, SLOT_COUNT + 1)
    ]


class ModelSlotRegistry:
    """Loads and atomically persists exactly 50 uniquely-providered model slots."""

    def __init__(self, storage_path: Optional[Path] = None):
        self.storage_path = Path(storage_path) if storage_path else _STORAGE_PATH
        self._lock = _LOCK
        self._slots = self._load()

    def _load(self) -> list[dict]:
        if not self.storage_path.exists():
            return _empty_slots()
        try:
            data = json.loads(self.storage_path.read_text(encoding="utf-8"))
            if not isinstance(data, list) or len(data) != SLOT_COUNT:
                raise ValueError("model slot file must contain exactly 50 slots")
            expected = {slot["slot_id"] for slot in _empty_slots()}
            if {item.get("slot_id") for item in data} != expected:
                raise ValueError("model slot file contains invalid slot identifiers")
            return data
        except (OSError, ValueError, TypeError, json.JSONDecodeError) as exc:
            raise RuntimeError(f"Unable to load model slot configuration: {exc}") from exc

    def _save(self) -> None:
        self.storage_path.parent.mkdir(parents=True, exist_ok=True)
        fd, temp_name = tempfile.mkstemp(
            prefix="model-slots-", suffix=".tmp", dir=str(self.storage_path.parent)
        )
        try:
            with os.fdopen(fd, "w", encoding="utf-8") as handle:
                json.dump(self._slots, handle, indent=2)
                handle.flush()
                os.fsync(handle.fileno())
            os.replace(temp_name, self.storage_path)
        finally:
            if os.path.exists(temp_name):
                os.unlink(temp_name)

    def list_slots(self) -> list[dict]:
        with self._lock:
            return [dict(slot) for slot in self._slots]

    def update_slot(self, slot_id: str, changes: dict) -> dict:
        with self._lock:
            slot = next((item for item in self._slots if item["slot_id"] == slot_id), None)
            if slot is None:
                raise KeyError(slot_id)
            updated = {**slot, **changes}
            if updated.get("provider"):
                for other in self._slots:
                    if other["slot_id"] != slot_id and other.get("provider") == updated["provider"]:
                        raise ValueError("Each model slot must have its own unique provider name")
            if updated.get("enabled"):
                required = ("provider", "adapter", "model_id", "base_url", "api_key_env")
                missing = [key for key in required if not updated.get(key)]
                if missing:
                    raise ValueError("Cannot enable slot; missing: " + ", ".join(missing))
            self._slots[self._slots.index(slot)] = updated
            self._save()
            return dict(updated)

    def get_configured_slots(self) -> list[dict]:
        with self._lock:
            return [
                {**slot, "api_key_configured": bool(slot.get("api_key_env") and os.getenv(slot["api_key_env"]))}
                for slot in self._slots
                if slot.get("enabled")
            ]
