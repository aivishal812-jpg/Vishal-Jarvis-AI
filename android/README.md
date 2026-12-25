# Android Module Notes

The active Android application source lives in the root `app/` module (`com.myraa.mobile`, `minSdk 26`, `targetSdk 35`, `compileSdk 35`, `versionName 3.3.0`, `versionCode 70`).

## Builds & Tests

- **CI/CD Workflow:** `.github/workflows/build-apk.yml`
- **Local JVM unit tests:** `./gradlew :app:testDebugUnitTest`
- **Linux/macOS APK build:** `ANDROID_HOME=... JAVA_HOME=... bash scripts/build-android.sh`
- **Windows APK build:** `npm run build:android`

See the root [`README.md`](../README.md), [`ANDROID-SOURCE-NOTES.md`](../ANDROID-SOURCE-NOTES.md), and [`CHANGELOG.md`](../CHANGELOG.md) for architecture details and release history.
