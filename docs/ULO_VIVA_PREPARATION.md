# ULO — Student Viva & Evaluation Preparation Guide

1. **What is User Lifecycle Orchestrator (ULO)?**
   - *Explanation:* An IAM platform that automates employee Joiner, Mover, and Leaver (JML) access changes with manager approvals and tamper-evident auditing.
   - *Where:* Full stack (`backend/` + `frontend/`). *Why:* Prevents orphaned accounts and unapproved privilege escalation.
   - *Viva Q:* Why not manage access manually in each app? *A:* Manual tracking causes missed revocations ("access residue") and lacks a unified audit trail.

2. **Why is IAM important?**
   - *Explanation:* Identity and Access Management ensures the right person has the right access at the right time, and loses it immediately upon exit.
   - *Where:* `policies`, `approvals`, `grants`, `audit` modules. *Why:* Least privilege and compliance.
   - *Viva Q:* What is the biggest security risk during employee exit? *A:* Leaving active GitHub/Slack/Discord access after an employee leaves.

3. **What is Joiner, Mover, and Leaver (JML)?**
   - *Explanation:* Joiner = onboarding new hires; Mover = role/department transfers; Leaver = offboarding and revoking access.
   - *Where:* `PolicyTrigger.java` (`JOINER`, `MOVER`, `LEAVER`) and `PeoplePage.tsx`. *Why:* Covers the full employment lifecycle.
   - *Viva Q:* How does ULO trigger JML? *A:* `POST /api/v1/employees/{id}/trigger` evaluates active policies and creates approvals or provisioning tasks.

4. **Why do employees not need application login accounts?**
   - *Explanation:* Employees are *subjects* of governance, not console operators. Only `HR_ADMIN` and `MANAGER` log in.
   - *Where:* `users` table (`Role.HR_ADMIN`, `Role.MANAGER`) vs `employees` table. *Why:* Minimizes attack surface.
   - *Viva Q:* Can an employee log into ULO? *A:* No, employees are stored in `employees`, separate from `users`.

5. **Difference between HR_ADMIN and MANAGER?**
   - *Explanation:* `HR_ADMIN` manages all employees, policies, integrations, and audit logs; `MANAGER` only accesses their direct reports and assigned approvals.
   - *Where:* `AccessControlService.java` and `@PreAuthorize` annotations. *Why:* Enforces least privilege.
   - *Viva Q:* Can a Manager view the Audit Log? *A:* No, `/api/v1/audit/**` is restricted to `HR_ADMIN`.

6. **How does JWT authentication work in this project?**
   - *Explanation:* `POST /api/v1/auth/login` verifies BCrypt credentials and issues a signed HMAC-SHA JWT stored in `sessionStorage` and sent as `Authorization: Bearer <token>`.
   - *Where:* `AuthController.java`, `JwtService.java`, `JwtAuthenticationFilter.java`, `authStore.ts`. *Why:* Stateless API authentication.
   - *Viva Q:* Why `sessionStorage` instead of `localStorage`? *A:* Scoping the token to the browser tab limits persistence if a tab is closed.

7. **How does Spring Security enforce roles?**
   - *Explanation:* `SecurityConfig` sets stateless JWT filtering and `@EnableMethodSecurity`, and controllers/services enforce `@PreAuthorize("hasRole('HR_ADMIN')")` or `AccessControlService`.
   - *Where:* `SecurityConfig.java`, `AuditController.java`, `ApprovalService.java`. *Why:* Server-side authorization cannot be bypassed from the browser.
   - *Viva Q:* What happens if a Manager calls `/api/v1/audit/verify` directly? *A:* Spring Security returns HTTP `403 Forbidden`.

8. **How does MySQL store employees?**
   - *Explanation:* In the `employees` table with unique `employee_code` and `email`, status enum, dates, and a foreign key `manager_id` referencing `users(id)`.
   - *Where:* `V2__create_employees_table.sql`, `V12__day2_employees_columns.sql`, `Employee.java`. *Why:* Relational integrity and persistence across restarts.
   - *Viva Q:* How do you prevent duplicate employee emails? *A:* Unique DB constraint on `email` plus service-layer `existsByEmailIgnoreCase`.

9. **How does Flyway manage database changes?**
   - *Explanation:* Versioned SQL scripts (`V1`–`V14`) run automatically on startup and record checksums in `flyway_schema_history`.
   - *Where:* `backend/src/main/resources/db/migration/`. *Why:* Reproducible schema evolution without `ddl-auto: create`.
   - *Viva Q:* What is `spring.jpa.hibernate.ddl-auto: validate`? *A:* Hibernate checks JPA entities match the Flyway-migrated MySQL tables without altering them.

10. **What is a Repository?**
    - *Explanation:* A Spring Data JPA interface providing CRUD and typed queries over a database table.
    - *Where:* `EmployeeRepository.java`, `AuditLogRepository.java`. *Why:* Eliminates boilerplate SQL.
    - *Viva Q:* How is employee search implemented? *A:* `JpaSpecificationExecutor<Employee>` with `EmployeeSpecifications`.

11. **What is a Service?**
    - *Explanation:* Holds business rules, authorization checks, audit logging, and `@Transactional` boundaries.
    - *Where:* `EmployeeService.java`, `ApprovalService.java`, `AuditService.java`. *Why:* Keeps controllers thin and rules consistent.
    - *Viva Q:* Why put `@Transactional` on the service rather than the controller? *A:* So database updates and audit writes succeed or roll back together.

12. **What is a Controller?**
    - *Explanation:* Exposes REST HTTP endpoints, validates `@Valid` request DTOs, and delegates to services.
    - *Where:* `EmployeeController.java`, `ApprovalController.java`, `AuditController.java`. *Why:* Clean HTTP/JSON boundary.
    - *Viva Q:* Why return DTOs instead of JPA entities? *A:* Avoids lazy-loading leaks and never exposes internal fields like `passwordHash`.

13. **How does React communicate with Spring Boot?**
    - *Explanation:* Using `apiFetch` (`frontend/src/api/client.ts`) and TanStack React Query hooks calling `/api/v1/*` via Vite's proxy in dev.
    - *Where:* `frontend/src/api/*.ts`. *Why:* Typed responses, centralized 401/403 handling, and automatic cache invalidation.
    - *Viva Q:* How are errors displayed? *A:* Backend returns RFC 7807 `ProblemDetail` JSON, mapped to `ApiError` in the UI.

14. **How does employee search work?**
    - *Explanation:* Typing in `SearchInput` updates query params on `GET /api/v1/employees?search=...&department=...&status=...`, queried in MySQL via JPA Specifications.
    - *Where:* `PeoplePage.tsx`, `EmployeeController.java`, `EmployeeSpecifications.java`. *Why:* Searches persisted DB rows, not client arrays.
    - *Viva Q:* Is search rate-limited? *A:* Yes, `EmployeeController` applies `ApiRateLimiter` (`60` requests per `60s` per user).

15. **How does the approval workflow work?**
    - *Explanation:* When a triggered policy has `requiresApproval=true`, `ApprovalService` creates a `PENDING` `ApprovalRequest` and sets the employee to `PENDING_APPROVAL`. A `MANAGER` or `HR_ADMIN` approves or rejects it.
    - *Where:* `ApprovalService.java`, `ApprovalsPage.tsx`. *Why:* Enforces human-in-the-loop governance before provisioning.
    - *Viva Q:* Can the same request be approved twice? *A:* No, `findByIdForUpdate` locks the row and `ensurePendingAndNotExpired` throws `409 Conflict`.

16. **How does policy evaluation work?**
    - *Explanation:* `PolicyEvaluationService` matches an employee's department, role, employment type, and location against active rules for `JOINER`/`MOVER`/`LEAVER`.
    - *Where:* `PolicyEvaluationService.java`, `PoliciesPage.tsx`. *Why:* Deterministic, explainable access decisions.
    - *Viva Q:* Can you test a policy before applying it? *A:* Yes, via `POST /api/v1/policies/simulate` (Dry-run simulation tab).

17. **How are access grants recorded?**
    - *Explanation:* `access_grants` stores each employee's entitlement (`ACTIVE`, `PENDING_USER`, `REVOKED`) per target system.
    - *Where:* `AccessGrant.java`, `AccessGrantController.java`, `AccessPage.tsx`. *Why:* Gives a single view of who has access to what.
    - *Viva Q:* Are seeded demo grants real GitHub accounts? *A:* No, they are labeled `DEMO-SIMULATED:` because no external tokens are configured.

18. **How do provisioning tasks work?**
    - *Explanation:* `ProvisioningService` queues `provisioning_tasks` with an `idempotency_key` and retry counters (`attemptCount` / `maxAttempts`), executed by `ConnectorRouter`.
    - *Where:* `ProvisioningService.java`, `ProvisioningController.java`. *Why:* Prevents duplicate operations and supports safe retries.
    - *Viva Q:* What happens when `GITHUB_TOKEN` is missing? *A:* The connector returns `UNCONFIGURED`, and after max attempts the task becomes `DEAD` rather than faking success.

19. **How are audit logs stored?**
    - *Explanation:* Append-only `audit_logs` rows with `actor`, `action`, `entity_type`, `entity_id`, redacted `payload_json`, `prev_hash`, `hash`, and UTC `created_at`.
    - *Where:* `AuditLog.java`, `CanonicalJsonSerializer.java`, `AuditService.java`. *Why:* Immutable forensic record.
    - *Viva Q:* How are secrets protected in audit logs? *A:* `CanonicalJsonSerializer` redacts keys like `password`, `token`, and `secret` to `"[REDACTED]"`.

20. **What does hash-chain verification mean?**
    - *Explanation:* Each row computes `SHA-256(prevHash + canonicalPayload + createdAt)`. `GET /api/v1/audit/verify` recomputes every hash from row 1 (`genesis`) to the latest row.
    - *Where:* `AuditHashUtil.java`, `AuditService.verifyChain()`, `AuditPage.tsx`. *Why:* Any direct SQL tampering breaks the chain and is immediately detected.
    - *Viva Q:* What happens if someone edits one row in MySQL? *A:* `verifyChain()` flags `valid: false` and reports `firstBrokenSeq`.

21. **Why are external connectors marked unconfigured?**
    - *Explanation:* Real GitHub/Discord/Slack/Email API calls require live org tokens (`GITHUB_TOKEN`, etc.). Without them, connectors report `UNCONFIGURED`.
    - *Where:* `GitHubConnector.java`, `IntegrationsPage.tsx`. *Why:* Security and truthfulness—never fabricate external provisioning.
    - *Viva Q:* How would you enable real GitHub provisioning? *A:* Set `GITHUB_TOKEN` and `GITHUB_ORG` environment variables and click `Test connection`.

22. **How does idempotent demo seeding work?**
    - *Explanation:* `DemoDataSeeder` runs only when `DEMO_SEED_ENABLED=true`, checks unique email/policy name/`tokenHash`/`idempotencyKey` before inserting, and skips existing records.
    - *Where:* `DemoDataSeeder.java`. *Why:* Restarting the backend never creates duplicates or overwrites approved states.
    - *Viva Q:* How is duplicate approval seeding prevented after a request is approved? *A:* By checking `approvalRequestRepository.existsByTokenHash(tokenHash)`.

23. **How do transactions protect lifecycle operations?**
    - *Explanation:* `@Transactional` wraps multi-table updates (e.g., updating `approval_requests`, `employees`, `provisioning_tasks`, and `audit_logs`) atomically.
    - *Where:* `ApprovalService.java`, `EmployeeService.java`. *Why:* Prevents partial/inconsistent states on failure.
    - *Viva Q:* Why does `AuditService` have `REQUIRES_NEW`? *A:* So failed login attempts are still audited even if the outer login flow fails/throws.

24. **How do `/workflows`, `/residue`, and `/reports` work?**
    - *Explanation:* All three pages are backed by live MySQL endpoints (`WorkflowController`, `ResidueController`, `ReportsController`), showing real provisioning tasks, residue findings, reconciliation runs, and Time-to-Revoke / lifecycle metrics.
    - *Where:* `WorkflowsPage.tsx`, `ResiduePage.tsx`, `ReportsPage.tsx`. *Why:* Zero fabricated placeholder arrays.
    - *Viva Q:* Are any mock arrays used on `/people`, `/residue`, or `/audit`? *A:* No, all displayed records come from MySQL via Spring Boot APIs.

25. **How does HMAC-SHA256 HR webhook authentication work?**
    - *Explanation:* `POST /api/v1/integrations/hr/events` verifies `X-ULO-Timestamp` (replay window) and `X-ULO-Signature` using constant-time `MessageDigest.isEqual` over `<timestamp>.<rawBody>`, deduplicates by `hr_events.event_id`, and quarantines unknown/incomplete employees.
    - *Where:* `HrWebhookController.java`, `HrWebhookSignatureVerifier.java`, `HrEventOrchestrationService.java`. *Why:* Prevents spoofed or replayed termination events from revoking access.
    - *Viva Q:* What happens if an attacker replays an old webhook? *A:* Either the timestamp fails the replay window (`401`) or the unique `event_id` returns an idempotent no-op.

26. **How does `EmployeeStatusService` prevent inconsistent employee states?**
    - *Explanation:* `EmployeeStatusService` is the single owner of `Employee.status`, computing `PROVISIONING`, `PENDING_APPROVAL`, `CHANGE_REQUIRES_REVIEW`, `PARTIAL_FAILURE`, `AUTO_REVOKING`, `PROVISIONED`, or `REVOKED` from tasks, approvals, and verified grants.
    - *Where:* `EmployeeStatusService.java`. *Why:* Prevents controllers or partial tasks from falsely marking an employee `REVOKED` or `PROVISIONED`.
    - *Viva Q:* What happens when a Mover approval is rejected or expires? *A:* `EmployeeStatusService` preserves persisted attributes and completed revocations and sets `CHANGE_REQUIRES_REVIEW` rather than reverting to `DRAFT`.

27. **How does Mover desired-state diffing work?**
    - *Explanation:* ULO evaluates `JOINER ∪ MOVER` policies against the employee's new attributes and compares against current `ACTIVE` / `PENDING_USER` `access_grants` to compute `ADDED`, `REMOVED`, and `RETAINED`.
    - *Where:* `ApprovalService.buildEffectivePlan(...)`. *Why:* Immediately revokes obsolete `REMOVED` access without waiting for approval, while gating only newly added sensitive grants.
    - *Viva Q:* Can a `MOVER` policy directly define `REMOVE_FROM_TEAM`? *A:* No, `PolicyValidator` restricts `REMOVE_FROM_TEAM`, `REMOVE_ROLE`, and `KICK` to `LEAVER` policies; Mover removals come strictly from the desired-state diff.

28. **How does outbox lease recovery and verify-before-retry work?**
    - *Explanation:* `RUNNING` tasks hold a `120s` `locked_until` lease. If a worker crashes, `ProvisioningService.recoverExpiredLeases` finds expired `RUNNING` tasks, calls `ConnectorExecutor.verify()` to check whether the remote action already succeeded, and otherwise schedules exponential backoff or `DEAD`.
    - *Where:* `ProvisioningService.java`, `ProvisioningTaskRepository.java`, `ReconciliationService.java`. *Why:* Prevents stuck tasks and duplicate remote operations.
    - *Viva Q:* Why call `verify()` before retrying? *A:* If the previous HTTP call succeeded remotely before a crash, `verify()` marks it `DONE` instead of repeating the operation.

29. **How does the Discord JDA `GuildMemberJoin` listener work safely?**
    - *Explanation:* `DiscordJdaLifecycleManager` starts JDA (`GatewayIntent.GUILD_MEMBERS`) when credentials exist and delegates to `DiscordGuildMemberJoinService`, which validates guild ID, exact `employees.discord_id`, active lifecycle status (rejecting `REVOKED`/`AUTO_REVOKING`), `PENDING_USER` grant, `AWAITING_USER` task, `planVersion`, and invite expiry before assigning and verifying the role.
    - *Where:* `DiscordJdaLifecycleManager.java`, `DiscordGuildMemberJoinService.java`, `DiscordConnector.java`. *Why:* Prevents revoked or unmapped users from receiving roles merely by joining the server.
    - *Viva Q:* Does ULO hold a database transaction open while calling Discord? *A:* No, it uses validate → Discord HTTP calls → remote verify → short finalization transaction.

30. **What is Testcontainers and how is it used?**
    - *Explanation:* `MySqlFlywayContainerIT` spins up an isolated disposable `mysql:8.0` Docker container, applies all `V1`–`V24` Flyway migrations, and verifies tables (`hr_events`, `reconciliation_runs`, `notifications`) and columns without touching `ulo_db`.
    - *Where:* `MySqlFlywayContainerIT.java`. *Why:* Proves real MySQL schema compatibility beyond H2 unit tests (requires Docker daemon running).
    - *Viva Q:* Why not run integration tests directly against `ulo_db`? *A:* Disposable containers prevent test runs from mutating or wiping demo/production data.
