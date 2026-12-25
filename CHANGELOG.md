# Changelog

All notable changes to **VJ** (`com.myraa.mobile`) are documented in this file.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [3.3.0] — Current
### Added & Improved
- Current release line (`versionCode 70`) consolidating multi-thread chat history, native `VoiceInteractionService` integration (`VjVoiceInteractionService`, `VjVoiceSessionService`, `VjRecognitionService`), `MultiAgent` parallel sub-agents with `MissionControl`, `CodingAgent` (repo map + error memory), `MacroStore`, `PaymentGuard`, and `PhoneCallGuard`.
- Repository documentation standardized in English with proper GitHub templates, security policy, and contribution guidelines.

## [2.7.2]
### Changed
- Rebranded visible app name to **VJ** across launcher, notifications, and HyperIsland (`VJ Voice`), adding `"Hey VJ"` wake support alongside `"Hey Jarvis"`. Kept package ID `com.myraa.mobile` for seamless in-place updates.

## [2.7.1]
### Changed
- Unified app branding with a new teal/amber voice-waveform logo across launcher icon, notification/island avatar, widget, Quick Settings tile, and splash screen.

## [2.7.0]
### Fixed & Improved
- Start chime now finishes cleanly before Telecom call and microphone routing change the audio mode.
- Unified spring transitions and GPU-composited animations across drawer, Settings, chat sheet, and buttons.
- Synchronized karaoke-style live transcript so spoken lines appear in real time.

## [2.6.1]
### Fixed
- Eliminated spurious hangup audio when swiping the app away from Recents by disconnecting the Telecom call immediately on hangup.

## [2.6.0]
### Added
- Side drawer conversation history (`ChatSessions`) with tap-to-open, delete controls, New Chat action, legacy history migration, and voice transcript persistence.
- Local-only **My Info** profile and streamlined single-button top bar layout.

## [2.4.0]
### Changed & Removed
- Aligned home header, composer, camera, mic, and drawer grid controls on a consistent 48px baseline.
- Redesigned Settings into grouped, full-screen rounded category cards.
- Removed deprecated 3D Cloud Studio API key inputs while keeping keyless 3D studio and Sketchfab search intact.

## [2.3.4] – [2.3.0]
### Added & Fixed
- Added ChatGPT-style background ongoing voice calls via self-managed Telecom calls and `CallStyle` notifications.
- Added native Xiaomi HyperOS **HyperIsland** pill and expanded card with Hang up and Mute controls.
- Added smooth two-note Live call start/hangup chimes (`LiveChime`), exempt from `BeepMuter` suppression.

## [2.2.1] – [2.2.0]
### Fixed & Improved
- Rewrote the WebGL particle orb renderer into a single-draw shader supporting adaptive 60–120 Hz displays.
- Fixed partial top clipping on lower quality tiers by shuffling particle order.
- Enabled maximum device camera resolution/frame rate (e.g., 4K 60fps) with a live quality badge.

## [2.1.8] – [2.1.5]
### Added & Fixed
- Added full-screen Live Camera preview with front/back switching and background frame encoding.
- Separated camera vision queries from screen-reading accessibility queries to prevent false screen reads during camera mode.
- Clamped orb geometry and improved speech-reactive motion and close-button handling.
- Consolidated core app routing around Gemini API keys and resolved beep/connect-disconnect loops.

## [2.1.2] – [2.1.0]
### Added & Improved
- Reduced APK size by ~13 MB by removing unused bundled media assets.
- Stabilized CI signing via cache fallback and non-colliding release tag suffixes.
- Added lock-screen wake listening, concise 1–2 line replies, microphone beep silencing, and automatic pause/resume around other apps using the microphone.

## [2.0.0]
### Added
- Reminders, quick notes, notification reader, calendar lookup, weather briefings, daily briefing, find-my-phone ring, camera Q&A, optional biometric lock, Quick Settings tile, home widget, default assistant support, backup/restore (excluding API keys), and crash log viewer.
