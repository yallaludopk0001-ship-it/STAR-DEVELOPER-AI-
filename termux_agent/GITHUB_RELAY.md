# GitHub-to-Termux relay (read-only first milestone)

This relay uses GitHub Issues as a queue. ChatGPT (through the connected GitHub integration) can create a request issue and read the result comment. A Termux worker makes outbound HTTPS requests to GitHub, so no public inbound port or Cloudflare tunnel is needed.

## Termux setup

The worker requires Python 3, Git, and an authenticated GitHub CLI session (or a token stored privately in the environment). Do not commit tokens or paste them into chat.

Set:
- `STAR_RELAY_REPOSITORY=owner/repository`
- `STAR_RELAY_PROJECT_ROOT=/absolute/path/to/STAR-DEVELOPER-AI-`
- optionally `STAR_RELAY_POLL_SECONDS=25`

Authentication is read from `STAR_RELAY_GITHUB_TOKEN`, or from the fixed command `gh auth token`. The token must have Issues read/write access to this repository.

Start with:
```sh
python -m termux_agent.github_relay
```

## Request protocol

Create an open issue titled `STAR-RELAY: project_status` with this exact raw JSON body:

```json
{"protocol":"STAR_RELAY_V1","task":"project_status"}
```

Supported tasks:
- `project_status`
- `project_diff_summary`
- `list_project_files`

The worker posts a JSON result comment and closes the issue after processing.

## Security boundary

- The worker accepts only the three fixed read-only tasks above.
- It never runs arbitrary shell text or accepts paths/commands from issue bodies.
- Git calls use fixed argument arrays with `shell=False`.
- No file contents, environment variables, or secrets are returned.
- Builds, tests, writes, and file edits are intentionally disabled in this milestone.
- Treat anyone with permission to create issues in this repository as able to request the listed read-only information. Use a private repository and a least-privilege token.
