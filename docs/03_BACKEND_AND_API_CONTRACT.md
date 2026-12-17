# Backend & API Contract Strategy (AFRINA Control Plane, Public AI Platform & AI Factory)

## 1. Deployment Target (No Vendor Lock-In)
- **Target Host**: Any Debian/Ubuntu Linux VPS (2–4 vCPU, 4–8 GB RAM initially) running Docker Compose or systemd + rootless containerd, backed by the `:backend` Ktor Netty module.
- **Ingress**: Caddy or Nginx with automated Let's Encrypt TLS 1.3 and strict rate limiting.
- **Environment Credentials**: Upstream keys (`AFRINA_GEMINI_API_KEY`, `AFRINA_VIDEO_PROVIDER_ENDPOINT`, `AFRINA_VIDEO_PROVIDER_API_KEY`) and JWT/HMAC secrets (`AFRINA_JWT_SECRET`, `AFRINA_DOWNLOAD_SIGNING_SECRET`) are supplied at runtime via environment variables. Never hardcoded; missing upstream keys return `503 CAPABILITY_UNAVAILABLE`.

## 2. Core API Endpoints (`/v1/*`)

### Authentication & Identity
- `POST /v1/auth/bootstrap-owner` — Single-use bootstrap for Founder (`OWNER` / `FOUNDER_MASTER`, `18+` ceiling).
- `POST /v1/auth/register` / `POST /v1/developers/register` — External developer / customer tenant onboarding (`BASIC` / `PRO`, capped at `12+`).
- `POST /v1/auth/login`, `/v1/auth/refresh`, `/v1/auth/logout`, `/v1/auth/me`.

### External Developer Applications & Salted API Keys
- `POST /v1/apps` / `GET /v1/apps` / `PATCH /v1/apps/{appId}/status`
- `GET /v1/apps/{appId}/credentials` / `POST /v1/apps/{appId}/credentials/rotate` / `POST /v1/apps/{appId}/credentials/{credentialId}/revoke`
- Authentication supports `Authorization: Bearer <jwt>` or `X-Afrina-Api-Key: afkey_<secret>` (stored with PBKDF2-HMAC-SHA256 salt + hash, shown once at issuance/rotation).

### AI Execution, Jobs, Signed Outputs & `$0` Guardrails
- `POST /v1/ai/image`, `POST /v1/ai/video`, `POST /v1/ai/audio`, `POST /v1/ai/content`, `POST /v1/ai/chat`, `POST /v1/jobs`
- `GET /v1/jobs`, `GET /v1/jobs/{jobId}`, `POST /v1/jobs/{jobId}/cancel`
- `GET /v1/jobs/{jobId}/output?token=...` — HMAC-SHA256 signed expiring download URL with canonical path confinement inside configured storage.
- `POST /v1/billing/approvals` — Single-use Founder approval required before any paid capability (`CLOUD_GENERATIVE_VIDEO` or unknown cost) under `$0.00` default cap.
- `GET /v1/usage/me`, `GET /v1/apps/{appId}/usage` — Per-app/per-tenant usage metering & daily/monthly quota accounting.

### AFRINA AI FACTORY & Enterprise Client Development Sandbox
- `POST /v1/governance/evaluate` — Enforces Founder-only core/ecosystem/Factory rules vs Enterprise isolated client sandbox vs `12+`/`18+` ratings.
- `POST /v1/factory/orders` & `GET /v1/factory/orders` — **FOUNDER_MASTER ONLY.** Provisions isolated white-label customer editions (`BASIC`, `PRO`, `ENTERPRISE`), always capped at `12+` (`RATING_12_PLUS`), with `canModifyAfrinaCore=false` and `canCreateEcosystemAi=false`.
- `POST /v1/client-dev/projects`, `POST /v1/client-dev/projects/{id}/changes`, `POST /v1/client-dev/projects/{id}/rollback/{revisionId}` — **ENTERPRISE / FOUNDER_MASTER ONLY.** Supports website, e-commerce, app, and bugfix engineering strictly within the employer-approved isolated client repository, blocking protected `afrina-core` / licensing / security paths.
- `POST /v1/founder/core/changes`, `GET /v1/founder/core/changes`, `POST /v1/founder/core/rollback/{revisionId}` — **FOUNDER_MASTER ONLY.**
