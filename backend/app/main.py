"""STAR DEVELOPER AI - Main Application Entry Point"""

import hmac
import os
import uvicorn
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field
from starlette.concurrency import run_in_threadpool
from fastapi.middleware.cors import CORSMiddleware
from .core.config import *
from .ai_manager.model_slots import ModelSlotUpdate, ModelSlotRegistry

class ChatMessage(BaseModel):
    role: str = Field(pattern="^(system|user|assistant)$")
    content: str = Field(min_length=1, max_length=50000)

class ChatRequest(BaseModel):
    messages: list[ChatMessage] = Field(min_length=1, max_length=100)
    task_type: str = Field(default="coding", max_length=40)
    provider: str | None = Field(default=None, min_length=2, max_length=80)
    max_tokens: int = Field(default=2048, ge=1, le=16000)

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


@app.post("/api/v1/chat")
async def chat(payload: ChatRequest):
    """Send a conversation through the configured provider router."""
    ai_router = getattr(app.state, "ai_router", None)
    if ai_router is None:
        raise HTTPException(status_code=503, detail="AI router is not initialized")
    if not ai_router.providers:
        raise HTTPException(status_code=503, detail="No AI providers are configured on the server")
    if payload.provider and payload.provider not in ai_router.providers:
        raise HTTPException(status_code=404, detail="Requested provider is not configured")
    messages = [message.model_dump() for message in payload.messages]
    response, metadata, provider = await run_in_threadpool(
        ai_router.route_request, payload.task_type, messages,
        preferred_provider=payload.provider,
        max_retries=max(1, min(len(ai_router.providers), 3)),
        max_tokens=payload.max_tokens,
    )
    if not response:
        raise HTTPException(status_code=502, detail={"message": "All available AI providers failed", "provider_details": metadata or {}})
    return {"response": response, "provider": provider, "metadata": metadata or {}}

@app.get("/health")
async def health_check():
    return {"status": "healthy", "service": "STAR DEVELOPER AI", "version": "0.1.0"}


@app.get("/")
async def root():
    return {"message": "STAR DEVELOPER AI", "version": "0.1.0", "documentation": "/api/docs"}


if __name__ == "__main__":
    uvicorn.run("main:app", host=HOST, port=PORT, reload=DEBUG)
