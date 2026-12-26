"""Outbound HTTPS polling client for the STAR DEVELOPER AI task relay.

Only fixed actions are executable. Test/build actions require local approval.
"""
from __future__ import annotations

import argparse
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid
from pathlib import Path
from urllib.parse import quote

ROOT = Path(os.environ.get("STAR_PROJECT_ROOT", "~/STAR-DEVELOPER-AI-")).expanduser().resolve()
BASE_URL = os.environ.get("STAR_REMOTE_AGENT_URL", "").rstrip("/")
TOKEN = os.environ.get("REMOTE_AGENT_TOKEN", "")
MAX_OUTPUT = 12000
HEARTBEAT_INTERVAL = 30

PYTHON_TARGETS = {
    "backend/app/main.py",
    "backend/app/auth/jwt_auth.py",
    "backend/app/security/validator.py",
}
APPROVAL_ACTIONS = {
    "run_backend_tests", "gradle_tasks",
    "gradle_unit_tests", "gradle_assemble_debug",
}
GRADLE_TASKS = {
    "gradle_tasks": [":app:tasks", "--all"],
    "gradle_unit_tests": [":app:testDebugUnitTest"],
    "gradle_assemble_debug": [":app:assembleDebug"],
}


def load_agent_id() -> str:
    configured = os.environ.get("STAR_REMOTE_AGENT_ID")
    if configured:
        return str(uuid.UUID(configured))
    identity_file = Path.home() / ".config" / "star-developer-ai" / "agent-id"
    identity_file.parent.mkdir(parents=True, exist_ok=True)
    try:
        agent_id = str(uuid.UUID(identity_file.read_text().strip()))
    except (FileNotFoundError, ValueError):
        agent_id = str(uuid.uuid4())
        identity_file.write_text(agent_id + "\n")
    try:
        identity_file.chmod(0o600)
    except OSError:
        pass
    return agent_id


AGENT_ID = load_agent_id()


def api(method: str, path: str, body: dict | None = None) -> dict:
    data = None if body is None else json.dumps(body).encode("utf-8")
    request = urllib.request.Request(
        BASE_URL + path,
        data=data,
        method=method,
        headers={
            "X-Remote-Agent-Token": TOKEN,
            "X-Remote-Agent-ID": AGENT_ID,
            "Content-Type": "application/json",
            "Accept": "application/json",
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=25) as response:
            raw = response.read(1024 * 1024).decode("utf-8")
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as exc:
        detail = exc.read(2000).decode("utf-8", "replace")
        raise RuntimeError(f"Relay returned HTTP {exc.code}: {detail}") from None
    except urllib.error.URLError as exc:
        raise RuntimeError(f"Relay connection failed: {exc.reason}") from None


def heartbeat() -> None:
    api("POST", "/api/v1/remote-agent/agents/heartbeat", {
        "app_version": "1.1",
        "device_name": os.environ.get("STAR_AGENT_DEVICE_NAME", "Termux device"),
    })


def inside_root(path: Path) -> bool:
    try:
        path.resolve().relative_to(ROOT)
        return True
    except (OSError, ValueError):
        return False


def run_fixed(args: list[str], timeout: int = 120) -> str:
    env = {
        "PATH": os.environ.get("PATH", ""),
        "HOME": os.environ.get("HOME", str(Path.home())),
        "TMPDIR": os.environ.get("TMPDIR", "/tmp"),
        "LANG": "C.UTF-8",
    }
    for key in ("JAVA_HOME", "ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(key):
            env[key] = os.environ[key]
    result = subprocess.run(
        args, cwd=str(ROOT), env=env, stdin=subprocess.DEVNULL,
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
        errors="replace", timeout=timeout, check=False, shell=False,
    )
    return f"exit_code={result.returncode}\n{result.stdout[-MAX_OUTPUT:]}"


def execute(task: dict) -> tuple[str, str]:
    action = task.get("action")
    payload = task.get("payload") or {}
    if not ROOT.is_dir():
        return "failed", f"Project directory not found: {ROOT}"
    try:
        if action in APPROVAL_ACTIONS:
            print(f"\nRemote task requests: {action}")
            answer = input("Approve this command on this device? Type YES: ").strip()
            if answer != "YES":
                return "failed", "Locally rejected by device owner."

        if action == "project_status":
            output = run_fixed(["git", "status", "--short", "--branch"], 20)
        elif action == "project_diff_summary":
            output = run_fixed(["git", "diff", "--stat"], 20)
        elif action == "list_project_files":
            relative = payload.get("relative_directory", ".")
            base = (ROOT / relative).resolve()
            if not inside_root(base) or not base.is_dir():
                return "failed", "Invalid directory or path outside project."
            ignored = {".git", ".gradle", ".idea", "build", "__pycache__", ".venv"}
            entries = []
            for current, dirs, names in os.walk(base):
                dirs[:] = sorted(d for d in dirs if d not in ignored and not d.startswith("."))
                for name in sorted(names):
                    path = Path(current) / name
                    if inside_root(path):
                        entries.append(str(path.relative_to(ROOT)))
                        if len(entries) >= 200:
                            break
                if len(entries) >= 200:
                    break
            output = "\n".join(entries) if entries else "(no files found)"
        elif action == "compile_python_target":
            relative = payload.get("relative_path", "")
            if relative not in PYTHON_TARGETS:
                return "failed", "Python target is not allowlisted."
            target = (ROOT / relative).resolve()
            if not inside_root(target) or not target.is_file():
                return "failed", "Target does not exist inside project."
            output = run_fixed(["python", "-m", "py_compile", str(target)], 45)
        elif action == "run_backend_tests":
            tests = ROOT / "backend" / "tests"
            if not tests.is_dir():
                tests = ROOT / "tests"
            if not tests.is_dir():
                return "failed", "No backend/tests or tests directory exists."
            output = run_fixed(["python", "-m", "pytest", "-q", str(tests)], 300)
        elif action in GRADLE_TASKS:
            wrapper = ROOT / "android" / "gradlew"
            if not wrapper.is_file() or not os.access(wrapper, os.X_OK):
                return "failed", "android/gradlew missing or not executable."
            timeout = 900 if action == "gradle_assemble_debug" else 600
            output = run_fixed([str(wrapper), *GRADLE_TASKS[action]], timeout)
        else:
            return "failed", "Unknown action; no command was executed."

        status = "succeeded" if output.startswith("exit_code=0") else "failed"
        return status, output
    except subprocess.TimeoutExpired:
        return "failed", "Command timed out."
    except Exception as exc:
        return "failed", f"Agent error: {type(exc).__name__}: {exc}"


def main() -> int:
    parser = argparse.ArgumentParser(description="STAR DEVELOPER AI outbound Termux agent")
    parser.add_argument("--poll-interval", type=int, default=5)
    parser.add_argument("--once", action="store_true", help="Poll and process at most one task")
    args = parser.parse_args()

    if not BASE_URL or not TOKEN:
        print("Set STAR_REMOTE_AGENT_URL and REMOTE_AGENT_TOKEN first.", file=sys.stderr)
        return 2
    if not BASE_URL.startswith("https://") and not BASE_URL.startswith("http://127.0.0.1"):
        print("Relay URL must use HTTPS (HTTP is allowed only for localhost testing).", file=sys.stderr)
        return 2
    if len(TOKEN) < 32:
        print("REMOTE_AGENT_TOKEN must contain at least 32 characters.", file=sys.stderr)
        return 2
    if not ROOT.is_dir():
        print(f"Project directory not found: {ROOT}", file=sys.stderr)
        return 2

    print(f"STAR Termux Agent {AGENT_ID} connected to {BASE_URL}")
    print("Polling outbound only. Press Ctrl+C to stop.")
    last_heartbeat = 0.0
    while True:
        try:
            now = time.monotonic()
            if now - last_heartbeat >= HEARTBEAT_INTERVAL:
                heartbeat()
                last_heartbeat = now

            response = api("GET", "/api/v1/remote-agent/tasks/next")
            task = response.get("task")
            if task:
                print(f"Received task {task.get('task_id')} ({task.get('action')})")
                status, output = execute(task)
                result = {
                    "status": status,
                    "result": output if status == "succeeded" else "",
                    "error": output if status == "failed" else "",
                }
                api(
                    "POST",
                    "/api/v1/remote-agent/tasks/" + quote(task["task_id"], safe="") + "/result",
                    result,
                )
                print(f"Task {task['task_id']}: {status}")
                if args.once:
                    return 0 if status == "succeeded" else 1
            elif args.once:
                print("No queued tasks.")
                return 0
            else:
                time.sleep(max(2, min(args.poll_interval, 60)))
        except KeyboardInterrupt:
            print("\nAgent stopped.")
            return 0
        except Exception as exc:
            print(f"Relay/agent error: {exc}", file=sys.stderr)
            if args.once:
                return 1
            time.sleep(max(5, min(args.poll_interval * 2, 60)))


if __name__ == "__main__":
    raise SystemExit(main())
