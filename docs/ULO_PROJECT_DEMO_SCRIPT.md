# ULO — Project Presentation & Demo Script (10 Minutes)

## 1. 30-Second Introduction
"Good morning. Our project is **User Lifecycle Orchestrator (ULO)** — branded as **Orchestrator** — an automation-first enterprise Identity and Access Management (IAM / IGA) platform. Its goal is simple: *Every identity. Accounted for.* Whenever an employee joins, changes roles, or leaves an organization, ULO authenticates the HR lifecycle event, evaluates policies, calculates desired access, dispatches tasks through a transactional outbox, executes background workers without requiring a dashboard login, verifies remote state, and records every step in a SHA-256 hash-chained audit log backed by MySQL."

## 2. 2-Minute Architecture Explanation
"ULO is built as a modular monolith:
- **Frontend:** React 18, TypeScript, Vite, and Tailwind CSS with TanStack Query and Zustand.
- **Backend:** Java 17+ and Spring Boot 3 with Spring Security, stateless JWT authentication (with server-side `token_version` revocation), and BCrypt password hashing.
- **Database:** MySQL (`ulo_db`) with 24 Flyway migrations (`V1`–`V24`) and JPA/Hibernate `ddl-auto: validate`.
- **Automation-First Engine:**
  - `POST /api/v1/integrations/hr/events` accepts HMAC-SHA256 signed HR events with timestamp replay protection, `event_id` uniqueness, and quarantine for unknown/incomplete payloads.
  - `ExitDateLifecycleJob` automatically triggers `LEAVER` when `expiry_date <= today`.
  - `EmployeeStatusService` is the single owner of employee lifecycle status, while `ProvisioningWorkerJob` + `ReconciliationJob` recover expired leases and verify remote state."

## 3. 3-Minute Live Feature Walkthrough
1. **Login & Dashboard:** "I'll sign in as `orchestrator.hr.demo@gmail.com`. On the Dashboard, all counts — 23 employees, 5 active policies, pending approvals, and provisioning metrics — are computed live from MySQL."
2. **People & Access:** "In **People**, I can search for `Arun Kumar`, open his profile drawer, and inspect his department, role, manager (`Rohit Shah`), and lifecycle status. In **Access**, we can see active grants, pending removals, removed grants, and dead/retrying outbox tasks."
3. **Approvals & Role Separation:** "Now I'll sign out and sign in as `orchestrator.manager.demo@gmail.com` (Rohit Shah). Notice his Dashboard shows only his direct-report scoped employees (22 vs 23) and his **Approvals** view shows only his team's requests. If Rohit tries to access `/api/v1/audit/verify`, Spring Security enforces `403 Forbidden`."
4. **Notifications & Audit:** "Signing back in as `HR_ADMIN`, opening the notification bell triggers `PATCH /api/v1/notifications/read-all` and clears the unread badge only after MySQL persistence is confirmed. In **Audit Log**, the **Chain verified** banner confirms all 548+ SHA-256 linked entries."

## 4. 2-Minute Joiner / Mover / Leaver Explanation
- **Joiner:** "Trusted `JOINER` events evaluate `JOINER` policies, gate only approval-required entitlements, and queue provisioning tasks in `provisioning_tasks`. Discord role assignments wait in `AWAITING_USER` / `PENDING_USER` until `DiscordJdaLifecycleManager` verifies `GuildMemberJoin` against `employees.discord_id` and active lifecycle status."
- **Mover:** "When attributes change, ULO evaluates `JOINER ∪ MOVER` policies against the new attributes and diffs against current `access_grants` (`ADDED`, `REMOVED`, `RETAINED`). Obsolete `REMOVED` access is revoked immediately without waiting for approval, while newly added sensitive grants are gated by policy; rejected or expired Mover approvals move the employee to `CHANGE_REQUIRES_REVIEW`."
- **Leaver:** "Trusted `LEAVER` events and due `expiry_date` records automatically set `revocation_due_at`, enumerate all `ACTIVE` and `PENDING_USER` grants (invalidating pending invites), bypass routine manager approval, execute revocations in background workers, and transition to `REVOKED` only after verification (or `PARTIAL_FAILURE` if any task hits `DEAD`)."

## 5. 1-Minute Security & Database Explanation
"Every state change — logins, HMAC rejections/quarantines, approvals, provisioning attempts, lease recoveries, and reconciliations — is written to `audit_logs` using canonical JSON with secret redaction and chained SHA-256 hashes (`SHA-256(prevHash + canonicalPayload + timestamp)`)."

## 6. Honest Limitations & Conclusion
"To keep the platform truthful, external SaaS connectors (GitHub, Discord, Slack, Email) run in `ULO_CONNECTORS_SIMULATED_MODE=true` locally when live provider tokens are not configured, and Slack is notification-only while Email is notification/OTP delivery rather than mailbox deactivation. Thank you — I'm happy to take questions."
