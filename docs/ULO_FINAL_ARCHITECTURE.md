# ULO — Final System Architecture

## 1. High-Level Modular Monolith Architecture
```mermaid
flowchart LR
  User["HR_ADMIN / MANAGER Browser"] -->|"HTTPS / HTTP + JWT"| React["React 18 + Vite UI (:5173)"]
  React -->|"/api/v1/* (Vite Proxy)"| Sec["Spring Security + JwtAuthenticationFilter"]
  Sec --> Ctrl["REST Controllers (employees, approvals, policies, grants, provisioning, workflows, residue, reports, audit, integrations)"]
  Ctrl --> Svc["Service Layer (@Transactional + RBAC)"]
  Svc --> JPA["Spring Data JPA + Flyway (V1..V14)"]
  JPA --> DB[("MySQL ulo_db (:3306)")]
  Svc --> Router["ConnectorRouter"]
  Router -->|"Token Present"| Ext["REAL: GitHub / Discord / Slack / Email APIs"]
  Router -->|"simulated-mode=true"| Sim["SIMULATED: DEMO-SIMULATED:*"]
  Router -->|"No Token & simulated=false"| Unconf["UNCONFIGURED -> DEAD/FAILED"]
```

## 2. Joiner / Mover / Leaver Lifecycle Flow
```mermaid
sequenceDiagram
  actor HR as HR_ADMIN
  actor MGR as MANAGER
  participant API as Spring Boot API
  participant Pol as PolicyEvaluationService
  participant DB as MySQL ulo_db
  participant Conn as ConnectorRouter

  HR->>API: POST /api/v1/employees/{id}/trigger (JOINER/MOVER/LEAVER)
  API->>Pol: Evaluate active policies
  alt Policy requiresApproval = true
    API->>DB: Save ApprovalRequest (PENDING) + Employee (PENDING_APPROVAL)
    MGR->>API: POST /api/v1/approvals/{id}/approve
    API->>DB: Save Approval (APPROVED) + ProvisioningTasks (PENDING)
  else Auto-approved (requiresApproval = false)
    API->>DB: Save ProvisioningTasks (PENDING)
  end
  HR->>API: POST /api/v1/provisioning/run-due
  API->>Conn: Execute task (REAL / SIMULATED / UNCONFIGURED)
  Conn-->>API: ConnectorOutcome
  API->>DB: Update ProvisioningTask, AccessGrant, Employee & AuditLog (SHA-256)
```

## 3. Tamper-Evident Audit Hash Chain
Every security and lifecycle event is serialized canonically (`CanonicalJsonSerializer` with secret redaction) and chained via `SHA-256(prevHash + canonicalPayload + createdAt)` in `audit_logs`. `GET /api/v1/audit/verify` recomputes the entire chain from `seq=1` (`GENESIS_PREV_HASH`) to detect any out-of-band SQL modification.
