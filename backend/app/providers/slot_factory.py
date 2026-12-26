"""Create one isolated provider instance for each configured model slot."""
import logging
import os

from .openai.provider import OpenAIProvider
from .anthropic.provider import AnthropicProvider
from ..ai_manager.model_slots import ModelSlotRegistry
from ..router.router import AIRouter

logger = logging.getLogger(__name__)


async def configure_model_slots(router: AIRouter, registry: ModelSlotRegistry) -> dict:
    """Register enabled slots whose credential environment variables are present."""
    result = {"registered": [], "skipped": []}
    for slot in registry.get_configured_slots():
        slot_id = slot["slot_id"]
        provider_name = slot["provider"]
        api_key = os.getenv(slot["api_key_env"])
        if not api_key:
            result["skipped"].append({"slot_id": slot_id, "reason": "API key environment variable is not set"})
            continue
        try:
            if slot["adapter"] == "openai_compatible":
                provider = OpenAIProvider(
                    api_key=api_key,
                    base_url=slot["base_url"],
                    name=provider_name,
                )
            elif slot["adapter"] == "anthropic":
                provider = AnthropicProvider(api_key=api_key, base_url=slot["base_url"])
                provider.name = provider_name
            else:
                result["skipped"].append({"slot_id": slot_id, "reason": "Unsupported provider adapter"})
                continue

            model = {
                "name": slot["model_id"],
                "display_name": slot["display_name"],
                "is_active": True,
                "is_code": False,
                "is_reasoning": False,
                "is_vision": any(term in slot["model_id"].lower() for term in ("vision", "4o", "4.1", "4.5", "claude-3", "claude-sonnet-4", "claude-opus-4")),
                "max_tokens": slot["max_tokens"],
            }
            await router.register_provider(provider, [model])
            result["registered"].append(slot_id)
        except Exception as exc:
            logger.exception("Unable to register model slot %s", slot_id)
            result["skipped"].append({"slot_id": slot_id, "reason": str(exc)[:200]})
    return result
