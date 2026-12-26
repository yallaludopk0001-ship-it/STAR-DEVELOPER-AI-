"""STAR DEVELOPER AI - AI Model Manager"""

import asyncio
import logging
from typing import Dict, List, Optional, Any
from datetime import datetime

from ..database.models import AIProvider, AIModel
from ..database.database import get_db
from ..router.router import AIRouter


logger = logging.getLogger(__name__)


class ModelManager:
    """Manages AI model discovery, registration, and health monitoring."""
    
    def __init__(self, router: AIRouter):
        self.router = router
        self.provider_models: Dict[str, List[Dict]] = {}
        self.model_health: Dict[str, Dict] = {}
        self.discovery_status: Dict[str, bool] = {}
    
    async def discover_provider_models(self, provider_name: str) -> List[Dict]:
        """Discover models for a specific provider."""
        if provider_name in self.provider_models:
            return self.provider_models[provider_name]
        
        # Get provider from router
        provider = self.router.providers.get(provider_name)
        if not provider:
            logger.error(f"Provider {provider_name} not registered")
            return []
        
        try:
            models = await asyncio.get_event_loop().run_in_executor(
                None, provider.get_models
            )
            
            # Store discovered models
            self.provider_models[provider_name] = models
            self.discovery_status[provider_name] = True
            
            # Initialize health status
            for model in models:
                model_key = model.get("name", "unknown")
                self.model_health[model_key] = {
                    "is_available": True,
                    "last_checked": datetime.utcnow().isoformat(),
                    "error_count": 0,
                    "success_count": 0,
                }
            
            logger.info(f"Discovered {len(models)} models from {provider_name}")
            return models
            
        except Exception as e:
            logger.error(f"Failed to discover models from {provider_name}: {e}")
            self.discovery_status[provider_name] = False
            return []
    
    async def discover_all_providers(self) -> Dict[str, List[Dict]]:
        """Discover models from all registered providers."""
        all_models = {}
        
        for provider_name in self.router.providers.keys():
            models = await self.discover_provider_models(provider_name)
            all_models[provider_name] = models
        
        return all_models
    
    def get_model(self, provider_name: str, model_name: str) -> Optional[Dict]:
        """Get a specific model by provider and name."""
        models = self.provider_models.get(provider_name, [])
        
        for model in models:
            if model.get("name") == model_name:
                return model
        
        return None
    
    def get_available_models(self, task_type: Optional[str] = None) -> List[Dict]:
        """Get all available models, optionally filtered by task type."""
        available = []
        
        for provider_name, models in self.provider_models.items():
            for model in models:
                if model.get("is_active", True):
                    # Filter by task type if specified
                    if task_type:
                        task_routing = {
                            "coding": model.get("is_code", False),
                            "reasoning": model.get("is_reasoning", False),
                            "debugging": model.get("is_code", False),
                            "research": not model.get("is_vision", True),
                            "creative": not model.get("is_code", False),
                        }
                        if not task_routing.get(task_type, False):
                            continue
                    
                    model_copy = dict(model)
                    model_copy["provider"] = provider_name
                    available.append(model_copy)
        
        return available
    
    def update_model_health(
        self,
        provider_name: str,
        model_name: str,
        success: bool,
        error: Optional[str] = None,
    ):
        """Update model health status after a request."""
        model_key = f"{provider_name}/{model_name}"
        
        if model_key not in self.model_health:
            self.model_health[model_key] = {
                "is_available": True,
                "last_checked": datetime.utcnow().isoformat(),
                "error_count": 0,
                "success_count": 0,
            }
        
        health = self.model_health[model_key]
        
        if success:
            health["success_count"] += 1
            health["is_available"] = True
        else:
            health["error_count"] += 1
            health["last_checked"] = datetime.utcnow().isoformat()
            
            # Mark as unavailable after too many errors
            if health["error_count"] >= 5:
                health["is_available"] = False
                logger.warning(
                    f"Model {model_key} marked unavailable "
                    f"after {health['error_count']} errors"
                )
    
    def get_health_status(self) -> Dict[str, Any]:
        """Get overall health status of all models."""
        return {
            "model_health": self.model_health,
            "discovery_status": self.discovery_status,
            "provider_count": len(self.provider_models),
            "total_models": sum(len(m) for m in self.provider_models.values()),
        }
    
    async def refresh_all_models(self):
        """Refresh model discovery for all providers."""
        self.provider_models = {}
        self.discovery_status = {}
        
        # Refresh each provider
        for provider_name in list(self.router.providers.keys()):
            await self.discover_provider_models(provider_name)
        
        logger.info("Refreshed model discovery for all providers")