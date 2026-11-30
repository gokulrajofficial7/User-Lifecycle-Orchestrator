# ULO Security Implementation Report

**Branch**: `product-design-and-security`  
**Date**: 2026-11-30  

---

## 1. Security Gaps Identified & Fixes Implemented

1. **JWT Audience Validation & Logout Revocation (`feature/security-auth` -> `bbfeed0`)**:
   - Added `app.jwt.audience` (`ulo-api`) and `jti` (`UUID`) claims in `JwtService` and `JwtProperties`.
   - Added bounded, concurrency-safe in-memory `TokenRevocationService` checked by `JwtAuthenticationFilter`.
   - Added `POST /api/v1/auth/logout` in `AuthController`, revoking the current token's `jti` and recording `AUTH_LOGOUT` via `AuditService`.
   - **Token Storage Decision**: Kept `sessionStorage` (`AUTH_TOKEN_STORAGE_KEY`) + `Authorization: Bearer` rather than switching to `HttpOnly` cookies, preserving API client compatibility and avoiding CSRF cookie complexity while pairing with strict `Content-Security-Policy` and logout revocation.
2. **SSRF Validation, Production Swagger/H2 Gating, CSP & CORS (`feature/security-input-web` -> `f2a0d8f`)**:
   - Created `UrlSafetyValidator` (`com.ulo.common.security`) blocking non-HTTP(S) schemes, `localhost`, loopback, link-local (`169.254.169.254`), site-local private IPs, and `.local`/`.internal` hosts on `IntegrationService.updateIntegration`.
   - Gated `/swagger-ui/**`, `/api-docs/**`, and `/h2-console/**` in `SecurityConfig` so they are **not** permitted when `prod` profile is active; disabled `springdoc` in `application-prod.yml`.
   - Added `Content-Security-Policy` (`default-src 'none'; frame-ancestors 'none'; base-uri 'none'`), `Referrer-Policy: strict-origin-when-cross-origin`, and explicit CORS `allowedHeaders` (`Authorization`, `Content-Type`, `X-Correlation-ID`, `Accept`, `Origin`).
3. **Authenticated Endpoint Rate Limiting (`feature/security-rate-limits` -> `b7958c0`)**:
   - Created bounded `ApiRateLimiter` (`MAX_TRACKED_KEYS = 20_000`) and applied per-user limits to employee search (`60/min`), lifecycle trigger (`20/min`), approval decisions (`30/min`), and provisioning retry (`20/min`).
   - **Limitation**: In-memory per-JVM-instance only; does not share state across multiple replicas.
4. **Supply Chain & CI Hardening (`feature/security-supply-chain` -> `dcf659a`)**:
   - Added `.github/workflows/ci.yml` (least-privilege `permissions: contents: read`, SHA-pinned actions, backend `./mvnw clean test`, frontend `npm ci`, `npm audit --omit=dev --audit-level=critical`, `test`, `typecheck`, `lint`, `format`, `build`).
   - Added `.github/dependabot.yml` for Maven, npm, and GitHub Actions.
   - Ran `npm audit fix`; remaining `15` advisories (`2` critical in dev-only `tinypool`, `2` high in `zod`, `11` moderate) require major breaking upgrades (`vitest@5`, `vite@8`, `react-router-dom@7`, `zod@4`) and are deferred to scheduled Dependabot PRs rather than blind major upgrades.
5. **Infrastructure Hardening (`feature/security-infrastructure` -> `fcd1ddd`)**:
   - Bound MySQL `3306` and backend `8080` ports in `docker-compose.yml` to `127.0.0.1` by default.
   - **Privacy & DPDP Alignment**: ULO collects only operational work identity fields (`name`, `workEmail`, `department`, `jobRole`, `employmentType`, `location`, `githubUsername`, `discordId`). No personal financial/government IDs are stored; `DRAFT` deletion and manager-scoped RBAC are enforced. Technical controls alone do not constitute legal DPDP compliance certification.

## 2. Remaining Limitations

- Live MySQL 8 container verification (`MySqlFlywayContainerIT`) skipped because Docker Desktop daemon is unavailable in this environment.
- Live GitHub/Discord/Slack/Email provider verification is `BLOCKED` (no live credentials in `.env`).
- OWASP ZAP baseline scan was not executed (no ZAP container/daemon available).
- Single-instance in-memory rate limiting and `jti` revocation reset on JVM restart.
