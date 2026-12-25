"""STAR DEVELOPER AI - AI Provider Base Class"""

import os
import time
import json
import logging
from abc import ABC, abstractmethod
from typing import Optional, Dict, Any, List, Tuple
from datetime import datetime

logger = logging.getLogger(__name__)


class AIProvider(ABC):
    """Abstract base class for AI Provider integrations."""
    
    def __init__(self, name: str, api_key: str, base_url: str):
        self.name = name
        self.api_key = api_key
        self.base_url = base_url
        self.rate_limit_delay = 0.1  # Minimum delay between requests
        self.last_request_time = 0
        self.consecutive_errors = 0
        self.max_consecutive_errors = 5
        self.is_healthy = True
        
    @abstractmethod
    def get_models(self) -> List[Dict[str, Any]]:
        """Fetch available models from the provider."""
        pass
    
    @abstractmethod
    def generate_response(
        self, 
        model_name: str, 
        messages: List[Dict[str, str]], 
        **kwargs
    ) -> Tuple[Optional[str], Optional[Dict]]:
        """Generate a response from the AI model.
        
        Returns:
            Tuple of (response_text, metadata_dict)
        """
        pass
    
    def check_health(self) -> bool:
        """Check if the provider is healthy/available."""
        try:
            models = self.get_models()
            self.is_healthy = True
            self.consecutive_errors = 0
            return True
        except Exception as e:
            logger.error(f"Health check failed for {self.name}: {e}")
            self.is_healthy = False
            self.consecutive_errors += 1
            return False
    
    def _rate_limit(self):
        """Apply rate limiting between requests."""
        elapsed = time.time() - self.last_request_time
        if elapsed < self.rate_limit_delay:
            sleep_time = self.rate_limit_delay - elapsed
            time.sleep(sleep_time)
        self.last_request_time = time.time()
    
    def _handle_error(self, error: Exception) -> bool:
        """Handle API errors and return whether to retry."""
        self.consecutive_errors += 1
        
        if self.consecutive_errors >= self.max_consecutive_errors:
            logger.error(
                f"Provider {self.name} has exceeded max consecutive errors "
                f"({self.consecutive_errors}), marking as unhealthy"
            )
            self.is_healthy = False
            return False
        
        # Check if it's a rate limit error
        error_message = str(error).lower()
        if "rate limit" in error_message or "429" in error_message:
            logger.warning(f"Rate limit hit for {self.name}")
            return "rate_limit"  # Special signal for rate limiting
        
        return True  # Retryable error
    
    def reset_error_count(self):
        """Reset error count on successful request."""
        self.consecutive_errors = 0
        self.is_healthy = True