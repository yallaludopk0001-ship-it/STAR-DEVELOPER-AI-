"""Project generation, code repair, agent workflow, export and memory APIs."""
from __future__ import annotations

import ast
import io
import json
import xml.etree.ElementTree as ET
import os
import re
import sqlite3
import zipfile
from pathlib import Path, PurePosixPath
from typing import Any

from fastapi import APIRouter, HTTPException, Request
from starlette.concurrency import run_in_threadpool
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field

router = APIRouter(prefix="/api/v1", tags=["advanced-workspace"])
DB_PATH = Path(os.getenv("STAR_WORKSPACE_DB", str(Path(__file__).resolve().parent / "data" / "workspace.sqlite3")))


def _db():
    DB_PATH.parent.mkdir(parents=True, exist_ok=True)
    db = sqlite3.connect(DB_PATH, timeout=10)
    db.execute("""CREATE TABLE IF NOT EXISTS project_memory (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        project_id TEXT NOT NULL,
        note TEXT NOT NULL,
        created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
    )""")
    return db


def _router(request: Request):
    ai = getattr(request.app.state, "ai_router", None)
    if ai is None or not ai.providers:
        raise HTTPException(status_code=503, detail="No AI providers are configured")
    return ai


async def _ask(ai, task: str, system: str, prompt: str, max_tokens: int = 4096):
    response, metadata, provider = await run_in_threadpool(
        ai.route_request,
        task,
        [{"role": "system", "content": system}, {"role": "user", "content": prompt}],
        max_retries=2,
        max_tokens=max_tokens,
    )
    if not response:
        raise HTTPException(status_code=502, detail={"message": "AI request failed", "metadata": metadata or {}})
    return response, provider


class ProjectBuildRequest(BaseModel):
    description: str = Field(min_length=10, max_length=12000)
    language: str = Field(default="python", max_length=40)
    framework: str | None = Field(default=None, max_length=100)
    project_id: str = Field(default="new-project", min_length=1, max_length=80, pattern="^[a-zA-Z0-9_-]+$")


class CodeFixRequest(BaseModel):
    language: str = Field(default="python", max_length=40)
    code: str = Field(min_length=1, max_length=50000)
    error: str = Field(min_length=1, max_length=12000)


class AgentRequest(BaseModel):
    task: str = Field(min_length=5, max_length=12000)
    project_context: str = Field(default="", max_length=12000)


class MemoryRequest(BaseModel):
    project_id: str = Field(min_length=1, max_length=80, pattern="^[a-zA-Z0-9_-]+$")
    note: str = Field(min_length=1, max_length=4000)

class ProjectChangeRequest(BaseModel):
    task: str = Field(min_length=5, max_length=12000)
    files: dict[str, str] = Field(min_length=1, max_length=40)


class ProjectCheckRequest(BaseModel):
    files: dict[str, str] = Field(min_length=1, max_length=40)


def validate_project_changes(raw: str, existing_files: dict[str, str]) -> list[dict[str, str]]:
    """Parse a bounded AI patch proposal; never accept paths outside the project."""
    cleaned = raw.strip()
    cleaned = re.sub(r"^\s*```(?:json)?\s*|\s*```\s*$", "", cleaned, flags=re.IGNORECASE)
    data = json.loads(cleaned)
    changes = data.get("changes") if isinstance(data, dict) else None
    if not isinstance(changes, list) or not changes or len(changes) > 20:
        raise ValueError("AI must return between 1 and 20 file changes")
    safe: list[dict[str, str]] = []
    seen: set[str] = set()
    total = 0
    for item in changes:
        if not isinstance(item, dict):
            raise ValueError("Each change must be an object")
        name, content = item.get("path"), item.get("content")
        if not isinstance(name, str) or not isinstance(content, str):
            raise ValueError("Each change needs a text path and content")
        path = PurePosixPath(name)
        if path.is_absolute() or not path.parts or any(part in ("", ".", "..") for part in path.parts) or "\\" in name:
            raise ValueError("Unsafe project path")
        normalized = path.as_posix()
        if normalized not in existing_files:
            raise ValueError(f"AI may only modify existing project files: {normalized}")
        if normalized in seen:
            raise ValueError(f"Duplicate file change: {normalized}")
        seen.add(normalized)
        total += len(content.encode("utf-8"))
        if len(content.encode("utf-8")) > 2_000_000 or total > 5_000_000:
            raise ValueError("Proposed changes exceed size limits")
        safe.append({"path": normalized, "content": content, "reason": str(item.get("reason", ""))[:500]})
    return safe


class ExportRequest(BaseModel):
    project_name: str = Field(default="star-project", min_length=1, max_length=80, pattern="^[a-zA-Z0-9_-]+$")
    files: dict[str, str] = Field(min_length=1, max_length=500)


@router.post("/projects/generate")
async def generate_project(payload: ProjectBuildRequest, request: Request):
    ai = _router(request)
    prompt = (
        "Create a small but complete, runnable software project. Return ONLY valid JSON with "
        'this shape: {"files":{"relative/path.ext":"complete file contents"},"instructions":"run instructions"}. '
        "Include README and required dependency/config files. Keep every file text-only. "
        "Do not include markdown fences. Never include secrets.\n"
        f"Project request: {payload.description}\nLanguage: {payload.language}\n"
        f"Framework: {payload.framework or 'choose a suitable minimal option'}"
    )
    raw, provider = await _ask(ai, "coding", "You are a senior software architect and code generator.", prompt, 12000)
    try:
        data = json.loads(raw.strip().removeprefix("```json").removesuffix("```").strip())
        files = data.get("files")
        if not isinstance(files, dict) or not files:
            raise ValueError("missing files object")
        # Validate paths and bound total output before returning it.
        safe_files = {}
        total = 0
        for name, content in files.items():
            path = PurePosixPath(str(name))
            if path.is_absolute() or not path.parts or any(part in ("", ".", "..") for part in path.parts):
                raise ValueError("unsafe file path")
            if not isinstance(content, str):
                raise ValueError("file content must be text")
            total += len(content.encode("utf-8"))
            if total > 2_000_000:
                raise ValueError("generated project exceeds 2 MB")
            safe_files[str(path)] = content
        return {"success": True, "project_id": payload.project_id, "provider": provider,
                "files": safe_files, "instructions": str(data.get("instructions", ""))[:4000]}
    except (ValueError, TypeError, json.JSONDecodeError) as exc:
        raise HTTPException(status_code=502, detail=f"AI did not return a valid project file map: {exc}")



@router.post("/agents/changes/propose")
async def propose_project_changes(payload: ProjectChangeRequest, request: Request):
    ai = _router(request)
    total = sum(len(name.encode("utf-8")) + len(content.encode("utf-8")) for name, content in payload.files.items())
    if total > 5_000_000:
        raise HTTPException(status_code=413, detail="Project context exceeds 5 MB")
    for name in payload.files:
        path = PurePosixPath(name)
        if path.is_absolute() or not path.parts or any(part in ("", ".", "..") for part in path.parts) or "\\" in name:
            raise HTTPException(status_code=422, detail=f"Unsafe project path: {name}")
    prompt = (
        "Modify the existing project to complete the requested task. Return ONLY valid JSON with "
        'shape {"changes":[{"path":"existing/relative/file.ext","content":"complete replacement file text","reason":"brief reason"}]}. '
        "Only include files that need changes; each content must be the COMPLETE replacement file. "
        "Do not use markdown fences, do not add new files, do not include secrets, and do not claim tests were run. "
        "Keep changes minimal and preserve existing behavior.\n"
        f"Task: {payload.task}\nExisting project files (JSON): {json.dumps(payload.files, ensure_ascii=False)}"
    )
    raw, provider = await _ask(ai, "coding", "You are a cautious senior software engineer producing reviewable file patches.", prompt, 10000)
    try:
        changes = validate_project_changes(raw, payload.files)
    except (ValueError, TypeError, json.JSONDecodeError) as exc:
        raise HTTPException(status_code=502, detail=f"AI returned an invalid patch proposal: {exc}")
    return {"success": True, "provider": provider, "changes": changes, "requires_approval": True}


def check_project_sources(files: dict[str, str]) -> list[dict[str, str]]:
    """Run safe, non-executing syntax/format checks for supported text formats."""
    results: list[dict[str, str]] = []
    for name, content in files.items():
        path = PurePosixPath(name)
        if path.is_absolute() or not path.parts or any(part in ("", ".", "..") for part in path.parts) or "\\" in name:
            raise ValueError(f"Unsafe project path: {name}")
        suffix = path.suffix.lower()
        try:
            if suffix == ".py":
                ast.parse(content, filename=name)
                results.append({"path": name, "check": "Python syntax", "status": "passed", "detail": "Parsed successfully; code was not executed."})
            elif suffix == ".json":
                json.loads(content)
                results.append({"path": name, "check": "JSON syntax", "status": "passed", "detail": "Valid JSON."})
            elif suffix in (".xml", ".svg"):
                ET.fromstring(content)
                results.append({"path": name, "check": "XML syntax", "status": "passed", "detail": "Valid XML."})
            else:
                results.append({"path": name, "check": "Supported syntax check", "status": "not_run", "detail": f"No safe syntax checker configured for {suffix or 'extensionless'} files."})
        except (SyntaxError, json.JSONDecodeError, ET.ParseError) as exc:
            results.append({"path": name, "check": f"{suffix[1:].upper()} syntax", "status": "failed", "detail": str(exc)[:500]})
    return results


@router.post("/projects/check")
async def check_project(payload: ProjectCheckRequest):
    total = sum(len(name.encode("utf-8")) + len(content.encode("utf-8")) for name, content in payload.files.items())
    if total > 5_000_000:
        raise HTTPException(status_code=413, detail="Project check input exceeds 5 MB")
    try:
        results = check_project_sources(payload.files)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))
    failed = sum(item["status"] == "failed" for item in results)
    not_run = sum(item["status"] == "not_run" for item in results)
    return {"success": failed == 0, "summary": {"checked": len(results), "passed": len(results) - failed - not_run, "failed": failed, "not_run": not_run}, "results": results,
            "execution_performed": False}


@router.post("/projects/export")
async def export_project(payload: ExportRequest):
    output = io.BytesIO()
    total_bytes = 0
    with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        for name, content in payload.files.items():
            path = PurePosixPath(name)
            if path.is_absolute() or not path.parts or any(part in ("", ".", "..") for part in path.parts):
                raise HTTPException(status_code=422, detail=f"Unsafe project path: {name}")
            if not isinstance(content, str):
                raise HTTPException(status_code=422, detail="All file contents must be text")
            encoded = content.encode("utf-8")
            total_bytes += len(encoded)
            if len(encoded) > 2 * 1024 * 1024 or total_bytes > 10 * 1024 * 1024:
                raise HTTPException(status_code=413, detail="Project export limit is 2 MB per file and 10 MB total")
            archive.writestr(f"{payload.project_name}/{path.as_posix()}", encoded)
    output.seek(0)
    return StreamingResponse(output, media_type="application/zip",
        headers={"Content-Disposition": f'attachment; filename="{payload.project_name}.zip"'})


@router.post("/code/fix")
async def fix_code(payload: CodeFixRequest, request: Request):
    ai = _router(request)
    prompt = (
        f"Language: {payload.language}\nError or failing test:\n{payload.error}\n\n"
        f"Code:\n{payload.code}\n\nReturn ONLY the complete corrected code. "
        "Do not claim tests were run. Preserve intended behavior and avoid unrelated changes."
    )
    code, provider = await _ask(ai, "debugging", "You are a careful senior debugging engineer.", prompt, 8000)
    code = re.sub(r"^\s*```[\w+-]*\s*|\s*```\s*$", "", code.strip())
    return {"success": True, "language": payload.language, "provider": provider, "corrected_code": code}


@router.post("/agents/run")
async def run_agents(payload: AgentRequest, request: Request):
    ai = _router(request)
    # Three bounded specialist passes; each result is explicitly labeled.
    planner, planner_provider = await _ask(ai, "reasoning",
        "You are the planning agent. Break work into a concise implementation plan.",
        f"Task: {payload.task}\nProject context: {payload.project_context}", 2500)
    engineer, engineer_provider = await _ask(ai, "coding",
        "You are the implementation agent. Produce concrete implementation guidance and code where useful.",
        f"Task: {payload.task}\nPlan: {planner}\nProject context: {payload.project_context}", 5000)
    reviewer, reviewer_provider = await _ask(ai, "analysis",
        "You are an independent code reviewer. Find risks, missing steps and test cases.",
        f"Task: {payload.task}\nPlan: {planner}\nImplementation: {engineer}", 3000)
    return {"success": True, "agents": [
        {"role": "planner", "provider": planner_provider, "result": planner},
        {"role": "engineer", "provider": engineer_provider, "result": engineer},
        {"role": "reviewer", "provider": reviewer_provider, "result": reviewer},
    ]}


@router.get("/memory/{project_id}")
async def get_project_memory(project_id: str):
    if not re.fullmatch(r"[a-zA-Z0-9_-]{1,80}", project_id):
        raise HTTPException(status_code=422, detail="Invalid project_id")
    with _db() as db:
        rows = db.execute("SELECT id, note, created_at FROM project_memory WHERE project_id=? ORDER BY id DESC LIMIT 100",
                          (project_id,)).fetchall()
    return {"project_id": project_id, "memories": [
        {"id": row[0], "note": row[1], "created_at": row[2]} for row in rows]}


@router.post("/memory")
async def add_project_memory(payload: MemoryRequest):
    note = payload.note.strip()
    if not note:
        raise HTTPException(status_code=422, detail="Memory note cannot be blank")
    with _db() as db:
        cursor = db.execute("INSERT INTO project_memory(project_id,note) VALUES(?,?)",
                             (payload.project_id, note))
        memory_id = cursor.lastrowid
    return {"success": True, "id": memory_id, "project_id": payload.project_id}


@router.delete("/memory/{memory_id}")
async def delete_project_memory(memory_id: int):
    with _db() as db:
        cursor = db.execute("DELETE FROM project_memory WHERE id=?", (memory_id,))
    if cursor.rowcount == 0:
        raise HTTPException(status_code=404, detail="Memory note not found")
    return {"success": True}
