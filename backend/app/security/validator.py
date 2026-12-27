"""STAR DEVELOPER AI - Input Validation and Security."""

import re
import time


class InputValidator:
    """Input validation utilities."""

    XSS_PATTERNS = [
        r"(?i)(<script[^>]*>.*?</script>)",
        r"(?i)(onload|onerror|onfocus|onblur)\s*=",
        r"(?i)(javascript:|vbscript:|data:text/html)",
        r"(?i)(<iframe|<frame|<meta)",
    ]

    PATH_PATTERNS = [
        r"\.\.",
        r"\betc\b.*passwd",
        r"\betc\b.*shadow",
    ]

    @classmethod
    def validate_no_xss(cls, value: str) -> str:
        """Reject obvious active-content payloads; still encode output by context."""
        for pattern in cls.XSS_PATTERNS:
            if re.search(pattern, value):
                raise ValueError("Potential XSS content detected")
        return value

    @classmethod
    def validate_no_path_traversal(cls, value: str) -> str:
        """Reject common traversal markers in user-supplied paths."""
        for pattern in cls.PATH_PATTERNS:
            if re.search(pattern, value):
                raise ValueError("Potential path traversal detected")
        return value

    @classmethod
    def sanitize_filename(cls, filename: str) -> str:
        """Return a conservative filename without path separators."""
        sanitized = re.sub(r'[\\/:*?"<>|]', "", filename)
        sanitized = sanitized.replace("..", "")
        sanitized = sanitized.lstrip(".")[:255]
        return sanitized or "unnamed"


class RateLimiter:
    """Process-local fixed-window limiter; use shared storage across workers."""

    def __init__(self, calls: int, period: int):
        if calls <= 0 or period <= 0:
            raise ValueError("calls and period must be positive")
        self.calls = calls
        self.period = period
        self.calls_made = 0
        self.start_time = time.monotonic()

    def check_rate_limit(self) -> bool:
        """Return whether this request is within the current window."""
        now = time.monotonic()
        if now - self.start_time >= self.period:
            self.calls_made = 0
            self.start_time = now

        if self.calls_made >= self.calls:
            return False

        self.calls_made += 1
        return True

    def get_remaining(self) -> int:
        """Return the number of calls remaining in this window."""
        return max(0, self.calls - self.calls_made)


class SecurityHeaders:
    """Baseline response headers; HSTS is enabled only by HTTPS deployment config."""

    HEADERS = {
        "X-Content-Type-Options": "nosniff",
        "X-Frame-Options": "DENY",
        "Referrer-Policy": "strict-origin-when-cross-origin",
        "Permissions-Policy": "camera=(), microphone=(), geolocation=()",
        "Content-Security-Policy": (
            "default-src 'self'; object-src 'none'; base-uri 'self'; "
            "frame-ancestors 'none'; form-action 'self'"
        ),
    }
