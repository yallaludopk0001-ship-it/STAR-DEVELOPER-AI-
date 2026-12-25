"""STAR DEVELOPER AI - Billing and Usage Tracker"""

import json
import os
from datetime import datetime, timedelta
from typing import Dict, List, Optional, Any
from pathlib import Path

logger = logging.getLogger(__name__)


class UsageTracker:
    """Tracks AI model usage and billing."""

    def __init__(self, storage_path: str = None):
        self.storage_path = Path(storage_path) if storage_path else Path(
            "usage_data.json"
        )
        self.usage_data: Dict = self._load_data()
        
    def _load_data(self) -> Dict:
        """Load usage data from storage."""
        try:
            if self.storage_path.exists():
                with open(self.storage_path, "r", encoding="utf-8") as f:
                    return json.load(f)
            return {
                "providers": {},
                "total_cost": 0.0,
                "total_tokens": 0,
                "daily_usage": {},
            }
        except Exception as e:
            logger.error(f"Failed to load usage data: {e}")
            return {
                "providers": {},
                "total_cost": 0.0,
                "total_tokens": 0,
                "daily_usage": {},
            }
    
    def _save_data(self):
        """Save usage data to storage."""
        try:
            with open(self.storage_path, "w", encoding="utf-8") as f:
                json.dump(self.usage_data, f, indent=2)
        except Exception as e:
            logger.error(f"Failed to save usage data: {e}")
    
    def record_usage(
        self,
        provider: str,
        model: str,
        user_id: str,
        prompt_tokens: int,
        completion_tokens: int,
        cost: float,
        request_type: str = "generate",
    ):
        """Record AI model usage for billing."""
        try:
            # Initialize provider data if needed
            if provider not in self.usage_data["providers"]:
                self.usage_data["providers"][provider] = {
                    "models": {},
                    "total_cost": 0.0,
                    "total_tokens": 0,
                }
            
            # Initialize model data if needed
            if model not in self.usage_data["providers"][provider]["models"]:
                self.usage_data["providers"][provider]["models"][model] = {
                    "total_tokens": 0,
                    "total_cost": 0.0,
                    "requests": 0,
                }
            
            # Update model usage
            model_data = self.usage_data["providers"][provider]["models"][model]
            model_data["total_tokens"] += prompt_tokens + completion_tokens
            model_data["total_cost"] += cost
            model_data["requests"] += 1
            
            # Update provider usage
            provider_data = self.usage_data["providers"][provider]
            provider_data["total_tokens"] += prompt_tokens + completion_tokens
            provider_data["total_cost"] += cost
            
            # Update daily usage
            today = datetime.utcnow().strftime("%Y-%m-%d")
            if today not in self.usage_data["daily_usage"]:
                self.usage_data["daily_usage"][today] = {
                    "tokens": 0,
                    "cost": 0.0,
                    "providers": {},
                }
            
            if provider not in self.usage_data["daily_usage"][today]["providers"]:
                self.usage_data["daily_usage"][today]["providers"][provider] = {
                    "tokens": 0,
                    "cost": 0.0,
                }
            
            self.usage_data["daily_usage"][today]["tokens"] += prompt_tokens + completion_tokens
            self.usage_data["daily_usage"][today]["cost"] += cost
            self.usage_data["daily_usage"][today]["providers"][provider]["tokens"] += prompt_tokens + completion_tokens
            self.usage_data["daily_usage"][today]["providers"][provider]["cost"] += cost
            
            # Update total
            self.usage_data["total_tokens"] += prompt_tokens + completion_tokens
            self.usage_data["total_cost"] += cost
            
            # Save to disk
            self._save_data()
            
            logger.debug(
                f"Recorded usage: {provider}/{model}, "
                f"{prompt_tokens + completion_tokens} tokens, ${cost:.4f}"
            )
            
        except Exception as e:
            logger.error(f"Failed to record usage: {e}")
    
    def get_usage_summary(
        self,
        provider: str = None,
        model: str = None,
        days: int = 30,
    ) -> Dict[str, Any]:
        """Get usage summary."""
        try:
            # Calculate date range
            end_date = datetime.utcnow().strftime("%Y-%m-%d")
            start_date = (
                datetime.utcnow() - timedelta(days=days)
            ).strftime("%Y-%m-%d")
            
            # Filter daily usage by date range
            daily_filtered = {}
            for date, data in self.usage_data.get("daily_usage", {}).items():
                if start_date <= date <= end_date:
                    daily_filtered[date] = data
            
            # Build summary
            summary = {
                "total_cost": self.usage_data.get("total_cost", 0.0),
                "total_tokens": self.usage_data.get("total_tokens", 0),
                "period_days": days,
                "daily_usage": daily_filtered,
                "by_provider": {},
            }
            
            # Group by provider
            for prov, prov_data in self.usage_data.get("providers", {}).items():
                if provider and prov != provider:
                    continue
                
                summary["by_provider"][prov] = {
                    "total_cost": prov_data.get("total_cost", 0.0),
                    "total_tokens": prov_data.get("total_tokens", 0),
                    "models": list(prov_data.get("models", {}).keys()),
                }
                
                # Group by model if specified
                if model:
                    if model in prov_data.get("models", {}):
                        model_data = prov_data["models"][model]
                        summary["by_provider"][prov]["model_details"] = {
                            "model": model,
                            "total_cost": model_data.get("total_cost", 0.0),
                            "total_tokens": model_data.get("total_tokens", 0),
                            "requests": model_data.get("requests", 0),
                        }
            
            return summary
            
        except Exception as e:
            logger.error(f"Failed to get usage summary: {e}")
            return {
                "total_cost": 0.0,
                "total_tokens": 0,
                "period_days": days,
                "daily_usage": {},
                "by_provider": {},
                "error": str(e),
            }
    
    def reset_usage(self, provider: str = None, model: str = None):
        """Reset usage data."""
        try:
            if provider and model:
                # Reset specific model
                if provider in self.usage_data.get("providers", {}):
                    if model in self.usage_data["providers"][provider].get("models", {}):
                        # Clear model data but keep totals structure
                        self.usage_data["providers"][provider]["models"][model] = {
                            "total_tokens": 0,
                            "total_cost": 0.0,
                            "requests": 0,
                        }
                        self._save_data()
                        
            elif provider:
                # Reset entire provider
                if provider in self.usage_data.get("providers", {}):
                    self.usage_data["providers"][provider] = {
                        "models": {},
                        "total_cost": 0.0,
                        "total_tokens": 0,
                    }
                    self._save_data()
                    
            else:
                # Reset all
                self.usage_data = {
                    "providers": {},
                    "total_cost": 0.0,
                    "total_tokens": 0,
                    "daily_usage": {},
                }
                self._save_data()
            
            logger.info(f"Reset usage data for {provider or 'all providers'}")
            
        except Exception as e:
            logger.error(f"Failed to reset usage: {e}")


class BillingManager:
    """Manages billing and payments for AI provider usage."""

    def __init__(self, tracker: UsageTracker):
        self.tracker = tracker
        self.rates: Dict[str, Dict] = {}  # Provider/model -> cost per token
        self.minimum_balance = 0.0  # Minimum balance to maintain
    
    def set_rate(self, provider: str, model: str, cost_per_1k_tokens: float):
        """Set the rate for a specific model."""
        if provider not in self.rates:
            self.rates[provider] = {}
        self.rates[provider][model] = cost_per_1k_tokens
        
        # Also update the tracker's internal rate tracking
        if provider not in self.tracker.usage_data.get("rates", {}):
            self.tracker.usage_data.setdefault("rates", {})[provider] = {}
        self.tracker.usage_data["rates"][provider][model] = cost_per_1k_tokens
        
        logger.info(f"Set rate for {provider}/{model}: ${cost_per_1k_tokens}/1k tokens")
    
    def calculate_cost(
        self,
        provider: str,
        model: str,
        prompt_tokens: int,
        completion_tokens: int,
    ) -> float:
        """Calculate the cost for a request."""
        cost_per_1k = self.rates.get(provider, {}).get(model, 0.0)
        total_tokens = prompt_tokens + completion_tokens
        
        # Cost = (tokens / 1000) * cost_per_1k
        cost = (total_tokens / 1000) * cost_per_1k
        return round(cost, 6)
    
    def get_provider_cost(
        self,
        provider: str,
    ) -> Optional[float]:
        """Get total cost for a provider."""
        if provider in self.tracker.usage_data.get("providers", {}):
            return self.tracker.usage_data["providers"][provider].get("total_cost")
        return None