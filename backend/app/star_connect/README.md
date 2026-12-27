# STAR CONNECT (integrated module)

STAR CONNECT is an internal feature of the existing STAR DEVELOPER AI backend. It is not a separate Android application, package, launcher, or repository.

## Current scope

- GET /api/star-connect/status reports not_configured until an authenticated MCP handshake is verified.
- GET /api/star-connect/security publishes the security contract.
- No credentials are accepted or returned by these endpoints.
- No arbitrary shell execution is implemented.

## Next integration work

1. Add a STAR CONNECT screen to the existing Android app navigation once its source is present in this repository.
2. Configure a supported authenticated HTTPS MCP transport.
3. Add project-scoped read tools first; add writes only with explicit approval.
4. Test authentication, scope enforcement, path traversal, and approval.
5. Verify an MCP client can list and invoke tools before reporting connected.

The current main branch contains the FastAPI backend but does not contain the Android app source or a React frontend. This commit integrates the backend module only; the in-app UI is not yet complete.
