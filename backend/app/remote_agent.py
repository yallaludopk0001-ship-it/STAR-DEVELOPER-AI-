"""Authenticated task queue and device monitoring for the outbound Termux agent."""
from __future__ import annotations

import hmac
import json
import os
import sqlite3
import time
import uuid
from pathlib import Path
from typing import Literal

from fastapi import APIRouter, Header, HTTPException, Query
from pydantic import BaseModel, Field

router = APIRouter(prefix="/api/v1/remote-agent", tags=["remote-agent"])

PYTHON_TARGETS = {
    "backend/app/main.py",
    "backend/app/auth/jwt_auth.py",
    "backend/app/security/validator.py",
}
LEASE_SECONDS = 1800
ONLINE_SECONDS = 90
MAX_RESULT_CHARS = 16000
DEFAULT_MAX_ATTEMPTS = 3


def _db_path() -> Path:
    configured = os.getenv("REMOTE_AGENT_DB")
    if configured:
        return Path(configured).expanduser().resolve()
    return Path(__file__).resolve().parent / "data" / "remote_agent.sqlite3"


def _connect() -> sqlite3.Connection:
    path = _db_path()
    path.parent.mkdir(parents=True, exist_ok=True)
    db = sqlite3.connect(str(path), timeout=10, isolation_level=None)
    db.row_factory = sqlite3.Row
    db.execute("PRAGMA journal_mode=WAL")
    db.execute("PRAGMA busy_timeout=10000")
    db.execute("""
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
    """)
    columns = {row["name"] for row in db.execute("PRAGMA table_info(remote_agent_tasks)")}
    migrations = {
        "claimed_by": "TEXT",
        "attempts": "INTEGER NOT NULL DEFAULT 0",
        "max_attempts": "INTEGER NOT NULL DEFAULT 3",
    }
    for name, definition in migrations.items():
        if name not in columns:
            db.execute(f"ALTER TABLE remote_agent_tasks ADD COLUMN {name} {definition}")
    db.execute("""
        CREATE INDEX IF NOT EXISTS idx_remote_agent_queue
        ON remote_agent_tasks(status, created_at)
    """)
    db.execute("""
        CREATE TABLE IF NOT EXISTS remote_agents (
            agent_id TEXT PRIMARY KEY,
            first_seen REAL NOT NULL,
            last_seen REAL NOT NULL,
            last_task_id TEXT,
            app_version TEXT,
            device_name TEXT
        )
    """)
    db.execute("""
        CREATE TABLE IF NOT EXISTS remote_agent_task_events (
            event_id INTEGER PRIMARY KEY AUTOINCREMENT,
            task_id TEXT NOT NULL,
            agent_id TEXT,
            event TEXT NOT NULL,
            details TEXT,
            created_at REAL NOT NULL
        )
    """)
    return db


def _check_agent_id(provided: str | None) -> str:
    try:
        return str(uuid.UUID(provided or ""))
    except (ValueError, AttributeError, TypeError):
        raise HTTPException(status_code=401, detail="Invalid remote-agent identity")


def _check_secret(provided: str | None, env_name: str) -> None:
    expected = os.getenv(env_name, "")
    if len(expected) < 32:
        raise HTTPException(
            status_code=503,
            detail=f"{env_name} must be configured with at least 32 characters",
        )
    if not provided or not hmac.compare_digest(provided, expected):
        raise HTTPException(status_code=401, detail="Invalid remote-agent credentials")


def _touch_agent(
    db: sqlite3.Connection,
    agent_id: str,
    task_id: str | None = None,
    app_version: str | None = None,
    device_name: str | None = None,
) -> None:
    now = time.time()
    db.execute("""
        INSERT INTO remote_agents
            (agent_id, first_seen, last_seen, last_task_id, app_version, device_name)
        VALUES (?, ?, ?, ?, ?, ?)
        ON CONFLICT(agent_id) DO UPDATE SET
            last_seen=excluded.last_seen,
            last_task_id=COALESCE(excluded.last_task_id, remote_agents.last_task_id),
            app_version=COALESCE(excluded.app_version, remote_agents.app_version),
            device_name=COALESCE(excluded.device_name, remote_agents.device_name)
    """, (agent_id, now, now, task_id, app_version, device_name))


class TaskCreate(BaseModel):
    action: Literal[
        "project_status", "project_diff_summary", "list_project_files",
        "compile_python_target", "run_backend_tests", "gradle_tasks",
        "gradle_unit_tests", "gradle_assemble_debug",
    ]
    relative_directory: str = Field(default=".", max_length=240)
    relative_path: str = Field(default="", max_length=240)
    max_attempts: int = Field(default=DEFAULT_MAX_ATTEMPTS, ge=1, le=5)


class TaskResult(BaseModel):
    status: Literal["succeeded", "failed"]
    result: str = Field(default="", max_length=MAX_RESULT_CHARS)
    error: str = Field(default="", max_length=2000)


class AgentHeartbeat(BaseModel):
    app_version: str | None = Field(default=None, max_length=40)
    device_name: str | None = Field(default=None, max_length=100)


@router.post("/tasks", status_code=202)
async def create_task(
    payload: TaskCreate,
    x_remote_agent_admin_token: str | None = Header(default=None),
):
    _check_secret(x_remote_agent_admin_token, "REMOTE_AGENT_ADMIN_TOKEN")
    if payload.action == "compile_python_target" and payload.relative_path not in PYTHON_TARGETS:
        raise HTTPException(status_code=422, detail="Python target is not allowlisted")
    if payload.action == "list_project_files":
        candidate = Path(payload.relative_directory)
        if candidate.is_absolute() or ".." in candidate.parts:
            raise HTTPException(status_code=422, detail="Directory must remain inside project root")

    task_id = uuid.uuid4().hex
    now = time.time()
    db = _connect()
    try:
        db.execute("""
            INSERT INTO remote_agent_tasks
                (id, action, payload, status, created_at, max_attempts)
            VALUES (?, ?, ?, 'queued', ?, ?)
        """, (task_id, payload.action, payload.model_dump_json(), now, payload.max_attempts))
    finally:
        db.close()
    return {"task_id": task_id, "status": "queued", "action": payload.action,
            "max_attempts": payload.max_attempts}


@router.post("/agents/heartbeat")
async def agent_heartbeat(
    payload: AgentHeartbeat,
    x_remote_agent_token: str | None = Header(default=None),
    x_remote_agent_id: str | None = Header(default=None),
):
    _check_secret(x_remote_agent_token, "REMOTE_AGENT_TOKEN")
    agent_id = _check_agent_id(x_remote_agent_id)
    db = _connect()
    try:
        _touch_agent(db, agent_id, app_version=payload.app_version,
                     device_name=payload.device_name)
    finally:
        db.close()
    return {"agent_id": agent_id, "status": "online", "server_time": time.time()}


@router.get("/agents")
async def list_agents(x_remote_agent_admin_token: str | None = Header(default=None)):
    _check_secret(x_remote_agent_admin_token, "REMOTE_AGENT_ADMIN_TOKEN")
    now = time.time()
    db = _connect()
    try:
        rows = db.execute("""
            SELECT agent_id, first_seen, last_seen, last_task_id, app_version, device_name
            FROM remote_agents ORDER BY last_seen DESC
        """).fetchall()
    finally:
        db.close()
    agents = []
    for row in rows:
        item = dict(row)
        item["status"] = "online" if now - item["last_seen"] <= ONLINE_SECONDS else "offline"
        agents.append(item)
    return {"agents": agents, "online_seconds": ONLINE_SECONDS}


@router.get("/tasks/next")
async def claim_next_task(
    x_remote_agent_token: str | None = Header(default=None),
    x_remote_agent_id: str | None = Header(default=None),
):
    _check_secret(x_remote_agent_token, "REMOTE_AGENT_TOKEN")
    agent_id = _check_agent_id(x_remote_agent_id)
    now = time.time()
    db = _connect()
    try:
        db.execute("BEGIN IMMEDIATE")
        expired = db.execute("""
            SELECT id, claimed_by, attempts, max_attempts
            FROM remote_agent_tasks
            WHERE status='running' AND lease_until < ?
        """, (now,)).fetchall()
        for item in expired:
            if item["attempts"] >= item["max_attempts"]:
                db.execute("""
                    UPDATE remote_agent_tasks
                    SET status='failed', completed_at=?, lease_until=NULL,
                        error='Maximum task attempts exceeded', claimed_by=NULL
                    WHERE id=?
                """, (now, item["id"]))
                event = "lease_expired_final"
            else:
                db.execute("""
                    UPDATE remote_agent_tasks
                    SET status='queued', claimed_at=NULL, lease_until=NULL, claimed_by=NULL
                    WHERE id=?
                """, (item["id"],))
                event = "lease_expired_retry"
            db.execute("""
                INSERT INTO remote_agent_task_events(task_id, agent_id, event, created_at)
                VALUES (?, ?, ?, ?)
            """, (item["id"], item["claimed_by"], event, now))

        _touch_agent(db, agent_id)
        row = db.execute("""
            SELECT id, action, payload, attempts, max_attempts
            FROM remote_agent_tasks WHERE status='queued'
            ORDER BY created_at LIMIT 1
        """).fetchone()
        if row is None:
            db.execute("COMMIT")
            return {"task": None}

        lease_until = now + LEASE_SECONDS
        updated = db.execute("""
            UPDATE remote_agent_tasks
            SET status='running', claimed_at=?, lease_until=?,
                claimed_by=?, attempts=attempts+1
            WHERE id=? AND status='queued'
        """, (now, lease_until, agent_id, row["id"]))
        if updated.rowcount != 1:
            db.execute("ROLLBACK")
            return {"task": None}
        _touch_agent(db, agent_id, task_id=row["id"])
        db.execute("""
            INSERT INTO remote_agent_task_events(task_id, agent_id, event, details, created_at)
            VALUES (?, ?, 'claimed', ?, ?)
        """, (row["id"], agent_id, f"attempt {row['attempts'] + 1}", now))
        db.execute("COMMIT")
        return {"task": {
            "task_id": row["id"], "action": row["action"],
            "payload": json.loads(row["payload"]),
            "lease_seconds": LEASE_SECONDS,
            "attempt": row["attempts"] + 1, "max_attempts": row["max_attempts"],
        }}
    except Exception:
        if db.in_transaction:
            db.execute("ROLLBACK")
        raise
    finally:
        db.close()


@router.post("/tasks/{task_id}/result")
async def submit_task_result(
    task_id: str,
    payload: TaskResult,
    x_remote_agent_token: str | None = Header(default=None),
    x_remote_agent_id: str | None = Header(default=None),
):
    _check_secret(x_remote_agent_token, "REMOTE_AGENT_TOKEN")
    agent_id = _check_agent_id(x_remote_agent_id)
    now = time.time()
    db = _connect()
    try:
        db.execute("BEGIN IMMEDIATE")
        row = db.execute("""
            SELECT attempts, max_attempts FROM remote_agent_tasks
            WHERE id=? AND status='running' AND lease_until >= ? AND claimed_by=?
        """, (task_id, now, agent_id)).fetchone()
        if row is None:
            raise HTTPException(status_code=409, detail="Task is unknown, expired, or not leased by this device")

        retrying = payload.status == "failed" and row["attempts"] < row["max_attempts"]
        new_status = "queued" if retrying else payload.status
        db.execute("""
            UPDATE remote_agent_tasks
            SET status=?, completed_at=?, result=?, error=?,
                lease_until=NULL, claimed_by=NULL, claimed_at=NULL
            WHERE id=?
        """, (
            new_status, None if retrying else now,
            payload.result[:MAX_RESULT_CHARS], payload.error[:2000], task_id,
        ))
        db.execute("""
            INSERT INTO remote_agent_task_events(task_id, agent_id, event, details, created_at)
            VALUES (?, ?, ?, ?, ?)
        """, (task_id, agent_id, "retry_queued" if retrying else new_status,
              payload.error[:1000] or payload.result[:1000], now))
        _touch_agent(db, agent_id, task_id=task_id)
        db.execute("COMMIT")
    except Exception:
        if db.in_transaction:
            db.execute("ROLLBACK")
        raise
    finally:
        db.close()
    return {"task_id": task_id, "status": new_status, "retrying": retrying}


@router.get("/tasks")
async def list_tasks(
    limit: int = Query(default=50, ge=1, le=200),
    status: str | None = Query(default=None),
    x_remote_agent_admin_token: str | None = Header(default=None),
):
    _check_secret(x_remote_agent_admin_token, "REMOTE_AGENT_ADMIN_TOKEN")
    if status is not None and status not in {"queued", "running", "succeeded", "failed"}:
        raise HTTPException(status_code=422, detail="Invalid task status")
    db = _connect()
    try:
        sql = """
            SELECT id, action, status, created_at, claimed_at, completed_at,
                   claimed_by, attempts, max_attempts, error
            FROM remote_agent_tasks
        """
        if status:
            rows = db.execute(sql + " WHERE status=? ORDER BY created_at DESC LIMIT ?",
                              (status, limit)).fetchall()
        else:
            rows = db.execute(sql + " ORDER BY created_at DESC LIMIT ?", (limit,)).fetchall()
    finally:
        db.close()
    return {"tasks": [dict(row) for row in rows]}


@router.get("/tasks/{task_id}/events")
async def task_events(
    task_id: str,
    x_remote_agent_admin_token: str | None = Header(default=None),
):
    _check_secret(x_remote_agent_admin_token, "REMOTE_AGENT_ADMIN_TOKEN")
    db = _connect()
    try:
        exists = db.execute("SELECT 1 FROM remote_agent_tasks WHERE id=?", (task_id,)).fetchone()
        if exists is None:
            raise HTTPException(status_code=404, detail="Task not found")
        rows = db.execute("""
            SELECT event_id, agent_id, event, details, created_at
            FROM remote_agent_task_events WHERE task_id=? ORDER BY event_id
        """, (task_id,)).fetchall()
    finally:
        db.close()
    return {"task_id": task_id, "events": [dict(row) for row in rows]}


@router.get("/tasks/{task_id}")
async def get_task_status(
    task_id: str,
    x_remote_agent_admin_token: str | None = Header(default=None),
):
    _check_secret(x_remote_agent_admin_token, "REMOTE_AGENT_ADMIN_TOKEN")
    db = _connect()
    try:
        row = db.execute("""
            SELECT id, action, status, created_at, claimed_at, completed_at,
                   claimed_by, attempts, max_attempts, result, error
            FROM remote_agent_tasks WHERE id=?
        """, (task_id,)).fetchone()
    finally:
        db.close()
    if row is None:
        raise HTTPException(status_code=404, detail="Task not found")
    return dict(row)
