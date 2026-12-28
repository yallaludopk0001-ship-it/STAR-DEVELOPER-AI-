import asyncio
import threading

import pytest
from fastapi import HTTPException

from backend.app import advanced_routes


class FakeAIRouter:
    def __init__(self, response="generated", metadata=None):
        self.response = response
        self.metadata = metadata or {}
        self.thread_id = None

    def route_request(self, task, messages, **kwargs):
        self.thread_id = threading.get_ident()
        return self.response, self.metadata, "test-provider"


def test_ask_runs_blocking_provider_call_in_worker_thread():
    router = FakeAIRouter()
    caller_thread = threading.get_ident()

    response, provider = asyncio.run(
        advanced_routes._ask(router, "coding", "system", "prompt", 123)
    )

    assert response == "generated"
    assert provider == "test-provider"
    assert router.thread_id != caller_thread


def test_ask_raises_gateway_error_when_provider_returns_empty_response():
    router = FakeAIRouter(response="", metadata={"reason": "upstream unavailable"})

    with pytest.raises(HTTPException) as error:
        asyncio.run(advanced_routes._ask(router, "coding", "system", "prompt"))

    assert error.value.status_code == 502
    assert error.value.detail["metadata"]["reason"] == "upstream unavailable"

def test_urdu_instruction_preserves_request_message_limit():
    from backend.app.main import apply_language_instruction

    messages = [
        {"role": "user", "content": "message " + str(index)}
        for index in range(99)
    ]
    messages[-1]["content"] = "براہ کرم میری مدد کریں"

    result = apply_language_instruction(messages)

    assert len(result) == 100
    assert result[0]["role"] == "system"
    assert "اردو" in result[0]["content"]
    assert result[-1]["content"] == "براہ کرم میری مدد کریں"

    full_messages = [
        {"role": "user", "content": "message " + str(index)}
        for index in range(100)
    ]
    full_messages[-1]["content"] = "براہ کرم آخری پیغام برقرار رکھیں"
    full_result = apply_language_instruction(full_messages)

    assert len(full_result) == 100
    assert full_result[0]["role"] == "system"
    assert full_result[-1]["content"] == "براہ کرم آخری پیغام برقرار رکھیں"


def test_project_memory_crud_and_project_isolation(tmp_path, monkeypatch):
    monkeypatch.setattr(advanced_routes, "DB_PATH", tmp_path / "memory.sqlite3")

    async def exercise():
        first = await advanced_routes.add_project_memory(
            advanced_routes.MemoryRequest(project_id="project_a", note="  Keep Kotlin style  ")
        )
        second = await advanced_routes.add_project_memory(
            advanced_routes.MemoryRequest(project_id="project_b", note="Separate project")
        )
        listed = await advanced_routes.get_project_memory("project_a")
        assert listed["project_id"] == "project_a"
        assert len(listed["memories"]) == 1
        assert listed["memories"][0]["id"] == first["id"]
        assert listed["memories"][0]["note"] == "Keep Kotlin style"

        deleted = await advanced_routes.delete_project_memory(first["id"])
        assert deleted["success"] is True
        assert (await advanced_routes.get_project_memory("project_a"))["memories"] == []
        assert len((await advanced_routes.get_project_memory("project_b"))["memories"]) == 1
        return second

    second = asyncio.run(exercise())
    assert second["success"] is True


def test_project_memory_rejects_blank_note(tmp_path, monkeypatch):
    monkeypatch.setattr(advanced_routes, "DB_PATH", tmp_path / "memory.sqlite3")

    with pytest.raises(HTTPException) as error:
        asyncio.run(advanced_routes.add_project_memory(
            advanced_routes.MemoryRequest(project_id="project_a", note="   ")
        ))

    assert error.value.status_code == 422


def test_project_memory_rejects_invalid_project_id():
    with pytest.raises(HTTPException) as error:
        asyncio.run(advanced_routes.get_project_memory("../outside"))

    assert error.value.status_code == 422



def test_validate_project_changes_accepts_only_existing_safe_files():
    raw = '{"changes":[{"path":"src/main.py","content":"print(2)","reason":"Fix output"}]}'
    changes = advanced_routes.validate_project_changes(raw, {"src/main.py": "print(1)"})
    assert changes == [{"path": "src/main.py", "content": "print(2)", "reason": "Fix output"}]


@pytest.mark.parametrize("path", ["../outside.py", "/etc/passwd", "src\\\\..\\\\outside.py", "missing.py"])
def test_validate_project_changes_rejects_unsafe_or_unknown_paths(path):
    import json
    raw = json.dumps({"changes": [{"path": path, "content": "bad"}]})
    with pytest.raises(ValueError):
        advanced_routes.validate_project_changes(raw, {"src/main.py": "print(1)"})


def test_validate_project_changes_rejects_duplicate_paths():
    raw = '{"changes":[{"path":"main.py","content":"one"},{"path":"main.py","content":"two"}]}'
    with pytest.raises(ValueError, match="Duplicate"):
        advanced_routes.validate_project_changes(raw, {"main.py": "old"})


def test_validate_project_changes_rejects_empty_or_oversized_patch():
    with pytest.raises(ValueError):
        advanced_routes.validate_project_changes('{"changes":[]}', {"main.py": "old"})
    raw = '{"changes":[{"path":"main.py","content":"' + ("x" * 2_000_001) + '"}]}'
    with pytest.raises(ValueError):
        advanced_routes.validate_project_changes(raw, {"main.py": "old"})


def test_check_project_sources_passes_python_json_and_xml():
    results = advanced_routes.check_project_sources({
        "main.py": "def add(a, b):\\n    return a + b\\n",
        "settings.json": '{"enabled": true}',
        "layout.xml": "<root><item /></root>",
    })
    assert [item["status"] for item in results] == ["passed", "passed", "passed"]


def test_check_project_sources_reports_python_syntax_error():
    results = advanced_routes.check_project_sources({"broken.py": "def broken(:\\n pass"})
    assert results[0]["status"] == "failed"
    assert "line" in results[0]["detail"]


def test_check_project_sources_reports_invalid_json_and_xml():
    results = advanced_routes.check_project_sources({
        "settings.json": '{"enabled": ',
        "layout.xml": "<root>",
    })
    assert [item["status"] for item in results] == ["failed", "failed"]


def test_check_project_sources_marks_unsupported_formats_not_run():
    results = advanced_routes.check_project_sources({"MainActivity.kt": "class MainActivity"})
    assert results[0]["status"] == "not_run"


def test_check_project_sources_rejects_unsafe_paths():
    with pytest.raises(ValueError, match="Unsafe"):
        advanced_routes.check_project_sources({"../outside.py": "print('bad')"})
