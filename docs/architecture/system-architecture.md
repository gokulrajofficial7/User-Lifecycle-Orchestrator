# System Architecture

User Lifecycle Orchestrator (ULO) is built as a **modular monolith** using **Spring Boot 3.4.1** (Java 17+ / verified on JDK 21), **MySQL 8.0** with **Flyway (`V1`–`V20`)**, and a **React 18 + TypeScript + Vite** frontend.

## Architectural Diagram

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

## Backend Module Structure

Under `backend/src/main/java/com/ulo/`:

| Package | Responsibility |
|---|---|
| `auth` | JWT issuance/validation, login rate limiting, token revocation on logout, password reset OTPs |
| `users` | Login accounts (`HR_ADMIN`, `MANAGER`, `EMPLOYEE`), manager management |
| `employees` | Employee directory, manager-scoped queries, Joiner/Mover/Leaver lifecycle triggers |
| `employeeportal` | Employee self-service dashboard, catalog requests, request withdrawal, grant decline/removal |
| `policies` | Entitlement rules (`department`, `title`, `system`, `requiresApproval`) and dry-run simulation |
| `approvals` | Approval inbox, single-use token approval handling, grant removal approval handler |
| `grants` | Access grants, direct admin/manager grants, grant revocation state machine |
| `provisioning` | Transactional outbox (`provisioning_tasks`), due task execution, backoff retries, reconciliation |
| `connectors` | `ConnectorRouter` + `GitHubConnector`, `SlackConnector`, `DiscordConnector`, `EmailConnector` |
| `residue` | Post-offboarding access residue scanning and resolution |
| `audit` | Canonical JSON serialization with secret redaction + SHA-256 hash chain verification |
| `notifications` | In-app notifications and unread read-state synchronization |
| `analytics` & `search` & `workflows` | Live MySQL KPI summary, global search, workflow status summaries |
| `common` | Spring Security config, CORS, RFC 7807 `ProblemDetail` error handling, API rate limiting |

## Frontend Architecture

Under `frontend/src/`:

- **State & Data Fetching:** Zustand (`authStore.ts`) for in-memory session state and TanStack Query v5 (`@tanstack/react-query`) for server-state caching, optimistic invalidation, and notification unread polling.
- **Role-Isolated Routing:** `ProtectedRoute` and `AppShell` isolate `HR_ADMIN` / `MANAGER` admin routes (`/dashboard`, `/people`, `/access`, `/approvals`, `/workflows`, `/policies`, `/residue`, `/reports`, `/audit`, `/integrations`) from `EMPLOYEE` self-service routes (`/employee/*`).
- **Design System:** Custom enterprise design tokens in `index.css` and `tailwind.config.ts`, reusable accessible primitives (`DataTable`, `Drawer`, `ConfirmDialog`, `Pill`, `Toast`, `TiltSurface`), and Lucide icons.
