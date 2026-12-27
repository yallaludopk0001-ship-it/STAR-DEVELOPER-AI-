"""GitHub issue-queue relay for the STAR DEVELOPER AI Termux agent.

Only fixed, read-only project inspection tasks are supported in this first version.
No arbitrary shell commands, writes, builds, or test execution are accepted.
"""
from __future__ import annotations

import json
import os
import subprocess
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

API = "https://api.github.com"
PROTOCOL = "STAR_RELAY_V1"
TASKS = {"project_status", "project_diff_summary", "list_project_files"}
MAX_OUTPUT = 12_000


def log(message: str) -> None:
    print(f"[star-github-relay] {message}", flush=True)


def token_value() -> str:
    token = os.environ.get("STAR_RELAY_GITHUB_TOKEN", "").strip()
    if token:
        return token
    try:
        result = subprocess.run(
            ["gh", "auth", "token"], check=True, capture_output=True,
            text=True, timeout=10, shell=False,
        )
        return result.stdout.strip()
    except Exception as exc:
        raise RuntimeError("No GitHub token. Set STAR_RELAY_GITHUB_TOKEN or sign in with gh.") from exc


class GitHub:
    def __init__(self, repo: str, token: str):
        self.repo = repo
        self.token = token

    def request(self, method: str, path: str, payload=None):
        data = None if payload is None else json.dumps(payload).encode()
        req = urllib.request.Request(
            API + path, data=data, method=method,
            headers={
                "Authorization": f"Bearer {self.token}",
                "Accept": "application/vnd.github+json",
                "X-GitHub-Api-Version": "2022-11-28",
                "Content-Type": "application/json",
                "User-Agent": "STAR-DEVELOPER-AI-Termux-Relay",
            },
        )
        try:
            with urllib.request.urlopen(req, timeout=20) as response:
                raw = response.read(1_000_000)
                return json.loads(raw.decode()) if raw else {}
        except urllib.error.HTTPError as exc:
            detail = exc.read(1000).decode(errors="replace")
            raise RuntimeError(f"GitHub API HTTP {exc.code}: {detail}") from exc

    def open_issues(self):
        query = urllib.parse.urlencode({"state": "open", "per_page": 100, "sort": "created", "direction": "asc"})
        items = self.request("GET", f"/repos/{self.repo}/issues?{query}")
        return [x for x in items if "pull_request" not in x and x.get("title", "").startswith("STAR-RELAY:")]

    def comment(self, number: int, body: str):
        return self.request("POST", f"/repos/{self.repo}/issues/{number}/comments", {"body": body})

    def close(self, number: int):
        return self.request("PATCH", f"/repos/{self.repo}/issues/{number}", {"state": "closed"})


def git(root: Path, *args: str) -> str:
    result = subprocess.run(
        ["git", "-C", str(root), *args], capture_output=True, text=True,
        timeout=15, shell=False,
    )
    if result.returncode:
        raise RuntimeError(result.stderr.strip() or "git command failed")
    return result.stdout.strip()


def run_task(task: str, root: Path) -> str:
    if task not in TASKS:
        raise ValueError("Task is not allowlisted. Supported: " + ", ".join(sorted(TASKS)))
    if task == "project_status":
        branch = git(root, "rev-parse", "--abbrev-ref", "HEAD")
        status = git(root, "status", "--short") or "(clean)"
        commit = git(root, "rev-parse", "--short", "HEAD")
        return f"branch: {branch}\ncommit: {commit}\nworking tree:\n{status}"
    if task == "project_diff_summary":
        diff = git(root, "diff", "--stat") or "(no unstaged diff)"
        staged = git(root, "diff", "--cached", "--stat") or "(no staged diff)"
        return f"unstaged:\n{diff}\nstaged:\n{staged}"
    files = []
    ignored = {".git", ".venv", "venv", "__pycache__", "node_modules", ".gradle", "build"}
    for path in root.rglob("*"):
        if any(part in ignored for part in path.parts):
            continue
        if path.is_file() and not path.is_symlink():
            files.append(path.relative_to(root).as_posix())
            if len(files) >= 200:
                break
    return "\n".join(files) if files else "(no files found)"


def parse_task(issue: dict) -> str:
    body = (issue.get("body") or "").strip()
    try:
        request = json.loads(body)
    except Exception as exc:
        raise ValueError("Issue body must be raw JSON protocol request.") from exc
    if not isinstance(request, dict) or request.get("protocol") != PROTOCOL:
        raise ValueError("Missing STAR_RELAY_V1 protocol marker.")
    task = request.get("task")
    if not isinstance(task, str) or task not in TASKS:
        raise ValueError("Unsupported task.")
    return task


def main():
    repo = os.environ.get("STAR_RELAY_REPOSITORY", "").strip()
    root = Path(os.environ.get("STAR_RELAY_PROJECT_ROOT", str(Path(__file__).resolve().parents[1]))).expanduser().resolve()
    if not repo or "/" not in repo:
        raise SystemExit("Set STAR_RELAY_REPOSITORY=owner/repository.")
    if not (root / ".git").exists():
        raise SystemExit(f"Project root is not a Git repository: {root}")
    api = GitHub(repo, token_value())
    log(f"polling {repo}; project root={root}")
    while True:
        try:
            for issue in api.open_issues():
                number = int(issue["number"])
                try:
                    task = parse_task(issue)
                    result = run_task(task, root)
                    response = {"protocol": PROTOCOL, "status": "success", "task": task, "result": result[:MAX_OUTPUT]}
                except Exception as exc:
                    response = {"protocol": PROTOCOL, "status": "error", "message": str(exc)[:1000]}
                api.comment(number, "STAR RELAY RESULT\n\n\x60\x60\x60json\n" + json.dumps(response, ensure_ascii=False, indent=2) + "\n\x60\x60\x60")
                api.close(number)
                log(f"processed issue #{number}: {response['status']}")
        except Exception as exc:
            log(f"poll failed: {exc}")
        time.sleep(max(15, int(os.environ.get("STAR_RELAY_POLL_SECONDS", "25"))))


if __name__ == "__main__":
    main()
