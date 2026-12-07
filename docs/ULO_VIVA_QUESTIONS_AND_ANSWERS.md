# ULO — Comprehensive Viva Questions & Answers (60+ Q&As)

## Quick Oral Explanations
- **2-Minute Explanation:** ULO (*Orchestrator*) is an Identity and Access Management platform that automates employee Joiner, Mover, and Leaver access transitions across GitHub, Discord, Slack, and Email. HR admins manage employee records in MySQL, deterministic policies evaluate required access, managers approve sensitive changes, idempotent tasks execute in real or explicit simulated mode, and every event is recorded in a SHA-256 hash-chained audit ledger.
- **5-Minute Technical Explanation:** Built as a Java 21 / Spring Boot 3.4.1 modular monolith (`auth`, `users`, `employees`, `policies`, `approvals`, `grants`, `provisioning`, `connectors`, `workflows`, `residue`, `analytics`, `audit`) paired with a React 18 TypeScript Vite UI. Flyway (`V1`–`V14`) manages the MySQL schema (`ddl-auto: validate`). Security uses stateless HMAC-SHA JWTs stored in `sessionStorage`, BCrypt passwords, `@PreAuthorize`, and `AccessControlService` manager-ownership checks.
- **10-Minute Complete Walkthrough:** Covers Problem Statement (spreadsheet onboarding & orphaned leaver accounts) -> Architecture (React -> Vite proxy -> Spring Security -> Service `@Transactional` -> MySQL) -> Live JML Demo (`Arun Kumar` / `Surya Prakash` Joiner, `Divya S` Mover, `Rahul Kumar` Leaver) -> Residue Scanning & Reports -> SHA-256 Audit Verification -> Honest Limitations (`SIMULATED` local mode without external API tokens).

---

## 1. Project Overview (Q1–Q3)
1. **Q:** What is User Lifecycle Orchestrator (ULO)? **A:** An IAM platform automating Joiner, Mover, and Leaver access governance with approvals, provisioning queues, residue detection, and hash-chained auditing.
2. **Q:** Why is it branded *Orchestrator*? **A:** It coordinates HR identity changes with downstream application access and compliance logging from one console.
3. **Q:** Who are the target users? **A:** Enterprise HR administrators (`HR_ADMIN`) and line managers (`MANAGER`).

## 2. Problem Statement (Q4–Q6)
4. **Q:** What problem does ULO solve? **A:** Manual access provisioning delays onboarding and leaves orphaned accounts ("access residue") after offboarding.
5. **Q:** Why is access residue dangerous? **A:** Former employees retaining active GitHub or Slack access create insider and breach risks.
6. **Q:** How does ULO prevent unapproved privilege creep? **A:** Mover transitions are evaluated against policies and gated by manager approvals.

## 3. Architecture (Q7–Q9)
7. **Q:** What architecture style does ULO use? **A:** A package-by-feature Spring Boot modular monolith paired with a React SPA.
8. **Q:** Why a modular monolith instead of microservices? **A:** Simpler deployment, ACID transactions across employee/approval/audit tables, and zero network overhead for a college/mid-size IAM scope.
9. **Q:** How do frontend and backend communicate? **A:** Over REST JSON (`/api/v1/*`) using `apiFetch` and TanStack React Query via Vite's dev proxy.

## 4. Java (Q10–Q12)
10. **Q:** Which Java version is used? **A:** Java 21 LTS (compiling with release target 17 in `pom.xml`).
11. **Q:** Why are DTOs Java `record` types? **A:** Immutable, concise data carriers that prevent accidental JPA entity serialization.
12. **Q:** How is UTC time handled in Java? **A:** `UloApplication` sets `TimeZone.setDefault(TimeZone.getTimeZone("UTC"))` and entities use `Instant` truncated to microseconds.

## 5. Spring Boot (Q13–Q15)
13. **Q:** Why use `@Transactional` in services? **A:** Ensures employee, approval, task, and audit writes commit or roll back atomically.
14. **Q:** What is `GlobalExceptionHandler`? **A:** `@RestControllerAdvice` returning standardized RFC 7807 `ProblemDetail` JSON errors.
15. **Q:** How are configuration properties bound? **A:** `@ConfigurationProperties` classes (`ConnectorProperties`, `DemoDataProperties`).

## 6. Spring Security (Q16–Q18)
16. **Q:** How is Spring Security configured? **A:** Stateless sessions (`SessionCreationPolicy.STATELESS`), `JwtAuthenticationFilter`, CORS allowlist, and `@EnableMethodSecurity`.
17. **Q:** Why is CSRF disabled in `SecurityConfig`? **A:** Because APIs are stateless and authenticated via `Authorization: Bearer` headers, not session cookies.
18. **Q:** How is brute-force login mitigated? **A:** `LoginRateLimiter` returns HTTP `429` after repeated failed attempts.

## 7. JWT (Q19–Q21)
19. **Q:** What is inside the JWT? **A:** Subject (user ID), email, role (`HR_ADMIN` or `MANAGER`), issuer, and expiration timestamp, signed with HMAC-SHA.
20. **Q:** Where does the frontend store the JWT? **A:** `sessionStorage` in `authStore.ts`, cleared on tab close or logout.
21. **Q:** What happens if an invalid or expired JWT is sent? **A:** `JwtAuthenticationFilter` rejects it and Spring Security returns HTTP `401 Unauthorized`.

## 8. MySQL (Q22–Q24)
22. **Q:** Which database and schema are used? **A:** MySQL (`ulo_db`, verified locally on MySQL 9.7.0 with MySQL 8-compatible DDL).
23. **Q:** Why `spring.jpa.hibernate.ddl-auto: validate`? **A:** Ensures Hibernate never alters production tables unexpectedly and strictly matches Flyway migrations.
24. **Q:** How is referential integrity enforced? **A:** Foreign keys on `employees.manager_id`, `approval_requests`, `provisioning_tasks`, `access_grants`, and `residue_findings`.

## 9. Flyway (Q25–Q27)
25. **Q:** What does Flyway do? **A:** Applies versioned SQL migrations (`V1`–`V14`) in order and tracks checksums in `flyway_schema_history`.
26. **Q:** Why never edit an already-applied migration? **A:** Changing it breaks Flyway checksum validation on existing databases.
27. **Q:** What was added in `V14`? **A:** Lifecycle execution columns (`plan_json`, `plan_version`, `idempotency_key`, `expires_at`, `last_error`).

## 10. React (Q28–Q30)
28. **Q:** How does React manage server state? **A:** TanStack React Query caches API responses and invalidates queries after mutations.
29. **Q:** How are forms validated on the frontend? **A:** React Hook Form with Zod schemas (`LoginPage`, `EmployeeFormDrawer`, `PolicyFormDrawer`).
30. **Q:** How is accessibility supported in UI overlays? **A:** `Drawer` and `ConfirmDialog` trap/restore focus and support `Escape` dismissal and `prefers-reduced-motion`.

## 11. REST API (Q31–Q33)
31. **Q:** Why is pagination used on `/api/v1/employees` and `/api/v1/audit/logs`? **A:** Prevents loading unbounded rows into memory and keeps table responses fast.
32. **Q:** Why is there no `DELETE` employee endpoint for provisioned employees? **A:** Only `DRAFT` employees without dependent records can be deleted; active/revoked records stay for auditability.
33. **Q:** What HTTP status is returned when approving an already-approved request? **A:** `409 Conflict`.

## 12. Identity Lifecycle (Q34–Q36)
34. **Q:** Why are employees not login users? **A:** Employees are governance subjects in `employees`; only `HR_ADMIN` and `MANAGER` in `users` operate the console.
35. **Q:** What statuses can an employee have? **A:** `DRAFT`, `PENDING_APPROVAL`, `PROVISIONING`, `PROVISIONED`, `CHANGE_REQUIRES_REVIEW`, `PARTIAL_FAILURE`, `SCHEDULED_REVOCATION`, `AUTO_REVOKING`, `REVOKED`.
36. **Q:** Can the frontend directly set an employee's status to `PROVISIONED`? **A:** No, status transitions occur only via backend service workflows.

## 13. Joiner-Mover-Leaver (Q37–Q39)
37. **Q:** How does Joiner work? **A:** HR creates a `DRAFT` employee, triggers `JOINER`, policies create a `PENDING` approval, Manager approves, and tasks execute.
38. **Q:** How does Mover work? **A:** HR updates role/department (`EMPLOYEE_UPDATED` audited), triggers `MOVER`, Manager approves, and updated team tasks run.
39. **Q:** How does Leaver work? **A:** HR triggers `LEAVER`, employee moves to `AUTO_REVOKING`, revocation tasks execute, and `ResidueService` can scan for any lingering active grants.

## 14. RBAC (Q40–Q42)
40. **Q:** What can `HR_ADMIN` do that `MANAGER` cannot? **A:** Manage policies, configure/test integrations, view `/audit` logs & verify hash chain, run `/residue/scan`, and view all employees.
41. **Q:** How is manager ownership enforced? **A:** `AccessControlService` verifies `employee.manager.id == principal.id` before allowing reads, updates, or approvals.
42. **Q:** What happens if a `MANAGER` tries to approve another manager's employee? **A:** Backend throws `ForbiddenException` (HTTP `403`).

## 15. Approval Workflow (Q43–Q45)
43. **Q:** How are concurrent approvals prevented? **A:** `ApprovalRequestRepository.findByIdForUpdate` uses a pessimistic write lock (`SELECT ... FOR UPDATE`).
44. **Q:** What happens if an approval expires (`72h` TTL)? **A:** `ensurePendingAndNotExpired` marks it `EXPIRED`, records `APPROVAL_EXPIRED`, and returns `409 Conflict`.
45. **Q:** What happens when an approval is rejected? **A:** Status becomes `REJECTED` with optional reason, no provisioning tasks are dispatched, and `APPROVAL_REJECTED` is audited.

## 16. Provisioning (Q46–Q48)
46. **Q:** How are duplicate provisioning tasks avoided? **A:** Each task carries a unique `idempotency_key` enforced in MySQL.
47. **Q:** What happens when a task fails transiently vs permanently? **A:** Transient errors move to `FAILED_RETRYING` with backoff; permanent errors or exhausted retries move to `DEAD`.
48. **Q:** How does `ProvisioningService` reconcile access grants? **A:** On successful `ADD_TO_TEAM`/`ASSIGN_ROLE`, `AccessGrant` is recorded `ACTIVE`; on `REMOVE_*`/`KICK`, `REVOKED`.

## 17. Audit & Hash Chain (Q49–Q51)
49. **Q:** How does the audit hash chain work? **A:** Each entry hashes `prev_hash + canonical_payload_json + created_at` using SHA-256.
50. **Q:** How are secrets kept out of `audit_logs`? **A:** `CanonicalJsonSerializer` redacts keys matching `password`, `token`, `secret`, `apikey`, etc. to `"[REDACTED]"`.
51. **Q:** Why does `AuditService.recordInNewTransaction` use `Propagation.REQUIRES_NEW`? **A:** So failed login/security events persist even if the outer transaction rolls back.

## 18. Integrations (Q52–Q54)
52. **Q:** Which 4 integrations are supported? **A:** GitHub, Discord, Slack, and Email.
53. **Q:** What is the difference between `REAL`, `SIMULATED`, and `UNCONFIGURED`? **A:** `REAL` calls external APIs using env tokens; `SIMULATED` (`ULO_CONNECTORS_SIMULATED_MODE=true`) returns `DEMO-SIMULATED:` locally; `UNCONFIGURED` fails honestly without tokens.
54. **Q:** Are connector secrets ever saved in MySQL? **A:** No, `IntegrationService` rejects secret-like keys and reads tokens only from environment variables.

## 19. Testing (Q55–Q57)
55. **Q:** How is the backend tested? **A:** 58 JUnit 5 / Spring Boot / MockMvc tests (`.\mvnw.cmd test`) plus live MySQL 9.7 verification.
56. **Q:** How is the frontend tested? **A:** 54 Vitest + React Testing Library + MSW tests (`npm run test`) plus `tsc --noEmit`, `eslint`, `prettier`, `vite build`, and live browser QA.
57. **Q:** Why was `MySqlFlywayContainerIT` not run? **A:** Docker Desktop is not running on this machine; direct local MySQL 9.7 was verified instead.

## 20. Limitations & Future Enhancements (Q58–Q61)
58. **Q:** What are the main current limitations? **A:** External connectors run in `SIMULATED` mode without live provider tokens, and `run-due` is triggered manually via button/API rather than a background scheduler.
59. **Q:** How did you make demo seeding idempotent? **A:** `DemoDataSeeder` checks unique email, policy name, `tokenHash` (`existsByTokenHash`), and `idempotencyKey` before inserting.
60. **Q:** What did you personally implement and verify? **A:** *(Student to confirm personally; e.g., end-to-end JML lifecycle flows, MySQL persistence, audit listing/verification, `/workflows`/`/residue`/`/reports`, and documentation.)*
61. **Q:** What future enhancements would you add next? **A:** Automated HRMS webhook ingestion, scheduled background provisioning worker, and CSV/PDF report exports.
