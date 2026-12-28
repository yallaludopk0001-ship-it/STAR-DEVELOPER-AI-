#!/data/data/com.termux/files/usr/bin/bash
set -eu
CONFIG="$HOME/.config/star-relay/env"
if [ ! -f "$CONFIG" ]; then
  echo "STAR relay is not configured. Create $CONFIG with STAR_REMOTE_AGENT_URL and REMOTE_AGENT_TOKEN."
  exit 2
fi
set -a
. "$CONFIG"
set +a
PROJECT_ROOT="${STAR_RELAY_PROJECT_ROOT:-$HOME/star-key/STAR-DEVELOPER-AI-}"
export STAR_PROJECT_ROOT="$PROJECT_ROOT"
: "${STAR_REMOTE_AGENT_URL:?STAR_REMOTE_AGENT_URL is missing}"
: "${REMOTE_AGENT_TOKEN:?REMOTE_AGENT_TOKEN is missing}"
PYTHON="$PROJECT_ROOT/termux_agent/.venv/bin/python"
WORKER="$PROJECT_ROOT/termux_agent/relay_client.py"
if [ ! -x "$PYTHON" ] || [ ! -f "$WORKER" ]; then
  echo "Worker environment missing; one-time Termux installation is required."
  exit 2
fi
exec "$PYTHON" "$WORKER" --poll-interval 5
