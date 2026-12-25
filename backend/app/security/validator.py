"""STAR DEVELOPER AI - Input validation and security helpers."""
import re
import time
from typing import Any


class InputValidator:
    SQL_PATTERNS = [r"(?i)\b(DROP|DELETE|INSERT|UPDATE|SELECT|ALTER|CREATE|TRUNCATE)\b", r"(?i)\b(UNION|EXEC|EXECUTE|SCRIPT)\b", r"(?i)(\b--|/\*|\*/)"]
    XSS_PATTERNS = [r"(?i)(<script[^>]*>.*?</script>)", r"(?i)(onload|onerror|onfocus|onblur)\s*=", r"(?i)(javascript:|vbscript:|data:text/html)", r"(?i)(<iframe|<frame|<meta)"]
    PATH_PATTERNS = [r"\.\.", r"\betc\b.*passwd", r"\betc\b.*shadow"]

    @classmethod
    def validate_no_sql_injection(cls, value: str) -> str:
        for pattern in cls.SQL_PATTERNS:
            if re.search(pattern, value):
                raise ValueError("Potential SQL injection detected")
        return value

    @classmethod
    def validate_no_xss(cls, value: str) -> str:
        for pattern in cls.XSS_PATTERNS:
            if re.search(pattern, value):
                raise ValueError("Potential XSS detected")
        return value

    @classmethod
    def validate_no_path_traversal(cls, value: str) -> str:
        for pattern in cls.PATH_PATTERNS:
            if re.search(pattern, value):
                raise ValueError("Potential path traversal detected")
        return value

    @classmethod
    def sanitize_filename(cls, filename: str) -> str:
        sanitized = re.sub(r'[\\/:*?"<>|]', "", filename)
        sanitized = sanitized.replace("..", "")[:255]
        return sanitized or "unnamed"


class RateLimiter:
    """Process-local fixed-window limiter; use Redis for multi-worker deployments."""
    def __init__(self, calls: int, period: int):
        if calls < 1 or period < 1:
            raise ValueError("calls and period must be positive")
        self.calls = calls
        self.period = period
        self.calls_made = 0
        self.start_time = time.monotonic()

    def check_rate_limit(self) -> bool:
        now = time.monotonic()
        if now - self.start_time >= self.period:
            self.calls_made = 0
            self.start_time = now
        if self.calls_made >= self.calls:
            return False
        self.calls_made += 1
        return True

    def get_remaining(self) -> int:
        return max(0, self.calls - self.calls_made)


class SecurityHeaders:
    HEADERS = {
        "X-Content-Type-Options": "nosniff",
        "X-Frame-Options": "DENY",
        "X-XSS-Protection": "1; mode=block",
        "Strict-Transport-Security": "max-age=31536000; includeSubDomains",
        "Content-Security-Policy": "default-src 'self'; object-src 'none'; base-uri 'self'",
    }
