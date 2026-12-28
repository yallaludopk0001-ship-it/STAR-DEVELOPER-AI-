# STAR DEVELOPER AI — Built-in Development Environment

## Product decision

STAR DEVELOPER AI will provide an in-app development environment. Users should not need to install the separate Termux app, enable Termux external-app permissions, paste shell commands, or create Termux configuration files.

This is **not** a promise to silently install the Termux Android application. Android apps cannot safely or reliably install another application and its package manager into their private sandbox. The supported design is an app-owned runtime.

## User experience

1. User installs STAR DEVELOPER AI.
2. On first opening Developer Tools, the app checks CPU architecture, Android version, free storage, and runtime state.
3. The app explains the required download size and asks for the user's approval before downloading large components.
4. The app downloads and verifies signed/checksummed runtime bundles, then installs them into its private app storage.
5. The app shows a ready state and exposes the built-in terminal, project workspace, Git, language runtimes, tests, and build tools.
6. Updates are incremental and preserve project files.

No terminal commands or manual environment variables should be required from the user.

## Runtime layers

- **Base layer:** app-owned command runner and workspace, with strict process timeouts, output limits, cancellation, and project-root confinement.
- **Portable tools:** Git is being integrated first through the pure-Java JGit library inside the APK, so basic Git repository operations do not need a shell binary. Native toolchains and language runtimes still require separately published, versioned, architecture-specific bundles.
- **Android build layer:** Android SDK command-line/build components and a compatible JDK/Gradle toolchain. These are large downloads and must be installed only after storage checks and explicit confirmation.
- **Backend layer:** the existing AI backend remains a separately configurable service. A local runtime does not automatically replace remote AI model inference.
- **GitHub layer:** OAuth/device authorization with narrowly scoped access; never ask users to paste access tokens into chat or logs.

## Multi-device behavior

Each phone can install and run its own local environment. Projects can be synchronized through GitHub. If one phone must remotely control another phone's local build environment while the devices are on different networks, a secure pairing/relay service is still required; an app-local runtime alone cannot expose one phone to another over the internet.

## Android constraints and security

- Android application sandboxing means an APK cannot simply inherit Termux's package manager or filesystem.
- Do not use root access or arbitrary shell commands from AI-generated text.
- Run build and project operations in a dedicated app-private workspace with an explicit command allowlist, path validation, timeouts, and user-visible approval for destructive actions.
- Verify every downloaded archive against a pinned SHA-256 digest and reject path traversal during extraction.
- Never bundle API keys, GitHub credentials, signing keys, or user secrets in the APK.
- Keep the APK small; download large toolchains on demand and show the estimated size first.
- Support at least arm64-v8a first (the current primary device architecture), then add other ABIs after testing.

## Delivery phases

### Phase 1 — App foundation (in progress)
- [x] Add a built-in Development Environment screen with runtime status and architecture/storage checks.
- [x] Add the app-owned workspace preparation action.
- [x] Add a checksum-gated ZIP installer framework with bounded download/extraction and path traversal checks.
- [x] Add the first in-app Git integration using JGit, with workspace-confined clone and status operations.
- [ ] Add user-facing Git controls and test them on Android devices.
- [ ] Add the restricted command execution interface; do not expose an unrestricted AI shell.
- [ ] Remove the Termux dependency from the normal flow only after equivalent local build capability is implemented and verified.

### Phase 2 — Toolchain delivery
- [ ] Publish reproducible, versioned, architecture-specific runtime bundles with independently verified checksums.
- [x] Add the initial checksum verification and safe extraction framework; resumable downloads, rollback, and incremental updates remain outstanding.
- [x] Integrate the initial JGit library; a native Git executable/runtime bundle is not yet published.
- [ ] Integrate the first supported language runtime.

### Phase 3 — Android builds
- Deliver a compatible JDK, Gradle, and Android SDK build toolchain on demand.
- Validate APK builds on supported Android versions and low-storage devices.
- Keep the build process cancellable and report artifacts and logs.

### Phase 4 — AI workflows and multi-device
- Connect the AI project agent to the restricted local command interface.
- Add GitHub project sync and secure device pairing for remote control when requested.
- Add device revocation, authentication, audit logs, and per-device permissions.

## Acceptance criteria

- A clean install does not require Termux or Termux settings.
- The app clearly reports required storage and download size before installation.
- Runtime bundles are verified before use.
- The terminal cannot escape the app-owned workspace or execute unapproved destructive operations.
- Project files survive app updates.
- Build capability is not advertised as ready until the required JDK, Gradle, and Android SDK components are installed and a real test build passes.
