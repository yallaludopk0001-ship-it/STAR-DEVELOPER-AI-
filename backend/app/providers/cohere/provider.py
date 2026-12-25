"""STAR DEVELOPER AI - Cohere Provider Integration"""

import requests
from ...providers.base import AIProvider


class CohereProvider(AIProvider):
    """Cohere API Provider Integration."""
    
    def __init__(self, api_key: str):
        super().__init__(
            name="cohere",
            api_key=api_key,
            base_url="https://api.cohere.ai"
        )
        self.headers = {
            "Authorization": f"Bearer {self.api_key}",
            "Content-Type": "application/json",
        }
    
    def get_models(self) -> List[Dict[str, Any]]:
        """Fetch available models from Cohere API."""
        self._rate_limit()
        try:
            response = requests.get(
                f"{self.base_url}/v1/models",
                headers=self.headers,
                timeout=30,
            )
            
            if response.status_code == 200:
                models = []
                for model in response.json().get("models", []):
                    model_name = model.get("name", "")
                    model_info = {
                        "name": model_name,
                        "display_name": model_name,
                        "context_window": model.get("context_length"),
                        "max_tokens": model.get("max_tokens"),
                        "is_vision": "vision" in model_name.lower(),
                        "is_reasoning": "command" in model_name.lower() and "r" in model_name.lower()[-1:],
                        "is_code": "code" in model_name.lower(),
                    }
                    models.append(model_info)
                return models
            else:
                raise Exception(f"Cohere API error: {response.status_code}")
        except Exception as e:
            logger.error(f"Failed to fetch Cohere models: {e}")
            raise
    
    def generate_response(
        self, 
        model_name: str, 
        messages: List[Dict[str, str]], 
        **kwargs
    ) -> Tuple[Optional[str], Optional[Dict]]:
        """Generate a response using Cohere API."""
        self._rate_limit()
        
        # Cohere uses a different message format
        # Convert from OpenAI-style to Cohere-style
        system_message = ""
        cohere_messages = []
        
        for msg in messages:
            role = msg.get("role", "user")
            content = msg.get("content", "")
            
            if role == "system":
                system_message = content
            elif role == "user":
                cohere_messages.append({"role": "user", "message": content})
            elif role == "assistant":
                cohere_messages.append({"role": "assistant", "message": content})
        
        payload = {
            "model": model_name,
            "messages": cohere_messages,
            "temperature": kwargs.get("temperature", 0.7),
            "max_tokens": kwargs.get("max_tokens", 4096),
            "seed": kwargs.get("seed", 42),
        }
        
        # Add optional parameters
        if "stop_sequences" in kwargs:
            payload["stop_sequences"] = kwargs["stop_sequences"]
        if "early_stopping" in kwargs:
            payload["early_stopping"] = kwargs["early_stopping"]
        if "temperature" in kwargs:
            payload["temperature"] = kwargs["temperature"]
        
        try:
            response = requests.post(
                f"{self.base_url}/v1/chat",
                headers=self.headers,
                json=payload,
                timeout=60,
            )
            
            if response.status_code == 200:
                data = response.json()
                text = data.get("text", "")
                metadata = {
                    "model": model_name,
                    "usage": data.get("usage", {}),
                    "finish_reason": data.get("finish_reason"),
                }
                
                return text, metadata
            elif response.status_code == 429:
                raise Exception(f"Rate limit exceeded: {response.text}")
            else:
                raise Exception(f"Cohere API error: {response.status_code} - {response.text}")
                
        except Exception as e:
            logger.error(f"Cohere generation error: {e}")
            raise
    
    def check_health(self) -> bool:
        """Check Cohere API health."""
        try:
            models = self.get_models()
            self.is_healthy = True
            self.consecutive_errors = 0
            return True
        except Exception as e:
            logger.error(f"Cohere health check failed: {e}")
            self.is_healthy = False
            self.consecutive_errors += 1
            return False