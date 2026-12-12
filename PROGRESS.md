# Backend Day 1 Progress

## Module 1 — Backend Foundation (`feature/day1-backend-foundation`)
- **Status**: Complete
- **Summary**:
  - Package-by-feature structure under `backend/src/main/java/com/ulo/` (`auth`, `users`, `employees`, `policies`, `approvals`, `provisioning`, `grants`, `connectors`, `audit`, `residue`, `analytics`, `integrations`, `licenses`, `notifications`, `common`).
  - Maven Wrapper (`./mvnw`), Spring Boot 3.4.1, Java 17 target, MySQL 8, Flyway, JJWT, Springdoc OpenAPI.
  - `application.yml` with `local` (H2 MySQL mode) and `prod` (MySQL 8) profiles, UTC timezone for JDBC/Hibernate/Jackson.
  - `CorrelationIdFilter`, `RequestLoggingFilter` (redacts query strings for `/public/approve`), `GlobalExceptionHandler` (RFC 7807 `ProblemDetail`), `SecurityConfig` (stateless JWT baseline, CORS, BCrypt).
  - Root `docker-compose.yml` (MySQL 8 + persistent named volume + backend service), `.env.example`, `backend/Dockerfile`, `.gitignore`.
- **Verification**: `./mvnw test` — 7/7 tests passed (`UloApplicationTests`).

## Module 2 — Database and Flyway (`feature/day1-database-flyway`)
- **Status**: Complete
- **Summary**:
  - Flyway migrations `V1`–`V10` (one table per migration) + `V11` secondary indexes under `backend/src/main/resources/db/migration/`:
    - `users`, `employees`, `policies`, `approval_requests`, `provisioning_tasks`, `access_grants`, `audit_logs` (no FKs, `LONGTEXT payload_json`, precomputed SHA-256 genesis row `seq=1`), `integration_configs`, `residue_findings`, `license_pools`.
  - `provisioning_tasks` omits `request_summary` and `response_summary`.
  - All PKs `BIGINT AUTO_INCREMENT`, all timestamps `DATETIME(6)` UTC.
  - Documentation added: `docs/ER_DIAGRAM.md` and `docs/DATABASE_DESIGN.md`.
  - Tests added: `FlywayMigrationTest` (verifies all 11 migrations, all 10 tables, omitted summary columns, genesis row) and `MySqlFlywayContainerIT` (Testcontainers MySQL 8.0, `disabledWithoutDocker = true`).
- **Verification**: `./mvnw clean test` — 11/11 tests passed (`FlywayMigrationTest` 4/4, `UloApplicationTests` 7/7). Note: `MySqlFlywayContainerIT` requires Docker daemon to run.

## Module 3A — Audit Hash Chain (`feature/day1-audit-chain`)
- **Status**: Complete
- **Summary**:
  - `AuditLog` JPA entity & `AuditLogRepository` with `SELECT ... ORDER BY seq DESC LIMIT 1 FOR UPDATE` (`findLatestForUpdate`).
  - `CanonicalJsonSerializer` with recursive key sorting and secret redaction (`password`, `secret`, `token`, `authorization`, `apikey`, `privatekey`, `credential` -> `"[REDACTED]"`).
  - `AuditHashUtil` implementing `SHA-256(prevHash + canonicalPayload + createdAt)` with UTC `yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'` microsecond precision.
  - `AuditService` with `record(...)`, `recordInNewTransaction(...)` (`REQUIRES_NEW`), and `verifyChain()`.
  - `AuditController` exposing `GET /api/v1/audit/verify` restricted to `HR_ADMIN` (`@PreAuthorize("hasRole('HR_ADMIN')")`).
  - Set JVM default timezone to UTC in `UloApplication`.
- **Verification**: `./mvnw test` — 18/18 tests passed (`AuditServiceTest` 7/7, `FlywayMigrationTest` 4/4, `UloApplicationTests` 7/7).

## Module 3 — Authentication and RBAC (`feature/day1-auth-rbac`)
- **Status**: Complete
- **Summary**:
  - `com.ulo.users`: `Role` (`HR_ADMIN`, `MANAGER`), `User` JPA entity, `UserRepository`.
  - `com.ulo.auth`:
    - `POST /api/v1/auth/login` & `GET /api/v1/auth/me` matching the exact auth contract.
    - `JwtService` (JJWT, HS512/HMAC-SHA, issuer validation, production startup check requiring `JWT_SECRET` >= 32 bytes) & `JwtAuthenticationFilter`.
    - `LoginRateLimiter` (bounded, concurrency-safe fixed-window rate limiter returning RFC 7807 `429`).
    - `AdminBootstrapRunner` (idempotent `HR_ADMIN` bootstrap from `BOOTSTRAP_ADMIN_*` env vars, fails in `prod` if missing when no `HR_ADMIN` exists, no default password).
    - `AccessControlService` (`@accessControl.isManagerOfEmployee(...)` for manager-ownership RBAC).
    - Auth event auditing via `AuditService` (`AUTH_LOGIN_SUCCESS`, `AUTH_LOGIN_FAILED` / `AUTH_LOGIN_RATE_LIMITED` in `REQUIRES_NEW` tx).
- **Verification**: `./mvnw test` — 26/26 tests passed (`AuthAndRbacTest` 8/8, `AuditServiceTest` 7/7, `FlywayMigrationTest` 4/4, `UloApplicationTests` 7/7).


# Backend Day 2 Progress

## Module 1 — Employee Domain and API (`feature/day2-employees`)
- **Status**: DONE
- **Commit**: `051aeca`
- **Files Changed**:
  - `backend/src/main/resources/db/migration/V12__day2_employees_columns.sql`
  - `backend/src/main/java/com/ulo/employees/*` (`Employee`, `EmployeeStatus`, `EmploymentType`, `EmployeeRepository`, `EmployeeSpecifications`, `EmployeeRequest`, `EmployeeResponse`, `EmployeeService`, `EmployeeController`)
  - `backend/src/main/java/com/ulo/common/dto/PagedResponse.java`
  - `backend/src/main/java/com/ulo/auth/AccessControlService.java`
  - `backend/src/main/java/com/ulo/{approvals,provisioning,grants,residue}/*Ref*.java`
  - `backend/src/test/java/com/ulo/employees/EmployeeControllerTest.java`, `backend/src/test/java/com/ulo/FlywayMigrationTest.java`
- **Commands & Results**: `./mvnw.cmd clean test` -> `BUILD SUCCESS` (31/31 tests passed).
- **Known Gaps**: None.
- **Next Step**: Module 2 — Manager User Management.

## Module 2 — Manager User Management (`feature/day2-manager-management`)
- **Status**: DONE
- **Commit**: `7d601f6`
- **Files Changed**:
  - `backend/src/main/java/com/ulo/users/UserRepository.java`
  - `backend/src/main/java/com/ulo/users/ManagerCreateRequest.java`
  - `backend/src/main/java/com/ulo/users/ManagerResponse.java`
  - `backend/src/main/java/com/ulo/users/ManagerService.java`
  - `backend/src/main/java/com/ulo/users/ManagerController.java`
  - `backend/src/test/java/com/ulo/users/ManagerControllerTest.java`
- **Commands & Results**: `./mvnw.cmd test` -> `BUILD SUCCESS` (34/34 tests passed).
- **Known Gaps**: None.
- **Next Step**: Module 3 — Policy Engine.

## Module 3 — Policy Engine (`feature/day2-policy-engine`)
- **Status**: DONE
- **Commit**: `d1c602d`
- **Files Changed**:
  - `backend/src/main/resources/db/migration/V13__day2_policies_columns.sql`
  - `backend/src/main/java/com/ulo/policies/*` (`Policy`, `PolicyRepository`, `PolicyTrigger`, `PolicyField`, `PolicyOperator`, `PolicyApp`, `PolicyActionType`, `PolicyCondition`, `PolicyConditions`, `PolicyAction`, `PolicyRequest`, `PolicyResponse`, `PolicySimulationRequest`, `PolicySimulationResponse`, `PolicyValidator`, `PolicyEvaluationService`)
  - `backend/src/test/java/com/ulo/policies/PolicyEvaluationServiceTest.java`, `backend/src/test/java/com/ulo/FlywayMigrationTest.java`
- **Commands & Results**: `./mvnw.cmd test -Dtest=PolicyEvaluationServiceTest` -> `BUILD SUCCESS` (3/3 tests passed).
- **Known Gaps**: None.
- **Next Step**: Module 4 — Policy API and Audit.

## Module 4 — Policy API and Audit (`feature/day2-policy-api`)
- **Status**: DONE
- **Commit**: `c17448b`
- **Files Changed**:
  - `backend/src/main/java/com/ulo/policies/PolicyService.java`
  - `backend/src/main/java/com/ulo/policies/PolicyController.java`
  - `backend/src/main/java/com/ulo/common/exception/GlobalExceptionHandler.java`
  - `backend/src/main/resources/application.yml`
  - `backend/src/test/java/com/ulo/policies/PolicyControllerTest.java`
- **Commands & Results**: `./mvnw.cmd clean verify` -> `BUILD SUCCESS` (Surefire: 40/40 passed; Failsafe `MySqlFlywayContainerIT`: 1 skipped because Docker Desktop daemon is not running).
- **Known Gaps**: Live MySQL 8 Testcontainers run (`MySqlFlywayContainerIT`) skipped until Docker Desktop daemon is started.
- **Next Step**: Day 3 (after user approval).

# Phase A — Day 2 Final Acceptance & Consolidation (`day2/frontend` -> `integration/full-consolidation`)
- **Status**: DONE (`ca583d9`)
- **Summary**: Completed security audit, `Button.tsx` icon alignment fix, `.prettierrc` `endOfLine`, Visual QA at `1440x900` and `820x900`, and live E2E verification against `local` backend on `8080`.
- **Verification**: `npm run test` (9 files, 41/41 passed), `npm run typecheck`, `npm run lint`, `npm run format`, `npm run build` all passing.

# Day 3 — Approval Workflows, Provisioning Execution & Connector Integration (`day3/approval-provisioning-connectors`)

## Module 0 — Day 3 Implementation Plan (`feature/day3-implementation-plan`)
- **Status**: DONE (`450cadb`)
- **Files**: `docs/DAY3_IMPLEMENTATION_PLAN.md`

## Module 1 — Approval Workflows & Lifecycle Trigger Backend (`feature/day3-approval-backend`)
- **Status**: DONE (`f3f6500`)
- **Files**: `V14__day3_lifecycle_execution_columns.sql`, `com.ulo.approvals/*`, `EmployeeController.java`, `ApprovalServiceTest.java`, `FlywayMigrationTest.java`, `AuthAndRbacTest.java`.
- **Verification**: `./mvnw.cmd clean test` -> 42/42 passed.

## Module 2 — Provisioning Execution Engine (`feature/day3-provisioning-engine`)
- **Status**: DONE (`4852644`)
- **Files**: `com.ulo.provisioning/*`, `ProvisioningServiceTest.java`.
- **Verification**: `./mvnw.cmd test` -> 45/45 passed.

## Module 3 — Connector Framework & Integrations API (`feature/day3-connector-framework`)
- **Status**: DONE (`191e904`)
- **Files**: `UloApplication.java`, `com.ulo.connectors/*`, `com.ulo.integrations/*`, `ConnectorFrameworkTest.java`.
- **Verification**: `./mvnw.cmd test` -> 47/47 passed (`MockRestServiceServer` HTTP contract tests).

## Module 4 — Access Grant Reconciliation (`feature/day3-access-verification`)
- **Status**: DONE (`85579cd`)
- **Files**: `com.ulo.grants/*`, `AccessGrantReconciliationTest.java`.
- **Verification**: `./mvnw.cmd clean verify` -> 48/48 Surefire tests passed; `MySqlFlywayContainerIT` skipped (Docker Desktop daemon not running).

## Module 5 — Approval Workflows UI & Lifecycle Triggers (`feature/day3-approval-ui`)
- **Status**: DONE (`032447d`)
- **Files**: `frontend/src/api/{approvals,provisioning,grants,integrations}.ts`, `frontend/src/pages/ApprovalsPage.tsx`, `frontend/src/pages/__tests__/ApprovalsPage.test.tsx`, `frontend/src/pages/PeoplePage.tsx`, `frontend/src/App.tsx`.

## Module 6 — Provisioning & Access Verification UI (`feature/day3-provisioning-ui`)
- **Status**: DONE (`90e9817`)
- **Files**: `frontend/src/pages/AccessPage.tsx`, `frontend/src/pages/__tests__/AccessPage.test.tsx`, `frontend/src/App.tsx`.

## Module 7 — Integrations UI (`feature/day3-integration-ui`)
- **Status**: DONE (`2bddb40`)
- **Files**: `frontend/src/pages/IntegrationsPage.tsx`, `frontend/src/pages/__tests__/IntegrationsPage.test.tsx`, `frontend/src/App.tsx`.

## Module 8 — Day 3 Final Security & QA (`feature/day3-security-and-qa`)
- **Status**: DONE
- **Verification**:
  - Backend: `./mvnw.cmd clean verify` -> `BUILD SUCCESS`, 48/48 Surefire passed, Failsafe `MySqlFlywayContainerIT` 1 skipped (Docker Desktop daemon not running).
  - Frontend: `npm run test` (12 files, 45/45 passed), `npm run typecheck` (0 errors), `npm run lint` (0 errors/warnings), `npm run format` (passed), `npm run build` (passed).
- **Known Gaps**:
  - Live external provider calls (GitHub, Discord, Slack, Email): `BLOCKED` (no live credentials in `.env`; HTTP contracts verified via `MockRestServiceServer`).
  - Live MySQL 8 Testcontainers (`MySqlFlywayContainerIT`): skipped (Docker Desktop daemon unavailable).
  - Day 3 UI browser screenshot QA (`/approvals`, `/access`, `/integrations`): `NOT VERIFIED`.

# Product Design System, Responsive UI & Security Hardening (`product-design-and-security`)

## Phase 1 & Phase 2 — UI Rulebook, Tokens, Responsive UI & Visual QA
- **Status**: DONE (`4734d41`, `0e51134`, `6fe5f4d`, `e26582a`, `a102d0c`, `ba985b1`)
- **Deliverables**: `docs/UI_RESEARCH_SOURCES.md`, `docs/PRODUCT_UI_STANDARDS.md`, `frontend/src/index.css`, `frontend/tailwind.config.ts`, `Button.tsx`, `LoginPage.tsx`, `AppShell.tsx`, `Topbar.tsx`.
- **Visual QA**: Verified via `browser` subagent `eb3a2e15-f28a-4606-9f78-922121178097` on `/login` (`1440x900`, `820x900`, `390x844`, `320x700`), live login, and `/dashboard`, `/people`, `/approvals`, `/access`, `/policies`, `/integrations` (`1440x900` + `390x844` mobile drawer) with zero horizontal overflow or console errors (`final_step_36.png`).

## Phase 3 & Phase 4 — Security Inventory & Baseline Plan
- **Status**: DONE (`53c91fe`, `6f0c81b`)
- **Deliverables**: `docs/SECURITY_INVENTORY.md` (read-only audit), `docs/SECURITY_BASELINE.md` (OWASP Top 10:2025, ASVS reference, DPDP Act 2023).

## Phase 5 — Security Implementation & Final Verification
- **Status**: DONE (`bbfeed0`, `f2a0d8f`, `b7958c0`, `dcf659a`, `fcd1ddd`, plus `feature/security-tests`)
- **Deliverables**: `TokenRevocationService.java`, `JwtService.java` (`aud`/`jti`), `AuthController.java` (`/logout`), `UrlSafetyValidator.java` (SSRF), `SecurityConfig.java` (prod Swagger/H2 gating, `CSP`, `Referrer-Policy`, CORS allowlist), `ApiRateLimiter.java`, `.github/workflows/ci.yml`, `.github/dependabot.yml`, `docker-compose.yml` (`127.0.0.1`), `SecurityHardeningTest.java`, `docs/SECURITY_IMPLEMENTATION.md`, `docs/SECURITY_TEST_MATRIX.md`.
- **Verification**:
  - Backend: `./mvnw.cmd clean verify` -> `BUILD SUCCESS`, **54/54** Surefire passed; Failsafe `MySqlFlywayContainerIT` **1 skipped** (Docker Desktop daemon unavailable).
  - Known Gaps: `npm audit` has 15 major-upgrade advisories (2 critical dev-only `tinypool`, 2 high `zod`, 11 moderate); live MySQL container & live external connectors remain blocked without Docker Desktop & provider credentials.

## Final Acceptance Closure (`e725240`, `79d80f1`)
- **Status**: DONE (for locally verifiable items)
- **Fixes**: Removed misrouting `Settings` link in `Sidebar.tsx` + test in `ProtectedRoute.test.tsx`; removed `body { overflow-x: hidden }` masking in `index.css`; upgraded resting input borders in `LoginPage.tsx` to `border-border-control` (`#64748B`, `4.76:1`).
- **Closure QA**: Browser verified across 10+ viewports (`320px`–`2560px`), `/audit`, `/workflows`, `/dashboard`, `/people`, `/login` Tab order, and `Skip to main content` (`final_step_26.png`).
- **MySQL 8 & Populated Table / Drawer Focus Closure (`feature/mysql-it-and-a11y-verify`)**:
  - Updated `testcontainers.version` to `1.21.4` (Docker Engine 29.9.3 / API 1.56 compatibility) and `MySqlFlywayContainerIT` to assert `>= 14` migrations; `MySqlFlywayContainerIT` executed and passed (`1/1`, `0` skipped, `V1`–`V14` applied on `mysql:8.0`).
  - Verified `Drawer` focus restoration on `Escape`, `EmployeeFormDrawer` `aria-invalid`/`aria-describedby`, and populated `DataTable` wrapper-scoped horizontal scrolling at `320x700` & `1440x900` (`final_step_47.png`).
- **Blocked / Not Verified**: OWASP ZAP baseline scan & live external provider calls `BLOCKED` (ZAP CLI/image not run, live provider credentials unavailable); screen-reader (NVDA/VoiceOver) & axe/Lighthouse CLI `NOT VERIFIED`.





## Scheduled Lifecycle Request Generator & Notification Enhancement
- **Status**: Complete
- **Summary**:
  - Added Flyway `V22__create_scheduled_request_windows.sql` (`scheduled_request_windows` with `UNIQUE (window_key)` + cleaned display names `Meera Nair` / `Aarav Sharma`).
  - Implemented `RequestGeneratorProperties`, `ScheduledRequestWindow`, `ScheduledRequestWindowRepository`, `ScheduledLifecycleRequestService`, and `ScheduledLifecycleRequestJob` (`@EnableScheduling` in `UloApplication`).
  - Updated `ApprovalService.triggerLifecycle` to notify `HR_ADMIN`s alongside the assigned `MANAGER` using `dedupeKey`.
  - Cleaned user-facing `Simulated (local sandbox)` label in `IntegrationsPage.tsx`.
  - Added `ScheduledLifecycleRequestServiceTest` covering disabled default, randomized in-window execution, restart/concurrent idempotency, eligibility/policy guards, manager/HR_ADMIN visibility, and audit/notification persistence.
- **Application-Access-Only Generator & Real-Time 60-Min Verification**:
  - Restricted `ScheduledLifecycleRequestService` to generate only application access requests (`GITHUB`, `DISCORD`, `SLACK`, `4–5/hr`, `48h` expiry) without `JOINER`/`MOVER`/`LEAVER` mixing.
  - Verified `2026-12-11T10@UTC` live on MySQL `ulo_db` (`PT1H`): all `5` planned slots executed across `5` distinct employees (`id=15, 3, 12, 8, 20`) with `48h` `token_expires_at`, `0` duplicates, and valid `469`-entry audit chain.
  - Verified backend (`94/94` Maven tests) and frontend (`typecheck`, `lint`, `75/75` Vitest tests, `build`).


## Final UX & Access-Removal Enhancements
- **Status**: Complete
- **Summary**:
  - Enforced Dashboard-first login (`LoginPage.tsx`, `LandingPage.tsx`).
  - Added `PATCH /api/v1/notifications/read-batch` (`NotificationController`, `NotificationService`, `NotificationRepository`, `NotificationsMenu.tsx`) for race-safe displayed-ID read marking.
  - Added **Expired requests** tab, **Remove Access** wording, plain-language queued/retry/failure explanations, and bounded 3s auto-refresh to `AccessPage.tsx` (plus `ApprovalsPage.tsx` / `PeoplePage.tsx` wording).
  - Added `ProvisioningWorkerJob` (`10s` outbox poll) and `afterCommit` immediate dispatch in `AccessGrantService.initiateGrantRevocation`.
  - Added `NotificationServiceTest`, `AccessGrantDuplicateRevocationTest`, and updated frontend tests (`96/96` backend, `76/76` frontend).

## Automation-First IAM / IGA & Notification Read-on-Open Hardening
- **Status**: Complete (H2 `108/108` + MySQL 8 Testcontainers `MySqlFlywayContainerIT` `1/1` (`V1`–`V24`) + Direct MySQL 9.7.0 + Live Browser verified; live external GitHub/Discord tokens optional/unconfigured locally)
- **Summary**:
  - **Notification Read-on-Open:** Updated `PATCH /api/v1/notifications/read-all` (`NotificationController`, `NotificationService`) to return `{ updated, unreadCount }` and `NotificationsMenu.tsx` to trigger on genuine `CLOSED -> OPEN` transitions, cancel in-flight polls, update from authoritative `unreadCount`, and offer inline retry on failure.
  - **Migration `V24__automation_first_lifecycle.sql`:** Added `employees.revocation_due_at`, `employees.revocation_completed_at`, `residue_findings.verification_status`, `hr_events` (with `UNIQUE (event_id)`), and `reconciliation_runs`.
  - **HR Event Ingestion & Exit-Date Automation:** Implemented `HrEvent`, `HrEventRepository`, `HrWebhookSignatureVerifier` (constant-time `HmacSHA256` + replay window), `HrEventOrchestrationService`, `HrWebhookController` (`POST/GET /api/v1/integrations/hr/events`), and `ExitDateLifecycleJob`.
  - **Unified Lifecycle Orchestration & Status Ownership:** Introduced `EmployeeStatusService`, enforced approval-free `LEAVER` grant enumeration (including `PENDING_USER` invite invalidation), implemented `MOVER` desired-state diff (`JOINER ∪ MOVER` vs `access_grants`), and hardened `PolicyValidator` (condition requirements for `JOINER`/`MOVER`, `REMOVE_*`/`KICK` restricted to `LEAVER`).
  - **Worker, Connector & Reconciliation Hardening:** Added expired `RUNNING` lease recovery (`recoverExpiredLeases`), verify-before-retry (`ConnectorExecutor.verify`), HTTP 404 revoke verification in `ConnectorRouter`, remote Discord role/kick verification in `DiscordConnector`, and scheduled `ReconciliationService` / `ReconciliationJob` (`POST/GET /api/v1/residue/reconcile`).

## Honest Discord Simulation Mode & Flyway `V25` Verification
- **Status**: Complete (`110/110` backend tests, `1/1` `MySqlFlywayContainerIT` (`V1`–`V25`), `19` frontend files / `79` Vitest tests, live MySQL `ulo_db` `V25`, and live browser QA verified)
- **Summary**:
  - **Flyway `V25__add_execution_mode.sql`:** Added nullable `execution_mode VARCHAR(32)` to `provisioning_tasks` and `access_grants`; applied cleanly to live MySQL `ulo_db` (`installed_rank=25`, `success=1`) and Docker `mysql:8.0` via `MySqlFlywayContainerIT`.
  - **Honest Simulation Tracking:** `ProvisioningTask`, `ProvisioningService`, `AccessGrant`, `AccessGrantResponse`, and `AccessGrantService` persist `executionMode` (`SIMULATED` / `REAL`), expose `simulatedRoleStatus: "SIMULATED_ASSIGNED"` for active simulated grants, and record `executionMode` / `simulated` in `PROVISIONING_TASK_DONE` and `GRANT_ACTIVATED` audit logs.
  - **Frontend Simulation Clarity:** `AccessPage.tsx` (`frontend/src/api/grants.ts`, `frontend/src/api/provisioning.ts`) renders `SIMULATED_ASSIGNED`, `SIMULATED`, and `"Simulated provisioning — no real <SYSTEM> role was changed."` / `"Simulated execution — no live <SYSTEM> API call made."` notices, verified in `AccessPage.test.tsx` and live browser QA (`13` active simulated grants).
  - **Startup Config Diagnostics:** Confirmed `application.yml` defaults `spring.profiles.active` to `mysql` and `app.jwt.secret` to `${JWT_SECRET:}` (blank if `.env` or `$env:JWT_SECRET` is missing when running `.\mvnw.cmd spring-boot:run` directly instead of `START_ULO.ps1`). Documented safe local `$env:JWT_SECRET` / `.env` startup in `docs/ULO_DEMO_RUNBOOK.md`.
