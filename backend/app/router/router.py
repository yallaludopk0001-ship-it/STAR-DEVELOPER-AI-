"""STAR DEVELOPER AI - Intelligent AI Model Router"""

import asyncio
import logging
from typing import Dict, List, Optional, Any, Tuple
from datetime import datetime, timedelta

from ...providers.base import AIProvider, AIModel
from ...database.models import AIProvider as DBProvider, AIModel as DBModel
from ...database.database import get_db

logger = logging.getLogger(__name__)


class AIRouter:
    """Intelligent AI Model Router with failover and routing capabilities."""
    
    def __init__(self):
        self.providers: Dict[str, AIProvider] = {}
        self.model_pool: Dict[str, List[AIModel]] = {}
        self.provider_health: Dict[str, bool] = {}
        self.rate_limits: Dict[str, Dict] = {}
        self.model_selection_history: List[Dict] = []
        
    async def register_provider(self, provider: AIProvider, model_list: List[AIModel]):
        """Register a provider with its models."""
        provider_name = provider.name
        self.providers[provider_name] = provider
        self.provider_health[provider_name] = provider.is_healthy
        
        # Group models by provider
        self.model_pool[provider_name] = model_list
        
        # Initialize rate limit tracking
        self.rate_limits[provider_name] = {
            "calls_this_minute": 0,
            "reset_time": datetime.utcnow() + timedelta(minutes=1),
            "configured_limit": getattr(provider, 'rate_limit_per_minute', 1000),
        }
        
        logger.info(f"Registered provider: {provider_name} with {len(model_list)} models")
    
    def can_provider_use(self, provider_name: str) -> bool:
        """Check if a provider is available and within rate limits."""
        if provider_name not in self.providers:
            return False
        
        provider = self.providers[provider_name]
        if not provider.is_healthy:
            return False
        
        # Check rate limits
        if provider_name in self.rate_limits:
            limit_data = self.rate_limits[provider_name]
            now = datetime.utcnow()
            
            # Reset if minute has passed
            if now >= limit_data["reset_time"]:
                limit_data["calls_this_minute"] = 0
                limit_data["reset_time"] = now + timedelta(minutes=1)
            
            if limit_data["calls_this_minute"] >= limit_data["configured_limit"]:
                return False
            
            limit_data["calls_this_minute"] += 1
        
        return True
    
    def select_model(
        self,
        task_type: str,
        preferred_provider: Optional[str] = None,
        budget_constraint: Optional[float] = None,
    ) -> Optional[Tuple[str, str]]:  # (provider_name, model_name)
        """Select the best model for a given task type."""
        
        # Task-based routing
        task_routing = {
            "coding": {
                "priority_keywords": ["code", "programming", "development", "debug"],
                "preferred_models": [],  # Will be filled dynamically
            },
            "reasoning": {
                "priority_keywords": ["reason", "analyze", "think", "problem"],
                "preferred_models": [],
            },
            "debugging": {
                "priority_keywords": ["bug", "error", "fix", "issue"],
                "preferred_models": [],
            },
            "research": {
                "priority_keywords": ["research", "study", "analyze", "compare"],
                "preferred_models": [],
            },
            "creative": {
                "priority_keywords": ["creative", "write", "story", "imagine"],
                "preferred_models": [],
            },
            "analysis": {
                "priority_keywords": ["analyze", "insight", "extract", "summarize"],
                "preferred_models": [],
            },
        }
        
        routing = task_routing.get(task_type, task_routing["coding"])
        
        # Score providers and models
        best_selection = None
        best_score = -1
        
        # Try preferred provider first if specified
        candidates = [preferred_provider] if preferred_provider else list(self.providers.keys())
        
        for provider_name in candidates:
            if not self.can_provider_use(provider_name):
                continue
            
            provider = self.providers[provider_name]
            models = self.model_pool.get(provider_name, [])
            
            for model in models:
                # Skip inactive models
                if not model.is_active:
                    continue
                
                # Calculate score based on task type
                score = 0
                
                # Check model capabilities
                if task_type == "coding" and model.is_code:
                    score += 30
                if task_type == "reasoning" and model.is_reasoning:
                    score += 30
                if task_type == "debugging" and model.is_code:
                    score += 25
                if task_type == "research" and not model.is_vision:
                    score += 20
                if task_type == "creative" and not model.is_code:
                    score += 20
                
                # Check keywords
                keywords = routing["priority_keywords"]
                model_name_lower = model.name.lower()
                display_name_lower = model.display_name.lower()
                
                for keyword in keywords:
                    if keyword.lower() in model_name_lower or keyword.lower() in display_name_lower:
                        score += 10
                
                # Budget constraint
                if budget_constraint and model.cost_per_token:
                    # Simple cost optimization - prefer lower cost
                    if model.cost_per_token < budget_constraint:
                        score += 5
                
                # Prefer models from healthy providers
                if self.provider_health.get(provider_name, False):
                    score += 5
                
                if score > best_score:
                    best_score = score
                    best_selection = (provider_name, model.name)
        
        if best_selection:
            self.model_selection_history.append({
                "task_type": task_type,
                "provider": best_selection[0],
                "model": best_selection[1],
                "score": best_score,
                "timestamp": datetime.utcnow().isoformat(),
            })
        
        return best_selection
    
    async def route_request(
        self,
        task_type: str,
        messages: List[Dict[str, str]],
        preferred_provider: Optional[str] = None,
        budget_constraint: Optional[float] = None,
        max_retries: int = 3,
    ) -> Tuple[Optional[str], Optional[Dict], Optional[str]]:
        """Route a request to the best available provider/model.
        
        Returns:
            Tuple of (response_text, metadata, actual_provider_used)
        """
        # Select model
        selection = self.select_model(
            task_type,
            preferred_provider=preferred_provider,
            budget_constraint=budget_constraint,
        )
        
        if not selection:
            return None, None, None
        
        provider_name, model_name = selection
        
        # Try the selected provider with retry logic
        provider = self.providers.get(provider_name)
        if not provider:
            return None, None, None
        
        for attempt in range(max_retries):
            if not self.can_provider_use(provider_name):
                # Try failover
                selection = self.select_model(
                    task_type,
                    preferred_provider=None,
                    budget_constraint=budget_constraint,
                )
                if selection:
                    provider_name, model_name = selection
                    provider = self.providers.get(provider_name)
                else:
                    return None, None, None
            
            try:
                response, metadata = provider.generate_response(
                    model_name=model_name,
                    messages=messages,
                )
                
                if response:
                    return response, metadata, provider_name
                else:
                    # Check if it was a rate limit error
                    raise Exception("No response generated")
                    
            except Exception as e:
                error_type = provider._handle_error(e)
                
                if error_type == "rate_limit":
                    # Wait and retry with failover
                    import asyncio
                    wait_time = 2 ** attempt  # Exponential backoff
                    logger.warning(
                        f"Rate limit on {provider_name}, waiting {wait_time}s "
                        f"before failover (attempt {attempt + 1})"
                    )
                    await asyncio.sleep(wait_time)
                    
                    # Try failover
                    selection = self.select_model(
                        task_type,
                        preferred_provider=None,
                        budget_constraint=budget_constraint,
                    )
                    if selection:
                        provider_name, model_name = selection
                        provider = self.providers.get(provider_name)
                    continue
                
                elif attempt < max_retries - 1:
                    # Wait before retry with backoff
                    wait_time = 2 ** attempt
                    logger.warning(
                        f"Error on {provider_name}, retrying in {wait_time}s "
                        f"(attempt {attempt + 1}/{max_retries})"
                    )
                    await asyncio.sleep(wait_time)
                    continue
                else:
                    # Max retries exceeded, try failover
                    logger.error(
                        f"Max retries exceeded for {provider_name}: {e}"
                    )
                    selection = self.select_model(
                        task_type,
                        preferred_provider=None,
                        budget_constraint=budget_constraint,
                    )
                    if selection:
                        provider_name, model_name = selection
                        provider = self.providers.get(provider_name)
                    continue
        
        return None, None, None
    
    def get_available_providers(self) -> Dict[str, bool]:
        """Get status of all registered providers."""
        return self.provider_health.copy()
    
    def get_provider_models(self, provider_name: str) -> Optional[List[Dict]]:
        """Get models for a specific provider."""
        if provider_name in self.model_pool:
            return [model.to_dict() for model in self.model_pool[provider_name]]
        return None