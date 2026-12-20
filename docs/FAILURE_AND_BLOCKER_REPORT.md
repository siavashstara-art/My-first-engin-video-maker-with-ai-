# AFRINA — FAILURE AND BLOCKER REPORT
**Generated:** 2026-12-20 | **Audit Mode:** Read-Only Verification | **Standard:** Zero Denial, Absolute Transparency

---

## 1. Top 5 Critical Technical Blockers

### Blocker 1: Missing Core Data Persistence Layer in Android (`:app`)
- **Severity:** CRITICAL (Build Blocker)
- **Files Affected:** All files in `app/src/main/java/com/example/afrina/core/data/local/` and `app/src/main/java/com/example/afrina/core/data/repository/` were deleted outside this session.
- **Compiler Symptoms:**
  - `Unresolved reference 'data'` in `FounderExecutiveAssistant.kt:5`
  - `Unresolved reference 'auditLogDao'` in `AfrinaStrategicRepository.kt:448`
  - `Unresolved reference 'AuditLogEntity'` in `RealTimeVoiceConversationEngine.kt:1035`
  - `Unresolved reference 'EngineeringCandidateEntity'` in `DashboardViewModel.kt:69`
  - Total compiler errors: 100+ during `:app:compileDebugKotlin`.
- **Root Cause:** Deletion of Room entities, DAOs, database abstract class, and repository implementations.
- **Impact:** Prevents generating fresh debug/release APKs from current source code. The existing `app-debug.apk` on disk was built before the deletion and remains intact.
- **Remediation:** Restore or regenerate `AfrinaDatabase.kt`, `AfrinaEntities.kt`, `AfrinaDaos.kt`, and the repository implementations.

---

### Blocker 2: Missing Android Release Signing Keystore & Secrets
- **Severity:** HIGH (Release Blocker)
- **Files Affected:** `app/build.gradle.kts:27-44`, `.github/workflows/android-release.yml:32-48`.
- **Symptoms:** `:app:assembleRelease` fails during `:app:packageRelease` with:
  `SigningConfig "release" is missing required property "storeFile".`
- **Root Cause:** `my-upload-key.jks` does not exist on disk, and the environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`) are not set in the container.
- **Impact:** Cannot produce a signed Release APK or Google Play AAB bundle locally in this container.
- **Remediation:** Execute `bash scripts/setup_afrina_secrets.sh` to generate the keystore and upload credentials to GitHub Actions Secrets.

---

### Blocker 3: Live Upstream AI Credentials Missing in Backend Environment
- **Severity:** MEDIUM (Functional Blocker for Live AI Inference)
- **Files Affected:** `backend/.env.example`, `backend/src/main/kotlin/com/afrina/server/config/ServerConfig.kt:31-35`, `backend/src/main/kotlin/com/afrina/server/providers/UnifiedProviderEcosystem.kt`.
- **Symptoms:**
  - `AFRINA_TELEGRAM_BOT_TOKEN` is unset -> Telegram bot cannot receive or push live messages to Telegram servers.
  - `AFRINA_GEMINI_API_KEY` is unset -> Server-side Gemini calls fail closed.
  - `AFRINA_OPENROUTER_API_KEY` is unset -> OpenRouter requests return 400 Configuration Blocked.
  - `AFRINA_HF_TOKEN` is unset -> Hugging Face private model inference is unavailable.
- **Impact:** Backend server routes return honest "Configuration Blocked / Missing Key" errors instead of executing live external inference.
- **Remediation:** Populate real keys in `backend/.env` for the specific services desired by the owner.

---

### Blocker 4: Third-Party Social Platform Approval Gates (Meta & Google)
- **Severity:** HIGH (External Platform Policy Blocker)
- **Files Affected:** `app/src/main/java/com/example/afrina/core/social/SocialPlatformApis.kt`, `backend/src/main/kotlin/com/afrina/server/uaps/UapsModelsAndEngine.kt`.
- **Symptoms:**
  - Instagram publishing (`Instagram Graph API v21.0`) requires a Facebook App, Business Verification, Instagram Professional/Creator account, and approved `instagram_content_publish` permissions.
  - YouTube publishing (`YouTube Data API v3`) requires Google OAuth App Verification for sensitive scopes (`youtube.upload`) and has a strict default 10,000 units/day quota (1,600 units per upload = ~6 uploads/day).
- **Impact:** Automated publishing to Instagram and YouTube cannot operate for general users without navigating multi-week corporate verification processes with Meta and Google.
- **Remediation:** Keep publishing behind explicit owner manual review; use Telegram as the primary immediate delivery channel.

---

### Blocker 5: Disconnected AI Flow (Simulated Client vs Real Backend)
- **Severity:** MEDIUM (Architectural Disconnection)
- **Files Affected:** `app/src/main/java/com/example/afrina/core/ai/AiProviderAdapter.kt:174-245`, `app/src/main/java/com/example/afrina/core/assistant/FounderExecutiveAssistant.kt`.
- **Symptoms:**
  - The Android client still contains `FreeTierPrimaryProxyAdapter` and related adapters that are explicitly hardcoded as "Simulated in Phase 0".
  - The Android Assistant uses deterministic rule-based response generators (`when { "گیت‌هاب" in lower ... }`) rather than calling the real backend's `/v1/providers/execute` endpoint.
- **Impact:** Even if backend AI providers are configured, the mobile app UI does not route user conversational queries to the backend multi-provider gateway.
- **Remediation:** Wire `ControlPlaneBackendClient.executeUnifiedProviderJson()` into `FounderExecutiveAssistant` and `CentralAiProviderRouter`.
