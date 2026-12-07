# API Overview

All protected endpoints under `/api/v1/*` require `Authorization: Bearer <JWT>` and return RFC 7807 `ProblemDetail` JSON on errors. OpenAPI / Swagger UI is exposed via `springdoc-openapi` (`2.7.0`).

## Endpoint Groups

| Domain | Controller(s) | Key Endpoints |
|---|---|---|
| **Auth & Recovery** | `AuthController`, `PasswordResetController` | `POST /api/v1/auth/login`, `POST /api/v1/auth/logout`, `GET /api/v1/auth/me`, OTP password reset |
| **Users & Managers** | `ManagerController` | `GET /api/v1/users/managers`, `POST /api/v1/users/managers` (`HR_ADMIN`) |
| **Employees & JML** | `EmployeeController` | `GET/POST /api/v1/employees`, `GET/PUT /api/v1/employees/{id}`, `POST /api/v1/employees/{id}/trigger` |
| **Employee Portal** | `EmployeePortalController` | `GET /api/v1/employee/dashboard`, `GET /api/v1/employee/catalog`, `GET/POST /api/v1/employee/access-requests`, withdraw/decline/request-removal |
| **Access Grants & Revocation** | `AccessGrantController` | `GET /api/v1/grants`, `POST /api/v1/grants/direct`, `POST /api/v1/grants/{id}/revoke` |
| **Approvals** | `ApprovalController` | `GET /api/v1/approvals`, `GET /api/v1/approvals/{id}`, `POST /api/v1/approvals/{id}/approve`, `/reject`, `/cancel` |
| **Provisioning Outbox** | `ProvisioningController` | `GET /api/v1/provisioning/tasks`, `POST /api/v1/provisioning/run-due`, `/retry`, `/cancel` |
| **Policies & Simulation** | `PolicyController` | `GET/POST /api/v1/policies`, `POST /api/v1/policies/{id}/toggle`, `POST /api/v1/policies/simulate` |
| **Workflows, Residue & Reports** | `WorkflowController`, `ResidueController`, `ReportsController`, `GlobalSearchController` | `GET /api/v1/workflows`, `GET/POST /api/v1/residue/*`, `GET /api/v1/reports/summary`, `GET /api/v1/search` |
| **Notifications & Integrations** | `NotificationController`, `IntegrationController` | `GET /api/v1/notifications`, mark read / unread count, `GET/PUT/POST /api/v1/integrations/*` |
| **Audit Chain** | `AuditController` | `GET /api/v1/audit/logs`, `GET /api/v1/audit/verify` (`HR_ADMIN`) |

For the route-by-route table, see [ULO_API_REFERENCE.md](../ULO_API_REFERENCE.md).
