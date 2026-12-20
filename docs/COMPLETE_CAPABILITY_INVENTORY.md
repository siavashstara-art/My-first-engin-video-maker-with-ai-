# AFRINA — COMPLETE CAPABILITY INVENTORY
**Generated:** 2026-12-20 | **Audit Mode:** Read-Only Verification | **Status:** Evidence-Based

This document contains a complete inventory of all software capabilities discovered across the AFRINA codebase (`:app` Android client, `:backend` Ktor server, and shared tooling).

---

## 1. Project & Repository Identity
- **Repository Structure:** Multi-project Gradle build (`:app` Android Application, `:backend` Ktor Server).
- **Android Namespace:** `com.example` | **Application ID:** `com.aistudio.afrina.kxmrva` | **Target SDK:** 36 | **Min SDK:** 24.
- **Backend Application:** `com.afrina.server.ApplicationKt` (Ktor 3.1.1 on Netty / JDK 21).
- **Source Volume:** 137 Kotlin source files (120 in `app/src/main/java`, 17 in `backend/src/main/kotlin`).
- **Tests Catalog:** 27 test files (22 in `app/src/test/java`, 5 in `backend/src/test/kotlin`).
- **Pre-existing Artifacts:** `app-debug.apk` (26,249,271 bytes, built 2026-12-20 12:03).

---

## 2. Module Boundaries & Capability Map

### A. Android Client (`:app`)

| Capability ID | Domain / Module | Key Files | Primary Entry Point / UI |
|---|---|---|---|
| `APP-UI-SHELL` | Shell & Navigation | `MainActivity.kt`, `AfrinaNavigation.kt` | Top-level Bottom Navigation & Drawer |
| `APP-DASH-FOUNDER` | Founder Dashboard | `DashboardScreen.kt`, `FounderHomeSections.kt`, `DashboardViewModel.kt` | Route: `dashboard` |
| `APP-PROJECTS` | Project & Task Management | `ProjectsScreen.kt`, `ProjectsViewModel.kt` | Route: `projects` |
| `APP-AGENTS` | Agent Orchestration & Router | `AgentsScreen.kt`, `FreeFirstRouterSection.kt`, `AgentsViewModel.kt` | Route: `agents` |
| `APP-VIDEO-LOCAL` | Local MediaCodec Video Studio | `VideoStudioScreen.kt`, `AndroidMediaCodecVideoComposer.kt`, `VideoStudioViewModel.kt` | Route: `video_studio` |
| `APP-VIDEO-CLOUD` | Vertex AI Veo Cloud Studio | `CloudVideoStudioScreen.kt`, `VertexAiVeoCloudVideoProvider.kt` | Route: `cloud_video_studio` |
| `APP-IMAGE-STUDIO` | Firebase AI Image Studio | `ImageStudioScreen.kt`, `FirebaseAiImageGenerationProvider.kt` | Route: `image_studio` |
| `APP-SOCIAL-FACTORY`| Social Hub & Content Factory | `SocialAndFactoryScreen.kt`, `SocialAndFactoryViewModel.kt`, `AfrinaSocialHubEngine.kt` | Route: `social_factory` |
| `APP-AVATAR-3D` | 3D Avatar OpenGL Studio | `Afrina3DStudioScreen.kt`, `Avatar3DGLRenderer.kt`, `Procedural3DAvatarRigBuilder.kt` | Route: `avatar_3d` |
| `APP-PIPELINES` | Production Pipelines | `PipelinesScreen.kt`, `PipelinesViewModel.kt` | Route: `pipelines` |
| `APP-SETTINGS` | Vault & System Settings | `SettingsScreen.kt`, `SettingsViewModel.kt`, `AndroidKeystoreVault.kt` | Route: `settings` |
| `APP-LEARNING` | Central Adaptive Learning | `AdaptiveLearningEngine.kt`, `AntiSycophancyEvaluator.kt`, `RoomAdaptiveLearningStore.kt` | Internal engine wired to Assistant |
| `APP-BEHAVIOR` | Neuro-Emotional Behavior Engine | `NeuroEmotionalBehaviorEngine.kt`, `VideoBehaviorModels.kt` | Internal engine for video avatars |
| `APP-DIRECTOR` | Conversational Video Director | `ConversationalVideoDirector.kt`, `NafasAiFactoryEngine.kt` | Creative Studio briefing pipeline |
| `APP-VOICE` | Voice Conversation Engine | `RealTimeVoiceConversationEngine.kt`, `AndroidSpeechToTextEngine.kt` | Real-time audio interaction |
| `APP-DATA-ROOM` | Room Persistence (Local DB) | Previously in `core/data/local/` and `core/data/repository/` | Database & repositories (currently missing on disk) |

### B. Backend Services (`:backend`)

| Capability ID | Domain / Module | Key Files | API Routes / Protocol |
|---|---|---|---|
| `SRV-AUTH-RBAC` | Authentication & RBAC | `Application.kt`, `AuthAndRbacMiddleware.kt`, `ServerConfig.kt` | `POST /v1/auth/bootstrap-owner`, `/register`, `/login` |
| `SRV-GATEWAY-STORE`| Persistent SQLite Store | `GatewayBackendStore.kt`, `GatewaySqliteDatabase.kt` | Prepared SQL persistence for users, jobs, audits |
| `SRV-RATE-LIMITER` | Multi-Dimension Rate Limiter | `RateLimiter.kt`, `CryptoAndRedaction.kt` | Sliding-window IP, user, endpoint throttling |
| `SRV-TELEGRAM` | Telegram Bot API & Webhook | `TelegramWebhookService.kt`, `TelegramBotApiClient.kt` | `POST /v1/webhooks/telegram`, `POST /v1/telegram/webhook/register` |
| `SRV-PROVIDERS` | Unified AI Provider Ecosystem | `UnifiedProviderEcosystem.kt` | `GET /v1/providers`, `GET /v1/providers/models`, `POST /v1/providers/execute` |
| `SRV-UAPS` | Universal Authority & Publishing| `UapsModelsAndEngine.kt` | `POST /v1/uaps/authorize`, `POST /v1/social/content/{id}/publish` |
| `SRV-JOB-EXEC` | Job & Async Worker Engine | `JobAndAiExecutionService.kt`, `DeveloperPlatformService.kt` | Background job execution & status polling |

### C. DevOps, CI/CD & Secret Hygiene

| Capability ID | Domain | Key Files | Automation Mechanism |
|---|---|---|---|
| `OPS-GRADLE-SEC` | Secret Hygiene Scan | `build.gradle.kts` | `:verifyNoHardcodedSecrets` (0 leaks) |
| `OPS-RELEASE-VER` | Release Signing Verification | `build.gradle.kts` | `:verifyReleaseReadiness` (safe inspection) |
| `OPS-CI-ANDROID` | Android GitHub Actions CI | `.github/workflows/android-release.yml` | Multi-step build, test, APK/AAB package |
| `OPS-CI-BACKEND` | Backend GitHub Actions CI | `.github/workflows/backend-ci.yml` | Tests and `:backend:distZip` server package |
| `OPS-SETUP-SCRIPT`| Mobile-Friendly Setup Script | `scripts/setup_afrina_secrets.sh` | 4096-bit RSA keystore generation & GH Secrets |

---

## 3. Discovered Anomaly: Missing Core Data Files in Android
During this audit, it was discovered that 9 files in `app/src/main/java/com/example/afrina/core/data/` were deleted outside this session:
1. `core/data/local/AfrinaDaos.kt`
2. `core/data/local/AfrinaDatabase.kt`
3. `core/data/local/AfrinaEntities.kt`
4. `core/data/local/PreferencesDataStore.kt`
5. `core/data/repository/AfrinaRepositories.kt`
6. `core/data/repository/AiRouterRepositoryImpl.kt`
7. `core/data/repository/LocalCloudVideoGenerationRepository.kt`
8. `core/data/repository/LocalImageGenerationRepository.kt`
9. `core/data/repository/LocalVideoCompositionRepository.kt`

As a result:
- The backend compiles and passes all tests (10/10).
- The previously compiled debug APK exists and contains the compiled dex bytecode of those classes.
- But compiling the Android module from source (`:app:compileDebugKotlin`) fails until these 9 files are restored.
