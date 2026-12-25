# Security Policy

## Supported Versions

Security fixes are applied to the latest release line (`3.3.x`).

## Security Design

- **Credential Isolation:** User-supplied API keys, Wi-Fi passwords, and MCP Bearer tokens are stored inside Android Keystore-backed storage and never committed to source control, passed in job extras, or exposed to WebView scripts or logs.
- **Network Safety:** `android:usesCleartextTraffic="false"` and `android:allowBackup="false"` are enforced in `AndroidManifest.xml`. Outbound MCP and URL actions enforce HTTPS and block loopback, link-local, and private IP ranges.
- **Banking & UPI Protection:** `PaymentGuard` automatically stands down (disables screen capture, autopilot, and overlays) whenever a recognized UPI or banking app is in the foreground.
- **Scoped Automation:** Messaging automation uses an opt-in accessibility service scoped strictly to supported chat packages and enforces a prepare → confirm workflow before sending.
- **Error Sanitization:** Provider error payloads are sanitized before surfacing in the UI or logs.

## Reporting a Vulnerability

Please **do not** open a public issue for security vulnerabilities. Instead, report privately via **GitHub Security Advisories** (`Security → Report a vulnerability`) with:

- A concise description of the issue and potential impact
- Steps to reproduce or proof-of-concept details
- Affected version and Android device/OS version
