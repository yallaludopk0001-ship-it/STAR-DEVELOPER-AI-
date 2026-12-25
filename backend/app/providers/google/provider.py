"""STAR DEVELOPER AI - Google AI Provider Integration"""

import requests
from ...providers.base import AIProvider


class GoogleAIProvider(AIProvider):
    """Google Gemini API Provider Integration."""
    
    def __init__(self, api_key: str):
        super().__init__(
            name="google",
            api_key=api_key,
            base_url="https://generativelanguage.googleapis.com/v1beta"
        )
        self.headers = {
            "Content-Type": "application/json",
        }
    
    def get_models(self) -> List[Dict[str, Any]]:
        """Fetch available models from Google AI API."""
        self._rate_limit()
        try:
            url = f"{self.base_url}/models?key={self.api_key}"
            response = requests.get(url, timeout=30)
            
            if response.status_code == 200:
                models = []
                for model in response.json().get("models", []):
                    model_name = model.get("name", "")
                    # Extract the model identifier
                    identifier = model_name.split("/")[-1] if "/" in model_name else model_name
                    
                    model_info = {
                        "name": identifier,
                        "display_name": identifier,
                        "context_window": getattr(model, "context_window", None),
                        "max_tokens": getattr(model, "max_tokens", None),
                        "is_vision": "vision" in identifier.lower(),
                        "is_reasoning": "pro" in identifier.lower() or "flash" in identifier.lower(),
                        "is_code": "code" in identifier.lower() or "coder" in identifier.lower(),
                    }
                    models.append(model_info)
                return models
            else:
                raise Exception(f"Google AI API error: {response.status_code} - {response.text}")
        except Exception as e:
            logger.error(f"Failed to fetch Google AI models: {e}")
            raise
    
    def generate_response(
        self, 
        model_name: str, 
        messages: List[Dict[str, str]], 
        **kwargs
    ) -> Tuple[Optional[str], Optional[Dict]]:
        """Generate a response using Google AI API."""
        self._rate_limit()
        
        # Google Gemini uses a different format
        # Convert from OpenAI-style to Google-style
        contents = []
        for msg in messages:
            role = msg.get("role", "user")
            content = msg.get("content", "")
            
            # Map roles
            if role == "system":
                # Google handles system prompts differently
                pass
            elif role == "user":
                contents.append({"role": "user", "parts": [content]})
            elif role == "assistant":
                contents.append({"role": "model", "parts": [content]})
        
        # Add the last user message as the main prompt
        if contents:
            # Google expects the last user message to be the main one
            pass
        
        payload = {
            "model": model_name,
            "contents": contents,
            "temperature": kwargs.get("temperature", 0.7),
            "max_output_tokens": kwargs.get("max_tokens", 4096),
        }
        
        # Add optional parameters
        if "top_p" in kwargs:
            payload["top_p"] = kwargs["top_p"]
        if "top_k" in kwargs:
            payload["top_k"] = kwargs["top_k"]
        if "stop" in kwargs:
            payload["stop"] = kwargs["stop"]
        
        try:
            url = f"{self.base_url}/chat:generate?key={self.api_key}"
            response = requests.post(
                url,
                headers=self.headers,
                json=payload,
                timeout=60,
            )
            
            if response.status_code == 200:
                data = response.json()
                # Extract text from Google's response format
                candidates = data.get("candidates", [])
                if candidates and len(candidates) > 0:
                    content = candidates[0].get("content", {})
                    text = content.get("parts", [{}])[0].get("text", "")
                    metadata = {
                        "model": model_name,
                        "usage": data.get("usage", {}),
                        "finish_reason": candidates[0].get("finishReason"),
                    }
                    return text, metadata
                else:
                    return None, {"error": "No candidates in response"}
            elif response.status_code == 429:
                raise Exception(f"Rate limit exceeded: {response.text}")
            else:
                raise Exception(f"Google AI API error: {response.status_code} - {response.text}")
                
        except Exception as e:
            logger.error(f"Google AI generation error: {e}")
            raise
    
    def check_health(self) -> bool:
        """Check Google AI API health."""
        try:
            models = self.get_models()
            self.is_healthy = True
            self.consecutive_errors = 0
            return True
        except Exception as e:
            logger.error(f"Google AI health check failed: {e}")
            self.is_healthy = False
            self.consecutive_errors += 1
            return False