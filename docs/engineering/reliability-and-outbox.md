# Reliability & Transactional Outbox

## Single Outbox Retry Mechanism

ULO uses a **transactional outbox** (`provisioning_tasks`) as its single retry and reconciliation mechanism—avoiding dual retry loops (such as Spring Retry layered on top of DB queues).

1. **Atomic Enqueue:**
   - Every approval, direct grant, JML trigger, or revocation writes domain state (`access_grants`, `approval_requests`) and `provisioning_tasks` in the **same MySQL `@Transactional` boundary**.
2. **Scheduled & On-Demand Dispatch:**
   - `ProvisioningService` processes due `PENDING` and `FAILED_RETRYING` tasks via `ConnectorRouter` (`POST /api/v1/provisioning/run-due` or scheduled polling).
3. **Exponential Backoff & Dead-Lettering:**
   - Transient connector failures increment `attempt_count`, schedule `next_attempt_at` with backoff, and transition to `DEAD` once `max_attempts` is exceeded—preserving operator visibility and manual retry (`POST /api/v1/provisioning/tasks/{id}/retry`).
4. **Reconciliation (`GrantReconciliationHook`):**
   - Connector outcomes reconcile `AccessGrant` state (`PROVISIONING` -> `ACTIVE`, or `revocation_status` `PENDING` -> `COMPLETED` and `status` -> `REVOKED`) using monotonic `attempt_seq` guards (`V20`).
5. **Simulated vs. Live Connector Modes:**
   - `ConnectorRouter` checks `ULO_CONNECTORS_SIMULATED_MODE`. When `true`, connectors return deterministic `DEMO-SIMULATED:*` outcomes without calling external SaaS APIs. When `false`, configured tokens invoke `GitHubConnector`, `SlackConnector`, `DiscordConnector`, and `EmailConnector`.
