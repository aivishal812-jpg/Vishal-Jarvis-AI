# Architecture & Engineering Notes — VJ v3.3.0

## System Architecture

VJ (`com.myraa.mobile`, `versionCode 70`, `versionName 3.3.0`) separates native OS orchestration from rendering:

- **Native Android Layer (`app/src/main/java/com/myraa/mobile/`, 72 classes):**
  - Owns Keystore-backed credentials (`CredentialVault`), network clients (`GeminiAccess`, `McpClientManager`, `WeatherClient`, `KnowledgeClient`), task persistence (`AiTaskStore`, `AiTaskCoordinator`, `AiTaskForegroundService`, `AiTaskJobService`), and device actions (`MobileTools`, `MobileActions`, `ProActions`).
  - Exposes a minimal `@JavascriptInterface` bridge to the WebView.
- **Embedded WebView & WebGL Layer (`src/mobile/`, 24 TS modules + `src/lib/audio.ts`):**
  - Renders the single-draw adaptive 60–120 Hz particle orb (`LiveOrb.ts`), multi-thread chat drawer, Claude-style Settings navigation, live camera preview, and interactive Canvas Studio (`JarvisCanvas.ts`).
- **Voice & Telecom Layer:**
  - `AudioCaptureEngine` captures 16 kHz mono PCM under `MODE_IN_COMMUNICATION` with hardware AEC/NS/AGC, loudspeaker routing when no headset/Bluetooth output is attached, and multi-attempt `AudioRecord` recovery.
  - `src/lib/audio.ts` (`GaplessPcmPlayer` + `MyraaAudioSession`) handles turn-aware 24 kHz mono PCM scheduling, client VAD, and sustained barge-in gating.
  - `JarvisCallConnectionService`, `LiveVoiceService`, `HyperIsland`, and `LiveChime` coordinate ongoing background calls and system call notifications/islands.
  - `PhoneCallGuard` releases the microphone cleanly whenever a carrier phone call starts.
- **Agent & Safety Layer:**
  - `MobileTools.java` defines a single schema of **52 device actions** shared across text chat and Live voice.
  - `MultiAgent` executes parallel Gemini sub-agents and reports progress to `MissionControl`.
  - `CodingAgent` builds a structural repo map of drafts, tracks error memory across iterations, and pairs with `CodeValidator` before staging live previews.
  - `PaymentGuard` pauses screen capture, autopilot, and overlays when a known UPI or banking app is in the foreground.

## Verification Coverage

| Suite | Location | Count |
| --- | --- | --- |
| JVM Unit Tests | `app/src/test/java/com/myraa/mobile/` | 47 tests (`AiAgentTest`: 36, `NameMatcherTest`: 8, `HyperIslandTest`: 2, `LiveChimeTest`: 1) |
| TypeScript Tests | `tests/` | 10 suites (`actions`, `background`, `playback`, `world-taste`, `live-voice`, `live-orb`, `live-routing`, `drawer-chats`, `live-continue`, `real3d-routing`) |

## Build & CI Design

- Single active workflow: `.github/workflows/build-apk.yml`.
- Triggers cleanly on pushes to `main` / `master`, pull requests, and manual `workflow_dispatch`.
- Compiles web assets via Vite, builds resources and dex cleanly via `scripts/build-android.sh`, signs with repository secrets or a cached stable keystore, verifies signatures via `apksigner`, uploads the APK artifact, and publishes the latest GitHub Release.
