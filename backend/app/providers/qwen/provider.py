"""STAR DEVELOPER AI - Qwen Provider Integration"""

import requests
from ...providers.base import AIProvider


class QwenProvider(AIProvider):
    """Qwen (Alibaba Cloud) API Provider Integration."""
    
    def __init__(self, api_key: str):
        super().__init__(
            name="qwen",
            api_key=api_key,
            base_url="https://dashscope.alibabacloud.com/compatible/v1"
        )
        self.headers = {
            "Authorization": f"Bearer {self.api_key}",
            "Content-Type": "application/json",
        }
    
    def get_models(self) -> List[Dict[str, Any]]:
        """Fetch available models from Qwen API."""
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
                    model_name = model.get("name", "")
                    model_info = {
                        "name": model_name,
                        "display_name": model_name,
                        "context_window": model.get("max_token_count"),
                        "max_tokens": model.get("max_token_count"),
                        "is_vision": "vision" in model_name.lower(),
                        "is_reasoning": "reasoning" in model_name.lower(),
                        "is_code": "code" in model_name.lower(),
                    }
                    models.append(model_info)
                return models
            else:
                raise Exception(f"Qwen API error: {response.status_code}")
        except Exception as e:
            logger.error(f"Failed to fetch Qwen models: {e}")
            raise
    
    def generate_response(
        self, 
        model_name: str, 
        messages: List[Dict[str, str]], 
        **kwargs
    ) -> Tuple[Optional[str], Optional[Dict]]:
        """Generate a response using Qwen API."""
        self._rate_limit()
        
        # Qwen uses a similar format to OpenAI
        payload = {
            "model": model_name,
            "messages": messages,
            "temperature": kwargs.get("temperature", 0.7),
            "max_tokens": kwargs.get("max_tokens", 4096),
        }
        
        # Add optional parameters
        if "stop" in kwargs:
            payload["stop"] = kwargs["stop"]
        if "top_p" in kwargs:
            payload["top_p"] = kwargs["top_p"]
        if "presence_penalty" in kwargs:
            payload["presence_penalty"] = kwargs["presence_penalty"]
        if "frequency_penalty" in kwargs:
            payload["frequency_penalty"] = kwargs["frequency_penalty"]
        
        try:
            url = f"{self.base_url}/chat/completions"
            response = requests.post(
                url,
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
                raise Exception(f"Rate limit exceeded: {response.text}")
            else:
                raise Exception(f"Qwen API error: {response.status_code} - {response.text}")
                
        except Exception as e:
            logger.error(f"Qwen generation error: {e}")
            raise
    
    def check_health(self) -> bool:
        """Check Qwen API health."""
        try:
            models = self.get_models()
            self.is_healthy = True
            self.consecutive_errors = 0
            return True
        except Exception as e:
            logger.error(f"Qwen health check failed: {e}")
            self.is_healthy = False
            self.consecutive_errors += 1
            return False