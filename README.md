# Muse Profiles

A personal Android app that keeps up to 10 Muse accounts in fully isolated
WebView profiles on one phone. Each profile has its own storage and login
session (separate process + its own WebView data directory). You log in
manually inside each profile; sessions stay on-device.

The app contains no cookie/session extraction or export, no account pooling,
no automatic rotation, and no analytics. Its only network traffic is the
WebViews loading https://muse.ai.

Builds run on GitHub Actions (`.github/workflows/build.yml`); each successful
build publishes its debug APK to a GitHub release on this repo.
