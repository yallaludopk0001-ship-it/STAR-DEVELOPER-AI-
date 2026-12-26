"""Restricted MCP tools for inspecting and validating STAR DEVELOPER AI on Termux.

No arbitrary shell or file-write tool is exposed.
"""
from __future__ import annotations

import os
import subprocess
from pathlib import Path

from mcp.server.fastmcp import FastMCP

mcp = FastMCP(
    "STAR DEVELOPER AI Termux Agent",
    instructions=(
        "Operate only inside the configured STAR DEVELOPER AI repository. "
        "Use the narrow inspection and validation tools. Never execute arbitrary "
        "shell commands, access secrets, or leave the repository."
    ),
)

ROOT = Path(os.environ.get("STAR_PROJECT_ROOT", "~/STAR-DEVELOPER-AI-")).expanduser().resolve()
MAX_OUTPUT = 12000
ALLOWED_PYTHON_TARGETS = {
    "backend/app/main.py",
    "backend/app/auth/jwt_auth.py",
    "backend/app/security/validator.py",
}
GRADLE_TASKS = {
    "tasks": [":app:tasks", "--all"],
    "unit_tests": [":app:testDebugUnitTest"],
    "assemble_debug": [":app:assembleDebug"],
}


def _run(args: list[str], timeout: int = 120) -> str:
    """Execute a fixed argument vector; never invoke a shell."""
    if not ROOT.is_dir():
        return f"ERROR: project directory does not exist: {ROOT}"
    safe_env = {
        "PATH": os.environ.get("PATH", ""),
        "HOME": os.environ.get("HOME", str(Path.home())),
        "TMPDIR": os.environ.get("TMPDIR", "/tmp"),
        "LANG": "C.UTF-8",
    }
    for key in ("JAVA_HOME", "ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(key):
            safe_env[key] = os.environ[key]
    try:
        completed = subprocess.run(
            args, cwd=str(ROOT), env=safe_env, stdin=subprocess.DEVNULL,
            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
            errors="replace", timeout=timeout, check=False, shell=False,
        )
        return f"exit_code={completed.returncode}\n{completed.stdout[-MAX_OUTPUT:]}"
    except subprocess.TimeoutExpired as exc:
        partial = exc.stdout or ""
        if isinstance(partial, bytes):
            partial = partial.decode("utf-8", "replace")
        return f"TIMEOUT after {timeout}s\n{str(partial)[-MAX_OUTPUT:]}"
    except OSError as exc:
        return f"EXECUTION_ERROR: {type(exc).__name__}: {exc}"


def _inside_root(path: Path) -> bool:
    try:
        path.resolve().relative_to(ROOT)
        return True
    except (OSError, ValueError):
        return False


@mcp.tool()
def project_status() -> str:
    """Show Git branch and working-tree changes."""
    return _run(["git", "status", "--short", "--branch"], timeout=20)


@mcp.tool()
def project_diff_summary() -> str:
    """Show a summary of tracked source changes; does not reveal file contents."""
    return _run(["git", "diff", "--stat"], timeout=20)


@mcp.tool()
def list_project_files(relative_directory: str = ".", max_entries: int = 80) -> str:
    """List project file paths; hidden folders and build outputs are skipped."""
    if max_entries < 1 or max_entries > 200:
        return "ERROR: max_entries must be between 1 and 200."
    base = (ROOT / relative_directory).resolve()
    if not _inside_root(base) or not base.is_dir():
        return "ERROR: directory is invalid or outside the project."
    ignored = {".git", ".gradle", ".idea", "build", "__pycache__", ".venv"}
    results: list[str] = []
    for current, dirs, files in os.walk(base):
        dirs[:] = sorted(d for d in dirs if d not in ignored and not d.startswith("."))
        for name in sorted(files):
            path = Path(current) / name
            if _inside_root(path):
                results.append(str(path.relative_to(ROOT)))
                if len(results) >= max_entries:
                    return "\n".join(results) + "\n... truncated"
    return "\n".join(results) if results else "(no files found)"


@mcp.tool()
def compile_python_target(relative_path: str) -> str:
    """Compile one explicitly allowlisted backend Python file without executing it."""
    if relative_path not in ALLOWED_PYTHON_TARGETS:
        return "ERROR: target is not on the Python compilation allowlist."
    target = (ROOT / relative_path).resolve()
    if not _inside_root(target) or not target.is_file():
        return "ERROR: target does not exist inside the repository."
    return _run(["python", "-m", "py_compile", str(target)], timeout=45)


@mcp.tool()
def run_backend_tests() -> str:
    """Run backend pytest tests if a tests directory exists."""
    tests_dir = ROOT / "backend" / "tests"
    if not tests_dir.is_dir():
        tests_dir = ROOT / "tests"
    if not tests_dir.is_dir():
        return "No backend/tests or tests directory exists; no tests were run."
    return _run(["python", "-m", "pytest", "-q", str(tests_dir)], timeout=300)


@mcp.tool()
def run_android_gradle_task(task: str) -> str:
    """Run only: tasks, unit_tests, or assemble_debug."""
    if task not in GRADLE_TASKS:
        return "ERROR: task must be one of: tasks, unit_tests, assemble_debug."
    wrapper = ROOT / "android" / "gradlew"
    if not wrapper.is_file():
        return "ERROR: android/gradlew was not found."
    if not os.access(wrapper, os.X_OK):
        return "ERROR: android/gradlew is not executable. Device owner must chmod +x it."
    timeout = 900 if task == "assemble_debug" else 600
    return _run([str(wrapper), *GRADLE_TASKS[task]], timeout=timeout)


if __name__ == "__main__":
    mcp.run(transport="stdio")
