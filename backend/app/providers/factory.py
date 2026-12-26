"""Environment-based provider setup. API keys are read only from environment variables."""
import os
from typing import List

from .base import AIProvider
from .openai.provider import OpenAIProvider
from .anthropic.provider import AnthropicProvider
from .deepseek.provider import DeepSeekProvider
from ..router.router import AIRouter


def build_providers_from_env() -> List[AIProvider]:
    providers: List[AIProvider] = []
    deepseek_key = os.getenv("DEEPSEEK_API_KEY")
    openai_key = os.getenv("OPENAI_API_KEY")
    anthropic_key = os.getenv("ANTHROPIC_API_KEY")
    groq_key = os.getenv("GROQ_API_KEY")

    if deepseek_key:
        providers.append(DeepSeekProvider(deepseek_key))
    if openai_key:
        providers.append(OpenAIProvider(openai_key))
    if anthropic_key:
        providers.append(AnthropicProvider(anthropic_key))
    if groq_key:
        providers.append(OpenAIProvider(
            groq_key,
            base_url="https://api.groq.com/openai/v1",
            name="groq",
        ))
    return providers


async def configure_ai_router(router: AIRouter) -> AIRouter:
    """Register configured providers; failed discovery leaves that provider unavailable."""
    for provider in build_providers_from_env():
        try:
            models = provider.get_models()
            if models:
                await router.register_provider(provider, models)
            else:
                provider.is_healthy = False
        except Exception:
            provider.is_healthy = False
    return router
