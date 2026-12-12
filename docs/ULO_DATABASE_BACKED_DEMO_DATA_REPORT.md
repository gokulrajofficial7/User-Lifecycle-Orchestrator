# ULO — Database-Backed Demo Data & End-to-End Lifecycle Report

## 1. Project Overview
**User Lifecycle Orchestrator (ULO)** (`Orchestrator`) is a single-tenant Identity and Access Management (IAM) lifecycle platform built with Java 21 / Spring Boot 3.4.1 / Spring Security / MySQL 9.7 / Flyway on the backend and React 18 / TypeScript / Vite / Tailwind CSS on the frontend.

## 2. Initial & Final Git State
- **Branch:** `ui/enterprise-premium-transformation` (preserved all prior uncommitted UI transformation files; zero `git reset`, `git clean`, `stash`, `commit`, `push`, or `merge`).

## 3. Existing Implementation Reused
- **Backend:** `Employee`, `EmployeeService`, `EmployeeController`, `User`, `UserRepository`, `ApprovalRequest`, `ApprovalService`, `ApprovalController`, `Policy`, `PolicyService`, `PolicyEvaluationService`, `AccessGrant`, `AccessGrantService`, `AccessGrantController`, `ProvisioningTask`, `ProvisioningService`, `ProvisioningController`, `AuditService`, `AuditLog`, `AuditLogRepository`, `AuditController`, and Flyway `V1`–`V14`.
- **Frontend:** `PeoplePage`, `DashboardPage`, `ApprovalsPage`, `AccessPage`, `PoliciesPage`, `IntegrationsPage`, `AuditPage`, `api/client.ts`, `authStore.ts`.

## 4. Database Schema, Migrations & Demo Seeder
- **Database:** Local **MySQL 9.7** (`ulo_db`) with Flyway migrations `V1`–`V14` applied cleanly (`installed_rank` 1–14, `success=1`).
- **Demo Seeder:** Opt-in, idempotent `DemoDataSeeder` + `DemoDataProperties` (`app.demo.seed-enabled=true`), reading BCrypt-hashed passwords from runtime env vars (`DEMO_ADMIN_PASSWORD`, `DEMO_MANAGER_PASSWORD`).
- **Idempotency Fix Verified:** `ApprovalRequestRepository.existsByTokenHash(tokenHash)` prevents re-inserting transitioned approvals on restart (`TechNova demo seed complete: inserted=0, existing=38, skipped=0`).

## 5. Demo Accounts & Organization
- **Organization:** **TechNova Solutions Pvt. Ltd.**
- **Demo Accounts:** `hr.admin@technova.example` (`HR_ADMIN`, `Kavya Menon`), `manager@technova.example` (`MANAGER`, `Rohit Shah`). Employees remain non-login lifecycle subjects.

## 6. Lifecycle Verification Results (MySQL + Browser)
1. **Existing Joiner (`TN-1001 Arun Kumar`, ID `1`) — VERIFIED:**
   - Seeded `PENDING_APPROVAL`, approved by `MANAGER` (`approval_requests.id=1`, `APPROVED`), dispatched `GITHUB` & `DISCORD` provisioning tasks (`id=2,3`), executed via `Run due tasks` -> `DEAD` (`UNCONFIGURED` due to missing external tokens), employee status `PARTIAL_FAILURE`.
2. **Fresh Employee Creation & Joiner (`Surya Prakash`, `EMP-0CAEC16823D4`, ID `21`) — VERIFIED:**
   - Created via `HR_ADMIN` `+ New employee` UI drawer (`DRAFT`), triggered `JOINER` (`PENDING_APPROVAL`), approved by `MANAGER` (`approval_requests.id=6`, `APPROVED`), employee status `PROVISIONING` with 2 pending tasks (`id=6,7`). Persisted across browser reload and visible in MySQL.
3. **Mover (`TN-1002 Divya S`, ID `2`) — VERIFIED:**
   - Updated by `HR_ADMIN` from `Software Engineer` to `Team Lead` (previous designation preserved in `audit_logs` `EMPLOYEE_CREATED`), pending `MOVER` approval (`approval_requests.id=2`) approved by `MANAGER` (`APPROVED`), employee status `PROVISIONING` with `GITHUB ADD_TO_TEAM` task (`id=5`).
4. **Leaver (`TN-1003 Rahul Kumar`, ID `3`) — VERIFIED:**
   - `HR_ADMIN` clicked `Trigger Leaver` (`AUTO_REVOKING`), dispatched `GITHUB REMOVE_FROM_TEAM eng-core` (`id=4`), executed via `Run due tasks` -> `DEAD` (`UNCONFIGURED`), employee status `PARTIAL_FAILURE`, `end_date: 2026-12-09`.

## 7. Security, Access & Audit Verification
- **Audit Hash Chain (`GET /api/v1/audit/verify` & `GET /api/v1/audit/logs`):** Verified `48` SHA-256 hash-chained entries (`Chain verified`) as `HR_ADMIN`, including `EMPLOYEE_CREATED`, `EMPLOYEE_UPDATED`, `APPROVAL_REQUESTED`, `LIFECYCLE_TRIGGERED`, `APPROVAL_APPROVED`, and `PROVISIONING` events.
- **RBAC:** Verified `MANAGER` is blocked from `/audit` logs and chain verification (`HR_ADMIN` restriction notice rendered, 0 audit rows exposed).
- **Connectors:** GitHub, Discord, Slack, and Email remain truthfully `UNCONFIGURED` without external provider tokens; no fake external success is claimed.

## 8. Final MySQL `ulo_db` Counts
- `users`: `2` | `employees`: `21` | `policies`: `5` | `approval_requests`: `5` | `access_grants`: `6` | `provisioning_tasks`: `7` | `audit_logs`: `48`.

## 9. Automated Test Results
- **Backend (`./mvnw.cmd test`):** `55` tests run, `0` failures, `0` errors, `0` skipped. (Note: `MySqlFlywayContainerIT` requires Docker Desktop and was not run via Testcontainers; instead, direct MySQL 9.7 integration was verified end-to-end).
- **Frontend (`npm run test`):** `13` test files passed, `51` tests passed, `0` failed, `0` skipped.
- **Frontend Checks (`typecheck`, `lint`, `format`, `build`):** All passed (`0` errors, `0` warnings).

## 10. Status Classification
- **VERIFIED:** Auth/JWT, `HR_ADMIN` & `MANAGER` RBAC, MySQL 9.7 `ulo_db` persistence, Flyway `V1`–`V14`, idempotent `DemoDataSeeder`, fresh employee creation, Joiner, Mover, Leaver, Approvals, Access/Provisioning queue, Audit listing & SHA-256 verification.
- **NOT IMPLEMENTED / PLACEHOLDER:** `/workflows`, `/residue`, and `/reports` backend listing/analytics endpoints (kept as honest placeholders).
- **UNCONFIGURED (EXTERNAL):** Live GitHub, Discord, Slack, and Email API calls (require provider tokens).


---

## 10. Scheduled Lifecycle Request Generator & Notification Enhancement (Flyway `V22`)
- **Scheduler Architecture:** `ScheduledLifecycleRequestJob` (`@ConditionalOnProperty("ulo.request-generator.enabled")`) + `ScheduledLifecycleRequestService` + `RequestGeneratorProperties` (`ulo.request-generator.*`).
- **Idempotency & Concurrency:** Flyway `V22__create_scheduled_request_windows.sql` adds `scheduled_request_windows` with `UNIQUE (window_key)` and pessimistic row locking (`findByWindowKeyForUpdate`) so restarts and concurrent instances never create duplicate requests in the same window.
- **Lifecycle & Notification Integration:** Uses `ApprovalService.triggerLifecycle(...)` with `PolicyEvaluationService` and `EmployeeRepository` eligibility filtering (active, non-revoked, manager-assigned, no existing `PENDING` approval, 24h repeat cooldown). `ApprovalService.triggerLifecycle(...)` now notifies both the assigned `MANAGER` and `HR_ADMIN` users via `NotificationService` (`dedupeKey = "approval:pending:" + id`).
- **Synthetic-Data Provenance & UI Cleanup:** Local demonstration records remain fictional TechNova employees/requests tracked internally in `scheduled_request_windows` and `audit_logs` (`SCHEDULED_REQUEST_GENERATED`). User-facing `DemoEmployee` / `DemoJoiner` display suffixes and `"local demo mode"` label were cleaned in `V22`, `application.yml`, `DemoDataProperties`, and `IntegrationsPage.tsx`.


### Extension Summary (4–5 Requests/Hour, 48-Hour Expiry, User Deactivation & Login Suggestions)
- **Random Access Request Generation (`V23`):** `ScheduledLifecycleRequestService` plans `minPerWindow=4` to `maxPerWindow=5` slots per hourly bucket (`window_bucket`, `slot_index`, `target_slots`) at distinct random timestamps across the hour, selecting different eligible employees across lifecycle triggers and `GITHUB` / `DISCORD` / `SLACK` catalog resources.
- **48-Hour Approval Expiry:** `ApprovalService` (`APPROVAL_TTL_HOURS = 48L`) and `EmployeePortalService` persist `expires_at = created_at + 48h`. `ApprovalExpiryJob` marks overdue `PENDING` requests as `EXPIRED`, audits `APPROVAL_EXPIRED`, and blocks late approvals (`ConflictException`).
- **HR_ADMIN vs. MANAGER Permissions:** `HR_ADMIN` sees organization-wide requests and can suspend/reactivate accounts; `MANAGER` sees only direct-report requests and cannot suspend/reactivate accounts.
- **Suspicious User Suspension & Reinstatement:** `AccountSecurityService` sets `AccountSecurityStatus.SUSPENDED`, increments `token_version` (immediately invalidating existing JWTs in `JwtAuthenticationFilter`), blocks new logins/requests, cancels pending approvals and provisioning tasks, queues active/pending-invite grant revocations via the transactional outbox, and records immutable audit events. Reinstatement requires `HR_ADMIN`, a mandatory reason, and does not auto-restore revoked external grants or old JWTs.
- **Login Username Suggestions:** `/login` initializes empty `email: ""` and `password: ""` with `<form autoComplete="off">`, `#login-email` `autoComplete="username"` (enabling browser saved-username suggestions on focus/click), and `#login-password` `autoComplete="off"` (cleared on failed login and logout).

- **Real-Time 60-Minute Observation (`2026-12-11T10@UTC`, `PT1H`, `4–5/hr`):**
  - **Window:** `2026-12-11 10:00:00 UTC` – `11:00:00 UTC` (`15:30–16:30 IST`), `timeZone=UTC`, `interval=PT1H`, `randomDelay=PT55M`, `minPerWindow=4`, `maxPerWindow=5`.
  - **Planned Target:** `5` slots (`2026-12-11T10@UTC#0..#4`), **Actual Created:** `5` (`PENDING` application access requests only; `0` JOINER/MOVER/LEAVER lifecycle requests; `0` duplicates):
    - `#0` (`10:10:01Z`): `Aditya Joshi` (`employeeId=15`), `DISCORD`, `approvalId=34`, `expiresAt=2026-12-13 10:10:01Z`
    - `#1` (`10:19:02Z`): `Rahul Kumar` (`employeeId=3`), `SLACK`, `approvalId=35`, `expiresAt=2026-12-13 10:19:02Z`
    - `#2` (`10:43:31Z`): `Sneha Iyer` (`employeeId=12`), `GITHUB`, `approvalId=36`, `expiresAt=2026-12-13 10:43:31Z`
    - `#3` (`10:45:16Z`): `Nithya M` (`employeeId=8`), `SLACK`, `approvalId=37`, `expiresAt=2026-12-13 10:45:16Z`
    - `#4` (`10:47:31Z`): `Kavita Reddy` (`employeeId=20`), `DISCORD`, `approvalId=38`, `expiresAt=2026-12-13 10:47:31Z`
  - **Backend Health & Audit Chain:** `/api/v1/health` = `{"status":"UP","ready":true,"profile":"mysql","database":"UP"}`; `/api/v1/audit/verify` = `valid: true` across `469` SHA-256 hash-chained entries.


---

## 11. UX & Access-Removal Enhancements (Dashboard-First Login, Read-Batch Notifications, Expired Access & Immediate Removal)
- **Dashboard-First Login:** `LoginPage` and `LandingPage` route authenticated `HR_ADMIN` and `MANAGER` users directly to `/dashboard` (and `EMPLOYEE` to `/employee/dashboard`), without auto-redirecting to `/approvals`.
- **Persistent Notification Read-State & Race-Condition Protection:** `NotificationController` adds `PATCH /api/v1/notifications/read-batch` (`NotificationService.markBatchAsRead`), marking only the displayed `recipientUserId`-owned IDs atomically. Newly arriving notifications outside the fetched list remain unread.
- **Expired Access Request Visibility:** `AccessPage` includes an **Expired requests** tab (`listApprovals('EXPIRED')`) displaying employee, application, request date, expiry date, and `Expired (Not Granted)` status.
- **Remove Access Terminology & Queued Explanation:** User-facing `"Revoke Access"` wording updated to `"Remove Access"` across `AccessPage`, `ApprovalsPage`, and `PeoplePage` (internal `REVOKE_ACCESS` / `revocationStatus` identifiers preserved). `AccessPage` maps `PENDING`/`QUEUED` to **Waiting for removal**, `RUNNING` to **Removing access**, `FAILED_RETRYING` to **Removal delayed** (with `nextRetryAt`), and `DEAD` to **Removal failed**.
- **Immediate Processing & Auto-Refresh:** `AccessGrantService.initiateGrantRevocation` triggers `ProvisioningService.runDueTasks` asynchronously in `TransactionSynchronization.afterCommit()` when `ulo.provisioning.immediate-dispatch-enabled=true` (`mysql` profile), with `ProvisioningWorkerJob` polling every **10 seconds** (`ulo.provisioning.worker-poll-ms=10000`) as durable fallback. `AccessPage` polls every 3s only while removals/tasks are in-flight and stops automatically at terminal states.

## Automation-First IAM / IGA & Reliability Hardening (`V24`)
- **Flyway Migration `V24__automation_first_lifecycle.sql`:** Added `employees.revocation_due_at`, `employees.revocation_completed_at`, `residue_findings.verification_status`, `hr_events` (`UNIQUE (event_id)`), and `reconciliation_runs` — applied and verified on MySQL `ulo_db` and H2 `local`.
- **HR Event Ingestion & Exit-Date Automation:** `HrWebhookController` (`POST/GET /api/v1/integrations/hr/events`), `HrWebhookSignatureVerifier` (constant-time `HmacSHA256` + replay window), `HrEventOrchestrationService`, and `ExitDateLifecycleJob` converge on `ApprovalService` + `EmployeeStatusService`.
- **Lifecycle Semantics:** `LEAVER` enumerates all `ACTIVE`/`PENDING_USER` `access_grants` without manager approval; `MOVER` computes `JOINER ∪ MOVER` desired grants vs current grants (`ADDED`/`REMOVED`/`RETAINED`), revoking `REMOVED` immediately; `PolicyValidator` rejects unconditional `JOINER`/`MOVER` policies and restricts `REMOVE_*`/`KICK` to `LEAVER`.
- **Worker, Connector & Reconciliation Hardening:** `ProvisioningService.recoverExpiredLeases`, `ConnectorExecutor.verify`, `ConnectorRouter` HTTP 404 revoke verification, `DiscordConnector` remote guild/role verification, `ReconciliationService`/`ReconciliationJob`, and `PATCH /api/v1/notifications/read-all` (`NotificationsMenu.tsx`).
- **Verification Summary:** Backend `108/108` (`.\mvnw.cmd test`, H2 `local` profile), Testcontainers `MySqlFlywayContainerIT` `1/1` passed (`0` skipped, `V1`–`V24` on `mysql:8.0` via Docker `29.9.3`), Frontend `19` test files / `78` tests (`vitest run`), `typecheck`, `lint`, `vite build`, plus live MySQL `ulo_db` `9.7.0` `V24` schema/count checks and live browser QA (`HR_ADMIN` + `MANAGER`). Live external GitHub/Discord API calls remain `SIMULATED` (`ULO_CONNECTORS_SIMULATED_MODE=true`) without live provider tokens.

## Discord Simulation Mode & Flyway `V25` Verification
- **Flyway Migration `V25__add_execution_mode.sql`:** Added `execution_mode VARCHAR(32) NULL` to `provisioning_tasks` and `access_grants`; applied and verified on live MySQL `9.7.0` `ulo_db` (`installed_rank=25`, `success=1`) and Docker `mysql:8.0` (`MySqlFlywayContainerIT`).
- **Live MySQL `ulo_db` Counts (Post-`V25`):** `employees`: `23` | `policies`: `5` | `approval_requests`: `46` | `access_grants`: `14` | `provisioning_tasks`: `36` | `hr_events`: `3` | `reconciliation_runs`: `32` | `audit_logs`: `642` (and `643` after `HR_ADMIN` login) | `notifications`: `118`.
- **Simulation Provenance:** `AccessGrantService`, `ProvisioningService`, and `AccessPage.tsx` persist `executionMode=SIMULATED` and render `SIMULATED_ASSIGNED` / `SIMULATED` badges with `"Simulated provisioning — no real <SYSTEM> role was changed."` across all `13` active simulated grants without calling live Discord/GitHub APIs.
- **Latest Verification Results:** Backend `110/110` (`.\mvnw.cmd test`, `0` failures, `0` skipped), Testcontainers `MySqlFlywayContainerIT` `1/1` (`V1`–`V25` on `mysql:8.0`), Frontend `typecheck`, `lint`, `prettier --check`, `19` test files / `79` Vitest tests, `vite build`, and live browser QA (`HR_ADMIN` + `MANAGER`) all passed.
