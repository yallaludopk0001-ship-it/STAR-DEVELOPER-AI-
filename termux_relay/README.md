# STAR DEVELOPER AI — Termux Relay (read-only prototype)

This module provides an indirect ChatGPT ↔ GitHub ↔ Termux relay. It is **not**
a native MCP connection. ChatGPT places a structured JSON request in the
private repository; the Termux worker polls it and writes a result JSON file.

## Security boundary

The first prototype is intentionally read-only. Supported actions:

- `health`
- `git_status`
- `list_dir`
- `read_file` (UTF-8 text, max 12 KB)

It does **not** accept shell commands, arbitrary executable names, file writes,
deletes, package installs, or project builds. Paths are confined to one
explicitly configured project root. Requests expire after 15 minutes.
Do not expose a GitHub token in chat, logs, screenshots, or repository files.

## Termux setup

Install Python and GitHub API client dependency:

```sh
pkg update
pkg install python git
python -m pip install requests
```

Set environment variables in a private local shell profile (do not commit it):

```sh
export STAR_RELAY_GITHUB_TOKEN='YOUR_FINE_GRAINED_TOKEN'
export STAR_RELAY_PROJECT_ROOT="$HOME/star-pos-enterprise"
export STAR_RELAY_REPOSITORY='yallaludopk0001-ship-it/STAR-DEVELOPER-AI-'
export STAR_RELAY_BRANCH='feature/termux-relay'
```

The fine-grained token should be limited to this private repository with
Contents: Read and write. Do not grant administration, Actions, or workflow
permissions. Prefer a dedicated token and revoke it if exposed.

Start from the repository root:

```sh
python -m termux_relay.worker
```

Stop with Ctrl+C. The worker polls every 15 seconds by default.

## Queue protocol

ChatGPT creates:

`termux_relay/queue/REQUEST_ID.json`

Example:

```json
{
  "id": "req_20261227_001",
  "action": "git_status",
  "created_at": "2026-12-27T18:00:00Z"
}
```

The worker creates:

`termux_relay/results/REQUEST_ID.json`

Allowed request fields are `id`, `action`, optional `path`, and
`created_at`. Request IDs must be 8–64 characters from letters, digits,
underscore, and hyphen. The result file is the completion marker.

## Current limitations

- This is a prototype, not a production security review.
- The worker requires outbound internet access and a GitHub token.
- A compromised repository writer could enqueue allowed read requests; keep
  repository access restricted.
- Result files and queue files are retained in Git history. Do not request
  secrets, private keys, environment files, databases, or other sensitive files.
- Writes and command execution require a separate design with explicit
  approval, stronger authentication, audit records, and tests.
