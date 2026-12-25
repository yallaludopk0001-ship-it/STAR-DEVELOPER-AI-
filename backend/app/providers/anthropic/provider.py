"""STAR DEVELOPER AI - Anthropic Claude provider integration."""
import logging
from typing import Any, Dict, List, Optional, Tuple
import requests
from ..base import AIProvider

logger = logging.getLogger(__name__)


class AnthropicProvider(AIProvider):
    def __init__(self, api_key: str, base_url: str = "https://api.anthropic.com"):
        super().__init__(name="anthropic", api_key=api_key, base_url=base_url.rstrip("/"))
        self.headers = {"x-api-key": self.api_key, "Content-Type": "application/json", "Anthropic-Version": "2023-06-01"}

    def get_models(self) -> List[Dict[str, Any]]:
        self._rate_limit()
        response = requests.get(f"{self.base_url}/v1/models", headers=self.headers, timeout=30)
        response.raise_for_status()
        result = []
        for item in response.json().get("data", []):
            model_id = item.get("id")
            if model_id:
                result.append({"name": model_id, "display_name": item.get("display_name", model_id),
                               "context_window": item.get("context_window"), "max_tokens": item.get("max_tokens"),
                               "is_vision": any(term in model_id.lower() for term in ("vision", "claude-3", "claude-sonnet-4", "claude-opus-4")), "is_reasoning": True, "is_code": "claude" in model_id.lower()})
        return result

    def generate_response(self, model_name: str, messages: List[Dict[str, str]], **kwargs) -> Tuple[Optional[str], Optional[Dict]]:
        self._rate_limit()
        system_parts = [m.get("content", "") for m in messages if m.get("role") == "system"]
        converted = [{"role": m.get("role"), "content": m.get("content", "")}
                     for m in messages if m.get("role") in ("user", "assistant")]
        if not converted:
            raise ValueError("Anthropic requires at least one user message")
        payload = {"model": model_name, "messages": converted, "max_tokens": kwargs.get("max_tokens", 4096)}
        if system_parts:
            payload["system"] = "\n\n".join(system_parts)
        for key in ("temperature", "top_p", "top_k", "stop_sequences"):
            if key in kwargs:
                payload[key] = kwargs[key]
        response = requests.post(f"{self.base_url}/v1/messages", headers=self.headers, json=payload, timeout=kwargs.get("timeout", 90))
        if response.status_code == 429:
            raise RuntimeError(f"rate limit 429: {response.text[:500]}")
        response.raise_for_status()
        data = response.json()
        text = "".join(part.get("text", "") for part in data.get("content", []) if part.get("type") == "text")
        self.reset_error_count()
        return text or None, {"model": data.get("model", model_name), "usage": data.get("usage", {})}

    def stream_response(self, model_name: str, messages: List[Dict[str, str]], **kwargs):
        """Yield text deltas from Anthropic Messages streaming events."""
        self._rate_limit()
        system_parts = [m.get("content", "") for m in messages if m.get("role") == "system"]
        converted = [{"role": m.get("role"), "content": m.get("content", "")}
                     for m in messages if m.get("role") in ("user", "assistant")]
        if not converted:
            raise ValueError("Anthropic requires at least one user message")
        payload = {"model": model_name, "messages": converted,
                   "max_tokens": kwargs.get("max_tokens", 4096), "stream": True}
        if system_parts:
            payload["system"] = "\\n\\n".join(system_parts)
        with requests.post(f"{self.base_url}/v1/messages", headers=self.headers, json=payload,
                           timeout=kwargs.get("timeout", 180), stream=True) as response:
            if response.status_code == 429:
                raise RuntimeError(f"rate limit 429: {response.text[:500]}")
            response.raise_for_status()
            for raw_line in response.iter_lines(decode_unicode=True):
                if not raw_line:
                    continue
                line = raw_line.decode("utf-8") if isinstance(raw_line, bytes) else raw_line
                if not line.startswith("data:"):
                    continue
                try:
                    event = __import__("json").loads(line[5:].strip())
                    if event.get("type") == "content_block_delta":
                        delta = event.get("delta") or {}
                        if delta.get("type") == "text_delta" and delta.get("text"):
                            yield delta["text"]
                except (ValueError, TypeError):
                    continue

    def check_health(self) -> bool:
        try:
            self.get_models()
            self.reset_error_count()
            return True
        except Exception as exc:
            self._handle_error(exc)
            logger.warning("Anthropic health check failed: %s", exc)
            return False
