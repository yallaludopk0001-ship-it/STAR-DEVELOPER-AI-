"""Contract tests for the STAR CONNECT status API."""

from fastapi import FastAPI
from fastapi.testclient import TestClient

from backend.app.star_connect.router import router


def test_status_does_not_claim_a_live_gateway():
    app = FastAPI()
    app.include_router(router)
    response = TestClient(app).get("/api/star-connect/status")

    assert response.status_code == 200
    payload = response.json()
    assert payload["integrated"] is True
    assert payload["connection_status"] == "not_configured"
    assert payload["remote_gateway_connected"] is False


def test_security_contract_disables_arbitrary_shell_and_exposes_no_secrets():
    app = FastAPI()
    app.include_router(router)
    response = TestClient(app).get("/api/star-connect/security")

    assert response.status_code == 200
    payload = response.json()
    assert payload["https_required_for_remote"] is True
    assert payload["arbitrary_shell_allowed"] is False
    assert payload["explicit_approval_required_for_mutations"] is True
    assert payload["secrets_returned_by_api"] is False
