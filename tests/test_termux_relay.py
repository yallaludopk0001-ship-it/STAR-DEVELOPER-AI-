from datetime import datetime, timedelta, timezone

import pytest

from termux_relay import worker


def request_payload(**overrides):
    payload = {
        "id": "req_20261227_001",
        "action": "health",
        "created_at": datetime.now(timezone.utc).isoformat(),
    }
    payload.update(overrides)
    return payload


def test_health_action_is_read_only():
    assert worker.run_action({"action": "health"}) == {
        "ok": True, "worker": "online", "mode": "read-only"
    }


def test_rejects_unapproved_action():
    with pytest.raises(worker.RelayError):
        worker.run_action({"action": "shell", "command": "whoami"})


def test_rejects_extra_request_fields():
    with pytest.raises(worker.RelayError):
        worker.valid_request(
            request_payload(command="echo unsafe"),
            "req_20261227_001",
        )


def test_rejects_expired_request():
    expired = datetime.now(timezone.utc) - timedelta(minutes=20)
    with pytest.raises(worker.RelayError):
        worker.valid_request(
            request_payload(created_at=expired.isoformat()),
            "req_20261227_001",
        )


def test_rejects_request_id_mismatch():
    with pytest.raises(worker.RelayError):
        worker.valid_request(request_payload(), "req_different_001")


def test_safe_path_rejects_escape(tmp_path):
    root = tmp_path / "approved"
    root.mkdir()
    outside = tmp_path / "outside.txt"
    outside.write_text("private", encoding="utf-8")
    with pytest.raises(worker.RelayError):
        worker.safe_path(root, "../outside.txt")


def test_safe_path_allows_file_inside_root(tmp_path):
    root = tmp_path / "approved"
    root.mkdir()
    sample = root / "notes.txt"
    sample.write_text("hello", encoding="utf-8")
    assert worker.safe_path(root, "notes.txt") == sample.resolve()
