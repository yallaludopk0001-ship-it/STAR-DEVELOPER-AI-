# STAR CONNECT AI

STAR CONNECT AI is the Android-side connection manager for the existing STAR DEVELOPER AI Termux gateway.

## Current MVP

- Android Compose dashboard.
- Stores the MCP endpoint and bearer token encrypted with an AES-GCM key held in Android Keystore.
- Tests MCP Streamable HTTP initialization and calls `tools/list`.
- Restricts non-local endpoints to HTTPS.
- Does not execute arbitrary shell commands or expose project files itself.

## Important connection boundary

The Android app is an MCP client for testing/managing the Termux gateway. It does **not** automatically attach this Android app to the current ChatGPT conversation. For ChatGPT to call the gateway, the gateway must be reachable through a stable HTTPS endpoint and then explicitly configured as a remote MCP connector in a ChatGPT surface/account that supports that capability. Do not assume an ordinary chat can access an arbitrary phone app.

## Build

From the repository root:

```bash
cd android
gradle assembleDebug
```

The APK is produced at `android/app/build/outputs/apk/debug/app-debug.apk`.

## Termux gateway

Keep the existing gateway bound to `127.0.0.1`. Load the secret into the process environment without printing it, then run the gateway. Example (adjust the env-file path to the one already used on the device):

```bash
cd ~/STAR-DEVELOPER-AI-
set -a
. ./.env
set +a
export STAR_PROJECT_ROOT="$HOME/STAR-DEVELOPER-AI-"
termux_agent/.venv/bin/python termux_agent/secure_gateway.py
```

Do not commit `.env`, bearer tokens, tunnel credentials, or private keys. Never expose the gateway directly on `0.0.0.0`. For remote access, use an authenticated HTTPS tunnel/reverse proxy that forwards to `127.0.0.1:8765`, and rotate the gateway token if it may have been exposed.

## Scope and next steps

The current gateway exposes read-only project status, diff summary, and file listing tools. File editing and command execution are intentionally not implemented in this MVP. Add those only as narrowly allowlisted operations with explicit on-device approval and audit logging.
