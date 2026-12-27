"""STAR DEVELOPER AI - Main Application Entry Point."""

import os

import uvicorn
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from core.config import CORS_ORIGINS, DEBUG, HOST, PORT
from security.validator import SecurityHeaders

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
    allow_methods=["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"],
    allow_headers=["Authorization", "Content-Type"],
)


@app.middleware("http")
async def add_security_headers(request, call_next):
    response = await call_next(request)
    for name, value in SecurityHeaders.HEADERS.items():
        response.headers.setdefault(name, value)

    # Set HSTS only when the deployment explicitly guarantees HTTPS.
    if os.getenv("STAR_FORCE_HTTPS", "false").lower() == "true":
        response.headers.setdefault(
            "Strict-Transport-Security",
            "max-age=31536000; includeSubDomains",
        )
    return response


@app.get("/health")
async def health_check():
    return {
        "status": "healthy",
        "service": "STAR DEVELOPER AI",
        "version": "0.1.0",
    }


@app.get("/")
async def root():
    return {
        "message": "STAR DEVELOPER AI",
        "version": "0.1.0",
        "documentation": "/api/docs",
    }


if __name__ == "__main__":
    uvicorn.run("main:app", host=HOST, port=PORT, reload=DEBUG)
