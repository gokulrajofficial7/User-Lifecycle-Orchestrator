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
