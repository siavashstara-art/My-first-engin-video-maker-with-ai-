# AFRINA — SECURITY AND RELEASE AUDIT
**Generated:** 2026-12-20 | **Audit Mode:** Read-Only Verification | **Standard:** Zero Denial, Absolute Security

---

## 1. Secret Exposure & Credential Hygiene
- **Automated Code Scan:** Executed `./gradlew :verifyNoHardcodedSecrets` across all production files in `app/src/main`, `backend/src/main`, and `.github/workflows`.
  - **Result:** `SECRET_SCAN=CLEAN` (0 high-confidence patterns found).
  - No Google API keys, GitHub PATs, private keys, or Telegram bot tokens exist in production code or committed workflows.
- **Environment Templates:**
  - `.env.example` in root contains safe placeholders.
  - `backend/.env.example` contains safe placeholders for all 24 backend environment variables.
  - `.gitignore` strictly ignores `.env`, `backend/.env`, `*.jks`, `*.keystore`, `*.pem`, `*.key`, and runtime databases.

---

## 2. Android Keystore & Release Signing
- **Debug Keystore:** Present at `debug.keystore` (2,634 bytes) for development builds and local testing only.
- **Release Keystore (`my-upload-key.jks`):** Not present on disk.
- **Signing Configuration (`app/build.gradle.kts`):**
  - Configured to look for `KEYSTORE_PATH` or `rootDir/my-upload-key.jks`.
  - If the keystore file does not exist, release packaging fails closed (`SigningConfig "release" is missing required property "storeFile"`).
  - Debug fallback for release builds is strictly forbidden.
- **GitHub Actions Automation:**
  - `.github/workflows/android-release.yml` accepts `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` via GitHub Secrets.
  - Keystore base64 decoding is whitespace-safe for mobile paste.
  - Ephemeral keystore files are purged via `rm -f` in the workflow's `always()` cleanup step.

---

## 3. Network Security & App Check
- **Android Manifest:**
  - `allowBackup="false"` is set.
  - `FileProvider` is configured with `exported="false"`.
  - No cleartext traffic permitted in production.
- **Firebase App Check:**
  - `AppCheckInitializer.kt` installs `DebugAppCheckProviderFactory` only in debug builds.
  - In release builds, it installs `RecaptchaAppCheckProviderFactory` using `recaptcha_site_key`.
  - `recaptcha_site_key` is present in `firebase_applet_config.xml`.

---

## 4. Release Decision: NOT RELEASE READY
- **Public Play Store Release:** **NOT RELEASE READY**.
  - Blocked by: Missing release keystore credentials, unconfigured live social OAuth credentials, and compilation failure due to deleted data layer files.
- **Internal / Development Use:** **PARTIALLY READY**.
  - Pre-existing `app-debug.apk` is available for device side-loading.
  - Backend runnable distribution (`backend-dist.zip`) is fully packaged and ready to run on any Linux host with JRE 21.
