# Day 3 Implementation Plan — Approval Workflows, Provisioning Execution & Connector Integration

## 1. Existing Capabilities (Day 1 + Day 2)
- **Auth & RBAC**: JWT (`JJWT`), BCrypt, `AccessControlService` (`HR_ADMIN` / `MANAGER` ownership), `AuditService` SHA-256 hash chain (`REQUIRES_NEW` on auth failures).
- **Employees & Managers**: `Employee` (`DRAFT`–`REVOKED`), `EmployeeService` with manager-ownership enforcement, `ManagerController` (`HR_ADMIN` only).
- **Policies**: `Policy`, `PolicyEvaluationService` (deterministic dry-run evaluation of `JOINER`/`MOVER`/`LEAVER` rules with action deduplication & priority ordering).
- **Schema Baseline**: `V1`–`V13` including `approval_requests` (`V4`), `provisioning_tasks` (`V5`), `access_grants` (`V6`), `integration_configs` (`V8`).

## 2. Missing Capabilities (Day 3 Scope)
- Employee lifecycle trigger (`POST /api/v1/employees/{id}/trigger`) to evaluate policies, create `ApprovalRequest` (when required) or queue `ProvisioningTask`s directly.
- Approval workflow APIs (`GET /api/v1/approvals`, `GET /api/v1/approvals/{id}`, `POST /api/v1/approvals/{id}/approve`, `POST /api/v1/approvals/{id}/reject`, `POST /api/v1/approvals/{id}/cancel`, plus expiry handling).
- Persistent `ProvisioningTask` execution engine with DB-backed claiming (`locked_until`), bounded exponential backoff (`next_retry_at`, `attempt_count` vs `max_attempts`), idempotency (`idempotency_key`), stale `plan_version` cancellation, and retry/cancel APIs.
- Connector framework (`SystemConnector` interface + `GitHubConnector`, `DiscordConnector`, `EmailConnector`, `SlackConnector` using `RestClient` with timeouts, sanitized errors, and no fake runtime success).
- Integration config APIs (`GET /api/v1/integrations`, `PUT /api/v1/integrations/{system}`, `POST /api/v1/integrations/{system}/test`).
- Access grants API (`GET /api/v1/grants`) & employee grant reconciliation.
- Frontend Day 3 views for `/approvals`, `/access`, `/integrations`, and provisioning task status in `/people` & `/workflows` (list/status view).

## 3. Actual API Contracts
- `POST /api/v1/employees/{id}/trigger` (body: `{"trigger": "JOINER|MOVER|LEAVER"}`) -> `LifecycleTriggerResponse`
- `GET /api/v1/approvals` (optional `status`), `GET /api/v1/approvals/{id}`
- `POST /api/v1/approvals/{id}/approve`, `POST /api/v1/approvals/{id}/reject`, `POST /api/v1/approvals/{id}/cancel` (body: `{"reason": "optional"}`)
- `GET /api/v1/provisioning/tasks` (optional `employeeId`, `status`), `POST /api/v1/provisioning/tasks/{id}/retry`, `POST /api/v1/provisioning/tasks/{id}/cancel`, `POST /api/v1/provisioning/run-due` (`HR_ADMIN` only, triggers synchronous batch execution of due tasks for deterministic testing/ops)
- `GET /api/v1/grants` (optional `employeeId`, `status`)
- `GET /api/v1/integrations`, `PUT /api/v1/integrations/{system}`, `POST /api/v1/integrations/{system}/test`

## 4. Database Changes Required (`V14__day3_lifecycle_execution_columns.sql`)
- `approval_requests`: add `plan_json LONGTEXT NULL`, `plan_version BIGINT NOT NULL DEFAULT 0`, `nonce VARCHAR(64) NULL`.
- `provisioning_tasks`: add `plan_version BIGINT NOT NULL DEFAULT 0`, `params_json LONGTEXT NULL`, `idempotency_key VARCHAR(128) NULL` (`UNIQUE`), `next_retry_at DATETIME(6) NULL`, `locked_until DATETIME(6) NULL`. (Omit `request_summary`/`response_summary`.)
- `access_grants`: add `expires_at DATETIME(6) NULL`.
- `integration_configs`: add `last_error VARCHAR(500) NULL`.

## 5. Approval Lifecycle
- States: `PENDING`, `APPROVED`, `REJECTED`, `EXPIRED`, `CANCELLED`.
- `PENDING` -> `APPROVED` (validates not expired, transitions employee to `PROVISIONING`, generates `ProvisioningTask`s).
- `PENDING` -> `REJECTED` (transitions employee back to `DRAFT` or `CHANGE_REQUIRES_REVIEW`).
- `PENDING` -> `EXPIRED` (if `token_expires_at <= now`, rejects approval with `409 Conflict` and marks `EXPIRED`).
- `PENDING` -> `CANCELLED` (by `HR_ADMIN` or when superseded by a newer `plan_version`).
- Authorization: `HR_ADMIN` can decide any approval; `MANAGER` can decide only approvals for their assigned employees (`AccessControlService`).

## 6. Provisioning Lifecycle
- States: `PENDING`, `RUNNING`, `DONE`, `FAILED_RETRYING`, `DEAD`, `CANCELLED`.
- Claiming: transactional `SELECT ... WHERE status IN ('PENDING', 'FAILED_RETRYING') AND (next_retry_at IS NULL OR next_retry_at <= :now) AND (locked_until IS NULL OR locked_until < :now)` with `@Lock(PESSIMISTIC_WRITE)`.
- Stale plan check: if `task.planVersion < employee.planVersion`, mark `CANCELLED` and do not execute.
- Retries: exponential backoff `30s * 2^(attempt - 1)` up to `max_attempts` (default `3`), then `DEAD`.
- Employee status reconciliation: all tasks `DONE` -> `PROVISIONED` (for `JOINER`/`MOVER`) or `REVOKED` (for `LEAVER`); any `DEAD` -> `PARTIAL_FAILURE`.

## 7. Connector Architecture
- `SystemConnector` interface: `supports(TargetSystem)`, `testConnection(IntegrationConfig)`, `execute(ProvisioningTask, Employee)`, `verifyAccess(Employee, entitlementKey)`.
- Implementations: `GitHubConnector`, `DiscordConnector`, `EmailConnector`, `SlackConnector` using Spring `RestClient` with 5s connect / 10s read timeouts.
- Credentials read strictly from environment variables (`GITHUB_TOKEN`, `DISCORD_BOT_TOKEN`, `SLACK_BOT_TOKEN`, `SMTP_*` / `RESEND_API_KEY`); if unconfigured, `testConnection` & `execute` return a truthful `FAILED` result (`"Provider credentials not configured"`). Never return fake success.

## 8. Security Controls
- `@PreAuthorize` + `AccessControlService` on all approval, provisioning, and grant endpoints.
- `integrations` configuration & testing restricted to `HR_ADMIN` only.
- Never log or return tokens/secrets; all sanitized errors truncated to 500 chars.
- Every state transition audited via `AuditService`.

## 9. Retry & Idempotency Strategy
- `idempotency_key` = `emp:{employeeId}:v{planVersion}:{system}:{operation}:{entitlementKey}` (`UNIQUE` constraint prevents duplicate tasks).
- On `LEAVER` trigger, pending `JOINER`/`MOVER` tasks from older `plan_version`s are cancelled immediately.

## 10. Test Strategy
- Backend JUnit/MockMvc/H2 tests: approval lifecycle, RBAC & ownership, concurrency/duplicate decisions, provisioning retry/backoff/DEAD/stale-plan/idempotency, mocked HTTP connector contract tests (`MockRestServiceServer`), audit chain integrity.
- Frontend Vitest/MSW tests: Approvals UI, Provisioning UI, Integrations UI, typecheck, lint, format, build.

## 11. Ordered Implementation Modules
1. `feature/day3-implementation-plan` (`docs/DAY3_IMPLEMENTATION_PLAN.md`)
2. `feature/day3-approval-backend` (`V14` migration + Approval workflow + Lifecycle trigger)
3. `feature/day3-provisioning-engine` (Provisioning task engine, claiming, backoff, idempotency)
4. `feature/day3-connector-framework` (`SystemConnector` + 4 HTTP connectors + Integration Config API)
5. `feature/day3-access-verification` (`AccessGrant` tracking & reconciliation + employee status updates)
6. `feature/day3-approval-ui` (Frontend `/approvals` + trigger action on `/people`)
7. `feature/day3-provisioning-ui` (Frontend `/access` & provisioning task status)
8. `feature/day3-integration-ui` (Frontend `/integrations` config & test UI)
9. `feature/day3-security-and-qa` (Full backend & frontend verification, `PROGRESS.md`)

## 12. Risks & Explicit Non-Goals
- **Non-goals**: Live external provider verification without credentials (marked `BLOCKED` if tokens absent); visual React Flow drag-and-drop policy authoring (`05-workflow-builder.png` remains future enhancement).
