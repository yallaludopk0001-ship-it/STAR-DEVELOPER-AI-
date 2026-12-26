# STAR DEVELOPER AI — Termux Agent

This is a restricted MCP development agent, not a remote shell.

## Capabilities

- Read Git status and diff summary.
- List project file paths.
- Compile three explicitly allowlisted Python files.
- Run the existing backend pytest directory, if present.
- Run only three fixed Android Gradle task groups: task listing, unit tests, and debug APK assembly.

It does not expose arbitrary shell execution, arbitrary file editing, deletion, package installation, API keys, or commands outside the project directory.

## Install on Termux

From the repository root:

    python -m pip install -r termux_agent/requirements.txt
    export STAR_PROJECT_ROOT="$HOME/STAR-DEVELOPER-AI-"
    python termux_agent/server.py

The server uses MCP stdio. Keep stdout reserved for protocol messages.

## Connection limitation

Running this server locally does not make it reachable from ChatGPT by itself. ChatGPT requires a supported remote MCP connection or Secure MCP Tunnel. Custom MCP app availability depends on the ChatGPT workspace/account; current documentation lists Business and Enterprise/Edu on ChatGPT web. A local MCP server is not directly reachable from ChatGPT.

Do not expose this process through an unauthenticated public tunnel. Use only an officially supported, authenticated Secure MCP Tunnel or a separately reviewed HTTPS deployment with strong authentication.

## Safety model

The agent resolves STAR_PROJECT_ROOT once at startup and uses fixed subprocess argument arrays with shell=False. It inherits only a small environment allowlist and truncates output. The Python compile tool accepts only three exact paths. Gradle accepts only fixed task groups.

Build/test operations can consume battery, storage, network bandwidth, and data. Invoke them deliberately.
