"""DeepSeek provider using its OpenAI-compatible API."""
from ..openai.provider import OpenAIProvider


class DeepSeekProvider(OpenAIProvider):
    def __init__(self, api_key: str):
        super().__init__(api_key=api_key, base_url="https://api.deepseek.com", name="deepseek")
