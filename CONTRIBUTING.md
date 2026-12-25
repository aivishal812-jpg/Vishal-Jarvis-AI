# Contributing to VJ

Thank you for contributing to **VJ** (`com.myraa.mobile`).

## Development Workflow

1. Fork the repository and create a descriptive feature branch (e.g., `feat/voice-chime-polish` or `fix/call-handover`).
2. Keep changes focused and minimal—avoid unrelated refactors or committing generated build artifacts, keystores, or source ZIP archives.
3. Follow existing conventions across:
   - Native Android code (`app/src/main/java/com/myraa/mobile/`)
   - WebView/TypeScript modules (`src/mobile/`, `src/lib/`)
   - Single shared tool schema (`MobileTools.java` and `src/mobile/actions.ts`)
4. Update `CHANGELOG.md` and relevant docs when introducing user-facing changes.

## Local Checks Before Opening a PR

```bash
# TypeScript typecheck, 10 test suites, and Vite mobile bundle
npm run check

# Android JVM unit tests
./gradlew :app:testDebugUnitTest
```

## Pull Request Checklist

- [ ] Changes are scoped cleanly to one issue or feature.
- [ ] No hardcoded API keys, tokens, or local signing secrets are included.
- [ ] New device actions enforce explicit permission and confirmation safeguards.
- [ ] Relevant JVM and/or TypeScript tests pass locally (or note any skipped environment checks).
- [ ] Documentation reflects any changed behavior or version numbers.
