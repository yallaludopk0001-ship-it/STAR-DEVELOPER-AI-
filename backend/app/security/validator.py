"""STAR DEVELOPER AI - Input Validation and Security"""

import re
import hashlib
import base64
from typing import Any, Optional
from pydantic import validator, root_validator

class InputValidator:
    """Input validation utilities."""
    
    # SQL injection patterns
    SQL_PATTERNS = [
        r"(?i)\b(DROP|DELETE|INSERT|UPDATE|SELECT|ALTER|CREATE|TRUNCATE)\b",
        r"(?i)\b(UNION|EXEC|EXECUTE|SCRIPT)\b",
        r"(?i)(\b--|\/\*|\*\/)",  # SQL comments
    ]
    
    # XSS patterns
    XSS_PATTERNS = [
        r"(?i)(<script[^>]*>.*?</script>)",
        r"(?i)(onload|onerror|onfocus|onblur)\s*=",
        r"(?i)(javascript:|vbscript:|data:text/html)",
        r"(?i)(<iframe|<frame|<meta)",
    ]
    
    # Path traversal patterns
    PATH_PATTERNS = [
        r"\.\.",
        r"\betc\b.*passwd",
        r"\betc\b.*shadow",
    ]
    
    @classmethod
    def validate_no_sql_injection(cls, value: str) -> str:
        """Validate input doesn't contain SQL injection patterns."""
        for pattern in cls.SQL_PATTERNS:
            if re.search(pattern, value):
                raise ValueError(f"Potential SQL injection detected: {pattern}")
        return value
    
    @classmethod
    def validate_no_xss(cls, value: str) -> str:
        """Validate input doesn't contain XSS patterns."""
        for pattern in cls.XSS_PATTERNS:
            if re.search(pattern, value):
                raise ValueError(f"Potential XSS detected: {pattern}")
        return value
    
    @classmethod
    def validate_no_path_traversal(cls, value: str) -> str:
        """Validate input doesn't contain path traversal patterns."""
        for pattern in cls.PATH_PATTERNS:
            if re.search(pattern, value):
                raise ValueError(f"Potential path traversal detected: {pattern}")
        return value
    
    @classmethod
    def sanitize_filename(cls, filename: str) -> str:
        """Sanitize filename to prevent path traversal and injection."""
        # Remove path separators and traversal
        sanitized = re.sub(r'[\\/:*?"<>|]', '', filename)
        sanitized = re.sub(r'\.\.', '', sanitized)
        sanitized = re.sub(r'^\.\/', '', sanitized)
        # Limit length
        sanitized = sanitized[:255]
        return sanitized or "unnamed"


class RateLimiter:
    """Simple rate limiter for API endpoints."""
    
    def __init__(self, calls: int, period: int):
        self.calls = calls
        self.period = period
        self.calls_made = 0
        self.start_time = datetime.now()
    
    def check_rate_limit(self) -> bool:
        """Check if within rate limit."""
        now = datetime.now()
        elapsed = (now - self.start_time).total_seconds()
        
        if elapsed >= self.period:
            # Reset counter
            self.calls_made = 0
            self.start_time = now
        
        if self.calls_made >= self.calls:
            return False
        
        self.calls_made += 1
        return True
    
    def get_remaining(self) -> int:
        """Get remaining calls."""
        return max(0, self.calls - self.calls_made)


class SecurityHeaders:
    """Security headers for HTTP responses."""
    
    HEADERS = {
        "X-Content-Type-Options": "nosniff",
        "X-Frame-Options": "DENY",
        "X-XSS-Protection": "1; mode=block",
        "Strict-Transport-Security": "max-age=31536000; includeSubDomains",
        "Content-Security-Policy": "default-src 'self'; script-src 'self' 'unsafe-inline' https: http:; style-src 'self' 'unsafe-inline' https: http:",
    }