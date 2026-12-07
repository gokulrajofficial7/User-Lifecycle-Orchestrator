# Project Context — User Lifecycle Orchestrator (ULO)

## Overview
- **Organization Context:** TechNova
- **Backend:** Spring Boot 3.4.1 (Java 17+ / verified on JDK 21), Spring Security + HS256 JWT (with server-side token revocation), Spring Data JPA, Flyway (`V1`–`V20`), MySQL 8.0 (`ulo_db`), RFC 7807 `ProblemDetail` errors.
- **Frontend:** React 18, TypeScript, Vite, Tailwind CSS, Zustand v5, TanStack Query v5, React Router v6, Zod, Lucide Icons, `@xyflow/react`, `framer-motion`.
- **Roles:**
  - `HR_ADMIN`: Full organizational IAM governance, policies, direct grants/revocations, approvals, residue scans, integrations, audit verification (`GET /api/v1/audit/verify`).
  - `MANAGER`: Direct-report scoped employee management, JML triggers, approvals, direct grants/revocations.
  - `EMPLOYEE`: Role-isolated self-service portal (`/employee/*`) for catalog discovery, access requests, pending request withdrawal, unprovisioned grant decline, and active grant removal requests.
- **Key Capabilities:**
  - Automated **Joiner / Mover / Leaver** orchestration driven by `PolicyEvaluationService`.
  - **Transactional Outbox** (`provisioning_tasks`) with exponential backoff retries, dead-letter tracking, and `attempt_seq` reconciliation (`GrantReconciliationHook`).
  - **ConnectorRouter** supporting simulated (`ULO_CONNECTORS_SIMULATED_MODE=true`) and real API modes for GitHub, Slack, Discord, and Email.
  - **Tamper-Evident Audit Log** (`audit_logs`) using SHA-256 hash chaining from genesis `seq=1` and canonical JSON secret redaction.
  - **Post-Offboarding Residue Detection** and resolution tracking.
