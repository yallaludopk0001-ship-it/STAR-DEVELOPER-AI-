"""Local workspace persistence and bounded document extraction."""
from __future__ import annotations

import os
import sqlite3
from pathlib import Path
from typing import Any

DB_PATH = Path(os.getenv("STAR_WORKSPACE_DB", str(Path(__file__).resolve().parent / "data" / "workspace.sqlite3")))


def _connect():
    DB_PATH.parent.mkdir(parents=True, exist_ok=True)
    connection = sqlite3.connect(DB_PATH, timeout=10)
    connection.row_factory = sqlite3.Row
    connection.execute("""
        CREATE TABLE IF NOT EXISTS conversations (
            id TEXT PRIMARY KEY,
            title TEXT NOT NULL,
            messages TEXT NOT NULL,
            updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
        )
    """)
    return connection


def list_conversations() -> list[dict[str, Any]]:
    with _connect() as db:
        rows = db.execute("SELECT id, title, updated_at FROM conversations ORDER BY updated_at DESC LIMIT 100").fetchall()
        return [dict(row) for row in rows]


def get_conversation(conversation_id: str) -> dict[str, Any] | None:
    with _connect() as db:
        row = db.execute("SELECT id, title, messages, updated_at FROM conversations WHERE id=?", (conversation_id,)).fetchone()
        if not row:
            return None
        import json
        item = dict(row)
        item["messages"] = json.loads(item["messages"])
        return item


def save_conversation(conversation_id: str, title: str, messages: list[dict]) -> dict[str, Any]:
    import json
    safe_title = (title or "New conversation").strip()[:120] or "New conversation"
    payload = json.dumps(messages[-100:], ensure_ascii=False)
    with _connect() as db:
        db.execute(
            """INSERT INTO conversations(id,title,messages) VALUES(?,?,?)
               ON CONFLICT(id) DO UPDATE SET title=excluded.title,messages=excluded.messages,
               updated_at=strftime('%Y-%m-%dT%H:%M:%fZ','now')""",
            (conversation_id, safe_title, payload),
        )
    return get_conversation(conversation_id) or {}


def delete_conversation(conversation_id: str) -> bool:
    with _connect() as db:
        cursor = db.execute("DELETE FROM conversations WHERE id=?", (conversation_id,))
        return cursor.rowcount > 0


def extract_document(filename: str, content: bytes) -> str:
    """Extract text from supported uploads; reject oversized or unsupported files."""
    if len(content) > 5 * 1024 * 1024:
        raise ValueError("File exceeds the 5 MB limit")
    suffix = Path(filename or "").suffix.lower()
    if suffix == ".pdf":
        try:
            from pypdf import PdfReader
            import io
            reader = PdfReader(io.BytesIO(content))
            if len(reader.pages) > 50:
                raise ValueError("PDF exceeds the 50-page limit")
            text = "\n".join(page.extract_text() or "" for page in reader.pages)
        except ImportError as exc:
            raise ValueError("PDF support is unavailable; install pypdf") from exc
    elif suffix in {".txt", ".md", ".py", ".js", ".ts", ".kt", ".java", ".json", ".xml", ".html", ".css", ".sql", ".yaml", ".yml", ".log", ".csv"}:
        try:
            text = content.decode("utf-8-sig")
        except UnicodeDecodeError as exc:
            raise ValueError("File must be UTF-8 text") from exc
    else:
        raise ValueError("Supported files: PDF, TXT, MD, Python, JavaScript, TypeScript, Kotlin, Java, JSON, XML, HTML, CSS, SQL, YAML, LOG and CSV")
    return text[:100000]
