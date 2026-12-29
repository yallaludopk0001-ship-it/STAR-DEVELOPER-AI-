"""Authenticated task queue for the outbound-only Termux remote agent.

No shell commands are accepted by this API. Only named, allowlisted task actions
can be queued and claimed by a paired device.
"""
from __future__ import annotations

import hmac
import json
import os
import sqlite3
import time
import uuid
from pathlib import Path
from typing import Literal

from fastapi import APIRouter, Header, HTTPException
from pydantic import BaseModel, Field

router = APIRouter(prefix="/api/v1/remote-agent", tags=["remote-agent"])

ACTIONS = {
    "project_status",
    "project_diff_summary",
    "list_project_files",
    "compile_python_target",
    "run_backend_tests",
    "gradle_tasks",
    "gradle_unit_tests",
    "gradle_assemble_debug",
}
PYTHON_TARGETS = {
    "backend/app/main.py",
    "backend/app/auth/jwt_auth.py",
    "backend/app/security/validator.py",
}
LEASE_SECONDS = 1800
MAX_RESULT_CHARS = 16000


def _db_path() -> Path:
    configured = os.getenv("REMOTE_AGENT_DB")
    if configured:
        return Path(configured).expanduser().resolve()
    return Path(__file__).resolve().parent / "data" / "remote_agent.sqlite3"


def _connect() -> sqlite3.Connection:
    path = _db_path()
    path.parent.mkdir(parents=True, exist_ok=True)
    connection = sqlite3.connect(str(path), timeout=10, isolation_level=None)
    connection.row_factory = sqlite3.Row
    connection.execute("PRAGMA journal_mode=WAL")
    connection.execute("PRAGMA busy_timeout=10000")
    connection.execute(
        """
        CREATE TABLE IF NOT EXISTS remote_agent_tasks (
            id TEXT PRIMARY KEY,
            action TEXT NOT NULL,
            payload TEXT NOT NULL,
            status TEXT NOT NULL,
            created_at REAL NOT NULL,
            claimed_at REAL,
            lease_until REAL,
            completed_at REAL,
            result TEXT,
            error TEXT
        )
        """
    )
    connection.execute(
        "CREATE INDEX IF NOT EXISTS idx_remote_agent_queue ON remote_agent_tasks(status, created_at)"
    )
    connection.execute(
        """
        CREATE TABLE IF NOT EXISTS remote_agent_heartbeat (
            worker_id TEXT PRIMARY KEY,
            last_seen REAL NOT NULL
        )
        """
    )
    return connection


def _check_secret(provided: str | None, env_name: str) -> None:
    expected = os.getenv(env_name, "")
    if len(expected) < 32:
        raise HTTPException(
            status_code=503,
            detail=f"{env_name} must be configured with at least 32 characters",
        )
    if not provided or not hmac.compare_digest(provided, expected):
        raise HTTPException(status_code=401, detail="Invalid remote-agent credentials")


class TaskCreate(BaseModel):
    action: Literal[
        "project_status", "project_diff_summary", "list_project_files",
        "compile_python_target", "run_backend_tests", "gradle_tasks",
        "gradle_unit_tests", "gradle_assemble_debug",
    ]
    relative_directory: str = Field(default=".", max_length=240)
    relative_path: str = Field(default="", max_length=240)


class TaskResult(BaseModel):
    status: Literal["succeeded", "failed"]
    result: str = Field(default="", max_length=MAX_RESULT_CHARS)
    error: str = Field(default="", max_length=2000)


@router.get("/worker/status")
async def get_worker_status(
    x_remote_agent_admin_token: str | None = Header(default=None),
):
    """Report whether the paired worker has polled the queue recently."""
    _check_secret(x_remote_agent_admin_token, "REMOTE_AGENT_ADMIN_TOKEN")
    connection = _connect()
    try:
        row = connection.execute(
            "SELECT last_seen FROM remote_agent_heartbeat WHERE worker_id=?",
            ("paired-worker",),
        ).fetchone()
    finally:
        connection.close()
    last_seen = float(row["last_seen"]) if row else None
    age = max(0, int(time.time() - last_seen)) if last_seen is not None else None
    connected = age is not None and age <= 30
    return {
        "connected": connected,
        "status": "connected" if connected else "disconnected",
        "last_seen": last_seen,
        "seconds_since_last_seen": age,
        "threshold_seconds": 30,
    }


@router.post("/tasks", status_code=202)
async def create_task(
    payload: TaskCreate,
    x_remote_agent_admin_token: str | None = Header(default=None),
):
    """Queue one allowlisted action. This endpoint is for the trusted controller only."""
    _check_secret(x_remote_agent_admin_token, "REMOTE_AGENT_ADMIN_TOKEN")
    if payload.action == "compile_python_target" and payload.relative_path not in PYTHON_TARGETS:
        raise HTTPException(status_code=422, detail="Python target is not allowlisted")
    if payload.action == "list_project_files":
        candidate = Path(payload.relative_directory)
        if candidate.is_absolute() or ".." in candidate.parts:
            raise HTTPException(status_code=422, detail="Directory must remain inside project root")

    task_id = uuid.uuid4().hex
    now = time.time()
    connection = _connect()
    try:
        connection.execute(
            "INSERT INTO remote_agent_tasks(id, action, payload, status, created_at) VALUES (?, ?, ?, 'queued', ?)",
            (task_id, payload.action, payload.model_dump_json(), now),
        )
    finally:
        connection.close()
    return {"task_id": task_id, "status": "queued", "action": payload.action}


@router.get("/tasks/next")
async def claim_next_task(
    x_remote_agent_token: str | None = Header(default=None),
):
    """Claim the oldest queued task; expired leases are made available again."""
    _check_secret(x_remote_agent_token, "REMOTE_AGENT_TOKEN")
    now = time.time()
    connection = _connect()
    try:
        connection.execute(
            "INSERT INTO remote_agent_heartbeat(worker_id, last_seen) VALUES (?, ?) "
            "ON CONFLICT(worker_id) DO UPDATE SET last_seen=excluded.last_seen",
            ("paired-worker", now),
        )
        connection.execute("BEGIN IMMEDIATE")
        connection.execute(
            "UPDATE remote_agent_tasks SET status='queued', claimed_at=NULL, lease_until=NULL "
            "WHERE status='running' AND lease_until < ?",
            (now,),
        )
        row = connection.execute(
            "SELECT id, action, payload FROM remote_agent_tasks WHERE status='queued' ORDER BY created_at LIMIT 1"
        ).fetchone()
        if row is None:
            connection.execute("COMMIT")
            return {"task": None}
        lease_until = now + LEASE_SECONDS
        connection.execute(
            "UPDATE remote_agent_tasks SET status='running', claimed_at=?, lease_until=? WHERE id=? AND status='queued'",
            (now, lease_until, row["id"]),
        )
        connection.execute("COMMIT")
        return {
            "task": {
                "task_id": row["id"],
                "action": row["action"],
                "payload": json.loads(row["payload"]),
                "lease_seconds": LEASE_SECONDS,
            }
        }
    except Exception:
        connection.execute("ROLLBACK")
        raise
    finally:
        connection.close()


@router.post("/tasks/{task_id}/result")
async def submit_task_result(
    task_id: str,
    payload: TaskResult,
    x_remote_agent_token: str | None = Header(default=None),
):
    """Submit a result only for a task currently leased to the paired agent."""
    _check_secret(x_remote_agent_token, "REMOTE_AGENT_TOKEN")
    now = time.time()
    connection = _connect()
    try:
        cursor = connection.execute(
            """
            UPDATE remote_agent_tasks
            SET status=?, completed_at=?, result=?, error=?, lease_until=NULL
            WHERE id=? AND status='running' AND lease_until >= ?
            """,
            (
                payload.status, now, payload.result[:MAX_RESULT_CHARS],
                payload.error[:2000], task_id, now,
            ),
        )
        if cursor.rowcount != 1:
            raise HTTPException(status_code=409, detail="Task is unknown, expired, or not currently leased")
    finally:
        connection.close()
    return {"task_id": task_id, "status": payload.status}


@router.get("/tasks/{task_id}")
async def get_task_status(
    task_id: str,
    x_remote_agent_admin_token: str | None = Header(default=None),
):
    """Read task status and output. Controller credential required."""
    _check_secret(x_remote_agent_admin_token, "REMOTE_AGENT_ADMIN_TOKEN")
    connection = _connect()
    try:
        row = connection.execute(
            "SELECT id, action, status, created_at, completed_at, result, error "
            "FROM remote_agent_tasks WHERE id=?",
            (task_id,),
        ).fetchone()
    finally:
        connection.close()
    if row is None:
        raise HTTPException(status_code=404, detail="Task not found")
    return dict(row)
