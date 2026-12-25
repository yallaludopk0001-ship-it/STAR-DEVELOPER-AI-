"""STAR DEVELOPER AI - Main Application Entry Point"""

import hmac
import os
import uvicorn
from fastapi import FastAPI, Header, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from .core.config import *
from .ai_manager.model_slots import ModelSlotUpdate, ModelSlotRegistry

app = FastAPI(
    title="STAR DEVELOPER AI",
    description="A complete AI-powered software development platform",
    version="0.1.0",
    docs_url="/api/docs",
    redoc_url="/api/redoc",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=CORS_ORIGINS,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.on_event("startup")
async def initialize_ai_providers():
    from .router.router import AIRouter
    from .providers.factory import configure_ai_router
    from .providers.slot_factory import configure_model_slots

    ai_router = AIRouter()
    await configure_ai_router(ai_router)
    registry = ModelSlotRegistry()
    slot_status = await configure_model_slots(ai_router, registry)
    app.state.ai_router = ai_router
    app.state.model_slot_registry = registry
    app.state.model_slot_status = slot_status


def require_model_admin(x_admin_token: str | None = Header(default=None)):
    """Protect provider configuration endpoints; never fall back to a public default."""
    expected = os.getenv("MODEL_SLOTS_ADMIN_TOKEN")
    if not expected:
        raise HTTPException(
            status_code=503,
            detail="Model-slot administration is disabled until MODEL_SLOTS_ADMIN_TOKEN is configured",
        )
    if not x_admin_token or not hmac.compare_digest(x_admin_token, expected):
        raise HTTPException(status_code=401, detail="Invalid administrator token")


@app.get("/api/v1/model-slots")
async def list_model_slots(x_admin_token: str | None = Header(default=None)):
    require_model_admin(x_admin_token)
    registry = getattr(app.state, "model_slot_registry", None)
    if registry is None:
        raise HTTPException(status_code=503, detail="Model-slot registry is not initialized")
    return {
        "total_slots": 50,
        "slots": registry.list_slots(),
        "runtime": getattr(app.state, "model_slot_status", {"registered": [], "skipped": []}),
    }


@app.patch("/api/v1/model-slots/{slot_id}")
async def update_model_slot(
    slot_id: str,
    payload: ModelSlotUpdate,
    x_admin_token: str | None = Header(default=None),
):
    require_model_admin(x_admin_token)
    registry = getattr(app.state, "model_slot_registry", None)
    if registry is None:
        raise HTTPException(status_code=503, detail="Model-slot registry is not initialized")
    try:
        updated = registry.update_slot(slot_id, payload.model_dump(exclude_unset=True))
        return {
            "slot": updated,
            "note": "Restart the backend to apply provider changes to the live router.",
        }
    except KeyError:
        raise HTTPException(status_code=404, detail="Unknown model slot")
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))


@app.get("/health")
async def health_check():
    return {"status": "healthy", "service": "STAR DEVELOPER AI", "version": "0.1.0"}


@app.get("/")
async def root():
    return {"message": "STAR DEVELOPER AI", "version": "0.1.0", "documentation": "/api/docs"}


if __name__ == "__main__":
    uvicorn.run("main:app", host=HOST, port=PORT, reload=DEBUG)
