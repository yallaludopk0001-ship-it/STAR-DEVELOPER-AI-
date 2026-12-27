"""STAR CONNECT status API for the legacy Android application."""

from fastapi import APIRouter

router = APIRouter(prefix="/api/star-connect", tags=["STAR CONNECT"])


@router.get("/status")
async def connection_status():
    """Report the configured integration state without claiming a live handshake."""
    return {
        "module": "STAR CONNECT",
        "integrated": True,
        "connection_status": "not_configured",
        "transport": "MCP Streamable HTTP",
        "remote_gateway_connected": False,
        "available_actions": ["view_connection_status", "view_security_requirements"],
        "message": (
            "The STAR CONNECT status API is installed. Configure and authenticate "
            "a remote gateway before reporting it as connected."
        ),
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
