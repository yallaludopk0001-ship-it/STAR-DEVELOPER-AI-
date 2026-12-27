"""STAR DEVELOPER AI - Main Application Entry Point"""

import uvicorn
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from core.config import *
from star_connect.router import router as star_connect_router

# Create FastAPI application
app = FastAPI(
    title="STAR DEVELOPER AI",
    description="A complete AI-powered software development platform",
    version="0.1.0",
    docs_url="/api/docs",
    redoc_url="/api/redoc",
)

# Add CORS middleware
app.add_middleware(
    CORSMiddleware,
    allow_origins=CORS_ORIGINS,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Integrated STAR CONNECT module
app.include_router(star_connect_router)

# Health check endpoint
@app.get("/health")
async def health_check():
    return {
        "status": "healthy",
        "service": "STAR DEVELOPER AI",
        "version": "0.1.0",
    }

# Root endpoint
@app.get("/")
async def root():
    return {
        "message": "STAR DEVELOPER AI",
        "version": "0.1.0",
        "documentation": "/api/docs",
    }

if __name__ == "__main__":
    uvicorn.run(
        "main:app",
        host=HOST,
        port=PORT,
        reload=DEBUG,
    )
