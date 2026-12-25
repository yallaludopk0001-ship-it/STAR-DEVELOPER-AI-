"""STAR DEVELOPER AI - OpenAI-compatible provider integration."""
import logging
from typing import Any, Dict, List, Optional, Tuple
import requests
from ..base import AIProvider

logger = logging.getLogger(__name__)


class OpenAIProvider(AIProvider):
    def __init__(self, api_key: str, base_url: str = "https://api.openai.com/v1", name: str = "openai"):
        super().__init__(name=name, api_key=api_key, base_url=base_url.rstrip("/"))
        self.headers = {"Authorization": f"Bearer {self.api_key}", "Content-Type": "application/json"}

    def get_models(self) -> List[Dict[str, Any]]:
        self._rate_limit()
        response = requests.get(f"{self.base_url}/models", headers=self.headers, timeout=30)
        response.raise_for_status()
        models = []
        for item in response.json().get("data", []):
            model_id = item.get("id")
            if not model_id:
                continue
            lowered = model_id.lower()
            models.append({
                "name": model_id, "display_name": model_id,
                "context_window": item.get("context_window"), "max_tokens": item.get("max_tokens"),
                "is_vision": any(term in lowered for term in ("vision", "4o", "4.1", "4.5")),
                "is_reasoning": any(term in lowered for term in ("o1", "o3", "reason")),
                "is_code": any(term in lowered for term in ("code", "coder")),
            })
        return models

    def generate_response(self, model_name: str, messages: List[Dict[str, str]], **kwargs) -> Tuple[Optional[str], Optional[Dict]]:
        self._rate_limit()
        payload = {"model": model_name, "messages": messages}
        for key in ("temperature", "max_tokens", "top_p", "stop", "frequency_penalty", "presence_penalty", "stream"):
            if key in kwargs:
                payload[key] = kwargs[key]
        response = requests.post(f"{self.base_url}/chat/completions", headers=self.headers, json=payload, timeout=kwargs.get("timeout", 90))
        if response.status_code == 429:
            raise RuntimeError(f"rate limit 429: {response.text[:500]}")
        response.raise_for_status()
        data = response.json()
        choices = data.get("choices") or []
        if not choices:
            return None, {"error": "No choices returned by provider"}
        message = choices[0].get("message") or {}
        content = message.get("content")
        if isinstance(content, list):
            content = "".join(part.get("text", "") for part in content if isinstance(part, dict))
        self.reset_error_count()
        return content, {"model": data.get("model", model_name), "usage": data.get("usage", {}), "finish_reason": choices[0].get("finish_reason")}

    def stream_response(self, model_name: str, messages: List[Dict[str, str]], **kwargs):
        """Yield text deltas from an OpenAI-compatible chat-completions stream."""
        self._rate_limit()
        payload = {"model": model_name, "messages": messages, "stream": True}
        for key in ("temperature", "max_tokens", "top_p", "stop"):
            if key in kwargs:
                payload[key] = kwargs[key]
        with requests.post(f"{self.base_url}/chat/completions", headers=self.headers,
                           json=payload, timeout=kwargs.get("timeout", 180), stream=True) as response:
            if response.status_code == 429:
                raise RuntimeError(f"rate limit 429: {response.text[:500]}")
            response.raise_for_status()
            for raw_line in response.iter_lines(decode_unicode=True):
                if not raw_line:
                    continue
                line = raw_line.decode("utf-8") if isinstance(raw_line, bytes) else raw_line
                if not line.startswith("data:"):
                    continue
                data = line[5:].strip()
                if data == "[DONE]":
                    break
                try:
                    event = __import__("json").loads(data)
                    choices = event.get("choices") or []
                    if choices:
                        delta = (choices[0].get("delta") or {}).get("content")
                        if isinstance(delta, str) and delta:
                            yield delta
                except (ValueError, TypeError):
                    continue

    def check_health(self) -> bool:
        try:
            self.get_models()
            self.reset_error_count()
            return True
        except Exception as exc:
            self._handle_error(exc)
            logger.warning("Provider %s health check failed: %s", self.name, exc)
            return False
