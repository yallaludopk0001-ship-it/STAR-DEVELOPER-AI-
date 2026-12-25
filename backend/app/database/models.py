"""STAR DEVELOPER AI - Database Models"""

from sqlalchemy import (
    Column, Integer, String, Boolean, Text, DateTime, Float, JSON, Index
)
from sqlalchemy.sql import func
from sqlalchemy.orm import declarative_base

Base = declarative_base()


# AI Provider Models
class AIProvider(Base):
    """Model for AI Provider configuration."""
    __tablename__ = "ai_providers"

    id = Column(Integer, primary_key=True, index=True)
    name = Column(String(100), nullable=False, unique=True)
    display_name = Column(String(100), nullable=False)
    base_url = Column(String(500), nullable=False)
    api_key_env = Column(String(100), nullable=False)
    is_active = Column(Boolean, default=True)
    is_rate_limited = Column(Boolean, default=True)
    rate_limit_per_minute = Column(Integer, default=1000)
    created_at = Column(DateTime(timezone=True), server_default=func.now())
    updated_at = Column(
        DateTime(timezone=True),
        server_default=func.now(),
        onupdate=func.now(),
    )

    __table_args__ = (
        Index("ix_ai_providers_name", "name"),
        Index("ix_ai_providers_active", "is_active"),
    )

    def to_dict(self):
        return {
            "id": self.id,
            "name": self.name,
            "display_name": self.display_name,
            "base_url": self.base_url,
            "is_active": self.is_active,
            "is_rate_limited": self.is_rate_limited,
            "rate_limit_per_minute": self.rate_limit_per_minute,
        }


# AI Model Models
class AIModel(Base):
    """Model for AI Model configuration."""
    __tablename__ = "ai_models"

    id = Column(Integer, primary_key=True, index=True)
    provider_id = Column(Integer, nullable=False)
    name = Column(String(200), nullable=False)
    display_name = Column(String(200), nullable=False)
    context_window = Column(Integer, nullable=True)
    max_tokens = Column(Integer, nullable=True)
    is_vision = Column(Boolean, default=False)
    is_reasoning = Column(Boolean, default=False)
    is_code = Column(Boolean, default=False)
    cost_per_token = Column(Float, nullable=True)
    is_active = Column(Boolean, default=True)
    created_at = Column(DateTime(timezone=True), server_default=func.now())

    # Relationship
    provider = None  # Will be set by relationship

    __table_args__ = (
        Index("ix_ai_models_provider", "provider_id"),
        Index("ix_ai_models_name", "name"),
        Index("ix_ai_models_active", "is_active"),
    )

    def to_dict(self):
        return {
            "id": self.id,
            "provider_id": self.provider_id,
            "name": self.name,
            "display_name": self.display_name,
            "context_window": self.context_window,
            "max_tokens": self.max_tokens,
            "is_vision": self.is_vision,
            "is_reasoning": self.is_reasoning,
            "is_code": self.is_code,
            "cost_per_token": self.cost_per_token,
            "is_active": self.is_active,
        }


# Project Models
class Project(Base):
    """Model for managed projects."""
    __tablename__ = "projects"

    id = Column(Integer, primary_key=True, index=True)
    name = Column(String(200), nullable=False)
    description = Column(Text, nullable=True)
    path = Column(String(500), nullable=True)
    status = Column(String(50), default="pending")  # pending, active, completed, archived
    created_at = Column(DateTime(timezone=True), server_default=func.now())
    updated_at = Column(
        DateTime(timezone=True),
        server_default=func.now(),
        onupdate=func.now(),
    )

    __table_args__ = (
        Index("ix_projects_name", "name"),
        Index("ix_projects_status", "status"),
    )

    def to_dict(self):
        return {
            "id": self.id,
            "name": self.name,
            "description": self.description,
            "path": self.path,
            "status": self.status,
            "created_at": self.created_at.isoformat() if self.created_at else None,
            "updated_at": self.updated_at.isoformat() if self.updated_at else None,
        }


# Usage/Tracking Models
class ModelUsage(Base):
    """Model for tracking AI model usage and costs."""
    __tablename__ = "model_usage"

    id = Column(Integer, primary_key=True, index=True)
    model_id = Column(Integer, nullable=False)
    provider_id = Column(Integer, nullable=False)
    user_id = Column(String(100), nullable=True)
    prompt_tokens = Column(Integer, default=0)
    completion_tokens = Column(Integer, default=0)
    total_tokens = Column(Integer, default=0)
    cost = Column(Float, default=0.0)
    request_type = Column(String(50), nullable=True)  # generate, edit, debug, test
    created_at = Column(DateTime(timezone=True), server_default=func.now())

    __table_args__ = (
        Index("ix_model_usage_model", "model_id"),
        Index("ix_model_usage_created", "created_at"),
    )

    def to_dict(self):
        return {
            "id": self.id,
            "model_id": self.model_id,
            "provider_id": self.provider_id,
            "user_id": self.user_id,
            "prompt_tokens": self.prompt_tokens,
            "completion_tokens": self.completion_tokens,
            "total_tokens": self.total_tokens,
            "cost": self.cost,
            "request_type": self.request_type,
            "created_at": self.created_at.isoformat() if self.created_at else None,
        }


# Audit Log Models
class AuditLog(Base):
    """Model for audit logging."""
    __tablename__ = "audit_log"

    id = Column(Integer, primary_key=True, index=True)
    action = Column(String(100), nullable=False)
    resource_type = Column(String(50), nullable=True)
    resource_id = Column(String(100), nullable=True)
    user_id = Column(String(100), nullable=True)
    details = Column(Text, nullable=True)
    ip_address = Column(String(45), nullable=True)
    created_at = Column(DateTime(timezone=True), server_default=func.now())

    __table_args__ = (
        Index("ix_audit_log_created", "created_at"),
        Index("ix_audit_log_action", "action"),
    )

    def to_dict(self):
        return {
            "id": self.id,
            "action": self.action,
            "resource_type": self.resource_type,
            "resource_id": self.resource_id,
            "user_id": self.user_id,
            "details": self.details,
            "ip_address": self.ip_address,
            "created_at": self.created_at.isoformat() if self.created_at else None,
        }