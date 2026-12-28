# STAR DEVELOPER AI — Termux Remote Agent

The remote agent uses an outbound-only polling model. The phone initiates HTTPS requests to the relay; no inbound shell port is opened on the phone.

## Components

- `server.py`: restricted local MCP tools for a directly connected MCP client.
- `relay_client.py`: outbound polling worker for a deployed STAR backend relay.
- `backend/app/remote_agent.py`: authenticated task queue API.

## Relay configuration

Set two different random secrets, each at least 32 characters:

- `REMOTE_AGENT_TOKEN`: used only by the paired Termux agent to claim and submit tasks.
- `REMOTE_AGENT_ADMIN_TOKEN`: used by the trusted controller to enqueue tasks and read results.

Never commit these values, paste them into chat, or reuse your AI-provider API keys. Store them as server environment variables. The relay must be deployed behind HTTPS with valid TLS. Do not expose a local backend or an unauthenticated tunnel.

The backend creates `backend/app/data/remote_agent.sqlite3` by default. Keep this file persistent and back it up; do not place it in Git.

## Termux setup

From the project root:

    python -m venv termux_agent/.venv
    termux_agent/.venv/bin/python -m pip install -r termux_agent/requirements.txt

For local MCP mode:

    export STAR_PROJECT_ROOT="$HOME/STAR-DEVELOPER-AI-"
    termux_agent/.venv/bin/python termux_agent/server.py

For relay mode, create `~/.config/star-relay/env` once with these private values:

    STAR_RELAY_PROJECT_ROOT="$HOME/star-key/STAR-DEVELOPER-AI-"
    STAR_REMOTE_AGENT_URL="https://YOUR-HTTPS-RELAY-HOST"
    REMOTE_AGENT_TOKEN="YOUR_DEVICE_TOKEN"

Then allow external apps once in Termux (`~/.termux/termux.properties`:
`allow-external-apps=true`) and reload Termux settings. In STAR DEVELOPER AI,
tap **CONNECT TERMUX**; the app starts `termux_agent/start_worker.sh` through
Termux RUN_COMMAND. Keep the env file private and never commit it.

Use `--once` to poll once and exit.

## Allowed actions

- Git status and diff summary.
- Project file path listing.
- Python compile for three exact backend files.
- Existing backend pytest suite.
- Fixed Android Gradle task listing, unit tests, and debug APK assembly.

No arbitrary shell command, file write, delete, or package installation is accepted. The authenticated controller queues only allowlisted actions and the paired device authenticates with its separate device token. Gradle/test actions can run in the background without an interactive Termux prompt. All subprocess calls use argument arrays and `shell=False`.

## Current limitation

The API and polling client are code components; they are not a public deployment by themselves. Before a real remote session, deploy the backend securely, set both secrets on the server, set the device token on Termux, and validate the connection. ChatGPT still needs a supported connector/tool integration to enqueue tasks directly; merely running the phone agent does not grant ChatGPT network access to it.
