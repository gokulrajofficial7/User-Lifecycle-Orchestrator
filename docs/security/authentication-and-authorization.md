# Authentication & Authorization

## Authentication Model

1. **Stateless JWT + Server-Side Revocation:**
   - `POST /api/v1/auth/login` validates credentials against BCrypt-hashed passwords in `users`.
   - `JwtService` signs HS256 JWTs (`app.jwt.secret`, `app.jwt.issuer`, `app.jwt.expiration-ms`).
   - `POST /api/v1/auth/logout` revokes the token's `jti` via `TokenRevocationService` so logged-out JWTs cannot be reused before expiry.
2. **Brute-Force Protection:**
   - `LoginRateLimiter` limits repeated failed login attempts by IP/email and returns HTTP `429` (`ProblemDetail`).
   - `ApiRateLimiter` enforces API throttling on protected/sensitive endpoints.
3. **Password Recovery (OTP):**
   - `PasswordResetController` and `V16__create_password_reset_otps_table.sql` support single-use, time-bounded OTP verification for password resets.
4. **Browser Session & Autofill Hygiene:**
   - Auth tokens are held in `sessionStorage` / memory rather than long-lived `localStorage` persistence.
   - `/login` prevents stale credential retention on logout and clears form state cleanly across `HR_ADMIN`, `MANAGER`, and `EMPLOYEE` roles.

## Role-Based Access Control (RBAC) & Scope Isolation

| Role | Permitted Scope | Restricted From |
|---|---|---|
| `HR_ADMIN` | Organization-wide employees, policies, integrations, direct grants/revocations, approvals, residue scan, audit verification (`GET /api/v1/audit/verify`), manager creation | N/A (full IAM governance role) |
| `MANAGER` | Scoped to direct reports (`employee.manager_id == currentUser.id`): view/create/trigger direct reports, approve/reject scoped requests, issue direct grants/revocations for direct reports | Other managers' teams, creating/toggling org-wide policies, editing integrations, resolving org-wide residue, reading/verifying full audit chain |
| `EMPLOYEE` | Self-service portal (`/api/v1/employee/**`): view own profile, active grants, and request history; request catalog access; withdraw own `PENDING` requests; decline unprovisioned approved grants; request removal of active grants | Admin/manager endpoints (`/api/v1/employees/**`, `/api/v1/grants/**`, `/api/v1/approvals/**`, `/api/v1/policies/**`, `/api/v1/audit/**`) |

All authorization checks are enforced server-side in Spring Security (`SecurityConfig` + `@PreAuthorize`) and inside domain services (`EmployeeService`, `AccessGrantService`, `ApprovalService`, `EmployeePortalService`) rather than relying on frontend route hiding.
