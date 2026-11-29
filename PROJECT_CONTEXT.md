# Enterprise User Lifecycle Orchestrator — Project Context

## Overview
Single-tenant Joiner-Mover-Leaver identity governance application for managing employee lifecycle events across connected systems (GitHub, Discord, Email, Slack).

## Architecture
- **Backend**: Spring Boot 3, Java 17+, Maven, MySQL 8, Flyway
- **Frontend**: React 18, TypeScript, Vite, Tailwind CSS
- **Auth**: JWT (JJWT), BCrypt, Spring Security
- **Database**: MySQL 8 with Flyway migrations

## User Model
- **HR_ADMIN** and **MANAGER** are the only login-capable roles.
- **Employees** are lifecycle subjects — they never log in to the application.

## Feature Modules (Package-by-Feature)
1. **auth** — Authentication, JWT, login, session management
2. **users** — HR_ADMIN and MANAGER user management
3. **employees** — Employee lifecycle (Joiner/Mover/Leaver)
4. **policies** — Access policies and rule engine
5. **approvals** — Approval workflows and token-based approvals
6. **provisioning** — Task execution for connected systems
7. **grants** — Access grant tracking and management
8. **connectors** — Integration connectors (GitHub, Discord, Email, Slack)
9. **audit** — Tamper-evident audit log with hash chain
10. **residue** — Access residue detection and findings
11. **analytics** — Dashboard metrics and reporting
12. **integrations** — Integration configuration management
13. **licenses** — License/seat tracking and cost management
14. **notifications** — Notification dispatch (email, in-app)
15. **common** — Shared utilities, exceptions, filters, configuration

## Employee Status Values
DRAFT, PENDING_APPROVAL, PROVISIONING, PROVISIONED, CHANGE_REQUIRES_REVIEW, PARTIAL_FAILURE, SCHEDULED_REVOCATION, AUTO_REVOKING, REVOKED

## Connected Systems (Day 1: Stubs Only)
- GitHub (org/team/repo management)
- Discord (server role management)
- Email (mailbox provisioning)
- Slack (workspace management)

No real API calls on Day 1.

## Design Tokens

### Core Colors
| Token          | Value     |
|----------------|-----------|
| Ink            | #0F172A   |
| Surface        | #FFFFFF   |
| Canvas         | #F8FAFC   |
| Border Light   | #E2E8F0   |
| Border Medium  | #CBD5E1   |
| Primary Text   | #0F172A   |
| Secondary Text | #64748B   |
| Accent         | #0F172A   |

### Status Pill Colors
| Status           | Text     | Background | Dot      | Animation       |
|------------------|----------|------------|----------|-----------------|
| Provisioned      | #15803D  | #DCFCE7    | #22C55E  | —               |
| Pending Approval | #B45309  | #FEF3C7    | #F59E0B  | —               |
| Auto-Revoking    | #C2410C  | #FFEDD5    | #F97316  | Restrained pulse|
| Failed           | #B91C1C  | #FEE2E2    | #EF4444  | —               |
| Revoked          | #475569  | #F1F5F9    | #94A3B8  | —               |
| Syncing          | #0F766E  | #CCFBF1    | #14B8A6  | Restrained pulse|

### Shadows
| Token | Value |
|-------|-------|
| xs    | 0 1px 0 rgba(15,23,42,.04) |
| sm    | 0 1px 2px rgba(15,23,42,.06), 0 0 0 1px #E2E8F0 |
| md    | 0 4px 12px -2px rgba(15,23,42,.08), 0 0 0 1px #E2E8F0 |
| float | 0 24px 48px -12px rgba(15,23,42,.18), 0 0 0 1px rgba(15,23,42,.06) |

### Visual Rules
- **Glass**: white/80 bg + backdrop-blur-md + 1px border — floating elements ONLY
- **Dot Grid**: radial-gradient(#CBD5E1 1px, transparent 1px), 20px spacing, edge-masked — landing hero and workflow canvas ONLY
- **Fonts**: Geist Sans 13px base UI, Instrument Serif for landing hero only, JetBrains Mono 12px for technical values
- **Radius**: 6px, 10px, 16px
- **Spacing**: 4px increments
- **Tabular Numerals**: metrics, IDs, timestamps, aligned numbers
- **Motion Spring Presets**: (400, 30) and (260, 26)
- **Live Pulse**: 1.6s
- **Reduced Motion**: respect prefers-reduced-motion

### Dimensions
| Element         | Size   |
|-----------------|--------|
| Sidebar         | 232px  |
| Drawer          | 520px  |
| Workflow Node   | 280px (4px left rail) |
| Inspector       | 320px  |

## Auth Contract

### POST /api/v1/auth/login
Request: `{"email": string, "password": string}`

200: `{"accessToken": string, "tokenType": "Bearer", "expiresIn": number, "user": {"id": number, "name": string, "email": string, "role": "HR_ADMIN"|"MANAGER"}}`

Errors: RFC7807 application/problem+json
- 401: "Invalid credentials"
- 429: Rate limited
- 400: Field validation errors

### GET /api/v1/auth/me
Header: `Authorization: Bearer <token>`

200: `{"id": number, "name": string, "email": string, "role": "HR_ADMIN"|"MANAGER"}`

401 for missing/expired/invalid token.

## CORS
Default allow-list: `http://localhost:5173`

## Security Requirements
- No default admin password
- No seeded users or employees
- Bootstrap HR_ADMIN from environment variables
- JWT secret from environment
- Production fails if JWT secret missing or weak
- BCrypt password hashing
- Rate limiting on login
- Audit all auth events through AuditService
