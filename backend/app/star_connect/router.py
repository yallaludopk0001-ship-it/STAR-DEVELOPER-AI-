"""STAR CONNECT API: integrated, read-only connection status surface."""
from fastapi import APIRouter

router = APIRouter(prefix="/api/star-connect", tags=["STAR CONNECT"])

@router.get("/status")
async def connection_status():
    """Never report connected until an authenticated MCP handshake succeeds."""
    return {
        "module": "STAR CONNECT",
        "integrated": True,
        "connection_status": "not_configured",
        "transport": "MCP Streamable HTTP",
        "remote_gateway_connected": False,
        "available_actions": ["view_connection_status", "view_security_requirements"],
        "message": "Configure an authenticated HTTPS MCP endpoint to enable remote access.",
    }

@router.get("/security")
async def security_requirements():
    return {
        "https_required_for_remote": True,
        "project_scope_required": True,
        "arbitrary_shell_allowed": False,
        "explicit_approval_required_for_mutations": True,
        "secrets_returned_by_api": False,
    }
