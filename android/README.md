# Android Module Notes

The active Android application source lives in the repository root `app/` module (`com.myraa.mobile`, `minSdk 26`, `targetSdk 35`, `versionName 2.1.2`, `versionCode 33`).

## CI & Builds

- **Active GitHub Actions workflow:** `.github/workflows/build-apk.yml` (runs typecheck, web tests, signing preparation, `bash scripts/build-android.sh`, artifact upload, and latest GitHub Release publishing).
- **Local JVM unit tests:** `./gradlew :app:testDebugUnitTest`
- **Local Linux/macOS APK build:** `ANDROID_HOME=... JAVA_HOME=... bash scripts/build-android.sh`
- **Local Windows APK build:** `npm run build:android`

See the root [`README.md`](../README.md) and [`ANDROID-SOURCE-NOTES.md`](../ANDROID-SOURCE-NOTES.md) for current architecture, voice pipeline design, security posture, and engineering audit notes.
