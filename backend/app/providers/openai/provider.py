"""STAR DEVELOPER AI - OpenAI Provider Integration"""

import requests
from ...providers.base import AIProvider


class OpenAIProvider(AIProvider):
    """OpenAI API Provider Integration."""
    
    def __init__(self, api_key: str):
        super().__init__(
            name="openai",
            api_key=api_key,
            base_url="https://api.openai.com/v1"
        )
        self.headers = {
            "Authorization": f"Bearer {self.api_key}",
            "Content-Type": "application/json",
        }
    
    def get_models(self) -> List[Dict[str, Any]]:
        """Fetch available models from OpenAI API."""
        self._rate_limit()
        try:
            response = requests.get(
                f"{self.base_url}/models",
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
                        "is_reasoning": "reasoning" in model["id"].lower(),
                        "is_code": "code" in model["id"].lower() or "edit" in model["id"].lower(),
                    }
                    models.append(model_info)
                return models
            else:
                raise Exception(f"OpenAI API error: {response.status_code}")
        except Exception as e:
            logger.error(f"Failed to fetch OpenAI models: {e}")
            raise
    
    def generate_response(
        self, 
        model_name: str, 
        messages: List[Dict[str, str]], 
        **kwargs
    ) -> Tuple[Optional[str], Optional[Dict]]:
        """Generate a response using OpenAI API."""
        self._rate_limit()
        
        payload = {
            "model": model_name,
            "messages": messages,
            "temperature": kwargs.get("temperature", 0.7),
            "max_tokens": kwargs.get("max_tokens", 4096),
        }
        
        # Add optional parameters
        if "stream" in kwargs:
            payload["stream"] = kwargs["stream"]
        if "stop" in kwargs:
            payload["stop"] = kwargs["stop"]
        if "top_p" in kwargs:
            payload["top_p"] = kwargs["top_p"]
        if "frequency_penalty" in kwargs:
            payload["frequency_penalty"] = kwargs["frequency_penalty"]
        if "presence_penalty" in kwargs:
            payload["presence_penalty"] = kwargs["presence_penalty"]
        
        try:
            response = requests.post(
                f"{self.base_url}/chat/completions",
                headers=self.headers,
                json=payload,
                timeout=60,
            )
            
            if response.status_code == 200:
                data = response.json()
                choices = data.get("choices", [])
                if choices and len(choices) > 0:
                    message = choices[0].get("message", {})
                    content = message.get("content", "")
                    role = message.get("role", "assistant")
                    
                    metadata = {
                        "model": model_name,
                        "usage": data.get("usage", {}),
                        "finish_reason": choices[0].get("finish_reason"),
                        "role": role,
                    }
                    
                    return content, metadata
                else:
                    return None, {"error": "No choices in response"}
            elif response.status_code == 429:
                # Rate limit error
                raise Exception(f"Rate limit exceeded: {response.text}")
            else:
                raise Exception(f"OpenAI API error: {response.status_code} - {response.text}")
                
        except Exception as e:
            logger.error(f"OpenAI generation error: {e}")
            raise
    
    def check_health(self) -> bool:
        """Check OpenAI API health."""
        try:
            models = self.get_models()
            self.is_healthy = True
            self.consecutive_errors = 0
            return True
        except Exception as e:
            logger.error(f"OpenAI health check failed: {e}")
            self.is_healthy = False
            self.consecutive_errors += 1
            return False