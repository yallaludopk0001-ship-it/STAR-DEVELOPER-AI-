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
