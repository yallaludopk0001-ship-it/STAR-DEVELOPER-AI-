"""Synchronous AI model router with retries and provider failover."""
import logging
import time
from datetime import datetime, timedelta
from typing import Any, Dict, List, Optional, Tuple
from ..providers.base import AIProvider

logger = logging.getLogger(__name__)


class AIRouter:
    def __init__(self):
        self.providers: Dict[str, AIProvider] = {}
        self.model_pool: Dict[str, List[Any]] = {}
        self.provider_health: Dict[str, bool] = {}
        self.rate_limits: Dict[str, Dict[str, Any]] = {}
        self.model_selection_history: List[Dict[str, Any]] = []

    async def register_provider(self, provider: AIProvider, model_list: Optional[List[Any]] = None):
        name = provider.name
        self.providers[name] = provider
        self.provider_health[name] = bool(provider.is_healthy)
        self.model_pool[name] = list(model_list if model_list is not None else provider.get_models())
        self.rate_limits[name] = {
            "calls_this_minute": 0,
            "reset_time": datetime.utcnow() + timedelta(minutes=1),
            "configured_limit": max(1, int(getattr(provider, "rate_limit_per_minute", 60))),
        }
        logger.info("Registered provider %s with %d models", name, len(self.model_pool[name]))

    def _available(self, name: str) -> bool:
        provider = self.providers.get(name)
        if provider is None or not provider.is_healthy:
            return False
        limit = self.rate_limits.get(name)
        if limit:
            now = datetime.utcnow()
            if now >= limit["reset_time"]:
                limit["calls_this_minute"] = 0
                limit["reset_time"] = now + timedelta(minutes=1)
            if limit["calls_this_minute"] >= limit["configured_limit"]:
                return False
        return True

    def _consume(self, name: str) -> None:
        limit = self.rate_limits.get(name)
        if limit:
            limit["calls_this_minute"] += 1

    def select_model(self, task_type: str, preferred_provider: Optional[str] = None,
                     budget_constraint: Optional[float] = None) -> Optional[Tuple[str, str]]:
        task = (task_type or "coding").lower()
        preferred = [preferred_provider] if preferred_provider else []
        candidates = preferred if preferred_provider else list(self.providers)
        best = None
        best_score = float("-inf")
        for name in candidates:
            if not self._available(name):
                continue
            for model in self.model_pool.get(name, []):
                getter = (lambda key, default=None: model.get(key, default)) if isinstance(model, dict) else (lambda key, default=None: getattr(model, key, default))
                if not getter("is_active", True):
                    continue
                model_name = str(getter("name", ""))
                if not model_name:
                    continue
                score = 10 if name == preferred_provider else 0
                if task in ("coding", "debugging") and getter("is_code", False):
                    score += 30
                if task in ("reasoning", "analysis") and getter("is_reasoning", False):
                    score += 25
                if task == "research" and not getter("is_vision", False):
                    score += 10
                cost = getter("cost_per_token")
                if budget_constraint is not None and cost is not None:
                    score += 5 if cost <= budget_constraint else -20
                if score > best_score:
                    best, best_score = (name, model_name), score
        if best:
            self.model_selection_history.append({"task_type": task, "provider": best[0], "model": best[1], "timestamp": datetime.utcnow().isoformat()})
        return best

    def route_request(self, task_type: str, messages: List[Dict[str, str]],
                      preferred_provider: Optional[str] = None,
                      budget_constraint: Optional[float] = None,
                      max_retries: int = 2, **kwargs) -> Tuple[Optional[str], Optional[Dict], Optional[str]]:
        """Return (response_text, metadata, actual_provider_name)."""
        attempted = set()
        for attempt in range(max(1, int(max_retries))):
            selection = self.select_model(task_type, preferred_provider if attempt == 0 else None, budget_constraint)
            # If the preferred provider is unavailable (for example, rate-limited
            # or unhealthy), immediately try normal routing instead of failing early.
            if not selection and attempt == 0 and preferred_provider:
                logger.info(
                    "Preferred provider %s is unavailable; falling back to automatic provider selection",
                    preferred_provider,
                )
                selection = self.select_model(task_type, None, budget_constraint)
            if not selection:
                break
            name, model_name = selection
            if name in attempted:
                alternatives = [n for n in self.providers if n not in attempted and self._available(n)]
                if not alternatives:
                    break
                name = alternatives[0]
                models = self.model_pool.get(name, [])
                if not models:
                    attempted.add(name)
                    continue
                first = models[0]
                model_name = first.get("name") if isinstance(first, dict) else getattr(first, "name", None)
                if not model_name:
                    attempted.add(name)
                    continue
            provider = self.providers[name]
            self._consume(name)
            try:
                response, metadata = provider.generate_response(model_name=model_name, messages=messages, **kwargs)
                if response:
                    provider.reset_error_count()
                    self.provider_health[name] = True
                    return response, metadata or {}, name
                raise RuntimeError("Provider returned an empty response")
            except Exception as exc:
                attempted.add(name)
                retry_signal = provider._handle_error(exc)
                self.provider_health[name] = bool(provider.is_healthy)
                logger.warning("AI provider %s failed (attempt %d/%d): %s", name, attempt + 1, max_retries, exc)
                if retry_signal == "rate_limit":
                    time.sleep(min(2 ** attempt, 8))
                elif attempt + 1 < max_retries:
                    time.sleep(min(2 ** attempt, 4))
        return None, {"error": "All configured AI providers failed or are unavailable", "attempted_providers": sorted(attempted)}, None

    def get_available_providers(self) -> Dict[str, bool]:
        return {name: self._available(name) for name in self.providers}

    def get_provider_models(self, provider_name: str) -> List[Any]:
        return list(self.model_pool.get(provider_name, []))
