# User Lifecycle Orchestrator (ULO) — Final Project Report

## 1. Abstract
**User Lifecycle Orchestrator (ULO)** (*Orchestrator* — *"Every identity. Accounted for."*) is an enterprise-style Identity and Access Management (IAM) lifecycle platform built to govern employee **Joiner, Mover, and Leaver (JML)** access transitions. Built as a Spring Boot 3 modular monolith backed by MySQL and a React 18 TypeScript console, ULO evaluates deterministic access policies, enforces manager approval workflows, dispatches idempotent provisioning tasks, detects post-offboarding access residue, and records every state change in a tamper-evident SHA-256 hash-chained audit ledger.

## 2. Problem Statement & Existing System Limitations
In many organizations, HR onboarding, role changes, and offboarding are tracked in spreadsheets or emails while developer/operations access lives across separate SaaS tools (GitHub, Discord, Slack, Email). This causes:
- Delayed onboarding access for new joiners.
- Privilege creep when employees move roles without review.
- Orphaned active accounts ("access residue") after employees leave.
- Lack of a unified, tamper-evident audit trail for compliance reviews.

## 3. Objectives & Proposed System
1. Separate **employee lifecycle subjects** (`employees` table) from **console operators** (`users` table: `HR_ADMIN`, `MANAGER`).
2. Automate JML policy evaluation (`JOINER`, `MOVER`, `LEAVER`) with manager approval gates.
3. Queue idempotent provisioning/revocation tasks with explicit `REAL`, `SIMULATED`, `UNCONFIGURED`, and `FAILED` execution states.
4. Detect orphaned active grants on offboarded/expired employees (`Access Residue`).
5. Maintain a cryptographically linked SHA-256 audit log (`audit_logs`) with live chain verification.

## 4. Architecture & Technology Stack
- **Backend:** Java 21, Spring Boot 3.4.1, Spring Security, JJWT, BCrypt, Spring Data JPA, Flyway, Maven Wrapper (`backend/mvnw.cmd`).
- **Frontend:** React 18, TypeScript, Vite 5, Tailwind CSS, TanStack React Query, Zustand, Framer Motion, React Hook Form + Zod, Lucide icons.
- **Database:** MySQL (verified on local MySQL 9.7.0, schema `ulo_db`, compatible with MySQL 8+ DDL across Flyway migrations `V1`–`V14`).
- **Modules:** `auth`, `users`, `employees`, `policies`, `approvals`, `grants`, `provisioning`, `connectors`, `residue`, `workflows`, `analytics` (reports), `audit`, `integrations`, `demo`, `common`.

## 5. Lifecycle Workflows Implemented
- **Joiner:** HR Admin creates employee (`DRAFT`) and triggers `JOINER` -> policy engine evaluates rules -> creates `PENDING` approval (`PENDING_APPROVAL`) -> Manager approves -> `ProvisioningPlanDispatcher` queues tasks -> `ConnectorRouter` executes in `REAL` or explicit `SIMULATED` mode -> `AccessGrant` (`ACTIVE`) persisted -> employee moves to `PROVISIONED`.
- **Mover:** HR Admin updates role/department (`PUT /api/v1/employees/{id}`) and triggers `MOVER` -> approval workflow -> Manager approves -> updated entitlement tasks queued and executed.
- **Leaver:** HR Admin triggers `LEAVER` (`AUTO_REVOKING`) -> revocation policies evaluated -> `REMOVE_FROM_TEAM` / revocation tasks queued and executed -> connector outcome persisted honestly.

## 6. Verification & Results
- **Backend (`.\mvnw.cmd test`):** 58 tests passed, 0 failed, 0 errors, 0 skipped.
- **Frontend (`npm run test`):** 14 test files passed, 54 tests passed, 0 failed, 0 skipped.
- **Static & Build:** `tsc --noEmit`, `eslint` (0 warnings), `prettier --check`, and `vite build` all passed.
- **Database & Browser E2E:** Verified against live MySQL 9.7 `ulo_db` (`users=2`, `employees=21`, `policies=5`, `approval_requests=5`, `access_grants=9`, `provisioning_tasks=7`, `audit_logs=57`) across both `HR_ADMIN` and `MANAGER` roles.

## 7. Limitations & Future Enhancements
- External SaaS connectors (`GitHub`, `Discord`, `Slack`, `Email`) require live organization API tokens; without them, ULO operates honestly in `UNCONFIGURED` or explicit `SIMULATED` (`DEMO-SIMULATED:`) mode.
- `MySqlFlywayContainerIT` requires Docker Desktop (unavailable in this local environment; direct MySQL 9.7 verification was performed instead).
- **Future work:** Live webhook/SCIM inbound sync from HRMS systems, scheduled background worker cron for `runDueTasks`, and PDF/CSV export for compliance reports.

## 8. Conclusion
ULO delivers a complete, database-backed, security-enforced, and manually demonstrable IAM lifecycle orchestration platform ready for academic evaluation.
