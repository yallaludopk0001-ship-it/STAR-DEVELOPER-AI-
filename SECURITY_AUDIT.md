# STAR DEVELOPER AI — Initial Security Audit

Date: 2026-12-28
Base branch: feature/termux-relay
Audit branch: audit/security-review-20261228

## Scope and limitations

This is an initial static review of the repository files readable through the GitHub relay. It is not a complete security audit. No application runtime, dependency installation, automated test suite, database, or Android build was executed as part of this review. Findings below must be verified in CI before release.

## Findings

### High — Insecure default JWT signing secret
File: `backend/app/core/config.py`

`SECRET_KEY` falls back to the literal value `change-this-in-production`. If deployment omits the environment variable, tokens can be signed with a publicly known key.

Recommended remediation:
- Fail application startup in production when SECRET_KEY is missing or weak.
- Generate a high-entropy secret outside source control.
- Keep development-only defaults isolated from production configuration.

### Medium — RateLimiter references datetime without importing it
File: `backend/app/security/validator.py`

`RateLimiter.__init__` and `check_rate_limit` call `datetime.now()`, but this module does not import `datetime`. Instantiating the limiter will raise `NameError`.

Recommended remediation:
- Import `datetime` (and preferably use timezone-aware UTC timestamps).
- Add tests for initial allowance, limit exhaustion, and window reset.
- For multi-worker deployments, use a shared limiter such as Redis rather than process-local counters.

### Medium — JWT dependency ambiguity
Files: `requirements.txt`, `backend/app/auth/jwt_auth.py`

The source imports `jwt` and expects `encode`, `decode`, `ExpiredSignatureError`, and `InvalidTokenError`. The requirements file lists both `python-jose[cryptography]` and a separate distribution named `jwt`, but does not explicitly pin the commonly used `PyJWT` distribution. This creates an ambiguous import/provider combination.

Recommended remediation:
- Standardize on one JWT library.
- If keeping the current exception/API pattern, explicitly depend on a compatible PyJWT release and remove conflicting JWT packages, or migrate the module consistently to python-jose.
- Add token creation, expiry, malformed-token, and algorithm-confusion tests.

### Medium — Security headers are defined but not shown as installed
File: `backend/app/security/validator.py`

A `SecurityHeaders.HEADERS` dictionary exists, but the inspected `backend/app/main.py` does not install middleware that adds these headers to responses. The CSP also permits `unsafe-inline` and both HTTP and HTTPS script/style sources, which weakens its protection.

Recommended remediation:
- Add tested FastAPI middleware for the intended headers.
- Deploy HSTS only when HTTPS is enforced for the host and its subdomains.
- Tighten CSP to the actual dashboard asset requirements; avoid broad HTTP sources and inline scripts where possible.

### Low — Input filters are not a substitute for context-aware validation
File: `backend/app/security/validator.py`

The SQL keyword regex can reject legitimate text containing words such as SELECT or UPDATE. SQL safety should come from parameterized queries/ORM binding, not keyword blocking. XSS defenses should be applied at output/rendering boundaries with context-aware encoding and a restrictive CSP.

Recommended remediation:
- Keep validation for field formats and business rules.
- Use SQLAlchemy parameterized operations.
- Escape output appropriately and test actual rendering contexts.

## Verification still required

- Run the full pytest suite in CI.
- Run dependency vulnerability scanning and resolve actionable findings.
- Verify production configuration rejects missing/weak secrets.
- Exercise authentication and authorization endpoints, including role boundaries.
- Confirm security headers on actual HTTP responses.
- Verify path handling and project file operations against traversal and symlink cases.
- Build and test the Android app separately; this review does not establish APK/AAB build success.

## Remediation update — 2026-12-28

A remediation patch has been committed on this audit branch:
- Production configuration now refuses a missing or short JWT signing secret unless explicit DEBUG mode is enabled.
- The rate limiter now uses monotonic time, validates its configuration, and has focused tests.
- Baseline response security headers are installed by FastAPI middleware; HSTS is opt-in for HTTPS deployments.
- JWT dependencies are standardized on PyJWT, matching the existing `jwt.encode` / `jwt.decode` API.
- Added `tests/test_security_basics.py`.

## Remaining verification

The changes have been committed to the audit branch, but the test suite, dependency audit, live HTTP header checks, and Android build have not yet been executed. The rate limiter remains process-local and is not suitable as a shared limit across multiple workers. Review CSP compatibility with the actual frontend/docs before production rollout. Set a strong random `SECRET_KEY` in deployment configuration before starting with DEBUG disabled.

Do not treat the project as fully security-audited or release-ready until CI and runtime verification pass.
