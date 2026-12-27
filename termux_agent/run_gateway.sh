#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

PROJECT_ROOT="$HOME/STAR-DEVELOPER-AI-"
cd "$PROJECT_ROOT"

ENV_FILE="${STAR_ENV_FILE:-$PROJECT_ROOT/.env}"
if [[ ! -f "$ENV_FILE" ]]; then
  echo "Missing environment file: $ENV_FILE" >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
. "$ENV_FILE"
set +a

TOKEN_VALUE="${STAR_GATEWAY_TOKEN:-}"
if [[ "${#TOKEN_VALUE}" -lt 40 ]]; then
  echo "STAR_GATEWAY_TOKEN is missing or too short." >&2
  exit 1
fi

export STAR_PROJECT_ROOT="$PROJECT_ROOT"
exec "$PROJECT_ROOT/termux_agent/.venv/bin/python" "$PROJECT_ROOT/termux_agent/secure_gateway.py"
