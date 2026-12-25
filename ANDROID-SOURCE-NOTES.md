# Engineering Report & Source Notes — Vishal Jarvis v2.1.2

## Executive Summary

Vishal Jarvis (`com.myraa.mobile`, `versionCode 33`, `versionName 2.1.2`) is a production-structured Android assistant combining native system orchestration (`app/src/main/java/com/myraa/mobile/`, 61 Java classes) with an embedded TypeScript/Three.js WebView interface (`src/mobile/`, 20 modules) and a shared low-latency audio engine (`src/lib/audio.ts`).

The latest engineering audit focused on stabilizing the mirrored continuous-PCM Live Voice pipelines for **OpenRouter** and **GitHub Models** while keeping the **Gemini Live** pipeline strictly untouched, cleaning obsolete repository documentation, and auditing CI configuration.

---

## Recent Audit Findings & Fixes

### 1. OpenRouter & GitHub Models Live Voice Bridge (`MainActivity.java`)
Four defects were identified and resolved in the native bridge layer:

1. **WebView Bridge Signature Mismatch (High Severity)**
   - *Cause:* `SlotLiveTransport.close()` invokes `bridge.endSlotLive(this.id)` with 1 argument, whereas `MainActivity.endSlotLive()` was declared with 0 parameters. Android WebView rejects mismatched `@JavascriptInterface` arities, preventing clean teardown of `LiveVoiceService` and `AudioCaptureEngine`.
   - *Resolution:* Updated the bridge method to `@JavascriptInterface public void endSlotLive(String id)` with session-ID matching so only the active session is cancelled.
2. **Lifecycle Cancellation During Permission Prompt (High Severity)**
   - *Cause:* `onStop()` guarded against `pendingLiveId == null` but omitted `pendingSlotLiveId == null`, cancelling OpenRouter/GitHub voice startup whenever the OS microphone permission dialog paused/stopped the Activity.
   - *Resolution:* Added `&& pendingSlotLiveId == null` to match `onPause()`.
3. **Microphone Teardown During Transport Recovery (Medium Severity)**
   - *Cause:* `MyraaAudioSession` reuses its existing audio graph when a replacement socket opens after `recover()` and does not re-invoke `startNativeCapture()`. Calling `cancelLive(false, false)` inside `startSlotLiveInternal(..., renew = true)` tore down the active `AudioRecord` unnecessarily.
   - *Resolution:* Renewal now resets only turn generation, active HTTP connections, and pending TTS latches, preserving continuous microphone capture.
4. **Incomplete Barge-In Interruption on TTS Fallback (Low Severity)**
   - *Cause:* `interruptSlotLive(String id)` lacked an active-session ID guard and did not stop `TextToSpeech` when `streamSlotTtsPcm()` fell back from file synthesis to direct `tts.speak()`.
   - *Resolution:* Added active-session validation and UI-thread `tts.stop()` cleanup on interruption.

### 2. WAV-to-PCM Decoding Coverage (`OmniRouteEngine.java`, `AiAgentTest.java`)
- Added regression coverage for `OmniRouteEngine.decodeWavToPcm16_24kMono()`:
  - 24 kHz mono round-trip fidelity
  - 16 kHz mono -> 24 kHz mono resampling (1.5x sample ratio)
  - 48 kHz stereo -> 24 kHz mono channel downmix and 2:1 downsampling
  - Null/malformed payload guards

### 3. CI/CD & Documentation Hygiene
- Audited `.github/workflows/`: only one active workflow file exists locally (`.github/workflows/build-apk.yml`). No stale workflow files remain in the repository.
- Removed obsolete `README-BN.md` (v1.4.0) and consolidated `README.md`, `ANDROID-SOURCE-NOTES.md`, and `android/README.md` into consistent, accurate English documentation reflecting v2.1.2.
- Corrected `android/README.md`, which previously referenced a nonexistent `.github/workflows/android-build.yml`.

---

## Architecture Highlights

- **Single Tool Schema:** `MobileTools.java` defines 52 device actions and system instructions shared across text chat and voice execution paths.
- **Audio Continuity:** `AudioCaptureEngine` manages `MODE_IN_COMMUNICATION`, loudspeaker routing when no headset/Bluetooth output is connected, hardware AEC/NS/AGC, 16 kHz resampling fallback, and multi-attempt `AudioRecord` recovery.
- **Gemini Live Isolation:** `src/mobile/LiveTransport.ts`, `src/lib/audio.ts`, and Gemini's `provisionLive()` / token flow in `MainActivity.java` remain unchanged.
- **Code Validation & Studio:** `CodeValidator` audits generated HTML/JS/CSS for syntax defects, stub comments, missing DOM references, and unsafe patterns before live preview; `ProjectZipExporter` splits single-file projects into `index.html`, `style.css`, `script.js`, and `README.md`.
- **Network & Persistence:** `AiTaskStore` and `JobScheduler` handle durable background retries; `McpClientManager` blocks private/loopback/link-local addresses and non-HTTPS schemes.

---

## Security Posture

- No hardcoded API keys or credentials in source code or build scripts.
- `android:allowBackup="false"` and `android:usesCleartextTraffic="false"` enforced in `AndroidManifest.xml`.
- Keystore-backed storage protects primary keys, OpenRouter tokens, GitHub PATs, Wi-Fi credentials, and MCP Bearer tokens.
- Scoped accessibility service limited strictly to declared messaging packages; sensitive actions enforce explicit confirmation and optional biometric gating.
- Provider error payloads are sanitized before surfacing to UI or logs.

---

## Verification Status

| Check | Result | Notes |
| --- | --- | --- |
| `./gradlew :app:testDebugUnitTest --rerun-tasks` | Passed | 46 JVM unit tests (38 in `AiAgentTest`, 8 in `NameMatcherTest`) |
| Android APK Build (`compile_applet`) | Passed | Compiled cleanly with `compileSdk 35`, `minSdk 26`, `targetSdk 35` |
| Web / TypeScript (`npm run check`) | Skipped in container | `node_modules/.bin/tsc` unavailable in this runtime; prebuilt assets verified in `app/src/main/assets/` |
| Physical Device / Emulator Run | Not executed | No physical device or ADB attached in this build environment |

## Action Required on GitHub (If Cleaning Run History)

Only `.github/workflows/build-apk.yml` exists in this repository. To delete historical workflow runs from the **GitHub Actions** web UI (keeping only the latest run), run locally with an authenticated `gh` CLI:

```bash
gh run list --workflow=build-apk.yml --limit 100 --json databaseId --jq '.[1:][].databaseId' \
  | xargs -r -n 1 gh run delete
```
