import time

import pytest

from backend.app.security.validator import RateLimiter, SecurityHeaders, InputValidator


def test_rate_limiter_allows_configured_number_of_calls():
    limiter = RateLimiter(calls=2, period=60)
    assert limiter.check_rate_limit() is True
    assert limiter.check_rate_limit() is True
    assert limiter.check_rate_limit() is False
    assert limiter.get_remaining() == 0


def test_rate_limiter_resets_after_window(monkeypatch):
    limiter = RateLimiter(calls=1, period=1)
    assert limiter.check_rate_limit() is True
    assert limiter.check_rate_limit() is False
    limiter.start_time -= 2
    assert limiter.check_rate_limit() is True


@pytest.mark.parametrize("calls,period", [(0, 1), (1, 0), (-1, 5)])
def test_rate_limiter_rejects_invalid_configuration(calls, period):
    with pytest.raises(ValueError):
        RateLimiter(calls=calls, period=period)


def test_security_headers_are_restrictive():
    assert SecurityHeaders.HEADERS["X-Content-Type-Options"] == "nosniff"
    csp = SecurityHeaders.HEADERS["Content-Security-Policy"]
    assert "object-src 'none'" in csp
    assert "frame-ancestors 'none'" in csp
    assert "unsafe-inline" not in csp


def test_filename_sanitization_removes_path_components():
    assert "/" not in InputValidator.sanitize_filename("../private/file.txt")
    assert ".." not in InputValidator.sanitize_filename("../private/file.txt")
