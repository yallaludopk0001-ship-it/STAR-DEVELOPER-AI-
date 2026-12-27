"""Contract tests for the integrated STAR CONNECT API."""
from fastapi import FastAPI
from fastapi.testclient import TestClient

from backend.app.star_connect.router import router


def test_status_is_not_connected_until_configured():
    app = FastAPI()
    app.include_router(router)
    response = TestClient(app).get("/api/star-connect/status")
    assert response.status_code == 200
    data = response.json()
    assert data["integrated"] is True
    assert data["connection_status"] == "not_configured"
    assert data["remote_gateway_connected"] is False


def test_security_contract():
    app = FastAPI()
    app.include_router(router)
    response = TestClient(app).get("/api/star-connect/security")
    assert response.status_code == 200
    data = response.json()
    assert data["arbitrary_shell_allowed"] is False
    assert data["explicit_approval_required_for_mutations"] is True
    assert data["secrets_returned_by_api"] is False
