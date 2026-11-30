# ULO Complete Security Inventory

**Audit Date**: 2026-11-30  
**Scope**: Read-only audit of `User Lifecycle Orchestrator` (`backend/`, `frontend/`, `docker-compose.yml`, `.env.example`, `.gitignore`)  
**SchemeSeva Comparison**: `NOT AVAILABLE — SOURCE INVENTORY NOT PROVIDED` (SchemeSeva repository and inventory were not supplied; zero claims made about SchemeSeva).

---

## A. Executive Summary

ULO has a strong Day 1–Day 3 security foundation: stateless JWT (`jjwt 0.12.6`), BCrypt password hashing, `HR_ADMIN` / `MANAGER` RBAC (`@EnableMethodSecurity` + manager-ownership checks via `AccessControlService`), RFC 7807 `ProblemDetail` error handling without stack-trace leakage, SHA-256 hash-chained `AuditService` with secret redaction, non-root `Dockerfile` (`USER ulo`), and `.env` excluded from Git.

However, the audit identified concrete gaps across web hardening (`Swagger`/`H2-console` permitted unconditionally in `SecurityConfig`, `allowedHeaders("*")`, missing `CSP` and `Referrer-Policy`), SSRF risk on `IntegrationConfig.baseUrl`, missing `aud` validation and logout revocation in `JwtService`, rate limiting limited to `/login` in-memory only, `15` `npm audit` vulnerabilities (`2` critical, `2` high, `11` moderate), no `.github` CI/Dependabot/CodeQL workflows, and missing negative security tests (tampered/expired/wrong-issuer JWT, cross-manager BOLA tests on approvals/tasks, SQLi/XSS fuzzing, security headers).

---

## B. Security Inventory Table (All Categories)

| Category | Status | File Path & Line References | Actual Implementation Description | Test Evidence | Known Limitation |
|---|---|---|---|---|---|
| **1. Authentication** | **PARTIAL** | `SecurityConfig.java:95-98`, `JwtService.java:20-92`, `authStore.ts:17-49`, `LoginRateLimiter.java:16-97` | `BCryptPasswordEncoder` (default strength 10). `jjwt 0.12.6` HMAC-SHA (`HS256`/`HS384`/`HS512` derived from secret >= 32 bytes), fails startup if `JWT_SECRET` blank/short. Validates signature + `iss` + `exp` (1h default). Frontend stores JWT in `sessionStorage` only (`ulo_access_token`); `localStorage` only for `ulo_remembered_email`. | `AuthAndRbacTest.java` (8 tests), `authStore.test.ts` (3 tests), `LoginPage.test.tsx` (9 tests). | No `aud` claim validation; no server-side logout/token revocation; no refresh token/password reset/MFA (not in scope); no dedicated tampered/expired/wrong-issuer JWT tests. |
| **2. Authorization & Ownership** | **IMPLEMENTED** | `SecurityConfig.java:53-60`, `AccessControlService.java:14-58`, `EmployeeController.java:31`, `ApprovalService.java:79,185,196`, `ProvisioningService.java:250,332-337`, `AccessGrantService.java:126`, `AuditController.java:22`, `IntegrationController.java:23`, `ManagerController.java:22` | `@EnableMethodSecurity` with `@PreAuthorize` on all controllers. `AuditController`, `IntegrationController`, `ManagerController`, `PolicyController` mutations, and `ProvisioningController.runDue` restricted to `HR_ADMIN`. `MANAGER` scoped by `manager_id` on employees, approvals, provisioning tasks, and grants. | `AuthAndRbacTest.java`, `EmployeeControllerTest.java`, `ManagerControllerTest.java`, `PolicyControllerTest.java`, `AccessGrantReconciliationTest.java`. | No explicit integration test verifying `MANAGER` gets `403` when accessing *another* manager's approval or provisioning task ID directly (BOLA negative test missing). |
| **3. Input Handling** | **IMPLEMENTED** | `GlobalExceptionHandler.java:58-70`, `EmployeeController.java:61,81,101`, `application.yml:52`, `EmployeeSpecifications.java`, `AccessControlService.java:40-44` | Bean Validation (`@Valid`) on request DTOs; `jackson.deserialization.fail-on-unknown-properties: true`; Spring Data JPA + Specifications + parameterized `JdbcTemplate` queries. No file upload endpoints exist. | `EmployeeControllerTest.java`, `ManagerControllerTest.java`, `PolicyControllerTest.java`. | `IntegrationService.updateIntegration` (`IntegrationService.java:78`) accepts arbitrary `baseUrl` without SSRF/private-IP validation. No explicit SQLi/XSS/oversized-JSON negative tests. |
| **4. Web Protections** | **PARTIAL** | `SecurityConfig.java:41-59,80-93` | Stateless CSRF disabled (Bearer header auth). CORS defaults to `http://localhost:5173` with `allowCredentials(true)`. Security headers set: `X-Content-Type-Options`, `X-Frame-Options: DENY`, `X-XSS-Protection`, HSTS (`1y`, `includeSubDomains`). | `UloApplicationTests.java`, `AuthAndRbacTest.java`. | `/api-docs/**`, `/swagger-ui/**`, `/h2-console/**` permitted in all profiles (`SecurityConfig.java:57-58`). `allowedHeaders("*")` in CORS. Missing `Content-Security-Policy` and `Referrer-Policy`. |
| **5. Error Handling** | **IMPLEMENTED** | `GlobalExceptionHandler.java:28-89`, `SecurityConfig.java:61-74`, `application.yml:5-9` | RFC 7807 `ProblemDetail` (`application/problem+json`) with `correlationId`. `server.error.include-stacktrace: never`, `include-message: never`, `include-exception: false`. Generic `401` (`"Invalid credentials"`), `403` (`"Access denied"`), `500` (`"Internal server error"`). | `AuthAndRbacTest.java`, `GlobalExceptionHandler` via controller tests. | No dedicated test asserting `500` responses omit stack traces/SQL details. |
| **6. Secrets & Config** | **PARTIAL** | `application.yml:17-87`, `application-prod.yml:1-29`, `IntegrationService.java:26-28,61-68`, `frontend/src/api/*`, `.gitignore` | Env vars: `JWT_SECRET`, `JWT_ISSUER`, `JWT_EXPIRATION_MS`, `CORS_ALLOWED_ORIGINS`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `BOOTSTRAP_ADMIN_EMAIL/PASSWORD/NAME`, connector tokens. `.env` is ignored by Git (`git ls-files .env*` returns only `.env.example`). `IntegrationService` rejects secret-like keys in `nonSecretSettings`. Actuator exposes only `health,info` (`show-details: when-authorized`). | `UloApplicationTests.java`, `ConnectorFrameworkTest.java`, grep for `ghp_`/`xoxb-`/`Bearer` returned 0 hardcoded secrets. | `application.yml:18-20` has default `ulo_user`/`ulo_pass` for non-prod fallback (overridden in `application-prod.yml`). `application.yml:91` sets `com.ulo: DEBUG` (overridden to `INFO` in `prod`). |
| **7. Rate Limiting & Abuse** | **PARTIAL** | `LoginRateLimiter.java:16-97`, `AuthService.java` | Bounded (`MAX_TRACKED_KEYS = 10_000`) concurrency-safe in-memory fixed-window rate limiter on login (`5` attempts / `300s`), returning RFC 7807 `429`. | `AuthAndRbacTest.java`. | Single-instance in-memory only (not distributed across replicas). No rate limiting on `/employees/{id}/trigger`, `/approvals/{id}/*`, `/provisioning/tasks/{id}/retry`, or `/employees` search. |
| **8. Logging & Audit** | **IMPLEMENTED** | `RequestLoggingFilter.java:24-62`, `AuditService.java`, `CanonicalJsonSerializer.java`, `AuditController.java:21-22` | `RequestLoggingFilter` redacts query strings on `/public/approve`. `CanonicalJsonSerializer` redacts `password`, `secret`, `token`, `authorization`, `apikey`, `privatekey`, `credential` -> `"[REDACTED]"`. SHA-256 hash chain with `SELECT ... FOR UPDATE` serialization and `REQUIRES_NEW` auth audit persistence. | `AuditServiceTest.java` (7 tests). | `AuditServiceTest` covers chain integrity and redaction; no dedicated test asserting `Authorization` header/JWT never appears in application logs. |
| **9. Privacy & Employee Data** | **PARTIAL** | `V2__create_employees_table.sql`, `V12__day2_employees_columns.sql`, `Employee.java` | Stores employee `name`, `work_email`, `department`, `job_role`, `employment_type`, `location`, `github_username`, `discord_id`, `manager_id`, `status`, lifecycle dates (`join_date`, `expiry_date`, `offboard_date`). Safe `DRAFT`-only delete; RBAC restricts access to `HR_ADMIN` and owning `MANAGER`. | `EmployeeControllerTest.java`, `FlywayMigrationTest.java`. | No DB-level column encryption at rest (`useSSL=false` in default `DB_URL`); no retention/anonymisation schedule or privacy notice page implemented. |
| **10. Dependencies & Supply Chain** | **PARTIAL** | `backend/pom.xml:10-25`, `frontend/package.json`, `frontend/package-lock.json` | Spring Boot `3.4.1`, `jjwt 0.12.6`, `springdoc 2.7.0`, `testcontainers 1.20.4`. `package-lock.json` present. | `npm audit --json`: **15 vulnerabilities** (`2` critical, `2` high, `11` moderate). | `.github/` directory **NOT FOUND** — no CI workflow, no Dependabot, no CodeQL, no secret scanning, no Maven OWASP dependency check. |
| **11. Infrastructure** | **PARTIAL** | `backend/Dockerfile:1-25`, `docker-compose.yml:1-55` | `Dockerfile` uses `eclipse-temurin:17-jre-alpine`, creates non-root `USER ulo`, defines `HEALTHCHECK` on `/actuator/health`. `docker-compose.yml` uses named volume `ulo_mysql_data` and MySQL `8.0` healthcheck. | Static file inspection; `docker compose` runtime not verified (Docker Desktop daemon unavailable). | `docker-compose.yml:14,51` binds MySQL `3306` and backend `8080` to all interfaces (`0.0.0.0`) by default; `DB_URL` uses `useSSL=false&allowPublicKeyRetrieval=true`. |
| **12. Database** | **PARTIAL** | `application.yml:17-45`, `application-prod.yml:1-19`, `V1`–`V14` migrations | `spring.jpa.hibernate.ddl-auto: validate`, `open-in-view: false`, `flyway.validate-on-migrate: true`, `baseline-on-migrate: false`. App connects as `${DB_USERNAME}` (`ulo_user`), not `root`. | `FlywayMigrationTest.java` (4 tests, H2 MySQL mode). | `MySqlFlywayContainerIT` **NOT VERIFIED** (skipped — Docker Desktop daemon unavailable). Live MySQL DB user `GRANT` privileges could not be inspected. No automated backup/restore script exists. |
| **13. Security Tests** | **PARTIAL** | `backend/src/test/java/com/ulo/` (`AuthAndRbacTest.java`, `AuditServiceTest.java`, `EmployeeControllerTest.java`, `ManagerControllerTest.java`, `PolicyControllerTest.java`, `ApprovalServiceTest.java`, `ProvisioningServiceTest.java`, `AccessGrantReconciliationTest.java`) | Covers login success/401/429, `HR_ADMIN` vs `MANAGER` RBAC on `/users/managers`, `/policies`, `/employees`, `/audit/verify`, audit hash-chain tamper detection, and secret redaction in audit JSON. | `./mvnw.cmd clean verify` -> 48 Surefire tests passed (pre-Phase 2). | Missing: tampered/expired/wrong-issuer JWT tests, cross-manager BOLA tests on `/approvals/{id}` & `/provisioning/tasks/{id}`, SSRF validation tests, SQLi/XSS payload tests, security header assertions. |

---

## C. Top 10 Security Gaps Ranked by Risk

1. **Unconditional Exposure of `/swagger-ui/**`, `/api-docs/**`, and `/h2-console/**`** (`SecurityConfig.java:57-58`) — High/P0: Exposes API schema & H2 console route in production profile.
2. **Missing SSRF Validation on `IntegrationConfig.baseUrl`** (`IntegrationService.java:78`) — High/P0: `HR_ADMIN` configuring a loopback/link-local/metadata URL (`169.254.169.254`, `127.0.0.1`) could trigger outbound SSRF via `POST /api/v1/integrations/{system}/test`.
3. **Frontend Dependency Vulnerabilities (`npm audit`: 2 critical, 2 high, 11 moderate)** — High/P0: Unpatched transitive/dev/runtime packages in `frontend/package-lock.json`.
4. **No CI Security Pipeline (`.github/` missing)** — High/P1: No automated test gate, Dependabot, CodeQL, or secret scanning on PRs/pushes.
5. **No Rate Limiting on High-Risk Authenticated Endpoints** — Medium/P1: Only `/login` is rate-limited; `/employees/{id}/trigger`, `/approvals/{id}/*`, `/provisioning/tasks/{id}/retry`, and search lack abuse throttling.
6. **Missing `CSP` & `Referrer-Policy` Headers + Over-Broad CORS `allowedHeaders("*")`** (`SecurityConfig.java:45-52,85`) — Medium/P1: Weakens browser defense-in-depth alongside `sessionStorage` JWT.
7. **No JWT Audience (`aud`) Validation & No Server-Side Logout Revocation** (`JwtService.java:60-79`) — Medium/P1: Logged-out tokens remain valid until 1h `exp`.
8. **Missing Security Negative Test Coverage** — Medium/P1: No tests for tampered/expired/wrong-issuer JWT, cross-manager BOLA on approvals/tasks, SSRF, SQLi/XSS, or HTTP security headers.
9. **Docker Compose Network & MySQL TLS Defaults** (`docker-compose.yml:14,40,51`) — Low-Medium/P1: Exposes `3306` on host without `127.0.0.1` binding and sets `useSSL=false` in `DB_URL`.
10. **Single-Instance In-Memory Rate Limiter & No Automated DB Backup Script** (`LoginRateLimiter.java:22`) — Low/P2: Multi-replica deployments would not share rate-limit state; backups are manual.

---

## D. Controls Not Inspected (`NOT VERIFIED`)

- Live MySQL 8 schema & `GRANT` privileges (`MySqlFlywayContainerIT` skipped — Docker Desktop daemon unavailable).
- Live external connectors (GitHub, Discord, Slack, Email) — `BLOCKED` (no live provider credentials).
- Production TLS termination / reverse proxy configuration (no live deployment environment).

---

## E. Commands Executed & Actual Results

- `git ls-files .env*` -> `.env.example` only (`.env` not tracked).
- `Test-Path .github` -> `False`.
- `npm audit --json` -> `{"info":0,"low":0,"moderate":11,"high":2,"critical":2,"total":15}` (exit code 1).
- Controller & test grep -> verified all 8 `@RestController` classes and 13 test files.
