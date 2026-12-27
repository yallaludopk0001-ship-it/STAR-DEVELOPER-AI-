"""GitHub-mediated, read-only Termux relay worker.

The first release deliberately supports inspection only. It never accepts shell
commands, writes/deletes files, installs packages, or runs project code.
"""
from __future__ import annotations

import base64
import json
import logging
import os
import re
import subprocess
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import requests

LOG = logging.getLogger("star_termux_relay")
API = "https://api.github.com"
REPO = os.environ.get("STAR_RELAY_REPOSITORY", "yallaludopk0001-ship-it/STAR-DEVELOPER-AI-")
BRANCH = os.environ.get("STAR_RELAY_BRANCH", "feature/termux-relay")
QUEUE_DIR = "termux_relay/queue"
RESULT_DIR = "termux_relay/results"
POLL_SECONDS = max(5, int(os.environ.get("STAR_RELAY_POLL_SECONDS", "15")))
MAX_RESULT_BYTES = 16_000
MAX_READ_BYTES = 12_000
REQUEST_MAX_AGE_SECONDS = 15 * 60
ID_RE = re.compile(r"^[a-zA-Z0-9_-]{8,64}$")


class RelayError(Exception):
    pass


class GitHub:
    def __init__(self, token: str) -> None:
        self.session = requests.Session()
        self.session.headers.update({
            "Authorization": f"Bearer {token}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": "STAR-DEVELOPER-AI-Termux-Relay/0.1",
        })

    def get_json(self, path: str) -> Any:
        response = self.session.get(f"{API}/repos/{REPO}/{path}", timeout=20)
        if response.status_code == 404:
            return None
        response.raise_for_status()
        return response.json()

    def create_file(self, path: str, content: bytes, message: str) -> None:
        encoded = base64.b64encode(content).decode("ascii")
        response = self.session.put(
            f"{API}/repos/{REPO}/contents/{path}",
            json={
                "message": message,
                "content": encoded,
                "branch": BRANCH,
            },
            timeout=20,
        )
        response.raise_for_status()


def project_root() -> Path:
    raw = os.environ.get("STAR_RELAY_PROJECT_ROOT")
    if not raw:
        raise RelayError("Set STAR_RELAY_PROJECT_ROOT to one approved project folder.")
    root = Path(raw).expanduser().resolve(strict=True)
    if not root.is_dir():
        raise RelayError("Configured project root is not a directory.")
    return root


def safe_path(root: Path, relative: str) -> Path:
    if not isinstance(relative, str) or not relative or "\x00" in relative:
        raise RelayError("A relative path is required.")
    candidate = (root / relative).resolve(strict=True)
    try:
        candidate.relative_to(root)
    except ValueError as exc:
        raise RelayError("Path is outside the approved project root.") from exc
    return candidate


def run_action(request: dict[str, Any]) -> dict[str, Any]:
    allowed_fields = {"id", "action", "path", "created_at"}
    if set(request) - allowed_fields:
        raise RelayError("Request contains unsupported fields.")
    action = request.get("action")
    if action == "health":
        return {"ok": True, "worker": "online", "mode": "read-only"}
    root = project_root()
    if action == "git_status":
        completed = subprocess.run(
            ["git", "-C", str(root), "status", "--short", "--branch"],
            capture_output=True, text=True, timeout=10, check=False,
        )
        return {
            "return_code": completed.returncode,
            "stdout": completed.stdout[:MAX_READ_BYTES],
            "stderr": completed.stderr[:2_000],
        }
    if action == "list_dir":
        target = root if not request.get("path") else safe_path(root, request["path"])
        if not target.is_dir():
            raise RelayError("Requested path is not a directory.")
        entries = []
        for item in sorted(target.iterdir(), key=lambda p: p.name.lower())[:200]:
            entries.append({
                "name": item.name,
                "type": "directory" if item.is_dir() else "file",
                "size": item.stat().st_size if item.is_file() else None,
            })
        return {"path": str(target.relative_to(root)), "entries": entries}
    if action == "read_file":
        target = safe_path(root, request.get("path", ""))
        if not target.is_file():
            raise RelayError("Requested path is not a file.")
        if target.stat().st_size > MAX_READ_BYTES:
            raise RelayError(f"File exceeds {MAX_READ_BYTES} byte read limit.")
        try:
            content = target.read_text(encoding="utf-8")
        except UnicodeDecodeError as exc:
            raise RelayError("Only UTF-8 text files can be read.") from exc
        return {"path": str(target.relative_to(root)), "content": content}
    raise RelayError("Action is not in the read-only allowlist.")


def valid_request(payload: Any, expected_id: str) -> dict[str, Any]:
    if not isinstance(payload, dict):
        raise RelayError("Request must be a JSON object.")
    allowed_fields = {"id", "action", "path", "created_at"}
    if set(payload) - allowed_fields:
        raise RelayError("Request contains unsupported fields.")
    if payload.get("id") != expected_id or not ID_RE.fullmatch(expected_id):
        raise RelayError("Request ID does not match its filename.")
    created_at = payload.get("created_at")
    if not isinstance(created_at, str):
        raise RelayError("Request must include created_at in ISO-8601 UTC format.")
    try:
        created = datetime.fromisoformat(created_at.replace("Z", "+00:00"))
        age = (datetime.now(timezone.utc) - created.astimezone(timezone.utc)).total_seconds()
    except ValueError as exc:
        raise RelayError("Invalid created_at timestamp.") from exc
    if age < -60 or age > REQUEST_MAX_AGE_SECONDS:
        raise RelayError("Request is expired or its timestamp is in the future.")
    if payload.get("action") not in {"health", "git_status", "list_dir", "read_file"}:
        raise RelayError("Action is not in the read-only allowlist.")
    return payload


def process_one(client: GitHub, entry: dict[str, Any]) -> None:
    name = entry.get("name", "")
    if not name.endswith(".json"):
        return
    request_id = name[:-5]
    if not ID_RE.fullmatch(request_id):
        LOG.warning("Ignoring invalid queue filename.")
        return
    result_path = f"{RESULT_DIR}/{request_id}.json"
    if client.get_json(f"contents/{result_path}?ref={BRANCH}") is not None:
        return
    try:
        raw = client.get_json(f"contents/{QUEUE_DIR}/{name}?ref={BRANCH}")
        if not raw or raw.get("encoding") != "base64":
            raise RelayError("Unable to retrieve request content.")
        payload = json.loads(base64.b64decode(raw["content"]).decode("utf-8"))
        payload = valid_request(payload, request_id)
        result = {"id": request_id, "status": "success", "result": run_action(payload)}
    except Exception as exc:
        result = {"id": request_id, "status": "error", "error": str(exc)[:1_000]}
    encoded = json.dumps(result, ensure_ascii=False, indent=2).encode("utf-8")
    if len(encoded) > MAX_RESULT_BYTES:
        encoded = json.dumps({
            "id": request_id, "status": "error", "error": "Result exceeded size limit."
        }).encode("utf-8")
    client.create_file(result_path, encoded, f"Relay result {request_id}")
    LOG.info("Processed request %s: %s", request_id, result["status"])


def main() -> None:
    token = os.environ.get("STAR_RELAY_GITHUB_TOKEN")
    if not token:
        raise SystemExit("Set STAR_RELAY_GITHUB_TOKEN in Termux; never paste it into chat.")
    logging.basicConfig(
        level=os.environ.get("STAR_RELAY_LOG_LEVEL", "INFO"),
        format="%(asctime)s %(levelname)s %(message)s",
    )
    client = GitHub(token)
    LOG.info("Read-only relay worker starting for %s (%s)", REPO, BRANCH)
    while True:
        try:
            entries = client.get_json(f"contents/{QUEUE_DIR}?ref={BRANCH}") or []
            if isinstance(entries, list):
                for entry in entries:
                    if entry.get("type") == "file":
                        process_one(client, entry)
        except KeyboardInterrupt:
            LOG.info("Relay worker stopped.")
            return
        except Exception:
            LOG.exception("Polling failed; will retry.")
        time.sleep(POLL_SECONDS)


if __name__ == "__main__":
    main()
