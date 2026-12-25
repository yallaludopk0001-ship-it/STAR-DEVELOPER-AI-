import json

from backend.app import workspace


def test_conversation_round_trip_and_delete(tmp_path, monkeypatch):
    monkeypatch.setattr(workspace, "DB_PATH", tmp_path / "workspace.sqlite3")
    messages = [{"role": "user", "content": "hello"}, {"role": "assistant", "content": "hi"}]

    saved = workspace.save_conversation("chat_1", "Test chat", messages)
    assert saved["id"] == "chat_1"
    assert saved["messages"] == messages
    assert workspace.list_conversations()[0]["title"] == "Test chat"
    assert workspace.delete_conversation("chat_1") is True
    assert workspace.get_conversation("chat_1") is None


def test_extract_utf8_text():
    extracted = workspace.extract_document("notes.txt", "STAR AI ✓".encode("utf-8"))
    assert extracted == "STAR AI ✓"


def test_reject_unsupported_file():
    try:
        workspace.extract_document("archive.zip", b"not supported")
    except ValueError as exc:
        assert "Supported files" in str(exc)
    else:
        raise AssertionError("Unsupported files must be rejected")


def test_reject_oversized_file():
    try:
        workspace.extract_document("notes.txt", b"x" * (5 * 1024 * 1024 + 1))
    except ValueError as exc:
        assert "5 MB" in str(exc)
    else:
        raise AssertionError("Oversized files must be rejected")
