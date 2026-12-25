"""STAR DEVELOPER AI - Database Connection and Session Management"""

import os
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker, Session
from sqlalchemy.pool import StaticPool
from .models import Base

# Get database URL from environment
DATABASE_URL = os.getenv(
    "POSTGRES_DSN",
    "postgresql://postgres:postgres@localhost:5432/star_developer_ai"
)

# Get environment
ENVIRONMENT = os.getenv("ENVIRONMENT", "development")

# Create engine
if ENVIRONMENT == "test":
    # For testing, use in-memory SQLite
    engine = create_engine(
        "sqlite:///:memory:",
        poolclass=StaticPool,
        echo=False,
    )
else:
    # For production/development, use PostgreSQL
    engine = create_engine(
        DATABASE_URL,
        pool_size=5,
        max_pool_size=10,
        pool_pre_ping=True,
        echo=False,
    )


# Create session factory
SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)


def get_db() -> Session:
    """Get database session dependency."""
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def init_db():
    """Initialize database tables."""
    Base.metadata.create_all(bind=engine)


def close_db():
    """Close database connections."""
    pass  # Handled by session management