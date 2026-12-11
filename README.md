# User Lifecycle Orchestrator (ULO)

> **Enterprise Identity & Access Lifecycle Management Platform** — automating Joiner–Mover–Leaver (JML) provisioning, role-scoped approvals, employee self-service access requests, direct grants & revocations, transactional outbox retries, and tamper-evident SHA-256 audit logging.

[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.4.1-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Java](https://img.shields.io/badge/Java-17%2B-007396?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![React](https://img.shields.io/badge/React-18.3.1-61DAFB?logo=react&logoColor=black)](https://react.dev/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5.x-3178C6?logo=typescript&logoColor=white)](https://www.typescriptlang.org/)
[![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?logo=mysql&logoColor=white)](https://www.mysql.com/)
[![Flyway](https://img.shields.io/badge/Flyway-V1--V20-CC0200?logo=flyway&logoColor=white)](https://flywaydb.org/)

[Architecture](#system-architecture) • [Workflows](#end-to-end-workflows) • [UI Showcase](#ui-showcase) • [Quick Start](#getting-started) • [Documentation](#documentation-index)

---

## Overview

Organizations struggle with **access sprawl**, **slow onboarding**, and **orphaned privileges after offboarding** ("access residue"). User Lifecycle Orchestrator (ULO) centralizes identity governance for **TechNova** into a deterministic, auditable workflow engine:

- **Joiner–Mover–Leaver (JML) Orchestration:** Evaluates department/role policies on hire, transfer, or termination and dispatches provisioning or deprovisioning tasks automatically.
- **Self-Service + Direct Governance:** Employees request catalog access, withdraw pending requests, or request removal of active grants, while `HR_ADMIN` and authorized `MANAGER` users approve, directly grant, or revoke access within strict server-side scope boundaries.
- **Transactional Outbox Reliability:** Domain state and `provisioning_tasks` commit atomically in MySQL, with exponential backoff retries, dead-letter tracking, and monotonic `attempt_seq` grant reconciliation.
- **Tamper-Evident Audit Chain:** Every security and lifecycle event is canonically serialized (with secret redaction) and linked in a verifiable **SHA-256 hash chain** in `audit_logs`.

---

## Key Features

### Identity & Access Governance (`HR_ADMIN` & `MANAGER`)
- **Employee Lifecycle Management:** Create employees (`DRAFT`), update attributes, and trigger `JOINER`, `MOVER`, or `LEAVER` transitions with policy evaluation.
- **Direct Grants & Scoped Revocation:** Grant system entitlements directly (`POST /api/v1/grants/direct`) with optional expiration and reason, or initiate tracked revocations (`POST /api/v1/grants/{id}/revoke`) without premature state flips before connector confirmation.
- **Approval Inbox & Dry-Run Policy Simulator:** Review pending JML, catalog access, and removal requests; test policy blast radius before enabling rules.
- **Post-Offboarding Residue Detection:** Scan offboarded/expired employees for lingering `ACTIVE` grants and resolve findings (`POST /api/v1/residue/scan`).

### Employee Self-Service Portal (`EMPLOYEE`)
- **Role-Isolated Workspace (`/employee/*`):** Dedicated navigation and backend endpoints (`/api/v1/employee/**`).
- **Resource Catalog & Access Requests:** Discover policy-backed resources (`GITHUB`, `DISCORD`, `SLACK`, `EMAIL`), submit justified requests, withdraw `PENDING` requests, decline unprovisioned approved access, and request removal of `ACTIVE` grants.
- **Notifications & Activity:** Real-time unread notification count and personal access/request history.

### Security & Observability
- **JWT + Server-Side Token Revocation:** HS256 JWTs with `jti` revocation on logout (`TokenRevocationService`), login/API rate limiting (`LoginRateLimiter`, `ApiRateLimiter`), and single-use OTP password recovery.
- **Tamper-Evident Audit Verification:** `GET /api/v1/audit/verify` recomputes the entire `audit_logs` SHA-256 chain from genesis (`seq = 1`) to detect out-of-band SQL tampering.
- **RFC 7807 `ProblemDetail` Errors:** Consistent structured API error responses without stack-trace leakage.

---

## Role-Based Access Control (RBAC)

| Role | Scope | Key Capabilities |
|---|---|---|
| **`HR_ADMIN`** | Organization-wide | Full employee & manager lifecycle, policy creation/toggling, direct grants/revocations, all approvals, residue scan/resolution, connector settings, audit chain verification |
| **`MANAGER`** | Direct reports only (`employee.manager_id == user.id`) | View/create/trigger direct reports, approve/reject direct-report requests, issue direct grants/revocations for direct reports, dry-run policy simulation |
| **`EMPLOYEE`** | Self only (`/api/v1/employee/**`) | View own profile, active grants, and request history; request catalog access; withdraw pending requests; decline unprovisioned grants; request active grant removal |

---

## System Architecture

ULO is implemented as a **modular monolith** separating security edge filters, transactional domain services, the outbox provisioning engine, connector adapters, and a role-isolated React SPA.

```mermaid
flowchart LR
  subgraph Client["React 18 + TypeScript SPA (:5173)"]
    AdminUI["HR_ADMIN & MANAGER Console"]
    EmpUI["EMPLOYEE Self-Service Portal"]
  end

  subgraph Edge["Security & Rate Limiting"]
    SecFilter["Spring Security 6 + JwtAuthenticationFilter"]
    RateLimit["LoginRateLimiter & ApiRateLimiter"]
    TokenRev["TokenRevocationService"]
  end

  subgraph Core["Modular Monolith Core (Spring Boot 3.4.1)"]
    Controllers["16 REST Controllers (/api/v1/*)"]
    Services["Domain Services (@Transactional + RBAC Scope)"]
    Outbox["Transactional Outbox (provisioning_tasks)"]
    Audit["SHA-256 Hash-Chained AuditService"]
  end

  subgraph Data["Persistence (MySQL 8.0 / Flyway V1–V20)"]
    DB[("ulo_db")]
  end

  subgraph Connectors["ConnectorRouter"]
    Sim["Simulated Mode (ULO_CONNECTORS_SIMULATED_MODE=true)"]
    Real["Real API Mode (GitHub, Slack, Discord, Email)"]
  end

  AdminUI -->|"Bearer JWT"| SecFilter
  EmpUI -->|"Bearer JWT"| SecFilter
  SecFilter --> RateLimit
  SecFilter --> TokenRev
  SecFilter --> Controllers
  Controllers --> Services
  Services --> DB
  Services --> Outbox
  Services --> Audit
  Audit --> DB
  Outbox --> Connectors
  Connectors --> Sim
  Connectors --> Real
```

> Deep dive: [docs/architecture/system-architecture.md](docs/architecture/system-architecture.md)

---

## End-to-End Workflows

### 1. Joiner / Mover / Leaver Orchestration

```mermaid
flowchart TD
  Start(["HR_ADMIN or MANAGER creates Employee (DRAFT)"]) --> Trigger["Trigger Lifecycle Event (JOINER / MOVER / LEAVER)"]
  Trigger --> Eval["PolicyEvaluationService evaluates active department/title rules"]
  Eval -->|"requiresApproval = true"| Pending["ApprovalRequest (PENDING) + Employee (PENDING_APPROVAL)"]
  Pending -->|"Approve"| Tasks["Dispatch ProvisioningTasks (PENDING) in Outbox"]
  Pending -->|"Reject / Cancel"| Closed["Approval CLOSED; no provisioning dispatched"]
  Eval -->|"requiresApproval = false"| Tasks
  Tasks --> Exec["ProvisioningService executes due tasks via ConnectorRouter"]
  Exec -->|"Success"| GrantState["Update AccessGrant (ACTIVE or REVOKED) & Employee Status"]
  Exec -->|"Transient Failure"| Retry["Exponential backoff retry (FAILED_RETRYING -> DEAD after max attempts)"]
  GrantState --> Audit["Append SHA-256 chained AuditLog entry"]
```

### 2. Employee Access Request, Direct Grant & Revocation

```mermaid
sequenceDiagram
  actor Emp as EMPLOYEE
  actor Admin as HR_ADMIN / MANAGER
  participant API as Spring Boot API
  participant DB as MySQL (ulo_db)
  participant Outbox as Provisioning Outbox
  participant Conn as ConnectorRouter

  Note over Emp,Conn: Employee Self-Service Access Request
  Emp->>API: POST /api/v1/employee/access-requests
  API->>DB: Save ApprovalRequest (PENDING) + Notification
  Admin->>API: POST /api/v1/approvals/{id}/approve
  API->>DB: Create AccessGrant + Outbox ProvisioningTask
  Outbox->>Conn: Provision target system
  Conn-->>Outbox: ConnectorOutcome (SUCCESS)
  Outbox->>DB: AccessGrant -> ACTIVE + AuditLog (SHA-256)

  Note over Emp,Conn: Direct Grant & Tracked Revocation
  Admin->>API: POST /api/v1/grants/direct
  API->>DB: Create AccessGrant + Outbox ProvisioningTask
  Admin->>API: POST /api/v1/grants/{id}/revoke
  API->>DB: revocation_status=PENDING + Outbox Deprovision Task
  Outbox->>Conn: Revoke target system access
  Conn-->>Outbox: ConnectorOutcome (SUCCESS)
  Outbox->>DB: AccessGrant -> REVOKED + AuditLog (SHA-256)
```

> Workflow guides: [Joiner–Mover–Leaver](docs/workflows/joiner-mover-leaver.md) • [Access Requests](docs/workflows/access-request-workflow.md) • [Direct Grant & Revocation](docs/workflows/direct-grant-and-revocation.md)

---

## Technology Stack

| Layer | Technologies |
|---|---|
| **Backend** | Java 17+ (JDK 21), Spring Boot `3.4.1`, Spring Security 6, Spring Data JPA, `jjwt` `0.12.6`, `springdoc-openapi` `2.7.0` |
| **Database** | MySQL 8.0 (`utf8mb4`), Flyway Migrations (`V1`–`V20`) |
| **Frontend** | React `18.3.1`, TypeScript, Vite `5.x`, Tailwind CSS, Zustand `5.0.0`, TanStack Query `5.62.0`, React Router `6.28.0`, Zod `3.23.0`, `@xyflow/react` `12.3.0`, `framer-motion` `11.11.0`, Lucide Icons |
| **Testing** | JUnit 5, MockMvc, Testcontainers `1.21.4` (MySQL 8), Vitest, React Testing Library, ESLint, `tsc --noEmit` |

---

## UI Showcase

All screenshots below were captured at `1440×900` from the live running application backed by MySQL 8 demo data.

### Authentication & HR_ADMIN Governance Console

| Sign-In Experience | HR_ADMIN Dashboard |
|---|---|
| ![Login](assets/screenshots/login.png) | ![HR Admin Dashboard](assets/screenshots/admin/hr-admin-dashboard.png) |

| Access & Expiry Overview | Direct Grant Dialog |
|---|---|
| ![Access Management](assets/screenshots/admin/access-management-overview.png) | ![Grant Access Dialog](assets/screenshots/admin/grant-access-dialog.png) |

| Tracked Revocation Dialog | Employee Details & Grants |
|---|---|
| ![Revoke Access Dialog](assets/screenshots/admin/revoke-access-dialog.png) | ![Employee Details Grants](assets/screenshots/admin/employee-details-grants.png) |

| Approval Management | Tamper-Evident Audit Log |
|---|---|
| ![Approval Management](assets/screenshots/admin/approval-management.png) | ![Audit Log](assets/screenshots/admin/audit-log.png) |

### Employee Self-Service Portal

| Resource Catalog & Request Form | My Access |
|---|---|
| ![Employee Resource Catalog](assets/screenshots/employee/employee-resource-catalog.png) | ![Employee Access](assets/screenshots/employee/employee-access.png) |

| My Access Requests |
|---|
| ![Employee Access Requests](assets/screenshots/employee/employee-access-requests.png) |

---

## Project Structure

```text
User Lifecycle Orchestrator/
├── assets/
│   └── screenshots/            # Live 1440x900 UI screenshots (admin/, employee/, login.png)
├── backend/
│   ├── pom.xml                 # Spring Boot 3.4.1, Flyway, jjwt, Testcontainers
│   └── src/
│       ├── main/java/com/ulo/  # 16 controllers, services, outbox, connectors, audit, security
│       ├── main/resources/
│       │   └── db/migration/   # Flyway V1..V20 SQL migrations
│       └── test/java/com/ulo/  # Unit, MockMvc, and Testcontainers MySQL integration tests
├── docs/
│   ├── architecture/           # System architecture & Mermaid .mmd sources
│   ├── security/               # Auth, RBAC isolation, and tamper-evident audit model
│   ├── workflows/              # JML, self-service requests, direct grants & revocations
│   ├── database/               # Schema design & V1..V20 migration inventory
│   ├── api/                    # REST API overview & reference links
│   └── engineering/            # Transactional outbox reliability & testing guide
├── frontend/
│   ├── package.json            # React 18, TypeScript, Vite, Zustand, TanStack Query, Vitest
│   └── src/                    # Role-isolated pages, design system components, API clients
├── .env.example                # Environment variable template (no committed secrets)
├── docker-compose.yml          # Containerized MySQL / service orchestration
├── START_ULO.ps1               # Windows PowerShell local launcher
├── STOP_ULO.ps1                # Windows PowerShell local process stopper
└── PROJECT_CONTEXT.md          # Architectural & module context summary
```

---

## Getting Started

### Prerequisites
- **Java 17+** (tested with JDK 21) and Maven Wrapper (`backend/mvnw.cmd`)
- **Node.js 20+** and `npm`
- **MySQL 8.0** running on `127.0.0.1:3306` (or via Docker Compose)

### 1. Configure Environment
Copy `.env.example` to `.env` (never commit `.env`) and provide local values for `DB_PASSWORD`, `JWT_SECRET` (at least 64 characters), and optional demo passwords:

```powershell
Copy-Item .env.example .env
```

### 2. Run Locally (Windows PowerShell)
Use the included launcher script once MySQL is running on port `3306`:

```powershell
.\START_ULO.ps1
```

`START_ULO.ps1` verifies `java`, `mvnw.cmd`, `node`, `npm`, and MySQL (`127.0.0.1:3306`), enforces `SPRING_PROFILES_ACTIVE=mysql` (never silently falling back to in-memory H2), checks port `8080` ownership (reusing an already-healthy ULO `mysql` backend or failing safely if an unrelated process owns the port), waits for `GET http://localhost:8080/api/v1/health` to report `ready: true`, and only then starts/verifies the Vite frontend on `http://localhost:5173`.

- **Backend Health Check:** `GET http://localhost:8080/api/v1/health` (returns `status`, `ready`, `profile`, `database`)
- **Required Profile:** `mysql` (`SPRING_PROFILES_ACTIVE=mysql`)
- **Required Environment Variables:** `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (minimum 64 chars), `CORS_ALLOWED_ORIGINS=http://localhost:5173`, `ULO_CONNECTORS_SIMULATED_MODE=true`
- **Logs:** `logs/ulo-backend.log` / `logs/ulo-backend.err.log` and `logs/ulo-frontend.log`
- **Shutdown:** Run `.\STOP_ULO.ps1` to stop tracked ULO process trees cleanly without affecting unrelated processes.

#### Troubleshooting
- **Port `8080` Conflict:** `START_ULO.ps1` prints the owning PID and process name if a non-ULO process occupies port `8080`. Inspect it (`Get-Process -Id <PID>`) and stop only if safe, or free port `8080` before retrying.
- **MySQL Unavailable:** If `127.0.0.1:3306` is unreachable, startup aborts immediately. Start your MySQL service (`Start-Service MySQL*`) and verify `ulo_db` is reachable before re-running `.\START_ULO.ps1`.
- **Inspecting Logs:** `Get-Content .\logs\ulo-backend.log -Tail 50`

Or start backend and frontend manually in separate terminals:

```powershell
# Terminal 1 — Backend (:8080)
cd backend
$env:SPRING_PROFILES_ACTIVE = "mysql"
$env:DEMO_SEED_ENABLED = "true"
$env:ULO_CONNECTORS_SIMULATED_MODE = "true"
$env:JWT_SECRET = "<your-64-char-local-jwt-secret>"
.\mvnw.cmd spring-boot:run

# Terminal 2 — Frontend (:5173)
cd frontend
npm install
npm run dev
```

Open **http://localhost:5173/login** in your browser. To stop launcher processes, run `.\STOP_ULO.ps1`.

---

## Testing & Verification

Run the automated backend and frontend verification suites:

```powershell
# Backend (JUnit 5 + MockMvc + Testcontainers MySQL 8)
cd backend
.\mvnw.cmd test

# Frontend (TypeScript + ESLint + Vitest + Vite Production Build)
cd frontend
npm run typecheck
npm run lint
npm run test
npm run build
```

Latest verified test results:
- **Backend (`.\mvnw.cmd test`):** `74` tests run, `0` failures, `0` errors, `0` skipped (`BUILD SUCCESS`).
- **Frontend (`typecheck` / `lint` / `test` / `build`):** `tsc --noEmit` passed, ESLint (`--max-warnings 0`) passed, `19` Vitest suites (`68` tests) passed, and Vite production build succeeded.

---

## Current Limitations

- **Simulated Connector Mode:** By default (`ULO_CONNECTORS_SIMULATED_MODE=true`), external SaaS connectors (`GitHub`, `Slack`, `Discord`, `Email`) execute deterministically in simulation mode (`DEMO-SIMULATED:*`) so local/portfolio setups work without live third-party OAuth tokens or API keys. Live mode activates when `ULO_CONNECTORS_SIMULATED_MODE=false` and connector credentials are supplied via environment variables.
- **Single-Tenant Deployment:** Designed around a single organization workspace (`TechNova`) with `HR_ADMIN`, `MANAGER`, and `EMPLOYEE` roles.

---

## Future Roadmap

- SCIM 2.0 inbound/outbound provisioning adapter
- OIDC / SAML 2.0 enterprise SSO integration
- Scheduled periodic access recertification campaigns
- Webhook event streaming for SIEM ingestion

---

## Documentation Index

- **Architecture:** [System Architecture](docs/architecture/system-architecture.md) • [ER Diagram](docs/ER_DIAGRAM.md)
- **Security:** [Authentication & Authorization](docs/security/authentication-and-authorization.md) • [Security Model](docs/security/security-model.md)
- **Workflows:** [Joiner–Mover–Leaver](docs/workflows/joiner-mover-leaver.md) • [Access Request Workflow](docs/workflows/access-request-workflow.md) • [Direct Grant & Revocation](docs/workflows/direct-grant-and-revocation.md)
- **Database & API:** [Database Design](docs/database/database-design.md) • [API Overview](docs/api/api-overview.md) • [Full API Reference](docs/ULO_API_REFERENCE.md)
- **Engineering:** [Reliability & Outbox](docs/engineering/reliability-and-outbox.md) • [Testing Strategy](docs/engineering/testing.md)

---

## Author

**GOKULRAJ A R**  
Department of Computer Science and Engineering (Cybersecurity)  
RMK Engineering College

## License

No `LICENSE` file is currently included in this repository. All rights are reserved by the author unless a license is explicitly added.
