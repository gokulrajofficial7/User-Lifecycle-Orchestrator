# Testing Strategy

## Backend Verification (`backend/`)

- **Framework:** JUnit 5, Spring Boot Test, MockMvc, and **Testcontainers (`1.21.4`)** with MySQL 8 for integration tests across all Flyway migrations (`V1`–`V20`).
- **Command:**
  ```powershell
  cd backend
  .\mvnw.cmd test
  ```
- **Coverage Areas:**
  - Authentication, JWT revocation on logout, login rate limiting, password reset OTPs.
  - RBAC scope isolation (`HR_ADMIN` vs `MANAGER` direct-report scoping vs `EMPLOYEE` portal isolation).
  - Phase 2 & 3 access lifecycle: self-service requests, withdrawal, decline, removal requests, direct grants, direct revocation, and `attempt_seq` reconciliation.
  - SHA-256 audit hash-chain verification and out-of-band SQL tamper detection.
  - Flyway migration integrity on real MySQL 8 via Testcontainers.

## Frontend Verification (`frontend/`)

- **Tools:** TypeScript (`tsc --noEmit`), ESLint (`npm run lint`), Vitest + React Testing Library (`npm run test`), and Vite production build (`npm run build`).
- **Commands:**
  ```powershell
  cd frontend
  npm run typecheck
  npm run lint
  npm run test
  npm run build
  ```
- **Coverage Areas:**
  - Design system components (`Button`, `DataTable`, `Drawer`, `ConfirmDialog`, `Pill`).
  - Role-based routing (`HrAdminRouting`, `EmployeeWorkspace`).
  - Login form clearing, logout state reset, password visibility, and forgot-password OTP flow.
  - Dashboard, People, Audit, and Governance pages.
