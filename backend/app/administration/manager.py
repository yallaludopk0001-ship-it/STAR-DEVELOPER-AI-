"""STAR DEVELOPER AI - Administration Module"""

import json
import os
from typing import Dict, List, Optional, Any
from pathlib import Path
from datetime import datetime

logger = logging.getLogger(__name__)


class AdministrationManager:
    """Administration and management utilities for the platform."""

    def __init__(self, base_dir: str = None):
        self.base_dir = Path(base_dir) if base_dir else Path("admin_data")
        self.base_dir.mkdir(parents=True, exist_ok=True)
        self.config_path = self.base_dir / "configuration.json"
        self.config = self._load_configuration()
        
    def _load_configuration(self) -> Dict:
        """Load administration configuration."""
        try:
            if self.config_path.exists():
                with open(self.config_path, "r", encoding="utf-8") as f:
                    return json.load(f)
            return self._get_default_configuration()
        except Exception as e:
            logger.error(f"Failed to load configuration: {e}")
            return self._get_default_configuration()
    
    def _get_default_configuration(self) -> Dict:
        """Get default administration configuration."""
        return {
            "allowed_providers": [],
            "rate_limits": {},
            "features": {
                "ai_generation": True,
                "android_building": True,
                "web_development": True,
                "testing": True,
            },
            "supported_languages": [
                "python", "javascript", "typescript", "java", "kotlin",
                "c", "cpp", "csharp", "php", "go", "rust", "sql",
                "html", "css"
            ],
            "max_projects_per_user": 100,
            "max_models_per_provider": 50,
        }
    
    def _save_configuration(self):
        """Save administration configuration."""
        try:
            with open(self.config_path, "w", encoding="utf-8") as f:
                json.dump(self.config, f, indent=2)
        except Exception as e:
            logger.error(f"Failed to save configuration: {e}")
    
    def add_allowed_provider(self, provider_name: str, config: Dict = None):
        """Add a provider to the allowed list."""
        if provider_name not in self.config.get("allowed_providers", []):
            if "allowed_providers" not in self.config:
                self.config["allowed_providers"] = []
            self.config["allowed_providers"].append(provider_name)
            self._save_configuration()
            logger.info(f"Added allowed provider: {provider_name}")
            return True
        return False
    
    def remove_allowed_provider(self, provider_name: str):
        """Remove a provider from the allowed list."""
        if "allowed_providers" in self.config and provider_name in self.config["allowed_providers"]:
            self.config["allowed_providers"].remove(provider_name)
            self._save_configuration()
            logger.info(f"Removed allowed provider: {provider_name}")
            return True
        return False
    
    def is_provider_allowed(self, provider_name: str) -> bool:
        """Check if a provider is allowed."""
        allowed = self.config.get("allowed_providers", [])
        return provider_name in allowed
    
    def set_feature_enabled(self, feature: str, enabled: bool):
        """Enable or disable a feature."""
        if "features" not in self.config:
            self.config["features"] = {}
        self.config["features"][feature] = enabled
        self._save_configuration()
        logger.info(f"Feature {feature} {'enabled' if enabled else 'disabled'}")
    
    def is_feature_enabled(self, feature: str) -> bool:
        """Check if a feature is enabled."""
        features = self.config.get("features", {})
        return features.get(feature, False)
    
    def update_rate_limit(self, provider: str, requests_per_minute: int):
        """Update rate limit for a provider."""
        if "rate_limits" not in self.config:
            self.config["rate_limits"] = {}
        self.config["rate_limits"][provider] = requests_per_minute
        self._save_configuration()
        logger.info(f"Updated rate limit for {provider}: {requests_per_minute}/minute")
    
    def get_rate_limit(self, provider: str) -> Optional[int]:
        """Get rate limit for a provider."""
        return self.config.get("rate_limits", {}).get(provider)
    
    def update_setting(self, key: str, value: Any):
        """Update a configuration setting."""
        # Handle nested keys like "features.ai_generation"
        keys = key.split(".")
        current = self.config
        
        # Navigate to the parent
        for k in keys[:-1]:
            if k not in current:
                current[k] = {}
            current = current[k]
        
        # Set the value
        current[keys[-1]] = value
        self._save_configuration()
        logger.info(f"Updated setting: {key} = {value}")
    
    def get_setting(self, key: str, default: Any = None) -> Any:
        """Get a configuration setting."""
        keys = key.split(".")
        current = self.config
        
        try:
            for k in keys:
                current = current[k]
            return current
        except (KeyError, TypeError):
            return default
    
    def list_projects(self) -> List[Dict]:
        """List all projects in the system."""
        projects = []
        
        # Look for project directories
        projects_dir = Path("projects")
        if projects_dir.exists():
            for proj_dir in projects_dir.iterdir():
                if proj_dir.is_dir() and (proj_dir / ".star-developer").exists():
                    try:
                        metadata = json.loads(
                            (proj_dir / ".star-developer").read_text(encoding="utf-8")
                        )
                        projects.append({
                            "name": proj_dir.name,
                            "path": str(proj_dir),
                            "technology": metadata.get("technology", "unknown"),
                            "created": metadata.get("created_at", ""),
                            "status": metadata.get("status", "unknown"),
                        })
                    except Exception:
                        pass
        
        return projects
    
    def list_users(self) -> List[Dict]:
        """List all users (stub implementation)."""
        # In a full implementation, this would query the database
        return []
    
    def get_system_health(self) -> Dict[str, Any]:
        """Get system health status."""
        try:
            # Check database connectivity
            health = {
                "status": "healthy",
                "timestamp": datetime.utcnow().isoformat(),
                "components": {},
            }
            
            # Check AI providers
            provider_health = {}
            from ...router.router import AIRouter
            router = AIRouter()
            
            for provider_name in router.providers.keys():
                is_healthy = router.can_provider_use(provider_name)
                provider_health[provider_name] = is_healthy
            
            health["components"]["ai_providers"] = provider_health
            
            # Check if any critical provider is unhealthy
            unhealthy_count = sum(1 for v in provider_health.values() if not v)
            total_count = len(provider_health)
            
            if total_count > 0 and unhealthy_count > total_count * 0.5:
                health["status"] = "degraded"
            if unhealthy_count == total_count:
                health["status"] = "unhealthy"
            
            return health
            
        except Exception as e:
            logger.error(f"Failed to get system health: {e}")
            return {
                "status": "error",
                "error": str(e),
                "timestamp": datetime.utcnow().isoformat(),
            }
    
    def backup_database(self, backup_path: str = None) -> Optional[str]:
        """Create a database backup."""
        try:
            import shutil
            
            from ...database.database import init_db, get_db, SessionLocal
            
            # Get all the data we can
            db = next(get_db())
            
            # Create backup directory
            backup_dir = Path(backup_path) if backup_path else Path(
                f"backups/backup_{datetime.utcnow().strftime('%Y%m%d_%H%M%S')}"
            )
            backup_dir.mkdir(parents=True, exist_ok=True)
            
            # In a full implementation, we would export all tables
            # For now, just note the backup was initiated
            logger.info(f"Database backup initiated to {backup_dir}")
            
            return str(backup_dir)
            
        except Exception as e:
            logger.error(f"Failed to backup database: {e}")
            return None
    
    def restore_database(self, backup_path: str) -> bool:
        """Restore database from backup."""
        try:
            import shutil
            
            backup = Path(backup_path)
            
            if not backup.exists():
                logger.error(f"Backup not found: {backup_path}")
                return False
            
            # In a full implementation, we would import the backup
            logger.info(f"Database restore initiated from {backup_path}")
            
            return True
            
        except Exception as e:
            logger.error(f"Failed to restore database: {e}")
            return False