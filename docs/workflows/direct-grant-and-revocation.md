# Direct Grant & Revocation Lifecycle

In addition to policy-driven JML and employee self-service requests, ULO supports **direct administrative grants** and **scoped access revocation**.

```mermaid
sequenceDiagram
  actor Emp as EMPLOYEE
  actor Admin as HR_ADMIN / MANAGER
  participant API as Spring Boot API
  participant DB as MySQL (ulo_db)
  participant Outbox as Provisioning Outbox
  participant Conn as ConnectorRouter

  Admin->>API: POST /api/v1/grants/direct
  API->>DB: Create AccessGrant + Outbox ProvisioningTask
  Outbox->>Conn: Provision target system
  Conn-->>Outbox: ConnectorOutcome (SUCCESS)
  Outbox->>DB: AccessGrant -> ACTIVE + AuditLog (SHA-256)

  Admin->>API: POST /api/v1/grants/{id}/revoke
  API->>DB: revocation_status=PENDING + Deprovision Outbox Task
  Outbox->>Conn: Revoke target system access
  Conn-->>Outbox: ConnectorOutcome (SUCCESS)
  Outbox->>DB: AccessGrant -> REVOKED + AuditLog (SHA-256)
```

## Key Invariants (`V19` & `V20`)

- **Direct Grant (`POST /api/v1/grants/direct`):** `HR_ADMIN` (any employee) or `MANAGER` (direct reports only) can directly issue an `AccessGrant` with optional expiration (`expiresAt`) and reason, persisted atomically alongside its outbox `ProvisioningTask`.
- **Direct Revocation (`POST /api/v1/grants/{id}/revoke`):** Tracks `revocation_status` (`NONE`, `PENDING`, `IN_PROGRESS`, `COMPLETED`, `FAILED`), `revocation_initiator` (`HR_ADMIN`, `MANAGER`, `EMPLOYEE`), and `attempt_seq` so retries and reconciliation remain idempotent.
- **No Premature State Flip:** An `ACTIVE` grant is not marked `REVOKED` until the deprovisioning connector task succeeds (or reconciles cleanly), preventing false-revoked audit records when downstream connectors fail.
