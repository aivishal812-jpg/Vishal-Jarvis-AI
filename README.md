<div align="center">

[![Built by a Class 12 Student](https://img.shields.io/badge/Built%20by-a%20Class%2012%20Student-0d9488?style=for-the-badge)](https://github.com/aivishal812-jpg)

### **Vishal Jarvis — Built by a Class 12 Student**  
*Hi, I am Vishal, and I made this.*

---

# VJ — Android AI Assistant

**A native-first, Bengali-and-English Android AI assistant powered by Google Gemini.**  
Real-time full-duplex voice, live camera vision, ongoing call UI with HyperIsland support, multi-agent task execution, and deep device automation.

[![Latest Release](https://img.shields.io/github/v/release/aivishal812-jpg/Vishal-Jarvis-AI?style=flat-square&color=0d9488)](https://github.com/aivishal812-jpg/Vishal-Jarvis-AI/releases/latest)
[![Build Android APK](https://img.shields.io/github/actions/workflow/status/aivishal812-jpg/Vishal-Jarvis-AI/build-apk.yml?branch=main&style=flat-square&label=CI%20Build)](https://github.com/aivishal812-jpg/Vishal-Jarvis-AI/actions/workflows/build-apk.yml)
[![Android API](https://img.shields.io/badge/Android-API%2026%E2%80%9335-3DDC84?style=flat-square&logo=android&logoColor=white)](#requirements)
[![Version](https://img.shields.io/badge/version-3.3.0-0f172a?style=flat-square)](CHANGELOG.md)
[![License: MIT](https://img.shields.io/badge/License-MIT-amber?style=flat-square)](LICENSE)

[**Download Latest APK**](https://github.com/aivishal812-jpg/Vishal-Jarvis-AI/releases/latest) · [**Architecture Notes**](ANDROID-SOURCE-NOTES.md) · [**Changelog**](CHANGELOG.md) · [**Security Policy**](SECURITY.md)

</div>

---

## Overview

**VJ** (`com.myraa.mobile`, v3.3.0) pairs a native Android runtime (72 Java classes) with an embedded hardware-accelerated WebView and WebGL particle orb interface (24 TypeScript modules). It uses **Google Gemini** for streaming text chat, function calling, and bidirectional **Gemini Live** voice/vision calls, while keeping all credentials isolated inside the Android Keystore.

## Highlights

- **Real-Time Live Voice & Vision** — Bidirectional Gemini Live WebSocket sessions with continuous 16 kHz hardware-AEC capture (`AudioCaptureEngine`), gapless 24 kHz mono PCM playback (`GaplessPcmPlayer`), live camera preview (up to device max quality, e.g., 4K 60fps), karaoke-synced transcripts, and smooth two-note call chimes (`LiveChime`).
- **System-Native Ongoing Call UI** — Self-managed Telecom calls (`JarvisCallConnectionService`) paired with `CallStyle` notifications and native **Xiaomi HyperOS HyperIsland** focus pills (`HyperIsland`) featuring Hang up and Mute controls—zero floating overlay hacks.
- **Multi-Thread Chat Drawer** — Claude/ChatGPT-style side drawer (`ChatSessions`) with persistent conversation history, legacy migration, and automatic voice-session saving.
- **52 Declared Device Actions** — Unified tool schema (`MobileTools` / `MobileActions`) for Bengali/Hindi/Banglish app resolution, dual-SIM calling, confirm-first messaging (SMS + scoped accessibility automation), media playback, alarms/timers/calendar, device telemetry, system panels, reminders, notes, and weather briefings.
- **Parallel Sub-Agents & Mission Control** — Concurrent Gemini sub-agents (`MultiAgent`) tracked on a live status board (`MissionControl`).
- **Experienced Coding Agent & Canvas Studio** — Pre-bundled offline Three.js r180, Rapier 3D, 2D physics, Tone.js, Mermaid, KaTeX, and Pyodide sandboxes with structural repo mapping, syntax validation (`CodeValidator`), error memory (`CodingAgent`), and multi-file ZIP export.
- **Safety Guards Built In** —
  - `PaymentGuard` automatically stands down (disables screen snapshots, autopilot, and overlays) whenever a UPI or banking app is in the foreground.
  - `PhoneCallGuard` cleanly hands off the microphone whenever a real carrier phone call starts.
  - Biometric/screen-lock confirmation gating for sensitive calls and messages.

## Repository Structure

```text
.
├── app/
│   ├── build.gradle                     # Android module config (SDK 26–35, v3.3.0)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml      # Permissions, Telecom, Voice Interaction & services
│       │   ├── java/com/myraa/mobile/   # 72 native Android Java classes
│       │   ├── assets/                  # Bundled Vite web app & offline canvas engines
│       │   └── res/                     # Adaptive launcher icons, widgets, styles, strings
│       └── test/java/com/myraa/mobile/  # 47 JVM JUnit unit tests (4 test classes)
├── src/
│   ├── lib/audio.ts                     # Gapless PCM playback, client VAD & barge-in engine
│   └── mobile/                          # 24 TypeScript UI, WebGL orb & Live transport modules
├── tests/                               # 10 TypeScript regression & routing test suites
├── scripts/                             # Local Linux/macOS/Windows build & icon utilities
└── .github/
    ├── workflows/build-apk.yml          # Single CI/CD workflow (check, build, sign, release)
    ├── ISSUE_TEMPLATE/                  # Bug report & feature request templates
    └── PULL_REQUEST_TEMPLATE.md
```

## Getting Started

### Installing the APK
1. Download the latest `.apk` from [**GitHub Releases**](https://github.com/aivishal812-jpg/Vishal-Jarvis-AI/releases/latest).
2. Allow **Install unknown apps** when prompted by Android.
3. Open **VJ → Settings → Connection** and enter your own **Google Gemini API key**.

> **Note:** CI builds are signed with a consistent certificate so new releases install as in-place updates without clearing local data.

### Local Build

**Prerequisites:** JDK 17+, Node.js 20+, Android SDK Platform 35, and Build Tools 35.0.0.

```bash
# Linux / macOS APK build
ANDROID_HOME=/path/to/android-sdk JAVA_HOME=/path/to/jdk-17 bash scripts/build-android.sh
```

```powershell
# Windows APK build
npm run build:android
```

### Verification & Tests

```bash
# TypeScript typecheck, 10 JS/TS test suites, and Vite mobile bundle
npm run check

# Android JVM unit tests (47 tests across 4 classes)
./gradlew :app:testDebugUnitTest
```

## CI/CD & Release Signing

`.github/workflows/build-apk.yml` runs on pushes to `main` / `master`, pull requests, and manual `workflow_dispatch`:

1. Installs Android SDK Platform 35 & Build Tools 35.0.0
2. Runs `npm run typecheck` and `npm test`
3. Prepares the signing keystore (uses `ANDROID_KEYSTORE_BASE64` + `ANDROID_KEYSTORE_PASSWORD` secrets when configured, or falls back to a cached stable certificate)
4. Builds, zip-aligns, signs, and verifies the APK via `scripts/build-android.sh`
5. Uploads the APK artifact (30-day retention) and publishes/updates the latest GitHub Release

## Requirements

- **OS:** Android 8.0+ (API 26)
- **Runtime:** Android System WebView 100+, OpenGL ES 3.0
- **API Access:** User-supplied Google Gemini API key (configured on-device, never committed to source)

## Security & Documentation

- Security architecture and vulnerability reporting: [`SECURITY.md`](SECURITY.md)
- Detailed technical architecture notes: [`ANDROID-SOURCE-NOTES.md`](ANDROID-SOURCE-NOTES.md)
- Version history: [`CHANGELOG.md`](CHANGELOG.md)
- Contribution guidelines: [`CONTRIBUTING.md`](CONTRIBUTING.md)

## License

Released under the [MIT License](LICENSE).
