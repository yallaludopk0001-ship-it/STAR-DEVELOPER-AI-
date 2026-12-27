# STAR DEVELOPER AI Android app

This is the Android application shell for STAR DEVELOPER AI. STAR CONNECT is an integrated screen inside the same app, not a separate application.

## Build

Open the `android` directory in Android Studio with JDK 17 and Android SDK 35, or build with the Gradle wrapper after it is added.

## STAR CONNECT (first milestone)

- Accepts a backend HTTPS base URL.
- Calls `GET /api/star-connect/status`.
- Shows the backend-reported gateway state.
- Does not store credentials, run shell commands, or claim the Termux gateway is connected unless the backend reports it.

Remote write/build/terminal actions are intentionally not implemented in this first milestone.
