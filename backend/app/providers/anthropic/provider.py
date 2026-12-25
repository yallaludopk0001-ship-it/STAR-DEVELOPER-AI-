"""STAR DEVELOPER AI - Anthropic Provider Integration"""

import requests
from ...providers.base import AIProvider


class AnthropicProvider(AIProvider):
    """Anthropic API Provider Integration."""
    
    def __init__(self, api_key: str):
        super().__init__(
            name="anthropic",
            api_key=api_key,
            base_url="https://api.anthropic.com"
        )
        self.headers = {
            "x-api-key": self.api_key,
            "Content-Type": "application/json",
            "Anthropic-Version": "2023-06-01",
        }
    
    def get_models(self) -> List[Dict[str, Any]]:
        """Fetch available models from Anthropic API."""
        self._rate_limit()
        try:
            response = requests.get(
                f"{self.base_url}/v1/models",
                headers=self.headers,
                timeout=30,
            )
            if response.status_code == 200:
                models = []
                for model in response.json().get("data", []):
                    model_info = {
                        "name": model["id"],
                        "display_name": model["id"],
                        "context_window": getattr(model, "context_window", None),
                        "max_tokens": getattr(model, "max_tokens", None),
                        "is_vision": "vision" in model["id"].lower(),
                        "is_reasoning": "claude" in model["id"].lower(),
                        "is_code": "code" in model["id"].lower(),
                    }
                    models.append(model_info)
                return models
            else:
                raise Exception(f"Anthropic API error: {response.status_code}")
        except Exception as e:
            logger.error(f"Failed to fetch Anthropic models: {e}")
            raise
    
    def generate_response(
        self, 
        model_name: str, 
        messages: List[Dict[str, str]], 
        **kwargs
    ) -> Tuple[Optional[str], Optional[Dict]]:
        """Generate a response using Anthropic API."""
        self._rate_limit()
        
        # Anthropic uses a different message format
        # Convert from OpenAI-style to Anthropic-style
        system_message = ""
        anthropic_messages = []
        
        for msg in messages:
            role = msg.get("role", "user")
            content = msg.get("content", "")
            
            if role == "system":
                system_message = content
            elif role == "user":
                anthropic_messages.append({"role": "user", "content": content})
            elif role == "assistant":
                anthropic_messages.append({"role": "assistant", "content": content})
        
        payload = {
            "model": model_name,
            "messages": anthropic_messages,
            "system": system_message,
            "temperature": kwargs.get("temperature", 0.7),
            "max_tokens": kwargs.get("max_tokens", 4096),
        }
        
        # Add optional parameters
        if "stop" in kwargs:
            payload["stop"] = kwargs["stop"]
        if "top_p" in kwargs:
            payload["top_p"] = kwargs["top_p"]
        if "top_k" in kwargs:
            payload["top_k"] = kwargs["top_k"]
        if "stop_sequences" in kwargs:
            payload["stop_sequences"] = kwargs["stop_sequences"]
        
        try:
            response = requests.post(
                f"{self.base_url}/v1/messages",
                headers=self.headers,
                json=payload,
                timeout=60,
            )
            
            if response.status_code == 200:
                data = response.json()
                content = data.get("content", [])
                
                if content and len(content) > 0:
                    text = content[0].get("text", "")
                    metadata = {
                        "model": model_name,
                        "usage": data.get("usage", {}),
                        "model_id": data.get("model"),
                    }
                    
                    return text, metadata
                else:
                    return None, {"error": "No content in response"}
            elif response.status_code == 429:
                raise Exception(f"Rate limit exceeded: {response.text}")
            else:
                raise Exception(f"Anthropic API error: {response.status_code} - {response.text}")
                
        except Exception as e:
            logger.error(f"Anthropic generation error: {e}")
            raise
    
    def check_health(self) -> bool:
        """Check Anthropic API health."""
        try:
            models = self.get_models()
            self.is_healthy = True
            self.consecutive_errors = 0
            return True
        except Exception as e:
            logger.error(f"Anthropic health check failed: {e}")
            self.is_healthy = False
            self.consecutive_errors += 1
            return False